package app.tapeibgm

import kotlin.random.Random

/**
 * v17：ダーク・ミニマル・テクノ。v16 の仕組みの上で、音の中身（和音・音域・音色）と雰囲気を暗くする。
 * 出典（技法と雰囲気だけ。実際の曲は写さない）：Mike Parker・Donato Dozzy・Rrose・Voices From The Lake・Sandwell District・
 * Basic Channel の暗い面・Villalobos の夜更けの素材。暗い＝濁る、ではない（立ち上がりは締まり、ミックスは澄んでいる）。
 * レシピは 0〜9（テクノ・暗い版）・10〜21（インタールード・初期オフ）・22〜25（暗い新レシピ）の 26 個。
 */
object Rec17 {
    const val N = 26
    const val NEW0 = 22
    const val NNEW = 4

    /** v17 の初期のレシピ（テクノ 10 個＋新しい 4 個がオン。インタールードはオフ） */
    const val DEF = 0x3C003FF

    private val enN = arrayOf("HYPNOTIC LOOP", "TUNNEL", "DRONE TECHNO", "LATE NIGHT")
    private val aftN = arrayOf("Dozzy / Parker", "Sandwell", "Rrose", "Villalobos")
    private val jaN = arrayOf("催眠ループ", "トンネル", "ドローン・テクノ", "レイトナイト")

    val en: Array<String> = Array(N) { if (it < Rec16.N) Rec16.en[it] else enN[it - NEW0] }
    val aft: Array<String> = Array(N) { if (it < Rec16.N) Rec16.aft[it] else aftN[it - NEW0] }
    val ja: Array<String> = Array(N) { if (it < Rec16.N) Rec16.ja[it] else jaN[it - NEW0] }

    fun label(i: Int): String {
        val k = if (i in 0 until N) i else 0
        return en[k] + (if (aft[k].isNotEmpty()) " · after " + aft[k] else "")
    }

    /** ドラムのあるテクノのレシピか（0〜9 と 22〜25） */
    fun tech(rec: Int): Boolean = (rec in 0 until Rec16.NT) || (rec in NEW0 until N)

    /** テクノの表（14 個）の何番目か → レシピの番号 */
    fun idx(i: Int): Int = if (i < Rec16.NT) i else NEW0 + (i - Rec16.NT)

    /**
     * ムード（1=集中 2=ノリ 3=チル 4=ディープ 5=おやすみ）ごとの、テクノのレシピ 14 個の選びの重み。
     * 順番は PHASE STAB, PULSE, ADDITIVE, MODULE, ARP BUILD, DUB, CLICK, ROLLING, ACID, BEAT SUBST., HYPNOTIC, TUNNEL, DRONE, LATE NIGHT
     */
    fun tab(mood: Int): FloatArray = when (mood) {
        1 -> floatArrayOf(1.1f, 0.7f, 0.5f, 0.8f, 0.7f, 0.9f, 1.0f, 1.2f, 0.1f, 0.9f, 1.6f, 1.0f, 0.7f, 0.6f)
        2 -> floatArrayOf(1.1f, 0.6f, 0.5f, 0.6f, 0.5f, 0.8f, 1.2f, 1.6f, 0.1f, 1.2f, 0.9f, 1.5f, 0.4f, 1.0f)
        3 -> floatArrayOf(0.7f, 0.8f, 0.4f, 0.5f, 0.8f, 1.8f, 0.7f, 0.8f, 0.1f, 0.6f, 0.8f, 0.7f, 0.8f, 0.9f)
        4 -> floatArrayOf(0.6f, 0.8f, 0.3f, 0.4f, 0.7f, 1.2f, 0.5f, 0.7f, 0.1f, 0.4f, 1.4f, 0.7f, 1.7f, 0.6f)
        else -> floatArrayOf(0.2f, 0.8f, 0.2f, 0.2f, 0.8f, 1.5f, 0.2f, 0.4f, 0.0f, 0.2f, 0.7f, 0.2f, 1.3f, 0.7f)
    }
}

/** v17 の和音：1 つの和音を長く、か 2 和音の振り子（根音の半音の数, 質）。b2・bVI・bVII の動き。質は Dark17 の 5〜11 */
object Pend17 {
    val ONE = intArrayOf(5, 6, 7, 8, 9)
    val L = arrayOf(
        intArrayOf(0, 5, 1, 10), intArrayOf(0, 6, 8, 7), intArrayOf(0, 5, 10, 7), intArrayOf(0, 8, 1, 8),
        intArrayOf(0, 9, 8, 8), intArrayOf(0, 6, 10, 8), intArrayOf(0, 5, 1, 11)
    )
}

