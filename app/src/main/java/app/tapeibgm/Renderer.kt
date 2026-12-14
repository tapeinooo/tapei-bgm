package app.tapeibgm

import kotlin.math.abs
import kotlin.math.round

/** 1 曲ぶんの演奏と音作り（シーケンサ＋シンセ＋エフェクト）。曲が終わっても余韻は出し続ける */
class SongRenderer(val plan: SongPlan) : Source {
    private val synth = Synth()
    private val drums = DrumKit(plan.tm, plan.style.kickLen, plan.ver >= 2 && plan.style.gatedSnare)
    private val gen = BarGenerator(plan)
    private val pending = ArrayList<Evt>(256)
    private var head = 0
    private var nextBar = 0

    /** これまでに作ったサンプル数（曲の頭から） */
    var pos = 0
        private set

    private val mL = FloatArray(Dsp.MAXB)
    private val mR = FloatArray(Dsp.MAXB)
    private val bL = FloatArray(Dsp.MAXB)
    private val bR = FloatArray(Dsp.MAXB)
    private val dL = FloatArray(Dsp.MAXB)
    private val dR = FloatArray(Dsp.MAXB)
    private val kickOff = IntArray(64)
    private var kickN = 0

    private val fx = plan.fx
    private val reverb = Reverb(fx.room, fx.revDamp)
    private val delay = PingPong(fx.delaySamples, fx.delayFb, 0.35f)
    private val chorus = Chorus(fx.chorusRate, fx.chorusDepth)

    private var duck = 1f
    private val duckRec = 1f / (0.16f * Dsp.SR)
    private var curBright = 0.6f
    private var curSweep = 1f
    private var gateEnv = 1f
    private val invStep = 1.0 / plan.stepSamples
    private var lpA1 = 0f
    private var lpA2 = 0f
    private var lpB1 = 0f
    private var lpB2 = 0f
    private var holdL = 0f
    private var holdR = 0f
    private var holdCnt = 0
    private var pop = 0f
    private var ns = 0x3C6EF372
    private var dcXL = 0f
    private var dcYL = 0f
    private var dcXR = 0f
    private var dcYR = 0f

    private val gMusic = 0.45f
    private val gBass = 0.6f
    private val gDrum = 0.5f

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

    override fun nearEnd(cf: Int): Boolean = pos >= plan.totalSamples - cf

    override fun snapshot(playing: Boolean, bands: FloatArray): NowPlaying = Engine.buildState(plan, pos, playing, bands)

