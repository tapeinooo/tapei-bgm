package app.tapeibgm

import app.tapeibgm.Theory.ResolvedProg
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.random.Random

/**
 * v7：シンプルなループが、層の出し入れで変わり続ける。
 * ループ（2・4・8 小節の進行）＝鍵盤 1 つ・コンピングのリズム・ベース・ドラムのグルーヴ。8 小節のかたまりごとに層（キー・ドラム・ベース・パッド）を足し引きして、
 * ジャンルの個性は「ドラム・鍵盤の音・ノリ」で出す。効果は最小限（短いルーム・小さなリバーブ）。ローファイの質感（ローパス・ワウ・クラックル）はローファイだけ。
 * v1〜v6 の作り方には手をつけず、この新しい経路だけで鳴らす。
 */
object E7 {
    const val K = 1 // キー（鍵盤）
    const val D = 2 // ドラム全部
    const val B = 4 // ベース
    const val T = 8 // パッド（背景）
    const val L = 16 // かるいパーカッション（ハット・シェイカー・リムだけ）
    const val S = 32 // やわらかいキックだけ
    const val F = -1 // テンプレート用：「全部」
}

/** ループとループのあいだのつなぎ */
object Tr7 {
    const val DROP = 0
    const val DRUMS = 1
    const val KEYS = 2
    const val CUT = 3
    const val BLEND = 4
    const val ECHO = 5
    val JA = arrayOf("1 小節のドロップ", "ドラムだけでつなぐ", "キーだけで終える", "そのまま切り替え", "ビートをそろえて重ねる", "短いエコーで終える")
}

/** v7 のジャンル 1 つぶん（ドラム・鍵盤・ノリで個性を出す） */
class G7(
    val id: String, val ja: String, val styleId: String,
    val bpmLo: Int, val bpmHi: Int, val swingLo: Float, val swingHi: Float,
    /** タイミングのゆれ（ミリ秒）と、スネア・鍵盤のもたり（ミリ秒） */
    val hum: Float, val lay: Float,
    /** コンピングの型 0=ゆったり 1=ストレート 2=ハウスのスタブ 3=ボサノバ */
    val feel: Int,
    val keys: IntArray, val bass: IntArray, val progs: Array<String>,
    val kick: Array<String>, val snare: Array<String>, val hat: Array<String>,
    val ohat: Array<String>, val perc: Array<String>, val snareK: Int, val percK: Int,
    val bassPats: Array<String>, val lockBass: Boolean, val bassGate: Float,
    /** 鍵盤の音の長さ（次の音までの何割か）と、ギターのストラム（ミリ秒） */
    val gate: Float, val strum: Float,
    val lofi: Boolean, val noBassP: Float,
    val room: Float, val rev: Float, val duck: Float,
    val thick: Float, val rootless: Float, val padP: Float,
    /** 曲の強さ（0=おだやか 1=にぎやか）。セットの波に合わせて選ぶ */
    val en: Float
)

object Genres7 {
    private val E = ""

