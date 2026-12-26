# headless レンダラーと音の分析

スマホなしで、アプリの曲作りエンジンを Mac で WAV にして測るための道具。`app/` は読むだけで変更しない。

## ビルド
    ./build.sh            # out/render.jar ができる（openjdk と kotlinc は Homebrew）

## レンダリング
    java -jar out/render.jar --seed 1 --minutes 12 --out out/v22_s1.wav
    # --ver V（省略時は CURRENT_VER）  --mood 0〜5 / groove / ノリ など
    # --stems（kick/bass/hats/perc/hook/atmo/fx を別の WAV に。ver 21 以降）
    # --volume 0.8  --bass 0〜4（アプリの音量と「低音の強さ」。省略時はアプリの初期値）

8 小節ごとに区間・BPM・ベース型などを表示し、全小節の情報を `.bars.json` に書く。

## 分析
    python3 analyze.py out/v22_s1.wav          # テキスト表示＋ .analysis.json
    python3 analyze.py x.wav --per4 --short    # GROOVE/DROP の 4 小節ごとの表も出す
    ./run.sh 23 12                             # ver 23 を 3 つの seed・12 分・stems つきで作って測る

`.bars.json` があると GROOVE/DROP だけの帯域・傾き・広がり・stems の比・ブレイクの落ち込み・4/8 小節の動きも出る。

## 仕組みと注意
- 音の流れは Engine.kt と同じ：1024 サンプルずつ render → LowMaster → 音量×0.9 → softClip → 16bit（最初の 0.25 秒はフェードイン）。
- スタブは `stubs/` の Android の Context/SharedPreferences と画面まわりの口だけ。好みの評価と AI のネタは空（入れたての状態）。
- stems（ver 21 以降）は各バスだけを残して作り直したもの。コンプや飽和があるので、足しても元の音と完全には一致しない。
