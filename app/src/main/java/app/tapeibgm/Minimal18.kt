package app.tapeibgm

import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.random.Random

/**
 * v18：まとまりのある「ダーク・ミニマル・テクノのトラック」を DJ のセットのようにつなぐ流れ。
 * 1 トラック = 決まった少数の声（キック＋ランブル・ベース 1 種・ハット・パーカッション 1 種・フック 1 種・あれば雰囲気）。
 * 構成は「足す・引く（ミュート）」と、とてもゆっくりした 1〜2 個の自動操作だけで作る（新しいアイデアは足さない）。
 * v17 以前の再生には触れない（このファイルは v18 専用）。乱数は seed から作った別々の Random だけ。
 */

/** フックの型・パターン・遅れの種類 */
class HookPat(val vel: IntArray, val off: IntArray, val voice: Int, val delay: Int)

object Hk18 {
    const val N = 4
    val en = arrayOf("DUB STAB", "HYPNOTIC SEQ", "METAL PING", "DARK ARP")
    val ja = arrayOf("ダブ・スタブ", "催眠シーケンス", "メタル・ピン", "ダーク・アルペジオ")
    val delayEn = arrayOf("DOTTED 1/8", "1/8", "DOTTED 1/4")

    /** ディレイの長さ（拍）。付点 8 分・8 分・付点 4 分 */
    val delayBeats = floatArrayOf(0.75f, 0.5f, 1.5f, 1f) // 3 番目（4 分）は v20 だけ

    /** フックに使える、根音からの半音（AI もこの中だけ） */
    val OFFS = intArrayOf(0, 1, 3, 5, 7, 12)

    private val STAB_T = arrayOf(intArrayOf(3, 10), intArrayOf(2, 7, 11), intArrayOf(6, 11, 14), intArrayOf(4, 10, 13), intArrayOf(3, 7, 12), intArrayOf(2, 9, 14))
    private val SEQ_T = arrayOf(
        intArrayOf(0, 3, 6, 8, 11, 14), intArrayOf(1, 4, 7, 10, 13), intArrayOf(0, 2, 5, 8, 10, 13),
        intArrayOf(0, 3, 6, 9, 12, 15), intArrayOf(2, 5, 8, 11, 14), intArrayOf(0, 3, 7, 10, 12, 14)
    )
    private val PING_T = arrayOf(intArrayOf(5, 10, 14), intArrayOf(3, 8, 13), intArrayOf(2, 7, 9, 14), intArrayOf(1, 6, 11), intArrayOf(4, 7, 12, 15))
    private val ARP_T = arrayOf(
        intArrayOf(0, 2, 4, 6, 8, 10, 12, 14), intArrayOf(0, 3, 6, 9, 12, 15), intArrayOf(1, 3, 5, 7, 9, 11, 13, 15), intArrayOf(0, 2, 3, 6, 8, 10, 11, 14)
    )

    fun snapOff(x: Int): Int {
        var best = 0
        var bd = 99
        for (o in OFFS) {
            val d = if (o > x) o - x else x - o
            if (d < bd) {
                bd = d
                best = o
            }
        }
        return best
    }

    /** 声の高さの基準（MIDI） */
    private fun regBase(ty: Int): Int = when (ty) {
        0 -> 48
        1 -> 36
        2 -> 55
        else -> 48
    }

    fun rootMidi(ty: Int, tonic: Int): Int {
        val b = regBase(ty)
        return b + (((tonic - b) % 12) + 12) % 12
    }

    /** 型ごとのディレイの種類（0〜2） */
    fun delayFor(ty: Int, r: Random): Int = when (ty) {
        0 -> if (r.nextInt(100) < 65) 0 else 2
        1 -> if (r.nextInt(100) < 60) 1 else 0
        2 -> if (r.nextInt(100) < 75) 0 else 1
        else -> if (r.nextInt(100) < 55) 1 else 0
    }

    /** 使う音の候補から n−1 個を選ぶ（先頭は必ず 0） */
    private fun notes(r: Random, n: Int, pool: IntArray): IntArray {
        val a = pool.copyOf()
        for (i in a.indices.reversed()) {
            val j = r.nextInt(i + 1)
            val t = a[i]
            a[i] = a[j]
            a[j] = t
        }
        val out = IntArray(n)
        out[0] = 0
        for (i in 1 until n) out[i] = a[(i - 1) % a.size]
        return out
    }

    /** 組み込みのフックを作る（melodic = 主旋律オン＝少しメロディック：音が 2〜4 個） */
    fun make(r: Random, ty: Int, melodic: Boolean): HookPat {
        val vel = IntArray(16)
        val off = IntArray(16)
        when (ty) {
            0 -> {
                val tpl = STAB_T[r.nextInt(STAB_T.size)]
                for (i in tpl.indices) vel[tpl[i]] = if (i == 0) 100 else 84
                if (melodic || r.nextInt(100) < 35) {
                    val k = tpl[r.nextInt(tpl.size)]
                    off[k] = if (r.nextBoolean()) 1 else 3
                }
            }
            1 -> {
                val tpl = SEQ_T[r.nextInt(SEQ_T.size)]
                val n = if (melodic) 2 + r.nextInt(3) else 1 + r.nextInt(3)
                val nt = notes(r, n, intArrayOf(7, 3, 12, 1, 5))
                for (i in tpl.indices) {
                    vel[tpl[i]] = if (i % 3 == 0) 100 else 78
                    off[tpl[i]] = nt[i % n]
                }
            }
            2 -> {
                val tpl = PING_T[r.nextInt(PING_T.size)]
                val n = if (melodic) 2 + r.nextInt(2) else 1 + r.nextInt(2)
                val nt = notes(r, n, intArrayOf(7, 12, 3, 1))
                for (i in tpl.indices) {
                    vel[tpl[i]] = if (i == 0) 96 else 74
                    off[tpl[i]] = nt[i % n]
                }
            }
            else -> {
                val tpl = ARP_T[r.nextInt(ARP_T.size)]
                val n = if (melodic) 3 + r.nextInt(2) else 3
                val nt = notes(r, n, intArrayOf(7, 12, 3, 5, 1))
                for (i in tpl.indices) {
                    vel[tpl[i]] = if (i % 4 == 0) 96 else 70
                    off[tpl[i]] = nt[i % n]
                }
            }
        }
        return HookPat(vel, off, ty, delayFor(ty, r))
    }

    /** AI のフック（pat=16 ステップの強さ・nt=根音からの半音・base=声 0〜3・p[0]=ディレイの種類）。使えなければ null */
    fun fromAi(x: AiItem): HookPat? {
        val pt = x.pat ?: return null
        val nt = x.nt
        val vel = IntArray(16)
        val off = IntArray(16)
        var hits = 0
        for (i in 0 until 16) {
            val v = if (i < pt.size) pt[i] else 0
            if (v > 0) {
                vel[i] = v.coerceIn(30, 120)
                off[i] = snapOff(if (nt != null && i < nt.size) nt[i] else 0)
                hits++
            }
        }
        if (hits < 2) return null
        val dl = x.p?.getOrNull(0)?.toInt() ?: 0
        return HookPat(vel, off, x.base.coerceIn(0, 3), dl.coerceIn(0, 2))
    }
}

/** 音のデザイン（キック・ランブル・ベース・パーカッションの種類）と、パターンの表 */
object Dsg18 {
    val kickEn = arrayOf("TIGHT", "PUNCH", "DEEP", "ROUND", "LONG")
    val kickJa = arrayOf("タイト", "パンチ", "ふかい", "まるい", "ながい")

    /** 0 開始の高さ(Hz) 1 胴の高さ(Hz。45〜55) 2 高さの落ちる時間(秒) 3 減衰(秒) 4 クリック 5 歪み */
    val kickP = arrayOf(
        floatArrayOf(150f, 54f, 0.018f, 0.24f, 0.9f, 0.35f),
        floatArrayOf(190f, 52f, 0.014f, 0.28f, 1.0f, 0.50f),
        floatArrayOf(120f, 46f, 0.030f, 0.36f, 0.5f, 0.30f),
        floatArrayOf(100f, 50f, 0.035f, 0.30f, 0.3f, 0.25f),
        floatArrayOf(140f, 48f, 0.025f, 0.50f, 0.6f, 0.40f)
    )
    val rumEn = arrayOf("DARK TAIL", "TUNED", "HEAVY")
    val rumJa = arrayOf("くらいテール", "キーに合わせる", "おもい")
    val rumAmt = floatArrayOf(0.55f, 0.6f, 0.85f)
    val bassEn = arrayOf("OFFBEAT", "ROLLING", "CHUG")
    val bassJa = arrayOf("裏打ち", "ローリング", "チャグ")
    val bassPat = arrayOf(pat18("..X...X...X...X."), pat18(".gXg.gXg.gXg.gXg"), pat18("..X..gX...X..gX."))
    val bassDec = floatArrayOf(0.17f, 0.10f, 0.13f)
    val percEn = arrayOf("RIDE", "SHAKER", "TOMS", "METAL PERC")
    val percJa = arrayOf("ライド", "シェイカー", "トム", "メタル")
    val percPats = arrayOf(
        arrayOf(pat18("..x...x...x...x."), pat18("x...x.x...x.x..."), pat18("..x.x...x...x.x.")),
        arrayOf(pat18("x.gxx.gxx.gxx.gx"), pat18(".gx.gx.gx.gx.gx."), pat18("gx.gx.gxgx.gx.gx")),
        arrayOf(pat18("..x....X..x...x."), pat18("....x.....X..x.."), pat18("..x..X....x....x")),
        arrayOf(pat18("...x..x....x...x"), pat18("..x...x.x....x.."), pat18(".x..x....x..x..."))
    )
    val hatPats = arrayOf(pat18("gx.xgx.xgx.xgx.x"), pat18("g..xg..xg..xg..x"), pat18("gxgxgxgxgxgxgxgx"))
    val openPats = arrayOf(pat18("..x...x...x...x."), pat18("......x.......x."))
    val ghostSteps = arrayOf(intArrayOf(14), intArrayOf(7, 15), intArrayOf(6, 14), intArrayOf(11))
    val atmoEn = arrayOf("DRONE", "DARK NOISE")
    val atmoJa = arrayOf("ドローン", "くらいノイズ")

    /** AI のパーカッション（種類 0〜13）を v18 の 4 つの声のどれで鳴らすか */
    val kindToChar = intArrayOf(1, 0, 3, 1, 2, 3, 3, 3, 0, 2, 2, 2, 1, 1)

    fun hasKey(k: String): Boolean {
        if (k.length < 2) return false
        val n = k.substring(1).toIntOrNull() ?: return false
        return when (k[0]) {
            'W' -> n in kickEn.indices
            'V' -> n in rumEn.indices
            'A' -> n in bassEn.indices
            'E' -> n in percEn.indices
            'J' -> n in 0 until Hk18.N
            'I' -> n in atmoEn.indices
            else -> false
        }
    }
}

internal fun pat18(s: String): IntArray = IntArray(16) {
    when (if (it < s.length) s[it] else '.') {
        'X' -> 112
        'x' -> 84
        'g' -> 46
        else -> 0
    }
}

/** ムードごとの傾き。配列の番号は ムード 1〜5（0 は FOCUS と同じ） */
object Mood18 {
    // フック（STAB, SEQ, PING, ARP）
    val hook = arrayOf(
        floatArrayOf(0.25f, 0.40f, 0.15f, 0.20f),
        floatArrayOf(0.25f, 0.40f, 0.15f, 0.20f),
        floatArrayOf(0.15f, 0.20f, 0.30f, 0.35f),
        floatArrayOf(0.60f, 0.15f, 0.15f, 0.10f),
        floatArrayOf(0.15f, 0.60f, 0.15f, 0.10f),
        floatArrayOf(0.40f, 0.45f, 0.10f, 0.05f)
    )

