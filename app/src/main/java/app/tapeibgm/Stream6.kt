package app.tapeibgm

import app.tapeibgm.Theory.ResolvedProg
import kotlin.math.abs
import kotlin.random.Random

/**
 * v6：場面（Scene6）をつないで鳴らす。場面ごとに音の質感・空間・ドラムのキット・アレンジの層の出入りが変わり、
 * 場面のあいだは 7 種類のつなぎ（DJミックス・ドラムつなぎ・パッドのつなぎ・フィルターつなぎ・エコーアウト・倍テン半テン・ピボットコード）で移る。
 * v1〜v5 の音づくりには手をつけず、この新しい経路だけで鳴らす。
 */

private fun lin(x: Float, a: Float, b: Float): Float {
    val t = (x - a) / (b - a)
    return if (t < 0f) 0f else if (t > 1f) 1f else t
}

private fun smooth(t: Float): Float {
    val x = if (t < 0f) 0f else if (t > 1f) 1f else t
    return x * x * (3f - 2f * x)
}

/** 小節ごとのマスターの目標値（実際の値は 1 ブロックごとにここへ近づく） */
class Fx6 {
    var cut = 12000f
    var hp = 20f
    var air = 0f
    var tilt = 0f
    var wow = 0f
    var sat = 0f
    var crk = 0f
    var crush = 0f
    var rev = 0.2f
    var room = 0.8f
    var damp = 0.3f
    var dly = 0.1f
    var dlyFb = 0.3f
    var dlyT = 0.3f
    var dlyDamp = 0.4f
    var send = 1f
    var cho = 0.2f
    var width = 1.1f
    var sc = 0f

    fun blend(a: Tone6, b: Tone6, w: Float, bpm: Double) {
        fun m(x: Float, y: Float): Float = x + (y - x) * w
        cut = m(a.cut, b.cut)
        air = m(a.air, b.air)
        tilt = m(a.tilt, b.tilt)
        wow = m(a.wow, b.wow)
        sat = m(a.sat, b.sat)
        crk = m(a.crk, b.crk)
        crush = if ((if (w < 0.5f) a.crush else b.crush)) 1f else 0f
        rev = m(a.rev, b.rev)
        room = m(a.room, b.room)
        damp = m(a.damp, b.damp)
        dly = m(a.dly, b.dly)
        dlyFb = m(a.dlyFb, b.dlyFb)
        dlyDamp = m(a.dlyDamp, b.dlyDamp)
        dlyT = (m(a.dlyBeats, b.dlyBeats) * 60.0 / bpm).toFloat()
        cho = m(a.cho, b.cho)
        width = m(a.width, b.width)
        sc = m(a.sc, b.sc)
    }
}

/** 拍に合わせて、テンポが変わってもなめらかに追いかけるピンポンディレイ（ダブ向けに、返りを暗くできる） */
class Delay6 {
    private val size = 3 * 44100
    private val bl = FloatArray(size)
    private val br = FloatArray(size)
    private var w = 0
    private var cur = 0.3f * Dsp.SR
    var target = 0.3f * Dsp.SR
    var fb = 0.3f
    var damp = 0.4f
    private var lpL = 0f
    private var lpR = 0f
    var outL = 0f
    var outR = 0f

    fun process(inp: Float) {
        cur += (target - cur) * 0.0003f
        var pos = w.toFloat() - cur
        if (pos < 0f) pos += size.toFloat()
        val i0 = pos.toInt()
        val fr = pos - i0.toFloat()
        val a = if (i0 >= size) i0 - size else i0
        val b = if (a + 1 >= size) 0 else a + 1
        val oL = bl[a] + (bl[b] - bl[a]) * fr
        val oR = br[a] + (br[b] - br[a]) * fr
        lpL += (oL - lpL) * damp
        lpR += (oR - lpR) * damp
        bl[w] = inp + fb * lpR
        br[w] = fb * lpL
        w++
        if (w >= size) w = 0
        outL = oL
        outR = oR
    }

    fun setTime(samples: Float) {
        target = if (samples < 400f) 400f else if (samples > (size - 4).toFloat()) (size - 4).toFloat() else samples
    }
}

/** 鳴らしている場面 1 つぶんの、毎回は作り直さない情報と、声部連結の記憶 */
class SceneRun6(val sc: Scene6, trIn: Trans6?, val trOut: Trans6, seed: Long) {
    val rp: ResolvedProg = Theory.resolve(sc.prog, sc.tonic, 16)
    val ui: List<ChordUi>
    val line: String
    val dp: DrumPat
    val arr: Arr6
    val bank: Int = (sc.idx % 2) * 4
    var prevKeys = IntArray(0)
    var prevPad = IntArray(0)

    init {
        val flats = Theory.useFlats(sc.tonic, sc.prog.minor)
        ui = rp.slots.map { ChordUi(it.chord.symbol(flats), it.degree, it.func, it.nuance, it.bar) }
        line = chordLine(ui)
        dp = Styles.makeDrums(sc.g.style, sc.sel, if (sc.drums >= 2) 2 else 1, Random(sc.sel[Dr.SNARE].toLong() * 7919L + 13L), 16)
        arr = Plan6.buildArr(sc, trOut, trIn, Random(StreamGen.mix(seed xor 0xA77L, sc.idx)))
    }
}

/** 小節ごとの特別な指定（つなぎのとき） */
class Ctl6 {
    var echo = false
    var pivot: Theory.Chord? = null
    var wash: Theory.Chord? = null
    var washG = 0f

    fun reset() {
        echo = false
        pivot = null
        wash = null
        washG = 0f
    }
}

/** フレーズ（8 小節）ごとの目盛り：1/f のゆらぎと、A / A' / B の段階など */
private class Ph6(
    val lvl: Int, val hr: Int, val cc: Int, val pedal: Int, val slash: Boolean, val turn: Int,
    val cx: Float, val en: Float, val act: Float, val last: Boolean
)

/** 鳴らす予定の小節の記録（画面表示とマスターの目標値） */
private class BarRec6(
    var t: Int, val run: SceneRun6, val barIn: Int, val barSamples: Double, val fx: Fx6,
    val trLabel: String, val barsLeft: Int, val bpm: Int
)

