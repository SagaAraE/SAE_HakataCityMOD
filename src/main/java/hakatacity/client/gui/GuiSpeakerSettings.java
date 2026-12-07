package hakatacity.client.gui;

import hakatacity.broadcast.station.EchoMode;
import hakatacity.broadcast.station.TileEntityStationSpeaker;
import hakatacity.network.HakataNetwork;
import hakatacity.network.MsgSpeakerSettings;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.StatCollector;
import org.lwjgl.input.Keyboard;

/**
 * 放送スピーカーの設定画面（OPのみ）。チャンネル名と、範囲（ブロックを中心とした X・Y・Z の幅）を入力する。
 * エコーは「地下用・地上用・屋内用」をボタンで切り替える。
 * 「コピー」で今の入力内容を覚え（ゲームを閉じるまで）、別のスピーカーで「IDのみ」「範囲のみ」「エコーのみ」「ID/範囲」を貼り付けられる。
 * 開いている間は、このスピーカーの範囲を枠線で表示する。
 */
public class GuiSpeakerSettings extends GuiScreen {

    private static final int ID_SAVE = 0;
    private static final int ID_CANCEL = 1;
    private static final int ID_COPY = 2;
    private static final int ID_PASTE_ID = 3;
    private static final int ID_PASTE_RANGE = 4;
    private static final int ID_PASTE_ALL = 5;
    private static final int ID_ECHO = 6;
    private static final int ID_PASTE_ECHO = 7;

    /** コピーした設定（ゲームを閉じるまで覚えておく。null = まだコピーしていない） */
    private static String clipChannel;
    private static String clipX, clipUp, clipDown, clipZ;
    private static byte clipEcho;

    private GuiButton pasteId, pasteRange, pasteAll, pasteEcho;
    private GuiButton echoButton;
    /** 入力中のエコーの種類（画面を作り直したときも残す。-1 = まだ読み込んでいない） */
    private byte echo = -1;

    public final int x, y, z;

    private GuiTextField channelField;
    private GuiTextField fieldX, fieldUp, fieldDown, fieldZ;
    private String error;

    public GuiSpeakerSettings(int x, int y, int z) {
        this.x = x;
        this.y = y;
        this.z = z;
    }

    @Override
    public void initGui() {
        Keyboard.enableRepeatEvents(true);
        String ch = "";
        int wx = TileEntityStationSpeaker.DEFAULT_WIDTH_XZ;
        int up = TileEntityStationSpeaker.DEFAULT_UP;
        int down = TileEntityStationSpeaker.DEFAULT_DOWN;
        int wz = TileEntityStationSpeaker.DEFAULT_WIDTH_XZ;
        TileEntity te = mc.theWorld != null ? mc.theWorld.getTileEntity(x, y, z) : null;
        if (te instanceof TileEntityStationSpeaker) {
            TileEntityStationSpeaker sp = (TileEntityStationSpeaker) te;
            ch = sp.getChannel();
            wx = sp.getWidthX();
            up = sp.getUp();
            down = sp.getDown();
            wz = sp.getWidthZ();
            if (echo < 0) {
                echo = sp.getEcho();
            }
        }
        if (echo < 0) {
            echo = EchoMode.DEFAULT;
        }
        // 画面を作り直したとき（ウィンドウの大きさを変えたとき）は入力中の値を残す
        if (channelField != null) {
            ch = channelField.getText();
        }
        String sx = fieldX != null ? fieldX.getText() : String.valueOf(wx);
        String su = fieldUp != null ? fieldUp.getText() : String.valueOf(up);
        String sd = fieldDown != null ? fieldDown.getText() : String.valueOf(down);
        String sz = fieldZ != null ? fieldZ.getText() : String.valueOf(wz);

        int cx = width / 2;
        int top = height / 2 - 90;
        channelField = new GuiTextField(fontRendererObj, cx - 100, top + 20, 200, 20);
        channelField.setMaxStringLength(TileEntityStationSpeaker.MAX_CHANNEL_LENGTH);
        channelField.setText(ch);
        channelField.setFocused(true);
        fieldX = numberField(cx - 100, top + 62, sx);
        fieldUp = numberField(cx - 48, top + 62, su);
        fieldDown = numberField(cx + 4, top + 62, sd);
        fieldZ = numberField(cx + 56, top + 62, sz);

        buttonList.clear();
        echoButton = new GuiButton(ID_ECHO, cx - 100, top + 88, 200, 20, "");
        buttonList.add(echoButton);
        updateEchoLabel();
        // コピー / 貼り付け（IDのみ・範囲のみ・エコーのみ・ID/範囲）
        buttonList.add(new GuiButton(ID_COPY, cx - 137, top + 114, 90, 20,
                StatCollector.translateToLocal("sae_hakatacity.gui.copy")));
        pasteId = new GuiButton(ID_PASTE_ID, cx - 45, top + 114, 90, 20,
                StatCollector.translateToLocal("sae_hakatacity.gui.pasteId"));
        pasteRange = new GuiButton(ID_PASTE_RANGE, cx + 47, top + 114, 90, 20,
                StatCollector.translateToLocal("sae_hakatacity.gui.pasteRange"));
        pasteEcho = new GuiButton(ID_PASTE_ECHO, cx - 91, top + 136, 90, 20,
                StatCollector.translateToLocal("sae_hakatacity.gui.pasteEcho"));
        pasteAll = new GuiButton(ID_PASTE_ALL, cx + 1, top + 136, 90, 20,
                StatCollector.translateToLocal("sae_hakatacity.gui.pasteAll"));
        buttonList.add(pasteId);
        buttonList.add(pasteRange);
        buttonList.add(pasteEcho);
        buttonList.add(pasteAll);
        updatePasteButtons();
        buttonList.add(new GuiButton(ID_SAVE, cx - 102, top + 186, 100, 20,
                StatCollector.translateToLocal("sae_hakatacity.gui.save")));
        buttonList.add(new GuiButton(ID_CANCEL, cx + 2, top + 186, 100, 20,
                StatCollector.translateToLocal("gui.cancel")));
    }