    // パーカッション（RIDE, SHAKER, TOMS, METAL）
    val perc = arrayOf(
        floatArrayOf(0.30f, 0.30f, 0.20f, 0.20f),
        floatArrayOf(0.30f, 0.30f, 0.20f, 0.20f),
        floatArrayOf(0.15f, 0.25f, 0.35f, 0.25f),
        floatArrayOf(0.40f, 0.30f, 0.15f, 0.15f),
        floatArrayOf(0.25f, 0.15f, 0.40f, 0.20f),
        floatArrayOf(0.50f, 0.20f, 0.20f, 0.10f)
    )
    val kick = arrayOf(
        floatArrayOf(0.30f, 0.25f, 0.20f, 0.15f, 0.10f),
        floatArrayOf(0.30f, 0.25f, 0.20f, 0.15f, 0.10f),
        floatArrayOf(0.25f, 0.40f, 0.10f, 0.15f, 0.10f),
        floatArrayOf(0.15f, 0.10f, 0.30f, 0.30f, 0.15f),
        floatArrayOf(0.10f, 0.10f, 0.35f, 0.20f, 0.25f),
        floatArrayOf(0.05f, 0.05f, 0.30f, 0.35f, 0.25f)
    )
    val rum = arrayOf(
        floatArrayOf(0.5f, 0.3f, 0.2f),
        floatArrayOf(0.5f, 0.3f, 0.2f),
        floatArrayOf(0.4f, 0.4f, 0.2f),
        floatArrayOf(0.4f, 0.4f, 0.2f),
        floatArrayOf(0.1f, 0.3f, 0.6f),
        floatArrayOf(0.1f, 0.3f, 0.6f)
    )
    val bass = arrayOf(
        floatArrayOf(0.5f, 0.2f, 0.3f),
        floatArrayOf(0.5f, 0.2f, 0.3f),
        floatArrayOf(0.2f, 0.5f, 0.3f),
        floatArrayOf(0.5f, 0.15f, 0.35f),
        floatArrayOf(0.3f, 0.3f, 0.4f),
        floatArrayOf(0.5f, 0.1f, 0.4f)
    )

    // 雰囲気（なし, ドローン, ノイズ）
    val atmo = arrayOf(
        floatArrayOf(0.6f, 0.2f, 0.2f),
        floatArrayOf(0.6f, 0.2f, 0.2f),
        floatArrayOf(0.6f, 0.15f, 0.25f),
        floatArrayOf(0.3f, 0.45f, 0.25f),
        floatArrayOf(0.15f, 0.5f, 0.35f),
        floatArrayOf(0.1f, 0.6f, 0.3f)
    )

    /** 倍率：0 キック 1 ハット 2 パーカッション 3 フック 4 ゴーストキック 5 ランブル 6 雰囲気 7 ディレイの量 */
    val mul = arrayOf(
        floatArrayOf(1f, 1f, 0.9f, 1f, 0f, 0.9f, 0.7f, 1f),
        floatArrayOf(1f, 1f, 0.9f, 1f, 0f, 0.9f, 0.7f, 1f),
        floatArrayOf(1f, 1.1f, 1.3f, 1f, 1f, 1f, 0.7f, 1f),
        floatArrayOf(0.95f, 0.8f, 0.7f, 1.05f, 0.5f, 1f, 1f, 1.3f),
        floatArrayOf(1f, 0.8f, 0.9f, 1f, 0.6f, 1.4f, 1.2f, 1.15f),
        floatArrayOf(0.9f, 0.5f, 0.5f, 0.8f, 0f, 1.2f, 1.3f, 1.2f)
    )
}

/** 鳴らす予定の 1 つの出来事。t は曲の頭からのサンプル位置 */
class E18(
    val t: Int, val ty: Int, val v: Float, val a: Float, val b: Float, val c: Float, val d: Float, val n: Int, val x: Float = 0f,
    /** v20：フックの和音（Trk20.pack。0 は今までの和音） */
    val ch: Int = 0
) {
    companion object {
        /** v=強さ n=キックの種類 a=1 ならゴースト b=胴の高さ(Hz。v20 だけ。0 は設計のまま) */
        const val KICK = 0

        /** ランブルだけを鳴らす脈（キックなしのブレイクで使う） v=強さ */
        const val RUMT = 1

        /** v=強さ a=周波数 b=減衰(秒) c=ゲート(秒) n=ベースの種類 */
        const val BASS = 2

        /** v=強さ a=パン b=減衰の倍率 */
        const val HAT = 3
        const val OPEN = 4

        /** n=声 0〜3 v=強さ a=周波数 b=減衰の倍率 c=パン d=音色の倍率 */
        const val PERC = 5

        /** n=声 0〜3 v=強さ a=MIDI b=フィルターの開き(0〜1) c=ディレイへの送り d=パン */
        const val HOOK = 6

        /** v=BPM a=ディレイのフィードバック b=ランブルの量 c=雰囲気の量 d=ディレイの拍数 n=雰囲気の種類+1（なしは 0）＋ 8×ランブルの種類 x=ベースの周波数(Hz) */
        const val AUTO = 7

        /** v19 だけ：v=強さ a=しっぽの減衰(秒) */
        const val CLAP = 8

        /** v22 だけのベース：v=強さ a=周波数 b=ゲート(秒) c=すべり始めの周波数（0 はなし） */
        const val BASS22 = 9

        /** v22 だけの小さなリム：v=強さ */
        const val RIM22 = 10
    }
}

/** 1 トラック（決まった少数の声と、その構成）。時間はトラックの頭からの小節数 rb */
class Track18(val idx: Int, var start: Int, val bIn: Int, val bOut: Int, val tonic: Int, val bpm: Float) {
    var len = 0
    var tIntro = 0
    var tHook = 0
    var tG1 = 0
    var tBrk = 0
    var tDrop = 0
    var tOut = 0
    var tMix = 0
    var hookTy = 0
    var hookNum = -1
    var hookAi: AiItem? = null
    var hook = HookPat(IntArray(16), IntArray(16), 0, 0)
    var varStep = -1
    var varOff = 0
    var kickD = 0
    var rumD = 0
    var bassD = 0
    var percChar = 0
    var percNum = -1
    var percAi: AiItem? = null
    var perc1 = IntArray(16)
    var perc2 = IntArray(16)
    var percDm = 1f
    var percPm = 1f
    var hatPat = IntArray(16)
    var openPat = IntArray(16)
    var ghost = IntArray(0)
    var atmo = -1
    var autoKind = 0
    var autoPer = 32
    var openLen = 48
    var swing = 0.05f

    /** 作ったときのムード（v19 の飾りの数に使う） */
    var mood = 1

    /** v19 のトラックごとの決まり（最初に使うときに作る） */
    var x19: Trk19? = null

    /** v20 の理論まわり（旋法・モチーフ・和音など） */
    var x20: Trk20? = null

    /** v22 のベースラインなど */
    var x22: Trk22? = null

    /** v24：型から作るトラックなら、その型 */
    var x24: Ref24? = null

    fun bassMidi(): Int = 28 + (((tonic - 4) % 12) + 12) % 12

    fun hookEn(): String = hookAi?.name ?: Hk18.en[hookTy.coerceIn(0, Hk18.N - 1)]

    fun hookKey(): String = "J" + (if (hookNum >= 0) hookNum else hookTy)

    fun percKey(): String = if (percNum >= 0) "P$percNum" else "E$percChar"

    /** ミックスを始める小節（トラックの頭から）を決め直す。ほかの区切りはそこまでに収める */
    fun setMix(m: Int) {
        tMix = m
        len = m + bOut
        if (tOut > m) tOut = m
        if (tDrop > tOut) tDrop = tOut
        if (tBrk > tDrop) tBrk = tDrop
        if (tG1 > tBrk) tG1 = tBrk
        if (tHook > tG1) tHook = tG1
        if (tIntro > tHook) tIntro = tHook
    }

    /** 0 MIXING 1 INTRO 2 BUILD 3 GROOVE 4 BREAK 5 DROP 6 OUTRO */
    fun block(rb: Int): Int =
        if (rb < tIntro) 0
        else if (rb < tHook) 1
        else if (rb < tG1) 2
        else if (rb < tBrk) 3
        else if (rb < tDrop) 4
        else if (tDrop > tBrk && rb < tDrop + 8) 5
        else if (rb < tOut) 3
        else if (rb < tMix) 6
        else 0

    private fun ramp(x: Int, a: Int, b: Int): Float = if (x <= a) 0f else if (x >= b) 1f else (x - a).toFloat() / (b - a).toFloat()

    /** 層ごとの出し入れ（0〜1）：0 キック 1 ランブル 2 ベース 3 ハット 4 オープン 5 パーカッション 6 フック 7 雰囲気 8 ゴースト */
    fun gains(rb: Int, g: FloatArray, ghostMul: Float) {
        val swap = tMix + bOut / 2
        val kFrom = bIn / 2
        val inBrk = rb >= tBrk && rb < tDrop
        val mixOut = rb >= tMix
        g[0] = if (rb < kFrom || rb >= swap || inBrk) 0f else 1f
        g[1] = if (rb < kFrom || rb >= swap) 0f else 1f
        val bFrom = if (bIn > 0) bIn / 2 else 16
        g[2] = if (rb < bFrom || rb >= swap || inBrk) 0f else 1f
        var hat = if (bIn > 0) ramp(rb, 0, bIn) else ramp(rb, 0, 4)
        var pc = if (bIn > 0) ramp(rb, 0, bIn) else ramp(rb, 4, 12)
        if (mixOut) {
            val f = 1f - ramp(rb, tMix, len - 1)
            hat *= f
            pc *= f
        }
        if (inBrk) {
            hat = 0f
            pc = 0f
        }
        g[3] = hat
        g[4] = if (rb < tIntro + 8) 0f else hat
        g[5] = pc
        g[6] = if (rb < tHook || rb >= tOut) 0f else ramp(rb, tHook - 1, tHook + 2)
        var at = 0f
        if (atmo >= 0) {
            at = ramp(rb, tIntro + 8, tIntro + 24) * (if (inBrk) 1f else 0.55f)
            if (mixOut) at *= 1f - ramp(rb, tMix, len)
            if (rb >= tOut && !mixOut) at *= 0.7f
        }
        g[7] = at
        g[8] = if (rb < tG1 || inBrk || rb >= tOut) 0f else (if (rb >= tDrop) 1f else 0.5f) * ghostMul
    }
}

/**
 * v18 の流れの状態。トラックの列（1 トラック 4〜8 分）と、好み・指示・ログ・AI の素材の扱い。
 * 曲の中身は seed と「指示のログ」だけで決まる（お気に入りの再生で同じになる）。
 */
class Plan18(val seed: Long, mask: Long, val ver: Int = 18) {
    var phrase = -1
    val tracks = ArrayList<Track18>()

    // ---- 設定の写し ----
    var melodyOn = true
    var sceneLen = 1
    var hookMask = 0xF

    // ---- 好み・指示 ----
    var bias: HashMap<String, Float> = HashMap()
    private val dirBias = HashMap<String, Float>()
    private var dirBiasUntil = -1
    private val avoid = HashSet<String>()
    private val lastUsed = HashMap<String, Int>()
    private var bpmGoal = -1f
    var bpmOff = 0f
    private var bpmOffCur = 0f
    var nzE = 0
    private var heavyNow = false
    private val sched = ArrayList<Dir10>()
    private val log = ArrayList<Dir10>()
    private val live = ConcurrentLinkedQueue<Dir10>()
    @Volatile var logJson = "[]"
    @Volatile var swapStamp = 0
    @Volatile var aiIntent = ""
    @Volatile var aiEvent = 0
    @Volatile var aiEventBar = -1

