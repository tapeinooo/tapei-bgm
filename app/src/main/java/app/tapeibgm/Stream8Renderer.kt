package app.tapeibgm

import kotlin.math.abs
import kotlin.math.exp

private class Nz8(private var s: Int) {
    fun next(): Float {
        var x = s
        x = x xor (x shl 13)
        x = x xor (x ushr 17)
        x = x xor (x shl 5)
        s = x
        return x * (1f / 2147483648f)
    }
}

private class Kick8 {
    private val nz = Nz8(0x1234567)
    var on = false
    private var ph = 0f
    private var fe = 0f
    private var ae = 0f
    private var fMul = 0.99f
    private var aMul = 0.999f
    private var f0 = 100f
    private var f1 = 45f
    private var vel = 0f
    private var clk = 0f
    private var clkMul = 0.9f

    fun hit(e: Ev8) {
        f0 = e.x1
        f1 = e.x2
        aMul = exp(-1.0 / (e.x3 * Dsp.SRD)).toFloat()
        fMul = exp(-1.0 / (e.x4 * Dsp.SRD)).toFloat()
        clkMul = exp(-1.0 / (0.002 * Dsp.SRD)).toFloat()
        clk = e.x5 / 100f
        fe = 1f
        ae = 1f
        vel = e.vel
        ph = 0f
        on = true
    }

    fun render(o: FloatArray, a: Int, b: Int) {
        if (!on) return
        val inv = 1f / Dsp.SR
        for (i in a until b) {
            fe *= fMul
            ae *= aMul
            val f = f1 + (f0 - f1) * fe
            ph += f * inv
            if (ph >= 1f) ph -= 1f
            var s = Dsp.sinT(ph) * ae
            if (clk > 0.001f) {
                s += nz.next() * clk
                clk *= clkMul
            }
            o[i] += s * vel * 0.62f
            if (ae < 0.0008f) {
                on = false
                break
            }
        }
    }
}

private class Bass8 {
    var on = false
    private var ph = 0f
    private var inc = 0f
    private var env = 0f
    private var aMul = 0.999f
    private var relMul = 0.99f
    private var fenv = 0f
    private var fMul = 0.999f
    private var cTop = 800f
    private var cLo = 120f
    private var vel = 0f
    private var age = 0
    private var gate = 0
    private var lp1 = 0f
    private var lp2 = 0f

    fun hit(e: Ev8) {
        inc = e.x1 / Dsp.SR
        aMul = exp(-1.0 / (e.x2 * Dsp.SRD)).toFloat()
        cTop = e.x3
        fMul = exp(-1.0 / (e.x4 * Dsp.SRD)).toFloat()
        cLo = e.x5
        gate = if (e.n < 200) 200 else e.n
        relMul = exp(-1.0 / (0.006 * Dsp.SRD)).toFloat()
        vel = e.vel
        env = 1f
        fenv = 1f
        age = 0
        on = true
    }

    fun render(o: FloatArray, a: Int, b: Int) {
        if (!on) return
        for (i in a until b) {
            ph += inc
            if (ph >= 1f) ph -= 1f
            val osc = (2f * ph - 1f) * 0.45f + Dsp.sinT(ph) * 0.9f
            fenv *= fMul
            val fc = cLo + (cTop - cLo) * fenv
            val g = fc * (6.2831855f / Dsp.SR)
            val k = g / (1f + g)
            lp1 += (osc - lp1) * k
            lp2 += (lp1 - lp2) * k
            env *= if (age < gate) aMul else relMul
            var att = 1f
            if (age < 90) att = age / 90f
            age++
            o[i] += lp2 * env * att * vel * 0.38f
            if (env < 0.0008f) {
                on = false
                break
            }
        }
    }
}

/** ハット・リム・シェイカー・トム・クラップをまとめた打楽器の声（種類は鳴らすたびに決まる） */
private class Perc8(seedN: Int) {
    private val nz = Nz8(seedN)
    var on = false
    var age = 0
    private var type = 0
    private var env = 0f
    private var aMul = 0.99f
    private var att = 0f
    private var attMul = 0f
    private var ph = 0f
    private var inc = 0f
    private var pe = 0f
    private var peMul = 0f
    private var lp = 0f
    private var lp2 = 0f
    private var vel = 0f
    private var pl = 0.7f
    private var pr = 0.7f
    private var n = 0

