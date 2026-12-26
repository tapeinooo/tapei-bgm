package app.tapeibgm

import kotlin.math.abs
import kotlin.math.PI
import kotlin.math.cos

/** v10 以降の流れ（Stream10Renderer / Stream18Renderer）が Engine・AiDj に見せる共通の口 */
interface DjLive : Source {
    /** 画面が約 30fps で読む、層ごとの音の強さ */
    val lv: FloatArray
    fun syncAi()
    fun auditionCheck()
    fun noteAiEvent(ev: Int)
    fun nudge()
    fun queue(d: Dir10)
    fun setStyle15()
    fun setRequest(m: Int)
    fun nudgeReq(n: Int)
    fun autoSleep()
    fun setSleepLeft(f: Float)
    fun removeRating(rid: Int)
    fun logJson(): String
    fun aiIntent(): String
    fun previewTonic(): Int
    fun duck(slot: Int, g: Float)
}

/** 試し聴きの再生機の共通の口 */
interface PvSrc {
    val done: Boolean
    fun render(oL: FloatArray, oR: FloatArray, n: Int)
}

private class Nz18(private var s: Int) {
    fun next(): Float {
        s = s xor (s shl 13)
        s = s xor (s ushr 17)
        s = s xor (s shl 5)
        return s / 2147483648f
    }
}

/** やわらかい飽和（tanh に近い） */
private fun sat18(x: Float): Float {
    val c = if (x > 3f) 3f else if (x < -3f) -3f else x
    return c * (27f + c * c) / (27f + 9f * c * c)
}

private val HCH = intArrayOf(0, 3, 7, 10)
private val HDET = floatArrayOf(1f, 1.004f, 0.996f, 1.003f)

/**
 * キック：高さのエンベロープ（開始 → 胴 45〜55Hz）・短いクリック・やさしい飽和。
 * ke にキックの強さ（サイドチェイン用）を出す。
 */
private class Kick18 {
    var on = false
    private var ph = 0f
    private var f = 0f
    private var fEnd = 50f
    private var pc = 0.99f
    private var amp = 0f
    private var ad = 0.9999f
    private var vel = 0f
    private var clk = 0f
    private var clkE = 0f
    private var drv = 1f
    private var norm = 1f
    private var att = 1f
    private var nPrev = 0f
    private val nz = Nz18(0x1F2E3D4C)

    fun hit(v: Float, d: Int, ghost: Boolean, tune: Float = 0f, round: Boolean = false) {
        val p = Dsg18.kickP[if (d < 0) 0 else if (d >= Dsg18.kickP.size) Dsg18.kickP.size - 1 else d]
        f = p[0]
        fEnd = if (tune > 20f) tune else p[1]
        pc = Dsp.coef(if (ghost) p[2] * 0.7f else p[2])
        // v22（round）：丸いキック。しっぽは 0.25〜0.35、歪みとクリックを弱く
        ad = Dsp.coef((if (round) p[3].coerceIn(0.25f, 0.35f) else p[3]) * (if (ghost) 0.25f else 0.55f))
        vel = v
        amp = 1f
        ph = 0.05f
        clk = p[4] * (if (ghost) 0.3f else 1f) * (if (round) 0.7f else 1f)
        clkE = 1f
        drv = 1f + p[5] * (if (round) 0.6f else 1f) * 2.2f
        norm = 1f / sat18(drv)
        att = 0.1f
        on = true
    }

    fun render(o: FloatArray, ke: FloatArray, a: Int, b: Int) {
        if (!on) return
        var i = a
        while (i < b) {
            f = fEnd + (f - fEnd) * pc
            ph += f / Dsp.SR
            if (ph >= 1f) ph -= 1f
            var s = Dsp.sinT(ph) * amp
            val n = nz.next()
            val hp = n - nPrev
            nPrev = n
            s += hp * clk * clkE * 0.15f
            clkE *= 0.985f
            amp *= ad
            if (att < 1f) {
                att += 0.04f
                if (att > 1f) att = 1f
                s *= att
            }
            o[i] += sat18(s * drv) * norm * vel * 0.9f
            val e = amp * vel
            if (e > ke[i]) ke[i] = e
            i++
        }
        if (amp < 0.0006f) on = false
    }
}

/**
 * ランブル：キックの音を、短い帰還ディレイのネットワーク（4 本。ローパス入り）と、キーに合わせた共鳴フィルターに通した
 * 暗くて低いしっぽ。飽和させ、サイドチェインはミキサー側（キックが鳴ると引っ込み、次のキックまでに戻ってくる）。
 */
private class Rumble18 {
    private val len = intArrayOf(1031, 1327, 1583, 1871)
    private val buf = Array(4) { FloatArray(len[it]) }
    private val idx = IntArray(4)
    private val lp = FloatArray(4)
    private var fb = 0.82f
    private var lpA = 0.0155f
    private var drive = 1.8f
    private var resMix = 0f
    private var rC = 0f
    private var rR2 = 0f
    private var rG = 0f
    private var rY1 = 0f
    private var rY2 = 0f
    private var pAmp = 0f
    private var pPh = 0f
    private var pF = 50f
    private var outLp = 0f
    private var dcX = 0f
    private var dcY = 0f
    private var curD = -1
    private var curF = -1f

    fun setDesign(d: Int, f: Float) {
        if (d == curD && f == curF) return
        curD = d
        curF = f
        when (d) {
            0 -> {
                fb = 0.84f
                lpA = onePole(110f)
                drive = 1.8f
                resMix = 0f
            }
            1 -> {
                fb = 0.76f
                lpA = onePole(140f)
                drive = 1.6f
                resMix = 0.9f
            }
            else -> {
                fb = 0.89f
                lpA = onePole(150f)
                drive = 2.6f
                resMix = 0.6f
            }
        }
        pF = f
        val tau = if (d == 2) 0.35f else 0.25f
        val r = Dsp.coef(tau)
        val sw = Dsp.sinT(f / Dsp.SR)
        val cw = cos(2.0 * PI * f.toDouble() / Dsp.SRD).toFloat()
        rC = 2f * r * cw
        rR2 = r * r
        rG = (1f - r) * sw
    }

    /** キックなしの間の脈（低い正弦の短いかたまりをネットワークへ入れる） */
    fun pulse(v: Float) {
        pAmp = v
        pPh = 0f
    }

    fun process(kin: Float): Float {
        var x = kin * 0.7f
        if (pAmp > 0.0005f) {
            pPh += pF / Dsp.SR
            if (pPh >= 1f) pPh -= 1f
            x += Dsp.sinT(pPh) * pAmp * 0.8f
            pAmp *= 0.99935f
        }
        var sum = 0f
        for (k in 0 until 4) sum += buf[k][idx[k]]
        val h = sum * 0.5f
        var outS = 0f
        for (k in 0 until 4) {
            val bk = buf[k]
            val y = bk[idx[k]]
            outS += y
            val v = x * 0.5f + fb * (y - h)
            lp[k] += (v - lp[k]) * lpA
            bk[idx[k]] = lp[k]
            idx[k]++
            if (idx[k] >= bk.size) idx[k] = 0
        }
        var o = outS * 0.35f
        if (resMix > 0f) {
            val rr = rC * rY1 - rR2 * rY2 + x * rG
            rY2 = rY1
            rY1 = rr
            o += rr * resMix * 1.2f
        }
        o = sat18(o * drive) * 0.7f
        outLp += (o - outLp) * 0.04f
        val yv = outLp - dcX + 0.995f * dcY
        dcX = outLp
        dcY = yv
        return yv
    }
}

/** ベース：キーの根音の 1 音。きっちりしたサブ＋少しの倍音のふち。減衰は短く */
private class Bass18 {
    var on = false
    private var ph = 0f
    private var f = 50f
    private var env = 0f
    private var att = 1f
    private var dec = 0.9998f
    private var gate = 0
    private var vel = 0f

    fun hit(freq: Float, v: Float, decS: Float, gateS: Float) {
        f = freq
        vel = v
        dec = Dsp.coef(decS)
        gate = (gateS * Dsp.SR).toInt()
        env = 1f
        att = 0f
        on = true
    }

