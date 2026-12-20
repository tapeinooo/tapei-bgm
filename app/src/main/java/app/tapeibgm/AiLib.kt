package app.tapeibgm

import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap

/**
 * AI が作った素材 1 つ（v13）。type は kick / bass / stab / perc / set。
 * kick・bass・stab・perc は「既存の設計（base）」を土台にした変化形で、パターン（pat）と音の値（p）を持つ。
 * set は「次の 20〜30 分の味・ムードの並び」（steps＝[味の番号, ムード 1〜4, 分]）。
 * 値は作るときに必ず範囲に収める（build）。JSON に書いて読み戻しても同じ値になるよう、小数は丸めてある。
 */
class AiItem(
    var num: Int, val type: String, val name: String, val ja: String, val base: Int,
    val pat: IntArray?, val nt: IntArray?, val chord: IntArray?, val p: FloatArray?,
    val steps: List<IntArray>?, val born: Long
) {
    val isSet: Boolean get() = type == "set"

    /** A/B の聴き比べ：同じ組（grp＞0）の A か B（なければ ' '） */
    var grp = 0
    var ab = ' '

    /** 設計の目印（K / B / S / P ＋ 番号）。set は G ＋ 番号 */
    val key: String get() = AiLib.letter(type).toString() + num

    /** 同じ中身かどうかを見るための文字列（番号・名前・時刻は含めない） */
    fun sig(): String {
        val sb = StringBuilder()
        sb.append(type).append('|').append(base).append('|')
        if (pat != null) sb.append(pat.joinToString(","))
        sb.append('|')
        if (nt != null) sb.append(nt.joinToString(","))
        sb.append('|')
        if (chord != null) sb.append(chord.joinToString(","))
        sb.append('|')
        if (p != null) sb.append(p.joinToString(","))
        sb.append('|')
        if (steps != null) for (s in steps) sb.append(s.joinToString(",")).append(';')
        return sb.toString()
    }

    fun toJson(): JSONObject {
        val o = JSONObject()
        o.put("n", num)
        o.put("t", type)
        o.put("nm", name)
        o.put("ja", ja)
        o.put("b", base)
        o.put("ts", born)
        if (grp > 0 && (ab == 'A' || ab == 'B')) {
            o.put("g", grp)
            o.put("ab", ab.toString())
        }
        if (pat != null) o.put("pat", AiLib.intsJson(pat))
        if (nt != null) o.put("nt", AiLib.intsJson(nt))
        if (chord != null) o.put("ch", AiLib.intsJson(chord))
        if (p != null) {
            val a = JSONArray()
            for (x in p) a.put(x.toDouble())
            o.put("p", a)
        }
        if (steps != null) {
            val a = JSONArray()
            for (s in steps) a.put(AiLib.intsJson(s))
            o.put("st", a)
        }
        return o
    }

    companion object {
        fun fromJson(o: JSONObject): AiItem? {
            var steps: ArrayList<IntArray>? = null
            val sa = o.optJSONArray("st")
            if (sa != null) {
                steps = ArrayList()
                for (i in 0 until sa.length()) {
                    val r = AiLib.rawInts(sa.optJSONArray(i)) ?: continue
                    steps.add(r)
                }
            }
            var pf: FloatArray? = null
            val pa = o.optJSONArray("p")
            if (pa != null) pf = FloatArray(pa.length()) { pa.optDouble(it, Double.NaN).toFloat() }
            val x = AiLib.build(
                o.optInt("n", 0), o.optString("t", ""), o.optString("nm", ""), o.optString("ja", ""), o.optInt("b", 0),
                AiLib.rawInts(o.optJSONArray("pat")), AiLib.rawInts(o.optJSONArray("nt")), AiLib.rawInts(o.optJSONArray("ch")),
                pf, steps, o.optLong("ts", 0L)
            ) ?: return null
            val ab = o.optString("ab", "")
            if (o.optInt("g", 0) > 0 && (ab == "A" || ab == "B")) {
                x.grp = o.optInt("g", 0)
                x.ab = ab[0]
            }
            return x
        }
    }
}

/**
 * AI のネタ帳（端末の中だけ。Prefs の JSON）。約 200 個まで。いっぱいになったら、評価の低いもの・古いものから外す。
 * 流れ（v13）が使うときは、使った素材の中身が お気に入りのログに入るので、ここから消えても お気に入りは同じに鳴る。
 */
object AiLib {
    const val BASE = 100
    const val CAP = 200

    /** 変わったら増える印（画面と流れが見る） */
    val rev = MutableStateFlow(0)

    private val items = ArrayList<AiItem>()
    private val names = ConcurrentHashMap<Int, Pair<String, String>>()
    private var nextNum = BASE
    private var loaded = false

    /** 最後に作った時刻・そのときの「聞いた時間」・作った回数 */
    @Volatile var lastMakeAt = 0L
    @Volatile var lastMakeListen = -1f
    @Volatile var makeRuns = 0

    /** ネタ帳に足した数・A/B で残した数・手放した数（週のレポート用の通算） */
    @Volatile var addedTotal = 0
    @Volatile var keptTotal = 0
    @Volatile var retiredTotal = 0
    private var nextGrp = 1

