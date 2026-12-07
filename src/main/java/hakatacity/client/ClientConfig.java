package hakatacity.client;

import net.minecraftforge.common.config.Configuration;

import java.io.File;

/**
 * クライアントの設定ファイル（config/sae_hakatacity.cfg）。
 * 放送設定画面で変えると自動で保存される。
 */
public final class ClientConfig {

    private static final String CAT = "broadcast";

    public static final int VOLUME_MIN = 0;
    public static final int VOLUME_MAX = 500;
    /** 送信音量（マイクの入力音量）だけは 1000% まで上げられる */
    public static final int SEND_VOLUME_MAX = 1000;

    /** 入力デバイス（マイク）の名前。空なら既定のデバイス */
    public static volatile String device = "";
    /** 送信音量（%） */
    public static volatile int sendVolume = 100;
    /** 車外放送の送信音量（%）。車外モードで話すときだけ、送信音量にさらに掛ける */
    public static volatile int outsideSendVolume = 100;
    /** 車内放送の受信音量（%） */
    public static volatile int trainVolume = 100;
    /** 駅放送の受信音量（%） */
    public static volatile int stationVolume = 100;
    /** 放送に足すノイズ（1.8kHzのかすかなピー音・低いこもった環境音）の量（%） */
    public static volatile int noiseVolume = 100;
    /** 駅放送で、範囲が重なる2番目のスピーカーの音も（距離の差だけ遅らせて）重ねて聞くか */
    public static volatile boolean mixSpeakers = false;
    /** 近接ボイスチャットの受信音量（%） */
    public static volatile int voiceVolume = 100;
    /** RTMの座席・運転台に座っている間、左クリックでブロックを壊したり物を叩いたりできないようにするか */
    public static volatile boolean seatGuard = true;

    private static Configuration config;

    private ClientConfig() {
    }

    public static void init(File file) {
        config = new Configuration(file);
        config.load();
        device = config.get(CAT, "device", "", "マイク（入力デバイス）の名前。空なら既定のデバイス").getString();
        sendVolume = clampSend(config.get(CAT, "sendVolume", 100, "送信音量（%、0〜1000）").getInt(100));
        outsideSendVolume = clampSend(config.get(CAT, "outsideSendVolume", 100,
                "車外放送の送信音量（%、0〜1000）。車外モードのときだけ送信音量に掛ける").getInt(100));
        trainVolume = clamp(config.get(CAT, "trainVolume", 100, "車内放送の受信音量（%、0〜500）").getInt(100));
        stationVolume = clamp(config.get(CAT, "stationVolume", 100, "駅放送の受信音量（%、0〜500）").getInt(100));
        noiseVolume = Math.max(0, Math.min(100, config.get(CAT, "noiseVolume", 100,
                "放送に足すノイズ（1.8kHzのかすかなピー音・低いこもった環境音）の量（%、0〜100）").getInt(100)));
        voiceVolume = clamp(config.get(CAT, "voiceVolume", 100,
                "近接ボイスチャットの受信音量（%）").getInt(100));
        seatGuard = config.get(CAT, "seatGuard", true,
                "RTMの座席・運転台に座っている間、左クリックでブロックを壊したり物を叩いたりできないようにする").getBoolean(true);
        mixSpeakers = config.get(CAT, "mixSpeakers", false,
                "駅放送で、範囲が重なる2番目のスピーカーの音も重ねて聞くか").getBoolean(false);
        if (config.hasChanged()) {
            config.save();
        }
    }

    public static void save() {
        if (config == null) {
            return;
        }
        config.get(CAT, "device", "").set(device);
        config.get(CAT, "sendVolume", 100).set(sendVolume);
        config.get(CAT, "outsideSendVolume", 100).set(outsideSendVolume);
        config.get(CAT, "trainVolume", 100).set(trainVolume);
        config.get(CAT, "stationVolume", 100).set(stationVolume);
        config.get(CAT, "noiseVolume", 100).set(noiseVolume);
        config.get(CAT, "mixSpeakers", false).set(mixSpeakers);
        config.get(CAT, "voiceVolume", 100).set(voiceVolume);
        config.get(CAT, "seatGuard", true).set(seatGuard);
        config.save();
    }

    public static int clampSend(int v) {
        return v < VOLUME_MIN ? VOLUME_MIN : (v > SEND_VOLUME_MAX ? SEND_VOLUME_MAX : v);
    }

    public static int clamp(int v) {
        return v < VOLUME_MIN ? VOLUME_MIN : (v > VOLUME_MAX ? VOLUME_MAX : v);
    }
}