    fun render(o: FloatArray, be: FloatArray, a: Int, b: Int) {
        if (!on) return
        var i = a
        while (i < b) {
            ph += f / Dsp.SR
            if (ph >= 1f) ph -= 1f
            val s1 = Dsp.sinT(ph)
            val x = s1 + 0.3f * sat18(s1 * 3f) + 0.12f * Dsp.sinT(ph * 2f)
            if (att < 1f) {
                att += 0.02f
                if (att > 1f) att = 1f
            }
            if (gate > 0) {
                gate--
                env *= dec
            } else {
                env *= 0.994f
            }
            o[i] += x * env * att * vel * 0.38f
            val e = env * vel
            if (e > be[i]) be[i] = e
            i++
        }
        if (env < 0.001f) on = false
    }
}

/**
 * v22 のベース（モノ）：正弦＋少しずらした鋸を 24dB のローパス（打つたびに少し開く）に通し、1 オクターブ下の正弦を足す。
 * 打ち直しても今の大きさから立ち上げるので、プチッと鳴らない。
 */
private class Bass22 {
    private var on = false
    private var p1 = 0f
    private var p2 = 0f
    private var p3 = 0f
    private var f = 80f
    private var target = 80f
    private var amp = 0f
    private var attack = false
    private var gate = 0
    private var vel = 0f
    private var velT = 0f
    private var fenv = 0f
    private var lo1 = 0f
    private var bd1 = 0f
    private var lo2 = 0f
    private var bd2 = 0f
    private val det = Dsp.cents(6f)
    private val dec = Dsp.coef(0.2f)
    private val rel = Dsp.coef(0.025f)
    private val fdec = Dsp.coef(0.08f)
    private val gl = Dsp.coef(0.012f)

    /** v23：フィルターの開き（-1 は v22 の音のまま） */
    private var bright = -1f

    fun hit(freq: Float, v: Float, gateS: Float, from: Float, br: Float = -1f) {
        bright = br
        target = freq
        f = if (from > 0f) from else freq
        velT = v
        if (!on) vel = v
        gate = (gateS * Dsp.SR).toInt()
        attack = true
        fenv = 1f
        on = true
    }

    fun render(o: FloatArray, be: FloatArray, a: Int, b: Int) {
        if (!on) return
        var i = a
        while (i < b) {
            f = target + (f - target) * gl
            p1 += f / Dsp.SR
            if (p1 >= 1f) p1 -= 1f
            p2 += f * det / Dsp.SR
            if (p2 >= 1f) p2 -= 1f
            p3 += f * 0.5f / Dsp.SR
            if (p3 >= 1f) p3 -= 1f
            if (gate > 0) {
                gate--
                if (attack) {
                    amp += 0.023f
                    if (amp >= 1f) {
                        amp = 1f
                        attack = false
                    }
                } else {
                    amp = 0.6f + (amp - 0.6f) * dec
                }
            } else {
                attack = false
                amp *= rel
            }
            vel += (velT - vel) * 0.02f
            fenv *= fdec
            val br = bright
            val fc = if (br < 0f) (200f + 500f * fenv) * (0.85f + 0.3f * vel)
            else (210f + 260f * br + (600f + 900f * br) * fenv) * (0.85f + 0.3f * vel)
            val g = 2f * Dsp.sinT(fc / (2f * Dsp.SR))
            val x = Dsp.sinT(p1) + (if (br < 0f) 0.35f else 0.45f + 0.3f * br) * (p2 * 2f - 1f)
            lo1 += g * bd1
            bd1 += g * (x - lo1 - 1.3f * bd1)
            lo2 += g * bd2
            bd2 += g * (lo1 - lo2 - 1.3f * bd2)
            // v23：少し強く歪ませて、200〜800Hz の倍音で小さいスピーカーでも聞こえるようにする
            val s = if (br < 0f) sat18((lo2 + 0.7f * Dsp.sinT(p3)) * 0.9f) else sat18((lo2 + 0.55f * Dsp.sinT(p3)) * 1.8f) * 0.62f
            val e = amp * vel
            o[i] += s * e * 0.42f
            if (e > be[i]) be[i] = e
            i++
        }
        if (gate <= 0 && amp < 0.001f) {
            amp = 0f
            on = false
        }
    }
}

/** v22：小さくやわらかいリム（短い正弦＋少しのノイズ） */
private class Rim22 {
    private var on = false
    private var env = 0f
    private var att = 0f
    private var vel = 0f
    private var ph = 0f
    private var lp = 0f
    private val dc = Dsp.coef(0.012f)
    private val nz = Nz18(0x3A7F19C5)

    fun hit(v: Float) {
        vel = v
        env = 1f
        att = 0f
        ph = 0f
        on = true
    }

    fun render(o: FloatArray, a: Int, b: Int) {
        if (!on) return
        var i = a
        while (i < b) {
            ph += 430f / Dsp.SR
            if (ph >= 1f) ph -= 1f
            val n = nz.next()
            lp += (n - lp) * 0.25f
            if (att < 1f) att = minOf(1f, att + 0.05f)
            o[i] += (Dsp.sinT(ph) * 0.7f + lp * 0.35f) * env * att * vel
            env *= dc
            i++
        }
        if (env < 0.002f) on = false
    }
}

/** ハット（クローズ・オープン）：金属の矩形 3 つ＋ノイズを、高域だけ取り出して少しだけ丸める */
private class HatV(seed: Int) {
    var on = false
    var isOpen = false
    private var env = 0f
    private var dc = 0.99f
    private var vel = 0f
    private var gl = 1f
    private var gr = 1f
    private var lp = 0f
    private var z = 0f
    private var p1 = 0f
    private var p2 = 0f
    private var p3 = 0f
    private val nz = Nz18(seed)

    fun hit(v: Float, pan: Float, openH: Boolean, dm: Float) {
        env = 1f
        vel = v
        gl = 1f - 0.5f * pan
        gr = 1f + 0.5f * pan
        isOpen = openH
        dc = Dsp.coef(if (openH) 0.11f * dm else 0.016f * dm)
        on = true
    }

    fun choke() {
        if (on && isOpen) dc = Dsp.coef(0.01f)
    }

    fun render(hl: FloatArray, hr: FloatArray, a: Int, b: Int) {
        if (!on) return
        var i = a
        while (i < b) {
            p1 += 3180f / Dsp.SR
            if (p1 >= 1f) p1 -= 1f
            p2 += 4730f / Dsp.SR
            if (p2 >= 1f) p2 -= 1f
            p3 += 6270f / Dsp.SR
            if (p3 >= 1f) p3 -= 1f
            val sq = (if (p1 < 0.5f) 1f else -1f) + (if (p2 < 0.5f) 1f else -1f) + (if (p3 < 0.5f) 1f else -1f)
            val x = nz.next() * 0.75f + sq * 0.12f
            lp += (x - lp) * 0.62f
            val hp = x - lp
            z += (hp - z) * 0.75f
            val y = z * env * vel * 0.9f
            env *= dc
            hl[i] += y * gl
            hr[i] += y * gr
            i++
        }
        if (env < 0.002f) on = false
    }
}

/** パーカッション：0 ライド 1 シェイカー 2 トム（キーに合わせる） 3 メタル（FM のピン） */
private class PercV(seed: Int, private val v21: Boolean = false, private val soft: Boolean = false) {
    // v21：耳に刺さらないためのローパス（ライドのノイズ・メタル・合いの手）
    private val kRide = onePole(5000f)
    private val kMetal = onePole(3000f)
    private val kSoft = onePole(2500f)
    var on = false
    private var ty = 0
    private var env = 0f
    private var dc = 0.99f
    private var vel = 0f
    private var gl = 1f
    private var gr = 1f
    private var f = 100f
    private var ph = 0f
    private var ph2 = 0f
    private var ph3 = 0f
    private var ph4 = 0f
    private var fe = 0f
    private var fdc = 0.99f
    private var ie = 0f
    private var idc = 0.99f
    private var ce = 0f
    private var att = 1f
    private var lp = 0f
    private var lp2 = 0f
    private val nz = Nz18(seed)

    fun hit(t: Int, v: Float, freq: Float, dm: Float, pan: Float, tn: Float) {
        ty = t
        vel = v
        gl = 1f - 0.5f * pan
        gr = 1f + 0.5f * pan
        env = 1f
        lp = 0f
        lp2 = 0f
        ph = 0f
        ph2 = 0f
        ph3 = 0f
        ph4 = 0f
        ce = 1f
        when (t) {
            0 -> {
                f = 1900f * tn
                dc = Dsp.coef(0.26f * dm)
                if (v21) {
                    f *= 0.85f
                    dc = Dsp.coef(0.18f * dm)
                    vel = v * 0.75f
                }
            }
            1 -> {
                att = 0.05f
                dc = Dsp.coef(0.05f * dm)
            }
            2 -> {
                f = if (freq > 20f) freq else 110f
                fe = 1f
                fdc = Dsp.coef(0.03f)
                dc = Dsp.coef(0.16f * dm)
            }
            else -> {
                f = if (freq > 20f) freq else 330f
                ie = 1f
                idc = Dsp.coef(0.07f)
                dc = Dsp.coef(0.2f * dm)
                if (v21 && soft) {
                    dc = Dsp.coef(0.12f)
                    att = 0f
                }
            }
        }
        on = true
    }

