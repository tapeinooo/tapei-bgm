package app.tapeibgm

/**
 * v6 のジャンル表。Styles.all には足さない（足すと v2 の曲の選び方がずれるため）。
 * 昔からあるジャンルは Styles.all から id で引き、新しいジャンルはここで Style を作る。
 */

/** v6 のジャンル 1 つぶん。fam=音の系統 0=アコースティック・ジャジー 1=エレクトロニック・クリーン 2=ローファイ・ダスティ 3=アンビエント・エアリー */
class G6(
    val id: String,
    val ja: String,
    val style: Style,
    val fam: Int,
    val bpmLo: Int,
    val bpmHi: Int,
    /** ハーフタイム感（テンポの帯は半分の速さで数える） */
    val half: Boolean,
    val swung: Boolean,
    /** ドラムの量の候補 0=なし 1=かるい 2=グルーヴ */
    val drumOpts: IntArray,
    /** 色の候補 0=ドリアン 1=エオリアン 2=リディアン（夢見る） 3=マイナー9th（ソウル） */
    val modes: IntArray,
    val keysP: IntArray,
    val bassP: IntArray,
    val padP: Int,
    /** 質感の層 0=エアな和音の 2 音 1=マレット（ビブラフォン風）の 2 音 */
    val texKind: Int,
    /** コードを刻むか（false は伸ばし中心） */
    val stab: Boolean,
    /** ダスティな版になる確率（ローファイは 1） */
    val dusty: Float,
    val labels: Array<String>
)

object Styles6 {
    private fun mk(
        id: String, ja: String, bpm: IntRange, swing: FR,
        kick: Array<String>, snare: Array<String>, clap: Array<String>, hat: Array<String>, ohat: Array<String>,
        rim: Array<String>, shaker: Array<String>, brush: Array<String>, ghost: Float, clapLevel: Int,
        bass: IntArray, rhythms: Array<String>, keys: IntArray, bassVoice: IntArray, rootless: Float, bright: Float,
        gate: FR, drumGain: Float
    ): Style = Style(
        id = id, ja = ja, uses = "", bpm = bpm, swing = swing, minorChance = 0.7f,
        kick = kick, snare = snare, clap = clap, hat = hat, ohat = ohat, rim = rim, shaker = shaker, brush = brush,
        ghost = ghost, clapLevel = clapLevel, bass = bass,
        comp = intArrayOf(Comp.STAB, Comp.SUSTAIN), rhythms = rhythms, keys = keys,
        pad = intArrayOf(Patch.PAD), arp = intArrayOf(Patch.EP), spark = intArrayOf(Patch.BELL), bassVoice = bassVoice,
        rootless = rootless, tension = 0.7f, padChance = 0.6f, arpChance = 0f, sparkChance = 0f,
        reverbMix = 0.1f..0.3f, room = 0.6f..0.85f, delayMix = 0.1f..0.2f, chorusMix = 0.2f..0.4f,
        lofiCut = 8000f..14000f, crackle = 0f..0f, crushChance = 0f, sidechain = 0f, bright = bright, gate = gate,
        drumGain = drumGain
    )

    private val E = emptyArray<String>()

    val dubtechno: Style = mk(
        "dubtechno", "ダブテクノ", 108..120, 0f..0.05f,
        arrayOf("X...X...X...X..."), E, arrayOf("....o.......o...", "....o.......o..g"),
        arrayOf("..x...x...x...x.", "..x..ox...x..ox."), arrayOf("..o...o...o...o."),
        arrayOf("...o..o.o..o..o.", "..o..o..o..o..o."), arrayOf("o.o.o.o.o.o.o.o.", "..o.o...o.o.o..."), E, 0f, 1,
        intArrayOf(BassK.SUBLONG, BassK.HOUSE), arrayOf("..x......x....x.", "x.....x.....x...", "...x..x......x.."),
        intArrayOf(Patch.SYNKEYS, Patch.EP), intArrayOf(Patch.SUBBASS), 0.2f, 0.95f, 0.15f..0.3f, 0.9f
    )

