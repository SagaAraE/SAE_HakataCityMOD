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
 *  ・MC通話  ：300Hz〜3.4kHz の電話らしい音。エコーなし
 *  ・近接ボイスチャット：加工なし
 *
 * 駅放送は、聞く人の位置に応じた加工（受信側加工）を続けてかける（setReceiver で設定）：
 *   スピーカーの癖（1kHz を持ち上げる）→ 距離に応じた高音カット（範囲の中心 4kHz → 端 2kHz）
 *   → 直接音と響きに分ける。直接音は端ほど小さく（0dB → −9dB）、響きは −6dB → −3dB。
 *   響きは左右で少し違う響きにして両耳に出し（process の後 wetL / wetR で返す）、直接音だけ左右に寄せる。
 *   「複数スピーカーを重ねて聞く」がオンなら、2番目のスピーカーの分を距離の差だけ遅らせて混ぜる。
 * 強さはいまは固定。
 */
final class VoiceEffect {

    private static final double RATE = AdpcmCodec.SAMPLE_RATE;

    /** エコーのバッファの長さ（一番長い遅れが入る長さ） */
    private static final int ECHO_BUF = (int) (RATE * 0.2D);
    /** エコーの設定が変わったとき、なめらかに移る速さ（1サンプルあたり。約0.15秒で移る） */
    private static final double ECHO_SMOOTH = 1.0D / (RATE * 0.15D);

    /** 受信側加工：距離ローパスの係数を計算し直す間隔（サンプル） */
    private static final int LP_UPDATE = 32;
    /** 受信側加工：2番目のスピーカーの遅れの上限（100ms） */
    public static final int MAX_DELAY2 = (int) (RATE * 0.1D);
    /** 受信側加工：響きの立ち上がりの遅れ（15ms） */
    private static final int PREDELAY = (int) (RATE * 0.015D);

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
    /** 受信側加工ができる（駅放送）か */
    private final boolean receiverCapable;
    private final Biquad speakerEq;
    private final Biquad distLp;
    private boolean receiver;
    private double targetD, curD = -1.0D;
    private int lpCounter;
    private double targetShare2, share2;
    private double targetDelay2, delay2;
    private final float[] direct2Buf;
    private int direct2Pos;
    private final float[] predelayBuf;
    private int predelayPos;
    private double dryScale = 1.0D;
    /** 受信側加工のとき、process のあとに読む左右の響き */
    double wetL, wetR;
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
    /** 右側の響き（左と少しだけ長さを変えて、左右で違う響きにする） */
    private static final int[] COMB_LEN_R = {421, 449, 479, 509};
    private static final int[] ALLPASS_LEN_R = {211, 167};
    private double damp, targetDamp;
    private final float[][] combBuf;
    private final int[] combPos;
    private final double[] combStore;
    private final double[] combFeedback;
    private final double[] targetCombFeedback;
    private final float[][] allpassBuf;
    private final int[] allpassPos;
    private final float[][] combBufR;
    private final int[] combPosR;
    private final double[] combStoreR;
    private final double[] combFeedbackR;
    private final double[] targetCombFeedbackR;
    private final float[][] allpassBufR;
    private final int[] allpassPosR;
    private double reverbWet, targetReverbWet;
    private double env;