    fun render(hl: FloatArray, hr: FloatArray, a: Int, b: Int) {
        if (!on) return
        var i = a
        while (i < b) {
            var s: Float
            when (ty) {
                0 -> {
                    ph += f / Dsp.SR
                    if (ph >= 1f) ph -= 1f
                    ph2 += f * 1.47f / Dsp.SR
                    if (ph2 >= 1f) ph2 -= 1f
                    ph3 += f * 2.09f / Dsp.SR
                    if (ph3 >= 1f) ph3 -= 1f
                    ph4 += f * 2.56f / Dsp.SR
                    if (ph4 >= 1f) ph4 -= 1f
                    val n = nz.next()
                    lp += (n - lp) * 0.5f
                    if (v21) {
                        lp2 += ((n - lp) - lp2) * kRide
                        s = (Dsp.sinT(ph) + 0.5f * Dsp.sinT(ph2) + 0.3f * Dsp.sinT(ph3) + 0.15f * Dsp.sinT(ph4)) * 0.2f + lp2 * 0.12f
                    } else {
                        s = (Dsp.sinT(ph) + 0.7f * Dsp.sinT(ph2) + 0.5f * Dsp.sinT(ph3) + 0.4f * Dsp.sinT(ph4)) * 0.2f + (n - lp) * 0.12f
                    }
                }
                1 -> {
                    val n = nz.next()
                    lp += (n - lp) * 0.4f
                    val h = n - lp
                    lp2 += (h - lp2) * 0.7f
                    if (att < 1f) {
                        att += 0.004f
                        if (att > 1f) att = 1f
                    }
                    s = lp2 * 0.6f * att
                }
                2 -> {
                    val fc = f * (1f + 0.9f * fe)
                    fe *= fdc
                    ph += fc / Dsp.SR
                    if (ph >= 1f) ph -= 1f
                    val n = nz.next()
                    s = sat18(Dsp.sinT(ph) * 1.4f) * 0.8f + (n - lp) * ce * 0.15f
                    lp = n
                    ce *= 0.985f
                }
                else -> {
                    if (v21) {
                        // v21：合いの手は整数比の丸い音、打楽器のメタルは FM を浅くしてローパス
                        ph += f / Dsp.SR
                        if (ph >= 1f) ph -= 1f
                        ph2 += f * (if (soft) 2f else 1.4142f) / Dsp.SR
                        if (ph2 >= 1f) ph2 -= 1f
                        val ix = (if (soft) 0.8f else 1.8f) * ie * 0.159f
                        ie *= idc
                        var w = Dsp.sinT(ph + ix * Dsp.sinT(ph2)) * 0.5f
                        if (!soft) {
                            val n = nz.next()
                            w += (n - lp) * ce * 0.1f
                            lp = n
                            ce *= 0.98f
                        }
                        lp2 += (w - lp2) * (if (soft) kSoft else kMetal)
                        s = lp2
                        if (soft) {
                            if (att < 1f) {
                                att += 0.01f
                                if (att > 1f) att = 1f
                            }
                            s *= att
                        }
                    } else {
                        ph += f / Dsp.SR
                        if (ph >= 1f) ph -= 1f
                        ph2 += f * 1.4142f / Dsp.SR
                        if (ph2 >= 1f) ph2 -= 1f
                        val ix = 3.2f * ie * 0.159f
                        ie *= idc
                        s = Dsp.sinT(ph + ix * Dsp.sinT(ph2)) * 0.5f
                        val n = nz.next()
                        s += (n - lp) * ce * 0.1f
                        lp = n
                        ce *= 0.98f
                    }
                }
            }
            val y = s * env * vel
            env *= dc
            hl[i] += y * gl
            hr[i] += y * gr
            i++
        }
        if (env < 0.0015f) on = false
    }
}

/** フックの声：0 ダブ・スタブ（鋸 4 本＋フィルター） 1 催眠シーケンス（FM） 2 メタル・ピン（非整数倍音の FM） 3 ダーク・アルペジオ（鋸のプラック） */
private class HookV(private val v21: Boolean = false) {
    private val kPing = onePole(3000f)
    var on = false
    private var ty = 0
    private var env = 0f
    private var dc = 0.999f
    private var att = 0f
    private var fenv = 0f
    private var fdc = 0.999f
    private var vel = 0f
    private var gl = 1f
    private var gr = 1f
    private var send = 0f
    private var cut = 0.3f

    // v19 の音色のゆれ（tm=0 なら v18 と同じ値）
    private var damp = 0.55f
    private var fm = 1f
    private val ph = FloatArray(4)
    private val inc = FloatArray(4)
    private var mph = 0f
    private var minc = 0f
    private var ie = 0f
    private var idc = 0.99f
    private var low = 0f
    private var band = 0f
    private var lp = 0f
    private var hpv = 0f

    fun hit(t: Int, midi: Int, v: Float, c: Float, sd: Float, pan: Float, tm: Float, ch: Int = 0) {
        damp = 0.55f - 0.2f * tm
        fm = 1f + 0.35f * tm
        ty = t
        vel = v
        cut = c
        send = sd
        gl = 1f - 0.5f * pan
        gr = 1f + 0.5f * pan
        att = 0f
        env = 1f
        fenv = 1f
        low = 0f
        band = 0f
        lp = 0f
        hpv = 0f
        ie = 1f
        for (k in 0 until 4) ph[k] = 0f
        mph = 0f
        val f = Dsp.mtof(midi)
        when (t) {
            0 -> {
                // v20：音階から積んだ和音（ch）。0 なら今までの m7
                for (k in 0 until 4) inc[k] = Dsp.mtof(midi + (if (ch != 0) (ch ushr (6 * k)) and 63 else HCH[k])) / Dsp.SR * HDET[k]
                dc = Dsp.coef(if (ch and (1 shl 27) != 0) 0.6f else 0.28f)
                fdc = Dsp.coef(0.2f)
            }
            1 -> {
                inc[0] = f / Dsp.SR
                minc = f / Dsp.SR
                dc = Dsp.coef(0.16f)
                idc = Dsp.coef(0.1f)
            }
            2 -> {
                inc[0] = f / Dsp.SR
                minc = f * 2.76f / Dsp.SR
                dc = Dsp.coef(if (v21) 0.3f else 0.4f)
                idc = Dsp.coef(0.045f)
            }
            else -> {
                inc[0] = f / Dsp.SR
                inc[1] = f * 1.005f / Dsp.SR
                dc = Dsp.coef(0.14f)
                fdc = Dsp.coef(0.1f)
            }
        }
        on = true
    }

