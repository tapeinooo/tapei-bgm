package app.tapeibgm

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * 参考曲：公開されている YouTube の URL を Gemini に聴いてもらい、曲の型（RefStyle）を覚える。
 * 利用者が渡すのは URL だけ（文字でのお願いはしない）。キーは見出し（ヘッダー）で送り、ログにも画面にも出さない。
 */
object RefLearn {
    /** 設定画面に出す、いまの様子・最後の結果 */
    val status = MutableStateFlow("")

    val busy = MutableStateFlow(false)

    /** 覚えるのに成功するたびに増える（入力欄を空にする印） */
    val done = MutableStateFlow(0)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private const val CLIP_SEC = 60
    private const val MAX_CLIPS = 4
    private const val MAX_REQUESTS = 8
    private const val DEADLINE_MS = 8L * 60_000L

    private const val MSG_NO_KEY = "Geminiのキーがありません。上の欄に入れてください。"
    private const val MSG_BAD_URL = "YouTubeの動画のURLを貼ってください。"
    private const val MSG_BAD_KEY = "キーが正しくないようです。確かめてください。"
    private const val MSG_NOT_PUBLIC = "この動画は聴けませんでした。公開されている動画か確かめてください。"
    private const val MSG_QUOTA = "AIの使える回数がいっぱいです。時間をおいて、または明日ためしてください。"
    private const val MSG_NETWORK = "つながりません。ネットを確かめて、もう一度ためしてください。"
    private const val MSG_PARSE = "AIの返事を読み取れませんでした。もう一度ためしてください。"

    /** 聴く区間（秒） */
    private class Clip(val start: Int, val end: Int)

    /** 画面に出す文をそのまま持つ失敗 */
    private class Fail(msg: String) : RuntimeException(msg)

    /** 受け付ける形：youtu.be/…、youtube.com/watch?v=…、music.youtube.com、/live/ */
    private val ID_RE = Regex(
        "(?:^|//|\\s)(?:www\\.|m\\.|music\\.)?(?:youtube\\.com/(?:watch\\?(?:[^\\s#]*?&)?v=|live/)|youtu\\.be/)([A-Za-z0-9_-]{11})(?![A-Za-z0-9_-])"
    )

    private fun videoId(input: String): String? = ID_RE.find(input.trim())?.groupValues?.get(1)

    /** ボタンを押したとき。動いている間は何もしない */
    @Synchronized
    fun start(input: String) {
        if (busy.value) return
        val key = Prefs.aiKey
        if (key.isEmpty()) {
            status.value = MSG_NO_KEY
            return
        }
        val id = videoId(input)
        if (id == null) {
            status.value = MSG_BAD_URL
            return
        }
        busy.value = true
        status.value = "動画の情報を取得中"
        scope.launch {
            try {
                val url = "https://www.youtube.com/watch?v=$id"
                val clips = planClips(url)
                status.value = "AIが聴いています（1〜2分かかります）"
                val found = listen(key, url, clips)
                Prefs.addRefStyles(found)
                status.value = "${found.size}つの型を覚えました"
                done.value = done.value + 1
            } catch (e: Fail) {
                status.value = e.message ?: MSG_PARSE
            } catch (e: IOException) {
                status.value = MSG_NETWORK
            } catch (e: Exception) {
                status.value = MSG_PARSE
            } finally {
                busy.value = false
            }
        }
    }

    // ---- 動画の情報（長さ・曲目） ----

    /** 取れなくても続ける（60〜120 秒を 1 か所聴く） */
    private fun planClips(url: String): List<Clip> {
        val page = try {
            fetchPage(url)
        } catch (e: Exception) {
            ""
        }
        val length = Regex("\"lengthSeconds\":\"(\\d{1,7})\"").find(page)?.groupValues?.get(1)?.toIntOrNull() ?: 0

        val starts = tracklist(description(page)).filter { length <= 0 || it < length }
        if (starts.size >= 2) {
            val tracks = ArrayList<Clip>()
            for (i in starts.indices) {
                val s = starts[i]
                val e = if (i + 1 < starts.size) starts[i + 1] else if (length > 0) length else s + 300
                if (e - s >= 30) tracks.add(Clip(s, e))
            }
            if (tracks.isNotEmpty()) {
                // ミックス全体にばらけた曲を選び、それぞれのまん中を聴く
                val n = tracks.size
                val pick = if (n <= MAX_CLIPS) tracks else (0 until MAX_CLIPS).map { tracks[(2 * it + 1) * n / (2 * MAX_CLIPS)] }
                return pick.map { t ->
                    val s = maxOf(t.start, (t.start + t.end) / 2 - CLIP_SEC / 2)
                    Clip(s, minOf(t.end, s + CLIP_SEC))
                }
            }
        }
        if (length >= 240) {
            return listOf(15, 35, 55, 75).map {
                val s = (length.toLong() * it / 100L).toInt()
                Clip(s, minOf(length, s + CLIP_SEC))
            }
        }
        if (length > 0) {
            val s = maxOf(0, (length - CLIP_SEC) / 2)
            return listOf(Clip(s, minOf(length, s + CLIP_SEC)))
        }
        return listOf(Clip(60, 120))
    }

