package app.tapeibgm

/**
 * v22：深いミニマル／ディープテック寄り。主役はうねる低音（3 音のベースライン）。
 * 判断は h10（salt 2200〜2299）だけで、古い Random は引かない。トラックごとに 1 回だけ決めて持つ。
 * ver≤21 はこのファイルを通らない。
 */
class Trk22(
    val key: Int,
    /** ベースの型の番号 */
    val groove: Int,
    /** 2 小節ぶん（32 ステップ）の強さ（MIDI の 0〜127。0 は休み） */
    val pat: IntArray,
    /** 2 小節ぶんの、根音からの半音 */
    val off: IntArray,
    /** ベースの胴の根音（MIDI 36〜47） */
    val root: Int,
    private val scale: IntArray,
    /** フィルだけで使う 4 つめの音（-1 はなし） */
    private val fourth: Int,
    private val glide: Boolean,
    val rumble: Boolean,
    /** 雰囲気の音（-1 なし・2 ハム・3 スタティック・4 両方） */
    val atmoType: Int,
    /** 裏の 16 分を遅らせる量（1 ステップに対する割合） */
    val swing: Float,
    val softClap: Boolean,
    /** ゴーストのリムのステップ */
    val rimStep: Int,
    /** 7 小節目で抜くもの（true クラップ・false オープンハット） */
    val muteClap: Boolean,
    /** 0 フックあり 1 ダブ・コードだけ 2 なし */
    val hookMode: Int,
    /** ダブ・コードを鳴らす位置（2 小節ぶんの 32 ステップのうち） */
    val stab: IntArray,
    /** v24：型から作ったトラックならその型（それ以外は null） */
    val ref: Ref24? = null
) {
    val name: String get() = ref?.name ?: NAMES[groove]

    /** ランブルに掛ける量 */
    val rumbleK: Float get() = ref?.rumbleK ?: if (rumble) 0.6f else 0f

    /** ベース 1 小節。4 小節で 1 まわり（2 小節目はオクターブを 1 つ根音に、4 小節目は次の根音へ歩くフィル） */
    fun bass(rb: Int, t0: Int, step: Double, level: Float, out: ArrayList<E18>, bright: Float = 0f) {
        val h = (rb % 2) * 16
        val vel = IntArray(16) { pat[h + it] }
        val of = IntArray(16) { off[h + it] }
        val cyc = rb % 4
        if (cyc == 1) {
            for (s in 0 until 16) if (vel[s] > 0 && of[s] == 12) {
                of[s] = 0
                break
            }
        }
        if (cyc == 3) fill(rb, vel, of)
        val rf = ref
        val long = rf?.longGate ?: (groove == GRAVITY)
        var prevOf = 0
        var prevF = 0f
        var glided = false
        for (s in 0 until 16) {
            if (vel[s] == 0) continue
            var nx = s + 1
            while (nx < 16 && vel[nx] == 0) nx++
            val gap = nx - s
            val len = if (rf != null) (if (long) minOf(gap, 4) * rf.gate else rf.gate)
            else if (long) minOf(gap, 7) * 0.9f
            else if (s % 4 == 0) (if (lowDown(groove)) 0.45f else 0.6f)
            else 0.95f
            val f = Dsp.mtof(root + of[s])
            var from = 0f
            // v24 の型は、高さが変わる最初の音ですべらせる
            if (glide && !glided && (if (rf != null) of[s] != prevOf else of[s] == 12) && prevF > 0f) {
                from = prevF
                glided = true
            }
            prevF = f
            prevOf = of[s]
            val gate = (len * step / Dsp.SRD).toFloat()
            out.add(E18(t0 + (s * step).toInt(), E18.BASS22, vel[s] / 127f * level, f, gate, from, bright, 0))
        }
    }

    private fun fill(rb: Int, vel: IntArray, of: IntArray) {
        val sparse = if (ref != null) (0 until 16).count { vel[it] > 0 } <= 4 else groove == MINIMAL || groove == GRAVITY
        val n = if (sparse) 2 else 4
        // 下から歩くのは、胴が 36 より下がらないキーだけ
        val up = root >= 43 && h10(rb, key, 2212) < 0.5f
        val walk = if (up) intArrayOf(scale[3] - 12, scale[4] - 12, scale[5] - 12, scale[6] - 12)
        else intArrayOf(scale[4], scale[3], scale[2], scale[1])
        // ときどき、最後の 16 分だけ半音で寄せる
        if (h10(rb, key, 2213) < 0.3f) walk[3] = if (up) -1 else 1
        val vs = intArrayOf(64, 76, 86, 96)
        for (i in 0 until n) {
            val s = 16 - n + i
            vel[s] = vs[4 - n + i]
            of[s] = walk[4 - n + i]
        }
        if (fourth >= 0 && n == 4 && vel[11] == 0) {
            vel[11] = 72
            of[11] = fourth
        }
    }

    companion object {
        private const val MINIMAL = 3
        private const val GRAVITY = 8

        val NAMES = arrayOf(
            "OFFBEAT", "ROLLING", "DRIVE", "MINIMAL", "PISTON", "HYDRAULIC", "VALVE", "TRIBAL", "GRAVITY", "FREIGHT", "MAGNETIC"
        )

        /** 16 ステップ（1 小節の型）または 32 ステップ（2 小節の型） */
        private val GROOVES = arrayOf(
            "..x...x...x...x.",
            ".xxx.xxx.xxx.xxx",
            "x...xxxxx...xxxx",
            "..x......x....x.",
            "..xx..x...xx..x.",
            ".x.xx.x..x.xx.x.",
            "..x.x.xx..x.x.xx",
            "x..x..x...x..x..",
            "..x.......x.....",
            "..x...x...x...x...x...x..x.x..xx",
            "..x..x....x..x....x..x....x.x.x."
        )

        /** ムードごとの型の重み（0 は FOCUS と同じ・1 集中 2 ノリ 3 チル 4 ディープ 5 おやすみ） */
        private val WEIGHT = arrayOf(
            floatArrayOf(1.2f, 1.2f, 0.7f, 0.8f, 1f, 1f, 1f, 0.8f, 0.5f, 1f, 1f),
            floatArrayOf(1.2f, 1.2f, 0.7f, 0.8f, 1f, 1f, 1f, 0.8f, 0.5f, 1f, 1f),
            floatArrayOf(0.5f, 2f, 1.5f, 0.2f, 1.2f, 1.5f, 1.5f, 0.8f, 0f, 1.2f, 0.8f),
            floatArrayOf(1.2f, 0.3f, 0.2f, 1.8f, 0.8f, 0.4f, 0.5f, 0.6f, 1.5f, 0.5f, 1f),
            floatArrayOf(0.7f, 0.6f, 0.4f, 0.8f, 0.8f, 0.5f, 0.6f, 1.8f, 1.6f, 0.8f, 1.4f),
            floatArrayOf(1f, 0f, 0f, 2f, 0.1f, 0f, 0f, 0.2f, 2f, 0f, 0.3f)
        )

        private val SCALES = arrayOf(
            intArrayOf(0, 2, 3, 5, 7, 8, 10),
            intArrayOf(0, 1, 3, 5, 7, 8, 10),
            intArrayOf(0, 2, 3, 5, 7, 9, 10)
        )

        private val HATS = arrayOf(
            pat18("x.xgx.x.x.xgx.xg"), pat18("g.x.g.xgg.x.g.x."), pat18("x.x.x.xgx.x.x.xg"), pat18("gxx.gxx.gxx.gxx.")
        )
        private val OPENS = arrayOf(pat18("..x...x...x...x."), pat18("..x...x...x...x."), pat18("......x.......x."))
        private val TOMS = arrayOf(
            pat18("..x..X....x..X.."), pat18("...x..x...x..X.x"), pat18("...x..x.....X..g"), pat18(".....x.x...X..x.")
        )
        private val STABS = arrayOf(intArrayOf(3), intArrayOf(6, 22), intArrayOf(11, 27), intArrayOf(3, 10), intArrayOf(6, 14, 26))

        private fun lowDown(g: Int): Boolean = g == 1 || g == 2 || g == 7

        fun keyOf(seed: Long, idx: Int): Int = StreamGen.mix(seed xor 0x22A1L, idx).toInt()

        fun of(p: Plan18, t: Track18): Trk22 = t.x22 ?: apply(p.seed, t, p.melodyOn)

        private fun pickI(h: Float, n: Int): Int = (h * n).toInt().coerceIn(0, n - 1)

        /** トラックを v22 に整える（ベースライン・ハット・打楽器・雰囲気）。古い乱数は引かない */
        fun apply(seed: Long, t: Track18, melodic: Boolean): Trk22 {
            val y = t.x20 ?: Trk20.apply(seed, t, melodic)
            val key = keyOf(seed, t.idx)
            val mood = t.mood.coerceIn(0, WEIGHT.size - 1)
            val scale = SCALES[y.mode.coerceIn(0, SCALES.size - 1)]

            val w = WEIGHT[mood]
            var sum = 0f
            for (v in w) sum += v
            var u = h10(0, key, 2200) * sum
            var groove = 0
            for (i in w.indices) {
                if (w[i] <= 0f) continue
                groove = i
                u -= w[i]
                if (u < 0f) break
            }

            // 3 音の組：根音・オクターブ＋（5 度・短 3 度・短 7 度・4 度のどれか）
            val tu = h10(0, key, 2201)
            val third = if (tu < 0.5f) 7 else if (tu < 0.67f) 3 else if (tu < 0.84f) 10 else 5
            val others = intArrayOf(3, 5, 7, 10).filter { it != third }
            val fourth = if (h10(0, key, 2205) < 0.25f) others[pickI(h10(1, key, 2205), others.size)] else -1

            val str = GROOVES[groove]
            val pat = IntArray(32)
            val off = IntArray(32)
            for (half in 0 until 2) {
                val base = if (str.length >= 32) half * 16 else 0
                val hits = (0 until 16).filter { str[base + it] == 'x' }
                val o = IntArray(16)
                for (s in hits) {
                    val r = h10(base + s, key, 2202)
                    o[s] = if (s % 4 == 0) 0
                    else if (s == 6 || s == 14) (if (r < 0.6f) 12 else 0)
                    else if (s % 2 == 1) (if (r < 0.5f) third else if (r < 0.62f) 12 else 0)
                    else (if (r < 0.15f) 12 else 0)
                }
                assign(o, hits, third)
                for (s in hits) {
                    val v = if (lowDown(groove)) {
                        if (s % 4 == 0) 68 else if (s % 4 == 2) 100 else 80
                    } else {
                        if (s % 8 == 0) 110 else if (s % 4 == 2) 90 else if (s % 4 == 0) 80 else 74
                    }
                    pat[half * 16 + s] = v
                    off[half * 16 + s] = o[s]
                }
            }

            val rumble = h10(0, key, 2220) < (if (t.mood == 4) 0.3f else 0.1f)
            val au = h10(0, key, 2240)
            val av = h10(1, key, 2240)
            val atmoType = if (au >= 0.7f) -1 else if (av < 0.4f) 2 else if (av < 0.65f) 3 else 4
            t.atmo = if (atmoType < 0) -1 else if (atmoType == 3) 1 else 0

            val hu = h10(0, key, 2230)
            val hookMode = if (hu < 0.4f) (if (h10(1, key, 2230) < 0.7f) 1 else 2)
            else if (t.hook.voice == 2 && h10(2, key, 2230) < 0.7f) 1
            else 0

            // ハット
            t.hatPat = HATS[pickI(h10(0, key, 2229), HATS.size)]
            t.openPat = OPENS[pickI(h10(1, key, 2229), OPENS.size)]
            // 打楽器：トムとシェイカーを主にして、ライドとメタルはまれに（AI の型はそのまま）
            if (t.percNum < 0) {
                val pu = h10(0, key, 2226)
                t.percChar = if (pu < 0.45f) 2 else if (pu < 0.87f) 1 else if (pu < 0.94f) 0 else 3
                val pl = if (t.percChar == 2) TOMS else Dsg18.percPats[t.percChar]
                val a = pickI(h10(0, key, 2227), pl.size)
                val b = (a + 1 + pickI(h10(0, key, 2228), pl.size - 1)) % pl.size
                t.perc1 = pl[a]
                t.perc2 = pl[b]
            }

            val rf = t.x24
            if (rf != null) return ofRef(rf, t, y, key, scale).also { t.x22 = it }

            val x = Trk22(
                key, groove, pat, off, 36 + (((t.tonic % 12) + 12) % 12), scale, fourth,
                h10(0, key, 2204) < 0.3f, rumble, atmoType,
                0.12f + 0.04f * h10(0, key, 2225),
                h10(0, key, 2222) < 0.7f,
                if (h10(0, key, 2223) < 0.5f) 5 else 15,
                h10(0, key, 2224) < 0.5f,
                hookMode,
                STABS[pickI(h10(0, key, 2231), STABS.size)]
            )
            t.x22 = x
            return x
        }

        /** v24：型のベース・ハット・打楽器・雰囲気でトラックを整える */
        private fun ofRef(rf: Ref24, t: Track18, y: Trk20, key: Int, scale: IntArray): Trk22 {
            val root = 36 + (((t.tonic % 12) + 12) % 12)
            val (pat, off) = rf.bassPattern(root, scale)
            rf.drums(t)
            t.atmo = if (rf.atmoType < 0) -1 else if (rf.atmoType == 3) 1 else 0
            val hasHook = y.refHook
            return Trk22(
                key, 1, pat, off, root, scale, -1, rf.glide, rf.rumbleK > 0f, rf.atmoType, rf.swing,
                rf.clapSteps.isNotEmpty(), if (h10(0, key, 2223) < 0.5f) 5 else 15, h10(0, key, 2224) < 0.5f,
                if (hasHook) 0 else 2, STABS[pickI(h10(0, key, 2231), STABS.size)], rf
            )
        }

        /** オクターブと 3 つめの音を必ず入れ、根音を半分以上にする */
        private fun assign(o: IntArray, hits: List<Int>, third: Int) {
            val weak = hits.filter { it % 4 != 0 }
            if (hits.size >= 2 && weak.isNotEmpty() && weak.none { o[it] == 12 }) {
                val s = weak.lastOrNull { it == 6 || it == 14 } ?: weak[weak.size - 1]
                o[s] = 12
            }
            if (hits.size >= 3 && weak.none { o[it] == third }) {
                val c = weak.firstOrNull { o[it] == 0 && it % 2 == 1 } ?: weak.firstOrNull { o[it] == 0 } ?: weak.firstOrNull()
                if (c != null) o[c] = third
            }
            var roots = hits.count { o[it] == 0 }
            for (i in hits.indices.reversed()) {
                if (roots * 2 >= hits.size) break
                val s = hits[i]
                val v = o[s]
                if (v == 0 || hits.count { o[it] == v } < 2) continue
                o[s] = 0
                roots++
            }
        }
    }
}
