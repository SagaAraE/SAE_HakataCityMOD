"""対照表(parts_src.py)とリソースパック(zip)から、modに入れるデータを作る。
  assets/sae_hakatacity/announce/parts.tsv   … シート・声・内容（UIで使う）
  assets/sae_hakatacity/announce/sounds.tsv  … 音声名・ファイル・長さ(ms)
使い方: python3 tools/build_announce_data.py <リソースパック.zip>
"""
import json, struct, sys, zipfile, os
sys.path.insert(0, os.path.dirname(__file__))
from parts_src import S

out_dir = os.path.join(os.path.dirname(__file__), "..", "src", "main", "resources", "assets", "sae_hakatacity", "announce")
os.makedirs(out_dir, exist_ok=True)

def ogg_length_ms(data):
    # 識別ヘッダからサンプリング周波数、最後のページの granule position から総サンプル数
    i = data.find(b"\x01vorbis")
    rate = struct.unpack_from("<I", data, i + 12)[0]
    j = data.rfind(b"OggS")
    granule = struct.unpack_from("<q", data, j + 6)[0]
    return int(round(granule * 1000.0 / rate))

zf = zipfile.ZipFile(sys.argv[1])
sounds = json.loads(zf.read("assets/minecraft/sounds.json").decode("utf-8"))
index = {}
for ev, v in sounds.items():
    s = v["sounds"][0]
    name = s["name"] if isinstance(s, dict) else s
    path = "assets/minecraft/sounds/%s.ogg" % name
    try:
        ms = ogg_length_ms(zf.read(path))
    except KeyError:
        print("missing file", path); continue
    index[ev] = (name, ms)

with open(os.path.join(out_dir, "sounds.tsv"), "w", encoding="utf-8") as f:
    f.write("# 音声名\tファイル(sounds/ 以下、拡張子なし)\t長さ(ms)\n")
    for ev in sorted(index):
        f.write("%s\t%s\t%d\n" % (ev, index[ev][0], index[ev][1]))

used = set()
missing = []
with open(os.path.join(out_dir, "parts.tsv"), "w", encoding="utf-8") as f:
    f.write("# シート名\t区分\t声(fm=女声/男声)\tカテゴリ\tID\t内容\n")
    for sheet, rows in S:
        f.write("#sheet\t%s\n" % sheet)
        for code, voice, cat, i, text in rows:
            vs = ["f", "m"] if voice == "fm" else [voice]
            keys = ["%s_%s_%s_%03d" % (code, v, cat, i) for v in vs]
            for k in keys:
                if k in index: used.add(k)
                else: missing.append(k)
            f.write("%s\t%s\t%s\t%03d\t%s\n" % (code, voice, cat, i, text))
    others = sorted(set(index) - used)
    f.write("#sheet\tその他\n")
    for ev in others:
        f.write("@\t%s\n" % ev)
print("sounds:", len(index), "used by table:", len(used), "others:", len(others), "table keys missing in pack:", len(missing))
print("missing sample:", missing[:15])
print("others sample:", others[:20])
