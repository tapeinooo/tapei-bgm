package app.tapeibgm

import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

/**
 * v9：v8 のミニマルテクノの流れを、変化を大きく増やして作り直した版（Plan9 / Gen9 / Stream9Renderer）。
 * v8 の Stream8.kt / Stream8Renderer.kt は一切変えない。状態は Plan9.step(p)（8 小節＝1 フレーズごと）で (seed, p) だけから決まる。
 */
object Fl9 {
    const val N = 8
    const val KN = 11
    val ids = arrayOf("micro", "deep", "dub", "clicky", "hood", "rolling", "percussive", "acid")
    val ja = arrayOf(
        "ミニマル・ハウス", "ディープ・ミニマル", "ダブ・ミニマル", "クリッキー・ミニマル",
        "ジャッキング・ミニマル", "ローリング", "パーカッシブ", "アシッド寄り"
    )
    val shortJa = arrayOf("ミニマルハウス", "ディープ", "ダブ", "クリッキー", "ジャッキング", "ローリング", "パーカッシブ", "アシッド")
    val bpmLo = intArrayOf(118, 120, 117, 120, 122, 121, 119, 121)
    val bpmHi = intArrayOf(124, 126, 123, 126, 128, 127, 125, 127)
    val swingBase = floatArrayOf(0.10f, 0.02f, 0.05f, 0.03f, 0.07f, 0.04f, 0.08f, 0.06f)
    val stabPres = floatArrayOf(0.5f, 0.5f, 1.0f, 0.35f, 0.3f, 0.5f, 0.35f, 0.6f)
    val pickWt = floatArrayOf(0.2f, 0.2f, 0.15f, 0.15f, 0.05f, 0.18f, 0.15f, 0.12f)

    // キック 0=タイト 1=ディープ 2=まるい 3=クリッキー 4=サブ長め 5=パンチ 6=ブーム 7=ドライ
    val kickAff = arrayOf(
        floatArrayOf(0.25f, 0.08f, 0.25f, 0.05f, 0.05f, 0.12f, 0.05f, 0.15f),
        floatArrayOf(0.05f, 0.30f, 0.18f, 0.02f, 0.20f, 0.02f, 0.20f, 0.03f),
        floatArrayOf(0.03f, 0.25f, 0.20f, 0.02f, 0.20f, 0.02f, 0.25f, 0.03f),
        floatArrayOf(0.25f, 0.03f, 0.08f, 0.30f, 0.02f, 0.15f, 0.02f, 0.15f),
        floatArrayOf(0.30f, 0.15f, 0.10f, 0.02f, 0.05f, 0.25f, 0.08f, 0.05f),
        floatArrayOf(0.15f, 0.12f, 0.18f, 0.05f, 0.10f, 0.12f, 0.10f, 0.18f),
        floatArrayOf(0.12f, 0.10f, 0.25f, 0.05f, 0.08f, 0.08f, 0.12f, 0.20f),
        floatArrayOf(0.20f, 0.10f, 0.12f, 0.08f, 0.05f, 0.25f, 0.05f, 0.15f)
    )

    // f0, f1 に足す Hz, 減衰, ピッチの時定数, クリック, ドライブ
    val kickF0 = floatArrayOf(160f, 110f, 90f, 200f, 75f, 130f, 85f, 120f)
    val kickF1 = floatArrayOf(0f, 0f, 0f, 4f, 0f, 5f, 0f, 2f)
    val kickDec = floatArrayOf(0.20f, 0.30f, 0.26f, 0.16f, 0.38f, 0.18f, 0.34f, 0.12f)
    val kickTau = floatArrayOf(0.016f, 0.028f, 0.040f, 0.011f, 0.050f, 0.014f, 0.060f, 0.020f)
    val kickClk = floatArrayOf(0f, 0f, 0f, 18f, 0f, 0f, 0f, 0f)
    val kickDrv = floatArrayOf(0f, 0f, 0f, 0f, 0f, 0.5f, 0.25f, 0.15f)

    // パーカッションの種類 0=ハット 1=オープン 2=リム 3=シェイカー 4=トム 5=クラップ 6=メタル 7=スナップ 8=カウベル 9=コンガ 10=ハンドドラム
    val kindAff = arrayOf(
        floatArrayOf(0.22f, 0.08f, 0.08f, 0.18f, 0.08f, 0.08f, 0.06f, 0.08f, 0.02f, 0.06f, 0.06f),
        floatArrayOf(0.14f, 0.22f, 0.03f, 0.10f, 0.20f, 0.06f, 0.05f, 0.02f, 0.02f, 0.10f, 0.06f),
        floatArrayOf(0.12f, 0.22f, 0.06f, 0.04f, 0.12f, 0.16f, 0.10f, 0.03f, 0.03f, 0.06f, 0.06f),
        floatArrayOf(0.16f, 0.03f, 0.10f, 0.16f, 0.04f, 0.08f, 0.10f, 0.20f, 0.05f, 0.04f, 0.04f),
        floatArrayOf(0.18f, 0.16f, 0.02f, 0.08f, 0.12f, 0.22f, 0.04f, 0.04f, 0.02f, 0.06f, 0.06f),
        floatArrayOf(0.22f, 0.10f, 0.03f, 0.22f, 0.06f, 0.06f, 0.06f, 0.04f, 0.02f, 0.10f, 0.09f),
        floatArrayOf(0.08f, 0.05f, 0.05f, 0.12f, 0.18f, 0.04f, 0.06f, 0.02f, 0.06f, 0.22f, 0.12f),
        floatArrayOf(0.18f, 0.12f, 0.04f, 0.12f, 0.08f, 0.12f, 0.10f, 0.06f, 0.08f, 0.04f, 0.06f)
    )

    /** リム・スナップ・カウベルは「クリック系」。同時に 1 本まで */
    val CLICK = intArrayOf(2, 7, 8)

    // ベース 0=ローリング 1=裏打ち 2=シンコペ 3=サブ 4=アシッド 5=FM プラック 6=ロングノート 7=跳ねるオクターブ
    val bassAff = arrayOf(
        floatArrayOf(0.18f, 0.22f, 0.20f, 0.08f, 0.06f, 0.10f, 0.06f, 0.10f),
        floatArrayOf(0.05f, 0.15f, 0.15f, 0.25f, 0.02f, 0.05f, 0.30f, 0.03f),
        floatArrayOf(0.05f, 0.15f, 0.20f, 0.25f, 0.02f, 0.03f, 0.25f, 0.05f),
        floatArrayOf(0.12f, 0.15f, 0.20f, 0.05f, 0.08f, 0.25f, 0.02f, 0.13f),
        floatArrayOf(0.15f, 0.30f, 0.15f, 0.05f, 0.10f, 0.05f, 0.02f, 0.18f),
        floatArrayOf(0.45f, 0.10f, 0.10f, 0.05f, 0.05f, 0.05f, 0.02f, 0.18f),
        floatArrayOf(0.10f, 0.25f, 0.20f, 0.10f, 0.03f, 0.10f, 0.10f, 0.12f),
        floatArrayOf(0.15f, 0.05f, 0.10f, 0.02f, 0.45f, 0.08f, 0.02f, 0.13f)
    )
    val bTop = floatArrayOf(900f, 800f, 750f, 400f, 1100f, 1000f, 450f, 900f)
    val bLo = floatArrayOf(130f, 120f, 120f, 100f, 150f, 120f, 100f, 120f)
    val bAd = floatArrayOf(0.10f, 0.14f, 0.16f, 0.20f, 0.18f, 0.12f, 0.50f, 0.12f)
    val bCd = floatArrayOf(0.08f, 0.12f, 0.12f, 0.10f, 0.20f, 0.10f, 0.20f, 0.12f)
    val bLen = floatArrayOf(0.8f, 1.2f, 1.5f, 1.6f, 1.0f, 0.9f, 6f, 1.0f)
    val bTy = intArrayOf(0, 0, 0, 1, 2, 3, 1, 0)

