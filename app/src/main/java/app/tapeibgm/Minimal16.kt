package app.tapeibgm

import kotlin.math.PI
import kotlin.math.cos
import kotlin.random.Random

/**
 * v16：ミニマルテクノ first。グルーヴ（キック・ハット・パーカッション・ベース）はいつもあり、
 * ミニマル・ミュージックの技法（Reich のフェーズ・パルス、Glass の加法、Riley のモジュール、Frahm の積み上げ、
 * Basic Channel のダブ、Villalobos のマイクロ、Hood の転がり、ビート置き換え）を「テクノの編曲」として使う。
 * 実際の曲のメロディ・和音進行・リズムは写さない（中身は seed からの自前の素材）。
 * 0〜9 がテクノのレシピ。10〜21 は v15 のレシピ（インタールード。まれに 16〜32 小節だけ。初期はオフ）。
 * 乱数は場面を作るとき（Plan10.newSection14）だけ引く。
 */
object Rec16 {
    const val NT = 10
    const val N = 22

    private val enT = arrayOf(
        "PHASE STAB", "PULSE TECHNO", "ADDITIVE TECHNO", "MODULE TECHNO", "ARP BUILD",
        "DUB TECHNO", "CLICK / MICRO", "ROLLING", "ACID MINIMAL", "BEAT SUBSTITUTION"
    )
    private val aftT = arrayOf(
        "Reich / Mills", "Reich", "Glass", "Riley", "Frahm / Hopkins",
        "Basic Channel", "Villalobos / Perlon", "Hood / Mills", "", "Reich"
    )
    private val jaT = arrayOf(
        "フェーズ・スタブ", "パルス・テクノ", "足していくテクノ", "モジュール・テクノ", "アルペジオの積み上げ",
        "ダブ・テクノ", "クリック／マイクロ", "ローリング", "アシッド・ミニマル", "ビート置き換え"
    )

    val en: Array<String> = Array(N) { if (it < NT) enT[it] else "INTERLUDE " + Rec15.en[it - NT] }
    val aft: Array<String> = Array(N) { if (it < NT) aftT[it] else Rec15.aft[it - NT] }
    val ja: Array<String> = Array(N) { if (it < NT) jaT[it] else "インタールード " + Rec15.ja[it - NT] }

    fun label(i: Int): String {
        val k = if (i in 0 until N) i else 0
        return en[k] + (if (aft[k].isNotEmpty()) " · after " + aft[k] else "")
    }

    /** ムード（1=集中 2=ノリ 3=チル 4=ディープ 5=おやすみ）ごとの、テクノのレシピ 10 個の選びの重み */
    fun tab(mood: Int): FloatArray = when (mood) {
        1 -> floatArrayOf(1.0f, 0.8f, 1.0f, 1.0f, 0.9f, 0.7f, 1.0f, 1.2f, 0.5f, 0.9f)
        2 -> floatArrayOf(1.2f, 0.7f, 0.9f, 0.9f, 0.7f, 0.5f, 1.2f, 1.3f, 1.2f, 1.1f)
        3 -> floatArrayOf(0.8f, 1.0f, 0.7f, 0.8f, 1.2f, 1.3f, 0.7f, 0.6f, 0.5f, 0.6f)
        4 -> floatArrayOf(0.7f, 1.0f, 0.6f, 0.6f, 1.0f, 1.6f, 0.6f, 1.0f, 0.6f, 0.5f)
        else -> floatArrayOf(0.3f, 1.1f, 0.3f, 0.3f, 1.2f, 1.5f, 0.3f, 0.5f, 0.1f, 0.2f)
    }
}

/** テクノの和音：1 つの和音か 2 和音の振り子（根音の半音の数, 質）。質 0=m7 1=maj7 2=7sus 3=7 4=m6。短調・sus・旋法 */
object Pend16 {
    val L = arrayOf(
        intArrayOf(0, 0, 10, 2), intArrayOf(0, 0, 5, 2), intArrayOf(0, 4, 10, 2),
        intArrayOf(0, 0, 8, 1), intArrayOf(0, 0, 3, 1), intArrayOf(0, 0, 7, 0), intArrayOf(0, 2, 5, 2)
    )
    val ONE = intArrayOf(0, 2, 0, 4)

    /** 3〜4 和音のゆっくりしたループ（PULSE・DUB）に使う Loop15.L の番号 */
    val SLOW = intArrayOf(0, 1, 2, 3, 4, 9)
}

