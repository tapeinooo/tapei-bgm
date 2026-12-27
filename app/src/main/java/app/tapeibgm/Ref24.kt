package app.tapeibgm

import org.json.JSONArray
import org.json.JSONObject

/**
 * v24：参考曲の「型」（覚えた型・内蔵の型）からトラックを作る（v25 の選び方は Ref25.kt）。判断は h10（salt 2400〜2499）だけで、古い Random は引かない。
 * 型を使わないトラックと ver≤23 はこのファイルの結果を使わない。選んだ型の中身は流れのログに残す（★ を同じ音で鳴らすため）。
 */
class RefPick(val id: String, val name: String, val data: JSONObject)

/** 内蔵の型（assets/ref_presets.json）。読み方はアプリと headless で違うので、外から loader を渡す */
object RefPresets {
    @Volatile var loader: (() -> String?)? = null
    private var cache: List<RefStyle>? = null

    @Synchronized
    fun base(): List<RefStyle> {
        cache?.let { return it }
        val load = loader ?: return emptyList()
        val out = ArrayList<RefStyle>()
        try {
            val a = JSONObject(load() ?: "{}").optJSONArray("styles")
            if (a != null) for (i in 0 until a.length()) {
                val o = a.optJSONObject(i) ?: continue
                val id = o.optString("id")
                val data = RefSchema.sanitize(o.optJSONObject("data") ?: continue) ?: continue
                if (id.isNotEmpty()) out.add(RefStyle(id, o.optString("name"), "", 0, 0L, true, 0, data))
            }
        } catch (e: Exception) {
            // 読めなければ内蔵の型なし
        }
        cache = out
        return out
    }

    fun count(): Int = base().size
}

object Ref24Pick {
    /** このトラックを型から作るなら、その型（使わないなら null） */
    fun choose(seed: Long, idx: Int, ver: Int, mood: Int): RefPick? {
        if (!Prefs.refOn) return null
        val key = Trk22.keyOf(seed, idx)
        if (h10(0, key, 2400) >= Prefs.refShare / 100f) return null
        val pool = ArrayList<RefStyle>()
        for (r in Prefs.refStyles()) if (r.enabled) pool.add(r)
        // 自分で覚えさせた型が（使える形で）ないときは、内蔵の型のスイッチに関係なく内蔵の型を使う（スイッチは隠している）
        if (Prefs.refPresetsOn || pool.isEmpty()) {
            val likes = Prefs.presetLikes()
            for (r in RefPresets.base()) pool.add(r.copy(likes = likes[r.id] ?: 0))
        }
        if (pool.isEmpty()) return null
        // v25：ムードの激しさに近い型ほど選ぶ。v24 は点だけ
        val w = FloatArray(pool.size) {
            val r = pool[it]
            if (ver >= 25) Ref25.weight(r.likes, Ref25.intensityOf(r.id, r.data), mood) else 1f + r.likes.coerceIn(0, 5)
        }
        var sum = 0f
        for (x in w) sum += x
        if (sum <= 0f) return null
        var u = h10(1, key, 2401) * sum
        var pick = pool[w.indexOfLast { it > 0f }]
        for (i in pool.indices) {
            u -= w[i]
            if (u < 0f) {
                pick = pool[i]
                break
            }
        }
        return RefPick(pick.id, noVoice(pick.data.optString("name").ifEmpty { pick.name }), pick.data)
    }

    /** 人の声は使わないので、名前からも声の言葉を外す（タグは曲作りでは読まない） */
    private val VOICE = Regex("\\b(VOCALS?|VOX|VOICES?|CHANTS?|CHOIR|SPOKEN|SINGERS?|ACAPELLA|SUNG)\\b", RegexOption.IGNORE_CASE)

    private fun noVoice(name: String): String =
        name.replace(VOICE, "").replace(Regex(" +"), " ").trim().ifEmpty { "DEEP TYPE" }
}

/** 1 トラックぶんの、型をエンジンの形にしたもの。同じ (型, key) なら必ず同じになる */
class Ref24(val pick: RefPick, private val key: Int, ver: Int = 24, mood: Int = 0) {
    private val d = pick.data
    private val bassO = d.optJSONObject("bass") ?: JSONObject()
    private val hookO = d.optJSONObject("hook") ?: JSONObject()

