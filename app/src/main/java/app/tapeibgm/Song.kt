package app.tapeibgm

import app.tapeibgm.Theory.ResolvedProg
import kotlin.math.roundToInt
import kotlin.random.Random

/** 画面に出すコード 1 個ぶん */
data class ChordUi(
    val symbol: String,
    val degree: String,
    val func: String,
    val nuance: String,
    val bar: Int
)

/** 音色のパラメータ（曲ごとにスタイルの範囲でランダムに決まる） */
class Timbre(private val rng: Random, st: Style, dark: Float = 1f, private val fl: IntArray? = null) {
    private fun r(a: Float, b: Float): Float = a + (b - a) * rng.nextFloat()

    // v5 の音色の個性（fl = [EP, パッド, ベース, ドラムキット] の番号）。fl が null（v1〜v4）なら何も変わらない
    private fun fi(i: Int): Int = fl?.get(i) ?: 0
    private fun m(i: Int, a: Float, b: Float, c: Float): Float =
        if (fl == null) 1f else when (fi(i)) { 1 -> a; 2 -> b; 3 -> c; else -> 1f }
    private fun mk(a: Float, b: Float, c: Float, d: Float): Float =
        if (fl == null) 1f else when (fi(3)) { 0 -> a; 1 -> b; 2 -> c; else -> d }

    private val br = (if (st.bright > 1.2f) 1.2f else st.bright) * dark

    val epIndex = r(0.07f, 0.2f) * br * m(0, 0.9f, 0.55f, 1.5f)
    val epDecay = r(0.9f, 2.4f) * m(0, 0.8f, 1.25f, 0.9f)
    val epSus = r(0.08f, 0.35f) * m(0, 0.8f, 1.1f, 1.5f)
    val epModDecay = r(0.12f, 0.5f) * m(0, 1f, 0.6f, 1.4f)
    val epTine = r(0.04f, 0.22f) * br * m(0, 2.2f, 0.3f, 1.4f)

    val padCut = r(700f, 2000f) * br * m(1, 1.35f, 1.1f, 0.7f)
    val padDetune = r(6f, 16f) * m(1, 1.4f, 0.8f, 0.6f)
    val padShape = r(0f, 0.7f) * m(1, 0.5f, 1.4f, 0.3f)
    val padAtk = r(0.25f, 1.2f) * m(1, 1.6f, 0.5f, 1.3f)
    val padRel = r(0.8f, 1.8f) * m(1, 1.4f, 1f, 1.2f)
    val padK = r(1.2f, 1.7f)

    val keysCut = r(1100f, 2800f) * br

    val pluckDamp = r(0.9925f, 0.9985f)
    val pluckBright = r(0.25f, 0.85f)

    val organW = floatArrayOf(r(0.4f, 1f), r(0f, 0.4f), 1f, r(0.3f, 0.9f), r(0f, 0.5f), r(0f, 0.4f))

    val bellRatio = floatArrayOf(2f, 3f, 3.5f, 4.2f)[rng.nextInt(4)]
    val bellIdx = r(0.1f, 0.35f)
    val bellDecay = r(0.7f, 2.0f)

    val bassH2 = r(0.2f, 0.7f) * m(2, 0.5f, 1.4f, 0.3f)
    val bassH3 = r(0f, 0.35f) * m(2, 0.3f, 1.5f, 0f)
    val bassDrive = r(1.0f, 2.2f) * m(2, 0.8f, 1.3f, 0.7f)
    val synBassCut = r(220f, 600f) * m(2, 0.8f, 1.2f, 0.7f)

    val kickF0 = r(95f, 170f) * mk(0.9f, 1.05f, 0.95f, 0.72f)
    val kickF1 = r(38f, 52f) * mk(1f, 1f, 1f, 0.8f)
    val kickDecay = r(0.12f, 0.3f) * mk(0.9f, 0.85f, 0.8f, 1.7f)
    val kickClick = r(0.2f, 0.9f) * mk(0.6f, 1.2f, 0.3f, 0.3f)
    val snareF = r(160f, 220f) * mk(0.9f, 1.05f, 1.1f, 0.95f)
    val snareTone = r(0.25f, 0.7f) * mk(0.8f, 1.2f, 0.5f, 0.9f)
    val snareDecay = r(0.07f, 0.16f) * mk(1.1f, 0.85f, 1.4f, 1f)
    val hatDecay = r(0.018f, 0.04f) * mk(1.15f, 0.7f, 1.5f, 0.85f)
    val ohatDecay = r(0.1f, 0.22f) * mk(1.1f, 0.8f, 1.3f, 0.9f)
}

