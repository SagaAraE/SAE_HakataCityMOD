package hakatacity.broadcast.announce;

import hakatacity.broadcast.audio.AdpcmCodec;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.HashMap;
import java.util.Map;

/**
 * 遠隔放送で流せる音声の一覧（サーバー・クライアント共通）。
 * リソースパック（HakataCityRpack）の音声名・ファイル・長さを、mod の中の sounds.tsv から読む。
 * サーバーは長さだけを使い（順番待ち・連続再生の区切り）、音声そのものは各プレイヤーのリソースパックから鳴らす。
 * "chime" は mod 内蔵の「ピンポーン」。
 */
public final class AnnounceIndex {

    public static final String CHIME = "chime";
    public static final int CHIME_MS = 2000;
    /** 1つのパターンに並べられる部品の数 */
    public static final int MAX_PARTS = 16;
    /** パターンの数（レッドストーン信号の強さ 1〜15） */
    public static final int PATTERNS = 15;

    private static final Map<String, String> FILES = new HashMap<String, String>();
    private static final Map<String, Integer> LENGTHS = new HashMap<String, Integer>();
    private static boolean loaded;

    private AnnounceIndex() {
    }

    private static synchronized void load() {
        if (loaded) {
            return;
        }
        loaded = true;
        InputStream in = AnnounceIndex.class.getResourceAsStream("/assets/sae_hakatacity/announce/sounds.tsv");
        if (in == null) {
            return;
        }
        try {
            BufferedReader r = new BufferedReader(new InputStreamReader(in, "UTF-8"));
            String line;
            while ((line = r.readLine()) != null) {
                if (line.isEmpty() || line.startsWith("#")) {
                    continue;
                }
                String[] c = line.split("\t");
                if (c.length >= 3) {
                    FILES.put(c[0], c[1]);
                    LENGTHS.put(c[0], Integer.parseInt(c[2].trim()));
                }
            }
            r.close();
        } catch (Exception e) {
            System.err.println("[HakataCity] Could not read sounds.tsv: " + e);
        }
    }

    /** 流せる音声か。 */
    public static boolean exists(String name) {
        load();
        return CHIME.equals(name) || FILES.containsKey(name);
    }

    /** 長さ（ミリ秒）。知らない音声は 0。 */
    public static int lengthMs(String name) {
        load();
        if (CHIME.equals(name)) {
            return CHIME_MS;
        }
        Integer v = LENGTHS.get(name);
        return v != null ? v : 0;
    }

    /** リソースパック内のファイル（sounds/ 以下、拡張子なし）。内蔵チャイム・知らない音声は null。 */
    public static String file(String name) {
        load();
        return FILES.get(name);
    }

    /** 並べた部品の長さの合計（ミリ秒）。 */
    public static int totalMs(Iterable<String> parts) {
        int sum = 0;
        for (String p : parts) {
            sum += lengthMs(p);
        }
        return sum;
    }

    /** 内蔵の「ピンポーン」（高い音→低い音、それぞれ減衰する鐘のような音）。16kHz・モノラル。 */
    public static short[] makeChime() {
        int rate = AdpcmCodec.SAMPLE_RATE;
        double[] freqs = {830.0D, 660.0D};
        double[] starts = {0.0D, 0.55D};
        int len = rate * CHIME_MS / 1000;
        short[] out = new short[len];
        for (int i = 0; i < len; i++) {
            double t = i / (double) rate;
            double v = 0.0D;
            for (int k = 0; k < freqs.length; k++) {
                double tt = t - starts[k];
                if (tt < 0.0D) {
                    continue;
                }
                double env = Math.exp(-tt * 3.0D) * Math.min(1.0D, tt / 0.005D);
                double w = 2.0D * Math.PI * freqs[k] * tt;
                v += env * (Math.sin(w) + 0.3D * Math.sin(2.0D * w) + 0.1D * Math.sin(3.0D * w));
            }
            out[i] = (short) Math.round(Math.max(-1.0D, Math.min(1.0D, v * 0.4D)) * 32767.0D);
        }
        return out;
    }
}