    /** 並べる順は変えない（お気に入りの mask がこの番号の bit 集合なので、足すだけ） */
    val all: List<G7> = listOf(
        G7(
            id = "lofi", ja = "ローファイ", styleId = "lofi",
            bpmLo = 68, bpmHi = 82, swingLo = 0.18f, swingHi = 0.28f, hum = 14f, lay = 16f, feel = 0,
            keys = intArrayOf(Patch.FELT, Patch.RHODES, Patch.MUTED), bass = intArrayOf(Patch.ROUNDBASS, Patch.SOFTSUB),
            progs = arrayOf("iv3", "jt2u", "iiv", "m_i_iv", "m_6", "m_dor", "turn", "m_and"),
            kick = arrayOf("X......x..x.....", "X..x....x.x.....", "X.......x..x...."),
            snare = arrayOf("....X.......X..."),
            hat = arrayOf("x.xoxoxox.xoxoxo", "x.x.x.x.x.x.x.x.", "xoxoxoxoxoxoxoxo"),
            ohat = arrayOf(E, "..............o."), perc = arrayOf(E), snareK = Dr.SNARE, percK = Dr.SHAKER,
            bassPats = arrayOf("R......r..R.....", "R.....r.R.......", "R..r....R..r...."),
            lockBass = true, bassGate = 0.9f, gate = 0.95f, strum = 0f, lofi = true, noBassP = 0.3f,
            room = 0.1f, rev = 0.14f, duck = 0f, thick = 0.5f, rootless = 0.4f, padP = 0f, en = 0.2f
        ),
        G7(
            id = "neosoul", ja = "ネオソウル", styleId = "neosoul",
            bpmLo = 72, bpmHi = 90, swingLo = 0.10f, swingHi = 0.20f, hum = 14f, lay = 18f, feel = 0,
            keys = intArrayOf(Patch.RHODES, Patch.RHODES, Patch.WURLI), bass = intArrayOf(Patch.ROUNDBASS, Patch.FINGERBASS),
            progs = arrayOf("ns1", "ns2", "iiv2", "m_dor", "m_i_iv", "parm", "m_iiv", "cp1"),
            kick = arrayOf("X.....x..x......", "X......x..x.x...", "X..x....x.x....."),
            snare = arrayOf("....X..o....X...", "....X.......X..o", "....X.......X..."),
            hat = arrayOf("x.x.x.x.x.x.x.x.", "xoxoxoxoxoxoxoxo"),
            ohat = arrayOf(E, "......o.......o."), perc = arrayOf("..o...o...o...o.", E), snareK = Dr.SNARE, percK = Dr.RIM,
            bassPats = arrayOf("R.....r..R..r...", "R.....F..R......", "R..r..r.R.....F."),
            lockBass = true, bassGate = 0.95f, gate = 1.0f, strum = 0f, lofi = false, noBassP = 0f,
            room = 0.15f, rev = 0.15f, duck = 0f, thick = 0.9f, rootless = 0.5f, padP = 0.2f, en = 0.4f
        ),
        G7(
            id = "jazzhop", ja = "ジャズホップ", styleId = "nujazz",
            bpmLo = 76, bpmHi = 92, swingLo = 0.28f, swingHi = 0.34f, hum = 12f, lay = 8f, feel = 0,
            keys = intArrayOf(Patch.FELT, Patch.RHODES, Patch.FELT), bass = intArrayOf(Patch.ROUNDBASS),
            progs = arrayOf("iiv", "jt2u", "m_iiv", "bos2", "turn", "m_circ", "iv3", "long2"),
            kick = arrayOf("X.......x.......", "X.....o...x.....", "X.........x...o."),
            snare = arrayOf("....o.......o...", "....o..o....o..."),
            hat = arrayOf("..x...x...x...x.", "x.x.x.x.x.x.x.x."),
            ohat = arrayOf(E), perc = arrayOf("x...x...x...x...", "x.x.x.x.x.x.x.x."), snareK = Dr.RIM, percK = Dr.BRUSH,
            bassPats = arrayOf("R...r...R...a...", "R..r....R..r...a", "R...F...R...a..."),
            lockBass = false, bassGate = 0.95f, gate = 0.95f, strum = 0f, lofi = false, noBassP = 0.1f,
            room = 0.12f, rev = 0.12f, duck = 0f, thick = 0.8f, rootless = 0.6f, padP = 0f, en = 0.35f
        ),
        G7(
            id = "citypop", ja = "シティポップ（夜）", styleId = "citypop",
            bpmLo = 98, bpmHi = 114, swingLo = 0f, swingHi = 0.04f, hum = 4f, lay = 0f, feel = 1,
            keys = intArrayOf(Patch.WURLI, Patch.RHODES, Patch.WURLI), bass = intArrayOf(Patch.FINGERBASS),
            progs = arrayOf("marusa", "cp1", "cp2", "iv3", "jt2u", "long1", "m_circ", "parm"),
            kick = arrayOf("X.....x.X.....x.", "X...X...X...X...", "X..x..x.X.x....."),
            snare = arrayOf("....X.......X..."),
            hat = arrayOf("x.x.x.x.x.x.x.x.", "xoxoxoxoxoxoxoxo"),
            ohat = arrayOf("......o.......o."), perc = arrayOf(E), snareK = Dr.SNARE, percK = Dr.SHAKER,
            bassPats = arrayOf("R..R..O.R..R..O.", "R.R...O.R.R...O.", "R...O.R.R...O.a."),
            lockBass = false, bassGate = 0.8f, gate = 0.75f, strum = 0f, lofi = false, noBassP = 0f,
            room = 0.15f, rev = 0.15f, duck = 0f, thick = 0.6f, rootless = 0.3f, padP = 0.25f, en = 0.65f
        ),
        G7(
            id = "deephouse", ja = "ディープハウス", styleId = "house",
            bpmLo = 118, bpmHi = 124, swingLo = 0.06f, swingHi = 0.12f, hum = 3f, lay = 0f, feel = 2,
            keys = intArrayOf(Patch.DRAWORGAN, Patch.RHODES, Patch.WURLI), bass = intArrayOf(Patch.SOFTSUB, Patch.ROUNDBASS),
            progs = arrayOf("m_vamp4", "m_i_iv", "m_dor", "m_ivii", "m_dor4", "m_6vii", "ns2"),
            kick = arrayOf("X...X...X...X..."),
            snare = arrayOf("....x.......x..."),
            hat = arrayOf("xoxoxoxoxoxoxoxo", "o.o.o.o.o.o.o.o."),
            ohat = arrayOf("..o...o...o...o."), perc = arrayOf("o.o.o.o.o.o.o.o.", E), snareK = Dr.CLAP, percK = Dr.SHAKER,
            bassPats = arrayOf("..R...R...R...R.", "..R..r..R..R..r.", "..R...r...R..R.."),
            lockBass = false, bassGate = 0.6f, gate = 0.55f, strum = 0f, lofi = false, noBassP = 0f,
            room = 0.1f, rev = 0.08f, duck = 0.22f, thick = 0.6f, rootless = 0.3f, padP = 0.3f, en = 0.85f
        ),
        G7(
            id = "bossa", ja = "ボサノバ", styleId = "bossa",
            bpmLo = 112, bpmHi = 128, swingLo = 0f, swingHi = 0.05f, hum = 6f, lay = 4f, feel = 3,
            keys = intArrayOf(Patch.NYLON, Patch.NYLON, Patch.FELT), bass = intArrayOf(Patch.ROUNDBASS),
            progs = arrayOf("bos1", "bos2", "iiv2", "iiv", "m_iiv", "iv3"),
            kick = arrayOf("X..x....X..x...."),
            snare = arrayOf("x..x..x...x..x.."),
            hat = arrayOf(E), ohat = arrayOf(E), perc = arrayOf("x.x.x.x.x.x.x.x.", "xoxoxoxoxoxoxoxo"),
            snareK = Dr.RIM, percK = Dr.SHAKER,
            bassPats = arrayOf("R.....F.R.....F.", "R..r..F.R..r..F."),
            lockBass = false, bassGate = 0.85f, gate = 0.8f, strum = 11f, lofi = false, noBassP = 0f,
            room = 0.12f, rev = 0.12f, duck = 0f, thick = 0.4f, rootless = 0f, padP = 0f, en = 0.5f
        ),
        G7(
            id = "downtempo", ja = "ダウンテンポ", styleId = "downtempo",
            bpmLo = 76, bpmHi = 92, swingLo = 0.08f, swingHi = 0.16f, hum = 8f, lay = 8f, feel = 0,
            keys = intArrayOf(Patch.RHODES, Patch.FELT, Patch.FELT), bass = intArrayOf(Patch.SOFTSUB, Patch.ROUNDBASS),
            progs = arrayOf("m_i_iv", "m_ivii", "m_6", "m_and", "m_dor4", "m_6vii", "ns1"),
            kick = arrayOf("X.......x.X.....", "X.....x...X..x..", "X.........X....."),
            snare = arrayOf("........X......."),
            hat = arrayOf("x.x.x.x.x.x.x.x.", "..x...x...x...x."),
            ohat = arrayOf("..............o."), perc = arrayOf("..o.......o.....", E), snareK = Dr.SNARE, percK = Dr.SHAKER,
            bassPats = arrayOf("R.......r.R.....", "R.....r...R.....", "R..........R...."),
            lockBass = true, bassGate = 1.0f, gate = 1.0f, strum = 0f, lofi = false, noBassP = 0f,
            room = 0.18f, rev = 0.17f, duck = 0f, thick = 0.6f, rootless = 0.3f, padP = 0.25f, en = 0.25f
        ),
        G7(
            id = "broken", ja = "ブロークンビート", styleId = "broken",
            bpmLo = 86, bpmHi = 100, swingLo = 0.14f, swingHi = 0.22f, hum = 8f, lay = 8f, feel = 1,
            keys = intArrayOf(Patch.RHODES, Patch.WURLI, Patch.FELT), bass = intArrayOf(Patch.ROUNDBASS, Patch.FINGERBASS),
            progs = arrayOf("m_dor", "m_iiv", "iiv", "m_circ", "ns1", "turn", "m_and", "cp1"),
            kick = arrayOf("X..x....x..x....", "X....x..x.x.....", "X..x..x...x..x.."),
            snare = arrayOf("....X.......X...", "....X.......X..o"),
            hat = arrayOf("x.xox.x.x.xox.x.", "x.x.x.x.x.x.x.xo"),
            ohat = arrayOf(E), perc = arrayOf("..o.o.....o...o."), snareK = Dr.SNARE, percK = Dr.RIM,
            bassPats = arrayOf("R..r....r..R....", "R.....r..R..r...", "R..r..R...r..R.."),
            lockBass = true, bassGate = 0.9f, gate = 0.85f, strum = 0f, lofi = false, noBassP = 0f,
            room = 0.12f, rev = 0.13f, duck = 0f, thick = 0.6f, rootless = 0.3f, padP = 0.1f, en = 0.55f
        )
    )

    fun indexOf(id: String): Int {
        for (i in all.indices) if (all[i].id == id) return i
        return -1
    }

    fun has(id: String): Boolean = indexOf(id) >= 0

    fun allMask(): Long = (1L shl all.size) - 1L

    /** 設定で ON のジャンル id から bit 集合を作る。ひとつも使えるものがなければ全部 */
    fun maskOf(enabled: Set<String>): Long {
        var m = 0L
        for (i in all.indices) if (enabled.contains(all[i].id)) m = m or (1L shl i)
        if (m == 0L) m = allMask()
        return m
    }
}

