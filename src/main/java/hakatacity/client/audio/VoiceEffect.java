package hakatacity.client.audio;

import hakatacity.broadcast.BroadcastType;
import hakatacity.broadcast.audio.AdpcmCodec;
import hakatacity.broadcast.station.EchoMode;

/**
 * 放送らしい音にする加工（クライアントの再生側、1人分の音声ごとに1つ）。
 * 順番：低音カット → 高音カット → 2〜3kHz を持ち上げる → 音量差を縮める（コンプレッサー）
 *       → 軽い歪み（小さなスピーカーの感じ） → 駅放送だけエコー
 *
 *  ・車内放送：400〜3000Hz に絞り、歪みをやや強めにした、車内スピーカーらしい音
 *  ・駅放送  ：300〜3500Hz で歪みは控えめ、エコー（地下用・地上用・屋内用はスピーカーごとの設定）
 * 強さはいまは固定。
 */
final class VoiceEffect {

    private static final double RATE = AdpcmCodec.SAMPLE_RATE;

    /** エコーのバッファの長さ（一番長い遅れが入る長さ） */
    private static final int ECHO_BUF = (int) (RATE * 0.2D);
    /** エコーの設定が変わったとき、なめらかに移る速さ（1サンプルあたり。約0.15秒で移る） */
    private static final double ECHO_SMOOTH = 1.0D / (RATE * 0.15D);

    /** コンプレッサー：これより大きい音を ratio 分の1 の割合で抑え、makeup 倍で全体を戻す */
    private static final double COMP_THRESHOLD = 0.1D;
    private static final double COMP_RATIO = 4.0D;
    private static final double COMP_MAKEUP = 3.0D;
    private static final double COMP_ATTACK = Math.exp(-1.0D / (RATE * 0.005D));
    private static final double COMP_RELEASE = Math.exp(-1.0D / (RATE * 0.12D));

    final byte profile;

    private final Biquad hp1, hp2, lp1, lp2, presence;
    private final double drive;
    private final double driveNorm;
    private final float[] echoBuf;
    private int echoPos;
    private byte echoMode = -1;
    private double echoWet, echoFeedback, echoDelay;
    private double targetWet, targetFeedback, targetDelay;
    private double env;

    VoiceEffect(byte profile) {
        this.profile = profile;
        boolean station = profile == BroadcastType.STATION;
        double low = station ? 300.0D : 400.0D;
        double high = station ? 3500.0D : 3000.0D;
        // 2段重ねにして、境目より外の音を急に落とす（約24dB/オクターブ）
        hp1 = Biquad.highPass(low, 0.707D);
        hp2 = Biquad.highPass(low, 0.707D);
        lp1 = Biquad.lowPass(high, 0.707D);
        lp2 = Biquad.lowPass(high, 0.707D);
        presence = station ? Biquad.peak(2500.0D, 1.0D, 3.0D) : Biquad.peak(2200.0D, 1.0D, 5.0D);
        drive = station ? 1.4D : 2.0D;
        driveNorm = Math.tanh(drive);
        echoBuf = station ? new float[ECHO_BUF] : null;
    }

    /** エコーの種類を変える（駅放送のみ）。量と遅れは少しずつ移す。 */
    void setEchoMode(byte mode) {
        if (echoBuf == null || mode == echoMode) {
            return;
        }
        boolean first = echoMode < 0;
        echoMode = mode;
        targetWet = EchoMode.wet(mode);
        targetFeedback = EchoMode.feedback(mode);
        targetDelay = EchoMode.delaySec(mode) * RATE;
        if (first) {
            echoWet = targetWet;
            echoFeedback = targetFeedback;
            echoDelay = targetDelay;
        }
    }

    /** エコーが鳴っている（または鳴る設定）か。声が途切れたあと残響を鳴らすかの判断に使う。 */
    boolean hasEcho() {
        return echoBuf != null && (targetWet > 0.0D || echoWet > 0.001D);
    }

    /** 1サンプル（-1〜1）を加工する。 */
    double process(double x) {
        double y = hp2.process(hp1.process(x));
        y = lp2.process(lp1.process(y));
        y = presence.process(y);

        // 音量差を縮める
        double level = Math.abs(y);
        double coef = level > env ? COMP_ATTACK : COMP_RELEASE;
        env = coef * env + (1.0D - coef) * level;
        double gain = env > COMP_THRESHOLD ? Math.pow(COMP_THRESHOLD / env, 1.0D - 1.0D / COMP_RATIO) : 1.0D;
        y *= gain * COMP_MAKEUP;

        // 軽い歪み（大きいところほど丸める）
        y = Math.tanh(drive * y) / driveNorm;

        if (echoBuf != null) {
            echoWet += (targetWet - echoWet) * ECHO_SMOOTH;
            echoFeedback += (targetFeedback - echoFeedback) * ECHO_SMOOTH;
            echoDelay += Math.signum(targetDelay - echoDelay) * Math.min(Math.abs(targetDelay - echoDelay), 0.1D);
            // 遅れた音を、少しずつ小さくしながら繰り返す（遅れは小数でも読めるよう2点の間をとる）
            double readPos = echoPos - echoDelay;
            while (readPos < 0.0D) {
                readPos += ECHO_BUF;
            }
            int i0 = (int) readPos;
            double frac = readPos - i0;
            int i1 = (i0 + 1) % ECHO_BUF;
            double delayed = echoBuf[i0] * (1.0D - frac) + echoBuf[i1] * frac;
            echoBuf[echoPos] = (float) (y + delayed * echoFeedback);
            echoPos = (echoPos + 1) % ECHO_BUF;
            y += delayed * echoWet;
        }
        return y;
    }

    /** 2次のフィルター（RBJ の式） */
    private static final class Biquad {
        private final double b0, b1, b2, a1, a2;
        private double x1, x2, y1, y2;

        private Biquad(double b0, double b1, double b2, double a0, double a1, double a2) {
            this.b0 = b0 / a0;
            this.b1 = b1 / a0;
            this.b2 = b2 / a0;
            this.a1 = a1 / a0;
            this.a2 = a2 / a0;
        }

        static Biquad lowPass(double freq, double q) {
            double w = 2.0D * Math.PI * freq / RATE, cos = Math.cos(w), alpha = Math.sin(w) / (2.0D * q);
            return new Biquad((1.0D - cos) / 2.0D, 1.0D - cos, (1.0D - cos) / 2.0D,
                    1.0D + alpha, -2.0D * cos, 1.0D - alpha);
        }

        static Biquad highPass(double freq, double q) {
            double w = 2.0D * Math.PI * freq / RATE, cos = Math.cos(w), alpha = Math.sin(w) / (2.0D * q);
            return new Biquad((1.0D + cos) / 2.0D, -(1.0D + cos), (1.0D + cos) / 2.0D,
                    1.0D + alpha, -2.0D * cos, 1.0D - alpha);
        }

        static Biquad peak(double freq, double q, double gainDb) {
            double a = Math.pow(10.0D, gainDb / 40.0D);
            double w = 2.0D * Math.PI * freq / RATE, cos = Math.cos(w), alpha = Math.sin(w) / (2.0D * q);
            return new Biquad(1.0D + alpha * a, -2.0D * cos, 1.0D - alpha * a,
                    1.0D + alpha / a, -2.0D * cos, 1.0D - alpha / a);
        }

        double process(double x) {
            double y = b0 * x + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2;
            x2 = x1;
            x1 = x;
            y2 = y1;
            y1 = y;
            return y;
        }
    }
}
