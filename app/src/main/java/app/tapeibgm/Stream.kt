package app.tapeibgm

import java.util.concurrent.ConcurrentHashMap
import kotlin.random.Random

/**
 * v3：終わりなく少しずつ変わり続ける「流れ」の、ある一区間（セグメント）の状態。
 * セグメント k の状態は (startSeed, k, mask) だけで決まる（0 から 1 つずつ小さな変化を重ねて作る。音は作らないので軽い）。
 */
class SegState(
    val k: Int,
    /** いまの主なジャンル（Styles.all の番号） */
    val style: Int,
    /** 層ごとの「音づくりの元になるジャンル」[ドラム, ベース, コード, パッド・アルペジオ・きらめき]。ジャンルの移り変わり中だけ食い違う */
    val src: IntArray,
    /** 移り変わり先のジャンル（なければ -1） */
    val tgt: Int,
    /** つなぎ（パッドだけ）のあとで切り替えるジャンル（なければ -1） */
    val pend: Int,
    val tonic: Int,
    val prog: Prog,
    val bpm: Int,
    val bars: Int,
    /** 層の ON/OFF [ドラム, ベース, コード, パッド, アルペジオ, きらめき] */
    val on: BooleanArray,
    val drumLv: Int,
    val sel: IntArray,
    val half: Boolean,
    val gh: Int,
    /** 各種の選び番号（StreamGen.P_ ... ）。リストの長さで割って使う */
    val pk: IntArray,
    val swing: Float,
    val cut: Float,
    val rev: Float,
    val dly: Float,
    val cho: Float,
    val crk: Float,
    /** 流れの版（3・4・5）。4 はおだやかな BGM 版、5 はそれに 1/f ゆらぎ・フレーズ構造などを足した版 */
    val ver: Int = 3,
    /** v5 の区間ごとの目盛り（v5 以外は null） */
    val v5: V5? = null
)

object StreamGen {
    const val S_DRUM = 0
    const val S_BASS = 1
    const val S_KEYS = 2
    const val S_PAD = 3

    const val L_DRUM = 0
    const val L_BASS = 1
    const val L_KEYS = 2
    const val L_PAD = 3
    const val L_ARP = 4
    const val L_SPARK = 5

    const val P_BKIND = 0
    const val P_BVOICE = 1
    const val P_BPAT1 = 2
    const val P_BPAT2 = 3
    const val P_COMP = 4
    const val P_RHY = 5
    const val P_KEYS = 6
    const val P_PAD = 7
    const val P_ARP = 8
    const val P_SPARK = 9
    const val P_ARPRATE = 10
    const val P_ROOTLESS = 11
    private const val PK_N = 12

    /** (seed, k) から枝分かれした別の乱数の種を作る（SplitMix64） */
    fun mix(seed: Long, k: Int): Long {
        var z = seed + k.toLong() * -7046029254386353131L
        z = (z xor (z ushr 30)) * -4658895280553007687L
        z = (z xor (z ushr 27)) * -7723592293110705685L
        return z xor (z ushr 31)
    }

    // ---------------- ジャンルまわり ----------------

    /** v3 のテンポの範囲（もとのジャンルより控えめ。ゆっくり〜ほどほど） */
    private val BPM_V3: Map<String, IntRange> = mapOf(
        "lofi" to 68..84, "citypop" to 90..106, "neosoul" to 66..84, "bossa" to 90..108, "house" to 108..120,
        "ambient" to 58..72, "dnb" to 78..90, "mtechno" to 110..122, "synthwave" to 82..100, "garage" to 116..128,
        "edm" to 112..124, "minimal" to 90..112, "trance" to 116..128, "futurebass" to 70..84
    )

    /** v4 のテンポの範囲（さらにゆっくり） */
    private val BPM_V4: Map<String, IntRange> = mapOf(
        "lofi" to 66..80, "citypop" to 84..98, "neosoul" to 64..78, "bossa" to 86..100, "house" to 104..114,
        "ambient" to 56..70, "dnb" to 76..86, "mtechno" to 106..116
    )

    fun bpmRange(style: Int, ver: Int = 3): IntRange =
        if (ver >= 4) (BPM_V4[Styles.all[style].id] ?: (70..90)) else (BPM_V3[Styles.all[style].id] ?: (80..100))

    /** v4 で隣り合うジャンル（v4 のジャンル全部がつながっている） */
    private val NEIGH_V4_ID: Map<String, List<String>> = mapOf(
        "lofi" to listOf("neosoul", "dnb", "ambient", "citypop", "bossa"),
        "neosoul" to listOf("lofi", "citypop", "ambient"),
        "citypop" to listOf("lofi", "neosoul", "bossa", "house"),
        "bossa" to listOf("citypop", "lofi", "house"),
        "house" to listOf("citypop", "bossa", "mtechno"),
        "mtechno" to listOf("house", "ambient"),
        "ambient" to listOf("lofi", "neosoul", "mtechno", "dnb"),
        "dnb" to listOf("lofi", "ambient")
    )

