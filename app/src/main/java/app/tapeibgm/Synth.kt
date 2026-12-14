package app.tapeibgm

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin

/** 共通の計算（表引きの sin など） */
object Dsp {
    const val SR = 44100f
    const val SRD = 44100.0
    const val MAXB = 2048

    private val tab = FloatArray(4098)

    init {
        for (i in 0 until 4098) tab[i] = sin(2.0 * PI * i / 4096.0).toFloat()
    }

    /** p は周期（1.0 で 1 周）。負でも大きくても OK */
    fun sinT(p: Float): Float {
        var x = p - p.toInt().toFloat()
        if (x < 0f) x += 1f
        val f = x * 4096f
        val i = f.toInt()
        val fr = f - i.toFloat()
        return tab[i] + (tab[i + 1] - tab[i]) * fr
    }

    /** 時定数（秒）→ 1 サンプルごとにかける係数 */
    fun coef(tau: Float): Float = exp(-1.0 / (tau.toDouble() * SRD)).toFloat()

    fun mtof(m: Int): Float = (440.0 * 2.0.pow((m - 69) / 12.0)).toFloat()

    fun cents(c: Float): Float = 2.0.pow(c / 1200.0).toFloat()
}

/** 1 音ぶんの声。型ごとに使うフィールドが違う（確保は最初の 1 回だけ） */
class Voice {
    var stage = 0 // 0=なし 1=立ち上がり 2=ひろがり/持続 3=release
    var type = 0
    var bus = 0
    var env = 0f
    var atk = 0f
    var dec = 0f
    var sus = 0f
    var rel = 0f
    var gate = 0
    var freq = 0f
    var vel = 0f
    var gl = 0.7f
    var gr = 0.7f
    var amp = 0f

    var p1 = 0f
    var p2 = 0f
    var p3 = 0f
    var r2 = 1f
    var r3 = 1f

    // FM
    var mIdx = 0f
    var mDec = 0f
    var mRatio = 1f
    var tineEnv = 0f
    var tineDec = 0f

    // フィルタ
    var cutBase = 0f
    var cutEnv = 0f
    var cutFollow = 0f
    var fenv = 0f
    var fdec = 0f
    var k = 1.2f
    var lp = 0f
    var bp = 0f
    var shape = 0f
    var nOsc = 1

    // オルガン
    val drawP = FloatArray(6)
    val drawW = FloatArray(6)

    // 弦（Karplus-Strong）
    val ks = FloatArray(1024)
    var ksLen = 4
    var ksIdx = 0
    var ksZ = 0f
    var ksDamp = 0.998f
    var apC = 0f
    var apX = 0f
    var apY = 0f

    // ベース
    var h2 = 0f
    var h3 = 0f
    var h2d = 0f
    var h3d = 0f
    var drive = 1f

    // スーパーソウ（最大 7 本）
    val sp = FloatArray(7)
    val sd = FloatArray(7)
    var nSaw = 5
    var wobPh = 0f
    var wobRate = 0f
    var wobCents = 0f
    var wobVol = 0f
}

/** ピッチのある音を鳴らす部分（ポリフォニー 24） */
class Synth {
    private val voices = Array(NV) { Voice() }
    private val envBuf = FloatArray(Dsp.MAXB)
    private var ns = 0x2545F491

    companion object {
        const val NV = 24
        const val MAX_SAW = 8
        private val ORGAN_RATIO = floatArrayOf(0.5f, 1.5f, 1f, 2f, 3f, 4f)
        private const val TINE_RATIO = 6f
    }

    private fun noise(): Float {
        var x = ns
        x = x xor (x shl 13)
        x = x xor (x ushr 17)
        x = x xor (x shl 5)
        ns = x
        return x * (1f / 2147483648f)
    }

    private fun alloc(): Voice {
        var best = voices[0]
        var bestScore = Float.MAX_VALUE
        for (v in voices) {
            if (v.stage == 0) return v
            // 余韻中（release）を優先して奪い、なければ音量の小さいもの
            val score = v.env + (if (v.stage == 3) 0f else 1f)
            if (score < bestScore) {
                bestScore = score
                best = v
            }
        }
        return best
    }