    // ---- リクエスト（ムード）----
    var reqMode = 0
    var effMode = 1
    private var autoNext = 0
    private var sleepStart = 0
    @Volatile var sleepLeft = -1f
    private var sleepFr = -1f

    // ---- AI の素材（フック J・パーカッション P）----
    private val aiJ = ArrayList<AiRef>()
    private val aiP = ArrayList<AiRef>()
    private val aiNums = HashSet<Int>()
    private val aiData = HashMap<Int, AiItem>()
    private val aiOff = HashSet<Int>()
    private val usedLogged = HashSet<Int>()
    private val abPhase = HashMap<Int, Int>()

    private val hookHist = IntArray(2) { -1 }
    private val percHist = IntArray(2) { -1 }

    // v24：トラックごとに選んだ型（型を使わないと決めたトラックも null で覚える）と、ログに中身を残した型
    private val refPicks = HashMap<Int, RefPick?>()
    private val refKnown = HashMap<String, JSONObject>()

    fun mode(): Int = if (effMode in 1..5) effMode else 1

    /** 高いほど「ふつうの時間」。おやすみで下がる */
    fun sleepE(): Float {
        if (effMode != 5) return 1f
        if (sleepFr >= 0f) return if (sleepFr > 1f) 1f else sleepFr
        val x = 1f - (phrase - sleepStart) / 36f
        return if (x < 0.12f) 0.12f else if (x > 1f) 1f else x
    }

    fun nudge() {
        live.add(Dir10(0, "n"))
    }

    fun queue(d: Dir10) {
        live.add(d)
    }

    fun loadLog(json: String) {
        try {
            val a = JSONArray(json)
            for (i in 0 until a.length()) sched.add(Dir10.fromJson(a.getJSONObject(i)))
        } catch (e: Exception) {
            // 読めなければ何もしない
        }
    }

    fun removeRating(rid: Int) {
        if (rid == 0) return
        val it = live.iterator()
        while (it.hasNext()) if (it.next().rid == rid) it.remove()
        synchronized(log) {
            val j = log.iterator()
            while (j.hasNext()) if (j.next().rid == rid) j.remove()
            rebuildLog()
        }
    }

    private fun rebuildLog() {
        val a = JSONArray()
        for (d in log) a.put(d.toJson())
        logJson = a.toString()
    }

    fun noteEvent(ev: Int) {
        aiEvent = ev
        aiEventBar = phrase * 8
    }

    fun registeredNums(): Set<Int> = HashSet(aiNums)

    fun usedNums(): Set<Int> = HashSet(usedLogged)

    fun activeAiNums(): Set<Int> {
        val out = HashSet<Int>()
        val t = tracks.lastOrNull() ?: return out
        if (t.hookNum >= 0) out.add(t.hookNum)
        if (t.percNum >= 0) out.add(t.percNum)
        return out
    }

    fun abTag(num: Int): Char {
        if (num < 0) return ' '
        for (list in arrayOf(aiJ, aiP)) for (r in list) if (r.num == num && r.grp > 0) {
            for (o in list) if (o.grp == r.grp && o.num != num && !aiOff.contains(o.num)) return r.ab
        }
        return ' '
    }

    // ---- 指示の適用 ----
    private fun applyEvents(p: Int) {
        heavyNow = false
        for (d in sched) if (d.ph == p) {
            synchronized(log) { log.add(d) }
            applyDir(d)
        }
        var d = live.poll()
        while (d != null) {
            d.ph = p
            synchronized(log) { log.add(d) }
            applyDir(d)
            d = live.poll()
        }
        val sl = sleepLeft
        if (effMode == 5 && sl >= 0f) {
            val sd = Dir10(p, "s")
            sd.fr = sl
            synchronized(log) { log.add(sd) }
            applyDir(sd)
        }
        synchronized(log) { rebuildLog() }
    }

    private fun setEff(m: Int) {
        effMode = m
        if (m == 5) {
            sleepStart = phrase
            sleepFr = -1f
        }
    }

    private fun applyDir(d: Dir10) {
        when (d.kind) {
            "n" -> heavyNow = true
            "q" -> {
                if (d.auto) {
                    if (reqMode == 0) {
                        setEff(5)
                        autoNext = Int.MAX_VALUE
                    }
                } else {
                    reqMode = d.req.coerceIn(0, 5)
                    nzE = 0
                    bpmOff = 0f
                    if (reqMode == 0) autoNext = phrase else setEff(reqMode)
                }
            }
            "z" -> when (d.nz) {
                0 -> nzE = maxOf(-3, nzE - 1)
                1 -> nzE = minOf(3, nzE + 1)
                2 -> bpmOff = minOf(6f, bpmOff + 2f)
                else -> bpmOff = maxOf(-6f, bpmOff - 2f)
            }
            "m" -> {
                melodyOn = d.nz != 0
                sceneLen = d.req.coerceIn(0, 2)
                if (d.rc >= 0) hookMask = d.rc and 0xF
                if (hookMask == 0) hookMask = 0xF
            }
            "s" -> sleepFr = d.fr
            "t" -> {
                val id = d.refId
                d.refData?.let { refKnown[id] = it }
                val data = refKnown[id]
                refPicks[d.nz] = if (id.isNotEmpty() && data != null) RefPick(id, d.refName, data) else null
            }
            "a" -> registerAi(d.nz, d.ev, d.req, d.item)
            "i" -> {
                val x = d.item
                if (x != null) {
                    aiData[x.num] = x
                    usedLogged.add(x.num)
                }
            }
            "x" -> aiOff.add(d.nz)
            "b" -> {
                val b = d.bias
                if (b != null) bias = b
                val sw = d.sw
                if (sw != null && sw.isNotEmpty()) {
                    avoid.addAll(sw)
                    swapStamp++
                }
            }
            else -> {
                if (d.bpm > 0f) bpmGoal = if (d.bpm < 122f) 122f else if (d.bpm > 127f) 127f else d.bpm
                val sl = d.swapLanes
                if (sl != null) avoid.addAll(sl)
                dirBias.clear()
                dirBiasUntil = phrase + 12
                val pf = d.prefer
                if (pf != null) for (k in pf) dirBias[k] = 1.8f
                val av = d.avoid
                if (av != null) for (k in av) dirBias[k] = 0.4f
                aiIntent = d.intent
                if (d.rm in 1..5 && reqMode == 0 && effMode != d.rm) {
                    setEff(d.rm)
                    autoNext = phrase + 24
                }
            }
        }
    }

    private fun registerAi(num: Int, ty: String, grp: Int, item: AiItem?) {
        if (num < AiLib.BASE) return
        if (aiNums.contains(num)) {
            aiOff.remove(num)
            if (item != null && !aiData.containsKey(num)) aiData[num] = item
            return
        }
        val c = if (ty.isEmpty()) 'K' else ty[0]
        val list = when (c) {
            'J' -> aiJ
            'P' -> aiP
            else -> return
        }
        aiNums.add(num)
        val ab = if (ty.length > 1) ty[1] else ' '
        val isAb = grp > 0 && (ab == 'A' || ab == 'B')
        list.add(AiRef(num, c, if (isAb) grp else 0, if (isAb) ab else ' '))
        if (item != null) aiData[num] = item
    }

    private fun logUse(a: AiItem?) {
        if (a == null || usedLogged.contains(a.num)) return
        usedLogged.add(a.num)
        val d = Dir10(phrase, "i")
        d.item = a
        synchronized(log) {
            log.add(d)
            rebuildLog()
        }
    }

    /** v24：このトラックの型。ログにあればそれ、なければいま選んでログに残す */
    private fun refFor(idx: Int, mood: Int): RefPick? {
        if (refPicks.containsKey(idx)) return refPicks[idx]
        var pick = Ref24Pick.choose(seed, idx, ver, mood)
        val d = Dir10(phrase, "t")
        d.nz = idx
        if (pick != null) {
            val old = refKnown[pick.id]
            if (old == null) {
                refKnown[pick.id] = pick.data
                d.refData = pick.data
            } else {
                pick = RefPick(pick.id, pick.name, old)
            }
            d.refId = pick.id
            d.refName = pick.name
        }
        refPicks[idx] = pick
        synchronized(log) {
            log.add(d)
            rebuildLog()
        }
        return pick
    }

    private fun abHeld(ref: AiRef, list: ArrayList<AiRef>): Boolean {
        if (ref.ab != 'B' || ref.grp <= 0) return false
        if ((abPhase[ref.grp] ?: 0) >= 2) return false
        for (o in list) if (o.grp == ref.grp && o.ab == 'A' && !aiOff.contains(o.num)) return true
        return false
    }

    /** AI の素材を選んだとき：A/B の聴き比べの進みを更新する */
    private fun aiUsed(ref: AiRef) {
        var ev = 1
        if (ref.grp > 0) {
            val ph = abPhase[ref.grp] ?: 0
            if (ref.ab == 'A' && ph == 0) abPhase[ref.grp] = 1
            if (ref.ab == 'B') {
                if (ph == 1) ev = 3
                abPhase[ref.grp] = 2
            }
        }
        aiEvent = ev
        aiEventBar = phrase * 8
    }

    // ---- 好みの倍率 ----
    private fun bf(k: String): Float {
        var f = bias[k] ?: 1.2f
        val lu = lastUsed[k]
        f *= if (lu == null) 1.1f else 1f + minOf(0.2f, (phrase - lu) / 60f * 0.2f)
        if (phrase <= dirBiasUntil) f *= dirBias[k] ?: 1f
        if (avoid.contains(k)) f *= 0.15f
        return f
    }

    private fun pb(a: String, b: String): Float {
        val f = bias[pairKey10(a, b)] ?: 1f
        return if (f < 0.5f) 0.5f else if (f > 1.6f) 1.6f else f
    }

    private fun pickW(r: Random, ps: FloatArray): Int {
        var s = 0f
        for (x in ps) s += x
        val u = r.nextFloat()
        if (s <= 0f) return 0
        var t = u * s
        for (i in ps.indices) {
            t -= ps[i]
            if (t < 0f) return i
        }
        return ps.size - 1
    }

    /** 組み込みの重み（ムード・好み）＋ AI の素材の重みを 1 本の配列にする */
    private fun weights(base: FloatArray, pre: String, explore: Boolean, ai: ArrayList<AiRef>, hist: IntArray, extra: ((Int) -> Float)?): FloatArray {
        val nb = base.size
        val w = FloatArray(nb + ai.size)
        for (i in 0 until nb) {
            var x = base[i]
            if (hist[0] == i) x *= 0.15f
            else if (hist[1] == i) x *= 0.5f
            if (!explore) {
                x *= bf(pre + i)
                if (extra != null) x *= extra(i)
            }
            w[i] = x
        }
        val aw = minOf(0.05f, 0.3f / maxOf(1, ai.size))
        for (j in ai.indices) {
            val ref = ai[j]
            var x = if (aiOff.contains(ref.num) || abHeld(ref, ai)) 0f else aw
            if (!explore) x *= bf(pre + ref.num)
            w[nb + j] = x
        }
        // A を使ったあとの次の入れ替えでは B を入れる
        for (j in ai.indices) {
            val ref = ai[j]
            if (ref.ab == 'B' && ref.grp > 0 && (abPhase[ref.grp] ?: 0) == 1 && !aiOff.contains(ref.num)) {
                for (i in w.indices) w[i] = 0f
                w[nb + j] = 1f
                break
            }
        }
        return w
    }