    val name: String = pick.name

    /** v25：この型の激しさ（0〜1） */
    val intensity: Float = Ref25.intensityOf(pick.id, d)

    /** v25：落ち着いたムードで使う（テンポは 125 まで） */
    private val calm = ver >= 25 && Ref25.calm(mood)

    /** v25：ムードの目標より激しい型は、16 分の刻みを間引き、飾りの 16 分も足さない */
    val thinned: Boolean = calm && intensity > Ref25.target(mood) + 0.2f

    /** テンポ（±1 の揺らしのあと 121〜127。v25 の落ち着いたムードは 125 まで） */
    val bpm: Float = (d.optDouble("bpm", 124.0).toFloat() +
        h10(0, key, 2402).let { if (it < 0.33f) -1f else if (it > 0.66f) 1f else 0f }).coerceIn(121f, if (calm) 125f else 127f)

    /** 裏の 16 分の遅れ（1 ステップに対する割合） */
    val swing: Float = d.optDouble("swing", 0.0).toFloat().coerceIn(0f, 0.16f)

    val mode: Int = when (d.optString("mode")) {
        "phrygian" -> 1
        "dorian" -> 2
        else -> 0
    }

    val kickD: Int = when (d.optJSONObject("kick")?.optString("character")) {
        "punchy" -> 1
        "deep" -> 2
        "tight" -> 0
        else -> 3
    }

    /** ランブルの量（v22 と同じく、ふだんは無しか控えめ） */
    val rumbleK: Float = (d.optJSONObject("kick")?.optDouble("rumble", 0.0)?.toFloat() ?: 0f).let {
        if (it < 0.25f) 0f else 0.6f * minOf(1f, it / 0.6f)
    }

    private val hum = d.optJSONObject("atmo")?.optDouble("hum", 0.2)?.toFloat() ?: 0.2f
    private val noise = d.optJSONObject("atmo")?.optDouble("noise", 0.2)?.toFloat() ?: 0.2f

    /** Trk22 の雰囲気の番号（-1 なし・2 ハム・3 スタティック・4 両方） */
    val atmoType: Int = if (maxOf(hum, noise) < 0.1f) -1 else if (hum > noise * 1.5f) 2 else if (noise > hum * 1.5f) 3 else 4
    val atmoMul: Float = 0.6f + 0.8f * maxOf(hum, noise)

    val changeBars: Int = (d.optJSONObject("energy")?.optInt("changeBars", 8) ?: 8).let { if (it == 4 || it == 16) it else 8 }
    val breakdown: Boolean = d.optJSONObject("energy")?.optBoolean("breakdown", false) ?: false

    /** フックの声（-1 はなし）。stab・pad → DUB STAB、seq → HYPNOTIC SEQ、ping → METAL PING */
    val hookVoice: Int = when (hookO.optString("kind")) {
        "stab", "pad" -> 0
        "seq" -> 1
        "ping" -> 2
        else -> -1
    }
    val pad: Boolean = hookO.optString("kind") == "pad"

    /** 型のフックの音量（声ごとに、組み込みのフックと同じくらいへ下げる） */
    val hookLevel: Float = when (hookO.optString("kind")) {
        "stab" -> 0.65f
        "seq" -> 0.45f
        "ping" -> 0.42f
        else -> 1f
    }

    /** v20 の和音の積み方の番号（-1 はおまかせ） */
    val chordStyle: Int = when (hookO.optString("chord")) {
        "m7" -> 0
        "m9" -> 1
        "quartal" -> 2
        else -> -1
    }

    private val percKind: String = d.optJSONObject("perc")?.optString("kind") ?: "shaker"
    val rim: Boolean = percKind == "rim"

    /** クラップのステップと、その強さの倍率（型が空ならクラップなし） */
    val clapSteps: IntArray
    val clapVel = FloatArray(16)

    init {
        val c = strongest(grid(d.optJSONArray("clap")), 4)
        clapSteps = (0 until 16).filter { c[it] > 0 }.toIntArray()
        for (s in clapSteps) clapVel[s] = (c[s] / 110f).coerceIn(0.5f, 1.1f)
    }

