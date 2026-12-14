package app.tapeibgm

import kotlin.random.Random

/**
 * v6：場面（シーン）の流れ。すべて (startSeed, 場面番号, mask) だけで決まる。
 * 場面 1 つ = ジャンル・テンポ・キー・モード・音色・ドラムのキット・音の質感・空間をそろえた 3〜7 分のかたまり。
 * 次の場面はコントラスト・スケジューラが選び、つなぎ方（Trans6）は 2 つの場面の組み合わせから選ぶ。
 */

/** 場面ごとの音の質感。ローファイ（ダスティ）の場面だけ暗い・テープ・クラックルを使い、ほかはクリーンで開いた音 */
class Tone6(
    /** マスターのローパス（Hz） */
    val cut: Float,
    /** 高域の空気感（シェルフの量） */
    val air: Float,
    /** 全体の傾き（＋で明るい） */
    val tilt: Float,
    val wow: Float,
    val sat: Float,
    val crk: Float,
    val crush: Boolean,
    val rev: Float,
    val room: Float,
    val damp: Float,
    val dly: Float,
    val dlyFb: Float,
    val dlyBeats: Float,
    val dlyDamp: Float,
    val cho: Float,
    /** ステレオの幅（サイドの量） */
    val width: Float,
    val sc: Float,
    /** ハットの音量（低めでも暗くはしない） */
    val hatG: Float,
    /** 音色の暗さ（1 で明るい） */
    val dark: Float
)

class Scene6(
    val idx: Int,
    val gi: Int,
    val g: G6,
    val label: String,
    val tonic: Int,
    val mode: Int,
    val bpm: Int,
    val swing: Float,
    val drums: Int,
    val dusty: Boolean,
    val bars: Int,
    val tmpl: Int,
    val prog: Prog,
    val tone: Tone6,
    val sel: IntArray,
    val keysPatch: Int,
    val bassPatch: Int,
    val bassKind: Int,
    val epF: Int,
    val padF: Int,
    val bassF: Int,
    val kit: Int
) {
    /** 音の系統。ダスティな場面は 2（ローファイ） */
    val fam: Int get() = if (dusty) 2 else g.fam
    val feel: Int get() = if (g.half) bpm / 2 else bpm
    /** テンポの帯 0=ゆっくり 1=ふつう 2=はやめ */
    val band: Int get() = if (feel < 80) 0 else if (feel < 100) 1 else 2
    val swingI: Int get() = if (swing > 0.12f) 1 else 0
    val progKey: String get() {
        val t = prog.bars.trim().split(Regex("\\s+"))
        return if (t.size >= 2) t[0] + " " + t[1] else t[0]
    }
}

/** 場面と場面のつなぎ方 */
class Trans6(
    val type: Int,
    /** 前の場面の最後の何小節がつなぎの区間か（空白の小節をのぞく） */
    val core: Int,
    /** 次の場面と重なる小節数（0 なら重ならない） */
    val ov: Int,
    /** 前の場面が終わったあとの、余韻だけの小節数 */
    val gap: Int,
    val flip: Int,
    val pivot: Theory.Chord?,
    val keyClose: Boolean
) {
    val label: String get() = "つなぎ：" + NAMES[type]

    companion object {
        const val DJ = 0
        const val DRUM = 1
        const val PAD = 2
        const val FILT = 3
        const val ECHO = 4
        const val TEMPO = 5
        const val KEY = 6
        val NAMES = arrayOf("DJミックス", "ドラムつなぎ", "パッドのつなぎ", "フィルターつなぎ", "エコーアウト", "倍テン・半テンのつなぎ", "ピボットコード")
    }
}

/** 層ごとの入りと出（アレンジのテンプレート）。入りは 2〜4 小節かけてなめらかに */
class Arr6(val bars: Int, val fade: Int) {
    val en = IntArray(6)
    val ex = IntArray(6) { bars }
    val en2 = IntArray(6) { -1 }
    val ex2 = IntArray(6) { bars }

    private fun ramp(lb: Int, a: Int, b: Int): Float {
        val x = lb + 0.5f
        var g = (x - a) / fade
        if (g < 0f) g = 0f
        if (g > 1f) g = 1f
        if (b < bars) {
            var d = (b - x) / fade
            if (d < 0f) d = 0f
            if (d > 1f) d = 1f
            if (d < g) g = d
        }
        return g
    }