/** 画面に出す「いまの状態」 */
fun nowPlaying6(
    seed: Long, mask: Long, run: SceneRun6, barIn: Int, stepPos: Float, playing: Boolean, bands: FloatArray,
    bpm: Int, trLabel: String, barsLeft: Int
): NowPlaying {
    val sc = run.sc
    val rp = run.rp
    val loopBar = barIn % rp.bars
    var idx = 0
    var frac = 0f
    for (s in rp.byBar[loopBar]) {
        if (stepPos >= s.startStep) {
            idx = s.index
            var f = (stepPos - s.startStep) / s.lenSteps
            if (f < 0f) f = 0f
            if (f > 1f) f = 1f
            frac = f
        }
    }
    val slot = rp.slots[idx]
    val flats = Theory.useFlats(sc.tonic, sc.prog.minor)
    val t = Theory.noteName(sc.tonic, flats)
    val key = if (sc.prog.minor) t + "m" else t
    return NowPlaying(
        playing = playing,
        title = "${sc.label} · $key",
        seed = seed,
        ver = 6,
        seg = sc.idx,
        mask = mask,
        drumsOnly = false,
        genre = sc.g.ja,
        keyName = key,
        bpm = bpm,
        timeSig = "4/4",
        sectionName = "",
        progName = sc.label,
        progAlt = "${Plan6.MODE_JA[sc.mode]} · ${sc.g.ja}",
        progDesc = "",
        progLine = run.line,
        songs = emptyList(),
        uses = "",
        generated = true,
        chords = run.ui,
        chordIndex = idx,
        chordFrac = frac,
        bassPc = slot.chord.bassPc(),
        tonesPc = slot.chord.pcs(),
        flats = flats,
        progress = 0f,
        stream = true,
        barsLeft = barsLeft,
        morph = trLabel,
        spectrum = bands
    )
}

object Stream6 {
    /** 再生前の表示用（場面 seg の頭） */
    fun preview(seed: Long, seg: Int, mask: Long): NowPlaying {
        val seq = Seq6(seed, mask)
        val run = SceneRun6(seq.scene(seg), if (seg > 0) seq.trans(seg - 1) else null, seq.trans(seg), seed)
        val sc = run.sc
        return nowPlaying6(seed, mask, run, 0, 0f, false, FloatArray(24), sc.bpm, "", sc.bars - run.trOut.core - 1)
    }
}

/** v6 の小節ごとの演奏データ（場面・小節・seed だけで決まる） */
class Stream6Gen(private val seed: Long) {
    private fun fit(s: String, n: Int): String = if (s.length >= n) s.substring(0, n) else s.padEnd(n, '.')

    private fun tmAt(rng: Random, start: Int, ss: Double, swing: Float, step: Int, jitMs: Float): Int {
        var t: Double = start + step * ss
        if (step % 2 == 1) t += swing * ss
        t += ((rng.nextFloat() * 2f - 1f) * jitMs * 44.1f).toDouble()
        return if (t < 0.0) 0 else t.toInt()
    }

    private fun drumPan(inst: Int, step: Int): Float = when (inst) {
        Dr.HAT -> if (step % 4 < 2) -0.2f else 0.2f
        Dr.OHAT -> 0.25f
        Dr.SHAKER -> 0.35f
        Dr.RIM -> -0.15f
        Dr.BRUSH -> if (step % 4 < 2) -0.2f else 0.2f
        else -> 0f
    }

    /** ジャンルごとの微小なタイミングのずれ（ミリ秒。正なら遅れる） */
    private fun micro(sid: String, inst: Int): Float = when (sid) {
        "lofi" -> when (inst) {
            Dr.SNARE, Dr.CLAP -> 16f
            Dr.KICK -> -2f
            Dr.HAT -> 4f
            else -> 6f
        }
        "neosoul" -> when (inst) {
            Dr.SNARE, Dr.CLAP -> 11f
            Dr.KICK -> -5f
            Dr.HAT -> 3f
            else -> 4f
        }
        "nujazz" -> when (inst) {
            Dr.SNARE, Dr.RIM -> 8f
            Dr.BRUSH -> 5f
            Dr.KICK -> -3f
            else -> 3f
        }
        "downtempo" -> when (inst) {
            Dr.SNARE, Dr.CLAP -> 9f
            Dr.HAT -> 2f
            else -> 0f
        }
        "broken" -> when (inst) {
            Dr.SNARE -> 6f
            Dr.KICK -> -3f
            else -> 0f
        }
        "citypop" -> when (inst) {
            Dr.SNARE, Dr.CLAP -> 3f
            Dr.HAT -> -1f
            else -> 0f
        }
        "bossa" -> when (inst) {
            Dr.RIM -> 4f
            Dr.SHAKER -> 3f
            else -> 1f
        }
        "house", "balearic" -> when (inst) {
            Dr.HAT, Dr.OHAT, Dr.SHAKER -> -5f
            Dr.CLAP -> 2f
            else -> 0f
        }
        "dubtechno" -> when (inst) {
            Dr.HAT, Dr.OHAT -> -4f
            else -> 0f
        }
        "futuregarage" -> when (inst) {
            Dr.SNARE, Dr.CLAP -> 4f
            Dr.HAT -> -2f
            else -> 0f
        }
        else -> 0f
    }

    private fun lockKick(sid: String): Boolean = sid != "ambient" && sid != "chillwave" && sid != "bossa" && sid != "nujazz"

    private val HAT_ACC = floatArrayOf(1f, 0.72f, 0.88f, 0.72f)
    private val FORMS = arrayOf(intArrayOf(0, 0), intArrayOf(0, 1), intArrayOf(0, 2), intArrayOf(1, 0))

    private fun phraseOf(sc: Scene6, lb: Int): Ph6 {
        val ph = lb / 8
        val t = sc.idx * 64 + ph
        val en = Plan5.pink(seed, 10, t)
        val act = Plan5.pink(seed, 11, t)
        val cxp = Plan5.pink(seed, 12, t)
        val hrp = Plan5.pink(seed, 13, t)
        val rnd = Random(StreamGen.mix(seed xor 0x6B6BL, sc.idx * 1000 + ph))
        val pf = rnd.nextInt(4)
        val lvl = FORMS[pf][(lb % 8) / 4]
        var cc = (ph + rnd.nextInt(2)) % 3
        if (sc.mode == 3 && cc == 0) cc = 1
        val pedal = if (rnd.nextFloat() < 0.18f) (if (rnd.nextBoolean()) 0 else 7) else -1
        val slash = rnd.nextFloat() < 0.3f
        val turn = if (rnd.nextFloat() < 0.75f) 1 + rnd.nextInt(3) else 0
        val hr = if (hrp < 0.28f) 1 else if (hrp > 0.74f) 2 else 0
        val cx = 0.7f * cxp + 0.3f * en
        return Ph6(lvl, hr, cc, pedal, slash, turn, cx, en, act, lb % 8 == 7)
    }

