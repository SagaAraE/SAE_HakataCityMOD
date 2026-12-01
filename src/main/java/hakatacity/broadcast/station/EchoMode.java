package hakatacity.broadcast.station;

/**
 * 駅放送のエコーの種類（放送スピーカーごとに設定する）。
 *  地下用：エコー 0.13秒遅れ・大きさ0.45・繰り返し0.5 ＋ 残響 大きさ0.3・約1.2秒（地下駅の構内に響く音）
 *  地上用：エコー 0.09秒遅れ・大きさ0.15・繰り返し0.3 ＋ 残響 大きさ0.1・約0.5秒（屋外で軽く響く音）
 *  屋内用：エコーなし
 */
public final class EchoMode {

    public static final byte UNDERGROUND = 0;
    public static final byte ABOVE_GROUND = 1;
    public static final byte INDOOR = 2;
    public static final byte DEFAULT = UNDERGROUND;
    public static final int COUNT = 3;

    private static final String[] KEYS = {
            "sae_hakatacity.echo.underground", "sae_hakatacity.echo.aboveGround", "sae_hakatacity.echo.indoor"};
    private static final double[] DELAY_SEC = {0.13D, 0.09D, 0.09D};
    private static final double[] WET = {0.45D, 0.15D, 0.0D};
    private static final double[] FEEDBACK = {0.5D, 0.3D, 0.0D};
    /** 残響（短い反射をたくさん重ねた「ワーン」と広がる響き）の大きさと、消えるまでの時間（秒） */
    private static final double[] REVERB_WET = {0.3D, 0.1D, 0.0D};
    private static final double[] REVERB_TIME = {1.2D, 0.5D, 0.0D};

    private EchoMode() {
    }

    public static byte clean(int mode) {
        return mode >= 0 && mode < COUNT ? (byte) mode : DEFAULT;
    }

    public static byte next(byte mode) {
        return (byte) ((clean(mode) + 1) % COUNT);
    }

    /** 表示名の翻訳キー */
    public static String key(byte mode) {
        return KEYS[clean(mode)];
    }

    public static double delaySec(byte mode) {
        return DELAY_SEC[clean(mode)];
    }

    public static double wet(byte mode) {
        return WET[clean(mode)];
    }

    public static double feedback(byte mode) {
        return FEEDBACK[clean(mode)];
    }

    public static double reverbWet(byte mode) {
        return REVERB_WET[clean(mode)];
    }

    public static double reverbTime(byte mode) {
        return REVERB_TIME[clean(mode)];
    }
}