    fun letter(type: String): Char = when (type) {
        "kick" -> 'K'
        "bass" -> 'B'
        "stab" -> 'S'
        "perc" -> 'P'
        "cell" -> 'C'
        "process" -> 'X'
        "chordCycle" -> 'H'
        "harmonicLoop" -> 'L'
        "melody" -> 'Y'
        "moduleSet" -> 'O'
        "hook" -> 'J'
        else -> 'G'
    }

    fun typeJa(type: String): String = when (type) {
        "kick" -> "キック"
        "bass" -> "ベース"
        "stab" -> "和音"
        "perc" -> "パーカッション"
        "cell" -> "セル"
        "process" -> "過程"
        "chordCycle" -> "和音の輪"
        "harmonicLoop" -> "和音ループ"
        "melody" -> "主旋律"
        "moduleSet" -> "モジュール集"
        "hook" -> "フック"
        else -> "セット"
    }

    @Synchronized
    private fun ensure() {
        if (loaded) return
        loaded = true
        try {
            val s = Prefs.rawGet("ai_lib") ?: return
            val o = JSONObject(s)
            nextNum = maxOf(BASE, o.optInt("next", BASE))
            lastMakeAt = o.optLong("at", 0L)
            lastMakeListen = o.optDouble("lm", -1.0).toFloat()
            makeRuns = o.optInt("runs", 0)
            addedTotal = o.optInt("ct0", 0)
            keptTotal = o.optInt("ct1", 0)
            retiredTotal = o.optInt("ct2", 0)
            nextGrp = maxOf(1, o.optInt("ng", 1))
            val a = o.optJSONArray("items")
            if (a != null) for (i in 0 until a.length()) {
                val x = AiItem.fromJson(a.getJSONObject(i)) ?: continue
                if (x.num >= BASE) items.add(x)
            }
            val nj = o.optJSONObject("names")
            if (nj != null) for (k in nj.keys()) {
                val n = k.toIntOrNull() ?: continue
                val pr = nj.optJSONArray(k) ?: continue
                names[n] = Pair(pr.optString(0), pr.optString(1))
            }
            for (x in items) if (!names.containsKey(x.num)) names[x.num] = Pair(x.name, x.ja)
        } catch (e: Exception) {
            // 読めなければ空から始める
        }
    }

    @Synchronized
    private fun save() {
        val a = JSONArray()
        for (x in items) a.put(x.toJson())
        val nj = JSONObject()
        val keep = names.entries.sortedByDescending { it.key }.take(400)
        for (e in keep) nj.put(e.key.toString(), JSONArray().put(e.value.first).put(e.value.second))
        val o = JSONObject()
        o.put("next", nextNum)
        o.put("at", lastMakeAt)
        o.put("lm", lastMakeListen.toDouble())
        o.put("runs", makeRuns)
        o.put("ct0", addedTotal)
        o.put("ct1", keptTotal)
        o.put("ct2", retiredTotal)
        o.put("ng", nextGrp)
        o.put("items", a)
        o.put("names", nj)
        Prefs.rawPut("ai_lib", o.toString())
    }

    @Synchronized
    fun all(): List<AiItem> {
        ensure()
        return ArrayList(items)
    }

    /** 音の設計（kick・bass・stab・perc）だけ */
    @Synchronized
    fun designs(): List<AiItem> {
        ensure()
        val out = ArrayList<AiItem>()
        for (x in items) if (!x.isSet) out.add(x)
        return out
    }

    @Synchronized
    fun sets(): List<AiItem> {
        ensure()
        val out = ArrayList<AiItem>()
        for (x in items) if (x.isSet) out.add(x)
        return out
    }

    @Synchronized
    fun find(num: Int): AiItem? {
        ensure()
        for (x in items) if (x.num == num) return x
        return null
    }

    @Synchronized
    fun newestBorn(): Long {
        ensure()
        var m = 0L
        for (x in items) if (!x.isSet && x.born > m) m = x.born
        return m
    }

    fun nameJa(num: Int): String? = names[num]?.second

    fun nameEn(num: Int): String? = names[num]?.first

    /** 新しい素材を足す（同じ中身はとばす）。足せたものを返す。上限を超えたら、評価の低いもの・古いものから外す */
    fun add(drafts: List<AiItem>): List<AiItem> {
        // Learn の鍵と取り合わないよう、点は先に調べておく
        val scores = HashMap<Int, Float>()
        for (x in all()) scores[x.num] = if (x.isSet) 0f else Learn.scoreOf(x.key)
        return addLocked(drafts, scores)
    }