    /** 層 l の、場面の中の小節 lb での音量 0〜1 */
    fun gain(l: Int, lb: Int): Float {
        var g = ramp(lb, en[l], ex[l])
        if (en2[l] >= 0) {
            val g2 = ramp(lb, en2[l], ex2[l])
            if (g2 > g) g = g2
        }
        return g
    }
}

object Harm6 {
    private class T(val to: Array<String>, val w: FloatArray)

    private fun t(vararg p: Pair<String, Float>): T = T(Array(p.size) { p[it].first }, FloatArray(p.size) { p[it].second })

    private val DORIAN: Map<String, T> = mapOf(
        "Im7" to t("IV7" to 3f, "bVIIM7" to 2f, "IIm7" to 1.5f, "bIIIM7" to 1.2f, "Vm7" to 1f),
        "IV7" to t("Im7" to 3f, "bVIIM7" to 2f, "IIm7" to 1.5f, "bIIIM7" to 1f),
        "IIm7" to t("Im7" to 2.5f, "IV7" to 2f, "bIIIM7" to 1f, "bVIIM7" to 1f),
        "bVIIM7" to t("Im7" to 2.5f, "IV7" to 2f, "bIIIM7" to 1.5f, "IIm7" to 1f),
        "bIIIM7" to t("bVIIM7" to 2f, "IV7" to 2f, "Im7" to 2f, "IIm7" to 1f),
        "Vm7" to t("IV7" to 2f, "Im7" to 2f, "bVIIM7" to 1.5f)
    )

    private val LYDIAN: Map<String, T> = mapOf(
        "IM7" to t("IIIm7" to 2f, "VIm7" to 2f, "IVM7" to 2f, "II7" to 1.5f, "VM7" to 1f),
        "II7" to t("IM7" to 2.5f, "VM7" to 1.5f, "IIIm7" to 1.5f),
        "IIIm7" to t("VIm7" to 3f, "IVM7" to 2f, "IM7" to 1f),
        "VIm7" to t("IVM7" to 2.5f, "IIm7" to 1.5f, "IM7" to 2f, "IIIm7" to 1f),
        "IIm7" to t("V7" to 2f, "IM7" to 2f, "IVM7" to 1.5f),
        "V7" to t("IM7" to 3f, "VIm7" to 1.5f),
        "IVM7" to t("IM7" to 2.5f, "IIIm7" to 2f, "VIm7" to 2f, "bVIIM7" to 1f),
        "bVIIM7" to t("IM7" to 3f, "IVM7" to 2f),
        "VM7" to t("IVM7" to 2f, "IM7" to 2f, "VIm7" to 1.5f)
    )

    private fun pick(rng: Random, tb: T): String {
        var sum = 0f
        for (w in tb.w) sum += w
        var r = rng.nextFloat() * sum
        for (i in tb.w.indices) {
            r -= tb.w[i]
            if (r <= 0f) return tb.to[i]
        }
        return tb.to[tb.to.size - 1]
    }

    /** モード別の進行（0=ドリアン 1=エオリアン 2=リディアン 3=マイナー9th）。1・3 は v5 の重みつき進行を使う */
    fun make(rng: Random, mode: Int, gid: String): Prog {
        if (mode == 1 || mode == 3) return Harm5.make(rng, true, gid)
        val table = if (mode == 0) DORIAN else LYDIAN
        val starts = if (mode == 0) arrayOf("Im7", "Im7", "IIm7", "bIIIM7") else arrayOf("IM7", "IM7", "IIIm7", "IVM7")
        val n = if (rng.nextInt(100) < 55) 4 else 8
        val bars = ArrayList<String>()
        var cur = starts[rng.nextInt(starts.size)]
        bars.add(cur)
        while (bars.size < n) {
            val tb = table[cur]
            cur = if (tb == null) bars[0] else if (bars.size % 2 == 1 && bars.size < n - 1 && rng.nextFloat() < 0.12f) cur else pick(rng, tb)
            // 最後の小節は、先頭へ戻りやすいように
            if (bars.size == n - 1 && tb != null && rng.nextFloat() < 0.6f) {
                val back = ArrayList<String>()
                for (c in tb.to) {
                    val nt = table[c]
                    if (c == bars[0] || (nt != null && nt.to.contains(bars[0]))) back.add(c)
                }
                if (back.isNotEmpty()) cur = back[rng.nextInt(back.size)]
            }
            bars.add(cur)
        }
        val kind = if (mode == 0) "ドリアン" else "リディアン"
        return Prog(
            "gen6", "生成進行（$kind）", "Generated ($kind)", "$kind の色でつないだ進行", emptyList(), listOf(gid),
            mode == 0, bars.joinToString(" "), "", false, true
        )
    }
}

