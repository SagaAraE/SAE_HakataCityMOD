package hakatacity.client.audio;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import hakatacity.broadcast.audio.AdpcmCodec;
import hakatacity.client.ClientConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.ISound;
import net.minecraft.client.audio.SoundCategory;
import net.minecraft.client.audio.SoundEventAccessorComposite;
import net.minecraft.client.audio.SoundPoolEntry;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.event.sound.PlaySoundSourceEvent;
import paulscode.sound.SoundBuffer;
import paulscode.sound.codecs.CodecJOrbis;

import javax.sound.sampled.AudioFormat;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.net.URLConnection;
import java.net.URLStreamHandler;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.LinkedBlockingQueue;

/**
 * マイクに入る環境音（クライアント）。
 * いまゲームで鳴っている音（走行音・ドア・警笛など）のうち、自分に近い順に最大4つを、
 * 同じ音声ファイルを読み込んで鳴らし直し、少しだけマイクの音に混ぜる。
 * 車掌マイクで送信している間と、マイクテストの間だけ混ぜる。混ぜる量は設定画面で変えられ、
 * 0% にすると音を調べる処理も読み込みも止める（重いときの軽量化）。
 *
 *  ・メインスレッド：鳴り始めた音を覚え（PlaySoundSourceEvent）、毎tick 鳴っている音の距離・音量・高さを更新する
 *  ・読み込みスレッド：.ogg を 16kHz・モノラルにして覚えておく
 *  ・マイクのスレッド：20ms ごとに、選ばれた音を混ぜる
 */
public final class EnvSound {

    private static final int MAX_VOICES = 4;
    private static final int RATE = AdpcmCodec.SAMPLE_RATE;
    /** 覚えておく音声の合計の上限（サンプル数。約32MB） */
    private static final long MAX_CACHE_SAMPLES = 16L * 1024L * 1024L;
    /** 1つの音声の長さの上限（秒） */
    private static final int MAX_SECONDS = 60;

    /** 混ぜる1つ分の音 */
    static final class Voice {
        final ISound sound;
        final ResourceLocation file;
        final boolean repeat;
        final long startMs;
        final float entryVolume;
        final float entryPitch;
        volatile float gain;
        volatile float pitch;
        double pos = -1.0D; // マイクのスレッドだけが使う

        Voice(ISound sound, ResourceLocation file, boolean repeat, long startMs, float entryVolume, float entryPitch) {
            this.sound = sound;
            this.file = file;
            this.repeat = repeat;
            this.startMs = startMs;
            this.entryVolume = entryVolume;
            this.entryPitch = entryPitch;
        }
    }

    /** 鳴り始めた音と、その時刻（メインスレッドだけが使う） */
    private static final Map<ISound, Long> TRACKED = new IdentityHashMap<ISound, Long>();
    private static final Map<ISound, Voice> VOICES = new IdentityHashMap<ISound, Voice>();
    /** マイクのスレッドが使う、今混ぜる音 */
    private static volatile Voice[] active = new Voice[0];

    /** 読み込んだ音声（16kHz・モノラル）。読み込み中・失敗は空の配列 */
    private static final Map<ResourceLocation, short[]> CACHE =
            Collections.synchronizedMap(new LinkedHashMap<ResourceLocation, short[]>(16, 0.75F, true));
    private static final short[] LOADING = new short[0];
    private static long cachedSamples;
    private static final LinkedBlockingQueue<ResourceLocation> LOAD_QUEUE = new LinkedBlockingQueue<ResourceLocation>();
    private static Thread loader;
    private static volatile boolean codecMissing;

    private EnvSound() {
    }

    private static float amount() {
        return ClientConfig.envVolume / 100F;
    }

    // ---------------------------------------------------------------- メインスレッド

    /** 鳴り始めた音を覚える（Forge のイベント）。 */
    public static final class Listener {
        @SubscribeEvent
        public void onPlaySound(PlaySoundSourceEvent event) {
            if (amount() <= 0F || codecMissing || event.sound == null) {
                return;
            }
            TRACKED.put(event.sound, System.currentTimeMillis());
        }
    }