    private fun countSaw(): Int {
        var n = 0
        for (v in voices) if (v.stage != 0 && v.type == 6) n++
        return n
    }

    /** スーパーソウは重いので、同時に 8 声までにする（超えたら一番小さい音を奪う） */
    private fun allocSaw(): Voice {
        if (countSaw() < MAX_SAW) return alloc()
        var best: Voice? = null
        var bestEnv = Float.MAX_VALUE
        for (v in voices) {
            if (v.stage != 0 && v.type == 6 && v.env < bestEnv) {
                bestEnv = v.env
                best = v
            }
        }
        return best ?: alloc()
    }

    fun note(patch: Int, midi: Int, vel: Float, len: Int, pan: Float, tm: Timbre, t2: Tm2? = null) {
        val v = if (patch == Patch.SUPERSAW) allocSaw() else alloc()
        val f = Dsp.mtof(midi)
        v.freq = f
        v.vel = vel
        v.gate = if (len < 1) 1 else len
        val c = (pan + 1f) * 0.125f
        v.gl = Dsp.sinT(0.25f - c) * 1.4142f
        v.gr = Dsp.sinT(c) * 1.4142f
        v.p1 = (noise() + 1f) * 0.5f
        v.p2 = (noise() + 1f) * 0.5f
        v.p3 = (noise() + 1f) * 0.5f
        v.env = 0f
        v.stage = 1
        v.bus = 0
        v.lp = 0f
        v.bp = 0f
        v.fenv = 0f
        v.tineEnv = 0f
        when (patch) {
            Patch.EP -> {
                v.type = 0
                v.atk = 1f / (0.003f * Dsp.SR)
                v.dec = Dsp.coef(tm.epDecay)
                v.sus = tm.epSus
                v.rel = Dsp.coef(0.12f / 7f)
                v.mIdx = tm.epIndex * (0.45f + 0.9f * vel)
                v.mDec = Dsp.coef(tm.epModDecay)
                v.mRatio = 1f
                v.tineEnv = tm.epTine * vel
                v.tineDec = Dsp.coef(0.09f)
                v.amp = 0.5f
            }
            Patch.PAD -> {
                v.type = 1
                v.atk = 1f / (tm.padAtk * Dsp.SR)
                v.dec = Dsp.coef(1.2f)
                v.sus = 0.85f
                v.rel = Dsp.coef(tm.padRel / 7f)
                v.nOsc = 3
                v.r2 = Dsp.cents(tm.padDetune)
                v.r3 = Dsp.cents(-tm.padDetune)
                v.shape = tm.padShape
                v.cutBase = tm.padCut * 0.5f
                v.cutFollow = tm.padCut * 0.5f * (0.6f + 0.6f * vel)
                v.cutEnv = 0f
                v.fenv = 0f
                v.fdec = 0.999f
                v.k = tm.padK
                v.amp = 0.25f
            }
            Patch.SYNKEYS -> {
                v.type = 1
                v.atk = 1f / (0.004f * Dsp.SR)
                v.dec = Dsp.coef(0.45f)
                v.sus = 0.3f
                v.rel = Dsp.coef(0.03f)
                v.nOsc = 2
                v.r2 = Dsp.cents(7f)
                v.r3 = 1f
                v.shape = 0.35f
                v.cutBase = tm.keysCut * 0.5f
                v.cutEnv = tm.keysCut * 1.8f * (0.5f + vel)
                v.cutFollow = 0f
                v.fenv = 1f
                v.fdec = Dsp.coef(0.28f)
                v.k = 1.3f
                v.amp = 0.22f
            }
            Patch.SYNBASS -> {
                v.type = 1
                v.bus = 1
                v.atk = 1f / (0.004f * Dsp.SR)
                v.dec = Dsp.coef(0.3f)
                v.sus = 0.65f
                v.rel = Dsp.coef(0.025f)
                v.nOsc = 2
                v.r2 = Dsp.cents(6f)
                v.r3 = 1f
                v.shape = 0.15f
                v.cutBase = tm.synBassCut * 0.4f
                v.cutEnv = tm.synBassCut * 2.2f * (0.6f + 0.4f * vel)
                v.cutFollow = 0f
                v.fenv = 1f
                v.fdec = Dsp.coef(0.16f)
                v.k = 1.2f
                v.amp = 0.3f
            }
            Patch.PLUCK -> {
                v.type = 2
                v.atk = 1f / (0.001f * Dsp.SR)
                v.dec = 0.99999f
                v.sus = 1f
                v.rel = Dsp.coef(0.03f)
                v.amp = 0.6f
                val l = Dsp.SR / f - 0.5f
                var n = l.toInt()
                if (n < 4) n = 4
                if (n > 1022) n = 1022
                val frac = l - n.toFloat()
                v.ksLen = n
                v.apC = (1f - frac) / (1f + frac)
                var s = 0f
                for (i in 0 until n) {
                    s += (noise() - s) * tm.pluckBright
                    v.ks[i] = s * 1.8f
                }
                v.ksIdx = 0
                v.ksZ = 0f
                v.apX = 0f
                v.apY = 0f
                v.ksDamp = tm.pluckDamp
            }
            Patch.ORGAN -> {
                v.type = 3
                v.atk = 1f / (0.01f * Dsp.SR)
                v.dec = 0.99999f
                v.sus = 1f
                v.rel = Dsp.coef(0.02f)
                var sum = 0f
                for (j in 0 until 6) {
                    v.drawW[j] = tm.organW[j]
                    v.drawP[j] = 0f
                    sum += tm.organW[j]
                }
                v.amp = 0.5f / (if (sum < 0.5f) 0.5f else sum)
            }
            Patch.BELL -> {
                v.type = 4
                v.atk = 1f / (0.001f * Dsp.SR)
                v.dec = Dsp.coef(tm.bellDecay)
                v.sus = 0f
                v.rel = Dsp.coef(0.1f / 7f)
                v.mRatio = tm.bellRatio
                v.mIdx = tm.bellIdx * (0.5f + vel)
                v.mDec = Dsp.coef(tm.bellDecay * 0.6f)
                v.amp = 0.35f
            }
            Patch.SUPERSAW -> {
                v.type = 6
                v.atk = 1f / ((t2?.sawAtk ?: 0.012f) * Dsp.SR)
                v.dec = Dsp.coef(0.5f)
                v.sus = 0.75f
                v.rel = Dsp.coef(0.14f / 7f)
                val n = if (countSaw() < 4) 7 else 5
                v.nSaw = n
                val spread = t2?.spread ?: 20f
                for (j in 0 until n) {
                    val off = (j - (n - 1) * 0.5f) / ((n - 1) * 0.5f)
                    v.sd[j] = Dsp.cents(off * spread)
                    v.sp[j] = (noise() + 1f) * 0.5f
                }
                val cut = t2?.sawCut ?: 3000f
                v.cutBase = cut * 0.45f
                v.cutEnv = cut * 1.6f * (0.5f + 0.5f * vel)
                v.cutFollow = 0f
                v.fenv = 1f
                v.fdec = Dsp.coef(0.3f)
                v.k = 1.25f
                v.wobPh = 0f
                v.wobRate = t2?.wobRate ?: 0f
                v.wobCents = t2?.wobCents ?: 0f
                v.wobVol = t2?.wobVol ?: 0f
                v.amp = 0.2f
            }
            Patch.MALLET -> {
                v.type = 4
                v.atk = 1f / (0.001f * Dsp.SR)
                v.dec = Dsp.coef(0.4f)
                v.sus = 0f
                v.rel = Dsp.coef(0.08f / 7f)
                v.mRatio = 4f
                v.mIdx = 0.22f * (0.5f + vel)
                v.mDec = Dsp.coef(0.09f)
                v.amp = 0.5f
            }
            Patch.RHODES -> {
                // v7：ローズ風。立ち上がりのバーク（ベロシティで強くなる）とティン、そのあとまるくなる
                v.type = 0
                v.atk = 1f / (0.002f * Dsp.SR)
                v.dec = Dsp.coef(1.4f)
                v.sus = 0f
                v.rel = Dsp.coef(0.16f / 7f)
                v.mRatio = 1f
                v.mIdx = 0.9f + 2.2f * vel * vel
                v.mDec = Dsp.coef(0.22f)
                v.tineEnv = 0.05f + 0.2f * vel
                v.tineDec = Dsp.coef(0.05f)
                v.amp = 0.5f
            }
            Patch.WURLI -> {
                // v7：ウーリッツァー風。変調比 2 で奇数次の倍音が多く、少しざらつく
                v.type = 0
                v.atk = 1f / (0.002f * Dsp.SR)
                v.dec = Dsp.coef(0.9f)
                v.sus = 0f
                v.rel = Dsp.coef(0.12f / 7f)
                v.mRatio = 2f
                v.mIdx = 0.7f + 1.5f * vel
                v.mDec = Dsp.coef(0.3f)
                v.tineEnv = 0.03f * vel
                v.tineDec = Dsp.coef(0.04f)
                v.amp = 0.45f
            }
            Patch.FELT -> {
                // v7：フェルトピアノ。やわらかいハンマーと早い減衰、高域は少なめ
                v.type = 0
                v.atk = 1f / (0.004f * Dsp.SR)
                v.dec = Dsp.coef(0.8f)
                v.sus = 0f
                v.rel = Dsp.coef(0.22f / 7f)
                v.mRatio = 1f
                v.mIdx = 0.35f + 0.6f * vel
                v.mDec = Dsp.coef(0.08f)
                v.tineEnv = 0f
                v.tineDec = Dsp.coef(0.04f)
                v.amp = 0.55f
            }
            Patch.NYLON, Patch.MUTED -> {
                // v7：ナイロンギター／ミュートギター（Karplus-Strong。ミュートは明るさ控えめで早く消える）
                val nyl = patch == Patch.NYLON
                v.type = 2
                v.atk = 1f / (0.001f * Dsp.SR)
                v.dec = 0.99999f
                v.sus = 1f
                v.rel = Dsp.coef(if (nyl) 0.08f else 0.02f)
                v.amp = if (nyl) 0.55f else 0.65f
                val l = Dsp.SR / f - 0.5f
                var n = l.toInt()
                if (n < 4) n = 4
                if (n > 1022) n = 1022
                val frac = l - n.toFloat()
                v.ksLen = n
                v.apC = (1f - frac) / (1f + frac)
                val bright = if (nyl) 0.5f else 0.28f
                var s = 0f
                for (i in 0 until n) {
                    s += (noise() - s) * bright
                    v.ks[i] = s * 1.8f
                }
                v.ksIdx = 0
                v.ksZ = 0f
                v.apX = 0f
                v.apY = 0f
                v.ksDamp = if (nyl) 0.9965f else 0.972f
            }
            Patch.DRAWORGAN -> {
                // v7：やわらかいドローバーオルガン（アタックははっきり、すぐ落ち着く）
                v.type = 3
                v.atk = 1f / (0.012f * Dsp.SR)
                v.dec = Dsp.coef(0.35f)
                v.sus = 0.7f
                v.rel = Dsp.coef(0.05f)
                v.drawW[0] = 0.5f
                v.drawW[1] = 0.1f
                v.drawW[2] = 1f
                v.drawW[3] = 0.55f
                v.drawW[4] = 0.12f
                v.drawW[5] = 0.06f
                for (j in 0 until 6) v.drawP[j] = 0f
                v.amp = 0.5f / 2.33f
            }
            Patch.ROUNDBASS, Patch.FINGERBASS, Patch.SOFTSUB -> {
                // v7：まるいベース（アップライト風／フィンガー／やわらかいサブ）
                v.type = 5
                v.bus = 1
                v.atk = 1f / (0.004f * Dsp.SR)
                v.rel = Dsp.coef(0.04f)
                v.h3d = Dsp.coef(0.1f)
                v.h3 = 0.05f * (0.5f + vel)
                v.amp = 0.55f
                when (patch) {
                    Patch.ROUNDBASS -> {
                        v.dec = Dsp.coef(0.3f)
                        v.sus = 0.4f
                        v.h2 = 0.25f * (0.5f + vel)
                        v.h2d = Dsp.coef(0.2f)
                        v.drive = 1.15f
                    }
                    Patch.FINGERBASS -> {
                        v.dec = Dsp.coef(0.45f)
                        v.sus = 0.55f
                        v.h2 = 0.45f * (0.5f + vel)
                        v.h3 = 0.18f * (0.5f + vel)
                        v.h2d = Dsp.coef(0.35f)
                        v.h3d = Dsp.coef(0.2f)
                        v.drive = 1.5f
                    }
                    else -> {
                        v.atk = 1f / (0.008f * Dsp.SR)
                        v.dec = Dsp.coef(0.6f)
                        v.sus = 0.8f
                        v.h2 = 0.1f * (0.5f + vel)
                        v.h3 = 0f
                        v.h2d = Dsp.coef(0.3f)
                        v.drive = 1f
                    }
                }
            }
            Patch.SOFTPAD -> {
                // v7：背景のごく静かなパッド（立ち上がりは 80ms、ふくらませない）
                v.type = 1
                v.atk = 1f / (0.08f * Dsp.SR)
                v.dec = Dsp.coef(1.2f)
                v.sus = 0.85f
                v.rel = Dsp.coef(0.25f / 7f)
                v.nOsc = 2
                v.r2 = Dsp.cents(5f)
                v.r3 = 1f
                v.shape = 0.6f
                v.cutBase = 900f
                v.cutEnv = 0f
                v.cutFollow = 500f
                v.fenv = 0f
                v.fdec = 0.999f
                v.k = 1.1f
                v.amp = 0.18f
            }
            else -> { // SUBBASS
                v.type = 5
                v.bus = 1
                v.atk = 1f / (0.006f * Dsp.SR)
                v.dec = Dsp.coef(0.4f)
                v.sus = 0.85f
                v.rel = Dsp.coef(0.025f)
                v.h2 = tm.bassH2 * (0.5f + vel)
                v.h3 = tm.bassH3 * (0.5f + vel)
                v.h2d = Dsp.coef(0.5f)
                v.h3d = Dsp.coef(0.25f)
                v.drive = tm.bassDrive
                v.amp = 0.5f
            }
        }
    }