    @Synchronized
    private fun addLocked(drafts: List<AiItem>, scores: HashMap<Int, Float>): List<AiItem> {
        ensure()
        val added = ArrayList<AiItem>()
        val gmap = HashMap<Int, Int>()
        for (d in drafts) {
            val sg = d.sig()
            var dup = false
            for (x in items) if (x.sig() == sg) dup = true
            if (dup) continue
            if (d.grp < 0) {
                val gk = d.grp
                var g = gmap[gk]
                if (g == null) {
                    g = nextGrp++
                    gmap[gk] = g
                }
                d.grp = g
            }
            addedTotal++
            d.num = nextNum++
            items.add(d)
            names[d.num] = Pair(d.name, d.ja)
            added.add(d)
        }
        while (items.size > CAP) {
            var worst: AiItem? = null
            var ws = 0f
            for (x in items) {
                if (added.contains(x)) continue
                val s = scores[x.num] ?: 0f
                val w0 = worst
                if (w0 == null || s < ws || (s == ws && x.born < w0.born)) {
                    worst = x
                    ws = s
                }
            }
            val w1 = worst ?: break
            items.remove(w1)
        }
        save()
        rev.value = rev.value + 1
        return added
    }

    @Synchronized
    fun remove(num: Int): AiItem? {
        ensure()
        var hit: AiItem? = null
        for (x in items) if (x.num == num) hit = x
        val h = hit ?: return null
        items.remove(h)
        save()
        rev.value = rev.value + 1
        return h
    }

    /**
     * A/B の聴き比べの決着：A も B も流れで鳴らし終わった（used に入っていて、いま鳴っていない）組について、
     * 明示の評価の高いほうを残し、同じなら 暗黙の反応を含む点の高いほう（それも同じなら A）を残す。もう一方は手放す。手放した数を返す
     */
    fun resolveAb(used: Set<Int>, active: Set<Int>, explicit: Map<Int, Float>, total: Map<Int, Float>): Int {
        val all = all()
        val groups = HashMap<Int, ArrayList<AiItem>>()
        for (x in all) if (x.grp > 0 && !x.isSet) groups.getOrPut(x.grp) { ArrayList() }.add(x)
        var n = 0
        for ((_, g) in groups) {
            var a: AiItem? = null
            var b: AiItem? = null
            for (x in g) {
                if (x.ab == 'A') a = x
                if (x.ab == 'B') b = x
            }
            val ia = a ?: continue
            val ib = b ?: continue
            if (!used.contains(ia.num) || !used.contains(ib.num)) continue
            if (active.contains(ia.num) || active.contains(ib.num)) continue
            val ea = explicit[ia.num] ?: 0f
            val eb = explicit[ib.num] ?: 0f
            val bWins = if (Math.abs(ea - eb) > 0.05f) eb > ea else (total[ib.num] ?: 0f) > (total[ia.num] ?: 0f) + 0.02f
            val loser = if (bWins) ia else ib
            remove(loser.num)
            synchronized(this) {
                keptTotal++
                retiredTotal++
                save()
            }
            n++
        }
        return n
    }

    /** 消したものを戻す（番号はそのまま。ログに入った中身と同じ） */
    @Synchronized
    fun restore(x: AiItem) {
        ensure()
        for (y in items) if (y.num == x.num) return
        items.add(x)
        names[x.num] = Pair(x.name, x.ja)
        save()
        rev.value = rev.value + 1
    }

    @Synchronized
    fun noteMade(listenMin: Float) {
        ensure()
        lastMakeAt = System.currentTimeMillis()
        lastMakeListen = listenMin
        makeRuns++
        save()
        rev.value = rev.value + 1
    }

    @Synchronized
    fun loadState() {
        ensure()
    }

    /** 設計の目印が、いまも（または過去に）あるものか。知らない番号は捨てる */
    fun validDesignKey(k: String): Boolean {
        if (k.length < 2) return false
        val n = k.substring(1).toIntOrNull() ?: return false
        if (n >= BASE) {
            val x = find(n) ?: return false
            return !x.isSet && x.key == k
        }
        return when (k[0]) {
            'K' -> n in Fl10.kickJa.indices
            'B' -> n in Fl10.bassJa.indices
            'S' -> n in Fl10.stabJa.indices
            'P' -> n in Fl10.kindJa.indices
            'M' -> n in Cel14.tEn.indices
            'C' -> n in 0 until Cel14.N
            'X' -> n in Cel14.pEn.indices
            'H' -> n in Chord14.RINGS.indices
            'L' -> n in Loop15.L.indices
            'Y' -> n in 0..3
            'Z' -> n in 0 until Rec15.N
            'Q' -> n in 0 until Rec17.N
            else -> Dsg18.hasKey(k)
        }
    }

    // ---- 作る・確かめる ----

    fun intsJson(a: IntArray): JSONArray {
        val j = JSONArray()
        for (x in a) j.put(x)
        return j
    }

    fun rawInts(a: JSONArray?): IntArray? {
        if (a == null) return null
        val n = minOf(a.length(), 16)
        if (n == 0) return null
        return IntArray(n) { a.optInt(it, 0) }
    }

    private fun rnd(x: Float): Float = Math.round(x * 10000f) / 10000f

    private fun lo(type: String): FloatArray = when (type) {
        "kick" -> floatArrayOf(60f, 0f, 0.08f, 0.008f, 0f, 0f)
        "bass" -> floatArrayOf(250f, 60f, 0.08f, 0.06f, 0.5f)
        "stab" -> floatArrayOf(1200f, 0.08f, 0.05f, 0.2f)
        "cell" -> floatArrayOf(3f)
        "process" -> floatArrayOf(4f, 8f)
        "hook" -> floatArrayOf(0f)
        else -> floatArrayOf(0.6f, 0.7f, 0.7f)
    }