    private val NEIGH_ID: Map<String, List<String>> = mapOf(
        "lofi" to listOf("neosoul", "dnb", "ambient", "citypop", "bossa", "futurebass", "minimal"),
        "neosoul" to listOf("lofi", "garage", "citypop", "ambient", "synthwave"),
        "citypop" to listOf("lofi", "neosoul", "synthwave", "bossa", "house"),
        "bossa" to listOf("citypop", "lofi", "house"),
        "house" to listOf("garage", "mtechno", "citypop", "synthwave", "bossa", "edm", "trance"),
        "mtechno" to listOf("house", "garage", "ambient", "synthwave", "minimal", "trance"),
        "garage" to listOf("neosoul", "house", "mtechno", "dnb"),
        "ambient" to listOf("lofi", "neosoul", "mtechno", "synthwave", "dnb", "minimal"),
        "dnb" to listOf("lofi", "ambient", "garage", "synthwave"),
        "synthwave" to listOf("citypop", "house", "mtechno", "ambient", "dnb", "edm", "trance"),
        "edm" to listOf("house", "trance", "synthwave", "futurebass", "mtechno"),
        "trance" to listOf("edm", "house", "mtechno", "synthwave"),
        "minimal" to listOf("ambient", "mtechno", "lofi", "bossa"),
        "futurebass" to listOf("edm", "lofi", "neosoul", "dnb", "citypop")
    )

    private fun idxOf(id: String): Int {
        for (i in Styles.all.indices) if (Styles.all[i].id == id) return i
        return 0
    }

    private fun neighbors(style: Int, ver: Int): List<Int> {
        val l = (if (ver >= 4) NEIGH_V4_ID else NEIGH_ID)[Styles.all[style].id] ?: return emptyList()
        return l.map { idxOf(it) }
    }

    /** 設定で ON のジャンル（番号）から、新しい流れ（v4）に使うジャンルの bit 集合を作る。使えるものが 1 つもなければ v4 の全部 */
    fun maskOf(enabled: List<Int>): Long {
        var m = 0L
        for (i in enabled) if (i in 0..62 && Mood.isV4(Styles.all[i].id)) m = m or (1L shl i)
        if (m == 0L) for (i in Mood.v4Styles()) m = m or (1L shl i)
        return m
    }

    private fun allowedList(mask: Long, ver: Int): List<Int> {
        val base = Mood.streamStyles(ver)
        val out = ArrayList<Int>()
        for (i in base) if (((mask shr i) and 1L) != 0L) out.add(i)
        if (out.isEmpty()) out.addAll(base)
        return out
    }

    // ---------------- 進行まわり ----------------

    /** v3 で使ってよい暗めの進行（3拍子は除く） */
    private val darkList: List<Prog> by lazy { Progressions.allV2.filter { !it.waltz && it.mood == Mood.DARK } }

    private val tokCache = ConcurrentHashMap<String, Set<String>>()

    private fun tokens(p: Prog): Set<String> {
        val c = tokCache[p.bars]
        if (c != null) return c
        val s = p.bars.trim().split(Regex("[\\s,]+")).toSet()
        tokCache[p.bars] = s
        return s
    }

    private fun progBars(p: Prog): Int = p.bars.trim().split(Regex("\\s+")).size

    private fun poolFor(styleIds: List<String>, minor: Boolean): List<Prog> {
        var l = darkList.filter { it.minor == minor && styleIds.any { id -> it.genres.contains(id) } }
        if (l.isEmpty()) l = darkList.filter { styleIds.any { id -> it.genres.contains(id) } }
        if (l.isEmpty()) l = darkList.filter { it.minor == minor }
        if (l.isEmpty()) l = darkList
        return l
    }

    /** ジャンルに合う暗めの進行を 1 つ（ときどきその場で作る） */
    private fun pickProg(rng: Random, styleIds: List<String>, minor: Boolean): Prog {
        if (rng.nextFloat() < 0.15f) {
            return Generator.generate3(Random(rng.nextLong()), minor, styleIds[0], rng.nextBoolean())
        }
        val pool = poolFor(styleIds, minor)
        return pool[rng.nextInt(pool.size)]
    }

    /** いまの進行に近い（コードがたくさん共通している）進行へ。キーはそのまま */
    private fun relatedProg(rng: Random, cur: Prog, styleIds: List<String>): Prog {
        if (rng.nextFloat() < 0.12f) {
            return Generator.generate3(Random(rng.nextLong()), cur.minor, styleIds[0], rng.nextBoolean())
        }
        val curTok = tokens(cur)
        val pool = poolFor(styleIds, cur.minor).filter { it.bars != cur.bars }
        if (pool.isEmpty()) return cur
        val scored = pool.map { p ->
            var n = 0
            for (t in tokens(p)) if (curTok.contains(t)) n++
            Pair(p, n)
        }.sortedByDescending { it.second }
        val top = if (scored.size < 6) scored.size else 6
        return scored[rng.nextInt(top)].first
    }

    // ---------------- 状態から取り出す値 ----------------

    private fun st(i: Int): Style = Styles.all[i]

    private fun sawOk(s: Style): Boolean = s.id == "edm" || s.id == "trance" || s.id == "futurebass"

    private fun keysOf(s: Style, ver: Int): IntArray {
        if (ver >= 4) {
            // v4：やわらかい音だけ（EP・パッド。ボサノバ・ネオソウル・シティポップはミュート・ギター風の PLUCK も）
            val soft = s.id == "bossa" || s.id == "neosoul" || s.id == "citypop"
            val l4 = s.keys.filter { it == Patch.EP || it == Patch.PAD || (soft && it == Patch.PLUCK) }
            return if (l4.isEmpty()) intArrayOf(Patch.EP) else l4.toIntArray()
        }
        val l = s.keys.filter { it != Patch.SUPERSAW || sawOk(s) }
        return if (l.isEmpty()) intArrayOf(Patch.EP) else l.toIntArray()
    }

