package app.tapeibgm

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/*
 * もちウパ DJ（64×24 のドット絵のブース）。dj-chara-ideas.html の「もちウパ」を移したもの。
 * 拍はエンジンの beatPhase から数え（フレームのあいだは BPM で補間）、動きの選びは曲の乱数とは別の自前の乱数。
 */

private const val DW = 64
private const val DH = 24

/** 色の記号 → 色（空は 0 = 描かない） */
private val DJ_PAL: Array<Color> = Array(128) { Color.Black }.also {
    it['W'.code] = Color(0xFFF2F2F2); it['M'.code] = Color(0xFF4ADE9A); it['P'.code] = Color(0xFFA78BFA)
    it['A'.code] = Color(0xFFF5B544); it['G'.code] = Color(0xFF3A3F4B); it['m'.code] = Color(0xFF1F5C44)
    it['p'.code] = Color(0xFF3B2F63); it['K'.code] = Color(0xFF000000)
    it['F'.code] = Color(0xFFF6C1D1); it['L'.code] = Color(0xFFF9D5E0); it['S'.code] = Color(0xFFE59AB3)
    it['Y'.code] = Color(0xFFE0709A); it['B'.code] = Color(0xFF8FD3F4)
}

private fun mulberry(seed: Int): () -> Double {
    var a = seed
    return {
        a += 0x6D2B79F5
        var t = (a xor (a ushr 15)) * (1 or a)
        t = (t + (t xor (t ushr 7)) * (61 or t)) xor t
        ((t xor (t ushr 14)).toLong() and 0xFFFFFFFFL) / 4294967296.0
    }
}

private fun djHash(n: Double): Double {
    val s = sin(n * 12.9898 + 78.233) * 43758.5453
    return s - floor(s)
}

private fun rnd(x: Double): Int = floor(x + 0.5).toInt()

private fun clampD(v: Double, a: Double, b: Double): Double = max(a, min(b, v))

private fun envD(ph: Double, dur: Int, k: Double): Double = clampD(min(ph, dur - ph) * k, 0.0, 1.0)

/** スプライト（行の文字列 → 色の記号の IntArray。'.' は 0） */
private class Spr(rows: Array<String>) {
    val h = rows.size
    val w = rows[0].length
    val d = IntArray(w * h).also { a ->
        for (j in 0 until h) for (i in 0 until w) {
            val c = rows[j][i]
            a[j * w + i] = if (c == '.') 0 else c.code
        }
    }
}

private val HEAD = Spr(arrayOf("..MMMMM..", ".FFFFFFF.", "MFKFFFKFM", "MFFSSSFFM"))
private val BODY = Spr(arrayOf(".FFFFFFF.", "FFLLLLLFF", ".SFFFFFS."))
private val LEGS = arrayOf(Spr(arrayOf("..S...S..")), Spr(arrayOf("..S....S.")), Spr(arrayOf(".S....S..")))
private const val NH = 4
private const val NB = 3
private const val CH_H = 8
private val EYES = intArrayOf(2, 2, 6, 2)
private val SPOT_X = intArrayOf(13, 21, 32, 43, 51)
private const val S_CRATE = 0
private const val S_L = 1
private const val S_MIX = 2
private const val S_R = 3
private const val S_LAP = 4
private val LABS = intArrayOf('A'.code, 'M'.code, 'P'.code, 'W'.code)

private const val K_WALK = 0
private const val K_ACT = 1
private const val A_NOD = 0
private const val A_SCRATCH = 1
private const val A_TWEAK = 2
private const val A_CUE = 3
private const val A_RAISE = 4
private const val A_TYPE = 5
private const val A_DIG = 6
private const val A_SWAP = 7
private const val A_GAG = 8
private const val G_JIGGLE = 0
private const val G_BUBBLE = 1
private const val G_SLOWBLINK = 2

private class Ev(val k: Int, val dur: Int) {
    var b0 = 0.0
    var b1 = 0.0
    var x0 = 0
    var x1 = 0
    var carry = false
    var lab = 0
    var spot = 0
    var x = 0
    var act = -1
    var hsR = false
    var deck = 0
    var gag = 0
}

private class DjPlan(seed: Int, b0: Double, val lab: IntArray) {
    private val r = mulberry(seed)
    val e = ArrayDeque<Ev>()
    var b = b0
    var spot = intArrayOf(S_L, S_MIX, S_R)[floor(r() * 3).toInt()]
    var last = -1
    var lastGag = -99.0