    private fun pickAuto(rq: Random, p: Int) {
        val ps = FloatArray(6)
        for (i in 1..4) ps[i] = 1f
        if (p > 0 && effMode in 1..4) ps[effMode] = 0f
        if (rq.nextFloat() >= 0.25f) for (i in 1..4) ps[i] *= bf("R$i")
        val m = pickW(rq, ps).coerceIn(1, 4)
        lastUsed["R$m"] = p
        setEff(m)
        autoNext = p + 24 + rq.nextInt(40)
    }

    // ---- 進める ----
    fun advanceTo(p: Int) {
        while (phrase < p) {
            phrase++
            stepPhrase(phrase)
        }
    }

    private fun stepPhrase(p: Int) {
        applyEvents(p)
        val rq = Random(StreamGen.mix(seed xor 0x18E1L, p))
        if (reqMode == 0 && p >= autoNext) pickAuto(rq, p)
        bpmOffCur += (bpmOff - bpmOffCur) * 0.3f
        if (heavyNow) doSkip(8 * p + 8)
        ensureTracks(p)
        while (tracks.size > 2 && tracks[0].start + tracks[0].len + 16 < 8 * p - 8) tracks.removeAt(0)
    }

    private fun ensureTracks(p: Int) {
        if (tracks.isEmpty()) tracks.add(makeTrack(0, 0, 0, null))
        while (true) {
            val last = tracks[tracks.size - 1]
            val ns = last.start + last.tMix
            if (8 * p >= ns - 16) tracks.add(makeTrack(last.idx + 1, ns, last.bOut, last)) else break
        }
    }

    /** ⏭：次のフレーズの区切りで、いまのトラックを終わらせて次のトラックへミックスする */
    private fun doSkip(sb: Int) {
        if (tracks.isEmpty()) return
        val cur = tracks[tracks.size - 1]
        if (tracks.size >= 2 && cur.start >= 8 * phrase + 8) {
            val prev = tracks[tracks.size - 2]
            if (sb < cur.start) {
                val lo = prev.start + prev.bIn + 16
                val s2 = if (sb < lo) ((lo + 7) / 8) * 8 else sb
                if (s2 < cur.start) {
                    prev.setMix(s2 - prev.start)
                    cur.start = s2
                }
            }
            return
        }
        val lo = cur.start + cur.bIn + 16
        val s2 = if (sb < lo) ((lo + 7) / 8) * 8 else sb
        if (s2 < cur.start + cur.tMix) cur.setMix(s2 - cur.start)
    }

    fun tracksAt(b: Int): List<Track18> {
        val out = ArrayList<Track18>(2)
        for (t in tracks) if (b >= t.start && b < t.start + t.len) out.add(t)
        return out
    }

    /** その小節のテンポ。ミックスの間は 2 つのトラックのテンポをなめらかにつなぐ */
    fun bpmAt(b: Int): Float = bpmCalc(b, ver >= 19)

    /** v19：引いたテンポ（122〜127）を 126〜131（ノリは 133 まで）へ写す。おやすみはそのまま */
    private fun tempo(t: Track18, up: Boolean): Float =
        if (!up || t.mood == 5) t.bpm else if (t.x24 != null) t.x24!!.bpm else if (ver >= 22) tempo22(t.bpm, t.mood) else 126f + (t.bpm - 122f) * (if (t.mood == 2) 1.4f else 1f)

    /** v22：引いたテンポ（122〜127）を 123〜126（ノリは 127 まで）へ写す */
    private fun tempo22(bpm: Float, mood: Int): Float = (if (mood == 2) 124f else 123f) + (bpm - 122f) * 0.6f

    private fun bpmCalc(b: Int, up: Boolean): Float {
        val a = tracksAt(b)
        var base = 124f
        if (a.size >= 2) {
            val o = a[0]
            val n = a[1]
            var f = (b - n.start + 0.5f) / maxOf(1, n.bIn).toFloat()
            if (f < 0f) f = 0f
            if (f > 1f) f = 1f
            val s = f * f * (3f - 2f * f)
            base = tempo(o, up) + (tempo(n, up) - tempo(o, up)) * s
        } else if (a.size == 1) {
            base = tempo(a[0], up)
        } else if (tracks.isNotEmpty()) {
            base = tempo(tracks[tracks.size - 1], up)
        }
        val x = base + bpmOffCur
        val hi = if (up) 135f else 130f
        return if (x < 118f) 118f else if (x > hi) hi else x
    }

    fun bpmBand(b: Int): Int {
        val x = bpmCalc(b, false)
        return if (x < 123f) 0 else if (x < 124.5f) 1 else if (x < 126f) 2 else 3
    }

    // ---- トラックを作る ----
    private fun makeTrack(idx: Int, start: Int, bIn: Int, prev: Track18?): Track18 {
        val mode = mode()
        val r = Random(StreamGen.mix(seed xor 0x18A1L, idx))
        val rh = Random(StreamGen.mix(seed xor 0x18B1L, idx))
        val rp = Random(StreamGen.mix(seed xor 0x18C1L, idx))
        val ex = BooleanArray(8) { r.nextFloat() < 0.25f }

        // キー：Camelot で相性のよい（同じ・±1）キーへ
        val tonic: Int
        if (prev == null) {
            tonic = Camelot.tonicOf(1 + r.nextInt(12), true)
        } else {
            val rr = r.nextInt(100)
            val n0 = Camelot.num(prev.tonic, true)
            val step = if (rr < 40) 0 else if (rr < 70) 1 else -1
            val n1 = ((n0 - 1 + step + 12) % 12) + 1
            tonic = Camelot.tonicOf(n1, true)
        }

        // テンポ：122〜127 の中でゆるやかに
        val baseBpm = prev?.bpm ?: 124f
        val cand = FloatArray(5) { (baseBpm + (it - 2)).coerceIn(122f, 127f) }
        val bw = FloatArray(5)
        for (i in 0 until 5) {
            var x = 1f - 0.12f * (if (i > 2) i - 2 else 2 - i)
            if (mode == 2) x *= 1f + 0.25f * (i - 2) else if (mode >= 3) x *= 1f - 0.2f * (i - 2)
            if (!ex[1]) {
                val c = cand[i]
                val band = if (c < 123f) 0 else if (c < 124.5f) 1 else if (c < 126f) 2 else 3
                x *= bf("T$band")
            }
            if (bpmGoal > 0f) {
                val dd = if (cand[i] > bpmGoal) cand[i] - bpmGoal else bpmGoal - cand[i]
                x *= 1f / (1f + dd * 0.5f)
            }
            bw[i] = if (x < 0.02f) 0.02f else x
        }
        val bpm = cand[pickW(r, bw)]

        // キック・ランブル・ベース
        val kw = weights(Mood18.kick[mode], "W", ex[2], ArrayList(), IntArray(2) { -1 }, null)
        val kickD = pickW(r, kw)
        val rw = weights(Mood18.rum[mode], "V", ex[3], ArrayList(), IntArray(2) { -1 }, null)
        val rumD = pickW(r, rw)
        val kkey = "W$kickD"
        val bwt = weights(Mood18.bass[mode], "A", ex[4], ArrayList(), IntArray(2) { -1 }) { i -> pb("A$i", kkey) }
        val bassD = pickW(r, bwt)

        // フック（トラックの顔）：前の 2 トラックと違うものへ
        val hmask = FloatArray(Hk18.N) { if (((hookMask shr it) and 1) == 1) Mood18.hook[mode][it] else 0f }
        // v21：METAL PING は選ばれにくく（重みだけ。乱数を引く数は同じ）
        if (ver >= 21) hmask[2] *= 0.5f
        val bkey = "A$bassD"
        val hw = weights(hmask, "J", ex[5], aiJ, hookHist) { i -> pb(bkey, "J$i") }
        val hi = pickW(r, hw)

        // パーカッション：前の 2 トラックと違う性格へ
        val pw = weights(Mood18.perc[mode], "E", ex[6], aiP, percHist, null)
        val pi = pickW(r, pw)

        // 雰囲気（ない・ドローン・ノイズ）
        val aw = FloatArray(3) { Mood18.atmo[mode][it] }
        if (!ex[7]) for (i in 1..2) aw[i] *= bf("I" + (i - 1))
        val ai0 = pickW(r, aw)

        // v24：型を使うか（乱数は引かない）。v25：おまかせは自分の目標を持つ（自動のおやすみを除く）
        val refMood = if (reqMode == 0 && mode != 5) 0 else mode
        val rf = if (ver >= 24) refFor(idx, refMood)?.let { Ref24(it, Trk22.keyOf(seed, idx), ver, refMood) } else null

        // 長さ
        val minutes = if (sceneLen == 0) 4 else if (sceneLen == 2) 8 else 6
        var c0 = Math.round(minutes * bpm / 4f / 8f) * 8
        val v22 = ver >= 22
        if (v22) {
            // v22：短め 2.5〜4 分・ふつう 3.5〜5.5 分・長め 5〜8 分（乱数は引かない）
            val u = h10(idx, Trk22.keyOf(seed, idx), 2250)
            val mins = if (sceneLen == 0) 2.5f + 1.5f * u else if (sceneLen == 2) 5f + 3f * u else 3.5f + 2f * u
            val tb = if (mode == 5) bpm else rf?.bpm ?: tempo22(bpm, mode)
            c0 = Math.round(mins * tb / 4f / 8f) * 8
        }
        val bd = if (sceneLen == 0) 16 else (if (rp.nextInt(100) < 70) 32 else 16)
        val brkOpts = when (mode) {
            1 -> intArrayOf(0, 8)
            2 -> intArrayOf(0, 8, 16)
            3 -> intArrayOf(8, 16, 16)
            4 -> intArrayOf(16, 16, 8)
            else -> intArrayOf(16)
        }
        val brk = brkOpts[rp.nextInt(brkOpts.size)]
        val out = if (mode == 5) 32 else if (sceneLen == 0) 8 else 16
        val bOut = if (mode == 5) 32 else if (rp.nextInt(100) < 25) 32 else 16
        // v22：短いトラックに収まるように、区間を縮める
        val lead = if (v22) 8 else 16
        val bd2 = if (v22 && c0 < 128) 16 else bd
        var brk2 = if (v22 && c0 < 112) minOf(brk, 8) else brk
        if (rf != null && !rf.breakdown) brk2 = minOf(brk2, 8)
        val out2 = if (v22 && c0 < 128) (if (mode == 5) 16 else 8) else out
        val minRest = if (v22) 16 else 32
        val minG = if (v22) 8 else 16
        var rest = c0 - bIn - lead - bd2 - brk2 - out2
        if (rest < minRest) rest = minRest
        rest = (rest / 8) * 8
        var g1 = ((rest / 2) / 8) * 8
        if (g1 < minG) g1 = minG
        var g2 = rest - g1
        if (g2 < minG) g2 = minG

        val t = Track18(idx, start, bIn, bOut, tonic, bpm)
        t.mood = mode
        t.tIntro = bIn
        t.tHook = bIn + lead
        t.tG1 = t.tHook + bd2
        t.tBrk = t.tG1 + g1
        t.tDrop = t.tBrk + brk2
        t.tOut = t.tDrop + g2
        t.tMix = t.tOut + out2
        t.len = t.tMix + bOut
        t.kickD = kickD
        t.rumD = rumD
        t.bassD = bassD
        lastUsed["W$kickD"] = phrase
        lastUsed["V$rumD"] = phrase
        lastUsed["A$bassD"] = phrase

        // フック
        val nb = Hk18.N
        var hookTy = hi
        var hp: HookPat? = null
        if (hi >= nb) {
            val ref = aiJ[hi - nb]
            val item = aiData[ref.num] ?: AiLib.find(ref.num)
            val pat = if (item != null) Hk18.fromAi(item) else null
            if (item != null && pat != null) {
                aiUsed(ref)
                logUse(item)
                aiData[ref.num] = item
                t.hookAi = item
                t.hookNum = ref.num
                hp = pat
                hookTy = pat.voice
                lastUsed["J" + ref.num] = phrase
            } else {
                hookTy = 0
            }
        }
        if (hp == null) {
            hp = Hk18.make(rh, hookTy, melodyOn)
            lastUsed["J$hookTy"] = phrase
        }
        t.hookTy = hookTy
        t.hook = hp
        hookHist[1] = hookHist[0]
        hookHist[0] = hookTy
        // フックの 1 音だけの変奏（最後のグルーヴで使う）
        val steps = ArrayList<Int>()
        for (s in 0 until 16) if (hp.vel[s] > 0) steps.add(s)
        if (steps.isNotEmpty()) {
            t.varStep = steps[rh.nextInt(steps.size)]
            var vo = Hk18.OFFS[rh.nextInt(Hk18.OFFS.size)]
            var tries = 0
            while (vo == hp.off[t.varStep] && tries < 8) {
                vo = Hk18.OFFS[rh.nextInt(Hk18.OFFS.size)]
                tries++
            }
            t.varOff = vo
        }

        // パーカッション
        if (pi >= 4) {
            val ref = aiP[pi - 4]
            val item = aiData[ref.num] ?: AiLib.find(ref.num)
            val pt = item?.pat
            if (item != null && pt != null) {
                aiUsed(ref)
                logUse(item)
                aiData[ref.num] = item
                t.percAi = item
                t.percNum = ref.num
                t.percChar = Dsg18.kindToChar[item.base.coerceIn(0, Dsg18.kindToChar.size - 1)]
                t.perc1 = IntArray(16) { if (it < pt.size) pt[it] else 0 }
                t.perc2 = IntArray(16) { t.perc1[(it + 4) % 16] }
                val pp = item.p
                if (pp != null && pp.size >= 3) {
                    t.percDm = pp[0]
                    t.percPm = pp[1]
                }
                lastUsed["P" + ref.num] = phrase
            } else {
                t.percChar = 0
            }
        } else {
            t.percChar = pi
        }
        if (t.percNum < 0) {
            val pl = Dsg18.percPats[t.percChar]
            val a = rp.nextInt(pl.size)
            val b2 = (a + 1 + rp.nextInt(pl.size - 1)) % pl.size
            t.perc1 = pl[a]
            t.perc2 = pl[b2]
            lastUsed["E" + t.percChar] = phrase
        }
        percHist[1] = percHist[0]
        percHist[0] = t.percChar

        t.hatPat = Dsg18.hatPats[rp.nextInt(Dsg18.hatPats.size)]
        t.openPat = Dsg18.openPats[rp.nextInt(Dsg18.openPats.size)]
        t.ghost = Dsg18.ghostSteps[rp.nextInt(Dsg18.ghostSteps.size)]
        t.atmo = ai0 - 1
        if (t.atmo >= 0) lastUsed["I" + t.atmo] = phrase
        t.autoKind = rp.nextInt(3)
        t.autoPer = intArrayOf(24, 32, 48, 64)[rp.nextInt(4)]
        t.openLen = 32 + 16 * rp.nextInt(3)
        t.swing = 0.03f + 0.07f * rp.nextFloat() + (if (mode == 2) 0.02f else 0f)
        // v24：型のキック・テンポ（ほかは Trk20・Trk22 の中で）
        if (rf != null) {
            t.x24 = rf
            t.kickD = rf.kickD
        }
        // v20：乱数をすべて引いたあとで、理論にもとづく形に整える（古い版の引く順番は変わらない）
        if (ver >= 20) Trk20.apply(seed, t, melodyOn)
        if (ver >= 22) Trk22.apply(seed, t, melodyOn)
        // 使い終わった「苦手」は 1 回だけ効かせる
        avoid.clear()
        return t
    }
}