    /** a 〜 b のサンプルを各バスに足し込む */
    fun render(mL: FloatArray, mR: FloatArray, bL: FloatArray, bR: FloatArray, a: Int, b: Int) {
        if (b <= a) return
        for (v in voices) {
            if (v.stage == 0) continue
            fillEnv(v, a, b)
            val oL = if (v.bus == 0) mL else bL
            val oR = if (v.bus == 0) mR else bR
            when (v.type) {
                0 -> ep(v, oL, oR, a, b, false)
                1 -> sub(v, oL, oR, a, b)
                2 -> pluck(v, oL, oR, a, b)
                3 -> organ(v, oL, oR, a, b)
                4 -> ep(v, oL, oR, a, b, true)
                6 -> supersaw(v, oL, oR, a, b)
                else -> bass(v, oL, oR, a, b)
            }
        }
    }

    private fun fillEnv(v: Voice, a: Int, b: Int) {
        var env = v.env
        var stage = v.stage
        var gate = v.gate
        val atk = v.atk
        val dec = v.dec
        val sus = v.sus
        val rel = v.rel
        for (i in a until b) {
            if (gate > 0) {
                gate--
                if (gate == 0 && stage in 1..2) stage = 3
            }
            when (stage) {
                1 -> {
                    env += atk
                    if (env >= 1f) {
                        env = 1f
                        stage = 2
                    }
                }
                2 -> {
                    env = sus + (env - sus) * dec
                    if (sus <= 0f && env < 0.0008f) {
                        env = 0f
                        stage = 0
                    }
                }
                3 -> {
                    env *= rel
                    if (env < 0.0008f) {
                        env = 0f
                        stage = 0
                    }
                }
                else -> env = 0f
            }
            envBuf[i] = env
        }
        v.env = env
        v.stage = stage
        v.gate = gate
    }