/** v7 の進行表（暗め・都会的なものだけ。2・4・8 小節） */
object Progs7 {
    private val defs: Array<Array<String>> = arrayOf(
        arrayOf("marusa", "丸サ進行", "M", "IVM7 V7 IIIm7 VIm7"),
        arrayOf("jt2u", "Just the Two of Us 風", "M", "IVM7 III7 VIm7 Vm7,I7"),
        arrayOf("iv3", "IVM7 → IIIm7 → VIm7", "M", "IVM7 IIIm7 VIm7 IIm7"),
        arrayOf("iiv", "ii – V – I – vi", "M", "IIm7 V7 IM7 VIm7"),
        arrayOf("iiv2", "ii – V → I（2 小節）", "M", "IIm7,V7 IM9"),
        arrayOf("turn", "iii – vi – ii – V", "M", "IIIm7 VIm7 IIm7 V7"),
        arrayOf("ns1", "ii9 – V9 – I9 – vi9", "M", "IIm9 V9 IM9 VIm9"),
        arrayOf("ns2", "I9 – vi9 – ii9 – V9", "M", "IM9 VIm9 IIm9 V9"),
        arrayOf("cp1", "IVM9 → iii → vi → ii-V", "M", "IVM9 IIIm7 VIm7 IIm7,V7"),
        arrayOf("cp2", "IVM7 → V6 → iii → vi9", "M", "IVM7 V6 IIIm7 VIm9"),
        arrayOf("parm", "IVM7 – iv – I（借用）", "M", "IVM7 IVm7 IM7 IM7"),
        arrayOf("bos1", "ボサの ii – V – I", "M", "IIm7 V7b9 IM9 IM9"),
        arrayOf("bos2", "マイナー ii – V（ボサ）", "m", "Im9 IVm7 IIm7b5 V7b9"),
        arrayOf("long1", "丸サ → ii – V（8 小節）", "M", "IVM7 V7 IIIm7 VIm7 IIm7 V7 IM7 IM7"),
        arrayOf("long2", "マイナー i – iv – VI（8 小節）", "m", "Im7 Im7 IVm7 IVm7 bVIM7 bVII7 Im7 V7b9"),
        arrayOf("m_iiv", "ii – V – i（マイナー）", "m", "IIm7b5 V7b9 Im9 IVm7"),
        arrayOf("m_i_iv", "i – iv（2 小節）", "m", "Im9 IVm9"),
        arrayOf("m_dor", "ドリアン i – IV（2 小節）", "m", "Im9 IV9"),
        arrayOf("m_ivii", "i – ♭VII（2 小節）", "m", "Im9 bVIIM7"),
        arrayOf("m_6", "i – ♭VI – ♭VII – i", "m", "Im7 bVIM7 bVII7 Im7"),
        arrayOf("m_and", "i – ♭VII – ♭VI – V", "m", "Im7 bVII7 bVIM7 V7"),
        arrayOf("m_circ", "iv – ♭VII – ♭III – ♭VI", "m", "IVm7 bVII7 bIIIM7 bVIM7"),
        arrayOf("m_vamp4", "i9 / iv9 のヴァンプ", "m", "Im9 Im9 IVm9 IVm9"),
        arrayOf("m_6vii", "♭VI – ♭VII – i", "m", "bVIM7 bVII7 Im7 Im7"),
        arrayOf("m_dor4", "ドリアン i – IV – i – ♭VII", "m", "Im9 IV9 Im9 bVIIM7")
    )

    private val map: HashMap<String, Prog> = HashMap()

    init {
        for (d in defs) {
            map[d[0]] = Prog(d[0], d[1], "", "", emptyList(), emptyList(), d[2] == "m", d[3], "")
        }
    }

    fun get(id: String): Prog = map[id] ?: map["marusa"]!!
}

/** 1 ループぶんの決めごと（seed とループ番号だけで決まる） */
class Loop7(
    val idx: Int, val g: G7, val seedL: Long,
    val tonic: Int, val prog: Prog, val tonicB: Int, val progB: Prog?,
    val bpm: Int, val swing: Float,
    val keyP: Int, val bassP: Int, val padOn: Boolean, val noBass: Boolean,
    val compA: String, val compB: String, val compS: String, val bassPat: String,
    val kick: String, val snare: String, val hat: String, val hatAlt: String, val ohat: String, val perc: String,
    val tpl: Int, val nBlocks: Int, val thick: Boolean, val open: Boolean, val rootless: Boolean,
    val topLo: Int, val topHi: Int,
    val cut: Float, val crk: Float, val wow: Float, val sat: Float,
    val rev: Float, val room: Float, val dmp: Float, val dly: Float, val dlyBeats: Float, val cho: Float, val sc: Float
) {
    val label: String get() = g.ja
}

object Lib7 {
    /** コンピングの型（16 ステップ。X=強 x=ふつう o=弱 A=次のコードを先取り） */
    val COMP: Array<Array<String>> = arrayOf(
        arrayOf(
            "X.....x.........", "X.....x...x.....", "X..x..x.........", "X.......x...A...", "X.....x.....A...",
            "x...o...x...o...", "..x...x...x...x.", "X..x......x.x...", "X.....x..o..A...", "X..o..x..o..x...",
            "x..x..x...x..x..", "X.x.....x.x....."
        ),
        arrayOf(
            "X..x..x.X..x..x.", "X.....x.X.....x.", "X..x..X...x..x..", "X.x...x.x...x.A.", "x...x...x...x...",
            "..x...x...x...x.", "X.x.x...X.x.x...", "X.....xx....x..A", "X..x.....x..x..A", "X.x.....x.x...A.",
            "X.......X.....A.", "X.x.x.x.X.x.x.x."
        ),
        arrayOf(
            "..x...x...x...x.", "..x...x...x..x..", "x..x..x...x..x..", "..X...x...X..x..", "X..x..x...x.x...",
            "..x..x..x..x..x.", "x.x...x...x.x...", "....x.......x...", "..x.......x.....", "X.....x.....x...",
            "..x...x.....x.x.", "x.....x.x.....x."
        ),
        arrayOf(
            "X..x..x...x..x..", "x..x..x...x..x.A", "X..x..x.X..x..x.", "X..x..x...x.....", "x..x..x.....x...",
            "X..x.....x..x...", "x.x...x.x...x...", "X..x..X...x..x..", "x..x..x..x..x...", "X..x..x..x.x....",
            "x..x......x..x..", "X.....x...x..x.A"
        )
    )

    /** まばらな型（導入・ブレイクダウン用） */
    val SPARSE: Array<Array<String>> = arrayOf(
        arrayOf("X...............", "X..............A", "X.......x.......", "X.....x........."),
        arrayOf("X.......X.......", "X.............A.", "X..x............", "X..............A"),
        arrayOf("X...............", "..x...........x.", "X.......x.......", "....x..........."),
        arrayOf("X.....x.........", "X..x............", "X...............", "X.....x.......A.")
    )

    fun keyJa(p: Int): String = when (p) {
        Patch.RHODES -> "ローズ風エレピ"
        Patch.WURLI -> "ウーリッツァー風"
        Patch.FELT -> "フェルトピアノ"
        Patch.NYLON -> "ナイロンギター"
        Patch.MUTED -> "ミュートギター"
        else -> "ソフトオルガン"
    }

