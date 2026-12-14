package app.tapeibgm

/**
 * v2 から使うコード進行の追加分（v1 の一覧は変えずに、ここに足す）。
 * bars の書き方は Prog と同じ。"IV^V" は「IV のコードをVのベースで」（分数コード・ペダルポイント）。
 * 曲名は有名で確かなものだけ。わからないときは空にする。
 */
object ProgExtra {
    private fun pg(
        id: String, ja: String, alt: String, desc: String, songs: String, genres: String,
        minor: Boolean, bars: String, uses: String
    ): Prog = Prog(
        id, ja, alt, desc,
        if (songs.isEmpty()) emptyList() else songs.split("|"),
        genres.split(" "), minor, bars, uses
    )

    val list: List<Prog> = listOf(
        // ---- J-POP・アニメの定番 ----
        pg(
            "oudou_sus", "王道（sus4でためる）", "IVM7-V7sus4/V7-IIIm7-VIm7",
            "王道進行のVを一度sus4でためてから解決する、いっそうドラマチックな形。", "",
            "citypop lofi funk house edm", false, "IVM7 V7sus4,V7 IIIm7 VIm7",
            "サビ前の盛り上がり、感情が溢れる場面に。"
        ),
        pg(
            "oudou_251", "王道＋ツーファイブ解決", "IVM7-V7-IIIm7-VIm7-IIm7-V7-IM7",
            "王道進行のあとにツーファイブでIM7へ着地する、8小節の形。", "",
            "citypop lofi bossa funk edm", false, "IVM7 V7 IIIm7 VIm7 IIm7 V7 IM7 IM7",
            "ひとつのお話が終わるような、満足感のあるサビに。"
        ),
        pg(
            "oudou_pass", "王道（VI7経由）", "IVM7-V7-IIIm7/VI7-VIm7",
            "IIIm7からVIm7へ行く前にVI7をはさんで、切なさを強めた形。", "",
            "citypop lofi neosoul funk", false, "IVM7 V7 IIIm7,VI7 VIm7",
            "ぐっとくる泣きの場面、夕暮れのBGMに。"
        ),
        pg(
            "oudou_9", "王道（テンション版）", "IVM9-V13-IIIm7-VIm9",
            "王道進行を9thと13thで飾って、おしゃれに仕上げた形。", "",
            "neosoul citypop lofi house", false, "IVM9 V13 IIIm7 VIm9",
            "夜のラウンジ、しっとり上品な曲に。"
        ),
        pg(
            "marusa_a", "丸サ進行（ツーファイブで締め）", "IVM7-III7-VIm7-Vm7/I7（8小節）",
            "丸サ進行を2周して、後半をツーファイブで落ち着かせた形。", "",
            "citypop lofi neosoul funk", false, "IVM7 III7 VIm7 Vm7,I7 IVM7 III7 VIm9 IIm7,V7sus4",
            "ドライブ、夜のカフェ、長く流したい作業用に。"
        ),
        pg(
            "marusa_b", "丸サ進行（バックドア着地）", "IVM7-III7-VIm7-IVm7/bVII7",
            "丸サの前半のあと、IVm7と♭VII7を通ってIへ帰る裏口ルート。", "",
            "citypop neosoul lofi bossa", false, "IVM7 III7 VIm7 IVm7,bVII7",
            "ちょっと気取った都会の夜に。"
        ),
        pg(
            "marusa_c", "丸サ進行（III7♭13）", "IVM7-III7b13-VIm7-IIm7/V7",
            "III7に♭13度を足して、いっそう影のある響きにした形。", "",
            "neosoul citypop lofi", false, "IVM7 III7b13 VIm7 IIm7,V7",
            "雨の夜、少し切ない気分の曲に。"
        ),
        pg(
            "doowop", "1645（50年代進行）", "I-VIm-IV-V",
            "オールディーズでおなじみの、ほのぼの温かい4コード。",
            "Ben E. King「Stand By Me」|The Police「Every Breath You Take」",
            "citypop funk bossa lofi", false, "I VIm IV V",
            "なつかしい、素直でやさしい曲に。"
        ),
        pg(
            "p1625", "1625（ジャズ風）", "IM7-VIm7-IIm7-V7",
            "トニックから5度ずつ下がって戻ってくる、安心感のある循環。", "",
            "bossa lofi citypop funk", false, "IM7 VIm7 IIm7 V7",
            "のんびりした休日、レトロな雰囲気に。"
        ),
        pg(
            "p2516", "2516（テンション版）", "IIm9-V13-IM9-VIm9",
            "ディスコ・AORの定番を9thと13thでやわらかくした形。", "",
            "neosoul citypop house funk garage", false, "IIm9 V13 IM9 VIm9 IIm9 V13 IM9 V7sus4",
            "夜景、ドライブ、ゆったり踊れる曲に。"
        ),
        pg(
            "bmelo1", "Bメロの階段", "IIm7-IIIm7-IVM7-V7sus4/V7",
            "コードが1段ずつ上がって、サビへ向かう期待を作る形。", "",
            "citypop lofi funk house edm", false, "IIm7 IIIm7 IVM7 V7sus4,V7",
            "サビの前の盛り上げ、つなぎの部分に。"
        ),
        pg(
            "bmelo2", "Bメロの下り階段", "IVM7-IIIm7-IIm7-V7sus4/V7",
            "コードが下りながら、最後のsus4で次を待たせる形。", "",
            "citypop lofi neosoul house", false, "IVM7 IIIm7 IIm7 V7sus4,V7",
            "ほっと一息ついてから高まる場面に。"
        ),
        pg(
            "bmelo3", "Bメロの回遊", "VIm7-IVM7-IIm7-V7sus4",
            "トニックに着かないまま漂い、解決を先送りにする形。", "",
            "citypop lofi bossa edm futurebass", false, "VIm7 IVM7 IIm7 V7sus4",
            "解決しない、ふわふわした導入に。"
        ),
        pg(
            "komuro3", "小室進行（VIm-IV-V-IIIm）", "VIm7-IVM7-V7-IIIm7",
            "Iに戻らず、IIIm7で終わる、続きを呼ぶ小室系の形。", "",
            "house funk citypop edm trance", false, "VIm7 IVM7 V7 IIIm7",
            "疾走感があり、どこか切ないダンス曲に。"
        ),
        // ---- ジャズ ----
        pg(
            "rhythm_a", "リズムチェンジ（Aセクション）", "Rhythm changes A",
            "ジャズセッションの定番。I-VI-II-Vを回しながらIVへ行って戻る。",
            "George Gershwin「I Got Rhythm」",
            "bossa lofi funk citypop", false, "IM7,VIm7 IIm7,V7 IIIm7,VI7 IIm7,V7 IM7,I7 IVM7,IVm7 IM7,V7 IM7",
            "軽やかにスイングする、レトロでにぎやかな曲に。"
        ),
        pg(
            "leaves_major", "枯葉風ツーファイブ連鎖", "ii-V-I-IV-vii-III-vi",
            "ツーファイブが4度ずつつながって、長調から短調へ流れ込む。", "Joseph Kosma「枯葉」に似た動き",
            "bossa lofi neosoul", false, "IIm7 V7 IM7 IVM7 VIIm7b5 III7b9 VIm7 VIm7",
            "秋のカフェ、しっとりした大人の曲に。"
        ),
        pg(
            "coltrane", "コルトレーン風（長3度の旅）", "Coltrane-ish major-third cycle",
            "長3度ずつ離れた3つの調（I・♭VI・III）を渡り歩く、ふくらみのある進行を軽くした形。",
            "John Coltrane「Giant Steps」の考え方",
            "bossa neosoul lofi", false, "IM7,bIII7 bVIM7,VII7 IIIM7,V7 IM7",
            "ちょっと不思議で、刺激のある曲に。"
        ),
        pg(
            "backdoor2", "バックドアのツーファイブ", "IVm7-bVII7-IM7-VIm7-IIm7-V7",
            "♭VII7からIM7へ入る裏口のあと、ふつうのツーファイブでもう一周。", "",
            "bossa neosoul citypop lofi", false, "IVm7,bVII7 IM7 VIm7 IIm7,V7",
            "やさしい夜、バーのBGMに。"
        ),
        pg(
            "minor_chain", "短調ツーファイブ連鎖", "IIm7b5-V7b9-Im7-IVm7-bVII7",
            "短調の解決のあと、次の調へ向かってツーファイブがつながる。", "",
            "bossa lofi neosoul dnb", true, "IIm7b5,V7b9 Im7 IVm7,bVII7 bIIIM7",
            "しっとり複雑な、夜の街の曲に。"
        ),
        pg(
            "chrom_ii_v", "半音で下りるツーファイブ", "IIIm7-bIIIdim7-IIm7-bII7-IM7",
            "半音ずつ下がりながらIM7に着地する、ジャズの定番の動き。", "",
            "bossa lofi citypop", false, "IIIm7 bIIIdim7 IIm7 bII7 IM7 IM7",
            "なめらかに落ちていく、おしゃれな曲に。"
        ),
        pg(
            "ii_v_walk", "半音ずらしのツーファイブ", "IIm7-V7-IIIm7-VI7-bIIIm7-bVI7",
            "ツーファイブを半音ずつずらして移動していく動き。", "",
            "bossa lofi", false, "IIm7 V7 IIIm7 VI7 bIIIm7 bVI7 IIm7 V7",
            "ゆらゆら景色が変わる、ジャズ喫茶風の曲に。"
        ),
        pg(
            "tritone2", "裏コードのツーファイブ（8小節）", "IIm7-bII7-IM7-VIm7",
            "V7を♭II7に置きかえたツーファイブを2回、少し形を変えて。", "",
            "bossa neosoul lofi citypop", false, "IIm7 bII7 IM7 VIm7 IIm7 bII7 IM7 IM7",
            "なめらかで気取った夜のBGMに。"
        ),
        pg(
            "dim_chain", "ディミニッシュの階段", "IM7-#Idim7-IIm7-#IIdim7-IIIm7",
            "半音上のdim7を経由して、1段ずつ上がっていく。", "",
            "bossa lofi citypop", false, "IM7 #Idim7 IIm7 #IIdim7 IIIm7 VI7 IIm7 V7",
            "レトロな映画のような曲に。"
        ),
        // ---- ソウル・ゴスペル ----
        pg(
            "gospel_ivv", "ゴスペルのIV/V", "I-IV/V-IIIm7-VIm7",
            "IVのコードをVのベースで鳴らして、ふんわり宙に浮かせる。ゴスペル・R&Bの定番。", "",
            "neosoul funk lofi citypop", false, "IM7 IV^V IIIm7 VIm7 IIm7 IV^V IM7 IM7",
            "明るくて温かい、神聖な空気の曲に。"
        ),
        pg(
            "gospel_134", "1-3-4-♯4dim（ゴスペル）", "I-IIIm7-IV-#IVdim7",
            "IVの次に半音上のdimをはさんで、I/Vへ向かう。ゴスペルの定番の動き。", "",
            "neosoul funk lofi", false, "IM7 IIIm7 IVM7 #IVdim7 I^V IIm7 V7sus4 V7",
            "歌い上げるような盛り上がりの曲に。"
        ),
        pg(
            "plagal", "プレガル（アーメン終止）", "I-IV-I-IV-IVm6-I",
            "IVからIへ静かに戻る、教会の「アーメン」の響き。", "",
            "neosoul funk ambient lofi", false, "I IV I IV IVm6 I V7sus4 V7",
            "ほっとする祈りのような時間に。"
        ),
        pg(
            "gospel_chrom", "ゴスペルの下降ターンアラウンド", "IM7-VI7-IIm7-V7-IIIm7-bIIIdim7-IIm7-V7sus4",
            "回りながら、途中で半音のdimを通って戻る、にぎやかな循環。", "",
            "neosoul funk lofi citypop", false, "IM7 VI7 IIm7 V7 IIIm7 bIIIdim7 IIm7 V7sus4",
            "元気で人懐っこい曲に。"
        ),
        pg(
            "blues12", "12小節ブルース", "12-bar blues",
            "I7・IV7・V7だけで進む、ブルースの基本形。", "",
            "funk lofi bossa", false, "I7 I7 I7 I7 IV7 IV7 I7 I7 V7 IV7 I7 V7",
            "ゆったりしたグルーヴ、夜の酒場の曲に。"
        ),
        pg(
            "blues_minor", "マイナーブルース", "Minor 12-bar blues",
            "短調のI・IVに、V7♭9で引き締める、ほろ苦いブルース。", "",
            "funk lofi neosoul dnb", true, "Im7 Im7 Im7 Im7 IVm7 IVm7 Im7 Im7 bVIM7 V7b9 Im7 V7b9",
            "ほろ酔いの夜、渋い雰囲気の曲に。"
        ),
        // ---- モード（旋法） ----
        pg(
            "dorian2", "ドリアン（Im9-IV9）", "Dorian i-IV (9ths)",
            "ドリアンの特徴音（長6度）が出る、IV9を行き来するグルーヴ。", "",
            "funk neosoul lofi house mtechno garage", true, "Im9 Im9 IV9 IV9",
            "ずっと聴いていられる、ゆれるグルーヴに。"
        ),
        pg(
            "dorian3", "ドリアン（♭VIIを経由）", "Dorian i-bVII-IV-i",
            "ドリアンのIVと、♭VIIを組み合わせた4コード。", "",
            "funk neosoul dnb house", true, "Im7 bVIIM7 IV7 Im7",
            "ひねりのあるクールな曲に。"
        ),
        pg(
            "mixo_vamp", "ミクソリディアンのバンプ", "I7-bVII (Mixolydian vamp)",
            "I7と♭VIIの2つを行き来する、乾いたロック寄りの響き。", "",
            "funk house lofi", false, "I7 I7 bVII bVII",
            "からっとした、体が動き出す曲に。"
        ),
        pg(
            "mixo2", "ミクソリディアン（IV経由）", "I-IV-bVII-IV",
            "♭VIIとIVが交互に入る、広がりのある明るい響き。", "",
            "funk citypop house edm", false, "I IV bVII IV",
            "晴れた日のドライブ、開放的な曲に。"
        ),
        pg(
            "lydian1", "リディアンのゆらぎ（I-II）", "Lydian I-II",
            "IM7とII（長三和音）を行き来する、夢の中のような明るさ。", "",
            "ambient bossa lofi minimal", false, "IM7 II IM7 II",
            "ふわふわ空を飛ぶような、やさしい曲に。"
        ),
        pg(
            "lydian2", "リディアン（II7経由）", "Lydian I-II7-IM7-IVM7#11",
            "II7とIVM7#11で、きらきらした浮遊感を作る。", "",
            "ambient bossa citypop minimal", false, "IM7 II7 IM7 IVM7#11",
            "朝の光、澄んだ空気の曲に。"
        ),
        pg(
            "phrygian1", "フリジアン（i-♭II）", "Phrygian i-bII",
            "短2度上の♭IIM7に寄る、陰りのあるエキゾチックな響き。", "",
            "dnb ambient mtechno trance", true, "Im7 bIIM7 Im7 bIIM7",
            "ミステリアスな夜、映画のような場面に。"
        ),
        pg(
            "phrygian2", "フリジアン（♭VIIを経由）", "Phrygian i-bII-bVII-i",
            "♭IIと♭VIIを組み合わせた、スパイ映画風の響き。", "",
            "dnb mtechno trance synthwave", true, "Im7 bIIM7 bVII Im7",
            "緊張感のある夜の街に。"
        ),
        pg(
            "aeolian2", "エオリアン（i-♭VI-♭VII）", "Aeolian i-bVI-bVII",
            "短調の自然な下降と上昇。広がりのある映画音楽風。", "",
            "dnb ambient synthwave trance edm", true, "Im7 bVIM7 bVII Im7",
            "冒険の始まり、旅の曲に。"
        ),
        pg(
            "aeolian3", "エオリアン（下降形）", "Aeolian i-bVII-bVI-bVII",
            "♭VII・♭VIを行き来する、くり返したくなる短調ループ。", "",
            "synthwave trance dnb mtechno", true, "Im bVII bVIM7 bVII",
            "夜のドライブ、ネオンの街に。"
        ),
        // ---- クラシック・ペダルポイント ----
        pg(
            "pachelbel7", "カノン（7th版）", "Pachelbel's Canon with 7ths",
            "カノン進行を7thコードにして、ジャズっぽくやわらげた形。", "Pachelbel「カノン」",
            "ambient bossa lofi minimal", false, "IM7 V7 VIm7 IIIm7 IVM7 IM7 IIm7 V7",
            "穏やかな朝、やさしい時間に。"
        ),
        pg(
            "pachelbel_m", "カノン（短調）", "Pachelbel's Canon, minor",
            "短調のカノン進行。V（長）でぐっと引き締める。", "",
            "ambient lofi dnb minimal", true, "Im Vm bVIM7 bIIIM7 IVm Im IVm V7",
            "しっとり切ない、物語のような曲に。"
        ),
        pg(
            "pedal_tonic", "トニックペダル", "Tonic pedal point",
            "ベースがIにとどまり、上のコードだけが動く。静かな緊張と安心。", "",
            "ambient lofi neosoul minimal", false, "IM7 IIm7^I IVM7^I IM7",
            "ゆっくり景色が変わる、瞑想のような時間に。"
        ),
        pg(
            "pedal_dom", "ドミナントペダル", "Dominant pedal point",
            "ベースがVにとどまって、解決を先送りにし続ける。サビ前のため息。", "",
            "ambient citypop edm trance lofi", false, "I^V IIm7^V IVM7^V V7",
            "盛り上がる前のため、期待の高まりに。"
        ),
        pg(
            "pedal_minor", "短調のトニックペダル", "Minor tonic pedal point",
            "ベースがImにとどまる、映画音楽でよく聴く厚みのある響き。", "",
            "ambient dnb synthwave trance mtechno", true, "Im7 bVIM7^I bIIIM7^I IVm7^I",
            "壮大な景色、静かな決意の場面に。"
        ),
        pg(
            "bass_desc", "ベースが下りる進行", "I-V/VII-VIm-I/V-IV-I/III-IIm7-V7",
            "ベースが1段ずつ下りていく、なめらかで品のある流れ。", "",
            "ambient lofi bossa citypop", false, "I V^VII VIm I^V IV I^III IIm7 V7",
            "エンドロール、やさしい終わりの場面に。"
        ),
        pg(
            "cliche_major", "長調のラインクリシェ", "I-Iaug-I6-I7",
            "Iのなかで5度の音だけが少しずつ上がる、ぬくもりのある動き。", "",
            "lofi citypop bossa neosoul", false, "I,Iaug I6,I7 IVM7 IVm6",
            "ほのぼのした午後、おだやかな曲に。"
        ),
        pg(
            "cliche_minor2", "短調ラインクリシェ（V7b9へ）", "Im-ImM7-Im7-Im6",
            "同じコードの1音が半音ずつ下がる、陰りのある動き。", "",
            "lofi neosoul bossa dnb synthwave", true, "Im,ImM7 Im7,Im6 IVm7 V7b9",
            "ミステリアスな夜、スパイ映画風の曲に。"
        ),
        pg(
            "romanesca", "ロマネスカ", "Romanesca",
            "ルネサンス・バロックで愛された、♭III-♭VII-i-Vの古い型。", "",
            "ambient lofi dnb minimal trance", true, "bIIIM7 bVII Im7 V7 bIIIM7 bVII Im7 V7",
            "古い物語のような、気品のある曲に。"
        ),
        pg(
            "baroque_circle", "バロックの5度循環", "Circle of fifths",
            "4度ずつ下がり続けて、IM7へ帰る、バロックの定番。", "",
            "ambient bossa lofi", false, "IM7 IVM7 VIIm7b5 IIIm7 VIm7 IIm7 V7 IM7",
            "典雅でおだやかな、午後の曲に。"
        ),
        // ---- EDM・ポップループ ----
        pg(
            "edm_axis", "EDMアンセム（vi-IV-I-V）", "VIm-IV-I-V",
            "三和音でシンプルに回る、フェスの定番ループ。", "",
            "edm trance futurebass house", false, "VIm IV I V",
            "ビルドアップからドロップへ、盛り上がる曲に。"
        ),
        pg(
            "minor_loop", "短調ループ（i-VI-III-VII）", "i-bVI-bIII-bVII",
            "短調のポップ・EDMでいちばん使われる、前向きな4コード。", "",
            "edm trance house synthwave futurebass mtechno", true, "Im bVIM7 bIIIM7 bVII",
            "夜明け前の高揚、走り出す曲に。"
        ),
        pg(
            "i_iv_vi_v", "i-iv-VI-V", "Im-IVm-bVI-V",
            "最後のVが長調になって、ぐっと引っぱる。クラブでも泣ける進行。", "",
            "edm trance synthwave dnb", true, "Im IVm bVI V",
            "切なくも力強い、エモーショナルな曲に。"
        ),
        pg(
            "iv_v_vi", "IV-V-vi", "IV-V-VIm",
            "4-5-6と階段を上るだけの、素直で開けた進行。", "",
            "edm house citypop futurebass", false, "IVM7 V VIm VIm",
            "晴れやかな、祝福のムードの曲に。"
        ),
        pg(
            "futurebass1", "フューチャーベース進行", "IVM9-V-IIIm7-VIm9",
            "明るく進んで、IIIm7とVIm9でふわっと切なくなる。", "",
            "futurebass edm citypop", false, "IVM9 V IIIm7 VIm9",
            "きらきらした、感情があふれる曲に。"
        ),
        pg(
            "edm_anthem2", "ポップアンセム（I-V-vi-IV add9）", "I-V-VIm-IVadd9",
            "世界中のヒット曲の4コードに、add9の輝きを足した形。", "",
            "edm house futurebass citypop", false, "I V VIm IVadd9",
            "前向きで明るい、ハッピーな曲に。"
        ),
        pg(
            "edm_sus", "sus2ループ", "VIm7-IVM7sus2-Isus2-Vsus4",
            "三度の音をぼかして、広がりのある浮遊感にしたループ。", "",
            "edm trance ambient futurebass", false, "VIm7 IVM7sus2 Isus2 Vsus4",
            "朝焼けのような、開放的な曲に。"
        ),
        // ---- ミニマル（1〜2コード） ----
        pg(
            "vamp_m9", "ワンコード（Im9）", "Im9 vamp",
            "ひとつのコードだけを、ずっと鳴らし続ける。変化は音色にまかせる。", "",
            "mtechno minimal garage ambient", true, "Im9",
            "長く流す、集中のためのBGMに。"
        ),
        pg(
            "vamp_m7_add9", "ツーコード（Im7-♭VIIadd9）", "Im7-bVIIadd9 vamp",
            "ふたつのコードをゆっくり行き来する、静かなゆらぎ。", "",
            "mtechno minimal garage dnb", true, "Im7 bVIIadd9",
            "ずっと聴いていられる、淡々とした曲に。"
        ),
        pg(
            "vamp_maj", "メジャー・ツーコード", "IM7-IVM7 vamp",
            "IM7とIVM7を行き来する、やわらかく明るい2コード。", "",
            "minimal mtechno ambient lofi", false, "IM7 IM7 IVM7 IVM7",
            "穏やかな朝、窓辺の時間に。"
        ),
        pg(
            "vamp_sus", "sus色のツーコード", "IM9-IVM7sus2",
            "三度を抜いたsus2で、さらに空気のように軽くした2コード。", "",
            "minimal ambient mtechno", false, "IM9 IM9 IVM7sus2 IVM7sus2",
            "ミニマルな、空気のような曲に。"
        ),
        pg(
            "vamp_m11", "Im11のワンコード", "Im11 vamp",
            "11度まで重ねたm11を、ずっと保つ。深い霧のような響き。", "",
            "mtechno minimal garage ambient", true, "Im11 Im11",
            "夜ふけの、静かな時間に。"
        ),
        // ---- シンセウェイヴ・トランス・ガラージ ----
        pg(
            "sw1", "シンセウェイヴ・ループ", "i-bVI-bIII-bVII",
            "80年代SFのような、夜のハイウェイ。i-VI-III-VIIの定番。", "",
            "synthwave", true, "Im7 bVIM7 bIIIM7 bVII",
            "ネオンの街、夜のドライブに。"
        ),
        pg(
            "sw2", "シンセウェイヴ（♭III-iv）", "i-bIII-iv-bVII",
            "♭IIIとivを行き来して、ほろ苦さを足した形。", "",
            "synthwave", true, "Im bIIIM7 IVm7 bVII",
            "ひとりで走る夜の道に。"
        ),
        pg(
            "sw3", "シンセウェイヴ（下降）", "i-bVII-bVI-bVII",
            "♭VII-♭VIを行き来する、くり返しに向く形。", "",
            "synthwave trance", true, "Im bVII bVIM7 bVII",
            "未来都市、サイバーな夜に。"
        ),
        pg(
            "trance1", "トランス・アンセム", "i-bVI-bIII-bVII",
            "トランスの定番。三和音で大きく、ゲートパッドが似合う。", "",
            "trance edm", true, "Im bVI bIII bVII",
            "空に向かって昇っていくような曲に。"
        ),
        pg(
            "trance2", "トランス（i-v-♭VI-♭VII）", "i-v-bVI-bVII",
            "Vが短三和音になる、旋法的でドラマチックなループ。", "",
            "trance edm synthwave", true, "Im Vm bVI bVII",
            "夜明けのクライマックスに。"
        ),
        pg(
            "ukg1", "UKガラージのm9連鎖", "Im9-IVm9-bIIIM9-bVIM9",
            "9thのコードが4度ずつ上下する、浮遊感のあるガラージ。", "",
            "garage neosoul lofi", true, "Im9 IVm9 bIIIM9 bVIM9",
            "夜の街、ほの暗いクラブの曲に。"
        ),
        pg(
            "ukg2", "ガラージ（IIm9-IIIm7-IVM9）", "IIm9-IIIm7-IVM9-V7sus4",
            "上へ階段をのぼって、最後にsus4でためる。", "",
            "garage neosoul house", false, "IIm9 IIIm7 IVM9 V7sus4",
            "やわらかい、ふわふわの夜に。"
        ),
        pg(
            "ukg3", "ガラージ（m11）", "Im11-IVm11-Im11-bVII9",
            "m11を4度で行き来して、♭VII9で次へ押し出す。", "",
            "garage dnb neosoul mtechno", true, "Im11 IVm11 Im11 bVII9",
            "深い霧のようなベースと、ゆれるビートに。"
        )
    )
}