object R16 {
    const val STAB = 30
    const val PULSE = 31
    const val RIFF = 32
    const val MODV = 33
    const val ARP = 34
    const val DUB = 35
    const val ACID = 36
    const val HOOK = 37
    const val AIR = 38
    const val TOMS = 39
    const val RIDE = 40
}

/** テクノのレシピ 1 場面ぶんの状態。作ったあとは変わらない（Sec16.make が作る） */
class Sec16(val rec: Int) {
    var len = 48

    /** 場面の中の小節で [brkFrom, brkTo) は、ドラムなしのブレイクダウン（なし＝-1） */
    var brkFrom = -1
    var brkTo = -1

    /** 場面の頭と終わりの「フィルターのなじませ」の小節数（0 なら 1 小節のドロップ） */
    var blend = 0
    var stepBars = 4
    var stabMul = 0f
    var percMul = 1f
    var p2From = 0
    var sweep = 32f
    var pat = IntArray(16)
    var dubPat = IntArray(16)
    var seq = IntArray(12) { -1 }
    var mods: Array<IntArray> = Array(1) { IntArray(16) { -1 } }
    var modAt: Array<IntArray> = Array(3) { IntArray(1) }
    var figs: Array<IntArray> = Array(2) { IntArray(7) }
    var kitRank = IntArray(16) { it }
    var hook = IntArray(6)
    var hookTy = 15

    fun inBreak(rb: Int): Boolean = brkFrom >= 0 && rb >= brkFrom && rb < brkTo

    private fun frac(rb: Int): Float = if (len < 1) 0f else rb.toFloat() / len

    /** BEAT SUBSTITUTION：いま鳴らしてよいステップの数（まばら→いっぱい→少し減る） */
    fun kitCount(rb: Int): Int {
        val f = frac(rb)
        val tri = if (f < 0.65f) f / 0.65f else 1f - (f - 0.65f) / 0.35f * 0.55f
        val n = (2f + 14f * tri).toInt()
        return if (n < 2) 2 else if (n > 16) 16 else n
    }

    fun kitOn(rb: Int, s: Int): Boolean = rec != 9 || kitRank[s and 15] < kitCount(rb)

    fun kitStage(rb: Int): Int {
        val n = kitCount(rb)
        return if (n < 6) 0 else if (n < 12) 1 else 2
    }

    fun bassMulAt(rb: Int): Float = if (rec == 9 && frac(rb) < 0.2f) 0f else 1f

    fun stabMulAt(rb: Int): Float =
        if (rec == 9) (if (frac(rb) < 0.4f) 0f else if (frac(rb) > 0.9f) 0.5f else 1f) else stabMul