    /** 8 小節ごとのかたまりのテンプレート：導入／くり返し／（終わりは別に決める） */
    val INTRO: Array<IntArray> = arrayOf(
        intArrayOf(E7.K, E7.K or E7.D, E7.K or E7.D or E7.B),
        intArrayOf(E7.D or E7.B, E7.D or E7.B or E7.K),
        intArrayOf(E7.K or E7.T, E7.K or E7.T or E7.S, E7.F),
        intArrayOf(E7.K, E7.K or E7.B, E7.K or E7.B or E7.D)
    )
    val CYCLE: Array<IntArray> = arrayOf(
        intArrayOf(E7.F, E7.F, E7.K or E7.L, E7.F),
        intArrayOf(E7.F, E7.F, E7.K or E7.S, E7.F),
        intArrayOf(E7.F, E7.K or E7.L, E7.F, E7.F),
        intArrayOf(E7.F, E7.K or E7.B, E7.F, E7.F)
    )
}

/** カメロット・ホイール（ハーモニック・ミキシング用）。数字 1〜12 と A（短調）／B（長調） */
object Camelot {
    fun num(tonic: Int, minor: Boolean): Int {
        val t = ((tonic % 12) + 12) % 12
        val k = if (minor) (t - 9) * 7 else t * 7
        return (((7 + k) % 12) + 12) % 12 + 1
    }

    fun code(tonic: Int, minor: Boolean): String = num(tonic, minor).toString() + (if (minor) "A" else "B")

    fun tonicOf(n: Int, minor: Boolean): Int {
        val k = n - 8
        val x = (if (minor) 9 else 0) + 7 * k
        return ((x % 12) + 12) % 12
    }
}

private class Pb(val bpm: Int, val pen: Float)

/** ループの列＝DJ のセット（seed と使うジャンルの mask だけで決まる。軽いので 0 から順に作る） */
class Seq7(private val seed: Long, mask: Long) {
    private val idxs: IntArray
    private val loops = ArrayList<Loop7>()
    private val trs = ArrayList<Int>()
    private val bbs = ArrayList<Int>()
    private val per = 8 + ((seed ushr 5) % 5L).toInt()

    init {
        val l = ArrayList<Int>()
        for (i in Genres7.all.indices) if ((mask and (1L shl i)) != 0L) l.add(i)
        if (l.isEmpty()) for (i in Genres7.all.indices) l.add(i)
        idxs = l.toIntArray()
    }

    /** セットの波（約 20〜40 分で おだやか → にぎやか → おだやか） */
    private fun energy(j: Int): Float = (0.5 - 0.5 * cos(2.0 * PI * (j % per).toDouble() / per.toDouble())).toFloat()

    fun loop(i: Int): Loop7 {
        while (loops.size <= i) loops.add(make(loops.size))
        return loops[i]
    }

    /** ループ i から i+1 へのつなぎの種類（直前と同じ種類は続けない。ペアのテンポ・倍速関係で選ぶ） */
    fun trans(i: Int): Int {
        while (trs.size <= i) {
            val j = trs.size
            val rng = Random(StreamGen.mix(seed xor 0x7A7L, j))
            val a = loop(j)
            val b = loop(j + 1)
            val prev = if (j > 0) trs[j - 1] else -1
            val d = abs(a.bpm - b.bpm)
            val ra = b.bpm.toDouble() / a.bpm.toDouble()
            val half = abs(ra - 2.0) < 0.2 || abs(ra - 0.5) < 0.1
            val w = FloatArray(6)
            w[Tr7.DROP] = 1.5f
            w[Tr7.DRUMS] = 1.5f
            w[Tr7.KEYS] = 1.5f
            w[Tr7.CUT] = if (!half && d <= 12) 1f else 0f
            w[Tr7.BLEND] = if (!half && d <= 8) 3.5f else 0f
            w[Tr7.ECHO] = 0.25f
            if (prev >= 0) w[prev] = 0f
            var sum = 0f
            for (x in w) sum += x
            var pick = rng.nextFloat() * sum
            var t = Tr7.DROP
            for (k in 0 until 6) {
                if (w[k] <= 0f) continue
                t = k
                if (pick < w[k]) break
                pick -= w[k]
            }
            trs.add(t)
            bbs.add(if (rng.nextFloat() < 0.55f) 16 else 8)
        }
        return trs[i]
    }

    /** ブレンドの長さ（8 か 16 小節）。ブレンドでないときは 0 */
    fun blendBars(i: Int): Int = if (trans(i) == Tr7.BLEND) bbs[i] else 0

    /** ループ i を鳴らす用意（前のつなぎがブレンドなら頭の層が変わる） */
    fun run(i: Int): LoopRun7 {
        val inO = if (i > 0) blendBars(i - 1) else 0
        return LoopRun7(loop(i), trans(i), inO, blendBars(i))
    }

    private fun pickBpm(g: G7, prev: Int, rb: Float, e: Float): Pb {
        val f = 0.5f * rb + 0.5f * e
        if (prev <= 0) return Pb(g.bpmLo + Math.round(f * (g.bpmHi - g.bpmLo).toFloat()), 0f)
        var best: Pb? = null
        val tg = doubleArrayOf(prev.toDouble(), prev * 2.0, prev / 2.0)
        for (ti in 0 until 3) {
            val t = tg[ti]
            val lo = maxOf(g.bpmLo, Math.round(t - 6.0).toInt())
            val hi = minOf(g.bpmHi, Math.round(t + 6.0).toInt())
            val p: Pb = if (lo <= hi) {
                Pb(lo + Math.round(f * (hi - lo).toFloat()), if (ti == 0) 0f else 0.5f)
            } else {
                val nb = Math.round(t).toInt().coerceIn(g.bpmLo, g.bpmHi)
                Pb(nb, 3f + 0.7f * (abs(nb - t).toFloat() - 6f))
            }
            val b = best
            if (b == null || p.pen < b.pen) best = p
        }
        return best!!
    }

    private fun hasMode(g: G7, minor: Boolean): Boolean {
        for (id in g.progs) if (Progs7.get(id).minor == minor) return true
        return false
    }