    // スタブ 0=ダブコード 1=m9 2=sus4 3=オルガン風 4=フィルタープラック 5=ガラス FM
    val stabAff = arrayOf(
        floatArrayOf(0.15f, 0.2f, 0.15f, 0.2f, 0.15f, 0.15f),
        floatArrayOf(0.1f, 0.3f, 0.2f, 0.1f, 0.1f, 0.2f),
        floatArrayOf(0.45f, 0.15f, 0.1f, 0.1f, 0.05f, 0.15f),
        floatArrayOf(0.05f, 0.1f, 0.1f, 0.15f, 0.35f, 0.25f),
        floatArrayOf(0.1f, 0.05f, 0.2f, 0.35f, 0.2f, 0.1f),
        floatArrayOf(0.1f, 0.15f, 0.2f, 0.1f, 0.3f, 0.15f),
        floatArrayOf(0.1f, 0.1f, 0.15f, 0.3f, 0.15f, 0.2f),
        floatArrayOf(0.1f, 0.15f, 0.2f, 0.1f, 0.25f, 0.2f)
    )
    val sIv = arrayOf(
        intArrayOf(0, 3, 7, 10), intArrayOf(0, 3, 7, 10, 14), intArrayOf(0, 5, 7, 10),
        intArrayOf(0, 7, 12, 15), intArrayOf(0, 3, 10, 14), intArrayOf(0, 7, 10, 14)
    )
    val sTy = intArrayOf(0, 0, 0, 1, 2, 3)
    val sTop = floatArrayOf(1700f, 2000f, 1800f, 3200f, 2600f, 4200f)
    val sDec = floatArrayOf(0.14f, 0.26f, 0.2f, 0.16f, 0.12f, 0.22f)
    val sFd = floatArrayOf(0.10f, 0.14f, 0.12f, 0.2f, 0.07f, 0.2f)
    val sQ = floatArrayOf(0.45f, 0.5f, 0.5f, 0.3f, 0.4f, 0.3f)
    val sLv = floatArrayOf(0.5f, 0.5f, 0.5f, 0.55f, 0.55f, 0.5f)

    fun allMask(): Long = (1L shl N) - 1L

    fun has(id: String): Boolean = ids.contains(id)

    fun maskOf(enabled: Set<String>): Long {
        var m = 0L
        for (i in 0 until N) if (enabled.contains(ids[i])) m = m or (1L shl i)
        if (m == 0L) m = allMask()
        return m
    }

    fun nameOf(w: FloatArray): String {
        var d = 0
        for (i in 1 until N) if (w[i] > w[d]) d = i
        return if (w[d] > 0.38f) shortJa[d] + "寄り" else "ミニマル・ミックス"
    }
}

private object Pat9 {
    val P = arrayOf(
        arrayOf("x.x.x.x.x.x.x.x.", "..x...x...x...x.", "x.xxx.x.x.xxx.x.", "x.x.x.xgx.x.x.xg", "xgxgxgxgxgxgxgxg"),
        arrayOf("..x...x...x...x.", "......x.......x.", "..x.......x.....", "..x...x.........", "...x.......x...."),
        arrayOf("......x.......x.", "...x.......x....", "....x.........x.", "..x.........x...", ".........x...x.."),
        arrayOf("g.xgg.xgg.xgg.xg", ".xg.xg.xg.xg.xg.", "xg.gxg.gxg.gxg.g", "x.g.x.g.x.g.x.gg"),
        arrayOf("..x....x..x.....", "...x.....x..x...", "x.....x...x.....", "..x.....x.....x.", "...x..x.....x..."),
        arrayOf("....x.......x...", "....x.......x..g", "............x...", "....x..........g"),
        arrayOf("..x.....x.....x.", ".x.....x...x....", "....x..x........"),
        arrayOf(".......x.......x", "..x.........x...", "......x...x....."),
        arrayOf("...x......x.....", ".....x.......x..", "x.....x........."),
        arrayOf("..x..x..x.x..x..", ".x..x...x..x.x..", "...x.x..x...x.x."),
        arrayOf("x..x..x...x.x...", "..x.x....x..x.x.", "x.....x.x.....x.")
    )
    val KICK = "X...X...X...X..."
    val KALT = arrayOf("X...X...X..x.x..", "X...X...x...X.x.", "X...X...X....xx.", "X...X..xX...X...")
    val BASS = arrayOf(
        arrayOf(".srs.srs.srs.srs", ".sss.rss.sss.rsr", "..rsrsr...rsrsr."),
        arrayOf("..r...r...r...r.", "..r..r..r..r..r.", ".r.r..r..r.r..r."),
        arrayOf("..r..f..r..f..r.", "..r...rf..r...rf", ".r....f..r....f.", "..r.f...r.r.f..."),
        arrayOf("..r...r...r...r.", "..r..r..r.r..r..", ".rr....r.rr....r"),
        arrayOf("..rr.o..r.rr.of.", "..r.rb..r.r.of..", ".rr.or..rr.fo.r."),
        arrayOf("..r...r...r...r.", "..r..r....r..rf.", ".r..r..f.r..r..o"),
        arrayOf("..r.............", "..r.......r.....", "..r.....r......."),
        arrayOf("..r..o..r..o..r.", "..or..o.r.o..r..", ".r.o..r..o.r.o..")
    )
    val STAB = arrayOf(
        "..x.......x.....", "...x......x..x..", ".x.....x....x...", "x.....x.....x...",
        "..x...x.....x...", ".....x.......x.x", "x.......x.....x.", "...x.....x......"
    )
}

class Line9(val id: Int, val kind: Int, val f: Float) {
    val v = IntArray(16)
    val nt = IntArray(16)
    var pan = 0f
    var off = 0f
    var startBar = 0
    var endBar = -1
    var sw = 0f
    var dm = 1f
    var pm = 1f
    var fm = 1f
    var prob = 1f
    var rat = 0
}

/** 音を鳴らす予定の 1 音。t は曲の頭からのサンプル位置 */
class Ev9(
    val t: Int, val kind: Int, val ty: Int, val vel: Float, val pan: Float,
    val x1: Float, val x2: Float, val x3: Float, val x4: Float, val x5: Float, val x6: Float,
    val n: Int, val ch: IntArray?
) {
    companion object {
        const val KICK = 0
        const val BASS = 1
        const val PERC = 2
        const val STAB = 3
    }
}

internal fun h9(a: Int, b: Int, c: Int): Float {
    var x = a * 374761393 + b * 668265263 + c * 1274126177
    x = (x xor (x ushr 13)) * 1274126177
    x = x xor (x ushr 16)
    return (x and 0xFFFF) / 65536f
}

private fun clampF(x: Float, lo: Float, hi: Float): Float = if (x < lo) lo else if (x > hi) hi else x

class Plan9(val seed: Long, mask: Long) {
    private val enabled = ArrayList<Int>()
    var phrase = -1
    var tonic = 9
    var camNum = 8
    val w = FloatArray(Fl9.N)
    private var target = -1
    private var dwellUntil = 0
    private val tgtHist = IntArray(2) { -1 }
    var bpm = 122f
    var bpmFrom = 122f
    val lines = ArrayList<Line9>()
    private var nextId = 0