    companion object {
        private val STABS = arrayOf(
            intArrayOf(0, 3, 6, 10, 12), intArrayOf(0, 3, 7, 10), intArrayOf(2, 5, 8, 11, 14),
            intArrayOf(1, 4, 7, 11), intArrayOf(0, 2, 6, 10, 13), intArrayOf(0, 3, 6, 9, 12)
        )
        private val DUBS = arrayOf(intArrayOf(3, 10), intArrayOf(6, 11), intArrayOf(2, 9), intArrayOf(4, 7, 12))
        private val HOOKPOS = intArrayOf(0, 6, 10, 16, 22, 28)

        /** テクノのレシピの場面を作る。len は小節数（8 の倍数）。melAllowed は「主旋律」の設定（主旋律＝控えめなフック） */
        fun make(
            rec: Int, mood: Int, len: Int, r: Random, startBar: Int, keyPc: Int,
            melAllowed: Boolean, melTy: Int, modItem: AiItem?
        ): Sec15 {
            val s = Sec15()
            s.rec = 12
            s.rec16 = rec
            s.startBar = startBar
            s.len = len
            s.keyPc = keyPc
            s.melTy = melTy
            s.drum = 2
            for (k in 0 until 4) {
                s.swP[k] = 2f + r.nextInt(7)
                s.swPh[k] = r.nextFloat()
            }
            val t = Sec16(rec)
            t.len = len
            s.t16 = t
            t.stepBars = if (mood == 2) 4 else if (r.nextBoolean()) 4 else 8
            val st = if (mood == 1) 16 else 8

            // ドラムなしのブレイクダウン：8 か 16 小節。場面に 1 回まで・毎回ではない。前後に 16 小節以上のグルーヴを残す
            if (len >= 48 && rec != 9 && r.nextFloat() < (if (mood == 5) 0.2f else 0.45f)) {
                val bl = if (r.nextBoolean()) 8 else 16
                val lo = ((len * 4 / 10) / 8) * 8
                val hi = len - 16 - bl
                if (hi >= lo) {
                    val from = lo + 8 * r.nextInt((hi - lo) / 8 + 1)
                    t.brkFrom = from
                    t.brkTo = from + bl
                }
            }
            // 場面のつなぎ：1 小節のドロップ（blend=0）か、4〜8 小節のフィルターのなじませ
            t.blend = if (len >= 32) (if (r.nextBoolean()) 0 else if (r.nextBoolean()) 4 else 8) else 0
            t.sweep = 24f + 8 * r.nextInt(4)

            // 素材
            val pi = r.nextInt(STABS.size)
            for (x in STABS[pi]) t.pat[x] = if (x == STABS[pi][0]) 2 else 1
            val di = r.nextInt(DUBS.size)
            for (x in DUBS[di]) t.dubPat[x] = 1
            val hits = 5 + r.nextInt(2)
            var placed = 0
            while (placed < hits) {
                val x = r.nextInt(12)
                if (t.seq[x] < 0) {
                    t.seq[x] = r.nextInt(3)
                    placed++
                }
            }
            t.figs = Array(2) { Sec15.genFig(r, 0).copyOf(7) }
            val rk = IntArray(16) { it }
            for (i in 15 downTo 1) {
                val j = r.nextInt(i + 1)
                val tmp = rk[i]
                rk[i] = rk[j]
                rk[j] = tmp
            }
            t.kitRank = rk

            // モジュール（MODULE TECHNO・ACID MINIMAL の過程）
            var mn = len / 5
            if (mn < 6) mn = 6
            if (mn > 14) mn = 14
            if (rec == 8) mn = len / t.stepBars + 2
            var gm: Array<IntArray>? = null
            if (modItem != null && rec == 3) {
                val ms = modItem.steps
                if (ms != null && ms.size >= 6) {
                    gm = Array(minOf(ms.size, 16)) { i ->
                        IntArray(16) { k -> if (k < ms[i].size) ms[i][k].coerceIn(-1, 5) else -1 }
                    }
                    s.modNum = modItem.num
                }
            }
            t.mods = gm ?: Sec15.genModules(r, mn)
            val rr = arrayOf(intArrayOf(4, 4, 6, 8), intArrayOf(6, 8, 8, 10), intArrayOf(8, 10, 12, 9))
            val ml = t.mods.size
            t.modAt = Array(3) { v ->
                val a = IntArray(len + 1)
                var idx = 0
                var left = 0
                for (b in 0..len) {
                    if (left <= 0) {
                        left = rr[v][r.nextInt(4)]
                        if (mood == 1) left = left * 3 / 2
                        if (b > 0 && idx < ml - 1) idx++
                    }
                    a[b] = idx
                    left--
                }
                a
            }

            // フック（主旋律の設定がオンのとき、ごくまれに短い反復）
            val pm = if (mood == 5) 0.2f else if (mood == 1) 0.4f else 0.55f
            val hookOn = melAllowed && r.nextFloat() < pm
            val ni = 3 + r.nextInt(3)
            val hp = IntArray(2 * ni)
            var dg = r.nextInt(3)
            for (i in 0 until ni) {
                hp[2 * i] = HOOKPOS[i]
                hp[2 * i + 1] = dg
                dg = (dg + (if (r.nextBoolean()) 1 else -1)).coerceIn(0, 5)
            }
            t.hook = hp
            t.hookTy = intArrayOf(15, 1, 2, 3)[melTy.coerceIn(0, 3)]

            // 層：16〜32 小節ごとに 1 つ入る
            val tr = s.tracks
            fun add(role: Int, ty: Int, slot: Int, from: Int, oct: Int, lvl: Float, pan: Float, aux: Int) {
                if (from >= len - 4) return
                tr.add(Trk15(role, ty, slot, from, len, oct, lvl, pan, aux))
            }
            when (rec) {
                0 -> {
                    t.stabMul = 0f
                    t.p2From = st
                    add(R16.STAB, 14, 18, 0, 0, 1f, -0.5f, 0)
                    add(R16.STAB, 14, 19, st, 0, 0.9f, 0.5f, 1)
                }
                1 -> {
                    t.stabMul = 0.4f
                    add(R16.PULSE, 2, 22, 0, 0, 1f, -0.2f, 0)
                    add(R16.PULSE, 4, 19, st, 12, 0.7f, 0.3f, 2)
                    add(R16.AIR, 5, 20, 2 * st, 0, 0.6f, 0f, 0)
                }
                2 -> {
                    t.stabMul = 0.3f
                    add(R16.RIFF, 2, 18, 0, 0, 1f, -0.25f, 0)
                    add(R16.RIFF, 14, 19, 2 * st, 12, 0.6f, 0.3f, 1)
                }
                3 -> {
                    t.stabMul = 0.3f
                    add(R16.MODV, 4, 18, 0, 0, 1f, -0.4f, 0)
                    add(R16.MODV, 6, 19, st, 0, 0.9f, 0.4f, 1)
                    add(R16.MODV, 15, 20, 2 * st, 12, 0.8f, 0f, 2)
                }
                4 -> {
                    t.stabMul = 0.3f
                    add(R16.ARP, 13, 18, 0, 0, 1f, -0.2f, 0)
                    add(R16.ARP, 7, 19, (len * 35 / 100 / 8) * 8, 12, 0.7f, 0.4f, 1)
                    add(R16.AIR, 5, 22, (len * 15 / 100 / 8) * 8, -12, 0.7f, 0f, 0)
                    add(R16.PULSE, 2, 20, (len * 55 / 100 / 8) * 8, 0, 0.5f, 0.2f, 2)
                }
                5 -> {
                    t.stabMul = 0f
                    add(R16.DUB, 17, 18, 0, 0, 1f, 0f, 0)
                    add(R16.AIR, 5, 22, 2 * st, -12, 0.5f, 0f, 0)
                }
                6 -> {
                    t.stabMul = 0.3f
                    t.percMul = 1.1f
                    add(R16.TOMS, 18, 19, 0, 0, 1f, -0.4f, 0)
                    add(R16.TOMS, 18, 20, st, 0, 0.9f, 0.4f, 1)
                }
                7 -> {
                    t.stabMul = 0.5f
                    add(R16.RIDE, 19, 18, 0, 0, 1f, 0.3f, 0)
                    add(R16.TOMS, 18, 19, st, 0, 0.9f, -0.3f, 2)
                }
                8 -> {
                    t.stabMul = 0.4f
                    add(R16.ACID, 16, 18, 0, -12, 1f, 0f, 0)
                    add(R16.AIR, 5, 22, 2 * st, 0, 0.5f, 0f, 0)
                }
                else -> {
                    t.stabMul = 1f
                    add(R16.AIR, 5, 22, 0, -12, 0.45f, 0f, 0)
                }
            }
            if (mood == 5) while (tr.size > 3) tr.removeAt(tr.size - 1)
            if (t.brkFrom >= 0) tr.add(Trk15(R16.AIR, 5, 22, t.brkFrom, t.brkTo, 0, 1f, 0f, 1))
            if (hookOn) {
                val from = maxOf(8, ((len * 3 / 10) / 8) * 8)
                val stay = 8 * (2 + r.nextInt(3))
                val to = minOf(from + stay, len - 8)
                if (to - from >= 16) {
                    tr.add(Trk15(R16.HOOK, t.hookTy, 21, from, to, 12, 1f, 0.15f, 0))
                    s.melOn = true
                }
            }
            return s
        }
    }
}

