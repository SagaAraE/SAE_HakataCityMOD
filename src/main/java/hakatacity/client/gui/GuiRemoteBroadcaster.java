package hakatacity.client.gui;

import hakatacity.broadcast.announce.AnnounceCatalog;
import hakatacity.broadcast.announce.AnnounceIndex;
import hakatacity.broadcast.station.ChannelSelection;
import hakatacity.client.audio.RemoteVoice;
import hakatacity.network.HakataNetwork;
import hakatacity.network.MsgOpenRemoteGui;
import hakatacity.network.MsgRemoteSettings;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagString;
import net.minecraft.util.StatCollector;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 遠隔放送ブロックの設定画面（OPのみ）。
 *  左側：放送パターン 1〜15（レッドストーン信号の強さで選ばれる）の名前と、並べた部品（最大16個）
 *        ▲▼で順番入れ替え、削除、全体を試聴、パターンのコピー／貼付
 *  右側：対照表のシートごとの部品一覧。検索、女声／男声の切り替え、試聴、追加
 *  上部：チャンネル（単独／複数）、再生モード（1回／連続）
 */
public class GuiRemoteBroadcaster extends GuiScreen {

    private static final int ID_PREV_PAT = 0, ID_NEXT_PAT = 1, ID_CHANNEL = 2, ID_MODE = 3, ID_COPY = 4,
            ID_PASTE = 5, ID_PREV_SHEET = 6, ID_NEXT_SHEET = 7, ID_VOICE = 8, ID_UP = 9, ID_DOWN = 10,
            ID_DELETE = 11, ID_PLAY_ALL = 12, ID_PREVIEW = 13, ID_ADD = 14, ID_SAVE = 15, ID_CANCEL = 16;

    private static final int ROWS = 10;
    private static final int ROW_H = 11;
    private static final int COL_W = 230;

    /** パターンのコピー（ゲームを閉じるまで覚える） */
    private static String clipName;
    private static List<String> clipParts;

    private final int x, y, z;
    private final List<String> channelList;
    private final String[] names = new String[AnnounceIndex.PATTERNS];
    @SuppressWarnings("unchecked")
    private final List<String>[] patterns = new List[AnnounceIndex.PATTERNS];
    private ChannelSelection channels;
    private boolean continuous;

    private int pattern; // 0〜14
    private int partCursor = -1;
    private int partScroll;
    private int sheet;
    private int catCursor = -1;
    private int catScroll;
    private boolean male;
    private String search = "";

    private GuiTextField nameField;
    private GuiTextField searchField;
    private GuiButton channelButton, modeButton, voiceButton, pasteButton;

    public GuiRemoteBroadcaster(MsgOpenRemoteGui m) {
        this.x = m.x;
        this.y = m.y;
        this.z = m.z;
        this.channelList = m.channels;
        NBTTagCompound nbt = m.settings != null ? m.settings : new NBTTagCompound();
        NBTTagList list = nbt.getTagList("Patterns", 10);
        for (int i = 0; i < AnnounceIndex.PATTERNS; i++) {
            names[i] = "";
            patterns[i] = new ArrayList<String>();
            if (i < list.tagCount()) {
                NBTTagCompound p = list.getCompoundTagAt(i);
                names[i] = p.getString("Name");
                NBTTagList parts = p.getTagList("Parts", 8);
                for (int k = 0; k < parts.tagCount(); k++) {
                    patterns[i].add(parts.getStringTagAt(k));
                }
            }
        }
        channels = ChannelSelection.readFrom(nbt);
        continuous = nbt.getBoolean("Continuous");
    }

    // ---------------------------------------------------------------- 配置

    private int oy() {
        return Math.max(4, (height - 252) / 2);
    }

    private int leftX() {
        return width / 2 - COL_W - 5;
    }

    private int rightX() {
        return width / 2 + 5;
    }

    private int listY() {
        return oy() + 72;
    }