    fun keysPatch(g: SegState): Int {
        val l = keysOf(st(g.src[S_KEYS]), g.ver)
        return l[g.pk[P_KEYS] % l.size]
    }

    fun padPatch(g: SegState): Int {
        val l = st(g.src[S_PAD]).pad
        return l[g.pk[P_PAD] % l.size]
    }

    fun arpPatch(g: SegState): Int {
        if (g.ver >= 4) return Patch.EP
        val l = st(g.src[S_PAD]).arp.filter { it != Patch.SUPERSAW || sawOk(st(g.src[S_PAD])) }
        return if (l.isEmpty()) Patch.EP else l[g.pk[P_ARP] % l.size]
    }

    fun sparkPatch(g: SegState): Int {
        val l = st(g.src[S_PAD]).spark
        return l[g.pk[P_SPARK] % l.size]
    }

    fun bassPatch(g: SegState): Int {
        val l = st(g.src[S_BASS]).bassVoice
        return l[g.pk[P_BVOICE] % l.size]
    }

    fun bassKind(g: SegState): Int {
        val l = st(g.src[S_BASS]).bass
        val k = l[g.pk[P_BKIND] % l.size]
        return if (k == BassK.WALTZ) BassK.SUSTAIN else k
    }

    fun compKind(g: SegState): Int {
        val l = st(g.src[S_KEYS]).comp
        val k = l[g.pk[P_COMP] % l.size]
        if (g.ver >= 4) {
            // v4：アルペジオ・ミニマルのくり返しは使わない。刻みもだいたい伸ばしにする
            if (k == Comp.STAB) return if ((g.pk[P_COMP] / 7) % 10 < 4) Comp.SUSTAIN else Comp.STAB
            return Comp.SUSTAIN
        }
        return k
    }

    fun rhythm(g: SegState): String {
        val l = st(g.src[S_KEYS]).rhythms
        return l[g.pk[P_RHY] % l.size]
    }

    fun gate(g: SegState): Float {
        val r = st(g.src[S_KEYS]).gate
        return (r.start + r.endInclusive) / 2f
    }

    fun rootless(g: SegState): Boolean = (g.pk[P_ROOTLESS] % 100) / 100f < st(g.src[S_KEYS]).rootless

    fun arpRate(g: SegState): Int =
        if (g.ver >= 4) (if (g.pk[P_ARPRATE] % 4 == 0) 2 else 4) else if (st(g.src[S_PAD]).id == "ambient") 4 else intArrayOf(2, 2, 1, 4)[g.pk[P_ARPRATE] % 4]

    /** この区間のドラムのパターン（状態だけで決まる） */
    fun drumPat(g: SegState): DrumPat {
        val ds = st(g.src[S_DRUM])
        val base = Styles.makeDrums(ds, g.sel, g.drumLv, Random(g.sel[Dr.SNARE].toLong() * 7919L + 13L), 16)
        val v = base.vel
        val sn = v[Dr.SNARE]
        val ck = v[Dr.CLAP]
        val kk = v[Dr.KICK]
        if (g.ver >= 4) {
            // v4：ハットは 8 分まで（細かい刻みなし）、シェイカーも間引く
            for (s in 0 until 16) {
                if (s % 2 == 1) {
                    v[Dr.HAT][s] = 0f
                    v[Dr.SHAKER][s] = 0f
                }
            }
        }
        val v5 = g.v5
        if (g.ver >= 5 && v5 != null && v5.drumAct < 0.35f) {
            // v5：ドラムの動きが小さいフレーズは、ハットを 4 分だけにする
            for (s in 0 until 16) if (s % 4 != 0) v[Dr.HAT][s] = 0f
        }
        val halfTime = g.half || (g.ver >= 4 && st(g.src[S_DRUM]).id == "dnb")
        if (halfTime) {
            val hasSn = sn.any { it > 0f }
            val hasCk = ck.any { it > 0f }
            for (s in 0 until 16) {
                if (s == 4 || s == 12) {
                    sn[s] = 0f
                    ck[s] = 0f
                }
            }
            if (hasSn) sn[8] = 1f
            if (hasCk) ck[8] = 0.72f
            if (kk.any { it > 0f }) {
                for (s in 9 until 16) kk[s] = 0f
                kk[0] = 1f
            }
        }
        if (g.ver < 4 && g.gh > 0 && g.drumLv >= 1 && sn.any { it > 0f }) {
            for (j in 0 until g.gh) {
                val s = 1 + ((g.sel[Dr.SNARE] % 1000) * 31 + j * 7 + 3) % 15
                if (s % 4 != 0 && sn[s] == 0f && kk[s] == 0f) sn[s] = 0.22f
            }
        }
        return base
    }

    // ---------------- 状態を作る ----------------

    /** 層の数（鳴っているもの） */
    private fun count(on: BooleanArray): Int {
        var n = 0
        for (x in on) if (x) n++
        return n
    }

    private fun midOf(r: FR): Float = (r.start + r.endInclusive) / 2f

    private fun clampF(x: Float, lo: Float, hi: Float): Float = if (x < lo) lo else if (x > hi) hi else x