/** テクノのレシピの演奏データ（小節ごと）。グルーヴ（キック・ハット・ベース）は Gen10 の層が鳴らし、ここは「レシピの声」だけ */
object Gen16 {
    private val SH16 = intArrayOf(0, 2, 4, 5, 4, 2, 0, 1, 3, 4, 5, 4, 3, 1, 2, 3)
    private val PU = intArrayOf(0, 2, 1, 2)

    /** 音色ごとの音量の合わせ（新しい音色は小さめに作ってあるので持ち上げる） */
    private fun lvOf(ty: Int): Float = when (ty) {
        14 -> 2.0f
        16 -> 1.5f
        17 -> 1.8f
        18 -> 1.4f
        else -> 1f
    }

    private fun decOf(ty: Int): Float = when (ty) {
        1 -> 0.45f
        2 -> 0.14f
        3 -> 0.25f
        4 -> 0.3f
        6 -> 0.18f
        7 -> 0.5f
        13 -> 0.14f
        14 -> 0.12f
        15 -> 0.12f
        16 -> 0.14f
        17 -> 0.3f
        18 -> 0.13f
        else -> 0.2f
    }

    fun swellAt(sc: Sec15, k: Int, pos: Float): Float {
        val kk = k and 3
        val x = pos / sc.swP[kk] + sc.swPh[kk]
        val c = cos(2.0 * PI * x).toFloat()
        return 0.35f + 0.65f * (0.5f - 0.5f * c)
    }