/** 小節ごとの演奏データを作る */
object Gen18 {
    private fun tri(x: Float, per: Int): Float {
        val q = x / per.toFloat()
        val u = q - q.toInt().toFloat()
        return if (u < 0.5f) u * 2f else 2f - u * 2f
    }

    fun bar(p: Plan18, b: Int, t0: Int, bs: Double, out: ArrayList<E18>) {
        val step = bs / 16.0
        val mode = p.mode()
        val mm = Mood18.mul[mode]
        val nz = p.nzE
        val se = p.sleepE()
        val slp = if (mode == 5) 0.3f + 0.7f * se else 1f
        val tl = p.tracksAt(b)
        if (tl.isEmpty()) return
        val g = FloatArray(9)
        val ghostMul = mm[4] * (1f + 0.4f * nz)
        for (t in tl) {
            val rb = b - t.start
            t.gains(rb, g, ghostMul)
            val inBrk = rb >= t.tBrk && rb < t.tDrop
            // v23：ブレイクでもベース・ハット・打楽器を少し残す（落ち込みを小さくする）。DROP の前の 1 小節はベースの後半を抜く
            val v23 = p.ver >= 23
            var brkPos = 0f
            if (v23 && inBrk) {
                brkPos = (rb - t.tBrk).toFloat() / maxOf(1, t.tDrop - t.tBrk).toFloat()
                if (rb >= t.bIn / 2 && rb < t.tMix) {
                    g[2] = (if (mode == 5) 0.1f else 0.38f) + 0.2f * brkPos
                    g[3] = 0.45f
                    g[5] = 0.55f
                }
            }
            val variation = rb >= t.tDrop && rb < t.tMix
            val grooveBlock = rb >= t.tG1 && rb < t.tOut && !inBrk
            // v19：4 小節ごとの小さな編曲
            val y = if (p.ver >= 20) Trk20.of(p, t) else null
            val m = if (y != null) Micro20.at(p, t, rb) else if (p.ver >= 19) Micro19.at(p, t, rb) else null
            val x = if (p.ver >= 19) Trk19.of(p, t) else null
            val z = if (p.ver >= 22) Trk22.of(p, t) else null
            val kickHz = y?.kickHz ?: 0f
            val rf = z?.ref
            val cell = if (v23 && z != null) Arr23.cell(t, rb, z.key, (rf?.changeBars ?: 8) / 2) else null
            if (x != null) {
                // 出入りは 8〜16 小節かけて
                g[3] *= minOf(1f, (rb + 1) / 8f)
                g[5] *= minOf(1f, (rb + 1) / 12f)
                g[4] *= ((rb - t.tIntro - 7) / 8f).coerceIn(0f, 1f)
                g[6] *= ((rb - t.tHook + 2) / 9f).coerceIn(0f, 1f)
            }
            if (m != null && !m.active(Micro19.OPEN, rb)) g[4] = 0f
            // v23：オープンハットは 4 小節の編成で出し入れする
            if (cell != null && grooveBlock) g[4] = g[3] * cell.open
            // v22：8 小節の色づけ（5・6 小節目は打楽器を薄く、7 小節目はクラップかオープンハットを抜く）
            val colour = z != null && grooveBlock
            val thinP = colour && (rb % 8 == 4 || rb % 8 == 5)
            val muteClap = colour && rb % 8 == 6 && z?.muteClap == true
            if (colour && rb % 8 == 6 && z?.muteClap == false) g[4] = 0f
            val tension = x != null && Micro19.tension(t, rb, x.key)
            val kickDrop = m != null && (m.fill == 1 || m.fill == 3) && g[0] > 0.001f

            // キック（4 つ打ち）
            if (g[0] > 0.001f) {
                for (q in 0 until 4) {
                    var v = g[0] * mm[0] * slp * (if (q == 0) 1f else 0.94f)
                    if (rb == t.tDrop && q == 0 && t.tDrop > t.tBrk) v *= 1.08f
                    if (kickDrop && q == 3) continue
                    out.add(E18(t0 + (q * 4 * step).toInt(), E18.KICK, v, 0f, kickHz, 0f, 0f, t.kickD))
                }
            }
            // ゴーストキック
            if (g[8] > 0.02f && (m == null || m.active(Micro19.GHOST, rb))) {
                for (s in t.ghost) {
                    if (kickDrop && s >= 12) continue
                    if (h10(b, s, t.idx + 5) < 0.9f) {
                        out.add(E18(t0 + (s * step).toInt(), E18.KICK, 0.30f * g[8] * slp * (m?.amt(Micro19.GHOST, rb, s) ?: 1f), 1f, kickHz, 0f, 0f, t.kickD))
                    }
                }
            }
            // ブレイクの間は、キックなしでランブルだけを鳴らす脈
            if (inBrk && g[1] > 0.001f) {
                out.add(E18(t0, E18.RUMT, 0.75f, 0f, 0f, 0f, 0f, t.rumD))
                out.add(E18(t0 + (8 * step).toInt(), E18.RUMT, 0.5f, 0f, 0f, 0f, 0f, t.rumD))
            }
            // v22：うねるベースライン（主役）
            if (z != null && g[2] > 0.001f) {
                if (cell == null) z.bass(rb, t0, step, g[2], out)
                else {
                    val from = out.size
                    z.bass(rb, t0, step, g[2], out, if (inBrk) 0.05f + 0.6f * brkPos * brkPos else cell.bright)
                    if (inBrk && rb == t.tDrop - 1) for (i in out.size - 1 downTo from) if (out[i].t >= t0 + (8 * step).toInt()) out.removeAt(i)
                }
            }
            // ベース（キーの根音の 1 音）
            if (z == null && g[2] > 0.001f) {
                val pat = Dsg18.bassPat[t.bassD]
                val f = Dsp.mtof(t.bassMidi())
                val dec = Dsg18.bassDec[t.bassD]
                for (s in 0 until 16) {
                    val c = pat[s]
                    if (m != null && m.on[Micro19.OCT] && s == 15 && rb % 4 == 3) {
                        out.add(E18(t0 + (s * step).toInt(), E18.BASS, 0.6f * g[2], f * 2f, dec, dec * 1.6f, 0f, t.bassD))
                        continue
                    }
                    if (m != null && m.on[Micro19.BASSV] && s == m.bassStep) {
                        out.add(E18(t0 + (s * step).toInt(), E18.BASS, 0.65f * g[2], f, dec, dec * 1.6f, 0f, t.bassD))
                        continue
                    }
                    if (c == 0) continue
                    if (c < 60 && h10(b, s, t.idx + 9) > 0.88f) continue
                    val vv = (if (c >= 100) 1f else if (c >= 70) 0.8f else 0.5f) * g[2] * 0.95f
                    out.add(E18(t0 + (s * step).toInt(), E18.BASS, vv, f, dec, dec * 1.6f, 0f, t.bassD))
                }
            }
            // ハット（スウィングはハットだけ）
            if (g[3] > 0.001f) {
                for (s in 0 until 16) {
                    val c = t.hatPat[s]
                    if (c == 0) continue
                    if (g[4] > 0.001f && t.openPat[s] > 0) continue
                    val sw = if (z != null) (if (s and 1 == 1) step * z.swing else 0.0)
                    else x?.hatShift(s, step, t.swing) ?: (if (s and 1 == 1) step * t.swing else 0.0)
                    var vv = (c / 127f) * g[3] * mm[1] * (1f + 0.08f * nz) * 0.9f * (if (mode == 5) 0.4f + 0.6f * se else 1f)
                    var dm = 1f
                    if (x != null) {
                        vv *= if (z != null) 0.85f * jit22(b, s, z.key, 2210) else x.hatVel[s]
                        dm = 0.85f + 0.3f * minOf(1f, vv)
                    }
                    var pan = if (s and 2 == 0) -0.12f else 0.12f
                    if (rf != null) vv *= rf.hatGain
                    if (cell != null) {
                        vv *= cell.hat * (if (mode == 5) 3.2f else 1f)
                        pan *= 6f
                    }
                    out.add(E18(t0 + (s * step + sw).toInt(), E18.HAT, vv, pan, dm, 0f, 0f, 0))
                }
            }
            if (m != null && g[3] > 0.001f) {
                val hv = g[3] * mm[1] * (if (mode == 5) 0.4f + 0.6f * se else 1f)
                val roll = m.fill == 2 || m.fill == 3
                for (s in 0 until 16) {
                    val inRoll = roll && s >= 12
                    var add16 = m.active(Micro19.HAT16, rb) && (s and 1) == 1 && t.hatPat[s] == 0
                    // v21：16 分の飾りは最大 8 小節続けて、4 小節は休む
                    if (rf?.thinned == true) add16 = false
                    if (add16 && p.ver >= 21 && x != null && (rb + (h10(0, x.key, 2102) * 3f).toInt() * 4) % 12 >= 8) add16 = false
                    if (!inRoll && !add16) continue
                    // もともと鳴るハットには重ねない
                    if (t.hatPat[s] > 0 && !(g[4] > 0.001f && t.openPat[s] > 0)) continue
                    val sw = if (z != null) (if (s and 1 == 1) step * z.swing else 0.0) else x?.hatShift(s, step, t.swing) ?: 0.0
                    var vv = hv * (if (inRoll) 0.3f + 0.08f * (s - 12) else 0.3f * m.amt(Micro19.HAT16, rb, s))
                    if (!inRoll && p.ver >= 21) vv *= 0.8f
                    if (z != null) vv *= jit22(b, s, z.key, 2211)
                    var pan = if (s and 2 == 0) -0.12f else 0.12f
                    if (rf != null) vv *= rf.hatGain
                    if (cell != null) {
                        vv *= cell.hat
                        pan *= 6f
                    }
                    out.add(E18(t0 + (s * step + sw).toInt(), E18.HAT, vv, pan, 0.8f, 0f, 0f, 0))
                }
            }
            // v23：編成に 16 分がある 4 小節は、左右に散る細かいハット
            if (cell != null && cell.hat16 && rf?.thinned != true && g[3] > 0.001f) {
                for (s in 1 until 16 step 2) {
                    if (t.hatPat[s] > 0) continue
                    val vv = 0.34f * g[3] * mm[1] * jit22(b, s, z!!.key, 2301) * (rf?.hatGain ?: 1f)
                    out.add(E18(t0 + (s * step + step * z.swing).toInt(), E18.HAT, vv, if (s and 2 == 0) -0.9f else 0.9f, 0.9f, 0f, 0f, 0))
                }
            }
            if (g[4] > 0.001f) {
                for (s in 0 until 16) {
                    val c = t.openPat[s]
                    if (c == 0) continue
                    val vv = (c / 127f) * g[4] * mm[1] * 0.85f * (if (mode == 5) 0.4f + 0.6f * se else 1f)
                    var oa = m?.amt(Micro19.OPEN, rb, s) ?: 1f
                    if (z != null) oa *= jit22(b, s, z.key, 2214)
                    if (rf != null) oa *= rf.hatGain
                    out.add(E18(t0 + (s * step).toInt(), E18.OPEN, vv * oa, if (cell != null) -0.45f else 0.1f, if (x != null) 0.75f else 1f, 0f, 0f, 0))
                }
            }
            // v24：型の打楽器がリムなら、小さなリムの声でそのパターンを鳴らす
            if (rf?.rim == true && g[5] > 0.001f) {
                val pat = if (variation) t.perc2 else t.perc1
                for (s in 0 until 16) {
                    val c = pat[s]
                    if (c == 0 || (c < 60 && thinP)) continue
                    var v = (c / 127f) * 0.6f * g[5] * slp * jit22(b, s, z!!.key, 2215) * (cell?.perc ?: 1f)
                    if (thinP) v *= 0.7f
                    out.add(E18(t0 + (s * step + (if (s and 1 == 1) step * z.swing else 0.0)).toInt(), E18.RIM22, v, 0f, 0f, 0f, 0f, 0))
                }
            }
            // パーカッション（1 つの性格）。後半の変奏では別のパターンに入れ替える
            if (g[5] > 0.001f && rf?.rim != true) {
                val pat = if (variation) t.perc2 else t.perc1
                val tomF = Dsp.mtof(41 + (((t.tonic - 5) % 12) + 12) % 12)
                val metF = Dsp.mtof(60 + (((t.tonic % 12) + 12) % 12))
                val extraOn = if (m != null) m.active(Micro19.PERC2, rb) else mode == 2 && grooveBlock
                val extra = if (extraOn) (if (variation) t.perc1 else t.perc2) else null
                // v21：ライド／メタルは、8 小節おきにアクセントだけにして耳を休ませる
                val thin = p.ver >= 21 && x != null && (t.percChar == 0 || t.percChar == 3) &&
                    (rb / 8 + (if (h10(0, x.key, 2101) < 0.5f) 1 else 0)) % 2 == 1
                for (k in 0 until 2) {
                    val pp = if (k == 0) pat else extra
                    if (pp == null) continue
                    // アクセント（0.7 以上）がない型は、1 つおきに残す
                    val hasAccent = thin && pp.any { it >= 89 }
                    var ord = 0
                    for (s in 0 until 16) {
                        val c = pp[s]
                        if (c == 0) continue
                        if (thin) {
                            val keep = if (hasAccent) c >= 89 else ord % 2 == 0
                            ord++
                            if (!keep) continue
                        }
                        if (k == 1 && pat[s] > 0) continue
                        if (c < 60 && (thinP || h10(b, s, t.idx + 13) > 0.9f)) continue
                        var f = 0f
                        if (t.percChar == 2) {
                            f = if (c >= 100) tomF * 1.4983f else if (c <= 50) tomF * 2f else tomF
                        } else if (t.percChar == 3) {
                            f = metF
                        }
                        f *= t.percPm
                        var nudge = 0
                        if (z != null) nudge = ((if (s and 1 == 1) step * z.swing else 0.0) - 0.003 * Dsp.SRD).toInt()
                        else if (x != null) nudge = (x.percOff[s] * step).toInt()
                        else if (h10(b, s, t.idx + 17) < 0.15f) nudge = ((h10(b, s, t.idx + 19) - 0.5f) * 2f * 0.006f * Dsp.SR).toInt()
                        val vv = (c / 127f) * g[5] * mm[2] * (1f + 0.12f * nz) * (if (k == 1) 0.6f else 1f) * (if (mode == 5) 0.4f + 0.6f * se else 1f)
                        var pan = (if (s % 3 == 0) -0.25f else 0.25f)
                        var pvv = vv
                        if (cell != null) {
                            pvv *= cell.perc * (if (mode == 5) 4f else 1f)
                            pan *= 3f
                        }
                        if (x != null) pvv *= x.curve(rb, s) * (if (k == 1 && m != null) m.amt(Micro19.PERC2, rb, s) else 1f)
                        if (thin) pvv *= 0.7f
                        if (z != null) pvv *= jit22(b, s, z.key, 2215) * (if (thinP) 0.7f else 1f)
                        out.add(E18(maxOf(0, t0 + (s * step).toInt() + nudge), E18.PERC, pvv, f, t.percDm, pan, 1f, t.percChar))
                    }
                }
                if (m != null) {
                    val pv = g[5] * mm[2] * (if (mode == 5) 0.4f + 0.6f * se else 1f)
                    // フィル：4 拍目の 16 分を 2〜3 打
                    if (m.fill == 1 || m.fill == 3) {
                        var f = 0f
                        if (t.percChar == 2) f = tomF else if (t.percChar == 3) f = metF
                        f *= t.percPm
                        val from = if (h10(m.blk, m.key, 1922) < 0.5f && m.fill == 1) 14 else 13
                        for (s in from until 16) {
                            val vv = (0.3f + 0.1f * (s - 13)) * pv
                            val sw = if (z != null && s and 1 == 1) step * z.swing else 0.0
                            out.add(E18(t0 + (s * step + sw).toInt(), E18.PERC, vv, f, t.percDm * 0.7f, if (s % 2 == 0) -0.25f else 0.25f, 1f, t.percChar))
                        }
                    }
                }
            }
            // v19：暗いクラップ（GROOVE と DROP）
            val soft = z?.softClap == true
            if (x != null && (soft || (rf == null && x.clapPat >= 0)) && !muteClap && g[3] > 0.001f && !inBrk && rb >= t.tG1 && rb < t.tOut &&
                (soft || m == null || m.active(Micro19.CLAP, rb))
            ) {
                // v22：ふだんは 2 拍目と 4 拍目の、やわらかいクラップ
                val cp = if (soft) 0 else x.clapPat
                val steps = if (rf != null) rf.clapSteps else when (cp) {
                    0 -> intArrayOf(4, 12)
                    1 -> if (rb % 2 == 1) intArrayOf(12) else IntArray(0)
                    2 -> if (rb % 4 == 1 || rb % 4 == 3) intArrayOf(5, 13) else IntArray(0)
                    else -> if (rb % 2 == 0) intArrayOf(7, 15) else intArrayOf(3, 10, 14)
                }
                val lvl = if (soft) 0.36f else when (cp) {
                    0 -> 0.5f
                    1 -> 0.65f
                    2 -> 0.55f
                    else -> 0.28f
                }
                val cg = lvl * minOf(1f, (rb - t.tG1 + 1) / 8f) * minOf(1.1f, mm[2]) * slp * (if (mode == 5) 0.6f else 1f)
                for (s in steps) {
                    var v = cg * (if (soft) 1f else m?.amt(Micro19.CLAP, rb, s) ?: 1f) * (cell?.clap ?: 1f)
                    var late = x.percOff[s] * step
                    if (z != null) {
                        v *= jit22(b, s, z.key, 2216)
                        if (rf != null) v *= rf.clapVel[s]
                        late = (if (s and 1 == 1) step * z.swing else 0.0) + 0.004 * Dsp.SRD
                    }
                    out.add(E18(t0 + (s * step + late).toInt(), E18.CLAP, v, if (soft) 0.035f else x.clapTau, 0f, 0f, 0f, 0))
                }
            }
            // v22：小さなゴーストのリム
            if (z != null && rf?.rim != true && g[3] > 0.001f && !inBrk && rb >= t.tG1 && rb < t.tOut && mode != 5) {
                val s = z.rimStep
                val v = 0.36f * 0.45f * minOf(1f, (rb - t.tG1 + 1) / 8f) * slp * jit22(b, s, z.key, 2217)
                out.add(E18(t0 + (s * step + step * z.swing).toInt(), E18.RIM22, v * (cell?.perc ?: 1f), 0f, 0f, 0f, 0f, 0))
            }
            // v19：奇数の長さの小さな合いの手（キーの根音か 5 度）
            if (x != null && m != null && (z == null || z.hookMode == 0) && x.counterLen > 0 && !inBrk && rb >= t.tHook && rb < t.tOut && m.active(Micro19.COUNTER, rb)) {
                val v21 = p.ver >= 21
                var cm = 72 + (((t.tonic % 12) + 12) % 12) + (y?.counterInt ?: x.counterInt)
                if (v21) {
                    // v21：低い音域（根音か 5 度だけ。G4 より上は 1 オクターブ下げる）
                    cm = 60 + (((t.tonic % 12) + 12) % 12) + (if ((y?.counterInt ?: x.counterInt) == 7) 7 else 0)
                    if (cm > 67) cm -= 12
                }
                val cf = Dsp.mtof(cm)
                // v21：8 小節鳴ったら 8 小節休む
                val rest = v21 && (rb / 8 + (if (h10(0, x.key, 2100) < 0.5f) 1 else 0)) % 2 == 1
                for (s in 0 until 16) {
                    if (rest) break
                    if ((rb * 16 + s) % x.counterLen != 0) continue
                    // v20：フックが鳴る所は休む（かけ合い）
                    if (y != null && y.patAt(rb).vel[s] > 0) continue
                    var v = 0.25f * mm[3] * m.amt(Micro19.COUNTER, rb, s) * x.curve(rb, s)
                    // v21：小さめにして、1 つおきに弱く
                    if (v21) v *= if (((rb * 16 + s) / x.counterLen) % 2 == 1) 0.6f * 0.6f else 0.6f
                    out.add(E18(t0 + (s * step).toInt(), E18.PERC, v, cf, 0.5f, 0.35f, 1f, 3, 1f))
                }
            }
            // v23：返事のダブ・コード（編成にある 4 小節の 2・4 小節目の後ろ）
            if (cell != null && cell.answer && y != null && g[6] > 0.001f && rb % 2 == 1) {
                val ch = Trk20.pack(y.tonicChord, false)
                for ((s, pan) in arrayOf(10 to -0.7f, 14 to 0.7f)) {
                    val lv = if (s == 10) 0.5f else 0.32f
                    out.add(E18(t0 + (s * step).toInt(), E18.HOOK, lv * g[6] * mm[3], y.tonicChord[0].toFloat(), 0.45f, 0.75f, pan, 0, 0f, ch))
                }
            }
            // フック（トラックの顔）。パターンはずっと同じ。変奏は最後のグルーヴの 1 音だけ
            if (g[6] > 0.001f && (m == null || m.hookActive(rb))) {
                // v22：フックを置かないトラックは、まばらなダブ・コードだけか、何も鳴らさない
                if (z != null && z.hookMode != 0) {
                    // v23：フックなしのトラックにも、まばらなコードを置く（中域が空にならないように）
                    if ((z.hookMode == 1 || v23) && y != null) {
                        val ch = Trk20.pack(y.tonicChord, false)
                        for (pos in z.stab) {
                            if (pos / 16 != rb % 2) continue
                            val s = pos % 16
                            val sw = if (s and 1 == 1) step * z.swing else 0.0
                            val pan = if (s and 1 == 0) 0.15f else -0.15f
                            val hv = 0.55f * g[6] * mm[3] * (cell?.hook ?: 1f) * (if (cell != null && mode == 5) 0.7f else 1f) *
                                (if (rf != null) 0.6f else 1f)
                            out.add(E18(t0 + (s * step + sw).toInt(), E18.HOOK, hv, y.tonicChord[0].toFloat(), if (cell != null) 0.25f + 0.3f * cell.bright else 0.3f, minOf(1f, 0.6f * mm[7]), if (cell != null) pan * 4f else pan, 0, 0f, ch))
                        }
                    }
                    continue
                }
                val hk = t.hook
                var first = true
                val cutBase = 0.18f + 0.62f * (if (rb <= t.tHook) 0f else if (rb >= t.tHook + t.openLen) 1f else (rb - t.tHook).toFloat() / t.openLen.toFloat())
                var cut = cutBase
                if (t.autoKind == 0 && rb >= t.tG1 && rb < t.tOut) cut += (tri(rb.toFloat(), t.autoPer) - 0.5f) * 0.3f
                if (inBrk) cut += 0.1f
                if (m != null) cut += 0.15f * (m.cutPrev + (m.cut - m.cutPrev) * ((rb % 4 + 1) / 4f))
                if (cut < 0.1f) cut = 0.1f
                if (cut > 0.95f) cut = 0.95f
                var send = when (t.hookTy) {
                    0 -> 0.55f
                    1 -> 0.35f
                    2 -> 0.5f
                    else -> 0.4f
                }
                send *= mm[7]
                if (inBrk) send *= 1.8f
                if (t.autoKind == 1 && rb >= t.tG1) send *= 0.75f + 0.5f * tri(rb.toFloat(), t.autoPer)
                if (send > 1f) send = 1f
                if (y != null && x != null) {
                    val from = out.size
                    Micro20.hook(t, y, x, rb, t0, step, g[6] * mm[3] * 0.9f * (if (z != null) 0.708f else 1f) * (cell?.hook ?: 1f) * (rf?.hookLevel ?: 1f), cut, send, tension, out)
                    // v23：左右の振りを大きく
                    if (cell != null) for (i in from until out.size) {
                        val e = out[i]
                        out[i] = E18(e.t, e.ty, e.v, e.a, e.b, e.c, e.d * 4f, e.n, e.x, e.ch)
                    }
                    continue
                }
                var throwStep = -1
                // v19 はパターンを短い長さで回す（ポリメーター）
                val len = x?.hookLen ?: 16
                if (m != null && m.delayThrow && rb % 4 == 3) for (s in 0 until 16) if (hk.vel[(rb * 16 + s) % len] > 0) throwStep = s
                for (s in 0 until 16) {
                    val i = if (len == 16) s else (rb * 16 + s) % len
                    val c = hk.vel[i]
                    if (c == 0) continue
                    if (!first && grooveBlock && h10(b, s, t.idx + 3) < 0.10f) continue
                    // 間引きは 4 小節の間、同じ音を抜く
                    if (m != null && m.hook == 1 && !first && s != throwStep && h10(m.blk, s, m.key + 1930) < 0.4f) continue
                    first = false
                    var off = hk.off[i]
                    if (variation && mode != 1 && i == t.varStep) off = t.varOff
                    var midi = Hk18.rootMidi(hk.voice, t.tonic) + off
                    if (midi > 76) midi -= 12
                    val vv = (c / 127f) * g[6] * mm[3] * 0.9f
                    val pan = if (s and 1 == 0) 0.15f else -0.15f
                    var sd = if (s == throwStep) minOf(1f, send * 2.2f) else send
                    var hv = vv
                    var ct = cut
                    var tm = 0f
                    if (x != null) {
                        hv *= x.curve(rb, s) * (m?.hookAmt(rb, s) ?: 1f)
                        ct += 0.12f * x.wave(rb, s, 32f, x.cutPh) + 0.12f * ((c / 127f) * x.curve(rb, s)).coerceIn(0f, 1f) - 0.06f
                        if (tension) ct += 0.2f * (s / 16f)
                        ct = ct.coerceIn(0.1f, 0.95f)
                        sd = minOf(1f, sd * (1f + 0.35f * x.wave(rb, s, 24f, x.sdPh)))
                        tm = x.wave(rb, s, x.tmPer, x.tmPh)
                    }
                    out.add(E18(t0 + (s * step).toInt(), E18.HOOK, hv, midi.toFloat(), ct, sd, pan, hk.voice, tm))
                }
            }
        }

        // ゆっくりした自動操作（ディレイの戻り・ランブルの量・雰囲気）
        val pt = if (tl.size >= 2 && b - tl[1].start >= tl[1].bIn / 2) tl[1] else tl[0]
        val rb = b - pt.start
        val inBrk = rb >= pt.tBrk && rb < pt.tDrop
        pt.gains(rb, g, ghostMul)
        var fb = 0.30f + (if (pt.autoKind == 1 && rb >= pt.tG1) 0.12f * tri(rb.toFloat(), pt.autoPer) else 0.04f)
        if (inBrk) fb += 0.16f
        if (p.ver >= 19 && Micro19.tension(pt, rb, Trk19.of(p, pt).key)) fb += 0.1f
        var ra = Dsg18.rumAmt[pt.rumD] * mm[5]
        if (pt.autoKind == 2 && rb >= pt.tG1) ra *= 0.7f + 0.6f * tri(rb.toFloat(), pt.autoPer)
        ra *= g[1]
        val zp = if (p.ver >= 22) Trk22.of(p, pt) else null
        if (zp != null) ra *= zp.rumbleK
        var atmo = g[7] * (if (zp != null) 0.08f else 0.10f) * mm[6]
        // v23：雰囲気の音はどのトラックにも置き、ブレイクでは大きくする
        if (p.ver >= 23 && rb >= pt.tIntro && rb < pt.tMix) atmo = if (inBrk) (if (mode == 5) 0.07f else 0.24f) * mm[6] else maxOf(atmo, 0.045f * mm[6])
        val bpm = (240.0 * Dsp.SRD / bs).toFloat()
        val beats = Hk18.delayBeats[pt.hook.delay.coerceIn(0, Hk18.delayBeats.size - 1)]
        var at = zp?.atmoType ?: pt.atmo
        if (p.ver >= 23 && (at < 0 || (at == 3 && zp?.ref == null))) at = 4
        zp?.ref?.let { atmo *= it.atmoMul }
        val an = (at + 1) + 8 * pt.rumD
        out.add(E18(t0, E18.AUTO, bpm, fb, ra, atmo, beats, an, Dsp.mtof(pt.bassMidi())))
    }
}

