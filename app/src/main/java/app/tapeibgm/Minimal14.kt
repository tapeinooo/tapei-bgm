package app.tapeibgm

import kotlin.random.Random

/**
 * v14：プロセス型ミニマル。短いセル（3〜8 音の型）を正確にくり返し、区間（2〜6 分）ごとに 1 つの「聞こえる過程」
 * （フェーズ・ビルド・足して引く・かみ合い・のびていく）だけが動く。和声は区間ごとに 1 つ（または 2 つの振り子）で、
 * 区間の境目でゆっくりめぐる和音の輪の次へはっきり移る。
 * 参考：Reich「Music as a Gradual Process」「Piano Phase」「Clapping Music」「Drumming」、Glass の加法的プロセス、
 * Riley「In C」、Margulis「On Repeat」（正確なくり返しが注意と身体の参加を呼ぶ）。
 * このファイルは音の中身（セル・和音の輪・区間の状態・演奏データ）だけ。乱数は区間を作るとき（Plan10.newSection14）だけ引く。
 */

/** セル 1 つ。1 周が cyc 個の 16 分の位置（3・5・6・12・16）。deg は和音の「音の表」の番号 0〜5（鳴らない位置は -1） */
class Cell14(val cyc: Int, val deg: IntArray) {
    val vel = IntArray(cyc) { 100 }
    val tIdx = IntArray(cyc) { -1 }
    val rank = IntArray(cyc) { -1 }
    val n: Int
    val pos: IntArray

    init {
        var c = 0
        for (i in 0 until cyc) if (deg[i] >= 0) c++
        n = c
        pos = IntArray(c)
        var k = 0
        for (i in 0 until cyc) if (deg[i] >= 0) {
            pos[k] = i
            tIdx[i] = k
            rank[i] = k
            k++
        }
    }

    /** ビルド（休符を音に置き換える）の順番を、乱数でかき混ぜる */
    fun shuffleRank(r: Random) {
        if (n < 2) return
        val o = IntArray(n) { it }
        for (i in n - 1 downTo 1) {
            val j = r.nextInt(i + 1)
            val t = o[i]
            o[i] = o[j]
            o[j] = t
        }
        for (k in 0 until n) rank[pos[k]] = o[k]
    }

    companion object {
        fun parse(cyc: Int, s: String): Cell14 {
            val d = IntArray(cyc) { i -> if (i < s.length && s[i] in '0'..'5') s[i] - '0' else -1 }
            val c = Cell14(cyc, d)
            for (i in 0 until cyc) c.vel[i] = 92
            if (c.n > 0) c.vel[c.pos[0]] = 112
            return c
        }

        /** 空いている位置に、もう 1 つのセル（かみ合い用）を作る。空きが 3 つ未満なら null */
        fun complement(c1: Cell14, r: Random): Cell14? {
            val free = ArrayList<Int>()
            for (i in 0 until c1.cyc) if (c1.deg[i] < 0) free.add(i)
            if (free.size < 3) return null
            for (i in free.size - 1 downTo 1) {
                val j = r.nextInt(i + 1)
                val t = free[i]
                free[i] = free[j]
                free[j] = t
            }
            val want = minOf(free.size, 3 + r.nextInt(4))
            val take = ArrayList<Int>()
            for (i in 0 until want) take.add(free[i])
            take.sort()
            val d = IntArray(c1.cyc) { -1 }
            for (k in take.indices) {
                val src = if (c1.n > 0) c1.deg[c1.pos[k % c1.n]] else 0
                d[take[k]] = (src + 2) % 6
            }
            val c = Cell14(c1.cyc, d)
            for (i in 0 until c1.cyc) c.vel[i] = 86
            c.shuffleRank(r)
            return c
        }
    }
}

/** セルの内蔵デザインと、音色・過程の選びの表 */
object Cel14 {
    val tEn = arrayOf("MARIMBA", "MUTED PLUCK", "FELT PIANO", "SOFT BELL", "SOFT ORGAN", "CLAP CELL", "CONGA CELL", "WOOD CELL")
    val tJa = arrayOf("マリンバ", "ミュートプラック", "フェルトピアノ", "やわらかいベル", "やわらかいオルガン", "クラップのセル", "コンガのセル", "ウッドのセル")

