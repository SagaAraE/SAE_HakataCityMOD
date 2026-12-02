package hakatacity.client.audio;

import hakatacity.broadcast.BroadcastType;
import hakatacity.broadcast.audio.AdpcmCodec;
import hakatacity.broadcast.station.EchoMode;

/**
 * 放送らしい音にする加工（クライアントの再生側、1人分の音声ごとに1つ）。
 * 順番：300Hz〜4kHz だけを通す → 2〜3kHz を持ち上げる → 音量差を縮める（コンプレッサー）
 *       → 軽い歪み（小さなスピーカーの感じ） → ノイズ（1.8kHzのかすかなピー音・低いこもった環境音）
 *       → 駅放送・車外放送はエコー
 *
 *  ・車内放送：歪みをやや強めにした、車内スピーカーらしい音
 *  ・駅放送  ：歪みは控えめ、エコー＋残響（地下用・地上用・屋内用はスピーカーごとの設定）
 *  ・車外放送：500Hz〜3.5kHz、強い歪み＋頭打ち（いつも割れた、小さなラッパ型スピーカーの音）、
 *              エコーは地下用の半分程度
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
    /** 頭打ちさせる大きさ（1 なら頭打ちなし） */
    private final double clip;
    private final float[] echoBuf;
    private int echoPos;
    private byte echoMode = -1;
    private double echoWet, echoFeedback, echoDelay;
    private double targetWet, targetFeedback, targetDelay;

    /** 残響：4本の櫛形フィルター（並列）＋2本のオールパス（直列）。長さは互いに割り切れない値にして響きを細かく散らす */
    private static final int[] COMB_LEN = {405, 431, 463, 492};
    private static final int[] ALLPASS_LEN = {202, 160};
    private static final double REVERB_DAMP = 0.35D; // 響きの高音を少しずつ落とす（コンクリートらしいこもった響き）
    private final float[][] combBuf;
    private final int[] combPos;
    private final double[] combStore;
    private final double[] combFeedback;
    private final double[] targetCombFeedback;
    private final float[][] allpassBuf;
    private final int[] allpassPos;
    private double reverbWet, targetReverbWet;
    private double env;

    VoiceEffect(byte profile) {
        this.profile = profile;
        boolean outside = profile == BroadcastType.TRAIN_OUTSIDE;
        boolean station = profile == BroadcastType.STATION || outside;
        double low = outside ? 500.0D : 300.0D;
        double high = outside ? 3500.0D : 4000.0D;
        // 2段重ねにして、境目より外の音を急に落とす（約24dB/オクターブ）
        hp1 = Biquad.highPass(low, 0.707D);
        hp2 = Biquad.highPass(low, 0.707D);
        lp1 = Biquad.lowPass(high, 0.707D);
        lp2 = Biquad.lowPass(high, 0.707D);
        presence = outside ? Biquad.peak(2500.0D, 1.0D, 5.0D)
                : station ? Biquad.peak(2500.0D, 1.0D, 3.0D) : Biquad.peak(2200.0D, 1.0D, 5.0D);
        drive = outside ? 3.5D : station ? 1.4D : 2.0D;
        driveNorm = Math.tanh(drive);
        clip = outside ? 0.6D : 1.0D;
        echoBuf = station ? new float[ECHO_BUF] : null;
        combBuf = new float[COMB_LEN.length][];
        combPos = new int[COMB_LEN.length];
        combStore = new double[COMB_LEN.length];
        combFeedback = new double[COMB_LEN.length];
        targetCombFeedback = new double[COMB_LEN.length];
        allpassBuf = new float[ALLPASS_LEN.length][];
        allpassPos = new int[ALLPASS_LEN.length];
        if (station) {
            for (int i = 0; i < COMB_LEN.length; i++) {
                combBuf[i] = new float[COMB_LEN[i]];
            }
            for (int i = 0; i < ALLPASS_LEN.length; i++) {
                allpassBuf[i] = new float[ALLPASS_LEN[i]];
            }
        }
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
        targetReverbWet = EchoMode.reverbWet(mode);
        double rt = EchoMode.reverbTime(mode);
        for (int i = 0; i < COMB_LEN.length; i++) {
            // 残響時間 rt 秒で 60dB 下がるように、1周ごとの戻りの強さを決める
            targetCombFeedback[i] = rt > 0.0D ? Math.pow(10.0D, -3.0D * COMB_LEN[i] / (rt * RATE)) : 0.0D;
        }
        if (first) {
            echoWet = targetWet;
            echoFeedback = targetFeedback;
            echoDelay = targetDelay;
            reverbWet = targetReverbWet;
            System.arraycopy(targetCombFeedback, 0, combFeedback, 0, COMB_LEN.length);
        }
    }

    /** エコーが鳴っている（または鳴る設定）か。声が途切れたあと残響を鳴らすかの判断に使う。 */
    boolean hasEcho() {
        return echoBuf != null && (targetWet > 0.0D || echoWet > 0.001D
                || targetReverbWet > 0.0D || reverbWet > 0.001D);
    }

    /** 1サンプル（-1〜1）を加工する。 */
    /** ノイズ：1.8kHz のかすかなピー音、低いこもった環境音（走行音・空調など） */
    private static final double TONE_FREQ = 1800.0D;
    private static final double TONE_AMP = 0.01D;
    private static final double RUMBLE_A = 1.0D - Math.exp(-2.0D * Math.PI * 150.0D / RATE);
    private static final double RUMBLE_GAIN = 0.45D;
    private final java.util.Random random = new java.util.Random();
    private double tonePhase;
    private double rumble1, rumble2;

    /**
     * 1サンプル（-1〜1）を加工する。noise はピー音・環境音の大きさ（0 で足さない）。
     */
    double process(double x, double noise) {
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
        if (clip < 1.0D) {
            // 頭打ち（音割れ）
            y = Math.max(-clip, Math.min(clip, y)) / clip * 0.85D;
        }

        if (noise > 0.0D) {
            // 1.8kHz のかすかなピー音
            tonePhase += 2.0D * Math.PI * TONE_FREQ / RATE;
            if (tonePhase > 2.0D * Math.PI) {
                tonePhase -= 2.0D * Math.PI;
            }
            y += Math.sin(tonePhase) * TONE_AMP * noise;
            // 低いこもった環境音（雑音から 150Hz より上を削った「ゴー」という音）
            rumble1 += RUMBLE_A * (random.nextGaussian() - rumble1);
            rumble2 += RUMBLE_A * (rumble1 - rumble2);
            y += rumble2 * RUMBLE_GAIN * noise;
        }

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
            double dry = y;
            y += delayed * echoWet;

            // 残響（声とエコーを入れて、ワーンと広がる響きを作る）
            reverbWet += (targetReverbWet - reverbWet) * ECHO_SMOOTH;
            if (reverbWet > 0.0005D || targetReverbWet > 0.0D) {
                double in = (dry + delayed * echoWet) * 0.5D;
                double sum = 0.0D;
                for (int c = 0; c < COMB_LEN.length; c++) {
                    combFeedback[c] += (targetCombFeedback[c] - combFeedback[c]) * ECHO_SMOOTH;
                    float[] buf = combBuf[c];
                    int pos = combPos[c];
                    double out = buf[pos];
                    combStore[c] = out * (1.0D - REVERB_DAMP) + combStore[c] * REVERB_DAMP;
                    buf[pos] = (float) (in + combStore[c] * combFeedback[c]);
                    combPos[c] = (pos + 1) % buf.length;
                    sum += out;
                }
                double r = sum / COMB_LEN.length;
                for (int a = 0; a < ALLPASS_LEN.length; a++) {
                    float[] buf = allpassBuf[a];
                    int pos = allpassPos[a];
                    double bufOut = buf[pos];
                    buf[pos] = (float) (r + bufOut * 0.5D);
                    allpassPos[a] = (pos + 1) % buf.length;
                    r = bufOut - r;
                }
                y += r * reverbWet * 2.0D;
            }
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