    /** 和音の並べ方。音域は lo 以上・上の音 hi 以下（G2〜C5）に収め、いちばん上の音がなるべく動かないようにする */
    private fun softVoice(pcs: IntArray, prev: IntArray, lo: Int, hi: Int, maxN: Int): IntArray {
        val p = if (pcs.size > maxN) pcs.copyOf(maxN) else pcs
        val n = p.size
        if (n == 0) return IntArray(0)
        val prevTop = if (prev.isEmpty()) -1 else prev[prev.size - 1]
        var best: IntArray? = null
        var bestCost = Float.MAX_VALUE
        for (rot in 0 until n) {
            for (shift in -1..1) {
                val arr = IntArray(n)
                var cur = lo + (((p[rot] - lo) % 12) + 12) % 12 + 12 * shift
                arr[0] = cur
                for (j in 1 until n) {
                    var m = cur + 1
                    while (m % 12 != p[(rot + j) % n]) m++
                    arr[j] = m
                    cur = m
                }
                if (arr[0] < lo || arr[n - 1] > hi) continue
                var cost = 0f
                val top = arr[n - 1]
                if (prevTop >= 0) {
                    val d = abs(top - prevTop)
                    cost += d * 4f + (if (d > 2) 8f else 0f)
                    val k = if (prev.size < n) prev.size else n
                    for (j in 0 until k) cost += abs(arr[j] - prev[j]).toFloat()
                    for (x in arr) for (y in prev) if (x == y) cost -= 1.5f
                } else {
                    cost += abs(top - (hi - 4)).toFloat()
                }
                for (j in 0 until n - 1) {
                    val gap = arr[j + 1] - arr[j]
                    if (gap == 1) cost += 5f else if (gap == 2) cost += 1.5f
                    if (arr[j] < 55 && gap < 4) cost += 6f
                }
                if (cost < bestCost) {
                    bestCost = cost
                    best = arr
                }
            }
        }
        if (best != null) return best
        val arr = IntArray(n)
        for (j in 0 until n) {
            var m = lo + (((p[j] - lo) % 12) + 12) % 12
            while (m > hi) m -= 12
            arr[j] = m
        }
        arr.sort()
        return arr
    }

    private fun bassMidi(root: Int): Int = 28 + (((root - 28) % 12) + 12) % 12

    private fun mkSlot(c: Theory.Chord, start: Int, len: Int, index: Int, bar: Int): Theory.ChordSlot =
        Theory.ChordSlot(c, "", bar, start, len, "", "", index)

    private fun upgrade(q: String, cc: Int): String = when (cc) {
        1 -> when (q) {
            "m7" -> "m9"
            "M7" -> "M9"
            "7" -> "9"
            "" -> "add9"
            "6" -> "69"
            "m" -> "m7"
            else -> q
        }
        2 -> when (q) {
            "m7", "m9" -> "m11"
            "M7", "M9" -> "69"
            "7", "9" -> "13"
            "" -> "add9"
            "m" -> "m9"
            else -> q
        }
        else -> q
    }

    /** コードの並び：和声のリズム・色づけ・ペダル・分数コード・フレーズの終わりのつなぎ。ピボットの指定があれば 1 つのコードで置き換える */
    private fun slots6(run: SceneRun6, lb: Int, p: Ph6, ctl: Ctl6): ArrayList<Theory.ChordSlot> {
        val rp = run.rp
        val sc = run.sc
        val out = ArrayList<Theory.ChordSlot>(3)
        val b = lb % rp.bars
        val pv = ctl.pivot
        if (pv != null) {
            out.add(mkSlot(pv, 0, 16, rp.byBar[b][0].index, b))
            return out
        }
        val base = rp.byBar[b]
        if (p.hr == 1 && rp.bars >= 2) {
            val c0 = rp.byBar[b - (b % 2)][0]
            out.add(mkSlot(c0.chord, 0, 16, c0.index, b))
        } else if (p.hr == 2 && base.size == 1 && rp.bars >= 2) {
            val c0 = base[0]
            val nx = rp.byBar[(b + 1) % rp.bars][0]
            if (nx.chord.root != c0.chord.root || nx.chord.qual != c0.chord.qual) {
                out.add(mkSlot(c0.chord, 0, 8, c0.index, b))
                out.add(mkSlot(nx.chord, 8, 8, nx.index, b))
            } else {
                out.add(mkSlot(c0.chord, 0, 16, c0.index, b))
            }
        } else {
            for (x in base) out.add(mkSlot(x.chord, x.startStep, x.lenSteps, x.index, b))
        }
        var turned = -1
        if (p.last && p.turn > 0) {
            val li = out.size - 1
            val ls = out[li]
            if (ls.lenSteps >= 8) {
                val tg = rp.slots[0].chord
                val tr = tg.root
                val tc = when (p.turn) {
                    1 -> Theory.Chord((tr + 7) % 12, "7")
                    2 -> Theory.Chord((tr + 1) % 12, "7")
                    else -> Theory.Chord((tr + 1) % 12, if (tg.qual.startsWith("m") && !tg.qual.startsWith("M")) "m7" else "M7")
                }
                if (tc.root != ls.chord.root) {
                    val half = ls.lenSteps / 2
                    out[li] = mkSlot(ls.chord, ls.startStep, half, ls.index, b)
                    out.add(mkSlot(tc, ls.startStep + half, ls.lenSteps - half, ls.index, b))
                    turned = li + 1
                }
            }
        }
        val cc = if (p.lvl >= 1 && p.cc < 2) p.cc + 1 else p.cc
        for (i in out.indices) {
            val sl = out[i]
            val c = sl.chord
            val q = if (sc.mode == 2 && c.root == sc.tonic && c.qual == "M7" && cc >= 1) "M7#11" else upgrade(c.qual, cc)
            var bass = c.bass
            if (p.pedal >= 0 && p.lvl >= 1 && i != turned) {
                bass = (sc.tonic + p.pedal) % 12
            } else if (p.slash && p.lvl >= 1 && i == 0 && lb % 2 == 1 && bass < 0) {
                val iv = Theory.intervals(q)
                bass = (c.root + iv[1]) % 12
            }
            if (bass == c.root) bass = -1
            if (q != c.qual || bass != c.bass) out[i] = mkSlot(Theory.Chord(c.root, q, bass), sl.startStep, sl.lenSteps, sl.index, sl.bar)
        }
        return out
    }

    // ---------------- ドラム ----------------

    /** ドラム：キック・スネア・クラップ・リムの層 gK と、ハット・オープンハット・シェイカー・ブラシの層 gH を別々に出入りさせる */
    fun genDrums(
        run: SceneRun6, lb: Int, gK: Float, gH: Float, start: Int, ss: Double, swing: Float, out: ArrayList<Evt>
    ) {
        val sc = run.sc
        val rng = Random(StreamGen.mix(seed xor (sc.idx.toLong() shl 24) xor 0x1D2C3L, lb))
        val p = phraseOf(sc, lb)
        genDrums(run, lb, p, gK, gH, start, ss, swing, out, rng)
    }