    private fun chooseBars(prog: Prog, rng: Random, bridge: Boolean): Int {
        val pb = progBars(prog)
        val base = intArrayOf(4, 8, 8, 8, 12, 16)[rng.nextInt(6)]
        var b = if (pb >= base) pb else (base / pb) * pb
        if (b < 4) b = ((4 + pb - 1) / pb) * pb
        if (bridge && b < 8) b = ((8 + pb - 1) / pb) * pb
        return b
    }

    private class B(s: SegState) {
        var style = s.style
        val src = s.src.copyOf()
        var tgt = s.tgt
        var pend = s.pend
        var tonic = s.tonic
        var prog = s.prog
        var bpm = s.bpm
        val on = s.on.copyOf()
        var drumLv = s.drumLv
        val sel = s.sel.copyOf()
        var half = s.half
        var gh = s.gh
        val pk = s.pk.copyOf()
        var swing = s.swing
        var cut = s.cut
        var rev = s.rev
        var dly = s.dly
        var cho = s.cho
        var crk = s.crk
        val ver = s.ver
        var bridge = false
    }

    /** 最初の状態（k = 0） */
    fun initial(seed: Long, mask: Long, ver: Int = 3): SegState {
        val rng = Random(mix(seed, 0))
        val v4 = ver >= 4
        val al = allowedList(mask, ver)
        val style = al[rng.nextInt(al.size)]
        val s = st(style)
        val minor = rng.nextFloat() < 0.8f
        val prog = pickProg(rng, listOf(s.id), minor)
        val tonic = rng.nextInt(12)
        val r = bpmRange(style, ver)
        val bpm = r.first + rng.nextInt(r.last - r.first + 1)
        val on = booleanArrayOf(
            rng.nextFloat() < 0.9f, true, true, rng.nextFloat() < (if (v4) 0.8f else 0.65f),
            rng.nextFloat() < (if (v4) 0.1f else 0.35f), if (v4) { rng.nextFloat(); false } else rng.nextFloat() < 0.25f
        )
        val pk = IntArray(PK_N) { rng.nextInt(1000) }
        val sel = IntArray(Dr.COUNT) { rng.nextInt(1000) }
        val crkMax = clampF(s.crackle.endInclusive, 0f, 0.04f)
        val bars0 = chooseBars(prog, rng, false)
        val lv0 = 1 + rng.nextInt(2)
        val gh0 = rng.nextInt(3)
        val swing0 = pickF(s.swing, rng)
        val cut0 = 3000f + 2000f * rng.nextFloat()
        val rev0 = 0.22f + 0.18f * rng.nextFloat()
        val dly0 = 0.05f + 0.15f * rng.nextFloat()
        val cho0 = 0.15f + 0.3f * rng.nextFloat()
        val crk0 = crkMax * rng.nextFloat()
        if (v4) {
            val s4 = SegState(
                0, style, intArrayOf(style, style, style, style), -1, -1, tonic, prog, bpm,
                bars0, on, lv0 - 1, sel, false, 0, pk,
                swing0, 2400f + 900f * (cut0 - 3000f) / 2000f, 0.24f + 0.1f * (rev0 - 0.22f) / 0.18f,
                0.04f + 0.08f * (dly0 - 0.05f) / 0.15f, 0.12f + 0.2f * (cho0 - 0.15f) / 0.3f, crk0, ver
            )
            if (ver >= 5) {
                val b0 = B(s4)
                b0.prog = pickProg5(Random(mix(seed, 5_000_001)), listOf(s.id), minor)
                return finish5(b0, 0, seed, Random(mix(seed, 5_000_002)), Plan5.secOf(seed, 0))
            }
            return s4
        }
        return SegState(
            0, style, intArrayOf(style, style, style, style), -1, -1, tonic, prog, bpm,
            bars0, on, lv0, sel, false, gh0, pk, swing0, cut0, rev0, dly0, cho0, crk0
        )
    }

    /** 区間 k の状態（0 から小さな変化を重ねて作る） */
    fun stateAt(seed: Long, k: Int, mask: Long, ver: Int = 3): SegState {
        var s = initial(seed, mask, ver)
        for (i in 1..k) s = mutate(s, Random(mix(seed, i)), mask, seed)
        return s
    }

    /** 次の区間の状態 */
    fun next(seed: Long, s: SegState, mask: Long): SegState = mutate(s, Random(mix(seed, s.k + 1)), mask, seed)

    fun mutate(s: SegState, rng: Random, mask: Long, seed: Long = 0L): SegState {
        if (s.ver >= 5) return mutate5(s, rng, mask, seed)
        val b = B(s)
        if (b.pend >= 0) {
            applyPending(b, rng)
        } else {
            val n = if (b.ver >= 4) 1 + rng.nextInt(2) else 1 + rng.nextInt(3)
            var done = 0
            if (b.tgt >= 0) {
                morphStep(b, rng)
                done++
            }
            var guard = 0
            while (done < n && guard < 14) {
                guard++
                if (applyOp(b, rng, mask)) done++
            }
            if (done == 0) layerOp(b, rng)
        }
        driftBpm(b, rng)
        if (count(b.on) == 0) b.on[L_PAD] = true
        val bars = chooseBars(b.prog, rng, b.bridge)
        return SegState(
            s.k + 1, b.style, b.src, b.tgt, b.pend, b.tonic, b.prog, b.bpm, bars, b.on, b.drumLv, b.sel, b.half, b.gh,
            b.pk, b.swing, b.cut, b.rev, b.dly, b.cho, b.crk, b.ver
        )
    }

