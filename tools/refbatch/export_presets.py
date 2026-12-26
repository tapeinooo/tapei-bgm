#!/usr/bin/env python3
"""data/styles.jsonl から、アプリに入れる内蔵の型 app/src/main/assets/ref_presets.json を作る。

URL・動画の番号・曲名・チャンネル名は入れない。
    python3 export_presets.py [--max 400]
"""
import argparse
import collections
import hashlib
import json
import re
import sys
from pathlib import Path

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE))
from schema import sanitize  # noqa: E402

SRC = HERE / "data" / "styles.jsonl"
# 別チャンネルの結果（data_*/styles.jsonl）も合わせる
SRCS = [SRC] + sorted(HERE.glob("data_*/styles.jsonl"))
OUT = HERE.parent.parent / "app" / "src" / "main" / "assets" / "ref_presets.json"
# 名前に使ってよい、曲の感じを表すふつうの言葉。ほかの言葉（曲名・人名・レーベル名かもしれないもの）は落とす
WORDS = set("""
acid aerial afro air amber analog ambient atmos atmospheric aura bass beat beats bells blue bouncy bounce break bright broken bubbling
bumpy burner cave chord chords chug chugging cinematic city classic clean click clicky cloud club cold concrete cool cosmic cruise
crunchy current cyber dark dawn deep deeper dense depth detroit dirty distant dream dreamy drift drifting drive driving drone drop drum
drums dry dub dubby dusk dust dusty earth echo eerie electric emotive energy ethereal evening factory fast feel flow flowing fluid fog
foggy forest funk funky fuzzy gentle ghost glass glide glitch gloom glow gravity grit gritty groove grooves groover groovy half hard
haze hazy heavy hollow horizon house hum hybrid hypnotic ice industrial iron jacking jazz jazzy jungle kick late latin layered lazy
light linear liquid lo-fi lofi loop loopy low lunar lush machine magnetic marble mechanical melodic mellow metal metallic micro
microhouse mid midnight minimal mist misty modern modular momentum mono moody moon morning motion motor mystic mystery neon night
nocturnal noir ocean offbeat organic oscillating pad pads peak perc percussion percussive piston plucked plucks prime progressive
propulsive psy psychedelic pulse pulsing pure rain raw resonant retro rhythm rhythmic ride rim rippling rise rising river roller
rolling roomy rough round rubber rumble rumbling sand scene sci-fi shade shadow shadowy shaker sharp shift shifting shimmer signal
silk silky silver sky slick slow smoke smoky smooth snappy soft solar solid sonic soul soulful space spacey spacious sparse spatial
spectral stab stabs static steady steam steel stepping stomp stomper stone storm street stripped sub subtle summer sun sunrise sunset
surge swing swinging synth tape tech techno tense tension texture textured thick thump thumping tidal tight tom toms tool tone tribal
trippy tunnel twilight under underground urban velvet vibe vibes vintage void walking warehouse warm water wave waves weighted
wet white wide wild winding wonky wood woody
""".split())
# 参考にしたチャンネルの名前に使われている言葉は、型の名前に使わない
WORDS -= {"noir", "vanta", "void"}
# 型を分ける言葉だけでは名前にならないときの足し言葉
FALLBACK = {"toms": "TOM", "conga": "CONGA", "shaker": "SHAKER", "rim": "RIM", "ride": "RIDE", "metal": "METAL"}


# 人の声は使わない（利用者の希望）。名前かタグに声の言葉がある型は入れない
VOICE = re.compile(r"(?<![a-z])(vocals?|vocalists?|vox|voices?|voiced|chants?|chanting|choirs?|choral|spoken|singers?|singing|acapella|a[ -]cappella|sung)(?![a-z])")


def has_voice(data):
    return any(VOICE.search(str(t).lower()) for t in [data.get("name", ""), *data.get("tags", [])])


def clean_name(name, data, banned):
    words = []
    for w in re.findall(r"[a-z]+(?:-[a-z]+)*", name.lower()):
        if w in WORDS and w not in banned:
            words.append(w.upper())
    while words and len(" ".join(words)) > 20:
        words.pop(0)
    if len(words) >= 2:
        return " ".join(words)
    tail = words[0] if words else "GROOVE"
    head = {"aeolian": "DEEP", "phrygian": "DARK", "dorian": "WARM"}[data["mode"]]
    if head == tail:
        head = FALLBACK.get(data["perc"]["kind"], "DEEP")
    return f"{head} {tail}"