    fun hit(e: Ev8) {
        type = when (e.kind) {
            Ev8.HAT -> 0
            Ev8.RIM -> 1
            Ev8.SHK -> 2
            Ev8.TOM -> 3
            else -> 4
        }
        vel = e.vel
        val d = if (e.x2 < 0.004f) 0.004f else e.x2
        aMul = exp(-1.0 / (d * Dsp.SRD)).toFloat()
        env = 1f
        age = 0
        on = true
        pl = 0.7071f * (1f - 0.8f * e.pan)
        pr = 0.7071f * (1f + 0.8f * e.pan)
        att = 0f
        if (type == 2) {
            att = 1f
            attMul = exp(-1.0 / (0.003 * Dsp.SRD)).toFloat()
        }
        if (type == 1 || type == 3) {
            inc = e.x1 / Dsp.SR
            ph = 0f
            pe = 1f
            peMul = exp(-1.0 / (0.02 * Dsp.SRD)).toFloat()
        }
        n++
    }

    fun render(hl: FloatArray, hr: FloatArray, a: Int, b: Int) {
        if (!on) return
        for (i in a until b) {
            val x = nz.next()
            val s: Float
            when (type) {
                0 -> {
                    lp += (x - lp) * 0.45f
                    s = x - lp
                }
                1 -> {
                    ph += inc
                    if (ph >= 1f) ph -= 1f
                    lp += (x - lp) * 0.4f
                    s = Dsp.sinT(ph) * 0.8f + (x - lp) * env * 0.35f
                }
                2 -> {
                    lp += (x - lp) * 0.5f
                    att *= attMul
                    s = (x - lp) * (1f - att)
                }
                3 -> {
                    val f = inc * (1f + 0.35f * pe)
                    pe *= peMul
                    ph += f
                    if (ph >= 1f) ph -= 1f
                    s = Dsp.sinT(ph) * 0.9f + x * 0.05f * env * env
                }
                else -> {
                    lp += (x - lp) * 0.3f
                    lp2 += (lp - lp2) * 0.06f
                    val m = age % 352
                    val bu = if (age < 1060) 1f - m * (0.7f / 352f) else 1f
                    s = (lp - lp2) * bu * 1.6f
                }
            }
            env *= aMul
            age++
            val o = s * env * vel
            hl[i] += o * pl
            hr[i] += o * pr
            if (env < 0.0006f) {
                on = false
                break
            }
        }
    }
}

private class Stab8 {
    private val ph1 = FloatArray(5)
    private val ph2 = FloatArray(5)
    private val inc1 = FloatArray(5)
    private val inc2 = FloatArray(5)
    private var nN = 0
    var on = false
    private var env = 0f
    private var aMul = 0.999f
    private var fenv = 0f
    private var fMul = 0.999f
    private var cTop = 1800f
    private var cMin = 300f
    private var q = 0.5f
    private var low = 0f
    private var band = 0f
    private var hpLp = 0f
    private var vel = 0f
    private var pl = 0.7f
    private var pr = 0.7f
    private var age = 0

    fun hit(e: Ev8) {
        val ch = e.ch ?: return
        nN = if (ch.size > 5) 5 else ch.size
        for (k in 0 until nN) {
            val fr = mf8(ch[k]) / Dsp.SR
            inc1[k] = fr * 1.0025f
            inc2[k] = fr * 0.9975f
        }
        aMul = exp(-1.0 / (e.x2 * Dsp.SRD)).toFloat()
        fMul = exp(-1.0 / (e.x3 * Dsp.SRD)).toFloat()
        q = e.x4
        cTop = e.x1
        cMin = e.x5
        vel = e.vel
        env = 1f
        fenv = 1f
        age = 0
        pl = 0.7071f * (1f - 0.8f * e.pan)
        pr = 0.7071f * (1f + 0.8f * e.pan)
        on = true
    }

    fun render(hl: FloatArray, hr: FloatArray, st: FloatArray, a: Int, b: Int) {
        if (!on) return
        for (i in a until b) {
            var sum = 0f
            for (k in 0 until nN) {
                var p1 = ph1[k] + inc1[k]
                if (p1 >= 1f) p1 -= 1f
                ph1[k] = p1
                var p2 = ph2[k] + inc2[k]
                if (p2 >= 1f) p2 -= 1f
                ph2[k] = p2
                sum += p1 + p2
            }
            val o = (2f * sum - 2f * nN) * 0.05f
            fenv *= fMul
            env *= aMul
            var f = (cMin + (cTop - cMin) * fenv) * (6.2831855f / Dsp.SR)
            if (f > 0.5f) f = 0.5f
            low += f * band
            val high = o - low - q * band
            band += f * high
            hpLp += (low - hpLp) * 0.02f
            var g = 1f
            if (age < 90) g = age / 90f
            age++
            val y = (low - hpLp) * env * vel * g
            hl[i] += y * pl
            hr[i] += y * pr
            st[i] += y
            if (env < 0.0005f) {
                on = false
                break
            }
        }
    }
}

