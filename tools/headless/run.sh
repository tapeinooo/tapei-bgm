#!/bin/bash
# 3 つの seed（おまかせ・ノリ・おやすみ）を stems つきで作って測る。使い方: ./run.sh ver [分]
export PATH="/opt/homebrew/opt/openjdk/bin:/opt/homebrew/bin:$PATH"
cd "$(dirname "$0")"
V=${1:-23}; M=${2:-9}
for s in "1 0" "2 2" "3 5"; do
  set -- $s
  java -jar out/render.jar --ver $V --seed $1 --mood $2 --minutes $M --stems --out out/v${V}_m$1.wav >/dev/null || exit 1
  echo "== ver $V seed $1 mood $2"
  python3 analyze.py out/v${V}_m$1.wav --short | awk '/^loudness|^peak|^duration/{print} /GROOVE\/DROP only/{f=1} /^json/{f=0} f'
done