/** エフェクトのパラメータ */
class FxParams(rng: Random, st: Style, bpm: Int) {
    val revMix = pickF(st.reverbMix, rng)
    val room = pickF(st.room, rng)
    val revDamp = 0.2f + 0.4f * rng.nextFloat()
    val delayMix = pickF(st.delayMix, rng)
    val delayBeats = floatArrayOf(0.75f, 1f, 0.5f, 1.5f)[rng.nextInt(4)]
    val delayFb = 0.28f + 0.2f * rng.nextFloat()
    val chorusMix = pickF(st.chorusMix, rng)
    val chorusRate = 0.2f + 0.5f * rng.nextFloat()
    val chorusDepth = 2f + 3f * rng.nextFloat()
    val lofiCut = pickF(st.lofiCut, rng)
    val crackle = pickF(st.crackle, rng)
    val crush = rng.nextFloat() < st.crushChance
    val crushBits = 8 + rng.nextInt(4)
    val crushHold = 2 + rng.nextInt(3)
    val sidechain = if (st.sidechain > 0f) st.sidechain * (0.7f + 0.6f * rng.nextFloat()) else 0f
    val delaySamples = ((60.0 / bpm) * delayBeats * Dsp.SRD).toInt()
}

/** v2 で追加した音色のパラメータ（メインの乱数とは別の乱数で作るので、v1 の曲には影響しない） */
class Tm2(rng: Random, st: Style, bpm: Int, dark: Float = 1f) {
    val spread: Float = (12f + 16f * rng.nextFloat()) * (if (dark < 1f) 0.7f else 1f)
    /** スーパーソウのアタック（秒）。v3 の暗い版だけ、やわらかく */
    val sawAtk: Float = if (dark < 1f) 0.07f else 0.012f
    val sawCut: Float = (2200f + 2200f * rng.nextFloat()) * (if (st.bright > 1.2f) 1.2f else st.bright) * dark
    val wobRate: Float = bpm / 60f * floatArrayOf(0.5f, 1f, 2f)[rng.nextInt(3)]
    val wobCents: Float = (6f + 14f * rng.nextFloat()) * st.wobble
    val wobVol: Float = (0.15f + 0.25f * rng.nextFloat()) * st.wobble
}

/** 曲の中の 1 つの部分（イントロ・Aメロ・サビなど） */
class Section(
    val name: String,
    val kind: Int,
    val startBar: Int,
    val bars: Int,
    val rp: ResolvedProg,
    val tonic: Int,
    val flats: Boolean,
    val shift: Int,
    val active: BooleanArray,
    val level: Int,
    val drums: DrumPat,
    val bassPat: String,
    val bassAlt: String,
    val compKind: Int,
    val rhythm: String,
    val arpRate: Int,
    val brightness: Float,
    val dropBar: Int,
    val fill: Boolean,
    // ---- v2 で追加（v1 の曲では既定値のまま） ----
    /** 0=ふつう 1=ドラムだけ 2=ビルドアップ 3=ドロップ 4=ブレイクダウン */
    val mode: Int = 0,
    /** 16 分のゲート（トランスゲート）。null ならなし */
    val gate: String? = null,
    /** ドラムだけの部分で、やわらかい低音の一発とライザーを足すか */
    val soft: Boolean = false,
    /** ミニマルで、何回目のくり返しか（足し算で増えていく量） */
    val phase: Int = 0
) {
    val ui: List<ChordUi> = rp.slots.map { ChordUi(it.chord.symbol(flats), it.degree, it.func, it.nuance, it.bar) }
    val progLine: String = chordLine(ui)
}

/** 「FM7 → E7 → Am7 → Gm7 - C7」のように、小節の区切りは →、同じ小節の中は - でつなぐ */
fun chordLine(ui: List<ChordUi>): String {
    val sb = StringBuilder()
    for (i in ui.indices) {
        if (i > 0) sb.append(if (ui[i].bar == ui[i - 1].bar) " - " else " → ")
        sb.append(ui[i].symbol)
    }
    return sb.toString()
}

object BassPats {
    val pats: Array<Array<String>> = arrayOf(
        arrayOf("0:R:L", "0:R:10,12:5:L"),
        arrayOf("0:R:6,8:5:6", "0:R:4,6:R:2,8:5:4,12:8:4", "0:R:7,8:R:3,12:5:L"),
        arrayOf("0:R:3,3:R:2,6:8:2,8:R:3,11:R:2,14:5:2", "0:R:2,4:8:2,6:R:2,10:R:2,12:5:2,14:A:2", "0:R:5,6:R:2,10:8:2,12:R:3"),
        arrayOf("0:R:4,4:W:4,8:W:4,12:A:4", "0:R:4,4:W:4,8:5:4,12:A:4"),
        arrayOf("0:R:6,6:5:4,8:R:6,14:5:2", "0:R:6,6:5:4,10:R:2,12:5:4"),
        arrayOf("2:R:2,6:R:2,10:R:2,14:R:2", "2:R:3,6:R:2,10:R:3,14:R:2", "1:R:2,3:R:1,6:R:2,10:R:2,14:R:2"),
        arrayOf("0:R:L", "0:R:12,14:R:2", "0:R:8,10:R:L"),
        arrayOf("0:R:10", "0:R:6,6:5:L", "0:R:4,4:W:4,8:W:4"),
        // ---- v2 で追加（8 以降）----
        // 8: 8 分音符のオクターブベース（シンセウェイヴ）
        arrayOf(
            "0:R:2,2:8:2,4:R:2,6:8:2,8:R:2,10:8:2,12:R:2,14:8:2",
            "0:R:2,2:8:2,4:R:2,6:8:2,8:R:2,10:8:2,12:R:2,14:5:2"
        ),
        // 9: ローリングベース（トランス）：キックの裏の 3 連打
        arrayOf(
            "1:R:1,2:R:1,3:R:1,5:R:1,6:R:1,7:R:1,9:R:1,10:R:1,11:R:1,13:R:1,14:R:1,15:R:1",
            "1:R:1,2:R:1,3:R:1,5:R:1,6:R:1,7:R:1,9:R:1,10:R:1,11:R:1,13:R:1,14:R:1,15:8:1"
        ),
        // 10: ガラージのサブベース（はねる）
        arrayOf(
            "0:R:3,6:R:2,8:5:3,11:R:2",
            "0:R:4,5:R:2,10:R:3,13:5:2",
            "0:R:2,3:R:2,8:R:4,12:5:2"
        )
    )
}