    VoiceEffect(byte profile) {
        this.profile = profile;
        boolean outside = profile == BroadcastType.TRAIN_OUTSIDE;
        boolean call = profile == BroadcastType.CREW_CALL;
        boolean station = profile == BroadcastType.STATION || outside;
        double low = outside ? 500.0D : 300.0D;
        double high = outside ? 3500.0D : call ? 3400.0D : 4000.0D;
        // 2段重ねにして、境目より外の音を急に落とす（約24dB/オクターブ）
        hp1 = Biquad.highPass(low, 0.707D);
        hp2 = Biquad.highPass(low, 0.707D);
        lp1 = Biquad.lowPass(high, 0.707D);
        lp2 = Biquad.lowPass(high, 0.707D);
        presence = outside ? Biquad.peak(2500.0D, 1.0D, 5.0D)
                : station ? Biquad.peak(2500.0D, 1.0D, 3.0D)
                : call ? Biquad.peak(1800.0D, 1.0D, 3.0D) : Biquad.peak(2200.0D, 1.0D, 5.0D);
        drive = outside ? 3.5D : station ? 1.4D : call ? 1.8D : 2.0D;
        driveNorm = Math.tanh(drive);
        clip = outside ? 0.6D : 1.0D;
        receiverCapable = profile == BroadcastType.STATION;
        speakerEq = receiverCapable ? Biquad.peak(1000.0D, 0.7D, 3.0D) : null;
        distLp = receiverCapable ? Biquad.lowPass(4000.0D, 0.707D) : null;
        direct2Buf = receiverCapable ? new float[MAX_DELAY2 + 2] : null;
        predelayBuf = receiverCapable ? new float[PREDELAY] : null;
        combBufR = new float[COMB_LEN_R.length][];
        combPosR = new int[COMB_LEN_R.length];
        combStoreR = new double[COMB_LEN_R.length];
        combFeedbackR = new double[COMB_LEN_R.length];
        targetCombFeedbackR = new double[COMB_LEN_R.length];
        allpassBufR = new float[ALLPASS_LEN_R.length][];
        allpassPosR = new int[ALLPASS_LEN_R.length];
        if (receiverCapable) {
            for (int i = 0; i < COMB_LEN_R.length; i++) {
                combBufR[i] = new float[COMB_LEN_R[i]];
            }
            for (int i = 0; i < ALLPASS_LEN_R.length; i++) {
                allpassBufR[i] = new float[ALLPASS_LEN_R[i]];
            }
        }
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
        targetDamp = EchoMode.reverbDamp(mode);
        double rt = EchoMode.reverbTime(mode);
        for (int i = 0; i < COMB_LEN.length; i++) {
            // 残響時間 rt 秒で 60dB 下がるように、1周ごとの戻りの強さを決める
            targetCombFeedback[i] = rt > 0.0D ? Math.pow(10.0D, -3.0D * COMB_LEN[i] / (rt * RATE)) : 0.0D;
            targetCombFeedbackR[i] = rt > 0.0D ? Math.pow(10.0D, -3.0D * COMB_LEN_R[i] / (rt * RATE)) : 0.0D;
        }
        if (first) {
            echoWet = targetWet;
            echoFeedback = targetFeedback;
            echoDelay = targetDelay;
            reverbWet = targetReverbWet;
            damp = targetDamp;
            System.arraycopy(targetCombFeedback, 0, combFeedback, 0, COMB_LEN.length);
            System.arraycopy(targetCombFeedbackR, 0, combFeedbackR, 0, COMB_LEN_R.length);
        }
    }

