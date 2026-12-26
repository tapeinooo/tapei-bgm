"""refbatch の共通部品（標準ライブラリのみ）。"""
import json
import os
import random
import time
import urllib.error
import urllib.request
from pathlib import Path

HERE = Path(__file__).resolve().parent
# 別のチャンネルは REFBATCH_DATA=data_<名前> で別のフォルダに分ける
DATA = HERE / os.environ.get("REFBATCH_DATA", "data")
RAW = DATA / "raw"
VIDEOS = DATA / "videos.json"
PLAN = DATA / "plan.json"
DONE = DATA / "done.json"
STYLES = DATA / "styles.jsonl"


def load(path, default=None):
    if not path.exists():
        return default
    return json.loads(path.read_text(encoding="utf-8"))


def save(path, obj):
    path.parent.mkdir(parents=True, exist_ok=True)
    tmp = path.with_name(path.name + ".tmp")
    tmp.write_text(json.dumps(obj, ensure_ascii=False, indent=1), encoding="utf-8")
    os.replace(tmp, path)


def http_text(url, body=None, tries=5):
    """YouTube 用の取得。429/5xx と通信失敗は待って取り直す。"""
    headers = {"User-Agent": "Mozilla/5.0", "Accept-Language": "en"}
    data = None
    if body is not None:
        data = json.dumps(body).encode()
        headers["Content-Type"] = "application/json"
    for n in range(tries):
        time.sleep(0.3 + random.random() * 0.4)
        try:
            with urllib.request.urlopen(urllib.request.Request(url, data=data, headers=headers), timeout=30) as r:
                return r.read().decode("utf-8", "replace")
        except urllib.error.HTTPError as e:
            if (e.code != 429 and e.code < 500) or n == tries - 1:
                raise
        except (urllib.error.URLError, TimeoutError, ConnectionError):
            if n == tries - 1:
                raise
        time.sleep(2 ** (n + 1))


def clip_id(video_id, start):
    return "%s:%d" % (video_id, start)


def load_done():
    d = load(DONE, {}) or {}
    d.setdefault("done", {})    # clipId -> "ok" / "empty"
    d.setdefault("usage", {})   # 太平洋時間の日付 -> 送った秒数
    d.setdefault("failed", {})  # clipId -> 失敗回数
    return d


def today_pt():
    """Gemini の回数制限が切り替わる太平洋時間の日付。"""
    try:
        from zoneinfo import ZoneInfo
        from datetime import datetime
        return datetime.now(ZoneInfo("America/Los_Angeles")).strftime("%Y-%m-%d")
    except Exception:
        return time.strftime("%Y-%m-%d", time.gmtime(time.time() - 8 * 3600))