object Titles {
    private val A = listOf(
        "夜の", "雨上がりの", "朝焼けの", "真夏の", "午後の", "深夜の", "日曜の", "春風の", "冬の", "ぬるい", "遠い",
        "静かな", "まどろみの", "港の", "窓辺の", "ひとりの", "うす曇りの", "銀色の", "放課後の", "終わらない"
    )
    private val B = listOf(
        "高架下", "スープ", "コインランドリー", "ベランダ", "海岸線", "自販機", "終電", "喫茶店", "月明かり",
        "路面電車", "プール", "屋上", "ネオン", "図書館", "ラジオ", "散歩道", "青いソファ", "カーテン", "エレベーター", "バス停"
    )
    private val C = listOf("ネオンと雨", "夕立ちのあとで", "ゆれる車窓", "ぬるい風", "夜更けのコーヒー", "なにもない日曜", "窓の外の海", "ポケットの音楽")

    fun make(rng: Random): String {
        return if (rng.nextInt(5) == 0) C[rng.nextInt(C.size)] else A[rng.nextInt(A.size)] + B[rng.nextInt(B.size)]
    }
}

/**
 * seed だけで中身がすべて決まる 1 曲ぶんの設計図。
 * ver は「曲の作り方の版」。ver=1 は最初の版（お気に入りを同じ曲で鳴らすため、乱数の引き方も含めて絶対に変えない）。
 * 曲の中身が変わる変更をするときは ver を増やして、新しい分岐として足すこと。
 */
class SongPlan(val seed: Long, val ver: Int = 1) {
    private val rng = Random(seed)

    // ※ここから buildV1 までの乱数の引き方は v1 と v2 で共通。順番を変えると v1 の曲が変わる。
    val genreIdx: Int = if (ver <= 1) {
        ((seed shr 2) and 15L).toInt() % Styles.V1_COUNT
    } else {
        ((seed shr 2) and 31L).toInt() % Styles.all.size
    }
    val style: Style = Styles.all[genreIdx]
    private val lengthClass: Int = ((seed and 3L).toInt()).let { if (it > 2) 1 else it }
    val waltz: Boolean = style.waltz
    val spb: Int = if (waltz) 12 else 16
    val beatsPerBar: Int = if (waltz) 3 else 4
    val bpm: Int = style.bpm.first + rng.nextInt(style.bpm.last - style.bpm.first + 1)
    val swing: Float = pickF(style.swing, rng)
    val title: String = Titles.make(rng)

    val tm = Timbre(rng, style)
    val fx = FxParams(rng, style, bpm)

    val keysPatch: Int = style.keys[rng.nextInt(style.keys.size)]
    val padPatch: Int = style.pad[rng.nextInt(style.pad.size)]
    val arpPatch: Int = style.arp[rng.nextInt(style.arp.size)]
    val sparkPatch: Int = style.spark[rng.nextInt(style.spark.size)]
    val bassPatch: Int = style.bassVoice[rng.nextInt(style.bassVoice.size)]
    val bassKind: Int = style.bass[rng.nextInt(style.bass.size)]
    val rootless: Boolean = rng.nextFloat() < style.rootless
    val gate: Float = pickF(style.gate, rng)
    val keysPan: Float = (rng.nextFloat() - 0.5f) * 0.3f
    val compMain: Int = style.comp[rng.nextInt(style.comp.size)]

    private val hasDrums: Boolean = rng.nextFloat() >= style.drumless
    private val hasPad: Boolean = rng.nextFloat() < style.padChance
    private val hasArp: Boolean = rng.nextFloat() < style.arpChance
    private val hasSpark: Boolean = rng.nextFloat() < style.sparkChance
    private val drumSel: IntArray = Styles.pickSel(rng)

    val tonic: Int = rng.nextInt(12)

    // ---- v2 用（メインの乱数 rng とは別の流れ） ----
    private val drng = Random(seed xor 0x2F6E2B1A5L)
    val tm2 = Tm2(Random(seed xor 0x5A17C0DEL), style, bpm)

