# 縮小（R8）の設定。app.tapeibgm をアプリのパッケージ名に置き換える。
# 設定に名前で保存している列挙型の名前は残す
-keepclassmembers enum app.tapeibgm.** { *; }
# スタックトレースを読みやすく
-keepattributes SourceFile,LineNumberTable
