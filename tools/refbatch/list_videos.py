#!/usr/bin/env python3
"""チャンネルの公開動画と曲目を data/videos.json に集める。"""
import argparse
import os
import json
import re
import sys
from concurrent.futures import ThreadPoolExecutor

from common import VIDEOS, http_text, load, save

CHANNEL = os.environ.get("REFBATCH_CHANNEL", "https://www.youtube.com/@VantaVoidAudio")
CHANNEL_ID = os.environ.get("REFBATCH_CHANNEL_ID", "UCqIAjSb1yBquuterfgzp9qw")
TIME_RE = re.compile(r"(?:^|[\s\[(])((?:\d{1,2}:)?\d{1,2}:\d{2})(?![\d:])")


def embedded(page, name):
    m = re.search(name + r"\s*=\s*(?=\{)", page)
    if not m:
        return None
    return json.JSONDecoder().raw_decode(page[m.end():])[0]


def walk(o, key):
    if isinstance(o, dict):
        for k, v in o.items():
            if k == key:
                yield v
            else:
                yield from walk(v, key)
    elif isinstance(o, list):
        for v in o:
            yield from walk(v, key)


def grid_items(data):
    """動画の並びそのもの（並べ替えボタンなどの続き札は拾わない）。"""
    for grid in walk(data, "richGridRenderer"):
        yield from grid.get("contents", [])
    for key in ("appendContinuationItemsAction", "reloadContinuationItemsCommand"):
        for act in walk(data, key):
            yield from act.get("continuationItems", [])


def read_items(data):
    videos, token = [], None
    for item in grid_items(data):
        if "continuationItemRenderer" in item:
            for c in walk(item, "continuationCommand"):
                token = c.get("token") or token
            continue
        for lk in walk(item, "lockupViewModel"):
            vid = lk.get("contentId", "")
            if len(vid) != 11:
                continue
            title = ""
            for md in walk(lk, "lockupMetadataViewModel"):
                title = md.get("title", {}).get("content", "")
            videos.append((vid, title))
    return videos, token


def enumerate_tab(tab):
    page = http_text("%s/%s" % (CHANNEL, tab))
    data = embedded(page, "ytInitialData")
    if data is None:
        sys.exit("ytInitialData が読めません: " + tab)
    selected = [t.get("title", "") for t in walk(data, "tabRenderer") if t.get("selected")]
    if not selected or selected[0].lower() not in (tab, "live"):
        return {}
    found, token = read_items(data)
    out = dict(found)
    if token:
        key = re.search(r'"INNERTUBE_API_KEY":"([^"]+)"', page).group(1)
        ver = re.search(r'"INNERTUBE_CLIENT_VERSION":"([^"]+)"', page).group(1)
        ctx = {"client": {"clientName": "WEB", "clientVersion": ver, "hl": "en"}}
        seen = set()
        while token and token not in seen:
            seen.add(token)
            resp = json.loads(http_text("https://www.youtube.com/youtubei/v1/browse?key=" + key,
                                        {"context": ctx, "continuation": token}))
            found, token = read_items(resp)
            out.update(found)
    return out


def tracklist(desc, length):
    rows = {}
    for line in desc.split("\n"):
        m = TIME_RE.search(line)
        if not m:
            continue
        sec = 0
        for part in m.group(1).split(":"):
            sec = sec * 60 + int(part)
        title = (line[:m.start(1)] + " " + line[m.end(1):]).strip()
        title = re.sub(r"^\s*(?:\d{1,3}[.)]\s+)?", "", title)
        title = re.sub(r"\[\s*\]|\(\s*\)", "", title).strip(" \t\r-–—|:·•▶")
        if (length <= 0 or sec < length) and sec not in rows:
            rows[sec] = title
    starts = sorted(rows)
    if len(starts) < 2:
        return []
    ends = starts[1:] + [length if length > 0 else starts[-1] + 300]
    return [{"start": s, "end": e, "title": rows[s]} for s, e in zip(starts, ends)]


def fetch_video(item):
    vid, title = item
    try:
        page = http_text("https://www.youtube.com/watch?v=" + vid)
        pr = embedded(page, "ytInitialPlayerResponse") or {}
        d = pr.get("videoDetails", {})
        length = int(d.get("lengthSeconds") or 0)
        if length <= 0:
            status = pr.get("playabilityStatus", {})
            return {"id": vid, "title": title, "error": status.get("reason") or status.get("status") or "no details"}
        mf = pr.get("microformat", {}).get("playerMicroformatRenderer", {})
        desc = d.get("shortDescription", "")
        return {"id": vid, "title": d.get("title") or title, "length": length,
                "published": mf.get("publishDate") or mf.get("uploadDate"),
                "live": bool(d.get("isLive") or d.get("isUpcoming")),
                "description": desc, "tracks": tracklist(desc, length)}
    except Exception as e:
        return {"id": vid, "title": title, "error": type(e).__name__ + ": " + str(e)[:200]}


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--min-minutes", type=float, default=15, help="これより短い動画はミックスとみなさない")
    ap.add_argument("--refresh", action="store_true", help="取得済みの動画も取り直す")
    a = ap.parse_args()

    listed = enumerate_tab("videos")
    listed.update(enumerate_tab("streams"))
    if not listed:
        sys.exit("動画が 1 本も見つかりません（ページの形が変わった可能性）")
    old = {} if a.refresh else {v["id"]: v for v in (load(VIDEOS, {}) or {}).get("videos", [])}
    todo = [(k, t) for k, t in listed.items() if k not in old]
    print("一覧 %d 本、今回取得 %d 本" % (len(listed), len(todo)))
    with ThreadPoolExecutor(max_workers=3) as ex:
        new = {v["id"]: v for v in ex.map(fetch_video, todo)}

    videos, excluded, errors = [], [], []
    for vid in listed:
        v = old.get(vid) or new[vid]
        if "error" in v:
            errors.append(v)
        elif v["live"] or v["length"] < a.min_minutes * 60:
            excluded.append(v)
        else:
            videos.append(v)
    save(VIDEOS, {"channelId": CHANNEL_ID, "videos": videos,
                  "excluded": [{"id": v["id"], "title": v["title"], "length": v["length"]} for v in excluded],
                  "errors": errors})
    with_tl = [v for v in videos if v["tracks"]]
    print("動画 %d 本 / 合計 %.1f 時間 / 曲目あり %d 本・%d 曲 / 除外 %d / 失敗 %d" % (
        len(videos), sum(v["length"] for v in videos) / 3600, len(with_tl),
        sum(len(v["tracks"]) for v in with_tl), len(excluded), len(errors)))
    for v in errors[:10]:
        print("  失敗", v["id"], v["error"])


if __name__ == "__main__":
    main()
