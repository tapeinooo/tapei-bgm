#!/usr/bin/env python3
"""WAV を客観的に測る（numpy のみ。ラウドネスは ffmpeg の ebur128）。
使い方: analyze.py file.wav [--bpm B] [--json out.json]
同じ名前の .bars.json（render.jar が出力）があれば、8 小節ごとの表と区間の情報に使う。"""
import argparse, json, os, re, shutil, subprocess, sys, wave
import numpy as np

BANDS = [("sub 20-60", 20, 60), ("bass 60-150", 60, 150), ("lowmid 150-500", 150, 500), ("mid 500-2k", 500, 2000),
         ("presence 2-5k", 2000, 5000), ("harsh 2.5-6k", 2500, 6000), ("air 6-12k", 6000, 12000), ("12k+", 12000, 22050)]
NFFT, HOP = 4096, 2048


def db(x):
    return 10 * np.log10(np.maximum(x, 1e-20))


def read_wav(path):
    with wave.open(path, "rb") as w:
        assert w.getsampwidth() == 2 and w.getnchannels() == 2, "16bit stereo のみ"
        sr = w.getframerate()
        x = np.frombuffer(w.readframes(w.getnframes()), "<i2").reshape(-1, 2)
    return sr, x


def stft_power(x, sr):
    """モノラル（(L+R)/2）と side の、フレームごとのパワースペクトル"""
    win = np.hanning(NFFT).astype(np.float32)
    n = 1 + max(0, len(x) - NFFT) // HOP
    nb = NFFT // 2 + 1
    mid = np.zeros((n, nb), np.float32)
    side = np.zeros((n, nb), np.float32)
    flux = np.zeros(n)
    prev = None
    for s in range(0, n, 512):
        e = min(n, s + 512)
        seg = x[s * HOP:(e - 1) * HOP + NFFT].astype(np.float32) / 32768
        idx = np.arange(NFFT)[None, :] + HOP * np.arange(e - s)[:, None]
        m = np.fft.rfft((seg[:, 0] + seg[:, 1])[idx] * 0.5 * win)
        sd = np.fft.rfft((seg[:, 0] - seg[:, 1])[idx] * 0.5 * win)
        mid[s:e] = np.abs(m) ** 2
        side[s:e] = np.abs(sd) ** 2
    return mid, side


