package app.tapeibgm

import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.pow

/** 音の名前（好みの要約・AI への説明に使う） */
object Names10 {
    /** 画面用の英語の名前（ピクセルフォントで出す） */
    fun en(key: String): String {
        if (key.length < 2) return key
        val n = key.substring(1).toIntOrNull() ?: -1
        return when (key[0]) {
            'K' -> "KICK " + (Fl10.kickEn.getOrNull(n) ?: "?")
            'B' -> "BASS " + (Fl10.bassEn.getOrNull(n) ?: "?")
            'S' -> "STAB " + (Fl10.stabEn.getOrNull(n) ?: "?")
            'P' -> Fl10.kindEn.getOrNull(n) ?: "?"
            'N' -> "FX " + (Fl10.netaEn.getOrNull(n) ?: "?")
            'U' -> "PULSE"
            'R' -> "MOOD " + (Req10.en.getOrNull(n) ?: "?")
            'F' -> "FLAVOUR " + (PixText.flavour.getOrNull(n) ?: "?")
            'T' -> when (n) {
                0 -> "SLOW TEMPO"
                1 -> "MID-LOW TEMPO"
                2 -> "MID-HIGH TEMPO"
                else -> "FAST TEMPO"
            }
            'D' -> when (n) {
                0 -> "SPARSE"
                1 -> "NORMAL DENSITY"
                else -> "BUSY"
            }
            else -> key
        }
    }

    fun ja(key: String): String {
        if (key.length < 2) return key
        val n = key.substring(1).toIntOrNull() ?: -1
        return when (key[0]) {
            'K' -> "キック「" + (Fl10.kickJa.getOrNull(n) ?: "?") + "」"
            'B' -> "ベース「" + (Fl10.bassJa.getOrNull(n) ?: "?") + "」"
            'S' -> "和音「" + (Fl10.stabJa.getOrNull(n) ?: "?") + "」"
            'P' -> Fl10.kindJa.getOrNull(n) ?: "?"
            'N' -> "ネタ「" + (Fl10.netaJa.getOrNull(n) ?: "?") + "」"
            'U' -> "パルス"
            'R' -> "リクエスト「" + (Req10.names.getOrNull(n) ?: "?") + "」"
            'F' -> "味「" + (Fl10.shortJa.getOrNull(n) ?: "?") + "」"
            'T' -> when (n) {
                0 -> "ゆっくりのテンポ"
                1 -> "やや遅めのテンポ"
                2 -> "やや速めのテンポ"
                else -> "速めのテンポ"
            }
            'D' -> when (n) {
                0 -> "すかすかな時間"
                1 -> "ふつうの密度"
                else -> "にぎやかな時間"
            }
            else -> key
        }
    }
}

/** いまの状態の写し（評価のときの記録に使う） */
class RateSnap(val keys: List<String>, val flavW: FloatArray, val bpmBand: Int, val dens: Int)

/**
 * 好みの学習（端末の中だけ）。評価を 1 件ずつ記録として残し、点は記録から計算する（取り消すと完全に元に戻る）。
 * 点は聞いた時間でゆっくり薄れる（半減期は聞いた時間で約 18 時間＝数日ぶん）。倍率は 0.35〜2.5 倍に収め、0 にはしない。
 */
object Learn {
    class Rec(val id: Int, val kind: String, val target: String, val label: String, val sign: Int, val lm: Float, val d: HashMap<String, Float>, val mode: Int = 0, val combo: String = "")

    class Mark(val target: String, val rid: Int)

    private const val HALF = 1080f
    private val recs = ArrayList<Rec>()
    private var nextId = 1
    private var listenMin = 0f
    private var lastSkipLm = -1000f
    private var loaded = false
    private var saveAcc = 0f
    private var backup: List<Rec>? = null

    /** v11：いま使っているリクエスト（1〜5。0=なし）。評価に添え、同じリクエストの評価を強く効かせる */
    @Volatile var curMode = 0

