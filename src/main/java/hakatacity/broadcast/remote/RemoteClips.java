package hakatacity.broadcast.remote;

import hakatacity.broadcast.audio.AdpcmCodec;
import hakatacity.core.ServerConfig;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 遠隔放送で流す音声（サーバー側）。
 *  ・"chime" … modに内蔵の「ピンポーン」（仮の音声）
 *  ・それ以外 … config/sae_hakatacity/sounds/ に置いた .wav ファイル（拡張子を除いた名前で指定）
 * どれも 16kHz・モノラルにそろえて覚えておく（ファイルが更新されたら読み直す）。
 */
public final class RemoteClips {

    public static final String CHIME = "chime";
    /** 1つの音声の長さの上限（秒） */
    private static final int MAX_SECONDS = 120;

    private static final Map<String, short[]> CACHE = new HashMap<String, short[]>();
    private static final Map<String, Long> CACHE_TIME = new HashMap<String, Long>();

    private RemoteClips() {
    }

    public static File soundsDir() {
        File base = ServerConfig.configDir != null ? ServerConfig.configDir : new File("config");
        File dir = new File(new File(base, "sae_hakatacity"), "sounds");
        if (!dir.isDirectory()) {
            dir.mkdirs();
        }
        return dir;
    }

    /** 選べる音声の名前（先頭は内蔵チャイム、残りは .wav ファイルの名前順）。 */
    public static List<String> names() {
        List<String> list = new ArrayList<String>();
        list.add(CHIME);
        File[] files = soundsDir().listFiles();
        if (files != null) {
            List<String> wav = new ArrayList<String>();
            for (File f : files) {
                String n = f.getName();
                if (f.isFile() && n.toLowerCase().endsWith(".wav")) {
                    wav.add(n.substring(0, n.length() - 4));
                }
            }
            String[] arr = wav.toArray(new String[0]);
            Arrays.sort(arr, String.CASE_INSENSITIVE_ORDER);
            list.addAll(Arrays.asList(arr));
        }
        return list;
    }

    /** 音声を読み込む。読めなければ null。 */
    public static synchronized short[] load(String name) {
        if (name == null || name.isEmpty() || CHIME.equals(name)) {
            short[] c = CACHE.get(CHIME);
            if (c == null) {
                c = makeChime();
                CACHE.put(CHIME, c);
            }
            return c;
        }
        if (name.contains("/") || name.contains("\\") || name.contains("..")) {
            return null;
        }
        File f = new File(soundsDir(), name + ".wav");
        if (!f.isFile()) {
            return null;
        }
        Long t = CACHE_TIME.get(name);
        if (t != null && t == f.lastModified() && CACHE.containsKey(name)) {
            return CACHE.get(name);
        }
        short[] pcm = readWav(f);
        if (pcm != null) {
            CACHE.put(name, pcm);
            CACHE_TIME.put(name, f.lastModified());
        }
        return pcm;
    }

    /** .wav を 16kHz・モノラルの音にする。 */
    private static short[] readWav(File f) {
        AudioInputStream in = null;
        try {
            in = AudioSystem.getAudioInputStream(f);
            AudioFormat src = in.getFormat();
            AudioFormat pcm16 = new AudioFormat(AudioFormat.Encoding.PCM_SIGNED, src.getSampleRate(), 16,
                    src.getChannels(), src.getChannels() * 2, src.getSampleRate(), false);
            AudioInputStream conv = AudioSystem.getAudioInputStream(pcm16, in);
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = conv.read(buf)) > 0) {
                bos.write(buf, 0, n);
            }
            conv.close();
            byte[] data = bos.toByteArray();
            int ch = Math.max(1, src.getChannels());
            int frames = data.length / (2 * ch);
            double[] mono = new double[frames];
            for (int i = 0; i < frames; i++) {
                double sum = 0.0D;
                for (int c = 0; c < ch; c++) {
                    int o = (i * ch + c) * 2;
                    sum += (short) ((data[o] & 0xFF) | (data[o + 1] << 8));
                }
                mono[i] = sum / ch / 32768.0D;
            }
            return resample(mono, src.getSampleRate());
        } catch (Exception e) {
            System.err.println("[HakataCity] Could not read " + f + ": " + e);
            return null;
        } finally {
            if (in != null) {
                try {
                    in.close();
                } catch (Exception ignored) {
                    // 閉じられなくてもよい
                }
            }
        }
    }

    /** 16kHz にそろえる（下げるときは先に高い音を削る）。 */
    static short[] resample(double[] in, double rate) {
        double target = AdpcmCodec.SAMPLE_RATE;
        if (rate > target) {
            double a = 1.0D - Math.exp(-2.0D * Math.PI * 6000.0D / rate);
            double s1 = 0.0D, s2 = 0.0D;
            for (int i = 0; i < in.length; i++) {
                s1 += a * (in[i] - s1);
                s2 += a * (s1 - s2);
                in[i] = s2;
            }
        }
        double step = rate / target;
        int outLen = (int) Math.min((long) (in.length / step), (long) MAX_SECONDS * AdpcmCodec.SAMPLE_RATE);
        short[] out = new short[outLen];
        for (int i = 0; i < outLen; i++) {
            double pos = i * step;
            int i0 = (int) pos;
            double fr = pos - i0;
            double v0 = in[Math.min(i0, in.length - 1)];
            double v1 = in[Math.min(i0 + 1, in.length - 1)];
            double v = v0 + (v1 - v0) * fr;
            out[i] = (short) Math.max(-32768, Math.min(32767, Math.round(v * 32767.0D)));
        }
        return out;
    }

    /** 内蔵の「ピンポーン」（高い音→低い音、それぞれ減衰する鐘のような音）。 */
    private static short[] makeChime() {
        int rate = AdpcmCodec.SAMPLE_RATE;
        double[] freqs = {830.0D, 660.0D};
        double[] starts = {0.0D, 0.55D};
        int len = (int) (rate * 2.0D);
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
