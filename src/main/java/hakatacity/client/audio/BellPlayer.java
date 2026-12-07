package hakatacity.client.audio;

import cpw.mods.fml.relauncher.ReflectionHelper;
import hakatacity.broadcast.train.TrainCompat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.SoundHandler;
import net.minecraft.client.audio.SoundManager;
import net.minecraft.entity.Entity;
import paulscode.sound.SoundSystem;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.net.URLConnection;
import java.net.URLStreamHandler;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * 乗務員室のベル（クライアント側）。
 * その車両のモデルが入っている zip（mods フォルダ）の中の「jilinjilin.ogg」を鳴らす。
 * 見つからなければ mod に同梱の音を鳴らす（メッセージは出さない）。
 * マイクの音声の経路（16kHz）には通さず、Minecraft の音の仕組みで元の音質・ファイルの音量のまま鳴らす。
 */
public final class BellPlayer {

    private static final String BELL_FILE = "jilinjilin.ogg";
    private static final String DEFAULT_RES = "/assets/sae_hakatacity/sounds/jilinjilin_def.ogg";
    private static final Pattern TRAIN_NAME = Pattern.compile("\"trainName\"\\s*:\\s*\"([^\"]+)\"");

    /** 鳴らす予定（ネットワークのスレッドから受け取り、ゲームのスレッドで鳴らす） */
    private static final ConcurrentLinkedQueue<Integer> PENDING = new ConcurrentLinkedQueue<Integer>();
    /** 車両のモデル名 → その zip のベルの音（索引を作り終えたあと） */
    private static final Map<String, byte[]> BY_MODEL = new ConcurrentHashMap<String, byte[]>();
    private static volatile boolean indexed;
    private static volatile Thread indexer;
    private static byte[] defaultBell;
    private static int counter;

    private BellPlayer() {
    }

    public static void enqueue(int carId) {
        PENDING.add(carId);
    }

    /** 毎tick（ゲームのスレッド）で呼ぶ。 */
    public static void tick() {
        Integer id;
        while ((id = PENDING.poll()) != null) {
            try {
                play(id);
            } catch (Throwable ignored) {
                // 鳴らせなくても何もしない
            }
        }
    }

