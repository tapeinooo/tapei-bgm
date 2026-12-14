package app.tapeibgm

import kotlin.math.abs
import kotlin.random.Random

/** 鳴らす予定の 1 音。t は曲の頭からのサンプル位置 */
class Evt(
    val t: Int,
    val kind: Int, // 0=ドラム 1=ピッチのある音
    val a: Int,    // ドラムの種類 / 音色
    val midi: Int,
    val vel: Float,
    val len: Int,
    val pan: Float
)

/** 和音の並べ方（なるべく前の和音から近い転回形を選ぶ） */
object Voicing {
    /** pcs は音の低い順に積む順番のピッチクラス。lo〜hi の範囲に収める */
    fun lead(pcs: IntArray, prev: IntArray, lo: Int, hi: Int): IntArray {
        val n = pcs.size
        if (n == 0) return IntArray(0)
        var best: IntArray? = null
        var bestCost = Float.MAX_VALUE
        for (rot in 0 until n) {
            val base = lo + (((pcs[rot] - lo) % 12) + 12) % 12
            val arr = IntArray(n)
            var cur = base
            arr[0] = cur
            for (j in 1 until n) {
                val pc = pcs[(rot + j) % n]
                var m = cur + 1
                while (m % 12 != pc) m++
                arr[j] = m
                cur = m
            }
            if (arr[n - 1] > hi + 4) continue
            var cost = 0f
            if (prev.isNotEmpty()) {
                val k = if (prev.size < n) prev.size else n
                for (j in 0 until k) cost += abs(arr[j] - prev[j]).toFloat()
                cost += abs(n - prev.size) * 2f
            } else {
                var sum = 0
                for (x in arr) sum += x
                cost = abs(sum.toFloat() / n - (lo + hi) / 2f)
            }
            // 低い音が近すぎると濁るので避ける。2 度のぶつかりも少し避ける
            for (j in 0 until n - 1) {
                val gap = arr[j + 1] - arr[j]
                if (gap == 1) cost += 5f
                else if (gap == 2) cost += 1.5f
                if (arr[j] < 55 && gap < 4) cost += 6f
            }
            if (arr[n - 1] > hi) cost += 4f
            if (cost < bestCost) {
                bestCost = cost
                best = arr
            }
        }
        if (best != null) return best
        // どれも収まらなかったときは最初の並べ方
        val arr = IntArray(n)
        var cur = lo + (((pcs[0] - lo) % 12) + 12) % 12
        arr[0] = cur
        for (j in 1 until n) {
            var m = cur + 1
            while (m % 12 != pcs[j]) m++
            arr[j] = m
            cur = m
        }
        return arr
    }

    /** コードの構成音（積む順）。rootless ならルートを省く */
    fun toneSet(chord: Theory.Chord, rootless: Boolean): IntArray {
        val iv = Theory.intervals(chord.qual)
        val list = ArrayList<Int>()
        for (x in iv) list.add(x)
        if (rootless && list.size >= 4) list.removeAt(0)
        if (list.size > 4) {
            val i = list.indexOfFirst { it % 12 == 7 }
            if (i >= 0) list.removeAt(i)
        }
        list.sortBy { it % 12 }
        val out = IntArray(list.size)
        for (i in list.indices) out[i] = (chord.root + list[i]) % 12
        return out
    }
}

/** 小節ごとの演奏データを作る（seed と小節番号だけで決まる） */
class BarGenerator(private val plan: SongPlan) {
    private var prevKeys = IntArray(0)
    private var prevPad = IntArray(0)
    private var prevArp = IntArray(0)

    private fun fit(s: String, n: Int): String = if (s.length >= n) s.substring(0, n) else s.padEnd(n, '.')

