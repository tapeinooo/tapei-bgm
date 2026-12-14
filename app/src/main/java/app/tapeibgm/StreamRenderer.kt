package app.tapeibgm

import app.tapeibgm.Theory.ResolvedProg
import kotlin.math.abs
import kotlin.random.Random

/** Engine が鳴らす「音の出どころ」。昔の 1 曲（SongRenderer）と v3 の流れ（StreamRenderer）の共通の形 */
interface Source {
    fun position(): Int
    fun render(oL: FloatArray, oR: FloatArray, n: Int)
    fun snapshot(playing: Boolean, bands: FloatArray): NowPlaying

    /** 曲の終わりが近いか（流れは終わらないので false） */
    fun nearEnd(cf: Int): Boolean
}

/** 区間（セグメント）1 つぶんの、毎回は作り直さない情報 */
private class SegCache(val state: SegState) {
    val rp: ResolvedProg = Theory.resolve(state.prog, state.tonic, 16)
    val ui: List<ChordUi>
    val line: String
    val dp: DrumPat = StreamGen.drumPat(state)

    init {
        val flats = Theory.useFlats(state.tonic, state.prog.minor)
        ui = rp.slots.map { ChordUi(it.chord.symbol(flats), it.degree, it.func, it.nuance, it.bar) }
        line = chordLine(ui)
    }
}

/** 鳴らす予定の小節の記録（画面表示用） */
private class BarRec(var t: Int, val cache: SegCache, val barIn: Int, val barSamples: Double)

/** v3 の小節ごとの演奏データ（状態・小節番号・seed だけで決まる） */
class StreamBarGen(private val seed: Long, private val ver: Int = 3) {
    private var prevKeys = IntArray(0)
    private var prevPad = IntArray(0)
    private var prevArp = IntArray(0)
    private var barCount = 0

    private fun fit(s: String, n: Int): String = if (s.length >= n) s.substring(0, n) else s.padEnd(n, '.')

    /** 層の音量（前の区間と ON/OFF が違うときは、区間の頭の数小節かけてなめらかに変える） */
    private fun ramp(a: Float, b: Float, d: Int): Float {
        var t = (d + 1) / 3f
        if (t > 1f) t = 1f
        return a + (b - a) * t
    }

    private fun gainOf(l: Int, seg: SegState, prev: SegState?, barIn: Int): Float {
        val v5 = if (ver >= 5) seg.v5 else null
        if (v5 != null && v5.breath != 0 && v5.breathBars > 0 && v5.breathBars < seg.bars) {
            // v5：場面の頭の小休止（パッドだけ／ドラム＋ベースだけ）。3 小節かけて出入りする
            val br = if (v5.breath == 1) (if (l == StreamGen.L_PAD) 1f else 0f)
            else (if (l == StreamGen.L_DRUM || l == StreamGen.L_BASS) 1f else 0f)
            val sOn = if (seg.on[l]) 1f else 0f
            val pOn = if (prev == null) br else if (prev.on[l]) 1f else 0f
            return if (barIn < v5.breathBars) ramp(pOn, br, barIn) else ramp(br, sOn, barIn - v5.breathBars)
        }
        val b = if (seg.on[l]) 1f else 0f
        val a = if (prev == null) b else if (prev.on[l]) 1f else 0f
        if (a == b) return b
        val fb = if (ver >= 4) 8 else 4
        val fadeBars = if (seg.bars < fb) seg.bars else fb
        var t = (barIn + 0.5f) / fadeBars
        if (t > 1f) t = 1f
        return a + (b - a) * t
    }

    private fun drumPan(inst: Int, step: Int): Float = when (inst) {
        Dr.HAT -> if (step % 4 < 2) -0.2f else 0.2f
        Dr.OHAT -> 0.25f
        Dr.SHAKER -> 0.35f
        Dr.RIM -> -0.15f
        Dr.BRUSH -> if (step % 4 < 2) -0.2f else 0.2f
        else -> 0f
    }

    /**
     * v4 の和音の並べ方。音域は lo 以上・上の音 hi 以下（G2〜C5 あたり）に収め、いちばん上の音がなるべく動かない
     * （前の和音から 2 半音以内）ようにして、メロディに聞こえないようにする
     */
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
                    cost += d * (if (ver >= 5) 4f else 3f) + (if (d > 2) 8f else 0f)
                    val k = if (prev.size < n) prev.size else n
                    for (j in 0 until k) cost += abs(arr[j] - prev[j]).toFloat()
                    if (ver >= 5) {
                        // 声部連結：共通音は残す（ボーナス）
                        for (x in arr) for (y in prev) if (x == y) cost -= 1.5f
                    }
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
        // どれも収まらなかったときは、範囲に折りたたむ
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

