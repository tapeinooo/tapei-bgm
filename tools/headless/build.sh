#!/bin/bash
# headless レンダラーのビルド。app/ のソースは読むだけ（変更しない）。
set -e
export PATH="/opt/homebrew/opt/openjdk/bin:/opt/homebrew/bin:$PATH"
H="$(cd "$(dirname "$0")" && pwd)"
S="$H/../../app/src/main/java/app/tapeibgm"
L="$H/lib"
mkdir -p "$L" "$H/out/gen"

JSON="$L/json-20240303.jar"
CORO="$L/kotlinx-coroutines-core-jvm-1.7.3.jar"
[ -f "$JSON" ] || curl -sSfL -o "$JSON" https://repo1.maven.org/maven2/org/json/json/20240303/json-20240303.jar
[ -f "$CORO" ] || curl -sSfL -o "$CORO" https://repo1.maven.org/maven2/org/jetbrains/kotlinx/kotlinx-coroutines-core-jvm/1.7.3/kotlinx-coroutines-core-jvm-1.7.3.jar

# NowPlaying などの表示用データ型は Engine.kt の中にあるので、ビルド時にそこだけ取り出す
{ echo "package app.tapeibgm"; echo
  awk '/^object Engine /{exit} /^(\/\*\*|data class|class )/{f=1} f' "$S/Engine.kt" | sed '/^\/\*\* 曲を作って鳴らす本体/d'
} > "$H/out/gen/NowPlaying.kt"

# --stems 用：Stream18Renderer.kt の写しに係数を差し込む（app/ は変更しない）
python3 -I "$H/patch.py" "$S/Stream18Renderer.kt" "$H/out/gen/Stream18Renderer.kt"

# UI・サービス・通信（AiDj）以外の全ソースを、そのまま参照してコンパイル
SRC=()
for f in "$S"/*.kt; do
  case "$(basename "$f")" in
    Ui.kt|SettingsUi.kt|UpdateUi.kt|Updater.kt|MainActivity.kt|PlayerService.kt|Pixel.kt|JpFont.kt|Dj.kt|App.kt|Engine.kt|AiDj.kt|RefLearn.kt|Stream18Renderer.kt) ;;
    *) SRC+=("$f") ;;
  esac
done

kotlinc "${SRC[@]}" "$H"/stubs/*.kt "$H"/out/gen/*.kt "$H/Main.kt" \
  -nowarn -cp "$JSON:$CORO" -include-runtime -d "$H/out/render.jar"

# 依存 jar も render.jar に入れて java -jar だけで動くようにする
TMP="$(mktemp -d "$H/out/dep.XXXXXX")"
for j in "$JSON" "$CORO"; do (cd "$TMP" && jar xf "$j"); done
rm -rf "$TMP/META-INF"
jar uf "$H/out/render.jar" -C "$TMP" .
rm -rf "$TMP"
echo "built: $H/out/render.jar"