    private fun cutoff(t: Sec16, pos: Float): Float {
        val c = cos(2.0 * PI * pos / t.sweep).toFloat()
        return 0.5f - 0.5f * c
    }

    private fun addCnt(sc: Sec15, rb: Int): Int {
        val nF = 7
        if (rb >= sc.len - 4) return nF
        val x = (rb / 2) % 12
        return if (x <= 6) 1 + x else 13 - x
    }

    private fun evx(out: ArrayList<Ev10>, t: Int, ty: Int, vel: Float, pan: Float, x1: Float, dec: Float, bright: Float, att: Float, slot: Int, gate: Int) {
        out.add(Ev10(t, Ev10.V15, ty, vel * lvOf(ty), pan, x1, dec, bright, att, slot.toFloat(), 0f, gate, null))
    }

    private fun ev(out: ArrayList<Ev10>, t: Int, ty: Int, vel: Float, pan: Float, midi: Int, dec: Float, bright: Float, att: Float, slot: Int, gate: Int) {
        evx(out, t, ty, vel, pan, mf8(midi), dec, bright, att, slot, gate)
    }

    /** ホームの STATUS 用：レシピの進み（例 PHASE 5/16）。ブレイクダウン中は BREAK を足す */
    fun prog(sc: Sec15, rb: Int): String {
        val t = sc.t16 ?: return ""
        if (rb < 0) return ""
        val brk = if (t.inBreak(rb)) " · BREAK" else ""
        val core = when (t.rec) {
            0 -> "PHASE " + (if (rb < t.p2From) 0 else minOf(16, (rb - t.p2From) / t.stepBars)) + "/16"
            1 -> "SWELL " + (100f * swellAt(sc, 0, rb.toFloat())).toInt() + "%"
            2 -> "ADD " + addCnt(sc, rb) + "/7"
            3 -> {
                val v = t.modAt[0]
                "MOD " + (v[if (rb < v.size) rb else v.size - 1] + 1) + "/" + t.mods.size
            }
            4 -> "BUILD " + (100 * rb / (if (sc.len < 1) 1 else sc.len)) + "%"
            5 -> "ECHO 3 STEP"
            7 -> "LOOP " + ((rb / (t.stepBars * 2)) % 12 + 1) + "/12"
            8 -> "CUTOFF " + (100f * cutoff(t, rb.toFloat())).toInt() + "%"
            9 -> "KIT " + t.kitCount(rb) + "/16"
            else -> ""
        }
        return core + brk
    }

