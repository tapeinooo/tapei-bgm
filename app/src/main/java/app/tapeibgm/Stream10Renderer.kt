package app.tapeibgm

import kotlin.math.abs
import kotlin.math.exp

private class Nz10(private var s: Int) {
    fun next(): Float {
        var x = s
        x = x xor (x shl 13)
        x = x xor (x ushr 17)
        x = x xor (x shl 5)
        s = x
        return x * (1f / 2147483648f)
    }
}

/** v12：キックのサブ層。ty 1=サブブーム 2=ランブル 3=まるい 4=どすん 5=パンチ+サブ の、尾のサインの強さと時定数（秒） */
private val KSUBA = floatArrayOf(0f, 0.55f, 0.30f, 0.35f, 0.40f, 0.60f)
private val KSUBT = floatArrayOf(0.1f, 0.09f, 0.07f, 0.12f, 0.10f, 0.05f)

private class Kick10 {
    private val nz = Nz10(0x1234567)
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
    private var drv = 0f
    private var subA = 0f
    private var subMul = 0.99f
    private var se = 0f

    fun hit(e: Ev10) {
        f0 = e.x1
        f1 = e.x2
        aMul = exp(-1.0 / (e.x3 * Dsp.SRD)).toFloat()
        fMul = exp(-1.0 / (e.x4 * Dsp.SRD)).toFloat()
        clkMul = exp(-1.0 / (0.002 * Dsp.SRD)).toFloat()
        clk = e.x5 / 100f
        drv = e.x6
        fe = 1f
        ae = 1f
        vel = e.vel
        ph = 0f
        if (e.ty in 1..5) {
            subA = KSUBA[e.ty]
            subMul = exp(-1.0 / (KSUBT[e.ty] * Dsp.SRD)).toFloat()
            se = 1f
        } else {
            subA = 0f
            se = 0f
        }
        on = true
    }

    /** ke があれば、キックの大きさ（なめらかな包絡）をそこへ足す（v12 のサイドチェイン用） */
    fun render(o: FloatArray, a: Int, b: Int, ke: FloatArray? = null) {
        if (!on) return
        val inv = 1f / Dsp.SR
        for (i in a until b) {
            fe *= fMul
            ae *= aMul
            var amp = ae
            if (subA > 0f) {
                se *= subMul
                amp = ae + subA * se
            }
            val f = f1 + (f0 - f1) * fe
            ph += f * inv
            if (ph >= 1f) ph -= 1f
            var s = Dsp.sinT(ph) * amp
            if (clk > 0.001f) {
                s += nz.next() * clk
                clk *= clkMul
            }
            if (drv > 0.01f) s = s * (1f + drv) / (1f + drv * abs(s))
            o[i] += s * vel * 0.62f
            if (ke != null) ke[i] += amp * vel * 0.62f
            if (amp < 0.0008f) {
                on = false
                break
            }
        }
    }
}

/**
 * ベース。ty 0=のこぎり＋サイン 1=サブ（サイン） 2=やわらかいアシッド（共鳴ローパス） 3=FM プラック
 * v12：4=ピュアなサインのサブ 5=やさしいリース（小さくずらした 2 本ののこぎり＋サブ） 6=ゆっくり開閉するダブのサブ 7=主音を伸ばすドローン 8=やわらかい立ち上がりの転がるサブ
 */
private class Bass10 {
    var on = false
    private var ty = 0
    private var ph = 0f
    private var ph2 = 0f
    private var lfo = 0f
    private var lfo2 = 0f
    private var inc = 0f
    private var env = 0f
    private var aMul = 0.999f
    private var relMul = 0.99f
    private var attN = 90
    private var fenv = 0f
    private var fMul = 0.999f
    private var cTop = 800f
    private var cLo = 120f
    private var q = 0.5f
    private var vel = 0f
    private var age = 0
    private var gate = 0
    private var lp1 = 0f
    private var lp2 = 0f
    private var low = 0f
    private var band = 0f

    fun hit(e: Ev10) {
        ty = e.ty
        inc = e.x1 / Dsp.SR
        aMul = exp(-1.0 / (e.x2 * Dsp.SRD)).toFloat()
        cTop = e.x3
        fMul = exp(-1.0 / (e.x4 * Dsp.SRD)).toFloat()
        cLo = e.x5
        q = e.x6
        gate = if (e.n < 200) 200 else e.n
        relMul = when (ty) {
            7 -> exp(-1.0 / (0.09 * Dsp.SRD)).toFloat()
            4, 6 -> exp(-1.0 / (0.025 * Dsp.SRD)).toFloat()
            5, 8 -> exp(-1.0 / (0.015 * Dsp.SRD)).toFloat()
            else -> exp(-1.0 / (0.006 * Dsp.SRD)).toFloat()
        }
        attN = when (ty) {
            4 -> 200
            5 -> 150
            6 -> 180
            7 -> 6000
            8 -> 260
            else -> 90
        }
        vel = e.vel
        env = 1f
        fenv = 1f
        age = 0
        on = true
    }

    /** be があれば、ベースの大きさ（包絡）をそこへ足す（v12 の ドローンよけ用） */
    fun render(o: FloatArray, a: Int, b: Int, be: FloatArray? = null) {
        if (!on) return
        for (i in a until b) {
            ph += inc
            if (ph >= 1f) ph -= 1f
            fenv *= fMul
            val fc = cLo + (cTop - cLo) * fenv
            var g = fc * (6.2831855f / Dsp.SR)
            if (g > 0.45f) g = 0.45f
            val y: Float
            var lvl = 0.38f
            when (ty) {
                1 -> {
                    val osc = Dsp.sinT(ph) + 0.16f * Dsp.sinT(2f * ph)
                    lp1 += (osc - lp1) * (g / (1f + g))
                    y = lp1
                    lvl = 0.42f
                }
                2 -> {
                    val osc = 2f * ph - 1f
                    low += g * band
                    val high = osc - low - q * band
                    band += g * high
                    y = low * 0.8f
                    lvl = 0.30f
                }
                3 -> {
                    val idx = 0.4f + 1.8f * fenv
                    y = Dsp.sinT(ph + 0.16f * idx * Dsp.sinT(2f * ph))
                    lvl = 0.34f
                }
                4 -> {
                    y = Dsp.sinT(ph)
                    lvl = 0.46f
                }
                5 -> {
                    ph2 += inc * 1.007f
                    if (ph2 >= 1f) ph2 -= 1f
                    val osc = ((2f * ph - 1f) + (2f * ph2 - 1f)) * 0.28f + Dsp.sinT(ph) * 0.75f
                    val k = g / (1f + g)
                    lp1 += (osc - lp1) * k
                    lp2 += (lp1 - lp2) * k
                    y = lp2
                    lvl = 0.42f
                }
                6 -> {
                    val osc = Dsp.sinT(ph) + 0.4f * Dsp.sinT(2f * ph) + 0.16f * Dsp.sinT(3f * ph)
                    val k = g / (1f + g)
                    lp1 += (osc - lp1) * k
                    lp2 += (lp1 - lp2) * k
                    val z = lp2 * 1.4f
                    y = z / (1f + 0.5f * abs(z))
                    lvl = 0.40f
                }
                7 -> {
                    lfo += 0.17f / Dsp.SR
                    if (lfo >= 1f) lfo -= 1f
                    lfo2 += 0.063f / Dsp.SR
                    if (lfo2 >= 1f) lfo2 -= 1f
                    ph += inc * 0.003f * Dsp.sinT(lfo)
                    y = (Dsp.sinT(ph) + 0.1f * Dsp.sinT(2f * ph)) * (0.9f + 0.1f * Dsp.sinT(lfo2))
                    lvl = 0.44f
                }
                8 -> {
                    val osc = Dsp.sinT(ph) + 0.22f * Dsp.sinT(2f * ph)
                    lp1 += (osc - lp1) * (g / (1f + g))
                    y = lp1
                    lvl = 0.42f
                }
                else -> {
                    val osc = (2f * ph - 1f) * 0.45f + Dsp.sinT(ph) * 0.9f
                    val k = g / (1f + g)
                    lp1 += (osc - lp1) * k
                    lp2 += (lp1 - lp2) * k
                    y = lp2
                }
            }
            env *= if (age < gate) aMul else relMul
            var att = 1f
            if (age < attN) att = age / attN.toFloat()
            age++
            o[i] += y * env * att * vel * lvl
            if (be != null) be[i] += env * att * vel
            if (env < 0.0008f) {
                on = false
                break
            }
        }
    }
}