object Plan6 {
    val MODE_JA = arrayOf("ドリアン", "エオリアン", "リディアン", "マイナー9th")

    private fun pickBpm(rng: Random, g: G6, prev: Scene6?): Int {
        val lo = g.bpmLo
        val hi = g.bpmHi
        if (prev != null) {
            val r = rng.nextFloat()
            if (r < 0.35f) {
                // 前の場面に近いテンポ（DJミックスがしやすい）
                val a = maxOf(lo, prev.bpm - 6)
                val b = minOf(hi, prev.bpm + 6)
                if (a <= b) return a + rng.nextInt(b - a + 1)
            } else if (r < 0.5f) {
                // 2 倍・半分の関係（倍テン・半テンのつなぎがしやすい）
                val t = if (rng.nextBoolean()) prev.bpm * 2 else prev.bpm / 2
                val a = maxOf(lo, t - 4)
                val b = minOf(hi, t + 4)
                if (a <= b) return a + rng.nextInt(b - a + 1)
            }
        }
        return lo + rng.nextInt(hi - lo + 1)
    }

    private fun fr(rng: Random, a: Float, b: Float): Float = a + (b - a) * rng.nextFloat()

    /** 場面の音の質感。ダスティな場面だけ暗い・テープ・クラックル。ほかはジャンルごとのクリーンな設定 */
    private fun toneFor(g: G6, dusty: Boolean, rng: Random): Tone6 {
        if (dusty) {
            return Tone6(
                fr(rng, 3200f, 4800f), 0f, fr(rng, -0.2f, -0.05f), fr(rng, 0.5f, 1f), fr(rng, 0.4f, 0.8f),
                fr(rng, 0.01f, 0.03f), rng.nextFloat() < 0.35f, fr(rng, 0.18f, 0.28f), 0.7f, 0.5f,
                fr(rng, 0.05f, 0.12f), 0.35f, 0.75f, 0.3f, fr(rng, 0.15f, 0.3f), fr(rng, 0.8f, 0.95f), 0f, 0.32f, 0.6f
            )
        }
        var cut = fr(rng, 12000f, 17000f)
        var air = fr(rng, 0.25f, 0.5f)
        var tilt = fr(rng, 0f, 0.2f)
        var wow = 0f
        var sat = 0.05f
        var rev = fr(rng, 0.16f, 0.26f)
        var room = fr(rng, 0.78f, 0.9f)
        var damp = fr(rng, 0.15f, 0.3f)
        var dly = fr(rng, 0.06f, 0.14f)
        var dlyFb = 0.32f
        var dlyBeats = 0.75f
        var dlyDamp = 0.45f
        var cho = fr(rng, 0.15f, 0.35f)
        var width = fr(rng, 1.05f, 1.3f)
        var sc = 0f
        var hatG = fr(rng, 0.36f, 0.46f)
        var dark = 1f
        when (g.id) {
            "neosoul" -> {
                cut = fr(rng, 9000f, 12000f); wow = 0.15f; sat = 0.25f; cho = fr(rng, 0.3f, 0.4f); dark = 0.85f; tilt = fr(rng, -0.05f, 0.08f)
            }
            "nujazz" -> {
                cut = fr(rng, 9000f, 12500f); wow = 0.05f; rev = fr(rng, 0.18f, 0.24f); tilt = fr(rng, -0.05f, 0.06f); dark = 0.9f; hatG = 0.4f
            }
            "bossa" -> {
                cut = fr(rng, 11000f, 14000f); rev = fr(rng, 0.15f, 0.22f); cho = fr(rng, 0.1f, 0.2f); dark = 0.95f
            }
            "citypop" -> {
                cho = fr(rng, 0.4f, 0.55f); width = fr(rng, 1.2f, 1.35f); air = fr(rng, 0.4f, 0.55f)
            }
            "house" -> {
                sc = 0.3f; hatG = 0.42f; dly = fr(rng, 0.08f, 0.16f)
            }
            "dubtechno" -> {
                cut = fr(rng, 8500f, 11000f); dly = fr(rng, 0.26f, 0.34f); dlyFb = 0.66f; dlyBeats = 0.75f; dlyDamp = 0.18f
                rev = fr(rng, 0.18f, 0.24f); sc = 0.22f; hatG = 0.4f; cho = fr(rng, 0.05f, 0.15f); tilt = fr(rng, -0.08f, 0.04f)
            }
            "downtempo" -> {
                cut = fr(rng, 7000f, 9500f); wow = 0.2f; sat = 0.3f; rev = fr(rng, 0.2f, 0.28f); damp = 0.35f; dark = 0.8f; tilt = -0.05f
            }
            "futuregarage" -> {
                rev = fr(rng, 0.28f, 0.36f); room = 0.9f; cho = fr(rng, 0.3f, 0.4f); width = fr(rng, 1.3f, 1.45f); sc = 0.12f; dly = fr(rng, 0.1f, 0.18f)
            }
            "chillwave" -> {
                cho = fr(rng, 0.5f, 0.65f); rev = fr(rng, 0.26f, 0.34f); width = fr(rng, 1.3f, 1.45f); air = fr(rng, 0.45f, 0.6f)
            }
            "ambient" -> {
                cho = fr(rng, 0.35f, 0.45f); rev = fr(rng, 0.38f, 0.46f); room = 0.95f; width = fr(rng, 1.3f, 1.45f); air = fr(rng, 0.45f, 0.6f)
                dly = fr(rng, 0.14f, 0.22f); dlyFb = 0.45f
            }
            "balearic" -> {
                air = fr(rng, 0.3f, 0.45f); cho = fr(rng, 0.2f, 0.3f); sc = 0.1f; rev = fr(rng, 0.2f, 0.26f)
            }
            "broken" -> {
                cut = fr(rng, 10000f, 14000f); sat = 0.15f; wow = 0.05f; sc = 0.08f
            }
        }
        return Tone6(cut, air, tilt, wow, sat, 0f, false, rev, room, damp, dly, dlyFb, dlyBeats, dlyDamp, cho, width, sc, hatG, dark)
    }