    private void updateEchoLabel() {
        echoButton.displayString = StatCollector.translateToLocalFormatted("sae_hakatacity.gui.echo",
                StatCollector.translateToLocal(EchoMode.key(echo)));
    }

    private GuiTextField numberField(int left, int top, String text) {
        GuiTextField f = new GuiTextField(fontRendererObj, left, top, 36, 20);
        f.setMaxStringLength(4);
        f.setText(text);
        return f;
    }

    @Override
    public void updateScreen() {
        channelField.updateCursorCounter();
        fieldX.updateCursorCounter();
        fieldUp.updateCursorCounter();
        fieldDown.updateCursorCounter();
        fieldZ.updateCursorCounter();
        if (mc.thePlayer == null || mc.thePlayer.getDistanceSq(x + 0.5D, y + 0.5D, z + 0.5D) > 16.0D * 16.0D) {
            mc.displayGuiScreen(null);
        }
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        if (button.id == ID_COPY) {
            clipChannel = channelField.getText();
            clipX = fieldX.getText();
            clipUp = fieldUp.getText();
            clipDown = fieldDown.getText();
            clipZ = fieldZ.getText();
            clipEcho = echo;
            updatePasteButtons();
        } else if (button.id == ID_ECHO) {
            echo = EchoMode.next(echo);
            updateEchoLabel();
        } else if (button.id == ID_PASTE_ECHO) {
            if (clipChannel != null) {
                echo = clipEcho;
                updateEchoLabel();
            }
        } else if (button.id == ID_PASTE_ID || button.id == ID_PASTE_ALL) {
            if (clipChannel != null) {
                channelField.setText(clipChannel);
            }
            if (button.id == ID_PASTE_ALL) {
                pasteRange();
            }
        } else if (button.id == ID_PASTE_RANGE) {
            pasteRange();
        } else if (button.id == ID_SAVE) {
            save();
        } else if (button.id == ID_CANCEL) {
            mc.displayGuiScreen(null);
        }
    }

    private void pasteRange() {
        if (clipChannel != null) {
            fieldX.setText(clipX);
            fieldUp.setText(clipUp);
            fieldDown.setText(clipDown);
            fieldZ.setText(clipZ);
        }
    }

    private void updatePasteButtons() {
        boolean has = clipChannel != null;
        pasteId.enabled = has;
        pasteRange.enabled = has;
        pasteAll.enabled = has;
        pasteEcho.enabled = has;
    }

    private void save() {
        int wx, up, down, wz;
        try {
            wx = Integer.parseInt(fieldX.getText().trim());
            up = Integer.parseInt(fieldUp.getText().trim());
            down = Integer.parseInt(fieldDown.getText().trim());
            wz = Integer.parseInt(fieldZ.getText().trim());
        } catch (NumberFormatException e) {
            error = "sae_hakatacity.gui.badNumber";
            return;
        }
        if (wx < 1 || wz < 1 || up < 0 || down < 0) {
            error = "sae_hakatacity.gui.badNumber";
            return;
        }
        HakataNetwork.CHANNEL.sendToServer(new MsgSpeakerSettings(x, y, z,
                TileEntityStationSpeaker.cleanChannel(channelField.getText()), wx, up, down, wz, echo));
        mc.displayGuiScreen(null);
    }

