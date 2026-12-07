package hakatacity.core;

import cpw.mods.fml.common.Loader;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * 車両の json に書かれた、RTM が読まない項目を読むための一覧（サーバー側）。
 * 起動時に mods フォルダの zip を調べ、"trainName" ごとに "doorChime" の値を覚える。
 * （RTM は知らない項目を読み捨てるため、RTM の設定からは取り出せない）
 */
public final class TrainJsonIndex {

    private static final Pattern TRAIN_NAME = Pattern.compile("\"trainName\"\\s*:\\s*\"([^\"]+)\"");
    private static final Pattern DOOR_CHIME =
            Pattern.compile("\"doorChime\"\\s*:\\s*\"?(true|false)\"?", Pattern.CASE_INSENSITIVE);

    /** trainName → "doorChime" が true か */
    private static final Map<String, Boolean> DOOR_CHIME_BY_NAME = new ConcurrentHashMap<String, Boolean>();
    private static volatile Thread indexer;

    private TrainJsonIndex() {
    }

    /** "doorChime": true が書かれた車両か（一覧を作り終わる前は false） */
    public static boolean doorChime(String trainName) {
        return trainName != null && Boolean.TRUE.equals(DOOR_CHIME_BY_NAME.get(trainName));
    }

    public static synchronized void start() {
        if (indexer != null) {
            return;
        }
        indexer = new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    build();
                } catch (Throwable ignored) {
                    // 作れなければ、どの車両も対象にしない
                }
            }
        }, "HakataCity Train Json Index");
        indexer.setDaemon(true);
        indexer.start();
    }

    private static void build() {
        File gameDir = Loader.instance().getConfigDir().getParentFile();
        File mods = new File(gameDir, "mods");
        List<File> zips = new ArrayList<File>();
        collect(mods, zips, 0);
        for (File f : zips) {
            try {
                scan(f, Charset.forName("UTF-8"));
            } catch (Throwable t) {
                try {
                    scan(f, Charset.forName("MS932"));
                } catch (Throwable ignored) {
                    // 読めない zip は飛ばす
                }
            }
        }
    }

    private static void collect(File dir, List<File> out, int depth) {
        File[] files = dir.listFiles();
        if (files == null) {
            return;
        }
        for (File f : files) {
            if (f.isDirectory() && depth < 1) {
                collect(f, out, depth + 1);
            } else if (f.isFile() && f.getName().toLowerCase().endsWith(".zip")) {
                out.add(f);
            }
        }
    }

    private static void scan(File file, Charset charset) throws IOException {
        ZipFile zip = new ZipFile(file, charset);
        try {
            Enumeration<? extends ZipEntry> en = zip.entries();
            while (en.hasMoreElements()) {
                ZipEntry e = en.nextElement();
                if (e.isDirectory() || !e.getName().toLowerCase().endsWith(".json")) {
                    continue;
                }
                byte[] raw = read(zip, e);
                for (String cs : new String[] {"UTF-8", "MS932"}) {
                    String text = new String(raw, Charset.forName(cs));
                    Matcher name = TRAIN_NAME.matcher(text);
                    if (!name.find()) {
                        continue;
                    }
                    Matcher chime = DOOR_CHIME.matcher(text);
                    boolean on = chime.find() && "true".equalsIgnoreCase(chime.group(1));
                    if (!DOOR_CHIME_BY_NAME.containsKey(name.group(1)) || on) {
                        DOOR_CHIME_BY_NAME.put(name.group(1), on);
                    }
                }
            }
        } finally {
            zip.close();
        }
    }

    private static byte[] read(ZipFile zip, ZipEntry e) throws IOException {
        InputStream in = zip.getInputStream(e);
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
            }
            return out.toByteArray();
        } finally {
            in.close();
        }
    }
}
