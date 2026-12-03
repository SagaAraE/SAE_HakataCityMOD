package hakatacity.broadcast.station;

/**
 * 駅放送のエコーの種類（放送スピーカーごとに設定する）。
 *  地下用：エコー 0.13秒遅れ・大きさ0.45・繰り返し0.5 ＋ 残響 大きさ0.3・約1.2秒（地下駅の構内に響く音）
 *  地上用：はっきりした反響なし ＋ 残響 大きさ0.2・約0.7秒、高音は早めに消える（屋外で軽く響く音）
 *  屋内用：エコーなし
 *  車外用：地下用の半分程度（車掌マイクの車外放送専用。スピーカーの設定では選べない）
 */
public final class EchoMode {

    public static final byte UNDERGROUND = 0;
    public static final byte ABOVE_GROUND = 1;
    public static final byte INDOOR = 2;
    /** 車外放送専用（COUNT に含めない＝スピーカーの設定画面の切り替えには出ない） */
    public static final byte OUTSIDE = 3;
    public static final byte DEFAULT = UNDERGROUND;
    public static final int COUNT = 3;

    private static final String[] KEYS = {
            "sae_hakatacity.echo.underground", "sae_hakatacity.echo.aboveGround", "sae_hakatacity.echo.indoor"};
    private static final double[] DELAY_SEC = {0.13D, 0.09D, 0.09D, 0.13D};
    private static final double[] WET = {0.45D, 0.0D, 0.0D, 0.22D};
    private static final double[] FEEDBACK = {0.5D, 0.0D, 0.0D, 0.35D};
    /** 残響（短い反射をたくさん重ねた「ワーン」と広がる響き）の大きさと、消えるまでの時間（秒） */
    private static final double[] REVERB_WET = {0.3D, 0.2D, 0.0D, 0.15D};
    private static final double[] REVERB_TIME = {1.2D, 0.7D, 0.0D, 0.8D};
    /** 響きの高音の落ち方（大きいほど高音が早く消える）。地上用は2kHz以上が中音域の約半分の時間で消える */
    private static final double[] REVERB_DAMP = {0.35D, 0.6D, 0.35D, 0.35D};

    private EchoMode() {
    }

    public static byte clean(int mode) {
        return mode >= 0 && mode < COUNT ? (byte) mode : DEFAULT;
    }

    public static byte next(byte mode) {
        return (byte) ((clean(mode) + 1) % COUNT);
    }

    /** 音の計算用（車外用も含めて読む） */
    private static int idx(byte mode) {
        return mode == OUTSIDE ? OUTSIDE : clean(mode);
    }

    /** 表示名の翻訳キー */
    public static String key(byte mode) {
        return KEYS[clean(mode)];
    }

    public static double delaySec(byte mode) {
        return DELAY_SEC[idx(mode)];
    }

    public static double wet(byte mode) {
        return WET[idx(mode)];
    }

    public static double feedback(byte mode) {
        return FEEDBACK[idx(mode)];
    }

    public static double reverbWet(byte mode) {
        return REVERB_WET[idx(mode)];
    }

    public static double reverbDamp(byte mode) {
        return REVERB_DAMP[idx(mode)];
    }

    public static double reverbTime(byte mode) {
        return REVERB_TIME[idx(mode)];
    }
}