    /**
     * 受信側加工の設定（駅放送のみ。1フレームごとに呼ぶ）。
     * @param on     加工するか（マイクテスト・試聴は false）
     * @param d      一番大きく聞こえるスピーカーとの正規化距離（中心 0、範囲の端 1）
     * @param s2     2番目のスピーカーの分の割合（0〜1。重ねて聞かないなら 0）
     * @param delay  2番目のスピーカーの遅れ（サンプル）
     */
    void setReceiver(boolean on, double d, double s2, int delay) {
        if (!receiverCapable) {
            return;
        }
        receiver = on;
        targetD = Math.max(0.0D, Math.min(1.0D, d));
        if (curD < 0.0D) {
            curD = targetD;
        }
        targetShare2 = Math.max(0.0D, Math.min(1.0D, s2));
        targetDelay2 = Math.max(0, Math.min(MAX_DELAY2, delay));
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
        if (profile == BroadcastType.PROXIMITY) {
            // 近接ボイスチャットは加工なし（声そのまま）
            wetL = 0.0D;
            wetR = 0.0D;
            return x;
        }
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

        boolean rx = receiver && receiverCapable;
        double direct = y;
        if (rx) {
            // スピーカーの癖 → 距離に応じた高音カット
            y = speakerEq.process(y);
            curD += (targetD - curD) * ECHO_SMOOTH;
            if (--lpCounter <= 0) {
                lpCounter = LP_UPDATE;
                distLp.setLowPass(4000.0D * Math.pow(0.5D, curD), 0.707D);
            }
            y = distLp.process(y);
            // 2番目のスピーカーの分（距離の差だけ遅らせる）
            share2 += (targetShare2 - share2) * ECHO_SMOOTH;
            delay2 += Math.signum(targetDelay2 - delay2) * Math.min(Math.abs(targetDelay2 - delay2), 0.1D);
            direct2Buf[direct2Pos] = (float) y;
            double rp = direct2Pos - delay2;
            while (rp < 0.0D) {
                rp += direct2Buf.length;
            }
            int j0 = (int) rp;
            double jf = rp - j0;
            double late = direct2Buf[j0] * (1.0D - jf) + direct2Buf[(j0 + 1) % direct2Buf.length] * jf;
            direct2Pos = (direct2Pos + 1) % direct2Buf.length;
            direct = share2 > 0.0005D ? y * Math.sqrt(1.0D - share2) + late * Math.sqrt(share2) : y;
        }
        wetL = 0.0D;
        wetR = 0.0D;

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
            double echoPart = delayed * echoWet;

            // 残響（声とエコーを入れて、ワーンと広がる響きを作る）
            reverbWet += (targetReverbWet - reverbWet) * ECHO_SMOOTH;
            damp += (targetDamp - damp) * ECHO_SMOOTH;
            double rL = 0.0D, rR = 0.0D;
            if (reverbWet > 0.0005D || targetReverbWet > 0.0D) {
                double in = (y + echoPart) * 0.5D;
                if (rx) {
                    // 響きの立ち上がりを少し遅らせる
                    double pd = predelayBuf[predelayPos];
                    predelayBuf[predelayPos] = (float) in;
                    predelayPos = (predelayPos + 1) % predelayBuf.length;
                    in = pd;
                }
                rL = reverb(in, combBuf, combPos, combStore, combFeedback, targetCombFeedback, allpassBuf,
                        allpassPos) * reverbWet * 2.0D;
                if (rx) {
                    rR = reverb(in, combBufR, combPosR, combStoreR, combFeedbackR, targetCombFeedbackR,
                            allpassBufR, allpassPosR) * reverbWet * 2.0D;
                }
            }

            if (rx) {
                // 直接音は端ほど小さく（響きのある設定のときだけ）、響きは端ほど相対的に大きく
                double dryTarget = targetReverbWet > 0.0D ? Math.pow(10.0D, -9.0D * curD / 20.0D) : 1.0D;
                dryScale += (dryTarget - dryScale) * ECHO_SMOOTH;
                double wetGain = Math.pow(10.0D, (-6.0D + 3.0D * curD) / 20.0D);
                wetL = (echoPart + rL) * wetGain;
                wetR = (echoPart + rR) * wetGain;
                return direct * dryScale;
            }
            return y + echoPart + rL;
        }
        return rx ? direct : y;
    }

    /** 残響1組分（櫛形フィルター4本を並列 → オールパス2本を直列） */
    private double reverb(double in, float[][] cBuf, int[] cPos, double[] cStore, double[] cFb, double[] cTarget,
                          float[][] aBuf, int[] aPos) {
        double sum = 0.0D;
        for (int c = 0; c < cBuf.length; c++) {
            cFb[c] += (cTarget[c] - cFb[c]) * ECHO_SMOOTH;
            float[] buf = cBuf[c];
            int pos = cPos[c];
            double out = buf[pos];
            // 響きの高音を少しずつ落とす（damp が大きいほど高音が早く消える）
            cStore[c] = out * (1.0D - damp) + cStore[c] * damp;
            buf[pos] = (float) (in + cStore[c] * cFb[c]);
            cPos[c] = (pos + 1) % buf.length;
            sum += out;
        }
        double r = sum / cBuf.length;
        for (int a = 0; a < aBuf.length; a++) {
            float[] buf = aBuf[a];
            int pos = aPos[a];
            double bufOut = buf[pos];
            buf[pos] = (float) (r + bufOut * 0.5D);
            aPos[a] = (pos + 1) % buf.length;
            r = bufOut - r;
        }
        return r;
    }

    /** 2次のフィルター（RBJ の式） */
    private static final class Biquad {
        private double b0, b1, b2, a1, a2;
        private double x1, x2, y1, y2;

        private Biquad(double b0, double b1, double b2, double a0, double a1, double a2) {
            this.b0 = b0 / a0;
            this.b1 = b1 / a0;
            this.b2 = b2 / a0;
            this.a1 = a1 / a0;
            this.a2 = a2 / a0;
        }

        /** 状態はそのままで、ローパスの遮断周波数を変える */
        void setLowPass(double freq, double q) {
            double w = 2.0D * Math.PI * freq / RATE, cos = Math.cos(w), alpha = Math.sin(w) / (2.0D * q);
            double a0 = 1.0D + alpha;
            b0 = (1.0D - cos) / 2.0D / a0;
            b1 = (1.0D - cos) / a0;
            b2 = b0;
            a1 = -2.0D * cos / a0;
            a2 = (1.0D - alpha) / a0;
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