    private fun grid(a: JSONArray?, len: Int = 16): IntArray = IntArray(len) { (a?.optInt(it, 0) ?: 0).coerceIn(0, 127) }

    /** 強いほうから n 個だけ残す */
    private fun strongest(a: IntArray, n: Int): IntArray {
        val keep = a.indices.filter { a[it] > 0 }.sortedWith(compareBy<Int>({ -a[it] }, { it })).take(n).toHashSet()
        return IntArray(a.size) { if (it in keep) a[it] else 0 }
    }

    private fun normalize(a: IntArray, top: Int): IntArray {
        var m = 0
        for (v in a) if (v > m) m = v
        if (m == 0) return a
        return IntArray(a.size) { if (a[it] == 0) 0 else maxOf(30, a[it] * top / m) }
    }

    private fun nearestInScale(x: Int, scale: IntArray): Int {
        var best = 0
        var bd = 99
        for (oct in -1..1) for (p in scale) {
            val v = p + 12 * oct
            val dd = Math.abs(v - x)
            if (dd < bd) {
                bd = dd
                best = v
            }
        }
        return best
    }

    val gate: Float = when (bassO.optString("gate")) {
        "short" -> 0.5f
        "long" -> 0.95f
        else -> 0.75f
    }
    val longGate: Boolean = bassO.optString("gate") == "long"
    val glide: Boolean = bassO.optBoolean("glide", false)

    /** ベースの 2 小節（32 ステップ）。low は根音の下の音も使う、mid は根音より上にまとめる */
    fun bassPattern(root: Int, scale: IntArray): Pair<IntArray, IntArray> {
        val a = bassO.optJSONArray("grid")
        val len = if ((a?.length() ?: 0) >= 32) 32 else 16
        val g = grid(a, len)
        val deg = bassO.optJSONArray("deg")
        val mid = bassO.optString("register") == "mid"
        val pat = IntArray(32)
        val off = IntArray(32)
        for (s in 0 until 32) {
            val v = g[s % len]
            if (v == 0) continue
            // 短い音は、少し強くして低音の量をそろえる
            var vel = ((60 + v * 0.4f).coerceIn(60f, 110f) * (if (gate < 0.6f) 1.15f else if (gate < 0.9f) 1.07f else 1f)).toInt()
            // 拍の頭はキックと重なるので弱く
            if (s % 4 == 0) vel = vel * 3 / 4
            pat[s] = vel
            var o = nearestInScale(deg?.optInt(s % len, 0) ?: 0, scale)
            if (o < 0 && (mid || root + o < 36)) o += 12
            off[s] = o
        }
        // 写し取りにならないように、拍の頭でない 1 音をオクターブか 5 度へ
        val c = (0 until 16).filter { pat[it] > 0 && it % 4 != 0 }
        if (c.isNotEmpty()) {
            val s = c[(h10(0, key, 2405) * c.size).toInt().coerceIn(0, c.size - 1)]
            val to = if (off[s] == 12 || h10(1, key, 2405) < 0.5f) 7 else 12
            off[s] = to
            if (len == 16) off[s + 16] = to
        }
        return Pair(pat, off)
    }