    val downtempo: Style = mk(
        "downtempo", "ダウンテンポ・トリップホップ", 80..94, 0.08f..0.18f,
        arrayOf("X.......x.X.....", "X.....x...X..x..", "X..x......X....."),
        arrayOf("........X.......", "....X.......X...", "........X..o...o"), arrayOf("........o......."),
        arrayOf("x.x.x.x.x.x.x.x.", "x.xoxoxox.xoxoxo"), arrayOf("..............o."),
        arrayOf("..o.......o....."), arrayOf("o.o.o.o.o.o.o.o."), E, 0.25f, 1,
        intArrayOf(BassK.SUBLONG, BassK.SYNC, BassK.SUSTAIN), arrayOf("x.....x...x.....", "X..x....x..x....", "x.......x.....o."),
        intArrayOf(Patch.EP, Patch.EP, Patch.ORGAN), intArrayOf(Patch.SUBBASS, Patch.SYNBASS), 0.5f, 0.9f, 0.5f..0.9f, 0.9f
    )

    val nujazz: Style = mk(
        "nujazz", "ニュージャズ", 86..104, 0.2f..0.3f,
        arrayOf("X.........x.....", "x.....o...x.....", "X..........x...."),
        arrayOf("......o....o..o.", "........o....o.."), arrayOf("...............o"),
        arrayOf("....x.......x..."), E,
        arrayOf("....o.......o...", "..o.......o....."), E, arrayOf("x.xox.xox.xox.xo", "x.x.xoxox.x.xox."), 0.35f, 1,
        intArrayOf(BassK.WALK, BassK.WALK, BassK.SYNC),
        arrayOf("x..o..x...o..x..", "X.....o..x..o...", "x.o.....x..o.x.."),
        intArrayOf(Patch.EP, Patch.EP), intArrayOf(Patch.SUBBASS), 0.9f, 1.05f, 0.5f..0.85f, 0.75f
    )

    val futuregarage: Style = mk(
        "futuregarage", "フューチャーガラージ", 128..134, 0.26f..0.38f,
        arrayOf("X.........x.....", "X.......x.X.....", "X..x......X....."),
        arrayOf("........X.......", "........X..o...o"), arrayOf("........x......."),
        arrayOf("x.xox.xox.xox.xo", "x.x.x.x.x.x.x.x."), arrayOf("..........x....."),
        arrayOf("..o....o..o....o"), arrayOf("o.o.o.o.o.o.o.o."), E, 0.25f, 1,
        intArrayOf(BassK.GARAGE, BassK.SUBLONG), arrayOf("x..x..x...x..x..", "X.....x..x..x...", "..x..x..x..x..x."),
        intArrayOf(Patch.EP, Patch.SYNKEYS), intArrayOf(Patch.SUBBASS), 0.5f, 1.0f, 0.4f..0.8f, 0.9f
    )

    val chillwave: Style = mk(
        "chillwave", "チルウェイヴ", 84..100, 0f..0.08f,
        arrayOf("X.......X.......", "X.....x.X......."), E, arrayOf("....o.......o...", "....x.......x..."),
        arrayOf("x.x.x.x.x.x.x.x.", "..x...x...x...x."), arrayOf("..............o."),
        arrayOf("..o.......o....."), arrayOf("o.o.o.o.o.o.o.o."), E, 0f, 1,
        intArrayOf(BassK.SUSTAIN, BassK.ROOTFIFTH, BassK.SYNC), arrayOf("X...............", "x.......x.......", "X.....o........."),
        intArrayOf(Patch.EP, Patch.SYNKEYS), intArrayOf(Patch.SUBBASS, Patch.SYNBASS), 0.4f, 1.05f, 0.7f..1.0f, 0.85f
    )

    val balearic: Style = mk(
        "balearic", "バレアリック・チルハウス", 100..112, 0f..0.06f,
        arrayOf("X...X...X...X...", "X.....x.X...X..."),
        E, arrayOf("....x.......x...", "....o.......o..o"),
        arrayOf("..x...x...x...x.", "x.x.x.x.x.x.x.x."), arrayOf("..o...o...o...o."),
        arrayOf("x..x..x...x.x...", "..o...o...o...o."), arrayOf("xoxoxoxoxoxoxoxo", "oxoxoxoxoxoxoxox"), E, 0f, 0,
        intArrayOf(BassK.HOUSE, BassK.ROOTFIFTH, BassK.SYNC), arrayOf("x..x..x...x.x...", "..x...x...x...x.", "X..x.xx...x.x..."),
        intArrayOf(Patch.PLUCK, Patch.EP), intArrayOf(Patch.SUBBASS), 0.5f, 1.0f, 0.5f..0.9f, 0.85f
    )