    /** 毎tick呼ぶ。 */
    public static void tick() {
        if (amount() <= 0F || codecMissing) {
            if (!TRACKED.isEmpty() || active.length > 0) {
                TRACKED.clear();
                VOICES.clear();
                active = new Voice[0];
            }
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        EntityPlayer player = mc.thePlayer;
        if (player == null || mc.getSoundHandler() == null) {
            TRACKED.clear();
            VOICES.clear();
            active = new Voice[0];
            return;
        }
        // 鳴り終わった音を忘れる
        Iterator<Map.Entry<ISound, Long>> it = TRACKED.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<ISound, Long> e = it.next();
            boolean playing;
            try {
                playing = mc.getSoundHandler().isSoundPlaying(e.getKey());
            } catch (RuntimeException ex) {
                playing = false;
            }
            if (!playing) {
                VOICES.remove(e.getKey());
                it.remove();
            }
        }
        // 距離と音量から、聞こえる大きさを求めて、大きい順に最大4つ選ぶ
        final Map<ISound, Float> gains = new HashMap<ISound, Float>();
        for (ISound s : TRACKED.keySet()) {
            float g = audibleGain(s, player);
            if (g > 0.001F) {
                gains.put(s, g);
            }
        }
        List<ISound> order = new ArrayList<ISound>(gains.keySet());
        Collections.sort(order, new Comparator<ISound>() {
            @Override
            public int compare(ISound a, ISound b) {
                return Float.compare(gains.get(b), gains.get(a));
            }
        });
        List<Voice> chosen = new ArrayList<Voice>();
        for (ISound s : order) {
            if (chosen.size() >= MAX_VOICES) {
                break;
            }
            Voice v = VOICES.get(s);
            if (v == null) {
                v = makeVoice(s);
                if (v == null) {
                    continue;
                }
                VOICES.put(s, v);
            }
            v.gain = gains.get(s) * v.entryVolume;
            float p = s.getPitch() * v.entryPitch;
            v.pitch = p > 0.05F ? p : 1.0F;
            requestLoad(v.file);
            chosen.add(v);
        }
        active = chosen.toArray(new Voice[0]);
    }

    /** Minecraft と同じ距離での小さくなり方（16ブロック × 音量 で0になる）。 */
    private static float audibleGain(ISound s, EntityPlayer player) {
        float vol = s.getVolume();
        if (s.getAttenuationType() == ISound.AttenuationType.NONE) {
            return Math.min(1F, vol);
        }
        double dx = s.getXPosF() - player.posX;
        double dy = s.getYPosF() - player.posY;
        double dz = s.getZPosF() - player.posZ;
        double d = Math.sqrt(dx * dx + dy * dy + dz * dz);
        double range = 16.0D * Math.max(1.0F, vol);
        return (float) (Math.min(1.0F, vol) * Math.max(0.0D, 1.0D - d / range));
    }

    private static Voice makeVoice(ISound s) {
        try {
            SoundEventAccessorComposite acc = Minecraft.getMinecraft().getSoundHandler()
                    .getSound(s.getPositionedSoundLocation());
            if (acc == null) {
                return null;
            }
            if (acc.getSoundCategory() == SoundCategory.MUSIC || acc.getSoundCategory() == SoundCategory.RECORDS) {
                return null; // 音楽・レコードは混ぜない
            }
            SoundPoolEntry entry = acc.func_148720_g();
            if (entry == null) {
                return null;
            }
            ResourceLocation loc = entry.getSoundPoolEntryLocation();
            ResourceLocation file = new ResourceLocation(loc.getResourceDomain(),
                    "sounds/" + loc.getResourcePath() + ".ogg");
            Long start = TRACKED.get(s);
            return new Voice(s, file, s.canRepeat(), start != null ? start : System.currentTimeMillis(),
                    (float) entry.getVolume(), (float) entry.getPitch());
        } catch (RuntimeException e) {
            return null;
        }
    }

    // ---------------------------------------------------------------- 読み込み

