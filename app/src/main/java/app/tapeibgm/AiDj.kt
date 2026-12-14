package app.tapeibgm

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.random.Random

/**
 * AI の DJ（任意）。Gemini に「いまの状態」を送り、次の方向を JSON で受け取る。
 * キーが無い・ネットがない・エラーのときは何もせず、ふだんの生成のまま続ける。
 * 通信するのはこれと、更新の確認だけ。キーは端末の中（SharedPreferences）にだけ置く。
 */
object AiDj {
    /** ホーム画面に出す一言（例「しばらくダブ寄りに」） */
    val intent = MutableStateFlow("")

    /** 設定画面に出す、最後の呼び出しの結果 */
    val status = MutableStateFlow("")

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile private var busy = false
    @Volatile private var lastMs = 0L
    @Volatile private var gapMs = 240_000L

    private val EVENTS = setOf("breakdown", "strip", "revoice", "key", "kickalt", "tempo", "kick_only", "kick_click", "bass_only", "pulse", "sparse", "none")
    private val LANES = setOf("kick", "bass", "stab", "perc")

    /** 3〜5 分ごとの呼び出し（エンジンが聞いている間じゅう呼ぶ。軽い判定だけ） */
    fun tick(np: NowPlaying, r: Stream10Renderer) {
        if (!Prefs.aiOn || busy) return
        val now = System.currentTimeMillis()
        if (lastMs == 0L) {
            lastMs = now
            return
        }
        if (now - lastMs >= gapMs) call(np, r)
    }

    /** 評価・⏭ のあと（前の呼び出しから 20 秒以上あいていれば） */
    fun request(np: NowPlaying, r: Stream10Renderer) {
        if (!Prefs.aiOn || busy) return
        if (System.currentTimeMillis() - lastMs < 20_000L) return
        call(np, r)
    }

    private fun call(np: NowPlaying, r: Stream10Renderer) {
        val key = Prefs.aiKey
        if (key.isEmpty()) {
            status.value = "キーが入っていません"
            return
        }
        busy = true
        lastMs = System.currentTimeMillis()
        gapMs = (180_000L + Random.nextInt(120_001))
        val model = Prefs.aiModel
        val prompt = try {
            buildState(np).toString()
        } catch (e: Exception) {
            busy = false
            return
        }
        scope.launch {
            try {
                val text = ask(key, model, prompt)
                val d = parse(text)
                if (d != null) {
                    r.queue(d)
                    intent.value = d.intent
                    status.value = stamp() + " 成功"
                } else {
                    status.value = stamp() + " 返事が読めませんでした"
                }
            } catch (e: Exception) {
                status.value = stamp() + " 失敗：" + (e.message ?: "つながりません").take(60)
            } finally {
                busy = false
            }
        }
    }

    private fun stamp(): String = SimpleDateFormat("HH:mm", Locale.JAPAN).format(Date())

    private fun buildState(np: NowPlaying): JSONObject {
        val o = JSONObject()
        val fl = JSONObject()
        for (i in 0 until Fl10.N) if (i < np.flavW.size && np.flavW[i] > 0.02f) fl.put(Fl10.ids[i], Math.round(np.flavW[i] * 100f) / 100.0)
        o.put("flavourWeights", fl)
        o.put("bpm", np.bpm)
        o.put("key", np.keyName)
        o.put("density", when (np.dens) {
            0 -> "sparse"
            1 -> "mid"
            2 -> "full"
            else -> "mid"
        })
        val lanes = JSONArray()
        val sc = Learn.snapshotDir().bias ?: HashMap()
        for (l in np.lanes) {
            val lo = JSONObject()
            lo.put("key", l.key)
            lo.put("name", Names10.ja(l.key))
            lo.put("on", l.on)
            lo.put("biasFactor", Math.round((sc[l.key] ?: 1f) * 100f) / 100.0)
            lanes.put(lo)
        }
        o.put("lanes", lanes)
        o.put("recentRatings", JSONArray(Learn.historyForAi()))
        val sm = Learn.summary()
        o.put("userLikes", JSONArray(sm.first))
        o.put("userDislikes", JSONArray(sm.second))
        val av = JSONObject()
        av.put("flavours", JSONArray(Fl10.ids.toList()))
        val ks = JSONArray()
        for (i in Fl10.kickJa.indices) ks.put("K$i=" + Fl10.kickJa[i])
        av.put("kicks", ks)
        val bs = JSONArray()
        for (i in Fl10.bassJa.indices) bs.put("B$i=" + Fl10.bassJa[i])
        av.put("basses", bs)
        val ss = JSONArray()
        for (i in Fl10.stabJa.indices) ss.put("S$i=" + Fl10.stabJa[i])
        av.put("stabs", ss)
        val ps = JSONArray()
        for (i in Fl10.kindJa.indices) ps.put("P$i=" + Fl10.kindJa[i])
        av.put("percs", ps)
        av.put("events", JSONArray(EVENTS.toList()))
        o.put("available", av)
        o.put("instruction", INSTR)
        return o
    }

