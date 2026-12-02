package hakatacity.broadcast.announce;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 対照表（伯方放送システム パーツリスト）。シートごとの部品の一覧を、mod の中の parts.tsv から読む。
 * 遠隔放送ブロックの設定画面で使う。対照表に無いリソースパックの音声は「その他」シートに入る。
 */
public final class AnnounceCatalog {

    /** 1行分（声違いがある行は、声ごとに音声名が変わる） */
    public static final class Row {
        public final String code, cat, id, text;
        /** 選べる声（"f" 女声、"m" 男声、"s" 効果音 など）。「その他」は空 */
        public final String[] voices;
        /** 「その他」シートの行のときの音声名 */
        public final String rawName;

        Row(String code, String[] voices, String cat, String id, String text, String rawName) {
            this.code = code;
            this.voices = voices;
            this.cat = cat;
            this.id = id;
            this.text = text;
            this.rawName = rawName;
        }

        /** 女声/男声の切り替え（useMale）に合わせた音声名。 */
        public String name(boolean useMale) {
            if (rawName != null) {
                return rawName;
            }
            String v = voices[0];
            if (voices.length > 1) {
                v = useMale ? "m" : "f";
            }
            return code + "_" + v + "_" + cat + "_" + id;
        }

        public boolean hasVoiceChoice() {
            return voices.length > 1;
        }

        /** 一覧に出す文字 */
        public String label() {
            if (rawName != null) {
                return text != null ? text : rawName;
            }
            return id + " " + (text.isEmpty() ? "(" + code + "_" + cat + ")" : text);
        }
    }

    public static final class Sheet {
        public final String name;
        public final List<Row> rows = new ArrayList<Row>();

        Sheet(String name) {
            this.name = name;
        }
    }

    /** 内蔵チャイムの表示名 */
    private static final String CHIME_TEXT = "\u266a\u30c1\u30e3\u30a4\u30e0\uff08\u5185\u8535\uff09";

    private static List<Sheet> sheets;
    private static final Map<String, String> TEXT = new HashMap<String, String>();

    private AnnounceCatalog() {
    }

    public static synchronized List<Sheet> sheets() {
        if (sheets == null) {
            sheets = load();
        }
        return sheets;
    }

    /** 音声名から、内容（女声/男声つき）を返す。知らなければ音声名そのもの。 */
    public static String describe(String name) {
        sheets();
        if (AnnounceIndex.CHIME.equals(name)) {
            return "♪チャイム（内蔵）";
        }
        String t = TEXT.get(name);
        return t != null ? t : name;
    }

    private static List<Sheet> load() {
        List<Sheet> list = new ArrayList<Sheet>();
        InputStream in = AnnounceCatalog.class.getResourceAsStream("/assets/sae_hakatacity/announce/parts.tsv");
        if (in == null) {
            return list;
        }
        try {
            BufferedReader r = new BufferedReader(new InputStreamReader(in, "UTF-8"));
            Sheet cur = null;
            String line;
            while ((line = r.readLine()) != null) {
                if (line.isEmpty() || line.startsWith("# ")) {
                    continue;
                }
                String[] c = line.split("\t", -1);
                if ("#sheet".equals(c[0])) {
                    cur = new Sheet(c.length > 1 ? c[1] : "");
                    list.add(cur);
                    if ("その他".equals(cur.name)) {
                        // その他：先頭に内蔵チャイム
                        cur.rows.add(new Row("", new String[0], "", "", CHIME_TEXT, AnnounceIndex.CHIME));
                    }
                    continue;
                }
                if (cur == null) {
                    continue;
                }
                if ("@".equals(c[0]) && c.length > 1) {
                    cur.rows.add(new Row("", new String[0], "", "", null, c[1]));
                    continue;
                }
                if (c.length < 5) {
                    continue;
                }
                String[] voices = "fm".equals(c[1]) ? new String[] {"f", "m"} : new String[] {c[1]};
                String text = c.length > 5 ? c[5] : "";
                Row row = new Row(c[0], voices, c[2], c[3], text, null);
                cur.rows.add(row);
                for (String v : voices) {
                    String n = c[0] + "_" + v + "_" + c[2] + "_" + c[3];
                    String vt = "f".equals(v) && voices.length > 1 ? "（女声）"
                            : "m".equals(v) ? "（男声）" : "";
                    TEXT.put(n, (text.isEmpty() ? n : text) + vt);
                }
            }
            r.close();
        } catch (Exception e) {
            System.err.println("[HakataCity] Could not read parts.tsv: " + e);
        }
        return Collections.unmodifiableList(list);
    }
}
