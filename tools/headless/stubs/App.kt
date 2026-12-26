package app.tapeibgm

/** headless 用スタブ：画面まわり（Pixel.kt の PixText、Engine.kt の Engine）のうち、音の計算が参照する口だけ */
object PixText {
    val flavour = arrayOf("MICRO", "DEEP", "DUB", "CLICK", "JACK", "ROLL", "PERC", "ACID")
    fun tag(ja: String): String = ""
    fun laneName(l: LaneUi): String = l.en
    fun laneDesign(l: LaneUi): String = ""
}

/** v1・v2 の曲（SongRenderer）の表示用だけで使う。v18 以降の再生では呼ばれない */
object Engine {
    fun buildState(plan: SongPlan, pos: Int, playing: Boolean, bands: FloatArray): NowPlaying = NowPlaying()
}
