package app.tapeibgm

import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

/**
 * v8：ミニマルテクノ専門。トラックの区切りはなく、層（キック・パーカッション・ベース・スタブ・質感）が
 * それぞれのゆっくりした時間で入り、変わり、抜ける 1 本の流れ。
 * 状態は Plan8.step(p)（8 小節＝1 フレーズごと）で (seed, p) だけから決まる。音は作らないので軽く、お気に入りは (seed, フレーズ番号) から作り直す。
 */
object Fl8 {
    const val N = 5
    val ids = arrayOf("micro", "deep", "dub", "clicky", "hood")
    val ja = arrayOf("ミニマル・ハウス", "ディープ・ミニマル", "ダブ・ミニマル", "クリッキー・ミニマル", "ジャッキング・ミニマル")
    val shortJa = arrayOf("ミニマルハウス", "ディープ", "ダブ", "クリッキー", "ジャッキング")
    val bpmLo = intArrayOf(118, 122, 118, 120, 122)
    val bpmHi = intArrayOf(124, 128, 124, 126, 126)
    val swingBase = floatArrayOf(0.11f, 0.02f, 0.05f, 0.03f, 0.07f)
    val stabPresence = floatArrayOf(0.55f, 0.5f, 1.0f, 0.35f, 0.2f)

    // キックの設計 0=タイト 1=ディープ 2=まるい 3=クリッキー の、味ごとの好み
    val kickAff = arrayOf(
        floatArrayOf(0.4f, 0.1f, 0.4f, 0.1f),
        floatArrayOf(0.1f, 0.5f, 0.35f, 0.05f),
        floatArrayOf(0.05f, 0.5f, 0.4f, 0.05f),
        floatArrayOf(0.4f, 0.05f, 0.1f, 0.45f),
        floatArrayOf(0.5f, 0.3f, 0.2f, 0.0f)
    )

    // パーカッションの種類 0=ハット 1=オープンハット 2=リム 3=シェイカー 4=トム 5=クラップ の、味ごとの好み
    val kindAff = arrayOf(
        floatArrayOf(0.25f, 0.10f, 0.25f, 0.20f, 0.10f, 0.10f),
        floatArrayOf(0.15f, 0.25f, 0.10f, 0.10f, 0.30f, 0.10f),
        floatArrayOf(0.15f, 0.25f, 0.25f, 0.05f, 0.10f, 0.20f),
        floatArrayOf(0.20f, 0.05f, 0.30f, 0.25f, 0.10f, 0.10f),
        floatArrayOf(0.20f, 0.20f, 0.05f, 0.10f, 0.15f, 0.30f)
    )

    fun allMask(): Long = (1L shl N) - 1L

    fun has(id: String): Boolean = ids.contains(id)

    fun maskOf(enabled: Set<String>): Long {
        var m = 0L
        for (i in 0 until N) if (enabled.contains(ids[i])) m = m or (1L shl i)
        if (m == 0L) m = allMask()
        return m
    }

    /** 味の重みを名前にする（例「ディープ寄り」） */
    fun nameOf(w: FloatArray): String {
        var d = 0
        for (i in 1 until N) if (w[i] > w[d]) d = i
        return if (w[d] > 0.42f) shortJa[d] + "寄り" else "ミニマル・ミックス"
    }
}