    private fun candidate(rng: Random, i: Int, gi: Int, prev: Scene6?, dustyOk: Boolean, hist: List<Scene6>): Scene6 {
        val g = Genres6.all[gi]
        val dusty = dustyOk && (g.dusty >= 1f || rng.nextFloat() < g.dusty)
        val mode = g.modes[rng.nextInt(g.modes.size)]
        val bpm = pickBpm(rng, g, prev)
        val drums = g.drumOpts[rng.nextInt(g.drumOpts.size)]
        val swing = pickF(g.style.swing, rng)
        val tonic = if (prev != null && rng.nextFloat() < 0.55f) (prev.tonic + intArrayOf(5, 7, 3, 9, 2, 10)[rng.nextInt(6)]) % 12 else rng.nextInt(12)
        var prog = Harm6.make(Random(rng.nextLong()), mode, g.id)
        // 直近の場面と同じ進行の出だしは避ける
        for (t in 0 until 4) {
            val key = prog.bars.trim().split(Regex("\\s+")).let { if (it.size >= 2) it[0] + " " + it[1] else it[0] }
            if (hist.none { it.progKey == key }) break
            prog = Harm6.make(Random(rng.nextLong()), mode, g.id)
        }
        val st = g.style
        val keysPatch = g.keysP[rng.nextInt(g.keysP.size)]
        val bassPatch = g.bassP[rng.nextInt(g.bassP.size)]
        val bk = st.bass[rng.nextInt(st.bass.size)]
        val bassKind = if (bk == BassK.WALTZ) BassK.SUSTAIN else bk
        var epF = rng.nextInt(4)
        var padF = rng.nextInt(4)
        var bassF = rng.nextInt(4)
        var kit = rng.nextInt(4)
        if (prev != null) {
            if (epF == prev.epF) epF = (epF + 1) % 4
            if (padF == prev.padF) padF = (padF + 1) % 4
            if (kit == prev.kit) kit = (kit + 1) % 4
        }
        val sel = IntArray(Dr.COUNT) { rng.nextInt(1000) }
        val tmpl = if (drums == 0) (if (rng.nextInt(4) == 0) 0 else 3) else rng.nextInt(3)
        val secs = 200f + 220f * rng.nextFloat()
        var bars = ((secs * bpm / 240f / 8f) + 0.5f).toInt() * 8
        if (bars < 56) bars = 56
        if (bars > 240) bars = 240
        val tone = toneFor(g, dusty, rng)
        val label = if (g.id == "nujazz" && dusty) "ほこりっぽいジャズホップ"
        else if (g.id == "downtempo" && dusty) "くすんだトリップホップ"
        else g.labels[rng.nextInt(g.labels.size)]
        return Scene6(
            i, gi, g, label, tonic, mode, bpm, swing, drums, dusty, bars, tmpl, prog, tone, sel, keysPatch, bassPatch, bassKind,
            epF, padF, bassF, kit
        )
    }