    private fun push(ev: Ev): Ev {
        ev.b0 = b; ev.b1 = b + ev.dur; b = ev.b1; e.addLast(ev); return ev
    }

    private fun walkTo(s: Int, carry: Boolean, lab: Int) {
        val x0 = SPOT_X[spot]
        val x1 = SPOT_X[s]
        if (x0 == x1) { spot = s; return }
        val beats = max(2, ceil(abs(x1 - x0) / 4.5).toInt())
        val ev = Ev(K_WALK, beats)
        ev.x0 = x0; ev.x1 = x1; ev.carry = carry; ev.lab = lab
        push(ev)
        spot = s
    }

    private fun act(s: Int, dur: Int, a: Int): Ev {
        val ev = Ev(K_ACT, dur)
        ev.spot = s; ev.x = SPOT_X[s]; ev.act = a
        ev.hsR = r() >= 0.5   // JS: hs = r()<0.5 ? 'L' : 'R'
        return push(ev)
    }

    private fun wpick(ks: IntArray, ws: DoubleArray, n: Int): Int {
        var s = 0.0
        for (i in 0 until n) s += ws[i]
        var v = r() * s
        for (i in 0 until n) { v -= ws[i]; if (v <= 0) return ks[i] }
        return ks[0]
    }

    private val ks = IntArray(8)
    private val ws = DoubleArray(8)

    private fun pickAct(s: Int, rem: Int): Int {
        var n = 0
        fun add(k: Int, w: Double) { ks[n] = k; ws[n] = w; n++ }
        if (s == S_L || s == S_R) { add(A_SCRATCH, 3.0); add(A_NOD, 3.0); add(A_TWEAK, 2.0); add(A_CUE, 2.0); add(A_RAISE, 1.0) }
        else if (s == S_MIX) { add(A_TWEAK, 4.0); add(A_NOD, 2.0); add(A_CUE, 2.0); add(A_RAISE, 1.0) }
        else { add(A_TYPE, 4.0); add(A_NOD, 1.0); add(A_RAISE, 1.0) }
        if (rem >= 8 && b - lastGag > 40) add(A_GAG, 2.2)
        var a = wpick(ks, ws, n)
        if (a == last && a != A_GAG) a = wpick(ks, ws, n)
        return a
    }

    private fun stay(s: Int, bars: Int) {
        var rem = bars * 4
        while (rem > 0) {
            val a = pickAct(s, rem)
            var dur = if (rem >= 8 && r() < 0.35) 8 else 4
            if (a == A_GAG) {
                dur = 8
                val g = floor(r() * 3).toInt() // gags: jiggle, bubble, slowblink
                val ev = act(s, dur, A_GAG)
                ev.gag = g
                lastGag = b
            } else act(s, dur, a)
            last = a
            rem -= dur
        }
    }

    private fun next() {
        if (spot != S_CRATE && r() < 0.28) {
            val d = if (r() < 0.5) S_L else S_R
            val cur = lab[if (d == S_L) 0 else 1]
            var l: Int
            do { l = LABS[floor(r() * 4).toInt()] } while (l == cur)
            walkTo(S_CRATE, false, 0)
            act(S_CRATE, 8, A_DIG)
            walkTo(d, true, l)
            val sw = act(d, 4, A_SWAP)
            sw.deck = if (d == S_L) 0 else 1
            sw.lab = l
            stay(d, 1 + floor(r() * 5).toInt())
            return
        }
        var n = 0
        fun add(k: Int, w: Double) { if (k != spot) { ks[n] = k; ws[n] = w; n++ } }
        add(S_L, 3.0); add(S_MIX, 3.0); add(S_R, 3.0); add(S_LAP, 1.0)
        val s = wpick(ks, ws, n)
        walkTo(s, false, 0)
        stay(s, 2 + floor(r() * 7).toInt())
    }

    fun at(beat: Double): Ev {
        while (b < beat + 40) next()
        while (e.size > 1 && e.first().b1 <= beat) {
            val o = e.removeFirst()
            if (o.act == A_SWAP) lab[o.deck] = o.lab
        }
        return e.first()
    }
}