    private fun make(j: Int): Loop7 {
        val rng = Random(StreamGen.mix(seed xor 0x70C0L, j))
        val n = idxs.size
        val e = energy(j)
        val prevL = if (j > 0) loops[j - 1] else null
        // ジャンル・鍵盤・テンポを 8 つ候補に挙げ、セットの波・テンポの近さ・直前との ちがいで点をつける
        var bestG = idxs[0]
        var bestKey = 0
        var bestBpm = 80
        var bestScore = -1000f
        for (c in 0 until 8) {
            val gi = idxs[rng.nextInt(n)]
            val g = Genres7.all[gi]
            val key = g.keys[rng.nextInt(g.keys.size)]
            val rb = rng.nextFloat()
            var score = rng.nextFloat() * 0.5f
            val pb = pickBpm(g, prevL?.bpm ?: 0, rb, e)
            score -= pb.pen
            score -= abs(g.en - e) * 3f
            if (prevL != null && n > 1) {
                if (prevL.g === g) score -= 6f
                else {
                    var recent = false
                    for (k in maxOf(0, j - 3) until j) if (loops[k].g === g) recent = true
                    score += if (recent) -2.5f else 2f
                }
                if (key != prevL.keyP) score += 1f
            }
            if (score > bestScore) {
                bestScore = score
                bestG = gi
                bestKey = key
                bestBpm = pb.bpm
            }
        }
        val g = Genres7.all[bestG]
        val r = Random(StreamGen.mix(seed xor 0x70C1L, j))

        // キー：直前とカメロットで相性のよいもの（同じ・±1・平行調、ときどき +2 半音のブースト）
        var tonic: Int
        var minor: Boolean
        if (prevL == null) {
            tonic = r.nextInt(12)
            minor = Progs7.get(g.progs[r.nextInt(g.progs.size)]).minor
        } else {
            val pm = prevL.prog.minor
            val pn = Camelot.num(prevL.tonic, pm)
            val opts = ArrayList<Int>()
            fun addO(nn: Int, mn: Boolean) {
                val x = ((nn - 1 + 12) % 12) + 1
                opts.add(Camelot.tonicOf(x, mn) * 2 + (if (mn) 1 else 0))
            }
            addO(pn, pm)
            addO(pn + 1, pm)
            addO(pn - 1, pm)
            addO(pn, !pm)
            if (e > energy(j - 1) && r.nextFloat() < 0.25f) opts.add(((prevL.tonic + 2) % 12) * 2 + (if (pm) 1 else 0))
            val dropSame = r.nextFloat() < 0.7f
            val ok = ArrayList<Int>()
            for (k in opts.indices) {
                if (k == 0 && dropSame) continue
                if (hasMode(g, (opts[k] and 1) == 1)) ok.add(opts[k])
            }
            if (ok.isEmpty()) for (o in opts) if (hasMode(g, (o and 1) == 1)) ok.add(o)
            if (ok.isEmpty()) {
                tonic = prevL.tonic
                minor = Progs7.get(g.progs[0]).minor
            } else {
                val o = ok[r.nextInt(ok.size)]
                tonic = o shr 1
                minor = (o and 1) == 1
            }
        }
        val cands = ArrayList<String>()
        for (id in g.progs) if (Progs7.get(id).minor == minor) cands.add(id)
        if (cands.isEmpty()) {
            minor = Progs7.get(g.progs[0]).minor
            for (id in g.progs) if (Progs7.get(id).minor == minor) cands.add(id)
        }
        var pid = cands[r.nextInt(cands.size)]
        if (prevL != null && pid == prevL.prog.id && cands.size > 1) pid = cands[(cands.indexOf(pid) + 1) % cands.size]
        val prog = Progs7.get(pid)
        // B ループ（カメロットで ±1 の近いキーの、べつの進行）
        var progB: Prog? = null
        var tonicB = tonic
        if (cands.size >= 2 && r.nextFloat() < 0.4f) {
            var bid = cands[r.nextInt(cands.size)]
            if (bid == pid) bid = cands[(cands.indexOf(bid) + 1) % cands.size]
            progB = Progs7.get(bid)
            tonicB = (tonic + (if (r.nextBoolean()) 5 else 7)) % 12
        }

        val swing = g.swingLo + (g.swingHi - g.swingLo) * r.nextFloat()
        val bassP = g.bass[r.nextInt(g.bass.size)]
        val padOn = r.nextFloat() < g.padP
        val noBass = g.noBassP > 0f && r.nextFloat() < g.noBassP

        // コンピング：A・B（べつの型）とまばらな型
        val lib = Lib7.COMP[g.feel]
        val ai = r.nextInt(lib.size)
        var bi = r.nextInt(lib.size)
        if (bi == ai) bi = (bi + 1 + r.nextInt(lib.size - 1)) % lib.size
        val sp = Lib7.SPARSE[g.feel]
        val compS = sp[r.nextInt(sp.size)]

        val kick = g.kick[r.nextInt(g.kick.size)]
        val snare = g.snare[r.nextInt(g.snare.size)]
        val hi = r.nextInt(g.hat.size)
        val hat = g.hat[hi]
        val hatAlt = g.hat[(hi + 1) % g.hat.size]
        val ohat = g.ohat[r.nextInt(g.ohat.size)]
        val perc = g.perc[r.nextInt(g.perc.size)]

        var bassPat = g.bassPats[r.nextInt(g.bassPats.size)]
        if (g.lockBass && r.nextFloat() < 0.7f) {
            val sb = StringBuilder()
            for (c in kick) sb.append(if (c == 'X' || c == 'x') 'R' else if (c == 'o') 'r' else '.')
            bassPat = sb.toString()
        }

        // 長さ：1 ループ 2.5〜4 分になるように 8 小節のかたまりの数を決める
        val barSec = 240.0 / bestBpm
        val target = 150.0 + 90.0 * r.nextDouble()
        var nBlocks = Math.round(target / (8.0 * barSec)).toInt()
        if (nBlocks < 5) nBlocks = 5
        if (nBlocks > 12) nBlocks = 12

        val guitar = bestKey == Patch.NYLON || bestKey == Patch.MUTED
        val lofi = g.lofi
        val rhodes = bestKey == Patch.RHODES
        val dly = if (!lofi && g.feel != 2 && r.nextFloat() < 0.15f) 0.08f else 0f
        val cho = if (rhodes && (g.id == "neosoul" || g.id == "citypop") && r.nextFloat() < 0.4f) 0.12f else 0f
        val ldly = r.nextFloat()

        return Loop7(
            idx = j, g = g, seedL = StreamGen.mix(seed xor 0x70C2L, j),
            tonic = tonic, prog = prog, tonicB = tonicB, progB = progB,
            bpm = bestBpm, swing = swing,
            keyP = bestKey, bassP = bassP, padOn = padOn, noBass = noBass,
            compA = lib[ai], compB = lib[bi], compS = compS, bassPat = bassPat,
            kick = kick, snare = snare, hat = hat, hatAlt = hatAlt, ohat = ohat, perc = perc,
            tpl = r.nextInt(4), nBlocks = nBlocks,
            thick = r.nextFloat() < g.thick, open = r.nextFloat() < 0.35f, rootless = !noBass && r.nextFloat() < g.rootless,
            topLo = if (guitar) 55 else 62, topHi = if (guitar) 67 else 72,
            cut = if (lofi) 3200f + 1600f * ldly else 17000f,
            crk = if (lofi) 0.35f else 0f,
            wow = if (lofi) 0.5f else 0f,
            sat = if (lofi) 0.35f else 0f,
            rev = g.rev, room = g.room, dmp = if (lofi) 0.55f else 0.4f,
            dly = dly, dlyBeats = 0.75f, cho = cho, sc = g.duck
        )
    }
}

/** 鳴らしているループ 1 つぶんの、毎回は作り直さない情報（層の並び・進行の解決・声部連結の記憶） */
class LoopRun7(val loop: Loop7, val tr: Int, val inBlend: Int, val outBlend: Int) {
    val blocks: IntArray
    val useB: BooleanArray
    val variant: IntArray
    val nExtra: Int
    val total: Int
    val rpA: ResolvedProg = Theory.resolve(loop.prog, loop.tonic, 16)
    val rpB: ResolvedProg?
    val uiA: List<ChordUi>
    val uiB: List<ChordUi>?
    val lineA: String
    val lineB: String
    val flatsA: Boolean
    val flatsB: Boolean
    var prevTop = if (loop.topLo < 60) 62 else 67

