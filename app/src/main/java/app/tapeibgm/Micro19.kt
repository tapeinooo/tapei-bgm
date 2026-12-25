package app.tapeibgm

import kotlin.random.Random

/**
 * v19：v18 の上に足す「4 小節ごとの小さな編曲」。
 * 4 小節の区切りごとに 1 つ（約 25% は 2 つ）だけ、飾りを足す・引く・変える。
 * 状態はトラック（seed・番号）と区切りの番号だけから毎回作り直せる。区切りの判断は h10 だけ、トラックの決まりは Trk19 の別の Random。
 * キックとベースの土台は消さない（4 小節目のフィルで 4 拍目のキックを抜くことがあるだけ）。
 */
class Micro19 {
    /** 飾りのオン／オフ（番号は HAT16〜COUNTER） */
    val on = BooleanArray(N)

    /** ひとつ前の区切りの状態（区切りの最初の小節で 1 小節かけて出し入れする） */
    val prevOn = BooleanArray(N)
    var prevHook = 0

    /** フック：0 全部 1 間引く 2 休み */
    var hook = 0

    /** フックのフィルターの段（-1・0・+1）と、ひとつ前の区切りの段 */
    var cut = 0
    var cutPrev = 0

    /** この区切りの最後の小節で、ディレイへ投げる */
    var delayThrow = false

    /** 追加するベースの裏の 1 音（-1 はなし） */
    var bassStep = -1

    /** この小節のフィル：0 なし 1 打楽器 3 打（キック抜き） 2 ハットのロール 3 大きめ */
    var fill = 0

    var blk = 0
    var key = 0

    /** この小節で飾り i が鳴るか（外れる小節は、消えきるまで鳴る） */
    fun active(i: Int, rb: Int): Boolean = on[i] || (rb % 4 == 0 && prevOn[i])

    /** 飾り i の音の強さ（0〜1）。変わった区切りの最初の 1 小節はなめらかに */
    fun amt(i: Int, rb: Int, s: Int): Float {
        if (rb % 4 == 0 && on[i] != prevOn[i]) {
            val x = (s + 1) / 16f
            return if (on[i]) x else 1f - x
        }
        return if (on[i]) 1f else 0f
    }

    fun hookActive(rb: Int): Boolean = hook != 2 || (rb % 4 == 0 && prevHook != 2)

    fun hookAmt(rb: Int, s: Int): Float {
        if (rb % 4 == 0 && (hook == 2) != (prevHook == 2)) {
            val x = (s + 1) / 16f
            return if (hook == 2) 1f - x else x
        }
        return 1f
    }