private class DjPose {
    var cx = 0
    var hdx = 0
    var hdy = 0
    var legs = 0
    var hasL = false; var lx = 0; var ly = 0; var idleL = false
    var hasR = false; var rx = 0; var ry = 0; var idleR = false
    val front = IntArray(3 * 32)
    var nFront = 0
    var hasRec = false; var recX = 0; var recY = 0; var recLab = 0
    var scratchDeck = -1; var scratchOff = 0.0
    var knob = -1
    var fader = -1
    var pitchDeck = -1; var pitchV = 0
    var cue = false
    var hasDig = false; var digIdx = 0; var digLift = 0; var digUp = false
    var flashDeck = -1
    var blink = false; var flare = false; var tilt = 0
    var x0 = 0; var ty = 0
    var shLx = 0; var shLy = 0; var shRx = 0; var shRy = 0

    fun reset() {
        hdx = 0; hdy = 0; legs = 0; hasL = false; hasR = false; idleL = false; idleR = false
        nFront = 0; hasRec = false; scratchDeck = -1; scratchOff = 0.0; knob = -1; fader = -1
        pitchDeck = -1; pitchV = 0; cue = false; hasDig = false; digUp = false; flashDeck = -1
        blink = false; flare = false; tilt = 0
    }

    fun addFront(x: Int, y: Int, c: Int) {
        if (nFront >= 32) return
        front[nFront * 3] = x; front[nFront * 3 + 1] = y; front[nFront * 3 + 2] = c; nFront++
    }
}

private class MochiScene(val seed: Int) {
    val fb = IntArray(DW * DH)
    val lab = intArrayOf('A'.code, 'P'.code)
    val off: Int
    val plan: DjPlan
    val tb: Int
    val beamOff: Int
    val tc: Int
    val smokeOff: Int
    val p = DjPose()
    var beat = 0.0
    var idleT = 0.0
    var lastCx = 32
    private var wasPlaying = false
    private var rxBar = Int.MIN_VALUE
    private var rxSeen = 0
    private var rxKind = 0
    private var rxT = 0.0
    private var lastPhase = -1f
    private val sd = seed.toDouble()

    init {
        val r0 = mulberry(seed * 5 + 3)
        off = floor(r0() * 16).toInt()
        tb = 4 * (20 + floor(djHash(sd) * 12).toInt())
        beamOff = floor(djHash(sd + 1) * tb * 0.8).toInt()
        tc = 4 * (16 + floor(djHash(sd + 2) * 16).toInt())
        smokeOff = floor(djHash(sd + 3) * tc * 0.6).toInt()
        plan = DjPlan(seed, off - floor(r0() * 6) - 1.0, lab)
        beat = off.toDouble()
    }

    /** フレームごとに拍を進める。再生中は BPM で補間し、エンジンの beatPhase が更新されたらゆっくり合わせる */
    fun advance(dt: Double, bpm: Int, playing: Boolean, phase: Float, aiEvent: Int, aiEventBar: Int) {
        idleT += dt
        if (aiEvent in 1..3 && (aiEventBar != rxBar || aiEvent != rxSeen)) {
            rxBar = aiEventBar; rxSeen = aiEvent; rxKind = aiEvent; rxT = 0.0
        } else if (rxKind != 0) {
            rxT += dt * (if (bpm > 0) bpm else 124) / 60.0
            if (rxT >= 6.0) rxKind = 0   // 反応は新しい (小節, 種類) ごとに 1 回だけ
        }
        if (!playing) { wasPlaying = false; return }
        if (!wasPlaying) {
            wasPlaying = true
            var nb = floor(beat) + phase.coerceIn(0f, 0.999f)
            if (nb < beat) nb += 1.0
            beat = nb
            lastPhase = phase
        } else {
            beat += dt * (if (bpm > 0) bpm else 124) / 60.0
            if (phase != lastPhase) {
                lastPhase = phase
                var err = phase - (beat - floor(beat))
                if (err > 0.5) err -= 1.0
                if (err < -0.5) err += 1.0
                beat += err * 0.3
            }
        }
    }

    // ---- 描画の道具 ----
    private fun set(x: Int, y: Int, c: Int) {
        if (x < 0 || y < 0 || x >= DW || y >= DH || c == 0) return
        fb[y * DW + x] = c
    }

    private fun set(x: Int, y: Int, c: Char) = set(x, y, c.code)

    private fun spr(s: Spr, x: Int, y: Int) {
        for (j in 0 until s.h) for (i in 0 until s.w) {
            val c = s.d[j * s.w + i]
            if (c != 0) set(x + i, y + j, c)
        }
    }