    private const val INSTR =
        "You are the DJ brain of a calm minimal techno BGM generator. Rules: no melodies; sparse moments (kick only, single pulse, bass only) are good; " +
            "respect the user's likes and dislikes (userLikes, userDislikes, biasFactor) but keep about a quarter of your choices exploratory and never lock into one sound; " +
            "change things gradually. Reply with ONLY one JSON object, exactly this shape and no other keys: " +
            "{\"intent\":\"short Japanese phrase (<=20 chars)\",\"flavourTarget\":{\"<flavour id>\":0.0-1.0,...},\"bpmTarget\":116-129,\"swapLanes\":[\"kick|bass|stab|perc\"],\"preferDesigns\":[\"K3\"],\"avoidDesigns\":[\"B2\"],\"event\":\"one of available.events\",\"density\":\"sparse|mid|full\"}. " +
            "Use only ids from the available lists. Omit fields you do not want to change."

    private fun ask(key: String, model: String, prompt: String): String {
        val body = JSONObject()
        body.put("contents", JSONArray().put(JSONObject().put("parts", JSONArray().put(JSONObject().put("text", prompt)))))
        val gc = JSONObject()
        gc.put("responseMimeType", "application/json")
        gc.put("temperature", 0.9)
        gc.put("thinkingConfig", JSONObject().put("thinkingBudget", 0))
        body.put("generationConfig", gc)
        val url = URL("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent")
        val c = url.openConnection() as HttpURLConnection
        try {
            c.requestMethod = "POST"
            c.connectTimeout = 10_000
            c.readTimeout = 25_000
            c.doOutput = true
            c.setRequestProperty("Content-Type", "application/json")
            c.setRequestProperty("x-goog-api-key", key)
            c.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val code = c.responseCode
            val stream = if (code in 200..299) c.inputStream else c.errorStream
            val resp = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
            if (code !in 200..299) throw RuntimeException("HTTP $code")
            val parts = JSONObject(resp).getJSONArray("candidates").getJSONObject(0).getJSONObject("content").getJSONArray("parts")
            return parts.getJSONObject(0).optString("text")
        } finally {
            c.disconnect()
        }
    }

    /** 返事を確かめて、知っているものだけを拾う（範囲に収める） */
    internal fun parse(text: String): Dir10? {
        var t = text.trim()
        val a = t.indexOf('{')
        val b = t.lastIndexOf('}')
        if (a < 0 || b <= a) return null
        t = t.substring(a, b + 1)
        val o = try {
            JSONObject(t)
        } catch (e: Exception) {
            return null
        }
        val d = Dir10(0, "d")
        d.intent = o.optString("intent", "").trim().take(24)
        val ft = o.optJSONObject("flavourTarget")
        if (ft != null) {
            val f = FloatArray(Fl10.N)
            var sum = 0f
            for (i in 0 until Fl10.N) {
                val v = ft.optDouble(Fl10.ids[i], 0.0).toFloat()
                f[i] = if (v < 0f) 0f else if (v > 1f) 1f else v
                if (f[i].isNaN()) f[i] = 0f
                sum += f[i]
            }
            if (sum > 0f) {
                for (i in f.indices) f[i] /= sum
                d.flav = f
            }
        }
        val bt = o.optDouble("bpmTarget", -1.0)
        if (!bt.isNaN() && bt > 0.0) d.bpm = bt.toFloat().coerceIn(116f, 129f)
        d.swapLanes = pick(o.optJSONArray("swapLanes"), 2) { it in LANES }
        d.prefer = pick(o.optJSONArray("preferDesigns"), 6) { validKey(it) }
        d.avoid = pick(o.optJSONArray("avoidDesigns"), 6) { validKey(it) }
        val ev = o.optString("event", "none")
        d.ev = if (ev in EVENTS && ev != "none") ev else ""
        d.dens = when (o.optString("density", "")) {
            "sparse" -> 0
            "mid" -> 1
            "full" -> 2
            else -> -1
        }
        return d
    }

    private fun pick(a: JSONArray?, max: Int, ok: (String) -> Boolean): ArrayList<String>? {
        if (a == null) return null
        val out = ArrayList<String>()
        for (i in 0 until a.length()) {
            val s = a.optString(i)
            if (ok(s) && !out.contains(s) && out.size < max) out.add(s)
        }
        return out
    }

    private fun validKey(k: String): Boolean {
        if (k.length < 2) return false
        val n = k.substring(1).toIntOrNull() ?: return false
        return when (k[0]) {
            'K' -> n in Fl10.kickJa.indices
            'B' -> n in Fl10.bassJa.indices
            'S' -> n in Fl10.stabJa.indices
            'P' -> n in Fl10.kindJa.indices
            else -> false
        }
    }
}
