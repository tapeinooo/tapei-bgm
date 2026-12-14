package app.tapeibgm

/**
 * v11：DJ へのリクエスト（目標の形）。流れはこの形へ 1 フレーズごとに近づく（Plan10.v11Update）。
 * 並び：BL・BH=テンポの帯 DN=密度(0〜2) EV=大きな出来事の起こりやすさ MU=小さな変化の多さ HT=ハイハットなど高い打楽器の量
 * NT=ネタを許す割合 KK=キックの存在感(0〜1)、FL..=味の重み（合計 1）
 */
object Req10 {
    const val BL = 0
    const val BH = 1
    const val DN = 2
    const val EV = 3
    const val MU = 4
    const val HT = 5
    const val NT = 6
    const val KK = 7
    const val FL = 8
    const val SIZE = 16

    val names = arrayOf("おまかせ", "集中", "ノリ", "チル", "ディープ", "おやすみ")
    val en = arrayOf("AUTO", "FOCUS", "GROOVE", "CHILL", "DEEP", "SLEEP")
    val icons = arrayOf("🎲", "🎯", "🔥", "🌿", "🌑", "🌙")
    val ids = arrayOf("auto", "focus", "groove", "chill", "deep", "sleep")

    fun idOf(s: String): Int = ids.indexOf(s)

    private fun vec(bl: Float, bh: Float, dn: Float, ev: Float, mu: Float, ht: Float, nt: Float, kk: Float, fl: FloatArray): FloatArray {
        val v = FloatArray(SIZE)
        v[BL] = bl
        v[BH] = bh
        v[DN] = dn
        v[EV] = ev
        v[MU] = mu
        v[HT] = ht
        v[NT] = nt
        v[KK] = kk
        var s = 0f
        for (x in fl) s += x
        if (s <= 0f) s = 1f
        for (i in 0 until Fl10.N) v[FL + i] = (if (i < fl.size) fl[i] else 0f) / s
        return v
    }

    // 味の並び：micro deep dub clicky hood rolling percussive acid
    private val FOCUS = vec(120f, 123f, 1.0f, 0.6f, 0.6f, 0.9f, 0f, 1f, floatArrayOf(0.35f, 0.25f, 0.05f, 0.15f, 0f, 0.15f, 0.05f, 0f))
    private val GROOVE = vec(125f, 128f, 1.8f, 1.4f, 1.4f, 1.15f, 0.8f, 1f, floatArrayOf(0.12f, 0f, 0f, 0.05f, 0.15f, 0.30f, 0.25f, 0.13f))
    private val CHILL = vec(118f, 121f, 0.5f, 0.7f, 0.7f, 0.6f, 0.7f, 0.85f, floatArrayOf(0.10f, 0.35f, 0.40f, 0f, 0f, 0.10f, 0.05f, 0f))
    private val DEEP = vec(119f, 123f, 0.8f, 0.8f, 0.6f, 0.7f, 0.5f, 0.95f, floatArrayOf(0.05f, 0.45f, 0.40f, 0f, 0f, 0.05f, 0f, 0.05f))
    private val SLEEP_FL = floatArrayOf(0.05f, 0.5f, 0.45f, 0f, 0f, 0f, 0f, 0f)

    /** モード（1〜5）の目標。e はおやすみの勢い（1→0） */
    fun target(mode: Int, e: Float): FloatArray = when (mode) {
        1 -> FOCUS
        2 -> GROOVE
        3 -> CHILL
        4 -> DEEP
        else -> {
            val x = if (e < 0f) 0f else if (e > 1f) 1f else e
            vec(116f, 116f + 2f * x, 0.2f + 1.0f * x, 0.3f + 0.3f * x, 0.4f + 0.3f * x, 0.15f + 0.45f * x, 0.1f * x, 0.05f + 0.75f * x, SLEEP_FL)
        }
    }
}