def signature(d):
    # 強さの細かい違いは同じとみなし、置き場所と音程で比べる
    on = lambda g: tuple(1 if v > 0 else 0 for v in g)
    return (on(d["bass"]["grid"]), tuple(d["bass"]["deg"]), on(d["hats"]["closed"]), on(d["hats"]["open"]), on(d["clap"]), d["hook"]["kind"])


def pattern(g):
    return "".join("x" if v > 0 else "." for v in g)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--max", type=int, default=400)
    args = ap.parse_args()

    rows, bad = [], 0
    for line in [l for f in SRCS for l in f.read_text(encoding="utf-8").splitlines()]:
        if not line.strip():
            continue
        try:
            rows.append(json.loads(line))
        except ValueError:
            bad += 1  # 書いている途中の行

    seen, kept, thin, dup, voice = set(), [], 0, 0, 0
    for row in rows:
        data = sanitize(row.get("data") or {})
        if data is None or sum(1 for v in data["bass"]["grid"] if v > 0) < 3:
            thin += 1
            continue
        # sanitize で切れる前の名前とタグも見る
        if has_voice(data) or has_voice(row.get("data") or {}):
            voice += 1
            continue
        sig = signature(data)
        if sig in seen:
            dup += 1
            continue
        seen.add(sig)
        # 曲名に出てくる言葉は、名前に使わない
        title = set(re.findall(r"[a-z]+", str(row.get("trackTitle", "")).lower()))
        kept.append((data, title - {"deep", "minimal", "tech", "dub", "house", "techno"}))

    over = max(0, len(kept) - args.max)
    if over:
        # 前のほうに偏らないように、全体から均等に選ぶ
        kept = [kept[i * len(kept) // args.max] for i in range(args.max)]

    styles, ids = [], set()
    for data, banned in kept:
        data["name"] = clean_name(data["name"], data, banned)
        # 番号は中身から決める（作り直しても、同じ型の 👍 の点が残る）
        key = json.dumps({k: v for k, v in data.items() if k not in ("name", "tags")}, sort_keys=True)
        n = int(hashlib.sha1(key.encode()).hexdigest()[:8], 16)
        while n in ids:
            n += 1
        ids.add(n)
        styles.append({"id": f"p{n}", "name": data["name"], "data": data})

    OUT.parent.mkdir(parents=True, exist_ok=True)
    OUT.write_text(json.dumps({"version": 1, "styles": styles}, separators=(",", ":")) + "\n", encoding="utf-8")

    c = collections.Counter
    ds = [s["data"] for s in styles]
    print(f"input {len(rows)} (unreadable {bad}) / dropped: bass<3 {thin}, voice {voice}, duplicate {dup}, over limit {over} / kept {len(styles)}")
    print(f"written {OUT} ({OUT.stat().st_size} bytes)")
    hist = c(int(round(d["bpm"])) for d in ds)
    print("bpm    ", "  ".join(f"{k}:{hist[k]}" for k in sorted(hist)))
    for label, f in [
        ("mode", lambda d: d["mode"]), ("gate", lambda d: d["bass"]["gate"]), ("register", lambda d: d["bass"]["register"]),
        ("bass len", lambda d: len(d["bass"]["grid"])), ("hook", lambda d: d["hook"]["kind"]), ("perc", lambda d: d["perc"]["kind"]),
        ("kick", lambda d: d["kick"]["character"]),
    ]:
        print(f"{label:8s}", "  ".join(f"{k}:{v}" for k, v in c(map(f, ds)).most_common()))
    for label, f in [("clap", lambda d: d["clap"]), ("closed", lambda d: d["hats"]["closed"]), ("open", lambda d: d["hats"]["open"])]:
        print(f"{label} top5")
        for p, v in c(pattern(f(d)) for d in ds).most_common(5):
            print(f"  {p} {v}")


if __name__ == "__main__":
    main()