    private static void play(int carId) throws IOException {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.theWorld == null || mc.thePlayer == null) {
            return;
        }
        byte[] data = null;
        Entity car = mc.theWorld.getEntityByID(carId);
        String model = car != null ? TrainCompat.getModelName(car) : null;
        if (!indexed) {
            startIndex();
        } else if (model != null) {
            data = BY_MODEL.get(model);
        }
        if (data == null) {
            data = defaultBell();
        }
        if (data == null) {
            return;
        }
        playBytes(data, (float) mc.thePlayer.posX, (float) mc.thePlayer.posY, (float) mc.thePlayer.posZ, 0, 0.0F);
    }

    /**
     * 音のファイル（ogg の中身）を Minecraft の音の仕組みでそのまま鳴らす（ゲームのスレッドから呼ぶ）。
     * @param attModel 0 = 距離で小さくならない、2 = dist ブロックで聞こえなくなるまで小さくなる
     */
    public static void playBytes(final byte[] bytes, float x, float y, float z, int attModel, float dist) {
        SoundSystem snd = soundSystem();
        if (snd == null || bytes == null) {
            return;
        }
        String id = "sae_snd_" + (counter++) + ".ogg";
        URL url;
        try {
            url = new URL(null, "saesnd:" + id, new URLStreamHandler() {
                @Override
                protected URLConnection openConnection(URL u) {
                    return new URLConnection(u) {
                        @Override
                        public void connect() {
                        }

                        @Override
                        public InputStream getInputStream() {
                            return new ByteArrayInputStream(bytes);
                        }
                    };
                }
            });
        } catch (IOException e) {
            return;
        }
        String source = snd.quickPlay(false, url, id, false, x, y, z, attModel, dist);
        if (source != null) {
            snd.setVolume(source, 1.0F);
        }
    }

    /** mod に入っている音のファイルを読む */
    public static byte[] readResource(String path) {
        InputStream in = BellPlayer.class.getResourceAsStream(path);
        if (in == null) {
            return null;
        }
        try {
            try {
                return readAll(in);
            } finally {
                in.close();
            }
        } catch (IOException e) {
            return null;
        }
    }

    private static SoundSystem soundSystem() {
        try {
            SoundHandler handler = Minecraft.getMinecraft().getSoundHandler();
            SoundManager manager = ReflectionHelper.getPrivateValue(SoundHandler.class, handler,
                    "sndManager", "field_147694_f");
            boolean loaded = ReflectionHelper.<Boolean, SoundManager>getPrivateValue(SoundManager.class, manager,
                    "loaded", "field_148617_f");
            if (!loaded) {
                return null;
            }
            return ReflectionHelper.getPrivateValue(SoundManager.class, manager, "sndSystem", "field_148620_e");
        } catch (Throwable t) {
            return null;
        }
    }

    private static synchronized byte[] defaultBell() throws IOException {
        if (defaultBell == null) {
            InputStream in = BellPlayer.class.getResourceAsStream(DEFAULT_RES);
            if (in == null) {
                return null;
            }
            try {
                defaultBell = readAll(in);
            } finally {
                in.close();
            }
        }
        return defaultBell;
    }

    // ---------------------------------------------------------------- 車両の zip の索引

    public static synchronized void startIndex() {
        if (indexed || (indexer != null && indexer.isAlive())) {
            return;
        }
        indexer = new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    buildIndex();
                } catch (Throwable ignored) {
                    // 索引が作れなければ、同梱の音だけ鳴らす
                }
                indexed = true;
            }
        }, "HakataCity Bell Index");
        indexer.setDaemon(true);
        indexer.start();
    }

    private static void buildIndex() {
        File mods = new File(Minecraft.getMinecraft().mcDataDir, "mods");
        List<File> zips = new ArrayList<File>();
        collectZips(mods, zips, 0);
        for (File f : zips) {
            try {
                indexZip(f, Charset.forName("UTF-8"));
            } catch (Throwable t) {
                try {
                    indexZip(f, Charset.forName("MS932"));
                } catch (Throwable ignored) {
                    // 読めない zip は飛ばす
                }
            }
        }
    }

    private static void collectZips(File dir, List<File> out, int depth) {
        File[] files = dir.listFiles();
        if (files == null) {
            return;
        }
        for (File f : files) {
            if (f.isDirectory() && depth < 1) {
                collectZips(f, out, depth + 1);
            } else if (f.isFile() && f.getName().toLowerCase().endsWith(".zip")) {
                out.add(f);
            }
        }
    }

    private static void indexZip(File file, Charset charset) throws IOException {
        ZipFile zip = new ZipFile(file, charset);
        try {
            Map<String, ZipEntry> bells = new HashMap<String, ZipEntry>(); // フォルダ → ベル
            List<ZipEntry> jsons = new ArrayList<ZipEntry>();
            Enumeration<? extends ZipEntry> en = zip.entries();
            while (en.hasMoreElements()) {
                ZipEntry e = en.nextElement();
                if (e.isDirectory()) {
                    continue;
                }
                String name = e.getName().replace('\\', '/');
                String lower = name.toLowerCase();
                if (lower.equals(BELL_FILE) || lower.endsWith("/" + BELL_FILE)) {
                    bells.put(dirOf(name), e);
                } else if (lower.endsWith(".json")) {
                    jsons.add(e);
                }
            }
            if (bells.isEmpty()) {
                return;
            }
            ZipEntry first = bells.values().iterator().next();
            Map<ZipEntry, byte[]> loaded = new HashMap<ZipEntry, byte[]>();
            for (ZipEntry j : jsons) {
                byte[] raw = read(zip, j);
                for (String model : trainNames(raw)) {
                    String dir = dirOf(j.getName().replace('\\', '/'));
                    ZipEntry bell = bells.containsKey(dir) ? bells.get(dir) : first;
                    byte[] data = loaded.get(bell);
                    if (data == null) {
                        data = read(zip, bell);
                        loaded.put(bell, data);
                    }
                    if (!BY_MODEL.containsKey(model)) {
                        BY_MODEL.put(model, data);
                    }
                }
            }
        } finally {
            zip.close();
        }
    }

    /** 設定ファイルの trainName（UTF-8 と Shift_JIS の両方で読んでみる） */
    private static List<String> trainNames(byte[] raw) {
        List<String> names = new ArrayList<String>();
        for (String cs : new String[] {"UTF-8", "MS932"}) {
            Matcher m = TRAIN_NAME.matcher(new String(raw, Charset.forName(cs)));
            if (m.find() && !names.contains(m.group(1))) {
                names.add(m.group(1));
            }
        }
        return names;
    }

    private static String dirOf(String path) {
        int i = path.lastIndexOf('/');
        return i < 0 ? "" : path.substring(0, i);
    }

    private static byte[] read(ZipFile zip, ZipEntry e) throws IOException {
        InputStream in = zip.getInputStream(e);
        try {
            return readAll(in);
        } finally {
            in.close();
        }
    }

    private static byte[] readAll(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) {
            out.write(buf, 0, n);
        }
        return out.toByteArray();
    }
}