    init {
        val L = loop
        flatsA = Theory.useFlats(L.tonic, L.prog.minor)
        val fa = flatsA
        uiA = rpA.slots.map { ChordUi(it.chord.symbol(fa), it.degree, it.func, it.nuance, it.bar) }
        lineA = chordLine(uiA)
        if (L.progB != null) {
            val rb = Theory.resolve(L.progB, L.tonicB, 16)
            rpB = rb
            flatsB = Theory.useFlats(L.tonicB, L.progB.minor)
            val fb = flatsB
            val ub = rb.slots.map { ChordUi(it.chord.symbol(fb), it.degree, it.func, it.nuance, it.bar) }
            uiB = ub
            lineB = chordLine(ub)
        } else {
            rpB = null
            flatsB = flatsA
            uiB = null
            lineB = ""
        }
        val rng = Random(StreamGen.mix(L.seedL xor 0xB10CL, 1))
        val n = L.nBlocks
        fun fix(m: Int): Int {
            var x = m
            if (!L.padOn) x = x and E7.T.inv()
            if (L.noBass) x = x and E7.B.inv()
            if (x == 0) x = E7.K
            return x
        }
        val full = fix(E7.K or E7.D or E7.B or E7.T)
        val intro = Lib7.INTRO[L.tpl]
        val cyc = Lib7.CYCLE[L.tpl]
        blocks = IntArray(n)
        for (b in 0 until n) {
            val m = if (b < intro.size) intro[b] else cyc[(b - intro.size) % cyc.size]
            blocks[b] = if (m == E7.F) full else fix(m)
        }
        // 終わり：キーだけ／エコーで終えるときは鍵盤だけ。ほかは全部で終えてから、つなぎが入る
        blocks[n - 1] = if (tr == Tr7.KEYS || tr == Tr7.ECHO) fix(E7.K) else full
        // ブレンドで出ていくとき：最後の 8 小節は全部、16 小節なら後半でキックとベースを落とす（入ってくる側が引き継ぐ）
        if (outBlend == 8) blocks[n - 1] = full
        if (outBlend == 16) {
            blocks[n - 2] = full
            blocks[n - 1] = fix(E7.K or E7.L or E7.T)
        }
        // ブレンドで入ってくるとき：前半はキーだけ（ベースもキックもなし）、16 小節なら後半で全部（ベースとキックを渡される）
        if (inBlend > 0) blocks[0] = fix(E7.K or E7.T)
        if (inBlend == 16) blocks[1] = full
        variant = IntArray(n) { Random(StreamGen.mix(L.seedL xor 0x7A1L, it)).nextInt(3) }
        useB = BooleanArray(n)
        if (rpB != null) {
            val fulls = ArrayList<Int>()
            for (b in intro.size until n) if (blocks[b] == full) fulls.add(b)
            if (fulls.size >= 3) {
                useB[fulls[1]] = true
                if (rng.nextBoolean() && fulls[2] == fulls[1] + 1) useB[fulls[2]] = true
            }
        }
        nExtra = when (tr) {
            Tr7.DROP -> 1
            Tr7.DRUMS -> 2 + rng.nextInt(3)
            Tr7.KEYS -> 2
            Tr7.ECHO -> 2
            else -> 0
        }
        total = n * 8
    }

    fun rp(blk: Int): ResolvedProg {
        val b = rpB
        return if (b != null && useB[blk]) b else rpA
    }
}

/** v7 の小節ごとの演奏データ（ループ・小節・seed だけで決まる） */
object Gen7 {
    private fun ms(x: Float): Int = (x * 44.1f).toInt()

    private fun jit(rng: Random, m: Float): Int = ((rng.nextFloat() * 2f - 1f) * m * 44.1f).toInt()

    private fun has(m: Int, b: Int): Boolean = (m and b) != 0

    private fun chAt(p: String, st: Int): Char = if (st < p.length) p[st] else '.'

    private fun isHit(c: Char): Boolean = c == 'X' || c == 'x' || c == 'o' || c == 'A'

    private fun dvel(c: Char): Float = when (c) {
        'X' -> 1f
        'x' -> 0.72f
        'o' -> 0.42f
        else -> 0f
    }

    private fun bassMidi(pc: Int): Int = 28 + (((pc - 28) % 12) + 12) % 12

    private fun slotAt(slots: List<Theory.ChordSlot>, st: Int): Theory.ChordSlot {
        var r = slots[0]
        for (s in slots) if (s.startStep <= st) r = s
        return r
    }

    /** 小節 bar の演奏データを out に足す。t0 はその小節の頭（サンプル）、bs は 1 小節のサンプル数 */
    fun bar(run: LoopRun7, bar: Int, t0: Int, bs: Double, out: ArrayList<Evt>) {
        val L = run.loop
        val rng = Random(StreamGen.mix(L.seedL xor 0x5EEDL, bar))
        val ss = bs / 16.0
        val bank = L.idx and 1
        val nMain = L.nBlocks * 8
        // 最後の 8 小節の終わり（8 小節の区切りは変えない）にだけ、つなぎのしぐさが入る
        if (run.nExtra > 0 && bar >= nMain - run.nExtra) {
            extra(run, bar - (nMain - run.nExtra), t0, ss, bank, out, rng)
            return
        }
        val blk = bar / 8
        val bi = bar % 8
        val mask = run.blocks[blk]
        val rp = run.rp(blk)
        val slots = rp.byBar[bar % rp.bars]
        val variant = run.variant[blk]
        if (has(mask, E7.D) || has(mask, E7.L) || has(mask, E7.S)) drumBar(L, mask, bi, variant, t0, ss, bank, out, rng)
        if (has(mask, E7.K)) keysBar(run, L, rp, bar, bi, mask, variant, slots, t0, ss, bank, out, rng)
        if (has(mask, E7.B)) bassBar(L, rp, bar, bi, slots, t0, ss, bank, out, rng)
        if (has(mask, E7.T)) padBar(L, slots, t0, ss, bank, out)
    }

    private fun extra(run: LoopRun7, x: Int, t0: Int, ss: Double, bank: Int, out: ArrayList<Evt>, rng: Random) {
        val L = run.loop
        when (run.tr) {
            Tr7.ECHO -> {
                // 和音を 1 拍だけ鳴らし、あとは短いエコーに任せる（エコーは Stream7Renderer が小節の印で足す）
                if (x == 0) {
                    val ch = Theory.Chord(L.tonic, if (L.prog.minor) "m9" else "M9")
                    val notes = voice(run, L, ch)
                    val len = (ss * 4.0 * 0.9).toInt()
                    for (j in notes.indices) {
                        out.add(Evt(t0 + ms(L.g.strum) * j, 1, L.keyP + 100 * bank, notes[j], 0.7f, len, ((j % 3) - 1) * 0.08f))
                    }
                }
            }
            Tr7.DROP -> {
                // 1 小節だけ、キックのほかは止まる
                out.add(Evt(t0 + jit(rng, 2f), 0, Dr.KICK, bank, 0.8f, 0, 0f))
            }
            Tr7.DRUMS -> {
                drumBar(L, E7.D, if (x == run.nExtra - 1) 7 else 0, 2, t0, ss, bank, out, rng)
            }
            Tr7.KEYS -> {
                if (x == 0) {
                    // 最後はトニックの和音を 2 小節のばして、短い余韻で終える
                    val ch = Theory.Chord(L.tonic, if (L.prog.minor) "m9" else "M9")
                    val notes = voice(run, L, ch)
                    val len = (ss * 32.0 * 0.97).toInt()
                    for (j in notes.indices) {
                        out.add(Evt(t0 + ms(L.g.strum) * j, 1, L.keyP + 100 * bank, notes[j], 0.6f, len, ((j % 3) - 1) * 0.08f))
                    }
                }
            }
        }
    }