    private fun line(ax: Int, ay: Int, bx: Int, by: Int, c: Int) {
        var x0 = ax; var y0 = ay
        val dx = abs(bx - x0); val dy = -abs(by - y0)
        val sx = if (x0 < bx) 1 else -1
        val sy = if (y0 < by) 1 else -1
        var e = dx + dy
        for (n in 0 until 200) {
            set(x0, y0, c)
            if (x0 == bx && y0 == by) break
            val e2 = 2 * e
            if (e2 >= dy) { e += dy; x0 += sx }
            if (e2 <= dx) { e += dx; y0 += sy }
        }
    }

    // ---- 姿勢 ----
    private fun hand(left: Boolean, x: Int, y: Int) {
        if (left) { p.hasL = true; p.lx = x; p.ly = y } else { p.hasR = true; p.rx = x; p.ry = y }
    }

    private fun pose(beat: Double): Ev {
        val e = plan.at(beat)
        val bf = beat - floor(beat)
        val ph = beat - e.b0
        val dur = e.dur
        val P = p
        P.reset()
        P.hdy = if (bf < 0.3) 1 else 0
        val half = floor(beat * 2).toInt()
        val q = floor(beat * 4).toInt()
        var cxD = if (e.k == K_ACT) e.x.toDouble() else 0.0
        var yo = 0
        var carry = false
        if (e.k == K_WALK) {
            val k = (beat - e.b0) / dur
            cxD = e.x0 + (e.x1 - e.x0) * k
            carry = e.carry
            P.legs = if (half % 2 != 0) 1 else 2
            yo = if (half % 2 != 0) 1 else 0
            P.hdx = if (half % 2 != 0) 1 else -1
        }
        P.cx = rnd(cxD)
        lastCx = P.cx
        val x0 = P.cx - 4
        val ty = 12 - CH_H - yo
        P.x0 = x0; P.ty = ty
        P.shLx = x0; P.shLy = ty + 5; P.shRx = x0 + 8; P.shRy = ty + 5
        val earX = x0 + 9
        val earY = ty + 2 + P.hdy
        val act = if (e.k == K_ACT) e.act else -1
        if (e.k == K_WALK && carry) {
            P.hasRec = true; P.recX = P.cx + 6; P.recY = ty + NH + 1; P.recLab = e.lab
            hand(false, P.cx + 4, P.recY)
        } else if (e.k == K_WALK) {
            val s = half % 2
            hand(true, P.shLx, P.shLy + 2 + (if (s != 0) 0 else -1))
            hand(false, P.shRx, P.shRy + 2 + (if (s != 0) -1 else 0))
        } else if (act == A_NOD) {
            val u = half % 2
            hand(true, P.shLx, P.shLy + 2 - u)
            hand(false, P.shRx, P.shRy + 2 - (1 - u))
        } else if (act == A_SCRATCH) {
            val d = SPOT_X[e.spot]
            val sp = 1 + (floor(beat / 4).toInt() % 2) * 0.5
            val w = sin(2 * Math.PI * beat * sp * 0.5)
            val en = envD(ph, dur, 2.0)
            val hx = d + (if (e.hsR) 1 else -1) + rnd(2.6 * w * en)
            hand(!e.hsR, hx, 11)
            P.scratchDeck = e.spot; P.scratchOff = w * en * 1.4
            P.hdx = 0
        } else if (act == A_TWEAK) {
            if (e.spot == S_MIX) {
                val seg = floor(ph / 2).toInt() % 3
                val t4 = q % 2
                if (seg == 0) { hand(true, 30, 10 - t4); P.knob = 0 }
                else if (seg == 1) { hand(false, 34, 10 - t4); P.knob = 1 }
                else { hand(false, 33, 12); P.fader = rnd(sin(beat * 2) * 0.5 + 0.5) }
            } else {
                val d = SPOT_X[e.spot]
                hand(false, d + 6, 11)
                P.pitchDeck = e.spot; P.pitchV = rnd(sin(beat * 1.5) * 0.5 + 0.5)
            }
        } else if (act == A_CUE) {
            hand(false, earX, earY)
            P.cue = true; P.hdx = -1
            if (floor(beat).toInt() % 2 != 0) P.hdy = 0
        } else if (act == A_RAISE) {
            if (ph < 3) {
                val w = rnd(sin(beat * Math.PI * 2))
                hand(false, P.shRx + 1 + w, max(0, ty - 1))
            }
        } else if (act == A_TYPE) {
            val u = q % 2
            hand(false, if (u != 0) 57 else 59, 12)
            hand(true, if (u != 0) 55 else 56, 12)
        } else if (act == A_DIG) {
            val k = if (ph < 1) 0 else if (ph < 6) 1 else 2
            val idx = 3 + floor(ph).toInt() % 4
            if (k == 0) hand(true, x0 - 1, 10)
            else if (k == 1) {
                val dn = floor(beat * 2).toInt() % 2
                hand(true, 2 + idx, if (dn != 0) 12 else 10)
                P.hasDig = true; P.digIdx = idx; P.digLift = if (dn != 0) 0 else 2
            } else {
                hand(true, 7, 9 - rnd((ph - 6) * 0.5))
                P.hasDig = true; P.digIdx = 5; P.digLift = 5; P.digUp = true
            }
            P.hdx = -1
        } else if (act == A_SWAP) {
            val d = SPOT_X[e.spot]
            if (ph < 1) {
                P.hasRec = true; P.recX = P.cx + 6; P.recY = ty + NH + 1; P.recLab = e.lab
                hand(false, P.cx + 4, P.recY)
            } else if (ph < 2) {
                P.hasRec = true; P.recX = d + 6; P.recY = 10; P.recLab = e.lab
                hand(false, d + 4, 10)
            } else if (ph < 3) {
                P.flashDeck = e.spot
                hand(false, d + 3, 11)
            } else hand(false, P.shRx + 1, max(0, ty - 1))
            if (ph >= 2.5) lab[e.deck] = e.lab
        } else if (act == A_GAG) {
            if (e.gag == G_JIGGLE) {
                if (ph > 0.5 && ph < 7) { P.hdy = q % 2; P.hdx = if (half % 2 != 0) 1 else -1 }
                hand(true, P.shLx - 1, P.shLy + 1)
                hand(false, P.shRx + 1, P.shRy + 1)
            } else if (e.gag == G_BUBBLE) {
                val bx = x0 + 11
                val by = ty + 1 - floor(ph * 0.4).toInt()
                if (ph > 1 && ph < 5.5) P.hdx = 1
                if (ph >= 1 && ph < 2.5) P.addFront(bx, by, 'W'.code)
                else if (ph >= 2.5 && ph < 4.5) {
                    for (i in 0..1) for (j in 0..1) P.addFront(bx + i, by - 1 + j, 'W'.code)
                } else if (ph >= 4.5 && ph < 6) {
                    for (i in -1..1) for (j in -1..1) if (i != 0 || j != 0) P.addFront(bx + i, by - 1 + j, if (i == -1 && j == -1) 'B'.code else 'W'.code)
                } else if (ph >= 6 && ph < 6.6) {
                    val o = floor((ph - 6) * 5).toInt() + 2
                    P.addFront(bx - o, by - 1, 'W'.code); P.addFront(bx + o, by - 1, 'W'.code)
                    P.addFront(bx, by - 1 - o, 'W'.code); P.addFront(bx, by - 1 + o, 'W'.code)
                }
            } else {
                P.blink = (ph > 1.5 && ph < 3.5) || (ph > 5 && ph < 6.5)
            }
        }
        if (!P.hasL) { P.hasL = true; P.lx = P.shLx; P.ly = P.shLy + 2; P.idleL = true }
        if (!P.hasR) { P.hasR = true; P.rx = P.shRx; P.ry = P.shRy + 2; P.idleR = true }
        return e
    }

