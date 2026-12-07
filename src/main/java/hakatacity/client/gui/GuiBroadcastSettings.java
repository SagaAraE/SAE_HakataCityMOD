package hakatacity.client.gui;

import hakatacity.client.ClientConfig;
import hakatacity.client.audio.ClientVoice;
import hakatacity.client.audio.MicCapture;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.util.StatCollector;

import java.util.ArrayList;
import java.util.List;

/**
 * 放送の設定画面（設定キーで開く）。
 *  ・マイク（入力デバイス）の選択 … ＜ ＞ で切り替え。先頭は「既定のデバイス」
 *  ・入力レベルメーター（画面を開いている間はマイクを開いて表示する）
 *  ・送信音量（0〜1000%）、車内放送の受信音量、駅放送の受信音量（0〜500%）
 *  ・ノイズの量（0〜100%）… 放送に足す、かすかなピー音と低いこもった環境音の大きさ
 *  ・マイクテスト … オンの間、自分の声を実際の放送と同じ音質で自分に聞かせる（送信音量も反映）
 * 閉じると設定ファイルに保存する。
 */
public class GuiBroadcastSettings extends GuiScreen {

    private static final int ID_PREV = 0;
    private static final int ID_NEXT = 1;
    private static final int ID_SEND = 2;
    private static final int ID_TRAIN = 3;
    private static final int ID_STATION = 4;
    private static final int ID_DONE = 5;
    private static final int ID_TEST = 6;
    private static final int ID_ENV = 7;
    private static final int ID_OUTSIDE = 8;
    private static final int ID_MIX = 9;
    private static final int ID_VOICE = 10;
    private static final int ID_GUARD = 11;

    private final List<String> devices = new ArrayList<String>();
    /** -1 = 既定のデバイス */
    private int deviceIndex = -1;

    private GuiPercentSlider sendSlider;
    private GuiPercentSlider trainSlider;
    private GuiPercentSlider stationSlider;
    private GuiPercentSlider envSlider;
    private GuiPercentSlider outsideSlider;

    private int meterY;
    private GuiButton testButton;
    private GuiButton mixButton;
    private GuiButton guardButton;
    private GuiPercentSlider voiceSlider;

    @Override
    public void initGui() {
        devices.clear();
        devices.addAll(MicCapture.listDevices());
        deviceIndex = devices.indexOf(ClientConfig.device);

        int cx = width / 2;
        int y = height / 2 - 105;
        buttonList.clear();
        buttonList.add(new GuiButton(ID_PREV, cx - 150, y + 20, 20, 20, "<"));
        buttonList.add(new GuiButton(ID_NEXT, cx + 130, y + 20, 20, 20, ">"));
        meterY = y + 48;
        // 2列：送信（左右）／ 受信（車内・駅）／ 受信（ボイスチャット）・ノイズ
        int l = cx - 150, r = cx + 2, w = 148;
        sendSlider = new GuiPercentSlider(ID_SEND, l, y + 72, w,
                StatCollector.translateToLocal("sae_hakatacity.gui.sendVolume"),
                ClientConfig.VOLUME_MIN, ClientConfig.SEND_VOLUME_MAX, 10, ClientConfig.sendVolume);
        outsideSlider = new GuiPercentSlider(ID_OUTSIDE, r, y + 72, w,
                StatCollector.translateToLocal("sae_hakatacity.gui.outsideSendVolume"),
                ClientConfig.VOLUME_MIN, ClientConfig.SEND_VOLUME_MAX, 10, ClientConfig.outsideSendVolume);
        trainSlider = new GuiPercentSlider(ID_TRAIN, l, y + 96, w,
                StatCollector.translateToLocal("sae_hakatacity.gui.trainVolume"),
                ClientConfig.VOLUME_MIN, ClientConfig.VOLUME_MAX, 5, ClientConfig.trainVolume);
        stationSlider = new GuiPercentSlider(ID_STATION, r, y + 96, w,
                StatCollector.translateToLocal("sae_hakatacity.gui.stationVolume"),
                ClientConfig.VOLUME_MIN, ClientConfig.VOLUME_MAX, 5, ClientConfig.stationVolume);
        voiceSlider = new GuiPercentSlider(ID_VOICE, l, y + 120, w,
                StatCollector.translateToLocal("sae_hakatacity.gui.voiceVolume"),
                ClientConfig.VOLUME_MIN, ClientConfig.VOLUME_MAX, 5, ClientConfig.voiceVolume);
        envSlider = new GuiPercentSlider(ID_ENV, r, y + 120, w,
                StatCollector.translateToLocal("sae_hakatacity.gui.noiseVolume"), 0, 100, 5, ClientConfig.noiseVolume);
        buttonList.add(sendSlider);
        buttonList.add(outsideSlider);
        buttonList.add(trainSlider);
        buttonList.add(stationSlider);
        buttonList.add(voiceSlider);
        buttonList.add(envSlider);
        testButton = new GuiButton(ID_TEST, cx - 150, y + 150, 98, 20, "");
        updateTestLabel();
        buttonList.add(testButton);
        mixButton = new GuiButton(ID_MIX, cx - 49, y + 150, 98, 20, "");
        updateMixLabel();
        buttonList.add(mixButton);
        guardButton = new GuiButton(ID_GUARD, cx + 52, y + 150, 98, 20, "");
        updateGuardLabel();
        buttonList.add(guardButton);
        buttonList.add(new GuiButton(ID_DONE, cx - 49, y + 176, 98, 20,
                StatCollector.translateToLocal("gui.done")));
        MicCapture.setMeter(true);
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        if (button.id == ID_PREV || button.id == ID_NEXT) {
            int count = devices.size() + 1; // 既定のデバイスを含む
            int cur = deviceIndex + 1;
            cur = (cur + (button.id == ID_NEXT ? 1 : count - 1)) % count;
            deviceIndex = cur - 1;
            ClientConfig.device = deviceIndex < 0 ? "" : devices.get(deviceIndex);
            MicCapture.restart();
        } else if (button.id == ID_TEST) {
            boolean on = !MicCapture.isTesting();
            MicCapture.setTest(on);
            if (!on) {
                ClientVoice.endTest();
            }
            updateTestLabel();
        } else if (button.id == ID_GUARD) {
            ClientConfig.seatGuard = !ClientConfig.seatGuard;
            updateGuardLabel();
        } else if (button.id == ID_MIX) {
            ClientConfig.mixSpeakers = !ClientConfig.mixSpeakers;
            updateMixLabel();
        } else if (button.id == ID_DONE) {
            mc.displayGuiScreen(null);
        }
    }