    private fun drumBar(L: Loop7, mask: Int, bi: Int, variant: Int, t0: Int, ss: Double, bank: Int, out: ArrayList<Evt>, rng: Random) {
        val g = L.g
        val full = has(mask, E7.D)
        val light = full || has(mask, E7.L)
        val softK = !full && has(mask, E7.S)
        val hatP = if (variant == 1) L.hatAlt else L.hat
        val addKick = rng.nextFloat() < 0.55f
        val addGhost = rng.nextFloat() < 0.6f
        val hasOhat = L.ohat.length >= 16
        for (st in 0 until 16) {
            var kc = chAt(L.kick, st)
            var sc = chAt(L.snare, st)
            var hc = chAt(hatP, st)
            var oc = chAt(L.ohat, st)
            val pc = chAt(L.perc, st)
            if (full && bi == 3 && st == 10 && kc == '.' && addKick) kc = 'o'
            if (full && bi == 7) {
                if ((st == 13 || st == 15) && sc == '.' && addGhost) sc = 'o'
                if (st == 14 && hasOhat && oc == '.') oc = 'o'
                if (st == 14 && !hasOhat && hc != '.') hc = 'X'
            }
            val odd = (st and 1) == 1
            val sw = if (odd) (L.swing * ss).toInt() else 0
            val base = t0 + (st * ss).toInt() + sw
            val side = if (((st / 2) and 1) == 0) -0.18f else 0.18f
            if (full || softK) {
                val v = dvel(kc)
                if (v > 0f) {
                    val vel = v * (if (full) 0.95f else 0.6f) * (0.92f + 0.16f * rng.nextFloat())
                    out.add(Evt(base + jit(rng, g.hum * 0.4f), 0, Dr.KICK, bank, vel.coerceIn(0.05f, 1f), 0, 0f))
                }
            }
            if (full) {
                val v = dvel(sc)
                if (v > 0f) {
                    val bv = if (g.snareK == Dr.RIM) 0.55f else if (g.snareK == Dr.CLAP) 0.75f else 0.9f
                    val vel = v * bv * (0.92f + 0.16f * rng.nextFloat())
                    out.add(Evt(base + ms(g.lay) + jit(rng, g.hum), 0, g.snareK, bank, vel.coerceIn(0.05f, 1f), 0, 0.04f))
                }
            }
            if (light) {
                val k = if (full) 1f else 0.8f
                val vh = dvel(hc)
                if (vh > 0f) {
                    val vel = vh * 0.55f * k * (0.9f + 0.2f * rng.nextFloat())
                    out.add(Evt(base + jit(rng, g.hum), 0, Dr.HAT, bank, vel.coerceIn(0.05f, 1f), 0, side))
                }
                val vo = dvel(oc)
                if (vo > 0f) {
                    out.add(Evt(base + jit(rng, g.hum), 0, Dr.OHAT, bank, (vo * 0.5f * k).coerceIn(0.05f, 1f), 0, -side))
                }
                val vp = dvel(pc)
                if (vp > 0f) {
                    val bv = if (g.percK == Dr.SHAKER) 0.4f else 0.5f
                    val vel = vp * bv * k * (0.9f + 0.2f * rng.nextFloat())
                    out.add(Evt(base + jit(rng, g.hum), 0, g.percK, bank, vel.coerceIn(0.05f, 1f), 0, side * 1.6f))
                }
            }
        }
    }

    /** 和音の作り方：3 度・7 度・テンション（2・4・6 度の厚み）の順に選び、上の音はなるべく動かさず、全体は 1 オクターブ以内の近接配置にする */
    private fun voice(run: LoopRun7, L: Loop7, ch: Theory.Chord): IntArray {
        val iv = Theory.intervals(ch.qual)
        val pcs = ArrayList<Int>()
        fun add(semi: Int) {
            val p = (ch.root + semi) % 12
            if (!pcs.contains(p)) pcs.add(p)
        }
        val third = if (iv.size > 1) iv[1] else 4
        add(third)
        if (iv.size > 3) add(iv[3])
        for (k in 4 until iv.size) add(iv[k])
        if (L.thick) {
            val minorG = third == 3 && iv.contains(10)
            val majorG = third == 4 && (iv.contains(11) || iv.contains(9))
            val domG = third == 4 && iv.contains(10)
            if (minorG) {
                add(14)
                add(17)
            } else if (majorG) {
                add(14)
                add(21)
            } else if (domG) {
                add(14)
                add(21)
            }
        }
        if (iv.size > 2) add(iv[2])
        if (!L.rootless || pcs.size < 3) add(0)
        val maxN = if (L.thick) 5 else 4
        while (pcs.size > maxN) pcs.removeAt(pcs.size - 1)

        // いちばん上の音：前の上の音にいちばん近いもの（共通音ならそのまま、なければ順次進行）
        var top = -1
        var bestD = 99
        for (pc in pcs) {
            var p = L.topLo + (((pc - L.topLo) % 12) + 12) % 12
            while (p <= L.topHi) {
                val d = abs(p - run.prevTop)
                if (d < bestD) {
                    bestD = d
                    top = p
                }
                p += 12
            }
        }
        if (top < 0) top = run.prevTop
        run.prevTop = top
        val notes = IntArray(pcs.size)
        var n = 0
        notes[n++] = top
        for (pc in pcs) {
            if (top % 12 == pc) continue
            val p = (top - 1) - ((((top - 1) - pc) % 12) + 12) % 12
            notes[n++] = p
        }
        val res = notes.copyOf(n)
        res.sort()
        if (L.open && res.size >= 4) {
            val k = res.size - 2
            if (res[k] - 12 >= 45) res[k] = res[k] - 12
            res.sort()
        }
        return res
    }

    private fun keysBar(
        run: LoopRun7, L: Loop7, rp: ResolvedProg, bar: Int, bi: Int, mask: Int, variant: Int,
        slots: List<Theory.ChordSlot>, t0: Int, ss: Double, bank: Int, out: ArrayList<Evt>, rng: Random
    ) {
        val g = L.g
        val sparse = !has(mask, E7.D) && !has(mask, E7.B)
        val base = if (variant == 0) L.compB else L.compA
        val alt = if (variant == 0) L.compA else L.compB
        val pat = if (sparse) L.compS else if (bi == 3) alt else base
        val hits = CharArray(16) { chAt(pat, it) }
        // コードが変わるところには必ず 1 発入れる
        for (s in slots) {
            val a = s.startStep
            var any = isHit(hits[a])
            if (a + 1 < 16 && isHit(hits[a + 1])) any = true
            if (!any) hits[a] = if (a == 0) 'X' else 'x'
        }
        // 8 小節目：2・3 拍のあいだに小さな 1 発
        if (bi == 7 && !sparse && hits[10] == '.' && rng.nextFloat() < 0.6f) hits[10] = 'o'
        val nextBar = rp.byBar[(bar + 1) % rp.bars]
        for (st in 0 until 16) {
            val c = hits[st]
            if (!isHit(c)) continue
            var nx = 16
            for (k in st + 1 until 16) if (isHit(hits[k])) {
                nx = k
                break
            }
            val slot = slotAt(slots, st)
            var chord = slot.chord
            var end = minOf(nx, slot.startStep + slot.lenSteps)
            if (c == 'A' && st >= 12) {
                chord = nextBar[0].chord
                end = 16
            }
            var len = (ss * (end - st) * g.gate).toInt()
            if (len < ms(80f)) len = ms(80f)
            val notes = voice(run, L, chord)
            val odd = (st and 1) == 1
            val t = t0 + (st * ss).toInt() + (if (odd) (L.swing * ss).toInt() else 0) + ms(g.lay * 0.5f) + jit(rng, g.hum)
            var v = when (c) {
                'X' -> 0.88f
                'A' -> 0.76f
                'x' -> 0.68f
                else -> 0.44f
            }
            if (bi == 7 && st < 4 && c == 'X') v *= 1.1f
            v *= 0.92f + 0.16f * rng.nextFloat()
            if (v > 1f) v = 1f
            for (j in notes.indices) {
                val nv = if (j == notes.size - 1) v else v * 0.92f
                out.add(Evt(t + ms(g.strum) * j, 1, L.keyP + 100 * bank, notes[j], nv, len, ((j % 3) - 1) * 0.08f))
            }
        }
    }