    /** 止まっているとき：その場でゆっくりまばたき・きょろきょろするだけ */
    private fun idlePose() {
        val P = p
        P.reset()
        P.cx = lastCx
        P.x0 = P.cx - 4; P.ty = 12 - CH_H
        P.shLx = P.x0; P.shLy = P.ty + 5; P.shRx = P.x0 + 8; P.shRy = P.ty + 5
        P.hdx = intArrayOf(0, -1, 0, 1)[floor(idleT / 1.8).toInt() and 3]
        P.hdy = 0
        P.hasL = true; P.lx = P.shLx; P.ly = P.shLy + 2; P.idleL = true
        P.hasR = true; P.rx = P.shRx; P.ry = P.shRy + 2; P.idleR = true
    }

    // ---- 層 ----
    private fun beamLayer(beat: Double) {
        val u = (beat + beamOff) % tb
        val len = 28.0
        if (u >= len) return
        val it = sin(Math.PI * u / len)
        if (it < 0.12) return
        val sx = 32 + 22 * sin(beat * 0.045 + sd)
        val tilt = 0.55 * sin(beat * 0.07 + sd * 2)
        for (y in 0..13) {
            val c = sx + tilt * y
            val hw = 1 + y * 0.3
            var x = ceil(c - hw).toInt()
            val xe = floor(c + hw).toInt()
            while (x <= xe) {
                val on = if (it > 0.55) ((x + y) and 1) == 0 else ((x and 1) == 0 && (y and 1) == 0)
                if (on) set(x, y, 'p')
                x++
            }
        }
        set(rnd(sx), 0, 'W')
    }