    private fun hi(type: String): FloatArray = when (type) {
        "kick" -> floatArrayOf(220f, 6f, 0.55f, 0.09f, 20f, 0.7f)
        "bass" -> floatArrayOf(1300f, 160f, 1.0f, 0.8f, 8f)
        "stab" -> floatArrayOf(4800f, 0.4f, 0.25f, 0.65f)
        "cell" -> floatArrayOf(16f)
        "process" -> floatArrayOf(8f, 22f)
        "hook" -> floatArrayOf(2f)
        else -> floatArrayOf(1.6f, 1.5f, 1.4f)
    }

    /** 音の値の名前（Gemini への指示・返事の読み取りで同じ並びを使う） */
    fun paramNames(type: String): Array<String> = when (type) {
        "kick" -> arrayOf("pitch", "pitchEnd", "decay", "tau", "click", "drive")
        "bass" -> arrayOf("top", "low", "attack", "decay", "length")
        "stab" -> arrayOf("top", "decay", "fade", "q")
        "cell" -> arrayOf("cycle")
        "process" -> arrayOf("stepBars", "sectionPhrases")
        "hook" -> arrayOf("delay")
        else -> arrayOf("decay", "pitch", "tone")
    }

    fun defaults(type: String, b: Int): FloatArray = when (type) {
        "kick" -> floatArrayOf(Fl10.kickF0[b], Fl10.kickF1[b], Fl10.kickDec[b], Fl10.kickTau[b], Fl10.kickClk[b], Fl10.kickDrv[b])
        "bass" -> floatArrayOf(Fl10.bTop[b], Fl10.bLo[b], Fl10.bAd[b], Fl10.bCd[b], Fl10.bLen[b])
        "stab" -> floatArrayOf(Fl10.sTop[b], Fl10.sDec[b], Fl10.sFd[b], Fl10.sQ[b])
        "cell" -> floatArrayOf(16f)
        "process" -> floatArrayOf(8f, 14f)
        "hook" -> floatArrayOf(0f)
        else -> floatArrayOf(1f, 1f, 1f)
    }

    fun maxHitsOf(kind: Int): Int = when (kind) {
        2, 7, 8, 12 -> 3
        5, 6 -> 4
        4, 9, 10, 11 -> 6
        else -> 9
    }

    private fun cleanEn(s: String, num: Int): String {
        val sb = StringBuilder()
        for (c in s.uppercase()) if ((c in 'A'..'Z') || (c in '0'..'9') || c == ' ') sb.append(c)
        val t = sb.toString().trim().replace(Regex(" +"), " ").take(12).trim()
        return if (t.isEmpty()) (if (num > 0) "AI $num" else "AI MADE") else t
    }

    private fun cleanJa(s: String, en: String): String {
        val sb = StringBuilder()
        for (c in s) if (!c.isISOControl()) sb.append(c)
        val t = sb.toString().trim().take(12)
        return if (t.isEmpty()) en else t
    }

    private fun thin(a: IntArray, cap: Int) {
        var n = 0
        for (x in a) if (x > 0) n++
        while (n > cap) {
            var mi = -1
            for (i in a.indices) if (a[i] > 0 && (mi < 0 || a[i] < a[mi])) mi = i
            if (mi < 0) break
            a[mi] = 0
            n--
        }
    }