/**
 * v12：ランブル。キックの低い部分を、低域だけ通す短い反響（3 本のコムフィルタ）に通し、やわらかく歪ませてから
 * ローパスをかけた尾。キックが鳴っている間はよける（サイドチェイン）ので、キックの合間にふくらむ。ぜんぶ合成。
 * 配列は最初に作るだけで、process では確保しない。
 */
private class Rumble12 {
    private val ba = FloatArray(1789)
    private val bb = FloatArray(2339)
    private val bc = FloatArray(2999)
    private var ia = 0
    private var ib = 0
    private var ic = 0
    private var la = 0f
    private var lb = 0f
    private var lc = 0f
    private var o1 = 0f
    private var o2 = 0f
    private var amt = 0f
    private var idle = true
    var target = 0f

    /** 1 ブロックごとに呼ぶ。最後のランブル・キックから約 3 秒で消える */
    fun tick(n: Int) {
        if (target > 0f) {
            target -= n / (3f * Dsp.SR)
            if (target < 0f) target = 0f
        }
    }

    /** k=キックの音 kc=キックの強さ（0〜1。大きいほど尾をよける） */
    fun process(k: Float, kc: Float): Float {
        amt += (target - amt) * 0.0003f
        if (amt < 0.001f && target <= 0f) {
            if (!idle) {
                ba.fill(0f)
                bb.fill(0f)
                bc.fill(0f)
                la = 0f
                lb = 0f
                lc = 0f
                o1 = 0f
                o2 = 0f
                idle = true
            }
            return 0f
        }
        idle = false
        val x = k * 0.25f
        la += (ba[ia] - la) * 0.04f
        ba[ia] = x + la * 0.82f
        ia++
        if (ia >= ba.size) ia = 0
        lb += (bb[ib] - lb) * 0.04f
        bb[ib] = x + lb * 0.82f
        ib++
        if (ib >= bb.size) ib = 0
        lc += (bc[ic] - lc) * 0.04f
        bc[ic] = x + lc * 0.82f
        ic++
        if (ic >= bc.size) ic = 0
        var s = (la + lb + lc) * 3f
        s = s / (1f + abs(s))
        o1 += (s - o1) * 0.03f
        o2 += (o1 - o2) * 0.03f
        return o2 * amt * (1f - 0.92f * kc) * 0.22f
    }
}

/**
 * v12：低いドローン（とても低い音の雲）。主音の近くのサイン数本とごく低いノイズを、ゆっくり揺らす。
 * target が 0 のときは何もしない。
 */
private class Drone12 {
    private val nz = Nz10(0x5DEECE6)
    var target = 0f
    var freq = 50f
    private var lvl = 0f
    private var f = 50f
    private var p1 = 0f
    private var p2 = 0f
    private var p3 = 0f
    private var p4 = 0f
    private var l1 = 0f
    private var l2 = 0f
    private var lp = 0f

    fun render(o: FloatArray, n: Int) {
        if (target <= 0.0005f && lvl <= 0.0005f) {
            o.fill(0f, 0, n)
            return
        }
        val inv = 1f / Dsp.SR
        for (i in 0 until n) {
            lvl += (target - lvl) * 0.00002f
            f += (freq - f) * 0.00005f
            l1 += 0.07f * inv
            if (l1 >= 1f) l1 -= 1f
            l2 += 0.043f * inv
            if (l2 >= 1f) l2 -= 1f
            p1 += f * inv
            if (p1 >= 1f) p1 -= 1f
            p2 += f * 1.0037f * inv
            if (p2 >= 1f) p2 -= 1f
            p3 += f * 2.003f * inv
            if (p3 >= 1f) p3 -= 1f
            p4 += f * 1.5f * inv
            if (p4 >= 1f) p4 -= 1f
            lp += (nz.next() - lp) * 0.012f
            val a1 = 0.62f + 0.14f * Dsp.sinT(l1)
            val a3 = 0.2f * (0.6f + 0.4f * Dsp.sinT(l2))
            val a4 = 0.07f * (0.5f + 0.5f * Dsp.sinT(l2))
            val sm = Dsp.sinT(p1) * a1 + Dsp.sinT(p2) * 0.4f + Dsp.sinT(p3) * a3 + Dsp.sinT(p4) * a4 + lp * 2.5f
            o[i] = sm * lvl * 0.2f
        }
    }
}

/**
 * 打楽器の声。ty 0=ハット 1=オープン 2=リム 3=シェイカー 4=トム 5=クラップ 6=メタル 7=スナップ 8=カウベル 9=コンガ 10=ハンドドラム。
 * 立ち上がりをやわらかくし、高域を丸めて、耳に刺さらないようにしてある。
 */
private class Perc10(seedN: Int) {
    private val nz = Nz10(seedN)
    var on = false
    private var age = 0
    private var ty = 0
    private var env = 0f
    private var aMul = 0.99f
    private var attN = 16
    private var shk = 0f
    private var shkMul = 0f
    private var ph = 0f
    private var ph2 = 0f
    private var ph3 = 0f
    private var inc = 0f
    private var inc2 = 0f
    private var inc3 = 0f
    private var pe = 0f
    private var peMul = 0f
    private var pdepth = 0f
    private var lp = 0f
    private var lp2 = 0f
    private var ys = 0f
    private var vel = 0f
    private var br = 1f
    private var pl = 0.7f
    private var pr = 0.7f