    fun generate(bar: Int, out: ArrayList<Evt>) {
        val si = plan.sectionIndexOfBar(bar)
        val sec = plan.sections[si]
        val barIn = bar - sec.startBar
        val rng = Random(plan.seed * 1000003L + bar.toLong() * 7919L + 17L)
        val spb = plan.spb
        val slots = sec.rp.byBar[barIn % sec.rp.bars]
        val start = plan.barStart(bar)
        val ss = plan.stepSamples
        val swing = plan.swing
        val st = plan.style
        val v2 = plan.ver >= 2

        fun tAt(step: Int, jitMs: Float): Int {
            var t: Double = start + step * ss
            if (step % 2 == 1) t += swing * ss
            t += ((rng.nextFloat() * 2f - 1f) * jitMs * 44.1f).toDouble()
            return if (t < 0.0) 0 else t.toInt()
        }

        val tf: (Int, Float) -> Int = { s, j -> tAt(s, j) }

        // ---- ドラム ----
        if (sec.active[0]) {
            val dropped = barIn == sec.dropBar
            val lv = floatArrayOf(0.75f, 0.9f, 1f)[sec.level]
            // v2：ビルドアップの最後 4 小節はスネアロールにするので通常のスネア・クラップは鳴らさない／ドラムだけではハイハットを抜くことがある
            val rollBar = v2 && sec.mode == 2 && sec.bars - 1 - barIn <= 3
            val dropHat = v2 && sec.mode == 1 && rng.nextFloat() < 0.2f
            if (!dropped) {
                for (inst in 0 until Dr.COUNT) {
                    if (rollBar && (inst == Dr.SNARE || inst == Dr.CLAP)) continue
                    if (dropHat && (inst == Dr.HAT || inst == Dr.OHAT || inst == Dr.SHAKER)) continue
                    val arr = sec.drums.vel[inst]
                    for (s in 0 until spb) {
                        val v = arr[s]
                        if (v <= 0f) continue
                        val vel = v * lv * (0.88f + 0.24f * rng.nextFloat()) * st.drumGain
                        val jit = if (v < 0.5f) 7f else 3f
                        out.add(Evt(tAt(s, jit), 0, inst, 0, vel, 0, drumPan(inst, s)))
                    }
                }
                if (barIn % 4 == 3 && !plan.waltz && sec.level >= 1 && rng.nextFloat() < 0.4f) {
                    val extra = intArrayOf(7, 10, 11, 14)[rng.nextInt(4)]
                    if (sec.drums.vel[Dr.KICK].any { it > 0f }) {
                        out.add(Evt(tAt(extra, 3f), 0, Dr.KICK, 0, 0.55f * lv * st.drumGain, 0, 0f))
                    }
                    if (sec.drums.vel[Dr.HAT].any { it > 0f }) {
                        out.add(Evt(tAt(rng.nextInt(spb), 5f), 0, Dr.HAT, 0, 0.35f, 0, drumPan(Dr.HAT, extra)))
                    }
                }
                if (sec.fill && barIn == sec.bars - 1 && sec.level >= 1) {
                    val n = if (plan.waltz) 3 else 4
                    val inst = if (sec.drums.vel[Dr.SNARE].any { it > 0f }) Dr.SNARE else Dr.RIM
                    for (i in 0 until n) {
                        val s = spb - n + i
                        out.add(Evt(tAt(s, 2f), 0, inst, 0, (0.3f + 0.15f * i) * st.drumGain, 0, 0f))
                    }
                }
            }
            if (v2) drumExtras(sec, barIn, start, rng, out, lv)
        }

        // ---- 和音・ベースなど ----
        val all = sec.rp.slots
        for (slot in slots) {
            val chord = slot.chord
            val s0 = slot.startStep
            val ls = slot.lenSteps
            val nextRoot = all[(slot.index + 1) % all.size].chord.bassPc()
            val slotSamples = (ls * ss).toInt()

            if (sec.active[1]) bassEvents(sec, barIn, chord, nextRoot, s0, ls, rng, out, tf)

            val bassOn = sec.active[1]
            if (sec.active[2]) {
                val pcs = Voicing.toneSet(chord, plan.rootless && bassOn)
                val vc = Voicing.lead(pcs, prevKeys, 52, 70)
                prevKeys = vc
                // スーパーソウは重いので、同時に鳴らす音は 4 つまで
                val vk = if (v2 && plan.keysPatch == Patch.SUPERSAW && vc.size > 4) vc.copyOf(4) else vc
                keysEvents(sec, vk, s0, ls, rng, out, tf, bar)
            }
            if (sec.active[3]) {
                var pcs = Voicing.toneSet(chord, bassOn)
                if (pcs.size > 4) pcs = pcs.copyOf(4)
                val vc = Voicing.lead(pcs, prevPad, 46, 62)
                prevPad = vc
                for (k in vc.indices) {
                    val pan = if (k % 2 == 0) -0.35f else 0.35f
                    out.add(Evt(tAt(s0, 4f) + k * 120, 1, plan.padPatch, vc[k], 0.5f, slotSamples + 2000, pan))
                }
            }
            if (sec.active[4]) {
                val pcs = Voicing.toneSet(chord, true)
                val vc = Voicing.lead(pcs, prevArp, 60, 76)
                prevArp = vc
                val mode = Comp.ARP_UP + (sec.startBar / 4 + barIn / 4) % 3
                if (v2 && st.struct == 4) {
                    // ミニマル・ミュージック：同じ音形をずらして重ねる 2 本目
                    minimalEvents(sec, bar, plan.arpPatch, vc, s0, ls, 1, 0.42f, 0.35f, out, tf)
                } else {
                    arpEvents(plan.arpPatch, mode, vc, sec.arpRate, s0, ls, 0.5f, rng, out, tf)
                }
            }
            if (sec.active[5] && ls >= 8) {
                val n = rng.nextInt(3)
                val tones = chord.pcs()
                for (i in 0 until n) {
                    val step = s0 + 2 * rng.nextInt(ls / 2)
                    val pc = tones[rng.nextInt(tones.size)]
                    var m = 72 + (((pc - 72) % 12) + 12) % 12
                    if (rng.nextFloat() < 0.3f) m += 12
                    val pan = (rng.nextFloat() - 0.5f) * 1.2f
                    out.add(Evt(tAt(step, 6f), 1, plan.sparkPatch, m, 0.35f + 0.15f * rng.nextFloat(), (ss * 6).toInt(), pan))
                }
            }
        }
        out.sortBy { it.t }
    }

