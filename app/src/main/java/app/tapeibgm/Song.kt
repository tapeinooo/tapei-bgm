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
class Timbre(private val rng: Random, st: Style) {
    private fun r(a: Float, b: Float): Float = a + (b - a) * rng.nextFloat()

    private val br = if (st.bright > 1.2f) 1.2f else st.bright

    val epIndex = r(0.07f, 0.2f) * br
    val epDecay = r(0.9f, 2.4f)
    val epSus = r(0.08f, 0.35f)
    val epModDecay = r(0.12f, 0.5f)
    val epTine = r(0.04f, 0.22f) * br

    val padCut = r(700f, 2000f) * br
    val padDetune = r(6f, 16f)
    val padShape = r(0f, 0.7f)
    val padAtk = r(0.25f, 1.2f)
    val padRel = r(0.8f, 1.8f)
    val padK = r(1.2f, 1.7f)

    val keysCut = r(1100f, 2800f) * br

    val pluckDamp = r(0.9925f, 0.9985f)
    val pluckBright = r(0.25f, 0.85f)

    val organW = floatArrayOf(r(0.4f, 1f), r(0f, 0.4f), 1f, r(0.3f, 0.9f), r(0f, 0.5f), r(0f, 0.4f))

    val bellRatio = floatArrayOf(2f, 3f, 3.5f, 4.2f)[rng.nextInt(4)]
    val bellIdx = r(0.1f, 0.35f)
    val bellDecay = r(0.7f, 2.0f)

    val bassH2 = r(0.2f, 0.7f)
    val bassH3 = r(0f, 0.35f)
    val bassDrive = r(1.0f, 2.2f)
    val synBassCut = r(220f, 600f)

    val kickF0 = r(95f, 170f)
    val kickF1 = r(38f, 52f)
    val kickDecay = r(0.12f, 0.3f)
    val kickClick = r(0.2f, 0.9f)
    val snareF = r(160f, 220f)
    val snareTone = r(0.25f, 0.7f)
    val snareDecay = r(0.07f, 0.16f)
    val hatDecay = r(0.018f, 0.04f)
    val ohatDecay = r(0.1f, 0.22f)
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
    val fill: Boolean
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
        arrayOf("0:R:10", "0:R:6,6:5:L", "0:R:4,4:W:4,8:W:4")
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

/** seed だけで中身がすべて決まる 1 曲ぶんの設計図 */
class SongPlan(val seed: Long) {
    private val rng = Random(seed)

    val genreIdx: Int = ((seed shr 2) and 15L).toInt() % Styles.all.size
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
    val minor: Boolean
    val sections: List<Section>
    val totalBars: Int
    val stepSamples: Double = 60.0 / bpm / 4.0 * Dsp.SRD
    val barSamples: Double = stepSamples * spb
    val totalSamples: Int

    init {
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
        totalSamples = (bar * barSamples).toInt()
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
        /** 乱数から seed を作る（下位 2 ビット＝長さ、次の 4 ビット＝ジャンル） */
        fun makeSeed(rnd: Random, genre: Int, lengthClass: Int): Long {
            return ((rnd.nextLong() ushr 12) shl 8) or (genre.toLong() shl 2) or lengthClass.toLong()
        }

        fun genreOf(seed: Long): Int = ((seed shr 2) and 15L).toInt() % Styles.all.size
    }
}