    // キック
    var kickDesign = 0
    val kickPat = IntArray(16)
    private val kickAlt = IntArray(16)
    private var kickAltFrom = -1
    private var kickAltTo = -1
    private var kDecM = 1f
    private var kPit = 0f
    private var kDrive = 0f
    private var kClkM = 1f
    var kAcc = 1f
    private val kickHist = IntArray(3) { -1 }

    // ベース
    var bassDesign = 0
    var bassTy = 0
    var bassFrom = 8
    val bassV = IntArray(16)
    val bassN = IntArray(16)
    var bassLen = 1f
    var bassTop = 800f
    var bassLo = 120f
    var bassCd = 0.12f
    var bassAd = 0.14f
    var bassQ = 0.5f
    var bassSw = 0f
    var dSendB = 0f
    private val bassHist = IntArray(3) { -1 }

    // 低音のお休み・ストリップ
    var lowOffFrom = -1
    var lowOffTo = -1
    var stripFrom = -1
    var stripTo = -1
    var stripKeep = -1

    // スタブ
    var stabOn = false
    var stabDesign = 0
    var stabTy = 0
    var stabFrom = 0
    var stabCyc = 0
    var stabPh = 0
    val stabV = IntArray(16)
    var stabChord = IntArray(4)
    var stabShift = 0
    var stabCur = IntArray(4)
    var stabTop = 1800f
    var stabMin = 300f
    var stabDec = 0.2f
    var stabFd = 0.12f
    var stabQ = 0.5f
    var stabSend = 0.15f
    var stabPan = 0.2f
    var stabSw = 0f
    var stabAcc = 1f
    private val stabHist = IntArray(2) { -1 }

    var tex = 0
    var swing = 0.06f
    private var swBias = 0f
    val dBeats = 0.75f
    var chg = ""
    private var nudgeReq = false

    private val kindHist = IntArray(4) { -1 }
    private var rimBlock = 0
    private var nextEvent = 4
    private val evHist = IntArray(3) { -1 }
    private var revoiceLeft = 0
    private val revoiceIds = ArrayList<Int>()
    private val lastOp = IntArray(8)

    private val lfoA = FloatArray(8)
    private val lfoB = FloatArray(8)
    private val lfoP = FloatArray(8)
    private val lfoQ = FloatArray(8)

    init {
        for (i in 0 until Fl9.N) if ((mask and (1L shl i)) != 0L) enabled.add(i)
        if (enabled.isEmpty()) for (i in 0 until Fl9.N) enabled.add(i)
        val r = Random(StreamGen.mix(seed xor 0x9F10L, 0))
        for (k in 0 until 8) {
            lfoA[k] = 18f + r.nextFloat() * 60f
            lfoB[k] = lfoA[k] * 0.43f
            lfoP[k] = r.nextFloat()
            lfoQ[k] = r.nextFloat()
        }
    }

    /** ゆらぎ −1〜1。0=ハットの長さ 1=ベースのカットオフ 2=ベースの減衰 3=スタブのカットオフ 4=スタブの共鳴 5=ディレイ 6=パン 7=タイミング */
    fun au(ch: Int, pos: Float): Float {
        val a = sin(2.0 * PI * (pos / lfoA[ch] + lfoP[ch])).toFloat()
        val b = sin(2.0 * PI * (pos / lfoB[ch] + lfoQ[ch])).toFloat()
        return 0.7f * a + 0.3f * b
    }

    fun nudge() {
        nudgeReq = true
    }

    fun advanceTo(p: Int) {
        while (phrase < p) step(phrase + 1)
    }

    // ---- 道具 ----
    private fun weighted(r: Random, ps: FloatArray): Int {
        var sum = 0f
        for (x in ps) sum += x
        if (sum <= 0f) return 0
        var t = r.nextFloat() * sum
        for (i in ps.indices) {
            t -= ps[i]
            if (t <= 0f) return i
        }
        return ps.size - 1
    }

    private fun pushHist(h: IntArray, v: Int) {
        for (i in h.size - 1 downTo 1) h[i] = h[i - 1]
        h[0] = v
    }

    /** 直近に使ったものを外して選ぶ（外すと何も残らないときだけ元のまま） */
    private fun pickAvoid(r: Random, ps: FloatArray, hist: IntArray): Int {
        val q = ps.copyOf()
        for (h in hist) if (h >= 0 && h < q.size) q[h] = 0f
        var s = 0f
        for (x in q) s += x
        return if (s <= 0f) weighted(r, ps) else weighted(r, q)
    }

    private fun normW() {
        var s = 0f
        for (i in 0 until Fl9.N) s += w[i]
        if (s <= 0f) {
            w[enabled[0]] = 1f
            return
        }
        for (i in 0 until Fl9.N) w[i] /= s
    }

    private fun mixTab(tab: Array<FloatArray>): FloatArray {
        val ws = FloatArray(Fl9.N)
        var s = 0f
        for (i in 0 until Fl9.N) {
            ws[i] = w[i].pow(1.6f)
            s += ws[i]
        }
        if (s > 0f) for (i in 0 until Fl9.N) ws[i] /= s
        val n = tab[0].size
        val ps = FloatArray(n)
        for (f in 0 until Fl9.N) for (k in 0 until n) ps[k] += ws[f] * tab[f][k]
        return ps
    }

    private fun pickFlavour(r: Random): Int {
        val ps = FloatArray(Fl9.N)
        for (i in enabled) ps[i] = Fl9.pickWt[i]
        if (enabled.size > 2) {
            for (h in tgtHist) if (h >= 0) ps[h] = 0f
            if (target >= 0) ps[target] = 0f
        } else if (enabled.size > 1 && target >= 0) ps[target] = 0f
        var s = 0f
        for (x in ps) s += x
        if (s <= 0f) ps[enabled[0]] = 1f
        return weighted(r, ps)
    }

    private fun parse(s: String, dst: IntArray) {
        for (i in 0 until 16) {
            val c = if (i < s.length) s[i] else '.'
            dst[i] = when (c) {
                'X' -> 112
                'x' -> 82
                'g' -> 46
                else -> 0
            }
        }
    }

    private fun countHits(v: IntArray): Int {
        var n = 0
        for (x in v) if (x > 0) n++
        return n
    }

    private fun hitIdx(v: IntArray, r: Random): Int {
        if (countHits(v) == 0) return -1
        var i = r.nextInt(16)
        while (v[i] == 0) i = (i + 1) % 16
        return i
    }

    // ---- キック ----
    fun kickParams(): FloatArray {
        val d = kickDesign
        val f1 = mf8(28 + (((tonic - 4) % 12) + 12) % 12) + Fl9.kickF1[d]
        return floatArrayOf(
            Fl9.kickF0[d] + kPit * 4f, f1, Fl9.kickDec[d] * kDecM, Fl9.kickTau[d],
            Fl9.kickClk[d] * kClkM, clampF(Fl9.kickDrv[d] + kDrive, 0f, 0.8f)
        )
    }

    fun bassMidi(): Int = 40 + (((tonic - 4) % 12) + 12) % 12

    fun tomBase(): Int = 53 + (((tonic - 5) % 12) + 12) % 12

    private fun newKick(r: Random) {
        val d = pickAvoid(r, mixTab(Fl9.kickAff), kickHist)
        pushHist(kickHist, d)
        kickDesign = d
        kDecM = 1f
        kPit = 0f
        kDrive = 0f
        kClkM = 1f
    }

