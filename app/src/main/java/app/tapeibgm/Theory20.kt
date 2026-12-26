package app.tapeibgm

import kotlin.math.abs
import kotlin.math.log2
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * v20：v19 の上の、音楽理論にもとづく作り直し（旋法・ユークリッドのリズム・声部の進み方・構成の起伏）。
 * 判断は h10（salt 2000 番台）だけで、古い Random は引かない。理論の計算はトラックごとに 1 回だけ。
 * ver≤19 はこのファイルを通らない。
 */
class Trk20(
    val key: Int,
    /** 0 エオリアン 1 フリジアン 2 ドリアン */
    val mode: Int,
    /** モチーフ（1 小節目）。off は根音からの半音（音階の中だけ） */
    val motif: HookPat,
    /** 2 小節のモチーフの 2 小節目（なければ null） */
    val motifB: HookPat?,
    /** 4 小節目と 8 小節目の応答 */
    val resp1: HookPat,
    val resp2: HookPat,
    /** 応答の最後の音をディレイへ投げる */
    val throw1: Boolean,
    val throw2: Boolean,
    /** 応答で和音を転回するステップ（-1 はなし。DUB STAB だけ） */
    val inv1: Int,
    val inv2: Int,
    /** 主和音の積み方（MIDI・低い順の 4 音） */
    val tonicChord: IntArray,
    /** となりの和音（なければ null） */
    val nearChord: IntArray?,
    /** 飾りを足していく順番 */
    val order: IntArray,
    /** キックの胴の高さ（Hz） */
    val kickHz: Float,
    /** 合いの手の高さ（根音からの半音） */
    val counterInt: Int,
    /** v24：型のフックを使っている */
    val refHook: Boolean = false,
    /** v24：型の pad（和音をいつも長く伸ばす） */
    val longStab: Boolean = false
) {
    /** 特徴の音（根音からの半音） */
    val color: Int get() = COLOR[mode]

    val modeName: String get() = MODE_NAMES[mode]

    /** この小節のモチーフ */
    fun patAt(rb: Int): HookPat = when {
        rb % 8 == 3 -> resp1
        rb % 8 == 7 -> resp2
        rb % 2 == 1 -> motifB ?: motif
        else -> motif
    }

    companion object {
        val MODE_NAMES = arrayOf("AEOLIAN", "PHRYGIAN", "DORIAN")
        private val SCALES = arrayOf(
            intArrayOf(0, 2, 3, 5, 7, 8, 10),
            intArrayOf(0, 1, 3, 5, 7, 8, 10),
            intArrayOf(0, 2, 3, 5, 7, 9, 10)
        )
        private val COLOR = intArrayOf(8, 1, 9)

        /** 16 分の拍の重み（Longuet-Higgins & Lee） */
        private val W = intArrayOf(0, -4, -3, -4, -2, -4, -3, -4, -1, -4, -3, -4, -2, -4, -3, -4)

        fun of(p: Plan18, t: Track18): Trk20 = t.x20 ?: apply(p.seed, t, p.melodyOn)

        /** トラックを v20 に整える（モチーフ・打楽器の並び・低音の合わせ）。古い乱数は引かない */
        fun apply(seed: Long, t: Track18, melodic: Boolean): Trk20 {
            val key = StreamGen.mix(seed xor 0x20A1L, t.idx).toInt()
            val x19 = t.x19 ?: Trk19(seed, t).also { t.x19 = it }

            // 旋法：おやすみ・ディープは暗すぎないもの、ノリはフリジアン寄り
            val mu = h10(0, key, 2000)
            val pa: Float
            val pp: Float
            if (t.mood == 4 || t.mood == 5) {
                pa = 0.55f
                pp = 0.15f
            } else if (t.mood == 2) {
                pa = 0.35f
                pp = 0.50f
            } else {
                pa = 0.45f
                pp = 0.35f
            }
            val rf = t.x24
            val mode = rf?.mode ?: if (mu < pa) 0 else if (mu < pa + pp) 1 else 2
            val scale = SCALES[mode]
            val color = COLOR[mode]

            // v24：型にフックがあれば、声・リズム・高さは型から
            val refPat = rf?.hookPattern(scale)
            if (refPat != null && rf != null) {
                t.hookAi = null
                t.hookNum = -1
                t.hookTy = rf.hookVoice
            }
            val src = if (refPat != null && rf != null) HookPat(refPat.first, refPat.second, rf.hookVoice, t.hook.delay) else t.hook
            val ty = src.voice.coerceIn(0, 3)
            val ai = t.hookAi != null

            // リズム：AI のフックはそのまま。組み込みはユークリッドのリズムから「中くらいのシンコペーション」を選ぶ
            val mask = if (ai || refPat != null) maskOf(src.vel) else rhythm(ty, t.mood, key)
            val vel = IntArray(16)
            for (s in 0 until 16) {
                if ((mask shr s) and 1 == 0) continue
                vel[s] = if (ai || refPat != null) src.vel[s] else accent(s, key)
            }

            // 高さ
            val off = IntArray(16)
            if (ty != 0) {
                if (refPat != null) {
                    for (s in 0 until 16) off[s] = src.off[s]
                } else if (ai) {
                    for (s in 0 until 16) if (vel[s] > 0) off[s] = snap(src.off[s], scale)
                } else if (ty == 3) {
                    arp(vel, off, melodic, key)
                } else {
                    melody(vel, off, mode, melodic, Hk18.rootMidi(ty, t.tonic), key)
                }
            }

            // ディレイ：こだまが、フックの空いた 16 分にいちばん多く落ちる長さ
            val delay = delayFor(vel, src.delay)
            val motif = HookPat(vel, off, ty, delay)

            // 応答（4 小節目・8 小節目）と、2 小節のモチーフ
            val v1 = (h10(1, key, 2020) * 4f).toInt().coerceIn(0, 3)
            val v2 = (v1 + 1 + (h10(2, key, 2020) * 3f).toInt().coerceIn(0, 2)) % 4
            val r1 = respond(motif, v1, color, key, 1)
            val r2 = respond(motif, v2, color, key, 2)
            var motifB = if (h10(3, key, 2021) < 0.35f) respond(motif, (v2 + 1) % 4, color, key, 3).first else null
            // v24：pad は 2 小節に 1 回だけ
            val pad = refPat != null && rf?.pad == true
            val rest = HookPat(IntArray(16), IntArray(16), ty, delay)
            if (pad) motifB = rest

            // 和音（DUB STAB）：音階の 3 度・4 度積み。開いた並び
            val tn = ((t.tonic % 12) + 12) % 12
            var style = (h10(4, key, 2030) * 3f).toInt().coerceIn(0, 2)
            if (rf != null && rf.chordStyle >= 0) style = rf.chordStyle
            // ルートなし m9 は、9 度が長 2 度のときだけ
            if (style == 1 && scale[1] != 2) style = if (h10(5, key, 2030) < 0.5f) 0 else 2
            val degs = when (style) {
                0 -> intArrayOf(0, 4, 6, 9)
                1 -> intArrayOf(2, 4, 6, 8)
                else -> intArrayOf(0, 3, 6, 9)
            }
            val iv = IntArray(4) { scale[degs[it] % 7] + 12 * (degs[it] / 7) }
            var base = 48 + tn
            while (base + iv[0] < 50) base += 12
            while (base + iv[3] > 76) base -= 12
            val tonicChord = IntArray(4) { base + iv[it] }
            var near: IntArray? = null
            if (h10(6, key, 2031) < 0.5f) {
                val d = when (mode) {
                    0 -> if (h10(7, key, 2031) < 0.5f) 6 else 5
                    1 -> 1
                    else -> 3
                }
                val pcs = IntArray(4) { (tn + scale[(d + 2 * it) % 7]) % 12 }
                near = lead(tonicChord, pcs)
            }

            // 飾りを足していく順番（基本の順を少しだけ入れ替える）
            val order = intArrayOf(
                Micro19.HAT16, Micro19.PERC2, Micro19.OPEN, Micro19.CLAP, Micro19.GHOST, Micro19.COUNTER, Micro19.OCT, Micro19.BASSV
            )
            for (i in 0 until 5) if (h10(i, key, 2040) < 0.4f) {
                val a = order[i]
                order[i] = order[i + 1]
                order[i + 1] = a
            }

            val cu = h10(8, key, 2045)
            val counterInt = if (cu < 0.45f) x19.counterInt else if (cu < 0.75f) 7 else 12

            // 打楽器：フックといちばん重ならない型を主にする（かけ合い）
            if (t.percNum < 0) {
                var best = t.perc1
                var bo = overlap(t.perc1, mask)
                for (p in Dsg18.percPats[t.percChar.coerceIn(0, Dsg18.percPats.size - 1)]) {
                    val o = overlap(p, mask)
                    if (o < bo) {
                        bo = o
                        best = p
                    }
                }
                if (best !== t.perc1) {
                    if (best === t.perc2) t.perc2 = t.perc1
                    t.perc1 = best
                }
            } else if (overlap(t.perc2, mask) < overlap(t.perc1, mask)) {
                val a = t.perc1
                t.perc1 = t.perc2
                t.perc2 = a
            }
            // 音程のある打楽器は、音階から外れないようにオクターブ単位だけ
            if (t.percPm != 1f) t.percPm = if (t.percPm > 0f) 2f.pow(log2(t.percPm).roundToInt()) else 1f

            val x = Trk20(
                key, mode, motif, motifB, if (pad) rest else r1.first, if (pad) rest else r2.first,
                h10(9, key, 2022) < 0.5f, h10(10, key, 2022) < 0.5f, r1.second, r2.second,
                tonicChord, near, order, kickTune(t), counterInt, refPat != null, pad
            )
            t.hook = motif
            t.x20 = x
            return x
        }

        private fun maskOf(vel: IntArray): Int {
            var m = 0
            for (s in 0 until 16) if (vel[s] > 0) m = m or (1 shl s)
            return m
        }

        private fun euclid(k: Int, rot: Int): Int {
            var m = 0
            for (i in 0 until 16) {
                val j = (i + rot) % 16
                if ((j + 1) * k / 16 != j * k / 16) m = m or (1 shl i)
            }
            return m
        }

        /** Longuet-Higgins & Lee のシンコペーションの量 */
        private fun syncopation(mask: Int): Int {
            var sum = 0
            for (n in 0 until 16) {
                if ((mask shr n) and 1 == 0) continue
                var r = -100
                var j = 1
                while (j < 16 && (mask shr ((n + j) % 16)) and 1 == 0) {
                    r = maxOf(r, W[(n + j) % 16])
                    j++
                }
                if (r > W[n]) sum += r - W[n]
            }
            return sum
        }

        private fun rhythm(ty: Int, mood: Int, key: Int): Int {
            val ks = when (ty) {
                0 -> intArrayOf(2, 3, 4)
                3 -> intArrayOf(6, 7, 8, 9)
                else -> intArrayOf(3, 4, 5, 6, 7)
            }
            val all = LinkedHashSet<Int>()
            for (k in ks) for (rot in 0 until 16) all.add(euclid(k, rot))
            // キックの 4 つと重なる音は 1 つまで
            var minC = 16
            for (m in all) minC = minOf(minC, (m and 0x1111).countOneBits())
            val lim = maxOf(1, minC)
            val c = all.filter { (it and 0x1111).countOneBits() <= lim }.sortedWith(compareBy<Int>({ syncopation(it) }, { it }))
            // 中くらいの 3 分の 1 から（おやすみは下寄り、ノリは上寄り）
            val n = c.size
            var lo = n / 3
            var hi = maxOf(lo + 1, minOf(n, (2 * n + 2) / 3))
            val mid = (lo + hi) / 2
            if (mood == 5) hi = maxOf(lo + 1, mid) else if (mood == 2) lo = minOf(mid, hi - 1)
            val i = lo + (h10(11, key, 2001) * (hi - lo)).toInt()
            return c[i.coerceIn(0, n - 1)]
        }

        /** 拍の重みからの強さ */
        private fun accent(s: Int, key: Int): Int {
            val w = W[s]
            val v = if (w >= -1) 100 else if (w == -2) 92 else if (w == -3) 80 else 68
            return v + ((h10(s, key, 2005) - 0.5f) * 6f).toInt()
        }

        private fun snap(x: Int, scale: IntArray): Int {
            var best = 0
            var bd = 99
            for (oct in 0..1) for (p in scale) {
                val v = p + 12 * oct
                if (v <= 12 && abs(v - x) < bd) {
                    bd = abs(v - x)
                    best = v
                }
            }
            return best
        }

        /** 和音の音を上り・下り・往復 */
        private fun arp(vel: IntArray, off: IntArray, melodic: Boolean, key: Int) {
            val set = if (!melodic) intArrayOf(0, 7, 12)
            else if (h10(12, key, 2010) < 0.5f) intArrayOf(0, 3, 7, 12) else intArrayOf(0, 7, 10, 12)
            val n = set.size
            val seq = when ((h10(13, key, 2010) * 3f).toInt()) {
                0 -> set
                1 -> IntArray(n) { set[n - 1 - it] }
                else -> IntArray(2 * n - 2) { if (it < n) set[it] else set[2 * n - 2 - it] }
            }
            var i = 0
            for (s in 0 until 16) if (vel[s] > 0) {
                off[s] = seq[i % seq.size]
                i++
            }
        }

        private fun leap(a: Int, b: Int): Boolean = abs(a - b) > 7 && !((a == 0 && b == 12) || (a == 12 && b == 0))

        /** 強い拍は和音の音、弱い拍に色の音を 1 回まで（次の音で解決する）。根音が半分以上・3 種類まで */
        private fun melody(vel: IntArray, off: IntArray, mode: Int, melodic: Boolean, rootMidi: Int, key: Int) {
            val color = COLOR[mode]
            val u0 = h10(14, key, 2011)
            val pal = if (melodic) {
                when ((u0 * 4f).toInt()) {
                    0 -> intArrayOf(7, 3)
                    1 -> intArrayOf(7, 10)
                    2 -> intArrayOf(3, 10)
                    else -> intArrayOf(7, color)
                }
            } else {
                when ((u0 * (if (mode == 1) 4f else 3f)).toInt()) {
                    0 -> intArrayOf(7)
                    1 -> intArrayOf(3)
                    2 -> intArrayOf(10)
                    else -> intArrayOf(color)
                }
            }
            val st = (0 until 16).filter { vel[it] > 0 }
            val n = st.size
            if (n == 0) return
            val v = IntArray(n)
            var colorAt = -1
            for (i in 1 until n) {
                val u = h10(st[i], key, 2012)
                v[i] = if (W[st[i]] >= -2) {
                    if (u < 0.6f) 0 else if (u < 0.82f) (if (pal.contains(7)) 7 else 0) else 12
                } else {
                    if (u < 0.35f) 0 else pal[(((u - 0.35f) / 0.65f) * pal.size).toInt().coerceIn(0, pal.size - 1)]
                }
                if (v[i] == color) {
                    // 色の音は弱い拍に 1 回だけ
                    if (colorAt < 0 && W[st[i]] < -2) colorAt = i else v[i] = 0
                }
            }
            var resAt = -1
            if (colorAt >= 0 && n > 1) {
                resAt = (colorAt + 1) % n
                v[resAt] = if (color != 1 && pal.contains(7)) 7 else 0
            }
            // 根音を半分以上に
            var roots = v.count { it % 12 == 0 }
            for (pass in 0..1) for (i in n - 1 downTo 0) {
                if (roots * 2 >= n) break
                if (i == colorAt || i == resAt || v[i] % 12 == 0) continue
                if (pass == 0 && W[st[i]] >= -2) continue
                v[i] = 0
                roots++
            }
            if (roots * 2 < n && colorAt >= 0) {
                v[colorAt] = 0
                if (resAt >= 0) v[resAt] = 0
            }
            // 7 半音より大きい跳躍は、根音とオクターブの間だけ（音域は低くしすぎない）
            val low = maxOf(-5, 36 - rootMidi)
            for (i in 1 until n) {
                if (!leap(v[i - 1], v[i])) continue
                val c = intArrayOf(v[i] - 12, v[i] + 12).firstOrNull { it >= low && it <= 12 && !leap(v[i - 1], it) }
                v[i] = c ?: v[i - 1]
            }
            if (n > 1 && leap(v[n - 1], v[0])) {
                val c = intArrayOf(v[n - 1] - 12, v[n - 1] + 12)
                    .firstOrNull { it >= low && it <= 12 && !leap(it, v[0]) && !leap(v[n - 2], it) }
                v[n - 1] = c ?: v[0]
            }
            for (i in 0 until n) off[st[i]] = v[i]
        }

        private fun delayFor(vel: IntArray, cur: Int): Int {
            // Hk18.delayBeats の並び（付点 8 分・8 分・付点 4 分・4 分）の 16 分の数
            val d = intArrayOf(3, 2, 6, 4)
            val sc = IntArray(4) { i -> (0 until 16).count { vel[it] > 0 && vel[(it + d[i]) % 16] == 0 } }
            var best = cur.coerceIn(0, 3)
            for (i in 0 until 4) if (sc[i] > sc[best]) best = i
            return best
        }

        /**
         * 応答の小節：0 最後の音をオクターブ上へ（和音は転回） 1 最後の音を 5 度へ 2 弱い音を 16 分うしろへ 3 音を 1 つ抜く。
         * できない型は次の型を試す。戻り値の 2 つめは転回するステップ（-1 はなし）。
         */
        private fun respond(a: HookPat, want: Int, color: Int, key: Int, salt: Int): Pair<HookPat, Int> {
            val vel = a.vel.copyOf()
            val off = a.off.copyOf()
            val st = (0 until 16).filter { vel[it] > 0 }
            var inv = -1
            if (st.size < 2) return Pair(a, inv)
            val last = st[st.size - 1]
            val prev = off[st[st.size - 2]]
            val first = off[st[0]]
            for (k in 0 until 4) {
                val v = (want + k) % 4
                var done = false
                if (v == 0 || v == 1) {
                    if (a.voice == 0) {
                        if (v == 0) {
                            inv = last
                            done = true
                        }
                    } else {
                        val to = if (v == 0) 12 else 7
                        if (off[last] != to && off[last] != color && !leap(prev, to) && !leap(to, first)) {
                            off[last] = to
                            done = true
                        }
                    }
                } else if (v == 2) {
                    val c = st.filter { it != st[0] && W[it] <= -3 && it < 15 && vel[it + 1] == 0 && (it + 1) % 4 != 0 }
                    if (c.isNotEmpty()) {
                        val s = c[(h10(salt, key, 2023) * c.size).toInt().coerceIn(0, c.size - 1)]
                        vel[s + 1] = vel[s]
                        off[s + 1] = off[s]
                        vel[s] = 0
                        off[s] = 0
                        done = true
                    }
                } else if (st.size >= 3) {
                    // 色の音の解決先は抜かない
                    val c = (1 until st.size).filter { a.voice == 0 || off[st[it - 1]] != color }.map { st[it] }
                    val weak = c.filter { W[it] <= -3 }
                    val pool = if (weak.isNotEmpty()) weak else c
                    if (pool.isNotEmpty()) {
                        val s = pool[(h10(salt, key, 2024) * pool.size).toInt().coerceIn(0, pool.size - 1)]
                        vel[s] = 0
                        off[s] = 0
                        done = true
                    }
                }
                if (done) break
            }
            return Pair(HookPat(vel, off, a.voice, a.delay), inv)
        }

        /** 声部をいちばん小さく動かして、次の和音の音へ */
        private fun lead(from: IntArray, pcs: IntArray): IntArray {
            var best = from
            var bc = Int.MAX_VALUE
            for (a in 0 until 4) for (b in 0 until 4) for (c in 0 until 4) for (d in 0 until 4) {
                if (a == b || a == c || a == d || b == c || b == d || c == d) continue
                val pick = intArrayOf(pcs[a], pcs[b], pcs[c], pcs[d])
                val to = IntArray(4) { near(from[it], pick[it]) }
                var cost = 0
                for (i in 0 until 4) cost += abs(to[i] - from[i])
                for (i in 0 until 4) for (j in i + 1 until 4) if (to[i] == to[j]) cost += 100
                if (cost < bc) {
                    bc = cost
                    best = to
                }
            }
            return best.sortedArray()
        }

        private fun near(from: Int, pc: Int): Int {
            var x = from + ((((pc - from) % 12) + 18) % 12) - 6
            while (x < 50) x += 12
            while (x > 76) x -= 12
            return x
        }

        private fun overlap(p: IntArray, mask: Int): Float {
            var n = 0
            var o = 0
            for (s in 0 until 16) if (p[s] > 0) {
                n++
                if ((mask shr s) and 1 == 1) o++
            }
            return if (n == 0) 1f else o.toFloat() / n.toFloat()
        }

        /** キックの胴を、キーの根音か 5 度（43.6〜58.3Hz）のうち元の設計にいちばん近い高さへ */
        private fun kickTune(t: Track18): Float {
            val orig = 69f + 12f * log2(Dsg18.kickP[t.kickD.coerceIn(0, Dsg18.kickP.size - 1)][1] / 440f)
            var best = -1
            for (m in 29..34) {
                val i = (((m - t.bassMidi()) % 12) + 12) % 12
                if (i != 0 && i != 7) continue
                if (best < 0 || abs(m - orig) < abs(best - orig)) best = m
            }
            return if (best < 0) 0f else Dsp.mtof(best)
        }

        /** 和音を E18.ch に詰める（最低音からの半音 6 ビット×4。長く伸ばす印つき） */
        fun pack(notes: IntArray, long: Boolean): Int {
            var c = 1 shl 30
            if (long) c = c or (1 shl 27)
            for (i in 0 until 4) c = c or (((notes[i] - notes[0]) and 63) shl (6 * i))
            return c
        }
    }
}

