package app.tapeibgm

import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar

/** 時間帯の文脈（v13）：朝・昼・夕方・夜・深夜 × 平日・週末。評価や聞いたものに添える */
object Ctx {
    val bucketId = arrayOf("morning", "day", "evening", "night", "lateNight")
    val bucketJa = arrayOf("朝", "昼", "夕方", "夜", "深夜")

    fun bucketOf(h: Int): Int = when {
        h in 5..10 -> 0
        h in 11..16 -> 1
        h in 17..21 -> 2
        h >= 22 || h <= 1 -> 3
        else -> 4
    }

    /** いまの文脈の番号（0〜9。5 以上は週末） */
    fun now(): Int {
        val c = Calendar.getInstance()
        val d = c.get(Calendar.DAY_OF_WEEK)
        val we = d == Calendar.SATURDAY || d == Calendar.SUNDAY
        return bucketOf(c.get(Calendar.HOUR_OF_DAY)) + (if (we) 5 else 0)
    }

    fun bucket(cx: Int): Int = ((cx % 5) + 5) % 5

    fun weekend(cx: Int): Boolean = cx >= 5

    fun label(cx: Int): String = (if (weekend(cx)) "weekend " else "weekday ") + bucketId[bucket(cx)]
}

/** 組み合わせ（ペア）の目印。「~K3+B2」のように、種類順（K・B・S・P）に並べる */
internal fun typeOrd10(k: String): Int = when (k.firstOrNull()) {
    'K', 'W' -> 0
    'B', 'A' -> 1
    'S', 'J' -> 2
    'M', 'C', 'X', 'H', 'L', 'Y', 'Z', 'Q' -> 4
    else -> 3
}

internal fun pairKey10(a: String, b: String): String {
    val ao = typeOrd10(a)
    val bo = typeOrd10(b)
    val swap = ao > bo || (ao == bo && a > b)
    return if (swap) "~$b+$a" else "~$a+$b"
}

/** 学ぶペアは キック×ベース・ベース×和音・パーカッション×パーカッションだけ */
internal fun validPairKey(k: String): Boolean {
    if (!k.startsWith("~")) return false
    val i = k.indexOf('+')
    if (i < 2) return false
    val a = k.substring(1, i)
    val b = k.substring(i + 1)
    if (!AiLib.validDesignKey(a) || !AiLib.validDesignKey(b)) return false
    val ao = typeOrd10(a)
    val bo = typeOrd10(b)
    val okType = (ao == 0 && bo == 1) || (ao == 1 && bo == 2) || (ao == 3 && bo == 3)
    return okType && k == pairKey10(a, b)
}

/** 1 週間ぶんの「聞いた音」の分数（レポート用。端末の中だけ） */
object Usage {
    private val mins = HashMap<String, Float>()
    private val seen = HashSet<String>()
    private var loaded = false
    private var acc = 0f

    @Synchronized
    private fun ensure() {
        if (loaded) return
        loaded = true
        try {
            val s = Prefs.rawGet("usage7") ?: return
            val o = JSONObject(s)
            val m = o.optJSONObject("m")
            if (m != null) for (k in m.keys()) mins[k] = m.optDouble(k, 0.0).toFloat()
            val a = o.optJSONArray("s")
            if (a != null) for (i in 0 until a.length()) seen.add(a.optString(i))
        } catch (e: Exception) {
            // 読めなければ空から
        }
    }

    @Synchronized
    private fun save() {
        val m = JSONObject()
        for ((k, v) in mins) m.put(k, v.toDouble())
        val a = JSONArray()
        for (k in seen) a.put(k)
        Prefs.rawPut("usage7", JSONObject().put("m", m).put("s", a).toString())
    }

    @Synchronized
    fun add(min: Float, np: NowPlaying?) {
        ensure()
        if (np == null) return
        for (l in np.lanes) if (l.on) mins[l.key] = (mins[l.key] ?: 0f) + min
        acc += min
        if (acc > 2f) {
            acc = 0f
            save()
        }
    }

    class Week(val top: List<Pair<String, Float>>, val fresh: List<String>)

    /** この週の集計（まだ数え直さない。レポートが書けたら commitWeek） */
    @Synchronized
    fun peekWeek(): Week {
        ensure()
        val top = mins.entries.sortedByDescending { it.value }.take(8).map { Pair(it.key, it.value) }
        val fresh = ArrayList<String>()
        for (k in mins.keys) if (!seen.contains(k) && (mins[k] ?: 0f) > 1f) fresh.add(k)
        return Week(top, fresh.take(10))
    }

    /** 数え直す（見たことのある音は「新しい音」から外れる） */
    @Synchronized
    fun commitWeek() {
        ensure()
        seen.addAll(mins.keys)
        mins.clear()
        save()
    }
}

/** 週のレポート（日本語・最後の 8 件。端末の中だけ） */
object AiReport {
    val rev = MutableStateFlow(0)

    class Item(val at: Long, val text: String)

    private val list = ArrayList<Item>()
    private var loaded = false

    /** 前回のレポートのときの、ネタ帳の数え（今週ぶんの差を出すため） */
    @Volatile var baseAdded = 0
    @Volatile var baseKept = 0
    @Volatile var baseRetired = 0

    @Synchronized
    private fun ensure() {
        if (loaded) return
        loaded = true
        try {
            val s = Prefs.rawGet("ai_reports") ?: return
            val o = JSONObject(s)
            baseAdded = o.optInt("ba", 0)
            baseKept = o.optInt("bk", 0)
            baseRetired = o.optInt("br", 0)
            val a = o.optJSONArray("l") ?: return
            for (i in 0 until a.length()) {
                val x = a.getJSONObject(i)
                list.add(Item(x.optLong("at", 0L), x.optString("t", "")))
            }
        } catch (e: Exception) {
            // 読めなければ空から
        }
    }

    @Synchronized
    fun all(): List<Item> {
        ensure()
        return ArrayList(list)
    }

    @Synchronized
    fun lastAt(): Long {
        ensure()
        return if (list.isEmpty()) 0L else list[0].at
    }

    /** 新しいレポートを先頭に足す（8 件まで） */
    @Synchronized
    fun add(text: String, added: Int, kept: Int, retired: Int) {
        ensure()
        list.add(0, Item(System.currentTimeMillis(), text))
        while (list.size > 8) list.removeAt(list.size - 1)
        baseAdded = added
        baseKept = kept
        baseRetired = retired
        val a = JSONArray()
        for (x in list) a.put(JSONObject().put("at", x.at).put("t", x.text))
        Prefs.rawPut(
            "ai_reports",
            JSONObject().put("ba", baseAdded).put("bk", baseKept).put("br", baseRetired).put("l", a).toString()
        )
        rev.value = rev.value + 1
    }

    @Synchronized
    fun loadState() {
        ensure()
    }
}

/** お気に入りの名前（AI が付けるまでの、端末の中だけの仮の名前） */
object AiNames {
    fun fallback(np: NowPlaying): String {
        var d = 0
        for (i in np.flavW.indices) if (np.flavW[i] > np.flavW[d]) d = i
        val fl = Fl10.shortJa.getOrNull(d) ?: "ミニマル"
        val b = Ctx.bucketJa[Ctx.bucket(Ctx.now())]
        return (b + "の" + fl).take(10)
    }

    fun clean(s: String): String {
        val sb = StringBuilder()
        for (c in s) if (!c.isISOControl() && c != '"' && c != '「' && c != '」') sb.append(c)
        return sb.toString().trim().take(10)
    }
}