    fun generate(
        seg: SegState, prev: SegState?, rp: ResolvedProg, dp: DrumPat, barIn: Int,
        start: Int, ss: Double, swing: Float, out: ArrayList<Evt>
    ) {
        val rng = Random(StreamGen.mix(seed, seg.k * 997 + barIn) xor 0x5DEECE66DL)
        val spb = 16
        val bc = barCount
        barCount++

        fun tAt(step: Int, jitMs: Float): Int {
            var t: Double = start + step * ss
            if (step % 2 == 1) t += swing * ss
            t += ((rng.nextFloat() * 2f - 1f) * jitMs * 44.1f).toDouble()
            return if (t < 0.0) 0 else t.toInt()
        }

        val tf: (Int, Float) -> Int = { s, j -> tAt(s, j) }

        // ---- ドラム ----
        val v4 = ver >= 4
        val v5: V5? = if (ver >= 5) seg.v5 else null
        val lvl = if (v5 != null) v5.level(seg.bars, barIn) else 0
        val epEnc = if (v5 != null) 100 * v5.epF else 0
        val padEnc = if (v5 != null) 100 * (4 + v5.padF) else 0
        val bassEnc = if (v5 != null) 100 * (8 + v5.bassF) else 0
        val gD = gainOf(StreamGen.L_DRUM, seg, prev, barIn)
        if (gD > 0.04f && v5 != null) {
            drums5(seg, dp, v5, lvl, barIn, gD, rng, out, tf)
        } else if (gD > 0.04f) {
            val dg = Styles.all[seg.src[StreamGen.S_DRUM]].drumGain
            val lv = (if (v4) floatArrayOf(0.6f, 0.72f, 0.72f) else floatArrayOf(0.75f, 0.9f, 1f))[seg.drumLv] * gD
            for (inst in 0 until Dr.COUNT) {
                val arr = dp.vel[inst]
                // 暗めにするため、高い音のドラムは控えめ
                val sc = if (v4) when (inst) {
                    Dr.HAT -> 0.45f
                    Dr.OHAT -> 0.45f
                    Dr.SHAKER -> 0.5f
                    Dr.RIM -> 0.6f
                    Dr.SNARE, Dr.CLAP -> 0.75f
                    else -> 0.85f
                } else when (inst) {
                    Dr.HAT -> 0.7f
                    Dr.OHAT -> 0.7f
                    Dr.SHAKER -> 0.8f
                    Dr.RIM -> 0.85f
                    else -> 1f
                }
                for (s in 0 until spb) {
                    val v = arr[s]
                    if (v <= 0f) continue
                    val vel = v * lv * sc * (0.88f + 0.24f * rng.nextFloat()) * dg
                    val jit = if (v < 0.5f) 7f else 3f
                    out.add(Evt(tAt(s, jit), 0, inst, 0, vel, 0, drumPan(inst, s)))
                }
            }
            // 区間の終わりに、ときどき小さなフィル（変化の合図）
            if (!v4 && barIn == seg.bars - 1 && seg.drumLv >= 1 && rng.nextFloat() < 0.5f) {
                val inst = if (dp.vel[Dr.SNARE].any { it > 0f }) Dr.SNARE else Dr.RIM
                for (i in 0 until 4) {
                    out.add(Evt(tAt(12 + i, 2f), 0, inst, 0, (0.3f + 0.15f * i) * dg * gD, 0, 0f))
                }
            }
        }

        // ---- 和音・ベースなど ----
        val gB = gainOf(StreamGen.L_BASS, seg, prev, barIn)
        val gK = gainOf(StreamGen.L_KEYS, seg, prev, barIn)
        val gP = gainOf(StreamGen.L_PAD, seg, prev, barIn)
        val gA = gainOf(StreamGen.L_ARP, seg, prev, barIn)
        val gS = gainOf(StreamGen.L_SPARK, seg, prev, barIn)
        val bassOn = seg.on[StreamGen.L_BASS]
        val slots: List<Theory.ChordSlot> = if (v5 != null) slots5(seg, rp, barIn, v5, lvl) else rp.byBar[barIn % rp.bars]
        val all = rp.slots
        val keysPatch = StreamGen.keysPatch(seg)
        val padPatch = StreamGen.padPatch(seg)
        val arpPatch = StreamGen.arpPatch(seg)
        val sparkPatch = StreamGen.sparkPatch(seg)
        val rootless = StreamGen.rootless(seg)
        val bp = BassPats.pats[StreamGen.bassKind(seg)]
        val pat1 = bp[seg.pk[StreamGen.P_BPAT1] % bp.size]
        val pat2 = bp[seg.pk[StreamGen.P_BPAT2] % bp.size]
        val bassPat = if (v5 != null) {
            if (lvl == 2 || barIn == seg.bars - 1 || (lvl == 1 && barIn % 2 == 1)) pat2 else pat1
        } else if (barIn % 4 == 3) pat2 else pat1
        val kickLock = if (v5 != null && lockKick(Styles.all[seg.src[StreamGen.S_BASS]].id)) dp.vel[Dr.KICK] else null
        val keysPan = ((seg.pk[StreamGen.P_KEYS] % 100) / 100f - 0.5f) * 0.3f

        for (slot in slots) {
            val chord = slot.chord
            val s0 = slot.startStep
            val ls = slot.lenSteps
            val nextRoot = all[(slot.index + 1) % all.size].chord.bassPc()
            val slotSamples = (ls * ss).toInt()

            if (gB > 0.04f) {
                bassEvents(seg, bassPat, chord, nextRoot, s0, ls, ss, gB, StreamGen.bassPatch(seg) + bassEnc, rng, out, tf, kickLock)
            }
            if (gK > 0.04f) {
                val pcs = Voicing.toneSet(chord, rootless && bassOn)
                val vc = if (v4) softVoice(pcs, prevKeys, 48, 72, 4) else Voicing.lead(pcs, prevKeys, 50, 68)
                prevKeys = vc
                val vk = if (keysPatch == Patch.SUPERSAW && vc.size > 4) vc.copyOf(4) else vc
                if (v5 != null) {
                    keys5Events(seg, v5, lvl, vk, s0, ls, ss, gK, keysPatch + epEnc, keysPan, rng, out, tf)
                } else {
                    keysEvents(seg, vk, s0, ls, ss, gK, keysPatch, keysPan, bc, rng, out, tf)
                }
            }
            if (gP > 0.04f) {
                var pcs = Voicing.toneSet(chord, bassOn)
                if (pcs.size > 4) pcs = pcs.copyOf(4)
                val vc = if (v4) softVoice(pcs, prevPad, 45, 67, 4) else Voicing.lead(pcs, prevPad, 46, 62)
                prevPad = vc
                for (k in vc.indices) {
                    val pan = if (k % 2 == 0) -0.35f else 0.35f
                    out.add(Evt(tAt(s0, 4f) + k * 120, 1, padPatch + padEnc, vc[k], (if (v4) 0.4f else 0.5f) * gP, slotSamples + 2000, pan))
                }
            }
            if (gA > 0.04f) {
                val pcs = Voicing.toneSet(chord, true)
                val vc = if (v4) softVoice(pcs, prevArp, 52, 69, 3) else Voicing.lead(pcs, prevArp, 58, 74)
                prevArp = vc
                val mode = Comp.ARP_UP + (seg.k + barIn / 4) % 3
                if (v4) {
                    arpEvents(arpPatch + epEnc, Comp.ARP_UP, vc, StreamGen.arpRate(seg), s0, ls, ss, 0.2f * gA, keysPan * 0.5f, rng, out, tf, false)
                } else if (Styles.all[seg.src[StreamGen.S_PAD]].id == "minimal") {
                    minimalEvents(seg, bc, arpPatch, vc, s0, ls, ss, 1, 0.42f * gA, 0.35f, out, tf)
                } else {
                    arpEvents(arpPatch, mode, vc, StreamGen.arpRate(seg), s0, ls, ss, 0.5f * gA, keysPan * 0.5f, rng, out, tf)
                }
            }
            if (!v4 && gS > 0.04f && ls >= 8) {
                val n = rng.nextInt(3)
                val tones = chord.pcs()
                for (i in 0 until n) {
                    val step = s0 + 2 * rng.nextInt(ls / 2)
                    val pc = tones[rng.nextInt(tones.size)]
                    var m = 70 + (((pc - 70) % 12) + 12) % 12
                    if (rng.nextFloat() < 0.2f) m += 12
                    val pan = (rng.nextFloat() - 0.5f) * 1.2f
                    out.add(Evt(tAt(step, 6f), 1, sparkPatch, m, (0.3f + 0.12f * rng.nextFloat()) * gS, (ss * 6).toInt(), pan))
                }
            }
        }
        out.sortBy { it.t }
    }