    @Override
    public void initGui() {
        Keyboard.enableRepeatEvents(true);
        int l = leftX(), r = rightX(), oy = oy();
        buttonList.clear();
        buttonList.add(new GuiButton(ID_PREV_PAT, l, oy, 20, 20, "◀"));
        nameField = new GuiTextField(fontRendererObj, l + 46, oy + 1, 160, 18);
        nameField.setMaxStringLength(32);
        nameField.setText(names[pattern]);
        buttonList.add(new GuiButton(ID_NEXT_PAT, l + 210, oy, 20, 20, "▶"));
        channelButton = new GuiButton(ID_CHANNEL, r, oy, COL_W, 20, "");
        buttonList.add(channelButton);

        modeButton = new GuiButton(ID_MODE, l, oy + 24, 110, 20, "");
        buttonList.add(modeButton);
        buttonList.add(new GuiButton(ID_COPY, l + 112, oy + 24, 58, 20,
                StatCollector.translateToLocal("sae_hakatacity.gui.copy")));
        pasteButton = new GuiButton(ID_PASTE, l + 172, oy + 24, 58, 20,
                StatCollector.translateToLocal("sae_hakatacity.gui.paste"));
        buttonList.add(pasteButton);
        buttonList.add(new GuiButton(ID_PREV_SHEET, r, oy + 24, 20, 20, "◀"));
        buttonList.add(new GuiButton(ID_NEXT_SHEET, r + 210, oy + 24, 20, 20, "▶"));

        searchField = new GuiTextField(fontRendererObj, r, oy + 50, 170, 16);
        searchField.setMaxStringLength(40);
        searchField.setText(search);
        voiceButton = new GuiButton(ID_VOICE, r + 174, oy + 48, 56, 20, "");
        buttonList.add(voiceButton);

        int by = listY() + ROWS * ROW_H + 6;
        buttonList.add(new GuiButton(ID_UP, l, by, 30, 20, "▲"));
        buttonList.add(new GuiButton(ID_DOWN, l + 32, by, 30, 20, "▼"));
        buttonList.add(new GuiButton(ID_DELETE, l + 64, by, 50, 20,
                StatCollector.translateToLocal("sae_hakatacity.gui.delete")));
        buttonList.add(new GuiButton(ID_PLAY_ALL, l + 116, by, 114, 20,
                StatCollector.translateToLocal("sae_hakatacity.gui.previewAll")));
        buttonList.add(new GuiButton(ID_PREVIEW, r, by, 112, 20,
                StatCollector.translateToLocal("sae_hakatacity.gui.preview")));
        buttonList.add(new GuiButton(ID_ADD, r + 114, by, 116, 20,
                StatCollector.translateToLocal("sae_hakatacity.gui.add")));
        buttonList.add(new GuiButton(ID_SAVE, width / 2 - 102, by + 28, 100, 20,
                StatCollector.translateToLocal("sae_hakatacity.gui.save")));
        buttonList.add(new GuiButton(ID_CANCEL, width / 2 + 2, by + 28, 100, 20,
                StatCollector.translateToLocal("gui.cancel")));
        updateLabels();
    }

    private void updateLabels() {
        String sum = channels.summary(StatCollector.translateToLocal("sae_hakatacity.gui.othersFormat"));
        if (sum.isEmpty()) {
            sum = StatCollector.translateToLocal("sae_hakatacity.gui.none");
        }
        channelButton.displayString = fontRendererObj.trimStringToWidth(
                StatCollector.translateToLocalFormatted("sae_hakatacity.gui.channelButton", sum), COL_W - 10);
        modeButton.displayString = StatCollector.translateToLocal(continuous
                ? "sae_hakatacity.gui.modeContinuousShort" : "sae_hakatacity.gui.modeOnceShort");
        voiceButton.displayString = StatCollector.translateToLocal(male
                ? "sae_hakatacity.gui.voiceMale" : "sae_hakatacity.gui.voiceFemale");
        pasteButton.enabled = clipParts != null;
    }

    // ---------------------------------------------------------------- 部品一覧（右側）

    private List<AnnounceCatalog.Sheet> sheets() {
        return AnnounceCatalog.sheets();
    }

    private List<AnnounceCatalog.Row> visibleRows() {
        List<AnnounceCatalog.Sheet> all = sheets();
        if (all.isEmpty()) {
            return Collections.emptyList();
        }
        List<AnnounceCatalog.Row> rows = new ArrayList<AnnounceCatalog.Row>();
        String q = search.trim().toLowerCase();
        for (AnnounceCatalog.Row row : all.get(sheet).rows) {
            if (q.isEmpty() || row.label().toLowerCase().contains(q) || row.name(male).toLowerCase().contains(q)) {
                rows.add(row);
            }
        }
        return rows;
    }

    private String selectedCatalogName() {
        List<AnnounceCatalog.Row> rows = visibleRows();
        if (catCursor < 0 || catCursor >= rows.size()) {
            return null;
        }
        String n = rows.get(catCursor).name(male);
        return AnnounceIndex.exists(n) ? n : null;
    }

    // ---------------------------------------------------------------- 操作

    private void storeName() {
        names[pattern] = nameField.getText();
    }