    private fun drumPan(inst: Int, step: Int): Float = when (inst) {
        Dr.HAT -> if (step % 4 < 2) -0.2f else 0.2f
        Dr.OHAT -> 0.25f
        Dr.SHAKER -> 0.35f
        Dr.RIM -> -0.15f
        Dr.BRUSH -> if (step % 4 < 2) -0.2f else 0.2f
        else -> 0f
    }

    private fun bassMidi(root: Int): Int = 28 + (((root - 28) % 12) + 12) % 12

    private fun bassEvents(
        sec: Section, barIn: Int, chord: Theory.Chord, nextRoot: Int, s0: Int, ls: Int,
        rng: Random, out: ArrayList<Evt>, tAt: (Int, Float) -> Int
    ) {
        val pat = if (barIn % 4 == 3) sec.bassAlt else sec.bassPat
        val base = bassMidi(chord.bassPc())
        val nextBase = bassMidi(nextRoot)
        val iv = Theory.intervals(chord.qual)
        val ss = plan.stepSamples
        for (tok in pat.split(",")) {
            val p = tok.split(":")
            if (p.size < 3) continue
            val step = p[0].toInt()
            if (step >= ls) continue
            val len = if (p[2] == "L") ls - step else minOf(p[2].toInt(), ls - step)
            var m = base
            when (p[1]) {
                "5" -> {
                    m = base + 7
                    if (m > 43) m -= 12
                }
                "8" -> m = if (base + 12 <= 45) base + 12 else base
                "W" -> {
                    val x = iv[1 + rng.nextInt(iv.size - 1)] % 12
                    m = base + x
                    if (m > 43) m -= 12
                }
                "A" -> {
                    m = nextBase + (if (rng.nextBoolean()) -1 else 1)
                    if (m < 28) m += 12
                    if (m > 43) m -= 12
                }
                else -> m = base
            }
            val vel = 0.8f + 0.2f * rng.nextFloat()
            out.add(Evt(tAt(s0 + step, 3f), 1, plan.bassPatch, m, vel, (len * ss * 0.92).toInt(), 0f))
        }
    }