    fun hit(e: Ev10) {
        ty = e.ty
        vel = e.vel
        val d = if (e.x2 < 0.004f) 0.004f else e.x2
        aMul = exp(-1.0 / (d * Dsp.SRD)).toFloat()
        env = 1f
        age = 0
        on = true
        pl = 0.7071f * (1f - 0.8f * e.pan)
        pr = 0.7071f * (1f + 0.8f * e.pan)
        br = if (e.x4 < 0.4f) 0.4f else if (e.x4 > 1.4f) 1.4f else e.x4
        attN = when (ty) {
            2 -> 22
            7 -> 10
            8 -> 14
            6 -> 10
            12 -> 12
            13 -> 700
            0, 1, 3, 5 -> 24
            else -> 8
        }
        inc = e.x1 / Dsp.SR
        inc2 = inc * (if (ty == 6) 1.504f else if (ty == 8) 1.51f else 1.59f)
        inc3 = inc * 2.17f
        ph = 0f
        ph2 = 0f
        ph3 = 0f
        pe = 1f
        peMul = exp(-1.0 / ((if (ty == 2) 0.006 else if (ty == 9) 0.010 else if (ty == 10) 0.016 else 0.02) * Dsp.SRD)).toFloat()
        pdepth = when (ty) {
            2 -> 0.3f
            9 -> 0.5f
            10 -> 0.25f
            else -> 0.35f
        }
        shk = 1f
        shkMul = exp(-1.0 / (0.004 * Dsp.SRD)).toFloat()
        ys = 0f
    }

    fun render(hl: FloatArray, hr: FloatArray, a: Int, b: Int) {
        if (!on) return
        for (i in a until b) {
            val x = nz.next()
            var s: Float
            when (ty) {
                0, 1, 12 -> {
                    lp += (x - lp) * 0.4f
                    val hp = x - lp
                    lp2 += (hp - lp2) * (0.55f * br)
                    s = lp2 * 1.15f
                }
                2 -> {
                    ph += inc * (1f + pdepth * pe)
                    if (ph >= 1f) ph -= 1f
                    pe *= peMul
                    lp += (x - lp) * 0.3f
                    s = Dsp.sinT(ph) * 0.8f + (x - lp) * env * 0.2f
                    ys += (s - ys) * 0.35f
                    s = ys
                }
                3, 13 -> {
                    lp += (x - lp) * 0.5f
                    shk *= shkMul
                    val hp = (x - lp) * (1f - shk)
                    lp2 += (hp - lp2) * (0.6f * br)
                    s = lp2
                }
                4, 9, 10 -> {
                    ph += inc * (1f + pdepth * pe)
                    if (ph >= 1f) ph -= 1f
                    pe *= peMul
                    s = Dsp.sinT(ph) * 0.9f
                    if (ty == 4) s += x * 0.05f * env * env
                    else if (ty == 9) {
                        val e2 = env * env
                        s += x * 0.10f * e2 * env
                    } else {
                        ph2 += inc2 * (1f + pdepth * pe)
                        if (ph2 >= 1f) ph2 -= 1f
                        s += Dsp.sinT(ph2) * 0.35f
                    }
                }
                5 -> {
                    lp += (x - lp) * 0.3f
                    lp2 += (lp - lp2) * 0.06f
                    val m = age % 352
                    val bu = if (age < 1060) 1f - m * (0.7f / 352f) else 1f
                    s = (lp - lp2) * bu * 1.15f
                    ys += (s - ys) * 0.5f
                    s = ys
                }
                6 -> {
                    ph += inc
                    if (ph >= 1f) ph -= 1f
                    ph2 += inc2
                    if (ph2 >= 1f) ph2 -= 1f
                    ph3 += inc3
                    if (ph3 >= 1f) ph3 -= 1f
                    s = (Dsp.sinT(ph) + 0.7f * Dsp.sinT(ph2) + 0.45f * Dsp.sinT(ph3)) * 0.35f
                }
                7 -> {
                    lp += (x - lp) * 0.35f
                    lp2 += (lp - lp2) * 0.08f
                    s = (lp - lp2) * 2.2f
                    ys += (s - ys) * 0.5f
                    s = ys
                }
                else -> {
                    ph += inc
                    if (ph >= 1f) ph -= 1f
                    ph2 += inc2
                    if (ph2 >= 1f) ph2 -= 1f
                    s = (Dsp.sinT(ph) + 0.8f * Dsp.sinT(ph2)) * 0.5f
                    ys += (s - ys) * 0.5f
                    s = ys
                }
            }
            env *= aMul
            var at = 1f
            if (age < attN) at = age / attN.toFloat()
            age++
            val o = s * env * at * vel
            hl[i] += o * pl
            hr[i] += o * pr
            if (env < 0.0006f) {
                on = false
                break
            }
        }
    }
}

/** スタブ。ty 0=のこぎりのコード 1=オルガン風 2=フィルタープラック 3=ガラスの FM */
private class Stab10 {
    private val ph1 = FloatArray(5)
    private val ph2 = FloatArray(5)
    private val inc1 = FloatArray(5)
    private val inc2 = FloatArray(5)
    private var nN = 0
    private var ty = 0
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