    private fun smokeLayer(beat: Double) {
        val u = ((beat + smokeOff) % tc) / tc
        if (u > 0.65) return
        val e = sin(Math.PI * u / 0.65)
        val n = rnd(e * 20)
        for (k in 0 until n) {
            val sp = 0.12 + 0.25 * djHash(k * 7.7 + sd)
            val x = (((djHash(k + sd) * 64 + beat * sp) % 64) + 64) % 64
            val y = 22 - floor(djHash(k * 3.3 + sd) * 5).toInt() + (if (sin(beat * 0.3 + k) > 0.8) -1 else 0)
            val xi = floor(x).toInt()
            if (((xi + y) and 1) == 0) set(xi, y, 'm')
        }
    }

    /** AI の反応（! → えらの広がり / ゆっくりうなずき + きらめき / 首かしげ）。姿勢を上書きし、前面の点を足す */
    private fun reaction() {
        val P = p
        if (rxKind == 0) return
        val t = rxT
        when (rxKind) {
            1 -> {
                if (t < 1.5) {
                    P.hdy = 0
                    val hy = P.ty
                    val top = max(0, hy - 4)
                    val x = P.x0 + P.hdx + 4
                    P.addFront(x, top, 'A'.code); P.addFront(x, top + 1, 'A'.code)
                    if (top + 3 < hy) P.addFront(x, top + 3, 'A'.code)
                } else if (t < 5.5) P.flare = true
            }
            2 -> if (t < 4.0) {
                P.hdy = if ((t % 2.0) < 1.0) 1 else 0
                if (t > 0.5 && t < 3.5) {
                    val sx = P.x0 + P.hdx + 12
                    val sy = P.ty + P.hdy
                    P.addFront(sx, sy, 'W'.code)
                    if (floor(t * 3).toInt() % 2 == 0) {
                        P.addFront(sx - 1, sy, 'A'.code); P.addFront(sx + 1, sy, 'A'.code)
                        P.addFront(sx, sy - 1, 'A'.code); P.addFront(sx, sy + 1, 'A'.code)
                    }
                }
            }
            3 -> if (t < 3.5) {
                P.hdx = if (t < 2.5) 1 else 0
                P.hdy = 1
                P.tilt = if (t < 2.5) 1 else 0
            }
        }
    }

    private fun drawChar(beat: Double, live: Boolean) {
        val P = p
        val x0 = P.x0
        val ty = P.ty
        val half = if (live) floor(beat * 2).toInt() else floor(idleT * 1.2).toInt()
        spr(LEGS[P.legs], x0, ty + NH + NB)
        spr(BODY, x0, ty + NH)
        // しっぽ
        val tr = ty + NH + NB - 1
        val tx = x0 + 9
        val w = half % 2
        set(tx - 1, tr, 'F'); set(tx, tr, 'F'); set(tx + 1, tr + w, 'F'); set(tx + 2, tr + w, 'F')
        set(tx + 3, tr + w - 1, 'S'); set(tx + 3, tr + w, 'S'); set(tx + 3, tr + w + 1, 'S')
        val hx = x0 + P.hdx
        val hy = ty + P.hdy
        spr(HEAD, hx, hy)
        // 外鰓（拍の頭でぱっと広がる。反応 1 の間はずっと広がる）
        val bf2 = if (live) beat - floor(beat) else 0.99
        val kick = bf2 < 0.28
        for (si in 0..1) {
            val sd = si * 2 - 1
            val bx = if (sd < 0) hx - 1 else hx + 9
            val tl = P.tilt * (if (sd > 0) 1 else -1)
            for (k in 0..2) {
                val y = hy + 1 + k + tl
                val l = if (kick || P.flare) 2 else 1 + ((half + k + (if (sd > 0) 1 else 0)) % 2)
                set(bx, y, 'Y')
                if (l >= 2) set(bx + sd, y + (k - 1), 'Y')
                if (l >= 2 && (kick || P.flare)) set(bx + 2 * sd, y + (k - 1) * 2, 'S')
            }
        }
        val blink = P.blink || (if (live) ((half + seed) % 23) == 0 else (idleT % 4.0) < 0.15)
        if (blink) {
            set(hx + EYES[0], hy + EYES[1], 'F'); set(hx + EYES[2], hy + EYES[3], 'F')
        }
    }