    private fun genDrums(
        run: SceneRun6, lb: Int, p: Ph6, gK: Float, gH: Float, start: Int, ss: Double, swing: Float, out: ArrayList<Evt>, rng: Random
    ) {
        val sc = run.sc
        val dp = run.dp
        val tone = sc.tone
        val sid = sc.g.style.id
        val lv = (0.5f + 0.26f * (0.5f * p.en + 0.5f * p.act)) * (if (sc.drums == 1) 0.85f else 1f)
        val hasKick = dp.vel[Dr.KICK][0] > 0f
        val dropHat = if (rng.nextFloat() < 0.15f) 2 * rng.nextInt(8) else -1
        val kitBank = run.bank + 3
        for (inst in 0 until Dr.COUNT) {
            val core = inst == Dr.KICK || inst == Dr.SNARE || inst == Dr.CLAP || inst == Dr.RIM
            val gl = if (core) gK else gH
            if (gl < 0.04f) continue
            val arr = dp.vel[inst]
            val sc0 = when (inst) {
                Dr.HAT -> tone.hatG
                Dr.OHAT -> tone.hatG * 1.05f
                Dr.SHAKER -> tone.hatG * 1.1f
                Dr.BRUSH -> 0.55f
                Dr.RIM -> 0.6f
                Dr.SNARE, Dr.CLAP -> 0.72f
                else -> 0.85f
            }
            val off = (micro(sid, inst) * 44.1f).toInt()
            for (s in 0 until 16) {
                var x = arr[s]
                if (p.lvl == 1) {
                    if (inst == Dr.KICK && s == 10 && x <= 0f && hasKick) x = 0.5f
                    if (inst == Dr.HAT && s == 14) x = 0f
                } else if (p.lvl == 2) {
                    if (inst == Dr.OHAT && s == 14 && x <= 0f) x = 0.5f
                    if (inst == Dr.HAT && s == 6) x = 0f
                }
                if (p.last) {
                    if (inst == Dr.KICK && s == 14 && x <= 0f && hasKick) x = 0.5f
                    if (inst == Dr.RIM && s == 15 && x <= 0f) x = 0.35f
                }
                if (x <= 0f) continue
                if (inst == Dr.HAT) {
                    if (s == dropHat) continue
                    if (p.act < 0.3f && s % 4 != 0) continue
                    x *= HAT_ACC[(s / 2) % 4]
                    if (s % 2 == 1) {
                        if (p.act < 0.55f) continue
                        x *= 0.6f
                    }
                }
                val vel = x * lv * sc0 * gl * (0.9f + 0.2f * rng.nextFloat()) * sc.g.style.drumGain
                val jit = if (x < 0.5f) 7f else 3f
                var t = tmAt(rng, start, ss, swing, s, jit) + off
                if (t < 0) t = 0
                out.add(Evt(t, 0, inst, kitBank, vel, 0, drumPan(inst, s)))
            }
        }
    }

    // ---------------- ハーモニー側（ベース・コード・パッド・質感） ----------------

    private val KEYMIN = 3

    private fun genHarm(
        run: SceneRun6, lb: Int, p: Ph6, gB: Float, gC: Float, gP: Float, gT: Float, start: Int, ss: Double, swing: Float,
        out: ArrayList<Evt>, rng: Random, ctl: Ctl6
    ) {
        val sc = run.sc
        val st = sc.g.style
        val dp = run.dp
        val slots = slots6(run, lb, p, ctl)
        val all = run.rp.slots
        val bp = BassPats.pats[sc.bassKind]
        val pat1 = bp[sc.sel[Dr.KICK] % bp.size]
        val pat2 = bp[sc.sel[Dr.SNARE] % bp.size]
        val bassPat = if (p.lvl == 2 || p.last || (p.lvl == 1 && lb % 2 == 1)) pat2 else pat1
        val kickLock = if (lockKick(st.id) && sc.drums > 0) dp.vel[Dr.KICK] else null
        val keysPan = ((sc.sel[Dr.HAT] % 100) / 100f - 0.5f) * 0.3f
        val rootless = (sc.sel[Dr.KICK] % 100) / 100f < st.rootless
        val keysEnc = sc.keysPatch + 100 * run.bank
        val padEnc = sc.g.padP + 100 * (run.bank + 1)
        val bassEnc = sc.bassPatch + 100 * (run.bank + 2)
        val bassOn = gB > 0.04f
        val wash = ctl.wash
        if (wash != null && ctl.washG > 0.04f) {
            val pcs = Voicing.toneSet(wash, bassOn)
            val vc = softVoice(if (pcs.size > 4) pcs.copyOf(4) else pcs, run.prevPad, 45, 67, 4)
            for (k in vc.indices) {
                val pan = if (k % 2 == 0) -0.35f else 0.35f
                out.add(Evt(tmAt(rng, start, ss, swing, 0, 4f) + k * 120, 1, padEnc, vc[k], 0.4f * ctl.washG, (16 * ss).toInt() + 2000, pan))
            }
        }
        for (slot in slots) {
            val chord = slot.chord
            val s0 = slot.startStep
            val ls = slot.lenSteps
            val nextRoot = all[(slot.index + 1) % all.size].chord.bassPc()
            val slotSamples = (ls * ss).toInt()
            if (gB > 0.04f && !ctl.echo) {
                bassEvents(sc, bassPat, chord, nextRoot, s0, ls, ss, gB, bassEnc, rng, out, start, swing, kickLock)
            }
            if (gC > 0.04f) {
                val pcs = Voicing.toneSet(chord, rootless && bassOn)
                val vc = softVoice(pcs, run.prevKeys, 48, 72, 4)
                run.prevKeys = vc
                keysEvents(sc, st, p, vc, s0, ls, ss, gC, keysEnc, keysPan, rng, out, start, swing, ctl)
            }
            if (gP > 0.04f) {
                var pcs = Voicing.toneSet(chord, bassOn)
                if (pcs.size > 4) pcs = pcs.copyOf(4)
                val vc = softVoice(pcs, run.prevPad, 45, 67, 4)
                run.prevPad = vc
                for (k in vc.indices) {
                    val pan = if (k % 2 == 0) -0.35f else 0.35f
                    out.add(Evt(tmAt(rng, start, ss, swing, s0, 4f) + k * 120, 1, padEnc, vc[k], 0.4f * gP, slotSamples + 2000, pan))
                }
            }
            if (gT > 0.04f && !ctl.echo) {
                val tones = chord.pcs()
                if (tones.size >= 2) {
                    val a = tones[1]
                    val b = tones[tones.size - 1]
                    val ma = 60 + (((a - 60) % 12) + 12) % 12
                    val mb = 60 + (((b - 60) % 12) + 12) % 12
                    if (sc.g.texKind == 0) {
                        if (s0 == 0 || ls >= 8) {
                            out.add(Evt(tmAt(rng, start, ss, swing, s0, 6f), 1, padEnc, ma, 0.2f * gT, slotSamples + 3000, -0.5f))
                            out.add(Evt(tmAt(rng, start, ss, swing, s0, 6f) + 200, 1, padEnc, mb, 0.2f * gT, slotSamples + 3000, 0.5f))
                        }
                    } else if (lb % 2 == 0 && s0 == 0) {
                        out.add(Evt(tmAt(rng, start, ss, swing, s0, 8f), 1, Patch.MALLET + 100 * run.bank, ma, 0.22f * gT, (8 * ss).toInt(), -0.4f))
                        out.add(Evt(tmAt(rng, start, ss, swing, s0 + 2, 8f), 1, Patch.MALLET + 100 * run.bank, mb, 0.2f * gT, (8 * ss).toInt(), 0.4f))
                    }
                }
            }
        }
    }