/** v20 の構成：区間の起伏に合わせて、飾りを 8 小節ごとに 1 つずつ足す・引く（後から足したものから引く） */
object Micro20 {
    private fun frac(x: Int, a: Int, b: Int): Float = ((x - a).toFloat() / maxOf(1, b - a).toFloat()).coerceIn(0f, 1f)

    private fun energy(t: Track18, rb: Int): Float = when {
        rb < t.tIntro -> 0.2f
        rb < t.tHook -> 0.2f + 0.2f * frac(rb, t.tIntro, t.tHook)
        rb < t.tG1 -> 0.4f + 0.2f * frac(rb, t.tHook, t.tG1)
        rb < t.tBrk -> 0.6f + 0.1f * sin((rb - t.tG1) * 6.2831855f / 32f)
        rb < t.tDrop -> 0.35f
        rb < t.tOut -> if (t.tDrop > t.tBrk && rb < t.tDrop + 16) 0.9f else 0.75f
        else -> 0.6f - 0.4f * frac(rb, t.tOut, t.tMix)
    }

    /** いまの小節の状態（形は Micro19 と同じ）。ミックス中・ブレイクは null */
    fun at(p: Plan18, t: Track18, rb: Int): Micro19? {
        if (rb < t.tIntro || rb >= t.tMix || (rb >= t.tBrk && rb < t.tDrop)) return null
        val y = Trk20.of(p, t)
        val x = Trk19.of(p, t)
        val m = Micro19()
        m.key = y.key
        m.blk = rb / 4
        val free = intArrayOf(7, 11, 15, 3)
        val pat = Dsg18.bassPat[t.bassD]
        val s0 = (h10(0, y.key, 2060) * free.size).toInt().coerceIn(0, free.size - 1)
        for (i in free.indices) {
            val s = free[(s0 + i) % free.size]
            if (pat[s] == 0) {
                m.bassStep = s
                break
            }
        }
        // v22：オープンハットを先に足す。鳴らない飾り（ベースの飾り・常に鳴るクラップなど）は数えない
        val z = if (p.ver >= 22) Trk22.of(p, t) else null
        val order = if (z == null) y.order
        else intArrayOf(Micro19.OPEN) + y.order.filter { it != Micro19.OPEN && it != Micro19.BASSV && it != Micro19.OCT }.toIntArray()
        val elig = order.filter {
            if (z != null && ((it == Micro19.CLAP && (z.softClap || z.ref != null)) || (it == Micro19.COUNTER && z.hookMode != 0))) false
            else when (it) {
                Micro19.HAT16 -> (1 until 16 step 2).any { s -> t.hatPat[s] == 0 }
                Micro19.CLAP -> x.clapPat >= 0
                Micro19.GHOST -> Mood18.mul[t.mood][4] > 0f
                Micro19.COUNTER -> x.counterLen > 0
                Micro19.BASSV -> m.bassStep >= 0
                else -> true
            }
        }
        val sleep = t.mood == 5 || p.mode() == 5
        val max = if (sleep) 2 else if (t.mood == 2) 5 else 4
        val mul = if (sleep) 0.6f else if (t.mood == 2) 1.1f else 1f
        // v24：型の changeBars で、飾りを動かす間隔を変える
        val span = z?.ref?.changeBars ?: 8
        fun target(g: Int): Int = (energy(t, g * span + span / 2) * mul * max).roundToInt().coerceIn(0, minOf(max, elig.size))
        val first = t.tIntro / span
        val cur = rb / span
        var c = target(first)
        var prev = c
        for (g in first + 1..cur) {
            prev = c
            val tg = target(g)
            if (tg > c) c++ else if (tg < c) c--
        }
        // 出し入れは 8 小節の区切りの最初の 1 小節だけ（後半の 4 小節は変化なし）
        if (rb % span >= 4) prev = c
        for (i in 0 until minOf(c, elig.size)) m.on[elig[i]] = true
        for (i in 0 until minOf(prev, elig.size)) m.prevOn[elig[i]] = true
        // フィルはフレーズの終わりだけ
        if (!sleep) {
            if (rb % 16 == 15) m.fill = 3
            else if (rb % 8 == 7 && h10(rb, y.key, 2050) < 0.5f) m.fill = if (h10(rb, y.key, 2051) < 0.5f) 1 else 2
        }
        return m
    }

