package hakatacity.client.gui;

import hakatacity.broadcast.remote.RemoteClips;
import hakatacity.broadcast.station.TileEntityStationSpeaker;
import hakatacity.network.HakataNetwork;
import hakatacity.network.MsgOpenRemoteGui;
import hakatacity.network.MsgRemoteSettings;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.util.StatCollector;
import org.lwjgl.input.Keyboard;

import java.util.ArrayList;
import java.util.List;

/** 遠隔放送ブロックの設定画面（OPのみ）。流すチャンネルと音声を選ぶ。 */
public class GuiRemoteBroadcaster extends GuiScreen {

    private static final int ID_SOUND = 0;
    private static final int ID_SAVE = 1;
    private static final int ID_CANCEL = 2;

    private final int x, y, z;
    private final String initialChannel;
    private final List<String> sounds;
    private int soundIndex;

    private GuiTextField channelField;
    private GuiButton soundButton;

    public GuiRemoteBroadcaster(MsgOpenRemoteGui m) {
        this.x = m.x;
        this.y = m.y;
        this.z = m.z;
        this.initialChannel = m.channel;
        this.sounds = m.sounds.isEmpty() ? new ArrayList<String>() : m.sounds;
        if (this.sounds.isEmpty()) {
            this.sounds.add(RemoteClips.CHIME);
        }
        this.soundIndex = Math.max(0, this.sounds.indexOf(m.sound));
    }

    @Override
    public void initGui() {
        Keyboard.enableRepeatEvents(true);
        String ch = channelField != null ? channelField.getText() : initialChannel;
        int cx = width / 2;
        int top = height / 2 - 50;
        channelField = new GuiTextField(fontRendererObj, cx - 100, top + 20, 200, 20);
        channelField.setMaxStringLength(TileEntityStationSpeaker.MAX_CHANNEL_LENGTH);
        channelField.setText(ch);
        channelField.setFocused(true);
        buttonList.clear();
        soundButton = new GuiButton(ID_SOUND, cx - 100, top + 50, 200, 20, "");
        buttonList.add(soundButton);
        updateSoundLabel();
        buttonList.add(new GuiButton(ID_SAVE, cx - 102, top + 84, 100, 20,
                StatCollector.translateToLocal("sae_hakatacity.gui.save")));
        buttonList.add(new GuiButton(ID_CANCEL, cx + 2, top + 84, 100, 20,
                StatCollector.translateToLocal("gui.cancel")));
    }

    private void updateSoundLabel() {
        String s = sounds.get(soundIndex);
        String name = RemoteClips.CHIME.equals(s) ? StatCollector.translateToLocal("sae_hakatacity.gui.chime") : s;
        soundButton.displayString = StatCollector.translateToLocalFormatted("sae_hakatacity.gui.sound",
                fontRendererObj.trimStringToWidth(name, 150));
    }

    @Override
    public void updateScreen() {
        channelField.updateCursorCounter();
        if (mc.thePlayer == null || mc.thePlayer.getDistanceSq(x + 0.5D, y + 0.5D, z + 0.5D) > 16.0D * 16.0D) {
            mc.displayGuiScreen(null);
        }
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        if (button.id == ID_SOUND) {
            soundIndex = (soundIndex + 1) % sounds.size();
            updateSoundLabel();
        } else if (button.id == ID_SAVE) {
            save();
        } else if (button.id == ID_CANCEL) {
            mc.displayGuiScreen(null);
        }
    }

    private void save() {
        HakataNetwork.CHANNEL.sendToServer(new MsgRemoteSettings(x, y, z,
                TileEntityStationSpeaker.cleanChannel(channelField.getText()), sounds.get(soundIndex)));
        mc.displayGuiScreen(null);
    }

    @Override
    protected void keyTyped(char c, int key) {
        if (key == Keyboard.KEY_RETURN || key == Keyboard.KEY_NUMPADENTER) {
            save();
            return;
        }
        if (key != Keyboard.KEY_ESCAPE && channelField.textboxKeyTyped(c, key)) {
            return;
        }
        super.keyTyped(c, key);
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int button) {
        super.mouseClicked(mouseX, mouseY, button);
        channelField.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawDefaultBackground();
        int cx = width / 2;
        int top = height / 2 - 50;
        drawCenteredString(fontRendererObj, StatCollector.translateToLocal("sae_hakatacity.gui.remoteTitle"),
                cx, top - 6, 0xFFFFFF);
        drawString(fontRendererObj, StatCollector.translateToLocal("sae_hakatacity.gui.channelName"),
                cx - 100, top + 9, 0xA0A0A0);
        channelField.drawTextBox();
        drawCenteredString(fontRendererObj, StatCollector.translateToLocal("sae_hakatacity.gui.remoteHint"),
                cx, top + 74, 0x808080);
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
