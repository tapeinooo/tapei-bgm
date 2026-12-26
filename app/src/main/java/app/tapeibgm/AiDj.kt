package app.tapeibgm

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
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

    /**
     * エンジンが聞いている間じゅう呼ぶ（軽い判定だけ）。
     * v13：AI は「好みの分析」と「新しい素材の創造」にだけ使う（文字での要望は受けつけない）。
     * v12 以前の流れでは、むかしの方向づけ（約 3〜5 分ごと）を残してある。
     */
    fun tick(np: NowPlaying, r: DjLive) {
        if (np.ver >= 13) {
            tick13(np, r)
            return
        }
        if (!Prefs.aiOn || busy) return
        val now = System.currentTimeMillis()
        if (lastMs == 0L) {
            lastMs = now
            lastPlanMs = now
            return
        }
        if (now - lastPlanMs >= PLAN_GAP_MS) {
            lastPlanMs = now
            call(np, r, true, true)
            return
        }
        if (now - lastMs >= gapMs) call(np, r)
    }

    /** 評価・⏭ のあと（前の呼び出しから 20 秒以上あいていれば）。heavy なら良いモデルを使う。v13 では何もしない */
    fun request(np: NowPlaying, r: DjLive, heavy: Boolean = false) {
        if (np.ver >= 13) return
        if (!Prefs.aiOn || busy) return
        if (System.currentTimeMillis() - lastMs < 20_000L) return
        call(np, r, heavy)
    }

    private fun call(np: NowPlaying, r: DjLive, heavy: Boolean = false, planning: Boolean = false) {
        val key = Prefs.aiKey
        if (key.isEmpty()) {
            status.value = "NO API KEY"
            return
        }
        busy = true
        lastMs = System.currentTimeMillis()
        gapMs = (180_000L + Random.nextInt(120_001))
        val prompt = try {
            val o = buildState(np)
            if (planning) o.put("planRequest", true)
            if (plan.isNotEmpty() && !planning) o.put("longTermPlan", plan)
            o.toString()
        } catch (e: Exception) {
            busy = false
            return
        }
        scope.launch {
            try {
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

    // ---- v13：好みの分析・新しい素材の創造 ----
    @Volatile private var liveR: DjLive? = null
    @Volatile private var lastCheck = 0L
    @Volatile private var retryAt = 0L
    @Volatile private var nextGapMin = 20f + Random.nextInt(21)
    @Volatile private var activeSet: AiItem? = null
    @Volatile private var setStep = 0
    @Volatile private var setNextAt = 0L

    /** ホームの AI の行に、短い英語を 2 分だけ出す */
    private fun flash(msg: String) {
        intent.value = msg
        scope.launch {
            delay(120_000L)
            if (intent.value == msg) intent.value = ""
        }
    }

    /** いま流れている版（v18 では、素材づくり・好みの分析の説明が v18 用になる） */
    @Volatile private var curVer = 0

    private fun tick13(np: NowPlaying, r: DjLive) {
        liveR = r
        curVer = np.ver
        r.syncAi()
        stepSet(r)
        stepArc(r)
        val now = System.currentTimeMillis()
        if (now - lastAb >= 15_000L) {
            lastAb = now
            r.auditionCheck()
        }
        if (!Prefs.aiOn) return
        if (Prefs.rawGet("ai_first_use") == null) Prefs.rawPut("ai_first_use", now.toString())
        if (busy) return
        if (now - lastCheck < 20_000L) return
        lastCheck = now
        if (Prefs.aiKey.isEmpty()) return
        if (pendingNames.isNotEmpty()) {
            pumpNames()
            return
        }
        if (now < retryAt) return
        if (tasteDue(now)) {
            runTaste()
            return
        }
        if (arcDue(now)) {
            runArc()
            return
        }
        if (reportDue(now)) {
            runReport()
            return
        }
        if (makeDue(now)) runMake()
    }

    @Volatile private var lastAb = 0L

    // ---- v13：60 分のセット案（アーク） ----
    private class Wp(val minute: Int, val mood: Int, val flavour: Int, val energy: Float, val bpm: Float, val label: String, val proc: Int = -1, val secLen: Int = -1, val rec: Int = -1)

    /** ホームの STATUS に出す 1 行（例「SET 23/60 MIN · RISING」） */
    val arcLine = MutableStateFlow("")
    @Volatile private var arc: List<Wp>? = null
    @Volatile private var arcStartListen = 0f
    @Volatile private var arcApplied = -1
    @Volatile private var arcRetryAt = 0L

    private fun arcDue(now: Long): Boolean {
        if (now < arcRetryAt) return false
        if (arc == null) return true
        return Learn.listenMinutes() - arcStartListen >= 60f
    }

    private fun parseArc(text: String): List<Wp>? {
        val o = AiLib.jsonOf(text) ?: return null
        val a = o.optJSONArray("waypoints") ?: return null
        val out = ArrayList<Wp>()
        for (i in 0 until minOf(a.length(), 10)) {
            val w = a.optJSONObject(i) ?: continue
            val mi = Req10.idOf(w.optString("mood", ""))
            val fi = Fl10.ids.indexOf(w.optString("flavour", ""))
            if (mi !in 1..4 || fi < 0) continue
            val en = w.optDouble("energy", 0.5).toFloat()
            val bp = w.optDouble("bpm", -1.0).toFloat()
            val lb = w.optString("label", "").uppercase().filter { (it in 'A'..'Z') || it == ' ' }.trim().take(8)
            // v14：過程の種類と区間の長さ（フレーズ）。知らない名前・範囲外は「おまかせ」
            val pn = w.optString("process", "")
            val pi = Cel14.pEn.indexOfFirst { it.equals(pn, ignoreCase = true) || it.replace("/", "").equals(pn, ignoreCase = true) }
            val sl = w.optInt("sectionPhrases", -1)
            // v15：レシピ（知らない名前は「おまかせ」）
            val rn = w.optString("recipe", "").lowercase().filter { it in 'a'..'z' }
            var ri = -1
            for (k in 0 until Rec17.N) if (rn.isNotEmpty() && Rec17.en[k].lowercase().filter { it in 'a'..'z' }.startsWith(rn)) { ri = k; break }
            out.add(
                Wp(
                    w.optInt("minute", 0).coerceIn(0, 60), mi, fi, if (en.isNaN()) 0.5f else en.coerceIn(0f, 1f),
                    if (bp.isNaN() || bp <= 0f) -1f else bp.coerceIn(116f, 129f), lb, pi, if (sl in 8..22) sl else -1, ri
                )
            )
        }
        if (out.size < 3) return null
        out.sortBy { it.minute }
        return out
    }

    private fun runArc() {
        val key = Prefs.aiKey
        if (key.isEmpty()) return
        busy = true
        val prompt = try {
            val o = JSONObject()
            o.put("task", "set_arc")
            o.put("context", Ctx.label(Ctx.now()))
            val t = JSONObject()
            t.put("summary", AiTaste.summary)
            t.put("explore", JSONArray(AiTaste.explore))
            val sm = Learn.summary()
            t.put("likes", JSONArray(sm.first))
            t.put("dislikes", JSONArray(sm.second))
            o.put("taste", t)
            val fl = JSONArray()
            for (i in 0 until Fl10.N) fl.put(Fl10.ids[i] + " = " + Fl10.ja[i])
            o.put("flavours", fl)
            o.put("instruction", ARC_INSTR)
            o.toString()
        } catch (e: Exception) {
            busy = false
            return
        }
        scope.launch {
            try {
                val res = askAuto(key, prompt, true, 0.8)
                val w = parseArc(res.first)
                if (w != null) {
                    arcStartListen = Learn.listenMinutes()
                    arcApplied = -1
                    arc = w
                    status.value = stamp() + " 60分のセット案 OK"
                } else {
                    arcRetryAt = System.currentTimeMillis() + 10L * 60_000L
                    status.value = stamp() + " セット案：返事が読めませんでした"
                }
            } catch (e: Exception) {
                arcRetryAt = System.currentTimeMillis() + 10L * 60_000L
                status.value = stamp() + " セット案：失敗 " + (e.message ?: "つながりません").take(60)
            } finally {
                refreshLine()
                busy = false
            }
        }
    }

    /** セット案の道しるべを、時間が来たら 1 つずつ やさしく流れに渡す（ふつうの方向づけ `d` と同じ形でログに入る。おまかせのときだけムードが動く） */
    private fun stepArc(r: DjLive) {
        val a = arc ?: return
        val pos = Learn.listenMinutes() - arcStartListen
        var idx = -1
        for (i in a.indices) if (a[i].minute <= pos) idx = i
        if (idx < 0) return
        val w = a[idx]
        if (idx != arcApplied) {
            arcApplied = idx
            val f = FloatArray(Fl10.N) { 0.04f }
            f[w.flavour] = 0.72f
            var sum = 0f
            for (v in f) sum += v
            for (i in f.indices) f[i] /= sum
            val d = Dir10(0, "d")
            d.flav = f
            d.rm = w.mood
            if (w.bpm > 0f) d.bpm = w.bpm
            d.dens = if (w.energy < 0.35f) 0 else if (w.energy < 0.7f) 1 else 2
            d.pt = w.proc
            d.sl = w.secLen
            d.rp = w.rec
            r.queue(d)
        }
        var label = w.label
        if (label.isEmpty()) {
            val nx = if (idx + 1 < a.size) a[idx + 1] else null
            label = if (nx != null && nx.energy > w.energy + 0.1f) "RISING" else if (nx != null && nx.energy < w.energy - 0.1f) "EASING" else "STEADY"
        }
        arcLine.value = "SET " + pos.toInt().coerceIn(0, 60) + "/60 MIN · " + label
    }

    // ---- v13：お気に入りの名前（軽いモデル） ----
    class NameJob(val seed: Long, val ver: Int, val seg: Int, val prompt: String)

    private val pendingNames = java.util.concurrent.ConcurrentLinkedQueue<NameJob>()

    /** 名前が付いたら増える印（設定の「保存」が見る） */
    val nameRev = MutableStateFlow(0)

    /** ★ を押したとき：そのときの組み合わせから、短い日本語の名前を AI に付けてもらう（仮の名前はすでに付いている） */
    fun nameFavorite(seed: Long, ver: Int, seg: Int, np: NowPlaying) {
        if (!Prefs.aiOn || Prefs.aiKey.isEmpty()) return
        val prompt = try {
            val o = JSONObject()
            o.put("task", "favorite_title")
            val sn = JSONObject()
            sn.put("flavour", Fl10.nameOf(np.flavW))
            sn.put("bpm", np.bpm)
            sn.put("key", np.keyName)
            sn.put("timeOfDay", Ctx.bucketJa[Ctx.bucket(Ctx.now())])
            sn.put("context", Ctx.label(Ctx.now()))
            val ls = JSONArray()
            for (l in np.lanes) if (l.on) ls.put(Names10.ja(l.key))
            sn.put("playing", ls)
            o.put("snapshot", sn)
            o.put("instruction", NAME_INSTR)
            o.toString()
        } catch (e: Exception) {
            return
        }
        pendingNames.add(NameJob(seed, ver, seg, prompt))
        pumpNames()
    }

    private fun pumpNames() {
        if (busy) return
        val key = Prefs.aiKey
        if (key.isEmpty()) return
        val job = pendingNames.poll() ?: return
        busy = true
        scope.launch {
            try {
                val res = askAuto(key, job.prompt, false, 0.9)
                val o = AiLib.jsonOf(res.first)
                val t = if (o != null) AiNames.clean(o.optString("title", "")) else ""
                if (t.isNotEmpty()) {
                    Prefs.setFavName(job.seed, job.ver, job.seg, t)
                    nameRev.value = nameRev.value + 1
                }
            } catch (e: Exception) {
                // 仮の名前のまま
            } finally {
                refreshLine()
                busy = false
            }
        }
    }

    // ---- v13：週のレポート ----
    private fun reportDue(now: Long): Boolean {
        AiReport.loadState()
        val first = Prefs.rawGet("ai_first_use")?.toLongOrNull() ?: return false
        val base = if (AiReport.lastAt() > 0L) AiReport.lastAt() else first
        return now - base >= 7L * DAY_MS
    }

    /** 画面の「いま書く」 */
    fun reportNow(): String {
        if (!Prefs.aiOn) return "AIがオフです"
        if (Prefs.aiKey.isEmpty()) return "キーがありません"
        if (busy) return "いま実行中です"
        runReport()
        return ""
    }

    private fun runReport() {
        val key = Prefs.aiKey
        if (key.isEmpty()) return
        busy = true
        val prompt = try {
            val o = JSONObject()
            o.put("task", "weekly_report")
            val wk = Usage.peekWeek()
            val top = JSONArray()
            for (p in wk.top) top.put(JSONObject().put("sound", Names10.ja(p.first)).put("minutes", Math.round(p.second)))
            o.put("mostListened", top)
            val fr = JSONArray()
            for (k in wk.fresh) fr.put(Names10.ja(k))
            o.put("newSoundsTried", fr)
            val ai = JSONObject()
            ai.put("inLibrary", AiLib.designs().size)
            ai.put("added", AiLib.addedTotal - AiReport.baseAdded)
            ai.put("kept", AiLib.keptTotal - AiReport.baseKept)
            ai.put("retired", AiLib.retiredTotal - AiReport.baseRetired)
            o.put("aiItems", ai)
            o.put("tasteNow", AiTaste.summary)
            o.put("tasteBefore", Prefs.rawGet("ai_prev_sum") ?: "")
            val old = AiReport.all()
            if (old.isNotEmpty()) o.put("previousReport", old[0].text)
            o.put("instruction", REPORT_INSTR)
            o.toString()
        } catch (e: Exception) {
            busy = false
            return
        }
        scope.launch {
            try {
                val res = askAuto(key, prompt, true, 0.7)
                val o = AiLib.jsonOf(res.first)
                val t = o?.optString("report", "")?.trim()?.take(500) ?: ""
                if (t.isNotEmpty()) {
                    AiReport.add(t, AiLib.addedTotal, AiLib.keptTotal, AiLib.retiredTotal)
                    Usage.commitWeek()
                    Prefs.rawPut("ai_prev_sum", AiTaste.summary)
                    flash("WEEKLY REPORT")
                    status.value = stamp() + " 週のレポート OK"
                } else {
                    retryAt = System.currentTimeMillis() + 30L * 60_000L
                    status.value = stamp() + " 週のレポート：返事が読めませんでした"
                }
            } catch (e: Exception) {
                retryAt = System.currentTimeMillis() + 30L * 60_000L
                status.value = stamp() + " 週のレポート：失敗 " + (e.message ?: "つながりません").take(60)
            } finally {
                refreshLine()
                busy = false
            }
        }
    }

    private const val ARC_INSTR =
        "Plan a 60-minute set arc for a calm minimal techno BGM generator (no melodies). Reply with ONLY one JSON object: " +
            "{\"name\":\"<=12 chars Japanese\",\"waypoints\":[{\"minute\":0-60,\"mood\":\"focus|groove|chill|deep\",\"flavour\":\"<flavour id>\",\"energy\":0.0-1.0,\"bpm\":116-129,\"label\":\"RISING|PEAK|EASING|DEEP|STEADY|CALM\"}]}. " +
            "Each waypoint may also set the minimal-music process of the next section: \"process\":\"phase|build|addsub|interlock|augment\" and \"sectionPhrases\":8-22 (one phrase is 8 bars; omit to leave it to the DJ), and the recipe (a minimal-music technique, never a copied tune): \"recipe\":\"phasestab|pulsetechno|additivetechno|moduletechno|arpbuild|dubtechno|clickmicro|rolling|acidminimal|beatsubstitution\" (minimal techno: the groove always stays; rare interludes are named \"interlude...\"). " +
            "Use 4 to 8 waypoints sorted by minute, the first at minute 0. Respect the listener's taste, especially for the current context (time of day, weekday or weekend). " +
            "Change energy gradually and keep bpm steps small (at most 3 per step). No other text."

    private const val NAME_INSTR =
        "Give this moment of a calm minimal techno BGM a short, cool, evocative Japanese title of at most 10 characters (no quotes, no English). " +
            "Reply with ONLY one JSON object: {\"title\":\"...\"}."

    private const val REPORT_INSTR =
        "Write a short weekly report for the listener in simple, friendly Japanese (4 to 6 short lines separated by newline): the most listened sounds, how their taste changed " +
            "(compare tasteBefore and tasteNow), the new sounds they tried, and how many AI-made items were kept or retired. " +
            "Reply with ONLY one JSON object: {\"report\":\"...\"}. No other text."

    /** 評価が約 10 件たまったら（最後の分析から 15 分以上）。または 1 日に 1 回。初めては 5 件から */
    private fun tasteDue(now: Long): Boolean {
        AiTaste.ensure()
        if (Learn.recCount() < 3) return false
        val newN = Learn.ratingCount() - AiTaste.lastCount
        if (AiTaste.at == 0L) return newN >= 5
        val since = now - AiTaste.at
        return (newN >= 10 && since >= 15L * 60_000L) || (newN >= 1 && since >= DAY_MS)
    }

    /** 聞いた時間で 20〜40 分ごと。ネタ帳が少ない・3 日 新しいものがないときは早める */
    private fun makeDue(now: Long): Boolean {
        AiLib.loadState()
        val lm = Learn.listenMinutes()
        val last = AiLib.lastMakeListen
        if (last < 0f || last > lm) return lm >= 5f
        if (lm - last >= nextGapMin) return true
        val nb = AiLib.newestBorn()
        val stale = AiLib.designs().size < 8 || (nb > 0L && now - nb > 3L * DAY_MS)
        return stale && lm - last >= 8f
    }

    /** 画面の「いま分析する」。始められなければ理由を返す */
    fun tasteNow(): String {
        if (!Prefs.aiOn) return "AIがオフです"
        if (Prefs.aiKey.isEmpty()) return "キーがありません"
        if (busy) return "いま実行中です"
        if (Learn.recCount() < 1) return "まだ評価がありません"
        runTaste()
        return ""
    }

    /** 画面の「いま作る」 */
    fun makeNow(): String {
        if (!Prefs.aiOn) return "AIがオフです"
        if (Prefs.aiKey.isEmpty()) return "キーがありません"
        if (busy) return "いま実行中です"
        runMake()
        return ""
    }

    private fun runTaste() {
        val key = Prefs.aiKey
        if (key.isEmpty()) return
        busy = true
        val countNow = Learn.ratingCount()
        val prompt = try {
            buildTastePrompt()
        } catch (e: Exception) {
            busy = false
            return
        }
        status.value = stamp() + " 好みを分析中…"
        scope.launch {
            try {
                val res = askAuto(key, prompt, true, 0.4)
                val parsed = AiTaste.parse(res.first)
                if (parsed != null) {
                    AiTaste.apply(parsed, countNow)
                    liveR?.queue(Learn.snapshotDir(true))
                    liveR?.noteAiEvent(2)
                    flash("TASTE UPDATED")
                    status.value = stamp() + " 好みの分析 OK"
                } else {
                    retryAt = System.currentTimeMillis() + 10L * 60_000L
                    status.value = stamp() + " 好みの分析：返事が読めませんでした"
                }
            } catch (e: Exception) {
                retryAt = System.currentTimeMillis() + 10L * 60_000L
                status.value = stamp() + " 好みの分析：失敗 " + (e.message ?: "つながりません").take(60)
            } finally {
                refreshLine()
                busy = false
            }
        }
    }

    private fun runMake() {
        val key = Prefs.aiKey
        if (key.isEmpty()) return
        busy = true
        val prompt = try {
            buildMakePrompt()
        } catch (e: Exception) {
            busy = false
            return
        }
        status.value = stamp() + " 新しい素材を考え中…"
        scope.launch {
            try {
                val res = askAuto(key, prompt, true, 1.0)
                val made = AiLib.parseNew(res.first)
                if (made != null) {
                    val added = AiLib.add(made.designs)
                    val ms = made.set
                    var setAdded: AiItem? = null
                    if (ms != null) {
                        val l = AiLib.add(listOf(ms))
                        if (l.isNotEmpty()) setAdded = l[0]
                    }
                    AiLib.noteMade(Learn.listenMinutes())
                    nextGapMin = 20f + Random.nextInt(21)
                    if (added.isNotEmpty()) flash("NEW PATTERN ADDED") else if (setAdded != null) flash("NEW SET IDEA")
                    if (setAdded != null) startSet(setAdded)
                    status.value = stamp() + " ネタ帳 +" + added.size + (if (setAdded != null) "・セット案 +1" else "")
                } else {
                    retryAt = System.currentTimeMillis() + 10L * 60_000L
                    status.value = stamp() + " 新しい素材：返事が読めませんでした"
                }
            } catch (e: Exception) {
                retryAt = System.currentTimeMillis() + 10L * 60_000L
                status.value = stamp() + " 新しい素材：失敗 " + (e.message ?: "つながりません").take(60)
            } finally {
                refreshLine()
                busy = false
            }
        }
    }

    private fun startSet(s: AiItem) {
        activeSet = s
        setStep = 0
        setNextAt = 0L
    }

    /** セット案：決めた時間ごとに、味とムードの目標を 1 つずつ流れに渡す（ふつうの方向づけと同じ形で、ログに入る） */
    private fun stepSet(r: DjLive) {
        val s = activeSet ?: return
        val now = System.currentTimeMillis()
        if (now < setNextAt) return
        val st = s.steps
        if (st == null || setStep >= st.size) {
            activeSet = null
            return
        }
        val x = st[setStep]
        val f = FloatArray(Fl10.N) { 0.04f }
        f[x[0].coerceIn(0, Fl10.N - 1)] = 0.72f
        var sum = 0f
        for (v in f) sum += v
        for (i in f.indices) f[i] /= sum
        val d = Dir10(0, "d")
        d.flav = f
        d.rm = x[1]
        r.queue(d)
        setNextAt = now + x[2] * 60_000L
        setStep++
    }

    /** v18 の音のデザインの一覧（キック W・ランブル V・ベース A・パーカッション E・フック J・雰囲気 I と、AI の素材） */
    private fun catalogue18(): JSONArray {
        val a = JSONArray()
        for (i in Dsg18.kickEn.indices) a.put("W$i " + Dsg18.kickEn[i] + " / " + Dsg18.kickJa[i] + " (kick)")
        for (i in Dsg18.rumEn.indices) a.put("V$i " + Dsg18.rumEn[i] + " / " + Dsg18.rumJa[i] + " (rumble)")
        for (i in Dsg18.bassEn.indices) a.put("A$i " + Dsg18.bassEn[i] + " / " + Dsg18.bassJa[i] + " (bass)")
        for (i in Dsg18.percEn.indices) a.put("E$i " + Dsg18.percEn[i] + " / " + Dsg18.percJa[i] + " (percussion character)")
        for (i in 0 until Hk18.N) a.put("J$i " + Hk18.en[i] + " / " + Hk18.ja[i] + " (hook)")
        for (i in Dsg18.atmoEn.indices) a.put("I$i " + Dsg18.atmoEn[i] + " / " + Dsg18.atmoJa[i] + " (atmosphere)")
        for (x in AiLib.designs()) a.put(x.key + " " + x.name + " / " + x.ja + " (AI made " + x.type + ")")
        return a
    }

    private fun catalogue(): JSONArray {
        if (curVer >= 18) return catalogue18()
        val a = JSONArray()
        for (i in Fl10.kickJa.indices) a.put("K$i " + Fl10.kickEn[i] + " / " + Fl10.kickJa[i])
        for (i in Fl10.bassJa.indices) a.put("B$i " + Fl10.bassEn[i] + " / " + Fl10.bassJa[i])
        for (i in Fl10.stabJa.indices) a.put("S$i " + Fl10.stabEn[i] + " / " + Fl10.stabJa[i])
        for (i in Fl10.kindJa.indices) a.put("P$i " + Fl10.kindEn[i] + " / " + Fl10.kindJa[i])
        for (i in Cel14.tEn.indices) a.put("M$i " + Cel14.tEn[i] + " / " + Cel14.tJa[i] + " (cell timbre)")
        for (i in 0 until Cel14.N) a.put("C$i " + Cel14.dEn[i] + " / " + Cel14.dJa[i] + " (cell pattern)")
        for (i in Cel14.pEn.indices) a.put("X$i " + Cel14.pEn[i] + " / " + Cel14.pJa[i] + " (process)")
        for (i in Chord14.RINGS.indices) a.put("H$i " + Chord14.ringEn[i] + " / " + Chord14.ringJa[i] + " (chord cycle)")
        for (x in AiLib.designs()) a.put(x.key + " " + x.name + " / " + x.ja + " (AI made, base " + x.base + ")")
        return a
    }

    private fun buildTastePrompt(): String {
        val o = JSONObject()
        o.put("task", "taste_analysis")
        o.put("ratingHistory", Learn.historyForTaste(120))
        o.put("currentContext", Ctx.label(Ctx.now()))
        o.put("localPairScores", Learn.pairSummary())
        o.put("designCatalogue", catalogue())
        val fl = JSONArray()
        for (i in 0 until Fl10.N) fl.put(Fl10.ids[i] + " = " + Fl10.ja[i])
        o.put("flavours", fl)
        if (AiTaste.summary.isNotEmpty()) o.put("previousSummary", AiTaste.summary)
        o.put("instruction", if (curVer >= 18) TASTE_INSTR18 else TASTE_INSTR)
        return o.toString()
    }

    /** v18：素材づくりの質問（フックのパターンとパーカッションのループだけ） */
    private fun buildMakePrompt18(): String {
        val o = JSONObject()
        o.put("task", "create_new_material")
        o.put("context", Ctx.label(Ctx.now()))
        val t = JSONObject()
        t.put("summary", AiTaste.summary)
        t.put("explore", JSONArray(AiTaste.explore))
        val sm = Learn.summary()
        t.put("likes", JSONArray(sm.first))
        t.put("dislikes", JSONArray(sm.second))
        o.put("taste", t)
        val have = JSONArray()
        for (x in AiLib.all()) have.put(x.type + ":" + x.name)
        o.put("alreadyInLibrary", have)
        val cat = JSONObject()
        val hs = JSONArray()
        for (i in 0 until Hk18.N) hs.put("voice $i " + Hk18.en[i])
        cat.put("hookVoices", hs)
        val ds = JSONArray()
        for (i in Hk18.delayEn.indices) ds.put("delay $i " + Hk18.delayEn[i])
        cat.put("delayTypes", ds)
        val ps = JSONArray()
        for (i in Dsg18.percEn.indices) ps.put(Dsg18.percEn[i] + " patterns=" + Dsg18.percPats[i].size)
        cat.put("percussionCharacters", ps)
        cat.put("hookNoteOffsets", "0,1,3,5,7,12 (semitones above the key root; only these)")
        o.put("catalogue", cat)
        val fl = JSONArray()
        for (i in 0 until Fl10.N) fl.put(Fl10.ids[i])
        o.put("flavourIds", fl)
        o.put("instruction", MAKE_INSTR18)
        return o.toString()
    }

    private fun buildMakePrompt(): String {
        if (curVer >= 18) return buildMakePrompt18()
        val o = JSONObject()
        o.put("task", "create_new_material")
        o.put("context", Ctx.label(Ctx.now()))
        val t = JSONObject()
        t.put("summary", AiTaste.summary)
        t.put("explore", JSONArray(AiTaste.explore))
        val sm = Learn.summary()
        t.put("likes", JSONArray(sm.first))
        t.put("dislikes", JSONArray(sm.second))
        o.put("taste", t)
        val have = JSONArray()
        for (x in AiLib.all()) have.put(x.type + ":" + x.name)
        o.put("alreadyInLibrary", have)
        val cat = JSONObject()
        val ks = JSONArray()
        for (i in Fl10.kickJa.indices) ks.put(
            "K$i " + Fl10.kickEn[i] + " pitch=" + Fl10.kickF0[i] + " pitchEnd=" + Fl10.kickF1[i] + " decay=" + Fl10.kickDec[i] +
                " tau=" + Fl10.kickTau[i] + " click=" + Fl10.kickClk[i] + " drive=" + Fl10.kickDrv[i]
        )
        cat.put("kicks", ks)
        val bs = JSONArray()
        for (i in Fl10.bassJa.indices) bs.put(
            "B$i " + Fl10.bassEn[i] + " top=" + Fl10.bTop[i] + " low=" + Fl10.bLo[i] + " attack=" + Fl10.bAd[i] + " decay=" + Fl10.bCd[i] +
                " length=" + Fl10.bLen[i] + " patterns=" + Catalog10.bassPatterns(i).take(2).joinToString(",") + " (r=root f=5th o=octave b=b7 s=soft root)"
        )
        cat.put("basses", bs)
        val ss = JSONArray()
        for (i in Fl10.stabJa.indices) ss.put(
            "S$i " + Fl10.stabEn[i] + " chord=" + Fl10.sIv[i].joinToString(",") + " top=" + Fl10.sTop[i] + " decay=" + Fl10.sDec[i] +
                " fade=" + Fl10.sFd[i] + " q=" + Fl10.sQ[i]
        )
        cat.put("stabs", ss)
        cat.put("stabRhythms", JSONArray(Catalog10.stabPatterns()))
        val ps = JSONArray()
        for (i in Fl10.kindJa.indices) ps.put(
            "P$i " + Fl10.kindEn[i] + " maxHits=" + AiLib.maxHitsOf(i) + " patterns=" + Catalog10.percPatterns(i).take(3).joinToString(",")
        )
        cat.put("percussion", ps)
        val cs = JSONArray()
        for (i in Cel14.tEn.indices) cs.put("timbre $i " + Cel14.tEn[i])
        for (i in 0 until Cel14.N) cs.put("C$i " + Cel14.dEn[i] + " cycle=" + Cel14.design(i).cyc + " hits=" + Cel14.design(i).n)
        cat.put("cells", cs)
        val prs = JSONArray()
        for (i in Cel14.pEn.indices) prs.put(i.toString() + " " + Cel14.pEn[i])
        cat.put("processes", prs)
        val rgs = JSONArray()
        for (i in Chord14.RINGS.indices) rgs.put("H$i " + Chord14.ringEn[i] + " chords=" + (Chord14.RINGS[i].size / 2))
        cat.put("chordCycles", rgs)
        val rcs = JSONArray()
        for (i in 0 until Rec17.N) rcs.put("Q$i " + Rec17.label(i))
        cat.put("recipes", rcs)
        val lps = JSONArray()
        for (i in 0 until Loop15.N) lps.put("L$i " + Loop15.en[i])
        cat.put("harmonicLoops", lps)
        cat.put("patternChars", "16 steps: x=hit(82) X=accent(112) g=ghost(46) .=rest")
        o.put("catalogue", cat)
        val fl = JSONArray()
        for (i in 0 until Fl10.N) fl.put(Fl10.ids[i])
        o.put("flavourIds", fl)
        o.put("instruction", MAKE_INSTR)
        return o.toString()
    }

    private const val TASTE_INSTR =
        "You analyse the taste of a listener of an endless calm minimal techno BGM generator (no melodies). " +
            "ratingHistory is newest first: each entry has target (a design key from designCatalogue, OVERALL or SKIP), value (+1 like, -1 dislike), " +
            "the combo that was playing (designs, flavour, mood, bpm, density) and minutesAgoListened. OVERALL is a soft signal and SKIP is a tiny negative one. " +
            "Reply with ONLY one JSON object with exactly these keys: " +
            "{\"summary\":\"2-4 short lines of simple Japanese separated by newline, what the listener seems to like and dislike\"," +
            "\"designBias\":{\"<key from designCatalogue>\":0.5-1.8}," +
            "\"flavourBias\":{\"<flavour id>\":0.5-1.8}," +
            "\"moodHints\":{\"focus|groove|chill|deep\":0.5-1.8}," +
            "\"bpmPref\":{\"slow|midLow|midHigh|fast\":0.5-1.8}," +
            "\"densityPref\":{\"sparse|mid|full\":0.5-1.8}," +
            "\"explore\":[\"up to 5 short Japanese ideas of what to try next\"]}. " +
            "Entries whose target starts with IMPLICIT: are weak behavioural signals (skipfast = pressed NEXT within 30 seconds, vollow = volume lowered, pause, resume = came back after a pause, longlisten = listened 5+ minutes to the same combination) and count much less than explicit ratings. " +
            "Every entry has a context (weekday or weekend, and time of day). localPairScores shows combinations the app already learned. " +
            "Optionally also return \"pairBias\":{\"<designKey>+<designKey>\":0.5-1.6} for good or bad combinations (kick+bass, bass+stab, or two percussion keys, e.g. \"K3+B2\"), " +
            "and \"contextHints\":{\"morning|day|evening|night|lateNight|weekday|weekend\":{\"flavourBias\":{...},\"moodHints\":{...},\"designBias\":{...}}} only where the history shows a time-of-day or weekday/weekend pattern. " +
            "1.0 is neutral. Be gentle: stay near 1.0 unless the evidence is strong, never contradict explicit design ratings, and include only keys you have evidence for. No other text."

    private const val TASTE_INSTR18 =
        "You analyse the taste of a listener of an endless dark minimal techno DJ-set generator (cohesive 5-8 minute tracks, each with one hook, one percussion character, one kick/rumble/bass design). " +
            "ratingHistory is newest first: each entry has target (a design key from designCatalogue, OVERALL or SKIP), value (+1 like, -1 dislike), " +
            "the combo that was playing (designs, mood, bpm) and minutesAgoListened. OVERALL is a soft signal and SKIP is a tiny negative one. " +
            "Learn mainly which HOOK types (J: dub stab, hypnotic sequence, metal ping, dark arp), kick designs (W), rumble designs (V), bass designs (A), percussion characters (E) and tempo the listener likes. " +
            "Reply with ONLY one JSON object with exactly these keys: " +
            "{\"summary\":\"2-4 short lines of simple Japanese separated by newline, what the listener seems to like and dislike\"," +
            "\"designBias\":{\"<key from designCatalogue>\":0.5-1.8}," +
            "\"flavourBias\":{}," +
            "\"moodHints\":{\"focus|groove|chill|deep\":0.5-1.8}," +
            "\"bpmPref\":{\"slow|midLow|midHigh|fast\":0.5-1.8}," +
            "\"densityPref\":{\"sparse|mid|full\":0.5-1.8}," +
            "\"explore\":[\"up to 5 short Japanese ideas of what to try next\"]}. " +
            "Entries whose target starts with IMPLICIT: are weak behavioural signals (skipfast = pressed NEXT within 30 seconds, vollow = volume lowered, pause, resume = came back after a pause, longlisten = listened 5+ minutes to the same combination) and count much less than explicit ratings. " +
            "Every entry has a context (weekday or weekend, and time of day). localPairScores shows combinations the app already learned. " +
            "Optionally also return \"pairBias\":{\"<designKey>+<designKey>\":0.5-1.6} for good or bad combinations (kick+bass or bass+hook, e.g. \"W1+A2\"), " +
            "and \"contextHints\":{\"morning|day|evening|night|lateNight|weekday|weekend\":{\"moodHints\":{...},\"designBias\":{...}}} only where the history shows a time-of-day or weekday/weekend pattern. " +
            "1.0 is neutral. Be gentle: stay near 1.0 unless the evidence is strong, never contradict explicit design ratings, and include only keys you have evidence for. No other text."

    private const val MAKE_INSTR18 =
        "Invent NEW material for a dark minimal techno DJ-set generator (think Basic Channel dub, Donato Dozzy, Mike Parker, Sandwell District, Rrose; imitate moods only). " +
            "Each track has a small fixed palette: kick + rumble, one-note bass, hats, ONE percussion loop and ONE hook with a tempo-synced delay. The harmony is static (one key, one chord or a single-note pedal). " +
            "You may invent only two kinds of items. Keep patterns sparse, groovy and hypnotic: 2-6 hook hits per bar, never a tune. " +
            "Reply with ONLY one JSON object: {\"items\":[2 to 5 items],\"setIdea\":{...}}. Item shapes: " +
            "hook {\"type\":\"hook\",\"name\":\"<=12 ASCII capitals\",\"ja\":\"<=12 chars Japanese name\",\"voice\":0-3 (0 dub chord stab, 1 hypnotic FM sequence, 2 metal ping, 3 dark arp),\"steps\":[16 velocities 0-127, 2-6 hits],\"notes\":[16 semitone offsets above the key root, each ONLY one of 0,1,3,5,7,12 (1 is a dark b2 tension, 3 a minor third)],\"delay\":0|1|2 (0 dotted 1/8, 1 straight 1/8, 2 dotted 1/4)}; " +
            "percussion {\"type\":\"perc\",\"name\",\"ja\",\"kind\":0-13 (3 shaker, 4 tom, 6 metal, 8 bell, 9 conga, 10 hand, 11 wood, 12 tick, 13 brush; the app maps it to ride / shaker / tuned tom / metal ping),\"steps\":[16 velocities 0-127] OR \"euclid\":{\"k\":1-9,\"n\":8|16,\"rot\":0-15},\"decay\":0.6-1.6,\"pitch\":0.7-1.5,\"tone\":0.7-1.4}. " +
            "Optional setIdea: {\"name\",\"ja\",\"steps\":[{\"flavour\":\"<any id from flavourIds>\",\"mood\":\"focus|groove|chill|deep\",\"minutes\":3-12}]} with 2-6 steps, about 20-30 minutes in total (the mood is what counts). " +
            "You may make two close variants of one idea for an A/B audition: give both items the same short \"group\" string and \"variant\":\"A\" or \"B\" (at most 2 pairs per reply); the better-liked one is kept. " +
            "Keep every value inside its range; omit a parameter to leave it at its base value. No other text."

    private const val MAKE_INSTR =
        "Invent NEW material for a calm DARK minimal techno BGM generator (no melodies, no lead sounds). The style is dark, hypnotic minimal / deep techno (think Mike Parker, Donato Dozzy, Rrose, Sandwell District, Basic Channel dub, late-night Villalobos; imitate moods only). Keep it dark but crisp, never muddy: transients stay tight, the tone is low and dark. Prefer minor, Phrygian or Aeolian colours; chords are minor, m(add11), m7 without 9th, sus2/sus4 or fifths and fourths in a low register (about C2-C4, nothing bright above C5; no major thirds, no major 7ths). Dissonance only rarely and on purpose (a b2 or a tritone). Hats and shakers are low in level and a little low in tone; kicks are deep, round or rumbling; basses are sub or deep rolling; stabs are low dub chords. Recipes now include HYPNOTIC LOOP, TUNNEL, DRONE TECHNO and LATE NIGHT. Tempo 120-128 BPM. Make fresh small variations of the patterns and sound parameters in the catalogue, " +
            "in line with the listener's taste (taste, likes, dislikes) but also try some contrast. Avoid copying alreadyInLibrary. " +
            "Reply with ONLY one JSON object: {\"items\":[3 to 6 items],\"setIdea\":{...}}. Item shapes: " +
            "percussion {\"type\":\"perc\",\"name\":\"<=12 ASCII capitals\",\"ja\":\"<=12 chars Japanese name\",\"kind\":0-13,\"steps\":[16 velocities 0-127] OR \"euclid\":{\"k\":1-9,\"n\":8|16,\"rot\":0-15},\"decay\":0.6-1.6,\"pitch\":0.7-1.5,\"tone\":0.7-1.4}; " +
            "bass {\"type\":\"bass\",\"name\",\"ja\",\"base\":0-15,\"steps\":[16 velocities 0-127],\"notes\":[16 semitone offsets, each only 0, 7, 10 or 12],\"top\":250-1300,\"low\":60-160,\"attack\":0.08-1.0,\"decay\":0.06-0.8,\"length\":0.5-8}; " +
            "stab {\"type\":\"stab\",\"name\",\"ja\",\"base\":0-8,\"steps\":[16 velocities 0-127, 1-8 hits],\"chord\":[semitones above the root, minor 7 / 9 / 11 or sus: from 0,2,3,5,7,10,12,14,15,17,19; 3-6 notes starting at 0],\"top\":1200-4800,\"decay\":0.08-0.4,\"fade\":0.05-0.25,\"q\":0.2-0.65}; " +
            "kick {\"type\":\"kick\",\"name\",\"ja\",\"base\":0-15,\"pitch\":60-220,\"pitchEnd\":0-6,\"decay\":0.08-0.55,\"tau\":0.008-0.09,\"click\":0-20,\"drive\":0-0.7}; " +
            "cell (a short pattern figure that repeats exactly and cannot be sung, soft and low-to-mid; never a tune) {\"type\":\"cell\",\"name\",\"ja\",\"timbre\":0-7 (0 marimba,1 muted pluck,2 felt piano,3 soft bell,4 soft organ,5 clap,6 conga,7 wood),\"cycle\":3|5|6|12|16,\"steps\":[16 velocities 0-127, 3-8 hits, only the first cycle steps count],\"degrees\":[16 integers 0-5, small moves: which of the six notes of the current chord, 0=root]}; " +
            "process {\"type\":\"process\",\"name\",\"ja\",\"process\":\"phase|build|addsub|interlock|augment\",\"stepBars\":4|8,\"sectionPhrases\":8-22}; " +
            "chordCycle {\"type\":\"chordCycle\",\"name\",\"ja\",\"chords\":[4-11 of {\"root\":0-11 semitones above the key,\"quality\":\"m7|maj7|7sus|7|m6\"}], neighbouring chords should share common tones}; " +
            "harmonicLoop (a Glass-style loop, minor or modal and cool, each chord lasts 1-2 bars) {\"type\":\"harmonicLoop\",\"name\",\"ja\",\"chords\":[2-4 of {\"root\":0-11,\"quality\":\"m7|maj7|7sus|7|m6\"}]}; " +
            "melody (a simple slow restrained theme in steps, mostly half and whole notes, never a copied tune) {\"type\":\"melody\",\"name\",\"ja\",\"timbre\":0-3 (0 flute,1 soft bell,2 organ,3 mellow saw),\"degrees\":[3-10 scale steps from -3 to 3 relative to the tonic, neighbours differ by at most 2],\"durations\":[same count, each 4|8|16 sixteenth steps]}; " +
            "moduleSet (Riley-style small modules derived from each other by adding, removing, shifting or changing one note) {\"type\":\"moduleSet\",\"name\",\"ja\",\"modules\":[6-16 arrays of 16 integers, -1 rest or 0-5 chord note, 2-9 notes each]}. " +
            "Optional setIdea: {\"name\",\"ja\",\"steps\":[{\"flavour\":\"<flavourIds>\",\"mood\":\"focus|groove|chill|deep\",\"minutes\":3-12}]} with 2-6 steps, about 20-30 minutes in total. " +
            "You may make two close variants of one idea for an A/B audition: give both items the same short \"group\" string and \"variant\":\"A\" or \"B\" (at most 2 pairs per reply); the better-liked one is kept. " +
            "Sparse, groovy patterns are better than busy ones: at most 3 hits for rim/snap/bell/tick, 4 for clap/metal, 6 for tom/conga/hand/wood, 9 otherwise. " +
            "Keep every value inside its range; omit a parameter to leave it at its base value. No other text."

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
    val modelLine = MutableStateFlow("モデル：自動")

    /** 設定に出す、今日の呼び出し数（モデルごと） */
    val usageLine = MutableStateFlow("")

    fun refreshLine() {
        val n = cachedModels().size
        modelLine.value = "モデル：自動" + (if (lastModel.isNotEmpty()) "（最後：$lastModel）" else "") + (if (n > 0) " · ${n}件使えます" else "")
        val u = usageToday()
        usageLine.value = if (u.isEmpty()) "" else "今日：" + u.entries.sortedByDescending { it.value }.joinToString(" ") { it.key.removePrefix("gemini-") + " x" + it.value }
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

    @Synchronized
    private fun dropModel(n: String) {
        saveModels(cachedModels().filter { it != n })
    }

    @Synchronized
    private fun loadCool() {
        if (coolLoaded) return
        coolLoaded = true
        try {
            val o = JSONObject(Prefs.rawGet("ai_cool") ?: "{}")
            for (k in o.keys()) cool[k] = o.optLong(k)
        } catch (e: Exception) {
        }
    }

    @Synchronized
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

    @Synchronized
    private fun recordUse(n: String) {
        val m = HashMap(usageToday())
        m[n] = (m[n] ?: 0) + 1
        val mo = JSONObject()
        for ((k, v) in m) mo.put(k, v)
        Prefs.rawPut("ai_use", JSONObject().put("day", today()).put("m", mo).toString())
    }

    /** 試す順：tiers の順に、各層は安定版を回して（使いを散らす）、そのあとプレビュー版 */
    @Synchronized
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

    // ---- 参考曲（動画を聴く呼び出し。RefLearn から） ----

    /** 動画を聴けるのは Gemini だけ。pro → flash → flash-lite の順に、休んでいないものを層ごとに 2 つまで */
    internal fun videoModels(key: String): List<String> {
        loadCool()
        val list = candidates(models(key).filter { it.startsWith("gemini-") }, intArrayOf(0, 1, 2))
        return list.groupBy { tierOf(it) }.values.flatMap { it.take(2) }
    }

    internal fun videoOk(model: String) {
        lastModel = model
        recordUse(model)
        refreshLine()
    }

    /** 制限（429）・サーバーの不調はモデルを休ませる。モデルが無い（404）ときは一覧から外す。400 はここに渡さない */
    internal fun videoFailed(model: String, code: Int, resp: String) {
        if (code == 404 && !resp.contains("models/")) return
        errFor(model, code, resp)
    }

    private class ModelEx(val kind: Int, msg: String) : RuntimeException(msg)

    /** 良いモデルから（heavy）または軽いモデルから順に、最大 4 回まで試す。音は止めない（IO スレッドで） */
    private fun askAuto(key: String, prompt: String, heavy: Boolean, temp: Double = 0.9): Pair<String, String> {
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
                val text = ask(key, m, prompt, tierOf(m) == 0, temp)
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

    private fun ask(key: String, model: String, prompt: String, slow: Boolean, temp: Double = 0.9): String {
        val body = JSONObject()
        body.put("contents", JSONArray().put(JSONObject().put("parts", JSONArray().put(JSONObject().put("text", prompt)))))
        val gc = JSONObject()
        val gemma = model.startsWith("gemma-")
        if (!gemma) gc.put("responseMimeType", "application/json")
        gc.put("temperature", temp)
        if (model.contains("2.5") && model.contains("flash")) gc.put("thinkingConfig", JSONObject().put("thinkingBudget", 0))
        body.put("generationConfig", gc)
        val url = URL("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent")
        val c = url.openConnection() as HttpURLConnection
        try {
            c.requestMethod = "POST"
            c.connectTimeout = 10_000
            c.readTimeout = if (slow) 60_000 else 25_000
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

    private fun buildState(np: NowPlaying): JSONObject {
        val o = JSONObject()
        if (np.ver >= 11) {
            val rq = JSONObject()
            rq.put("selected", Req10.ids[np.reqMode.coerceIn(0, 5)])
            rq.put("active", Req10.ids[np.reqEff.coerceIn(0, 5)])
            val sf = Engine.sleepFrac()
            if (sf >= 0f) rq.put("sleepTimerLeftFraction", Math.round(sf * 100f) / 100.0)
            o.put("request", rq)
        }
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
        "You are the DJ brain of a calm DARK minimal techno BGM generator (hypnotic, deep, low and crisp, never muddy; tempo 120-128). Rules: no melodies; sparse moments (kick only, single pulse, bass only) are good; " +
            "respect the user's likes and dislikes (userLikes, userDislikes, biasFactor) but keep about a quarter of your choices exploratory and never lock into one sound; " +
            "change things gradually. Reply with ONLY one JSON object, exactly this shape and no other keys: " +
            "{\"intent\":\"very short simple English phrase (<=5 words)\",\"flavourTarget\":{\"<flavour id>\":0.0-1.0,...},\"bpmTarget\":116-129,\"swapLanes\":[\"kick|bass|stab|perc\"],\"preferDesigns\":[\"K3\"],\"avoidDesigns\":[\"B2\"],\"event\":\"one of available.events\",\"density\":\"sparse|mid|full\",\"levelAdjust\":{\"kick|bass|stab|perc\":0.4-1.4},\"requestMode\":\"focus|groove|chill|deep|sleep\"}. " +
            "If planRequest is true, also include \"plan\":\"<=12 words simple English long-term direction for the next 30 minutes\"; later calls get it as longTermPlan, so follow it loosely. " +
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
            else -> Dsg18.hasKey(k)
        }
    }
}