    /** FM（エレピ・ベル） */
    private fun ep(v: Voice, oL: FloatArray, oR: FloatArray, a: Int, b: Int, bell: Boolean) {
        var pc = v.p1
        var pm = v.p2
        var pt = v.p3
        val dc = v.freq / Dsp.SR
        val dm = dc * v.mRatio
        val dt = dc * TINE_RATIO
        var mi = v.mIdx
        val md = v.mDec
        var te = if (bell) 0f else v.tineEnv
        val td = v.tineDec
        val g = v.amp * (0.4f + 0.6f * v.vel)
        val gl = v.gl * g
        val gr = v.gr * g
        for (i in a until b) {
            val m = Dsp.sinT(pm)
            val c = Dsp.sinT(pc + mi * m)
            val s = (c + Dsp.sinT(pt) * te) * envBuf[i]
            oL[i] += s * gl
            oR[i] += s * gr
            pc += dc
            pm += dm
            pt += dt
            if (pc >= 1f) pc -= 1f
            if (pm >= 1f) pm -= 1f
            if (pt >= 1f) pt -= 1f
            mi *= md
            te *= td
        }
        v.p1 = pc
        v.p2 = pm
        v.p3 = pt
        v.mIdx = mi
        if (!bell) v.tineEnv = te
    }