    /**
     * フックの 1 小節（強さと根音からの半音）。型のフックが空なら null。
     * 強い拍は和音の音（根音・短 3 度・5 度）、それ以外の音は弱い拍だけで、次の音で和音の音に解決する。
     */
    fun hookPattern(scale: IntArray): Pair<IntArray, IntArray>? {
        if (hookVoice < 0) return null
        val max = if (pad) 1 else if (hookVoice == 1) 8 else 4
        val g = strongest(grid(hookO.optJSONArray("grid")), max)
        if (g.all { it == 0 }) return null
        val deg = hookO.optJSONArray("deg")
        val rot = if (pad) 0 else intArrayOf(0, 2, 14, 4)[(h10(0, key, 2404) * 4f).toInt().coerceIn(0, 3)]
        val vel = IntArray(16)
        val off = IntArray(16)
        for (s in 0 until 16) {
            if (g[s] == 0) continue
            val to = (s + rot) % 16
            vel[to] = (60 + g[s] * 0.35f).toInt().coerceIn(68, 100)
            if (hookVoice == 0) continue
            var o = deg?.optInt(s, 0) ?: 0
            if (o < 0) o += 12
            off[to] = nearestInScale(o, scale).coerceIn(0, 12)
        }
        if (hookVoice == 0) return Pair(vel, off)
        val st = (0 until 16).filter { vel[it] > 0 }
        val tones = intArrayOf(0, 3, 7, 12)
        fun chordTone(x: Int): Int = tones.minByOrNull { Math.abs(it - x) } ?: 0
        var tension = false
        for (i in st.indices) {
            val s = st[i]
            val isTone = off[s] in tones
            val strong = s % 4 == 0 || s % 4 == 2
            if (!isTone && (strong || tension || i == st.size - 1)) off[s] = chordTone(off[s])
            tension = off[s] !in tones
            if (i > 0) {
                val prev = off[st[i - 1]]
                // 大きな跳躍（根音とオクターブの間を除く）は寄せる
                if (Math.abs(off[s] - prev) > 7 && !(off[s] % 12 == 0 && prev % 12 == 0)) off[s] = chordTone(prev)
            }
        }
        return Pair(vel, off)
    }

    /** ハットの音量の倍率（drums で決まる） */
    var hatGain = 1f
        private set

    /** ハット（閉じ・開き）と打楽器をトラックに入れる */
    fun drums(t: Track18) {
        val hats = d.optJSONObject("hats")
        var closed = normalize(grid(hats?.optJSONArray("closed")), 88)
        if (thinned) closed = Ref25.thin(closed)
        val open = normalize(grid(hats?.optJSONArray("open")), 84)
        // 強弱の並びを 1 つずらす（置き場所は変えない）
        val pos = (0 until 16).filter { closed[it] > 0 }
        val rotated = closed.copyOf()
        if (pos.size >= 2 && h10(0, key, 2403) < 0.7f) for (i in pos.indices) rotated[pos[i]] = closed[pos[(i + 1) % pos.size]]
        // 鳴る閉じ（開きと重ならないもの）が小さすぎる型は、小さな 16 分を足してハットの量をそろえる
        var sum = 0f
        for (s in 0 until 16) if (open[s] == 0) sum += (rotated[s] / 127f) * (rotated[s] / 127f)
        for (s in intArrayOf(3, 7, 11, 15, 1, 5, 9, 13)) {
            if (thinned || sum >= 2.2f) break
            if (rotated[s] != 0 || open[s] != 0) continue
            rotated[s] = 62
            sum += (62 / 127f) * (62 / 127f)
        }
        // 開きのハットが少ない型は、ハット全体を少し大きくする（組み込みの型と同じくらいの量へ）
        var total = sum
        for (v in open) total += 3f * (v / 127f) * (v / 127f)
        hatGain = kotlin.math.sqrt(7.5f / maxOf(1f, total)).coerceIn(0.9f, if (thinned) 1.2f else 1.9f)
        t.hatPat = rotated
        t.openPat = open

        var pg = normalize(strongest(grid(d.optJSONObject("perc")?.optJSONArray("grid")), 8), 96)
        // 16 分の打楽器は、間引く前の全体（8 打にしぼる前）から強いところを選ぶ
        if (thinned) pg = strongest(Ref25.thin(normalize(grid(d.optJSONObject("perc")?.optJSONArray("grid")), 96)), 8)
        val var2 = pg.copyOf()
        val free = intArrayOf(3, 7, 11, 15, 5, 13).filter { var2[it] == 0 }
        if (!thinned && free.isNotEmpty() && pg.any { it > 0 }) var2[free[(h10(0, key, 2406) * free.size).toInt().coerceIn(0, free.size - 1)]] = 46
        t.percNum = -1
        t.percAi = null
        t.percDm = 1f
        t.percPm = if (percKind == "conga") 1.5f else 1f
        t.percChar = when (percKind) {
            "toms", "conga" -> 2
            "ride" -> 0
            "metal" -> 3
            else -> 1
        }
        t.perc1 = pg
        t.perc2 = var2
    }
}
