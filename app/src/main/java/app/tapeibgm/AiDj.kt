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

    /** 3〜5 分ごとの呼び出し（エンジンが聞いている間じゅう呼ぶ。軽い判定だけ）。約 30 分ごとに大きな計画の呼び出し */
    fun tick(np: NowPlaying, r: Stream10Renderer) {
        if (!Prefs.aiOn || busy) return
        val now = System.currentTimeMillis()
        if (lastMs == 0L) {
            lastMs = now
            lastPlanMs = now
            return
        }
        if (now - lastPlanMs >= PLAN_GAP_MS) {
            lastPlanMs = now
            call(np, r, "", true, true)
            return
        }
        if (now - lastMs >= gapMs) call(np, r)
    }

    /** 評価・⏭ のあと（前の呼び出しから 20 秒以上あいていれば）。heavy なら良いモデルを使う */
    fun request(np: NowPlaying, r: Stream10Renderer, heavy: Boolean = false) {
        if (!Prefs.aiOn || busy) return
        if (System.currentTimeMillis() - lastMs < 20_000L) return
        call(np, r, "", heavy)
    }

    /** 「DJにひとこと」：自由な言葉を状態と一緒に送る（AI がオンでキーがあるときだけ） */
    fun say(text: String, np: NowPlaying, r: Stream10Renderer) {
        val t = text.trim().take(80)
        if (t.isEmpty() || !Prefs.aiOn) return
        if (busy) {
            intent.value = "THINKING..."
            return
        }
        call(np, r, t, true)
    }

    private fun call(np: NowPlaying, r: Stream10Renderer, userText: String = "", heavy: Boolean = false, planning: Boolean = false) {
        val key = Prefs.aiKey
        if (key.isEmpty()) {
            status.value = "NO API KEY"
            return
        }
        busy = true
        lastMs = System.currentTimeMillis()
        gapMs = (180_000L + Random.nextInt(120_001))
        val prompt = try {
            val o = buildState(np, userText)
            if (planning) o.put("planRequest", true)
            if (plan.isNotEmpty() && !planning) o.put("longTermPlan", plan)
            o.toString()
        } catch (e: Exception) {
            busy = false
            return
        }
        scope.launch {
            try {
                if (userText.isNotEmpty()) intent.value = "THINKING..."
                val res = askAuto(key, prompt, heavy)
                val text = res.first
                val sf = Engine.sleepFrac()
                val d = parse(text, Prefs.request == 0 && sf >= 0f && sf < 0.15f)
                if (d != null) {
                    r.queue(d)
                    intent.value = d.intent
                    if (planning) plan = extractPlan(text)
                    status.value = stamp() + " OK"
                } else {
                    status.value = stamp() + " BAD REPLY"
                }
            } catch (e: Exception) {
                status.value = stamp() + " FAILED: " + (e.message ?: "NO CONNECTION").take(60)
            } finally {
                refreshLine()
                busy = false
            }
        }
    }

    private fun stamp(): String = SimpleDateFormat("HH:mm", Locale.US).format(Date())

    // ---- モデルの自動選び ----
    private const val PLAN_GAP_MS = 30L * 60_000L
    private const val DAY_MS = 24L * 3600_000L

    @Volatile private var lastPlanMs = 0L
    @Volatile private var plan = ""
    @Volatile private var lastModel = ""
    private var rot = 0
    private val cool = HashMap<String, Long>()
    private var coolLoaded = false

    /** 設定に出す 1 行（例 MODEL: AUTO · LAST gemini-2.5-pro） */
    val modelLine = MutableStateFlow("MODEL: AUTO")

    /** 設定に出す、今日の呼び出し数（モデルごと） */
    val usageLine = MutableStateFlow("")

    fun refreshLine() {
        val n = cachedModels().size
        modelLine.value = "MODEL: AUTO" + (if (lastModel.isNotEmpty()) " · LAST $lastModel" else "") + (if (n > 0) " · $n AVAILABLE" else "")
        val u = usageToday()
        usageLine.value = if (u.isEmpty()) "" else "TODAY: " + u.entries.sortedByDescending { it.value }.joinToString(" ") { it.key.removePrefix("gemini-") + " x" + it.value }
    }

    private fun excluded(n: String): Boolean {
        for (w in listOf("image", "tts", "embed", "live", "audio", "computer", "robotics", "imagen", "veo", "aqa", "vision", "learnlm", "banana")) if (n.contains(w)) return true
        return false
    }

    private fun tierOf(n: String): Int =
        if (n.contains("-pro")) 0 else if (n.contains("flash") && !n.contains("lite")) 1 else 2

    private fun version(n: String): Double = Regex("^(?:gemini|gemma)-(\\d+(?:\\.\\d+)?)").find(n)?.groupValues?.get(1)?.toDoubleOrNull() ?: 0.0

    private fun isPre(n: String): Boolean = n.contains("preview") || n.contains("exp")

    private fun cachedModels(): List<String> {
        val s = Prefs.rawGet("ai_models") ?: return emptyList()
        return try {
            val a = JSONArray(s)
            (0 until a.length()).map { a.getString(it) }
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun saveModels(l: List<String>) {
        Prefs.rawPut("ai_models", JSONArray(l).toString())
    }

    private fun fetchModels(key: String): List<String> {
        val url = URL("https://generativelanguage.googleapis.com/v1beta/models?pageSize=1000")
        val c = url.openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 10_000
            c.readTimeout = 15_000
            c.setRequestProperty("x-goog-api-key", key)
            val code = c.responseCode
            if (code !in 200..299) throw RuntimeException("HTTP $code")
            val resp = c.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val arr = JSONObject(resp).optJSONArray("models") ?: return emptyList()
            val out = ArrayList<String>()
            for (i in 0 until arr.length()) {
                val m = arr.getJSONObject(i)
                val name = m.optString("name").removePrefix("models/")
                if (!(name.startsWith("gemini-") || name.startsWith("gemma-"))) continue
                if (excluded(name)) continue
                val ms = m.optJSONArray("supportedGenerationMethods") ?: continue
                var ok = false
                for (j in 0 until ms.length()) if (ms.optString(j) == "generateContent") ok = true
                if (ok) out.add(name)
            }
            return out
        } finally {
            c.disconnect()
        }
    }

    /** 1 日ぶんキャッシュした一覧（なければ・古ければ取りに行く。取れなければ前のものか既定のもの） */
    private fun models(key: String): List<String> {
        val cached = cachedModels()
        val ts = Prefs.rawGet("ai_models_ts")?.toLongOrNull() ?: 0L
        if (cached.isNotEmpty() && System.currentTimeMillis() - ts < DAY_MS) return cached
        try {
            val l = fetchModels(key)
            if (l.isNotEmpty()) {
                saveModels(l)
                Prefs.rawPut("ai_models_ts", System.currentTimeMillis().toString())
                return l
            }
        } catch (e: Exception) {
            // 取れなければ前の一覧を使う
        }
        return if (cached.isNotEmpty()) cached else listOf("gemini-2.5-flash-lite", "gemini-2.5-flash")
    }

    private fun dropModel(n: String) {
        saveModels(cachedModels().filter { it != n })
    }

    private fun loadCool() {
        if (coolLoaded) return
        coolLoaded = true
        try {
            val o = JSONObject(Prefs.rawGet("ai_cool") ?: "{}")
            for (k in o.keys()) cool[k] = o.optLong(k)
        } catch (e: Exception) {
        }
    }

    private fun setCool(n: String, until: Long) {
        cool[n] = until
        val o = JSONObject()
        val now = System.currentTimeMillis()
        for ((k, v) in cool) if (v > now) o.put(k, v)
        Prefs.rawPut("ai_cool", o.toString())
    }

    /** 次の太平洋時間の 0 時（ずれてもよいので、夏時間は気にしない） */
    private fun nextPacificMidnight(): Long {
        val tz = java.util.TimeZone.getTimeZone("America/Los_Angeles")
        val cal = java.util.Calendar.getInstance(tz)
        cal.add(java.util.Calendar.DAY_OF_YEAR, 1)
        cal.set(java.util.Calendar.HOUR_OF_DAY, 0)
        cal.set(java.util.Calendar.MINUTE, 1)
        cal.set(java.util.Calendar.SECOND, 0)
        return cal.timeInMillis
    }

    private fun today(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    private fun usageToday(): Map<String, Int> {
        val out = HashMap<String, Int>()
        try {
            val o = JSONObject(Prefs.rawGet("ai_use") ?: return out)
            if (o.optString("day") != today()) return out
            val m = o.optJSONObject("m") ?: return out
            for (k in m.keys()) out[k] = m.optInt(k)
        } catch (e: Exception) {
        }
        return out
    }

    private fun recordUse(n: String) {
        val m = HashMap(usageToday())
        m[n] = (m[n] ?: 0) + 1
        val mo = JSONObject()
        for ((k, v) in m) mo.put(k, v)
        Prefs.rawPut("ai_use", JSONObject().put("day", today()).put("m", mo).toString())
    }

    /** 試す順：tiers の順に、各層は安定版を回して（使いを散らす）、そのあとプレビュー版 */
    private fun candidates(all: List<String>, tiers: IntArray): List<String> {
        val now = System.currentTimeMillis()
        val out = ArrayList<String>()
        rot++
        for (t in tiers) {
            val inTier = all.filter { tierOf(it) == t && (cool[it] ?: 0L) <= now }
            val sorter = compareByDescending<String> { version(it) }.thenBy { it }
            val stable = inTier.filter { !isPre(it) }.sortedWith(sorter)
            val pre = inTier.filter { isPre(it) }.sortedWith(sorter)
            if (stable.isNotEmpty()) {
                val o = rot % stable.size
                for (i in stable.indices) out.add(stable[(i + o) % stable.size])
            }
            out.addAll(pre)
        }
        return out
    }

    private class ModelEx(val kind: Int, msg: String) : RuntimeException(msg)

    /** 良いモデルから（heavy）または軽いモデルから順に、最大 4 回まで試す。音は止めない（IO スレッドで） */
    private fun askAuto(key: String, prompt: String, heavy: Boolean): Pair<String, String> {
        loadCool()
        val all = models(key)
        val tiers = if (heavy) intArrayOf(0, 1, 2) else intArrayOf(2, 1)
        val list = candidates(all, tiers)
        if (list.isEmpty()) throw RuntimeException("NO MODEL AVAILABLE")
        var lastErr = "NO MODEL"
        var tries = 0
        for (m in list) {
            if (tries >= 4) break
            tries++
            try {
                val text = ask(key, m, prompt, tierOf(m) == 0)
                lastModel = m
                recordUse(m)
                return Pair(text, m)
            } catch (e: ModelEx) {
                lastErr = e.message ?: "ERROR"
                if (e.kind == 9) throw RuntimeException(lastErr)
            } catch (e: Exception) {
                lastErr = (e.message ?: "ERROR")
                lastModel = m
            }
        }
        throw RuntimeException(lastErr)
    }

    private fun ask(key: String, model: String, prompt: String, slow: Boolean): String {
        val body = JSONObject()
        body.put("contents", JSONArray().put(JSONObject().put("parts", JSONArray().put(JSONObject().put("text", prompt)))))
        val gc = JSONObject()
        val gemma = model.startsWith("gemma-")
        if (!gemma) gc.put("responseMimeType", "application/json")
        gc.put("temperature", 0.9)
        if (model.contains("2.5") && model.contains("flash")) gc.put("thinkingConfig", JSONObject().put("thinkingBudget", 0))
        body.put("generationConfig", gc)
        val url = URL("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent")
        val c = url.openConnection() as HttpURLConnection
        try {
            c.requestMethod = "POST"
            c.connectTimeout = 10_000
            c.readTimeout = if (slow) 45_000 else 25_000
            c.doOutput = true
            c.setRequestProperty("Content-Type", "application/json")
            c.setRequestProperty("x-goog-api-key", key)
            c.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val code = c.responseCode
            val stream = if (code in 200..299) c.inputStream else c.errorStream
            val resp = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
            if (code !in 200..299) throw errFor(model, code, resp)
            val parts = JSONObject(resp).getJSONArray("candidates").getJSONObject(0).getJSONObject("content").getJSONArray("parts")
            return parts.getJSONObject(0).optString("text")
        } finally {
            c.disconnect()
        }
    }

    /** エラーに応じて、そのモデルを休ませる・一覧から外す（キーは出さない） */
    private fun errFor(model: String, code: Int, resp: String): ModelEx {
        val low = resp.lowercase()
        val now = System.currentTimeMillis()
        if (code == 429 || low.contains("resource_exhausted")) {
            val daily = low.contains("perday") || low.contains("per day") || low.contains("daily") || low.contains("limit: 0")
            setCool(model, if (daily) nextPacificMidnight() else now + 3 * 60_000L)
            return ModelEx(1, "HTTP 429 " + model)
        }
        if (low.contains("api key not valid") || low.contains("api_key_invalid") || code == 401 || code == 403) {
            return ModelEx(9, "BAD API KEY (HTTP $code)")
        }
        if (code == 404 || (code == 400 && (low.contains("not found") || low.contains("not supported") || low.contains("unsupported") || low.contains("not enabled")))) {
            dropModel(model)
            return ModelEx(2, "HTTP $code $model")
        }
        setCool(model, now + 60_000L)
        return ModelEx(3, "HTTP $code $model")
    }

    private fun extractPlan(text: String): String {
        val a = text.indexOf('{')
        val b = text.lastIndexOf('}')
        if (a < 0 || b <= a) return ""
        return try {
            JSONObject(text.substring(a, b + 1)).optString("plan", "").trim().take(80)
        } catch (e: Exception) {
            ""
        }
    }

    private fun buildState(np: NowPlaying, userText: String = ""): JSONObject {
        val o = JSONObject()
        if (np.ver >= 11) {
            val rq = JSONObject()
            rq.put("selected", Req10.ids[np.reqMode.coerceIn(0, 5)])
            rq.put("active", Req10.ids[np.reqEff.coerceIn(0, 5)])
            val sf = Engine.sleepFrac()
            if (sf >= 0f) rq.put("sleepTimerLeftFraction", Math.round(sf * 100f) / 100.0)
            o.put("request", rq)
        }
        if (userText.isNotEmpty()) o.put("userRequest", userText)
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
            "{\"intent\":\"very short simple English phrase (<=5 words)\",\"flavourTarget\":{\"<flavour id>\":0.0-1.0,...},\"bpmTarget\":116-129,\"swapLanes\":[\"kick|bass|stab|perc\"],\"preferDesigns\":[\"K3\"],\"avoidDesigns\":[\"B2\"],\"event\":\"one of available.events\",\"density\":\"sparse|mid|full\",\"levelAdjust\":{\"kick|bass|stab|perc\":0.4-1.4},\"requestMode\":\"focus|groove|chill|deep|sleep\",\"reply\":\"very short simple English reply to userRequest (<=5 words, English even if userRequest is in another language)\"}. " +
            "If planRequest is true, also include \"plan\":\"<=12 words simple English long-term direction for the next 30 minutes\"; later calls get it as longTermPlan, so follow it loosely. " +
            "If userRequest is present, follow it first (e.g. more dub -> flavourTarget dub/deep, thicker bass -> levelAdjust bass up, fewer hats -> perc down) and answer with reply. " +
            "request.selected=auto means you decide the profile: you may set requestMode now and then (at most once every ~5 minutes), moving gradually; choose sleep only if request.sleepTimerLeftFraction < 0.15. " +
            "If request.selected is not auto, do not send requestMode; stay within that request's mood. " +
            "Use only ids from the available lists. Omit fields you do not want to change."


    /** 返事を確かめて、知っているものだけを拾う（範囲に収める） */
    internal fun parse(text: String, allowSleep: Boolean = false): Dir10? {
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
        val reply = o.optString("reply", "").trim()
        if (reply.isNotEmpty()) d.intent = reply.take(40)
        val lj = o.optJSONObject("levelAdjust")
        if (lj != null) {
            val h = HashMap<String, Float>()
            for (k in LANES) {
                if (!lj.has(k)) continue
                val v = lj.optDouble(k, 1.0).toFloat()
                if (!v.isNaN()) h[k] = v.coerceIn(0.4f, 1.4f)
            }
            if (h.isNotEmpty()) d.la = h
        }
        val rmi = Req10.idOf(o.optString("requestMode", ""))
        if (rmi in 1..4 || (rmi == 5 && allowSleep)) d.rm = rmi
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