    private fun bassBar(
        L: Loop7, rp: ResolvedProg, bar: Int, bi: Int, slots: List<Theory.ChordSlot>,
        t0: Int, ss: Double, bank: Int, out: ArrayList<Evt>, rng: Random
    ) {
        val g = L.g
        val hits = CharArray(16) { chAt(L.bassPat, it) }
        for (s in slots) if (hits[s.startStep] == '.') hits[s.startStep] = 'R'
        if (bi == 7 && hits[14] == '.' && hits[15] == '.' && g.feel != 2) hits[14] = 'a'
        val nextBar = rp.byBar[(bar + 1) % rp.bars]
        for (st in 0 until 16) {
            val c = hits[st]
            if (c == '.') continue
            var nx = 16
            for (k in st + 1 until 16) if (hits[k] != '.') {
                nx = k
                break
            }
            val slot = slotAt(slots, st)
            val root = bassMidi(slot.chord.bassPc())
            var midi = when (c) {
                'O' -> root + 12
                'F' -> root + 7
                'a' -> {
                    val tg = bassMidi(nextBar[0].chord.bassPc())
                    if (tg - 1 < 28) tg + 1 else tg - 1
                }
                else -> root
            }
            if (midi > 50) midi -= 12
            val end = minOf(nx, slot.startStep + slot.lenSteps)
            var len = (ss * (end - st) * g.bassGate).toInt()
            if (len < ms(70f)) len = ms(70f)
            val vb = when (c) {
                'R' -> 0.92f
                'r' -> 0.62f
                'O' -> 0.7f
                'F' -> 0.74f
                else -> 0.6f
            }
            val vel = (vb * (0.94f + 0.12f * rng.nextFloat())).coerceIn(0.05f, 1f)
            val odd = (st and 1) == 1
            val t = t0 + (st * ss).toInt() + (if (odd) (L.swing * ss).toInt() else 0) + jit(rng, g.hum * 0.4f)
            out.add(Evt(t, 1, L.bassP + 100 * bank, midi, vel, len, 0f))
        }
    }

    /** 背景のごく静かなパッド（コードごとに 1 回） */
    private fun padBar(L: Loop7, slots: List<Theory.ChordSlot>, t0: Int, ss: Double, bank: Int, out: ArrayList<Evt>) {
        for (s in slots) {
            val iv = Theory.intervals(s.chord.qual)
            val offs = intArrayOf(0, if (iv.size > 1) iv[1] else 4, if (iv.size > 3) iv[3] else if (iv.size > 2) iv[2] else 7)
            val len = (ss * s.lenSteps * 0.98).toInt()
            for (j in 0 until 3) {
                val pc = (s.chord.root + offs[j]) % 12
                val p = 52 + (((pc - 52) % 12) + 12) % 12
                out.add(Evt(t0 + (s.startStep * ss).toInt(), 1, Patch.SOFTPAD + 100 * bank, p, 0.3f, len, (j - 1) * 0.25f))
            }
        }
    }
}

/** 画面に出す「いまの状態」 */
fun nowPlaying7(
    seed: Long, mask: Long, run: LoopRun7, bar: Int, stepPos: Float, playing: Boolean, bands: FloatArray,
    blend: Boolean = false
): NowPlaying {
    val L = run.loop
    val nMain = L.nBlocks * 8
    val blk = if (bar >= nMain) L.nBlocks - 1 else bar / 8
    val rp = run.rp(blk)
    val useB = rp !== run.rpA
    val loopBar = bar % rp.bars
    var idx = 0
    var frac = 0f
    for (s in rp.byBar[loopBar]) {
        if (stepPos >= s.startStep) {
            idx = s.index
            var f = (stepPos - s.startStep) / s.lenSteps
            if (f < 0f) f = 0f
            if (f > 1f) f = 1f
            frac = f
        }
    }
    val slot = rp.slots[idx]
    val tonic = if (useB) L.tonicB else L.tonic
    val prog = if (useB) (L.progB ?: L.prog) else L.prog
    val flats = if (useB) run.flatsB else run.flatsA
    val t = Theory.noteName(tonic, flats)
    val key = if (prog.minor) t + "m" else t
    val ui = if (useB) (run.uiB ?: run.uiA) else run.uiA
    val line = if (useB) run.lineB else run.lineA
    val inTail = run.nExtra > 0 && bar >= nMain - run.nExtra
    val lay: String = if (inTail) Tr7.JA[run.tr] else maskJa(run.blocks[blk])
    val layers: String = if (blend) "ミックス中 · $lay" else lay
    return NowPlaying(
        playing = playing,
        title = "${L.g.ja} · $key",
        seed = seed,
        ver = 7,
        seg = L.idx,
        mask = mask,
        drumsOnly = false,
        genre = L.g.ja,
        keyName = key + " " + Camelot.code(tonic, prog.minor),
        bpm = L.bpm,
        timeSig = "4/4",
        sectionName = "",
        progName = prog.nameJa,
        progAlt = "${Lib7.keyJa(L.keyP)} · ${L.g.ja}",
        progDesc = "",
        progLine = line,
        songs = emptyList(),
        uses = "",
        generated = true,
        chords = ui,
        chordIndex = idx,
        chordFrac = frac,
        bassPc = slot.chord.bassPc(),
        tonesPc = slot.chord.pcs(),
        flats = flats,
        progress = 0f,
        stream = true,
        barsLeft = run.total - bar - 1,
        morph = layers,
        spectrum = bands
    )
}

private fun maskJa(m: Int): String {
    val sb = StringBuilder()
    fun put(s: String) {
        if (sb.isNotEmpty()) sb.append("＋")
        sb.append(s)
    }
    if ((m and E7.K) != 0) put("キー")
    if ((m and E7.D) != 0) put("ドラム")
    else {
        if ((m and E7.S) != 0) put("キック")
        if ((m and E7.L) != 0) put("パーカッション")
    }
    if ((m and E7.B) != 0) put("ベース")
    if ((m and E7.T) != 0) put("パッド")
    return sb.toString()
}

object Stream7 {
    /** 再生前の表示用（ループ seg の頭） */
    fun preview(seed: Long, seg: Int, mask: Long): NowPlaying {
        val seq = Seq7(seed, mask)
        val run = seq.run(seg)
        return nowPlaying7(seed, mask, run, 0, 0f, false, FloatArray(24))
    }
}
