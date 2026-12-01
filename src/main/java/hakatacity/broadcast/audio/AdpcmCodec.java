package hakatacity.broadcast.audio;

/**
 * 音声の圧縮（IMA ADPCM、1サンプル4ビット）。
 * 16kHz・20ms（320サンプル）を、先頭3バイト＋160バイト＝163バイトにする（約8KB/秒）。
 * 1つずつ独立して元に戻せるので、途中が抜けても次から正しく鳴る。
 * 放送の音は帯域を絞るので、16kHz・ADPCM で十分な音質になる。外部ライブラリは使わない。
 */
public final class AdpcmCodec {

    public static final int SAMPLE_RATE = 16000;
    public static final int FRAME_SAMPLES = 320; // 20ms
    public static final int FRAME_BYTES = 3 + FRAME_SAMPLES / 2;

    private static final int[] INDEX_TABLE = {-1, -1, -1, -1, 2, 4, 6, 8, -1, -1, -1, -1, 2, 4, 6, 8};

    private static final int[] STEP_TABLE = {
            7, 8, 9, 10, 11, 12, 13, 14, 16, 17, 19, 21, 23, 25, 28, 31, 34, 37, 41, 45,
            50, 55, 60, 66, 73, 80, 88, 97, 107, 118, 130, 143, 157, 173, 190, 209, 230, 253, 279, 307,
            337, 371, 408, 449, 494, 544, 598, 658, 724, 796, 876, 963, 1060, 1166, 1282, 1411, 1552, 1707,
            1878, 2066, 2272, 2499, 2749, 3024, 3327, 3660, 4026, 4428, 4871, 5358, 5894, 6484, 7132, 7845,
            8630, 9493, 10442, 11487, 12635, 13899, 15289, 16818, 18500, 20350, 22385, 24623, 27086, 29794, 32767};

    /** 圧縮側の状態（前のフレームから引き継ぐと音がなめらかになる） */
    private int encPredictor;
    private int encIndex;

    /** 320サンプルを圧縮する。 */
    public byte[] encode(short[] pcm) {
        byte[] out = new byte[FRAME_BYTES];
        out[0] = (byte) (encPredictor & 0xFF);
        out[1] = (byte) ((encPredictor >> 8) & 0xFF);
        out[2] = (byte) encIndex;
        int predictor = encPredictor;
        int index = encIndex;
        for (int i = 0; i < FRAME_SAMPLES; i++) {
            int step = STEP_TABLE[index];
            int diff = pcm[i] - predictor;
            int code = 0;
            if (diff < 0) {
                code = 8;
                diff = -diff;
            }
            int delta = step >> 3;
            if (diff >= step) {
                code |= 4;
                diff -= step;
                delta += step;
            }
            step >>= 1;
            if (diff >= step) {
                code |= 2;
                diff -= step;
                delta += step;
            }
            step >>= 1;
            if (diff >= step) {
                code |= 1;
                delta += step;
            }
            predictor += (code & 8) != 0 ? -delta : delta;
            predictor = clamp16(predictor);
            index = clampIndex(index + INDEX_TABLE[code]);
            int pos = 3 + (i >> 1);
            if ((i & 1) == 0) {
                out[pos] = (byte) code;
            } else {
                out[pos] |= (byte) (code << 4);
            }
        }
        encPredictor = predictor;
        encIndex = index;
        return out;
    }

    /** 圧縮側の状態を戻す（放送を始めるたびに呼ぶ）。 */
    public void reset() {
        encPredictor = 0;
        encIndex = 0;
    }

    /** 1つ分を元に戻す。形がおかしければ null。 */
    public static short[] decode(byte[] in) {
        if (in == null || in.length != FRAME_BYTES) {
            return null;
        }
        int predictor = (short) ((in[0] & 0xFF) | (in[1] << 8));
        int index = clampIndex(in[2]);
        short[] pcm = new short[FRAME_SAMPLES];
        for (int i = 0; i < FRAME_SAMPLES; i++) {
            int b = in[3 + (i >> 1)] & 0xFF;
            int code = (i & 1) == 0 ? (b & 0x0F) : (b >> 4);
            int step = STEP_TABLE[index];
            int delta = step >> 3;
            if ((code & 4) != 0) {
                delta += step;
            }
            if ((code & 2) != 0) {
                delta += step >> 1;
            }
            if ((code & 1) != 0) {
                delta += step >> 2;
            }
            predictor += (code & 8) != 0 ? -delta : delta;
            predictor = clamp16(predictor);
            index = clampIndex(index + INDEX_TABLE[code]);
            pcm[i] = (short) predictor;
        }
        return pcm;
    }

    private static int clamp16(int v) {
        return v > 32767 ? 32767 : (v < -32768 ? -32768 : v);
    }

    private static int clampIndex(int v) {
        return v < 0 ? 0 : (v > 88 ? 88 : v);
    }
}