    /** v20 のフック 1 小節ぶん。cut・send は Gen18 で決めた、この小節のフィルターとディレイの量 */
    fun hook(
        t: Track18, y: Trk20, x: Trk19, rb: Int, t0: Int, step: Double, level: Float,
        cut: Float, send: Float, tension: Boolean, out: ArrayList<E18>
    ) {
        val inBrk = rb >= t.tBrk && rb < t.tDrop
        val drop1 = rb == t.tDrop && t.tDrop > t.tBrk
        val pat = y.patAt(rb)
        val stab = pat.voice == 0
        val throwOn = (rb % 8 == 3 && y.throw1) || (rb % 8 == 7 && y.throw2)
        val invAt = if (rb % 8 == 3) y.inv1 else if (rb % 8 == 7) y.inv2 else -1
        var last = -1
        for (s in 0 until 16) if (pat.vel[s] > 0) last = s
        val near = y.nearChord
        var chord = y.tonicChord
        if (near != null && rb >= t.tDrop && rb < t.tOut && ((rb - t.tDrop) / 8) % 2 == 1) chord = near
        for (s in 0 until 16) {
            var c = pat.vel[s]
            // DROP の 1 拍目は、主和音・根音で着地する
            val land = drop1 && s == 0
            if (land && c == 0) c = 100
            if (c == 0) continue
            var midi: Int
            var ch = 0
            if (stab) {
                var notes = chord
                if (s == invAt) {
                    val up = intArrayOf(notes[1], notes[2], notes[3], notes[0] + 12)
                    if (up[3] <= 76) notes = up.also { it.sort() }
                }
                if (inBrk) {
                    // ブレイク：上に色の音を足して、長く伸ばす
                    var top = notes[2] + 1
                    while (top <= 76 && (((top - t.tonic - y.color) % 12) + 12) % 12 != 0) top++
                    if (top <= 76) notes = intArrayOf(notes[0], notes[1], notes[2], top)
                }
                midi = notes[0]
                ch = Trk20.pack(notes, inBrk || y.longStab)
            } else {
                var off = pat.off[s]
                if (land && off % 12 != 0) off = 0
                // ブレイクの終わりの 4 小節は、最後の音を色の音にして緊張させる
                if (inBrk && s == last && rb >= t.tDrop - 4) off = y.color
                midi = Hk18.rootMidi(pat.voice, t.tonic) + off
                if (midi > 76) midi -= 12
            }
            val curve = x.curve(rb, s)
            val pan = if (s and 1 == 0) 0.15f else -0.15f
            var sd = if (throwOn && s == last) minOf(1f, send * 2.2f) else send
            val hv = (c / 127f) * level * curve
            var ct = cut + 0.12f * x.wave(rb, s, 32f, x.cutPh) + 0.12f * ((c / 127f) * curve).coerceIn(0f, 1f) - 0.06f
            if (tension) ct += 0.2f * (s / 16f)
            if (inBrk) ct += 0.25f * ((rb - t.tBrk + s / 16f) / maxOf(1, t.tDrop - t.tBrk).toFloat())
            ct = ct.coerceIn(0.1f, 0.95f)
            sd = minOf(1f, sd * (1f + 0.35f * x.wave(rb, s, 24f, x.sdPh)))
            val tm = x.wave(rb, s, x.tmPer, x.tmPh)
            out.add(E18(t0 + (s * step).toInt(), E18.HOOK, hv, midi.toFloat(), ct, sd, pan, pat.voice, tm, ch))
        }
    }
}
