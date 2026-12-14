package app.tapeibgm

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.random.Random

/**
 * v5：区間（＝フレーズ。8 か 16 小節）ごとの「作り方の目盛り」。すべて (seed, 区間番号) だけで決まる。
 * 1/f（ピンク）ノイズ・ゆっくりしたエネルギーの波・フレーズの形（A A A' A など）・和音の色づけなどを持つ。
 */
class V5(
    /** 0〜1 の長い波（3〜8 分）＋ 1/f のゆらぎ。層の数・ドラムの量・明るさの元 */
    val energy: Float,
    val bright: Float,
    val drumAct: Float,
    val space: Float,
    /** コンピング（和音の刻み）の複雑さ 0〜1 */
    val cx: Float,
    /** テープのゆらぎ（ワウ・フラッター）と飽和の量 0〜1 */
    val wow: Float,
    val sat: Float,
    /** 和声のリズム 0=譜面どおり 1=2 小節で 1 コード 2=1 小節に 2 コード */
    val hr: Int,
    /** フレーズの形 0=A A A' A 1=A A B A 2=A A' A B */
    val form: Int,
    /** 和音の色（0=そのまま 1=9th・add9 2=11th・13th・6/9） */
    val cc: Int,
    /** ペダルポイント（トニックからの半音。-1 でなし） */
    val pedal: Int,
    val slash: Boolean,
    /** フレーズの終わりのつなぎ 0=なし 1=ドミナント 2=裏コード 3=半音下からの経過 */
    val turn: Int,
    /** 小休止 0=なし 1=パッドだけ 2=ドラム＋ベースだけ */
    val breath: Int,
    val breathBars: Int,
    val kit: Int,
    val epF: Int,
    val padF: Int,
    val bassF: Int,
    val secIdx: Int,
    val secPos: Int
) {
    /** 小節 barIn の変化の段階。0=A 1=A'（少し変える） 2=B（ちがう形） */
    fun level(bars: Int, barIn: Int): Int {
        val u = barIn / 4
        if (bars >= 16) return FORMS[form][u % 4]
        val units = if (bars / 4 < 1) 1 else bars / 4
        return if (u == units - 1 && units > 1) (if (form == 1) 2 else 1) else 0
    }

    companion object {
        private val FORMS: Array<IntArray> = arrayOf(
            intArrayOf(0, 0, 1, 0), intArrayOf(0, 0, 2, 0), intArrayOf(0, 1, 0, 2)
        )
    }
}

object Plan5 {
    private fun u01(h: Long): Float = ((h ushr 40) and 0xFFFFFFL).toFloat() / 16777216f

    private fun clamp01(x: Float): Float = if (x < 0f) 0f else if (x > 1f) 1f else x

    /**
     * 1/f（ピンク）ノイズ。Voss–McCartney の考え方：6 本の乱数列を、それぞれ 1・2・4・8・16・32 区間ごとにだけ更新して足す。
     * 状態を持たず (seed, ch, t) から決まるので、お気に入りの区間番号からも同じ値が出る。0〜1
     */
    fun pink(seed: Long, ch: Int, t: Int): Float {
        var sum = 0f
        for (j in 0 until 6) sum += u01(StreamGen.mix(seed + ch * 7919L + j * 104729L, t shr j))
        return clamp01((sum / 6f - 0.5f) * 1.9f + 0.5f)
    }

    private fun secLen(seed: Long, i: Int): Int = 2 + (((StreamGen.mix(seed xor 0x5EC7L, i) ushr 33) and 0x7FFFL).toInt() % 3)

    /** 区間 k が、何番目の大きな場面（2〜4 フレーズ）の何フレーズ目か。[場面の番号, 場面の中の位置, 場面の長さ] */
    fun secOf(seed: Long, k: Int): IntArray {
        var start = 0
        var i = 0
        var len = secLen(seed, 0)
        while (k >= start + len) {
            start += len
            i++
            len = secLen(seed, i)
        }
        return intArrayOf(i, k - start, len)
    }

    private val KIT: Map<String, IntArray> = mapOf(
        "lofi" to intArrayOf(0, 2, 0, 1), "neosoul" to intArrayOf(0, 1, 0, 2), "citypop" to intArrayOf(1, 3, 1, 0),
        "bossa" to intArrayOf(2, 2, 1, 0), "house" to intArrayOf(3, 1, 3, 0), "ambient" to intArrayOf(2, 0, 2, 3),
        "mtechno" to intArrayOf(3, 1, 3, 2), "dnb" to intArrayOf(1, 0, 1, 3)
    )