private class BarRec8(var t: Int, val bar: Int, val barSamples: Double, val bpm: Int, val chg: String)

/**
 * v8 の再生。トラックの区切りのない、ミニマルテクノの 1 本の流れ。
 * 状態は Plan8（フレーズごとに (seed, p) だけで決まる）。ここでは小節ごとに演奏データを作り、シンセで鳴らすだけ。
 * 効果は最小限：ごく短いルームと、スタブ（まれにベース）にだけ低音を切った短いディレイ。
 */
class Stream8Renderer(val startSeed: Long, startSeg: Int, val mask: Long) : Source {
    private val plan = Plan8(startSeed, mask)
    private val pending = ArrayList<Ev8>(512)
    private val tmp = ArrayList<Ev8>(256)
    private var head = 0
    private var bar = startSeg * 8
    private var nextT = 0.0
    private val recs = ArrayList<BarRec8>()
    private var pos = 0

    private val kick = Kick8()
    private val bass = Bass8()
    private val percs = Array(10) { Perc8(0x2545F491 + it * 7919) }
    private var pRound = 0
    private val stab = Stab8()

    private val kb = FloatArray(Dsp.MAXB)
    private val bb = FloatArray(Dsp.MAXB)
    private val hl = FloatArray(Dsp.MAXB)
    private val hr = FloatArray(Dsp.MAXB)
    private val st = FloatArray(Dsp.MAXB)

    private val reverb = Reverb(0.0f, 0.6f)
    private val delay = Delay6()
    private val tx = Nz8(0x6A09E667)

    private var cSendS = 0.15f
    private var cSendB = 0f
    private var cRoom = 0f
    private var cVinyl = 0f
    private var dhp = 0f
    private var roomLp = 0f
    private var pop = 0f
    private var dcXL = 0f
    private var dcYL = 0f
    private var dcXR = 0f
    private var dcYR = 0f
    private var fadeN = 0

    init {
        plan.advanceTo(startSeg)
        reverb.tune(0.0f, 0.6f)
        delay.fb = 0.28f
        delay.damp = 0.4f
        delay.setTime((plan.dBeats * 60.0 / plan.bpm * Dsp.SRD).toFloat())
    }

    /** ⏭：次のフレーズの区切りで、いくつかの層がまとめて変わる */
    fun nudge() {
        plan.nudge()
    }

    override fun position(): Int = pos

    override fun nearEnd(cf: Int): Boolean = false

    private fun insert(e: Ev8) {
        var i = pending.size
        while (i > head && pending[i - 1].t > e.t) i--
        pending.add(i, e)
    }

    private fun rebase() {
        val off = pos
        for (i in head until pending.size) {
            val e = pending[i]
            pending[i] = Ev8(e.t - off, e.kind, e.vel, e.pan, e.x1, e.x2, e.x3, e.x4, e.x5, e.n, e.ch)
        }
        for (r in recs) r.t -= off
        nextT -= off.toDouble()
        pos = 0
    }

    private fun genBar() {
        tmp.clear()
        val t0 = nextT.toInt()
        val ph = bar / 8
        plan.advanceTo(ph)
        // テンポはフレーズの中でなめらかに動く
        val f = ((bar % 8) + 0.5f) / 8f
        val bpm = plan.bpmFrom + (plan.bpm - plan.bpmFrom) * f
        val bs = 240.0 / bpm * Dsp.SRD
        Gen8.bar(plan, bar, t0, bs, tmp)
        for (e in tmp) insert(e)
        recs.add(BarRec8(t0, bar, bs, Math.round(bpm), if (bar % 8 < 6) plan.chg else ""))
        nextT += bs
        bar++
    }

