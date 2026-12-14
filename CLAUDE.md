# たぺいBGM（tapei-bgm）

おしゃれなコード進行の上に、ドラム・ベース・コードを重ねた「伴奏だけ」の曲を、終わりなく自動で作って流し続ける自分用の Android BGM アプリ。

## 共通ルール

このアプリは自分用アプリの共通ルールに従う：
https://github.com/tapeinooo/app-rules/blob/main/RULES.md

作業を始める前に読むこと（読めないときは `add_repo` で `tapeinooo/app-rules` を足すか、
https://raw.githubusercontent.com/tapeinooo/app-rules/main/RULES.md を開く）。
主な点：GitHub Actions でビルド・main への push で自動リリース・版の番号は自動・同じ署名の鍵（Secret に置き、リポジトリに入れない）・アプリの中の更新・
コミットの作者は tapeinooo の noreply・秘密はリポジトリに入れない・利用者への説明は日本語でやさしく。

## このアプリだけの決まり

- メロディは入れない（伴奏だけのBGM）。
- 曲の中身はすべて seed から決める。お気に入りで同じ曲を再生できるように、曲作り（SongPlan・BarGenerator・Generator など）に seed 以外の乱数を使わない。音を鳴らす側のノイズ（ハイハットやクラックルなど）だけは別の乱数でよい。
- 音は全部シンセで作り、音源ファイル（wav・mp3 など）は入れない。
- 機能の説明は README.md。利用者（自分）とのやりとりは日本語で、やさしく。
- 曲の作り方には版（ver）がある（`SongPlan(seed, ver)`）。お気に入り・NowPlaying・再生の指定には seed と一緒に ver を持たせる（保存されていなければ 1）。**ver=1 以前の作り方（SongPlan の buildV1、Generator.generate、Progressions.all、Styles の先頭9ジャンル、乱数を引く順番）は絶対に変えない。** 曲の中身が変わる変更をするときは、`SongPlan.CURRENT_VER` を増やして新しい分岐（buildV2 のように）として足し、古い版は元のまま残す。進行・ジャンルは末尾に足すだけ（順番を変えない・消さない）。
- 新しい版でだけ使う乱数は `drng` など別の乱数（seed から作る）を使うと、ほかの部分がずれにくい。

## v3（いまの標準）：終わりなく少しずつ変わる流れ

- ver=3 は「曲」ではなく、区間（セグメント、4〜16小節）をつないだ 1 本の流れ。区間 k の状態（SegState）は `StreamGen.stateAt(startSeed, k, mask)` で決まる。状態 0 から `Random(mix(startSeed, k))` で小さな変化（層の追加・削除、ドラムの細かい変更、ベース・コンピングの変更、音色のずらし、近い進行への移動、転調、BPM の小さな移動、ジャンルの移り変わり）を 1〜3 個ずつ重ねるだけで、音は作らないので軽い。**この変化のしかた（Stream.kt の乱数の引き方）を変えると v3 のお気に入りが変わる。** 変えるなら ver=4 として新しい分岐を足す。
- 作る側は StreamGen（状態）→ StreamRenderer / StreamBarGen（音）。昔の曲（ver 1・2）は SongPlan / SongRenderer / BarGenerator のまま。Engine は `Source` インターフェース（SongRenderer と StreamRenderer）を鳴らす。昔の曲が終わったら v3 の流れにつなぐ。
- ⏭ は新しい startSeed の流れへ、2.5 秒のなめらかな切り替えで移る。
- お気に入り（v3）は (startSeed, 区間番号 seg, ver=3, mask) と「ジャンル · キー」のラベル。mask は流れが使うジャンルの bit 集合（Prefs.streamMask）で、同じ状態を作り直すために保存する。seg が保存されていなければ 0。流れ全体で mask は変えない（設定の変更は次に ⏭ か起動したときから）。
- 明るさの印（Mood.kt）：進行（Prog.mood）とジャンル（Style.mood）に DARK / BRIGHT。**v3 は DARK だけ使う**（短調・モード・切ない長調の 7th 系。カノン系・I-IV-V 系・ミクソリディアン・EDM アンセムなどは BRIGHT）。v3 の生成進行は Generator.generate3（つねに DARK）。除いたジャンルはジャズワルツ（3拍子）とファンク・ディスコだけ。EDM・トランス・フューチャーベース・ミニマル・ミュージックは暗い版（短調、控えめテンポ、スーパーソウなし）で使う。音色も暗め（Timbre / Tm2 の dark 係数、ハットを控えめ、ローパスは 2.6〜5.2kHz、リバーブ多め、テンポは StreamGen.bpmRange）。
- 新しい進行を足すときは、明るい長調なら何もしなくてよい（既定で BRIGHT）。v3 でも使いたい長調は Mood.DARK_MAJOR に id を足す（短調は自動で DARK）。
- ホーム画面は 1 画面に収める（スクロールなし）。スペクトルと鍵盤が余った高さを使う。設定画面はスクロールしてよい。