    fun kickAltOn(b: Int): Boolean = kickAltFrom >= 0 && b >= kickAltFrom && b < kickAltTo

    fun kickRow(b: Int): IntArray {
        if (!kickAltOn(b)) return kickPat
        val a = IntArray(16)
        for (s in 0 until 16) a[s] = if (s < 8) kickPat[s] else kickAlt[s]
        return a
    }

    // ---- ベース ----
    private fun newBass(r: Random, bar0: Int) {
        val d = pickAvoid(r, mixTab(Fl9.bassAff), bassHist)
        pushHist(bassHist, d)
        bassDesign = d
        bassTy = Fl9.bTy[d]
        val set = Pat9.BASS[d]
        val s = set[r.nextInt(set.size)]
        for (i in 0 until 16) {
            val c = if (i < s.length) s[i] else '.'
            bassV[i] = when (c) {
                '.' -> 0
                's' -> 62
                else -> 100
            }
            bassN[i] = when (c) {
                'f' -> 7
                'o' -> 12
                'b' -> 10
                else -> 0
            }
        }
        bassTop = Fl9.bTop[d] * (0.85f + r.nextFloat() * 0.3f)
        bassLo = Fl9.bLo[d]
        bassAd = Fl9.bAd[d] * (0.85f + r.nextFloat() * 0.3f)
        bassCd = Fl9.bCd[d] * (0.85f + r.nextFloat() * 0.3f)
        bassLen = Fl9.bLen[d] * (0.85f + r.nextFloat() * 0.3f)
        bassQ = 0.4f + r.nextFloat() * 0.3f
        bassSw = 0f
        dSendB = if (r.nextInt(4) == 0) 0.08f else 0f
        bassFrom = bar0
    }

    // ---- スタブ ----
    private fun newStab(r: Random, bar0: Int, forceOn: Boolean) {
        var pres = 0f
        for (i in 0 until Fl9.N) pres += w[i] * Fl9.stabPres[i]
        stabOn = forceOn || r.nextFloat() < pres
        stabFrom = bar0
        val d = pickAvoid(r, mixTab(Fl9.stabAff), stabHist)
        pushHist(stabHist, d)
        stabDesign = d
        stabTy = Fl9.sTy[d]
        val iv = Fl9.sIv[d]
        val rt = 48 + tonic
        stabChord = IntArray(iv.size)
        for (k in iv.indices) {
            var n = rt + 12 + iv[k]
            while (n > 74) n -= 12
            stabChord[k] = n
        }
        stabShift = 0
        rebuildStab()
        if (r.nextInt(10) < 4) {
            val cs = intArrayOf(3, 5, 5, 7, 7)
            stabCyc = cs[r.nextInt(cs.size)]
            stabPh = r.nextInt(stabCyc)
            parse("", stabV)
        } else {
            stabCyc = 0
            parse(Pat9.STAB[r.nextInt(Pat9.STAB.size)], stabV)
        }
        stabTop = Fl9.sTop[d] * (0.8f + r.nextFloat() * 0.4f)
        stabDec = Fl9.sDec[d] * (0.8f + r.nextFloat() * 0.4f)
        stabFd = Fl9.sFd[d] * (0.8f + r.nextFloat() * 0.4f)
        stabQ = Fl9.sQ[d] * (0.8f + r.nextFloat() * 0.4f)
        stabSend = 0.12f + 0.25f * w[2] + (if (d == 0) 0.08f else 0f)
        stabPan = (r.nextFloat() - 0.5f) * 0.5f
        stabSw = 0f
        stabAcc = 1f
    }

    private fun rebuildStab() {
        stabCur = IntArray(stabChord.size)
        for (k in stabChord.indices) stabCur[k] = stabChord[k] + stabShift
    }

    private fun pickTex(r: Random) {
        val x = r.nextFloat()
        tex = if (x < 0.5f) 0 else if (x < 0.8f) 1 else 2
    }

    private fun moveKey(r: Random) {
        val x = r.nextFloat()
        val dn = if (x < 0.4f) 1 else if (x < 0.8f) -1 else 7
        camNum = (((camNum - 1 + dn) % 12) + 12) % 12 + 1
        tonic = Camelot.tonicOf(camNum, true)
    }

    // ---- パーカッション ----
    private fun activeList(): ArrayList<Line9> {
        val a = ArrayList<Line9>()
        for (l in lines) if (l.endBar < 0) a.add(l)
        return a
    }

    private fun activeCount(): Int = activeList().size

    private fun kindsInUse(except: Line9?): BooleanArray {
        val a = BooleanArray(Fl9.KN)
        for (l in lines) if (l.endBar < 0 && l !== except) a[l.kind] = true
        return a
    }

    private fun maxHits(kind: Int): Int = when (kind) {
        2, 7, 8 -> 3
        5, 6 -> 4
        4, 9, 10 -> 6
        else -> 9
    }

    private fun newLine(r: Random, bar0: Int, except: Line9?): Line9 {
        val ps = mixTab(Fl9.kindAff)
        val use = kindsInUse(except)
        var click = false
        for (k in Fl9.CLICK) if (use[k]) click = true
        for (k in 0 until Fl9.KN) {
            if (use[k]) ps[k] *= 0.05f
            for (h in kindHist) if (h == k) ps[k] *= 0.3f
        }
        if (click) for (k in Fl9.CLICK) ps[k] = 0f
        if (phrase < rimBlock) ps[2] = 0f
        ps[2] *= 0.4f
        val kind = weighted(r, ps)
        pushHist(kindHist, kind)
        val ln = Line9(nextId++, kind, 1400f + r.nextFloat() * 1000f)
        val set = Pat9.P[kind]
        parse(set[r.nextInt(set.size)], ln.v)
        val nts = if (kind == 9) intArrayOf(0, 5, 7) else intArrayOf(0, 7, 12)
        for (i in 0 until 16) ln.nt[i] = nts[r.nextInt(3)]
        ln.pan = (r.nextFloat() - 0.5f) * 1.2f
        ln.off = (r.nextFloat() - 0.5f) * 0.2f
        ln.startBar = bar0
        ln.sw = if (r.nextInt(3) == 0) r.nextFloat() * 0.08f else 0f
        ln.dm = 0.85f + r.nextFloat() * 0.3f
        ln.fm = 0.8f + r.nextFloat() * 0.4f
        val isClick = kind == 2 || kind == 7 || kind == 8
        ln.prob = if (isClick) 0.7f + r.nextFloat() * 0.25f else if (r.nextInt(4) == 0) 0.8f + r.nextFloat() * 0.15f else 1f
        return ln
    }

    private fun retire(r: Random, old: Line9, bar0: Int, len: Int) {
        old.endBar = bar0 + len
        if (old.kind == 2) rimBlock = phrase + 6 + r.nextInt(6)
    }

    private fun replaceLine(r: Random, old: Line9, bar0: Int) {
        val nl = newLine(r, bar0, old)
        lines.add(nl)
        retire(r, old, bar0, 8)
    }

    private fun churn(r: Random, bar0: Int) {
        val n = activeCount()
        val x = r.nextFloat()
        if (n < 4 && (n <= 2 || x < 0.4f)) {
            lines.add(newLine(r, bar0, null))
            chg = "パーカッション追加"
            return
        }
        val c = activeList()
        val old = c[r.nextInt(c.size)]
        if (n > 2 && x > 0.7f) {
            retire(r, old, bar0, 8 * (1 + r.nextInt(2)))
            chg = "パーカッション抜け"
            return
        }
        replaceLine(r, old, bar0)
        chg = "パーカッション入れ替え中"
    }