    // ---------------- v5 ----------------

    /** v5 の区間の長さ（フレーズ）：8 か 16 小節（進行の長さの倍数） */
    private fun chooseBars5(prog: Prog, rng: Random, bridge: Boolean): Int {
        val pb = progBars(prog)
        val base = if (bridge) 8 else if (rng.nextInt(10) < 5) 8 else 16
        return if (pb >= base) pb else if (base % pb == 0) base else ((base + pb - 1) / pb) * pb
    }

    /** v5 の進行：重みつきの確率でつないだ生成進行を多めに、ときどき名前つきの進行 */
    private fun pickProg5(rng: Random, styleIds: List<String>, minor: Boolean): Prog {
        if (rng.nextFloat() < 0.6f) return Harm5.make(Random(rng.nextLong()), minor, styleIds[0])
        return pickProg(rng, styleIds, minor)
    }

    /** v5 の仕上げ：エネルギーの波で層を決め、1/f の目盛り（V5）をつけて SegState にする */
    private fun finish5(b: B, k: Int, seed: Long, rng: Random, sec: IntArray): SegState {
        val bars = chooseBars5(b.prog, rng, b.bridge)
        val v = Plan5.build(seed, k, st(b.src[S_DRUM]).id, bars, sec, b.bridge)
        if (b.pend < 0) {
            val e = v.energy
            val amb = st(b.style).id == "ambient"
            b.on[L_SPARK] = false
            b.on[L_DRUM] = e > (if (amb) 0.6f else 0.28f) && v.drumAct > 0.2f
            b.on[L_BASS] = e > (if (amb) 0.4f else 0.18f)
            b.on[L_KEYS] = e >= 0.12f
            b.on[L_PAD] = if (e > 0.75f) rng.nextBoolean() else true
            if (e <= 0.5f) b.on[L_ARP] = false
            if (!(b.on[L_KEYS] || b.on[L_PAD])) b.on[L_PAD] = true
            b.drumLv = if (e > 0.6f) 1 else 0
        }
        b.cut = clampF(2000f + 1500f * v.bright, 2000f, 3500f)
        b.rev = clampF(0.2f + 0.18f * v.space, 0.2f, 0.38f)
        b.dly = clampF(0.04f + 0.08f * v.space, 0.03f, 0.14f)
        return SegState(
            k, b.style, b.src, b.tgt, b.pend, b.tonic, b.prog, b.bpm, bars, b.on, b.drumLv, b.sel, b.half, b.gh,
            b.pk, b.swing, b.cut, b.rev, b.dly, b.cho, b.crk, b.ver, v
        )
    }

    /**
     * v5 の区間（フレーズ）の変化。場面の頭（2〜4 フレーズごと）では大きく変える（進行・キー・ジャンル・グルーヴ）。
     * それ以外のフレーズでは 1〜2 個の小さな変化（ドラム・ベース・コンピング・音色）。層・明るさ・空間は 1/f とエネルギーの波で決まる
     */
    private fun mutate5(s: SegState, rng: Random, mask: Long, seed: Long): SegState {
        val b = B(s)
        val k = s.k + 1
        val sec = Plan5.secOf(seed, k)
        val newSec = sec[1] == 0
        if (b.pend >= 0) {
            applyPending(b, rng)
        } else {
            if (b.tgt >= 0) morphStep(b, rng)
            if (newSec) {
                val n = 1 + rng.nextInt(2)
                var done = 0
                var guard = 0
                while (done < n && guard < 12) {
                    guard++
                    when (rng.nextInt(6)) {
                        0, 1 -> {
                            b.prog = pickProg5(rng, styleIds(b), b.prog.minor)
                            done++
                        }
                        2 -> {
                            keyOp(b, rng)
                            done++
                        }
                        3 -> if (genreOp(b, rng, mask)) done++
                        4 -> {
                            b.pk[P_COMP] = rng.nextInt(1000)
                            b.pk[P_RHY] = rng.nextInt(1000)
                            b.pk[P_BPAT1] = rng.nextInt(1000)
                            b.pk[P_BPAT2] = rng.nextInt(1000)
                            done++
                        }
                        else -> {
                            b.half = !b.half
                            for (j in b.sel.indices) b.sel[j] = rng.nextInt(1000)
                            done++
                        }
                    }
                }
            } else {
                val n = 1 + rng.nextInt(2)
                for (j in 0 until n) {
                    when (rng.nextInt(5)) {
                        0 -> drumOp(b, rng)
                        1 -> bassOp(b, rng)
                        2, 3 -> compOp(b, rng)
                        else -> timbreOp(b, rng)
                    }
                }
            }
        }
        driftBpm(b, rng)
        return finish5(b, k, seed, rng, sec)
    }

    private fun driftBpm(b: B, rng: Random) {
        val r = bpmRange(if (b.tgt >= 0) b.tgt else b.style, b.ver)
        if (b.bpm < r.first) {
            b.bpm += minOf(3, r.first - b.bpm)
        } else if (b.bpm > r.last) {
            b.bpm -= minOf(3, b.bpm - r.last)
        } else if (rng.nextFloat() < 0.35f) {
            val d = (if (rng.nextBoolean()) 1 else -1) * (1 + rng.nextInt(2))
            b.bpm = (b.bpm + d).coerceIn(r.first, r.last)
        }
    }

