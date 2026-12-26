package app.tapeibgm

import org.json.JSONArray
import org.json.JSONObject

/**
 * 参考曲から覚えた「曲の型」1 つ。data は RefSchema.sanitize を通した形だけが入る（範囲も長さもそろっている）。
 * likes は、あとでこの型から作った曲が「いい」と言われた回数（曲作りで使うようになってから増える）。
 */
data class RefStyle(
    val id: String,
    val name: String,
    val url: String,
    val startSec: Int,
    val createdAt: Long,
    val enabled: Boolean,
    val likes: Int,
    val data: JSONObject
) {
    val bpm: Float get() = data.optDouble("bpm", 124.0).toFloat()
    val mode: String get() = data.optString("mode", "aeolian")

    /** ベースの 1 小節目（16 ステップの強さ 0〜127） */
    fun bassBar(): IntArray {
        val a = data.optJSONObject("bass")?.optJSONArray("grid")
        return IntArray(16) { a?.optInt(it, 0) ?: 0 }
    }

    fun toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("name", name)
        .put("url", url)
        .put("startSec", startSec)
        .put("createdAt", createdAt)
        .put("enabled", enabled)
        .put("likes", likes)
        .put("data", data)

    companion object {
        fun fromJson(o: JSONObject): RefStyle? {
            val id = o.optString("id")
            val data = o.optJSONObject("data")
            if (id.isEmpty() || data == null) return null
            return RefStyle(
                id, o.optString("name"), o.optString("url"), o.optInt("startSec", 0),
                o.optLong("createdAt", 0L), o.optBoolean("enabled", true), o.optInt("likes", 0), data
            )
        }
    }
}

/** 型の決まった形。AI の返事に足りないものがあれば無難な値にし、長さ・範囲をそろえる */
object RefSchema {
    /** ベースとフックの音程（根音からの半音）で使ってよいもの */
    val DEGREES = intArrayOf(0, 3, 5, 7, 10, 12, -5, -2)

    /** ベースの音が 2 つ未満の返事だけは捨てる（null） */
    fun sanitize(src: JSONObject): JSONObject? {
        val bass = obj(src, "bass")
        val raw = bass.optJSONArray("grid")
        val len = if ((raw?.length() ?: 0) >= 24) 32 else 16
        val bassGrid = velocities(raw, len)
        if (bassGrid.count { it > 0 } < 2) return null

        val kick = obj(src, "kick")
        val hats = obj(src, "hats")
        val perc = obj(src, "perc")
        val hook = obj(src, "hook")
        val atmo = obj(src, "atmo")
        val energy = obj(src, "energy")
        val hookGrid = velocities(hook.optJSONArray("grid"), 16)
        val bars = num(energy, "changeBars", 8.0, 1.0, 64.0)

        return JSONObject()
            .put("name", cleanName(src.optString("name")))
            .put("bpm", num(src, "bpm", 124.0, 118.0, 132.0))
            .put("swing", num(src, "swing", 0.0, 0.0, 0.2))
            .put("mode", word(src, "mode", listOf("aeolian", "phrygian", "dorian")))
            .put(
                "bass", JSONObject()
                    .put("grid", arr(bassGrid))
                    .put("deg", arr(degrees(bass.optJSONArray("deg"), bassGrid)))
                    .put("gate", word(bass, "gate", listOf("short", "mid", "long")))
                    .put("register", word(bass, "register", listOf("low", "mid")))
                    .put("glide", bass.optBoolean("glide", false))
            )
            .put(
                "kick", JSONObject()
                    .put("character", word(kick, "character", listOf("round", "punchy", "deep", "tight")))
                    .put("rumble", num(kick, "rumble", 0.1, 0.0, 1.0))
            )
            .put(
                "hats", JSONObject()
                    .put("closed", arr(velocities(hats.optJSONArray("closed"), 16)))
                    .put("open", arr(velocities(hats.optJSONArray("open"), 16)))
            )
            .put("clap", arr(velocities(src.optJSONArray("clap"), 16)))
            .put(
                "perc", JSONObject()
                    .put("kind", word(perc, "kind", listOf("toms", "conga", "shaker", "rim", "ride", "metal")))
                    .put("grid", arr(velocities(perc.optJSONArray("grid"), 16)))
            )
            .put(
                "hook", JSONObject()
                    .put("kind", word(hook, "kind", listOf("none", "stab", "seq", "pad", "ping")))
                    .put("grid", arr(hookGrid))
                    .put("deg", arr(degrees(hook.optJSONArray("deg"), hookGrid)))
                    .put("chord", word(hook, "chord", listOf("none", "m7", "m9", "quartal")))
            )
            .put(
                "atmo", JSONObject()
                    .put("hum", num(atmo, "hum", 0.2, 0.0, 1.0))
                    .put("noise", num(atmo, "noise", 0.2, 0.0, 1.0))
            )
            .put(
                "energy", JSONObject()
                    .put("changeBars", if (bars < 6.0) 4 else if (bars < 12.0) 8 else 16)
                    .put("breakdown", energy.optBoolean("breakdown", false))
            )
            .put("tags", tags(src.optJSONArray("tags")))
    }