    private fun diff(a: Scene6, b: Scene6): Int {
        var n = 0
        if (a.band != b.band) n++
        if (a.drums != b.drums) n++
        if (a.fam != b.fam) n++
        if (a.mode != b.mode) n++
        if (a.swingI != b.swingI) n++
        return n
    }

    /**
     * コントラスト・スケジューラ：直前の場面と 2〜3 個以上ちがい（テンポの帯・ドラム・音の系統・モード・スウィング）、
     * 直近 5 場面と同じジャンル・同じ進行の出だしを避け、ダスティ（ローファイ）な場面は 5 場面に 1 つまでにする。
     */
    fun nextScene(seed: Long, mask: Long, i: Int, hist: List<Scene6>): Scene6 {
        val rng = Random(StreamGen.mix(seed xor 0x6A11L, i))
        val al = Genres6.allowed(mask)
        val prev = if (hist.isEmpty()) null else hist[hist.size - 1]
        val recent = if (hist.size > 5) hist.subList(hist.size - 5, hist.size) else hist
        // ダスティなジャンルしか選べないときだけ、上限をゆるめる
        val dustyOk = recent.none { it.dusty } || al.all { Genres6.all[it].dusty >= 1f }
        var pool = al.filter { gi -> recent.none { it.gi == gi } }
        if (pool.isEmpty()) pool = al.filter { gi -> prev == null || prev.gi != gi }
        if (pool.isEmpty()) pool = al
        var best: Scene6? = null
        var bestScore = -1000f
        val tries = if (prev == null) 1 else 8
        for (t in 0 until tries) {
            var gi = pool[rng.nextInt(pool.size)]
            // ダスティなジャンルしかなく、上限に達しているときは別のものを探す
            if (!dustyOk && Genres6.all[gi].dusty >= 1f) {
                val alt = pool.filter { Genres6.all[it].dusty < 1f }
                if (alt.isNotEmpty()) gi = alt[rng.nextInt(alt.size)]
                else {
                    val alt2 = al.filter { Genres6.all[it].dusty < 1f }
                    if (alt2.isNotEmpty()) gi = alt2[rng.nextInt(alt2.size)]
                }
            }
            val sc = candidate(rng, i, gi, prev, dustyOk, recent)
            var score = rng.nextFloat() * 3f
            if (prev != null) {
                val d = diff(prev, sc)
                score += d * 10f
                if (d < 2) score -= 25f
                if (prev.mode == sc.mode) score -= 3f
                if (prev.g.id == sc.g.id) score -= 15f
            }
            if (sc.dusty && !dustyOk) score -= 100f
            if (score > bestScore) {
                bestScore = score
                best = sc
            }
        }
        return best!!
    }

    // ---------------- つなぎ ----------------

    private fun scaleSet(mode: Int): BooleanArray {
        val s = when (mode) {
            0 -> intArrayOf(0, 2, 3, 5, 7, 9, 10)
            2 -> intArrayOf(0, 2, 4, 6, 7, 9, 11)
            else -> intArrayOf(0, 2, 3, 5, 7, 8, 10)
        }
        val out = BooleanArray(12)
        for (x in s) out[x] = true
        return out
    }

    /** 2 つのキーに共通する和音（キーピボット）。どちらの音階にも収まる音が多いコードを選ぶ */
    private fun pivotChord(a: Scene6, b: Scene6, rng: Random): Theory.Chord {
        val sa = scaleSet(a.mode)
        val sb = scaleSet(b.mode)
        val quals = arrayOf("m7", "M7", "7", "m9", "M9")
        var best = Theory.Chord(a.tonic, "m7")
        var bestScore = -1000f
        for (r in 0 until 12) {
            for (q in quals) {
                val c = Theory.Chord(r, q)
                var score = rng.nextFloat() * 0.5f
                for (pc in c.pcs()) {
                    score += if (sa[((pc - a.tonic) % 12 + 12) % 12]) 1f else -3f
                    score += if (sb[((pc - b.tonic) % 12 + 12) % 12]) 1f else -3f
                }
                if (score > bestScore) {
                    bestScore = score
                    best = c
                }
            }
        }
        return best
    }

