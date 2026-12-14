package app.tapeibgm

/**
 * 明るさの印（v3 の「明るい曲は要らない」ルール）。
 * DARK ＝ 暗め・切ない・都会の夜・クール・夢見る短調系（v3 の流れに使ってよい）
 * BRIGHT ＝ 明るい・楽しい・ハッピーな系（v3 では使わない。v1・v2 の曲づくりには関係しない）
 */
object Mood {
    const val DARK = 0
    const val BRIGHT = 1

    /** 長調でも、都会的で切ない・夢見る色として v3 で使ってよい進行（短調の進行は無条件で DARK） */
    private val DARK_MAJOR: Set<String> = setOf(
        "marusa", "marusa_a", "marusa_b", "marusa_c",
        "oudou", "oudou_sus", "oudou_251", "oudou_pass", "oudou_9", "royal2",
        "lofi_iv", "6251", "jazz436", "citypop1", "sdm", "parallel", "gyaku",
        "neosoul1", "neosoul2", "rhodes", "p2516", "bmelo2", "bmelo3",
        "ambient1", "lydian1", "lydian2", "pedal_tonic", "vamp_maj", "vamp_sus", "ukg2",
        "backdoor", "backdoor2", "tritone", "tritone2", "jt_lofi2", "autumn", "leaves_major",
        "dim_pass", "cliche_major", "ii_v_i"
    )

    /** v3 で使う暗めの進行（生成進行 gen3 もここに入る）。明るい長調・ミクソリディアン・カノン系・EDMアンセムなどは入らない */
    fun of(p: Prog): Int {
        if (p.id == "gen3" || p.id == "gen5") return DARK
        if (p.minor) return DARK
        return if (DARK_MAJOR.contains(p.id)) DARK else BRIGHT
    }

    /**
     * ジャンルの印。v3 の流れに使えるのは DARK のものだけ。
     * 除いたもの：ジャズワルツ（3拍子）とファンク・ディスコだけ。EDM・トランス・フューチャーベース・ミニマル・ミュージックは
     * v3 では暗い版（短調・モード、控えめなテンポ、スーパーソウなし）として使う。
     */
    fun ofStyle(id: String): Int = when (id) {
        "lofi", "citypop", "neosoul", "bossa", "house", "ambient", "dnb", "mtechno", "synthwave", "garage",
        "edm", "minimal", "trance", "futurebass" -> DARK
        else -> BRIGHT
    }

    /** v4（おだやかな BGM）で使うジャンル。EDM・トランス・フューチャーベース・ミニマル・ミュージック・シンセウェイヴ・UKガラージは使わない */
    private val V4_IDS: Set<String> = setOf("lofi", "neosoul", "citypop", "ambient", "house", "mtechno", "bossa", "dnb")

    fun isV4(id: String): Boolean = V4_IDS.contains(id)

    fun v4Styles(): List<Int> {
        val out = ArrayList<Int>()
        for (i in Styles.all.indices) if (isV4(Styles.all[i].id)) out.add(i)
        return out
    }

    /** ver ごとに流れに使えるジャンルの番号 */
    fun streamStyles(ver: Int): List<Int> = if (ver >= 4) v4Styles() else v3Styles()

    /** v3 の流れに使えるジャンルの番号（Styles.all の位置） */
    fun v3Styles(): List<Int> {
        val out = ArrayList<Int>()
        for (i in Styles.all.indices) if (Styles.all[i].mood == DARK) out.add(i)
        return out
    }
}