    /** 範囲に収めて AiItem にする。使えないものは null */
    fun build(
        num: Int, type: String, name: String, ja: String, base: Int,
        pat: IntArray?, nt: IntArray?, chord: IntArray?, p: FloatArray?, steps: List<IntArray>?, born: Long
    ): AiItem? {
        val nm = cleanEn(name, num)
        val jn = cleanJa(ja, nm)
        if (type == "set") {
            val st = ArrayList<IntArray>()
            if (steps != null) for (s in steps) {
                if (s.size < 3) continue
                st.add(intArrayOf(s[0].coerceIn(0, Fl10.N - 1), s[1].coerceIn(1, 4), s[2].coerceIn(3, 12)))
                if (st.size >= 6) break
            }
            if (st.size < 2) return null
            return AiItem(num, type, nm, jn, 0, null, null, null, null, st, born)
        }
        if (type == "chordCycle") {
            // v14：和音の輪（根音の半音 0〜11 と質 0〜4 の並び。4〜11 個）
            val ch = ArrayList<IntArray>()
            if (steps != null) for (s in steps) {
                if (s.size < 2) continue
                val e = intArrayOf(((s[0] % 12) + 12) % 12, s[1].coerceIn(0, 4))
                val last = if (ch.isEmpty()) null else ch[ch.size - 1]
                if (last != null && last[0] == e[0] && last[1] == e[1]) continue
                ch.add(e)
                if (ch.size >= 11) break
            }
            if (ch.size < 4) return null
            return AiItem(num, type, nm, jn, 0, null, null, null, null, ch, born)
        }
        if (type == "harmonicLoop") {
            // v15：2〜4 和音のループ（根音の半音 0〜11 と質 0〜4。となりが同じ和音は除く）
            val ch = ArrayList<IntArray>()
            if (steps != null) for (s in steps) {
                if (s.size < 2) continue
                val e = intArrayOf(((s[0] % 12) + 12) % 12, s[1].coerceIn(0, 4))
                val last = if (ch.isEmpty()) null else ch[ch.size - 1]
                if (last != null && last[0] == e[0] && last[1] == e[1]) continue
                ch.add(e)
                if (ch.size >= 4) break
            }
            if (ch.size < 2 || (ch[0][0] == ch[1][0] && ch[0][1] == ch[1][1])) return null
            return AiItem(num, type, nm, jn, 0, null, null, null, null, ch, born)
        }
        if (type == "melody") {
            // v15：主旋律の主題（音階の番号 -3〜3 と長さ 4・8・16 ステップ）。3〜10 音。順次進行（となりとの差は 2 まで）、長い音が中心
            val ml = ArrayList<IntArray>()
            var prev = 0
            if (steps != null) for (s in steps) {
                if (s.size < 2) continue
                var dg = s[0].coerceIn(-3, 3)
                if (ml.isNotEmpty()) dg = dg.coerceIn(prev - 2, prev + 2).coerceIn(-3, 3)
                val dr = if (s[1] >= 12) 16 else if (s[1] >= 6) 8 else 4
                ml.add(intArrayOf(dg, dr))
                prev = dg
                if (ml.size >= 10) break
            }
            if (ml.size < 3) return null
            var quick = 0
            for (m in ml) if (m[1] == 4) quick++
            if (quick * 2 > ml.size) return null
            return AiItem(num, type, nm, jn, base.coerceIn(0, 3), null, null, null, null, ml, born)
        }
        if (type == "moduleSet") {
            // v15：In C 風のモジュール集（6〜16 個。1 つは 16 ステップで、音の番号 0〜5・休符 -1。2〜9 音）
            val ms = ArrayList<IntArray>()
            if (steps != null) for (s in steps) {
                val m = IntArray(16) { i -> if (i < s.size) s[i].coerceIn(-1, 5) else -1 }
                var c = 0
                for (x in m) if (x >= 0) c++
                if (c < 2 || c > 9) continue
                ms.add(m)
                if (ms.size >= 16) break
            }
            if (ms.size < 6) return null
            return AiItem(num, type, nm, jn, 0, null, null, null, null, ms, born)
        }
        val maxBase = when (type) {
            "kick" -> 15
            "bass" -> 15
            "stab" -> 8
            "perc" -> 13
            "cell" -> 7
            "process" -> 4
            "hook" -> 3
            else -> return null
        }
        val b = base.coerceIn(0, maxBase)
        val dp = defaults(type, b)
        val l = lo(type)
        val h = hi(type)
        val pp = FloatArray(dp.size) { i ->
            val raw = if (p != null && i < p.size && !p[i].isNaN()) p[i] else dp[i]
            rnd(raw.coerceIn(l[i], h[i]))
        }
        if (type == "process") {
            pp[0] = if (pp[0] < 6f) 4f else 8f
            pp[1] = Math.round(pp[1]).toFloat()
            return AiItem(num, type, nm, jn, b, null, null, null, pp, null, born)
        }
        if (type == "cell") {
            // セル：周期は 3・5・6・12・16 のどれか。3〜8 音。音の番号は和音の音の表（0〜5）
            val cands = intArrayOf(3, 5, 6, 12, 16)
            var cyc = 16
            var bd = 99f
            for (c in cands) {
                val d = Math.abs(pp[0] - c)
                if (d < bd) {
                    bd = d
                    cyc = c
                }
            }
            pp[0] = cyc.toFloat()
            if (pat == null) return null
            val a = IntArray(16) { i -> if (i < cyc && i < pat.size) pat[i].coerceIn(0, 127) else 0 }
            thin(a, 8)
            var hits = 0
            for (x in a) if (x > 0) hits++
            if (hits < 3) return null
            val nn = IntArray(16) { i -> if (nt != null && i < nt.size) nt[i].coerceIn(0, 5) else 0 }
            return AiItem(num, type, nm, jn, b, a, nn, null, pp, null, born)
        }
        var pt: IntArray? = null
        if (pat != null && type != "kick") {
            val a = IntArray(16) { i -> if (i < pat.size) pat[i].coerceIn(0, 127) else 0 }
            val cap = when (type) {
                "bass" -> 12
                "stab" -> 8
                "hook" -> 6
                else -> maxHitsOf(b)
            }
            thin(a, cap)
            var any = false
            for (x in a) if (x > 0) any = true
            if (any) pt = a
        }
        if (type == "hook") {
            // v18：フック。16 ステップの強さ（2〜6 音）と、根音からの半音（0・1・3・5・7・12 だけ）。base=声 0〜3・p[0]=ディレイの種類 0〜2
            if (pt == null) return null
            var hits = 0
            for (x in pt) if (x > 0) hits++
            if (hits < 2) return null
            val hn = IntArray(16) { i -> Hk18.snapOff(if (nt != null && i < nt.size) nt[i] else 0) }
            pp[0] = Math.round(pp[0]).toFloat()
            return AiItem(num, type, nm, jn, b, pt, hn, null, pp, null, born)
        }
        var nn: IntArray? = null
        if (type == "bass" && pt != null) {
            nn = IntArray(16) { i ->
                val v = if (nt != null && i < nt.size) nt[i] else 0
                if (v == 0 || v == 7 || v == 10 || v == 12) v else 0
            }
        }
        var ch: IntArray? = null
        if (type == "stab" && chord != null) {
            val ok = intArrayOf(0, 2, 3, 5, 7, 10, 12, 14, 15, 17, 19)
            val lst = ArrayList<Int>()
            for (x in chord) if (ok.contains(x) && !lst.contains(x)) lst.add(x)
            lst.sort()
            if (lst.size in 3..6 && lst[0] == 0) ch = lst.toIntArray()
        }
        return AiItem(num, type, nm, jn, b, pt, nn, ch, pp, null, born)
    }