    // ---- 初期状態 ----
    private fun initState(r: Random) {
        target = pickFlavour(r)
        dwellUntil = 8 + r.nextInt(10)
        for (i in enabled) w[i] = 0.3f / enabled.size
        w[target] += 0.7f
        normW()
        val lo = Fl9.bpmLo[target]
        val hi = Fl9.bpmHi[target]
        bpm = lo + r.nextFloat() * (hi - lo)
        bpmFrom = bpm
        camNum = 1 + r.nextInt(12)
        tonic = Camelot.tonicOf(camNum, true)
        rimBlock = 3 + r.nextInt(5)
        nextEvent = 3 + r.nextInt(3)
        newKick(r)
        parse(Pat9.KICK, kickPat)
        newBass(r, 8)
        lines.clear()
        lines.add(newLine(r, 0, null))
        lines.add(newLine(r, 8, null))
        lines.add(newLine(r, 16 + 8 * r.nextInt(2), null))
        newStab(r, 32, false)
        if (stabOn) stabFrom = 24 + 8 * r.nextInt(3)
        pickTex(r)
        swing = 0.06f
    }

    // ---- 変化 ----
    private fun mutPat9(v: IntArray, nt: IntArray?, nts: IntArray, r: Random, op: Int, avoid4: Boolean, maxH: Int, minH: Int) {
        when (op) {
            0 -> {
                val i = hitIdx(v, r)
                if (i >= 0) {
                    val j = (i + (if (r.nextBoolean()) 1 else 15)) % 16
                    if (v[j] == 0 && !(avoid4 && j % 4 == 0)) {
                        v[j] = v[i]
                        v[i] = 0
                        if (nt != null) nt[j] = nt[i]
                    }
                }
            }
            1 -> {
                val j = r.nextInt(16)
                if (v[j] == 0 && countHits(v) < maxH && !(avoid4 && j % 4 == 0)) {
                    v[j] = 45 + r.nextInt(35)
                    if (nt != null) nt[j] = nts[r.nextInt(nts.size)]
                }
            }
            2 -> {
                if (countHits(v) > minH) {
                    val i = hitIdx(v, r)
                    if (i >= 0) v[i] = 0
                }
            }
            3 -> {
                val i = hitIdx(v, r)
                if (i >= 0) v[i] = if (v[i] >= 80) 55 else 100
            }
            4 -> {
                val i = hitIdx(v, r)
                if (i >= 0 && nt != null) nt[i] = nts[r.nextInt(nts.size)]
            }
            else -> {
                val d = 1 + r.nextInt(2)
                val dd = if (r.nextBoolean()) d else 16 - d
                val tmp = IntArray(16)
                val tn = IntArray(16)
                for (i in 0 until 16) {
                    tmp[(i + dd) % 16] = v[i]
                    if (nt != null) tn[(i + dd) % 16] = nt[i]
                }
                var ok = true
                if (avoid4) for (i in 0 until 16) if (tmp[i] > 0 && i % 4 == 0) ok = false
                if (ok) {
                    for (i in 0 until 16) {
                        v[i] = tmp[i]
                        if (nt != null) nt[i] = tn[i]
                    }
                }
            }
        }
    }

    private val ghostSteps = intArrayOf(3, 6, 7, 10, 11, 14, 15)

    private fun ghostIdx(r: Random): Int {
        val c = ArrayList<Int>()
        for (s in 0 until 16) if (s % 4 != 0 && kickPat[s] > 0) c.add(s)
        return if (c.isEmpty()) -1 else c[r.nextInt(c.size)]
    }

    private fun addGhost(r: Random) {
        if (ghostIdx(r) >= 0 && countHits(kickPat) >= 6) return
        val j = ghostSteps[r.nextInt(ghostSteps.size)]
        if (kickPat[j] == 0) kickPat[j] = 36 + r.nextInt(18)
    }

    private fun mutKick(r: Random, op: Int) {
        when (op) {
            0 -> {
                val i = ghostIdx(r)
                if (i >= 0) {
                    val j = ghostSteps[r.nextInt(ghostSteps.size)]
                    if (kickPat[j] == 0) {
                        kickPat[j] = kickPat[i]
                        kickPat[i] = 0
                    }
                } else addGhost(r)
            }
            1, 3 -> addGhost(r)
            2 -> {
                val i = ghostIdx(r)
                if (i >= 0) kickPat[i] = 0 else addGhost(r)
            }
            4 -> swBias = clampF(swBias + (r.nextFloat() - 0.5f) * 0.05f, -0.02f, 0.08f)
            5 -> kAcc = 0.8f + r.nextFloat() * 0.2f
            else -> {
                kDecM = clampF(kDecM * (0.85f + r.nextFloat() * 0.3f), 0.7f, 1.35f)
                kPit = clampF(kPit + (r.nextFloat() - 0.5f) * 3f, -2f, 2f)
                kDrive = if (r.nextBoolean()) 0f else 0.1f + r.nextFloat() * 0.5f
                kClkM = 0.6f + r.nextFloat() * 0.8f
            }
        }
    }

    private val bassNts = intArrayOf(0, 7, 10, 12)

    private fun mutBass(r: Random, op: Int) {
        when (op) {
            0 -> mutPat9(bassV, bassN, bassNts, r, 5, true, 12, 1)
            1 -> mutPat9(bassV, bassN, bassNts, r, 1, true, 12, 1)
            2 -> mutPat9(bassV, bassN, bassNts, r, 2, true, 12, 1)
            3 -> {
                val add = countHits(bassV) < 6 && r.nextBoolean()
                for (k in 0 until 2) mutPat9(bassV, bassN, bassNts, r, if (add) 1 else 2, true, 12, 1)
            }
            4 -> bassSw = clampF(bassSw + (r.nextFloat() - 0.5f) * 0.1f, 0f, 0.12f)
            5 -> mutPat9(bassV, bassN, bassNts, r, 3, true, 12, 1)
            6, 7 -> when (r.nextInt(4)) {
                0 -> bassTop = clampF(bassTop * (0.8f + r.nextFloat() * 0.4f), 300f, 1600f)
                1 -> bassAd = clampF(bassAd * (0.8f + r.nextFloat() * 0.4f), 0.06f, 0.7f)
                2 -> bassCd = clampF(bassCd * (0.8f + r.nextFloat() * 0.4f), 0.05f, 0.4f)
                else -> bassQ = 0.35f + r.nextFloat() * 0.35f
            }
            else -> mutPat9(bassV, bassN, bassNts, r, 4, true, 12, 1)
        }
    }

    private val stabNts = intArrayOf(0)

    private fun newCyc(r: Random) {
        val cs = intArrayOf(3, 5, 7)
        var c = cs[r.nextInt(3)]
        if (c == stabCyc) c = cs[(cs.indexOf(c) + 1) % 3]
        stabCyc = c
        stabPh = r.nextInt(c)
    }