    private fun booth(beat: Double, live: Boolean) {
        val P = p
        val acc = 'A'
        val bf = if (live) beat - floor(beat) else 0.99
        val q = floor(beat * 4).toInt()
        // crate
        for (x in 1..9) { set(x, 13, 'G'); set(x, 20, 'G') }
        for (y in 13..20) { set(1, y, 'G'); set(9, y, 'G') }
        for (y in 14..19) for (x in 2..8) set(x, y, 'K')
        for (x in 2..8) set(x, 17, 'G')
        val spine = "WGAWGPW"
        val hts = intArrayOf(2, 1, 2, 2, 1, 2, 1)
        for (k in 0 until 7) {
            var h = hts[k]
            if (P.hasDig && P.digIdx - 2 == k) h += P.digLift
            if (P.hasDig && P.digUp && k == 3) h = 0
            for (j in 1..h) set(2 + k, 13 - j, spine[k])
        }
        if (P.hasDig && P.digUp) set(5, 13, 'K')
        // table
        for (x in 12..62) { set(x, 15, 'G'); set(x, 16, 'G') }
        for (x in 13..61) { set(x, 17, 'G'); set(x, 20, 'G') }
        for (y in 17..20) {
            set(13, y, 'G'); set(61, y, 'G')
            for (x in 14..60) set(x, y, if (y == 17 || y == 20) 'G' else 'K')
        }
        set(13, 21, 'G'); set(13, 22, 'G'); set(61, 21, 'G'); set(61, 22, 'G')
        var x = 0
        while (x < DW) { set(x, 23, 'G'); x += 2 }
        // LED strip（拍の頭で光る。止まっているときは暗いまま）
        val kick = live && bf < 0.28
        for (xx in 15..59) {
            if (kick) { if (xx % 2 == 0) set(xx, 19, acc) } else if (xx % 4 == 0) set(xx, 19, 'G')
        }
        // decks
        for (di in 0..1) {
            val d = if (di == 0) 21 else 43
            val spot = if (di == 0) S_L else S_R
            val spinning = beat * 0.5155
            var ang = spinning * 2 * Math.PI * 0.5
            if (P.scratchDeck == spot) ang += P.scratchOff * 1.5
            for (i in -3..3) { set(d + i, 12, 'G'); set(d + i, 14, 'G') }
            set(d - 5, 13, 'G'); set(d + 5, 13, 'G')
            for (i in -4..4) set(d + i, 13, 'K')
            val lb = lab[di]
            set(d - 1, 13, lb); set(d, 13, lb); set(d + 1, 13, lb)
            val gx = d + rnd(4 * cos(ang))
            val gy = 13 + rnd(1.2 * sin(ang))
            set(gx, gy, 'W')
            set(d + rnd(3 * cos(ang + 3.1)), 13, 'G')
            if (P.flashDeck == spot && bf < 0.5) for (i in -4..4) set(d + i, 13, 'W')
            set(d + 6, 13, 'G'); set(d + 6, 14, 'G')
            var cap = 14
            if (P.pitchDeck == spot) cap = 13 + P.pitchV
            set(d + 6, cap, 'W')
        }
        // mixer
        for (y in 11..14) for (xx in 29..35) set(xx, y, 'G')
        set(30, 11, if (P.knob == 0) (if (bf < 0.5) 'A' else 'W') else 'W')
        set(34, 11, if (P.knob == 1) (if (bf < 0.5) 'A' else 'W') else 'W')
        set(30, 12, if (kick) acc else 'K')
        set(32, 12, if (bf >= 0.5 && bf < 0.78) 'W' else 'K')
        set(34, 12, if (P.cue) 'A' else (if (floor(beat).toInt() % 4 == 0 && bf < 0.5 && live) acc else 'K'))
        set(31, 13, 'K'); set(31, 14, 'K'); set(33, 13, 'K'); set(33, 14, 'K')
        val c1 = if (P.fader >= 0) P.fader else (q shr 3) % 2
        val c2 = if (P.fader >= 0) 1 - P.fader else 1
        set(31, 13 + c1, 'W'); set(33, 13 + c2, 'W')
        // laptop
        for (xx in 55..61) { set(xx, 8, 'G'); set(xx, 12, 'G') }
        for (y in 8..12) { set(55, y, 'G'); set(61, y, 'G') }
        for (y in 9..11) for (xx in 56..60) set(xx, y, 'm')
        for (i in 0 until 5) {
            val h = if (live) 1 + floor(djHash(i * 3.1 + floor(beat * 2) + sd) * 3).toInt() else 1
            for (j in 0 until h) set(56 + i, 11 - j, 'M')
        }
        for (xx in 55..61) set(xx, 13, 'G')
        for (xx in 54..62) set(xx, 14, 'G')
        set(56, 13, 'K'); set(58, 13, 'K'); set(60, 13, 'K')
    }