    private fun bassEvents(
        sc: Scene6, pat: String, chord: Theory.Chord, nextRoot: Int, s0: Int, ls: Int, ss: Double, g: Float, patch: Int,
        rng: Random, out: ArrayList<Evt>, start: Int, swing: Float, kick: FloatArray?
    ) {
        val base = bassMidi(chord.bassPc())
        val nextBase = bassMidi(nextRoot)
        val iv = Theory.intervals(chord.qual)
        for (tok in pat.split(",")) {
            val p = tok.split(":")
            if (p.size < 3) continue
            val step0 = p[0].toInt()
            if (step0 >= ls) continue
            var step = step0
            if (kick != null && step0 >= 1 && s0 + step0 <= 15 && kick[s0 + step0] <= 0f) {
                if (kick[s0 + step0 - 1] > 0f) step = step0 - 1
                else if (s0 + step0 + 1 <= 15 && step0 + 1 < ls && kick[s0 + step0 + 1] > 0f) step = step0 + 1
            }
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
            val vel = (0.8f + 0.2f * rng.nextFloat()) * g * 0.85f
            out.add(Evt(tmAt(rng, start, ss, swing, s0 + step, 3f), 1, patch, m, vel, (len * ss * 0.92).toInt(), 0f))
        }
    }

    /** コード：伸ばしか、やわらかい刻み（1 小節に 3 つまで）。ダブテクノは短い和音を少しだけ（エコーに乗せる） */
    private fun keysEvents(
        sc: Scene6, st: Style, p: Ph6, vc: IntArray, s0: Int, ls: Int, ss: Double, g: Float, patch: Int, pan: Float,
        rng: Random, out: ArrayList<Evt>, start: Int, swing: Float, ctl: Ctl6
    ) {
        if (vc.isEmpty()) return
        val spread = rng.nextInt(9) * 44
        val dub = st.id == "dubtechno"
        if (ctl.echo) {
            val t = tmAt(rng, start, ss, swing, s0, 4f)
            for (k in vc.indices) out.add(Evt(t + k * spread, 1, patch, vc[k], 0.5f * g, (ls * ss * 0.6).toInt(), pan))
            return
        }
        val sustain = !sc.g.stab || (p.cx < 0.12f && !dub)
        if (sustain) {
            val t = tmAt(rng, start, ss, swing, s0, 4f)
            val len = (ls * ss * 0.97).toInt()
            for (k in vc.indices) out.add(Evt(t + k * spread, 1, patch, vc[k], (0.4f + 0.06f * rng.nextFloat()) * g, len, pan))
            return
        }
        val rr = st.rhythms
        val idx = (sc.sel[Dr.SHAKER] / 7 + p.lvl + (if (p.cx > 0.6f) 1 else 0)) % rr.size
        val r = fit(rr[idx], 16)
        val hits = ArrayList<Int>()
        for (i in s0 until s0 + ls) if (i < 16 && r[i] != '.') hits.add(i)
        if (hits.isEmpty() || hits[0] != s0) hits.add(0, s0)
        val maxHits = if (dub) 2 else if (p.cx < 0.4f) 2 else KEYMIN
        while (hits.size > maxHits) hits.removeAt(hits.size - 1)
        val gate = (st.gate.start + st.gate.endInclusive) / 2f
        for (i in hits.indices) {
            val s = hits[i]
            val base = when (r[s]) {
                'X' -> 0.5f
                'x' -> 0.42f
                else -> 0.32f
            }
            val nextStep = if (i + 1 < hits.size) hits[i + 1] else s0 + ls
            var lenSteps = (nextStep - s) * gate
            if (dub) lenSteps = 2.2f else if (lenSteps < 3f) lenSteps = 3f
            val len = (lenSteps * ss).toInt()
            val t = tmAt(rng, start, ss, swing, s, 5f)
            val vel = base * (0.92f + 0.16f * rng.nextFloat()) * g
            for (k in vc.indices) out.add(Evt(t + k * spread, 1, patch, vc[k], vel, len, pan))
        }
    }

    /** 場面 1 小節ぶん。g は層ごとの音量 [キック, ハット, ベース, コード, パッド, 質感] */
    fun genScene(run: SceneRun6, lb: Int, g: FloatArray, start: Int, ss: Double, swing: Float, out: ArrayList<Evt>, ctl: Ctl6) {
        val sc = run.sc
        val rng = Random(StreamGen.mix(seed xor (sc.idx.toLong() shl 24) xor 0x5DEECE66DL, lb))
        val p = phraseOf(sc, lb)
        if (g[Plan6.LK] > 0.04f || g[Plan6.LH] > 0.04f) genDrums(run, lb, p, g[Plan6.LK], g[Plan6.LH], start, ss, swing, out, rng)
        genHarm(run, lb, p, g[Plan6.LB], g[Plan6.LC], g[Plan6.LP], g[Plan6.LT], start, ss, swing, out, rng, ctl)
    }
}

/**
 * v6 を鳴らす。場面の列（Seq6）から小節ごとの演奏データを少し先まで作り、マスターの音の質感（フィルター・空気感・テープ・
 * クラックル・リバーブ・ディレイ・コーラス・幅）は小節の目標値へ 1 ブロックごとに近づく。つなぎのときは 2 つの場面を同時に作る。
 */
class Stream6Renderer(val startSeed: Long, startSeg: Int, val mask: Long) : Source {
    private val seq = Seq6(startSeed, mask)
    private val gen = Stream6Gen(startSeed)
    private val synth = Synth()
    private val tm2 = Tm2(Random(startSeed xor 0x3A12L), Styles.all[0], 80, 0.5f)
    private val bankTm: Array<Timbre> = Array(8) { Timbre(Random(startSeed xor 0x3A11L), Styles.all[0], 1f, intArrayOf(0, 0, 0, 0)) }
    private val drums = DrumKit(bankTm[0], 1f, false)
    private val pending = ArrayList<Evt>(256)
    private var head = 0

