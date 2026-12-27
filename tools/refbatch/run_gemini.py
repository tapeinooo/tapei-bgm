#!/usr/bin/env python3
"""data/plan.json の区間を Gemini に聴かせて data/styles.jsonl に型をためる。"""
import argparse
import json
import re
import sys
import threading
import time
import urllib.error
import urllib.request
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

from common import (DONE, HERE, PLAN, RAW, STYLES, load, load_done, save, today_pt)
from schema import sanitize

KEY_FILE = Path.home() / "keys" / "gemini-api-key.txt"
REFLEARN = HERE.parent.parent / "app/src/main/java/app/tapeibgm/RefLearn.kt"
API = "https://generativelanguage.googleapis.com/v1beta/models"
MAX_CLIPS = 4
MAX_REQUESTS = 8
MAX_FAILS = 3
EXCLUDED = ("image", "tts", "embed", "live", "audio", "computer", "robotics", "imagen", "veo", "aqa",
            "vision", "learnlm", "banana")


def prompt_template():
    """指示文はアプリのソースから直接読む（ずれないように）。"""
    src = REFLEARN.read_text(encoding="utf-8")
    m = re.search(r'fun prompt\(count: Int\): String = """(.*?)""".trim\(\)', src, re.S)
    if not m or "$count" not in m.group(1):
        sys.exit("RefLearn.kt の指示文が見つかりません")
    return m.group(1).strip()


def body(template, url, clips, variant):
    parts = []
    for n, c in enumerate(clips):
        parts.append({"text": "Clip %d:" % (n + 1)})
        meta = {"startOffset": "%ds" % c["start"], "endOffset": "%ds" % c["end"]}
        part = {"fileData": {"fileUri": video_url(c["videoId"]) if "videoId" in c else url, "mimeType": "video/*"}}
        if variant == 0:
            meta["fps"] = 0.2
            part["mediaProcessing"] = "STATIC"
        part["videoMetadata"] = meta
        parts.append(part)
    parts.append({"text": template.replace("$count", str(len(clips)))})
    gc = {"responseMimeType": "application/json", "temperature": 0.2}
    if variant == 0:
        gc["mediaResolution"] = "MEDIA_RESOLUTION_LOW"
    return {"contents": [{"parts": parts}], "generationConfig": gc}


def video_url(vid):
    return "https://www.youtube.com/watch?v=" + vid