def onset_env(x, sr, hop=512, n=1024):
    win = np.hanning(n).astype(np.float32)
    cnt = 1 + (len(x) - n) // hop
    env = np.zeros(cnt)
    prev = np.zeros(n // 2 + 1)
    for s in range(0, cnt, 2048):
        e = min(cnt, s + 2048)
        seg = x[s * hop:(e - 1) * hop + n].astype(np.float32).mean(1) / 32768
        idx = np.arange(n)[None, :] + hop * np.arange(e - s)[:, None]
        mag = np.log1p(100 * np.abs(np.fft.rfft(seg[idx] * win)))
        d = np.diff(np.vstack([prev, mag]), axis=0)
        env[s:e] = np.maximum(d, 0).sum(1)
        prev = mag[-1]
    return env, sr / hop


def tempo(env, fr):
    env = env - env.mean()
    N = 1 << int(np.ceil(np.log2(2 * len(env))))
    ac = np.fft.irfft(np.abs(np.fft.rfft(env, N)) ** 2)[:len(env)]
    bpms = np.arange(90, 180, 0.05)
    # 1・2・4 拍の周期の自己相関を足す
    sc = [sum(np.interp(k * fr * 60 / b, np.arange(len(ac)), ac) for k in (1, 2, 4)) for b in bpms]
    return float(bpms[int(np.argmax(sc))])


def ebur128(path):
    ff = shutil.which("ffmpeg") or "/opt/homebrew/bin/ffmpeg"
    r = subprocess.run([ff, "-hide_banner", "-nostats", "-i", path, "-af", "ebur128=peak=true", "-f", "null", "-"],
                       capture_output=True, text=True)
    tail = r.stderr[r.stderr.rfind("Summary:"):]

    def g(p):
        m = re.search(p, tail)
        return float(m.group(1)) if m else None

    return {"integrated_lufs": g(r"I:\s+(-?[\d.]+) LUFS"), "lra_lu": g(r"LRA:\s+(-?[\d.]+) LU"),
            "true_peak_dbtp": g(r"Peak:\s+(-?[\d.]+) dBFS")}


def band_power(P, f, lo, hi):
    return P[..., (f >= lo) & (f < hi)].sum(-1)


def rms_db(mono2, spans):
    if not spans:
        return float("nan")
    tot = sum(float(mono2[a:b].sum(dtype=np.float64)) for a, b in spans)
    return float(db(tot / max(1, sum(b - a for a, b in spans))))


def sections(path, x, mono2, mid, side_frames, f, sr):
    """区間ごとの指標（.bars.json が必要）：GROOVE/DROP の帯域・傾き・広がり・stem の比・ブレイクの落ち込み・4/8 小節の動き"""
    base = os.path.splitext(path)[0]
    bp = base + ".bars.json"
    if not os.path.exists(bp):
        return None
    bars = json.load(open(bp))
    n = len(mono2)
    for i, b in enumerate(bars):
        b["end"] = min(n, bars[i + 1]["sample"] if i + 1 < len(bars) else n)
    main = [b for b in bars if b["block"] in ("GROOVE", "DROP") and b["end"] > b["sample"]]
    brk = [b for b in bars if b["block"] == "BREAK" and b["end"] > b["sample"]]
    if not main:
        return None

    def frames(bs):
        ix = []
        for b in bs:
            ix.extend(range(-(-b["sample"] // HOP), min(len(mid), b["end"] // HOP)))
        return np.array(ix, dtype=int)

    spans = lambda bs: [(b["sample"], b["end"]) for b in bs]
    ix = frames(main)
    P = mid[ix].mean(0).astype(np.float64)
    total = band_power(P, f, 20, 22050)
    out = {"bars": len(main), "rms_db": rms_db(mono2, spans(main))}
    out["bands_db_rel_total"] = {nm: float(db(band_power(P, f, lo, hi) / total)) for nm, lo, hi in BANDS}
    out["tilt_db_per_oct"] = tilt(P, f)
    out["side_mid_db"] = float(db(side_frames[ix].sum() / mid[ix].sum(dtype=np.float64)))
    low = (f >= 20) & (f < 150)
    out["side_mid_below150_db"] = float(db(side_frames[ix][:, low].sum(dtype=np.float64) / mid[ix][:, low].sum(dtype=np.float64)))
    if brk:
        out["break_rms_db"] = rms_db(mono2, spans(brk))
        # 各ブレイクと、その直前 8 小節の差
        drops = []
        by = {b["bar"]: b for b in bars}
        for b in brk:
            if b["bar"] - 1 in by and by[b["bar"] - 1]["block"] != "BREAK":
                before = [by[k] for k in range(b["bar"] - 8, b["bar"]) if k in by]
                k = b["bar"]
                inside = []
                while k in by and by[k]["block"] == "BREAK":
                    inside.append(by[k])
                    k += 1
                after = [by[j] for j in range(k, k + 8) if j in by]
                pre = rms_db(mono2, spans(before))
                drops.append({"bar": b["bar"], "len": len(inside), "drop_db": pre - rms_db(mono2, spans(inside)),
                              "return_db": rms_db(mono2, spans(after)) - rms_db(mono2, spans(inside)) if after else None})
        out["breaks"] = drops

    # 4/8 小節の動き：同じトラックの GROOVE/DROP の中で、となり合う区切りの帯域の差
    by = {b["bar"]: b for b in bars}
    for size in (4, 8):
        rows = []
        starts = {}
        for b in main:
            starts.setdefault((b["track"], b["rb"] // size), []).append(b)
        for key in sorted(starts):
            g = starts[key]
            if len(g) != size:
                continue
            P2 = mid[frames(g)].mean(0).astype(np.float64)
            r = {"track": key[0], "rb": g[0]["rb"], "bar": g[0]["bar"], "rms": rms_db(mono2, spans(g))}
            for nm, lo, hi in BANDS:
                r[nm] = float(db(band_power(P2, f, lo, hi) / total))
            rows.append(r)
        keys = ["rms"] + [nm for nm, _, _ in BANDS]
        pairs = [(a, b) for a, b in zip(rows, rows[1:]) if a["track"] == b["track"] and b["rb"] - a["rb"] == size]
        out[f"motion{size}"] = {k: float(np.mean([abs(a[k] - b[k]) for a, b in pairs])) for k in keys} if pairs else {}
        out[f"per_{size}_bars_groove"] = rows

    # stems（同じ区間の RMS を全体と比べる）
    st = {}
    for name in ("kick", "bass", "hats", "perc", "hook", "atmo", "fx"):
        sp = f"{base}_{name}.wav"
        if os.path.exists(sp):
            _, y = read_wav(sp)
            m2 = ((y.astype(np.float32) / 32768) ** 2).mean(1)
            st[name] = rms_db(m2, spans(main)) - out["rms_db"]
    if st:
        out["stems_rel_full_db"] = st
    return out


def tilt(avg, f):
    edges = 50 * 2 ** (np.arange(0, np.log2(10000 / 50) * 6) / 6)
    pts = []
    for lo in edges:
        m = (f >= lo) & (f < lo * 2 ** (1 / 6))
        if m.any():
            pts.append((np.log2(f[m].mean()), db(avg[m].mean())))
    pts = np.array(pts)
    return float(np.polyfit(pts[:, 0], pts[:, 1], 1)[0])


def analyze(path, bpm_opt=None):
    sr, x = read_wav(path)
    out = {"file": os.path.abspath(path), "duration_s": len(x) / sr}
    xf = x.astype(np.float32) / 32768
    mono2 = (xf ** 2).mean(1)
    peak = float(np.abs(xf).max())
    rms = float(np.sqrt(mono2.mean()))
    out["peak_dbfs"] = float(20 * np.log10(max(peak, 1e-10)))
    out["clipping_pct"] = float((np.abs(x.astype(np.int32)) >= 32767).mean() * 100)
    out["rms_dbfs"] = float(20 * np.log10(max(rms, 1e-10)))
    out["crest_db"] = out["peak_dbfs"] - out["rms_dbfs"]
    out.update(ebur128(path))

    # 3 秒窓（1 秒ずつ）の RMS
    sec = np.add.reduceat(mono2.astype(np.float64), np.arange(0, len(mono2), sr))[: len(mono2) // sr] / sr
    st = db(np.convolve(sec, np.ones(3) / 3, "valid"))
    out["short_term_3s_db"] = {k: float(np.percentile(st, p)) for k, p in (("p5", 5), ("p10", 10), ("p50", 50), ("p95", 95))}
    out["short_term_range_db"] = out["short_term_3s_db"]["p95"] - out["short_term_3s_db"]["p10"]

    mid, side_frames = stft_power(x, sr)
    side = side_frames.sum(0, dtype=np.float64)
    f = np.fft.rfftfreq(NFFT, 1 / sr)
    avg = mid.mean(0).astype(np.float64)
    total = band_power(avg, f, 20, 22050)
    out["bands_db_rel_total"] = {n: float(db(band_power(avg, f, lo, hi) / total)) for n, lo, hi in BANDS}
    out["tilt_db_per_oct"] = tilt(avg, f)
    m = (f >= 20)
    out["centroid_hz"] = float((f[m] * np.sqrt(avg[m])).sum() / np.sqrt(avg[m]).sum())
    out["centroid_power_hz"] = float((f[m] * avg[m]).sum() / avg[m].sum())
    midtot = mid.sum(0).astype(np.float64)
    out["side_mid_db"] = float(db(side[1:].sum() / midtot[1:].sum()))
    low = (f >= 20) & (f < 150)
    out["side_mid_below150_db"] = float(db(side[low].sum() / midtot[low].sum()))

    out["groove"] = sections(path, x, mono2, mid, side_frames, f, sr)

    env, fr = onset_env(x, sr)
    out["tempo_bpm_onset"] = tempo(env, fr)

    # 8 小節ごと
    bars_path = os.path.splitext(path)[0] + ".bars.json"
    bars = json.load(open(bars_path)) if os.path.exists(bars_path) else None
    spans = []
    if bars and not bpm_opt:
        by = {b["bar"]: b for b in bars}
        for k in range(0, max(by) + 1, 8):
            if k not in by:
                continue
            end = by[k + 8]["sample"] if k + 8 in by else None
            if end is None:
                continue
            tags = [by[i] for i in range(k, k + 8) if i in by]
            blocks = []
            for t in tags:
                if not blocks or blocks[-1] != t["block"]:
                    blocks.append(t["block"])
            spans.append((k, by[k]["sample"], end, f"T{by[k]['track']} {'/'.join(blocks)} {by[k]['bass']}"))
    elif bpm_opt:
        L = 8 * 240 / bpm_opt * sr
        spans = [(i * 8, int(i * L), int((i + 1) * L), "") for i in range(int(len(x) / L))]
    rows = []
    for bar, a, b, tag in spans:
        i0, i1 = a // HOP, max(a // HOP + 1, min(b, len(x)) // HOP)
        P = mid[i0:i1].mean(0).astype(np.float64)
        seg = mono2[a:b]
        row = {"bar": bar, "t_s": a / sr, "rms_db": float(db(seg.mean())), "info": tag}
        for n, lo, hi in BANDS:
            row[n] = float(db(band_power(P, f, lo, hi) / total))
        rows.append(row)
    out["per_8_bars"] = rows
    if len(rows) > 1:
        keys = ["rms_db"] + [n for n, _, _ in BANDS]
        out["change_between_8bars_db_mean_abs"] = {k: float(np.mean(np.abs(np.diff([r[k] for r in rows])))) for k in keys}
    return out


def report(o, opts={}):
    L = [f"== {o['file']}",
         f"duration {o['duration_s']:.1f}s   peak {o['peak_dbfs']:.2f} dBFS (true {o['true_peak_dbtp']} dBTP)   clipping {o['clipping_pct']:.4f}%",
         f"loudness {o['integrated_lufs']} LUFS (I)   RMS {o['rms_dbfs']:.2f} dBFS   crest {o['crest_db']:.1f} dB   LRA {o['lra_lu']} LU",
         "3s window RMS dB: " + "  ".join(f"{k} {v:.1f}" for k, v in o["short_term_3s_db"].items()) + f"   range(p95-p10) {o['short_term_range_db']:.1f} dB",
         "bands (dB rel total): " + " | ".join(f"{k} {v:.1f}" for k, v in o["bands_db_rel_total"].items()),
         f"tilt {o['tilt_db_per_oct']:.2f} dB/oct (50-10k)   centroid {o['centroid_hz']:.0f} Hz (power-weighted {o['centroid_power_hz']:.0f} Hz)",
         f"stereo side/mid {o['side_mid_db']:.1f} dB   below 150Hz {o['side_mid_below150_db']:.1f} dB",
         f"tempo (onset) {o['tempo_bpm_onset']:.1f} BPM"]
    g = o.get("groove")
    if g:
        L.append(f"-- GROOVE/DROP only ({g['bars']} bars)  rms {g['rms_db']:.2f} dB")
        L.append("bands: " + " | ".join(f"{k.split()[0]} {v:.1f}" for k, v in g["bands_db_rel_total"].items()))
        L.append(f"tilt {g['tilt_db_per_oct']:.2f} dB/oct   side/mid {g['side_mid_db']:.1f} dB   below150 {g['side_mid_below150_db']:.1f} dB")
        if "stems_rel_full_db" in g:
            L.append("stems rel full: " + " | ".join(f"{k} {v:.1f}" for k, v in g["stems_rel_full_db"].items()))
        for d in g.get("breaks", []):
            L.append(f"break at bar {d['bar']} ({d['len']} bars): drop {d['drop_db']:.1f} dB, return +{(d['return_db'] or 0):.1f} dB")
        for size in (4, 8):
            m = g.get(f"motion{size}")
            if m:
                L.append(f"motion {size}-bar (mean |change|, dB): " + " | ".join(f"{k.split()[0]} {v:.2f}" for k, v in m.items()))
    if opts.get("table4") and g:
        L.append("per 4 bars (GROOVE/DROP):")
        for r in g["per_4_bars_groove"]:
            L.append(f"  T{r['track']} rb{r['rb']:4d} rms {r['rms']:6.1f} " + " ".join(f"{r[n]:6.1f}" for n, _, _ in BANDS))
    if o["per_8_bars"] and opts.get("table8", True):
        L.append("per 8 bars (dB; bands rel. file total):")
        L.append(" bar   time   rms   " + " ".join(f"{n.split()[0][:6]:>6}" for n, _, _ in BANDS) + "  track/section/bass")
        for r in o["per_8_bars"]:
            L.append(f"{r['bar']:4d} {int(r['t_s']//60):3d}:{int(r['t_s']%60):02d} {r['rms_db']:6.1f} "
                     + " ".join(f"{r[n]:6.1f}" for n, _, _ in BANDS) + "  " + r["info"])
        c = o.get("change_between_8bars_db_mean_abs", {})
        if c:
            L.append("mean |change| between 8-bar blocks (dB): " + " | ".join(f"{k.split()[0]} {v:.1f}" for k, v in c.items()))
    return "\n".join(L)


if __name__ == "__main__":
    ap = argparse.ArgumentParser()
    ap.add_argument("wav")
    ap.add_argument("--bpm", type=float)
    ap.add_argument("--json")
    ap.add_argument("--per4", action="store_true", help="GROOVE/DROP の 4 小節ごとの表も出す")
    ap.add_argument("--short", action="store_true", help="8 小節の表を省く")
    a = ap.parse_args()
    o = analyze(a.wav, a.bpm)
    print(report(o, {"table4": a.per4, "table8": not a.short}))
    jp = a.json or os.path.splitext(a.wav)[0] + ".analysis.json"
    json.dump(o, open(jp, "w"), indent=1, ensure_ascii=False)
    print("json:", jp)
