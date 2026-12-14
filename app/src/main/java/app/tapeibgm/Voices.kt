package app.tapeibgm

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln

class DrumVoice {
    var on = false
    var kind = 0
    var t = 0
    var env = 0f
    var env2 = 0f
    var ph = 0f
    var ph2 = 0f
    var f = 0f
    var fEnd = 0f
    var fdec = 0f
    var vel = 0f
    var gl = 0.7f
    var gr = 0.7f
    var dec = 0f
    var dec2 = 0f
    var lp = 0f
    var bp = 0f
    var prev = 0f
    var prev2 = 0f
    var amt = 0f
    var tone = 0f
    var fq = 0f
    var gateT = 0
}

/** シンセで作ったドラム（音源ファイルなし） */
class DrumKit(private var tm: Timbre, var kickLen: Float = 1f, var gated: Boolean = false) {
    private val vs = Array(NV) { DrumVoice() }
    private var ns = 0x1F3D5B79

    companion object {
        const val NV = 12
    }

    /** v5：ドラムの音色セットを差し替える（鳴っている音はそのまま、次の音から） */
    fun setTimbre(t: Timbre) {
        tm = t
    }

    private fun noise(): Float {
        var x = ns
        x = x xor (x shl 13)
        x = x xor (x ushr 17)
        x = x xor (x shl 5)
        ns = x
        return x * (1f / 2147483648f)
    }

    private fun alloc(): DrumVoice {
        var best = vs[0]
        var bs = Float.MAX_VALUE
        for (v in vs) {
            if (!v.on) return v
            if (v.env < bs) {
                bs = v.env
                best = v
            }
        }
        return best
    }

    fun hit(kind: Int, vel: Float, pan: Float, len: Int = 0) {
        if (kind == Dr.HAT) {
            for (o in vs) if (o.on && o.kind == Dr.OHAT) o.dec = Dsp.coef(0.012f)
        }
        val v = alloc()
        v.on = true
        v.kind = kind
        v.t = 0
        v.vel = vel
        v.env = 1f
        v.env2 = 1f
        v.ph = 0f
        v.ph2 = 0f
        v.lp = 0f
        v.bp = 0f
        v.prev = 0f
        v.prev2 = 0f
        v.gateT = 0
        val c = (pan + 1f) * 0.125f
        v.gl = Dsp.sinT(0.25f - c) * 1.4142f
        v.gr = Dsp.sinT(c) * 1.4142f
        when (kind) {
            Dr.KICK -> {
                v.f = tm.kickF0
                v.fEnd = tm.kickF1
                v.fdec = Dsp.coef(0.035f)
                v.dec = Dsp.coef(tm.kickDecay * kickLen)
                v.dec2 = Dsp.coef(0.002f)
                v.amt = tm.kickClick
            }
            Dr.SNARE -> {
                v.f = tm.snareF
                v.dec = Dsp.coef(tm.snareDecay)
                v.dec2 = Dsp.coef(0.05f)
                v.tone = tm.snareTone
                if (gated) {
                    // ゲートリバーブ：長い余韻をほぼ平らに保って、約 0.17 秒でぷつっと切る
                    v.dec = Dsp.coef(1.2f)
                    v.gateT = (0.17f * Dsp.SR).toInt()
                }
            }
            Dr.RISER -> {
                // ノイズのライザー：len サンプルかけて、フィルターが上がり音量も増える
                val n = if (len < 2000) 2000 else len
                v.f = 1f / n
                v.ph2 = 0f
                v.fq = 0.03f
                v.dec2 = exp(ln(35.0) / n).toFloat()
                v.lp = 0f
                v.bp = 0f
            }
            Dr.CLAP -> {
                v.dec = Dsp.coef(0.0085f)
                v.dec2 = Dsp.coef(0.05f)
                v.fq = 2f * Dsp.sinT(1350f * (0.5f / Dsp.SR))
            }
            Dr.HAT -> v.dec = Dsp.coef(tm.hatDecay)
            Dr.OHAT -> v.dec = Dsp.coef(tm.ohatDecay)
            Dr.RIM -> {
                v.dec = Dsp.coef(0.012f)
                v.dec2 = Dsp.coef(0.02f)
            }
            Dr.SHAKER -> {
                v.dec = Dsp.coef(0.04f)
                v.fq = 2f * Dsp.sinT(5000f * (0.5f / Dsp.SR))
            }
            else -> { // BRUSH
                v.dec = Dsp.coef(0.12f)
            }
        }
    }