    /** 音程のない音色（5〜7）の打楽器の種類（クラップ・コンガ・ウッド） */
    val percKind = intArrayOf(5, 9, 11)

    val pEn = arrayOf("PHASE", "BUILD", "ADD/SUB", "INTERLOCK", "AUGMENT")
    val pJa = arrayOf("フェーズ", "ビルド", "足して引く", "かみ合い", "のびていく")

    private val dCyc = intArrayOf(16, 16, 16, 12, 12, 6, 5, 3, 16, 16, 16, 16, 12)
    private val dPat = arrayOf(
        "0.1.2.1.0...3...", "0..1..2..3..2..1", "2.0.1.0.2.0.3...", "0.2.1.3.2.1.", "0..1..2..1..", "0.1.2.", "0.2.1", "012",
        "0.0.1...2.2.1...", "..0.1.2...3.2.1.", "0.1.2.3.4.2.1...", "3..2..1..0.1.2..", "000.00.0.00."
    )
    val dEn = arrayOf("RIPPLE", "STAIRS", "KNOT", "WALTZ", "DRIFT", "SIX", "FIVE", "THREES", "PAIRS", "OFFSET", "CLIMB", "FALL", "CLAP 12")
    val dJa = arrayOf("さざなみ", "かいだん", "むすび", "ワルツ", "ただよい", "6つ", "5つ", "3つ", "ペア", "ずれ", "のぼり", "おちる", "12のクラップ")
    val N = dCyc.size
    private val notes = IntArray(N) { design(it).n }

    fun design(i: Int): Cell14 {
        val k = if (i in 0 until N) i else 0
        return Cell14.parse(dCyc[k], dPat[k])
    }

    fun fromAi(a: AiItem): Cell14 {
        val p = a.p
        val cyc = if (p != null && p.isNotEmpty()) p[0].toInt().coerceIn(3, 16) else 16
        val pat = a.pat
        val nt = a.nt
        val deg = IntArray(cyc) { i ->
            if (pat != null && i < pat.size && pat[i] > 0) (if (nt != null && i < nt.size) nt[i].coerceIn(0, 5) else 0) else -1
        }
        val c = Cell14(cyc, deg)
        if (c.n == 0) return design(0)
        for (i in 0 until cyc) if (pat != null && i < pat.size && pat[i] > 0) c.vel[i] = pat[i]
        return c
    }

    fun timbreTab(mood: Int): FloatArray = when (mood) {
        1 -> floatArrayOf(0.30f, 0.22f, 0.24f, 0.10f, 0.08f, 0.06f, 0.05f, 0.05f)
        2 -> floatArrayOf(0.28f, 0.30f, 0.08f, 0.08f, 0.08f, 0.14f, 0.10f, 0.10f)
        3 -> floatArrayOf(0.22f, 0.08f, 0.30f, 0.28f, 0.05f, 0.03f, 0.02f, 0.03f)
        4 -> floatArrayOf(0.20f, 0.08f, 0.28f, 0.28f, 0.10f, 0.02f, 0.02f, 0.02f)
        else -> floatArrayOf(0.10f, 0.04f, 0.50f, 0.30f, 0.04f, 0.01f, 0.01f, 0.01f)
    }

    fun cellTab(mood: Int, perc: Boolean): FloatArray {
        val t = FloatArray(N)
        for (i in 0 until N) {
            val n = notes[i]
            var w = 1f
            if (mood == 2) w = if (n >= 6) 1.4f else 0.8f
            else if (mood >= 3) w = if (n <= 4) 1.5f else if (n <= 6) 1f else 0.5f
            if (perc) {
                w *= if (i == 12) 3f else if (dCyc[i] >= 12) 1f else 0.5f
            } else if (i == 12) {
                w *= 0.4f
            }
            t[i] = w
        }
        return t
    }

