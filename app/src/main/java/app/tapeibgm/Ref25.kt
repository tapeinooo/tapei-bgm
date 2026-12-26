package app.tapeibgm

import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min

/**
 * v25：参考曲の型を、ムードに合わせて選ぶ。型の「激しさ」(0〜1) を型の中身だけから決め、
 * ムードの目標に近い型ほど選ばれやすくする。判断は今までどおり h10（salt 2400〜2401）だけ。ver≤24 は Ref24Pick の古い式のまま。
 */
object Ref25 {
    /** ムード 0=おまかせ 1=集中 2=ノリ 3=チル 4=ディープ 5=おやすみ の、目標の激しさ */
    private val TARGET = floatArrayOf(0.40f, 0.35f, 0.65f, 0.25f, 0.40f, 0.15f)
    private const val GROOVE = 2

    fun target(mood: Int): Float = TARGET[mood.coerceIn(0, TARGET.size - 1)]

    /** ノリ以外は落ち着いたムード（激しい型を外し、テンポと刻みをおさえる） */
    fun calm(mood: Int): Boolean = mood != GROOVE

    private val cache = HashMap<String, Float>()

    /** 内蔵の型は中身が変わらないので、番号ごとに 1 回だけ計算する（覚えた型は軽いのでそのつど） */
    @Synchronized
    fun intensityOf(id: String, data: JSONObject): Float =
        if (id.startsWith("p")) cache.getOrPut(id) { intensity(data) } else intensity(data)

    /** 型の激しさ 0〜1：テンポ・キック・ハット・打楽器・クラップ・ベース・フック・変化の速さ・ランブル */
    fun intensity(d: JSONObject): Float {
        val bpm = ((d.optDouble("bpm", 124.0).toFloat() - 123f) / 5f).coerceIn(0f, 1f)
        val kickO = d.optJSONObject("kick")
        val kick = when (kickO?.optString("character")) {
            "punchy" -> 0.9f
            "tight" -> 0.75f
            "deep" -> 0.1f
            else -> 0.2f
        }
        val hatsO = d.optJSONObject("hats")
        val closed = ((count(hatsO?.optJSONArray("closed")) - 4) / 12f).coerceIn(0f, 1f)
        val open = min(1f, count(hatsO?.optJSONArray("open")) / 4f)
        val hats = 0.65f * closed + 0.35f * open

        val percO = d.optJSONObject("perc")
        val pn = count(percO?.optJSONArray("grid"))
        val kind = when (percO?.optString("kind")) {
            "ride", "metal" -> 1f
            "shaker" -> if (pn >= 12) 1f else 0.6f
            "toms" -> 0.7f
            "rim" -> 0.6f
            else -> 0.55f
        }
        val perc = min(1f, pn / 12f) * kind
        val clap = min(1f, count(d.optJSONArray("clap")) / 4f)

        val bassO = d.optJSONObject("bass")
        val grid = bassO?.optJSONArray("grid")
        val per16 = count(grid) * 16f / max(16, grid?.length() ?: 16)
        val gate = when (bassO?.optString("gate")) {
            "short" -> 1f
            "long" -> 0f
            else -> 0.5f
        }
        val bass = 0.7f * ((per16 - 4f) / 8f).coerceIn(0f, 1f) + 0.3f * gate

        val hook = when (d.optJSONObject("hook")?.optString("kind")) {
            "seq" -> 1f
            "ping" -> 0.8f
            "pad" -> 0.1f
            else -> 0.3f
        }
        val change = when (d.optJSONObject("energy")?.optInt("changeBars", 8)) {
            4 -> 1f
            16 -> 0f
            else -> 0.35f
        }
        val rumble = min(1f, (kickO?.optDouble("rumble", 0.0)?.toFloat() ?: 0f) / 0.6f)

        return (0.20f * bpm + 0.14f * kick + 0.18f * hats + 0.15f * perc + 0.05f * clap +
            0.15f * bass + 0.08f * hook + 0.03f * change + 0.02f * rumble).coerceIn(0f, 1f)
    }

    private fun count(a: JSONArray?): Int {
        if (a == null) return 0
        var n = 0
        for (i in 0 until a.length()) if (a.optInt(i, 0) > 0) n++
        return n
    }

    /** 点 s（👍 で増え、👎 で減る）の重み */
    fun likeMul(s: Int): Float = if (s >= 0) 1f + min(s, 5) * 0.4f else max(0.1f, 1f + 0.3f * s)

    /** ムードに対する型の重み。0 ならそのムードでは使わない */
    fun weight(likes: Int, intensity: Float, mood: Int): Float {
        val t = target(mood)
        if (calm(mood) && intensity > t + 0.35f) return 0f
        val x = (intensity - t) / 0.18f
        return likeMul(likes) * exp(-x * x)
    }

    /** 16 分まで刻む型を、強いところ（なければ 8 分の位置）だけにする */
    fun thin(a: IntArray): IntArray {
        if (a.count { it > 0 } <= 4 || a.indices.none { it % 2 == 1 && a[it] > 0 }) return a
        var m = 0
        for (v in a) if (v > m) m = v
        val acc = IntArray(a.size) { if (a[it] >= m * 0.85f) a[it] else 0 }
        val n = acc.count { it > 0 }
        return if (n in 2..8) acc else IntArray(a.size) { if (it % 2 == 0) a[it] else 0 }
    }
}