    private fun mutStab(r: Random, op: Int) {
        when (op) {
            0 -> if (stabCyc > 0) stabPh = (stabPh + 1 + r.nextInt(stabCyc)) % stabCyc
            else mutPat9(stabV, null, stabNts, r, 5, false, 7, 1)
            1 -> if (stabCyc > 0) newCyc(r) else mutPat9(stabV, null, stabNts, r, 1, false, 7, 1)
            2 -> if (stabCyc > 0) {
                stabCyc = 0
                parse(Pat9.STAB[r.nextInt(Pat9.STAB.size)], stabV)
            } else mutPat9(stabV, null, stabNts, r, 2, false, 7, 1)
            3 -> if (r.nextInt(4) == 0) {
                if (stabCyc > 0) {
                    stabCyc = 0
                    parse(Pat9.STAB[r.nextInt(Pat9.STAB.size)], stabV)
                } else {
                    newCyc(r)
                    parse("", stabV)
                }
            } else if (stabCyc > 0) newCyc(r)
            else mutPat9(stabV, null, stabNts, r, if (countHits(stabV) < 4) 1 else 2, false, 7, 1)
            4 -> stabSw = clampF(stabSw + (r.nextFloat() - 0.5f) * 0.1f, 0f, 0.12f)
            5 -> stabAcc = 0.7f + r.nextFloat() * 0.4f
            6 -> when (r.nextInt(4)) {
                0 -> stabTop = clampF(stabTop * (0.8f + r.nextFloat() * 0.4f), 900f, 4800f)
                1 -> stabDec = clampF(stabDec * (0.8f + r.nextFloat() * 0.4f), 0.07f, 0.4f)
                2 -> stabFd = clampF(stabFd * (0.8f + r.nextFloat() * 0.4f), 0.05f, 0.25f)
                else -> stabQ = clampF(stabQ * (0.8f + r.nextFloat() * 0.4f), 0.25f, 0.7f)
            }
            7 -> stabPan = clampF(stabPan + (r.nextFloat() - 0.5f) * 0.6f, -0.6f, 0.6f)
            else -> {
                val sh = intArrayOf(0, 2, 5, -2, -5)
                stabShift = sh[r.nextInt(sh.size)]
                rebuildStab()
            }
        }
    }

    private fun mutPerc(r: Random, l: Line9, op: Int) {
        val nts = if (l.kind == 9) intArrayOf(0, 5, 7) else intArrayOf(0, 7, 12)
        val mx = maxHits(l.kind)
        val mn = if (l.kind == 2 || l.kind == 7 || l.kind == 8) 1 else 2
        when (op) {
            0 -> mutPat9(l.v, l.nt, nts, r, 5, false, mx, mn)
            1 -> mutPat9(l.v, l.nt, nts, r, 1, false, mx, mn)
            2 -> mutPat9(l.v, l.nt, nts, r, 2, false, mx, mn)
            3 -> {
                val add = countHits(l.v) <= 3 || (countHits(l.v) < mx - 1 && r.nextBoolean())
                for (k in 0 until 2) mutPat9(l.v, l.nt, nts, r, if (add) 1 else 2, false, mx, mn)
            }
            4 -> l.sw = clampF(l.sw + (r.nextFloat() - 0.5f) * 0.12f, 0f, 0.14f)
            5 -> mutPat9(l.v, l.nt, nts, r, 3, false, mx, mn)
            6 -> when (r.nextInt(3)) {
                0 -> l.dm = clampF(l.dm * (0.8f + r.nextFloat() * 0.4f), 0.6f, 1.6f)
                1 -> l.pm = clampF(l.pm * (0.92f + r.nextFloat() * 0.16f), 0.85f, 1.2f)
                else -> l.fm = clampF(l.fm * (0.8f + r.nextFloat() * 0.4f), 0.6f, 1.25f)
            }
            7 -> l.pan = clampF(l.pan + (r.nextFloat() - 0.5f) * 0.8f, -0.8f, 0.8f)
            else -> {
                if (r.nextBoolean()) {
                    l.prob = clampF(0.65f + r.nextFloat() * 0.3f, 0.6f, 1f)
                } else if (l.kind != 2 && l.kind != 7 && l.kind != 8) {
                    val i = hitIdx(l.v, r)
                    if (i >= 0) l.rat = l.rat xor (1 shl i)
                }
            }
        }
    }

    private fun mutLane(r: Random, lane: Int, act: ArrayList<Line9>) {
        var op = r.nextInt(9)
        val li = if (lane > 7) 7 else lane
        if (op == lastOp[li]) op = (op + 1 + r.nextInt(8)) % 9
        lastOp[li] = op
        when (lane) {
            0 -> {
                mutKick(r, op)
                chg = "キック変化"
            }
            1 -> {
                mutBass(r, op)
                chg = "ベース変化"
            }
            2 -> {
                mutStab(r, op)
                chg = "スタブ変化"
            }
            else -> {
                val i = lane - 3
                if (i < act.size) {
                    mutPerc(r, act[i], op)
                    chg = "パーカッション変化"
                }
            }
        }
    }

    /** 1 フレーズに 1〜3 本の層が何かする（⏭ では 4〜5 本が 2 回ずつ） */
    private fun mutateLanes(r: Random, heavy: Boolean) {
        val act = activeList()
        val cand = ArrayList<Int>()
        cand.add(0)
        cand.add(1)
        if (stabOn) {
            cand.add(2)
            cand.add(2)
        }
        for (i in act.indices) {
            cand.add(3 + i)
            cand.add(3 + i)
        }
        val x = r.nextInt(10)
        val nl = if (heavy) 4 + r.nextInt(2) else if (x < 4) 1 else if (x < 8) 2 else 3
        val chosen = ArrayList<Int>()
        var guard = 0
        while (chosen.size < nl && guard < 40) {
            guard++
            val c = cand[r.nextInt(cand.size)]
            if (!chosen.contains(c)) chosen.add(c)
        }
        for (c in chosen) {
            mutLane(r, c, act)
            if (heavy) mutLane(r, c, act)
        }
    }

    // ---- 大きな出来事（32〜64 小節ごと） ----
    private fun evFree(bar0: Int): Boolean =
        bar0 >= lowOffTo && bar0 >= stripTo && bar0 >= kickAltTo && revoiceLeft == 0

    private fun arrangeEvent(r: Random, bar0: Int) {
        val free = evFree(bar0)
        val ps = floatArrayOf(1f, 0.8f, 0.8f, 0.7f, 0.9f, 0.9f)
        if (!free) {
            ps[0] = 0f
            ps[1] = 0f
            ps[2] = 0f
            ps[4] = 0f
        }
        if (activeCount() < 2) ps[1] = 0f
        for (h in evHist) if (h >= 0) ps[h] = 0f
        var s = 0f
        for (x in ps) s += x
        if (s <= 0f) return
        val e = weighted(r, ps)
        pushHist(evHist, e)
        when (e) {
            0 -> {
                lowOffFrom = bar0
                lowOffTo = bar0 + 8 * (1 + r.nextInt(2))
                chg = "ブレイクダウン"
            }
            1 -> {
                val act = activeList()
                stripKeep = act[r.nextInt(act.size)].id
                stripFrom = bar0
                stripTo = bar0 + 8 * (1 + r.nextInt(2))
                chg = "ストリップ（キックと 1 本だけ）"
            }
            2 -> {
                val act = activeList()
                revoiceIds.clear()
                for (i in act.indices) if (i % 2 == 1) revoiceIds.add(act[i].id)
                for (i in act.indices) if (i % 2 == 0) replaceLine(r, act[i], bar0)
                revoiceLeft = 1
                chg = "パーカッション総入れ替え"
            }
            3 -> {
                moveKey(r)
                newStab(r, bar0, stabOn)
                chg = "キー移動"
            }
            4 -> {
                val a = Pat9.KALT[r.nextInt(Pat9.KALT.size)]
                parse(a, kickAlt)
                kickAltFrom = bar0
                kickAltTo = bar0 + 8 * (1 + r.nextInt(2))
                chg = "キックのリズム変化"
            }
            else -> {
                val d = (1f + r.nextFloat()) * (if (r.nextBoolean()) 1f else -1f)
                bpm = clampF(bpm + d, 116f, 129f)
                chg = if (d > 0f) "テンポ上げ" else "テンポ下げ"
            }
        }
    }