    // ---------------- v5 ----------------

    private val HAT_ACC = floatArrayOf(1f, 0.72f, 0.88f, 0.72f)

    /** ジャンルごとの微小なタイミングのずれ（ミリ秒。正なら遅れる）：ローファイのもたるスネア、ハウスの少し前のハット など */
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
        "house" -> when (inst) {
            Dr.HAT, Dr.OHAT, Dr.SHAKER -> -5f
            Dr.CLAP -> 2f
            else -> 0f
        }
        "mtechno" -> when (inst) {
            Dr.HAT, Dr.OHAT -> -4f
            else -> 0f
        }
        "dnb" -> when (inst) {
            Dr.SNARE -> 5f
            Dr.HAT -> -2f
            else -> 0f
        }
        else -> 0f
    }

    private fun lockKick(sid: String): Boolean =
        sid == "lofi" || sid == "neosoul" || sid == "citypop" || sid == "house" || sid == "mtechno" || sid == "dnb"

    /** v5 のドラム：楽器ごとの強弱（ハットのアクセント）、段階（A / A' / B）とフレーズの終わりの小さな変化、ジャンルごとのタイミング */
    private fun drums5(
        seg: SegState, dp: DrumPat, v: V5, lvl: Int, barIn: Int, gD: Float, rng: Random, out: ArrayList<Evt>,
        tf: (Int, Float) -> Int
    ) {
        val ds = Styles.all[seg.src[StreamGen.S_DRUM]]
        val sid = ds.id
        val lv = (0.5f + 0.26f * (0.5f * v.energy + 0.5f * v.drumAct)) * gD
        val last = barIn == seg.bars - 1
        val hasKick = dp.vel[Dr.KICK][0] > 0f
        val dropHat = if (rng.nextFloat() < 0.15f) 2 * rng.nextInt(8) else -1
        for (inst in 0 until Dr.COUNT) {
            val arr = dp.vel[inst]
            val sc = when (inst) {
                Dr.HAT -> 0.45f
                Dr.OHAT -> 0.45f
                Dr.SHAKER -> 0.5f
                Dr.RIM -> 0.6f
                Dr.SNARE, Dr.CLAP -> 0.75f
                else -> 0.85f
            }
            val ms = micro(sid, inst)
            val off = (ms * 44.1f).toInt()
            for (s in 0 until 16) {
                var x = arr[s]
                if (lvl == 1) {
                    if (inst == Dr.KICK && s == 10 && x <= 0f && hasKick) x = 0.5f
                    if (inst == Dr.HAT && s == 14) x = 0f
                } else if (lvl == 2) {
                    if (inst == Dr.OHAT && s == 14 && x <= 0f) x = 0.5f
                    if (inst == Dr.HAT && s == 6) x = 0f
                }
                if (last) {
                    // フレーズの終わり：やわらかい 1 発だけ（フィルではない）
                    if (inst == Dr.KICK && s == 14 && x <= 0f && hasKick) x = 0.5f
                    if (inst == Dr.RIM && s == 15 && x <= 0f) x = 0.35f
                }
                if (x <= 0f) continue
                if (inst == Dr.HAT) {
                    if (s == dropHat) continue
                    x *= HAT_ACC[(s / 2) % 4]
                }
                val vel = x * lv * sc * (0.9f + 0.2f * rng.nextFloat()) * ds.drumGain
                val jit = if (x < 0.5f) 7f else 3f
                var t = tf(s, jit) + off
                if (t < 0) t = 0
                out.add(Evt(t, 0, inst, 0, vel, 0, drumPan(inst, s)))
            }
        }
    }

    private fun mkSlot(c: Theory.Chord, start: Int, len: Int, index: Int, bar: Int): Theory.ChordSlot =
        Theory.ChordSlot(c, "", bar, start, len, "", "", index)

    /** 和音の色づけ（フレーズごと）：m7→m9→m11、M7→M9→6/9、7→9→13 */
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

    /**
     * v5 のコードの並び：和声のリズム（2 小節で 1 コード／1 小節に 2 コード）、色づけ、ペダルポイント、分数コード、
     * フレーズの終わりのつなぎ（ドミナント・裏コード・半音下からの経過）をかけたもの
     */
    private fun slots5(seg: SegState, rp: ResolvedProg, barIn: Int, v: V5, lvl: Int): ArrayList<Theory.ChordSlot> {
        val out = ArrayList<Theory.ChordSlot>(3)
        val b = barIn % rp.bars
        val base = rp.byBar[b]
        if (v.hr == 1 && rp.bars >= 2) {
            val c0 = rp.byBar[b - (b % 2)][0]
            out.add(mkSlot(c0.chord, 0, 16, c0.index, b))
        } else if (v.hr == 2 && base.size == 1 && rp.bars >= 2) {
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
        if (barIn == seg.bars - 1 && v.turn > 0) {
            val li = out.size - 1
            val ls = out[li]
            if (ls.lenSteps >= 8) {
                val tg = rp.slots[0].chord
                val tr = tg.root
                val tc = when (v.turn) {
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
        val cc = if (lvl >= 1 && v.cc < 2) v.cc + 1 else v.cc
        for (i in out.indices) {
            val sl = out[i]
            val c = sl.chord
            val q = upgrade(c.qual, cc)
            var bass = c.bass
            if (v.pedal >= 0 && lvl >= 1 && i != turned) {
                bass = (seg.tonic + v.pedal) % 12
            } else if (v.slash && lvl >= 1 && i == 0 && barIn % 2 == 1 && bass < 0) {
                val iv = Theory.intervals(q)
                bass = (c.root + iv[1]) % 12
            }
            if (bass == c.root) bass = -1
            if (q != c.qual || bass != c.bass) out[i] = mkSlot(Theory.Chord(c.root, q, bass), sl.startStep, sl.lenSteps, sl.index, sl.bar)
        }
        return out
    }

    private val KP: Array<String> = arrayOf(
        "X...............",
        "X.......x.......",
        "X.....x.........",
        "X..........x....",
        "X.......o.....x.",
        "X....o....x....."
    )

    /** v5 のコンピング：伸ばし／やわらかい刻み（1〜3 発）。複雑さ（1/f）と段階（A / A' / B）で形が変わる */
    private fun keys5Events(
        seg: SegState, v: V5, lvl: Int, vc: IntArray, s0: Int, ls: Int, ss: Double, g: Float, patch: Int, pan: Float,
        rng: Random, out: ArrayList<Evt>, tf: (Int, Float) -> Int
    ) {
        if (vc.isEmpty()) return
        val spread = rng.nextInt(9) * 44
        val c = v.cx + (if (lvl == 1) 0.22f else 0f)
        val key = seg.pk[StreamGen.P_RHY] / 3 + v.secIdx
        var idx = if (c < 0.3f) 0 else 1 + key % (if (c < 0.6f) 3 else 5)
        if (lvl == 2) idx = if (idx == 0) 2 else 0
        val r = KP[idx]
        val hits = ArrayList<Int>()
        for (i in 0 until ls) if (i < r.length && r[i] != '.') hits.add(s0 + i)
        if (hits.isEmpty() || hits[0] != s0) hits.add(0, s0)
        for (i in hits.indices) {
            val st = hits[i]
            val nextStep = if (i + 1 < hits.size) hits[i + 1] else s0 + ls
            val base = when (r[st - s0]) {
                'X' -> 0.46f
                'x' -> 0.38f
                else -> 0.28f
            }
            var lenSteps = (nextStep - st) * 0.96f
            if (idx != 0 && lenSteps < 4f) lenSteps = 4f
            val len = (lenSteps * ss).toInt()
            val t = tf(st, 5f)
            val vel = base * (0.92f + 0.16f * rng.nextFloat()) * g
            for (k in vc.indices) out.add(Evt(t + k * spread, 1, patch, vc[k], vel, len, pan))
        }
    }

    private fun bassEvents(
        seg: SegState, pat: String, chord: Theory.Chord, nextRoot: Int, s0: Int, ls: Int, ss: Double, g: Float,
        patch: Int, rng: Random, out: ArrayList<Evt>, tAt: (Int, Float) -> Int, kick: FloatArray? = null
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
                // v5：キックの近く（1 ステップ以内）にあるベースは、キックに合わせる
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
            val vel = (0.8f + 0.2f * rng.nextFloat()) * g * (if (ver >= 4) 0.85f else 1f)
            out.add(Evt(tAt(s0 + step, 3f), 1, patch, m, vel, (len * ss * 0.92).toInt(), 0f))
        }
    }

    private fun keysEvents(
        seg: SegState, vc: IntArray, s0: Int, ls: Int, ss: Double, g: Float, patch: Int, pan: Float, bc: Int,
        rng: Random, out: ArrayList<Evt>, tAt: (Int, Float) -> Int
    ) {
        val spread = rng.nextInt(9) * 44
        val kind = StreamGen.compKind(seg)
        when (kind) {
            Comp.SUSTAIN -> {
                val len = (ls * ss * 0.97).toInt()
                val t = tAt(s0, 4f)
                for (k in vc.indices) {
                    val vv = if (ver >= 4) 0.4f + 0.06f * rng.nextFloat() else 0.5f + 0.1f * rng.nextFloat()
                    out.add(Evt(t + k * spread, 1, patch, vc[k], vv * g, len, pan))
                }
            }
            Comp.STAB -> {
                val r = fit(StreamGen.rhythm(seg), 16)
                val gate = StreamGen.gate(seg)
                val hits = ArrayList<Int>()
                for (s in s0 until s0 + ls) if (r[s] != '.') hits.add(s)
                if (hits.isEmpty() || hits[0] != s0) hits.add(0, s0)
                if (ver >= 4) {
                    // v4：1 小節に 2 つまで、やわらかく長めに
                    while (hits.size > 2) hits.removeAt(hits.size - 1)
                }
                for (i in hits.indices) {
                    val s = hits[i]
                    val base = when (r[s]) {
                        'X' -> 0.78f
                        'x' -> 0.62f
                        'o' -> 0.42f
                        else -> 0.62f
                    }
                    val nextStep = if (i + 1 < hits.size) hits[i + 1] else s0 + ls
                    var lenSteps = (nextStep - s) * gate
                    if (lenSteps < 1.5f) lenSteps = 1.5f
                    if (ver >= 4 && lenSteps < 4f) lenSteps = 4f
                    val len = (lenSteps * ss).toInt()
                    val t = tAt(s, 5f)
                    val vel = base * (0.9f + 0.2f * rng.nextFloat()) * g * (if (ver >= 4) 0.55f else 0.92f)
                    for (k in vc.indices) {
                        out.add(Evt(t + k * spread, 1, patch, vc[k], vel, len, pan))
                    }
                }
            }
            Comp.MINIMAL -> minimalEvents(seg, bc, patch, vc, s0, ls, ss, 0, 0.5f * g, -0.35f, out, tAt)
            else -> arpEvents(patch, kind, vc, StreamGen.arpRate(seg), s0, ls, ss, 0.6f * g, pan, rng, out, tAt)
        }
    }

    /**
     * ミニマル・ミュージックのくり返しセル（v2 と同じ考え方）。音の数は 2 小節ごとに 1 つ増え（足し算）、
     * line=1 の 2 本目は 2 小節ごとに 1 拍ぶんずれる（位相のずれ）。bc は流れの頭から数えた小節数
     */
    private fun minimalEvents(
        seg: SegState, bc: Int, patch: Int, vc: IntArray, s0: Int, ls: Int, ss: Double, line: Int, vol: Float, pan: Float,
        out: ArrayList<Evt>, tAt: (Int, Float) -> Int
    ) {
        if (vc.isEmpty()) return
        val arr = ArrayList<Int>()
        for (x in vc) arr.add(x)
        for (x in vc) if (x + 12 <= 88) arr.add(x + 12)
        val m = arr.size
        val ar = StreamGen.arpRate(seg)
        val rate = if (ar >= 4) 2 else ar
        val n = 3 + (bc / 2) % 6
        val shift = if (line == 0) 0 else (bc / 2 + 1) % n
        val order = intArrayOf(0, 2, 1, 3, 2, 4, 3, 5)
        var s = s0
        while (s < s0 + ls) {
            val gi = (bc * 16 + s) / rate
            val k = (gi + shift) % n
            val idx = order[k % order.size] % m
            val accent = if (k == 0) 1f else 0.75f
            var midi = arr[idx]
            if (line == 1 && midi + 12 <= 88) midi += 12
            out.add(Evt(tAt(s, 1.5f), 1, patch, midi, vol * accent, (rate * ss * 1.7).toInt(), pan))
            s += rate
        }
    }

    private fun arpEvents(
        patch: Int, mode: Int, vc: IntArray, rate: Int, s0: Int, ls: Int, ss: Double, vol: Float, pan: Float,
        rng: Random, out: ArrayList<Evt>, tAt: (Int, Float) -> Int, octave: Boolean = true
    ) {
        if (vc.isEmpty()) return
        val arr = ArrayList<Int>()
        for (x in vc) arr.add(x)
        if (octave) for (x in vc) if (x + 12 <= 88) arr.add(x + 12)
        val n = arr.size
        var i = 0
        var s = s0
        while (s < s0 + ls) {
            val idx = when (mode) {
                Comp.ARP_DOWN -> n - 1 - (i % n)
                Comp.ARP_RND -> rng.nextInt(n)
                else -> i % n
            }
            val accent = if (s % 4 == 0) 1f else 0.8f
            val len = (rate * ss * (if (octave) 1.8 else 2.2)).toInt()
            out.add(Evt(tAt(s, 4f), 1, patch, arr[idx], vol * accent * (0.9f + 0.2f * rng.nextFloat()), len, pan))
            i++
            s += rate
        }
    }
}

/**
 * v3：終わりなく少しずつ変わり続ける流れを鳴らす。区間（セグメント）ごとに状態が小さく変わり、
 * 音色（フィルター・リバーブなど）は 1 ブロックごとになめらかに追いかける。区間の切れ目でも音は途切れない。
 */
class StreamRenderer(val startSeed: Long, startSeg: Int, val mask: Long, val ver: Int = 3) : Source {
    private val seg0: SegState = StreamGen.stateAt(startSeed, startSeg, mask, ver)
    private val tm = Timbre(Random(startSeed xor 0x3A11L), Styles.all[seg0.style], if (ver >= 4) 0.6f else 0.72f)
    private val tm2 = Tm2(Random(startSeed xor 0x3A12L), Styles.all[seg0.style], seg0.bpm, if (ver >= 4) 0.5f else 0.6f)
    // v5：音色の個性（0〜3 = EP、4〜7 = パッド、8〜11 = ベース）とドラムキット 4 種。v4 以前は tm だけ
    private fun flavor(i: Int): IntArray =
        if (i < 4) intArrayOf(i, 0, 0, 0) else if (i < 8) intArrayOf(0, i - 4, 0, 0) else intArrayOf(0, 0, i - 8, 0)
    private val tmSlots: Array<Timbre> =
        if (ver >= 5) Array(12) { i -> Timbre(Random(startSeed xor 0x3A11L), Styles.all[seg0.style], 0.6f, flavor(i)) }
        else Array(12) { tm }
    private val kitTm: Array<Timbre> =
        if (ver >= 5) Array(4) { k -> Timbre(Random(startSeed xor 0x3A11L), Styles.all[seg0.style], 0.6f, intArrayOf(0, 0, 0, k)) }
        else Array(4) { tm }
    private val synth = Synth()
    private val drums = DrumKit(tm, 1f, false)
    private val gen = StreamBarGen(startSeed, ver)
    private val pending = ArrayList<Evt>(256)
    private var head = 0

    private var cur: SegState = seg0
    private var prevSeg: SegState? = null
    private var cache = SegCache(seg0)
    private var barIn = 0
    private var nextT = 0.0
    private var curSwing = seg0.swing
    private val recs = ArrayList<BarRec>()

    private var pos = 0

    private val mL = FloatArray(Dsp.MAXB)
    private val mR = FloatArray(Dsp.MAXB)
    private val bL = FloatArray(Dsp.MAXB)
    private val bR = FloatArray(Dsp.MAXB)
    private val dL = FloatArray(Dsp.MAXB)
    private val dR = FloatArray(Dsp.MAXB)
    private val kickOff = IntArray(64)
    private var kickN = 0

    private val reverb = Reverb(0.82f, 0.4f)
    private val delay = PingPong(((60.0 / seg0.bpm) * 0.75 * Dsp.SRD).toInt(), 0.36f, 0.3f)
    private val chorus = Chorus(0.35f, 3.5f)

    // なめらかに追いかけるパラメータ
    private var cCut = seg0.cut
    private var cRev = seg0.rev
    private var cDly = seg0.dly
    private var cCho = seg0.cho
    private var cCrk = seg0.crk
    private var cSc = scTarget(seg0)
    private val tape = Tape()
    private var cWow = seg0.v5?.wow ?: 0f
    private var cSat = seg0.v5?.sat ?: 0f

    private var duck = 1f
    private val duckRec = 1f / (0.16f * Dsp.SR)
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

    private val gMusic = if (ver >= 4) 0.4f else 0.45f
    private val gBass = if (ver >= 4) 0.55f else 0.6f
    private val gDrum = if (ver >= 4) 0.36f else 0.5f

    init {
        applyDrumKit(seg0)
    }

    private fun scTarget(g: SegState): Float = Styles.all[g.src[StreamGen.S_DRUM]].sidechain * 0.8f

    private fun applyDrumKit(g: SegState) {
        val ds = Styles.all[g.src[StreamGen.S_DRUM]]
        drums.kickLen = ds.kickLen
        drums.gated = ds.gatedSnare
        val v5 = g.v5
        if (ver >= 5 && v5 != null) drums.setTimbre(kitTm[v5.kit and 3])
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

    /** 何時間も鳴らし続けても Int があふれないよう、時間の原点をずらす */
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

    private fun advance() {
        prevSeg = cur
        cur = StreamGen.next(startSeed, cur, mask)
        cache = SegCache(cur)
        barIn = 0
        applyDrumKit(cur)
    }

    override fun snapshot(playing: Boolean, bands: FloatArray): NowPlaying {
        val r: BarRec? = if (recs.isEmpty()) null else recs[0]
        val c = r?.cache ?: cache
        var stepPos = 0f
        if (r != null && r.barSamples > 0.0) {
            var f = ((pos - r.t) / r.barSamples).toFloat()
            if (f < 0f) f = 0f
            if (f > 0.999f) f = 0.999f
            stepPos = f * 16f
        }
        return StreamGen.nowPlaying(
            startSeed, mask, c.state, c.rp, c.ui, c.line, r?.barIn ?: 0, stepPos, playing, bands
        )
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

        // 次の小節ぶんの演奏データを少し先まで作っておく
        while (nextT < end + 4096) {
            val ss = 60.0 / cur.bpm / 4.0 * Dsp.SRD
            val barS = ss * 16.0
            curSwing += (cur.swing - curSwing) * 0.4f
            val tmp = ArrayList<Evt>(160)
            gen.generate(cur, prevSeg, cache.rp, cache.dp, barIn, nextT.toInt(), ss, curSwing, tmp)
            for (e in tmp) insert(e)
            recs.add(BarRec(nextT.toInt(), cache, barIn, barS))
            nextT += barS
            barIn++
            if (barIn >= cur.bars) advance()
        }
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
                drums.hit(e.a, e.vel, e.pan, e.len)
                if (e.a == Dr.KICK && cSc > 0.02f && kickN < kickOff.size) {
                    kickOff[kickN] = off
                    kickN++
                }
            } else {
                synth.note(e.a % 100, e.midi, e.vel, e.len, e.pan, tmSlots[(e.a / 100) % 12], tm2)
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

        // 音色のパラメータは、いまの区間の目標へ 1 ブロックごとに少しずつ近づく（数秒かけて変わる）
        val tg = if (recs.isEmpty()) cur else recs[0].cache.state
        cCut += (tg.cut - cCut) * 0.015f
        cRev += (tg.rev - cRev) * 0.015f
        cDly += (tg.dly - cDly) * 0.015f
        cCho += (tg.cho - cCho) * 0.015f
        cCrk += (tg.crk - cCrk) * 0.015f
        cSc += (scTarget(tg) - cSc) * 0.03f
        val tv = tg.v5
        if (tv != null) {
            cWow += (tv.wow - cWow) * 0.015f
            cSat += (tv.sat - cSat) * 0.015f
        }
        val useTape = ver >= 5
        tape.depthW = 14f * cWow
        tape.depthF = 2.2f * cWow
        tape.k = 0.2f + 1.0f * cSat
        val lpC = onePole(cCut)
        val cm = cCho
        val useChorus = cm > 0.01f
        val rv = cRev
        val dm = cDly
        val sc = cSc
        val crk = cCrk
        val hasCrackle = crk > 0.001f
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
            delay.process(mono)
            var l = ml + bL[i] * gBass * duck + dL[i] * gDrum + reverb.outL * rv + delay.outL * dm
            var r = mr + bR[i] * gBass * duck + dR[i] * gDrum + reverb.outR * rv + delay.outR * dm

            // 暗い音にするローパス（2 段）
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

            if (useTape) {
                tape.process(l, r)
                l = tape.outL
                r = tape.outR
            }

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