    private fun frontLayer() {
        val P = p
        line(P.shLx, P.shLy, P.lx, P.ly, 'F'.code); set(P.lx, P.ly, 'F')
        line(P.shRx, P.shRy, P.rx, P.ry, 'F'.code); set(P.rx, P.ry, 'F')
        if (P.hasRec) {
            val rx = P.recX
            val ry = P.recY
            for (j in 0..2) for (i in 0..2) if (i != 1 || j != 1) set(rx - 1 + i, ry - 1 + j, 'G')
            set(rx, ry, if (P.recLab != 0) P.recLab else 'W'.code)
        }
        for (i in 0 until P.nFront) set(P.front[i * 3], P.front[i * 3 + 1], P.front[i * 3 + 2])
    }

    fun render(playing: Boolean) {
        java.util.Arrays.fill(fb, 0)
        val bt = beat
        if (playing) {
            beamLayer(bt)
            pose(bt)
        } else idlePose()
        reaction()
        drawChar(bt, playing)
        booth(bt, playing)
        frontLayer()
        if (playing) smokeLayer(bt)
    }
}

/** もちウパ DJ のブース（64×24 の格子を最近傍の整数倍で拡大し、黒地の中央に置く） */
@Composable
fun DjCharacter(
    beatPhase: Float, bar: Int, bpm: Int, playing: Boolean, modifier: Modifier = Modifier,
    aiEvent: Int = 0, aiEventBar: Int = -1,
) {
    val scene = remember { MochiScene((System.nanoTime() and 0x3FF).toInt()) }
    val tick = remember { mutableLongStateOf(0L) }
    val phaseS = rememberUpdatedState(beatPhase)
    val barS = rememberUpdatedState(bar)
    val bpmS = rememberUpdatedState(bpm)
    val playS = rememberUpdatedState(playing)
    val aiS = rememberUpdatedState(aiEvent)
    val aiBarS = rememberUpdatedState(aiEventBar)
    LaunchedEffect(scene) {
        var last = 0L
        while (true) {
            androidx.compose.runtime.withFrameNanos { now ->
                val dt = if (last == 0L) 0.0 else ((now - last) / 1e9).coerceIn(0.0, 0.1)
                last = now
                scene.advance(dt, bpmS.value, playS.value, phaseS.value, aiS.value, aiBarS.value)
                tick.longValue = now
            }
        }
    }
    Canvas(modifier.background(Color.Black)) {
        tick.longValue // フレームごとに描き直す（再コンポーズはしない）
        val playingNow = playS.value
        scene.render(playingNow)
        // 枠いっぱいより小さめのドット（枠の 6 割ほど）で、まわりは黒く空ける
        val cell = (minOf(size.width / DW, size.height / DH) * 0.6f).toInt().coerceAtLeast(1)
        val ox = ((size.width - cell * DW) / 2f).toInt().toFloat()
        val oy = ((size.height - cell * DH) / 2f).toInt().toFloat()
        val fb = scene.fb
        for (y in 0 until DH) {
            var x = 0
            while (x < DW) {
                val c = fb[y * DW + x]
                if (c == 0 || c == 'K'.code) { x++; continue }
                var e = x + 1
                while (e < DW && fb[y * DW + e] == c) e++
                drawRect(DJ_PAL[c], Offset(ox + x * cell, oy + y * cell), Size((e - x) * cell.toFloat(), cell.toFloat()))
                x = e
            }
        }
    }
}