    private void switchPattern(int delta) {
        storeName();
        pattern = (pattern + delta + AnnounceIndex.PATTERNS) % AnnounceIndex.PATTERNS;
        nameField.setText(names[pattern]);
        partCursor = -1;
        partScroll = 0;
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        List<String> parts = patterns[pattern];
        switch (button.id) {
            case ID_PREV_PAT:
                switchPattern(-1);
                break;
            case ID_NEXT_PAT:
                switchPattern(1);
                break;
            case ID_CHANNEL:
                storeName();
                search = searchField.getText();
                mc.displayGuiScreen(new GuiChannelSelect(this, channelList, channels, new GuiChannelSelect.Callback() {
                    @Override
                    public void done(ChannelSelection selection) {
                        channels = selection;
                    }
                }));
                return;
            case ID_MODE:
                continuous = !continuous;
                break;
            case ID_COPY:
                storeName();
                clipName = names[pattern];
                clipParts = new ArrayList<String>(parts);
                break;
            case ID_PASTE:
                if (clipParts != null) {
                    names[pattern] = clipName;
                    nameField.setText(clipName);
                    parts.clear();
                    parts.addAll(clipParts);
                    partCursor = -1;
                }
                break;
            case ID_PREV_SHEET:
            case ID_NEXT_SHEET:
                if (!sheets().isEmpty()) {
                    int n = sheets().size();
                    sheet = (sheet + (button.id == ID_NEXT_SHEET ? 1 : n - 1)) % n;
                    catCursor = -1;
                    catScroll = 0;
                }
                break;
            case ID_VOICE:
                male = !male;
                break;
            case ID_UP:
                if (partCursor > 0 && partCursor < parts.size()) {
                    Collections.swap(parts, partCursor, partCursor - 1);
                    partCursor--;
                }
                break;
            case ID_DOWN:
                if (partCursor >= 0 && partCursor < parts.size() - 1) {
                    Collections.swap(parts, partCursor, partCursor + 1);
                    partCursor++;
                }
                break;
            case ID_DELETE:
                if (partCursor >= 0 && partCursor < parts.size()) {
                    parts.remove(partCursor);
                    partCursor = Math.min(partCursor, parts.size() - 1);
                }
                break;
            case ID_PLAY_ALL:
                RemoteVoice.preview(parts);
                break;
            case ID_PREVIEW: {
                String n = selectedCatalogName();
                if (n != null) {
                    RemoteVoice.preview(Collections.singletonList(n));
                }
                break;
            }
            case ID_ADD: {
                String n = selectedCatalogName();
                if (n != null && parts.size() < AnnounceIndex.MAX_PARTS) {
                    parts.add(n);
                    partCursor = parts.size() - 1;
                    partScroll = Math.max(0, parts.size() - ROWS);
                }
                break;
            }
            case ID_SAVE:
                save();
                return;
            case ID_CANCEL:
                mc.displayGuiScreen(null);
                return;
            default:
                break;
        }
        updateLabels();
    }

    private void save() {
        storeName();
        NBTTagCompound nbt = new NBTTagCompound();
        NBTTagList list = new NBTTagList();
        for (int i = 0; i < AnnounceIndex.PATTERNS; i++) {
            NBTTagCompound p = new NBTTagCompound();
            p.setString("Name", names[i]);
            NBTTagList parts = new NBTTagList();
            for (String s : patterns[i]) {
                parts.appendTag(new NBTTagString(s));
            }
            p.setTag("Parts", parts);
            list.appendTag(p);
        }
        nbt.setTag("Patterns", list);
        channels.writeTo(nbt);
        nbt.setBoolean("Continuous", continuous);
        HakataNetwork.CHANNEL.sendToServer(new MsgRemoteSettings(x, y, z, nbt));
        mc.displayGuiScreen(null);
    }

    @Override
    public void updateScreen() {
        nameField.updateCursorCounter();
        searchField.updateCursorCounter();
        if (!searchField.getText().equals(search)) {
            search = searchField.getText();
            catCursor = -1;
            catScroll = 0;
        }
        if (mc.thePlayer == null || mc.thePlayer.getDistanceSq(x + 0.5D, y + 0.5D, z + 0.5D) > 16.0D * 16.0D) {
            mc.displayGuiScreen(null);
        }
    }

