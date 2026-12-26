"""Stream18Renderer.kt の「写し」に stem 用の係数を差し込む（app/ の元ファイルは変更しない）。使い方: patch.py 元 出力"""
import sys

src = open(sys.argv[1], encoding="utf-8").read()


def cut(name):
    a = src.index("private fun " + name + "(")
    b = src.index("\n    }\n", a)
    return a, b


def patch(name, pairs):
    global src
    a, b = cut(name)
    body = src[a:b]
    for old, new in pairs:
        assert body.count(old) == 1, f"{name}: 差し込み位置が変わっています: {old}"
        body = body.replace(old, new)
    src = src[:a] + body + src[b:]


# v21・v22
p19 = [("var h0 = (tl + pl[i] + ql[i]) * 0.5f", "var h0 = (tl * Stem.hat + pl[i] * Stem.perc + ql[i] * Stem.hook) * 0.5f"),
       ("var h1 = (tr + pr[i] + qr[i]) * 0.5f", "var h1 = (tr * Stem.hat + pr[i] * Stem.perc + qr[i] * Stem.hook) * 0.5f")]
for s, d in (("L", "l"), ("R", "r")):
    p19.append((f"rest{s} = cb[i] + room.out{s} * 0.6f + k{d}[i] * 0.55f * hk + dly.out{s} * 0.7f * hk",
                f"rest{s} = cb[i] * Stem.perc + room.out{s} * 0.6f * Stem.fx + k{d}[i] * 0.55f * hk * Stem.hook + dly.out{s} * 0.7f * hk * Stem.fx"))
    p19.append((f"{d} = d{d} + rest{s} + bs + rm + at + rev.out{s} * 0.06f",
                f"{d} = d{d} + rest{s} + bs * Stem.bass + rm * Stem.atmo + at * Stem.atmo + rev.out{s} * 0.06f * Stem.fx"))
for h in ("h0", "h1"):
    p19.append((f"sat18((kk * 0.9f + {h}) * 1.1f)", f"sat18((kk * Stem.kick * 0.9f + {h}) * 1.1f)"))
patch("mix19", p19)

# v23（伴奏の広がり side は up から作るので、係数を掛けたあとの音から自然に決まる）
p23 = [("var h0 = tl * 0.5f + perL * 0.5f", "var h0 = tl * 0.5f * Stem.hat + perL * 0.5f * Stem.perc"),
       ("var h1 = tr * 0.5f + perR * 0.5f", "var h1 = tr * 0.5f * Stem.hat + perR * 0.5f * Stem.perc")]
for s in ("L", "R"):
    p23.append((f"var rest{s} = cl + hk{s} + dy{s} + rv{s}",
                f"var rest{s} = cl * Stem.perc + hk{s} * Stem.hook + dy{s} * Stem.fx + rv{s} * Stem.fx"))
    d = s.lower()
    sign = "+" if s == "L" else "-"
    p23.append((f"{d} = d{d} + rest{s} + bs + rm + at {sign} side + rev.out{s} * 0.06f",
                f"{d} = d{d} + rest{s} + bs * Stem.bass + rm * Stem.atmo + at * Stem.atmo {sign} side + rev.out{s} * 0.06f * Stem.fx"))
p23.append(("val up = (h0 + h1 + restL + restR) * 0.5f + at", "val up = (h0 + h1 + restL + restR) * 0.5f + at * Stem.atmo"))
for h in ("h0", "h1"):
    p23.append((f"sat18((kk * Mix23.KICK * 0.9f + {h}) * 1.1f)", f"sat18((kk * Stem.kick * Mix23.KICK * 0.9f + {h}) * 1.1f)"))
patch("mix23", p23)
open(sys.argv[2], "w", encoding="utf-8").write(src)