    val broken: Style = mk(
        "broken", "ブロークンビート", 88..100, 0.16f..0.26f,
        arrayOf("X..x....x..x....", "X....x..x.x....", "X..x..x...x..x.."),
        arrayOf("....X.......X...", "....X..o....X..o"), arrayOf("....o.......o..."),
        arrayOf("x.xox.x.x.xox.x.", "x.x.x.x.x.x.x.xo"), arrayOf("..............o."),
        arrayOf("..o.o.....o...o."), arrayOf("..x...x...x...x.", "o.x.o.x.o.x.o.x."), E, 0.3f, 1,
        intArrayOf(BassK.SYNC, BassK.ROOTFIFTH), arrayOf("X..o..x...x..o..", "x.....x..o.x....", "X.....o.x..o..x."),
        intArrayOf(Patch.EP, Patch.EP, Patch.ORGAN), intArrayOf(Patch.SUBBASS, Patch.SYNBASS), 0.7f, 1.0f, 0.4f..0.8f, 0.85f
    )

    fun byId(id: String): Style {
        for (s in Styles.all) if (s.id == id) return s
        return when (id) {
            "dubtechno" -> dubtechno
            "downtempo" -> downtempo
            "nujazz" -> nujazz
            "futuregarage" -> futuregarage
            "chillwave" -> chillwave
            "balearic" -> balearic
            else -> broken
        }
    }
}

object Genres6 {
    private fun s(id: String): Style = Styles6.byId(id)