    /** 過程の選びの表（0=PHASE 1=BUILD 2=ADD/SUB 3=INTERLOCK 4=AUGMENT） */
    fun procTab(mood: Int, canInter: Boolean, pitched: Boolean, n: Int): FloatArray {
        val t = when (mood) {
            1 -> floatArrayOf(0.35f, 0.20f, 0.20f, 0.10f, 0.15f)
            2 -> floatArrayOf(0.30f, 0.25f, 0.10f, 0.30f, 0.05f)
            3 -> floatArrayOf(0.30f, 0.25f, 0.15f, 0.10f, 0.20f)
            4 -> floatArrayOf(0.15f, 0.20f, 0.20f, 0.05f, 0.40f)
            else -> floatArrayOf(0.05f, 0.30f, 0.50f, 0f, 0.15f)
        }
        if (!canInter) t[3] = 0f
        if (!pitched) t[4] = 0f
        if (n < 3) {
            t[1] = 0f
            t[2] = 0f
        }
        return t
    }
}

/** 和音の輪（Music for 18 Musicians のように、ゆっくりめぐる 6〜11 個の関連する和音）と音の表 */
object Chord14 {
    /** 質 0=m7 1=maj7 2=7sus 3=7 4=m6（ドリアン）。和音の根音から数えた、セルが使う 6 つの音（和音の音と 9・11・6 度） */
    val POOL = arrayOf(
        intArrayOf(0, 2, 3, 5, 7, 10),
        intArrayOf(0, 2, 4, 7, 9, 11),
        intArrayOf(0, 2, 5, 7, 9, 10),
        intArrayOf(0, 2, 4, 7, 9, 10),
        intArrayOf(0, 2, 3, 5, 7, 9)
    )
    val SUF = arrayOf("m7", "maj7", "7sus", "7", "m6")

    /** 輪：（主音からの半音の数, 質）の並び。となりどうしは共通音が多い */
    val RINGS = arrayOf(
        intArrayOf(0, 0, 8, 1, 5, 0, 10, 2, 3, 1, 7, 0, 0, 4, 5, 4, 10, 3),
        intArrayOf(0, 0, 5, 3, 10, 1, 3, 1, 7, 0, 0, 4),
        intArrayOf(0, 0, 3, 1, 10, 2, 7, 0, 5, 0, 8, 1, 2, 0, 10, 3, 5, 4, 0, 4, 7, 4)
    )
    val ringEn = arrayOf("AEOLIAN 9", "DORIAN 6", "WIDE 11")
    val ringJa = arrayOf("エオリアン 9", "ドリアン 6", "ひろい 11")

    fun name(pc: Int, q: Int): String {
        val p = ((pc % 12) + 12) % 12
        if (q >= Dark17.Q0) return Theory.noteName(p, Theory.useFlats(p, true)) + Dark17.sufOf(q)
        return Theory.noteName(p, Theory.useFlats(p, true)) + SUF[q.coerceIn(0, SUF.size - 1)]
    }
}

/** いまの区間 1 つぶんの状態（Plan10.newSection14 が作る。作ったあとは変わらない） */
class Sec14 {
    var startBar = 0
    var endBar = 8
    var proc = 0
    var stepBars = 8
    var total = 8
    var period = 8
    var cell: Cell14 = Cell14.parse(16, "0")
    var cell2: Cell14? = null
    var timbre = 0
    var cellDesign = 0
    var cellNum = -1
    var procNum = -1
    var two = false
    var emerge = false
    var rev = false
    var subOnly = false
    var fadeOut = false
    var oct = 0

    // 和声（絶対の音名 0〜11 と質）。振り子のときは 4 小節ごとに A と B を行き来する
    var pcA = 9
    var qA = 0
    var pcB = 9
    var qB = 0
    var pend = false

    // 打楽器 1 本の「休符を音に置き換える」過程（LAYER）
    var layerId = -1
    val layerRank = IntArray(16) { -1 }
    var layerHits = 0
    var layerRev = false

    val pitched: Boolean get() = timbre < 5

