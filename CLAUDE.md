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