    fun render(hl: FloatArray, hr: FloatArray, sn: FloatArray, a: Int, b: Int) {
        if (!on) return
        var i = a
        while (i < b) {
            if (att < 1f) {
                att += 0.012f
                if (att > 1f) att = 1f
            }
            var y: Float
            when (ty) {
                0 -> {
                    var s = 0f
                    for (k in 0 until 4) {
                        var p = ph[k] + inc[k]
                        if (p >= 1f) p -= 1f
                        ph[k] = p
                        s += p * 2f - 1f
                    }
                    s *= 0.22f
                    val fc = 160f + 2400f * cut * (0.25f + 0.75f * fenv)
                    val g = 2f * Dsp.sinT(fc / (2f * Dsp.SR))
                    low += g * band
                    val high = s - low - damp * band
                    band += g * high
                    y = low
                    fenv *= fdc
                }
                1 -> {
                    ph[0] += inc[0]
                    if (ph[0] >= 1f) ph[0] -= 1f
                    mph += minc
                    if (mph >= 1f) mph -= 1f
                    val ix = (0.6f + 3.2f * cut) * ie * 0.159f * fm
                    ie *= idc
                    val s = Dsp.sinT(ph[0] + ix * Dsp.sinT(mph))
                    lp += (s - lp) * (0.05f + 0.5f * cut)
                    y = lp * 0.8f
                }
                2 -> {
                    ph[0] += inc[0]
                    if (ph[0] >= 1f) ph[0] -= 1f
                    mph += minc
                    if (mph >= 1f) mph -= 1f
                    // v21：FM の深さは半分、明るさは cut 0.6 で頭打ち、そのあとローパス
                    val ix = if (v21) 2.25f * (0.5f + (if (cut > 0.6f) 0.6f else cut)) * ie * 0.159f * fm
                    else 4.5f * (0.5f + cut) * ie * 0.159f * fm
                    ie *= idc
                    var s = Dsp.sinT(ph[0] + ix * Dsp.sinT(mph))
                    hpv += (s - hpv) * 0.02f
                    s -= hpv
                    if (v21) {
                        lp += (s - lp) * kPing
                        s = lp
                    }
                    y = s * 0.7f
                }
                else -> {
                    ph[0] += inc[0]
                    if (ph[0] >= 1f) ph[0] -= 1f
                    ph[1] += inc[1]
                    if (ph[1] >= 1f) ph[1] -= 1f
                    val s = (ph[0] * 2f - 1f + ph[1] * 2f - 1f) * 0.3f
                    val fc = 180f + 1700f * cut * (0.2f + 0.8f * fenv)
                    val g = 2f * Dsp.sinT(fc / (2f * Dsp.SR))
                    low += g * band
                    val high = s - low - damp * band
                    band += g * high
                    y = low + Dsp.sinT(ph[0]) * 0.22f
                    fenv *= fdc
                }
            }
            y *= env * att * vel
            env *= dc
            hl[i] += y * gl
            hr[i] += y * gr
            sn[i] += y * send
            i++
        }
        if (env < 0.0008f) on = false
    }
}

/** 雰囲気：0 ドローン（キーの 5 度重ね・ゆっくりうなる） 1 暗いノイズ。どちらも 150Hz 以下を切り、とても静か */
private class Atmo18 {
    var type = -1
    var freq = 160f
    private var p1 = 0f
    private var p2 = 0f
    private var p3 = 0f
    private var lfo = 0f
    private var lpA = 0f
    private var lpB = 0f
    private var hp = 0f
    private val nz = Nz18(0x5A3C9E17)

    private var cr = 0f
    private var hp2 = 0f

    /** v22：2 変電所のようなハム（根音と 5 度） 3 レコードのようなスタティック 4 両方 */
    private fun hum22(m: Float): Float {
        var s = 0f
        if (type != 3) {
            val f = freq * 0.5f
            p1 += f / Dsp.SR
            if (p1 >= 1f) p1 -= 1f
            p2 += f * 1.5006f / Dsp.SR
            if (p2 >= 1f) p2 -= 1f
            p3 += f * 1.004f / Dsp.SR
            if (p3 >= 1f) p3 -= 1f
            s += (Dsp.sinT(p1) + 0.5f * Dsp.sinT(p3) + 0.45f * Dsp.sinT(p2)) * 0.35f * m
        }
        if (type != 2) {
            val n = nz.next()
            lpA += (n - lpA) * 0.15f
            lpB += (lpA - lpB) * 0.02f
            if (n > 0.9996f) cr = 0.8f
            cr *= 0.9f
            s += (lpA - lpB) * (0.8f + cr * 2f)
        }
        hp2 += (s - hp2) * 0.008f
        return s - hp2
    }

    fun next(): Float {
        lfo += 0.06f / Dsp.SR
        if (lfo >= 1f) lfo -= 1f
        val m = 0.65f + 0.35f * Dsp.sinT(lfo)
        if (type >= 2) return hum22(m)
        var s: Float
        if (type == 0) {
            p1 += freq / Dsp.SR
            if (p1 >= 1f) p1 -= 1f
            p2 += freq * 1.5003f / Dsp.SR
            if (p2 >= 1f) p2 -= 1f
            p3 += freq * 2.0021f / Dsp.SR
            if (p3 >= 1f) p3 -= 1f
            s = (Dsp.sinT(p1) + 0.6f * Dsp.sinT(p2) + 0.35f * Dsp.sinT(p3)) * 0.4f * m
        } else {
            val n = nz.next()
            lpA += (n - lpA) * 0.06f
            lpB += (lpA - lpB) * 0.06f
            s = (lpA - lpB) * 6f * m
        }
        hp += (s - hp) * 0.021f
        return s - hp
    }
}

/** テンポに合わせたピンポンのディレイ（時間はなめらかに動く） */
private class Dly18 {
    private val size = 3 * 44100
    private val bl = FloatArray(size)
    private val br = FloatArray(size)
    private var w = 0
    private var cur = 22050f
    var target = 22050f
    var fb = 0.35f
    private var lpL = 0f
    private var lpR = 0f
    var outL = 0f
    var outR = 0f

    fun process(x: Float) {
        cur += (target - cur) * 0.0003f
        var rp = w.toFloat() - cur
        if (rp < 0f) rp += size.toFloat()
        if (rp >= size.toFloat()) rp = 0f
        val i0 = rp.toInt()
        val fr = rp - i0.toFloat()
        val i1 = if (i0 + 1 >= size) 0 else i0 + 1
        val oL = bl[i0] + (bl[i1] - bl[i0]) * fr
        val oR = br[i0] + (br[i1] - br[i0]) * fr
        lpL += (oL - lpL) * 0.4f
        lpR += (oR - lpR) * 0.4f
        bl[w] = x + fb * lpR
        br[w] = fb * lpL
        w++
        if (w >= size) w = 0
        outL = oL
        outR = oR
    }
}

/** v19：暗いクラップ／スネア。10ms おきの 3 つの短いノイズ＋しっぽを 1.5kHz 付近の帯域に通し、200Hz の胴を少し足して歪ませる */
private class Clap19 {
    var on = false
    private var k = 0
    private var env = 0f
    private var dc = 0.999f
    private var vel = 0f
    private var low = 0f
    private var band = 0f
    private var bph = 0f
    private var be = 0f
    private val burst = Dsp.coef(0.004f)
    private val bodyDc = Dsp.coef(0.025f)
    private val gc = 2f * Dsp.sinT(1500f / (2f * Dsp.SR))
    private val nz = Nz18(0x6C078965)

    fun hit(v: Float, tau: Float) {
        k = 0
        env = 1f
        vel = v
        dc = Dsp.coef(if (tau > 0.01f) tau else 0.05f)
        bph = 0f
        be = 1f
        on = true
    }

    fun render(o: FloatArray, a: Int, b: Int) {
        if (!on) return
        var i = a
        while (i < b) {
            if (k == 441 || k == 882) env = 1f
            if (k == 1150) env = 0.8f
            val n = nz.next()
            low += gc * band
            val high = n - low - 0.7f * band
            band += gc * high
            bph += 200f / Dsp.SR
            if (bph >= 1f) bph -= 1f
            val s = band * env * 0.9f + Dsp.sinT(bph) * be * 0.3f
            o[i] += sat18(s * 1.8f) * vel * 0.5f
            env *= if (k < 1150) burst else dc
            be *= bodyDc
            k++
            i++
        }
        if (k > 1500 && env < 0.002f) on = false
    }
}

/** v19：暗い残響（プリディレイ 20ms・4 本の櫛形＋左右 2 段のオールパス。約 1.5 秒。低域と高域を切る） */
private class Rev19 {
    private val pre = FloatArray(882)
    private var pi = 0
    private val lens = intArrayOf(1423, 1557, 1617, 1801)
    private val comb = Array(4) { FloatArray(lens[it]) }
    private val ci = IntArray(4)
    private val st = FloatArray(4)
    private val gain = FloatArray(4) { Math.pow(10.0, -3.0 * lens[it] / (Dsp.SRD * 1.5)).toFloat() }
    private val c = FloatArray(4)
    private val apL = arrayOf(FloatArray(347), FloatArray(113))
    private val apR = arrayOf(FloatArray(379), FloatArray(131))
    private val iL = IntArray(2)
    private val iR = IntArray(2)
    private var hp = 0f
    private var lpL = 0f
    private var lpR = 0f
    var outL = 0f
    var outR = 0f

    private fun ap(buf: Array<FloatArray>, ix: IntArray, x: Float): Float {
        var v = x
        for (k in 0 until 2) {
            val bk = buf[k]
            val d = bk[ix[k]]
            val y = d - v
            bk[ix[k]] = v + d * 0.5f
            ix[k] = if (ix[k] + 1 >= bk.size) 0 else ix[k] + 1
            v = y
        }
        return v
    }