/** v22：1 打ごとの強さのゆれ（±15%） */
private fun jit22(b: Int, s: Int, key: Int, salt: Int): Float = 0.85f + 0.3f * h10(b * 16 + s, key, salt)

private val BLOCK_EN = arrayOf("MIXING", "INTRO", "BUILD", "GROOVE", "BREAK", "DROP", "OUTRO")

private fun stepsOf18(v: IntArray, act: Boolean): IntArray = IntArray(16) { if (v[it] > 0) (if (act) 2 else 1) else 0 }

/** いまの小節に出る層の一覧（画面用）。KICK / RUMBLE / BASS / HAT / OPEN / PERC / HOOK / ATMO */
fun lanes18(p: Plan18, bar: Int): List<LaneUi> {
    val out = ArrayList<LaneUi>()
    val tl = p.tracksAt(bar)
    if (tl.isEmpty()) return out
    val t = tl[tl.size - 1]
    val mm = Mood18.mul[p.mode()]
    val on = BooleanArray(9)
    val g = FloatArray(9)
    for (x in tl) {
        x.gains(bar - x.start, g, mm[4])
        for (i in 0 until 9) if (g[i] > 0.001f) on[i] = true
    }
    if (p.ver >= 19 && tl.size == 1) {
        val m = if (p.ver >= 20) Micro20.at(p, t, bar - t.start) else Micro19.at(p, t, bar - t.start)
        if (m != null) {
            if (!m.on[Micro19.OPEN]) on[4] = false
            if (m.hook == 2) on[6] = false
        }
    }
    val z = if (p.ver >= 22) Trk22.of(p, t) else null
    if (z != null && !z.rumble) on[1] = false
    val kv = IntArray(16)
    for (q in 0 until 4) kv[q * 4] = 100
    val kd = t.kickD.coerceIn(0, 4)
    out.add(LaneUi(0, 0, "W$kd", "キック", Dsg18.kickEn[kd], 0, "", stepsOf18(kv, on[0]), on[0], 80))
    val rd = t.rumD.coerceIn(0, 2)
    out.add(LaneUi(1, 1, "V$rd", "ランブル", Dsg18.rumEn[rd], 0, noteStr10(t.bassMidi() - 12), stepsOf18(kv, on[1]), on[1], 70))
    val bd = t.bassD.coerceIn(0, 2)
    if (z != null) {
        out.add(LaneUi(2, 2, "A$bd", "ベース", z.name, 0, noteStr10(z.root), stepsOf18(IntArray(16) { z.pat[it] }, on[2]), on[2], 60))
    } else {
        out.add(LaneUi(2, 2, "A$bd", "ベース", Dsg18.bassEn[bd], 0, noteStr10(t.bassMidi()), stepsOf18(Dsg18.bassPat[bd], on[2]), on[2], 60))
    }
    out.add(LaneUi(3, 3, "P0", "ハイハット", "HAT", 2, "", stepsOf18(t.hatPat, on[3]), on[3], 50))
    out.add(LaneUi(4, 4, "P1", "オープンハット", "OPEN", 2, "", stepsOf18(t.openPat, on[4]), on[4], 40))
    val pai = t.percAi
    val ci = t.percChar.coerceIn(0, 3)
    val pst = if (tl.any { bar - it.start >= it.tDrop && it.tDrop > it.tBrk }) t.perc2 else t.perc1
    val isRim = z?.ref?.rim == true
    out.add(
        LaneUi(
            5, 5, t.percKey(), if (pai != null) pai.ja else if (isRim) "リム" else Dsg18.percJa[ci],
            if (pai != null) pai.name else if (isRim) "RIM" else Dsg18.percEn[ci], 1,
            if (ci == 2) noteStr10(41 + (((t.tonic - 5) % 12) + 12) % 12) else "", stepsOf18(pst, on[5]), on[5], 30, pai != null, p.abTag(t.percNum)
        )
    )
    val hai = t.hookAi
    val ht = t.hookTy.coerceIn(0, Hk18.N - 1)
    if (z != null && z.hookMode == 1) {
        val sv = IntArray(16)
        for (pos in z.stab) sv[pos % 16] = 84
        out.add(LaneUi(6, 6, "J0", "ダブ・コード", "DUB CHORD", 1, "", stepsOf18(sv, on[6]), on[6], 20))
    } else if (z == null || z.hookMode == 0) out.add(
        LaneUi(
            6, 6, t.hookKey(), if (hai != null) hai.ja else Hk18.ja[ht], if (hai != null) hai.name else Hk18.en[ht], 1,
            noteStr10(Hk18.rootMidi(t.hook.voice, t.tonic)), stepsOf18(t.hook.vel, on[6]), on[6], 20, hai != null, p.abTag(t.hookNum)
        )
    )
    if (t.atmo >= 0) {
        val ai = t.atmo.coerceIn(0, 1)
        val av = IntArray(16)
        av[0] = 100
        val an = if (z == null) Dsg18.atmoEn[ai] else when (z.atmoType) {
            2 -> "HUM"
            3 -> "STATIC"
            else -> "HUM + STATIC"
        }
        out.add(LaneUi(7, 7, "I$ai", "雰囲気", an, 1, "", stepsOf18(av, on[7]), on[7], 10))
    }
    return out
}