    private void updateGuardLabel() {
        guardButton.displayString = StatCollector.translateToLocal(ClientConfig.seatGuard
                ? "sae_hakatacity.gui.guardOn" : "sae_hakatacity.gui.guardOff");
    }

    private void updateMixLabel() {
        mixButton.displayString = StatCollector.translateToLocal(ClientConfig.mixSpeakers
                ? "sae_hakatacity.gui.mixOn" : "sae_hakatacity.gui.mixOff");
    }

    private void updateTestLabel() {
        testButton.displayString = StatCollector.translateToLocal(MicCapture.isTesting()
                ? "sae_hakatacity.gui.testOn" : "sae_hakatacity.gui.testOff");
    }

    @Override
    protected void mouseMovedOrUp(int mouseX, int mouseY, int which) {
        super.mouseMovedOrUp(mouseX, mouseY, which);
        applySliders();
    }

    private void applySliders() {
        ClientConfig.sendVolume = sendSlider.getValue();
        ClientConfig.outsideSendVolume = outsideSlider.getValue();
        ClientConfig.trainVolume = trainSlider.getValue();
        ClientConfig.stationVolume = stationSlider.getValue();
        ClientConfig.noiseVolume = envSlider.getValue();
        ClientConfig.voiceVolume = voiceSlider.getValue();
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        applySliders();
        drawDefaultBackground();
        int cx = width / 2;
        int y = height / 2 - 105;
        drawCenteredString(fontRendererObj, StatCollector.translateToLocal("sae_hakatacity.gui.settingsTitle"),
                cx, y, 0xFFFFFF);

        String name = deviceIndex < 0 ? StatCollector.translateToLocal("sae_hakatacity.gui.defaultDevice")
                : (deviceIndex + 1) + ": " + devices.get(deviceIndex);
        String label = StatCollector.translateToLocal("sae_hakatacity.gui.device") + " "
                + fontRendererObj.trimStringToWidth(name, 220);
        drawCenteredString(fontRendererObj, label, cx, y + 26, 0xFFFFFF);

        // 入力レベルメーター
        int left = cx - 150, right = cx + 150;
        drawRect(left, meterY, right, meterY + 8, 0xFF202020);
        float lv = Math.min(1F, MicCapture.level);
        int w = (int) ((right - left - 2) * lv);
        int color = lv > 0.9F ? 0xFFE04040 : (lv > 0.6F ? 0xFFE0C040 : 0xFF40C040);
        drawRect(left + 1, meterY + 1, left + 1 + w, meterY + 7, color);
        String err = MicCapture.error;
        if (err != null) {
            drawCenteredString(fontRendererObj, StatCollector.translateToLocal(err), cx, meterY + 10, 0xFF6060);
        }
        if (MicCapture.isTesting()) {
            drawCenteredString(fontRendererObj, StatCollector.translateToLocal("sae_hakatacity.gui.testHint"),
                    cx, y + 202, 0xE0C040);
        }
        super.drawScreen(mouseX, mouseY, partialTicks);
    }

    @Override
    public void onGuiClosed() {
        applySliders();
        MicCapture.setMeter(false);
        if (MicCapture.isTesting()) {
            MicCapture.setTest(false);
            ClientVoice.endTest();
        }
        ClientConfig.save();
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }
}
