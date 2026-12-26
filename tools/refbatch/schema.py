"""RefStyle.kt の RefSchema.sanitize を Python に写したもの。あちらを直したらここも直す。"""
import json
import math

DEGREES = [0, 3, 5, 7, 10, 12, -5, -2]


def _obj(o, k):
    v = o.get(k)
    return v if isinstance(v, dict) else {}


def _arr(v):
    return v if isinstance(v, list) else []


def _double(v, default):
    if isinstance(v, bool):
        return default
    try:
        return float(v)
    except (TypeError, ValueError, OverflowError):
        return default


def _num(o, k, default, lo, hi):
    v = _double(o.get(k), default)
    return default if math.isnan(v) or math.isinf(v) else min(max(v, lo), hi)


def _str(v):
    if v is None:
        return ""
    return v if isinstance(v, str) else json.dumps(v)


def _word(o, k, allowed):
    v = _str(o.get(k)).strip().lower()
    return v if v in allowed else allowed[0]


def _bool(v):
    return v is True or (isinstance(v, str) and v.lower() == "true")


def _velocities(a, n):
    a = _arr(a)
    d = []
    for i in range(n):
        v = _double(a[i], 0.0) if i < len(a) else 0.0
        d.append(0.0 if math.isnan(v) or v < 0 else min(v, 1e9))
    top = max(d)
    scale = 110.0 if 0 < top <= 1.0 else 1.0
    return [min(127, int(v * scale)) for v in d]


def _snap(v):
    d = min(max(v, -48), 48)
    while d > 12:
        d -= 12
    while d < -5:
        d += 12
    best = 0
    for x in DEGREES:
        if abs(x - d) < abs(best - d):
            best = x
    return best


def _degrees(a, grid):
    a = _arr(a)
    out = []
    for i, g in enumerate(grid):
        v = _double(a[i], 0.0) if i < len(a) else 0.0
        out.append(0 if g == 0 or not math.isfinite(v) else _snap(int(v)))
    return out


def _clean_name(s):
    n = "".join(c for c in s if " " <= c <= "~").strip()[:20].strip()
    return n.upper() if n else "DEEP TYPE"


def _tags(a):
    out = []
    for t in _arr(a):
        t = "".join(c for c in _str(t).lower() if "a" <= c <= "z" or "0" <= c <= "9" or c in " -").strip()[:16]
        if t:
            out.append(t)
        if len(out) >= 5:
            break
    return out


def sanitize(src):
    """ベースの音が 2 つ未満なら None。"""
    if not isinstance(src, dict):
        return None
    bass = _obj(src, "bass")
    raw = _arr(bass.get("grid"))
    bass_grid = _velocities(raw, 32 if len(raw) >= 24 else 16)
    if sum(1 for v in bass_grid if v > 0) < 2:
        return None
    kick, hats, perc = _obj(src, "kick"), _obj(src, "hats"), _obj(src, "perc")
    hook, atmo, energy = _obj(src, "hook"), _obj(src, "atmo"), _obj(src, "energy")
    hook_grid = _velocities(hook.get("grid"), 16)
    bars = _num(energy, "changeBars", 8.0, 1.0, 64.0)
    return {
        "name": _clean_name(_str(src.get("name"))),
        "bpm": _num(src, "bpm", 124.0, 118.0, 132.0),
        "swing": _num(src, "swing", 0.0, 0.0, 0.2),
        "mode": _word(src, "mode", ["aeolian", "phrygian", "dorian"]),
        "bass": {"grid": bass_grid, "deg": _degrees(bass.get("deg"), bass_grid),
                 "gate": _word(bass, "gate", ["short", "mid", "long"]),
                 "register": _word(bass, "register", ["low", "mid"]),
                 "glide": _bool(bass.get("glide"))},
        "kick": {"character": _word(kick, "character", ["round", "punchy", "deep", "tight"]),
                 "rumble": _num(kick, "rumble", 0.1, 0.0, 1.0)},
        "hats": {"closed": _velocities(hats.get("closed"), 16), "open": _velocities(hats.get("open"), 16)},
        "clap": _velocities(src.get("clap"), 16),
        "perc": {"kind": _word(perc, "kind", ["toms", "conga", "shaker", "rim", "ride", "metal"]),
                 "grid": _velocities(perc.get("grid"), 16)},
        "hook": {"kind": _word(hook, "kind", ["none", "stab", "seq", "pad", "ping"]),
                 "grid": hook_grid, "deg": _degrees(hook.get("deg"), hook_grid),
                 "chord": _word(hook, "chord", ["none", "m7", "m9", "quartal"])},
        "atmo": {"hum": _num(atmo, "hum", 0.2, 0.0, 1.0), "noise": _num(atmo, "noise", 0.2, 0.0, 1.0)},
        "energy": {"changeBars": 4 if bars < 6 else 8 if bars < 12 else 16,
                   "breakdown": _bool(energy.get("breakdown"))},
        "tags": _tags(src.get("tags")),
    }