    /** いまの組み合わせ（鳴っている層のデザイン・味・ムード）。全体への 👍👎 はこの組み合わせに対するもの */
    @Volatile var curCombo = ""

    fun comboOf(np: NowPlaying): String {
        val ks = ArrayList<String>()
        for (l in np.lanes) if (l.on) ks.add(l.key)
        ks.sort()
        var d = -1
        var m = 0.3f
        for (i in np.flavW.indices) if (np.flavW[i] > m) {
            m = np.flavW[i]
            d = i
        }
        return ks.joinToString(",") + "|F" + d + "|M" + np.reqEff
    }

    /** 組み合わせが変わったら全体の目印を空に戻す（記録は残る）。変わったら true */
    fun setCombo(c: String): Boolean {
        if (c == curCombo) return false
        curCombo = c
        rev.value = rev.value + 1
        return true
    }

    /** 画面が見るための変化の印と、直前の評価（「元に戻す」を出す） */
    val rev = MutableStateFlow(0)
    val mark = MutableStateFlow<Mark?>(null)

    @Synchronized
    private fun ensure() {
        if (loaded) return
        loaded = true
        try {
            val s = Prefs.rawGet("learn10") ?: return
            val o = JSONObject(s)
            listenMin = o.optDouble("lm", 0.0).toFloat()
            nextId = o.optInt("next", 1)
            val a = o.optJSONArray("recs") ?: return
            for (i in 0 until a.length()) {
                val r = a.getJSONObject(i)
                val d = HashMap<String, Float>()
                val dj = r.getJSONObject("d")
                val it = dj.keys()
                while (it.hasNext()) {
                    val k = it.next()
                    d[k] = dj.optDouble(k, 0.0).toFloat()
                }
                recs.add(Rec(r.getInt("i"), r.optString("k"), r.optString("t"), r.optString("l"), r.optInt("s"), r.optDouble("m", 0.0).toFloat(), d, r.optInt("q", 0)))
            }
        } catch (e: Exception) {
            // 読めなければ空から始める
        }
    }

    @Synchronized
    private fun save() {
        val a = JSONArray()
        for (r in recs) {
            val o = JSONObject()
            o.put("i", r.id)
            o.put("k", r.kind)
            o.put("t", r.target)
            o.put("l", r.label)
            o.put("s", r.sign)
            o.put("m", r.lm.toDouble())
            if (r.mode != 0) o.put("q", r.mode)
            val d = JSONObject()
            for ((k, v) in r.d) d.put(k, v.toDouble())
            o.put("d", d)
            a.put(o)
        }
        val o = JSONObject()
        o.put("lm", listenMin.toDouble())
        o.put("next", nextId)
        o.put("recs", a)
        Prefs.rawPut("learn10", o.toString())
    }

    /** 聞いた時間（分）を足す。ときどき保存 */
    @Synchronized
    fun tick(min: Float) {
        ensure()
        listenMin += min
        saveAcc += min
        if (saveAcc > 1f) {
            saveAcc = 0f
            val it = recs.iterator()
            while (it.hasNext()) if ((listenMin - it.next().lm) > HALF * 5f) it.remove()
            save()
        }
    }

    private fun weight(r: Rec): Float = 0.5f.pow((listenMin - r.lm) / HALF) * (if (curMode == 0 || r.mode == 0 || r.mode == curMode) 1f else 0.55f)

    @Synchronized
    private fun scores(): HashMap<String, Float> {
        ensure()
        val m = HashMap<String, Float>()
        for (r in recs) {
            val w = weight(r)
            for ((k, v) in r.d) m[k] = (m[k] ?: 0f) + v * w
        }
        return m
    }

    private fun factor(s0: Float): Float {
        val s = if (s0 > 3f) 3f else if (s0 < -3f) -3f else s0
        return if (s >= 0f) 2.5f.pow(s / 3f) else 0.35f.pow(-s / 3f)
    }

