package app.tapeibgm

/**
 * v23：ミックスと編曲の立て直し（中身は v22 と同じ曲。音量・定位・送り・4 小節ごとの出し入れだけを変える）。
 * 判断は h10（salt 2300〜2399）だけで、古い Random は引かない。ver≤22 はこのファイルを通らない。
 */
object Mix23 {
    // ---- バスの音量（tools/headless で測って決めた値）----
    const val KICK = 0.31f
    const val BASS = 1.28f
    const val HAT = 3.2f
    const val PERC = 0.31f
    const val CLAP = 0.62f
    const val HOOK = 1.66f
    const val ATMO = 0.6f
    const val FX = 0.5f
    const val RUMBLE = 0.35f

    /** 約 90Hz より下を下げる量 */
    const val LOW_CUT = 0.25f

    /** 中高域の左右の広がり（低音には掛けない） */
    const val WIDTH = 0.98f

    /** 2.5〜6kHz をおさえはじめる大きさ（v21 の Tame21） */
    const val TAME = 0.07f

    /** 出口の音量 */
    const val OUT = 2.02f
}

/** 4 小節ぶんの編成。値は v22 の音量への倍率 */
class Cell23(
    val hat: Float, val open: Float, val perc: Float, val clap: Float, val hook: Float,
    /** ベースのフィルターの開き 0〜1 */
    val bright: Float,
    /** 16 分の細かいハットを足す */
    val hat16: Boolean,
    /** 返事のダブ・コードを足す */
    val answer: Boolean
)

object Arr23 {
    // 2 つ（8 小節）でひとまとまり。8 小節ごとに上ものの量がはっきり変わり、中の 4 小節は小さく動く
    private val CELLS = arrayOf(
        // ハットを引いて、打楽器と低音
        Cell23(0.88f, 0.75f, 1f, 1f, 0.6f, 0.3f, false, false),
        Cell23(0.85f, 0.7f, 0.8f, 1f, 1f, 0.55f, false, true),
        // 全部入り＋16 分
        Cell23(1f, 1f, 1f, 1f, 0.65f, 0.6f, true, false),
        Cell23(1f, 1f, 0.7f, 1f, 0.45f, 0.75f, true, false),
        // 引き算：フックとベースを聞かせる
        Cell23(0.82f, 0.65f, 0.35f, 0.3f, 1f, 0.1f, false, false),
        Cell23(0.9f, 0.75f, 0.55f, 1f, 1f, 0.9f, false, true),
        // 戻して押し出す
        Cell23(1f, 0.9f, 1f, 1f, 0.9f, 0.45f, true, false),
        Cell23(1f, 1f, 1f, 1f, 1f, 1f, false, true)
    )

    /** GROOVE の前の区間など、出し入れをしないときの編成 */
    val PLAIN = Cell23(1f, 1f, 1f, 1f, 1f, 0.35f, false, false)

    fun cell(t: Track18, rb: Int, key: Int, span: Int = 4): Cell23 {
        if (rb < t.tG1 || rb >= t.tOut || (rb >= t.tBrk && rb < t.tDrop)) return PLAIN
        val drop = t.tDrop > t.tBrk && rb >= t.tDrop
        val from = if (drop) t.tDrop else t.tG1
        val k = (rb - from) / span
        // DROP の頭は全部入り。それ以外は曲ごとにずらした順で回す
        if (drop) return CELLS[(k + 2) % CELLS.size]
        val shift = (h10(0, key, 2300) * 4f).toInt() * 2 % CELLS.size
        return CELLS[(k + shift) % CELLS.size]
    }
}