    /** 過程の何歩目か（stepBars 小節ごとに 1 歩。total で止まる） */
    fun k(b: Int): Int {
        val x = (b - startBar) / stepBars
        return if (x < 0) 0 else if (x > total) total else x
    }

    private fun useB(b: Int): Boolean = pend && ((b - startBar) / 4) % 2 == 1

    // v15：Glass 風の和音ループ（loopPc が null なら v14 までの動き）。loopBars 小節ごとに次の和音へ。brkEvery 小節サイクルの最後の枠は「ループ・ブレーカー」
    var loopPc: IntArray? = null
    var loopQ: IntArray? = null
    var loopBars = 1
    var brkPc = 0
    var brkQ = 0
    var brkEvery = 0

    private fun loopI(b: Int, n: Int): Int {
        val rel = if (b < startBar) 0 else b - startBar
        return (rel / (if (loopBars < 1) 1 else loopBars)) % n
    }

    private fun isBrk(b: Int): Boolean {
        if (brkEvery <= 0) return false
        val rel = if (b < startBar) 0 else b - startBar
        return rel % brkEvery >= brkEvery - loopBars
    }

    fun pcAt(b: Int): Int {
        val lp = loopPc
        if (lp != null) return if (isBrk(b)) brkPc else lp[loopI(b, lp.size)]
        return if (useB(b)) pcB else pcA
    }

    fun qAt(b: Int): Int {
        val lq = loopQ
        if (lq != null) return if (isBrk(b)) brkQ else lq[loopI(b, lq.size)]
        return if (useB(b)) qB else qA
    }

    /** 区間の和音 A に対する、この小節の和音の根音のずれ（-6〜5 半音） */
    fun shiftAt(b: Int): Int {
        if (loopPc != null) return ((pcAt(b) - pcA + 18) % 12) - 6
        return if (!useB(b)) 0 else ((pcB - pcA + 18) % 12) - 6
    }

    private fun growing(kk: Int, n: Int): Boolean {
        if (subOnly) return false
        val per = 2 * (n - 1)
        if (per <= 0) return true
        val x = kk % per
        return (x <= n - 1) != rev
    }

    /** ビルド・足して引くで、いま鳴らす音の数 */
    fun cnt(kk: Int): Int {
        val n = cell.n
        if (n <= 1) return 1
        if (subOnly) return if (n - kk < 1) 1 else n - kk
        val per = 2 * (n - 1)
        val x = kk % per
        val c0 = if (x <= n - 1) 1 + x else n - (x - (n - 1))
        val c = if (rev) n + 1 - c0 else c0
        return if (c < 1) 1 else if (c > n) n else c
    }

    fun cnt2(kk: Int): Int {
        val c2 = cell2 ?: return 0
        val n = c2.n
        if (n <= 1) return n
        val per = 2 * (n - 1)
        val x = kk % per
        return if (x <= n - 1) 1 + x else n - (x - (n - 1))
    }

    /** 声 1（主のセル）が、周期の位置 c で鳴らす音の番号（鳴らさなければ -1） */
    fun deg1(c: Int, kk: Int): Int {
        val d = cell.deg[c]
        if (d < 0) return -1
        return when (proc) {
            1 -> if (cell.rank[c] < cnt(kk)) d else -1
            2 -> if (cell.tIdx[c] < cnt(kk)) d else -1
            else -> d
        }
    }

    /** 声 2 が、曲の頭から数えた 16 分の位置 m で鳴らす音の番号 */
    fun deg2(m: Int, kk: Int): Int {
        if (!two) return -1
        if (proc == 0) {
            val cy = cell.cyc
            val c2 = (((m - kk) % cy) + cy) % cy
            return cell.deg[c2]
        }
        if (proc == 3) {
            val c2 = cell2 ?: return -1
            val c = m % c2.cyc
            val d = c2.deg[c]
            if (d < 0) return -1
            return if (c2.rank[c] < cnt2(kk)) d else -1
        }
        return -1
    }