/** 層の役割（v17 の新しい声。R16 は 30〜40） */
object R17 {
    const val DRONE = 41
    const val PING = 42
    const val TSTAB = 43
    const val LATE = 44
}

/** 暗い和音の質（q=5 以上。0〜4 は v14 のまま）と、暗くするための変換 */
object Dark17 {
    const val Q0 = 5

    /** 質 5=m(add11) 6=m7（9 なし） 7=sus2 8=5度（パワー） 9=4度の積み重ね 10=m(b2)（フリジアン） 11=m7b5（ロクリアン） */
    private val POOL = arrayOf(
        intArrayOf(0, 3, 5, 7, 8, 10),
        intArrayOf(0, 3, 7, 10, 12, 15),
        intArrayOf(0, 2, 7, 10, 12, 14),
        intArrayOf(0, 5, 7, 10, 12, 17),
        intArrayOf(0, 5, 7, 10, 15, 17),
        intArrayOf(0, 1, 3, 7, 8, 10),
        intArrayOf(0, 3, 6, 8, 10, 12)
    )
    private val CT = arrayOf(
        intArrayOf(0, 3, 5, 7),
        intArrayOf(0, 3, 7, 10),
        intArrayOf(0, 2, 7, 12),
        intArrayOf(0, 7, 12, 19),
        intArrayOf(0, 5, 10, 15),
        intArrayOf(0, 3, 7, 13),
        intArrayOf(0, 3, 6, 10)
    )
    private val SUF = arrayOf("m(add11)", "m7", "sus2", "5", "q4", "m(b2)", "m7b5")

    fun pool(q: Int): IntArray =
        if (q >= Q0) POOL[(q - Q0).coerceIn(0, POOL.size - 1)] else Chord14.POOL[q.coerceIn(0, Chord14.POOL.size - 1)]

    fun ct(q: Int): IntArray =
        if (q >= Q0) CT[(q - Q0).coerceIn(0, CT.size - 1)] else intArrayOf(0, 3, 7, 10)

    fun sufOf(q: Int): String = SUF[(q - Q0).coerceIn(0, SUF.size - 1)]

    /** 高い音は 1 オクターブずつ下げる（C5 = 72 まで） */
    fun clamp(m: Int): Int {
        var x = m
        while (x > 72) x -= 12
        return x
    }

    fun note(pc: Int, q: Int, oct: Int, deg: Int): Int =
        clamp(Min14.cellBase(pc, oct) + pool(q)[((deg % 6) + 6) % 6] + 12 * Math.floorDiv(deg, 6))

    fun tone(pc: Int, q: Int, oct: Int, i: Int): Int =
        clamp(Min14.cellBase(pc, oct) + ct(q)[((i % 4) + 4) % 4] + 12 * Math.floorDiv(i, 4))

    /** 古い質（0〜4）を暗い質へ。明るい質（maj7・7・m6）は暗い質へ置き換える */
    fun darkQ(q: Int): Int = when (q) {
        0 -> 6
        1 -> 5
        2 -> 7
        3 -> 5
        4 -> 5
        else -> q
    }

    /** スタブの和音（根音からの半音の数）を暗くする：長 3 度→短 3 度、長 7 度→短 7 度、9 度→11 度、長 6 度→短 6 度 */
    fun darkIv(iv: IntArray): IntArray {
        val o = IntArray(iv.size)
        for (k in iv.indices) {
            val oct = Math.floorDiv(iv[k], 12)
            val d = iv[k] - 12 * oct
            val nd = when (d) {
                4 -> 3
                9 -> 8
                11 -> 10
                2 -> 5
                else -> d
            }
            o[k] = 12 * oct + nd
        }
        return o
    }

    /** 場面ごとのスウィング（控えめ。LATE NIGHT と CLICK だけ多め） */
    fun swingFor(rec: Int, d: Random): Float {
        val x = d.nextFloat()
        return when (rec) {
            25 -> 0.09f
            6 -> 0.05f
            else -> if (x < 0.1f) 0.03f else 0f
        }
    }