    /** つなぎ（パッドだけ）の区間のあと：ジャンルとテンポをここで切り替える */
    private fun applyPending(b: B, rng: Random) {
        val ns = b.pend
        val s = st(ns)
        b.style = ns
        for (i in b.src.indices) b.src[i] = ns
        b.tgt = -1
        b.pend = -1
        val r = bpmRange(ns, b.ver)
        b.bpm = r.first + rng.nextInt(r.last - r.first + 1)
        for (i in b.pk.indices) b.pk[i] = rng.nextInt(1000)
        for (i in b.sel.indices) b.sel[i] = rng.nextInt(1000)
        b.half = false
        b.swing = pickF(s.swing, rng)
        b.prog = pickProg(rng, listOf(s.id), b.prog.minor)
        b.crk = clampF(b.crk, 0f, clampF(s.crackle.endInclusive, 0f, 0.04f))
    }

    /** ジャンルの移り変わり：層の元ジャンルを 1 つずつ入れ替える */
    private fun morphStep(b: B, rng: Random) {
        val left = ArrayList<Int>()
        for (i in b.src.indices) if (b.src[i] != b.tgt) left.add(i)
        if (left.isNotEmpty()) {
            val i = left[rng.nextInt(left.size)]
            b.src[i] = b.tgt
            when (i) {
                S_DRUM -> {
                    for (j in b.sel.indices) b.sel[j] = rng.nextInt(1000)
                    b.half = false
                }
                S_BASS -> {
                    b.pk[P_BKIND] = rng.nextInt(1000)
                    b.pk[P_BVOICE] = rng.nextInt(1000)
                    b.pk[P_BPAT1] = rng.nextInt(1000)
                    b.pk[P_BPAT2] = rng.nextInt(1000)
                }
                S_KEYS -> {
                    b.pk[P_COMP] = rng.nextInt(1000)
                    b.pk[P_RHY] = rng.nextInt(1000)
                    b.pk[P_KEYS] = rng.nextInt(1000)
                    b.pk[P_ROOTLESS] = rng.nextInt(1000)
                }
                else -> {
                    b.pk[P_PAD] = rng.nextInt(1000)
                    b.pk[P_ARP] = rng.nextInt(1000)
                    b.pk[P_SPARK] = rng.nextInt(1000)
                    b.pk[P_ARPRATE] = rng.nextInt(1000)
                }
            }
        }
        var all = true
        for (x in b.src) if (x != b.tgt) all = false
        if (all) {
            val s = st(b.tgt)
            b.style = b.tgt
            b.tgt = -1
            b.swing = pickF(s.swing, rng)
            b.crk = clampF(b.crk, 0f, clampF(s.crackle.endInclusive, 0f, 0.04f))
            if (rng.nextFloat() < 0.6f) b.prog = relatedProg(rng, b.prog, listOf(s.id))
        }
    }

    private fun styleIds(b: B): List<String> {
        val out = ArrayList<String>()
        out.add(st(b.style).id)
        if (b.tgt >= 0) out.add(st(b.tgt).id)
        return out
    }

    /** 1 つの変化。実際に何か変えたら true */
    private fun applyOp(b: B, rng: Random, mask: Long): Boolean {
        val r = rng.nextInt(100)
        return when {
            r < 20 -> layerOp(b, rng)
            r < 36 -> drumOp(b, rng)
            r < 47 -> bassOp(b, rng)
            r < 58 -> compOp(b, rng)
            r < 71 -> timbreOp(b, rng)
            r < 83 -> {
                b.prog = relatedProg(rng, b.prog, styleIds(b))
                true
            }
            r < 87 -> keyOp(b, rng)
            r < 95 -> genreOp(b, rng, mask)
            else -> if (b.ver >= 4) layerOp(b, rng) else stripOp(b, rng)
        }
    }

    /** 層を 1 つ足す／減らす（足す・減らすときは数小節かけて音量が変わる） */
    private fun layerOp(b: B, rng: Random): Boolean {
        if (b.ver >= 4) return layerOp4(b, rng)
        val cnt = count(b.on)
        val addBias = if (cnt <= 2) 0.85f else if (cnt >= 5) 0.15f else 0.5f
        val offs = ArrayList<Int>()
        val ons = ArrayList<Int>()
        for (i in b.on.indices) if (b.on[i]) ons.add(i) else offs.add(i)
        if ((rng.nextFloat() < addBias && offs.isNotEmpty()) || ons.size <= 1) {
            if (offs.isEmpty()) return false
            b.on[offs[rng.nextInt(offs.size)]] = true
            return true
        }
        val i = ons[rng.nextInt(ons.size)]
        b.on[i] = false
        val harm = b.on[L_KEYS] || b.on[L_PAD] || b.on[L_ARP] || b.on[L_SPARK]
        if (!harm && rng.nextFloat() > 0.3f) {
            b.on[i] = true
            return false
        }
        return true
    }