    /** 場面 a から b へのつなぎ方。テンポ差・ドラムの有無・キーの関係から点数をつけ、少し乱数を混ぜて選ぶ。直前と同じ種類は避ける */
    fun makeTrans(seed: Long, i: Int, a: Scene6, b: Scene6, last: Int): Trans6 {
        val rng = Random(StreamGen.mix(seed xor 0x7A25L, i))
        val diff = kotlin.math.abs(a.bpm - b.bpm)
        val ratio = b.bpm.toFloat() / a.bpm.toFloat()
        val flip = if (ratio in 1.75f..2.25f) 1 else if (ratio in 0.44f..0.57f) -1 else 0
        val dk = ((b.tonic - a.tonic) % 12 + 12) % 12
        val keyClose = dk == 0 || dk == 5 || dk == 7 || dk == 3 || dk == 9
        val sc = FloatArray(7) { -1f }
        if (a.drums >= 1 && b.drums >= 1 && diff <= 8) sc[Trans6.DJ] = 5f + (if (a.drums == 2 && b.drums == 2) 2f else 0f)
        if (a.drums >= 1) sc[Trans6.DRUM] = 3f + (if (diff <= 14) 1f else 0f) + (if (b.drums >= 1) 1f else 0f)
        sc[Trans6.PAD] = 3f + (if (a.drums == 0 || b.drums == 0) 2f else 0f) + (if (a.fam != b.fam) 1f else 0f)
        sc[Trans6.FILT] = 3f + (if (a.fam != b.fam) 1f else 0f) + (if (diff > 10) 1f else 0f)
        sc[Trans6.ECHO] = 2.5f + (if (diff > 20) 2f else 0f)
        if (flip != 0 && a.drums >= 1 && b.drums >= 1) sc[Trans6.TEMPO] = 7f
        if (a.tonic != b.tonic) sc[Trans6.KEY] = 3f + (if (keyClose) 0f else 1f)
        var type = Trans6.PAD
        var bs = -1000f
        for (t in 0 until 7) {
            if (sc[t] < 0f || t == last) continue
            val s = sc[t] * (0.6f + 0.8f * rng.nextFloat())
            if (s > bs) {
                bs = s
                type = t
            }
        }
        return when (type) {
            Trans6.DJ -> {
                val ov = if (a.bars >= 120 && b.bars >= 120 && rng.nextBoolean()) 24 else 16
                Trans6(type, ov, ov, 0, 0, null, keyClose)
            }
            Trans6.DRUM -> Trans6(type, if (rng.nextBoolean()) 4 else 8, 0, 0, 0, null, keyClose)
            Trans6.PAD -> Trans6(type, 4, 0, 0, 0, null, keyClose)
            Trans6.FILT -> Trans6(type, 8, 8, 0, 0, null, keyClose)
            Trans6.ECHO -> {
                val gap = 1 + rng.nextInt(2)
                Trans6(type, 2, 0, gap, 0, null, keyClose)
            }
            Trans6.TEMPO -> Trans6(type, 4, 4, 0, flip, null, keyClose)
            else -> Trans6(type, 2, 0, 0, 0, pivotChord(a, b, rng), keyClose)
        }
    }

    // ---------------- アレンジのテンプレート ----------------

    const val LK = 0
    const val LH = 1
    const val LB = 2
    const val LC = 3
    const val LP = 4
    const val LT = 5
    private const val NEVER = 100000