    private fun blep(t: Float, dt: Float): Float {
        if (t < dt) {
            val x = t / dt
            return x + x - x * x - 1f
        } else if (t > 1f - dt) {
            val x = (t - 1f) / dt
            return x * x + x + x + 1f
        }
        return 0f
    }

    private fun osc(p: Float, dt: Float, sh: Float): Float {
        val saw = 2f * p - 1f - blep(p, dt)
        val tri = 4f * abs(p - 0.5f) - 1f
        return saw + (tri - saw) * sh
    }

    /** のこぎり波 × ローパスフィルタ（パッド・シンセキー・シンセベース） */
    private fun sub(v: Voice, oL: FloatArray, oR: FloatArray, a: Int, b: Int) {
        var p1 = v.p1
        var p2 = v.p2
        var p3 = v.p3
        val d1 = v.freq / Dsp.SR
        val d2 = d1 * v.r2
        val d3 = d1 * v.r3
        var lp = v.lp
        var bp = v.bp
        var fenv = v.fenv
        val fdec = v.fdec
        val nO = v.nOsc
        val sh = v.shape
        val k = v.k
        val norm = if (nO >= 3) 0.45f else if (nO == 2) 0.6f else 1f
        val g = v.amp * (0.5f + 0.5f * v.vel) * norm
        val gl = v.gl * g
        val gr = v.gr * g
        for (i in a until b) {
            val e = envBuf[i]
            var s = osc(p1, d1, sh)
            if (nO > 1) s += osc(p2, d2, sh)
            if (nO > 2) s += osc(p3, d3, sh)
            var fc = v.cutBase + v.cutEnv * fenv + v.cutFollow * e
            if (fc < 60f) fc = 60f
            if (fc > 4500f) fc = 4500f
            val f = 2f * Dsp.sinT(fc * (0.5f / Dsp.SR))
            val hp = s - lp - k * bp
            bp += f * hp
            lp += f * bp
            val o = lp * e
            oL[i] += o * gl
            oR[i] += o * gr
            p1 += d1
            p2 += d2
            p3 += d3
            if (p1 >= 1f) p1 -= 1f
            if (p2 >= 1f) p2 -= 1f
            if (p3 >= 1f) p3 -= 1f
            fenv *= fdec
        }
        v.p1 = p1
        v.p2 = p2
        v.p3 = p3
        v.lp = lp
        v.bp = bp
        v.fenv = fenv
    }