    private fun fetchPage(url: String): String {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 10_000
            c.readTimeout = 20_000
            c.setRequestProperty("User-Agent", "Mozilla/5.0")
            c.setRequestProperty("Accept-Language", "en")
            if (c.responseCode !in 200..299) return ""
            return c.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            c.disconnect()
        }
    }

    /** ページの中の説明文（JSON の文字列）。長いので正規表現を使わず、終わりの " を順に探す */
    private fun description(page: String): String {
        val mark = "\"shortDescription\":\""
        val at = page.indexOf(mark)
        if (at < 0) return ""
        val from = at + mark.length
        var i = from
        while (i < page.length && page[i] != '"') i += if (page[i] == '\\') 2 else 1
        if (i >= page.length) return ""
        return try {
            JSONTokener("\"" + page.substring(from, i) + "\"").nextValue() as? String ?: ""
        } catch (e: Exception) {
            ""
        }
    }

    /** 曲目の時刻（「00:00 Title」「1:02:03 Title」の行） */
    private fun tracklist(desc: String): List<Int> {
        val re = Regex("(?:^|[\\s\\[(])((?:\\d{1,2}:)?\\d{1,2}:\\d{2})(?![\\d:])")
        val out = ArrayList<Int>()
        for (line in desc.split('\n')) {
            val t = re.find(line)?.groupValues?.get(1) ?: continue
            var sec = 0
            for (part in t.split(':')) sec = sec * 60 + (part.toIntOrNull() ?: 0)
            out.add(sec)
        }
        return out.distinct().sorted()
    }

    // ---- Gemini に聴いてもらう ----

    /**
     * 良いモデルから順に試す。400 のときは形を簡単にしていく：
     * 0＝全部の指定あり、1＝解像度・mediaProcessing・fps なし、2＝さらに 1 区間だけ。
     */
    private fun listen(key: String, url: String, clips: List<Clip>): List<RefStyle> {
        val models = AiDj.videoModels(key)
        if (models.isEmpty()) throw Fail(MSG_QUOTA)
        val deadline = System.currentTimeMillis() + DEADLINE_MS
        var variant = 0
        var requests = 0
        var last = MSG_PARSE
        var i = 0
        while (i < models.size && requests < MAX_REQUESTS && System.currentTimeMillis() < deadline) {
            val model = models[i]
            val used = if (variant >= 2) listOf(clips[clips.size / 2]) else clips
            requests++
            try {
                val (code, resp) = post(key, model, body(url, used, variant))
                if (code in 200..299) {
                    val found = parse(resp, url, used)
                    if (found.isNotEmpty()) {
                        AiDj.videoOk(model)
                        return found
                    }
                    last = MSG_PARSE
                    i++
                    continue
                }
                val low = resp.lowercase()
                if (code == 401 || low.contains("api key not valid") || low.contains("api_key_invalid")) throw Fail(MSG_BAD_KEY)
                if (code == 429 || low.contains("resource_exhausted")) {
                    AiDj.videoFailed(model, code, resp)
                    last = MSG_QUOTA
                    i++
                } else if (code == 400) {
                    // 頼み方か動画の問題。モデルは休ませない
                    last = if (looksPrivate(low)) MSG_NOT_PUBLIC else MSG_PARSE
                    if (variant == 0) variant = 1 else if (variant == 1 && clips.size > 1) variant = 2 else i++
                } else if (code == 403) {
                    last = MSG_NOT_PUBLIC
                    i++
                } else {
                    AiDj.videoFailed(model, code, resp)
                    last = MSG_NETWORK
                    i++
                }
            } catch (e: IOException) {
                last = MSG_NETWORK
                i++
            }
        }
        throw Fail(last)
    }

    private fun looksPrivate(low: String): Boolean =
        listOf("private", "permission", "unavailable", "not public", "cannot fetch", "unable to").any { low.contains(it) }

    private fun body(url: String, clips: List<Clip>, variant: Int): String {
        val parts = JSONArray()
        for ((n, c) in clips.withIndex()) {
            parts.put(JSONObject().put("text", "Clip ${n + 1}:"))
            val meta = JSONObject().put("startOffset", "${c.start}s").put("endOffset", "${c.end}s")
            // mediaProcessing を付けるときは mimeType が必要（API の 400 で判明）
            val part = JSONObject().put("fileData", JSONObject().put("fileUri", url).put("mimeType", "video/*"))
            if (variant == 0) {
                meta.put("fps", 0.2)
                part.put("mediaProcessing", "STATIC")
            }
            part.put("videoMetadata", meta)
            parts.put(part)
        }
        parts.put(JSONObject().put("text", prompt(clips.size)))
        val gc = JSONObject().put("responseMimeType", "application/json").put("temperature", 0.2)
        if (variant == 0) gc.put("mediaResolution", "MEDIA_RESOLUTION_LOW")
        return JSONObject()
            .put("contents", JSONArray().put(JSONObject().put("parts", parts)))
            .put("generationConfig", gc)
            .toString()
    }

    private fun post(key: String, model: String, body: String): Pair<Int, String> {
        val c = URL("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent").openConnection() as HttpURLConnection
        try {
            c.requestMethod = "POST"
            c.connectTimeout = 15_000
            c.readTimeout = 180_000
            c.doOutput = true
            c.setRequestProperty("Content-Type", "application/json")
            c.setRequestProperty("x-goog-api-key", key)
            c.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = c.responseCode
            val stream = if (code in 200..299) c.inputStream else c.errorStream
            val resp = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
            return Pair(code, resp)
        } finally {
            c.disconnect()
        }
    }

    /** 返事から型を拾う。読めないもの・ベースのないものは捨てる */
    private fun parse(resp: String, url: String, clips: List<Clip>): List<RefStyle> {
        val out = ArrayList<RefStyle>()
        try {
            val parts = JSONObject(resp).getJSONArray("candidates").getJSONObject(0).getJSONObject("content").getJSONArray("parts")
            val text = StringBuilder()
            for (i in 0 until parts.length()) {
                val p = parts.optJSONObject(i) ?: continue
                if (!p.optBoolean("thought", false)) text.append(p.optString("text"))
            }
            val styles = AiLib.jsonOf(text.toString())?.optJSONArray("styles") ?: return out
            val now = System.currentTimeMillis()
            val used = HashSet<Int>()
            for (i in 0 until minOf(styles.length(), clips.size)) {
                val o = styles.optJSONObject(i) ?: continue
                val data = RefSchema.sanitize(o) ?: continue
                var k = o.optInt("clip", i + 1) - 1
                if (k !in clips.indices || !used.add(k)) k = i
                out.add(
                    RefStyle(
                        "r$now-$i", data.optString("name"), url, clips[k].start, now, true, 0, data
                    )
                )
            }
        } catch (e: Exception) {
            // 形がちがえば、拾えたぶんだけ
        }
        return out
    }

    private fun prompt(count: Int): String = """
You are analysing $count audio clip(s) taken from a public DJ mix or track (deep minimal / deep tech / minimal techno and related).
Your goal is to describe each clip as a reusable "style type" for a step sequencer that synthesizes its own sounds.
The audio you receive is heavily compressed (about 1 kbps, mono), so do NOT guess fine timbre. Listen for robust musical structure:
tempo, the bass rhythm and how its pitch moves, kick / hat / clap / percussion placement, swing, and how often the arrangement changes.
When unsure, give conservative, typical estimates rather than inventing detail. Ignore the video images.

Return JSON only, no prose, exactly in this shape, with one entry in "styles" per clip, in clip order:
{"styles":[{
 "clip": 1,
 "name": "short English name, at most 20 characters",
 "bpm": 124.0,
 "swing": 0.08,
 "mode": "aeolian" | "phrygian" | "dorian",
 "bass": {"grid": [16 or 32 integers 0-127], "deg": [same length as grid, semitones], "gate": "short" | "mid" | "long", "register": "low" | "mid", "glide": false},
 "kick": {"character": "round" | "punchy" | "deep" | "tight", "rumble": 0.0},
 "hats": {"closed": [16 integers], "open": [16 integers]},
 "clap": [16 integers],
 "perc": {"kind": "toms" | "conga" | "shaker" | "rim" | "ride" | "metal", "grid": [16 integers]},
 "hook": {"kind": "none" | "stab" | "seq" | "pad" | "ping", "grid": [16 integers], "deg": [16 semitone integers], "chord": "none" | "m7" | "m9" | "quartal"},
 "atmo": {"hum": 0.0, "noise": 0.0},
 "energy": {"changeBars": 4 | 8 | 16, "breakdown": false},
 "tags": ["up to 5 short English words"]
}]}

Rules:
- Grids are 16th-note steps of one 4/4 bar. Index 0 is the downbeat of beat 1; beats 2, 3, 4 are indexes 4, 8, 12. Values are velocities 0-127, 0 means silent.
- A bass grid of 32 means two bars; use 32 only when the bass pattern really is two bars long. Write the actual bass rhythm, including off-beat and syncopated notes.
- "deg" is the pitch of each step in semitones relative to the track's root, using only 0, 3, 5, 7, 10, 12, -5, -2 (nearest one). Use 0 on silent steps.
- "swing" is the delay of every second 16th as a fraction of a 16th step, from 0 (straight) to 0.2.
- "rumble", "hum" and "noise" are amounts from 0 to 1. "changeBars" is how often something is added, removed or changed.
- "name" must be evocative but generic: never use artist, DJ, channel, label or track names, and no copyrighted titles.
""".trim()
}