    private var runA: SceneRun6 = makeRun(startSeg)
    private var pend: SceneRun6? = null
    private var lbA = 0
    private var nextT = 0.0
    private var curSwing = runA.sc.swing
    private val recs = ArrayList<BarRec6>()
    private var pos = 0

    private val gA = FloatArray(6)
    private val gBv = FloatArray(6)
    private val ctlA = Ctl6()
    private val ctlB = Ctl6()

    private val mL = FloatArray(Dsp.MAXB)
    private val mR = FloatArray(Dsp.MAXB)
    private val bL = FloatArray(Dsp.MAXB)
    private val bR = FloatArray(Dsp.MAXB)
    private val dL = FloatArray(Dsp.MAXB)
    private val dR = FloatArray(Dsp.MAXB)
    private val kickOff = IntArray(64)
    private var kickN = 0

    private val reverb = Reverb(0.82f, 0.3f)
    private val delay = Delay6()
    private val chorus = Chorus(0.35f, 3.5f)
    private val tape = Tape()

    private val fx0: Fx6 = Fx6()

    // なめらかに追いかける値
    private var cCut = 12000f
    private var cHp = 20f
    private var cAir = 0f
    private var cTilt = 0f
    private var cWow = 0f
    private var cSat = 0f
    private var cCrk = 0f
    private var cCrush = 0f
    private var cRev = 0.2f
    private var cDly = 0.1f
    private var cSend = 1f
    private var cCho = 0.2f
    private var cWidth = 1.1f
    private var cSc = 0f
    private var cTape = 0f

    private var duck = 1f
    private val duckRec = 1f / (0.16f * Dsp.SR)
    private var hpL = 0f
    private var hpR = 0f
    private var tlL = 0f
    private var tlR = 0f
    private var airL = 0f
    private var airR = 0f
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
    private var crushHold = 0
    private var crushL = 0f
    private var crushR = 0f

    private val gMusic = 0.38f
    private val gBass = 0.55f
    private val gDrum = 0.34f

    init {
        val t0 = runA.sc.tone
        fx0.blend(t0, t0, 0f, runA.sc.bpm.toDouble())
        cCut = fx0.cut
        cAir = fx0.air
        cTilt = fx0.tilt
        cWow = fx0.wow
        cSat = fx0.sat
        cCrk = fx0.crk
        cCrush = fx0.crush
        cRev = fx0.rev
        cDly = fx0.dly
        cCho = fx0.cho
        cWidth = fx0.width
        cSc = fx0.sc
        cTape = if (fx0.wow > 0.02f || fx0.sat > 0.1f) 1f else 0f
        reverb.tune(fx0.room, fx0.damp)
        delay.fb = fx0.dlyFb
        delay.damp = fx0.dlyDamp
        delay.setTime(fx0.dlyT * Dsp.SR)
    }