    /** v4 の層の足し引き。足すのはパッド・コード・ベース・ドラムだけ（アルペジオはごくまれ、きらめきは使わない） */
    private fun layerOp4(b: B, rng: Random): Boolean {
        val offs = ArrayList<Int>()
        val ons = ArrayList<Int>()
        for (i in 0..L_ARP) if (b.on[i]) ons.add(i) else offs.add(i)
        if (b.on[L_SPARK]) b.on[L_SPARK] = false
        val addBias = if (ons.size <= 2) 0.85f else if (ons.size >= 4) 0.2f else 0.5f
        if ((rng.nextFloat() < addBias && offs.isNotEmpty()) || ons.size <= 1) {
            if (offs.isEmpty()) return false
            val i = offs[rng.nextInt(offs.size)]
            if (i == L_ARP && rng.nextFloat() > 0.2f) return false
            b.on[i] = true
            return true
        }
        val i = ons[rng.nextInt(ons.size)]
        b.on[i] = false
        if (!(b.on[L_KEYS] || b.on[L_PAD])) {
            b.on[i] = true
            return false
        }
        return true
    }

    private fun drumOp(b: B, rng: Random): Boolean {
        if (!b.on[L_DRUM]) return false
        when (rng.nextInt(7)) {
            0 -> b.sel[Dr.HAT] = rng.nextInt(1000)
            1 -> b.sel[Dr.KICK] = rng.nextInt(1000)
            2 -> b.sel[Dr.SNARE] = rng.nextInt(1000)
            3 -> b.gh = if (b.ver >= 4) 0 else (b.gh + (if (rng.nextBoolean()) 1 else -1)).coerceIn(0, 3)
            4 -> b.drumLv = (b.drumLv + (if (rng.nextBoolean()) 1 else -1)).coerceIn(0, if (b.ver >= 4) 1 else 2)
            5 -> {
                if (rng.nextFloat() < 0.45f) b.half = !b.half else b.sel[Dr.SHAKER] = rng.nextInt(1000)
            }
            else -> {
                val inst = intArrayOf(Dr.CLAP, Dr.SHAKER, Dr.RIM, Dr.OHAT)[rng.nextInt(4)]
                b.sel[inst] = rng.nextInt(1000)
            }
        }
        return true
    }

    private fun bassOp(b: B, rng: Random): Boolean {
        if (!b.on[L_BASS]) return false
        val i = intArrayOf(P_BKIND, P_BPAT1, P_BPAT2, P_BVOICE)[rng.nextInt(4)]
        b.pk[i] = rng.nextInt(1000)
        return true
    }

    private fun compOp(b: B, rng: Random): Boolean {
        if (!b.on[L_KEYS] && !b.on[L_ARP]) return false
        val i = intArrayOf(P_COMP, P_RHY, P_KEYS, P_ARPRATE, P_ARP, P_ROOTLESS)[rng.nextInt(6)]
        b.pk[i] = rng.nextInt(1000)
        return true
    }

    /** 音色（フィルター・リバーブ・ディレイ・コーラス・クラックル・スイング）を少しだけずらす */
    private fun timbreOp(b: B, rng: Random): Boolean {
        val s = st(b.style)
        val n = 1 + rng.nextInt(2)
        if (b.ver >= 4) {
            // v4：ずらしは小さく、フィルターは低めのまま
            for (j in 0 until n) {
                val sg = if (rng.nextBoolean()) 1f else -1f
                when (rng.nextInt(6)) {
                    0 -> b.cut = clampF(b.cut + sg * (120f + 200f * rng.nextFloat()), 2000f, 3400f)
                    1 -> b.rev = clampF(b.rev + sg * 0.02f, 0.22f, 0.36f)
                    2 -> b.dly = clampF(b.dly + sg * 0.02f, 0.03f, 0.14f)
                    3 -> b.cho = clampF(b.cho + sg * 0.04f, 0.1f, 0.35f)
                    4 -> b.crk = clampF(b.crk + sg * 0.004f, 0f, clampF(s.crackle.endInclusive, 0f, 0.03f))
                    else -> b.swing = clampF(b.swing + sg * 0.015f, s.swing.start, s.swing.endInclusive)
                }
            }
            return true
        }
        for (j in 0 until n) {
            val sg = if (rng.nextBoolean()) 1f else -1f
            when (rng.nextInt(6)) {
                0 -> b.cut = clampF(b.cut + sg * (300f + 600f * rng.nextFloat()), 2600f, 5200f)
                1 -> b.rev = clampF(b.rev + sg * 0.05f, 0.2f, 0.45f)
                2 -> b.dly = clampF(b.dly + sg * 0.04f, 0.03f, 0.25f)
                3 -> b.cho = clampF(b.cho + sg * 0.08f, 0.12f, 0.5f)
                4 -> b.crk = clampF(b.crk + sg * 0.008f, 0f, clampF(s.crackle.endInclusive, 0f, 0.04f))
                else -> b.swing = clampF(b.swing + sg * 0.03f, s.swing.start, s.swing.endInclusive)
            }
        }
        return true
    }

    /** 転調：平行調（相対）・5 度上下・半音上げ（まれ） */
    private fun keyOp(b: B, rng: Random): Boolean {
        val r = rng.nextFloat()
        if (r < 0.4f) {
            val minor = !b.prog.minor
            val t0 = b.tonic
            b.tonic = if (b.prog.minor) (b.tonic + 3) % 12 else (b.tonic + 9) % 12
            b.prog = pickProg(rng, styleIds(b), minor)
            // 進行の長調・短調が食い違ったときは、キーを元に戻す
            if (b.prog.minor != minor) b.tonic = t0
        } else if (r < 0.85f) {
            b.tonic = (b.tonic + (if (rng.nextBoolean()) 7 else 5)) % 12
        } else if (b.ver >= 4) {
            b.tonic = (b.tonic + 7) % 12
        } else {
            b.tonic = (b.tonic + 1) % 12
        }
        return true
    }