    fun process(x: Float) {
        val d = pre[pi]
        pre[pi] = x
        pi = if (pi + 1 >= pre.size) 0 else pi + 1
        hp += (d - hp) * 0.035f
        val inp = (d - hp) * 0.3f + 1e-18f
        for (k in 0 until 4) {
            val bk = comb[k]
            val o = bk[ci[k]]
            st[k] += (o - st[k]) * 0.6f
            bk[ci[k]] = inp + st[k] * gain[k]
            ci[k] = if (ci[k] + 1 >= bk.size) 0 else ci[k] + 1
            c[k] = o
        }
        lpL += (ap(apL, iL, c[0] + c[1] + c[2] + c[3]) - lpL) * 0.57f
        lpR += (ap(apR, iR, c[0] - c[1] + c[2] - c[3]) - lpR) * 0.57f
        outL = lpL
        outR = lpR
    }
}

/**
 * v21：キンキンをおさえる（片チャンネル・1 系統ぶんの状態）。
 * band = ローパス(6kHz) − ローパス(2.5kHz)。大きいときだけ band を引いて下げ、8kHz より上は常に約 2dB 下げる。
 */
private class Tame21 {
    private val kLo = onePole(2500f)
    private val kHi = onePole(6000f)
    private val kShelf = onePole(8000f)
    private var lo = 0f
    private var hi = 0f
    private var sh = 0f

    fun band(x: Float): Float {
        lo += (x - lo) * kLo
        hi += (x - hi) * kHi
        return hi - lo
    }

    /** cut は band を引く量（0 なら引かない） */
    fun out(x: Float, band: Float, cut: Float): Float {
        val y = x - band * cut
        sh += (y - sh) * kShelf
        return y - 0.206f * (y - sh)
    }
}

/**
 * v18 の音の心臓部（声・サイドチェイン・ドラムバス・ディレイ・マスターの軽いコンプ／リミッター）。
 * 流れ（Stream18Renderer）と試し聴き（PreviewPlayer18）が共有する。確保は作るときだけ。
 */
internal class Core18(private val v19: Boolean = false, private val v20: Boolean = false, private val v21: Boolean = false, private val v22: Boolean = false, private val v23: Boolean = false) {
    private val bass22 = Bass22()
    private val rim = Rim22()
    private var duck22 = 0f
    private var sc22 = 0f
    private val duckDc = Dsp.coef(0.11f)
    private val kick = Kick18()
    private val bass = Bass18()
    private val rum = Rumble18()
    private val atmo = Atmo18()
    private val dly = Dly18()
    private val rev = Reverb(0.0f, 0.6f)
    private val hats = Array(6) { HatV(0x2545F491 + it * 7919) }
    private val percs = Array(6) { PercV(0x1B873593 + it * 6151, v21) }
    private val hooks = Array(6) { HookV(v21) }
    // v19 だけの声とバス
    private val clap = Clap19()
    private val counter = PercV(0x3C6EF372, v21, true)
    // v21：高域の耳あたりをおさえる（D=ドラム側・R=クラップ／フック側）
    private val tameDL = Tame21()
    private val tameDR = Tame21()
    private val tameRL = Tame21()
    private val tameRR = Tame21()
    private var tameEnv = 0f
    private val tameAtk = 1f - Dsp.coef(0.002f)
    private val tameRel = 1f - Dsp.coef(0.08f)
    private val room19: Rev19? = if (v19) Rev19() else null
    private val pl = FloatArray(Dsp.MAXB)
    private val pr = FloatArray(Dsp.MAXB)
    private val ql = FloatArray(Dsp.MAXB)
    private val qr = FloatArray(Dsp.MAXB)
    private val cb = FloatArray(Dsp.MAXB)
    private var resF = 50f
    private var resPh = 0f
    private var resAmp = 0f
    private var resAtt = 0f
    private val resDc = Dsp.coef(0.12f)
    private var hsL = 0f
    private var hsR = 0f

    private var hRound = 0
    private var pRound = 0
    private var kRound = 0

    private val kb = FloatArray(Dsp.MAXB)
    private val ke = FloatArray(Dsp.MAXB)
    private val bb = FloatArray(Dsp.MAXB)
    private val be = FloatArray(Dsp.MAXB)
    private val hl = FloatArray(Dsp.MAXB)
    private val hr = FloatArray(Dsp.MAXB)
    private val kl = FloatArray(Dsp.MAXB)
    private val kr = FloatArray(Dsp.MAXB)
    private val sn = FloatArray(Dsp.MAXB)

    var bpm = 124f
    var rumGain = 1f
    var atmoGain = 1f
    private var fbT = 0.3f
    private var fbC = 0.3f
    private var rumT = 0f
    private var rumC = 0f
    private var atmoT = 0f
    private var atmoC = 0f
    private var dBeats = 0.75f
    private var scF = 0f
    private var scS = 0f
    private var dhp = 0f
    private var menv = 0f
    private var mg = 1f
    private var dcXL = 0f
    private var dcYL = 0f
    private var dcXR = 0f
    private var dcYR = 0f
    private var fadeN = 0

    init {
        rum.setDesign(0, 50f)
    }

    fun clear(n: Int) {
        kb.fill(0f, 0, n)
        ke.fill(0f, 0, n)
        bb.fill(0f, 0, n)
        be.fill(0f, 0, n)
        hl.fill(0f, 0, n)
        hr.fill(0f, 0, n)
        kl.fill(0f, 0, n)
        kr.fill(0f, 0, n)
        sn.fill(0f, 0, n)
        if (v19) {
            pl.fill(0f, 0, n)
            pr.fill(0f, 0, n)
            ql.fill(0f, 0, n)
            qr.fill(0f, 0, n)
            cb.fill(0f, 0, n)
        }
    }

    private fun freeHat(): HatV {
        for (h in hats) if (!h.on) return h
        val h = hats[hRound]
        hRound = (hRound + 1) % hats.size
        return h
    }

    private fun freePerc(): PercV {
        for (p in percs) if (!p.on) return p
        val p = percs[pRound]
        pRound = (pRound + 1) % percs.size
        return p
    }

    private fun freeHook(): HookV {
        for (h in hooks) if (!h.on) return h
        val h = hooks[kRound]
        kRound = (kRound + 1) % hooks.size
        return h
    }

    fun hit(e: E18) {
        when (e.ty) {
            E18.KICK -> {
                kick.hit(e.v, e.n, e.a > 0.5f, if (v20) e.b else 0f, v22)
                if (v22 && e.a <= 0.5f) duck22 = minOf(1f, e.v * 1.3f)
                if (v19 && e.a <= 0.5f) {
                    resPh = 0f
                    resAtt = 0f
                    resAmp = e.v * 0.07f
                }
            }
            E18.CLAP -> clap.hit(e.v, e.a)
            E18.BASS22 -> bass22.hit(e.a, e.v, e.b, e.c, if (v23) e.d else -1f)
            E18.RIM22 -> rim.hit(e.v)
            E18.RUMT -> rum.pulse(e.v)
            E18.BASS -> bass.hit(e.a, e.v, e.b, e.c)
            E18.HAT -> {
                for (h in hats) h.choke()
                freeHat().hit(e.v, e.a, false, e.b)
            }
            E18.OPEN -> freeHat().hit(e.v, e.a, true, e.b)
            E18.PERC -> (if (v19 && e.x > 0.5f) counter else freePerc()).hit(e.n, e.v, e.a, e.b, e.c, e.d)
            E18.HOOK -> freeHook().hit(e.n, e.a.toInt(), e.v, e.b, e.c, e.d, e.x, if (v20) e.ch else 0)
            E18.AUTO -> {
                if (e.v > 60f) bpm = e.v
                fbT = e.a
                rumT = e.b * rumGain
                atmoT = e.c * atmoGain
                dBeats = e.d
                atmo.type = (e.n and 7) - 1
                if (e.x > 20f) {
                    resF = e.x
                    atmo.freq = e.x * 4f
                    rum.setDesign(e.n shr 3, e.x)
                }
            }
        }
    }

