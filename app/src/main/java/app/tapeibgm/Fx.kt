package app.tapeibgm

import kotlin.math.exp
import kotlin.math.PI

/** Freeverb 風のステレオリバーブ。入力は 1 サンプルずつ、結果は outL / outR */
class Reverb(room: Float, private var damp: Float) {
    private val sizes = intArrayOf(1116, 1188, 1277, 1356, 1422, 1491, 1557, 1617)
    private val apSizes = intArrayOf(556, 441, 341, 225)
    private val cbL = Array(8) { FloatArray(sizes[it]) }
    private val cbR = Array(8) { FloatArray(sizes[it] + 23) }
    private val ciL = IntArray(8)
    private val ciR = IntArray(8)
    private val csL = FloatArray(8)
    private val csR = FloatArray(8)
    private val abL = Array(4) { FloatArray(apSizes[it]) }
    private val abR = Array(4) { FloatArray(apSizes[it] + 23) }
    private val aiL = IntArray(4)
    private val aiR = IntArray(4)
    private var fb = 0.7f + 0.28f * room
    var outL = 0f
    var outR = 0f

    /** v6：場面ごとに残響の長さと高域の減り方を変える */
    fun tune(room: Float, d: Float) {
        fb = 0.7f + 0.28f * room
        damp = d
    }

    fun process(inp: Float) {
        val x = inp * 0.015f
        var l = 0f
        var r = 0f
        val d = damp
        for (k in 0 until 8) {
            val bl = cbL[k]
            val il = ciL[k]
            val o = bl[il]
            csL[k] = o * (1f - d) + csL[k] * d
            bl[il] = x + csL[k] * fb
            ciL[k] = if (il + 1 >= bl.size) 0 else il + 1
            l += o
            val br = cbR[k]
            val ir = ciR[k]
            val o2 = br[ir]
            csR[k] = o2 * (1f - d) + csR[k] * d
            br[ir] = x + csR[k] * fb
            ciR[k] = if (ir + 1 >= br.size) 0 else ir + 1
            r += o2
        }
        for (k in 0 until 4) {
            val bl = abL[k]
            val il = aiL[k]
            val bo = bl[il]
            val o = -l + bo
            bl[il] = l + bo * 0.5f
            l = o
            aiL[k] = if (il + 1 >= bl.size) 0 else il + 1
            val br = abR[k]
            val ir = aiR[k]
            val bo2 = br[ir]
            val o2 = -r + bo2
            br[ir] = r + bo2 * 0.5f
            r = o2
            aiR[k] = if (ir + 1 >= br.size) 0 else ir + 1
        }
        outL = l * 3f
        outR = r * 3f
    }
}

/** テンポに合わせたピンポンディレイ */
class PingPong(delaySamples: Int, private val fb: Float, private val damp: Float) {
    private val size = 2 * 44100 + 16
    private val bufL = FloatArray(size)
    private val bufR = FloatArray(size)
    private var w = 0
    private val dly = if (delaySamples < 1) 1 else if (delaySamples > size - 2) size - 2 else delaySamples
    private var lpL = 0f
    private var lpR = 0f
    var outL = 0f
    var outR = 0f

    fun process(inp: Float) {
        var rd = w - dly
        if (rd < 0) rd += size
        val oL = bufL[rd]
        val oR = bufR[rd]
        lpL += (oL - lpL) * damp
        lpR += (oR - lpR) * damp
        bufL[w] = inp + fb * lpR
        bufR[w] = fb * lpL
        w++
        if (w >= size) w = 0
        outL = oL
        outR = oR
    }
}

/** ステレオコーラス */
class Chorus(private val rate: Float, private val depthMs: Float) {
    private val bufL = FloatArray(2048)
    private val bufR = FloatArray(2048)
    private var w = 0
    private var ph = 0f
    var outL = 0f
    var outR = 0f

    fun process(l: Float, r: Float) {
        bufL[w] = l
        bufR[w] = r
        val msToSamp = Dsp.SR * 0.001f
        val dl = (14f + depthMs * Dsp.sinT(ph)) * msToSamp
        val dr = (14f + depthMs * Dsp.sinT(ph + 0.33f)) * msToSamp
        outL = read(bufL, dl)
        outR = read(bufR, dr)
        w = (w + 1) and 2047
        ph += rate / Dsp.SR
        if (ph >= 1f) ph -= 1f
    }

    private fun read(buf: FloatArray, d: Float): Float {
        var pos = w.toFloat() - d
        if (pos < 0f) pos += 2048f
        val i0 = pos.toInt()
        val fr = pos - i0.toFloat()
        val a = buf[i0 and 2047]
        val b = buf[(i0 + 1) and 2047]
        return a + (b - a) * fr
    }
}

/** 1 次ローパスの係数 */
fun onePole(fc: Float): Float = (1.0 - exp(-2.0 * PI * fc.toDouble() / Dsp.SRD)).toFloat()
