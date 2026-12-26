package app.tapeibgm

/** --stems 用のバスごとの音量。全部 1 なら元の音と完全に同じ（patch.py が差し込んだ掛け算の係数） */
object Stem {
    var kick = 1f
    var bass = 1f
    var hat = 1f
    var perc = 1f
    var hook = 1f
    var atmo = 1f
    var fx = 1f

    val names = listOf("kick", "bass", "hats", "perc", "hook", "atmo", "fx")

    /** name のグループだけを残す。null なら全部 */
    fun solo(name: String?) {
        fun g(n: String) = if (name == null || name == n) 1f else 0f
        kick = g("kick"); bass = g("bass"); hat = g("hats"); perc = g("perc"); hook = g("hook"); atmo = g("atmo"); fx = g("fx")
    }
}