    private fun euclid(k0: Int, n0: Int, rot0: Int, vel: Int): IntArray {
        val n = if (n0 == 8) 8 else 16
        val k = k0.coerceIn(1, 9)
        val rot = rot0.coerceIn(0, n - 1)
        val c = IntArray(16)
        for (j in 0 until 16) {
            val pos = (j % n + rot) % n
            if ((pos * k) % n < k) c[j] = vel
        }
        return c
    }

    private fun pv(j: JSONObject, nm: Array<String>): FloatArray =
        FloatArray(nm.size) { i -> if (j.has(nm[i])) j.optDouble(nm[i], Double.NaN).toFloat() else Float.NaN }

    /** JSON の本体を取り出す（前後に余計な字があってもよい） */
    fun jsonOf(text: String): JSONObject? {
        val a = text.indexOf('{')
        val b = text.lastIndexOf('}')
        if (a < 0 || b <= a) return null
        return try {
            JSONObject(text.substring(a, b + 1))
        } catch (e: Exception) {
            null
        }
    }

    class Made(val designs: List<AiItem>, val set: AiItem?)

    /** Gemini の「新しい素材」の返事を、決まった形だけ拾って範囲に収める */
    fun parseNew(text: String): Made? {
        val o = jsonOf(text) ?: return null
        val now = System.currentTimeMillis()
        val out = ArrayList<AiItem>()
        val groupNames = ArrayList<String>()
        val arr = o.optJSONArray("items")
        if (arr != null) {
            for (i in 0 until minOf(arr.length(), 8)) {
                if (out.size >= 6) break
                val j = arr.optJSONObject(i) ?: continue
                val type0 = j.optString("type", "")
                val type = if (type0.equals("chordCycle", ignoreCase = true)) "chordCycle" else type0.lowercase()
                if (type0.equals("harmonicLoop", ignoreCase = true) || type0.equals("moduleSet", ignoreCase = true) || type0.equals("melody", ignoreCase = true)) {
                    val ty15 = if (type0.equals("harmonicLoop", ignoreCase = true)) "harmonicLoop" else if (type0.equals("moduleSet", ignoreCase = true)) "moduleSet" else "melody"
                    val st15 = ArrayList<IntArray>()
                    if (ty15 == "harmonicLoop") {
                        val ca = j.optJSONArray("chords")
                        if (ca != null) for (ci in 0 until minOf(ca.length(), 6)) {
                            val co = ca.optJSONObject(ci) ?: continue
                            var qi = Chord14.SUF.indexOf(co.optString("quality", "m7"))
                            if (qi < 0) qi = co.optInt("quality", 0)
                            st15.add(intArrayOf(co.optInt("root", 0), qi))
                        }
                    } else if (ty15 == "melody") {
                        val na = j.optJSONArray("degrees")
                        val da = j.optJSONArray("durations")
                        if (na != null) for (ni in 0 until minOf(na.length(), 12)) st15.add(intArrayOf(na.optInt(ni, 0), if (da != null) da.optInt(ni, 8) else 8))
                    } else {
                        val ma = j.optJSONArray("modules")
                        if (ma != null) for (mi in 0 until minOf(ma.length(), 18)) {
                            val r16 = rawInts(ma.optJSONArray(mi)) ?: continue
                            st15.add(r16)
                        }
                    }
                    val x15 = build(0, ty15, j.optString("name", ""), j.optString("ja", ""), j.optInt("timbre", 0), null, null, null, null, st15, now) ?: continue
                    out.add(x15)
                    continue
                }
                if (type != "kick" && type != "bass" && type != "stab" && type != "perc" && type != "cell" && type != "process" && type != "chordCycle" && type != "hook") continue
                if (type == "chordCycle") {
                    val ca = j.optJSONArray("chords")
                    val cst = ArrayList<IntArray>()
                    if (ca != null) for (ci in 0 until minOf(ca.length(), 12)) {
                        val co = ca.optJSONObject(ci) ?: continue
                        var qi = Chord14.SUF.indexOf(co.optString("quality", "m7"))
                        if (qi < 0) qi = co.optInt("quality", 0)
                        cst.add(intArrayOf(co.optInt("root", 0), qi))
                    }
                    val cx = build(0, type, j.optString("name", ""), j.optString("ja", ""), 0, null, null, null, null, cst, now) ?: continue
                    out.add(cx)
                    continue
                }
                var base = j.optInt("base", j.optInt("kind", 0))
                if (type == "cell") base = j.optInt("timbre", base)
                if (type == "hook") base = j.optInt("voice", base)
                if (type == "process") {
                    val pi = Cel14.pEn.indexOfFirst { it.equals(j.optString("process", ""), ignoreCase = true) || it.replace("/", "").equals(j.optString("process", ""), ignoreCase = true) }
                    base = if (pi >= 0) pi else j.optInt("process", base)
                }
                var pat = rawInts(j.optJSONArray("steps"))
                val e = j.optJSONObject("euclid")
                if (pat == null && e != null && type == "perc") pat = euclid(e.optInt("k", 3), e.optInt("n", 16), e.optInt("rot", 0), 82)
                val x = build(
                    0, type, j.optString("name", ""), j.optString("ja", ""), base, pat,
                    rawInts(j.optJSONArray(if (type == "cell") "degrees" else "notes")),
                    rawInts(j.optJSONArray("chord")), pv(j, paramNames(type)), null, now
                ) ?: continue
                val gname = j.optString("group", "").trim().take(8)
                val vr = j.optString("variant", "").trim().uppercase()
                if (gname.isNotEmpty() && (vr == "A" || vr == "B")) {
                    var gi = groupNames.indexOf(gname)
                    if (gi < 0) {
                        groupNames.add(gname)
                        gi = groupNames.size - 1
                    }
                    x.grp = -(gi + 1)
                    x.ab = vr[0]
                }
                out.add(x)
            }
        }
        var set: AiItem? = null
        val si = o.optJSONObject("setIdea")
        if (si != null) {
            val sa = si.optJSONArray("steps")
            val st = ArrayList<IntArray>()
            if (sa != null) for (i in 0 until sa.length()) {
                val s = sa.optJSONObject(i) ?: continue
                val fi = Fl10.ids.indexOf(s.optString("flavour", ""))
                val mi = Req10.idOf(s.optString("mood", ""))
                if (fi < 0 || mi !in 1..4) continue
                st.add(intArrayOf(fi, mi, s.optInt("minutes", 6)))
            }
            set = build(0, "set", si.optString("name", ""), si.optString("ja", ""), 0, null, null, null, null, st, now)
        }
        // A と B がそろっていない組は、ふつうの素材にする
        for (x in out) if (x.grp < 0) {
            var ha = false
            var hb = false
            for (y in out) if (y.grp == x.grp) {
                if (y.ab == 'A') ha = true
                if (y.ab == 'B') hb = true
            }
            if (!(ha && hb)) {
                x.grp = 0
                x.ab = ' '
            }
        }
        if (out.isEmpty() && set == null) return null
        return Made(out, set)
    }
}