    fun hit(e: Ev10) {
        val ch = e.ch ?: return
        ty = e.ty
        nN = if (ch.size > 5) 5 else ch.size
        for (k in 0 until nN) {
            val fr = mf8(ch[k]) / Dsp.SR
            when (ty) {
                1 -> {
                    inc1[k] = fr
                    inc2[k] = fr
                }
                3 -> {
                    inc1[k] = fr
                    inc2[k] = fr * 3f
                }
                else -> {
                    inc1[k] = fr * 1.0025f
                    inc2[k] = fr * 0.9975f
                }
            }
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
                when (ty) {
                    1 -> sum += Dsp.sinT(p1) + 0.5f * Dsp.sinT(2f * p1) + 0.25f * Dsp.sinT(3f * p1)
                    3 -> sum += Dsp.sinT(p1 + 0.22f * (0.3f + fenv) * Dsp.sinT(p2))
                    else -> sum += p1 + p2
                }
            }
            val o = when (ty) {
                1 -> sum * 0.08f
                3 -> sum * 0.09f
                else -> (2f * sum - 2f * nN) * 0.05f
            }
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

/** ネタ（まれに鳴る小さな一発もの）。ty 0=声の切れ端（母音のフォルマント） 1=金属の音 2=逆回しふうのスウェル 3=ノイズ 4=ダブのサイレン風 */
private class Neta10 {
    private val nz = Nz10(0x3C6EF372)
    var on = false
    private var ty = 0
    private var age = 0
    private var len = 0
    private var vel = 0f
    private var pl = 0.7f
    private var pr = 0.7f
    private var ph = 0f
    private var ph2 = 0f
    private var ph3 = 0f
    private var inc = 0f
    private var env = 1f
    private var aMul = 0.99f
    private var fe = 1f
    private var fMul = 0.999f
    private var g1 = 0.1f
    private var g2 = 0.2f
    private var low1 = 0f
    private var band1 = 0f
    private var low2 = 0f
    private var band2 = 0f
    private var lp = 0f

    fun hit(e: Ev10) {
        ty = e.ty
        vel = e.vel
        age = 0
        env = 1f
        on = true
        len = if (e.n < 2000) 2000 else e.n
        pl = 0.7071f * (1f - 0.8f * e.pan)
        pr = 0.7071f * (1f + 0.8f * e.pan)
        inc = e.x1 / Dsp.SR
        ph = 0f
        ph2 = 0f
        ph3 = 0f
        low1 = 0f
        band1 = 0f
        low2 = 0f
        band2 = 0f
        lp = 0f
        fe = 1f
        val dec = when (ty) {
            0 -> 0.07
            1 -> 0.15
            3 -> 0.04
            else -> 0.22
        }
        aMul = exp(-1.0 / (dec * Dsp.SRD)).toFloat()
        fMul = exp(-1.0 / (0.12 * Dsp.SRD)).toFloat()
        val v = e.x2.toInt()
        val f1 = if (v == 0) 800f else if (v == 1) 500f else if (v == 2) 350f else if (v == 3) 500f else 300f
        val f2 = if (v == 0) 1200f else if (v == 1) 900f else if (v == 2) 800f else if (v == 3) 1900f else 2300f
        g1 = f1 * (6.2831855f / Dsp.SR)
        g2 = f2 * (6.2831855f / Dsp.SR)
    }

    fun render(hl: FloatArray, hr: FloatArray, a: Int, b: Int) {
        if (!on) return
        for (i in a until b) {
            val x = nz.next()
            var s = 0f
            when (ty) {
                0 -> {
                    ph += inc
                    if (ph >= 1f) ph -= 1f
                    val src = 2f * ph - 1f
                    low1 += g1 * band1
                    val h1 = src - low1 - 0.15f * band1
                    band1 += g1 * h1
                    low2 += g2 * band2
                    val h2 = src - low2 - 0.15f * band2
                    band2 += g2 * h2
                    s = (band1 + 0.6f * band2) * 0.5f
                    env *= aMul
                    if (age < 264) s *= age / 264f
                }
                1 -> {
                    ph += inc * 2f
                    if (ph >= 1f) ph -= 1f
                    ph2 += inc * 5.52f
                    if (ph2 >= 1f) ph2 -= 1f
                    ph3 += inc * 10.8f
                    if (ph3 >= 1f) ph3 -= 1f
                    s = (Dsp.sinT(ph) + 0.6f * Dsp.sinT(ph2) + 0.3f * Dsp.sinT(ph3)) * 0.3f
                    env *= aMul
                }
                2 -> {
                    val f = age.toFloat() / len
                    lp += (x - lp) * (0.04f + 0.3f * f)
                    s = lp * 2f * f * f
                    env = if (age < len) 1f else env * 0.97f
                }
                3 -> {
                    lp += (x - lp) * 0.3f
                    s = (x - lp) * 0.7f
                    env *= aMul
                }
                else -> {
                    fe *= fMul
                    ph += inc * (1f + fe)
                    if (ph >= 1f) ph -= 1f
                    s = Dsp.sinT(ph + 0.3f * Dsp.sinT(ph * 2f)) * 0.7f
                    env *= aMul
                    if (age < 60) s *= age / 60f
                }
            }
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

/**
 * v14：セルの声。やわらかい、音程のある短い音。ty 0=マリンバ 1=ミュートプラック 2=フェルトピアノ 3=やわらかい FM ベル 4=やわらかいオルガン。
 * x1=周波数 x2=減衰の時定数（秒） x3=明るさ（0〜1） n=ゲートの長さ（サンプル。オルガンだけ）。確保は最初だけ。
 */
private class CellV14 {
    var on = false
    private var ty = 0
    private var ph = 0f
    private var ph2 = 0f
    private var ph3 = 0f
    private var inc = 0f
    private var env = 0f
    private var aMul = 0.999f
    private var e2 = 0f
    private var m2 = 0.99f
    private var vel = 0f
    private var pl = 0.7f
    private var pr = 0.7f
    private var age = 0
    private var gate = 0
    private var lp = 0f
    private var bright = 0.6f

    fun hit(e: Ev10) {
        ty = e.ty
        inc = e.x1 / Dsp.SR
        vel = e.vel
        bright = if (e.x3 < 0f) 0f else if (e.x3 > 1f) 1f else e.x3
        var dec = e.x2
        if (dec < 0.05f) dec = 0.05f
        aMul = exp(-1.0 / (dec * Dsp.SRD)).toFloat()
        var d2 = dec * 0.35f
        if (d2 < 0.02f) d2 = 0.02f
        m2 = exp(-1.0 / (d2 * Dsp.SRD)).toFloat()
        gate = e.n
        pl = 0.7071f * (1f - 0.8f * e.pan)
        pr = 0.7071f * (1f + 0.8f * e.pan)
        ph = 0f
        ph2 = 0f
        ph3 = 0f
        lp = 0f
        env = 1f
        e2 = 1f
        age = 0
        on = true
    }

    fun render(hl: FloatArray, hr: FloatArray, st: FloatArray, a: Int, b: Int) {
        if (!on) return
        for (i in a until b) {
            ph += inc
            if (ph >= 1f) ph -= 1f
            var s: Float
            when (ty) {
                0 -> {
                    ph2 += inc * 3.93f
                    if (ph2 >= 1f) ph2 -= 1f
                    s = Dsp.sinT(ph) + 0.4f * e2 * Dsp.sinT(ph2)
                }
                1 -> {
                    val tri = 4f * abs(ph - 0.5f) - 1f
                    var c = 0.03f + 0.55f * bright * e2
                    if (c > 0.6f) c = 0.6f
                    lp += (tri - lp) * c
                    s = lp * 1.4f
                }
                2 -> {
                    ph2 += inc * 2.003f
                    if (ph2 >= 1f) ph2 -= 1f
                    ph3 += inc * 3.01f
                    if (ph3 >= 1f) ph3 -= 1f
                    s = Dsp.sinT(ph) + 0.35f * e2 * Dsp.sinT(ph2) + 0.12f * e2 * e2 * Dsp.sinT(ph3)
                }
                3 -> {
                    ph2 += inc * 3.5f
                    if (ph2 >= 1f) ph2 -= 1f
                    s = Dsp.sinT(ph + (0.25f + 1.3f * bright * e2) * Dsp.sinT(ph2))
                }
                else -> {
                    ph2 += inc * 2f
                    if (ph2 >= 1f) ph2 -= 1f
                    ph3 += inc * 3f
                    if (ph3 >= 1f) ph3 -= 1f
                    s = 0.8f * Dsp.sinT(ph) + 0.35f * Dsp.sinT(ph2) + 0.15f * bright * Dsp.sinT(ph3)
                }
            }
            env *= aMul
            e2 *= m2
            var g = env
            if (ty == 4) {
                if (age < 350) g *= age / 350f
                if (age >= gate) env *= 0.9985f
            } else if (age < 110) {
                g *= age / 110f
            }
            age++
            val y = s * g * vel * 0.2f
            hl[i] += y * pl
            hr[i] += y * pr
            st[i] += y * 0.3f
            if (env < 0.003f) {
                on = false
                break
            }
        }
    }
}

/** セルの声のプール（空いているものを使い、なければ古いほうから借りる。確保は最初だけ） */
private class CellPool14 {
    private val vs = Array(10) { CellV14() }
    private var round = 0

    fun hit(e: Ev10) {
        var pick = -1
        for (k in vs.indices) {
            if (!vs[k].on) {
                pick = k
                break
            }
        }
        if (pick < 0) {
            pick = round
            round = (round + 1) % vs.size
        }
        vs[pick].hit(e)
    }

    fun render(hl: FloatArray, hr: FloatArray, st: FloatArray, a: Int, b: Int) {
        for (v in vs) v.render(hl, hr, st, a, b)
    }
}

/**
 * v15：レシピの声。ty 0=フルート（サイン＋息）1=やわらかい FM ベル 2=オルガン 3=ソフトなソーのリード（低いカットオフ）4=マレット 5=パッド
 * 6=プラック（ギター風）7=ピアノ 8=チェレスタ 9=ハープシコード 10=弦（トレモロ）11=ウッドブロック 12=ドローン 13=シンセのアルペジオ。
 * x1=周波数 x2=減衰（持続系は余韻）の時定数（秒） x3=明るさ x4=立ち上がり（秒） n=ゲート（サンプル）。確保は最初だけ。
 */
private class V15Voice(seed: Int) {
    var on = false
    private var ty = 0
    private var ph = 0f
    private var ph2 = 0f
    private var ph3 = 0f
    private var inc = 0f
    private var env = 0f
    private var aMul = 0.999f
    private var e2 = 0f
    private var m2 = 0.99f
    private var vel = 0f
    private var pl = 0.7f
    private var pr = 0.7f
    private var age = 0
    private var gate = 0
    private var att = 100
    private var lp = 0f
    private var lp2 = 0f
    private var bright = 0.6f
    private var ns = seed
    private var vib = 0f
    private var trem = 0f
    private var sus = false

    private fun noise(): Float {
        ns = ns xor (ns shl 13)
        ns = ns xor (ns ushr 17)
        ns = ns xor (ns shl 5)
        return ns / 2147483648f
    }

    /** 横取りの目安（いまの大きさ） */
    fun level(): Float = if (!on) 0f else env * vel

    fun hit(e: Ev10) {
        ty = e.ty
        inc = e.x1 / Dsp.SR
        vel = e.vel
        bright = if (e.x3 < 0f) 0f else if (e.x3 > 1f) 1f else e.x3
        var dec = e.x2
        if (dec < 0.03f) dec = 0.03f
        aMul = exp(-1.0 / (dec * Dsp.SRD)).toFloat()
        var d2 = dec * 0.35f
        if (d2 < 0.02f) d2 = 0.02f
        m2 = exp(-1.0 / (d2 * Dsp.SRD)).toFloat()
        sus = ty == 0 || ty == 2 || ty == 3 || ty == 5 || ty == 10 || ty == 12 || ty == 21
        var a = if (e.x4 > 0f) e.x4 else when (ty) {
            0 -> 0.05f
            2 -> 0.03f
            3 -> 0.08f
            5 -> 0.06f
            10 -> 0.15f
            12 -> 0.5f
            21 -> 0.35f
            else -> 0.003f
        }
        if (a < 0.004f) a = 0.004f
        att = (a * Dsp.SR).toInt()
        gate = e.n
        pl = 0.7071f * (1f - 0.8f * e.pan)
        pr = 0.7071f * (1f + 0.8f * e.pan)
        ph = 0f
        ph2 = 0f
        ph3 = 0f
        lp = 0f
        lp2 = 0f
        env = 1f
        e2 = 1f
        age = 0
        vib = 0f
        trem = 0f
        on = true
    }

    fun render(hl: FloatArray, hr: FloatArray, st: FloatArray, a: Int, b: Int) {
        if (!on) return
        for (i in a until b) {
            ph += inc
            if (ph >= 1f) ph -= 1f
            var s: Float
            when (ty) {
                0 -> {
                    vib += 5.2f / Dsp.SR
                    if (vib >= 1f) vib -= 1f
                    val vd = if (age > 11000) 1f else age / 11000f
                    ph += inc * 0.004f * vd * Dsp.sinT(vib)
                    s = Dsp.sinT(ph) + 0.12f * Dsp.sinT(ph * 2f)
                    lp += (noise() - lp) * 0.06f
                    s += lp * (0.03f + 0.04f * bright)
                }
                1 -> {
                    ph2 += inc * 3.5f
                    if (ph2 >= 1f) ph2 -= 1f
                    s = Dsp.sinT(ph + (0.2f + 1.0f * bright * e2) * Dsp.sinT(ph2))
                }
                2 -> {
                    ph2 += inc * 2f
                    if (ph2 >= 1f) ph2 -= 1f
                    ph3 += inc * 3f
                    if (ph3 >= 1f) ph3 -= 1f
                    s = 0.8f * Dsp.sinT(ph) + 0.35f * Dsp.sinT(ph2) + 0.15f * bright * Dsp.sinT(ph3)
                }
                3 -> {
                    ph2 += inc * 1.004f
                    if (ph2 >= 1f) ph2 -= 1f
                    val saw = (ph + ph2) - 1f
                    lp += (saw - lp) * (0.015f + 0.07f * bright)
                    s = lp * 1.8f
                }
                4 -> {
                    ph2 += inc * 3.93f
                    if (ph2 >= 1f) ph2 -= 1f
                    s = Dsp.sinT(ph) + 0.4f * e2 * Dsp.sinT(ph2)
                }
                5 -> {
                    ph2 += inc * 1.004f
                    if (ph2 >= 1f) ph2 -= 1f
                    ph3 += inc * 2f
                    if (ph3 >= 1f) ph3 -= 1f
                    s = 0.6f * Dsp.sinT(ph) + 0.5f * Dsp.sinT(ph2) + 0.2f * Dsp.sinT(ph3)
                }
                6 -> {
                    val saw = 2f * ph - 1f
                    var c = 0.03f + 0.5f * bright * e2
                    if (c > 0.6f) c = 0.6f
                    lp += (saw - lp) * c
                    s = lp * 1.2f
                }
                7 -> {
                    ph2 += inc * 2.003f
                    if (ph2 >= 1f) ph2 -= 1f
                    ph3 += inc * 3.01f
                    if (ph3 >= 1f) ph3 -= 1f
                    s = Dsp.sinT(ph) + 0.35f * e2 * Dsp.sinT(ph2) + 0.12f * e2 * e2 * Dsp.sinT(ph3)
                }
                8 -> {
                    ph2 += inc * 4.01f
                    if (ph2 >= 1f) ph2 -= 1f
                    ph3 += inc * 5.9f
                    if (ph3 >= 1f) ph3 -= 1f
                    s = Dsp.sinT(ph) + 0.4f * e2 * Dsp.sinT(ph2) + 0.15f * e2 * e2 * Dsp.sinT(ph3)
                }
                9 -> {
                    val saw = 2f * ph - 1f
                    lp += (saw - lp) * (0.1f + 0.45f * e2)
                    s = lp * 1.1f
                }
                10 -> {
                    ph2 += inc * 1.006f
                    if (ph2 >= 1f) ph2 -= 1f
                    trem += 5.5f / Dsp.SR
                    if (trem >= 1f) trem -= 1f
                    val saw = (ph + ph2) - 1f
                    lp += (saw - lp) * (0.03f + 0.1f * bright)
                    s = lp * (0.85f + 0.15f * Dsp.sinT(trem)) * 1.6f
                }
                11 -> {
                    lp += (noise() - lp) * 0.25f
                    s = Dsp.sinT(ph) * e2 + 0.12f * lp * e2
                }
                12 -> {
                    ph2 += inc * 2f
                    if (ph2 >= 1f) ph2 -= 1f
                    ph3 += inc * 3f
                    if (ph3 >= 1f) ph3 -= 1f
                    s = Dsp.sinT(ph) + 0.3f * Dsp.sinT(ph2) + 0.1f * Dsp.sinT(ph3)
                }
                14 -> {
                    // v16 コードのスタブ：デチューンしたのこぎり 2 本＋減衰するローパス
                    ph2 += inc * 1.007f
                    if (ph2 >= 1f) ph2 -= 1f
                    val saw = (ph + ph2) - 1f
                    var c = 0.02f + (0.05f + 0.5f * bright) * e2
                    if (c > 0.7f) c = 0.7f
                    lp += (saw - lp) * c
                    lp2 += (lp - lp2) * c
                    s = lp2 * 1.5f
                }
                15 -> {
                    // v16 ブリープ：サイン＋一瞬のピッチの下がり
                    ph += inc * 0.5f * e2
                    if (ph >= 1f) ph -= 1f
                    s = Dsp.sinT(ph) + 0.25f * e2 * Dsp.sinT(ph * 2f)
                }
                16 -> {
                    // v16 アシッド：低いレゾナンスのこぎり（フィルターの包絡で短く開く）
                    val saw = 2f * ph - 1f
                    var c = 0.04f + (0.03f + 0.4f * bright) * e2
                    if (c > 0.6f) c = 0.6f
                    lp += (saw - lp) * c
                    lp2 += (lp - lp2) * c
                    s = (lp2 + 0.9f * (lp - lp2)) * 1.6f
                }
                17 -> {
                    // v16 ダブ・コード：やわらかく閉じていくのこぎり 2 本
                    ph2 += inc * 1.005f
                    if (ph2 >= 1f) ph2 -= 1f
                    val saw = (ph + ph2) - 1f
                    val c = 0.015f + (0.02f + 0.3f * bright) * e2
                    lp += (saw - lp) * c
                    lp2 += (lp - lp2) * c
                    s = lp2 * 2.2f
                }
                18 -> {
                    // v16 チューニングしたトム：サイン＋ピッチの下がり
                    ph += inc * 0.35f * e2 * e2
                    if (ph >= 1f) ph -= 1f
                    s = Dsp.sinT(ph) + 0.2f * e2 * Dsp.sinT(ph * 1.5f)
                }
                19 -> {
                    // v16 ライド：高域のノイズ＋かるい金属の音
                    lp += (noise() - lp) * 0.55f
                    s = (noise() - lp) * 0.8f + 0.2f * Dsp.sinT(ph)
                }
                20 -> {
                    // v17 暗い金属のピン：非整数倍音の FM（明るさは控えめ）
                    ph2 += inc * 1.4142f
                    if (ph2 >= 1f) ph2 -= 1f
                    ph3 += inc * 2.7615f
                    if (ph3 >= 1f) ph3 -= 1f
                    s = Dsp.sinT(ph + (0.1f + 0.6f * bright) * e2 * Dsp.sinT(ph2)) + 0.25f * e2 * Dsp.sinT(ph3)
                }
                21 -> {
                    // v17 ドローン：非整数倍音がゆっくりうなる低い持続音。150Hz 以下は切って低域をきれいに保つ
                    ph2 += inc * 1.5035f
                    if (ph2 >= 1f) ph2 -= 1f
                    ph3 += inc * 2.7183f
                    if (ph3 >= 1f) ph3 -= 1f
                    trem += 0.23f / Dsp.SR
                    if (trem >= 1f) trem -= 1f
                    val x = 0.7f * Dsp.sinT(ph) + 0.45f * Dsp.sinT(ph2) + (0.08f + 0.2f * bright) * Dsp.sinT(ph3)
                    lp += (x - lp) * 0.0214f
                    s = (x - lp) * (0.85f + 0.15f * Dsp.sinT(trem)) * 1.4f
                }
                22 -> {
                    // v17 暗い FM プラック：低い音。FM の量とフィルターが明るさ（x3）でゆっくり動く
                    ph2 += inc * 2f
                    if (ph2 >= 1f) ph2 -= 1f
                    val x = Dsp.sinT(ph + (0.05f + 1.3f * bright * e2) * Dsp.sinT(ph2))
                    lp += (x - lp) * (0.08f + 0.35f * bright)
                    s = lp * 1.1f
                }
                else -> {
                    val saw = 2f * ph - 1f
                    lp += (saw - lp) * (0.03f + 0.55f * bright)
                    lp2 += (lp - lp2) * 0.6f
                    s = lp2 * 1.4f
                }
            }
            env *= aMul
            e2 *= m2
            var g = env
            if (sus) {
                g = if (age >= gate) env else 1f
                if (age < gate) env = 1f
                if (age < att) g *= age / att.toFloat()
            } else if (age < att) {
                g *= age / att.toFloat()
            }
            age++
            val y = s * g * vel * 0.2f
            hl[i] += y * pl
            hr[i] += y * pr
            st[i] += y * 0.3f
            if (env < 0.003f) {
                on = false
                break
            }
        }
    }
}

/** v15 の声のプール（空いているものを使い、なければ古いほうから借りる。確保は最初だけ） */
private class Pool15 {
    private val vs = Array(32) { V15Voice(0x2F6E2B1 + it * 7919) }

    fun hit(e: Ev10) {
        var pick = -1
        for (k in vs.indices) {
            if (!vs[k].on) {
                pick = k
                break
            }
        }
        if (pick < 0) {
            // 空きがないときは、いちばん小さく鳴っている声を借りる（大きい音を急に切ってプチッと鳴らないように）
            var lo = Float.MAX_VALUE
            for (k in vs.indices) {
                val l = vs[k].level()
                if (l < lo) {
                    lo = l
                    pick = k
                }
            }
        }
        vs[pick].hit(e)
    }

    fun render(hl: FloatArray, hr: FloatArray, st: FloatArray, a: Int, b: Int) {
        for (v in vs) v.render(hl, hr, st, a, b)
    }
}

private class BarRec10(var t: Int, val bar: Int, val barSamples: Double, val bpm: Int, val chg: String)

/**
 * v9 の再生。v8 と同じ構成（小節ごとに演奏データを作ってシンセで鳴らす）で、声の種類と層の設計を増やした版。
 * 効果は最小限：ごく短いルームと、スタブ（まれにベース）にだけ低音を切った短いディレイ。
 */
private val LSC = floatArrayOf(1.1f, 1.2f, 4.5f, 3.5f, 7f, 3f, 4f)

class Stream10Renderer(
    val startSeed: Long, startSeg: Int, val mask: Long, favLog: String = "", private val v11: Boolean = false, private val v12: Boolean = false,
    private val v13: Boolean = false, private val v14: Boolean = false, private val v15: Boolean = false, private val v16: Boolean = false, private val v17: Boolean = false
) : DjLive {
    private val plan = Plan10(startSeed, mask, v11, v12, v13, v14, v15, v16, v17)
    private val announced = HashSet<Int>()
    private var aiRev = -1
    private val pending = ArrayList<Ev10>(512)
    private val tmp = ArrayList<Ev10>(256)
    private var head = 0
    private var bar = startSeg * 8
    private var nextT = 0.0
    private val recs = ArrayList<BarRec10>()
    private var pos = 0

    private val kick = Kick10()
    private val bass = Bass10()
    private val percs = Array(16) { Perc10(0x2545F491 + it * 7919) }
    private var pRound = 0
    private val stab = Stab10()
    private val neta = Neta10()
    private val cells = CellPool14()
    private val pool15 = Pool15()

    /** 層ごとの音の強さ（0〜1）。0=キック 1=ベース 2=和音 3=ネタ 4〜=パーカッション（種類順）。ブロックごとに下がり、鳴ったときに上がる */
    override val lv = FloatArray(24)
    val slotGain = FloatArray(24) { 1f }
    private var seenSwap = 0

    private val kb = FloatArray(Dsp.MAXB)
    private val bb = FloatArray(Dsp.MAXB)
    private val hl = FloatArray(Dsp.MAXB)
    private val hr = FloatArray(Dsp.MAXB)
    private val st = FloatArray(Dsp.MAXB)

    // v12：重低音（サイドチェイン用の包絡・ランブル・ドローン）。v11 までは使わない
    private val ke = FloatArray(Dsp.MAXB)
    private val be = FloatArray(Dsp.MAXB)
    private val dr = FloatArray(Dsp.MAXB)
    private val rumble = Rumble12()
    private val drone = Drone12()
    private var gBass = 1f
    private var gDrone = 1f

    private val reverb = Reverb(0.0f, 0.6f)
    private val delay = Delay6()
    private val tx = Nz10(0x6A09E667)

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
        if (favLog.isNotEmpty()) {
            plan.loadLog(favLog)
        } else {
            if (v13) syncAi()
            plan.queue(Learn.snapshotDir(v13))
            if (v11) plan.queue(reqDir(Prefs.request))
            if (v15) plan.queue(styleDir())
        }
        plan.advanceTo(startSeg)
        if (favLog.isNotEmpty()) {
            if (v13) {
                announced.addAll(plan.registeredNums())
                syncAi()
            }
            plan.queue(Learn.snapshotDir(v13))
            if (v11 && plan.reqMode != Prefs.request) plan.queue(reqDir(Prefs.request))
        }
        reverb.tune(0.0f, 0.6f)
        delay.fb = 0.28f
        delay.damp = 0.4f
        delay.setTime((plan.dBeats * 60.0 / plan.bpm * Dsp.SRD).toFloat())
    }

    /** v13：ネタ帳の素材を流れに知らせる（新しいものは追加、消えたものは「使わない」に）。変わったときだけ動く */
    override fun syncAi() {
        if (!v13) return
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

    /** v13：A/B の聴き比べの決着を見る（A も B も鳴らし終わったら、反応のよいほうを残して、もう一方を手放す） */
    override fun auditionCheck() {
        if (!v13) return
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

    /** キャラクターの反応用の印（2＝好みの更新が届いた） */
    override fun noteAiEvent(ev: Int) {
        plan.noteEvent(ev)
    }

    /** ⏭：次のフレーズの区切りで、たくさんの層がまとめて変わる */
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

    /** v15：設定（主旋律・場面の長さ・レシピ）の写し。流れに入ったものはログに残り、お気に入りの再生で同じになる */
    private fun styleDir(): Dir10 {
        val d = Dir10(0, "m")
        d.nz = if (Prefs.melodyOn) 1 else 0
        d.req = Prefs.sceneLen
        d.rc = if (v17) Prefs.recipeMask17 else if (v16) Prefs.recipeMask16 else Prefs.recipeMask
        return d
    }

    /** v15：設定が変わったとき（次の場面から効く） */
    override fun setStyle15() {
        if (v15) plan.queue(styleDir())
    }

    /** v11：リクエストを選ぶ（次のフレーズの区切りからなめらかに近づく） */
    override fun setRequest(m: Int) {
        if (v11) plan.queue(reqDir(m))
    }

    /** v11：つまみ。0=もっと静かに 1=もっと動きを 2=テンポ↑ 3=テンポ↓ */
    override fun nudgeReq(n: Int) {
        if (!v11) return
        val d = Dir10(0, "z")
        d.nz = n
        plan.queue(d)
    }

    /** v11：おまかせで、おやすみタイマーの終わりが近いとき */
    override fun autoSleep() {
        if (!v11) return
        val d = Dir10(0, "q")
        d.auto = true
        d.req = 5
        plan.queue(d)
    }

    /** v11：おやすみタイマーの残り（1→0。タイマーがなければ -1） */
    override fun setSleepLeft(f: Float) {
        plan.sleepLeft = f
    }

    override fun removeRating(rid: Int) {
        plan.removeRating(rid)
    }

    override fun logJson(): String = plan.logJson

    override fun aiIntent(): String = plan.aiIntent

    /** 苦手にした音を、すぐ少し小さくする（次のフレーズの区切りで入れ替わる） */
    /** 試し聴き用：いまのキーの主音 */
    override fun previewTonic(): Int = plan.tonic

    override fun duck(slot: Int, g: Float) {
        if (slot in 0 until 24) slotGain[slot] = g
    }

    override fun position(): Int = pos

    override fun nearEnd(cf: Int): Boolean = false

    private fun insert(e: Ev10) {
        var i = pending.size
        while (i > head && pending[i - 1].t > e.t) i--
        pending.add(i, e)
    }

    private fun rebase() {
        val off = pos
        for (i in head until pending.size) {
            val e = pending[i]
            pending[i] = Ev10(e.t - off, e.kind, e.ty, e.vel, e.pan, e.x1, e.x2, e.x3, e.x4, e.x5, e.x6, e.n, e.ch)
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
        if (plan.swapStamp != seenSwap) {
            seenSwap = plan.swapStamp
            for (i in slotGain.indices) slotGain[i] = 1f
        }
        val f = ((bar % 8) + 0.5f) / 8f
        val bpm = plan.bpmFrom + (plan.bpm - plan.bpmFrom) * f
        val bs = 240.0 / bpm * Dsp.SRD
        Gen10.bar(plan, bar, t0, bs, tmp)
        for (e in tmp) insert(e)
        recs.add(BarRec10(t0, bar, bs, Math.round(bpm), if (bar % 8 < 6) plan.chg else ""))
        nextT += bs
        bar++
    }

    override fun snapshot(playing: Boolean, bands: FloatArray): NowPlaying {
        val r: BarRec10? = if (recs.isEmpty()) null else recs[0]
        if (r == null) return nowPlaying10(startSeed, mask, plan, bar, 0f, playing, bands, Math.round(plan.bpm), "")
        var stepPos = 0f
        if (r.barSamples > 0.0) {
            var f = ((pos - r.t) / r.barSamples).toFloat()
            if (f < 0f) f = 0f
            if (f > 0.999f) f = 0.999f
            stepPos = f * 16f
        }
        return nowPlaying10(startSeed, mask, plan, r.bar, stepPos, playing, bands, r.bpm, r.chg)
    }

    private fun percHit(e: Ev10) {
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
        kick.render(kb, a, b, if (v12) ke else null)
        bass.render(bb, a, b, if (v12) be else null)
        for (p in percs) p.render(hl, hr, a, b)
        stab.render(hl, hr, st, a, b)
        neta.render(hl, hr, a, b)
        if (v14) cells.render(hl, hr, st, a, b)
        if (v15) pool15.render(hl, hr, st, a, b)
    }

    private fun slotOf(e: Ev10): Int = when (e.kind) {
        Ev10.KICK -> 0
        Ev10.BASS -> 1
        Ev10.STAB -> 2
        Ev10.NETA -> 3
        Ev10.CELL -> if (e.x4 >= 1.5f) 20 else if (e.x4 >= 0.5f) 19 else 18
        Ev10.V15 -> if (e.x5 >= 18f && e.x5 <= 22.5f) e.x5.toInt() else 22
        else -> if (e.ty in 0..19) 4 + e.ty else 23
    }

    override fun render(oL: FloatArray, oR: FloatArray, n: Int) {
        if (pos > 1_500_000_000) rebase()
        kb.fill(0f, 0, n)
        bb.fill(0f, 0, n)
        hl.fill(0f, 0, n)
        hr.fill(0f, 0, n)
        st.fill(0f, 0, n)
        if (v12) {
            ke.fill(0f, 0, n)
            be.fill(0f, 0, n)
        }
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
                renderVoices(cursor, off)
                cursor = off
            }
            val slot = slotOf(e)
            val gn = slotGain[slot]
            val ee = if (gn < 0.999f) Ev10(e.t, e.kind, e.ty, e.vel * gn, e.pan, e.x1, e.x2, e.x3, e.x4, e.x5, e.x6, e.n, e.ch) else e
            val lvv = ee.vel * LSC[e.kind]
            if (lvv > lv[slot]) lv[slot] = if (lvv > 1f) 1f else lvv
            when (e.kind) {
                Ev10.KICK -> {
                    kick.hit(ee)
                    if (v12 && ee.ty == 2) rumble.target = 1f
                }
                Ev10.BASS -> bass.hit(ee)
                Ev10.STAB -> stab.hit(ee)
                Ev10.NETA -> neta.hit(ee)
                Ev10.CELL -> cells.hit(ee)
                Ev10.V15 -> pool15.hit(ee)
                else -> percHit(if (v17) Dark17.perc(ee) else ee)
            }
        }
        if (cursor < n) renderVoices(cursor, n)
        if (v12) {
            drone.target = plan.droneLevel()
            drone.freq = plan.subFreq()
            drone.render(dr, n)
            rumble.tick(n)
        }
        if (head > 512) {
            pending.subList(0, head).clear()
            head = 0
        }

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
            var lo = kb[i] + bb[i]
            if (v12) {
                // キックにベースとドローンをよけさせる（立ち上がりは速く、戻りはゆっくり）。ベースが鳴るとドローンもよける
                var kc = ke[i] * 4f - 0.6f
                if (kc < 0f) kc = 0f
                if (kc > 1f) kc = 1f
                var bc = be[i] * 3f
                if (bc > 1f) bc = 1f
                val gbT = 1f - 0.55f * kc
                gBass += (gbT - gBass) * (if (gbT < gBass) 0.02f else 0.002f)
                val gdT = (1f - 0.8f * kc) * (1f - 0.85f * bc)
                gDrone += (gdT - gDrone) * (if (gdT < gDrone) 0.02f else 0.0006f)
                lo = kb[i] + bb[i] * gBass + dr[i] * gDrone + rumble.process(kb[i], kc)
            }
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

/**
 * 試し聴き用の小さな再生機。流れとは別の声（Kick10 など）を持ち、あらかじめ作った演奏データを鳴らすだけ。
 * 音を作る計算は流れと同じ声のコード。render では新しいものを作らない。
 */
class PreviewPlayer(private val evs: List<Ev10>, private val total: Int) : PvSrc {
    private val kick = Kick10()
    private val bass = Bass10()
    private val percs = Array(8) { Perc10(0x2545F491 + it * 7919) }
    private val stab = Stab10()
    private val neta = Neta10()
    private val cells = CellPool14()
    private val pool15 = Pool15()
    private val kb = FloatArray(Dsp.MAXB)
    private val bb = FloatArray(Dsp.MAXB)
    private val hl = FloatArray(Dsp.MAXB)
    private val hr = FloatArray(Dsp.MAXB)
    private val st = FloatArray(Dsp.MAXB)
    private val ke = FloatArray(Dsp.MAXB)
    private val rumble = Rumble12()
    private var pos = 0
    private var head = 0
    private var pRound = 0

    override val done: Boolean get() = pos >= total + 22050

    private fun percHit(e: Ev10) {
        var pick = -1
        for (k in percs.indices) {
            if (!percs[k].on) {
                pick = k
                break
            }
        }
        if (pick < 0) {
            pick = pRound
            pRound = (pRound + 1) % percs.size
        }
        percs[pick].hit(e)
    }

    private fun voices(a: Int, b: Int) {
        kick.render(kb, a, b, ke)
        bass.render(bb, a, b)
        for (p in percs) p.render(hl, hr, a, b)
        stab.render(hl, hr, st, a, b)
        neta.render(hl, hr, a, b)
        cells.render(hl, hr, st, a, b)
        pool15.render(hl, hr, st, a, b)
    }

    override fun render(oL: FloatArray, oR: FloatArray, n: Int) {
        kb.fill(0f, 0, n)
        bb.fill(0f, 0, n)
        hl.fill(0f, 0, n)
        hr.fill(0f, 0, n)
        st.fill(0f, 0, n)
        ke.fill(0f, 0, n)
        val end = pos + n
        var cursor = 0
        while (head < evs.size && evs[head].t < end) {
            val e = evs[head]
            head++
            var off = e.t - pos
            if (off < 0) off = 0
            if (off > n) off = n
            if (off > cursor) {
                voices(cursor, off)
                cursor = off
            }
            when (e.kind) {
                Ev10.KICK -> {
                    kick.hit(e)
                    if (e.ty == 2) rumble.target = 1f
                }
                Ev10.BASS -> bass.hit(e)
                Ev10.STAB -> stab.hit(e)
                Ev10.NETA -> neta.hit(e)
                Ev10.CELL -> cells.hit(e)
                Ev10.V15 -> pool15.hit(e)
                else -> percHit(e)
            }
        }
        if (cursor < n) voices(cursor, n)
        rumble.tick(n)
        for (i in 0 until n) {
            var kc = ke[i] * 4f - 0.6f
            if (kc < 0f) kc = 0f
            if (kc > 1f) kc = 1f
            val lo = kb[i] + bb[i] + rumble.process(kb[i], kc)
            var l = lo + hl[i] * 0.9f + st[i] * 0.2f
            var r = lo + hr[i] * 0.9f + st[i] * 0.2f
            l = l / (1f + 0.25f * abs(l))
            r = r / (1f + 0.25f * abs(r))
            oL[i] = l
            oR[i] = r
        }
        pos = end
    }
}