/** 画面に出す状態（ホームの STATUS 行：フックの型・キー/Camelot・BPM・ブロック名） */
fun nowPlaying18(
    seed: Long, mask: Long, p: Plan18, bar: Int, stepPos: Float, playing: Boolean, bands: FloatArray, bpm: Int
): NowPlaying {
    val tl = p.tracksAt(bar)
    val t = if (tl.isEmpty()) (if (p.tracks.isEmpty()) null else p.tracks[p.tracks.size - 1]) else tl[tl.size - 1]
    val tonic = t?.tonic ?: 9
    val note = Theory.noteName(tonic, Theory.useFlats(tonic, true))
    // v20：旋法の名前を出す（例 "A PHRYGIAN"）
    val modeName = if (p.ver >= 20 && t != null) Trk20.of(p, t).modeName else ""
    val key = if (modeName.isNotEmpty()) "$note $modeName" else note + "m"
    val cam = Camelot.code(tonic, true)
    var blk = 0
    var barsLeft = 0
    var hookEn = "-"
    var dens = -1
    var refId = ""
    if (t != null) {
        val rb = bar - t.start
        blk = if (tl.size >= 2) 0 else t.block(rb)
        var nxt = t.len
        val cs = intArrayOf(t.tIntro, t.tHook, t.tG1, t.tBrk, t.tDrop, if (t.tDrop > t.tBrk) t.tDrop + 8 else -1, t.tOut, t.tMix)
        for (c in cs) if (c > rb && c < nxt) nxt = c
        barsLeft = nxt - rb - 1
        if (barsLeft < 0) barsLeft = 0
        hookEn = if (p.ver >= 22) {
            val z = Trk22.of(p, t)
            if (z.ref != null) {
                refId = z.ref.pick.id
                "REF " + z.name
            } else z.name + " BASS"
        } else t.hookEn()
        val g = FloatArray(9)
        var n = 0
        for (x in tl) {
            x.gains(bar - x.start, g, 1f)
            for (i in 0 until 8) if (g[i] > 0.001f) n++
        }
        dens = if (n <= 3) 0 else if (n <= 5) 1 else 2
    }
    val bn = BLOCK_EN[blk]
    return NowPlaying(
        playing = playing,
        title = "$hookEn · $key",
        seed = seed,
        ver = p.ver,
        seg = bar / 8,
        mask = mask,
        trackName = if (t != null) TrackName.of(seed, t.start.toLong()) else "",
        genre = "ミニマルテクノ",
        keyName = "$key $cam",
        bpm = bpm,
        timeSig = "4/4",
        progName = hookEn,
        progAlt = bn,
        generated = true,
        stream = true,
        barsLeft = barsLeft,
        morph = "$hookEn · $cam · $bpm BPM · $bn" + (if (modeName.isNotEmpty()) " · $key" else ""),
        spectrum = bands,
        step = stepPos.toInt().coerceIn(0, 15),
        lanes = lanes18(p, bar),
        aiEvent = p.aiEvent,
        aiEventBar = p.aiEventBar,
        flavW = FloatArray(0),
        dens = dens,
        bpmBand = p.bpmBand(bar),
        bar = bar,
        beatPhase = (stepPos / 4f) - (stepPos / 4f).toInt(),
        reqMode = p.reqMode,
        reqEff = p.effMode,
        refId = refId
    )
}