    override fun snapshot(playing: Boolean, bands: FloatArray): NowPlaying {
        val r: BarRec8? = if (recs.isEmpty()) null else recs[0]
        if (r == null) return nowPlaying8(startSeed, mask, plan, bar, 0f, playing, bands, Math.round(plan.bpm), "")
        var stepPos = 0f
        if (r.barSamples > 0.0) {
            var f = ((pos - r.t) / r.barSamples).toFloat()
            if (f < 0f) f = 0f
            if (f > 0.999f) f = 0.999f
            stepPos = f * 16f
        }
        return nowPlaying8(startSeed, mask, plan, r.bar, stepPos, playing, bands, r.bpm, r.chg)
    }

    private fun percHit(e: Ev8) {
        var k = 0
        var pick = -1
        while (k < percs.size) {
            if (!percs[k].on) {
                pick = k
                break
            }
            k++
        }
        if (pick < 0) {
            pick = pRound
            pRound = (pRound + 1) % percs.size
        }
        percs[pick].hit(e)
    }

    private fun renderVoices(a: Int, b: Int) {
        kick.render(kb, a, b)
        bass.render(bb, a, b)
        for (p in percs) p.render(hl, hr, a, b)
        stab.render(hl, hr, st, a, b)
    }

    override fun render(oL: FloatArray, oR: FloatArray, n: Int) {
        if (pos > 1_500_000_000) rebase()
        kb.fill(0f, 0, n)
        bb.fill(0f, 0, n)
        hl.fill(0f, 0, n)
        hr.fill(0f, 0, n)
        st.fill(0f, 0, n)
        val end = pos + n

        while (nextT < end + 4096) genBar()
        while (recs.size > 1 && recs[1].t <= pos) recs.removeAt(0)

        var cursor = 0
        while (head < pending.size && pending[head].t < end) {
            val e = pending[head]
            head++
            var off = e.t - pos
            if (off < 0) off = 0
            if (off > n) off = n
            if (off > cursor) {
                renderVoices(cursor, off)
                cursor = off
            }
            when (e.kind) {
                Ev8.KICK -> kick.hit(e)
                Ev8.BASS -> bass.hit(e)
                Ev8.STAB -> stab.hit(e)
                else -> percHit(e)
            }
        }
        if (cursor < n) renderVoices(cursor, n)
        if (head > 512) {
            pending.subList(0, head).clear()
            head = 0
        }

        // いまの状態へなめらかに近づく
        val bpmNow = (if (recs.isEmpty()) plan.bpm else recs[0].bpm.toFloat()).toDouble()
        cSendS += (plan.stabSend - cSendS) * 0.05f
        cSendB += (plan.dSendB - cSendB) * 0.05f
        cRoom += ((if (plan.tex == 1) 0.012f else 0f) - cRoom) * 0.0005f
        cVinyl += ((if (plan.tex == 2) 0.012f else 0f) - cVinyl) * 0.0005f
        delay.setTime((plan.dBeats * 60.0 / bpmNow * Dsp.SRD).toFloat())
        val sS = cSendS
        val sB = cSendB
        val rm = cRoom
        val vy = cVinyl

        for (i in 0 until n) {
            val lo = kb[i] + bb[i]
            val l0 = hl[i]
            val r0 = hr[i]
            val dIn = st[i] * sS + bb[i] * sB
            dhp += (dIn - dhp) * 0.035f
            delay.process(dIn - dhp)
            reverb.process((l0 + r0) * 0.4f)
            var l = lo + l0 * 0.9f + reverb.outL * 0.05f + delay.outL * 0.9f
            var r = lo + r0 * 0.9f + reverb.outR * 0.05f + delay.outR * 0.9f

            if (rm > 0.0005f) {
                roomLp += (tx.next() - roomLp) * 0.05f
                l += roomLp * rm
                r += roomLp * rm * 0.8f
            }
            if (vy > 0.0005f) {
                val nz = tx.next()
                if (abs(nz) > 0.9996f) pop = nz * vy * 8f
                pop *= 0.55f
                l += pop + tx.next() * vy * 0.05f
                r += pop + tx.next() * vy * 0.05f
            }

            l = l / (1f + 0.25f * abs(l))
            r = r / (1f + 0.25f * abs(r))

            val yl = l - dcXL + 0.9985f * dcYL
            dcXL = l
            dcYL = yl
            val yr = r - dcXR + 0.9985f * dcYR
            dcXR = r
            dcYR = yr

            var g = 0.95f
            if (fadeN < 2000) {
                g = 0.95f * fadeN / 2000f
                fadeN++
            }
            oL[i] = yl * g
            oR[i] = yr * g
        }
        pos = end
    }
}
