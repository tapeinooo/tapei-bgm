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
        if (n >= AiLib.BASE && "KBSPCXHLYOJ".indexOf(key[0]) >= 0) {
            val nm = AiLib.nameEn(n) ?: "AI MADE"
            return when (key[0]) {
                'J' -> "HOOK $nm"
                'K' -> "KICK $nm"
                'B' -> "BASS $nm"
                'S' -> "STAB $nm"
                'C' -> "CELL $nm"
                'X' -> "PROCESS $nm"
                'H' -> "CHORDS $nm"
                'L' -> "LOOP $nm"
                'Y' -> "MELODY $nm"
                'O' -> "MODULES $nm"
                else -> nm
            } + " (AI)"
        }
        return when (key[0]) {
            'K' -> "KICK " + (Fl10.kickEn.getOrNull(n) ?: "?")
            'B' -> "BASS " + (Fl10.bassEn.getOrNull(n) ?: "?")
            'S' -> "STAB " + (Fl10.stabEn.getOrNull(n) ?: "?")
            'P' -> Fl10.kindEn.getOrNull(n) ?: "?"
            'M' -> "CELL " + (Cel14.tEn.getOrNull(n) ?: "?")
            'C' -> "CELL " + (Cel14.dEn.getOrNull(n) ?: "?")
            'X' -> "PROCESS " + (Cel14.pEn.getOrNull(n) ?: "?")
            'H' -> "CHORDS " + (Chord14.ringEn.getOrNull(n) ?: "?")
            'L' -> "LOOP " + (Loop15.en.getOrNull(n) ?: "?")
            'Y' -> "MELODY " + (arrayOf("FLUTE", "FM BELL", "ORGAN", "SAW LEAD").getOrNull(n) ?: "?")
            'Z' -> "RECIPE " + (Rec15.en.getOrNull(n) ?: "?")
            'Q' -> "RECIPE " + (Rec17.en.getOrNull(n) ?: "?")
            'W' -> "KICK " + (Dsg18.kickEn.getOrNull(n) ?: "?")
            'V' -> "RUMBLE " + (Dsg18.rumEn.getOrNull(n) ?: "?")
            'A' -> "BASS " + (Dsg18.bassEn.getOrNull(n) ?: "?")
            'E' -> "PERC " + (Dsg18.percEn.getOrNull(n) ?: "?")
            'J' -> "HOOK " + (Hk18.en.getOrNull(n) ?: "?")
            'I' -> "ATMO " + (Dsg18.atmoEn.getOrNull(n) ?: "?")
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
        if (n >= AiLib.BASE && "KBSPCXHLYOJ".indexOf(key[0]) >= 0) {
            val nm = AiLib.nameJa(n) ?: "AIの音"
            return when (key[0]) {
                'J' -> "フック「$nm」"
                'K' -> "キック「$nm」"
                'B' -> "ベース「$nm」"
                'S' -> "和音「$nm」"
                'C' -> "セル「$nm」"
                'X' -> "過程「$nm」"
                'H' -> "和音の輪「$nm」"
                'L' -> "和音ループ「$nm」"
                'Y' -> "主旋律「$nm」"
                'O' -> "モジュール集「$nm」"
                else -> nm
            } + "（AI）"
        }
        return when (key[0]) {
            'K' -> "キック「" + (Fl10.kickJa.getOrNull(n) ?: "?") + "」"
            'B' -> "ベース「" + (Fl10.bassJa.getOrNull(n) ?: "?") + "」"
            'S' -> "和音「" + (Fl10.stabJa.getOrNull(n) ?: "?") + "」"
            'P' -> Fl10.kindJa.getOrNull(n) ?: "?"
            'M' -> "セルの音色「" + (Cel14.tJa.getOrNull(n) ?: "?") + "」"
            'C' -> "セル「" + (Cel14.dJa.getOrNull(n) ?: "?") + "」"
            'X' -> "過程「" + (Cel14.pJa.getOrNull(n) ?: "?") + "」"
            'H' -> "和音の輪「" + (Chord14.ringJa.getOrNull(n) ?: "?") + "」"
            'L' -> "和音ループ「" + (Loop15.ja.getOrNull(n) ?: "?") + "」"
            'Y' -> "主旋律「" + (arrayOf("フルート", "FMベル", "オルガン", "ソーのリード").getOrNull(n) ?: "?") + "」"
            'Z' -> "レシピ「" + (Rec15.ja.getOrNull(n) ?: "?") + "」"
            'Q' -> "レシピ「" + (Rec17.ja.getOrNull(n) ?: "?") + "」"
            'W' -> "キック「" + (Dsg18.kickJa.getOrNull(n) ?: "?") + "」"
            'V' -> "ランブル「" + (Dsg18.rumJa.getOrNull(n) ?: "?") + "」"
            'A' -> "ベース「" + (Dsg18.bassJa.getOrNull(n) ?: "?") + "」"
            'E' -> "パーカッション「" + (Dsg18.percJa.getOrNull(n) ?: "?") + "」"
            'J' -> "フック「" + (Hk18.ja.getOrNull(n) ?: "?") + "」"
            'I' -> "雰囲気「" + (Dsg18.atmoJa.getOrNull(n) ?: "?") + "」"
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
    class Rec(val id: Int, val kind: String, val target: String, val label: String, val sign: Int, val lm: Float, val d: HashMap<String, Float>, val mode: Int = 0, val combo: String = "", val ctx: String = "", val cx: Int = 0)

    class Mark(val target: String, val rid: Int)

    private const val HALF = 1080f
    private val recs = ArrayList<Rec>()
    private var nextId = 1
    private var listenMin = 0f
    private var lastSkipLm = -1000f
    private var loaded = false
    private var saveAcc = 0f
    private var backup: List<Rec>? = null

    /** 明示の評価（👍👎・全体・⏭）をこれまでに付けた数（取り消しても減らない。分析のタイミングに使う） */
    private var expAdded = 0
    private val impLm = HashMap<String, Float>()
    private var trackCombo = ""
    private var comboMin = 0f
    private var longLogged = false
    private var tickN = 0

    /** v11：いま使っているリクエスト（1〜5。0=なし）。評価に添え、同じリクエストの評価を強く効かせる */
    @Volatile var curMode = 0

    /** いまの組み合わせ（鳴っている層のデザイン・味・ムード）。全体への 👍👎 はこの組み合わせに対するもの */
    @Volatile var curCombo = ""

    /** いまの再生の状態（評価の記録に「そのときの組み合わせ」を添えるため。Engine が更新する） */
    @Volatile var curNp: NowPlaying? = null

    private val bandName = arrayOf("slow", "mid-low", "mid-high", "fast")
    private val densName = arrayOf("sparse", "mid", "full")

    /** 評価のときの組み合わせの写し（設計・味・ムード・BPM・密度）。AI の好みの分析に渡す */
    private fun ctxNow(): String {
        val np = curNp ?: return ""
        val ks = ArrayList<String>()
        for (l in np.lanes) if (l.on) ks.add(l.key)
        var d = -1
        var m = 0.3f
        for (i in np.flavW.indices) if (np.flavW[i] > m) {
            m = np.flavW[i]
            d = i
        }
        val sb = StringBuilder()
        sb.append(ks.joinToString(" "))
        if (d >= 0 && d < Fl10.N) sb.append(" | flavour ").append(Fl10.ids[d])
        sb.append(" | mood ").append(Req10.ids.getOrNull(np.reqEff) ?: "auto")
        sb.append(" | bpm ").append(np.bpm)
        if (np.dens in 0..2) sb.append(" | density ").append(densName[np.dens])
        return sb.toString()
    }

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
            expAdded = o.optInt("ea", nextId - 1)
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
                recs.add(Rec(r.getInt("i"), r.optString("k"), r.optString("t"), r.optString("l"), r.optInt("s"), r.optDouble("m", 0.0).toFloat(), d, r.optInt("q", 0), "", r.optString("x", ""), r.optInt("cx", 0)))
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
            if (r.ctx.isNotEmpty()) o.put("x", r.ctx)
            if (r.cx != 0) o.put("cx", r.cx)
            val d = JSONObject()
            for ((k, v) in r.d) d.put(k, v.toDouble())
            o.put("d", d)
            a.put(o)
        }
        val o = JSONObject()
        o.put("lm", listenMin.toDouble())
        o.put("next", nextId)
        o.put("ea", expAdded)
        o.put("recs", a)
        Prefs.rawPut("learn10", o.toString())
    }

    /** 聞いた時間（分）を足す。ときどき保存 */
    @Synchronized
    fun tick(min: Float) {
        ensure()
        listenMin += min
        trackListen(min)
        saveAcc += min
        if (saveAcc > 1f) {
            saveAcc = 0f
            val it = recs.iterator()
            while (it.hasNext()) if ((listenMin - it.next().lm) > HALF * 5f) it.remove()
            save()
        }
    }

    /** v13：聞いた音の集計と、同じ組み合わせを ≥5 分 聞き続けたときの暗黙の「好き」 */
    private fun trackListen(min: Float) {
        val np = curNp ?: return
        if (np.ver < 13) return
        Usage.add(min, np)
        tickN++
        if (tickN % 20 == 0) {
            val c = comboOf(np)
            if (c != trackCombo) {
                trackCombo = c
                comboMin = 0f
                longLogged = false
            }
        }
        comboMin += min
        if (!longLogged && comboMin >= 5f) {
            longLogged = true
            implicit("longlisten", np)
        }
    }

    /** いまの組み合わせを聞き始めてからの分 */
    @Synchronized
    fun comboMinutes(): Float = comboMin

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

    /** その文脈（時間帯×平日／週末）の評価だけの点 */
    @Synchronized
    private fun scoresFor(cx: Int): HashMap<String, Float> {
        ensure()
        val m = HashMap<String, Float>()
        for (r in recs) {
            if (r.cx != cx) continue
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
    fun snapshotDir(useAi: Boolean = false): Dir10 {
        val d = Dir10(0, "b")
        val h = HashMap<String, Float>()
        val sc = scores()
        if (useAi) {
            // 全体の点に、いまの時間帯の点を 6 割だけ足す（強さを分け合う）
            val cs = scoresFor(Ctx.now())
            val all = HashMap<String, Float>(sc)
            for ((k, v) in cs) all[k] = (all[k] ?: 0f) + 0.6f * v
            for ((k, v) in all) {
                var f = factor(v)
                if (k.startsWith("~")) f = if (f < 0.5f) 0.5f else if (f > 1.6f) 1.6f else f
                if (f > 1.02f || f < 0.98f) h[k] = f
            }
            mixPrior(h)
        } else {
            for ((k, v) in sc) {
                if (k.startsWith("~")) continue
                val f = factor(v)
                if (f > 1.02f || f < 0.98f) h[k] = f
            }
        }
        d.bias = h
        return d
    }

    /**
     * v13：AI の好みの分析（事前の目安）をゆるく混ぜる。明示の評価がある音は ほとんど動かさず（差の 3 割だけ）、
     * 評価のない音には 差の半分まで。新しさで薄れ、最後は 0.35〜2.5 に収める（0 にはしない）
     */
    private fun mixPrior(h: HashMap<String, Float>) {
        val pr = AiTaste.priors()
        if (pr.isEmpty()) return
        val fr = AiTaste.freshness()
        for ((k, raw) in pr) {
            val g = 1f + (raw - 1f) * 0.5f * fr
            val e = h[k]
            val m = if (e == null) g else e * (1f + (g - 1f) * 0.3f)
            h[k] = capFor(k, m)
        }
        // 時間帯ごとの目安（さらにゆるく）
        for (cm in AiTaste.priorsFor(Ctx.now())) for ((k, raw) in cm) {
            val g = 1f + (raw - 1f) * 0.3f * fr
            h[k] = capFor(k, (h[k] ?: 1f) * g)
        }
    }

    private fun capFor(k: String, m: Float): Float =
        if (k.startsWith("~")) (if (m < 0.5f) 0.5f else if (m > 1.6f) 1.6f else m) else (if (m < 0.35f) 0.35f else if (m > 2.5f) 2.5f else m)

    /** 明示の評価（その音への 👍👎）だけの点。A/B の聴き比べで「明示を先に」見るため */
    @Synchronized
    fun explicitScore(key: String): Float {
        ensure()
        var t = 0f
        for (r in recs) if (r.kind == "lane" && r.target == key) t += (r.d[key] ?: 0f) * weight(r)
        return t
    }

    /** その音の いまの点（好みの倍率の元。AI のネタ帳の整理に使う） */
    fun scoreOf(key: String): Float = scores()[key] ?: 0f

    /** その音への直接の評価の向き（いちばん新しいもの。なければ 0）。時間に関係なく */
    @Synchronized
    fun directSign(key: String): Int {
        ensure()
        for (i in recs.indices.reversed()) {
            val r = recs[i]
            if (r.kind == "lane" && r.target == key) return r.sign
        }
        return 0
    }

    /** その音への直接の評価の番号（時間に関係なく。なければ 0） */
    @Synchronized
    fun laneRecIdAny(key: String): Int {
        ensure()
        for (i in recs.indices.reversed()) {
            val r = recs[i]
            if (r.kind == "lane" && r.target == key) return r.id
        }
        return 0
    }

    /** これまでに付けた評価の数（取り消しても減らない。分析のタイミングに使う） */
    @Synchronized
    fun ratingCount(): Int {
        ensure()
        return expAdded
    }

    @Synchronized
    fun recCount(): Int {
        ensure()
        return recs.size
    }

    /** 聞いた時間（分）の合計 */
    @Synchronized
    fun listenMinutes(): Float {
        ensure()
        return listenMin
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
        expAdded++
        recs.add(Rec(id, kind, target, label, sign, listenMin, d, curMode, curCombo, ctxNow(), Ctx.now()))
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

    /**
     * v13：暗黙の反応（⏭ をすぐ押した・音量を下げた・止めた・同じ組み合わせを長く聞いた・止めたあと戻った）。
     * 明示の評価よりずっと弱く、いまの組み合わせ・時間帯といっしょに記録する
     */
    @Synchronized
    fun implicit(sig: String, np: NowPlaying) {
        if (np.ver < 13) return
        ensure()
        val delta = when (sig) {
            "skipfast" -> -0.10f
            "vollow" -> -0.05f
            "pause" -> -0.04f
            "longlisten" -> 0.10f
            "resume" -> 0.06f
            else -> return
        }
        val last = impLm[sig]
        if (last != null && listenMin - last < 0.5f && sig != "longlisten") return
        impLm[sig] = listenMin
        val id = nextId++
        val d = spread(snapOf(np), delta)
        recs.add(Rec(id, "imp", sig, sig, if (delta > 0f) 1 else -1, listenMin, d, curMode, curCombo, ctxNow(), Ctx.now()))
        var n = 0
        for (r in recs) if (r.kind == "imp") n++
        val it = recs.iterator()
        while (n > 80 && it.hasNext()) if (it.next().kind == "imp") {
            it.remove()
            n--
        }
        while (recs.size > 300) recs.removeAt(0)
        save()
    }

    /** ペアの点の上位（AI への入力）：「K3+B2」→ 点 */
    @Synchronized
    fun pairSummary(): JSONObject {
        val o = JSONObject()
        val e = scores().entries.filter { it.key.startsWith("~") && Math.abs(it.value) > 0.15f }.sortedByDescending { Math.abs(it.value) }.take(12)
        for (x in e) o.put(x.key.substring(1), Math.round(x.value * 100f) / 100.0)
        return o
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
        val npv = curNp
        if (npv != null && npv.ver >= 13) {
            // 組み合わせ（キック×ベース・ベース×和音・パーカッション×パーカッション）にも点をつける
            val ks = ArrayList<String>()
            val bs = ArrayList<String>()
            val ss = ArrayList<String>()
            val ps = ArrayList<String>()
            for (k in snap.keys) when (k.firstOrNull()) {
                'K' -> ks.add(k)
                'B' -> bs.add(k)
                'S' -> ss.add(k)
                'P' -> ps.add(k)
                else -> {}
            }
            for (a in ks) for (b in bs) d[pairKey10(a, b)] = (d[pairKey10(a, b)] ?: 0f) + delta * 0.6f
            for (a in bs) for (b in ss) d[pairKey10(a, b)] = (d[pairKey10(a, b)] ?: 0f) + delta * 0.6f
            for (i in ps.indices) for (j in i + 1 until ps.size) d[pairKey10(ps[i], ps[j])] = (d[pairKey10(ps[i], ps[j])] ?: 0f) + delta * 0.6f
        }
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
        return recs.filter { it.kind != "imp" }.reversed().take(20)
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
            if (k.length < 2 || "KBSPNUMCWVAEJI".indexOf(k[0]) < 0) continue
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

    /** 好みの分析に渡す評価の履歴（新しい順に最大 max 件）：対象・点・そのときの組み合わせ・何分前か */
    @Synchronized
    fun historyForTaste(max: Int): JSONArray {
        ensure()
        val a = JSONArray()
        for (r in recs.reversed().take(max)) {
            val o = JSONObject()
            o.put("target", if (r.kind == "lane") r.target else if (r.kind == "all") "OVERALL" else if (r.kind == "imp") "IMPLICIT:" + r.target else "SKIP")
            o.put("context", Ctx.label(r.cx))
            if (r.kind == "lane") o.put("name", Names10.ja(r.target))
            o.put("value", r.sign)
            if (r.kind != "lane") o.put("weight", if (r.kind == "skip" || r.kind == "imp") "tiny" else "soft")
            val c = if (r.ctx.isNotEmpty()) r.ctx else r.d.keys.take(8).joinToString(" ")
            if (c.isNotEmpty()) o.put("combo", c)
            o.put("minutesAgoListened", Math.round(listenMin - r.lm))
            a.put(o)
        }
        return a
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