    /** のびていくの進み方（0〜1 の三角波。16 歩で 1 往復） */
    fun aug(b: Int): Float {
        val x = (b - startBar).toFloat() / stepBars
        val u = (x % 16f) / 8f
        return if (u <= 1f) u else 2f - u
    }

    /** 打楽器の過程（LAYER）：この位置で鳴らしてよいか */
    fun layerOk(lineId: Int, b: Int, s: Int): Boolean {
        if (lineId != layerId || layerHits <= 0) return true
        val r = layerRank[s]
        if (r < 0) return true
        val x = (b - startBar) / stepBars
        val c = if (layerRev) layerHits - x else 1 + x
        val cc = if (c < 1) 1 else if (c > layerHits) layerHits else c
        return r < cc
    }

    /** ホームの STATUS に出す短い英語（例 PHASE 5/16） */
    fun procText(b: Int): String {
        val kk = k(b)
        return when (proc) {
            0 -> "PHASE " + (kk % cell.cyc) + "/" + cell.cyc
            1 -> (if (growing(kk, cell.n)) "BUILD " else "UNBUILD ") + cnt(kk) + "/" + cell.n
            2 -> (if (growing(kk, cell.n)) "ADD " else "SUB ") + cnt(kk) + "/" + cell.n
            3 -> "LOCK " + cnt2(kk) + "/" + (cell2?.n ?: 0)
            else -> "AUG " + (aug(b) * 8f).toInt() + "/8"
        }
    }
}

/** セルの演奏データを作る */
object Min14 {
    private val LVP = floatArrayOf(0.22f, 0.28f, 0.22f)

    /** 音色ごとの強さ・減衰（秒） */
    private val TG = floatArrayOf(1.0f, 0.9f, 1.0f, 0.72f, 0.55f)
    private val TD = floatArrayOf(0.20f, 0.16f, 0.50f, 0.60f, 1.20f)

    /** 和音の根音（0〜11）から、セルの一番下の音の高さ（MIDI）。おおよそ C3〜C5 に収める */
    fun cellBase(rootPc: Int, oct: Int): Int {
        var b = 52 + ((rootPc + 6) % 12) - 6 + oct
        if (b < 40) b += 12
        return b
    }

    fun bar(p: Plan10, b: Int, t0: Int, bs: Double, out: ArrayList<Ev10>) {
        val sc = p.sec ?: return
        if (b < sc.startBar || b >= sc.endBar - 1) return
        val g0 = p.cellGain14()
        if (g0 <= 0f) return
        val step = bs / 16.0
        val bb = b - sc.startBar
        val kk = sc.k(b)
        val q = sc.qAt(b)
        val pool = Dark17.pool(q)
        val base = cellBase(sc.pcAt(b), sc.oct)
        val a = if (sc.proc == 4) sc.aug(b) else 0.5f
        val decMul = if (sc.proc == 4) 0.55f + 2.2f * a else 1f
        val bright = if (sc.proc == 4) 0.3f + 0.7f * a else 0.62f
        var fade = if (bb < 2) 0.55f + 0.225f * bb else 1f
        if (sc.fadeOut) {
            val left = sc.endBar - 1 - b
            if (left < 16) fade *= 0.2f + 0.8f * left / 16f
        }
        val vg = (if (sc.two) 0.78f else 1f) * TG[if (sc.timbre < 5) sc.timbre else 0] * g0 * fade
        val tb = p.tomBase()
        val cyc = sc.cell.cyc
        val pan1 = if (sc.two) -0.5f else 0.12f
        val last2 = (bb % sc.stepBars) >= sc.stepBars - 2
        val ph = kk % cyc
        for (s in 0 until 16) {
            val m = bb * 16 + s
            val odd = (s and 1) == 1
            val tt = (t0 + s * step + (if (odd) p.swing * step else 0.0)).toInt()
            val c1 = m % cyc
            val d1 = sc.deg1(c1, kk)
            if (d1 >= 0) {
                val acc = sc.cell.vel[c1] / 112f
                val v = 0.62f * acc * (0.94f + 0.12f * h10(b, s, 41)) * vg
                emit(out, sc, tt, 0, d1, v, pan1, base, pool, decMul, bright, step, tb, 0)
            }
            val d2 = sc.deg2(m, kk)
            if (d2 >= 0) {
                val v = 0.62f * 0.92f * (0.94f + 0.12f * h10(b, s, 42)) * vg
                emit(out, sc, tt, 1, d2, v, 0.5f, base, pool, decMul, bright, step, tb, 0)
            }
            // 合わさって生まれる型：2 つの声が同じ位置で鳴るところだけ、小さく重ねる（フェーズの途中、各歩の最後の 2 小節）
            if (sc.emerge && sc.proc == 0 && sc.pitched && ph != 0 && last2 && d1 >= 0 && d2 >= 0) {
                emit(out, sc, tt, 2, d1, 0.62f * 0.45f * vg, 0f, base, pool, decMul, bright, step, tb, 12)
            }
        }
    }