    private fun keysEvents(
        sec: Section, vc: IntArray, s0: Int, ls: Int,
        rng: Random, out: ArrayList<Evt>, tAt: (Int, Float) -> Int, bar: Int
    ) {
        val ss = plan.stepSamples
        val patch = plan.keysPatch
        val spread = rng.nextInt(9) * 44
        when (sec.compKind) {
            Comp.SUSTAIN -> {
                val len = (ls * ss * 0.97).toInt()
                val t = tAt(s0, 4f)
                for (k in vc.indices) {
                    out.add(Evt(t + k * spread, 1, patch, vc[k], 0.5f + 0.1f * rng.nextFloat(), len, plan.keysPan))
                }
            }
            Comp.STAB -> {
                val r = fit(sec.rhythm, plan.spb)
                val hits = ArrayList<Int>()
                for (s in s0 until s0 + ls) if (r[s] != '.') hits.add(s)
                if (hits.isEmpty() || hits[0] != s0) hits.add(0, s0)
                for (i in hits.indices) {
                    val s = hits[i]
                    val c = r[s]
                    val base = when (c) {
                        'X' -> 0.78f
                        'x' -> 0.62f
                        'o' -> 0.42f
                        else -> 0.62f
                    }
                    val nextStep = if (i + 1 < hits.size) hits[i + 1] else s0 + ls
                    var lenSteps = (nextStep - s) * plan.gate
                    if (lenSteps < 1.5f) lenSteps = 1.5f
                    val len = (lenSteps * ss).toInt()
                    val t = tAt(s, 5f)
                    val vel = base * (0.9f + 0.2f * rng.nextFloat())
                    for (k in vc.indices) {
                        out.add(Evt(t + k * spread, 1, patch, vc[k], vel, len, plan.keysPan))
                    }
                }
            }
            Comp.MINIMAL -> {
                minimalEvents(sec, bar, patch, vc, s0, ls, 0, 0.5f, -0.35f, out, tAt)
            }
            else -> {
                arpEvents(patch, sec.compKind, vc, sec.arpRate, s0, ls, 0.6f, rng, out, tAt)
            }
        }
    }

    /**
     * v2：ミニマル・ミュージックの繰り返しセル（メロディではなく伴奏の模様）。
     * 音の数は 2 小節ごとに 1 つずつ増え（足し算）、line=1 の 2 本目は 2 小節ごとに 1 拍ぶんずれる（位相のずれ）
     */
    private fun minimalEvents(
        sec: Section, bar: Int, patch: Int, vc: IntArray, s0: Int, ls: Int, line: Int, vol: Float, pan: Float,
        out: ArrayList<Evt>, tAt: (Int, Float) -> Int
    ) {
        if (vc.isEmpty()) return
        val ss = plan.stepSamples
        val arr = ArrayList<Int>()
        for (x in vc) arr.add(x)
        for (x in vc) if (x + 12 <= 88) arr.add(x + 12)
        val m = arr.size
        val rate = if (sec.arpRate >= 4) 2 else sec.arpRate
        val n = 3 + (((bar - sec.startBar) / 2 + sec.phase * 2) % 6)
        val shift = if (line == 0) 0 else (bar / 2 + 1) % n
        val order = intArrayOf(0, 2, 1, 3, 2, 4, 3, 5)
        var s = s0
        while (s < s0 + ls) {
            val g = (bar * plan.spb + s) / rate
            val k = (g + shift) % n
            val idx = order[k % order.size] % m
            val accent = if (k == 0) 1f else 0.75f
            var midi = arr[idx]
            if (line == 1 && midi + 12 <= 88) midi += 12
            out.add(Evt(tAt(s, 1.5f), 1, patch, midi, vol * accent, (rate * ss * 1.7).toInt(), pan))
            s += rate
        }
    }