    private fun makeRun(i: Int): SceneRun6 {
        val sc = seq.scene(i)
        val r = SceneRun6(sc, if (i > 0) seq.trans(i - 1) else null, seq.trans(i), startSeed)
        val b = r.bank
        val st = sc.g.style
        val s = StreamGen.mix(startSeed xor 0x3A11L, i)
        bankTm[b] = Timbre(Random(s), st, sc.tone.dark, intArrayOf(sc.epF, 0, 0, 0))
        bankTm[b + 1] = Timbre(Random(s), st, sc.tone.dark, intArrayOf(0, sc.padF, 0, 0))
        bankTm[b + 2] = Timbre(Random(s), st, sc.tone.dark, intArrayOf(0, 0, sc.bassF, 0))
        bankTm[b + 3] = Timbre(Random(s), st, sc.tone.dark, intArrayOf(0, 0, 0, sc.kit))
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

    private fun anyOn(g: FloatArray): Boolean {
        for (x in g) if (x > 0.04f) return true
        return false
    }

    private fun sum(g: FloatArray): Float {
        var s = 0f
        for (x in g) s += x
        return s
    }

    /** 次の 1 小節ぶんの演奏データを作る（つなぎの区間なら 2 つの場面を重ねる） */
    private fun genBar() {
        val A = runA
        val sc = A.sc
        val L = sc.bars
        val tr = A.trOut
        val lb = lbA
        val core = tr.core
        val rs = L - core
        val total = L + tr.gap
        val inReg = lb >= rs
        val p = lb - rs
        for (l in 0 until 6) {
            gA[l] = if (lb < L) A.arr.gain(l, lb) else 0f
            gBv[l] = 0f
        }
        ctlA.reset()
        ctlB.reset()
        var bpm = sc.bpm.toDouble()
        var swing = sc.swing
        var w = 0f
        var label = ""
        var bRun: SceneRun6? = null
        var scaleMode = 0
        var cutMul = 1f
        var hpSet = 20f
        var revAdd = 0f
        var fbSet = -1f
        var sendSet = 1f
        var dlySet = -1f
        var showB = false
        if (inReg) {
            if (pend == null) pend = makeRun(sc.idx + 1)
            val pb = pend!!
            val sb = pb.sc
            label = tr.label
            val c = core.toFloat()
            val pp = p + 0.5f
            val x = if (p < core) pp / c else 1f
            when (tr.type) {
                Trans6.DJ -> {
                    val ks = if (tr.keyClose) 0.25f else 0.15f
                    val ke = if (tr.keyClose) 0.65f else 0.5f
                    val bs = if (tr.keyClose) 0.4f else 0.5f
                    val be = if (tr.keyClose) 0.8f else 0.85f
                    val half = core / 2
                    gA[Plan6.LK] *= 1f - lin(x, 0.35f, 0.9f)
                    gA[Plan6.LH] *= 1f - lin(x, 0.3f, 0.85f)
                    gA[Plan6.LB] *= if (p < half) 1f else 0f
                    gA[Plan6.LC] *= 1f - lin(x, ks, ke)
                    gA[Plan6.LP] *= 1f - lin(x, ks, ke)
                    gA[Plan6.LT] *= 1f - lin(x, ks, ke)
                    bRun = pb
                    gBv[Plan6.LK] = pb.arr.gain(Plan6.LK, p) * lin(x, 0.1f, 0.55f)
                    gBv[Plan6.LH] = pb.arr.gain(Plan6.LH, p) * lin(x, 0.15f, 0.6f)
                    gBv[Plan6.LB] = pb.arr.gain(Plan6.LB, p) * (if (p >= half) 1f else 0f)
                    gBv[Plan6.LC] = pb.arr.gain(Plan6.LC, p) * lin(x, bs, be)
                    gBv[Plan6.LP] = pb.arr.gain(Plan6.LP, p) * lin(x, bs, be)
                    gBv[Plan6.LT] = pb.arr.gain(Plan6.LT, p) * lin(x, bs, be)
                    val m = smooth(p.toFloat() / c)
                    bpm = sc.bpm + (sb.bpm - sc.bpm) * m.toDouble()
                    swing = sc.swing + (sb.swing - sc.swing) * m
                    w = smooth(x)
                    showB = w > 0.5f
                }
                Trans6.DRUM -> {
                    val f = 1f - lin(pp, 0.2f, 2.2f)
                    gA[Plan6.LB] *= f
                    gA[Plan6.LC] *= f
                    gA[Plan6.LP] *= f
                    gA[Plan6.LT] *= f
                    if (sc.drums > 0) {
                        if (gA[Plan6.LK] < 0.8f) gA[Plan6.LK] = 0.8f
                        if (gA[Plan6.LH] < 0.8f) gA[Plan6.LH] = 0.8f
                    }
                    if (abs(sc.bpm - sb.bpm) <= 14) bpm = sc.bpm + (sb.bpm - sc.bpm) * (p.toFloat() / c).toDouble()
                    revAdd = 0.05f * lin(pp, 0.5f, 2f)
                }
                Trans6.PAD -> {
                    val f = 1f - lin(pp, 0f, 2.5f)
                    gA[Plan6.LK] *= f
                    gA[Plan6.LH] *= f
                    gA[Plan6.LB] *= f
                    gA[Plan6.LC] *= f
                    val f2 = 1f - lin(pp, 2.6f, 3.9f)
                    gA[Plan6.LP] *= f2
                    gA[Plan6.LT] *= f2
                    ctlA.wash = pb.rp.slots[0].chord
                    ctlA.washG = lin(pp, 0.5f, 2f) * (1f - 0.5f * lin(pp, 3f, 4f))
                    revAdd = 0.14f * lin(pp, 0.5f, 2.5f)
                }
                Trans6.FILT -> {
                    gA[Plan6.LH] *= 1f - lin(x, 0.1f, 0.35f)
                    gA[Plan6.LK] *= 1f - lin(x, 0.2f, 0.5f)
                    gA[Plan6.LC] *= 1f - lin(x, 0.25f, 0.55f)
                    gA[Plan6.LB] *= 1f - lin(x, 0.3f, 0.6f)
                    gA[Plan6.LP] *= 1f - lin(x, 0.35f, 0.65f)
                    gA[Plan6.LT] *= 1f - lin(x, 0.35f, 0.65f)
                    bRun = pb
                    gBv[Plan6.LP] = pb.arr.gain(Plan6.LP, p) * lin(x, 0.35f, 0.6f)
                    gBv[Plan6.LT] = pb.arr.gain(Plan6.LT, p) * lin(x, 0.35f, 0.6f)
                    gBv[Plan6.LC] = pb.arr.gain(Plan6.LC, p) * lin(x, 0.45f, 0.7f)
                    gBv[Plan6.LB] = pb.arr.gain(Plan6.LB, p) * lin(x, 0.5f, 0.75f)
                    gBv[Plan6.LK] = pb.arr.gain(Plan6.LK, p) * lin(x, 0.55f, 0.8f)
                    gBv[Plan6.LH] = pb.arr.gain(Plan6.LH, p) * lin(x, 0.6f, 0.85f)
                    if (x >= 0.5f) {
                        bpm = sb.bpm.toDouble()
                        swing = sb.swing
                    }
                    w = lin(x, 0.4f, 0.6f)
                    showB = w > 0.5f
                    // 古い場面はローパスで沈み、新しい場面はハイパスで開く
                    cutMul = if (x < 0.5f) 1f - 0.9f * lin(x, 0f, 0.5f) else 0.1f + 0.9f * lin(x, 0.5f, 0.9f)
                    hpSet = if (x < 0.4f) 20f else if (x < 0.5f) 20f + 680f * lin(x, 0.4f, 0.5f) else 20f + 680f * (1f - lin(x, 0.5f, 1f))
                }
                Trans6.ECHO -> {
                    if (p == 0) {
                        gA[Plan6.LK] *= 0.5f
                        gA[Plan6.LH] *= 0.5f
                        gA[Plan6.LB] *= 0.5f
                    } else if (p == 1) {
                        gA[Plan6.LK] = 0f
                        gA[Plan6.LH] = 0f
                        gA[Plan6.LB] = 0f
                        gA[Plan6.LT] = 0f
                        gA[Plan6.LP] *= 0.5f
                        if (gA[Plan6.LC] < 0.8f) gA[Plan6.LC] = 0.8f
                        ctlA.echo = true
                        sendSet = 3f
                        fbSet = 0.78f
                        dlySet = 0.32f
                        revAdd = 0.1f
                    } else {
                        sendSet = 0f
                        fbSet = 0.8f
                        dlySet = 0.32f
                        revAdd = 0.16f
                    }
                }
                Trans6.TEMPO -> {
                    gA[Plan6.LK] *= 1f - lin(pp, 1.5f, 4f)
                    gA[Plan6.LH] *= 1f - lin(pp, 1.5f, 4f)
                    val f = 1f - lin(pp, 2f, 4f)
                    gA[Plan6.LB] *= f
                    gA[Plan6.LC] *= f
                    gA[Plan6.LP] *= f
                    gA[Plan6.LT] *= f
                    bRun = pb
                    gBv[Plan6.LK] = lin(pp, 0.5f, 2.5f)
                    gBv[Plan6.LH] = lin(pp, 1f, 3f)
                    scaleMode = tr.flip
                    w = lin(pp, 2f, 4f)
                }
                else -> {
                    ctlA.pivot = tr.pivot
                }
            }
        }
        val start = nextT.toInt()
        val ss = 60.0 / bpm / 4.0 * Dsp.SRD
        val barS = ss * 16.0
        curSwing += (swing - curSwing) * 0.4f
        val tmp = ArrayList<Evt>(200)
        if (anyOn(gA)) gen.genScene(A, if (lb < L) lb else L - 1, gA, start, ss, curSwing, tmp, ctlA)
        val bb = bRun
        if (bb != null && anyOn(gBv)) {
            if (scaleMode == 0) {
                gen.genScene(bb, p, gBv, start, ss, curSwing, tmp, ctlB)
            } else if (scaleMode == 1) {
                gen.genDrums(bb, 2 * p, gBv[Plan6.LK], gBv[Plan6.LH], start, ss / 2.0, curSwing, tmp)
                gen.genDrums(bb, 2 * p + 1, gBv[Plan6.LK], gBv[Plan6.LH], start + (8.0 * ss).toInt(), ss / 2.0, curSwing, tmp)
            } else if (p % 2 == 0) {
                gen.genDrums(bb, p / 2, gBv[Plan6.LK], gBv[Plan6.LH], start, ss * 2.0, curSwing, tmp)
            }
        }
        for (e in tmp) insert(e)

        // マスターの目標値
        val tA = sc.tone
        val tB = if (inReg && pend != null) pend!!.sc.tone else tA
        val fx = Fx6()
        fx.blend(tA, tB, w, bpm)
        val open = (sum(gA) + sum(gBv)) / 3.5f
        val bloom = 0.6f + 0.4f * (if (open > 1f) 1f else open)
        var cut = fx.cut * bloom * cutMul
        if (cut < 1500f) cut = 1500f
        fx.cut = cut
        fx.hp = hpSet
        fx.rev += revAdd
        fx.send = sendSet
        if (fbSet >= 0f) fx.dlyFb = fbSet
        if (dlySet >= 0f && fx.dly < dlySet) fx.dly = dlySet

        val dispRun: SceneRun6 = if (showB && pend != null) pend!! else A
        val dispLb = if (showB) p else if (lb < L) lb else L - 1
        val barsLeft = if (!inReg) rs - lb - 1 else total - lb - 1
        recs.add(BarRec6(start, dispRun, dispLb, barS, fx, label, barsLeft, Math.round(bpm).toInt()))
        nextT += barS
        lbA++
        if (lbA >= total) {
            val nr = pend ?: makeRun(sc.idx + 1)
            runA = nr
            lbA = tr.ov
            pend = null
        }
    }

    override fun snapshot(playing: Boolean, bands: FloatArray): NowPlaying {
        val r: BarRec6? = if (recs.isEmpty()) null else recs[0]
        if (r == null) {
            val a = runA
            return nowPlaying6(startSeed, mask, a, 0, 0f, playing, bands, a.sc.bpm, "", 0)
        }
        var stepPos = 0f
        if (r.barSamples > 0.0) {
            var f = ((pos - r.t) / r.barSamples).toFloat()
            if (f < 0f) f = 0f
            if (f > 0.999f) f = 0.999f
            stepPos = f * 16f
        }
        return nowPlaying6(startSeed, mask, r.run, r.barIn, stepPos, playing, bands, r.bpm, r.trLabel, r.barsLeft)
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
                drums.setTimbre(bankTm[e.midi and 7])
                drums.hit(e.a, e.vel, e.pan, e.len)
                if (e.a == Dr.KICK && cSc > 0.02f && kickN < kickOff.size) {
                    kickOff[kickN] = off
                    kickN++
                }
            } else {
                synth.note(e.a % 100, e.midi, e.vel, e.len, e.pan, bankTm[(e.a / 100) and 7], tm2)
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

        // いま鳴っている小節の目標へ、1 ブロックごとに近づく
        val tg = if (recs.isEmpty()) fx0 else recs[0].fx
        cCut += (tg.cut - cCut) * 0.02f
        cHp += (tg.hp - cHp) * 0.05f
        cAir += (tg.air - cAir) * 0.015f
        cTilt += (tg.tilt - cTilt) * 0.015f
        cWow += (tg.wow - cWow) * 0.015f
        cSat += (tg.sat - cSat) * 0.015f
        cCrk += (tg.crk - cCrk) * 0.015f
        cCrush += (tg.crush - cCrush) * 0.03f
        cRev += (tg.rev - cRev) * 0.03f
        cDly += (tg.dly - cDly) * 0.05f
        cSend += (tg.send - cSend) * 0.2f
        cCho += (tg.cho - cCho) * 0.015f
        cWidth += (tg.width - cWidth) * 0.015f
        cSc += (tg.sc - cSc) * 0.03f
        val tapeT = if (tg.wow > 0.02f || tg.sat > 0.1f) 1f else 0f
        cTape += (tapeT - cTape) * 0.03f
        reverb.tune(tg.room, tg.damp)
        delay.fb += (tg.dlyFb - delay.fb) * 0.1f
        delay.damp = tg.dlyDamp
        delay.setTime(tg.dlyT * Dsp.SR)
        tape.depthW = 14f * cWow
        tape.depthF = 2.2f * cWow
        tape.k = 0.2f + 1.0f * cSat

        val lpC = onePole(cCut)
        val hpC = onePole(cHp)
        val hpOn = cHp > 30f
        val tlC = onePole(800f)
        val airC = onePole(6000f)
        val tl = cTilt
        val air = cAir
        val cm = cCho
        val useChorus = cm > 0.01f
        val rv = cRev
        val dm = cDly
        val snd = cSend
        val sc = cSc
        val crk = cCrk
        val hasCrackle = crk > 0.001f
        val tapeMix = cTape
        val useTape = tapeMix > 0.01f
        val crushOn = cCrush > 0.5f
        val wd = cWidth
        var kp = 0
        for (i in 0 until n) {
            while (kp < kickN && kickOff[kp] <= i) {
                duck = 1f - sc
                kp++
            }
            if (sc > 0f) duck += (1f - duck) * duckRec * 1.5f

            var ml = mL[i] * gMusic * duck
            var mr = mR[i] * gMusic * duck
            if (useChorus) {
                chorus.process(ml, mr)
                ml = ml * (1f - 0.4f * cm) + chorus.outL * cm
                mr = mr * (1f - 0.4f * cm) + chorus.outR * cm
            }
            val mono = (ml + mr) * 0.5f
            reverb.process(mono * 0.9f + (dL[i] + dR[i]) * 0.1f)
            delay.process(mono * snd)
            var l = ml + bL[i] * gBass * duck + dL[i] * gDrum + reverb.outL * rv + delay.outL * dm
            var r = mr + bR[i] * gBass * duck + dR[i] * gDrum + reverb.outR * rv + delay.outR * dm

            if (hpOn) {
                hpL += (l - hpL) * hpC
                hpR += (r - hpR) * hpC
                l -= hpL
                r -= hpR
            }
            // 全体の傾き（低域と高域のバランス）と、高域の空気感
            tlL += (l - tlL) * tlC
            tlR += (r - tlR) * tlC
            l = tlL * (1f - tl) + (l - tlL) * (1f + tl)
            r = tlR * (1f - tl) + (r - tlR) * (1f + tl)
            airL += (l - airL) * airC
            airR += (r - airR) * airC
            l += (l - airL) * air
            r += (r - airR) * air

            // ローパス（2 段）。クリーンな場面は高い周波数で開けておく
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

            if (crushOn) {
                if (crushHold <= 0) {
                    crushL = ((l * 1024f).toInt()).toFloat() / 1024f
                    crushR = ((r * 1024f).toInt()).toFloat() / 1024f
                    crushHold = 2
                }
                crushHold--
                l = crushL
                r = crushR
            }

            val mid = (l + r) * 0.5f
            val side = (l - r) * 0.5f * wd
            l = mid + side
            r = mid - side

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