    /** n サンプルぶんを oL / oR の先頭に書き込む（上書き） */
    override fun render(oL: FloatArray, oR: FloatArray, n: Int) {
        mL.fill(0f, 0, n)
        mR.fill(0f, 0, n)
        bL.fill(0f, 0, n)
        bR.fill(0f, 0, n)
        dL.fill(0f, 0, n)
        dR.fill(0f, 0, n)
        kickN = 0
        val end = pos + n

        while (nextBar < plan.totalBars && plan.barStart(nextBar) < end + 4096) {
            val tmp = ArrayList<Evt>(160)
            gen.generate(nextBar, tmp)
            for (e in tmp) insert(e)
            nextBar++
        }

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
                drums.hit(e.a, e.vel, e.pan, e.len)
                if (e.a == Dr.KICK && fx.sidechain > 0f && kickN < kickOff.size) {
                    kickOff[kickN] = off
                    kickN++
                }
            } else {
                synth.note(e.a, e.midi, e.vel, e.len, e.pan, plan.tm, plan.tm2)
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

        // いまの部分に合わせて音の明るさをゆっくり変える
        val barNow = if (plan.barSamples > 0.0) (pos / plan.barSamples).toInt() else 0
        val curSec: Section? = if (barNow >= plan.totalBars) null else plan.sections[plan.sectionIndexOfBar(barNow)]
        val target = curSec?.brightness ?: 0.5f
        curBright += (target - curBright) * 0.05f
        var cut = fx.lofiCut * (0.45f + 0.55f * curBright)

        // v2：ビルドアップでフィルターが開く／ブレイクダウンでこもる／ミニマルテクノのゆっくりした変化／トランスゲート
        var sweepT = 1f
        var gatePat: String? = null
        var dMod = 1f
        if (plan.ver >= 2) {
            if (curSec != null) {
                if (curSec.mode == 2) {
                    var fr = ((pos / plan.barSamples) - curSec.startBar).toFloat() / curSec.bars
                    if (fr < 0f) fr = 0f
                    if (fr > 1f) fr = 1f
                    sweepT = 0.18f + 0.82f * fr * fr
                } else if (curSec.mode == 4) {
                    sweepT = 0.55f
                }
                gatePat = curSec.gate
            }
            val sm = plan.style.slowMod
            if (sm > 0f) {
                val tsec = pos / Dsp.SR
                sweepT *= 1f - sm * 0.45f * (0.5f - 0.5f * Dsp.sinT(tsec / 97f))
                dMod = 1f + 0.6f * sm * Dsp.sinT(tsec / 131f)
            }
        }
        curSweep += (sweepT - curSweep) * (if (sweepT > curSweep) 0.4f else 0.12f)
        cut *= curSweep
        if (cut < 400f) cut = 400f
        if (cut > 17000f) cut = 17000f
        val lpC = onePole(cut)

        val cm = fx.chorusMix
        val useChorus = cm > 0.01f
        val rv = fx.revMix
        val dm = fx.delayMix * dMod
        val useGate = gatePat != null
        val sc = fx.sidechain
        val hasCrackle = fx.crackle > 0.001f
        var kp = 0
        for (i in 0 until n) {
            while (kp < kickN && kickOff[kp] <= i) {
                duck = 1f - sc
                kp++
            }
            if (sc > 0f) duck += (1f - duck) * duckRec * 1.5f

            if (useGate) {
                val gp = gatePat ?: ""
                val c = if (gp.isEmpty()) 'x' else gp[((((pos + i) * invStep).toLong()) % gp.length).toInt()]
                val tg = if (c == 'x') 1f else if (c == 'o') 0.5f else 0.08f
                gateEnv += (tg - gateEnv) * 0.004f
            } else if (gateEnv < 0.9999f) {
                gateEnv += (1f - gateEnv) * 0.004f
            }
            var ml = mL[i] * gMusic * duck * gateEnv
            var mr = mR[i] * gMusic * duck * gateEnv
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

            // ローファイ（2 段のローパス）
            lpA1 += (l - lpA1) * lpC
            lpA2 += (lpA1 - lpA2) * lpC
            lpB1 += (r - lpB1) * lpC
            lpB2 += (lpB1 - lpB2) * lpC
            l = lpA2
            r = lpB2

            if (fx.crush) {
                if (holdCnt <= 0) {
                    val q = (1 shl (fx.crushBits - 1)).toFloat()
                    holdL = round(l * q) / q
                    holdR = round(r * q) / q
                    holdCnt = fx.crushHold
                }
                holdCnt--
                l = holdL
                r = holdR
            }
            if (hasCrackle) {
                val nz = noise()
                if (abs(nz) > 0.9997f) pop = nz * fx.crackle * 7f
                pop *= 0.55f
                l += pop + noise() * fx.crackle * 0.06f
                r += pop + noise() * fx.crackle * 0.06f
            }

            // 直流を取りのぞく
            val yl = l - dcXL + 0.995f * dcYL
            dcXL = l
            dcYL = yl
            val yr = r - dcXR + 0.995f * dcYR
            dcXR = r
            dcYR = yr

            var g = 1f
            val p = pos + i
            if (p < 2000) g = p / 2000f
            oL[i] = yl * g
            oR[i] = yr * g
        }
        pos = end
    }
}