    fun renderVoices(a: Int, b: Int) {
        kick.render(kb, ke, a, b)
        bass.render(bb, be, a, b)
        if (v22) {
            bass22.render(bb, be, a, b)
            rim.render(cb, a, b)
        }
        for (h in hats) h.render(hl, hr, a, b)
        if (v19) {
            for (p in percs) p.render(pl, pr, a, b)
            counter.render(ql, qr, a, b)
            clap.render(cb, a, b)
            // キーの根音に合わせた、ごく小さな短い共鳴
            if (resAmp > 0.0004f) for (i in a until b) {
                resPh += resF / Dsp.SR
                if (resPh >= 1f) resPh -= 1f
                if (resAtt < 1f) resAtt = minOf(1f, resAtt + 0.004f)
                kb[i] += Dsp.sinT(resPh) * resAmp * resAtt
                resAmp *= resDc
            }
        } else {
            for (p in percs) p.render(hl, hr, a, b)
        }
        for (h in hooks) h.render(kl, kr, sn, a, b)
    }

    fun mix(oL: FloatArray, oR: FloatArray, n: Int) {
        val room = room19
        if (room != null && v23) {
            mix23(room, oL, oR, n)
            return
        }
        if (room != null) {
            mix19(room, oL, oR, n)
            return
        }
        dly.target = dBeats * 60f / (if (bpm > 60f) bpm else 124f) * Dsp.SR
        fbC += (fbT - fbC) * 0.05f
        dly.fb = if (fbC > 0.6f) 0.6f else fbC
        for (i in 0 until n) {
            // サイドチェイン：キックの強さに合わせて、ベース・フック・雰囲気・ランブルを引っ込める（立ち上がりは速く、戻りはゆっくり）
            val tg = ke[i] * 3.2f
            val tgt = if (tg > 1f) 1f else tg
            scF += (tgt - scF) * (if (tgt > scF) 0.35f else 0.00028f)
            scS += (tgt - scS) * (if (tgt > scS) 0.35f else 0.00013f)
            rumC += (rumT - rumC) * 0.0004f
            atmoC += (atmoT - atmoC) * 0.0004f

            val kk = kb[i]
            val rm = rum.process(kk) * rumC * (1f - 0.95f * scS)
            val bs = bb[i] * (1f - 0.5f * scF)
            var at = 0f
            if (atmoC > 0.0003f) at = atmo.next() * atmoC * (1f - 0.7f * scF)

            // ドラムバス：キックとハット・パーカッションを 1 つにして、やさしく飽和＋短い共有ルーム
            val h0 = hl[i] * 0.5f
            val h1 = hr[i] * 0.5f
            val dl = sat18((kk * 0.9f + h0) * 1.1f) * 0.9f
            val dr = sat18((kk * 0.9f + h1) * 1.1f) * 0.9f
            rev.process((h0 + h1) * 0.4f)

            // フックのディレイ：低域を切って、グルーヴの一部として鳴らす
            dhp += (sn[i] - dhp) * 0.05f
            dly.process(sn[i] - dhp)
            val hk = 1f - 0.4f * scF

            var l = dl + bs + rm + at + kl[i] * 0.55f * hk + rev.outL * 0.06f + dly.outL * 0.7f * hk
            var r = dr + bs + rm + at + kr[i] * 0.55f * hk + rev.outR * 0.06f + dly.outR * 0.7f * hk

            // マスター：やさしいコンプ（リミッター）
            val al = abs(l)
            val ar = abs(r)
            val pk = if (al > ar) al else ar
            menv += (pk - menv) * (if (pk > menv) 0.05f else 0.0002f)
            val gt = if (menv > 0.7f) (0.7f + (menv - 0.7f) * 0.3f) / menv else 1f
            mg += (gt - mg) * (if (gt < mg) 0.01f else 0.0005f)
            l = sat18(l * mg)
            r = sat18(r * mg)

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
    }

    /** v19 のミックス：暗いハット・軽いサイドチェイン・暗い残響 */
    private fun mix19(room: Rev19, oL: FloatArray, oR: FloatArray, n: Int) {
        dly.target = dBeats * 60f / (if (bpm > 60f) bpm else 124f) * Dsp.SR
        fbC += (fbT - fbC) * 0.05f
        dly.fb = if (fbC > 0.6f) 0.6f else fbC
        for (i in 0 until n) {
            // サイドチェイン：キックの強さに合わせて、ベース・フック・雰囲気・ランブルを引っ込める（立ち上がりは速く、戻りはゆっくり）
            val tg = ke[i] * 3.2f
            val tgt = if (tg > 1f) 1f else tg
            scF += (tgt - scF) * (if (tgt > scF) 0.35f else 0.00028f)
            scS += (tgt - scS) * (if (tgt > scS) 0.35f else 0.00013f)
            rumC += (rumT - rumC) * 0.0004f
            atmoC += (atmoT - atmoC) * 0.0004f

            val kk = kb[i]
            val rm = rum.process(kk) * rumC * (1f - 0.95f * scS)
            // v22：ベースは約 5dB のサイドチェイン（速く下がり、約 110ms で戻る）
            if (v22) {
                duck22 *= duckDc
                sc22 += (duck22 - sc22) * 0.01f
            }
            val bs = if (v22) bb[i] * (1f - 0.44f * sc22) else bb[i] * (1f - 0.45f * scF)
            var at = 0f
            if (atmoC > 0.0003f) at = atmo.next() * atmoC * (1f - 0.3f * scF)

            // ドラムバス：キックとハット・パーカッションを 1 つにして、やさしく飽和＋短い共有ルーム
            // ハットの高域を少し下げる（9kHz より上が約 4dB 下）
            hsL += (hl[i] - hsL) * 0.55f
            hsR += (hr[i] - hsR) * 0.55f
            val tl = hl[i] - 0.4f * (hl[i] - hsL)
            val tr = hr[i] - 0.4f * (hr[i] - hsR)
            var h0 = (tl + pl[i] + ql[i]) * 0.5f
            var h1 = (tr + pr[i] + qr[i]) * 0.5f
            val hk = 1f - 0.25f * scF
            // v21：キック・ベース・ランブル以外の合計の 2.5〜6kHz を、大きいときだけ下げる
            var restL = 0f
            var restR = 0f
            if (v21) {
                // room・ディレイの戻りは 1 サンプル前の値を使う
                restL = cb[i] + room.outL * 0.6f + kl[i] * 0.55f * hk + dly.outL * 0.7f * hk
                restR = cb[i] + room.outR * 0.6f + kr[i] * 0.55f * hk + dly.outR * 0.7f * hk
                val bdl = tameDL.band(h0)
                val bdr = tameDR.band(h1)
                val brl = tameRL.band(restL)
                val brr = tameRR.band(restR)
                val al21 = abs(bdl + brl)
                val ar21 = abs(bdr + brr)
                val pk21 = if (al21 > ar21) al21 else ar21
                tameEnv += (pk21 - tameEnv) * (if (pk21 > tameEnv) tameAtk else tameRel)
                // ゲインは 1〜0.5。2.4 倍して引くと、真ん中（4kHz 付近）で最大約 6dB 下がる
                var g21 = if (tameEnv > 0.06f) 0.06f / tameEnv else 1f
                if (g21 < 0.5f) g21 = 0.5f
                val cut21 = (1f - g21) * 2.4f
                h0 = tameDL.out(h0, bdl, cut21)
                h1 = tameDR.out(h1, bdr, cut21)
                restL = tameRL.out(restL, brl, cut21)
                restR = tameRR.out(restR, brr, cut21)
            }
            val dl = sat18((kk * 0.9f + h0) * 1.1f) * 0.9f
            val dr = sat18((kk * 0.9f + h1) * 1.1f) * 0.9f
            rev.process((h0 + h1) * 0.4f)

            // フックのディレイ：低域を切って、グルーヴの一部として鳴らす
            dhp += (sn[i] - dhp) * 0.05f
            dly.process(sn[i] - dhp)

            // 暗い残響への送り：クラップ 0.35・打楽器 0.15・フック 0.18・合いの手 0.25・ハット 0.05
            room.process(
                cb[i] * 0.35f + (pl[i] + pr[i]) * 0.075f + (kl[i] + kr[i]) * 0.09f + (ql[i] + qr[i]) * 0.125f + (tl + tr) * 0.025f
            )

            var l: Float
            var r: Float
            if (v21) {
                l = dl + restL + bs + rm + at + rev.outL * 0.06f
                r = dr + restR + bs + rm + at + rev.outR * 0.06f
            } else {
                l = dl + cb[i] + room.outL * 0.6f + bs + rm + at + kl[i] * 0.55f * hk + rev.outL * 0.06f + dly.outL * 0.7f * hk
                r = dr + cb[i] + room.outR * 0.6f + bs + rm + at + kr[i] * 0.55f * hk + rev.outR * 0.06f + dly.outR * 0.7f * hk
            }

            // マスター：やさしいコンプ（リミッター）
            val al = abs(l)
            val ar = abs(r)
            val pk = if (al > ar) al else ar
            menv += (pk - menv) * (if (pk > menv) 0.05f else 0.0002f)
            val gt = if (menv > 0.7f) (0.7f + (menv - 0.7f) * 0.3f) / menv else 1f
            mg += (gt - mg) * (if (gt < mg) 0.01f else 0.0005f)
            l = sat18(l * mg)
            r = sat18(r * mg)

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
    }

    // v23 の状態：ハットを丸めるローパスと、左右を広げる短いディレイ
    private var h23aL = 0f
    private var h23aR = 0f
    private var h23bL = 0f
    private var h23bR = 0f
    private val wide = FloatArray(1024)
    private var wideW = 0
    private var wideHp = 0f
    private var wideHp2 = 0f
    private var sideHp = 0f
    private var sideHp2 = 0f
    private var low23a = 0f

    /** v23 のミックス：キックを下げてベースを前に。上ものを聞こえる大きさにして、左右に広げる */
    private fun mix23(room: Rev19, oL: FloatArray, oR: FloatArray, n: Int) {
        dly.target = dBeats * 60f / (if (bpm > 60f) bpm else 124f) * Dsp.SR
        fbC += (fbT - fbC) * 0.05f
        dly.fb = if (fbC > 0.6f) 0.6f else fbC
        for (i in 0 until n) {
            val tg = ke[i] * 3.2f
            val tgt = if (tg > 1f) 1f else tg
            scF += (tgt - scF) * (if (tgt > scF) 0.35f else 0.00028f)
            scS += (tgt - scS) * (if (tgt > scS) 0.35f else 0.00013f)
            rumC += (rumT - rumC) * 0.0004f
            atmoC += (atmoT - atmoC) * 0.0004f
            duck22 *= duckDc
            sc22 += (duck22 - sc22) * 0.01f

            val kk = kb[i]
            val rm = rum.process(kk) * rumC * (1f - 0.95f * scS) * Mix23.RUMBLE
            val bs = bb[i] * (1f - 0.5f * sc22) * Mix23.BASS
            var at = 0f
            if (atmoC > 0.0003f) at = atmo.next() * atmoC * (1f - 0.3f * scF) * Mix23.ATMO

            // ハット：2 段のローパス（約 8kHz）で、上の端をおさえる
            h23aL += (hl[i] - h23aL) * 0.56f
            h23aR += (hr[i] - h23aR) * 0.56f
            h23bL += (h23aL - h23bL) * 0.56f
            h23bR += (h23aR - h23bR) * 0.56f
            val tl = h23bL * Mix23.HAT
            val tr = h23bR * Mix23.HAT
            val perL = (pl[i] + ql[i]) * Mix23.PERC
            val perR = (pr[i] + qr[i]) * Mix23.PERC
            val cl = cb[i] * Mix23.CLAP
            val hk = 1f - 0.25f * scF
            val hkL = kl[i] * 0.55f * hk * Mix23.HOOK
            val hkR = kr[i] * 0.55f * hk * Mix23.HOOK
            val dyL = dly.outL * 0.7f * hk * Mix23.FX
            val dyR = dly.outR * 0.7f * hk * Mix23.FX
            val rvL = room.outL * 0.6f * Mix23.FX
            val rvR = room.outR * 0.6f * Mix23.FX

            var h0 = tl * 0.5f + perL * 0.5f
            var h1 = tr * 0.5f + perR * 0.5f
            var restL = cl + hkL + dyL + rvL
            var restR = cl + hkR + dyR + rvR
            // 2.5〜6kHz は、大きいときだけ下げる（v21 と同じしくみ）
            val bdl = tameDL.band(h0)
            val bdr = tameDR.band(h1)
            val brl = tameRL.band(restL)
            val brr = tameRR.band(restR)
            val al21 = abs(bdl + brl)
            val ar21 = abs(bdr + brr)
            val pk21 = if (al21 > ar21) al21 else ar21
            tameEnv += (pk21 - tameEnv) * (if (pk21 > tameEnv) tameAtk else tameRel)
            var g21 = if (tameEnv > Mix23.TAME) Mix23.TAME / tameEnv else 1f
            if (g21 < 0.5f) g21 = 0.5f
            val cut21 = (1f - g21) * 2.4f
            h0 = tameDL.out(h0, bdl, cut21)
            h1 = tameDR.out(h1, bdr, cut21)
            restL = tameRL.out(restL, brl, cut21)
            restR = tameRR.out(restR, brr, cut21)

            // 左右の広がり：上ものの合計を約 200Hz より上だけ取り出し、11ms 遅らせて左右に逆向きで足す（モノラルにすると消える）
            val up = (h0 + h1 + restL + restR) * 0.5f + at
            wideHp += (up - wideHp) * 0.03f
            val u1 = up - wideHp
            wideHp2 += (u1 - wideHp2) * 0.03f
            wide[wideW] = u1 - wideHp2
            val side = wide[(wideW - 485) and 1023] * Mix23.WIDTH
            wideW = (wideW + 1) and 1023

            val dl = sat18((kk * Mix23.KICK * 0.9f + h0) * 1.1f) * 0.9f
            val dr = sat18((kk * Mix23.KICK * 0.9f + h1) * 1.1f) * 0.9f
            rev.process((h0 + h1) * 0.4f)
            dhp += (sn[i] - dhp) * 0.05f
            dly.process(sn[i] - dhp)
            room.process(
                cb[i] * 0.45f + (pl[i] + pr[i]) * 0.11f + (kl[i] + kr[i]) * 0.22f + (ql[i] + qr[i]) * 0.125f + (hl[i] + hr[i]) * 0.04f
            )

            var l = dl + restL + bs + rm + at + side + rev.outL * 0.06f
            var r = dr + restR + bs + rm + at - side + rev.outR * 0.06f

            // 約 90Hz より下を 1dB ほど下げる（このあと全版共通の LowMaster が低音を持ち上げるぶん）
            val lm = (l + r) * 0.5f
            low23a += (lm - low23a) * 0.0128f
            l -= low23a * Mix23.LOW_CUT
            r -= low23a * Mix23.LOW_CUT

            // 低音はモノラル：左右の差は約 200Hz より下を切る
            val md = (l + r) * 0.5f
            var sd = (l - r) * 0.5f
            sideHp += (sd - sideHp) * 0.03f
            sd -= sideHp
            sideHp2 += (sd - sideHp2) * 0.03f
            sd -= sideHp2
            l = md + sd
            r = md - sd

            val al = abs(l)
            val ar = abs(r)
            val pk = if (al > ar) al else ar
            menv += (pk - menv) * (if (pk > menv) 0.05f else 0.0002f)
            val gt = if (menv > 0.7f) (0.7f + (menv - 0.7f) * 0.3f) / menv else 1f
            mg += (gt - mg) * (if (gt < mg) 0.01f else 0.0005f)
            l = sat18(l * mg)
            r = sat18(r * mg)

            val yl = l - dcXL + 0.9985f * dcYL
            dcXL = l
            dcYL = yl
            val yr = r - dcXR + 0.9985f * dcYR
            dcXR = r
            dcYR = yr
            var g = 0.95f * Mix23.OUT
            if (fadeN < 2000) {
                g *= fadeN / 2000f
                fadeN++
            }
            oL[i] = yl * g
            oR[i] = yr * g
        }
    }
}

private class BarRec18(var t: Int, val bar: Int, val barSamples: Double, val bpm: Int)

private val LS18 = floatArrayOf(1.1f, 1.0f, 2.2f, 3f, 3f, 3.5f, 2.5f, 0f, 2.5f, 1.3f, 3f)

/**
 * v18 の再生。トラックの計画（Plan18）から小節ごとの演奏データ（Gen18）を作り、Core18 で鳴らす。
 * Engine・AiDj には DjLive として見える。
 */
class Stream18Renderer(val startSeed: Long, startSeg: Int, val mask: Long, favLog: String = "", val ver: Int = 18) : DjLive {
    private val plan = Plan18(startSeed, mask, ver)
    private val core = Core18(ver >= 19, ver >= 20, ver >= 21, ver >= 22, ver >= 23)
    private val announced = HashSet<Int>()
    private var aiRev = -1
    private val pending = ArrayList<E18>(512)
    private val tmp = ArrayList<E18>(128)
    private var head = 0
    private var bar = startSeg * 8
    private var nextT = 0.0
    private val recs = ArrayList<BarRec18>()
    private var pos = 0
    private var seenSwap = 0

    override val lv = FloatArray(24)
    private val slotGain = FloatArray(24) { 1f }

    init {
        if (favLog.isNotEmpty()) {
            plan.loadLog(favLog)
        } else {
            syncAi()
            plan.queue(Learn.snapshotDir(true))
            plan.queue(reqDir(Prefs.request))
            plan.queue(styleDir())
        }
        plan.advanceTo(startSeg)
        if (favLog.isNotEmpty()) {
            announced.addAll(plan.registeredNums())
            syncAi()
            plan.queue(Learn.snapshotDir(true))
            if (plan.reqMode != Prefs.request) plan.queue(reqDir(Prefs.request))
        }
    }

    override fun syncAi() {
        val rv = AiLib.rev.value
        if (rv == aiRev) return
        aiRev = rv
        val lib = AiLib.designs()
        val nums = HashSet<Int>()
        for (x in lib) {
            nums.add(x.num)
            if (announced.add(x.num)) {
                val d = Dir10(0, "a")
                d.nz = x.num
                val abOk = x.grp > 0 && (x.ab == 'A' || x.ab == 'B')
                d.ev = AiLib.letter(x.type).toString() + (if (abOk) x.ab.toString() else "")
                d.req = if (abOk) x.grp else 0
                d.item = x
                plan.queue(d)
            }
        }
        val gone = ArrayList<Int>()
        for (n in announced) if (!nums.contains(n)) gone.add(n)
        for (n in gone) {
            announced.remove(n)
            val d = Dir10(0, "x")
            d.nz = n
            plan.queue(d)
        }
    }

    override fun auditionCheck() {
        val used = plan.usedNums()
        if (used.isEmpty()) return
        val active = plan.activeAiNums()
        val ex = HashMap<Int, Float>()
        val tot = HashMap<Int, Float>()
        for (x in AiLib.designs()) if (x.grp > 0 && used.contains(x.num)) {
            ex[x.num] = Learn.explicitScore(x.key)
            tot[x.num] = Learn.scoreOf(x.key)
        }
        if (ex.isNotEmpty()) AiLib.resolveAb(used, active, ex, tot)
    }

    override fun noteAiEvent(ev: Int) {
        plan.noteEvent(ev)
    }

    override fun nudge() {
        plan.nudge()
    }

    override fun queue(d: Dir10) {
        plan.queue(d)
    }

    private fun reqDir(m: Int): Dir10 {
        val d = Dir10(0, "q")
        d.req = m
        return d
    }

    /** 設定（主旋律・場面の長さ・フックの種類）の写し。ログに残り、お気に入りの再生で同じになる */
    private fun styleDir(): Dir10 {
        val d = Dir10(0, "m")
        d.nz = if (Prefs.melodyOn) 1 else 0
        d.req = Prefs.sceneLen
        d.rc = Prefs.hookMask18
        return d
    }

    override fun setStyle15() {
        plan.queue(styleDir())
    }

    override fun setRequest(m: Int) {
        plan.queue(reqDir(m))
    }

    override fun nudgeReq(n: Int) {
        val d = Dir10(0, "z")
        d.nz = n
        plan.queue(d)
    }

    override fun autoSleep() {
        val d = Dir10(0, "q")
        d.auto = true
        d.req = 5
        plan.queue(d)
    }

    override fun setSleepLeft(f: Float) {
        plan.sleepLeft = f
    }

    override fun removeRating(rid: Int) {
        plan.removeRating(rid)
    }

    override fun logJson(): String = plan.logJson

    override fun aiIntent(): String = plan.aiIntent

    override fun previewTonic(): Int = if (plan.tracks.isEmpty()) 9 else plan.tracks[plan.tracks.size - 1].tonic

    override fun duck(slot: Int, g: Float) {
        if (slot in 0 until 24) slotGain[slot] = g
    }

    override fun position(): Int = pos

    override fun nearEnd(cf: Int): Boolean = false

    private fun insert(e: E18) {
        var i = pending.size
        while (i > head && pending[i - 1].t > e.t) i--
        pending.add(i, e)
    }

    private fun rebase() {
        val off = pos
        for (i in head until pending.size) {
            val e = pending[i]
            pending[i] = E18(e.t - off, e.ty, e.v, e.a, e.b, e.c, e.d, e.n, e.x, e.ch)
        }
        for (r in recs) r.t -= off
        nextT -= off.toDouble()
        pos = 0
    }

    private fun genBar() {
        tmp.clear()
        val t0 = nextT.toInt()
        plan.advanceTo(bar / 8)
        if (plan.swapStamp != seenSwap) {
            seenSwap = plan.swapStamp
            for (i in slotGain.indices) slotGain[i] = 1f
        }
        val bpm = plan.bpmAt(bar)
        val bs = 240.0 / bpm * Dsp.SRD
        Gen18.bar(plan, bar, t0, bs, tmp)
        for (e in tmp) insert(e)
        recs.add(BarRec18(t0, bar, bs, Math.round(bpm)))
        nextT += bs
        bar++
    }

    override fun snapshot(playing: Boolean, bands: FloatArray): NowPlaying {
        val r: BarRec18? = if (recs.isEmpty()) null else recs[0]
        if (r == null) return nowPlaying18(startSeed, mask, plan, bar, 0f, playing, bands, Math.round(plan.bpmAt(bar)))
        var stepPos = 0f
        if (r.barSamples > 0.0) {
            var f = ((pos - r.t) / r.barSamples).toFloat()
            if (f < 0f) f = 0f
            if (f > 0.999f) f = 0.999f
            stepPos = f * 16f
        }
        return nowPlaying18(startSeed, mask, plan, r.bar, stepPos, playing, bands, r.bpm)
    }

    private fun slotOf(ty: Int): Int = when (ty) {
        E18.KICK -> 0
        E18.RUMT -> 1
        E18.BASS -> 2
        E18.HAT -> 3
        E18.OPEN -> 4
        E18.PERC -> 5
        E18.CLAP -> 5
        E18.BASS22 -> 2
        E18.RIM22 -> 5
        E18.HOOK -> 6
        else -> -1
    }

    override fun render(oL: FloatArray, oR: FloatArray, n: Int) {
        if (pos > 1_500_000_000) rebase()
        core.clear(n)
        for (i in lv.indices) lv[i] *= 0.86f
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
                core.renderVoices(cursor, off)
                cursor = off
            }
            val slot = slotOf(e.ty)
            if (e.ty == E18.AUTO) {
                core.rumGain = slotGain[1]
                core.atmoGain = slotGain[7]
                core.hit(e)
                val rl = e.b * 1.2f
                if (rl > lv[1]) lv[1] = if (rl > 1f) 1f else rl
                val al = e.c * 8f
                if (al > lv[7]) lv[7] = if (al > 1f) 1f else al
            } else if (slot >= 0) {
                val gn = slotGain[slot]
                val ee = if (gn < 0.999f) E18(e.t, e.ty, e.v * gn, e.a, e.b, e.c, e.d, e.n, e.x, e.ch) else e
                val lvv = ee.v * LS18[e.ty]
                if (lvv > lv[slot]) lv[slot] = if (lvv > 1f) 1f else lvv
                core.hit(ee)
            }
        }
        if (cursor < n) core.renderVoices(cursor, n)
        core.mix(oL, oR, n)
        if (head > 512) {
            pending.subList(0, head).clear()
            head = 0
        }
        pos = end
    }
}

/** 試し聴き用（v18 の音のデザイン）。流れとは別の声を持ち、あらかじめ作った演奏データを鳴らすだけ */
class PreviewPlayer18(evs: List<E18>, private val total: Int) : PvSrc {
    private val list = evs.sortedBy { it.t }
    private val core = Core18()
    private var pos = 0
    private var head = 0

    override val done: Boolean get() = pos >= total + 22050

    override fun render(oL: FloatArray, oR: FloatArray, n: Int) {
        core.clear(n)
        val end = pos + n
        var cursor = 0
        while (head < list.size && list[head].t < end) {
            val e = list[head]
            head++
            var off = e.t - pos
            if (off < 0) off = 0
            if (off > n) off = n
            if (off > cursor) {
                core.renderVoices(cursor, off)
                cursor = off
            }
            core.hit(e)
        }
        if (cursor < n) core.renderVoices(cursor, n)
        core.mix(oL, oR, n)
        pos = end
    }
}