    private fun obj(o: JSONObject, k: String): JSONObject = o.optJSONObject(k) ?: JSONObject()

    private fun num(o: JSONObject, k: String, def: Double, lo: Double, hi: Double): Double {
        val v = o.optDouble(k, def)
        return if (v.isNaN() || v.isInfinite()) def else v.coerceIn(lo, hi)
    }

    /** 決まった言葉のどれか（知らなければ先頭） */
    private fun word(o: JSONObject, k: String, allowed: List<String>): String {
        val v = o.optString(k).trim().lowercase()
        return if (v in allowed) v else allowed[0]
    }

    private fun arr(a: IntArray): JSONArray {
        val out = JSONArray()
        for (v in a) out.put(v)
        return out
    }

    /** 長さをそろえて 0〜127 に。全部が 1 以下（0/1 や 0〜1 の小数で返ってきた）なら広げる */
    private fun velocities(a: JSONArray?, len: Int): IntArray {
        val d = DoubleArray(len) { i ->
            val v = a?.optDouble(i, 0.0) ?: 0.0
            if (v.isNaN() || v < 0.0) 0.0 else v
        }
        var max = 0.0
        for (v in d) if (v > max) max = v
        val scale = if (max > 0.0 && max <= 1.0) 110.0 else 1.0
        return IntArray(len) { (d[it] * scale).toInt().coerceIn(0, 127) }
    }

    /** 音のないステップは 0。音程はオクターブを寄せてから、いちばん近い使える音へ */
    private fun degrees(a: JSONArray?, grid: IntArray): IntArray = IntArray(grid.size) { i ->
        if (grid[i] == 0) 0 else snap(a?.optInt(i, 0) ?: 0)
    }

    private fun snap(v: Int): Int {
        var d = v.coerceIn(-48, 48)
        while (d > 12) d -= 12
        while (d < -5) d += 12
        var best = 0
        for (x in DEGREES) if (Math.abs(x - d) < Math.abs(best - d)) best = x
        return best
    }

    private fun cleanName(s: String): String {
        val n = s.filter { it in ' '..'~' }.trim().take(20).trim()
        return if (n.isEmpty()) "DEEP TYPE" else n.uppercase()
    }

    private fun tags(a: JSONArray?): JSONArray {
        val out = JSONArray()
        if (a == null) return out
        for (i in 0 until a.length()) {
            val t = a.optString(i).lowercase().filter { it in 'a'..'z' || it in '0'..'9' || it == ' ' || it == '-' }.trim().take(16)
            if (t.isNotEmpty()) out.put(t)
            if (out.length() >= 5) break
        }
        return out
    }
}