    /** ドラムだけの短い曲（ビートのインタールード）か */
    val drumTrack: Boolean = ver >= 2 && !waltz && style.drumless < 0.4f && style.drumsOnlyChance > 0.05f &&
        Random(seed xor 0x7B3D9F1L).nextFloat() < 0.09f

    var minor: Boolean = false
        private set
    var sections: List<Section> = emptyList()
        private set
    var totalBars: Int = 0
        private set
    val stepSamples: Double = 60.0 / bpm / 4.0 * Dsp.SRD
    val barSamples: Double = stepSamples * spb
    var totalSamples: Int = 0
        private set

    init {
        if (ver <= 1) buildV1() else buildV2()
        totalSamples = (totalBars * barSamples).toInt()
    }

    // ================================================================
    // v1：最初の版。乱数の引き方・順番を一切変えないこと
    // ================================================================
    private fun buildV1() {
        val minorPref = rng.nextFloat() < style.minorChance
        val pool = Progressions.pool(style.id, minorPref, waltz)
        val pA: Prog = if (rng.nextFloat() < 0.18f) {
            Generator.generate(Random(rng.nextLong()), minorPref, style.id, rng.nextBoolean())
        } else {
            pool[rng.nextInt(pool.size)]
        }
        minor = pA.minor
        val pool2 = Progressions.pool(style.id, minor, waltz).filter { it.id != pA.id && it.minor == minor }
        fun other(): Prog {
            return if (pool2.isEmpty() || rng.nextFloat() < 0.22f) {
                Generator.generate(Random(rng.nextLong()), minor, style.id, rng.nextBoolean())
            } else {
                pool2[rng.nextInt(pool2.size)]
            }
        }
        val pB: Prog = other()
        val pC: Prog = if (rng.nextFloat() < 0.35f) pA else other()

        val templates = arrayOf(
            intArrayOf(0, 1, 2, 3, 4, 1, 3, 3, 5),
            intArrayOf(0, 1, 2, 3, 1, 2, 3, 5),
            intArrayOf(0, 1, 1, 3, 4, 3, 5),
            intArrayOf(0, 1, 3, 4, 1, 3, 3, 5)
        )
        val tpl = templates[rng.nextInt(templates.size)]
        val baseBars = intArrayOf(4, 8, 8, 8, 4, 4)
        var sumBase = 0
        for (k in tpl) sumBase += baseBars[k]
        val targetSec = floatArrayOf(150f, 210f, 270f)[lengthClass] * (0.9f + 0.2f * rng.nextFloat())
        val barSec = beatsPerBar * 60f / bpm
        val target = targetSec / barSec
        val sc = target / sumBase

        val names = arrayOf("イントロ", "Aメロ", "Bメロ", "サビ", "間奏", "アウトロ")
        val lastChorus = tpl.indexOfLast { it == 3 }
        val chorusCount = tpl.count { it == 3 }
        val modulate = chorusCount >= 2 && rng.nextFloat() < 0.3f
        val modShift = if (rng.nextBoolean()) 1 else 2
        val interludeProg = if (rng.nextBoolean()) pA else pB

        val list = ArrayList<Section>()
        var bar = 0
        for (idx in tpl.indices) {
            val kind = tpl[idx]
            val prog: Prog = when (kind) {
                0, 1, 5 -> pA
                2 -> pB
                3 -> pC
                else -> interludeProg
            }
            val shift = if (modulate && idx == lastChorus) modShift else 0
            val sTonic = (tonic + shift) % 12
            val rp = Theory.resolve(prog, sTonic, spb)
            val l = if (rp.bars < 4) 4 else rp.bars
            var b = (baseBars[kind] * sc).roundToInt()
            if (kind == 0 || kind == 4 || kind == 5) {
                b = if (b <= 4) 4 else 8
            } else {
                b = ((b + l / 2) / l) * l
                if (b < l) b = l
                if (b > 32) b = 32
            }
            val level = intArrayOf(0, 1, 1, 2, 1, 0)[kind]
            val act = when (kind) {
                0 -> booleanArrayOf(hasDrums && rng.nextFloat() < 0.35f, rng.nextFloat() < 0.4f, true, hasPad, hasArp && rng.nextBoolean(), false)
                1 -> booleanArrayOf(hasDrums, true, true, hasPad && rng.nextFloat() < 0.6f, hasArp && rng.nextFloat() < 0.4f, false)
                2 -> booleanArrayOf(hasDrums, true, true, hasPad, hasArp, hasSpark && rng.nextFloat() < 0.4f)
                3 -> booleanArrayOf(hasDrums, true, true, hasPad, hasArp, hasSpark)
                4 -> booleanArrayOf(hasDrums && rng.nextFloat() < 0.6f, rng.nextFloat() < 0.6f, true, hasPad, hasArp, hasSpark)
                else -> booleanArrayOf(false, rng.nextFloat() < 0.5f, true, hasPad, false, hasSpark)
            }
            val ck = if (rng.nextFloat() < 0.7f) compMain else style.comp[rng.nextInt(style.comp.size)]
            val bp = BassPats.pats[if (waltz) BassK.WALTZ else bassKind]
            val p1 = bp[rng.nextInt(bp.size)]
            val p2 = bp[rng.nextInt(bp.size)]
            val rhy = style.rhythms[rng.nextInt(style.rhythms.size)]
            val arpRate = if (style.id == "ambient") 4 else intArrayOf(2, 2, 1, 4)[rng.nextInt(4)]
            val bright = floatArrayOf(0.55f, 0.8f, 0.85f, 1.0f, 0.9f, 0.5f)[kind]
            val dropBar = if (act[0] && level >= 1 && b >= 8 && rng.nextFloat() < 0.22f) b - 2 else -1
            val fill = level >= 1 && rng.nextFloat() < 0.6f
            val dp = Styles.makeDrums(style, drumSel, level, rng, spb)
            list.add(
                Section(
                    names[kind], kind, bar, b, rp, sTonic, Theory.useFlats(sTonic, minor), shift, act, level, dp,
                    p1, p2, ck, rhy, arpRate, bright, dropBar, fill
                )
            )
            bar += b
        }
        sections = list
        totalBars = bar
    }

