#!/usr/bin/env python3
"""data/videos.json から聴く区間を決めて data/plan.json に書く。"""
import argparse
import math
import sys

from common import PLAN, VIDEOS, clip_id, load, load_done, save, today_pt

CLIP_SEC = 45


def spread(items, n):
    if len(items) <= n:
        return list(items)
    return [items[(2 * i + 1) * len(items) // (2 * n)] for i in range(n)]


def first_clip(v):
    """最初の曲だけ：曲目があれば 1 曲目の 40% の位置から、なければ 60 秒目から（イントロを避ける）。"""
    length = v["length"]
    if v["tracks"]:
        t = v["tracks"][0]
        s = int(t["start"] + 0.4 * (t["end"] - t["start"]))
        s = max(t["start"], min(s, t["end"] - CLIP_SEC))
        e, title = min(s + CLIP_SEC, t["end"], length), t["title"]
    else:
        s = min(60, max(0, length - CLIP_SEC))
        e, title = min(s + CLIP_SEC, length), ""
    return [{"id": clip_id(v["id"], s), "videoId": v["id"], "start": s, "end": e, "trackTitle": title, "n": 0}]


def video_clips(v, per_video, no_list_clips):
    length = v["length"]
    out = []
    if v["tracks"]:
        tracks = v["tracks"]
        long = lambda ts, m: [t for t in ts if t["end"] - t["start"] >= m]
        cand = long(tracks[1:-1], 100) or long(tracks, 100) or long(tracks, CLIP_SEC)
        for t in spread(cand, per_video):
            s = int(t["start"] + 0.4 * (t["end"] - t["start"]))
            s = max(t["start"], min(s, t["end"] - CLIP_SEC))
            out.append((s, min(s + CLIP_SEC, t["end"], length), t["title"]))
    if not out:
        for i in range(no_list_clips):
            s = max(0, min(int(length * (i + 0.5) / no_list_clips), length - CLIP_SEC))
            out.append((s, min(s + CLIP_SEC, length), ""))
    seen, clips = set(), []
    for s, e, title in out:
        if s not in seen:
            seen.add(s)
            clips.append({"id": clip_id(v["id"], s), "videoId": v["id"], "start": s, "end": e,
                          "trackTitle": title, "n": len(clips)})
    return clips


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--per-video", type=int, default=8)
    ap.add_argument("--no-list-clips", type=int, default=6)
    ap.add_argument("--all", action="store_true", help="曲目のある動画は全曲（60 秒以上の曲）、ない動画は --no-list-clips 区間")
    ap.add_argument("--early", action="store_true", help="--all で、曲の 40% の位置ではなく前半（15%）を聴く")
    ap.add_argument("--first", action="store_true", help="各動画の最初の曲だけ（4 本ずつまとめて 1 回で聴く）")
    ap.add_argument("--budget-hours", type=float, default=7.0, help="1 日に送る区間の合計の上限")
    a = ap.parse_args()
    if a.per_video < 1 or a.no_list_clips < 1 or a.budget_hours <= 0:
        sys.exit("数は正の値にしてください")

    data = load(VIDEOS)
    done = load_done()
    if not data:
        sys.exit("先に list_videos.py を動かしてください")
    if a.all:
        clips = []
        for v in data["videos"]:
            ts = [t for t in v["tracks"] if t["end"] - t["start"] >= 60]
            if not ts:
                clips += video_clips(dict(v, tracks=[]), 1, a.no_list_clips)
                continue
            for t in ts:
                mid = max(t["start"], min(int(t["start"] + 0.4 * (t["end"] - t["start"])), t["end"] - CLIP_SEC))
                # --early：曲の前半の落ち着いたところ（15% の位置。頭の 30 秒は前の曲とのつなぎなので避ける）
                st = int(t["start"] + max(30, 0.15 * (t["end"] - t["start"]))) if a.early else mid
                st = max(t["start"], min(st, t["end"] - CLIP_SEC))
                clips.append({"id": clip_id(v["id"], st), "videoId": v["id"], "start": st,
                              "end": min(st + CLIP_SEC, t["end"], v["length"]), "trackTitle": t["title"], "n": len(clips),
                              "part": "early" if a.early else "mid",
                              # 盛り上がりの区間がまだの曲を先に聴く（済んだ曲の前半はあとから）
                              "_later": bool(a.early and clip_id(v["id"], mid) in done["done"])})
        clips.sort(key=lambda c: c["_later"] if "_later" in c else False)
        for c in clips:
            if c.pop("_later", False):
                c["later"] = True
    elif a.first:
        clips = [c for v in data["videos"] for c in first_clip(v)]
    else:
        clips = [c for v in data["videos"] for c in video_clips(v, a.per_video, a.no_list_clips)]
    pending = [c for c in clips if c["id"] not in done["done"]]
    total = sum(c["end"] - c["start"] for c in clips)
    left = sum(c["end"] - c["start"] for c in pending)
    days = math.ceil(left / (a.budget_hours * 3600))
    save(PLAN, {"budgetHours": a.budget_hours, "mode": "first" if a.first else ("all-early" if a.early else "all") if a.all else "spread", "clips": clips})
    print("区間 %d（未処理 %d） / %.2f 時間（未処理 %.2f） / 予定日数 %d（1 日 %.1f 時間） / 本日使用済み %.2f 時間" % (
        len(clips), len(pending), total / 3600, left / 3600, days, a.budget_hours,
        done["usage"].get(today_pt(), 0) / 3600))


if __name__ == "__main__":
    main()
