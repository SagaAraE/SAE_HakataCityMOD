package hakatacity.client.gui;

import hakatacity.broadcast.station.ChannelSelection;
import hakatacity.network.HakataNetwork;
import hakatacity.network.MsgChannelListReq;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.util.StatCollector;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

import java.util.ArrayList;
import java.util.List;

/**
 * チャンネル選択画面（駅マイク・遠隔放送ブロック共通）。チャンネルは名前順。
 *  ・単独モード：▲▼ボタン（↑↓キー・ホイールでも可）や一覧のクリックで1つ選ぶ
 *  ・複数モード：一覧の各行のチェックをクリック（スペースキーでも可）で付け外し。全選択／全解除
 * モードを切り替えても、それぞれの選択は覚えておく。「決定」で呼び出し元に返す。
 */
public class GuiChannelSelect extends GuiScreen {

    /** 決定したときに呼ばれる */
    public interface Callback {
        void done(ChannelSelection selection);
    }

    private static final int ID_UP = 0;
    private static final int ID_DOWN = 1;
    private static final int ID_OK = 2;
    private static final int ID_CANCEL = 3;
    private static final int ID_MODE = 4;
    private static final int ID_ALL = 5;
    private static final int ID_NONE = 6;

    private static final int ROWS = 9;
    private static final int ROW_H = 12;

    /** サーバーから届いた一覧（届くまでは null） */
    private static volatile List<String> received;

    private final GuiScreen parent;
    private final Callback callback;
    private final ChannelSelection sel;
    private List<String> channels;
    private int cursor;
    private boolean requested;

    private GuiButton modeButton, allButton, noneButton;

    /**
     * @param parent   閉じたら戻る画面（null なら閉じる）
     * @param list     チャンネル一覧（null ならサーバーに問い合わせる）
     * @param initial  今の選び方
     */
    public GuiChannelSelect(GuiScreen parent, List<String> list, ChannelSelection initial, Callback callback) {
        this.parent = parent;
        this.callback = callback;
        this.sel = new ChannelSelection();
        this.sel.multi = initial.multi;
        this.sel.single = initial.single;
        this.sel.list.addAll(initial.list);
        if (list != null) {
            setChannels(list);
        }
    }

    public static void receive(List<String> list) {
        received = list;
    }

    private void setChannels(List<String> list) {
        channels = new ArrayList<String>(list);
        // 一覧に無い（スピーカーが無くなった）チャンネルも、選んでいれば残して表示する
        if (!sel.single.isEmpty() && !channels.contains(sel.single)) {
            channels.add(0, sel.single);
        }
        for (String s : sel.list) {
            if (!channels.contains(s)) {
                channels.add(s);
            }
        }
        cursor = Math.max(0, channels.indexOf(sel.single));
    }

    private int top() {
        return height / 2 - 100;
    }

    private int listTop() {
        return top() + 38;
    }

    @Override
    public void initGui() {
        if (channels == null && !requested) {
            requested = true;
            received = null;
            HakataNetwork.CHANNEL.sendToServer(new MsgChannelListReq());
        }
        int cx = width / 2;
        int lt = listTop();
        int bottom = lt + ROWS * ROW_H;
        buttonList.clear();
        modeButton = new GuiButton(ID_MODE, cx - 100, top() + 12, 200, 20, "");
        buttonList.add(modeButton);
        buttonList.add(new GuiButton(ID_UP, cx + 104, lt, 20, 20, "▲"));
        buttonList.add(new GuiButton(ID_DOWN, cx + 104, bottom - 20, 20, 20, "▼"));
        allButton = new GuiButton(ID_ALL, cx - 100, bottom + 14, 98, 20,
                StatCollector.translateToLocal("sae_hakatacity.gui.selectAll"));
        noneButton = new GuiButton(ID_NONE, cx + 2, bottom + 14, 98, 20,
                StatCollector.translateToLocal("sae_hakatacity.gui.selectNone"));
        buttonList.add(allButton);
        buttonList.add(noneButton);
        buttonList.add(new GuiButton(ID_OK, cx - 100, bottom + 38, 98, 20,
                StatCollector.translateToLocal("sae_hakatacity.gui.decide")));
        buttonList.add(new GuiButton(ID_CANCEL, cx + 2, bottom + 38, 98, 20,
                StatCollector.translateToLocal("gui.cancel")));
        updateButtons();
    }

    private void updateButtons() {
        modeButton.displayString = StatCollector.translateToLocal(sel.multi
                ? "sae_hakatacity.gui.channelModeMulti" : "sae_hakatacity.gui.channelModeSingle");
        allButton.visible = sel.multi;
        noneButton.visible = sel.multi;
    }

    @Override
    public void updateScreen() {
        List<String> r = received;
        if (channels == null && r != null) {
            setChannels(r);
        }
    }

