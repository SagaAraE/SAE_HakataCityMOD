"""Metasequoia (.mqo, テキスト形式) を Forge 1.7.10 の WavefrontObject で読める .obj に変換する。
オブジェクトごとに g グループを作り、四角形は三角形に分ける（Forge は面の頂点数を揃える必要があるため）。
mqo の面は表から見て時計回りなので、OBJ（反時計回り）にするため順番を逆にする。
UV の v は Forge が読み込み時に上下を反転するので、ここで 1-v にしておく。"""
import re, sys

def convert(src, dst):
    text = open(src, encoding='utf-8').read()
    out = ['# converted from %s' % src.split('/')[-1]]
    vbase = 1
    tbase = 1
    for name, body in re.findall(r'Object "([^"]+)" \{(.*?)\n\}', text, re.S):
        vs = re.search(r'vertex \d+ \{(.*?)\}', body, re.S).group(1)
        pts = [l.split() for l in vs.strip().split('\n')]
        for p in pts:
            out.append('v %s %s %s' % (p[0], p[1], p[2]))
        fs = re.search(r'face \d+ \{(.*?)\n\t\}', body, re.S).group(1)
        tris = []
        uvs = []
        for line in fs.strip().split('\n'):
            n = int(line.split()[0])
            v = list(map(int, re.search(r'V\(([^)]*)\)', line).group(1).split()))
            m = re.search(r'UV\(([^)]*)\)', line)
            uv = list(map(float, m.group(1).split())) if m else [0.0] * (2 * n)
            pairs = [(uv[2 * i], uv[2 * i + 1]) for i in range(n)]
            idx = list(range(n))[::-1]  # 時計回り → 反時計回り
            v = [v[i] for i in idx]
            pairs = [pairs[i] for i in idx]
            if n == 3:
                polys = [[0, 1, 2]]
            elif n == 4:
                polys = [[0, 1, 2], [0, 2, 3]]
            else:
                continue
            for poly in polys:
                tri = []
                for k in poly:
                    uvs.append(pairs[k])
                    tri.append((vbase + v[k], tbase + len(uvs) - 1))
                tris.append(tri)
        for (u, w) in uvs:
            out.append('vt %.6f %.6f' % (u, 1.0 - w))
        out.append('g %s' % name)
        for tri in tris:
            out.append('f ' + ' '.join('%d/%d' % t for t in tri))
        vbase += len(pts)
        tbase += len(uvs)
    open(dst, 'w', encoding='utf-8').write('\n'.join(out) + '\n')

if __name__ == '__main__':
    convert(sys.argv[1], sys.argv[2])