    /** 1 サンプルごとの音が [a, b) に足される（バスはステレオ） */
    fun render(dL: FloatArray, dR: FloatArray, a: Int, b: Int) {
        for (v in vs) {
            if (!v.on) continue
            val g = v.vel
            val gl = v.gl * g
            val gr = v.gr * g
            for (i in a until b) {
                var s = 0f
                when (v.kind) {
                    Dr.KICK -> {
                        v.f = v.fEnd + (v.f - v.fEnd) * v.fdec
                        v.ph += v.f / Dsp.SR
                        if (v.ph >= 1f) v.ph -= 1f
                        val x = Dsp.sinT(v.ph) * v.env + noise() * v.env2 * v.amt * 0.3f
                        s = x / (1f + abs(x) * 0.5f) * 0.9f
                        v.env *= v.dec
                        v.env2 *= v.dec2
                        if (v.env < 0.0006f) v.on = false
                    }
                    Dr.SNARE -> {
                        val n = noise()
                        val hp = n - v.prev
                        v.prev = n
                        v.lp += (hp - v.lp) * 0.55f
                        v.ph += v.f / Dsp.SR
                        if (v.ph >= 1f) v.ph -= 1f
                        s = (v.lp * v.env * 0.45f + Dsp.sinT(v.ph) * v.env2 * v.tone) * 0.7f
                        v.env *= v.dec
                        v.env2 *= v.dec2
                        if (v.gateT > 0) {
                            v.t++
                            if (v.t > v.gateT) v.env *= 0.98f
                        }
                        if (v.env < 0.0006f) v.on = false
                    }
                    Dr.CLAP -> {
                        val n = noise()
                        val hp = n - v.lp - 0.6f * v.bp
                        v.bp += v.fq * hp
                        v.lp += v.fq * v.bp
                        val t = v.t
                        if (t == 480 || t == 960 || t == 1440) v.env = 1f
                        s = v.bp * v.env * 0.9f
                        v.env *= if (t < 1440) v.dec else v.dec2
                        v.t = t + 1
                        if (t > 1440 && v.env < 0.0006f) v.on = false
                    }
                    Dr.HAT, Dr.OHAT -> {
                        val n = noise()
                        val h1 = n - v.prev
                        v.prev = n
                        val h2 = h1 - v.prev2
                        v.prev2 = h1
                        s = h2 * v.env * 0.16f
                        v.env *= v.dec
                        if (v.env < 0.0006f) v.on = false
                    }
                    Dr.RISER -> {
                        val n = noise()
                        val hp = n - v.lp - 0.4f * v.bp
                        v.bp += v.fq * hp
                        v.lp += v.fq * v.bp
                        if (v.fq < 1.1f) v.fq *= v.dec2
                        val p = v.ph2
                        var amp = p * p
                        if (p > 0.97f) amp *= (1f - p) * 33.3f
                        s = v.bp * amp * 0.5f
                        v.ph2 = p + v.f
                        if (v.ph2 >= 1f) v.on = false
                    }
                    Dr.RIM -> {
                        v.ph += 1750f / Dsp.SR
                        if (v.ph >= 1f) v.ph -= 1f
                        v.ph2 += 480f / Dsp.SR
                        if (v.ph2 >= 1f) v.ph2 -= 1f
                        val click = if (v.t < 40) noise() * 0.3f else 0f
                        s = (Dsp.sinT(v.ph) * v.env * 0.4f + Dsp.sinT(v.ph2) * v.env2 * 0.35f + click) * 0.8f
                        v.env *= v.dec
                        v.env2 *= v.dec2
                        v.t++
                        if (v.env < 0.0006f && v.env2 < 0.0006f) v.on = false
                    }
                    Dr.SHAKER -> {
                        val n = noise()
                        val hp = n - v.lp - 0.7f * v.bp
                        v.bp += v.fq * hp
                        v.lp += v.fq * v.bp
                        val ramp = if (v.t < 350) v.t / 350f else 1f
                        s = v.bp * v.env * ramp * 0.55f
                        v.env *= v.dec
                        v.t++
                        if (v.env < 0.0006f) v.on = false
                    }
                    else -> {
                        val n = noise()
                        val h1 = n - v.prev
                        v.prev = n
                        v.lp += (h1 - v.lp) * 0.45f
                        val ramp = if (v.t < 1200) v.t / 1200f else 1f
                        s = v.lp * v.env * ramp * 0.3f
                        v.env *= v.dec
                        v.t++
                        if (v.env < 0.0006f) v.on = false
                    }
                }
                dL[i] += s * gl
                dR[i] += s * gr
            }
        }
    }
}