    private fun step(p: Int) {
        phrase = p
        chg = ""
        val r = Random(StreamGen.mix(seed xor 0x9D44L, p))
        if (p == 0) {
            initState(r)
            return
        }
        val bar0 = 8 * p
        val heavy = nudgeReq
        nudgeReq = false

        // テンポ（1 フレーズで少し動く）
        bpmFrom = bpm
        var tb = 0f
        for (i in 0 until Fl9.N) tb += w[i] * (Fl9.bpmLo[i] + Fl9.bpmHi[i]) * 0.5f
        bpm += (r.nextFloat() - 0.5f) * 0.8f + (tb - bpm) * 0.05f
        bpm = clampF(bpm, 116f, 129f)

        // 味の重みは、3〜5 分ごとに目標が変わり、はっきり動く
        if (heavy || p >= dwellUntil) {
            pushHist(tgtHist, target)
            target = pickFlavour(r)
            dwellUntil = p + 8 + r.nextInt(12)
        }
        val rate = if (heavy) 0.45f else 0.16f
        for (i in 0 until Fl9.N) {
            val goal = if (i == target) 1f else 0f
            w[i] += (goal - w[i]) * rate
            if (!enabled.contains(i)) w[i] = 0f
        }
        normW()
        var sw = 0f
        for (i in 0 until Fl9.N) sw += w[i] * Fl9.swingBase[i]
        swing = clampF(sw + swBias, 0f, 0.14f)

        // パーカッション総入れ替えの後半
        if (revoiceLeft > 0) {
            revoiceLeft = 0
            for (id in revoiceIds) {
                for (l in lines) if (l.id == id && l.endBar < 0) {
                    replaceLine(r, l, bar0)
                    break
                }
            }
            revoiceIds.clear()
            chg = "パーカッション総入れ替え（後半）"
        }

        // 長く居座るリムは抜ける
        for (l in lines) {
            if (l.kind == 2 && l.endBar < 0 && bar0 - l.startBar >= 24 && r.nextInt(2) == 0) {
                retire(r, l, bar0, 8)
                chg = "リム抜け"
            }
        }
        if (activeCount() < 2) lines.add(newLine(r, bar0, null))

        // 1〜3 本の層が小さな変化
        mutateLanes(r, heavy)

        // パーカッションの出入り・入れ替え（16 小節の区切り）
        if (heavy || (p % 2 == 0 && r.nextFloat() < 0.45f)) churn(r, bar0)

        // ベース（と、ときどきキックとキー）の入れ替え（32 小節の区切り）
        var keyMoved = false
        if (heavy || (p % 4 == 0 && r.nextFloat() < 0.45f)) {
            newBass(r, bar0)
            chg = "ベース入れ替え中"
            if (r.nextInt(if (heavy) 2 else 3) == 0) newKick(r)
            if (r.nextFloat() < (if (heavy) 0.5f else 0.25f)) {
                moveKey(r)
                keyMoved = true
                chg = "ベース入れ替え中 · キー移動"
            }
        }
        if (keyMoved) {
            newStab(r, bar0, stabOn)
        } else if ((heavy && r.nextBoolean()) || (p % 4 == 2 && r.nextFloat() < 0.45f)) {
            newStab(r, bar0, false)
            chg = if (stabOn) "スタブ入れ替え中" else "スタブ抜け"
        }

        // 大きな出来事
        if (heavy) {
            if (r.nextBoolean()) arrangeEvent(r, bar0)
        } else if (p >= nextEvent) {
            arrangeEvent(r, bar0)
            nextEvent = p + 4 + r.nextInt(5)
        }

        if (p % 4 == 3 && r.nextFloat() < 0.25f) pickTex(r)

        var i = lines.size - 1
        while (i >= 0) {
            val e = lines[i].endBar
            if (e in 0..bar0) lines.removeAt(i)
            i--
        }
    }

    // ---- 小節ごとの層の状態 ----
    private fun ramp(b: Int, from: Int, to: Int): Float =
        if (from < 0 || to <= from) 1f else if (b >= from && b < to) 0f else if (b == from - 1 || b == to) 0.6f else 1f

    fun lowMul(b: Int): Float = ramp(b, lowOffFrom, lowOffTo)

    private fun stripMul(b: Int): Float = ramp(b, stripFrom, stripTo)

    fun kickMul(b: Int): Float = lowMul(b)

    fun kickOn(b: Int): Boolean = kickMul(b) > 0f

    fun bassMul(b: Int): Float = lowMul(b) * stripMul(b)

    fun bassOn(b: Int): Boolean = b >= bassFrom && bassMul(b) > 0f

    fun lineOn(l: Line9, b: Int): Boolean = b >= l.startBar && (l.endBar < 0 || b < l.endBar)

    fun lineGain(l: Line9, b: Int): Float {
        var g = 1f
        if (b < l.startBar + 4) g = (b - l.startBar + 1) / 4f
        if (l.endBar >= 0) {
            val o = (l.endBar - b) / 4f
            if (o < g) g = o
        }
        if (g < 0.2f) g = 0.2f
        if (g > 1f) g = 1f
        return if (l.id == stripKeep) g else g * stripMul(b)
    }

    fun stabActive(b: Int): Boolean = stabOn && b >= stabFrom && stripMul(b) > 0f

    fun stabGain(b: Int): Float {
        val g = (b - stabFrom + 1) / 4f
        val gg = if (g > 1f) 1f else if (g < 0.25f) 0.25f else g
        return gg * stripMul(b)
    }

    fun stabHit(b: Int, s: Int): Boolean {
        if (stabCyc > 0) {
            val m = b * 16 + s + stabPh
            return m % stabCyc == 0 && (stabCyc > 3 || (m / stabCyc) % 2 == 0)
        }
        return stabV[s] > 0
    }

    fun stabVel(b: Int, s: Int): Float = if (stabCyc > 0) 0.8f else stabV[s] / 127f
}

object Gen9 {
    private val LV = floatArrayOf(0.17f, 0.16f, 0.11f, 0.15f, 0.30f, 0.22f, 0.12f, 0.12f, 0.08f, 0.28f, 0.26f)