    companion object {
        const val HAT16 = 0
        const val OPEN = 1
        const val CLAP = 2
        const val PERC2 = 3
        const val GHOST = 4
        const val BASSV = 5
        const val OCT = 6
        const val COUNTER = 7
        const val N = 8

        /** 区切り（16 小節ごと・ブレイクや OUTRO の手前）の 1 小節の小さな緊張（約 40%） */
        fun tension(t: Track18, rb: Int, key: Int): Boolean {
            val last = if (rb >= t.tG1 && rb < t.tBrk) (rb - t.tG1) % 16 == 15 || rb == t.tBrk - 1
            else if (rb >= t.tDrop && rb < t.tOut) (rb - t.tDrop) % 16 == 15 || rb == t.tOut - 1
            else false
            return last && h10(rb, key, 1960) < 0.4f
        }

        private fun pick(h: Float, n: Int): Int = (h * n).toInt().coerceIn(0, n - 1)

        /** いまの小節の状態。飾りをかけない区間（ミックス中・ブレイク）は null */
        fun at(p: Plan18, t: Track18, rb: Int): Micro19? {
            if (rb < t.tIntro || rb >= t.tMix || (rb >= t.tBrk && rb < t.tDrop)) return null
            val m = Micro19()
            m.key = StreamGen.mix(p.seed xor 0x19A1L, t.idx).toInt()
            m.blk = rb / 4
            val free = intArrayOf(7, 11, 15, 3)
            val pat = Dsg18.bassPat[t.bassD]
            val s0 = pick(h10(0, m.key, 1900), free.size)
            for (i in free.indices) {
                val s = free[(s0 + i) % free.size]
                if (pat[s] == 0) {
                    m.bassStep = s
                    break
                }
            }
            val sleepTrack = t.mood == 5
            val max = if (sleepTrack) 2 else if (t.mood == 2) 5 else 4
            val x = Trk19.of(p, t)
            m.on[OPEN] = true
            m.on[CLAP] = x.clapPat >= 0
            if (t.mood == 2) m.on[PERC2] = true
            m.on.copyInto(m.prevOn)
            val first = t.tIntro / 4
            for (k in first + 1..m.blk) {
                val start = k * 4
                m.cutPrev = m.cut
                m.on.copyInto(m.prevOn)
                m.prevHook = m.hook
                m.delayThrow = false
                if (start >= t.tBrk && start < t.tDrop) continue
                var used = m.change(t, x, k, start, max, 0, -1)
                if (h10(k, m.key, 1903) < 0.25f) used = m.change(t, x, k, start, max, 10, used)
            }
            // 途中でおやすみに変わったときは、飾りを 2 つまでに
            if (p.mode() == 5) {
                var c = 0
                for (i in 0 until N) if (m.on[i]) {
                    c++
                    if (c > 2) {
                        m.on[i] = false
                        m.prevOn[i] = false
                    }
                }
            }
            if (rb % 4 == 3 && !sleepTrack && p.mode() != 5) {
                if (rb % 16 == 15) m.fill = 3
                else if (h10(m.blk, m.key, 1920) < 0.5f) m.fill = if (h10(m.blk, m.key, 1921) < 0.5f) 1 else 2
            }
            return m
        }
    }

    private fun eligible(t: Track18, x: Trk19, start: Int, i: Int): Boolean {
        val bassFrom = if (t.bIn > 0) t.bIn / 2 else 16
        return when (i) {
            HAT16 -> (1 until 16 step 2).any { t.hatPat[it] == 0 }
            OPEN -> start >= t.tIntro + 8
            GHOST -> start >= t.tG1 && start < t.tOut && Mood18.mul[t.mood][4] > 0f
            BASSV -> bassStep >= 0 && start >= bassFrom
            OCT -> start >= bassFrom
            CLAP -> x.clapPat >= 0 && start >= t.tG1 && start < t.tOut
            COUNTER -> x.counterLen > 0 && start >= t.tHook && start < t.tOut
            else -> true
        }
    }

    /** 区切りで 1 つだけ変える。戻り値は触ったもの（0〜7 は飾り、20 フック、21 フィルター、22 投げ、-1 なし） */
    private fun change(t: Track18, x: Trk19, k: Int, start: Int, max: Int, salt: Int, skip: Int): Int {
        val hookOk = start >= t.tHook && start < t.tOut
        // 休んだフックは次の区切りで必ず戻す
        if (hook == 2 && hookOk && skip != 20) {
            hook = 0
            return 20
        }
        val adds = ArrayList<Int>(N)
        val dels = ArrayList<Int>(N)
        var count = 0
        for (i in 0 until N) {
            if (!eligible(t, x, start, i)) continue
            if (on[i]) count++
            if (i == skip) continue
            if (on[i]) dels.add(i) else adds.add(i)
        }
        val r = h10(k, key, 1901 + salt)
        val h = h10(k, key, 1902 + salt)
        var act = if (count >= max) 1 else if (count < 2) 0 else if (r < 0.35f) 0 else if (r < 0.65f) 1 else 2
        if (act == 2) {
            val v = ArrayList<Int>(3)
            if (hookOk && skip != 20) v.add(20)
            if (hookOk && hook != 2 && skip != 21) v.add(21)
            if (hookOk && hook != 2 && skip != 22) v.add(22)
            if (v.isNotEmpty()) {
                val y = v[pick(h, v.size)]
                val h2 = h10(k, key, 1904 + salt)
                when (y) {
                    20 -> hook = if (hook != 0) 0 else if (h2 < 0.65f) 1 else 2
                    21 -> cut = if (cut != 0) 0 else if (h2 < 0.5f) -1 else 1
                    else -> delayThrow = true
                }
                return y
            }
            act = if (count < max) 0 else 1
        }
        val list = if (act == 0) adds else dels
        if (list.isEmpty()) return -1
        val y = list[pick(h, list.size)]
        on[y] = act == 0
        return y
    }
}

