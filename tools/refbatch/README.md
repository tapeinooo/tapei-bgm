# refbatch：参考曲の型をまとめて作る

VantaVoidAudio の公開ミックスから区間を選び、アプリ（RefLearn.kt）と同じ指示文で Gemini に聴いてもらいます。

```
python3 list_videos.py            # 動画と曲目を data/videos.json へ
python3 plan.py                   # 聴く区間を data/plan.json へ（--per-video 8 --budget-hours 7）
python3 run_gemini.py --dry-run   # 送る内容の確認（キー不要）
python3 run_gemini.py --max-requests 1   # まず 1 回だけ試す
python3 run_gemini.py             # 本番。毎日くり返すと続きから進む
python3 export_presets.py         # 集めた型をアプリの内蔵の型（assets/ref_presets.json）にする
```

- キーは `~/keys/gemini-api-key.txt`（表示も記録もしません）。
- 結果は `data/styles.jsonl`、生の返事は `data/raw/`、進み具合は `data/done.json`（どれも git に入れません）。
- 1 日の上限は太平洋時間の日付で数えます。
- 指示文は RefLearn.kt から直接読みます。`schema.py` は RefStyle.kt の写しなので、あちらを直したら合わせます。