    /** 小節 b の演奏データを作る（bs は 1 小節のサンプル数） */
    fun bar(p: Plan9, b: Int, t0: Int, bs: Double, out: ArrayList<Ev9>) {
        p.advanceTo(b / 8)
        val step = bs / 16.0
        val kMul = p.kickMul(b)
        val bMul = p.bassMul(b)
        val bOn = p.bassOn(b)
        val sOn = p.stabActive(b)
        val kp = p.kickParams()
        val bm = p.bassMidi()
        val tb = p.tomBase()
        val row = p.kickRow(b)
        for (s in 0 until 16) {
            val pos = b + s / 16f
            val odd = (s and 1) == 1
            val base = t0 + s * step + (if (odd) p.swing * step else 0.0)
            if (kMul > 0f && row[s] > 0) {
                val kv = 0.9f * (if (row[s] >= 112) 1f else row[s] / 112f) * kMul * (if (row[s] >= 112) p.kAcc else 1f)
                out.add(Ev9(base.toInt(), Ev9.KICK, 0, kv, 0f, kp[0], kp[1], kp[2], kp[3], kp[4], kp[5], 0, null))
            }
            if (bOn && p.bassV[s] > 0) {
                val tt = (base + 0.01 * step + (if (odd) p.bassSw * step else 0.0)).toInt()
                val len = (step * p.bassLen * 0.9).toInt()
                out.add(
                    Ev9(
                        tt, Ev9.BASS, p.bassTy, p.bassV[s] / 127f * 0.9f * bMul, 0f, mf8(bm + p.bassN[s]), p.bassAd,
                        p.bassTop * (1f + 0.4f * p.au(1, pos)), p.bassCd * (1f + 0.35f * p.au(2, pos)), p.bassLo, p.bassQ, len, null
                    )
                )
            }
            for (ln in p.lines) {
                val v = ln.v[s]
                if (v == 0 || !p.lineOn(ln, b)) continue
                if (ln.prob < 1f && s % 4 != 0 && h9(b, s, ln.id + 7) > ln.prob) continue
                val g = p.lineGain(ln, b)
                if (g <= 0f) continue
                val sw = if (odd) (p.swing + ln.sw) * step else 0.0
                val tt = (t0 + s * step + sw + (ln.off + 0.05f * p.au(7, pos)).toDouble() * step).toInt()
                var pan = ln.pan + 0.2f * p.au(6, pos)
                if (pan > 0.9f) pan = 0.9f
                if (pan < -0.9f) pan = -0.9f
                val soft = ln.kind == 2 || ln.kind == 7 || ln.kind == 8
                val hv = h9(b, s, ln.id)
                val jit = if (soft) 0.5f + 0.5f * hv else 0.88f + 0.24f * hv
                val vel = v / 127f * LV[ln.kind] * g * jit
                var x1 = 0f
                var x2 = 0.05f
                when (ln.kind) {
                    0 -> x2 = (0.028f + 0.009f * p.au(0, pos)) * ln.dm
                    1 -> x2 = (0.17f + 0.11f * p.au(0, pos)) * ln.dm
                    2 -> {
                        x1 = (820f + (ln.f - 1400f) * 0.6f) * ln.pm
                        x2 = 0.014f * ln.dm
                    }
                    3 -> x2 = 0.05f * ln.dm
                    4 -> {
                        x1 = mf8(tb + ln.nt[s]) * ln.pm
                        x2 = 0.11f * ln.dm
                    }
                    5 -> x2 = 0.09f * ln.dm
                    6 -> {
                        x1 = ln.f * 0.45f * ln.pm
                        x2 = 0.07f * ln.dm
                    }
                    7 -> x2 = 0.018f * ln.dm
                    8 -> {
                        x1 = mf8(tb + 19 + (ln.nt[s] / 7)) * ln.pm
                        x2 = 0.07f * ln.dm
                    }
                    9 -> {
                        x1 = mf8(tb + 12 + ln.nt[s]) * ln.pm
                        x2 = 0.09f * ln.dm
                    }
                    else -> {
                        x1 = mf8(tb + 7 + ln.nt[s]) * ln.pm
                        x2 = 0.14f * ln.dm
                    }
                }
                out.add(Ev9(tt, Ev9.PERC, ln.kind, vel, pan, x1, x2, 0f, ln.fm, 0f, 0f, 0, null))
                if (((ln.rat shr s) and 1) == 1 && !soft) {
                    out.add(Ev9(tt + (step * 0.5).toInt(), Ev9.PERC, ln.kind, vel * 0.5f, pan, x1, x2, 0f, ln.fm, 0f, 0f, 0, null))
                }
            }
            if (sOn && p.stabHit(b, s)) {
                val tt = (base + 0.02 * step + (if (odd) p.stabSw * step else 0.0)).toInt()
                var q = p.stabQ + 0.15f * p.au(4, pos)
                if (q < 0.25f) q = 0.25f
                var pan = p.stabPan + 0.15f * p.au(6, pos)
                if (pan > 0.8f) pan = 0.8f
                if (pan < -0.8f) pan = -0.8f
                out.add(
                    Ev9(
                        tt, Ev9.STAB, p.stabTy, p.stabVel(b, s) * Fl9.sLv[p.stabDesign] * p.stabGain(b) * p.stabAcc, pan,
                        p.stabTop * (1f + 0.35f * p.au(3, pos)), p.stabDec, p.stabFd, q, p.stabMin, 0f, 0, p.stabCur
                    )
                )
            }
        }
    }
}

private val ROW9 = arrayOf("HAT", "OPEN", "RIM", "SHAKE", "TOM", "CLAP", "METAL", "SNAP", "BELL", "CONGA", "HAND")

fun layersJa9(p: Plan9, b: Int): String {
    val sb = StringBuilder()
    fun put(s: String) {
        if (sb.isNotEmpty()) sb.append("・")
        sb.append(s)
    }
    if (p.kickOn(b)) put("キック")
    if (p.bassOn(b)) put("ベース")
    var np = 0
    for (l in p.lines) if (p.lineOn(l, b)) np++
    put("パーカッション×$np")
    if (p.stabActive(b)) put("スタブ")
    return sb.toString()
}

fun nowPlaying9(
    seed: Long, mask: Long, p: Plan9, bar: Int, stepPos: Float, playing: Boolean, bands: FloatArray, bpm: Int, chg: String
): NowPlaying {
    val key = Theory.noteName(p.tonic, Theory.useFlats(p.tonic, true)) + "m"
    val names = ArrayList<String>()
    val rows = ArrayList<IntArray>()
    val act = ArrayList<Boolean>()
    names.add("KICK")
    rows.add(p.kickRow(bar))
    act.add(p.kickOn(bar))
    names.add("BASS")
    rows.add(p.bassV)
    act.add(p.bassOn(bar))
    for (l in p.lines) {
        if (!p.lineOn(l, bar)) continue
        names.add(ROW9[l.kind])
        rows.add(l.v)
        act.add(p.lineGain(l, bar) > 0f)
    }
    if (p.stabActive(bar)) {
        names.add("STAB")
        val sv = IntArray(16)
        for (s in 0 until 16) if (p.stabHit(bar, s)) sv[s] = 100
        rows.add(sv)
        act.add(true)
    }
    val steps = IntArray(rows.size * 16)
    val actI = IntArray(rows.size)
    for (i in rows.indices) {
        actI[i] = if (act[i]) 1 else 0
        for (s in 0 until 16) steps[i * 16 + s] = if (rows[i][s] > 0) (if (act[i]) 2 else 1) else 0
    }
    val flav = Fl9.nameOf(p.w)
    val lay = layersJa9(p, bar)
    return NowPlaying(
        playing = playing,
        title = "$flav · $key",
        seed = seed,
        ver = 9,
        seg = bar / 8,
        mask = mask,
        genre = "ミニマルテクノ",
        keyName = key + " " + Camelot.code(p.tonic, true),
        bpm = bpm,
        timeSig = "4/4",
        progName = flav,
        progAlt = lay,
        generated = true,
        stream = true,
        barsLeft = 7 - (bar % 8),
        morph = if (chg.isNotEmpty()) chg else lay,
        spectrum = bands,
        seqNames = names,
        seqSteps = steps,
        seqActive = actI,
        step = stepPos.toInt().coerceIn(0, 15)
    )
}

object Stream9 {
    /** 再生前の表示用（フレーズ seg の頭） */
    fun preview(seed: Long, seg: Int, mask: Long): NowPlaying {
        val p = Plan9(seed, mask)
        p.advanceTo(seg)
        return nowPlaying9(seed, mask, p, seg * 8, 0f, false, FloatArray(24), Math.round(p.bpm), "")
    }
}