    /** いまの好みを、流れに渡す倍率の写しにする（流れの最初と、評価のあとに使う） */
    fun snapshotDir(): Dir10 {
        val d = Dir10(0, "b")
        val h = HashMap<String, Float>()
        for ((k, v) in scores()) {
            val f = factor(v)
            if (f > 1.02f || f < 0.98f) h[k] = f
        }
        d.bias = h
        return d
    }

    fun snapOf(np: NowPlaying): RateSnap {
        val keys = ArrayList<String>()
        for (l in np.lanes) if (l.on) keys.add(l.key)
        return RateSnap(keys, np.flavW, np.bpmBand, np.dens)
    }

    @Synchronized
    private fun add(kind: String, target: String, label: String, sign: Int, d: HashMap<String, Float>): Int {
        ensure()
        val id = nextId++
        if (curMode > 0) d["R$curMode"] = (d["R$curMode"] ?: 0f) + sign * 0.3f
        recs.add(Rec(id, kind, target, label, sign, listenMin, d, curMode, curCombo))
        while (recs.size > 300) recs.removeAt(0)
        save()
        rev.value = rev.value + 1
        return id
    }

    /** いまの目印（直近 3 分の、その音への評価）。+1 / -1 / 0 */
    @Synchronized
    fun laneState(key: String): Int {
        ensure()
        for (i in recs.indices.reversed()) {
            val r = recs[i]
            if (r.kind == "lane" && r.target == key && listenMin - r.lm < 3f) return r.sign
        }
        return 0
    }

    @Synchronized
    fun allState(): Int {
        ensure()
        for (i in recs.indices.reversed()) {
            val r = recs[i]
            if (r.kind == "all" && r.lm > lastSkipLm && listenMin - r.lm < 5f && (r.combo.isEmpty() || r.combo == curCombo)) return r.sign
        }
        return 0
    }

    private fun recIdOf(kind: String, target: String): Int {
        for (i in recs.indices.reversed()) {
            val r = recs[i]
            if (r.kind == kind && r.target == target && listenMin - r.lm < (if (kind == "all") 5f else 3f)) return r.id
        }
        return 0
    }

    /** 音への 👍👎。同じ向きをもう一度で取り消し、反対向きで切り替え。(取り消した番号, 足した番号) を返す */
    @Synchronized
    fun toggleLane(key: String, label: String, sign: Int): Pair<Int, Int> {
        ensure()
        var removed = 0
        val cur = laneState(key)
        if (cur != 0) {
            removed = recIdOf("lane", key)
            if (removed != 0) remove(removed)
        }
        if (cur == sign) return Pair(removed, 0)
        val d = HashMap<String, Float>()
        d[key] = sign * 1.0f
        val id = add("lane", key, label, sign, d)
        mark.value = Mark(key, id)
        return Pair(removed, id)
    }

    /** 全体への 👍👎（そのとき鳴っているもの全部に、音への評価より弱く） */
    @Synchronized
    fun toggleAll(sign: Int, snap: RateSnap): Pair<Int, Int> {
        ensure()
        var removed = 0
        val cur = allState()
        if (cur != 0) {
            removed = recIdOf("all", "ALL")
            if (removed != 0) remove(removed)
        }
        if (cur == sign) return Pair(removed, 0)
        val id = add("all", "ALL", if (sign > 0) "全体 👍" else "全体 👎", sign, spread(snap, sign * 0.35f))
        mark.value = Mark("ALL", id)
        return Pair(removed, id)
    }

    /** ⏭：いまの状態へのごく弱いマイナス */
    @Synchronized
    fun skip(snap: RateSnap): Int {
        ensure()
        lastSkipLm = listenMin
        mark.value = null
        return add("skip", "SKIP", "⏭ とばした", -1, spread(snap, -0.12f))
    }

    private fun spread(snap: RateSnap, delta: Float): HashMap<String, Float> {
        val d = HashMap<String, Float>()
        for (k in snap.keys) d[k] = (d[k] ?: 0f) + delta
        for (i in snap.flavW.indices) if (snap.flavW[i] > 0.1f) d["F$i"] = delta * 2f * snap.flavW[i]
        d["T${snap.bpmBand}"] = delta * 0.8f
        if (snap.dens >= 0) d["D${snap.dens}"] = delta * 0.8f
        return d
    }