    /** 並べる順は変えない（お気に入りの mask がこの番号の bit 集合なので、足すだけ） */
    val all: List<G6> = listOf(
        G6(
            "lofi", "ローファイ・ヒップホップ", s("lofi"), 2, 68, 80, false, true,
            intArrayOf(2, 1), intArrayOf(1, 3, 0), intArrayOf(Patch.EP, Patch.EP, Patch.PLUCK), intArrayOf(Patch.SUBBASS),
            Patch.PAD, 0, true, 1f,
            arrayOf("ゆるいローファイ", "雨の窓辺のローファイ", "夜ふかしのローファイ", "古いレコードのローファイ")
        ),
        G6(
            "neosoul", "ネオソウル", s("neosoul"), 0, 68, 84, false, true,
            intArrayOf(2, 1), intArrayOf(3, 0, 1), intArrayOf(Patch.EP), intArrayOf(Patch.SUBBASS, Patch.SYNBASS),
            Patch.PAD, 1, true, 0f,
            arrayOf("夜のネオソウル", "ゆれるネオソウル", "琥珀色のネオソウル", "ラウンジのネオソウル")
        ),
        G6(
            "citypop", "シティポップ", s("citypop"), 1, 94, 108, false, false,
            intArrayOf(2), intArrayOf(2, 3, 0), intArrayOf(Patch.EP, Patch.EP, Patch.PLUCK), intArrayOf(Patch.SYNBASS, Patch.SUBBASS),
            Patch.PAD, 0, true, 0f,
            arrayOf("夜のシティポップ", "ネオンのシティポップ", "湾岸ドライブのシティポップ", "雨上がりのシティポップ")
        ),
        G6(
            "house", "ディープハウス", s("house"), 1, 112, 120, false, false,
            intArrayOf(2), intArrayOf(0, 1), intArrayOf(Patch.EP, Patch.SYNKEYS, Patch.ORGAN), intArrayOf(Patch.SUBBASS, Patch.SYNBASS),
            Patch.PAD, 0, true, 0f,
            arrayOf("深いディープハウス", "夜明け前のハウス", "地下フロアのハウス", "しっとりハウス")
        ),
        G6(
            "dubtechno", "ダブテクノ", s("dubtechno"), 1, 108, 120, false, false,
            intArrayOf(1, 2), intArrayOf(1, 0), intArrayOf(Patch.SYNKEYS, Patch.EP), intArrayOf(Patch.SUBBASS),
            Patch.PAD, 0, true, 0f,
            arrayOf("深いダブテクノ", "霧のダブテクノ", "反響するダブテクノ", "冷たい倉庫のダブテクノ")
        ),
        G6(
            "downtempo", "ダウンテンポ・トリップホップ", s("downtempo"), 1, 80, 94, false, true,
            intArrayOf(2, 1), intArrayOf(1, 0, 3), intArrayOf(Patch.EP, Patch.EP, Patch.ORGAN), intArrayOf(Patch.SUBBASS, Patch.SYNBASS),
            Patch.PAD, 0, true, 0.3f,
            arrayOf("曇り空のダウンテンポ", "雨の路地のトリップホップ", "ほの暗いダウンテンポ", "地下鉄のトリップホップ")
        ),
        G6(
            "nujazz", "ニュージャズ", s("nujazz"), 0, 86, 104, false, true,
            intArrayOf(1), intArrayOf(0, 3, 1), intArrayOf(Patch.EP), intArrayOf(Patch.SUBBASS),
            Patch.PAD, 1, true, 0.25f,
            arrayOf("深夜のニュージャズ", "ブラシのニュージャズ", "バーのニュージャズ", "しなやかなニュージャズ")
        ),
        G6(
            "bossa", "ボサノバ", s("bossa"), 0, 88, 102, false, false,
            intArrayOf(1), intArrayOf(1, 2, 0), intArrayOf(Patch.PLUCK, Patch.PLUCK, Patch.EP), intArrayOf(Patch.SUBBASS),
            Patch.PAD, 1, true, 0f,
            arrayOf("夜のボサノバ", "月明かりのボサノバ", "港町のボサノバ", "しずかなボサノバ")
        ),
        G6(
            "futuregarage", "フューチャーガラージ", s("futuregarage"), 1, 128, 134, true, true,
            intArrayOf(2), intArrayOf(1, 3), intArrayOf(Patch.EP, Patch.SYNKEYS), intArrayOf(Patch.SUBBASS),
            Patch.PAD, 0, true, 0f,
            arrayOf("霧のフューチャーガラージ", "夜明けのフューチャーガラージ", "はねる夜のガラージ", "うす青いガラージ")
        ),
        G6(
            "chillwave", "チルウェイヴ", s("chillwave"), 3, 84, 100, false, false,
            intArrayOf(1, 0), intArrayOf(2, 3), intArrayOf(Patch.EP, Patch.SYNKEYS), intArrayOf(Patch.SUBBASS, Patch.SYNBASS),
            Patch.PAD, 0, false, 0f,
            arrayOf("夢見るチルウェイヴ", "かすむ夏のチルウェイヴ", "ひろがるチルウェイヴ", "遠い記憶のチルウェイヴ")
        ),
        G6(
            "ambient", "アンビエント", s("ambient"), 3, 56, 68, false, false,
            intArrayOf(0), intArrayOf(2, 1, 3), intArrayOf(Patch.EP, Patch.PAD), intArrayOf(Patch.SUBBASS),
            Patch.PAD, 0, false, 0f,
            arrayOf("ゆっくり漂うアンビエント", "星空のアンビエント", "夜の海のアンビエント", "静かな霧のアンビエント")
        ),
        G6(
            "balearic", "バレアリック・チルハウス", s("balearic"), 1, 100, 112, false, false,
            intArrayOf(2, 1), intArrayOf(2, 0), intArrayOf(Patch.PLUCK, Patch.EP), intArrayOf(Patch.SUBBASS),
            Patch.PAD, 0, true, 0f,
            arrayOf("夕暮れのバレアリック", "海辺のチルハウス", "夜風のバレアリック", "ゆるやかなチルハウス")
        ),
        G6(
            "broken", "ブロークンビート", s("broken"), 1, 88, 100, false, true,
            intArrayOf(2, 1), intArrayOf(3, 0, 1), intArrayOf(Patch.EP, Patch.EP, Patch.ORGAN), intArrayOf(Patch.SUBBASS, Patch.SYNBASS),
            Patch.PAD, 1, true, 0f,
            arrayOf("やわらかいブロークンビート", "夜のブロークンビート", "ゆがむブロークンビート", "路地裏のブロークンビート")
        )
    )

    fun indexOf(id: String): Int {
        for (i in all.indices) if (all[i].id == id) return i
        return -1
    }

    fun has(id: String): Boolean = indexOf(id) >= 0

    /** 設定で ON のジャンル id から bit 集合を作る。ひとつも使えるものがなければ全部 */
    fun maskOf(enabled: Set<String>): Long {
        var m = 0L
        for (i in all.indices) if (enabled.contains(all[i].id)) m = m or (1L shl i)
        if (m == 0L) m = allMask()
        return m
    }

    fun allMask(): Long = (1L shl all.size) - 1L

    /** mask で許されているジャンルの番号（ひとつもなければ全部） */
    fun allowed(mask: Long): List<Int> {
        val out = ArrayList<Int>()
        for (i in all.indices) if (((mask shr i) and 1L) != 0L) out.add(i)
        if (out.isEmpty()) for (i in all.indices) out.add(i)
        return out
    }
}