    /** 1 音。voice 0=左（または中央）1=右 2=合成の型。up は半音の上げ（合成の型は 12。高すぎるなら上げない） */
    private fun emit(
        out: ArrayList<Ev10>, sc: Sec14, tt: Int, voice: Int, deg: Int, vel: Float, pan: Float, base: Int, pool: IntArray,
        decMul: Float, bright: Float, step: Double, tb: Int, up: Int
    ) {
        if (sc.timbre < 5) {
            var note = base + pool[deg % 6] + 12 * (deg / 6)
            if (up > 0) note = if (note + up > 74) note else note + up
            val ty = sc.timbre
            val gate = (step * 2.2 * decMul).toInt()
            out.add(Ev10(tt, Ev10.CELL, ty, vel, pan, mf8(note), TD[ty] * decMul, bright, voice.toFloat(), 0f, 0f, gate, null))
        } else {
            val ki = sc.timbre - 5
            val kind = Cel14.percKind[if (ki in 0..2) ki else 0]
            val nt = when (deg % 3) {
                0 -> 0
                1 -> 7
                else -> 10
            }
            var x1 = 0f
            var x2 = 0.09f
            if (kind == 9) {
                x1 = mf8(tb + 12 + nt)
            } else if (kind == 11) {
                x1 = mf8(tb + 12 + nt)
                x2 = 0.05f
            }
            out.add(Ev10(tt, Ev10.PERC, kind, vel * LVP[if (ki in 0..2) ki else 0] * 1.3f, pan, x1, x2, 0f, 1f, 0f, 0f, 0, null))
        }
    }

    /** 試し聴き：セルを 2 小節（A のマイナー 7 の音の表で）。流れの状態には触れない */
    fun preview(cell: Cell14, timbre: Int, bpm: Int, tonic: Int): Pair<List<Ev10>, Int> {
        val bs = 240.0 / bpm.coerceIn(60, 200) * Dsp.SRD
        val step = bs / 16.0
        val sc = Sec14()
        sc.timbre = timbre.coerceIn(0, 7)
        sc.cell = cell
        val pool = Chord14.POOL[0]
        val pc = ((tonic % 12) + 12) % 12
        val base = cellBase(pc, 0)
        val tb = 53 + (((tonic - 5) % 12) + 12) % 12
        val out = ArrayList<Ev10>()
        for (m in 0 until 32) {
            val d = cell.deg[m % cell.cyc]
            if (d < 0) continue
            val acc = cell.vel[m % cell.cyc] / 112f
            emit(out, sc, (m * step).toInt(), 0, d, 0.62f * acc * (if (sc.timbre < 5) TG[sc.timbre] else 1f), 0f, base, pool, 1f, 0.62f, step, tb, 0)
        }
        out.sortBy { x -> x.t }
        return Pair(out, (bs * 2).toInt())
    }

    fun previewAi(a: AiItem, bpm: Int, tonic: Int): Pair<List<Ev10>, Int>? {
        if (a.type != "cell") return null
        return preview(Cel14.fromAi(a), a.base, bpm, tonic)
    }
}