    @Synchronized
    private fun remove(id: Int): Boolean {
        var ok = false
        val it = recs.iterator()
        while (it.hasNext()) if (it.next().id == id) {
            it.remove()
            ok = true
        }
        if (ok) {
            save()
            rev.value = rev.value + 1
            val m = mark.value
            if (m != null && m.rid == id) mark.value = null
        }
        return ok
    }

    /** 評価を取り消す（点が完全に元に戻る） */
    @Synchronized
    fun undo(id: Int): Boolean = remove(id)

    @Synchronized
    fun clearMark(rid: Int) {
        val m = mark.value
        if (m != null && m.rid == rid) mark.value = null
    }

    /** 最近の評価（新しい順、最大 20 件） */
    @Synchronized
    fun recent(): List<Rec> {
        ensure()
        return recs.reversed().take(20)
    }

    @Synchronized
    fun hasAny(): Boolean {
        ensure()
        return recs.isNotEmpty()
    }

    @Synchronized
    fun reset() {
        ensure()
        backup = ArrayList(recs)
        recs.clear()
        save()
        mark.value = null
        rev.value = rev.value + 1
    }

    @Synchronized
    fun undoReset() {
        val b = backup ?: return
        recs.clear()
        recs.addAll(b)
        backup = null
        save()
        rev.value = rev.value + 1
    }

    /** 学んだことの要約（好き・苦手を数個ずつ、短い日本語） */
    fun summary(): Pair<List<String>, List<String>> {
        val m = scores()
        val sorted = m.entries.sortedByDescending { it.value }
        val likes = sorted.filter { it.value > 0.3f }.take(4).map { Names10.ja(it.key) }
        val dis = sorted.reversed().filter { it.value < -0.3f }.take(4).map { Names10.ja(it.key) }
        return Pair(likes, dis)
    }

    class PoolItem(val key: String, val score: Float, val likes: Int, val dislikes: Int, val rated: Boolean)

    /** 好き・苦手の音のデザインの一覧（強い順）。試し聴きと評価のやり直しに使う */
    @Synchronized
    fun pool(): List<PoolItem> {
        ensure()
        val sc = scores()
        val out = ArrayList<PoolItem>()
        for ((k, v) in sc) {
            if (k.length < 2 || "KBSPNU".indexOf(k[0]) < 0) continue
            if (kotlin.math.abs(v) < 0.1f) continue
            var l = 0
            var d = 0
            var rated = false
            for (r in recs) {
                val x = r.d[k] ?: continue
                if (x > 0f) l++ else if (x < 0f) d++
                if (r.kind == "lane" && r.target == k) rated = true
            }
            out.add(PoolItem(k, v, l, d, rated))
        }
        return out.sortedByDescending { kotlin.math.abs(it.score) }
    }

    /** その音への直接の評価の番号（なければ 0） */
    @Synchronized
    fun laneRecId(key: String): Int {
        ensure()
        return recIdOf("lane", key)
    }

    /** 画面用：好き・苦手の要約（英語） */
    fun summaryEn(): Pair<List<String>, List<String>> {
        val m = scores()
        val sorted = m.entries.sortedByDescending { it.value }
        val likes = sorted.filter { it.value > 0.3f }.take(4).map { Names10.en(it.key) }
        val dis = sorted.reversed().filter { it.value < -0.3f }.take(4).map { Names10.en(it.key) }
        return Pair(likes, dis)
    }

    /** AI に渡す、最近の評価の短い履歴 */
    @Synchronized
    fun historyForAi(): List<String> {
        ensure()
        val out = ArrayList<String>()
        for (r in recs.reversed().take(8)) {
            val ago = Math.round(listenMin - r.lm)
            out.add((if (r.kind == "lane") Names10.ja(r.target) + (if (r.sign > 0) " 👍" else " 👎") else r.label) + "（${ago}分前）")
        }
        return out
    }
}