private object Pat8 {
    val CH = arrayOf("x.x.x.x.x.x.x.x.", "..x...x...x...x.", "x.xxx.x.x.xxx.x.", "x.x.x.xgx.x.x.xg")
    val OH = arrayOf("..x...x...x...x.", "......x.......x.", "..x.......x.....", "..x...x.........")
    val RIM = arrayOf("...x..x....x..x.", "..x...x..x......", "x..x..x..x..x...", "....x......x..x.", "x....x....x....x")
    val SHK = arrayOf("g.xgg.xgg.xgg.xg", ".xg.xg.xg.xg.xg.", "xg.gxg.gxg.gxg.g")
    val TOM = arrayOf("..x....x..x.....", "...x.....x..x...", "x.....x...x.....", "..x.....x.....x.")
    val CLP = arrayOf("....x.......x...", "....x.......x..g")
    val STAB = arrayOf("..x.......x.....", "...x......x..x..", ".x.....x....x...")
    val KICK = "X...X...X...X..."
    val BASS = arrayOf(
        arrayOf("..r...r...r...r.", "..r..r..r.r..r..", ".r..r..r.r..r..r"),
        arrayOf(".r.r..r..r.r..r.", "..r..r..r..r..rf", "..rr..r...rr..r."),
        arrayOf("..r...r...r...r.", "..r.....r..f..r.", "..r...r...r..f.."),
        arrayOf(".r..r..r.r...r..", "..r.r...r.r.r...", "..r..r.r..r...r."),
        arrayOf("..r...r...r...r.", ".r.r.r.r.r.r.r.r", "..r...r...r..o..")
    )
    val CHORD = arrayOf(
        intArrayOf(0, 3, 7, 10), intArrayOf(0, 3, 7, 10, 14), intArrayOf(0, 3, 10, 14, 17),
        intArrayOf(0, 5, 7, 10), intArrayOf(0, 3, 7, 14)
    )
}

/** 打楽器 1 本ぶんのパターン（16 ステップ）。startBar から入り、endBar（なければ -1）で抜ける */
class Line8(val kind: Int, val f: Float) {
    val v = IntArray(16)
    val nt = IntArray(16)
    var pan = 0f
    var off = 0f
    var startBar = 0
    var endBar = -1
}

/** 音を鳴らす予定の 1 音。t は曲の頭からのサンプル位置 */
class Ev8(
    val t: Int, val kind: Int, val vel: Float, val pan: Float,
    val x1: Float, val x2: Float, val x3: Float, val x4: Float, val x5: Float,
    val n: Int, val ch: IntArray?
) {
    companion object {
        const val KICK = 0
        const val BASS = 1
        const val HAT = 2
        const val RIM = 3
        const val SHK = 4
        const val TOM = 5
        const val CLP = 6
        const val STAB = 7
    }
}

internal fun mf8(m: Int): Float = (440.0 * 2.0.pow((m - 69) / 12.0)).toFloat()

class Plan8(val seed: Long, mask: Long) {
    private val enabled = ArrayList<Int>()
    var phrase = -1
    var tonic = 9
    var camNum = 8
    val w = FloatArray(Fl8.N)
    private var target = 0
    var bpm = 122f
    var bpmFrom = 122f
    val lines = ArrayList<Line8>()

    // キック
    var kickDesign = 0
    val kickPat = IntArray(16)

    // ベース
    var bassFrom = 8
    val bassV = IntArray(16)
    val bassN = IntArray(16)
    var bassLen = 1
    var bassTop = 800f
    var bassLo = 120f
    var bassCd = 0.12f
    var bassAd = 0.14f
    var dSendB = 0f

    // 低音のお休み（キックとベースだけ抜ける）
    var lowOffFrom = -1
    var lowOffTo = -1
    private var lastReduce = -10

    // スタブ
    var stabOn = false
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

    var tex = 0
    var swing = 0.06f
    val dBeats = 0.75f
    var chg = ""
    private var nudgeReq = false

    // ゆっくりしたゆらぎ（周期は小節）
    private val lfoA = FloatArray(8)
    private val lfoB = FloatArray(8)
    private val lfoP = FloatArray(8)
    private val lfoQ = FloatArray(8)

