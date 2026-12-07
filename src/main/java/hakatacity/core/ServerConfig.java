package hakatacity.core;

import net.minecraftforge.common.config.Configuration;

import java.io.File;

/**
 * サーバー側の設定ファイル（config/sae_hakatacity-server.cfg）。
 * 各プレイヤーのPC用の設定（config/sae_hakatacity.cfg）とは別のファイルにしている
 * （シングルプレイでは同じPCに両方が置かれるため）。
 */
public final class ServerConfig {

    private static final String CAT_PERMISSION = "permission";
    private static final String CAT_TRAIN = "train";
    private static final String CAT_STATION = "station";
    private static final String KEY_OP_ONLY = "opOnly";

    /** true = OPのみ放送できる、false = 全員放送できる（/hosomod で切り替え） */
    private static volatile boolean opOnly = true;

    /** 乗務員室とみなす範囲：先頭・最後尾車両の外側の端から何ブロック以内か */
    public static volatile double conductorZone = 3.0D;
    /** 「]」「[」で操作する扉の左右が逆になる車両がある場合に true */
    public static volatile boolean doorSideInvert = false;
    /** 車内放送が車外へ漏れる距離（ブロック）。この距離で音量0になる */
    public static volatile double trainLeak = 4.0D;
    /** 車両の長さが取れなかったときに使う、車両の半分の長さ（ブロック） */
    public static volatile double defaultHalfLength = 10.0D;

    /** 駅スピーカーの範囲の端での音量（0〜1） */
    public static volatile double stationEdgeGain = 0.15D;
    /** 駅スピーカーの範囲（幅）の最大値（ブロック） */
    public static volatile int stationMaxWidth = 128;
    /** 近接ボイスチャットが聞こえる距離（ブロック） */
    public static volatile double voiceChatRange = 20.0D;

    private static Configuration config;
    /** 設定フォルダ（遠隔放送の音声を置く config/sae_hakatacity/sounds/ の親） */
    public static File configDir;

    private ServerConfig() {
    }

    public static void init(File configDir) {
        ServerConfig.configDir = configDir;
        config = new Configuration(new File(configDir, "sae_hakatacity-server.cfg"));
        config.load();
        opOnly = config.get(CAT_PERMISSION, KEY_OP_ONLY, true,
                "true = マルチプレイではOPのみ放送できる / false = 全員放送できる。"
                        + "サーバー稼働中は /hosomod op | all で切り替えられる（シングルプレイでは常に放送できる）。"
                        + "放送スピーカーの設定変更は、この設定に関係なくOPのみ")
                .getBoolean(true);
        conductorZone = config.get(CAT_TRAIN, "conductorZone", 3.0D,
                "乗務員室とみなす範囲：先頭・最後尾車両の外側の端から何ブロック以内か", 0.5D, 30.0D)
                .getDouble(3.0D);
        doorSideInvert = config.get(CAT_TRAIN, "doorSideInvert", false,
                "「]」「[」で操作する扉の左右が逆になるときに true にする").getBoolean(false);
        trainLeak = config.get(CAT_TRAIN, "leakDistance", 4.0D,
                "車内放送が車外へ漏れる距離（ブロック）。車両から離れるほど小さくなり、この距離で聞こえなくなる",
                0.0D, 32.0D).getDouble(4.0D);
        defaultHalfLength = config.get(CAT_TRAIN, "defaultHalfLength", 10.0D,
                "車両の長さを KaizPatchX から取得できなかったときに使う、車両の半分の長さ（ブロック）", 1.0D, 64.0D)
                .getDouble(10.0D);
        stationEdgeGain = config.get(CAT_STATION, "edgeVolume", 0.15D,
                "放送スピーカーの範囲の端での音量（0〜1）。スピーカーの近くが1で、端に向かって小さくなる", 0.0D, 1.0D)
                .getDouble(0.15D);
        stationMaxWidth = config.get(CAT_STATION, "maxWidth", 128,
                "放送スピーカーの範囲（X・Zの幅）の最大値（ブロック）。上・下はそれぞれこの半分まで", 1, 512).getInt(128);
        voiceChatRange = config.get("voicechat", "range", 20.0D,
                "近接ボイスチャット（マイクを持たずに送話キー）が聞こえる距離（ブロック）", 4.0D, 128.0D).getDouble(20.0D);
        if (config.hasChanged()) {
            config.save();
        }
    }

    public static boolean isOpOnly() {
        return opOnly;
    }

    /** 切り替えて、設定ファイルにも保存する。 */
    public static void setOpOnly(boolean value) {
        opOnly = value;
        if (config != null) {
            config.get(CAT_PERMISSION, KEY_OP_ONLY, true).set(value);
            config.save();
        }
    }
}