/**
 * AI の「好みの分析」（端末の中だけ）。要約・各種の倍率・次に試すとよいこと。
 * 倍率は ゆるい事前の目安として Learn.snapshotDir に混ぜる（明示の評価は上書きしない）。
 */
object AiTaste {
    val rev = MutableStateFlow(0)
    @Volatile var summary = ""
    @Volatile var at = 0L
    @Volatile var runs = 0
    @Volatile var lastCount = 0
    @Volatile var explore: List<String> = emptyList()
    @Volatile private var prior: Map<String, Float> = emptyMap()
    private var loaded = false

    class Parsed(val summary: String, val prior: HashMap<String, Float>, val explore: List<String>, val ctx: HashMap<String, HashMap<String, Float>>)

    /** 時間帯ごとの事前の倍率（キーは morning・day・evening・night・lateNight・weekday・weekend） */
    @Volatile private var ctxPrior: Map<String, Map<String, Float>> = emptyMap()

    @Synchronized
    fun ensure() {
        if (loaded) return
        loaded = true
        try {
            val s = Prefs.rawGet("ai_taste") ?: return
            val o = JSONObject(s)
            summary = o.optString("sum", "")
            at = o.optLong("at", 0L)
            runs = o.optInt("runs", 0)
            lastCount = o.optInt("n", 0)
            val ex = o.optJSONArray("ex")
            val el = ArrayList<String>()
            if (ex != null) for (i in 0 until ex.length()) el.add(ex.optString(i))
            explore = el
            val pj = o.optJSONObject("pr")
            val m = HashMap<String, Float>()
            if (pj != null) for (k in pj.keys()) m[k] = clamp(pj.optDouble(k, 1.0).toFloat())
            prior = m
            val cj = o.optJSONObject("cp")
            val cm = HashMap<String, Map<String, Float>>()
            if (cj != null) for (ck in cj.keys()) {
                val inner = cj.optJSONObject(ck) ?: continue
                val im = HashMap<String, Float>()
                for (k in inner.keys()) im[k] = clamp(inner.optDouble(k, 1.0).toFloat())
                cm[ck] = im
            }
            ctxPrior = cm
        } catch (e: Exception) {
            // 読めなければ空から
        }
    }

    private fun clamp(v: Float): Float = if (v.isNaN()) 1f else if (v < 0.5f) 0.5f else if (v > 1.8f) 1.8f else v

