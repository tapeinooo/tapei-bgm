package app.tapeibgm

/**
 * コード進行 1 つぶん。bars は小節を空白で区切り、1 小節に 2 つ入れるときは "," でつなぐ。
 * 度数はキーのトニックからの長音階ベース（短調は ♭ を付けて書く）。
 */
class Prog(
    val id: String,
    val nameJa: String,
    val nameAlt: String,
    val desc: String,
    val songs: List<String>,
    val genres: List<String>,
    val minor: Boolean,
    val bars: String,
    val uses: String,
    val waltz: Boolean = false,
    val generated: Boolean = false
) {
    /** 明るさの印（Mood.DARK＝v3 で使える暗め・切ない系。Mood.BRIGHT＝v3 では使わない） */
    val mood: Int get() = Mood.of(this)
}

object Progressions {
    /** v1（最初の版）の進行一覧。お気に入りを守るため、中身も順番も変えないこと */
    val all: List<Prog> = listOf(
        Prog(
            "marusa", "丸サ進行", "Just the Two of Us 進行",
            "トニックに着地せず循環する浮遊感が魅力。おしゃれ系の定番。",
            listOf("椎名林檎「丸ノ内サディスティック」", "Grover Washington, Jr.「Just the Two of Us」", "YOASOBI「夜に駆ける」"),
            listOf("citypop", "lofi", "neosoul", "funk"), false,
            "IVM7 III7 VIm7 Vm7,I7",
            "夜のドライブ、カフェ、作業用。都会的でちょっと切ない雰囲気の曲に。"
        ),
        Prog(
            "oudou", "王道進行", "Royal Road（IV-V-IIIm-VIm）",
            "ぐっと盛り上がって切なく落ちる、J-POPのいちばん有名な形。",
            listOf("Official髭男dism「Pretender」", "King Gnu「白日」の一部"),
            listOf("citypop", "lofi", "funk", "house"), false,
            "IVM7 V7 IIIm7 VIm7",
            "感動的なサビ、エモい場面、明るさと切なさが混ざる曲に。"
        ),
        Prog(
            "komuro", "小室進行", "VIm-IV-V-I",
            "短調から始まって明るく解決する、90年代ダンスポップの形。",
            listOf("TRF や globe など小室哲哉さんの多くの曲"),
            listOf("house", "funk", "citypop"), false,
            "VIm IV V I",
            "疾走感のあるダンス曲、エネルギーのある場面に。"
        ),
        Prog(
            "canon", "カノン進行", "Pachelbel's Canon",
            "ベースが順番に下りていく、美しく安定した流れ。",
            listOf("Pachelbel「カノン」", "Green Day「Basket Case」"),
            listOf("ambient", "lofi", "bossa"), false,
            "I V VIm IIIm IV I IV V",
            "穏やかな朝、ウェディング風のやさしい場面に。"
        ),
        Prog(
            "jttou_minor", "短調の丸サ", "Just the Two of Us minor form",
            "短調で♭VIから始まる、ほろ苦い循環。夜の雰囲気がぴったり。",
            listOf("Roberta Flack 風のスロージャム"),
            listOf("citypop", "neosoul", "lofi"), true,
            "bVIM7 V7 Im7 IVm7,bVII7",
            "しっとりした夜、雨の日、物思いにふける時間に。"
        ),
        Prog(
            "ii_v_i", "ツーファイブワン", "ii-V-I",
            "ジャズの基本。緊張（V7）から解決（IM7）へ。",
            listOf("Bill Evans「Autumn Leaves」の一部", "Frank Sinatra「Fly Me to the Moon」の一部"),
            listOf("bossa", "lofi", "neosoul"), false,
            "IIm7 V7 IM7 IM7",
            "大人っぽいカフェ、ジャズ喫茶風の作業用に。"
        ),
        Prog(
            "rhythm", "I-VI-II-V 循環", "Rhythm Changes turnaround",
            "ぐるぐる回り続ける、ジャズとオールディーズの定番。",
            listOf("George Gershwin「I Got Rhythm」"),
            listOf("bossa", "funk", "lofi"), false,
            "IM7 VI7 IIm7 V7",
            "軽やかで楽しい、レトロな雰囲気の曲に。"
        ),
        Prog(
            "6251", "6-2-5-1", "VIm7-IIm7-V7-IM7",
            "下に向かって五度ずつ進む、とても自然な流れ。",
            listOf("Frank Sinatra「Fly Me to the Moon」"),
            listOf("bossa", "citypop", "lofi", "funk"), false,
            "VIm7 IIm7 V7 IM7",
            "ひと息つくBGM、落ち着いたカフェに。"
        ),
        Prog(
            "lofi_iv", "ローファイ定番", "IVM7-IIIm7-VIm7-V",
            "最後をsus4で溜めて、ゆるく循環する。",
            listOf("lo-fi hip hop 系のビートに多い形"),
            listOf("lofi", "neosoul", "citypop"), false,
            "IVM7 IIIm7 VIm7 V7sus4,V7",
            "勉強や作業、ゆったりしたい夜に。"
        ),
        Prog(
            "bossa_turn", "ボサ風ターンアラウンド", "IM7-II7-IIm7-V7",
            "II7が一瞬だけ明るい色を差す、ボサノバのお決まり。",
            listOf("A.C.ジョビン「イパネマの娘」に似た動き"),
            listOf("bossa", "lofi"), false,
            "IM7 II7 IIm7 V7",
            "南国のカフェ、昼下がりの散歩に。"
        ),
        Prog(
            "ipanema", "イパネマ風", "IM7-II7-IIm7-bII7",
            "最後が裏コード（♭II7）で、すべるように戻る。",
            listOf("A.C.ジョビン「イパネマの娘」"),
            listOf("bossa"), false,
            "IM7 II7 IIm7 bII7",
            "海辺、リゾート、軽やかな午後に。"
        ),
        Prog(
            "sdm", "サブドミナントマイナー", "IVM7-IVm6-IIIm7-VIm7",
            "IVが長調から短調に変わる瞬間の、胸がきゅっとする響き。",
            listOf("バラード定番の借用和音"),
            listOf("citypop", "lofi", "neosoul"), false,
            "IVM7 IVm6 IIIm7 VIm7",
            "切ないシーン、夕暮れ、エモい場面に。"
        ),
        Prog(
            "gyaku", "逆循環", "I-♭III-♭VI-♭II",
            "調の外に大きくふくらんで、裏コードで戻ってくる、スリリングな循環。",
            listOf("ジャズ・フュージョンでよく使われる動き"),
            listOf("neosoul", "bossa"), false,
            "IM7 bIIIM7 bVIM7 bII7",
            "凝った雰囲気、少し不思議な場面に。"
        ),
        Prog(
            "royal2", "王道＋セカンダリードミナント", "Royal road with secondary dominant",
            "王道進行の途中にIII7をはさんで、VIm7へ強く引っぱる。",
            listOf("小さな恋のうた系の J-POP バラード"),
            listOf("citypop", "funk", "house"), false,
            "IVM7 V7 III7 VIm7",
            "感情が高ぶる場面、ドラマチックな曲に。"
        ),
        Prog(
            "parallel", "平行調ゆれ", "Relative major/minor sway",
            "長調と短調（VIm7）を行き来して、最後のIII7で短調へ寄せる。",
            listOf("多くのJ-POPバラードの動き"),
            listOf("lofi", "citypop", "neosoul"), false,
            "VIm7 IVM7 IM7 III7",
            "ほんのり切ない、やさしい雨の日に。"
        ),
        Prog(
            "neosoul1", "ネオソウル進行", "IIm9-V13-IM9-VI7b9",
            "テンションの多いコードがとろけるように流れる。",
            listOf("D'Angelo や Erykah Badu などネオソウルの空気"),
            listOf("neosoul", "lofi", "citypop"), false,
            "IIm9 V13 IM9 VI7b9",
            "夜ふけのラウンジ、リラックスしたい時間に。"
        ),
        Prog(
            "neosoul2", "ネオソウル（IVM9始まり）", "IVM9-IIIm7-IIm9-V13",
            "上から下へ、やわらかく落ちていく流れ。",
            listOf("ネオソウル、R&B のバラード"),
            listOf("neosoul", "lofi"), false,
            "IVM9 IIIm7 IIm9 V13",
            "しっとりした夜、静かな部屋に。"
        ),
        Prog(
            "rhodes", "ロードス・ムード", "IM9-IIIm7-IVM9-IVm9",
            "最後にIVが短調に変わって、とろんと切なくなる。",
            listOf("ネオソウル、ローファイでよくある流れ"),
            listOf("neosoul", "lofi", "citypop"), false,
            "IM9 IIIm7 IVM9 IVm9",
            "夢うつつのような、ゆるい時間に。"
        ),
        Prog(
            "dorian", "ドリアンのバンプ", "Im7-IV7 (Dorian vamp)",
            "2つのコードを行き来するだけで、ファンキーな気分に。",
            listOf("Santana「Oye Como Va」", "Herbie Hancock「Chameleon」"),
            listOf("funk", "lofi", "neosoul", "dnb"), true,
            "Im7 IV7 Im7 IV7",
            "グルーヴ重視のBGM、長く流しても飽きない曲に。"
        ),
        Prog(
            "aeolian", "エオリアン進行", "bVI-bVII-Im (Aeolian)",
            "短調の壮大な3コード。広がりのある映画音楽風。",
            listOf("映画やゲームのサウンドトラックに多い形"),
            listOf("ambient", "house", "dnb"), true,
            "bVIM7 bVII Im7 Im7",
            "壮大な景色、旅の場面、集中したい時間に。"
        ),
        Prog(
            "jazz436", "ジャズ風 4-3-6-2-5", "IVM7-IIIm7-VIm7/VI7-IIm7/V7",
            "下りながらVI7とV7で引っぱる、おしゃれな循環。",
            listOf("ジャズ・スタンダード風の動き"),
            listOf("bossa", "citypop", "lofi"), false,
            "IVM7 IIIm7 VIm7,VI7 IIm7,V7",
            "ホテルのラウンジ、都会の夜景に。"
        ),
        Prog(
            "citypop1", "シティポップ進行", "IVM7-V/IV-IIIm7-VIm7",
            "I7を経由して下る、80年代シティポップの空気。",
            listOf("山下達郎や竹内まりや系のサウンドに近い動き"),
            listOf("citypop", "funk"), false,
            "IVM7 V7/IV IIIm7 VIm7",
            "ドライブ、夏の夕方、ネオンの街に。"
        ),
        Prog(
            "ambient1", "リディアンの浮遊", "IM9-IVM7#11-VIm9-IVM7#11",
            "IVにシャープ11度を足して、夢のようにふわっと漂う。",
            listOf("アンビエントや映画音楽によくある響き"),
            listOf("ambient", "dnb"), false,
            "IM9 IVM7#11 VIm9 IVM7#11",
            "眠る前、瞑想、ぼんやりしたい時間に。"
        ),
        Prog(
            "ambient2", "やさしい上昇", "IM9-IIIm7-IVM9-IM9",
            "ゆっくり明るくなっていく、朝のような流れ。",
            listOf("アンビエントのパッド曲に多い形"),
            listOf("ambient", "lofi"), false,
            "IM9 IIIm7 IVM9 IM9",
            "朝の光、静かな読書に。"
        ),
        Prog(
            "waltz1", "ジャズワルツ循環", "I-VI-II-V (3/4)",
            "3拍子でゆったり回る、やさしい循環。",
            listOf("ジャズワルツの定番の動き"),
            listOf("waltz"), false,
            "IM7 VIm7 IIm7 V7",
            "散歩、やさしい昼下がり、おとぎ話の場面に。", true
        ),
        Prog(
            "waltz2", "ワルツ（短調）", "Im7-bVIM7-IIm7b5-V7 (3/4)",
            "短調の3拍子。月夜のような静かな緊張。",
            listOf("ジャズワルツや映画音楽でよくある動き"),
            listOf("waltz"), true,
            "Im7 bVIM7 IIm7b5 V7",
            "夜の散歩、ほの暗い洋館の雰囲気に。", true
        ),
        Prog(
            "waltz3", "ワルツ（王道）", "IVM7-V7-IIIm7-VIm7-IIm7-V7-IM7 (3/4)",
            "王道進行を3拍子で。やわらかく広がる。",
            listOf("ワルツ風のJ-POPバラード"),
            listOf("waltz"), false,
            "IVM7 V7 IIIm7 VIm7 IIm7 V7 IM7 IM7",
            "ゆれるような、やさしい時間に。", true
        ),
        Prog(
            "autumn", "枯葉進行", "Autumn Leaves changes",
            "ツーファイブが連なって、長調と短調を行き来する。",
            listOf("Joseph Kosma「枯葉」"),
            listOf("bossa", "lofi", "neosoul"), true,
            "IVm7 bVII7 bIIIM7 bVIM7 IIm7b5 V7b9 Im7 Im7",
            "秋の夕暮れ、しっとりした大人の時間に。"
        ),
        Prog(
            "pop4", "ポップ4コード", "I-V-VIm-IV",
            "世界中のヒット曲で使われる、いちばん素直な4コード。",
            listOf("The Beatles「Let It Be」", "Journey「Don't Stop Believin'」"),
            listOf("house", "lofi", "funk", "citypop"), false,
            "I V VIm IV",
            "元気な朝、前向きな気分の曲に。"
        ),
        Prog(
            "axis", "ループ進行", "VIm-IV-I-V",
            "短調っぽく始まって明るく戻る、エモい循環。",
            listOf("多くのポップ・ロックの定番ループ"),
            listOf("house", "citypop", "lofi"), false,
            "VIm7 IVM7 I V7",
            "疾走感と切なさの間、ドライブ向きの曲に。"
        ),
        Prog(
            "andalusian", "アンダルシア進行", "Im-bVII-bVI-V",
            "下降していく、フラメンコ風のドラマチックな進行。",
            listOf("Ray Charles「Hit the Road Jack」"),
            listOf("house", "dnb", "funk"), true,
            "Im7 bVII bVIM7 V7",
            "ドラマチックな場面、強い意志を感じる曲に。"
        ),
        Prog(
            "minor_ii_v", "短調のツーファイブ", "IIm7b5-V7b9-Im7",
            "短調の解決。影のある緊張が最後にふっと落ち着く。",
            listOf("Frank Sinatra「Fly Me to the Moon」の後半"),
            listOf("bossa", "neosoul", "lofi"), true,
            "IIm7b5 V7b9 Im7 Im7",
            "憂いのある夜、しっとりしたシーンに。"
        ),
        Prog(
            "bossa_minor", "ボサの短調", "Im7-IIm7b5-V7b9-Im7",
            "短調のボサノバでよく使う、哀愁の循環。",
            listOf("ボサノバの短調曲に多い動き"),
            listOf("bossa"), true,
            "Im7 IIm7b5 V7b9 Im7",
            "夕暮れの海辺、ほろ苦い思い出に。"
        ),
        Prog(
            "lofi_minor", "ローファイ短調", "Im9-IVm7-bVIM9-V7sus4",
            "短調のゆるい循環。最後のsus4で次を待つ。",
            listOf("lo-fi ビートの定番の短調ループ"),
            listOf("lofi", "neosoul", "dnb"), true,
            "Im9 IVm7 bVIM9 V7sus4,V7b9",
            "夜更かし、雨の日の作業に。"
        ),
        Prog(
            "dnb1", "チル・ドラムンベース", "Im9-bVIM9-bIIIM9-bVII9",
            "短調の4コードが、ゆるやかに上下する。",
            listOf("リキッドDnB系の空気感"),
            listOf("dnb", "ambient", "house"), true,
            "Im9 bVIM9 bIIIM9 bVII9",
            "夜の都会、ネオンの下を歩くような曲に。"
        ),
        Prog(
            "house1", "ディープハウス進行", "Im9-bVIM7-bIIIM7-bVII7",
            "ずっと続けられる、浮遊感のある短調ループ。",
            listOf("ディープハウスによくあるループ"),
            listOf("house", "dnb"), true,
            "Im9 bVIM7 bIIIM7 bVII7",
            "クラブの夜、長く流すBGMに。"
        ),
        Prog(
            "funk1", "ファンク9th", "I9-IV9-I9-V9",
            "全部のコードが9thで、ブルースの形をファンキーに。",
            listOf("ジェームス・ブラウン系のファンクに多い形"),
            listOf("funk"), false,
            "I9 IV9 I9 V9",
            "グルーヴ重視の元気な曲、ダンスのBGMに。"
        ),
        Prog(
            "disco1", "ツーファイブ・ディスコ", "IIm7-V7-IM7-VIm7",
            "ディスコやシティポップで使われる、軽やかな循環。",
            listOf("70〜80年代のディスコ、AORに多い形"),
            listOf("funk", "citypop", "house"), false,
            "IIm7 V7 IM7 VIm7",
            "ミラーボールの下、きらびやかな場面に。"
        ),
        Prog(
            "mixo", "ミクソリディアン", "I-bVII-IV-I",
            "♭VIIが入ると、ロック寄りの明るく乾いた響きになる。",
            listOf("Lynyrd Skynyrd「Sweet Home Alabama」"),
            listOf("funk", "house"), false,
            "I bVII IVM7 I",
            "からっとした青空、ドライブに。"
        ),
        Prog(
            "backdoor", "バックドア", "IVm7-bVII7-IM7-VIm7",
            "Vを使わず、♭VII7から入ってIM7に着く別ルート。",
            listOf("ジャズ・バラードでよく使われる動き"),
            listOf("bossa", "neosoul", "citypop"), false,
            "IVm7 bVII7 IM7 VIm7",
            "やさしい夜、バーのBGMに。"
        ),
        Prog(
            "tritone", "裏コードのツーファイブ", "IIm7-bII7-IM7",
            "V7を♭II7に置きかえて、なめらかに下りていく。",
            listOf("ジャズの代理コードの基本"),
            listOf("bossa", "lofi", "neosoul"), false,
            "IIm7 bII7 IM7 IM7",
            "おしゃれなラウンジ、都会の夜に。"
        ),
        Prog(
            "dim_pass", "ディミニッシュ経由", "IM7-#Idim7-IIm7-V7",
            "IからIIm7へ、半音上のdim7がやさしくつなぐ。",
            listOf("ジャズ・スタンダードの定番の動き"),
            listOf("bossa", "lofi", "citypop"), false,
            "IM7 #Idim7 IIm7 V7",
            "レトロなジャズ喫茶の雰囲気に。"
        ),
        Prog(
            "cliche", "ラインクリシェ", "Line cliche (ImM7-Im7-Im6)",
            "同じコードの中で1音だけ半音ずつ下がって、陰りが出る。",
            listOf("The Beatles「Michelle」"),
            listOf("lofi", "neosoul", "bossa", "ambient"), true,
            "ImM7 Im7 Im6 IVm7",
            "ミステリアスな夜、映画のような場面に。"
        ),
        Prog(
            "jt_lofi2", "ほろ酔い循環", "IIIm7-VI7-IIm7-V7",
            "5度ずつ下りる循環。ずっと聴いていられる。",
            listOf("ジャズ・スタンダードの典型的な流れ"),
            listOf("bossa", "lofi", "funk", "citypop"), false,
            "IIIm7 VI7 IIm7 V7",
            "おだやかな昼下がり、のんびり作業したい時に。"
        )
    )

    /** v2 以降で使う全進行（v1 の一覧は絶対に変えず、あとに足すだけ） */
    val allV2: List<Prog> = all + ProgExtra.list

    /** ジャンルとモードに合う進行の候補。なければ条件をゆるめる。ver=1 は昔の一覧だけを見る */
    fun pool(styleId: String, minor: Boolean, waltz: Boolean, ver: Int = 1): List<Prog> {
        val src = if (ver >= 2) allV2 else all
        val base = src.filter { it.waltz == waltz && it.genres.contains(styleId) }
        val exact = base.filter { it.minor == minor }
        if (exact.isNotEmpty()) return exact
        if (base.isNotEmpty()) return base
        return src.filter { it.waltz == waltz }
    }
}
