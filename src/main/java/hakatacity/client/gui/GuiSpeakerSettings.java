package hakatacity.client.gui;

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
 * 開いている間は、このスピーカーの範囲を枠線で表示する（RangeRenderer）。
 */
public class GuiSpeakerSettings extends GuiScreen {

    private static final int ID_SAVE = 0;
    private static final int ID_CANCEL = 1;

    public final int x, y, z;

    private GuiTextField channelField;
    private GuiTextField fieldX, fieldY, fieldZ;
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
        int wy = TileEntityStationSpeaker.DEFAULT_WIDTH_Y;
        int wz = TileEntityStationSpeaker.DEFAULT_WIDTH_XZ;
        TileEntity te = mc.theWorld != null ? mc.theWorld.getTileEntity(x, y, z) : null;
        if (te instanceof TileEntityStationSpeaker) {
            TileEntityStationSpeaker sp = (TileEntityStationSpeaker) te;
            ch = sp.getChannel();
            wx = sp.getWidthX();
            wy = sp.getWidthY();
            wz = sp.getWidthZ();
        }
        // 画面を作り直したとき（ウィンドウの大きさを変えたとき）は入力中の値を残す
        if (channelField != null) {
            ch = channelField.getText();
        }
        String sx = fieldX != null ? fieldX.getText() : String.valueOf(wx);
        String sy = fieldY != null ? fieldY.getText() : String.valueOf(wy);
        String sz = fieldZ != null ? fieldZ.getText() : String.valueOf(wz);

        int cx = width / 2;
        int top = height / 2 - 60;
        channelField = new GuiTextField(fontRendererObj, cx - 100, top + 20, 200, 20);
        channelField.setMaxStringLength(TileEntityStationSpeaker.MAX_CHANNEL_LENGTH);
        channelField.setText(ch);
        channelField.setFocused(true);
        fieldX = numberField(cx - 100, top + 62, sx);
        fieldY = numberField(cx - 30, top + 62, sy);
        fieldZ = numberField(cx + 40, top + 62, sz);

        buttonList.clear();
        buttonList.add(new GuiButton(ID_SAVE, cx - 102, top + 100, 100, 20,
                StatCollector.translateToLocal("sae_hakatacity.gui.save")));
        buttonList.add(new GuiButton(ID_CANCEL, cx + 2, top + 100, 100, 20,
                StatCollector.translateToLocal("gui.cancel")));
    }

    private GuiTextField numberField(int left, int top, String text) {
        GuiTextField f = new GuiTextField(fontRendererObj, left, top, 60, 20);
        f.setMaxStringLength(4);
        f.setText(text);
        return f;
    }

    @Override
    public void updateScreen() {
        channelField.updateCursorCounter();
        fieldX.updateCursorCounter();
        fieldY.updateCursorCounter();
        fieldZ.updateCursorCounter();
        if (mc.thePlayer == null || mc.thePlayer.getDistanceSq(x + 0.5D, y + 0.5D, z + 0.5D) > 16.0D * 16.0D) {
            mc.displayGuiScreen(null);
        }
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        if (button.id == ID_SAVE) {
            save();
        } else if (button.id == ID_CANCEL) {
            mc.displayGuiScreen(null);
        }
    }

    private void save() {
        int wx, wy, wz;
        try {
            wx = Integer.parseInt(fieldX.getText().trim());
            wy = Integer.parseInt(fieldY.getText().trim());
            wz = Integer.parseInt(fieldZ.getText().trim());
        } catch (NumberFormatException e) {
            error = "sae_hakatacity.gui.badNumber";
            return;
        }
        if (wx < 1 || wy < 1 || wz < 1) {
            error = "sae_hakatacity.gui.badNumber";
            return;
        }
        HakataNetwork.CHANNEL.sendToServer(new MsgSpeakerSettings(x, y, z,
                TileEntityStationSpeaker.cleanChannel(channelField.getText()), wx, wy, wz));
        mc.displayGuiScreen(null);
    }

    @Override
    protected void keyTyped(char c, int key) {
        if (key == Keyboard.KEY_ESCAPE) {
            super.keyTyped(c, key);
            return;
        }
        if (key == Keyboard.KEY_TAB) {
            GuiTextField[] order = {channelField, fieldX, fieldY, fieldZ};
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
        for (GuiTextField f : new GuiTextField[] {fieldX, fieldY, fieldZ}) {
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
        fieldY.mouseClicked(mouseX, mouseY, button);
        fieldZ.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawDefaultBackground();
        int cx = width / 2;
        int top = height / 2 - 60;
        drawCenteredString(fontRendererObj, StatCollector.translateToLocal("sae_hakatacity.gui.speakerTitle"),
                cx, top - 6, 0xFFFFFF);
        drawString(fontRendererObj, StatCollector.translateToLocal("sae_hakatacity.gui.channelName"),
                cx - 100, top + 9, 0xA0A0A0);
        drawString(fontRendererObj, StatCollector.translateToLocal("sae_hakatacity.gui.range"),
                cx - 100, top + 46, 0xA0A0A0);
        drawString(fontRendererObj, "X", cx - 100 + 62, top + 68, 0xA0A0A0);
        drawString(fontRendererObj, "Y", cx - 30 + 62, top + 68, 0xA0A0A0);
        drawString(fontRendererObj, "Z", cx + 40 + 62, top + 68, 0xA0A0A0);
        channelField.drawTextBox();
        fieldX.drawTextBox();
        fieldY.drawTextBox();
        fieldZ.drawTextBox();
        if (error != null) {
            drawCenteredString(fontRendererObj, StatCollector.translateToLocal(error), cx, top + 87, 0xFF6060);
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
