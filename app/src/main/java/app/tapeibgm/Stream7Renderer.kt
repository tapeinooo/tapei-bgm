package app.tapeibgm

import kotlin.math.abs
import kotlin.random.Random

/** 鳴らす予定の小節の記録（画面表示とマスターの目標値）。ブレンド中は 2 つのトラックが同じ小節に重なるので、画面に出すほうを 1 つ持つ */
private class BarRec7(
    var t: Int, val run: LoopRun7, val bar: Int, val barSamples: Double, val bpm: Int,
    val blend: Boolean, val echo: Boolean
)

/**
 * v7 の再生。ループ（トラック）を DJ のセットのようにつなぐ。
 * ブレンド：次のトラックを 8 か 16 小節かけて重ね、テンポはなめらかに次のテンポへ。入ってくる側はベースとキックなしで入り、8 小節の区切りでベースとキックだけを入れ替える
 * （同時に鳴るベースもキックも 1 つだけ）。ブレンド中はリバーブもエコーも足さない。
 */
class Stream7Renderer(val startSeed: Long, startSeg: Int, val mask: Long) : Source {
    private val seq = Seq7(startSeed, mask)
    private val synth = Synth()
    private val bankTm: Array<Timbre> = Array(2) { Timbre(Random(startSeed xor 0x7A11L), Styles6.byId("lofi"), 1f, null) }
    private val drums = DrumKit(bankTm[0], 1f, false)
    private val pending = ArrayList<Evt>(512)
    private val tmp = ArrayList<Evt>(256)
    private var head = 0

    private var run: LoopRun7 = makeRun(startSeg)
    private var runB: LoopRun7? = null
    private var barIdx = 0
    private var blendO = 0
    private var blendK = 0
    private var nextT = 0.0
    private val recs = ArrayList<BarRec7>()
    private var pos = 0

    private val mL = FloatArray(Dsp.MAXB)
    private val mR = FloatArray(Dsp.MAXB)
    private val bL = FloatArray(Dsp.MAXB)
    private val bR = FloatArray(Dsp.MAXB)
    private val dL = FloatArray(Dsp.MAXB)
    private val dR = FloatArray(Dsp.MAXB)
    private val kickOff = IntArray(64)
    private var kickN = 0

    private val reverb = Reverb(0.1f, 0.4f)
    private val delay = Delay6()
    private val chorus = Chorus(0.35f, 3.5f)
    private val tape = Tape()

    // なめらかに追いかける値
    private var cCut = 17000f
    private var cCrk = 0f
    private var cWow = 0f
    private var cSat = 0f
    private var cRev = 0.12f
    private var cDly = 0f
    private var cCho = 0f
    private var cSc = 0f
    private var cTape = 0f

    private var duck = 1f
    private val duckRec = 1f / (0.16f * Dsp.SR)
    private var chpL = 0f
    private var chpR = 0f
    private var lpA1 = 0f
    private var lpA2 = 0f
    private var lpB1 = 0f
    private var lpB2 = 0f
    private var pop = 0f
    private var ns = 0x3C6EF372
    private var dcXL = 0f
    private var dcYL = 0f
    private var dcXR = 0f
    private var dcYR = 0f
    private var fadeN = 0

    private val gMusic = 0.38f
    private val gBass = 0.55f
    private val gDrum = 0.34f

    init {
        val L = run.loop
        cCut = L.cut
        cCrk = L.crk
        cWow = L.wow
        cSat = L.sat
        cRev = L.rev
        cDly = L.dly
        cCho = L.cho
        cSc = L.sc
        cTape = if (L.wow > 0.02f) 1f else 0f
        reverb.tune(L.room, L.dmp)
        delay.fb = 0.25f
        delay.damp = 0.4f
        delay.setTime((L.dlyBeats * 60.0 / L.bpm * Dsp.SRD).toFloat())
    }

    private fun makeRun(i: Int): LoopRun7 {
        val r = seq.run(i)
        bankTm[i and 1] = Timbre(Random(StreamGen.mix(startSeed xor 0x7A11L, i)), Styles6.byId(r.loop.g.styleId), 1f, null)
        return r
    }

    private fun noise(): Float {
        var x = ns
        x = x xor (x shl 13)
        x = x xor (x ushr 17)
        x = x xor (x shl 5)
        ns = x
        return x * (1f / 2147483648f)
    }

    private fun insert(e: Evt) {
        var i = pending.size
        while (i > head && pending[i - 1].t > e.t) i--
        pending.add(i, e)
    }

