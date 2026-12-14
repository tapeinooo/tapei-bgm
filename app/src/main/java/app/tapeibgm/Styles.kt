package app.tapeibgm

import kotlin.random.Random

/** 音色の番号 */
object Patch {
    const val EP = 0
    const val PAD = 1
    const val SYNKEYS = 2
    const val PLUCK = 3
    const val ORGAN = 4
    const val BELL = 5
    const val SUBBASS = 6
    const val SYNBASS = 7
    // v2 で追加
    const val SUPERSAW = 8
    const val MALLET = 9
    // v7 で追加（立ち上がりのはっきりした鍵盤・ギター・ベース。v1〜v6 では使わない）
    const val RHODES = 10
    const val WURLI = 11
    const val FELT = 12
    const val NYLON = 13
    const val MUTED = 14
    const val DRAWORGAN = 15
    const val ROUNDBASS = 16
    const val FINGERBASS = 17
    const val SOFTSUB = 18
    const val SOFTPAD = 19
}

/** ドラムの種類の番号 */
object Dr {
    const val KICK = 0
    const val SNARE = 1
    const val CLAP = 2
    const val HAT = 3
    const val OHAT = 4
    const val RIM = 5
    const val SHAKER = 6
    const val BRUSH = 7
    const val COUNT = 8 // 変えてはいけない（v1 の乱数の引き方に関わる）
    const val RISER = 8 // v2：ノイズのライザー（COUNT には入れない）
}

/** コンプ（和音）の弾き方 */
object Comp {
    const val SUSTAIN = 0
    const val STAB = 1
    const val ARP_UP = 2
    const val ARP_DOWN = 3
    const val ARP_RND = 4
    const val MINIMAL = 5 // v2：ミニマル・ミュージックの繰り返しセル
}

/** ベースの弾き方 */
object BassK {
    const val SUSTAIN = 0
    const val ROOTFIFTH = 1
    const val SYNC = 2
    const val WALK = 3
    const val BOSSA = 4
    const val HOUSE = 5
    const val SUBLONG = 6
    const val WALTZ = 7
    // v2 で追加
    const val OCT8 = 8
    const val ROLLING = 9
    const val GARAGE = 10
}

typealias FR = ClosedFloatingPointRange<Float>

fun pickF(r: FR, rng: Random): Float = r.start + (r.endInclusive - r.start) * rng.nextFloat()

/** ジャンル（スタイル）の設定。ドラムは 16 ステップ（3拍子は 12）の文字列： X=強 x=中 o=弱 g=ごく弱 .=なし */
class Style(
    val id: String,
    val ja: String,
    val uses: String,
    val bpm: IntRange,
    val swing: FR,
    val minorChance: Float,
    val waltz: Boolean = false,
    val drumless: Float = 0f,
    val kick: Array<String> = emptyArray(),
    val snare: Array<String> = emptyArray(),
    val clap: Array<String> = emptyArray(),
    val hat: Array<String> = emptyArray(),
    val ohat: Array<String> = emptyArray(),
    val rim: Array<String> = emptyArray(),
    val shaker: Array<String> = emptyArray(),
    val brush: Array<String> = emptyArray(),
    val ghost: Float = 0.15f,
    val clapLevel: Int = 1,
    val bass: IntArray,
    val comp: IntArray,
    val rhythms: Array<String>,
    val keys: IntArray,
    val pad: IntArray,
    val arp: IntArray,
    val spark: IntArray,
    val bassVoice: IntArray,
    val rootless: Float,
    val tension: Float,
    val padChance: Float,
    val arpChance: Float,
    val sparkChance: Float,
    val reverbMix: FR,
    val room: FR,
    val delayMix: FR,
    val chorusMix: FR,
    val lofiCut: FR,
    val crackle: FR,
    val crushChance: Float,
    val sidechain: Float,
    val bright: Float,
    val gate: FR,
    val drumGain: Float = 1f,
    // ---- v2 で使う設定（v1 の曲では読まれない） ----
    val struct: Int = 0, // 0=ふつう 1=EDM 2=ミニマルテクノ 3=トランス 4=ミニマル・ミュージック 5=フューチャーベース
    val drumsOnlyChance: Float = 0.3f,
    val electronic: Boolean = false,
    val gatedSnare: Boolean = false,
    val kickLen: Float = 1f,
    val hatRoll: Float = 0f,
    val gatePat: Array<String> = emptyArray(),
    val slowMod: Float = 0f,
    val wobble: Float = 0f
) {
    /** v3 用の明るさの印（Mood.DARK なら v3 の流れに使える） */
    val mood: Int get() = Mood.ofStyle(id)
}

/** 1 小節ぶんのドラムパターン。vel[楽器][ステップ] 0 なら鳴らさない */
class DrumPat(val vel: Array<FloatArray>)

object Styles {
    private val ARP_ALL = intArrayOf(Comp.ARP_UP, Comp.ARP_DOWN, Comp.ARP_RND)

    /** v1 で使うジャンルの数。v1 の曲は必ずこの数で割る（変えてはいけない） */
    const val V1_COUNT = 9