    /** 古い音色を暗いものに置き換える（ピアノ・チェレスタ・ハープシコード・パッド） */
    fun darkTy(ty: Int): Int = when (ty) {
        7 -> 6
        8 -> 1
        9 -> 6
        5 -> 12
        else -> ty
    }

    // 味・設計ごとの好みの重み（暗い・低い・丸いものを多めに）
    private val KICK = floatArrayOf(0.6f, 1.6f, 1.6f, 0.5f, 1.0f, 0.5f, 1.0f, 0.5f, 1.0f, 0.3f, 0.8f, 1.4f, 2.2f, 2.0f, 1.3f, 0.5f)
    private val BASS = floatArrayOf(1.8f, 0.8f, 0.8f, 1.5f, 0.3f, 0.3f, 0.9f, 0.3f, 0.5f, 0.3f, 1.6f, 1.2f, 0.8f, 1.2f, 1.0f, 1.7f)
    private val STAB = floatArrayOf(1.8f, 0.6f, 1.2f, 1.2f, 0.8f, 0.25f, 0.3f, 1.6f, 0.35f)
    private val KIND = floatArrayOf(0.8f, 0.6f, 0.9f, 0.9f, 1.8f, 0.5f, 1.3f, 0.5f, 0.7f, 1.4f, 1.2f, 1.2f, 1.3f, 1.0f)

    private fun tilt(ps: FloatArray, w: FloatArray): FloatArray {
        for (i in ps.indices) if (i < w.size) ps[i] *= w[i]
        return ps
    }

    fun tiltKick(ps: FloatArray): FloatArray = tilt(ps, KICK)
    fun tiltBass(ps: FloatArray): FloatArray = tilt(ps, BASS)
    fun tiltStab(ps: FloatArray): FloatArray = tilt(ps, STAB)
    fun tiltKind(ps: FloatArray): FloatArray = tilt(ps, KIND)

    /** パーカッションを少し暗く・低く（ハットとシェイカーは小さめ・低め。立ち上がりは締まったまま） */
    fun perc(e: Ev10): Ev10 {
        var v = 1f
        var b = 1f
        var f = 1f
        when (e.ty) {
            0, 1 -> {
                v = 0.78f
                b = 0.8f
            }
            3 -> {
                v = 0.82f
                b = 0.8f
            }
            5 -> {
                v = 0.8f
                b = 0.85f
            }
            6, 8 -> {
                v = 0.9f
                b = 0.65f
                f = 0.85f
            }
            4, 9, 10, 11 -> {
                f = 0.9f
                b = 0.9f
            }
            2, 7, 12 -> b = 0.85f
        }
        return Ev10(e.t, e.kind, e.ty, e.vel * v, e.pan, e.x1 * f, e.x2, e.x3, e.x4 * b, e.x5, e.x6, e.n, e.ch)
    }

    /** AI の素材が明るすぎるか（長 3 度・属 7 の和音ループ）。v17 の流れには入れない */
    fun tooBright(c: Char, item: AiItem?): Boolean {
        if (item == null) return false
        if (c != 'H' && c != 'L') return false
        val st = item.steps ?: return false
        if (st.isEmpty()) return false
        var br = 0
        for (s in st) if (s.size >= 2 && (s[1] == 1 || s[1] == 3)) br++
        return br * 2 > st.size
    }
}

object Sec17 {
    /** 新しいレシピの作りに使う v16 のレシピ（素材の作り方だけ借りる） */
    private fun base(rec: Int): Int = when (rec) {
        22 -> 3
        23 -> 7
        24 -> 5
        25 -> 6
        else -> rec
    }

