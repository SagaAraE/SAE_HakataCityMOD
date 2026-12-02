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
    /** 車内放送の受信音量（%） */
    public static volatile int trainVolume = 100;
    /** 駅放送の受信音量（%） */
    public static volatile int stationVolume = 100;
    /** 車掌マイク・マイクテストに混ぜる環境音（ゲーム内の音）の量（%、0で止める） */
    public static volatile int envVolume = 10;

    private static Configuration config;

    private ClientConfig() {
    }

    public static void init(File file) {
        config = new Configuration(file);
        config.load();
        device = config.get(CAT, "device", "", "マイク（入力デバイス）の名前。空なら既定のデバイス").getString();
        sendVolume = clampSend(config.get(CAT, "sendVolume", 100, "送信音量（%、0〜1000）").getInt(100));
        trainVolume = clamp(config.get(CAT, "trainVolume", 100, "車内放送の受信音量（%、0〜500）").getInt(100));
        stationVolume = clamp(config.get(CAT, "stationVolume", 100, "駅放送の受信音量（%、0〜500）").getInt(100));
        envVolume = Math.max(0, Math.min(100, config.get(CAT, "envVolume", 10,
                "車掌マイク・マイクテストに混ぜる環境音（ゲーム内の音）の量（%、0〜100）。0にすると処理を止めて軽くなる")
                .getInt(10)));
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
        config.get(CAT, "trainVolume", 100).set(trainVolume);
        config.get(CAT, "stationVolume", 100).set(stationVolume);
        config.get(CAT, "envVolume", 10).set(envVolume);
        config.save();
    }

    public static int clampSend(int v) {
        return v < VOLUME_MIN ? VOLUME_MIN : (v > SEND_VOLUME_MAX ? SEND_VOLUME_MAX : v);
    }

    public static int clamp(int v) {
        return v < VOLUME_MIN ? VOLUME_MIN : (v > VOLUME_MAX ? VOLUME_MAX : v);
    }
}