    val all: List<Style> = listOf(
        // 0 ローファイ
        Style(
            id = "lofi", drumsOnlyChance = 0.35f, electronic = false, ja = "ローファイ・ヒップホップ",
            uses = "勉強・作業・夜更かし。ゆるくて古いレコードのような空気の曲に。",
            bpm = 70..88, swing = 0.18f..0.36f, minorChance = 0.4f,
            kick = arrayOf("X..x..x...X.....", "X.....x..xX.....", "X..x......X..x..", "X.....x...X..x.."),
            snare = arrayOf("....X.......X...", "....X..o....X..o", "....X.......X..g"),
            clap = arrayOf("....o.......o...", "....x.......x..."),
            hat = arrayOf("x.x.x.x.x.x.x.x.", "x.xox.x.x.xox.x.", "xoxoxoxoxoxoxoxo"),
            ohat = arrayOf("..............o.", "......o......."),
            rim = arrayOf("..o.......o....."),
            shaker = arrayOf("o.o.o.o.o.o.o.o.", "oxoxoxoxoxoxoxox"),
            ghost = 0.2f,
            bass = intArrayOf(BassK.SUSTAIN, BassK.ROOTFIFTH, BassK.SUBLONG),
            comp = intArrayOf(Comp.STAB, Comp.STAB, Comp.SUSTAIN, Comp.ARP_UP, Comp.ARP_RND),
            rhythms = arrayOf("x.....x...x.....", "X..x....x..x....", "x.......x.....o.", "X.....x.....x..."),
            keys = intArrayOf(Patch.EP, Patch.EP, Patch.PLUCK, Patch.SYNKEYS),
            pad = intArrayOf(Patch.PAD),
            arp = intArrayOf(Patch.EP, Patch.PLUCK, Patch.BELL),
            spark = intArrayOf(Patch.BELL, Patch.EP),
            bassVoice = intArrayOf(Patch.SUBBASS, Patch.SUBBASS, Patch.SYNBASS),
            rootless = 0.6f, tension = 0.6f, padChance = 0.6f, arpChance = 0.4f, sparkChance = 0.5f,
            reverbMix = 0.12f..0.3f, room = 0.55f..0.85f, delayMix = 0.05f..0.2f, chorusMix = 0.2f..0.5f,
            lofiCut = 3200f..6500f, crackle = 0.012f..0.04f, crushChance = 0.3f, sidechain = 0f,
            bright = 0.7f, gate = 0.5f..0.9f, drumGain = 0.9f
        ),
        // 1 シティポップ
        Style(
            id = "citypop", drumsOnlyChance = 0.3f, electronic = false, ja = "シティポップ",
            uses = "夜のドライブ・夏の夕暮れ・ネオンの街。80年代のきらびやかな空気に。",
            bpm = 96..118, swing = 0.0f..0.1f, minorChance = 0.2f,
            kick = arrayOf("X.....x...X..x..", "X..x..x...X.x...", "X.....x..xX....."),
            snare = arrayOf("....X.......X...", "....X..o....X..o"),
            clap = arrayOf("....x.......x..."),
            hat = arrayOf("xoxoxoxoxoxoxoxo", "x.xxx.xxx.xxx.xx", "x.x.x.x.x.x.x.x."),
            ohat = arrayOf("......x.......x.", "..............x."),
            rim = arrayOf("..o...o...o...o."),
            shaker = arrayOf("x.x.x.x.x.x.x.x."),
            ghost = 0.18f, clapLevel = 2,
            bass = intArrayOf(BassK.SYNC, BassK.SYNC, BassK.ROOTFIFTH),
            comp = intArrayOf(Comp.STAB, Comp.STAB, Comp.STAB, Comp.SUSTAIN, Comp.ARP_UP),
            rhythms = arrayOf("x..x..x...x..x..", "X.....x..x..x...", "X..x.x..x..x.x..", "x.....x...x....."),
            keys = intArrayOf(Patch.EP, Patch.EP, Patch.ORGAN, Patch.SYNKEYS),
            pad = intArrayOf(Patch.PAD),
            arp = intArrayOf(Patch.PLUCK, Patch.EP, Patch.SYNKEYS),
            spark = intArrayOf(Patch.BELL, Patch.EP),
            bassVoice = intArrayOf(Patch.SYNBASS, Patch.SUBBASS, Patch.SYNBASS),
            rootless = 0.4f, tension = 0.5f, padChance = 0.75f, arpChance = 0.5f, sparkChance = 0.55f,
            reverbMix = 0.12f..0.28f, room = 0.55f..0.8f, delayMix = 0.1f..0.25f, chorusMix = 0.3f..0.65f,
            lofiCut = 9000f..16000f, crackle = 0f..0.006f, crushChance = 0f, sidechain = 0f,
            bright = 1.1f, gate = 0.45f..0.8f
        ),
        // 2 ネオソウル
        Style(
            id = "neosoul", drumsOnlyChance = 0.3f, electronic = false, ja = "ネオソウル",
            uses = "夜のラウンジ・リラックス。ゆれるビートと深いコードの曲に。",
            bpm = 68..90, swing = 0.22f..0.4f, minorChance = 0.4f,
            kick = arrayOf("X.....x..x.x....", "X..x....x.x.....", "X.....x...x..x.."),
            snare = arrayOf("....X..o.o..X..o", "....X.......X..o"),
            clap = arrayOf("....o.......o..."),
            hat = arrayOf("x.o.x.o.x.o.x.o.", "x.xox.o.x.xox.o."),
            ohat = arrayOf("..............o."),
            rim = arrayOf("..o.......o....."),
            shaker = arrayOf("..x...x...x...x.", "o.x.o.x.o.x.o.x."),
            ghost = 0.3f,
            bass = intArrayOf(BassK.SYNC, BassK.SUBLONG, BassK.ROOTFIFTH),
            comp = intArrayOf(Comp.STAB, Comp.STAB, Comp.SUSTAIN, Comp.ARP_RND),
            rhythms = arrayOf("X..o..x...x..o..", "x.....x..o.x....", "X.....o.x..o..x.", "x..o....x.o..x.."),
            keys = intArrayOf(Patch.EP, Patch.EP, Patch.EP, Patch.ORGAN),
            pad = intArrayOf(Patch.PAD),
            arp = intArrayOf(Patch.EP, Patch.BELL, Patch.PLUCK),
            spark = intArrayOf(Patch.BELL, Patch.EP),
            bassVoice = intArrayOf(Patch.SUBBASS, Patch.SUBBASS, Patch.SYNBASS),
            rootless = 0.85f, tension = 0.85f, padChance = 0.5f, arpChance = 0.3f, sparkChance = 0.4f,
            reverbMix = 0.1f..0.25f, room = 0.5f..0.8f, delayMix = 0.05f..0.18f, chorusMix = 0.3f..0.6f,
            lofiCut = 5000f..11000f, crackle = 0f..0.015f, crushChance = 0.1f, sidechain = 0f,
            bright = 0.8f, gate = 0.5f..0.9f, drumGain = 0.9f
        ),
        // 3 ボサノバ
        Style(
            id = "bossa", drumsOnlyChance = 0.15f, electronic = false, ja = "ボサノバ",
            uses = "昼下がりのカフェ・海辺・ゆったりした休日。やさしく軽やかな曲に。",
            bpm = 100..134, swing = 0.0f..0.06f, minorChance = 0.35f,
            kick = arrayOf("X.....X.X.....X.", "X.....x.X.....x."),
            snare = emptyArray(),
            hat = arrayOf("x.x.x.x.x.x.x.x."),
            rim = arrayOf("x..x..x...x.x...", "x..x..x...x..x.."),
            shaker = arrayOf("xoxoxoxoxoxoxoxo", "x.xoxoxox.xoxoxo"),
            ghost = 0.05f,
            bass = intArrayOf(BassK.BOSSA, BassK.BOSSA, BassK.WALK),
            comp = intArrayOf(Comp.STAB, Comp.STAB, Comp.STAB, Comp.ARP_UP),
            rhythms = arrayOf("x..x..x...x.x...", "x..x..x...x..x..", "X..x.xx...x.x..."),
            keys = intArrayOf(Patch.PLUCK, Patch.PLUCK, Patch.EP),
            pad = intArrayOf(Patch.PAD),
            arp = intArrayOf(Patch.PLUCK, Patch.BELL),
            spark = intArrayOf(Patch.BELL, Patch.PLUCK),
            bassVoice = intArrayOf(Patch.SUBBASS),
            rootless = 0.5f, tension = 0.65f, padChance = 0.35f, arpChance = 0.25f, sparkChance = 0.45f,
            reverbMix = 0.1f..0.22f, room = 0.45f..0.7f, delayMix = 0.0f..0.1f, chorusMix = 0.1f..0.35f,
            lofiCut = 8000f..16000f, crackle = 0f..0.008f, crushChance = 0f, sidechain = 0f,
            bright = 1.0f, gate = 0.6f..0.95f, drumGain = 0.8f
        ),
        // 4 ハウス
        Style(
            id = "house", drumsOnlyChance = 0.5f, electronic = true, ja = "ディープハウス",
            uses = "ドライブ・運動・長時間のBGM。軽快な四つ打ちの曲に。",
            bpm = 118..126, swing = 0.0f..0.08f, minorChance = 0.6f,
            kick = arrayOf("X...X...X...X..."),
            snare = emptyArray(),
            clap = arrayOf("....X.......X...", "....x.......x..o"),
            hat = arrayOf("x.x.x.x.x.x.x.x.", "..x...x...x...x."),
            ohat = arrayOf("..x...x...x...x.", "..X...X...X...X."),
            rim = arrayOf("...o..o....o..o."),
            shaker = arrayOf("xoxoxoxoxoxoxoxo", "oxoxoxoxoxoxoxox"),
            ghost = 0.05f, clapLevel = 0,
            bass = intArrayOf(BassK.HOUSE, BassK.HOUSE, BassK.SUBLONG),
            comp = intArrayOf(Comp.STAB, Comp.STAB, Comp.SUSTAIN, Comp.ARP_UP),
            rhythms = arrayOf("..x...x...x...x.", "..x..x..x..x..x.", "x..x..x..x..x..x", "..X...x...X...x."),
            keys = intArrayOf(Patch.EP, Patch.ORGAN, Patch.SYNKEYS),
            pad = intArrayOf(Patch.PAD),
            arp = intArrayOf(Patch.PLUCK, Patch.SYNKEYS, Patch.BELL),
            spark = intArrayOf(Patch.BELL),
            bassVoice = intArrayOf(Patch.SUBBASS, Patch.SYNBASS),
            rootless = 0.5f, tension = 0.5f, padChance = 0.8f, arpChance = 0.5f, sparkChance = 0.5f,
            reverbMix = 0.12f..0.3f, room = 0.6f..0.85f, delayMix = 0.1f..0.28f, chorusMix = 0.2f..0.5f,
            lofiCut = 9000f..16000f, crackle = 0f..0.004f, crushChance = 0f, sidechain = 0.45f,
            bright = 1.0f, gate = 0.3f..0.6f, drumGain = 1f
        ),
        // 5 アンビエント
        Style(
            id = "ambient", drumsOnlyChance = 0.0f, electronic = false, ja = "アンビエント",
            uses = "眠る前・瞑想・読書。ほぼドラムなしで、ゆっくり漂う曲に。",
            bpm = 60..76, swing = 0.0f..0.05f, minorChance = 0.4f, drumless = 0.75f,
            kick = arrayOf("x...............", "x.......o......."),
            snare = emptyArray(),
            hat = emptyArray(),
            rim = arrayOf("........o.......", "....o......o...."),
            shaker = arrayOf("o...o...o...o...", "o.o.o.o.o.o.o.o."),
            ghost = 0f,
            bass = intArrayOf(BassK.SUBLONG, BassK.SUSTAIN),
            comp = intArrayOf(Comp.SUSTAIN, Comp.SUSTAIN, Comp.ARP_UP, Comp.ARP_RND),
            rhythms = arrayOf("x...............", "x.......o......."),
            keys = intArrayOf(Patch.EP, Patch.BELL, Patch.ORGAN),
            pad = intArrayOf(Patch.PAD),
            arp = intArrayOf(Patch.BELL, Patch.EP, Patch.PLUCK),
            spark = intArrayOf(Patch.BELL, Patch.EP),
            bassVoice = intArrayOf(Patch.SUBBASS),
            rootless = 0.3f, tension = 0.9f, padChance = 1f, arpChance = 0.6f, sparkChance = 0.85f,
            reverbMix = 0.3f..0.55f, room = 0.85f..0.97f, delayMix = 0.15f..0.35f, chorusMix = 0.3f..0.7f,
            lofiCut = 6000f..14000f, crackle = 0f..0.01f, crushChance = 0f, sidechain = 0f,
            bright = 0.85f, gate = 0.9f..1.0f, drumGain = 0.5f
        ),
        // 6 ジャズワルツ
        Style(
            id = "waltz", drumsOnlyChance = 0.1f, electronic = false, ja = "ジャズワルツ",
            uses = "散歩・やさしい午後・おとぎ話。3拍子でゆれるように進む曲に。",
            bpm = 108..150, swing = 0.1f..0.3f, minorChance = 0.35f, waltz = true,
            kick = arrayOf("x...........", "o..........."),
            snare = emptyArray(),
            hat = arrayOf("....x...x...", "....o...x..."),
            rim = arrayOf("........o...", "....o......."),
            brush = arrayOf("X..x.xX..x.x", "X..x.xx..x.x"),
            ghost = 0f,
            bass = intArrayOf(BassK.WALTZ, BassK.WALTZ, BassK.SUSTAIN),
            comp = intArrayOf(Comp.STAB, Comp.STAB, Comp.SUSTAIN, Comp.ARP_UP),
            rhythms = arrayOf("....x...x...", "....x...o...", "....x..xx..."),
            keys = intArrayOf(Patch.EP, Patch.PLUCK, Patch.ORGAN),
            pad = intArrayOf(Patch.PAD),
            arp = intArrayOf(Patch.PLUCK, Patch.BELL, Patch.EP),
            spark = intArrayOf(Patch.BELL, Patch.EP),
            bassVoice = intArrayOf(Patch.SUBBASS),
            rootless = 0.6f, tension = 0.6f, padChance = 0.4f, arpChance = 0.35f, sparkChance = 0.5f,
            reverbMix = 0.1f..0.25f, room = 0.5f..0.75f, delayMix = 0.0f..0.12f, chorusMix = 0.15f..0.4f,
            lofiCut = 8000f..16000f, crackle = 0f..0.012f, crushChance = 0f, sidechain = 0f,
            bright = 0.95f, gate = 0.5f..0.9f, drumGain = 0.75f
        ),
        // 7 チルDnB / ブレイクビーツ
        Style(
            id = "dnb", drumsOnlyChance = 0.45f, electronic = true, ja = "チルDnB・ブレイクビーツ",
            uses = "夜の都会・ゲーム・集中したい作業。ハーフタイムで落ち着いた疾走感に。",
            bpm = 78..92, swing = 0.0f..0.12f, minorChance = 0.75f,
            kick = arrayOf("X.........x.....", "X..x......x...x.", "X.....x...x....."),
            snare = arrayOf("........X.......", "....X.......X...", "........X..o...o"),
            clap = arrayOf("........x......."),
            hat = arrayOf("x.x.xxx.x.x.x.xx", "x.xoxoxox.xoxoxo", "xoxoxoxoxoxoxoxo"),
            ohat = arrayOf("..........x.....", "..............x."),
            rim = arrayOf("...o.......o...."),
            shaker = arrayOf("o.o.o.o.o.o.o.o."),
            ghost = 0.3f,
            bass = intArrayOf(BassK.SUBLONG, BassK.SUBLONG, BassK.SYNC),
            comp = intArrayOf(Comp.SUSTAIN, Comp.STAB, Comp.ARP_UP, Comp.ARP_RND),
            rhythms = arrayOf("x.......x.......", "x.....x.....x...", "X.....o...x....."),
            keys = intArrayOf(Patch.EP, Patch.SYNKEYS, Patch.PLUCK),
            pad = intArrayOf(Patch.PAD),
            arp = intArrayOf(Patch.PLUCK, Patch.BELL, Patch.SYNKEYS),
            spark = intArrayOf(Patch.BELL),
            bassVoice = intArrayOf(Patch.SUBBASS, Patch.SYNBASS),
            rootless = 0.6f, tension = 0.7f, padChance = 0.85f, arpChance = 0.55f, sparkChance = 0.6f,
            reverbMix = 0.15f..0.35f, room = 0.7f..0.9f, delayMix = 0.12f..0.3f, chorusMix = 0.2f..0.5f,
            lofiCut = 7000f..15000f, crackle = 0f..0.01f, crushChance = 0.1f, sidechain = 0.15f,
            bright = 0.95f, gate = 0.5f..0.95f, drumGain = 0.95f
        ),
        // 8 ファンク / ディスコ
        Style(
            id = "funk", drumsOnlyChance = 0.4f, electronic = false, ja = "ファンク・ディスコ",
            uses = "元気に動きたい時・ダンス・明るい朝。グルーヴで押す曲に。",
            bpm = 100..118, swing = 0.04f..0.2f, minorChance = 0.35f,
            kick = arrayOf("X..x..x...X..x..", "X...X...X...X...", "X..x...x..X..x.."),
            snare = arrayOf("....X.......X...", "...oX..o.o..X..o"),
            clap = arrayOf("....x.......x..."),
            hat = arrayOf("xoxoxoxoxoxoxoxo", "XoxoXoxoXoxoXoxo", "x.xxx.xxx.xxx.xx"),
            ohat = arrayOf("......X.......X.", "..X...X...X...X."),
            rim = arrayOf("..o...o...o...o."),
            shaker = arrayOf("x.x.x.x.x.x.x.x."),
            ghost = 0.25f,
            bass = intArrayOf(BassK.SYNC, BassK.SYNC, BassK.ROOTFIFTH),
            comp = intArrayOf(Comp.STAB, Comp.STAB, Comp.STAB, Comp.ARP_UP),
            rhythms = arrayOf("x.xx.x.xx.x.xx.x", "X..x.x..X..x.x..", "x.x..xx.x.x..xx.", "..x..x..x..x..x."),
            keys = intArrayOf(Patch.EP, Patch.ORGAN, Patch.SYNKEYS, Patch.PLUCK),
            pad = intArrayOf(Patch.PAD),
            arp = intArrayOf(Patch.PLUCK, Patch.SYNKEYS),
            spark = intArrayOf(Patch.BELL, Patch.EP),
            bassVoice = intArrayOf(Patch.SYNBASS, Patch.SUBBASS),
            rootless = 0.4f, tension = 0.55f, padChance = 0.5f, arpChance = 0.3f, sparkChance = 0.4f,
            reverbMix = 0.08f..0.2f, room = 0.45f..0.7f, delayMix = 0.05f..0.2f, chorusMix = 0.2f..0.5f,
            lofiCut = 9000f..16000f, crackle = 0f..0.006f, crushChance = 0f, sidechain = 0.1f,
            bright = 1.1f, gate = 0.3f..0.65f
        )
        ,
        // 9 EDM（プログレッシブ・ハウス / ビッグルーム寄り）
        Style(
            id = "edm", ja = "EDM・プログレッシブ", struct = 1, drumsOnlyChance = 0.5f, electronic = true,
            uses = "運動・ドライブ・気分を上げたい時。ビルドアップとドロップで盛り上がる曲に。",
            bpm = 124..128, swing = 0.0f..0.03f, minorChance = 0.45f,
            kick = arrayOf("X...X...X...X..."),
            snare = emptyArray(),
            clap = arrayOf("....X.......X...", "....x.......x..o"),
            hat = arrayOf("..x...x...x...x.", "x.x.x.x.x.x.x.x."),
            ohat = arrayOf("..X...X...X...X.", "..x...x...x...x."),
            rim = arrayOf("...o..o....o..o."),
            shaker = arrayOf("xoxoxoxoxoxoxoxo", "oxoxoxoxoxoxoxox"),
            ghost = 0.05f, clapLevel = 0,
            bass = intArrayOf(BassK.HOUSE, BassK.HOUSE, BassK.SUBLONG),
            comp = intArrayOf(Comp.STAB, Comp.SUSTAIN, Comp.STAB, Comp.SUSTAIN),
            rhythms = arrayOf("x..x..x...x..x..", "X.....x...x.....", "x.x.x.x.x.x.x.x.", "X..x..x.X..x..x."),
            keys = intArrayOf(Patch.SUPERSAW, Patch.SUPERSAW, Patch.SYNKEYS),
            pad = intArrayOf(Patch.PAD),
            arp = intArrayOf(Patch.PLUCK, Patch.SYNKEYS),
            spark = intArrayOf(Patch.BELL),
            bassVoice = intArrayOf(Patch.SUBBASS, Patch.SYNBASS),
            rootless = 0.1f, tension = 0.4f, padChance = 0.85f, arpChance = 0.6f, sparkChance = 0.5f,
            reverbMix = 0.12f..0.28f, room = 0.6f..0.85f, delayMix = 0.1f..0.25f, chorusMix = 0.2f..0.4f,
            lofiCut = 12000f..17000f, crackle = 0f..0f, crushChance = 0f, sidechain = 0.65f,
            bright = 1.0f, gate = 0.4f..0.8f, drumGain = 0.9f
        ),
        // 10 ミニマルテクノ
        Style(
            id = "mtechno", ja = "ミニマルテクノ", struct = 2, drumsOnlyChance = 0.5f, electronic = true,
            uses = "集中・長時間の作業・夜ふかし。同じループがゆっくり変わっていく曲に。",
            bpm = 122..130, swing = 0.0f..0.06f, minorChance = 0.9f,
            kick = arrayOf("X...X...X...X..."),
            snare = emptyArray(),
            clap = arrayOf("....o.......o...", "....o.......o..g"),
            hat = arrayOf("..x...x...x...x.", "..x..ox...x..ox."),
            ohat = arrayOf("..o...o...o...o."),
            rim = arrayOf("...o..o.o..o..o.", "..o..o..o..o..o."),
            shaker = arrayOf("o.o.o.o.o.o.o.o.", "..o.o...o.o.o..."),
            ghost = 0f, clapLevel = 1,
            bass = intArrayOf(BassK.SUBLONG, BassK.HOUSE, BassK.SUBLONG),
            comp = intArrayOf(Comp.STAB, Comp.STAB, Comp.STAB),
            rhythms = arrayOf("..x......x....x.", "x.....x.....x...", "..x...........x.", "...x..x......x.."),
            keys = intArrayOf(Patch.SYNKEYS, Patch.SYNKEYS, Patch.PLUCK),
            pad = intArrayOf(Patch.PAD),
            arp = intArrayOf(Patch.PLUCK, Patch.BELL),
            spark = intArrayOf(Patch.BELL),
            bassVoice = intArrayOf(Patch.SUBBASS),
            rootless = 0.2f, tension = 0.5f, padChance = 0.3f, arpChance = 0.25f, sparkChance = 0.35f,
            reverbMix = 0.15f..0.3f, room = 0.6f..0.9f, delayMix = 0.25f..0.45f, chorusMix = 0.05f..0.25f,
            lofiCut = 7000f..13000f, crackle = 0f..0f, crushChance = 0f, sidechain = 0.2f,
            bright = 0.85f, gate = 0.15f..0.35f, drumGain = 1f, kickLen = 1.5f, slowMod = 0.6f
        ),
        // 11 ミニマル・ミュージック（Reich / Glass 風の繰り返し）
        Style(
            id = "minimal", ja = "ミニマル・ミュージック", struct = 4, drumsOnlyChance = 0.05f,
            uses = "考えごと・読書・集中。同じ音形がずれながら重なっていく、静かな反復に。",
            bpm = 100..140, swing = 0.0f..0.0f, minorChance = 0.4f, drumless = 0.5f,
            kick = arrayOf("x.......x......."),
            snare = emptyArray(),
            hat = emptyArray(),
            rim = arrayOf("o.o.o.o.o.o.o.o.", "o..o..o..o..o..o"),
            shaker = arrayOf("x.x.x.x.x.x.x.x.", "o.o.o.o.o.o.o.o."),
            ghost = 0f,
            bass = intArrayOf(BassK.SUBLONG, BassK.SUSTAIN),
            comp = intArrayOf(Comp.MINIMAL, Comp.MINIMAL, Comp.MINIMAL),
            rhythms = arrayOf("x...............", "x.......o......."),
            keys = intArrayOf(Patch.MALLET, Patch.EP, Patch.MALLET, Patch.PLUCK),
            pad = intArrayOf(Patch.PAD),
            arp = intArrayOf(Patch.MALLET, Patch.EP, Patch.BELL),
            spark = intArrayOf(Patch.BELL),
            bassVoice = intArrayOf(Patch.SUBBASS),
            rootless = 0f, tension = 0.8f, padChance = 0.5f, arpChance = 0.95f, sparkChance = 0.3f,
            reverbMix = 0.12f..0.3f, room = 0.5f..0.8f, delayMix = 0.0f..0.1f, chorusMix = 0.0f..0.2f,
            lofiCut = 9000f..16000f, crackle = 0f..0f, crushChance = 0f, sidechain = 0f,
            bright = 1.0f, gate = 0.8f..1.0f, drumGain = 0.5f
        ),
        // 12 フューチャーベース
        Style(
            id = "futurebass", ja = "フューチャーベース", struct = 5, drumsOnlyChance = 0.45f, electronic = true,
            uses = "気分転換・運動・夜の街。きらびやかなコードのうねりと大きなビートの曲に。",
            bpm = 140..160, swing = 0.0f..0.06f, minorChance = 0.4f,
            kick = arrayOf("X.........x.....", "X.......x.x.....", "X..x......x....."),
            snare = arrayOf("........X......."),
            clap = arrayOf("........X......."),
            hat = arrayOf("x.x.x.x.x.x.x.x.", "x.xxx.x.x.xxx.x.", "xoxoxoxoxoxoxoxo"),
            ohat = arrayOf("..............o."),
            rim = arrayOf("...o.......o...."),
            shaker = arrayOf("o.o.o.o.o.o.o.o."),
            ghost = 0.1f, clapLevel = 0,
            bass = intArrayOf(BassK.SUBLONG, BassK.SYNC, BassK.SUBLONG),
            comp = intArrayOf(Comp.STAB, Comp.STAB, Comp.SUSTAIN),
            rhythms = arrayOf("X..x..x...x.x...", "x.x.x.x.x.x.x.x.", "X..x..x..x..x..x", "X.....x...x..x.."),
            keys = intArrayOf(Patch.SUPERSAW, Patch.SUPERSAW, Patch.SUPERSAW, Patch.SYNKEYS),
            pad = intArrayOf(Patch.PAD),
            arp = intArrayOf(Patch.PLUCK, Patch.BELL),
            spark = intArrayOf(Patch.BELL),
            bassVoice = intArrayOf(Patch.SUBBASS, Patch.SYNBASS),
            rootless = 0.1f, tension = 0.5f, padChance = 0.7f, arpChance = 0.5f, sparkChance = 0.6f,
            reverbMix = 0.15f..0.3f, room = 0.65f..0.9f, delayMix = 0.1f..0.25f, chorusMix = 0.3f..0.6f,
            lofiCut = 11000f..16000f, crackle = 0f..0f, crushChance = 0f, sidechain = 0.8f,
            bright = 1.05f, gate = 0.35f..0.7f, drumGain = 0.95f, hatRoll = 0.4f, wobble = 1f
        ),
        // 13 シンセウェイヴ
        Style(
            id = "synthwave", ja = "シンセウェイヴ", struct = 0, drumsOnlyChance = 0.4f, electronic = true,
            uses = "夜のドライブ・80年代SF・ネオンの街。ゲートリバーブのスネアとアルペジオの曲に。",
            bpm = 85..110, swing = 0.0f..0.02f, minorChance = 0.8f,
            kick = arrayOf("X.....x.X.......", "X.......X......."),
            snare = arrayOf("....X.......X..."),
            clap = arrayOf("....x.......x..."),
            hat = arrayOf("x.x.x.x.x.x.x.x.", "xoxoxoxoxoxoxoxo"),
            ohat = arrayOf("..............x."),
            rim = arrayOf("..o...o...o...o."),
            shaker = arrayOf("x.x.x.x.x.x.x.x."),
            ghost = 0.05f, clapLevel = 2,
            bass = intArrayOf(BassK.OCT8, BassK.OCT8, BassK.SYNC),
            comp = intArrayOf(Comp.STAB, Comp.SUSTAIN, Comp.ARP_UP, Comp.SUSTAIN),
            rhythms = arrayOf("X.......x.......", "x..x..x...x..x..", "X.....x.x.....x."),
            keys = intArrayOf(Patch.SYNKEYS, Patch.SYNKEYS, Patch.SUPERSAW, Patch.ORGAN),
            pad = intArrayOf(Patch.PAD),
            arp = intArrayOf(Patch.SYNKEYS, Patch.PLUCK),
            spark = intArrayOf(Patch.BELL),
            bassVoice = intArrayOf(Patch.SYNBASS),
            rootless = 0.1f, tension = 0.35f, padChance = 0.9f, arpChance = 0.8f, sparkChance = 0.4f,
            reverbMix = 0.2f..0.4f, room = 0.7f..0.92f, delayMix = 0.15f..0.3f, chorusMix = 0.5f..0.9f,
            lofiCut = 7000f..13000f, crackle = 0f..0f, crushChance = 0.1f, sidechain = 0f,
            bright = 1.0f, gate = 0.6f..0.95f, drumGain = 1f, gatedSnare = true
        ),
        // 14 トランス
        Style(
            id = "trance", ja = "トランス", struct = 3, drumsOnlyChance = 0.45f, electronic = true,
            uses = "運動・長距離のドライブ・高揚したい時。ゲートのかかったパッドと長いブレイクダウンの曲に。",
            bpm = 134..140, swing = 0.0f..0.0f, minorChance = 0.85f,
            kick = arrayOf("X...X...X...X..."),
            snare = emptyArray(),
            clap = arrayOf("....x.......x..."),
            hat = arrayOf("..x...x...x...x.", "x.x.x.x.x.x.x.x."),
            ohat = arrayOf("..X...X...X...X."),
            rim = arrayOf("...o..o....o..o."),
            shaker = arrayOf("xoxoxoxoxoxoxoxo"),
            ghost = 0f, clapLevel = 1,
            bass = intArrayOf(BassK.ROLLING, BassK.ROLLING, BassK.HOUSE),
            comp = intArrayOf(Comp.SUSTAIN, Comp.SUSTAIN, Comp.STAB),
            rhythms = arrayOf("x.......x.......", "X..x..x...x.....", "x.x.x.x.x.x.x.x."),
            keys = intArrayOf(Patch.SUPERSAW, Patch.SUPERSAW, Patch.SYNKEYS),
            pad = intArrayOf(Patch.PAD),
            arp = intArrayOf(Patch.PLUCK, Patch.PLUCK, Patch.SYNKEYS),
            spark = intArrayOf(Patch.BELL),
            bassVoice = intArrayOf(Patch.SYNBASS),
            rootless = 0.1f, tension = 0.3f, padChance = 1f, arpChance = 0.85f, sparkChance = 0.6f,
            reverbMix = 0.2f..0.4f, room = 0.7f..0.92f, delayMix = 0.2f..0.35f, chorusMix = 0.3f..0.6f,
            lofiCut = 11000f..16000f, crackle = 0f..0f, crushChance = 0f, sidechain = 0.55f,
            bright = 1.05f, gate = 0.5f..1.0f, drumGain = 0.95f,
            gatePat = arrayOf("xx.xx.xx.xx.xx.x", "x.xxx.xxx.xxx.xx", "xx.x.xx.xx.x.xx.")
        ),
        // 15 UKガラージ / 2ステップ
        Style(
            id = "garage", ja = "UKガラージ・2ステップ", struct = 0, drumsOnlyChance = 0.4f, electronic = true,
            uses = "夜の街歩き・ちょっとおしゃれな作業。はねるビートとやわらかいコードの曲に。",
            bpm = 130..136, swing = 0.25f..0.4f, minorChance = 0.55f,
            kick = arrayOf("X.........X.....", "X.......X.X.....", "X..x......X....."),
            snare = arrayOf("....X.......X...", "....X..o....X..o"),
            clap = arrayOf("....o.......o..."),
            hat = arrayOf("x.xox.xox.xox.xo", "x.x.x.x.x.x.x.x.", "xoxoxoxoxoxoxoxo"),
            ohat = arrayOf("..........x....."),
            rim = arrayOf("..o.o..o..o..o.."),
            shaker = arrayOf("o.o.o.o.o.o.o.o."),
            ghost = 0.3f, clapLevel = 1,
            bass = intArrayOf(BassK.GARAGE, BassK.GARAGE, BassK.SUBLONG),
            comp = intArrayOf(Comp.STAB, Comp.STAB, Comp.ARP_UP, Comp.SUSTAIN),
            rhythms = arrayOf("x..x..x...x..x..", "..x..x..x..x..x.", "X.....x..x..x..."),
            keys = intArrayOf(Patch.ORGAN, Patch.EP, Patch.SYNKEYS),
            pad = intArrayOf(Patch.PAD),
            arp = intArrayOf(Patch.PLUCK, Patch.EP),
            spark = intArrayOf(Patch.BELL, Patch.EP),
            bassVoice = intArrayOf(Patch.SUBBASS),
            rootless = 0.6f, tension = 0.8f, padChance = 0.6f, arpChance = 0.35f, sparkChance = 0.5f,
            reverbMix = 0.15f..0.3f, room = 0.6f..0.85f, delayMix = 0.1f..0.3f, chorusMix = 0.2f..0.5f,
            lofiCut = 6500f..12000f, crackle = 0f..0.015f, crushChance = 0.1f, sidechain = 0.1f,
            bright = 0.9f, gate = 0.3f..0.6f, drumGain = 1f, hatRoll = 0.05f
        )
    )