    @Override
    protected void keyTyped(char c, int key) {
        if (key == Keyboard.KEY_ESCAPE) {
            super.keyTyped(c, key);
            return;
        }
        if (nameField.textboxKeyTyped(c, key) || searchField.textboxKeyTyped(c, key)) {
            return;
        }
        super.keyTyped(c, key);
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int button) {
        super.mouseClicked(mouseX, mouseY, button);
        nameField.mouseClicked(mouseX, mouseY, button);
        searchField.mouseClicked(mouseX, mouseY, button);
        if (button != 0) {
            return;
        }
        int ly = listY();
        if (mouseY < ly || mouseY >= ly + ROWS * ROW_H) {
            return;
        }
        int row = (mouseY - ly) / ROW_H;
        if (mouseX >= leftX() && mouseX < leftX() + COL_W) {
            int idx = partScroll + row;
            if (idx < patterns[pattern].size()) {
                partCursor = idx;
            }
        } else if (mouseX >= rightX() && mouseX < rightX() + COL_W) {
            int idx = catScroll + row;
            if (idx < visibleRows().size()) {
                catCursor = idx;
            }
        }
    }

    @Override
    public void handleMouseInput() {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel == 0) {
            return;
        }
        int mx = Mouse.getEventX() * width / mc.displayWidth;
        int d = wheel > 0 ? -1 : 1;
        if (mx >= rightX()) {
            int max = Math.max(0, visibleRows().size() - ROWS);
            catScroll = Math.max(0, Math.min(max, catScroll + d));
        } else {
            int max = Math.max(0, patterns[pattern].size() - ROWS);
            partScroll = Math.max(0, Math.min(max, partScroll + d));
        }
    }

    // ---------------------------------------------------------------- 表示

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawDefaultBackground();
        int l = leftX(), r = rightX(), oy = oy(), ly = listY();
        List<String> parts = patterns[pattern];

        // パターン番号
        drawCenteredString(fontRendererObj, String.valueOf(pattern + 1), l + 33, oy + 6,
                parts.isEmpty() ? 0x808080 : 0xFFFF60);
        nameField.drawTextBox();

        // シート名
        List<AnnounceCatalog.Row> rows = visibleRows();
        String sheetName = (sheets().isEmpty() ? "" : sheets().get(sheet).name) + " (" + rows.size() + ")";
        drawCenteredString(fontRendererObj, fontRendererObj.trimStringToWidth(sheetName, 180),
                r + COL_W / 2, oy + 30, 0xFFFFFF);

        // 左：パターンの部品
        drawString(fontRendererObj, StatCollector.translateToLocalFormatted("sae_hakatacity.gui.patternParts",
                pattern + 1, parts.size(), AnnounceIndex.MAX_PARTS,
                String.format("%.1f", AnnounceIndex.totalMs(parts) / 1000.0D)), l, oy + 54, 0xA0A0A0);
        drawRect(l, ly, l + COL_W, ly + ROWS * ROW_H, 0x80000000);
        for (int row = 0; row < ROWS; row++) {
            int idx = partScroll + row;
            if (idx >= parts.size()) {
                break;
            }
            int yy = ly + row * ROW_H;
            if (idx == partCursor) {
                drawRect(l, yy, l + COL_W, yy + ROW_H, 0x80406080);
            }
            String n = parts.get(idx);
            int color = AnnounceIndex.exists(n) ? 0xE0E0E0 : 0xFF6060;
            drawString(fontRendererObj, fontRendererObj.trimStringToWidth((idx + 1) + ". "
                    + AnnounceCatalog.describe(n), COL_W - 6), l + 3, yy + 2, color);
        }

        // 右：部品一覧
        searchField.drawTextBox();
        if (searchField.getText().isEmpty() && !searchField.isFocused()) {
            drawString(fontRendererObj, StatCollector.translateToLocal("sae_hakatacity.gui.searchHint"),
                    r + 4, oy + 54, 0x606060);
        }
        drawRect(r, ly, r + COL_W, ly + ROWS * ROW_H, 0x80000000);
        for (int row = 0; row < ROWS; row++) {
            int idx = catScroll + row;
            if (idx >= rows.size()) {
                break;
            }
            int yy = ly + row * ROW_H;
            if (idx == catCursor) {
                drawRect(r, yy, r + COL_W, yy + ROW_H, 0x80406080);
            }
            AnnounceCatalog.Row item = rows.get(idx);
            boolean ok = AnnounceIndex.exists(item.name(male));
            drawString(fontRendererObj, fontRendererObj.trimStringToWidth(item.label(), COL_W - 6), r + 3, yy + 2,
                    ok ? 0xE0E0E0 : 0x606060);
        }

        drawCenteredString(fontRendererObj, StatCollector.translateToLocal("sae_hakatacity.gui.remoteHint2"),
                width / 2, ly + ROWS * ROW_H + 58, 0x808080);
        super.drawScreen(mouseX, mouseY, partialTicks);
    }

    @Override
    public void onGuiClosed() {
        Keyboard.enableRepeatEvents(false);
        RemoteVoice.stopPreview();
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }
}