    /** v2：ドラムの追加ぶん（ドラムだけの変化・ビルドアップのロールとライザー・ドロップのクラッシュ・ハットのロール） */
    private fun drumExtras(sec: Section, barIn: Int, start: Int, rng: Random, out: ArrayList<Evt>, lv: Float) {
        val st = plan.style
        val ss = plan.stepSamples
        val spb = plan.spb
        val g = st.drumGain
        val hasSnare = sec.drums.vel[Dr.SNARE].any { it > 0f }
        val hasKick = sec.drums.vel[Dr.KICK].any { it > 0f }
        val hasHat = sec.drums.vel[Dr.HAT].any { it > 0f }
        fun at(step: Float): Int = (start + step * ss).toInt()
        when (sec.mode) {
            2 -> {
                if (barIn == 0 && st.electronic) {
                    out.add(Evt(at(0f), 0, Dr.RISER, 0, 0.5f * g, (sec.bars * plan.barSamples * 0.985).toInt(), 0f))
                }
                val fromEnd = sec.bars - 1 - barIn
                if (fromEnd in 0..3 && !plan.waltz) {
                    // 1/4 → 1/8 → 1/16 → 1/32 とだんだん速く、強くなる
                    val gap = when (fromEnd) {
                        3 -> 4f
                        2 -> 2f
                        1 -> 1f
                        else -> 0.5f
                    }
                    val inst = if (hasSnare) Dr.SNARE else Dr.CLAP
                    var s = 0f
                    while (s < spb) {
                        val vel = 0.22f + 0.78f * (((3 - fromEnd) * spb + s) / (4f * spb))
                        out.add(Evt(at(s), 0, inst, 0, vel * g, 0, 0f))
                        s += gap
                    }
                }
            }
            3 -> if (barIn == 0) {
                out.add(Evt(at(0f), 0, Dr.OHAT, 0, 0.9f * g, 0, 0.1f))
            }
            1 -> {
                val half = spb / 2
                if (hasKick && rng.nextFloat() < 0.5f) {
                    out.add(Evt(at((half + rng.nextInt(half)).toFloat()), 0, Dr.KICK, 0, 0.6f * lv * g, 0, 0f))
                }
                if (rng.nextFloat() < 0.4f) {
                    val inst = if (hasSnare) Dr.SNARE else Dr.RIM
                    out.add(Evt(at((1 + rng.nextInt(spb - 1)).toFloat()), 0, inst, 0, 0.22f * g, 0, 0f))
                }
                if (hasHat && rng.nextFloat() < 0.35f) {
                    out.add(Evt(at((spb - 2).toFloat()), 0, Dr.OHAT, 0, 0.5f * g, 0, 0.25f))
                }
                if (barIn % 4 == 3 && rng.nextFloat() < 0.6f) {
                    val n = if (plan.waltz) 3 else 4
                    val inst = if (hasSnare) Dr.SNARE else Dr.RIM
                    for (i in 0 until n) out.add(Evt(at((spb - n + i).toFloat()), 0, inst, 0, (0.3f + 0.15f * i) * g, 0, 0f))
                }
                if (sec.soft && st.electronic) {
                    val root = bassMidi(sec.rp.slots[0].chord.bassPc())
                    if (barIn == 0 || barIn == sec.bars / 2) {
                        out.add(Evt(at(0f), 1, Patch.SUBBASS, root, 0.45f, (spb * 2 * ss).toInt(), 0f))
                    }
                    if (sec.bars >= 4 && barIn == sec.bars - 2) {
                        out.add(Evt(at(0f), 0, Dr.RISER, 0, 0.4f * g, (2 * plan.barSamples * 0.985).toInt(), 0f))
                    }
                }
            }
        }
        // トラップ風のハイハットのロール（1/32）
        if (st.hatRoll > 0f && !plan.waltz && sec.mode != 2 && sec.level >= 1 && barIn % 2 == 1 && rng.nextFloat() < st.hatRoll) {
            val n = 8
            for (j in 0 until n) {
                out.add(Evt(at(spb - 4 + j * 0.5f), 0, Dr.HAT, 0, (0.28f + 0.4f * j / n) * g, 0, if (j % 2 == 0) -0.2f else 0.2f))
            }
        }
    }

    private fun arpEvents(
        patch: Int, mode: Int, vc: IntArray, rate: Int, s0: Int, ls: Int, vol: Float,
        rng: Random, out: ArrayList<Evt>, tAt: (Int, Float) -> Int
    ) {
        if (vc.isEmpty()) return
        val ss = plan.stepSamples
        val arr = ArrayList<Int>()
        for (x in vc) arr.add(x)
        for (x in vc) if (x + 12 <= 88) arr.add(x + 12)
        val n = arr.size
        var i = 0
        var s = s0
        while (s < s0 + ls) {
            val idx = when (mode) {
                Comp.ARP_DOWN -> n - 1 - (i % n)
                Comp.ARP_RND -> rng.nextInt(n)
                else -> i % n
            }
            val accent = if (s % 4 == 0) 1f else 0.8f
            val len = (rate * ss * 1.8).toInt()
            out.add(Evt(tAt(s, 4f), 1, patch, arr[idx], vol * accent * (0.9f + 0.2f * rng.nextFloat()), len, plan.keysPan * 0.5f))
            i++
            s += rate
        }
    }
}