    // ================================================================
    // v2：新ジャンル・ドラムだけ・たくさんの進行
    // ================================================================
    private fun buildV2() {
        val minorPref = rng.nextFloat() < style.minorChance
        val pool = Progressions.pool(style.id, minorPref, waltz, 2)
        val pA: Prog = if (rng.nextFloat() < 0.28f) {
            Generator.generate2(Random(rng.nextLong()), minorPref, style.id, rng.nextBoolean())
        } else {
            pool[rng.nextInt(pool.size)]
        }
        minor = pA.minor
        val pool2 = Progressions.pool(style.id, minor, waltz, 2).filter { it.id != pA.id && it.minor == minor }
        fun other(): Prog {
            return if (pool2.isEmpty() || rng.nextFloat() < 0.25f) {
                Generator.generate2(Random(rng.nextLong()), minor, style.id, rng.nextBoolean())
            } else {
                pool2[rng.nextInt(pool2.size)]
            }
        }
        val pB: Prog = other()
        val pC: Prog = if (rng.nextFloat() < 0.35f) pA else other()
        val barSec = beatsPerBar * 60f / bpm

        if (drumTrack) {
            buildDrumTrack(pA, barSec)
            return
        }

        // 構成（kind: 0 イントロ 1 A 2 B 3 サビ 4 間奏 5 アウトロ 6 ドラムだけ 7 ビルドアップ 8 ドロップ 9 ブレイクダウン 10 ループ）
        var tpl: IntArray = when (style.struct) {
            1 -> if (rng.nextBoolean()) intArrayOf(0, 1, 7, 8, 9, 7, 8, 5) else intArrayOf(0, 1, 2, 7, 8, 9, 7, 8, 5)
            2 -> intArrayOf(0, 10, 10, 10, 9, 10, 10, 5)
            3 -> if (rng.nextBoolean()) intArrayOf(0, 1, 7, 8, 9, 9, 7, 8, 5) else intArrayOf(0, 1, 2, 9, 7, 8, 9, 7, 8, 5)
            4 -> intArrayOf(0, 10, 10, 10, 10, 10, 5)
            5 -> if (rng.nextBoolean()) intArrayOf(0, 7, 8, 2, 7, 8, 5) else intArrayOf(0, 1, 7, 8, 9, 7, 8, 5)
            else -> arrayOf(
                intArrayOf(0, 1, 2, 3, 4, 1, 3, 3, 5),
                intArrayOf(0, 1, 2, 3, 1, 2, 3, 5),
                intArrayOf(0, 1, 1, 3, 4, 3, 5),
                intArrayOf(0, 1, 3, 4, 1, 3, 3, 5)
            )[rng.nextInt(4)]
        }

        // ドラムだけの部分を入れるか（0=なし 1=ドラムのイントロ 2=曲の途中 3=ドラムで終わる）
        var breakType = 0
        if (hasDrums && style.drumsOnlyChance > 0f && drng.nextFloat() < style.drumsOnlyChance) {
            val r = drng.nextFloat()
            breakType = if (r < 0.4f) 1 else if (r < 0.75f) 2 else 3
            if (style.struct == 4) breakType = 1
        }
        if (breakType == 2) {
            var at = tpl.indexOfLast { it == 3 || it == 8 }
            if (at < 0) at = tpl.size / 2
            if (at > 0 && tpl[at - 1] == 7) at -= 1
            if (at < 1) at = 1
            val l2 = ArrayList<Int>()
            for (i in tpl.indices) {
                if (i == at) l2.add(6)
                l2.add(tpl[i])
            }
            tpl = l2.toIntArray()
        }

        val baseBars = intArrayOf(4, 8, 8, 8, 4, 4, 4, 8, 16, 8, 8)
        var sumBase = 0
        for (k in tpl) sumBase += baseBars[k]
        val targetSec = floatArrayOf(150f, 210f, 270f)[lengthClass] * (0.9f + 0.2f * rng.nextFloat())
        val sc = targetSec / barSec / sumBase

        val names = arrayOf("イントロ", "Aメロ", "Bメロ", "サビ", "間奏", "アウトロ", "ドラムだけ", "ビルドアップ", "ドロップ", "ブレイクダウン", "ループ")
        val lastBig = tpl.indexOfLast { it == 3 || it == 8 }
        val bigCount = tpl.count { it == 3 || it == 8 }
        val modulate = (style.struct == 0 || style.struct == 1) && bigCount >= 2 && rng.nextFloat() < 0.3f
        val modShift = if (rng.nextBoolean()) 1 else 2
        val interludeProg = if (rng.nextBoolean()) pA else pB
        val bp = BassPats.pats[if (waltz) BassK.WALTZ else bassKind]
        val bpPick1 = bp[rng.nextInt(bp.size)]
        val bpPick2 = bp[rng.nextInt(bp.size)]

        val list = ArrayList<Section>()
        var bar = 0
        var loopIdx = 0
        for (idx in tpl.indices) {
            val kind = tpl[idx]
            val nextKind = if (idx + 1 < tpl.size) tpl[idx + 1] else -1
            val prog: Prog = when (kind) {
                0, 1, 5, 6 -> pA
                2, 9 -> pB
                3, 8 -> pC
                7 -> if (nextKind == 8 || nextKind == 3) pC else pA
                10 -> if (style.struct == 4 && loopIdx % 2 == 1) pB else pA
                else -> interludeProg
            }
            val shift = if (modulate && idx == lastBig) modShift else 0
            val sTonic = (tonic + shift) % 12
            val rp = Theory.resolve(prog, sTonic, spb)
            val l = if (rp.bars < 4) 4 else rp.bars
            var b = (baseBars[kind] * sc).roundToInt()
            when (kind) {
                0, 4, 5 -> b = if (b <= 4) 4 else 8
                6 -> b = if (drng.nextBoolean()) 4 else 8
                7 -> b = if (sc < 0.75f) 4 else 8
                else -> {
                    b = ((b + l / 2) / l) * l
                    if (b < l) b = l
                    if (b > 32) b = 32
                }
            }
            if (kind == 8 && b < 8) b = 8

            val li = if (kind == 10) loopIdx else 0
            if (kind == 10) loopIdx++

            // ドラムだけにする部分（イントロ／アウトロ）
            val dOnly = kind == 6 || (breakType == 1 && idx == 0) || (breakType == 3 && idx == tpl.size - 1)

            val level = when (kind) {
                0 -> 0
                1, 2, 4, 6, 7 -> 1
                3, 8 -> 2
                5, 9 -> 0
                else -> if (li >= 2) 2 else 1
            }
            val act: BooleanArray = if (dOnly) {
                booleanArrayOf(true, false, false, false, false, false)
            } else when (kind) {
                0 -> booleanArrayOf(hasDrums && rng.nextFloat() < 0.35f, rng.nextFloat() < 0.4f, true, hasPad, hasArp && rng.nextBoolean(), false)
                1 -> booleanArrayOf(hasDrums, true, true, hasPad && rng.nextFloat() < 0.6f, hasArp && rng.nextFloat() < 0.4f, false)
                2 -> booleanArrayOf(hasDrums, true, true, hasPad, hasArp, hasSpark && rng.nextFloat() < 0.4f)
                3 -> booleanArrayOf(hasDrums, true, true, hasPad, hasArp, hasSpark)
                4 -> booleanArrayOf(hasDrums && rng.nextFloat() < 0.6f, rng.nextFloat() < 0.6f, true, hasPad, hasArp, hasSpark)
                7 -> booleanArrayOf(hasDrums, rng.nextFloat() < 0.3f, true, hasPad, hasArp && rng.nextFloat() < 0.5f, false)
                8 -> booleanArrayOf(hasDrums, true, true, hasPad && rng.nextFloat() < 0.5f, hasArp, hasSpark)
                9 -> booleanArrayOf(false, false, rng.nextFloat() < 0.35f, true, hasArp && rng.nextFloat() < 0.5f, hasSpark)
                10 -> if (style.struct == 4) {
                    booleanArrayOf(hasDrums && li >= 1, li >= 2, true, hasPad && li >= 1, hasArp && li >= 1, hasSpark && li >= 3)
                } else {
                    booleanArrayOf(hasDrums, true, true, hasPad && li >= 2, hasArp && li >= 1, hasSpark && li >= 3)
                }
                else -> booleanArrayOf(false, rng.nextFloat() < 0.5f, true, hasPad, false, hasSpark)
            }
            val ck = if (rng.nextFloat() < 0.7f) compMain else style.comp[rng.nextInt(style.comp.size)]
            val rhy = style.rhythms[rng.nextInt(style.rhythms.size)]
            val arpRate = when {
                style.id == "ambient" -> 4
                style.struct == 4 -> if (drng.nextFloat() < 0.7f) 1 else 2
                style.struct == 3 -> intArrayOf(1, 1, 2, 1)[rng.nextInt(4)]
                else -> intArrayOf(2, 2, 1, 4)[rng.nextInt(4)]
            }
            var bright = floatArrayOf(0.55f, 0.8f, 0.85f, 1.0f, 0.9f, 0.5f, 0.9f, 0.9f, 1.05f, 0.45f, 0.8f)[kind]
            if (kind == 10) bright = minOf(1.0f, 0.65f + 0.1f * li)
            val dropBar = if (!dOnly && kind <= 4 && act[0] && level >= 1 && b >= 8 && rng.nextFloat() < 0.22f) b - 2 else -1
            val fill = level >= 1 && rng.nextFloat() < 0.6f
            val dp = Styles.makeDrums(style, drumSel, if (dOnly && level < 1) 1 else level, rng, spb)
            val mode = if (dOnly) 1 else when (kind) {
                7 -> 2
                8 -> 3
                9 -> 4
                else -> 0
            }
            val gp: String? = if (style.gatePat.isNotEmpty() && !dOnly &&
                (kind == 9 || kind == 7 || (kind == 1 && drng.nextBoolean()))
            ) style.gatePat[rng.nextInt(style.gatePat.size)] else null
            val gateArp = if (gp != null) act.copyOf().also { it[4] = false } else act
            val nm = if (dOnly && kind != 6) names[kind] + "（ドラムだけ）" else names[kind]
            list.add(
                Section(
                    nm, kind, bar, b, rp, sTonic, Theory.useFlats(sTonic, minor), shift, gateArp, level, dp,
                    bpPick1, bpPick2, ck, rhy, arpRate, bright, dropBar, fill,
                    mode, gp, dOnly && style.electronic, li
                )
            )
            bar += b
        }
        sections = list
        totalBars = bar
    }