    override fun position(): Int = pos

    override fun nearEnd(cf: Int): Boolean = false

    private fun rebase() {
        val off = pos
        for (i in head until pending.size) {
            val e = pending[i]
            pending[i] = Evt(e.t - off, e.kind, e.a, e.midi, e.vel, e.len, e.pan)
        }
        for (r in recs) r.t -= off
        nextT -= off.toDouble()
        pos = 0
    }

    /** 次の 1 小節ぶんの演奏データを作る（ブレンド中は 2 つのトラックを同じ小節に重ねる） */
    private fun genBar() {
        tmp.clear()
        val t0 = nextT.toInt()
        if (blendO == 0 && run.outBlend > 0 && barIdx == run.total - run.outBlend) {
            blendO = run.outBlend
            blendK = 0
            runB = makeRun(run.loop.idx + 1)
        }
        val bs: Double
        val shown: LoopRun7
        val shownBar: Int
        val bpmShown: Int
        var blend = false
        var echo = false
        val rb = runB
        if (blendO > 0 && rb != null) {
            val s = blendK.toDouble() / blendO.toDouble()
            val sm = s * s * (3.0 - 2.0 * s)
            val bpm = run.loop.bpm + (rb.loop.bpm - run.loop.bpm) * sm
            bs = 240.0 / bpm * Dsp.SRD
            val aBar = run.total - blendO + blendK
            Gen7.bar(run, aBar, t0, bs, tmp)
            Gen7.bar(rb, blendK, t0, bs, tmp)
            blend = true
            val second = blendK >= blendO / 2
            shown = if (second) rb else run
            shownBar = if (second) blendK else aBar
            bpmShown = Math.round(bpm).toInt()
            blendK++
            if (blendK >= blendO) {
                run = rb
                runB = null
                barIdx = blendO
                blendO = 0
            }
        } else {
            bs = 240.0 / run.loop.bpm.toDouble() * Dsp.SRD
            Gen7.bar(run, barIdx, t0, bs, tmp)
            echo = run.tr == Tr7.ECHO && barIdx >= run.total - run.nExtra
            shown = run
            shownBar = barIdx
            bpmShown = run.loop.bpm
            barIdx++
            if (barIdx >= run.total) {
                run = makeRun(run.loop.idx + 1)
                barIdx = 0
            }
        }
        for (e in tmp) insert(e)
        recs.add(BarRec7(t0, shown, shownBar, bs, bpmShown, blend, echo))
        nextT += bs
    }

    override fun snapshot(playing: Boolean, bands: FloatArray): NowPlaying {
        val r: BarRec7? = if (recs.isEmpty()) null else recs[0]
        if (r == null) return nowPlaying7(startSeed, mask, run, 0, 0f, playing, bands)
        var stepPos = 0f
        if (r.barSamples > 0.0) {
            var f = ((pos - r.t) / r.barSamples).toFloat()
            if (f < 0f) f = 0f
            if (f > 0.999f) f = 0.999f
            stepPos = f * 16f
        }
        return nowPlaying7(startSeed, mask, r.run, r.bar, stepPos, playing, bands, r.blend)
    }