    /** スーパーソウ（detune した 5〜7 本ののこぎり波 × ローパス。ウォブルつき） */
    private fun supersaw(v: Voice, oL: FloatArray, oR: FloatArray, a: Int, b: Int) {
        val n = v.nSaw
        val ph = v.sp
        val sd = v.sd
        val d0 = v.freq / Dsp.SR
        var lp = v.lp
        var bp = v.bp
        var fenv = v.fenv
        val fdec = v.fdec
        val k = v.k
        val g = v.amp * (0.5f + 0.5f * v.vel) * (1.4f / n)
        val gl = v.gl * g
        val gr = v.gr * g
        var wp = v.wobPh
        val wd = v.wobRate / Dsp.SR
        val wc = v.wobCents * 0.000578f
        val wv = v.wobVol
        val wob = wc > 0f
        for (i in a until b) {
            val e = envBuf[i]
            var mod = 1f
            var vm = 1f
            if (wob) {
                val w = Dsp.sinT(wp)
                mod = 1f + w * wc
                vm = 1f - wv * (0.5f - 0.5f * w)
                wp += wd
                if (wp >= 1f) wp -= 1f
            }
            val dd = d0 * mod
            var s = 0f
            for (j in 0 until n) {
                val p = ph[j]
                s += 2f * p - 1f
                var np = p + dd * sd[j]
                if (np >= 1f) np -= 1f
                ph[j] = np
            }
            var fc = v.cutBase + v.cutEnv * fenv
            if (fc < 60f) fc = 60f
            if (fc > 5500f) fc = 5500f
            val f = 2f * Dsp.sinT(fc * (0.5f / Dsp.SR))
            val hp = s - lp - k * bp
            bp += f * hp
            lp += f * bp
            val o = lp * e * vm
            oL[i] += o * gl
            oR[i] += o * gr
            fenv *= fdec
        }
        v.wobPh = wp
        v.lp = lp
        v.bp = bp
        v.fenv = fenv
    }

