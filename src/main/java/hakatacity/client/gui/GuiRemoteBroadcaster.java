package hakatacity.client.gui;

import hakatacity.broadcast.remote.RemoteClips;
import hakatacity.network.HakataNetwork;
import hakatacity.network.MsgOpenRemoteGui;
import hakatacity.network.MsgRemoteSettings;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.util.StatCollector;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

import java.util.ArrayList;
import java.util.List;

/**
 * 遠隔放送ブロックの設定画面（OPのみ）。
 *  ・チャンネル … 駅マイクと同じ選び方（名前順の一覧、▲▼ボタン・↑↓キー・ホイール・クリック）
 *  ・音声 … ボタンで切り替え（内蔵チャイム、サーバーに置いた .wav）
 *  ・再生モード … 1回 / 連続
 */
public class GuiRemoteBroadcaster extends GuiScreen {

    private static final int ID_UP = 0;
    private static final int ID_DOWN = 1;
    private static final int ID_SOUND = 2;
    private static final int ID_MODE = 3;
    private static final int ID_SAVE = 4;
    private static final int ID_CANCEL = 5;

    private static final int ROWS = 5;
    private static final int ROW_H = 12;

    private final int x, y, z;
    private final List<String> channels;
    private final List<String> sounds;
    private int selected;
    private int soundIndex;
    private boolean continuous;

    private GuiButton soundButton;
    private GuiButton modeButton;

    public GuiRemoteBroadcaster(MsgOpenRemoteGui m) {
        this.x = m.x;
        this.y = m.y;
        this.z = m.z;
        this.channels = new ArrayList<String>(m.channels);
        if (!m.channel.isEmpty() && !this.channels.contains(m.channel)) {
            this.channels.add(0, m.channel); // スピーカーの無いチャンネルでも、今の設定は残す
        }
        this.selected = Math.max(0, this.channels.indexOf(m.channel));
        this.sounds = new ArrayList<String>(m.sounds);
        if (this.sounds.isEmpty()) {
            this.sounds.add(RemoteClips.CHIME);
        }
        this.soundIndex = Math.max(0, this.sounds.indexOf(m.sound));
        this.continuous = m.continuous;
    }

    private int listTop() {
        return height / 2 - 70;
    }

    @Override
    public void initGui() {
        int cx = width / 2;
        int top = listTop();
        int bottom = top + ROWS * ROW_H;
        buttonList.clear();
        buttonList.add(new GuiButton(ID_UP, cx + 104, top, 20, 20, "▲"));
        buttonList.add(new GuiButton(ID_DOWN, cx + 104, bottom - 20, 20, 20, "▼"));
        soundButton = new GuiButton(ID_SOUND, cx - 100, bottom + 16, 200, 20, "");
        modeButton = new GuiButton(ID_MODE, cx - 100, bottom + 40, 200, 20, "");
        buttonList.add(soundButton);
        buttonList.add(modeButton);
        buttonList.add(new GuiButton(ID_SAVE, cx - 102, bottom + 74, 100, 20,
                StatCollector.translateToLocal("sae_hakatacity.gui.save")));
        buttonList.add(new GuiButton(ID_CANCEL, cx + 2, bottom + 74, 100, 20,
                StatCollector.translateToLocal("gui.cancel")));
        updateLabels();
    }

    private void updateLabels() {
        String s = sounds.get(soundIndex);
        String name = RemoteClips.CHIME.equals(s) ? StatCollector.translateToLocal("sae_hakatacity.gui.chime") : s;
        soundButton.displayString = StatCollector.translateToLocalFormatted("sae_hakatacity.gui.sound",
                fontRendererObj.trimStringToWidth(name, 150));
        modeButton.displayString = StatCollector.translateToLocal(continuous
                ? "sae_hakatacity.gui.modeContinuous" : "sae_hakatacity.gui.modeOnce");
    }

    private void move(int delta) {
        if (!channels.isEmpty()) {
            selected = (selected + delta + channels.size()) % channels.size();
        }
    }

    @Override
    public void updateScreen() {
        if (mc.thePlayer == null || mc.thePlayer.getDistanceSq(x + 0.5D, y + 0.5D, z + 0.5D) > 16.0D * 16.0D) {
            mc.displayGuiScreen(null);
        }
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        if (button.id == ID_UP) {
            move(-1);
        } else if (button.id == ID_DOWN) {
            move(1);
        } else if (button.id == ID_SOUND) {
            soundIndex = (soundIndex + 1) % sounds.size();
            updateLabels();
        } else if (button.id == ID_MODE) {
            continuous = !continuous;
            updateLabels();
        } else if (button.id == ID_SAVE) {
            save();
        } else if (button.id == ID_CANCEL) {
            mc.displayGuiScreen(null);
        }
    }

    private void save() {
        String ch = channels.isEmpty() ? "" : channels.get(selected);
        HakataNetwork.CHANNEL.sendToServer(new MsgRemoteSettings(x, y, z, ch, sounds.get(soundIndex), continuous));
        mc.displayGuiScreen(null);
    }

    @Override
    protected void keyTyped(char c, int key) {
        if (key == Keyboard.KEY_UP) {
            move(-1);
        } else if (key == Keyboard.KEY_DOWN) {
            move(1);
        } else if (key == Keyboard.KEY_RETURN || key == Keyboard.KEY_NUMPADENTER) {
            save();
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
        if (button != 0 || channels.isEmpty()) {
            return;
        }
        int cx = width / 2;
        int top = listTop();
        if (mouseX < cx - 100 || mouseX > cx + 100 || mouseY < top || mouseY >= top + ROWS * ROW_H) {
            return;
        }
        int idx = selected + (mouseY - top) / ROW_H - ROWS / 2;
        if (idx >= 0 && idx < channels.size()) {
            selected = idx;
        }
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawDefaultBackground();
        int cx = width / 2;
        int top = listTop();
        drawCenteredString(fontRendererObj, StatCollector.translateToLocal("sae_hakatacity.gui.remoteTitle"),
                cx, top - 28, 0xFFFFFF);
        drawString(fontRendererObj, StatCollector.translateToLocal("sae_hakatacity.gui.channelName"),
                cx - 100, top - 12, 0xA0A0A0);
        drawRect(cx - 100, top, cx + 100, top + ROWS * ROW_H, 0x80000000);
        if (channels.isEmpty()) {
            drawCenteredString(fontRendererObj, StatCollector.translateToLocal("sae_hakatacity.gui.noChannels"),
                    cx, top + ROWS * ROW_H / 2 - 4, 0xA0A0A0);
        } else {
            for (int row = 0; row < ROWS; row++) {
                int idx = selected + row - ROWS / 2;
                if (idx < 0 || idx >= channels.size()) {
                    continue;
                }
                int yy = top + row * ROW_H;
                boolean sel = idx == selected;
                if (sel) {
                    drawRect(cx - 100, yy, cx + 100, yy + ROW_H, 0x80406080);
                }
                drawCenteredString(fontRendererObj, fontRendererObj.trimStringToWidth(channels.get(idx), 190),
                        cx, yy + 2, sel ? 0xFFFF60 : 0xE0E0E0);
            }
            drawCenteredString(fontRendererObj, (selected + 1) + " / " + channels.size(),
                    cx, top + ROWS * ROW_H + 3, 0x808080);
        }
        drawCenteredString(fontRendererObj, StatCollector.translateToLocal("sae_hakatacity.gui.remoteHint"),
                cx, top + ROWS * ROW_H + 64, 0x808080);
        super.drawScreen(mouseX, mouseY, partialTicks);
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }
}