    private static void requestLoad(ResourceLocation file) {
        if (CACHE.containsKey(file)) {
            return;
        }
        CACHE.put(file, LOADING);
        LOAD_QUEUE.add(file);
        synchronized (EnvSound.class) {
            if (loader == null || !loader.isAlive()) {
                loader = new Thread(new Runnable() {
                    @Override
                    public void run() {
                        loadLoop();
                    }
                }, "HakataCity EnvSound");
                loader.setDaemon(true);
                loader.start();
            }
        }
    }

    private static void loadLoop() {
        while (true) {
            ResourceLocation file;
            try {
                file = LOAD_QUEUE.take();
            } catch (InterruptedException e) {
                return;
            }
            short[] pcm = null;
            try {
                pcm = decode(file);
            } catch (NoClassDefFoundError e) {
                codecMissing = true; // 音声を読み込む部品が無い環境では環境音を使わない
            } catch (Throwable t) {
                pcm = null;
            }
            CACHE.put(file, pcm != null ? pcm : LOADING);
            if (pcm != null) {
                synchronized (CACHE) {
                    cachedSamples += pcm.length;
                    Iterator<Map.Entry<ResourceLocation, short[]>> it = CACHE.entrySet().iterator();
                    while (cachedSamples > MAX_CACHE_SAMPLES && it.hasNext()) {
                        Map.Entry<ResourceLocation, short[]> e = it.next();
                        if (e.getValue() != LOADING && !e.getKey().equals(file)) {
                            cachedSamples -= e.getValue().length;
                            it.remove();
                        }
                    }
                }
            }
        }
    }

    /** .ogg を 16kHz・モノラルにする（Minecraft と同じ読み込み部品 CodecJOrbis を使う）。 */
    private static short[] decode(final ResourceLocation file) throws IOException {
        URL url = new URL(null, "hakataenv:" + file, new URLStreamHandler() {
            @Override
            protected URLConnection openConnection(URL u) {
                return new URLConnection(u) {
                    @Override
                    public void connect() {
                    }

                    @Override
                    public InputStream getInputStream() throws IOException {
                        return Minecraft.getMinecraft().getResourceManager().getResource(file).getInputStream();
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
        boolean big = smoother(data, ch, frames, true) < smoother(data, ch, frames, false);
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

    private static double smoother(byte[] d, int ch, int frames, boolean big) {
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

    // ---------------------------------------------------------------- マイクのスレッド

    /** 20ms 分のマイクの音に、環境音を混ぜる。 */
    public static void mixInto(short[] frame) {
        float amt = amount();
        Voice[] voices = active;
        if (amt <= 0F || voices.length == 0) {
            return;
        }
        float[] acc = new float[frame.length];
        boolean any = false;
        long now = System.currentTimeMillis();
        for (Voice v : voices) {
            short[] pcm = CACHE.get(v.file);
            if (pcm == null || pcm.length < 2) {
                continue;
            }
            float g = v.gain * amt;
            float pitch = v.pitch;
            if (v.pos < 0.0D) {
                // 途中から混ぜ始めるときは、鳴り始めてからの時間に合わせる
                v.pos = (now - v.startMs) / 1000.0D * RATE * pitch;
                if (v.repeat) {
                    v.pos %= pcm.length;
                }
            }
            for (int i = 0; i < frame.length; i++) {
                if (v.pos >= pcm.length - 1) {
                    if (!v.repeat) {
                        break;
                    }
                    v.pos -= pcm.length - 1;
                }
                int i0 = (int) v.pos;
                double fr = v.pos - i0;
                acc[i] += (float) ((pcm[i0] + (pcm[i0 + 1] - pcm[i0]) * fr) * g);
                v.pos += pitch;
            }
            any = true;
        }
        if (!any) {
            return;
        }
        for (int i = 0; i < frame.length; i++) {
            int v = Math.round(frame[i] + acc[i]);
            frame[i] = (short) (v > 32767 ? 32767 : (v < -32768 ? -32768 : v));
        }
    }
}