    /** 暗いテクノの場面を作る。v16 の場面を作って暗く直す（v16 の乱数の引き方は同じ。新しい乱数は d だけ） */
    fun make(
        rec: Int, mood: Int, len: Int, r: Random, startBar: Int, keyPc: Int,
        melAllowed: Boolean, melTy: Int, modItem: AiItem?, d: Random
    ): Sec15 {
        val s = Sec16.make(base(rec), mood, len, r, startBar, keyPc, melAllowed, melTy, modItem)
        s.rec16 = rec
        val t = s.t16 ?: return s
        t.rec17 = rec
        val st = if (mood == 1) 16 else 8

        // 音色と音域を暗くする。ふわっと膨らむパッド（AIR）は使わない
        val old = ArrayList<Trk15>(s.tracks)
        s.tracks.clear()
        for (tr in old) {
            if (tr.role == R16.AIR) continue
            s.tracks.add(Trk15(tr.role, Dark17.darkTy(tr.ty), tr.slot, tr.from, tr.to, if (tr.oct > 0) 0 else tr.oct, tr.lvl, tr.pan, tr.aux))
        }

        // ブレイクダウンは短く張りつめて：キックを抜き、低いトムのパターンとドローンだけ
        if (t.brkFrom >= 0) {
            val bl = if (d.nextBoolean()) 4 else 8
            t.brkTo = minOf(t.brkFrom + bl, len - 8)
            if (t.brkTo > t.brkFrom) {
                s.tracks.add(Trk15(R16.TOMS, 18, 19, t.brkFrom, t.brkTo, 0, 1f, -0.3f, 1))
                s.tracks.add(Trk15(R17.DRONE, 21, 18, t.brkFrom, t.brkTo, 0, 0.8f, 0f, 0))
            } else {
                t.brkFrom = -1
                t.brkTo = -1
            }
        }

        if (rec >= Rec17.NEW0) {
            val keep = ArrayList<Trk15>()
            for (tr in s.tracks) if (tr.role == R16.HOOK || tr.from >= t.brkFrom && t.brkFrom >= 0 && tr.to <= t.brkTo) keep.add(tr)
            s.tracks.clear()
            s.tracks.addAll(keep)
            fun add(role: Int, ty: Int, slot: Int, from: Int, oct: Int, lvl: Float, pan: Float, aux: Int) {
                if (from >= len - 4) return
                s.tracks.add(Trk15(role, ty, slot, from, len, oct, lvl, pan, aux))
            }
            when (rec) {
                22 -> {
                    // HYPNOTIC LOOP：低いモジュラーふうの長い列（フィルターと FM のゆっくりした揺れ）・キーに合わせたトム・たまの金属のピン
                    t.stabMul = 0f
                    add(R16.MODV, 22, 18, 0, 0, 1f, -0.25f, 0)
                    add(R16.TOMS, 18, 19, st, 0, 0.8f, 0.3f, 1)
                    add(R17.PING, 20, 20, 2 * st, 0, 0.8f, 0.2f, 0)
                    add(R16.MODV, 22, 18, 3 * st, -12, 0.55f, 0.25f, 1)
                }
                23 -> {
                    // TUNNEL：転がる緊張のあるフィルターのかかった打楽器・数小節に 1 回だけの不協和なスタブ
                    t.stabMul = 0.3f
                    t.percMul = 1.1f
                    add(R16.TOMS, 18, 18, 0, 0, 1f, -0.3f, 2)
                    add(R16.TOMS, 18, 19, st, 0, 0.7f, 0.3f, 1)
                    add(R17.TSTAB, 17, 20, 0, 0, 1f, 0.1f, 0)
                }
                24 -> {
                    // DRONE TECHNO：金属的な非整数倍音がゆっくりうなるドローン。キックは素のまま、シェイカーが主役の上もの
                    t.stabMul = 0f
                    t.percMul = 0.9f
                    add(R17.DRONE, 21, 18, 0, 0, 1f, -0.1f, 0)
                    add(R17.DRONE, 21, 19, st, 0, 0.7f, 0.2f, 1)
                    add(R17.PING, 20, 20, 3 * st, 0, 0.6f, 0.3f, 1)
                }
                else -> {
                    // LATE NIGHT：まばらで跳ねる低いクリック・変な位置のトム・丸いベース
                    t.stabMul = 0.3f
                    t.percMul = 0.9f
                    add(R17.LATE, 11, 18, 0, 0, 1f, -0.2f, 0)
                    add(R16.TOMS, 18, 19, st, 0, 0.7f, 0.3f, 2)
                    add(R16.DUB, 17, 20, 2 * st, 0, 0.7f, 0f, 0)
                }
            }
        }
        if (mood == 5) t.percMul *= 0.8f
        return s
    }

    /** 場面のスウィング・キックの感じを暗いグルーヴに合わせて直す */
    fun finish(sc: Sec15, rec: Int, d: Random) {
        sc.swingAdd = Dark17.swingFor(rec, d)
        if (rec == 25) sc.feel = 2
        if (rec == 23 || rec == 24 || rec == 7) sc.feel = 1
    }
}