    fun bar(p: Plan10, b: Int, t0: Int, bs: Double, out: ArrayList<Ev10>) {
        val sc = p.sec15 ?: return
        val t = sc.t16
        if (t == null || sc.rec16 < 0 || sc.rec16 >= Rec16.NT) {
            Gen15.bar(p, b, t0, bs, out)
            return
        }
        val s14 = p.sec ?: return
        val rb = b - sc.startBar
        if (rb < 0 || rb >= sc.len) return
        val g0 = p.cellGain14()
        if (g0 <= 0f) return
        val step = bs / 16.0
        val pc = s14.pcAt(b)
        val q = s14.qAt(b)
        val sw = p.swing.toDouble()
        // 場面の頭と終わりのフィルターのなじませ（明るさを閉じる・開く）
        var bl = 1f
        if (t.blend > 0) {
            if (rb < t.blend) bl = 0.25f + 0.75f * (rb + 1f) / t.blend
            val left = sc.len - 1 - rb
            if (left < t.blend) {
                val x = 0.3f + 0.7f * left / t.blend
                if (x < bl) bl = x
            }
        }
        for (tr in sc.tracks) {
            if (rb < tr.from || rb >= tr.to) continue
            val ri = rb - tr.from
            var fade = if (ri < 2) 0.55f + 0.225f * ri else 1f
            val ro = tr.to - 1 - rb
            if (ro < 2) fade *= 0.5f + 0.25f * ro
            val g = g0 * tr.lvl * fade
            val ty = tr.ty
            when (tr.role) {
                R16.STAB -> {
                    val off = if (tr.aux == 1) (ri / t.stepBars) % 16 else 0
                    for (s in 0 until 16) {
                        val h = t.pat[((s - off) % 16 + 16) % 16]
                        if (h == 0) continue
                        val tt = (t0 + s * step + (if ((s and 1) == 1) sw * step else 0.0)).toInt()
                        val v = 0.31f * g * (if (h == 2) 1f else 0.8f)
                        for (i in 1..3) {
                            ev(out, tt, ty, v * (if (i == 1) 1f else 0.9f), tr.pan, Gen15.tone(pc, q, tr.oct, i), 0.12f, 0.55f * bl, 0f, tr.slot, (step * 1.5).toInt())
                        }
                    }
                }
                R16.PULSE -> {
                    val inc = if (tr.aux >= 2) 2 else 1
                    var s = 0
                    while (s < 16) {
                        val k = (rb * 16 + s) / inc
                        val sv = swellAt(sc, tr.aux, rb + s / 16f)
                        val duck = if (s % 4 == 0) 0.6f else 1f
                        val acc = if (s % 4 == 2) 1f else 0.82f
                        val tt = (t0 + s * step + (if ((s and 1) == 1) sw * step else 0.0)).toInt()
                        ev(out, tt, ty, 0.30f * g * sv * duck * acc, tr.pan, Gen15.tone(pc, q, tr.oct, PU[k % 4]), decOf(ty), 0.5f * bl, 0f, tr.slot, (step * inc * 0.9).toInt())
                        s += inc
                    }
                }
                R16.RIFF -> {
                    val endSw = rb >= sc.len - 4
                    val cnt = addCnt(sc, rb)
                    val f = t.figs[if (endSw) 1 else 0]
                    val gap = if (tr.aux == 1) 4 else 2
                    var s = 0
                    while (s < 16) {
                        val idx = ((rb * 16 + s) / gap) % cnt
                        val d = f[idx]
                        if (d >= 0) {
                            val tt = (t0 + s * step + (if ((s and 1) == 1) sw * step else 0.0)).toInt()
                            val v = 0.30f * g * (if (idx == 0) 1f else 0.82f) * (if (s % 4 == 0) 0.85f else 1f)
                            ev(out, tt, ty, v, tr.pan, Gen15.note(pc, q, tr.oct, d), decOf(ty), 0.55f * bl, 0f, tr.slot, (step * gap * 0.85).toInt())
                        }
                        s += gap
                    }
                }
                R16.MODV -> {
                    val v = tr.aux.coerceIn(0, 2)
                    val ma = t.modAt[v]
                    val mi = ma[if (rb < ma.size) rb else ma.size - 1].coerceIn(0, t.mods.size - 1)
                    val md = t.mods[mi]
                    for (s in 0 until 16) {
                        val d = md[s]
                        if (d < 0) continue
                        val tt = (t0 + s * step + (if ((s and 1) == 1) sw * step else 0.0)).toInt()
                        val vl = 0.40f * g * (if (s % 4 == 0) 1f else 0.85f) * (0.94f + 0.12f * h10(b, s, 60 + v))
                        ev(out, tt, ty, vl, tr.pan, Gen15.note(pc, q, tr.oct, d), decOf(ty), 0.6f * bl, 0f, tr.slot, (step * 2.0).toInt())
                    }
                }
                R16.ARP -> {
                    val prog = rb.toFloat() / (if (sc.len < 1) 1 else sc.len)
                    val pk = if (prog > 0.88f) 1f - (prog - 0.88f) * 4f else 1f
                    val br = (0.12f + 0.8f * prog) * bl
                    val inc = if (tr.aux == 1) 2 else 1
                    var s = 0
                    while (s < 16) {
                        val tt = (t0 + s * step + (if ((s and 1) == 1) sw * step else 0.0)).toInt()
                        ev(out, tt, ty, 0.28f * g * pk * (if (s % 4 == 0) 1f else 0.85f), tr.pan, Gen15.note(pc, q, tr.oct, SH16[s]), decOf(ty), br, 0f, tr.slot, (step * 1.5).toInt())
                        s += inc
                    }
                }
                R16.DUB -> {
                    if (rb % 8 != 7) {
                        for (s in 0 until 16) {
                            if (t.dubPat[s] == 0) continue
                            val tt0 = t0 + s * step
                            for (e in 0..3) {
                                val ev0 = if (e == 0) 1f else if (e == 1) 0.5f else if (e == 2) 0.28f else 0.14f
                                val pan = if (e == 0) 0f else if (e % 2 == 1) 0.4f else -0.4f
                                val brt = (0.5f - 0.1f * e) * bl
                                val tt = (tt0 + e * 3 * step).toInt()
                                for (i in 1..3) {
                                    ev(out, tt, ty, 0.34f * g * ev0 * (if (i == 1) 1f else 0.9f), pan, Gen15.tone(pc, q, tr.oct, i), 0.28f, brt, 0f, tr.slot, (step * 1.5).toInt())
                                }
                            }
                        }
                    }
                }
                R16.ACID -> {
                    val mi = (rb / t.stepBars).coerceIn(0, t.mods.size - 1)
                    val md = t.mods[mi]
                    for (s in 0 until 16) {
                        val d = md[s]
                        if (d < 0) continue
                        val acc = h10(7, s, mi) < 0.25f
                        val tt = (t0 + s * step + (if ((s and 1) == 1) sw * step else 0.0)).toInt()
                        val base = 0.18f + 0.62f * cutoff(t, rb + s / 16f)
                        val br = (base + (if (acc) 0.2f else 0f)) * bl
                        ev(out, tt, ty, 0.34f * g * (if (acc) 1.25f else 0.9f), tr.pan, Gen15.note(pc, q, tr.oct, d), if (acc) 0.2f else 0.13f, br, 0f, tr.slot, 0)
                    }
                }
                R16.TOMS -> {
                    val shift = when (tr.aux) {
                        0 -> 0
                        1 -> (rb / t.stepBars) % 12
                        else -> (rb / (t.stepBars * 2)) % 12
                    }
                    val nts = intArrayOf(0, 7, 10)
                    for (s in 0 until 16) {
                        val d = t.seq[(rb * 16 + s + shift) % 12]
                        if (d < 0) continue
                        val tt = (t0 + s * step).toInt()
                        val midi = Sec15.tonicMidi(pc) + nts[d % 3] + tr.oct
                        ev(out, tt, ty, 0.26f * g * (if (s % 4 == 0) 1f else 0.82f), tr.pan, midi, decOf(ty), 0.5f, 0f, tr.slot, 0)
                    }
                }
                R16.RIDE -> {
                    for (s in 0 until 16) {
                        val off = s % 4 == 2
                        val ghost = (s and 1) == 1 && h10(b, s, 81) < 0.25f
                        if (!off && !ghost) continue
                        val tt = (t0 + s * step + (if ((s and 1) == 1) sw * step else 0.0)).toInt()
                        evx(out, tt, ty, (if (off) 0.22f else 0.10f) * g, tr.pan, 5200f, 0.10f, 0.5f, 0f, tr.slot, 0)
                    }
                }
                R16.AIR -> {
                    if (ri % 2 == 0) {
                        val sv = swellAt(sc, 2, rb.toFloat())
                        val vl = (if (tr.aux == 1) 0.19f else 0.15f) * g * sv
                        for (i in 0 until 3) {
                            ev(out, t0, ty, vl, tr.pan + (i - 1) * 0.3f, Gen15.tone(pc, q, tr.oct, i), 0.9f, 0.4f * bl, 0.9f, tr.slot, (bs * 2 * 0.98).toInt())
                        }
                    }
                }
                R16.HOOK -> {
                    val cb = ri % 2
                    var i = 0
                    while (i + 1 < t.hook.size) {
                        val stp = t.hook[i]
                        if (stp / 16 == cb) {
                            ev(out, (t0 + (stp % 16) * step).toInt(), ty, 0.30f * g, tr.pan, Gen15.note(pc, q, tr.oct, t.hook[i + 1]), decOf(ty), 0.5f * bl, 0f, tr.slot, (step * 3).toInt())
                        }
                        i += 2
                    }
                }
            }
        }
    }
}