    /** ドラムだけの短い曲：パターンやフィルターを変えながら 45〜90 秒くらい続く */
    private fun buildDrumTrack(pA: Prog, barSec: Float) {
        val targetSec = 45f + 45f * drng.nextFloat()
        var bars = ((targetSec / barSec) / 4f).roundToInt() * 4
        if (bars < 16) bars = 16
        val list = ArrayList<Section>()
        val sel = drumSel.copyOf()
        val levelCycle = intArrayOf(0, 1, 2, 1, 2, 2, 1, 0)
        val brightCycle = floatArrayOf(0.5f, 0.8f, 1.0f, 0.65f, 1.05f, 0.9f, 0.7f, 0.5f)
        val bp = BassPats.pats[if (waltz) BassK.WALTZ else bassKind]
        var bar = 0
        var k = 0
        while (bar < bars) {
            var b = if (drng.nextBoolean()) 8 else 4
            if (bar + b > bars) b = bars - bar
            if (b <= 0) break
            val level = levelCycle[k % levelCycle.size]
            if (k > 0) {
                // 楽器ごとに、ときどきパターンを入れ替える
                for (inst in 0 until Dr.COUNT) if (drng.nextFloat() < 0.35f) sel[inst] = drng.nextInt(1000)
            }
            val dp = Styles.makeDrums(style, sel, level, drng, spb)
            val rp = Theory.resolve(pA, tonic, spb)
            list.add(
                Section(
                    "ドラムだけ", 11, bar, b, rp, tonic, Theory.useFlats(tonic, pA.minor), 0,
                    booleanArrayOf(true, false, false, false, false, false), level, dp,
                    bp[0], bp[0], compMain, style.rhythms[0], 2, brightCycle[k % brightCycle.size],
                    if (level >= 1 && b >= 8 && drng.nextFloat() < 0.3f) b - 2 else -1,
                    true, 1, null, style.electronic && drng.nextFloat() < 0.5f, 0
                )
            )
            bar += b
            k++
        }
        minor = pA.minor
        sections = list
        totalBars = bar
    }