    /** 事前の倍率（0.5〜1.8）。まだなければ空 */
    fun priors(): Map<String, Float> {
        ensure()
        return prior
    }

    /** 新しさ（1→0.3。約 20 日でうすれる） */
    fun freshness(): Float {
        ensure()
        if (at <= 0L) return 0f
        val days = (System.currentTimeMillis() - at) / 86_400_000f
        return (1f - days / 20f).coerceIn(0.3f, 1f)
    }

    private fun readMap(o: JSONObject?, out: HashMap<String, Float>, conv: (String) -> String?) {
        if (o == null) return
        for (k in o.keys()) {
            val key = conv(k) ?: continue
            val v = o.optDouble(k, Double.NaN).toFloat()
            if (v.isNaN()) continue
            out[key] = clamp(v)
        }
    }

    /** ペアの倍率は 0.5〜1.6 に収める */
    private fun clampP(v: Float): Float = if (v.isNaN()) 1f else if (v < 0.5f) 0.5f else if (v > 1.6f) 1.6f else v

    /** 倍率の 1 まとまり（設計・味・ムード・テンポ・密度・ペア）を読む */
    private fun parseGroup(o: JSONObject?): HashMap<String, Float> {
        val pr = HashMap<String, Float>()
        if (o == null) return pr
        readMap(o.optJSONObject("designBias"), pr) { if (AiLib.validDesignKey(it)) it else null }
        readMap(o.optJSONObject("flavourBias"), pr) {
            val i = Fl10.ids.indexOf(it)
            if (i >= 0) "F$i" else null
        }
        readMap(o.optJSONObject("moodHints"), pr) {
            val i = Req10.idOf(it)
            if (i in 1..4) "R$i" else null
        }
        readMap(o.optJSONObject("bpmPref"), pr) {
            when (it) {
                "slow" -> "T0"
                "midLow" -> "T1"
                "midHigh" -> "T2"
                "fast" -> "T3"
                else -> null
            }
        }
        readMap(o.optJSONObject("densityPref"), pr) {
            when (it) {
                "sparse" -> "D0"
                "mid" -> "D1"
                "full" -> "D2"
                else -> null
            }
        }
        val pj = o.optJSONObject("pairBias")
        if (pj != null) for (k in pj.keys()) {
            val key = "~" + k.trim().removePrefix("~")
            if (!validPairKey(key)) continue
            val v = pj.optDouble(k, Double.NaN).toFloat()
            if (v.isNaN()) continue
            pr[key] = clampP(v)
        }
        return pr
    }

    fun parse(text: String): Parsed? {
        val o = AiLib.jsonOf(text) ?: return null
        val sum0 = o.optString("summary", "").trim()
        if (sum0.isEmpty()) return null
        val lines = sum0.split("\n").map { it.trim() }.filter { it.isNotEmpty() }.take(4).map { it.take(70) }
        val pr = parseGroup(o)
        val cx = HashMap<String, HashMap<String, Float>>()
        val cj = o.optJSONObject("contextHints")
        if (cj != null) for (name in Ctx.bucketId.toList() + listOf("weekday", "weekend")) {
            val g = parseGroup(cj.optJSONObject(name))
            if (g.isNotEmpty()) cx[name] = g
        }
        val ex = ArrayList<String>()
        val ea = o.optJSONArray("explore")
        if (ea != null) for (i in 0 until minOf(ea.length(), 5)) {
            val s = ea.optString(i, "").trim().take(40)
            if (s.isNotEmpty()) ex.add(s)
        }
        return Parsed(lines.joinToString("\n"), pr, ex, cx)
    }

    /** いまの文脈（時間帯・平日／週末）に合う事前の倍率の一覧 */
    fun priorsFor(cx: Int): List<Map<String, Float>> {
        ensure()
        val out = ArrayList<Map<String, Float>>()
        val m = ctxPrior
        val a = m[Ctx.bucketId[Ctx.bucket(cx)]]
        if (a != null) out.add(a)
        val b = m[if (Ctx.weekend(cx)) "weekend" else "weekday"]
        if (b != null) out.add(b)
        return out
    }

    @Synchronized
    fun apply(p: Parsed, ratingCount: Int) {
        ensure()
        summary = p.summary
        at = System.currentTimeMillis()
        runs++
        lastCount = ratingCount
        explore = p.explore
        prior = p.prior
        ctxPrior = p.ctx
        save()
        rev.value = rev.value + 1
    }

    @Synchronized
    private fun save() {
        val o = JSONObject()
        o.put("sum", summary)
        o.put("at", at)
        o.put("runs", runs)
        o.put("n", lastCount)
        val ex = JSONArray()
        for (s in explore) ex.put(s)
        o.put("ex", ex)
        val pj = JSONObject()
        for ((k, v) in prior) pj.put(k, v.toDouble())
        o.put("pr", pj)
        val cj = JSONObject()
        for ((ck, cv) in ctxPrior) {
            val inner = JSONObject()
            for ((k, v) in cv) inner.put(k, v.toDouble())
            cj.put(ck, inner)
        }
        o.put("cp", cj)
        Prefs.rawPut("ai_taste", o.toString())
    }
}