object Stream18 {
    /** 再生前の表示用（フレーズ seg の頭） */
    fun preview(seed: Long, seg: Int, mask: Long, ver: Int): NowPlaying {
        val p = Plan18(seed, mask, ver)
        p.advanceTo(seg)
        return nowPlaying18(seed, mask, p, seg * 8, 0f, false, FloatArray(24), Math.round(p.bpmAt(seg * 8)))
    }
}

/** 設定の「試し聴き」（v18 の音のデザイン）：W キック・V ランブル・A ベース・E パーカッション・J フック・I 雰囲気 */
object Preview18 {
    fun isKey(k: String): Boolean {
        if (k.length < 2) return false
        val c = k[0]
        return c == 'W' || c == 'V' || c == 'A' || c == 'E' || c == 'J' || c == 'I'
    }

    fun build(key: String, bpm: Int, tonic: Int): Pair<List<E18>, Int>? {
        if (key.length < 2) return null
        val n = key.substring(1).toIntOrNull() ?: return null
        val bs = 240.0 / bpm.coerceIn(60, 200) * Dsp.SRD
        val step = bs / 16.0
        val total = (bs * 2).toInt()
        val out = ArrayList<E18>()
        val bassMidi = 28 + (((tonic - 4) % 12) + 12) % 12
        val bf = Dsp.mtof(bassMidi)
        val tn = ((tonic % 12) + 12) % 12
        fun kicks(d: Int, v: Float) {
            for (b in 0 until 2) for (q in 0 until 4) out.add(E18((bs * b + q * 4 * step).toInt(), E18.KICK, v, 0f, 0f, 0f, 0f, d))
        }
        fun auto(rum: Int, rv: Float, atmo: Int, av: Float, beats: Float) {
            out.add(E18(0, E18.AUTO, bpm.toFloat(), 0.4f, rv, av, beats, (atmo + 1) + 8 * rum, bf))
        }
        if (n >= AiLib.BASE) {
            val ax = AiLib.find(n) ?: return null
            if (ax.isSet || key[0] != 'J' || ax.type != "hook") return null
            val hp = Hk18.fromAi(ax) ?: return null
            hookEvents(out, hp, tn, bs, step, 0)
            auto(0, 0f, -1, 0f, Hk18.delayBeats[hp.delay.coerceIn(0, 2)])
            return Pair(out, total)
        }
        when (key[0]) {
            'W' -> {
                if (n !in Dsg18.kickEn.indices) return null
                kicks(n, 0.9f)
                auto(1, 0.5f, -1, 0f, 0.75f)
            }
            'V' -> {
                if (n !in Dsg18.rumEn.indices) return null
                kicks(2, 0.8f)
                auto(n, Dsg18.rumAmt[n], -1, 0f, 0.75f)
            }
            'A' -> {
                if (n !in Dsg18.bassEn.indices) return null
                kicks(2, 0.7f)
                val pat = Dsg18.bassPat[n]
                for (b in 0 until 2) for (s in 0 until 16) {
                    val c = pat[s]
                    if (c == 0) continue
                    val vv = (if (c >= 100) 1f else if (c >= 70) 0.8f else 0.5f) * 0.95f
                    out.add(E18((bs * b + s * step).toInt(), E18.BASS, vv, bf, Dsg18.bassDec[n], Dsg18.bassDec[n] * 1.6f, 0f, n))
                }
                auto(0, 0.4f, -1, 0f, 0.75f)
            }
            'E' -> {
                if (n !in Dsg18.percEn.indices) return null
                kicks(2, 0.6f)
                val pat = Dsg18.percPats[n][0]
                val tomF = Dsp.mtof(41 + (((tonic - 5) % 12) + 12) % 12)
                val metF = Dsp.mtof(60 + tn)
                for (b in 0 until 2) for (s in 0 until 16) {
                    val c = pat[s]
                    if (c == 0) continue
                    val f = if (n == 2) (if (c >= 100) tomF * 1.4983f else if (c <= 50) tomF * 2f else tomF) else if (n == 3) metF else 0f
                    out.add(E18((bs * b + s * step).toInt(), E18.PERC, (c / 127f) * 1.0f, f, 1f, 0.2f, 1f, n))
                }
                for (b in 0 until 2) for (s in 0 until 16) {
                    val c = Dsg18.hatPats[0][s]
                    if (c > 0) out.add(E18((bs * b + s * step).toInt(), E18.HAT, (c / 127f) * 0.6f, 0f, 1f, 0f, 0f, 0))
                }
                auto(0, 0.3f, -1, 0f, 0.75f)
            }
            'J' -> {
                if (n !in 0 until Hk18.N) return null
                val hp = Hk18.make(Random(0x18F00L + n), n, false)
                hookEvents(out, hp, tn, bs, step, 0)
                auto(0, 0f, -1, 0f, Hk18.delayBeats[hp.delay.coerceIn(0, 2)])
            }
            'I' -> {
                if (n !in Dsg18.atmoEn.indices) return null
                auto(0, 0f, n, 0.1f, 0.75f)
            }
            else -> return null
        }
        return Pair(out, total)
    }

    private fun hookEvents(out: ArrayList<E18>, hp: HookPat, tn: Int, bs: Double, step: Double, pre: Int) {
        for (b in 0 until 2) for (s in 0 until 16) {
            val c = hp.vel[s]
            if (c == 0) continue
            var midi = Hk18.rootMidi(hp.voice, tn) + hp.off[s]
            if (midi > 76) midi -= 12
            out.add(E18((bs * b + s * step).toInt() + pre, E18.HOOK, (c / 127f) * 0.9f, midi.toFloat(), 0.6f, 0.45f, 0.1f, hp.voice))
        }
    }
}