    fun barStart(bar: Int): Int = (bar * barSamples).toInt()

    fun sectionIndexOfBar(bar: Int): Int {
        for (i in sections.indices) {
            val s = sections[i]
            if (bar < s.startBar + s.bars) return i
        }
        return sections.size - 1
    }

    fun keyName(sec: Section): String {
        val t = Theory.noteName(sec.tonic, sec.flats)
        return if (minor) {
            "Key: ${t}m / ${Theory.noteName(sec.tonic + 3, sec.flats)}"
        } else {
            "Key: $t / ${Theory.noteName(sec.tonic + 9, sec.flats)}m"
        }
    }

    companion object {
        /** いま新しく流す版。16 は v15 の上に、ミニマルテクノを主役に戻した版（グルーヴはいつもあり、ミニマル・ミュージックの技法をテクノの編曲として使う。10 のテクノのレシピ。v15 のレシピはインタールード。Minimal16.kt）。 */
        /** いま新しく流す版。15 は v14 に、ミニマル・ミュージックの技法（Glass の和音ループ・Riley「In C」のモジュール・Reich のパルスとスウェル・複数の時間の長さで変える）と 12 のレシピ・主旋律を足した流れ（Minimal15.kt と Stream10.kt などの v15 の分岐だけ。ver≤14 の再生は変えない）。14 は v13 を「プロセス型ミニマル」にした流れ（区間ごとに 1 つの短いセルと 1 つの聞こえる過程・和音の輪。Minimal14.kt と Stream10.kt などの v14 の分岐だけ。ver≤13 の再生は変えない）。13 は v12 に AI のネタ帳（好みの分析・新しい素材の創造）を足した流れ（Stream10.kt などの v13 の分岐だけ。ver≤12 の再生は変えない）。12 は v11 に重低音（サブキック・ランブル・サブベース・ドローン・低音の強さ・低域の倍音）を足した流れ（Stream10.kt の v12 の分岐）。11 は v10 に DJ へのリクエスト（おまかせ・集中・ノリ・チル・ディープ・おやすみ）・つまみ・AI へのひとことを足した流れ（Request.kt。Stream10.kt の v11 の分岐）。10 は v9 に好みの学習・AI のDJ・ネタ・すかすかの場面を足した流れ（Stream10.kt / Stream10Renderer.kt / Learn.kt / AiDj.kt）。9 は v8 を大きく変化させたミニマルテクノの流れ（Stream9.kt / Stream9Renderer.kt。たくさんの層の設計・味・大きな出来事）。8 はミニマルテクノ専門の、区切りのない 1 本の流れ（層ごとにゆっくり入れ替わる。Stream8.kt / Stream8Renderer.kt）。7 は DJ のセットのように、シンプルなループ（トラック）をカメロットで相性のよいキーへ、ブレンドなどでつなぐ（Stream7.kt / Stream7Renderer.kt）。6 は場面（シーン）の流れ：ジャンルごとに音の質感を変え、コントラストのあるジャンルへ 7 種類のつなぎで移る（Scene6.kt / Stream6.kt / Styles6.kt）。5 は v4 の calm 制約のまま、1/f ゆらぎ・フレーズ構造・エネルギーの波・確率つきの和声などで変化を増やした版（Stream5.kt）。4 はおだやかな BGM 版の流れ、3 は終わりのない流れ（Stream.kt / StreamRenderer.kt）で、SongPlan は使わない。SongPlan は ver 1・2 の曲専用 */
        /** 17 は v16 の上に、音の中身と雰囲気を暗くした「ダーク・ミニマル・テクノ」の版（暗い和音の質・低い音域・暗い音色・新しい 4 つのレシピ。Minimal17.kt と Stream10.kt などの v17 の分岐だけ。ver≤16 の再生は変えない）。 */
        /** 18 は「まとまりのあるダーク・ミニマル・テクノのトラック」を DJ のセットのようにつなぐ版（Minimal18.kt / Stream18Renderer.kt。ver≤17 の再生は変えない）。 */
        /** 19 は v18 に「4 小節ごとに飾りを足す・引く・変える」小さな編曲を足した版（Micro19.kt と Gen18 の ver>=19 の分岐だけ。ver≤18 の再生は変えない）。 */
        /** 20 は v19 を音楽理論で作り直した版（旋法・ユークリッドのリズム・解決する旋律・音階の和音・起伏のある構成・キーに合わせたキックとディレイ。Theory20.kt と ver>=20 の分岐だけ。ver≤19 の再生は変えない）。 */
        /** 21 は v20 の耳に刺さる「キンキン」をおさえた版（合いの手を低くやわらかく・METAL PING とライドとメタルを暗く・高域のおさえ。ver>=21 の分岐だけ。ver≤20 の再生は変えない）。 */
        /** 22 は深いミニマル／ディープテック寄り（主役はうねる 3 音のベースライン・丸いキック・ランブルは控えめ・スウィング・123〜126BPM・1 曲約 4 分半。Deep22.kt と ver>=22 の分岐だけ。ver≤21 の再生は変えない）。 */
        /** 23 は v22 のミックスと編曲の立て直し（キックを下げてベースを前に・上ものを聞こえる大きさと左右の広がりに・ブレイクの落ち込みを小さく・4／8 小節ごとの出し入れ。Mix23.kt と ver>=23 の分岐だけ。ver≤22 の再生は変えない）。 */
        /** 24 は参考曲の型（覚えた型・内蔵の型）を、設定の割合でトラックの作りに使う版（型を使わないトラックは v23 と同じ作り） */
        /** 25 は参考曲の型を、ムードに合う「激しさ」で選ぶ版（落ち着いたムードは激しい型を外し、テンポと 16 分をおさえる。👎 の型はまれに。Ref25.kt） */
        const val CURRENT_VER = 25

        /** 乱数から seed を作る（下位 2 ビット＝長さ、次の 5 ビット＝ジャンル） */
        fun makeSeed(rnd: Random, genre: Int, lengthClass: Int): Long {
            return ((rnd.nextLong() ushr 12) shl 8) or (genre.toLong() shl 2) or lengthClass.toLong()
        }

        fun genreOf(seed: Long, ver: Int): Int =
            if (ver <= 1) ((seed shr 2) and 15L).toInt() % Styles.V1_COUNT
            else ((seed shr 2) and 31L).toInt() % Styles.all.size
    }
}