    private fun fit(s: String, n: Int): String = if (s.length >= n) s.substring(0, n) else s.padEnd(n, '.')

    /** 曲のなかで使うパターンの選び方（楽器ごとの番号） */
    fun pickSel(rng: Random): IntArray = IntArray(Dr.COUNT) { rng.nextInt(1000) }

    /**
     * ドラムのパターンを作る。level 0=ひかえめ 1=ふつう 2=にぎやか
     */
    fun makeDrums(st: Style, sel: IntArray, level: Int, rng: Random, steps: Int): DrumPat {
        val v = Array(Dr.COUNT) { FloatArray(steps) }
        val arrs = arrayOf(st.kick, st.snare, st.clap, st.hat, st.ohat, st.rim, st.shaker, st.brush)
        val minLv = intArrayOf(0, 0, st.clapLevel, 0, 2, 0, 1, 0)
        for (inst in 0 until Dr.COUNT) {
            val a = arrs[inst]
            if (a.isEmpty() || level < minLv[inst]) continue
            val s = fit(a[sel[inst] % a.size], steps)
            for (i in 0 until steps) {
                var x = when (s[i]) {
                    'X' -> 1f
                    'x' -> 0.72f
                    'o' -> 0.42f
                    'g' -> 0.25f
                    else -> 0f
                }
                if (x > 0f && x < 0.8f && level == 0 && inst != Dr.KICK && rng.nextFloat() < 0.4f) x = 0f
                v[inst][i] = x
            }
        }
        // ゴーストノート（ごく弱いスネア）を足す
        if (!st.waltz && level >= 1 && v[Dr.SNARE].any { it > 0f }) {
            val n = (st.ghost * 5f * level).toInt()
            for (k in 0 until n) {
                val s = rng.nextInt(steps)
                if (v[Dr.SNARE][s] == 0f && v[Dr.KICK][s] == 0f && s % 4 != 0) v[Dr.SNARE][s] = 0.22f
            }
        }
        return DrumPat(v)
    }
}