    /** ジャンルの移り変わりを始める（テンポが合わないときは、パッドだけの「つなぎ」を通す） */
    private fun genreOp(b: B, rng: Random, mask: Long): Boolean {
        if (b.tgt >= 0 || b.pend >= 0) return false
        val al = allowedList(mask, b.ver)
        var cand = neighbors(b.style, b.ver).filter { al.contains(it) }
        if (cand.isEmpty()) cand = al.filter { it != b.style }
        if (cand.isEmpty()) return false
        val t = cand[rng.nextInt(cand.size)]
        val r = bpmRange(t, b.ver)
        val diff = if (b.bpm < r.first) r.first - b.bpm else if (b.bpm > r.last) b.bpm - r.last else 0
        if (diff <= 12) {
            b.tgt = t
        } else {
            b.pend = t
            b.bridge = true
            for (i in b.on.indices) b.on[i] = false
            b.on[L_PAD] = true
            if (rng.nextFloat() < 0.3f) b.on[L_KEYS] = true
            if (b.ver >= 4) b.on[L_KEYS] = true
        }
        return true
    }

    /** ドラムだけ／パッドだけ（アンビエント）の時間（めったに起きない） */
    private fun stripOp(b: B, rng: Random): Boolean {
        if (rng.nextFloat() < 0.5f) {
            for (i in b.on.indices) b.on[i] = false
            b.on[L_DRUM] = true
        } else {
            for (i in b.on.indices) b.on[i] = false
            b.on[L_PAD] = true
            if (rng.nextBoolean()) b.on[L_ARP] = true
        }
        return true
    }

    // ---------------- 表示用 ----------------

    fun keyName(g: SegState): String {
        val t = Theory.noteName(g.tonic, Theory.useFlats(g.tonic, g.prog.minor))
        return if (g.prog.minor) t + "m" else t
    }

    /** 画面に出す「いまの状態」。barIn は区間の中の小節、stepPos はその小節の中の位置（16 分単位） */
    fun nowPlaying(
        seed: Long, mask: Long, g: SegState, rp: Theory.ResolvedProg, ui: List<ChordUi>, progLine: String,
        barIn: Int, stepPos: Float, playing: Boolean, bands: FloatArray
    ): NowPlaying {
        val loopBar = barIn % rp.bars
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
        val dOnly = g.on[L_DRUM] && !g.on[L_BASS] && !g.on[L_KEYS] && !g.on[L_PAD] && !g.on[L_ARP] && !g.on[L_SPARK]
        val morph = if (g.pend >= 0) "→ ${st(g.pend).ja}（つなぎ中）" else if (g.tgt >= 0) "→ ${st(g.tgt).ja}" else ""
        val key = keyName(g)
        return NowPlaying(
            playing = playing,
            title = "${st(g.style).ja} · $key",
            seed = seed,
            ver = g.ver,
            seg = g.k,
            mask = mask,
            drumsOnly = dOnly,
            genre = st(g.style).ja,
            keyName = key,
            bpm = g.bpm,
            timeSig = "4/4",
            sectionName = "",
            progName = if (dOnly) "ドラムだけ" else g.prog.nameJa,
            progAlt = if (dOnly) "Drums only" else g.prog.nameAlt,
            progDesc = "",
            progLine = if (dOnly) "" else progLine,
            songs = emptyList(),
            uses = "",
            generated = g.prog.generated,
            chords = ui,
            chordIndex = if (dOnly) -1 else idx,
            chordFrac = if (dOnly) 0f else frac,
            bassPc = if (dOnly) -1 else slot.chord.bassPc(),
            tonesPc = if (dOnly) IntArray(0) else slot.chord.pcs(),
            flats = Theory.useFlats(g.tonic, g.prog.minor),
            progress = 0f,
            stream = true,
            barsLeft = g.bars - barIn - 1,
            morph = morph,
            spectrum = bands
        )
    }

    /** 再生前の表示用 */
    fun preview(seed: Long, k: Int, mask: Long, ver: Int = 3): NowPlaying {
        if (ver >= 18) return Stream18.preview(seed, k, mask, ver)
        if (ver >= 10) return Stream10.preview(seed, k, mask, ver >= 11, ver >= 12, ver >= 13, ver >= 14, ver >= 15, ver >= 16, ver >= 17)
        if (ver >= 9) return Stream9.preview(seed, k, mask)
        if (ver >= 8) return Stream8.preview(seed, k, mask)
        if (ver >= 7) return Stream7.preview(seed, k, mask)
        if (ver >= 6) return Stream6.preview(seed, k, mask)
        val g = stateAt(seed, k, mask, ver)
        val rp = Theory.resolve(g.prog, g.tonic, 16)
        val flats = Theory.useFlats(g.tonic, g.prog.minor)
        val ui = rp.slots.map { ChordUi(it.chord.symbol(flats), it.degree, it.func, it.nuance, it.bar) }
        return nowPlaying(seed, mask, g, rp, ui, chordLine(ui), 0, 0f, false, FloatArray(24))
    }
}