    override fun render(oL: FloatArray, oR: FloatArray, n: Int) {
        if (pos > 1_500_000_000) rebase()
        mL.fill(0f, 0, n)
        mR.fill(0f, 0, n)
        bL.fill(0f, 0, n)
        bR.fill(0f, 0, n)
        dL.fill(0f, 0, n)
        dR.fill(0f, 0, n)
        kickN = 0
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
                synth.render(mL, mR, bL, bR, cursor, off)
                drums.render(dL, dR, cursor, off)
                cursor = off
            }
            if (e.kind == 0) {
                drums.setTimbre(bankTm[e.midi and 1])
                drums.hit(e.a, e.vel, e.pan, e.len)
                if (e.a == Dr.KICK && cSc > 0.02f && kickN < kickOff.size) {
                    kickOff[kickN] = off
                    kickN++
                }
            } else {
                synth.note(e.a % 100, e.midi, e.vel, e.len, e.pan, bankTm[(e.a / 100) and 1], null)
            }
        }
        if (cursor < n) {
            synth.render(mL, mR, bL, bR, cursor, n)
            drums.render(dL, dR, cursor, n)
        }
        if (head > 512) {
            pending.subList(0, head).clear()
            head = 0
        }

        // いま鳴っている小節の目標へ近づく（ループの境目の音質の変化は速く、ブレンド中は空間を足さない）
        val rec0: BarRec7? = if (recs.isEmpty()) null else recs[0]
        val tg = rec0?.run?.loop ?: run.loop
        val blend = rec0?.blend ?: false
        val echo = rec0?.echo ?: false
        val bpmNow = (rec0?.bpm ?: tg.bpm).toDouble()
        val tRev = if (blend) minOf(tg.rev, 0.05f) else if (echo) tg.rev * 1.5f + 0.08f else tg.rev
        val tDly = if (blend) 0f else if (echo) 0.28f else tg.dly
        cCut += (tg.cut - cCut) * 0.25f
        cCrk += (tg.crk - cCrk) * 0.05f
        cWow += (tg.wow - cWow) * 0.05f
        cSat += (tg.sat - cSat) * 0.05f
        cRev += (tRev - cRev) * 0.1f
        cDly += (tDly - cDly) * 0.15f
        cCho += (tg.cho - cCho) * 0.1f
        cSc += (tg.sc - cSc) * 0.1f
        cTape += ((if (tg.wow > 0.02f) 1f else 0f) - cTape) * 0.05f
        reverb.tune(if (echo) 0.45f else tg.room, tg.dmp)
        delay.fb = if (echo) 0.4f else 0.25f
        delay.damp = 0.4f
        delay.setTime(((if (echo) 0.75 else tg.dlyBeats.toDouble()) * 60.0 / bpmNow * Dsp.SRD).toFloat())
        tape.depthW = 14f * cWow
        tape.depthF = 2.2f * cWow
        tape.k = 0.2f + 1.0f * cSat

        val lpC = onePole(cCut)
        val chC = onePole(160f)
        val cm = cCho
        val useChorus = cm > 0.01f
        val rv = cRev
        val dm = cDly
        val sc = cSc
        val crk = cCrk
        val hasCrackle = crk > 0.001f
        val tapeMix = cTape
        val useTape = tapeMix > 0.01f
        var kp = 0
        for (i in 0 until n) {
            while (kp < kickN && kickOff[kp] <= i) {
                duck = 1f - sc
                kp++
            }
            duck += (1f - duck) * duckRec * 1.5f

            var ml = mL[i] * gMusic * duck
            var mr = mR[i] * gMusic * duck
            // コードは 160Hz 以下を切って、ベースの場所をあける
            chpL += (ml - chpL) * chC
            chpR += (mr - chpR) * chC
            ml -= chpL
            mr -= chpR
            if (useChorus) {
                chorus.process(ml, mr)
                ml = ml * (1f - 0.4f * cm) + chorus.outL * cm
                mr = mr * (1f - 0.4f * cm) + chorus.outR * cm
            }
            val mono = (ml + mr) * 0.5f
            reverb.process(mono * 0.9f + (dL[i] + dR[i]) * 0.1f)
            delay.process(mono)
            var l = ml + bL[i] * gBass * duck + dL[i] * gDrum + reverb.outL * rv + delay.outL * dm
            var r = mr + bR[i] * gBass * duck + dR[i] * gDrum + reverb.outR * rv + delay.outR * dm

            // ローパス（ローファイのときだけ低い。ほかは高い周波数で開けておく）
            lpA1 += (l - lpA1) * lpC
            lpA2 += (lpA1 - lpA2) * lpC
            lpB1 += (r - lpB1) * lpC
            lpB2 += (lpB1 - lpB2) * lpC
            l = lpA2
            r = lpB2

            if (hasCrackle) {
                val nz = noise()
                if (abs(nz) > 0.9997f) pop = nz * crk * 7f
                pop *= 0.55f
                l += pop + noise() * crk * 0.06f
                r += pop + noise() * crk * 0.06f
            }

            tape.process(l, r)
            if (useTape) {
                l += (tape.outL - l) * tapeMix
                r += (tape.outR - r) * tapeMix
            }

            l = l / (1f + 0.2f * abs(l))
            r = r / (1f + 0.2f * abs(r))

            val yl = l - dcXL + 0.995f * dcYL
            dcXL = l
            dcYL = yl
            val yr = r - dcXR + 0.995f * dcYR
            dcXR = r
            dcYR = yr

            var g = 1f
            if (fadeN < 2000) {
                g = fadeN / 2000f
                fadeN++
            }
            oL[i] = yl * g
            oR[i] = yr * g
        }
        pos = end
    }
}