    private void move(int delta) {
        if (channels == null || channels.isEmpty()) {
            return;
        }
        cursor = (cursor + delta + channels.size()) % channels.size();
        if (!sel.multi) {
            sel.single = channels.get(cursor);
        }
    }

    private void toggle(int idx) {
        String ch = channels.get(idx);
        if (sel.list.contains(ch)) {
            sel.list.remove(ch);
        } else if (sel.list.size() < ChannelSelection.MAX_MULTI) {
            sel.list.add(ch);
        }
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        if (button.id == ID_UP) {
            move(-1);
        } else if (button.id == ID_DOWN) {
            move(1);
        } else if (button.id == ID_MODE) {
            sel.multi = !sel.multi;
            updateButtons();
        } else if (button.id == ID_ALL && channels != null) {
            sel.list.clear();
            for (String ch : channels) {
                if (sel.list.size() < ChannelSelection.MAX_MULTI) {
                    sel.list.add(ch);
                }
            }
        } else if (button.id == ID_NONE) {
            sel.list.clear();
        } else if (button.id == ID_OK) {
            if (!sel.multi && sel.single.isEmpty() && channels != null && !channels.isEmpty()) {
                sel.single = channels.get(cursor);
            }
            callback.done(sel);
            mc.displayGuiScreen(parent);
        } else if (button.id == ID_CANCEL) {
            mc.displayGuiScreen(parent);
        }
    }

    @Override
    protected void keyTyped(char c, int key) {
        if (key == Keyboard.KEY_UP) {
            move(-1);
        } else if (key == Keyboard.KEY_DOWN) {
            move(1);
        } else if (key == Keyboard.KEY_SPACE && sel.multi && channels != null && !channels.isEmpty()) {
            toggle(cursor);
        } else if (key == Keyboard.KEY_RETURN || key == Keyboard.KEY_NUMPADENTER) {
            actionPerformed(new GuiButton(ID_OK, 0, 0, ""));
        } else if (key == Keyboard.KEY_ESCAPE) {
            mc.displayGuiScreen(parent);
        } else {
            super.keyTyped(c, key);
        }
    }

    @Override
    public void handleMouseInput() {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel > 0) {
            move(-1);
        } else if (wheel < 0) {
            move(1);
        }
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int button) {
        super.mouseClicked(mouseX, mouseY, button);
        if (button != 0 || channels == null || channels.isEmpty()) {
            return;
        }
        int cx = width / 2;
        int lt = listTop();
        if (mouseX < cx - 100 || mouseX > cx + 100 || mouseY < lt || mouseY >= lt + ROWS * ROW_H) {
            return;
        }
        int idx = cursor + (mouseY - lt) / ROW_H - ROWS / 2;
        if (idx >= 0 && idx < channels.size()) {
            cursor = idx;
            if (sel.multi) {
                toggle(idx);
            } else {
                sel.single = channels.get(idx);
            }
        }
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawDefaultBackground();
        int cx = width / 2;
        int lt = listTop();
        drawCenteredString(fontRendererObj, StatCollector.translateToLocal("sae_hakatacity.gui.channelTitle"),
                cx, top(), 0xFFFFFF);
        drawRect(cx - 100, lt, cx + 100, lt + ROWS * ROW_H, 0x80000000);
        if (channels == null) {
            drawCenteredString(fontRendererObj, StatCollector.translateToLocal("sae_hakatacity.gui.loading"),
                    cx, lt + ROWS * ROW_H / 2 - 4, 0xA0A0A0);
        } else if (channels.isEmpty()) {
            drawCenteredString(fontRendererObj, StatCollector.translateToLocal("sae_hakatacity.gui.noChannels"),
                    cx, lt + ROWS * ROW_H / 2 - 4, 0xA0A0A0);
        } else {
            for (int row = 0; row < ROWS; row++) {
                int idx = cursor + row - ROWS / 2;
                if (idx < 0 || idx >= channels.size()) {
                    continue;
                }
                int y = lt + row * ROW_H;
                String ch = channels.get(idx);
                boolean chosen = sel.multi ? sel.list.contains(ch) : ch.equals(sel.single);
                if (idx == cursor) {
                    drawRect(cx - 100, y, cx + 100, y + ROW_H, 0x80406080);
                }
                String label = (sel.multi ? (chosen ? "☑ " : "☐ ") : "") + ch;
                drawCenteredString(fontRendererObj, fontRendererObj.trimStringToWidth(label, 190),
                        cx, y + 2, chosen ? 0xFFFF60 : 0xE0E0E0);
            }
            String count = sel.multi
                    ? StatCollector.translateToLocalFormatted("sae_hakatacity.gui.selectedCount", sel.list.size())
                    : (cursor + 1) + " / " + channels.size();
            drawCenteredString(fontRendererObj, count, cx, lt + ROWS * ROW_H + 3, 0x808080);
        }
        super.drawScreen(mouseX, mouseY, partialTicks);
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }
}
