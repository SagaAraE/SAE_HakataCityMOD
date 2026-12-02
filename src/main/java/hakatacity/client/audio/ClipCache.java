package hakatacity.client.audio;

import hakatacity.broadcast.announce.AnnounceIndex;
import hakatacity.broadcast.audio.AdpcmCodec;
import net.minecraft.client.Minecraft;
import net.minecraft.util.ResourceLocation;
import paulscode.sound.SoundBuffer;
import paulscode.sound.codecs.CodecJOrbis;

import javax.sound.sampled.AudioFormat;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.net.URLConnection;
import java.net.URLStreamHandler;
import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.LinkedBlockingQueue;

/**
 * 遠隔放送の部品の音声（クライアント）。
 * リソースパックの .ogg を、Minecraft と同じ読み込み部品（CodecJOrbis）で読み、16kHz・モノラルにして覚えておく。
 * 読み込みは専用スレッドで行う。読めなかった音声（リソースパックが無いなど）は「無い」と覚える。
 */
public final class ClipCache {

    private static final int RATE = AdpcmCodec.SAMPLE_RATE;
    /** 覚えておく合計の上限（サンプル数、約64MB） */
    private static final long MAX_SAMPLES = 32L * 1024L * 1024L;
    private static final int MAX_SECONDS = 180;

    /** 読み込み中の印・読めなかった印 */
    private static final short[] LOADING = new short[0];
    private static final short[] MISSING = new short[0];

    private static final Map<String, short[]> CACHE =
            Collections.synchronizedMap(new LinkedHashMap<String, short[]>(16, 0.75F, true));
    private static long total;
    private static final LinkedBlockingQueue<String> QUEUE = new LinkedBlockingQueue<String>();
    private static Thread loader;

    private ClipCache() {
    }

    /** 読み込んだ音声。まだなら読み込みを頼んで null。読めなかった音声は空の配列。 */
    public static short[] get(String name) {
        short[] v = CACHE.get(name);
        if (v == null) {
            request(name);
            return null;
        }
        if (v == LOADING) {
            return null;
        }
        return v;
    }

    /** 先に読み込んでおく。 */
    public static void request(String name) {
        synchronized (CACHE) {
            if (CACHE.containsKey(name)) {
                return;
            }
            CACHE.put(name, LOADING);
        }
        QUEUE.add(name);
        synchronized (ClipCache.class) {
            if (loader == null || !loader.isAlive()) {
                loader = new Thread(new Runnable() {
                    @Override
                    public void run() {
                        loop();
                    }
                }, "HakataCity Clips");
                loader.setDaemon(true);
                loader.start();
            }
        }
    }

    private static void loop() {
        while (true) {
            String name;
            try {
                name = QUEUE.take();
            } catch (InterruptedException e) {
                return;
            }
            short[] pcm;
            try {
                pcm = load(name);
            } catch (Throwable t) {
                pcm = null;
            }
            synchronized (CACHE) {
                CACHE.put(name, pcm != null && pcm.length > 0 ? pcm : MISSING);
                if (pcm != null) {
                    total += pcm.length;
                    Iterator<Map.Entry<String, short[]>> it = CACHE.entrySet().iterator();
                    while (total > MAX_SAMPLES && it.hasNext()) {
                        Map.Entry<String, short[]> e = it.next();
                        if (e.getValue() != LOADING && !e.getKey().equals(name)) {
                            total -= e.getValue().length;
                            it.remove();
                        }
                    }
                }
            }
        }
    }

    private static short[] load(String name) throws IOException {
        if (AnnounceIndex.CHIME.equals(name)) {
            return AnnounceIndex.makeChime();
        }
        String file = AnnounceIndex.file(name);
        if (file == null) {
            return null;
        }
        final ResourceLocation loc = new ResourceLocation("minecraft", "sounds/" + file + ".ogg");
        URL url = new URL(null, "hakataclip:" + loc, new URLStreamHandler() {
            @Override
            protected URLConnection openConnection(URL u) {
                return new URLConnection(u) {
                    @Override
                    public void connect() {
                    }

                    @Override
                    public InputStream getInputStream() throws IOException {
                        return Minecraft.getMinecraft().getResourceManager().getResource(loc).getInputStream();
                    }
                };
            }
        });
        CodecJOrbis codec = new CodecJOrbis();
        if (!codec.initialize(url)) {
            return null;
        }
        SoundBuffer buf = codec.readAll();
        codec.cleanup();
        if (buf == null || buf.audioData == null || buf.audioFormat == null) {
            return null;
        }
        AudioFormat fmt = buf.audioFormat;
        int ch = Math.max(1, fmt.getChannels());
        byte[] data = buf.audioData;
        int frames = data.length / (2 * ch);
        // バイトの並び（エンディアン）は、なめらかな方を選ぶ（読み込み部品の設定に左右されないように）
        boolean big = roughness(data, ch, frames, true) < roughness(data, ch, frames, false);
        double[] mono = new double[frames];
        for (int i = 0; i < frames; i++) {
            double sum = 0.0D;
            for (int c = 0; c < ch; c++) {
                sum += sample(data, (i * ch + c) * 2, big);
            }
            mono[i] = sum / ch / 32768.0D;
        }
        return resample(mono, fmt.getSampleRate());
    }

    private static int sample(byte[] d, int o, boolean big) {
        return big ? (short) ((d[o] << 8) | (d[o + 1] & 0xFF)) : (short) ((d[o] & 0xFF) | (d[o + 1] << 8));
    }

    private static double roughness(byte[] d, int ch, int frames, boolean big) {
        double sum = 0.0D;
        int n = Math.min(frames, 20000);
        int prev = 0;
        for (int i = 0; i < n; i++) {
            int v = sample(d, i * ch * 2, big);
            sum += Math.abs(v - prev);
            prev = v;
        }
        return sum;
    }

    private static short[] resample(double[] in, double rate) {
        if (in.length == 0) {
            return null;
        }
        if (rate > RATE) {
            double a = 1.0D - Math.exp(-2.0D * Math.PI * 6000.0D / rate);
            double s1 = 0.0D, s2 = 0.0D;
            for (int i = 0; i < in.length; i++) {
                s1 += a * (in[i] - s1);
                s2 += a * (s1 - s2);
                in[i] = s2;
            }
        }
        double step = rate / RATE;
        int outLen = (int) Math.min((long) (in.length / step), (long) MAX_SECONDS * RATE);
        short[] out = new short[outLen];
        for (int i = 0; i < outLen; i++) {
            double pos = i * step;
            int i0 = (int) pos;
            double fr = pos - i0;
            double v0 = in[Math.min(i0, in.length - 1)];
            double v1 = in[Math.min(i0 + 1, in.length - 1)];
            out[i] = (short) Math.max(-32768, Math.min(32767, Math.round((v0 + (v1 - v0) * fr) * 32767.0D)));
        }
        return out;
    }
}
