package hakatacity.broadcast.station;

/**
 * 駅放送のエコーの種類（放送スピーカーごとに設定する）。
 *  地下用：0.13秒遅れ、大きさ0.25、繰り返し0.3（地下駅の構内に響く音）
 *  地上用：0.09秒遅れ、大きさ約0.06、繰り返し0.2（屋外でかすかに響く音）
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
    private static final double[] WET = {0.25D, 0.0625D, 0.0D};
    private static final double[] FEEDBACK = {0.3D, 0.2D, 0.0D};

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
}