    @Override
    protected void keyTyped(char c, int key) {
        if (key == Keyboard.KEY_ESCAPE) {
            super.keyTyped(c, key);
            return;
        }
        if (key == Keyboard.KEY_TAB) {
            GuiTextField[] order = {channelField, fieldX, fieldUp, fieldDown, fieldZ};
            int cur = 0;
            for (int i = 0; i < order.length; i++) {
                if (order[i].isFocused()) {
                    cur = i;
                }
            }
            for (GuiTextField f : order) {
                f.setFocused(false);
            }
            order[(cur + 1) % order.length].setFocused(true);
            return;
        }
        if (key == Keyboard.KEY_RETURN || key == Keyboard.KEY_NUMPADENTER) {
            save();
            return;
        }
        if (channelField.textboxKeyTyped(c, key)) {
            return;
        }
        for (GuiTextField f : new GuiTextField[] {fieldX, fieldUp, fieldDown, fieldZ}) {
            if (f.isFocused()) {
                // 数字と編集キーだけ受け付ける
                if (Character.isDigit(c) || c < 32 || key == Keyboard.KEY_BACK || key == Keyboard.KEY_DELETE
                        || key == Keyboard.KEY_LEFT || key == Keyboard.KEY_RIGHT) {
                    f.textboxKeyTyped(c, key);
                }
                return;
            }
        }
        super.keyTyped(c, key);
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int button) {
        super.mouseClicked(mouseX, mouseY, button);
        channelField.mouseClicked(mouseX, mouseY, button);
        fieldX.mouseClicked(mouseX, mouseY, button);
        fieldUp.mouseClicked(mouseX, mouseY, button);
        fieldDown.mouseClicked(mouseX, mouseY, button);
        fieldZ.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawDefaultBackground();
        int cx = width / 2;
        int top = height / 2 - 90;
        drawCenteredString(fontRendererObj, StatCollector.translateToLocal("sae_hakatacity.gui.speakerTitle"),
                cx, top - 6, 0xFFFFFF);
        drawString(fontRendererObj, StatCollector.translateToLocal("sae_hakatacity.gui.channelName"),
                cx - 100, top + 9, 0xA0A0A0);
        drawString(fontRendererObj, StatCollector.translateToLocal("sae_hakatacity.gui.range"),
                cx - 100, top + 46, 0xA0A0A0);
        drawString(fontRendererObj, "X", cx - 100 + 38, top + 68, 0xA0A0A0);
        drawString(fontRendererObj, StatCollector.translateToLocal("sae_hakatacity.gui.up"), cx - 48 + 38, top + 68, 0xA0A0A0);
        drawString(fontRendererObj, StatCollector.translateToLocal("sae_hakatacity.gui.down"), cx + 4 + 38, top + 68, 0xA0A0A0);
        drawString(fontRendererObj, "Z", cx + 56 + 38, top + 68, 0xA0A0A0);
        channelField.drawTextBox();
        fieldX.drawTextBox();
        fieldUp.drawTextBox();
        fieldDown.drawTextBox();
        fieldZ.drawTextBox();
        String clip = clipChannel == null ? StatCollector.translateToLocal("sae_hakatacity.gui.clipEmpty")
                : StatCollector.translateToLocalFormatted("sae_hakatacity.gui.clip",
                clipChannel.isEmpty() ? StatCollector.translateToLocal("sae_hakatacity.gui.none") : clipChannel,
                clipX, StatCollector.translateToLocalFormatted("sae_hakatacity.gui.upDown", clipUp, clipDown), clipZ,
                StatCollector.translateToLocal(EchoMode.key(clipEcho)));
        drawCenteredString(fontRendererObj, fontRendererObj.trimStringToWidth(clip, 280), cx, top + 161, 0x808080);
        if (error != null) {
            drawCenteredString(fontRendererObj, StatCollector.translateToLocal(error), cx, top + 173, 0xFF6060);
        }
        super.drawScreen(mouseX, mouseY, partialTicks);
    }

    @Override
    public void onGuiClosed() {
        Keyboard.enableRepeatEvents(false);
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }
}