def make_requests(pending, mode="spread"):
    if mode == "first":
        # 別々の動画の区間を 4 つずつ 1 回の依頼にまとめる（Gemini 2.5 以降は 1 回に動画 10 本まで）
        return [pending[i:i + MAX_CLIPS] for i in range(0, len(pending), MAX_CLIPS)]
    """動画ごとに 4 区間ずつ。1 回目は 1 つおきに取り、全動画を一巡してから残りへ進む。
    later の付いた区間（盛り上がりは済んだ曲の前半）は、ほかが全部済んでから。"""
    later = [c for c in pending if c.get("later")]
    if later and len(later) < len(pending):
        return make_requests([c for c in pending if not c.get("later")], mode) + make_requests(later, mode)
    by_video = {}
    for c in pending:
        by_video.setdefault(c["videoId"], []).append(c)
    rounds = []
    for clips in by_video.values():
        order = sorted(clips, key=lambda c: (c["n"] % 2, c["n"]))
        for r in range(0, len(order), MAX_CLIPS):
            rounds.append((r // MAX_CLIPS, sorted(order[r:r + MAX_CLIPS], key=lambda c: c["start"])))
    rounds.sort(key=lambda x: x[0])
    return [c for _, c in rounds]


def seconds(clips):
    return sum(c["end"] - c["start"] for c in clips)


class Stop(Exception):
    pass


class Runner:
    def __init__(self, key, budget_sec):
        self.key = key
        self.budget = budget_sec
        self.lock = threading.Lock()
        self.stop = threading.Event()
        self.done = load_done()
        self.reserved = 0
        self.cool = {}
        self.dropped = set()
        self.rot = 0
        self.template = prompt_template()
        self.models = self.list_models()

    def redact(self, s):
        return s.replace(self.key, "***")

    def call(self, url, data=None, timeout=180):
        headers = {"x-goog-api-key": self.key}
        if data is not None:
            headers["Content-Type"] = "application/json"
        try:
            with urllib.request.urlopen(urllib.request.Request(url, data=data, headers=headers), timeout=timeout) as r:
                return r.status, r.read().decode("utf-8", "replace")
        except urllib.error.HTTPError as e:
            return e.code, self.redact(e.read().decode("utf-8", "replace"))

    def list_models(self):
        try:
            code, resp = self.call(API + "?pageSize=1000", timeout=30)
        except OSError as e:
            sys.exit("モデル一覧が取れません: " + self.redact(str(e)))
        if code != 200:
            sys.exit("モデル一覧が取れません: HTTP %d %s" % (code, resp[:300]))
        out = []
        for m in json.loads(resp).get("models", []):
            name = m.get("name", "").removeprefix("models/")
            if (name.startswith("gemini-") and not any(w in name for w in EXCLUDED)
                    and "generateContent" in m.get("supportedGenerationMethods", [])):
                out.append(name)
        if not out:
            sys.exit("使えるモデルがありません")
        return out

    def candidates(self):
        """pro → flash → flash-lite。層ごとに休んでいないものを 2 つまで。"""
        def tier(n):
            return 0 if "-pro" in n else 1 if "flash" in n and "lite" not in n else 2

        def ver(n):
            m = re.match(r"gemini-(\d+(?:\.\d+)?)", n)
            return float(m.group(1)) if m else 0.0

        with self.lock:
            now = time.time()
            self.rot += 1
            out = []
            for t in (0, 1, 2):
                ok = [n for n in self.models
                      if tier(n) == t and n not in self.dropped and self.cool.get(n, 0) <= now]
                key = lambda n: (-ver(n), n)
                pre = lambda n: "preview" in n or "exp" in n
                stable = sorted((n for n in ok if not pre(n)), key=key)
                if stable:
                    o = self.rot % len(stable)
                    stable = stable[o:] + stable[:o]
                out += (stable + sorted((n for n in ok if pre(n)), key=key))[:2]
            return out

    def wait_models(self):
        while not self.stop.is_set():
            m = self.candidates()
            if m:
                return m
            with self.lock:
                until = [self.cool.get(n, 0) for n in self.models if n not in self.dropped]
            if not until or min(until) - time.time() > 300:
                raise Stop("使えるモデルがなくなりました（回数の上限）")
            self.stop.wait(max(1, min(until) - time.time()))
        raise Stop("中止")

    def rest(self, model, code, resp):
        with self.lock:
            if code == 404:
                if "models/" in resp:
                    self.dropped.add(model)
            elif code == 429 and ("PerDay" in resp or "limit: 0" in resp):
                self.dropped.add(model)
            else:
                self.cool[model] = time.time() + (60 if code == 429 else 120)

    def reserve(self, sec):
        with self.lock:
            used = self.done["usage"].get(today_pt(), 0)
            if used + self.reserved + sec > self.budget:
                return False
            self.reserved += sec
            return True

    def run_one(self, clips):
        if self.stop.is_set():
            return
        sec = seconds(clips)
        if not self.reserve(sec):
            return
        try:
            self.listen(clips)
        except Stop as e:
            if not self.stop.is_set():
                print(e)
            self.stop.set()
        except Exception as e:
            print("失敗 %s: %s %s" % (clips[0]["id"], type(e).__name__, self.redact(str(e))[:200]))
        finally:
            with self.lock:
                self.reserved -= sec

    def listen(self, clips):
        """400 のときは形を簡単にする（0＝全指定、1＝解像度・mediaProcessing・fps なし、2＝まん中の 1 区間）。"""
        url = video_url(clips[0]["videoId"])
        models = self.wait_models()
        variant = requests = i = limited = 0
        while i < len(models) and requests < MAX_REQUESTS and not self.stop.is_set():
            model = models[i]
            used = [clips[len(clips) // 2]] if variant >= 2 else clips
            requests += 1
            try:
                code, resp = self.call(API + "/" + model + ":generateContent",
                                       json.dumps(body(self.template, url, used, variant)).encode())
            except OSError as e:
                print("通信失敗 %s: %s" % (model, self.redact(str(e))[:200]))
                i += 1
                continue
            low = resp.lower()
            if 200 <= code < 300:
                if self.accept(model, resp, used):
                    return
                i += 1
            elif code == 401 or "api key not valid" in low or "api_key_invalid" in low:
                raise Stop("キーが正しくないようです")
            elif code == 429 or "resource_exhausted" in low:
                self.rest(model, 429, resp)
                print("429 %s → 次のモデルへ" % model)
                self.stop.wait(min(60, 5 * 2 ** limited))
                limited += 1
                i += 1
            elif code == 400:
                print("400 %s variant=%d %s" % (model, variant, " ".join(resp.split())[:200]))
                if variant == 0:
                    variant = 1
                elif variant == 1 and len(clips) > 1:
                    variant = 2
                else:
                    i += 1
            else:
                if code != 403:
                    self.rest(model, code, resp)
                print("HTTP %d %s" % (code, model))
                i += 1
        if self.stop.is_set() or limited:
            return  # 回数の上限は区間の失敗に数えない
        with self.lock:
            for c in clips:
                self.done["failed"][c["id"]] = self.done["failed"].get(c["id"], 0) + 1
            save(DONE, self.done)

    def accept(self, model, resp, used):
        """200 の返事を保存して型を拾う。1 つも拾えなければ False。"""
        first = used[0]
        with self.lock:
            day = today_pt()
            self.done["usage"][day] = self.done["usage"].get(day, 0) + seconds(used)
            save(DONE, self.done)
        k = first["n"]
        path = RAW / ("%s_%d.json" % (first["videoId"], k))
        RAW.mkdir(parents=True, exist_ok=True)
        path.write_text(self.redact(resp), encoding="utf-8")
        rows = []
        try:
            parts = json.loads(resp)["candidates"][0]["content"]["parts"]
            text = "".join(p.get("text", "") for p in parts if isinstance(p, dict) and not p.get("thought"))
            a, b = text.find("{"), text.rfind("}")
            styles = json.loads(text[a:b + 1]).get("styles", [])
            taken = set()
            for i, o in enumerate(styles[:len(used)]):
                data = sanitize(o)
                if data is None:
                    continue
                try:
                    j = int(o.get("clip", i + 1)) - 1
                except (TypeError, ValueError, OverflowError):
                    j = i
                if not 0 <= j < len(used) or j in taken:
                    j = i
                taken.add(j)
                c = used[j]
                rows.append({"videoId": c["videoId"], "start": c["start"], "end": c["end"],
                             "trackTitle": c["trackTitle"], "url": video_url(c["videoId"]), "model": model,
                             "createdAt": int(time.time() * 1000), "data": data})
        except (KeyError, IndexError, TypeError, ValueError, AttributeError):
            pass
        if not rows:
            return False
        with self.lock:
            with STYLES.open("a", encoding="utf-8") as f:
                for r in rows:
                    f.write(json.dumps(r, ensure_ascii=False) + "\n")
            got = {(r["videoId"], r["start"]) for r in rows}
            for c in used:
                self.done["done"][c["id"]] = "ok" if (c["videoId"], c["start"]) in got else "empty"
            save(DONE, self.done)
        print("%s %s: %d/%d 型" % (model, first["videoId"], len(rows), len(used)))
        return True


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--dry-run", action="store_true", help="キーを読まず、送る内容だけ表示")
    ap.add_argument("--budget-hours", type=float, help="省くと plan.json の値")
    ap.add_argument("--max-requests", type=int, help="試運転用：今回送る依頼の数")
    a = ap.parse_args()

    plan = load(PLAN)
    if not plan:
        sys.exit("先に plan.py を動かしてください")
    budget = (a.budget_hours or plan["budgetHours"]) * 3600
    done = load_done()
    pending = [c for c in plan["clips"]
               if c["id"] not in done["done"] and done["failed"].get(c["id"], 0) < MAX_FAILS]
    reqs = make_requests(pending, plan.get("mode", "spread"))
    if a.max_requests is not None:
        reqs = reqs[:a.max_requests]

    if a.dry_run:
        room = budget - done["usage"].get(today_pt(), 0)
        today = []
        for r in reqs:
            if seconds(r) <= room:
                today.append(r)
                room -= seconds(r)
        print("本日分: 依頼 %d / 区間 %d / %.2f 時間（残り全体: 依頼 %d）" % (
            len(today), sum(map(len, today)), sum(map(seconds, today)) / 3600, len(reqs)))
        template = prompt_template()
        for n, r in enumerate(today[:2]):
            print("\n--- sample %d: POST %s/<model>:generateContent  %s" % (n + 1, API, [c["trackTitle"] for c in r]))
            print(json.dumps(body(template, video_url(r[0]["videoId"]), r, 0), ensure_ascii=False, indent=1))
        return

    try:
        key = KEY_FILE.read_text().strip()
    except OSError:
        sys.exit("キーのファイルがありません: %s" % KEY_FILE)
    if not key:
        sys.exit("キーのファイルが空です")
    runner = Runner(key, budget)
    with ThreadPoolExecutor(max_workers=3) as ex:
        try:
            list(ex.map(runner.run_one, reqs))
        except KeyboardInterrupt:
            runner.stop.set()
    print("本日送った区間: %.2f 時間 / 処理済み区間: %d" % (
        runner.done["usage"].get(today_pt(), 0) / 3600, len(runner.done["done"])))


if __name__ == "__main__":
    main()