/** v19 のトラックごとの決まり（ポリメーター・クラップ・揺れ・ゆっくりした波）。seed とトラック番号だけから作る */
class Trk19(seed: Long, t: Track18) {
    val key: Int = StreamGen.mix(seed xor 0x19A1L, t.idx).toInt()

    /** フックのくり返しの長さ（16 分の数。16 より短いと小節に対して回る） */
    val hookLen: Int

    /** 奇数の長さの小さな合いの手（0 はなし） */
    val counterLen: Int
    val counterInt: Int

    /** クラップの型（-1 はなし）：0 二拍四拍 1 二小節に一度の四拍目 2 呼びかけ 3 裏の小さな連なり */
    val clapPat: Int
    val clapTau: Float

    /** ハットの 16 ステップの強さ */
    val hatVel: FloatArray

    /** パーカッションの固定の揺れ（ステップ長に対する割合） */
    val percOff: FloatArray

    val cutPh: Float
    val tmPer: Float
    val tmPh: Float
    val sdPh: Float

    init {
        val r = Random(StreamGen.mix(seed xor 0x19B1L, t.idx))
        val lens = if (t.mood >= 4) intArrayOf(16, 16, 12, 12) else intArrayOf(16, 16, 12, 6, 7, 9, 15)
        val l = lens[r.nextInt(lens.size)]
        hookLen = if ((0 until l).any { t.hook.vel[it] > 0 }) l else 16
        val cu = r.nextFloat()
        val cv = r.nextFloat()
        counterLen = if (t.mood == 5 || cu >= 0.5f) 0 else if (cv < 0.45f) 5 else if (cv < 0.9f) 7 else 3
        counterInt = if (r.nextBoolean()) 0 else 7
        val cp = r.nextInt(4)
        clapPat = if (t.mood == 5) (if (cp < 2) -1 else 1) else cp
        clapTau = 0.04f + 0.03f * r.nextFloat()
        hatVel = FloatArray(16) {
            val u = r.nextFloat()
            if (it % 4 == 2) 1.0f + 0.1f * u else if (it % 4 == 0) 0.78f + 0.1f * u else 0.58f + 0.2f * u
        }
        percOff = FloatArray(16) { if (it % 4 == 0) 0f else (r.nextFloat() - 0.4f) * 0.08f }
        cutPh = r.nextFloat()
        tmPer = (40 + r.nextInt(17)).toFloat()
        tmPh = r.nextFloat()
        sdPh = r.nextFloat()
    }

    /** ハットの時間のずれ（サンプル）。3・7・11・15 は少し遅く、各拍の 2 つめは少し早く。スウィングはごく小さく */
    fun hatShift(s: Int, step: Double, swing: Float): Double {
        var x = if (s and 1 == 1) step * minOf(0.04f, 0.01f + swing * 0.25f) else 0.0
        if (s % 4 == 3) x += step / 12.0 else if (s % 4 == 1) x -= step / 24.0
        return x
    }

    /** ゆっくりした波（-1〜1）。period は小節 */
    fun wave(rb: Int, s: Int, period: Float, phase: Float): Float {
        val q = (rb + s / 16f) / period + phase
        return Dsp.sinT(q - q.toInt())
    }

    /** 8 小節の強弱：6 小節かけて上がり、残り 2 小節で下がる */
    fun curve(rb: Int, s: Int): Float {
        val x = (rb % 8 + s / 16f) / 8f
        return if (x < 0.75f) 0.75f + 0.4f * x else 1.05f - 1.4f * (x - 0.75f)
    }

    companion object {
        fun of(p: Plan18, t: Track18): Trk19 = t.x19 ?: Trk19(p.seed, t).also { t.x19 = it }
    }
}