    /** Karplus-Strong（ギターや弦をはじいた音） */
    private fun pluck(v: Voice, oL: FloatArray, oR: FloatArray, a: Int, b: Int) {
        val buf = v.ks
        val len = v.ksLen
        var idx = v.ksIdx
        var z = v.ksZ
        val damp = v.ksDamp
        val c = v.apC
        var ax = v.apX
        var ay = v.apY
        val g = v.amp * (0.3f + 0.7f * v.vel)
        val gl = v.gl * g
        val gr = v.gr * g
        for (i in a until b) {
            val x = buf[idx]
            val lp = (x + z) * 0.5f * damp
            z = x
            val y = c * lp + ax - c * ay
            ax = lp
            ay = y
            buf[idx] = y
            idx++
            if (idx >= len) idx = 0
            val s = x * envBuf[i]
            oL[i] += s * gl
            oR[i] += s * gr
        }
        v.ksIdx = idx
        v.ksZ = z
        v.apX = ax
        v.apY = ay
    }

    /** オルガン（ドローバーの足し合わせ） */
    private fun organ(v: Voice, oL: FloatArray, oR: FloatArray, a: Int, b: Int) {
        val ph = v.drawP
        val w = v.drawW
        val base = v.freq / Dsp.SR
        val g = v.amp * (0.5f + 0.5f * v.vel)
        val gl = v.gl * g
        val gr = v.gr * g
        for (i in a until b) {
            var s = 0f
            for (j in 0 until 6) {
                s += Dsp.sinT(ph[j]) * w[j]
                var p = ph[j] + base * ORGAN_RATIO[j]
                if (p >= 1f) p -= 1f
                ph[j] = p
            }
            val o = s * envBuf[i]
            oL[i] += o * gl
            oR[i] += o * gr
        }
    }

    /** サブベース（サイン＋倍音のアタック＋やわらかい歪み） */
    private fun bass(v: Voice, oL: FloatArray, oR: FloatArray, a: Int, b: Int) {
        var p1 = v.p1
        var p2 = v.p2
        var p3 = v.p3
        val d1 = v.freq / Dsp.SR
        var h2 = v.h2
        var h3 = v.h3
        val h2d = v.h2d
        val h3d = v.h3d
        val drive = v.drive
        val g = v.amp * (0.6f + 0.4f * v.vel)
        for (i in a until b) {
            val x = Dsp.sinT(p1) + h2 * Dsp.sinT(p2) + h3 * Dsp.sinT(p3)
            val y = x * drive
            val s = (y / (1f + abs(y))) * 1.3f
            val o = s * envBuf[i] * g
            oL[i] += o
            oR[i] += o
            p1 += d1
            p2 += d1 * 2f
            p3 += d1 * 3f
            if (p1 >= 1f) p1 -= 1f
            if (p2 >= 1f) p2 -= 1f
            if (p3 >= 1f) p3 -= 1f
            h2 *= h2d
            h3 *= h3d
        }
        v.p1 = p1
        v.p2 = p2
        v.p3 = p3
        v.h2 = h2
        v.h3 = h3
    }
}