    fun build(seed: Long, k: Int, sid: String, bars: Int, sec: IntArray, bridge: Boolean): V5 {
        val h = StreamGen.mix(seed xor 0x7E57L, 1)
        // エネルギーの波：3〜8 分ぐらいの周期（5〜11 フレーズ）。静か → 充実 → 静か
        val period = 5 + (((h ushr 20) and 0xFFFFL).toInt() % 7)
        val phase = (((h ushr 40) and 0xFFL).toInt() / 255f) * 0.25f
        val arc = (0.5 - 0.5 * cos(2.0 * PI * (k.toDouble() / period + phase))).toFloat()
        val energy = clamp01(0.55f * arc + 0.45f * pink(seed, 0, k))
        val bright = clamp01(0.4f * arc + 0.6f * pink(seed, 1, k))
        val drumAct = pink(seed, 2, k)
        val space = pink(seed, 3, k)
        val hrP = pink(seed, 4, k)
        val cx = clamp01(0.7f * pink(seed, 5, k) + 0.3f * energy)
        val wow = pink(seed, 6, k)
        val sat = pink(seed, 7, k)
        val hr = if (hrP < 0.28f) 1 else if (hrP > 0.74f) 2 else 0

        val rnd = Random(StreamGen.mix(seed xor 0x5A5AL, k))
        val form = if (bars >= 16) rnd.nextInt(3) else if (rnd.nextInt(3) == 0) 1 else 0
        val cc = (sec[1] + rnd.nextInt(2)) % 3
        val pedal = if (rnd.nextFloat() < 0.2f) (if (rnd.nextBoolean()) 0 else 7) else -1
        val slash = rnd.nextFloat() < 0.3f
        val last = sec[1] == sec[2] - 1
        val turn = if (last) {
            1 + rnd.nextInt(3)
        } else {
            val r = rnd.nextInt(100)
            if (r < 25) 0 else if (r < 60) 1 else if (r < 80) 2 else 3
        }
        var breath = 0
        var bb = 0
        if (!bridge && sec[1] == 0 && sec[0] > 0 && rnd.nextFloat() < 0.4f) {
            breath = if (sid == "ambient" || rnd.nextBoolean()) 1 else 2
            bb = if (bars >= 16 && rnd.nextBoolean()) 8 else 4
        }
        val secRnd = Random(StreamGen.mix(seed xor 0x5EC0L, sec[0]))
        val kt = KIT[sid]
        val kit = if (kt != null) kt[secRnd.nextInt(4)] else secRnd.nextInt(4)
        val padF = secRnd.nextInt(4)
        val bassF = secRnd.nextInt(4)
        val epF = (StreamGen.mix(seed xor 0xE9L, sec[0] * 3 + sec[1] / 2) ushr 40).toInt() and 3
        return V5(
            energy, bright, drumAct, space, cx, wow, sat, hr, form, cc, pedal, slash, turn, breath, bb,
            kit, epF, padF, bassF, sec[0], sec[1]
        )
    }
}

/** v5 の進行づくり：ソウル・ネオソウル・シティポップ・ローファイでよくある動きを、重みつきの確率でつなぐ */
object Harm5 {
    private class T(val to: Array<String>, val w: FloatArray)

    private fun t(vararg p: Pair<String, Float>): T = T(Array(p.size) { p[it].first }, FloatArray(p.size) { p[it].second })

    /** 短調：5 度下行・ii–V・♭VI–♭VII–i・マイナー iv・♭II（ナポリ）・偽終止 */
    private val MINOR: Map<String, T> = mapOf(
        "Im7" to t("bVIM7" to 3f, "IVm7" to 3f, "bIIIM7" to 2f, "bVII" to 2f, "IIm7b5" to 1.5f, "Vm7" to 1f, "bIIM7" to 0.5f),
        "IVm7" to t("bVII" to 2.5f, "bIIIM7" to 2f, "V7" to 1.5f, "Im7" to 1.5f, "bVIM7" to 1.5f),
        "bVIM7" to t("bVII" to 3f, "bIIIM7" to 2f, "IVm7" to 1.5f, "Im7" to 1.5f, "V7" to 1f, "IIm7b5" to 1f),
        "bVII" to t("Im7" to 3f, "bIIIM7" to 2f, "bVIM7" to 1.5f, "IVm7" to 1f),
        "bIIIM7" to t("bVIM7" to 3f, "IVm7" to 2f, "bVII" to 1.5f, "Im7" to 1.5f, "IIm7b5" to 0.5f),
        "IIm7b5" to t("V7" to 4f),
        "V7" to t("Im7" to 3.5f, "bVIM7" to 1.5f, "IVm7" to 0.5f),
        "Vm7" to t("Im7" to 2f, "bVII" to 2f, "IVm7" to 1.5f, "bVIM7" to 1f),
        "bIIM7" to t("Im7" to 4f, "bIIIM7" to 1f)
    )