    /**
     * 場面ごとのアレンジ：0=ひとつの音から層を足していき、終わり近くで引く 1=ほぼ全部で始まり、まん中で一度ひいて立て直す
     * 2=ドラムなしの導入からグルーヴが入り、終わりはドラム＋ベース 3=ゆっくり広がる、まばらなまま
     */
    fun buildArr(sc: Scene6, tr: Trans6, trIn: Trans6?, rng: Random): Arr6 {
        val L = sc.bars
        val a = Arr6(L, 2 + rng.nextInt(3))
        val dr = sc.drums > 0
        val big = tr.type == Trans6.DJ || tr.type == Trans6.FILT
        val limit = L - tr.core - 12
        var tmpl = sc.tmpl
        if (!dr && tmpl != 0) tmpl = 3
        if (dr && tmpl == 3) tmpl = 0
        // DJミックス・フィルターつなぎで入ってくる場面は、層の出入りをつなぎが決めるので、最初からそろえておく
        if (dr && trIn != null && (trIn.type == Trans6.DJ || trIn.type == Trans6.FILT)) tmpl = 1
        if (!dr) {
            a.en[LK] = NEVER
            a.en[LH] = NEVER
        }
        val keep: IntArray = when (tr.type) {
            Trans6.DRUM, Trans6.TEMPO -> intArrayOf(LK, LH, LB)
            Trans6.ECHO -> intArrayOf(LC)
            Trans6.PAD -> intArrayOf(LP)
            Trans6.KEY -> intArrayOf(LC, LP, LB)
            else -> intArrayOf(LK, LH, LB, LC, LP, LT)
        }
        val active = ArrayList<Int>()
        for (l in 0 until 6) if (a.en[l] != NEVER) active.add(l)
        when (tmpl) {
            0 -> {
                val cand = ArrayList<Int>()
                cand.add(LP)
                cand.add(LC)
                if (dr) cand.add(LK)
                val st = cand[rng.nextInt(cand.size)]
                val rest = active.filter { it != st }.shuffled(rng)
                var step = (L / 2) / (if (rest.isEmpty()) 1 else rest.size)
                step = (step / 4) * 4
                if (step < 8) step = 8
                if (step > 16) step = 16
                for (l in active) a.en[l] = 0
                for (j in rest.indices) a.en[rest[j]] = minOf((j + 1) * step, limit)
                if (!big) {
                    var k = 0
                    for (l in rest.shuffled(rng)) {
                        if (k >= 2) break
                        if (keep.contains(l)) continue
                        val e = L - tr.core - 6 - 4 * k
                        if (e > a.en[l] + 12) {
                            a.ex[l] = e
                            k++
                        }
                    }
                }
            }
            1 -> {
                for (l in active) a.en[l] = 0
                a.en[LT] = minOf(16, L / 4)
                val bk = ((L * 0.45f).toInt() / 8) * 8
                val len = if (rng.nextBoolean()) 8 else 12
                val tg = if (dr) intArrayOf(LH, LK, LB) else intArrayOf(LC, LB)
                val back = if (dr) intArrayOf(4, 0, 2) else intArrayOf(0, 2)
                for (j in tg.indices) {
                    val l = tg[j]
                    a.ex[l] = bk
                    a.en2[l] = bk + len + back[j]
                }
            }
            2 -> {
                val intro = if (L >= 120) 24 else 16
                a.en[LP] = 0
                a.en[LC] = 0
                a.en[LT] = 4
                a.en[LK] = intro
                a.en[LB] = intro
                a.en[LH] = intro + 8
                if (!big) {
                    val out = maxOf(intro + 20, L - tr.core - 12)
                    a.ex[LC] = out
                    a.ex[LP] = out + 4
                    a.ex[LT] = out + 2
                }
            }
            else -> {
                a.en[LP] = 0
                a.en[LT] = 8
                a.en[LC] = 16
                a.en[LB] = minOf(32, limit)
                if (dr) {
                    a.en[LH] = minOf(40, limit)
                    if (sc.drums == 2) a.en[LK] = minOf(48, limit)
                    else a.en[LK] = NEVER
                }
            }
        }
        if (dr && trIn != null && trIn.type == Trans6.TEMPO) {
            a.en[LK] = 0
            a.en[LH] = 0
        }
        return a
    }
}

/** 場面の列。(seed, mask) だけで決まる。場面 i までを順に作る（軽い）。つなぎ trs[i] は場面 i → i+1 */
class Seq6(val seed: Long, val mask: Long) {
    private val scenes = ArrayList<Scene6>()
    private val trs = ArrayList<Trans6>()

    private fun extend() {
        val n = scenes.size
        val s = Plan6.nextScene(seed, mask, n, scenes)
        if (n >= 1) {
            val last = if (trs.isEmpty()) -1 else trs[trs.size - 1].type
            trs.add(Plan6.makeTrans(seed, n - 1, scenes[n - 1], s, last))
        }
        scenes.add(s)
    }

    fun scene(i: Int): Scene6 {
        while (scenes.size <= i) extend()
        return scenes[i]
    }

    /** 場面 i から i+1 へのつなぎ */
    fun trans(i: Int): Trans6 {
        scene(i + 1)
        return trs[i]
    }
}