    init {
        for (i in 0 until Fl8.N) if ((mask and (1L shl i)) != 0L) enabled.add(i)
        if (enabled.isEmpty()) for (i in 0 until Fl8.N) enabled.add(i)
        val r = Random(StreamGen.mix(seed xor 0x8F10L, 0))
        for (k in 0 until 8) {
            lfoA[k] = 24f + r.nextFloat() * 70f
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

    private fun pickFlavour(r: Random, avoid: Int): Int {
        val ps = FloatArray(Fl8.N)
        val wt = floatArrayOf(0.27f, 0.28f, 0.2f, 0.2f, 0.05f)
        for (i in enabled) ps[i] = wt[i]
        if (enabled.size > 1 && avoid >= 0) ps[avoid] = 0f
        return weighted(r, ps)
    }

    private fun normW() {
        var s = 0f
        for (i in 0 until Fl8.N) s += w[i]
        if (s <= 0f) {
            w[enabled[0]] = 1f
            return
        }
        for (i in 0 until Fl8.N) w[i] /= s
    }

    private fun mix(r: Random, tab: Array<FloatArray>): FloatArray {
        val n = tab[0].size
        val ps = FloatArray(n)
        for (f in 0 until Fl8.N) for (k in 0 until n) ps[k] += w[f] * tab[f][k]
        return ps
    }

    private fun flavourSample(r: Random): Int = weighted(r, w)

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

    private fun kickFreqs(): FloatArray {
        val f1 = mf8(28 + (((tonic - 4) % 12) + 12) % 12)
        return when (kickDesign) {
            0 -> floatArrayOf(160f, f1, 0.20f, 0.016f, 0f)
            1 -> floatArrayOf(110f, f1, 0.30f, 0.028f, 0f)
            2 -> floatArrayOf(90f, f1, 0.26f, 0.040f, 0f)
            else -> floatArrayOf(220f, f1 + 4f, 0.16f, 0.010f, 35f)
        }
    }

    /** キックの音の設計（f0, f1, 減衰, ピッチの時定数, クリック） */
    fun kickParams(): FloatArray = kickFreqs()

    fun bassMidi(): Int = 40 + (((tonic - 4) % 12) + 12) % 12

    private fun tomMidi(): Int = 53 + (((tonic - 5) % 12) + 12) % 12

    fun tomBase(): Int = tomMidi()

    private fun newLine(r: Random, bar0: Int, avoidKinds: BooleanArray?): Line8 {
        val ps = mix(r, Fl8.kindAff)
        if (avoidKinds != null) for (k in 0 until 6) if (avoidKinds[k]) ps[k] *= 0.15f
        val kind = weighted(r, ps)
        val ln = Line8(kind, 1400f + r.nextFloat() * 1000f)
        val pat = when (kind) {
            0 -> Pat8.CH[r.nextInt(Pat8.CH.size)]
            1 -> Pat8.OH[r.nextInt(Pat8.OH.size)]
            2 -> Pat8.RIM[r.nextInt(Pat8.RIM.size)]
            3 -> Pat8.SHK[r.nextInt(Pat8.SHK.size)]
            4 -> Pat8.TOM[r.nextInt(Pat8.TOM.size)]
            else -> Pat8.CLP[r.nextInt(Pat8.CLP.size)]
        }
        parse(pat, ln.v)
        val nts = intArrayOf(0, 7, 12)
        for (i in 0 until 16) ln.nt[i] = nts[r.nextInt(3)]
        ln.pan = (r.nextFloat() - 0.5f) * 1.0f
        ln.off = (r.nextFloat() - 0.5f) * 0.2f
        ln.startBar = bar0
        return ln
    }

    private fun activeCount(): Int {
        var n = 0
        for (l in lines) if (l.endBar < 0) n++
        return n
    }

    private fun kindsInUse(): BooleanArray {
        val a = BooleanArray(6)
        for (l in lines) if (l.endBar < 0) a[l.kind] = true
        return a
    }

    private fun newBass(r: Random, bar0: Int) {
        val f = flavourSample(r)
        val set = Pat8.BASS[f]
        val s = set[r.nextInt(set.size)]
        for (i in 0 until 16) {
            val c = if (i < s.length) s[i] else '.'
            bassV[i] = if (c == '.') 0 else 100
            bassN[i] = when (c) {
                'f' -> 7
                'o' -> 12
                'b' -> 10
                else -> 0
            }
        }
        val tops = floatArrayOf(900f, 700f, 500f, 1100f, 1000f)
        var top = 0f
        for (i in 0 until Fl8.N) top += w[i] * tops[i]
        bassTop = top * (0.85f + r.nextFloat() * 0.3f)
        bassLen = if (r.nextInt(3) == 0) 2 else 1
        bassAd = 0.09f + r.nextFloat() * 0.11f
        bassCd = 0.08f + r.nextFloat() * 0.12f
        dSendB = if (r.nextInt(4) == 0) 0.08f else 0f
        bassFrom = bar0
    }

    private fun newKick(r: Random) {
        kickDesign = weighted(r, mix(r, Fl8.kickAff))
    }

    private fun newStab(r: Random, bar0: Int, forceOn: Boolean) {
        var pres = 0f
        for (i in 0 until Fl8.N) pres += w[i] * Fl8.stabPresence[i]
        val on = forceOn || r.nextFloat() < pres
        stabOn = on
        stabFrom = bar0
        val iv = Pat8.CHORD[r.nextInt(Pat8.CHORD.size)]
        val rt = 48 + tonic
        stabChord = IntArray(iv.size)
        for (k in iv.indices) {
            var n = rt + 12 + iv[k]
            while (n > 74) n -= 12
            stabChord[k] = n
        }
        stabShift = 0
        rebuildStab()
        if (r.nextInt(5) < 2) {
            val cs = intArrayOf(3, 5, 7)
            stabCyc = cs[r.nextInt(3)]
            stabPh = r.nextInt(2 * stabCyc)
            parse("", stabV)
        } else {
            stabCyc = 0
            parse(Pat8.STAB[r.nextInt(Pat8.STAB.size)], stabV)
        }
        stabTop = 1400f + r.nextFloat() * 1200f
        stabDec = 0.14f + r.nextFloat() * 0.2f
        stabFd = 0.08f + r.nextFloat() * 0.12f
        stabQ = 0.35f + r.nextFloat() * 0.3f
        stabSend = 0.12f + 0.25f * w[2]
        stabPan = (r.nextFloat() - 0.5f) * 0.5f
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

    private fun initState(r: Random) {
        target = pickFlavour(r, -1)
        for (i in enabled) w[i] = 0.4f / enabled.size
        w[target] += 0.6f
        normW()
        val lo = Fl8.bpmLo[target]
        val hi = Fl8.bpmHi[target]
        bpm = lo + r.nextFloat() * (hi - lo)
        bpmFrom = bpm
        camNum = 1 + r.nextInt(12)
        tonic = Camelot.tonicOf(camNum, true)
        newKick(r)
        parse(Pat8.KICK, kickPat)
        newBass(r, 8)
        lines.clear()
        val l0 = newLine(r, 0, null)
        lines.add(l0)
        val l1 = newLine(r, 8, kindsInUse().also { it[l0.kind] = true })
        lines.add(l1)
        val l2 = newLine(r, 16 + 8 * r.nextInt(2), kindsInUse())
        lines.add(l2)
        newStab(r, 32, false)
        if (stabOn) stabFrom = 24 + 8 * r.nextInt(3)
        pickTex(r)
        swing = 0.06f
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

    private fun mutPat(v: IntArray, nt: IntArray?, r: Random, op: Int, avoid4: Boolean) {
        val nts = intArrayOf(0, 7, 12)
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
                if (v[j] == 0 && countHits(v) < 9 && !(avoid4 && j % 4 == 0)) {
                    v[j] = 45 + r.nextInt(35)
                    if (nt != null) nt[j] = nts[r.nextInt(3)]
                }
            }
            2 -> {
                if (countHits(v) > 2) {
                    val i = hitIdx(v, r)
                    if (i >= 0) v[i] = 0
                }
            }
            3 -> {
                val i = hitIdx(v, r)
                if (i >= 0) v[i] = if (r.nextBoolean()) 100 else 55
            }
            4 -> {
                val i = hitIdx(v, r)
                if (i >= 0 && nt != null) nt[i] = nts[r.nextInt(3)]
            }
            else -> {
                // ときどきパターンを 1 ステップ回す
                val d = if (r.nextBoolean()) 1 else 15
                val tmp = IntArray(16)
                val tn = IntArray(16)
                for (i in 0 until 16) {
                    tmp[(i + d) % 16] = v[i]
                    if (nt != null) tn[(i + d) % 16] = nt[i]
                }
                for (i in 0 until 16) {
                    if (!(avoid4 && tmp[i] > 0 && i % 4 == 0)) {
                        v[i] = tmp[i]
                        if (nt != null) nt[i] = tn[i]
                    }
                }
            }
        }
    }

    private fun mutate(r: Random) {
        val act = ArrayList<Line8>()
        for (l in lines) if (l.endBar < 0) act.add(l)
        val e = r.nextInt(act.size + 2)
        var op = r.nextInt(6)
        if (op == 5 && r.nextInt(3) != 0) op = 0
        if (e < act.size) {
            mutPat(act[e].v, act[e].nt, r, op, false)
            chg = "パーカッション変化"
        } else if (e == act.size) {
            mutPat(bassV, bassN, r, op, true)
            chg = "ベース変化"
        } else if (stabOn) {
            if (op == 4 && r.nextInt(3) == 0) {
                val sh = intArrayOf(0, 2, 5, -2, -5)
                stabShift = sh[r.nextInt(sh.size)]
                rebuildStab()
            } else if (stabCyc > 0) {
                stabPh = (stabPh + 1) % (2 * stabCyc)
            } else {
                mutPat(stabV, null, r, if (op == 4) 0 else op, false)
            }
            chg = "スタブ変化"
        }
    }

    private fun churn(r: Random, bar0: Int) {
        val n = activeCount()
        val x = r.nextFloat()
        if (n < 4 && (n <= 2 || x < 0.4f)) {
            lines.add(newLine(r, bar0, kindsInUse()))
            chg = "パーカッション追加"
            return
        }
        if (n > 2 && x > 0.7f) {
            val c = ArrayList<Line8>()
            for (l in lines) if (l.endBar < 0) c.add(l)
            val old = c[r.nextInt(c.size)]
            old.endBar = bar0 + 8 * (1 + r.nextInt(2))
            chg = "パーカッション抜け"
            return
        }
        val c = ArrayList<Line8>()
        for (l in lines) if (l.endBar < 0) c.add(l)
        val old = c[r.nextInt(c.size)]
        val av = kindsInUse()
        av[old.kind] = true
        lines.add(newLine(r, bar0, av))
        old.endBar = bar0 + 8
        chg = "パーカッション入れ替え中"
    }

    private fun step(p: Int) {
        phrase = p
        chg = ""
        val r = Random(StreamGen.mix(seed xor 0x8D44L, p))
        if (p == 0) {
            initState(r)
            return
        }
        val bar0 = 8 * p
        val heavy = nudgeReq
        nudgeReq = false

        // テンポはごくゆっくり
        bpmFrom = bpm
        var tb = 0f
        for (i in 0 until Fl8.N) tb += w[i] * (Fl8.bpmLo[i] + Fl8.bpmHi[i]) * 0.5f
        bpm += (r.nextFloat() - 0.5f) * 0.6f + (tb - bpm) * 0.04f
        if (bpm < 118f) bpm = 118f
        if (bpm > 128f) bpm = 128f

        // 味の重みはゆっくり移る
        if (p % 6 == 0 || heavy) target = pickFlavour(r, target)
        for (i in 0 until Fl8.N) {
            val goal = if (i == target) 1f else 0f
            w[i] += (goal - w[i]) * (if (heavy) 0.3f else 0.1f)
            if (!enabled.contains(i)) w[i] = 0f
        }
        normW()
        var sw = 0f
        for (i in 0 until Fl8.N) sw += w[i] * Fl8.swingBase[i]
        swing = sw

        // 小さな変化（8 小節ごとに 1 つ。⏭ では 3 つ）
        val nm = if (heavy) 3 else 1
        for (k in 0 until nm) if (heavy || r.nextFloat() < 0.8f) mutate(r)

        // パーカッションの出入り・入れ替え（16 小節の区切り）
        if (heavy || (p % 2 == 0 && r.nextFloat() < 0.3f)) churn(r, bar0)

        // ベース（と、ときどきキックとキー）の入れ替え（32 小節の区切り）
        var keyMoved = false
        if (heavy || (p % 4 == 0 && r.nextFloat() < 0.3f)) {
            newBass(r, bar0)
            chg = "ベース入れ替え中"
            if (r.nextInt(4) == 0) newKick(r)
            if (r.nextFloat() < (if (heavy) 0.5f else 0.35f)) {
                moveKey(r)
                keyMoved = true
                chg = "ベース入れ替え中 · キー移動"
            }
        }
        if (keyMoved) {
            newStab(r, bar0, stabOn)
        } else if ((heavy && r.nextBoolean()) || (p % 4 == 2 && r.nextFloat() < 0.3f)) {
            newStab(r, bar0, false)
            chg = if (stabOn) "スタブ入れ替え中" else "スタブ抜け"
        }

        // キックとベースだけが抜ける時間（パーカッションとスタブは続く）
        if (bar0 >= lowOffTo && p - lastReduce >= 6 && p % 2 == 0 && r.nextFloat() < 0.12f) {
            lowOffFrom = bar0
            lowOffTo = bar0 + 8 * (1 + r.nextInt(2))
            lastReduce = p
            chg = "キックとベースお休み"
        }
        if (p % 4 == 3 && r.nextFloat() < 0.2f) pickTex(r)

        var i = lines.size - 1
        while (i >= 0) {
            val e = lines[i].endBar
            if (e in 0..bar0) lines.removeAt(i)
            i--
        }
    }

    // ---- 小節ごとの層の状態 ----
    private fun lowOff(b: Int): Boolean = b >= lowOffFrom && b < lowOffTo

    fun kickOn(b: Int): Boolean = !lowOff(b)

    fun bassOn(b: Int): Boolean = b >= bassFrom && !lowOff(b)

    fun lineOn(l: Line8, b: Int): Boolean = b >= l.startBar && (l.endBar < 0 || b < l.endBar)

    fun lineGain(l: Line8, b: Int): Float {
        var g = 1f
        if (b < l.startBar + 4) g = (b - l.startBar + 1) / 4f
        if (l.endBar >= 0) {
            val o = (l.endBar - b) / 4f
            if (o < g) g = o
        }
        if (g < 0.2f) g = 0.2f
        return if (g > 1f) 1f else g
    }

    fun stabActive(b: Int): Boolean = stabOn && b >= stabFrom

    fun stabGain(b: Int): Float {
        val g = (b - stabFrom + 1) / 4f
        return if (g > 1f) 1f else if (g < 0.25f) 0.25f else g
    }

    fun stabHit(b: Int, s: Int): Boolean =
        if (stabCyc > 0) (b * 16 + s + stabPh) % (2 * stabCyc) == 0 else stabV[s] > 0

    fun stabVel(b: Int, s: Int): Float = if (stabCyc > 0) 0.8f else stabV[s] / 127f
}

object Gen8 {
    private val EK = intArrayOf(Ev8.HAT, Ev8.HAT, Ev8.RIM, Ev8.SHK, Ev8.TOM, Ev8.CLP)
    private val LV = floatArrayOf(0.20f, 0.20f, 0.34f, 0.16f, 0.34f, 0.26f)

    /** 小節 b の演奏データを作る（bs は 1 小節のサンプル数） */
    fun bar(p: Plan8, b: Int, t0: Int, bs: Double, out: ArrayList<Ev8>) {
        p.advanceTo(b / 8)
        val step = bs / 16.0
        val kOn = p.kickOn(b)
        val bOn = p.bassOn(b)
        val sOn = p.stabActive(b)
        val kp = p.kickParams()
        val bm = p.bassMidi()
        val tb = p.tomBase()
        for (s in 0 until 16) {
            val pos = b + s / 16f
            val sw = if ((s and 1) == 1) p.swing * step else 0.0
            val base = t0 + s * step + sw
            if (kOn && p.kickPat[s] > 0) {
                out.add(Ev8(base.toInt(), Ev8.KICK, 0.9f, 0f, kp[0], kp[1], kp[2], kp[3], kp[4], 0, null))
            }
            if (bOn && p.bassV[s] > 0) {
                val tt = (base + 0.01 * step).toInt()
                val len = (step * p.bassLen * 0.9).toInt()
                out.add(
                    Ev8(
                        tt, Ev8.BASS, p.bassV[s] / 127f * 0.9f, 0f, mf8(bm + p.bassN[s]), p.bassAd,
                        p.bassTop * (1f + 0.4f * p.au(1, pos)), p.bassCd * (1f + 0.35f * p.au(2, pos)), p.bassLo, len, null
                    )
                )
            }
            for (ln in p.lines) {
                val v = ln.v[s]
                if (v == 0 || !p.lineOn(ln, b)) continue
                val tt = (base + (ln.off + 0.05f * p.au(7, pos)).toDouble() * step).toInt()
                var pan = ln.pan + 0.2f * p.au(6, pos)
                if (pan > 0.9f) pan = 0.9f
                if (pan < -0.9f) pan = -0.9f
                val vel = v / 127f * LV[ln.kind] * p.lineGain(ln, b)
                var x1 = 0f
                var x2 = 0.05f
                when (ln.kind) {
                    0 -> x2 = 0.032f + 0.010f * p.au(0, pos)
                    1 -> x2 = 0.19f + 0.13f * p.au(0, pos)
                    2 -> {
                        x1 = ln.f
                        x2 = 0.022f
                    }
                    3 -> x2 = 0.05f
                    4 -> {
                        x1 = mf8(tb + ln.nt[s])
                        x2 = 0.11f
                    }
                    else -> x2 = 0.1f
                }
                out.add(Ev8(tt, EK[ln.kind], vel, pan, x1, x2, 0f, 0f, 0f, 0, null))
            }
            if (sOn && p.stabHit(b, s)) {
                val tt = (base + 0.02 * step).toInt()
                var q = p.stabQ + 0.15f * p.au(4, pos)
                if (q < 0.3f) q = 0.3f
                var pan = p.stabPan + 0.15f * p.au(6, pos)
                if (pan > 0.8f) pan = 0.8f
                if (pan < -0.8f) pan = -0.8f
                out.add(
                    Ev8(
                        tt, Ev8.STAB, p.stabVel(b, s) * 0.5f * p.stabGain(b), pan,
                        p.stabTop * (1f + 0.35f * p.au(3, pos)), p.stabDec, p.stabFd, q, p.stabMin, 0, p.stabCur
                    )
                )
            }
        }
    }
}

private val ROW_NAMES = arrayOf("HAT", "OPEN", "RIM", "SHAKE", "TOM", "CLAP")

fun layersJa(p: Plan8, b: Int): String {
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

fun nowPlaying8(
    seed: Long, mask: Long, p: Plan8, bar: Int, stepPos: Float, playing: Boolean, bands: FloatArray, bpm: Int, chg: String
): NowPlaying {
    val key = Theory.noteName(p.tonic, Theory.useFlats(p.tonic, true)) + "m"
    val names = ArrayList<String>()
    val rows = ArrayList<IntArray>()
    val act = ArrayList<Boolean>()
    names.add("KICK")
    rows.add(p.kickPat)
    act.add(p.kickOn(bar))
    names.add("BASS")
    rows.add(p.bassV)
    act.add(p.bassOn(bar))
    for (l in p.lines) {
        if (!p.lineOn(l, bar)) continue
        names.add(ROW_NAMES[l.kind])
        rows.add(l.v)
        act.add(true)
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
    val flav = Fl8.nameOf(p.w)
    val lay = layersJa(p, bar)
    return NowPlaying(
        playing = playing,
        title = "$flav · $key",
        seed = seed,
        ver = 8,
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

object Stream8 {
    /** 再生前の表示用（フレーズ seg の頭） */
    fun preview(seed: Long, seg: Int, mask: Long): NowPlaying {
        val p = Plan8(seed, mask)
        p.advanceTo(seg)
        return nowPlaying8(seed, mask, p, seg * 8, 0f, false, FloatArray(24), Math.round(p.bpm), "")
    }
}