    /** 長調（切ない 7th 系）：IV→iii・IVM7→III7（丸サ）・5 度下行・ii–V・マイナー iv・バックドア・偽終止 */
    private val MAJOR: Map<String, T> = mapOf(
        "IVM7" to t("IIIm7" to 3f, "III7" to 2.5f, "VIm7" to 2f, "V7" to 1.5f, "IVm7" to 1f, "IIm7" to 1f),
        "III7" to t("VIm7" to 4f),
        "IIIm7" to t("VIm7" to 3f, "IIm7" to 1.5f, "IVM7" to 1f),
        "VIm7" to t("IIm7" to 3.5f, "IVM7" to 2f, "IIIm7" to 1f),
        "IIm7" to t("V7" to 3.5f, "bVII7" to 1f, "IIIm7" to 0.5f),
        "V7" to t("IM7" to 2.5f, "VIm7" to 2f, "IIIm7" to 1f, "IVM7" to 0.5f),
        "IM7" to t("IVM7" to 3f, "VIm7" to 2f, "IIm7" to 1.5f, "IIIm7" to 1.5f),
        "IVm7" to t("bVII7" to 2.5f, "IM7" to 2.5f, "IIIm7" to 1f),
        "bVII7" to t("IM7" to 3.5f, "IIIm7" to 1f, "VIm7" to 1f)
    )

    private fun wpick(rng: Random, tb: T, first: String, closing: Boolean, table: Map<String, T>): String {
        val w = FloatArray(tb.to.size)
        var sum = 0f
        for (i in w.indices) {
            var x = tb.w[i]
            if (closing) {
                // 最後の小節は、先頭へ戻りやすいコードを選ぶ
                val nt = table[tb.to[i]]
                var ok = tb.to[i] == first
                if (nt != null) for (c in nt.to) if (c == first) ok = true
                x *= if (ok) 3f else 0.4f
            }
            w[i] = x
            sum += x
        }
        var r = rng.nextFloat() * sum
        for (i in w.indices) {
            r -= w[i]
            if (r <= 0f) return tb.to[i]
        }
        return tb.to[tb.to.size - 1]
    }

    fun make(rng: Random, minor: Boolean, styleId: String): Prog {
        val table = if (minor) MINOR else MAJOR
        val n = if (rng.nextInt(100) < 55) 4 else 8
        val starts = if (minor) arrayOf("Im7", "Im7", "bVIM7", "IVm7", "bIIIM7") else arrayOf("IVM7", "VIm7", "IIm7", "IM7", "IVM7")
        val first = starts[rng.nextInt(starts.size)]
        val bars = ArrayList<String>()
        var cur = first
        var prev = first
        while (bars.size < n) {
            val idx = bars.size
            if (idx > 0) {
                val tb = table[prev]
                cur = if (tb == null) first
                else if (idx % 2 == 1 && idx < n - 1 && rng.nextFloat() < 0.14f) prev // 2 小節で 1 コード
                else wpick(rng, tb, first, idx == n - 1, table)
            }
            val shown = if (minor && cur == "V7" && rng.nextFloat() < 0.3f) "V7b9" else cur
            if ((cur == "IIm7b5" || cur == "IIm7") && idx < n - 1 && rng.nextFloat() < 0.45f) {
                bars.add("$shown,V7")
                prev = "V7"
            } else {
                bars.add(shown)
                prev = cur
            }
        }
        val kind = if (minor) "短調・確率でつないだ動き" else "切ない長調・確率でつないだ動き"
        return Prog(
            "gen5", "生成進行（$kind）", "Generated (weighted): $kind", "5度下行・ツーファイブ・♭VI→♭VII・IV→iii などを確率でつないだ進行",
            emptyList(), listOf(styleId), minor, bars.joinToString(" "), "", false, true
        )
    }
}

/** v5：テープのゆらぎ（ワウ・フラッター）と、やわらかい飽和。バッファは最初に確保するだけ */
class Tape {
    private val bl = FloatArray(256)
    private val br = FloatArray(256)
    private var w = 0
    private var ph1 = 0f
    private var ph2 = 0f
    var depthW = 0f
    var depthF = 0f
    var k = 0.3f
    var outL = 0f
    var outR = 0f

    fun process(l: Float, r: Float) {
        bl[w] = l
        br[w] = r
        ph1 += 0.55f / Dsp.SR
        if (ph1 >= 1f) ph1 -= 1f
        ph2 += 5.8f / Dsp.SR
        if (ph2 >= 1f) ph2 -= 1f
        val d = 40f + depthW * Dsp.sinT(ph1) + depthF * Dsp.sinT(ph2)
        val pos = (w + 256).toFloat() - d
        val i0 = pos.toInt()
        val fr = pos - i0.toFloat()
        val a = i0 and 255
        val b = (i0 + 1) and 255
        val yl = bl[a] + (bl[b] - bl[a]) * fr
        val yr = br[a] + (br[b] - br[a]) * fr
        outL = yl / (1f + k * abs(yl))
        outR = yr / (1f + k * abs(yr))
        w = (w + 1) and 255
    }
}
