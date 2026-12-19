package app.tapeibgm

import kotlin.math.PI
import kotlin.math.cos
import kotlin.random.Random

/**
 * v15：ミニマル・ミュージックの「作り方」を使った場面（レシピ）の流れ。
 * 12 のレシピは、有名な作品の技法・質感・形だけをまねる（実際の旋律・和音進行・リズムは写さない。中身は seed からの自前の素材）。
 * 出典の考え方：Glass の和音のくり返し（ループ）・Riley「In C」のモジュール・Reich「18人の音楽」のパルスと息づかい（スウェル）・
 * 複数の時間の長さで少しずつ変える（和音は 1〜2 小節・モジュールは 4 小節ごと・層は 8〜16 小節・場面は 1〜3 分）。
 * このファイルは音の中身（レシピ・和音ループ・場面の状態・演奏データ）だけ。乱数は場面を作るとき（Plan10.newSection14）だけ引く。
 */
object Rec15 {
    const val N = 12
    val en = arrayOf(
        "PULSES", "COUNTERPOINT", "PHASE", "ARPEGGIO LOOPS", "ADDITIVE", "MODULES",
        "CURVED AIR", "TINTINNABULI", "SHAKER LOOPS", "MINIMAL TECHNO", "ARP BUILD", "SPIRITUAL LOOP"
    )
    val aft = arrayOf(
        "Reich", "Reich", "Reich", "Glass", "Glass", "Riley", "Riley", "Part", "Adams", "Mills", "Frahm", "Floating Points"
    )
    val ja = arrayOf(
        "パルス", "カウンターポイント", "フェーズ", "アルペジオのくり返し", "足していく", "モジュール",
        "曲がった空気", "ティンティナブリ", "シェイカーのくり返し", "ミニマル・テクノ", "アルペジオの積み上げ", "祈りのくり返し"
    )
    val jaAfter = arrayOf(
        "ライヒ風", "ライヒ風", "ライヒ風", "グラス風", "グラス風", "ライリー風", "ライリー風", "ペルト風", "アダムズ風", "ミルズ風", "フラーム風", "フローティング・ポインツ風"
    )

    /** ドラム：0=なし 1=とても軽いパーカッション 2=ミニマルテクノ（キックあり） */
    val drum = intArrayOf(0, 1, 0, 0, 1, 1, 0, 0, 1, 2, 0, 0)

    fun label(i: Int): String {
        val k = if (i in 0 until N) i else 0
        return en[k] + " · after " + aft[k]
    }

    /** ムード（1=集中 2=ノリ 3=チル 4=ディープ 5=おやすみ）ごとの選びの重み */
    fun tab(mood: Int): FloatArray = when (mood) {
        1 -> floatArrayOf(1.0f, 1.0f, 1.2f, 1.0f, 1.0f, 1.0f, 0.6f, 0.3f, 0.6f, 1.2f, 0.8f, 0.6f)
        2 -> floatArrayOf(0.6f, 1.0f, 1.0f, 0.8f, 1.2f, 1.0f, 0.8f, 0.1f, 1.0f, 2.0f, 1.0f, 0.5f)
        3 -> floatArrayOf(1.0f, 0.8f, 0.8f, 1.2f, 0.5f, 0.8f, 1.0f, 0.8f, 0.6f, 0.5f, 1.0f, 1.2f)
        4 -> floatArrayOf(1.2f, 0.6f, 0.8f, 1.0f, 0.6f, 0.8f, 1.3f, 0.8f, 0.5f, 0.8f, 1.0f, 1.2f)
        else -> floatArrayOf(0.8f, 0.2f, 0.3f, 0.8f, 0.1f, 0.4f, 0.6f, 1.5f, 0.2f, 0.1f, 0.6f, 1.5f)
    }
}

/** Glass 風の和音ループ（根音の半音の数, 質）の並び。質 0=m7 1=maj7 2=7sus 3=7 4=m6。短調・旋法で、冷たい響き */
object Loop15 {
    val L = arrayOf(
        intArrayOf(0, 0, 8, 1, 3, 1, 10, 2),
        intArrayOf(0, 0, 5, 0, 8, 1, 7, 2),
        intArrayOf(0, 0, 10, 2, 8, 1, 10, 2),
        intArrayOf(0, 0, 5, 2, 8, 1, 7, 2),
        intArrayOf(0, 4, 5, 2, 10, 2, 5, 2),
        intArrayOf(0, 0, 10, 2),
        intArrayOf(0, 0, 8, 1),
        intArrayOf(0, 0, 3, 1, 5, 0),
        intArrayOf(0, 0, 8, 1, 10, 2),
        intArrayOf(0, 4, 7, 0, 5, 2, 3, 1)
    )
    val en = arrayOf(
        "I-VI-III-VII", "I-IV-VI-V", "I-bVII-bVI-bVII", "M9-IVSUS-VI-V", "DORIAN I-IV-bVII",
        "I-bVII", "I-VI", "I-III-IV", "I-VI-VII", "DORIAN I-V-IV-III"
    )
    val ja = arrayOf(
        "i-VI-III-VII", "i-iv-VI-V", "i-bVII-bVI-bVII", "m9-IVsus-VI-V", "ドリアン i-IV-bVII",
        "i-bVII", "i-VI", "i-III-iv", "i-VI-VII", "ドリアン i-v-IV-III"
    )
    val N = L.size

    /** 2 つの調を行き来する（COUNTERPOINT 用。8 小節ずつ） */
    val TWO = arrayOf(intArrayOf(0, 0, 4, 1), intArrayOf(0, 4, 5, 2), intArrayOf(0, 0, 3, 1))

    /** 「ループ・ブレーカー」の和音（4/8 小節サイクルの終わりに、1 回だけ入る） */
    val BRK = arrayOf(intArrayOf(7, 2), intArrayOf(1, 1), intArrayOf(5, 2), intArrayOf(10, 2))

    /** レシピごとの和音ループの選び：0=グラスの表 1=和音の輪（長く） 2=2 つの調 3=短い 2〜3 和音 */
    val kind = intArrayOf(1, 2, 3, 0, 0, 0, 0, 3, 0, 0, 0, 3)
}

class Trk15(
    val role: Int, val ty: Int, val slot: Int, val from: Int, val to: Int, val oct: Int, val lvl: Float, val pan: Float, val aux: Int
)

object R15 {
    const val PULSE = 0
    const val ARP = 1
    const val ARP3 = 2
    const val MOD = 3
    const val CANON = 4
    const val PHASE = 5
    const val ADD = 6
    const val BASS = 7
    const val TM = 8
    const val TT = 9
    const val PAD = 10
    const val WOOD = 11
    const val ARPB = 12
    const val MOTIF = 13
    const val STRUM = 14
    const val CURVED = 15
    const val DRONE = 16
    const val TOP = 17
    const val MEL = 20
    const val SHIM = 21
}

/** v15 の場面 1 つぶんの状態。作ったあとは変わらない（Plan10.newSection14 の終わりで作る） */
class Sec15 {
    var rec = 0

    /** v16：レシピの番号（0〜9=テクノのレシピ 10〜21=インタールード。-1=v15 の場面）と、テクノのレシピの状態 */
    var rec16 = -1
    var t16: Sec16? = null
    var startBar = 0
    var len = 16
    var drum = 0
    var feel = 0
    var swingAdd = 0f
    var melOn = false
    var melTy = 0
    var dropBar = false
    var loopId = 0
    var loopNum = -1
    var keyPc = 9
    val swP = FloatArray(4) { 4f }
    val swPh = FloatArray(4)
    val tracks = ArrayList<Trk15>()

    // Riley のモジュール
    var mods: Array<IntArray> = Array(1) { IntArray(16) { -1 } }
    var modAt: Array<IntArray> = Array(3) { IntArray(1) }
    var modNum = -1

    // 図形（12 周期。フェーズ・カノン）・足していく図形・曲がった空気のセル・祈りの型・ティンティナブリの M の声
    var fig = IntArray(12)
    var fig2 = IntArray(12)
    var figChange = 100000
    var lockBars = 4
    var addFigs: Array<IntArray> = Array(2) { IntArray(7) }
    var cc = IntArray(7)
    var motif = IntArray(8)
    var tintM = IntArray(8)
    var woodPat = IntArray(16)
    var topNote = 84

    // 主旋律の主題
    var melBars = 8
    var melForm = 0
    var melScale = 0
    var melA = IntArray(4)
    var melAd = IntArray(4)
    var melB = IntArray(4)
    var melBd = IntArray(4)
    var melNum = -1

    fun endBar(): Int = startBar + len

    /** ホームの STATUS 用：レシピの進み（例 MOD 5/12） */
    fun prog(b: Int): String {
        val rb = b - startBar
        if (rb < 0) return ""
        return when (rec) {
            5 -> {
                val v = modAt[0]
                val i = v[if (rb < v.size) rb else v.size - 1]
                "MOD " + (i + 1) + "/" + mods.size
            }
            2 -> {
                val k = if (rb / (lockBars + 1) > 12) 12 else rb / (lockBars + 1)
                "PHASE " + k + "/12"
            }
            4 -> "ADD " + (rb / 2 % 7 + 1) + "/7"
            10 -> "BUILD " + (100 * rb / (if (len < 1) 1 else len)) + "%"
            else -> ""
        }
    }

    companion object {
        private val SCALE = arrayOf(intArrayOf(0, 2, 3, 5, 7, 8, 10), intArrayOf(0, 2, 3, 5, 7, 9, 10))

        /** 主音の MIDI（おおよそ C3〜B3） */
        fun tonicMidi(pc: Int): Int = 48 + ((pc % 12) + 12) % 12

        fun scaleMidi(sc: Sec15, idx: Int): Int {
            val sa = SCALE[if (sc.melScale == 1) 1 else 0]
            val oct = Math.floorDiv(idx, 7)
            val d = idx - oct * 7
            return tonicMidi(sc.keyPc) + 12 * oct + sa[d]
        }

        private fun genDurs(r: Random, total: Int): IntArray {
            val l = ArrayList<Int>()
            var rem = total
            while (rem > 0) {
                val x = r.nextFloat()
                var d = if (x < 0.25f) 16 else if (x < 0.8f) 8 else 4
                if (d > rem) d = if (rem >= 8) 8 else rem
                l.add(d)
                rem -= d
            }
            return IntArray(l.size) { l[it] }
        }

        private fun genPitch(r: Random, n: Int, start: Int): IntArray {
            val a = IntArray(n)
            var cur = start
            for (i in 0 until n) {
                a[i] = cur
                val x = r.nextFloat()
                val st = if (x < 0.35f) 1 else if (x < 0.7f) -1 else if (x < 0.8f) 0 else if (x < 0.9f) 2 else -2
                var nx = cur + st
                if (nx < 4) nx = 5
                if (nx > 10) nx = 9
                cur = nx
            }
            return a
        }

        fun genModules(r: Random, n: Int): Array<IntArray> {
            val out = ArrayList<IntArray>()
            val base = IntArray(16) { -1 }
            val pos = intArrayOf(0, 4, 8, 12, 2, 6, 10, 14)
            val cnt = 3 + r.nextInt(3)
            for (i in 0 until cnt) base[pos[i]] = r.nextInt(5)
            out.add(base)
            for (m in 1 until n) {
                val prev = out[m - 1]
                val c = prev.copyOf()
                var notes = 0
                for (x in c) if (x >= 0) notes++
                var op = r.nextInt(5)
                if (op == 0 && notes >= 9) op = 1
                if (op == 1 && notes <= 3) op = 0
                when (op) {
                    0 -> {
                        var tries = 0
                        while (tries < 12) {
                            val s = r.nextInt(16)
                            if (c[s] < 0) {
                                c[s] = r.nextInt(6)
                                break
                            }
                            tries++
                        }
                    }
                    1 -> {
                        var tries = 0
                        while (tries < 12) {
                            val s = r.nextInt(16)
                            if (c[s] >= 0) {
                                c[s] = -1
                                break
                            }
                            tries++
                        }
                    }
                    2 -> {
                        val sh = 1 + r.nextInt(2)
                        for (s in 0 until 16) c[(s + sh) % 16] = prev[s]
                    }
                    else -> {
                        var tries = 0
                        while (tries < 12) {
                            val s = r.nextInt(16)
                            if (c[s] >= 0) {
                                val dd = if (r.nextBoolean()) 1 else -1
                                c[s] = (c[s] + dd).coerceIn(0, 5)
                                break
                            }
                            tries++
                        }
                    }
                }
                out.add(c)
            }
            return Array(out.size) { out[it] }
        }

        fun genFig(r: Random, rests: Int): IntArray {
            val f = IntArray(12)
            var cur = r.nextInt(4)
            for (i in 0 until 12) {
                f[i] = cur
                val x = r.nextFloat()
                cur += if (x < 0.4f) 1 else if (x < 0.7f) -1 else if (x < 0.85f) 2 else -2
                if (cur < 0) cur = 1
                if (cur > 5) cur = 4
            }
            for (k in 0 until rests) f[1 + r.nextInt(11)] = -1
            return f
        }

        /**
         * 場面を作る。len は小節数（8 の倍数）。melAllowed は「主旋律」の設定。melItem・modItem は AI の素材（なければ null）。
         */
        fun make(
            rec: Int, mood: Int, len: Int, r: Random, startBar: Int, keyPc: Int, loopBars: Int,
            melAllowed: Boolean, melTy: Int, melItem: AiItem?, modItem: AiItem?, blend: Boolean
        ): Sec15 {
            val s = Sec15()
            s.rec = rec
            s.startBar = startBar
            s.len = len
            s.keyPc = keyPc
            s.melTy = melTy
            s.drum = if (blend && Rec15.drum[rec] < 2 && rec != 7) 3 else Rec15.drum[rec]
            for (k in 0 until 4) {
                s.swP[k] = 2f + r.nextInt(7)
                s.swPh[k] = r.nextFloat()
            }
            val st = if (mood == 1) 16 else 8
            val fam = r.nextInt(3)
            val vt = when (fam) {
                0 -> intArrayOf(4, 6, 1)
                1 -> intArrayOf(7, 8, 2)
                else -> intArrayOf(6, 4, 9)
            }
            s.melScale = if (r.nextInt(3) == 0) 1 else 0
            s.fig = genFig(r, if (rec == 1) 3 else 0)
            s.fig2 = s.fig.copyOf()
            for (k in 0 until 3) {
                val i = r.nextInt(12)
                if (s.fig2[i] >= 0) s.fig2[i] = (s.fig2[i] + (if (r.nextBoolean()) 1 else -1)).coerceIn(0, 5)
            }
            s.figChange = ((len * 6 / 10) / 4) * 4
            s.lockBars = 4 + r.nextInt(3)
            s.addFigs = Array(3) { genFig(r, 0).copyOf(7) }
            val cl = 5 + r.nextInt(3)
            s.cc = IntArray(cl) { r.nextInt(6) }
            // 祈りの型：2 小節（32 ステップ）に 4〜5 音（ステップ, 音）の組
            val mo = ArrayList<Int>()
            val ps = intArrayOf(0, 6, 10, 16, 22, 26)
            val nn = 4 + r.nextInt(2)
            var cd = r.nextInt(3)
            for (i in 0 until nn) {
                mo.add(ps[i])
                mo.add(cd)
                cd = (cd + (if (r.nextBoolean()) 1 else -1)).coerceIn(0, 5)
            }
            s.motif = IntArray(mo.size) { mo[it] }
            // ティンティナブリの M の声：半音符ごとの音階の番号を、順次進行で
            val tl = len * 2 + 4
            val tm = IntArray(tl)
            var ti = 7
            var dir = if (r.nextBoolean()) 1 else -1
            for (i in 0 until tl) {
                tm[i] = ti
                if (r.nextInt(5) == 0) dir = -dir
                ti += dir
                if (ti < 4) {
                    ti = 5
                    dir = 1
                }
                if (ti > 10) {
                    ti = 9
                    dir = -1
                }
            }
            s.tintM = tm
            // 木の音（クラベのような）：5〜7 発
            val hits = 5 + r.nextInt(3)
            var placed = 0
            while (placed < hits) {
                val x = r.nextInt(16)
                if (s.woodPat[x] == 0) {
                    s.woodPat[x] = 1
                    placed++
                }
            }
            s.topNote = 72 + ((keyPc + 3) % 12)

            // 主旋律の主題（4 か 8 小節。AABA か AA'BA'）
            s.melBars = if (r.nextInt(3) == 0) 4 else 8
            s.melForm = r.nextInt(2)
            val sub = s.melBars / 4
            val subSteps = sub * 16
            val ad = genDurs(r, subSteps)
            s.melAd = ad
            s.melA = genPitch(r, ad.size, 7)
            val bd = genDurs(r, subSteps)
            s.melBd = bd
            s.melB = genPitch(r, bd.size, if (r.nextBoolean()) 9 else 5)
            if (melItem != null) {
                val stp = melItem.steps
                if (stp != null && stp.isNotEmpty()) {
                    val dl = ArrayList<Int>()
                    val pl = ArrayList<Int>()
                    var rem = subSteps
                    for (e in stp) {
                        if (e.size < 2 || rem <= 0) continue
                        var d = (e[1] / 4) * 4
                        if (d < 4) d = 4
                        if (d > 16) d = 16
                        if (d > rem) d = rem
                        dl.add(d)
                        pl.add((7 + e[0]).coerceIn(4, 10))
                        rem -= d
                    }
                    if (rem > 0 && dl.isNotEmpty()) dl[dl.size - 1] = dl[dl.size - 1] + rem
                    if (dl.size >= 2) {
                        s.melAd = IntArray(dl.size) { dl[it] }
                        s.melA = IntArray(pl.size) { pl[it] }
                        s.melNum = melItem.num
                    }
                }
            }

            // モジュール（Riley）：2〜3 の声が、それぞれの歩みで 6〜16 のモジュールを進む
            var avg = 4
            if (mood == 1) avg = 6 else if (mood == 2) avg = 3
            var mn = (len + avg / 2) / avg
            if (mn < 6) mn = 6
            if (mn > 16) mn = 16
            var gm: Array<IntArray>? = null
            if (modItem != null) {
                val ms = modItem.steps
                if (ms != null && ms.size >= 6) {
                    gm = Array(minOf(ms.size, 16)) { i ->
                        IntArray(16) { k -> if (k < ms[i].size) ms[i][k].coerceIn(-1, 5) else -1 }
                    }
                    s.modNum = modItem.num
                }
            }
            s.mods = gm ?: genModules(r, mn)
            val rr = arrayOf(intArrayOf(3, 4, 4, 6), intArrayOf(4, 6, 8, 5), intArrayOf(5, 7, 8, 9))
            val ml = s.mods.size
            s.modAt = Array(3) { v ->
                val a = IntArray(len + 1)
                var idx = 0
                var left = 0
                for (b in 0..len) {
                    if (left <= 0) {
                        var rp = rr[v][r.nextInt(4)]
                        if (mood == 1) rp = rp * 3 / 2
                        if (mood == 2 && rp > 2) rp -= 1
                        left = rp
                        if (b > 0 && idx < ml - 1) idx++
                    }
                    a[b] = idx
                    left--
                }
                a
            }

            // 層（トラック）：ふつうは st 小節ごとに 1 つ入る（8〜16 小節）。ときどき途中で抜ける
            val t = s.tracks
            fun add(role: Int, ty: Int, slot: Int, from: Int, oct: Int, lvl: Float, pan: Float, aux: Int) {
                if (from >= len - 4) return
                var to = len
                if (from > 0 && len >= 40 && to - from >= 24 && r.nextInt(4) == 0) to = len - 8 * (1 + r.nextInt(2))
                t.add(Trk15(role, ty, slot, from, to, oct, lvl, pan, aux))
            }
            when (rec) {
                0 -> {
                    add(R15.PULSE, 4, 22, 0, 0, 1f, -0.25f, 0)
                    add(R15.PULSE, 2, 22, st, 0, 0.7f, 0.3f, 1)
                    add(R15.CANON, 4, 18, 2 * st, 12, 0.8f, 0.45f, 0)
                    add(R15.BASS, 12, 20, 3 * st, -24, 1f, 0f, 0)
                }
                1 -> {
                    add(R15.CANON, 6, 18, 0, 0, 1f, -0.5f, 0)
                    add(R15.CANON, 6, 19, st, 0, 1f, 0.5f, 1)
                    add(R15.CANON, 6, 20, 2 * st, 0, 1f, 0f, 2)
                    add(R15.CANON, 6, 20, 3 * st, -12, 0.9f, 0.25f, 3)
                    add(R15.BASS, 6, 22, 4 * st, -24, 1f, 0f, 1)
                    add(R15.STRUM, 6, 22, 5 * st, 0, 0.9f, 0.1f, 0)
                }
                2 -> {
                    add(R15.PHASE, 7, 18, 0, 0, 1f, -0.5f, 0)
                    add(R15.PHASE, 7, 19, 0, 0, 1f, 0.5f, 1)
                    add(R15.PAD, 10, 22, 2 * st, -12, 0.8f, 0f, 0)
                }
                3 -> {
                    add(R15.ARP, 7, 18, 0, 0, 1f, -0.3f, r.nextInt(3))
                    add(R15.ARP3, 7, 19, st / 2, 12, 0.9f, 0.3f, r.nextInt(3))
                    add(R15.BASS, 12, 20, 2 * st, -24, 0.9f, 0f, 0)
                    add(R15.PAD, 10, 22, 3 * st, 0, 0.8f, 0f, 0)
                }
                4 -> {
                    add(R15.ADD, 2, 18, 0, 0, 1f, -0.3f, 0)
                    add(R15.ADD, 3, 19, 2 * st, 12, 0.8f, 0.3f, 1)
                    add(R15.WOOD, 11, 22, st, 0, 0.7f, 0f, 0)
                }
                5 -> {
                    add(R15.TOP, 4, 22, 0, 0, 1f, 0f, 0)
                    add(R15.MOD, vt[0], 18, 0, 0, 1f, -0.4f, 0)
                    add(R15.MOD, vt[1], 19, st, 0, 1f, 0.4f, 1)
                    add(R15.MOD, vt[2], 20, 2 * st, 12, 0.8f, 0f, 2)
                }
                6 -> {
                    add(R15.CURVED, 7, 18, 0, 0, 1f, -0.3f, 0)
                    add(R15.CURVED, 4, 19, 2 * st, 12, 0.7f, 0.3f, 3)
                    add(R15.DRONE, 12, 22, 0, -12, 1f, 0f, 0)
                }
                7 -> {
                    add(R15.TT, 7, 18, 0, 0, 1f, -0.2f, 0)
                    if (melAllowed) add(R15.TM, 7, 21, st, 0, 1f, 0.2f, 0)
                    add(R15.PAD, 10, 22, 2 * st, -12, 0.7f, 0f, 0)
                }
                8 -> {
                    add(R15.SHIM, 10, 18, 0, 0, 1f, -0.3f, 0)
                    add(R15.WOOD, 11, 19, st, 0, 0.8f, 0f, 0)
                    add(R15.SHIM, 10, 20, 2 * st, 12, 0.7f, 0.4f, 1)
                }
                9 -> {
                    if (r.nextBoolean()) add(R15.PULSE, 4, 22, 2 * st, 0, 0.7f, 0f, 0)
                }
                10 -> {
                    add(R15.ARPB, 13, 18, 0, 0, 1f, -0.2f, 0)
                    add(R15.PAD, 10, 22, (len * 15 / 100 / 8) * 8, -12, 0.8f, 0f, 0)
                    add(R15.ARPB, 7, 19, (len * 35 / 100 / 8) * 8, 12, 0.7f, 0.4f, 1)
                    add(R15.DRONE, 12, 20, (len * 50 / 100 / 8) * 8, -12, 0.9f, 0f, 0)
                }
                else -> {
                    if (melAllowed) add(R15.MOTIF, if (r.nextBoolean()) 8 else 9, 21, 0, 12, 1f, 0.15f, 0)
                    add(R15.PAD, 10, 22, 0, -12, 0.9f, 0f, 0)
                    add(R15.PAD, 10, 20, st, 0, 0.6f, 0.3f, 1)
                }
            }
            // 余った層（パルス）：まだ使っていなければ、ときどき足す
            if (rec != 0 && rec != 7 && rec != 11 && rec != 2 && mood != 5 && r.nextInt(3) == 0) {
                var used = false
                for (x in t) if (x.slot == 22) used = true
                if (!used) add(R15.PULSE, if (r.nextBoolean()) 2 else 4, 22, 2 * st, 0, 0.6f, 0f, 1)
            }
            // 主旋律：テクスチャができてから入り、1〜3 分で抜ける。おやすみは少なめ
            val pm = if (mood == 5) 0.25f else if (mood == 1) 0.35f else 0.55f
            s.melOn = melAllowed && rec != 7 && rec != 11 && r.nextFloat() < pm
            if (s.melOn) {
                var from = if (len >= 48) 16 else 8
                if (mood == 1) from += 8
                var stay = 8 * (4 + r.nextInt(8))
                if (from + stay > len - 8) stay = ((len - 8 - from) / 8) * 8
                if (stay >= 16 && from < len - 16) t.add(Trk15(R15.MEL, melTy.coerceIn(0, 3), 21, from, from + stay, 0, 1f, 0.1f, 0))
                else s.melOn = false
            }
            if (mood == 5 && t.size > 3) while (t.size > 3) t.removeAt(t.size - 1)
            return s
        }
    }
}

/** セルの演奏データ（v15）：トラックごとに 1 小節ぶんの音を作る */
object Gen15 {
    private val CT = arrayOf(
        intArrayOf(0, 3, 7, 10), intArrayOf(0, 4, 7, 11), intArrayOf(0, 5, 7, 10), intArrayOf(0, 4, 7, 10), intArrayOf(0, 3, 7, 9)
    )
    private val SHP = arrayOf(intArrayOf(0, 2, 4, 2, 0, 2, 4, 5), intArrayOf(0, 1, 3, 4, 3, 1, 0, 2), intArrayOf(0, 2, 3, 5, 3, 2, 0, 1))
    private val SH3 = arrayOf(
        intArrayOf(0, 2, 4, 5, 4, 2, 0, 2, 4, 5, 4, 2),
        intArrayOf(0, 1, 2, 4, 2, 1, 0, 1, 2, 4, 2, 1),
        intArrayOf(5, 3, 2, 0, 2, 3, 5, 3, 2, 0, 2, 3)
    )
    private val SH16 = intArrayOf(0, 2, 4, 5, 4, 2, 0, 1, 3, 4, 5, 4, 3, 1, 2, 3)
    private val DEC = floatArrayOf(0f, 0.6f, 0.12f, 0.4f, 0.22f, 0.3f, 0.3f, 0.7f, 0.5f, 0.25f, 0.8f, 0.1f, 0.5f, 0.18f)

    fun note(pc: Int, q: Int, oct: Int, deg: Int): Int {
        val pool = Chord14.POOL[q.coerceIn(0, 4)]
        return Min14.cellBase(pc, oct) + pool[((deg % 6) + 6) % 6] + 12 * Math.floorDiv(deg, 6)
    }

    fun tone(pc: Int, q: Int, oct: Int, i: Int): Int {
        val ct = CT[q.coerceIn(0, 4)]
        return Min14.cellBase(pc, oct) + ct[((i % 4) + 4) % 4] + 12 * Math.floorDiv(i, 4)
    }

    private fun swell(sc: Sec15, k: Int, pos: Float): Float {
        val kk = k and 3
        val x = pos / sc.swP[kk] + sc.swPh[kk]
        val c = cos(2.0 * PI * x).toFloat()
        return 0.35f + 0.65f * (0.5f - 0.5f * c)
    }

    private fun ev(out: ArrayList<Ev10>, t: Int, ty: Int, vel: Float, pan: Float, midi: Int, dec: Float, bright: Float, att: Float, slot: Int, gate: Int) {
        out.add(Ev10(t, Ev10.V15, ty, vel, pan, mf8(midi), dec, bright, att, slot.toFloat(), 0f, gate, null))
    }

    private fun isChordTone(midi: Int, pc: Int, q: Int): Boolean {
        val d = (((midi - pc) % 12) + 12) % 12
        for (x in CT[q.coerceIn(0, 4)]) if (x == d) return true
        return false
    }

    /** 強拍の音は、その小節の和音の音に寄せる（音階の番号 4〜10 の中で一番近いもの） */
    private fun snap(sc: Sec15, idx: Int, pc: Int, q: Int): Int {
        for (d in 0..3) {
            val a = idx + d
            val b = idx - d
            if (a <= 10 && isChordTone(Sec15.scaleMidi(sc, a), pc, q)) return a
            if (b >= 4 && isChordTone(Sec15.scaleMidi(sc, b), pc, q)) return b
        }
        return idx
    }

    fun bar(p: Plan10, b: Int, t0: Int, bs: Double, out: ArrayList<Ev10>) {
        val sc = p.sec15 ?: return
        val s14 = p.sec ?: return
        val rb = b - sc.startBar
        if (rb < 0 || rb >= sc.len) return
        val g0 = p.cellGain14()
        if (g0 <= 0f) return
        val step = bs / 16.0
        val pc = s14.pcAt(b)
        val q = s14.qAt(b)
        val lb = if (s14.loopBars < 1) 1 else s14.loopBars
        val chStart = rb % lb == 0
        val lastBar = rb == sc.len - 1
        val sw = p.swing.toDouble()
        val barSec = (bs / Dsp.SRD).toFloat()
        for (tr in sc.tracks) {
            if (rb < tr.from || rb >= tr.to) continue
            val ri = rb - tr.from
            var fade = if (ri < 2) 0.55f + 0.225f * ri else 1f
            val ro = tr.to - 1 - rb
            if (ro < 2) fade *= 0.5f + 0.25f * ro
            if (lastBar) fade *= 0.3f
            val g = g0 * tr.lvl * fade
            val ty = tr.ty
            val dec = DEC[if (ty in 0..13) ty else 4]
            when (tr.role) {
                R15.PULSE -> {
                    val inc = if (tr.aux >= 2) 1 else 2
                    var s = 0
                    while (s < 16) {
                        val k = (rb * 16 + s) / inc
                        val sv = swell(sc, tr.aux, rb + s / 16f)
                        val tn = intArrayOf(0, 2, 1, 2)[k % 4]
                        val acc = if (k % 4 == 0) 1f else 0.85f
                        val tt = (t0 + s * step + (if ((s and 1) == 1) sw * step else 0.0)).toInt()
                        ev(out, tt, ty, 0.34f * g * sv * acc, tr.pan, tone(pc, q, tr.oct, tn), dec, 0.5f, 0f, tr.slot, (step * inc * 0.9).toInt())
                        s += inc
                    }
                }
                R15.ARP -> {
                    val sh = SHP[tr.aux % 3]
                    var s = 0
                    while (s < 16) {
                        val d = sh[s / 2]
                        val tt = (t0 + s * step + (if ((s and 1) == 1) sw * step else 0.0)).toInt()
                        ev(out, tt, ty, 0.42f * g * (0.9f + 0.1f * h10(b, s, 51)), tr.pan, note(pc, q, tr.oct, d), dec, 0.6f, 0f, tr.slot, (step * 2.4).toInt())
                        s += 2
                    }
                }
                R15.ARP3 -> {
                    val sh = SH3[tr.aux % 3]
                    for (i in 0 until 12) {
                        val tt = (t0 + bs * i / 12.0).toInt()
                        ev(out, tt, ty, 0.36f * g * (if (i % 3 == 0) 1f else 0.82f), tr.pan, note(pc, q, tr.oct, sh[i]), dec, 0.6f, 0f, tr.slot, (bs / 12.0 * 2.2).toInt())
                    }
                }
                R15.MOD -> {
                    val v = tr.aux.coerceIn(0, 2)
                    val ma = sc.modAt[v]
                    val mi = ma[if (ri < ma.size) ri else ma.size - 1].coerceIn(0, sc.mods.size - 1)
                    val md = sc.mods[mi]
                    for (s in 0 until 16) {
                        val d = md[s]
                        if (d < 0) continue
                        val tt = (t0 + s * step + (if ((s and 1) == 1) sw * step else 0.0)).toInt()
                        ev(out, tt, ty, 0.46f * g * (if (s % 4 == 0) 1f else 0.85f) * (0.94f + 0.12f * h10(b, s, 60 + v)), tr.pan, note(pc, q, tr.oct, d), dec, 0.6f, 0f, tr.slot, (step * 2.2).toInt())
                    }
                }
                R15.CANON -> {
                    val f = if (rb >= sc.figChange) sc.fig2 else sc.fig
                    val off = tr.aux * 3
                    for (s in 0 until 16) {
                        val d = f[(rb * 16 + s + off) % 12]
                        if (d < 0) continue
                        val tt = (t0 + s * step).toInt()
                        ev(out, tt, ty, 0.44f * g * (if (((rb * 16 + s + off) % 12) % 3 == 0) 1f else 0.82f), tr.pan, note(pc, q, tr.oct, d), dec, 0.7f, 0f, tr.slot, (step * 2.0).toInt())
                    }
                }
                R15.PHASE -> {
                    val f = if (rb >= sc.figChange) sc.fig2 else sc.fig
                    val per = sc.lockBars + 1
                    val k = if (rb / per > 12) 12 else rb / per
                    val drift = tr.aux == 1 && rb % per == sc.lockBars && k < 12
                    val kk = if (tr.aux == 1) k else 0
                    for (s in 0 until 16) {
                        val d = f[(rb * 16 + s + kk) % 12]
                        if (d < 0) continue
                        val tt = if (drift) (t0 + s * step * 15.0 / 16.0).toInt() else (t0 + s * step).toInt()
                        ev(out, tt, ty, 0.46f * g, tr.pan, note(pc, q, tr.oct, d), dec, 0.6f, 0f, tr.slot, (step * 1.8).toInt())
                    }
                }
                R15.ADD -> {
                    val nF = 7
                    val stage = rb / 2
                    val fi = (stage / nF + tr.aux) % sc.addFigs.size
                    val cnt = stage % nF + 1
                    val f = sc.addFigs[fi]
                    for (s in 0 until 16) {
                        val d = f[(rb * 16 + s) % cnt]
                        if (d < 0) continue
                        val tt = (t0 + s * step).toInt()
                        ev(out, tt, ty, 0.24f * g * (if (s % 4 == 0) 1f else 0.82f), tr.pan, note(pc, q, tr.oct, d), 0.07f, 0.5f, 0f, tr.slot, (step * 1.7).toInt())
                    }
                }
                R15.BASS -> {
                    if (tr.aux == 0) {
                        if (chStart) {
                            val sv = swell(sc, 3, rb.toFloat())
                            ev(out, t0, ty, 0.40f * g * sv, 0f, tone(pc, q, tr.oct, 0), 0.5f, 0.3f, barSec * lb * 0.45f, tr.slot, (bs * lb * 0.97).toInt())
                        }
                    } else {
                        var s = 0
                        while (s < 16) {
                            ev(out, (t0 + s * step).toInt(), ty, 0.30f * g * (if (s == 0) 1f else 0.8f), 0f, tone(pc, q, tr.oct, 0), 0.3f, 0.3f, 0f, tr.slot, (step * 3).toInt())
                            s += 4
                        }
                    }
                }
                R15.TM -> {
                    for (h in 0 until 2) {
                        val idx = sc.tintM[(rb * 2 + h) % sc.tintM.size]
                        ev(out, (t0 + 8 * h * step).toInt(), ty, 0.36f * g, tr.pan, Sec15.scaleMidi(sc, idx), 0.9f, 0.5f, 0f, tr.slot, (step * 7.6).toInt())
                    }
                }
                R15.TT -> {
                    val tp = Sec15.tonicMidi(sc.keyPc)
                    for (j in 0 until 4) {
                        val idx = sc.tintM[(rb * 2 + j / 2) % sc.tintM.size]
                        val mm = Sec15.scaleMidi(sc, idx)
                        var found = 0
                        var m = mm - 1
                        var pick = mm - 12
                        val want = j % 3
                        while (m >= mm - 20) {
                            val d = (((m - tp) % 12) + 12) % 12
                            if (d == 0 || d == 3 || d == 7) {
                                pick = m
                                if (found == want) break
                                found++
                            }
                            m--
                        }
                        ev(out, (t0 + 4 * j * step).toInt(), ty, 0.30f * g, tr.pan, pick, 0.8f, 0.5f, 0f, tr.slot, (step * 3.6).toInt())
                    }
                }
                R15.PAD, R15.DRONE -> {
                    if (chStart) {
                        val cnt = if (tr.role == R15.DRONE) 2 else 3
                        for (i in 0 until cnt) {
                            val ii = if (tr.role == R15.DRONE) i * 2 else i
                            val sv = swell(sc, 2, rb.toFloat())
                            ev(
                                out, t0, ty, (if (tr.role == R15.DRONE) 0.22f else 0.17f) * g * sv, tr.pan + (i - 1) * 0.3f,
                                tone(pc, q, tr.oct, ii), 0.9f, 0.4f, if (tr.role == R15.DRONE) barSec * lb * 0.5f else 0.9f, tr.slot, (bs * lb * 0.98).toInt()
                            )
                        }
                    }
                }
                R15.WOOD -> {
                    for (s in 0 until 16) {
                        if (sc.woodPat[s] == 0) continue
                        ev(out, (t0 + s * step).toInt(), ty, 0.20f * g * (if (s % 4 == 0) 1f else 0.8f), tr.pan, 88 + (s % 3) * 2, 0.04f, 0.5f, 0f, tr.slot, 0)
                    }
                }
                R15.SHIM -> {
                    val texA = ((rb / 8) + tr.aux) % 2 == 0
                    if (texA) {
                        if (chStart) {
                            for (i in 0 until 3) {
                                ev(out, t0, ty, 0.15f * g, tr.pan + (i - 1) * 0.3f, tone(pc, q, tr.oct, i), 0.7f, 0.5f, 0.6f, tr.slot, (bs * lb * 0.98).toInt())
                            }
                        }
                    } else {
                        for (s in 0 until 16) {
                            ev(out, (t0 + s * step).toInt(), ty, 0.11f * g, tr.pan, tone(pc, q, tr.oct, 1 + (s and 1)), 0.1f, 0.5f, 0.02f, tr.slot, (step * 1.4).toInt())
                        }
                    }
                }
                R15.ARPB -> {
                    val prog = rb.toFloat() / (if (sc.len < 1) 1 else sc.len)
                    val pk = if (prog > 0.85f) 1f - (prog - 0.85f) * 3f else 1f
                    val br = 0.15f + 0.85f * prog
                    for (s in 0 until 16) {
                        val tt = (t0 + s * step).toInt()
                        ev(out, tt, ty, 0.30f * g * pk * (if (s % 4 == 0) 1f else 0.85f), tr.pan, note(pc, q, tr.oct, SH16[s]), dec, br, 0f, tr.slot, (step * 1.5).toInt())
                    }
                }
                R15.MOTIF -> {
                    val cb = rb % 2
                    var i = 0
                    while (i + 1 < sc.motif.size) {
                        val stp = sc.motif[i]
                        if (stp / 16 == cb) {
                            ev(out, (t0 + (stp % 16) * step).toInt(), ty, 0.46f * g, tr.pan, note(pc, q, tr.oct, sc.motif[i + 1]), 0.9f, 0.6f, 0f, tr.slot, (step * 3).toInt())
                        }
                        i += 2
                    }
                }
                R15.STRUM -> {
                    if (rb % 2 == 0) {
                        for (i in 0 until 4) ev(out, (t0 + i * step * 0.7).toInt(), ty, 0.26f * g, tr.pan, tone(pc, q, tr.oct, i), 0.8f, 0.5f, 0f, tr.slot, 0)
                    }
                }
                R15.CURVED -> {
                    val dt = (step * 3).toInt()
                    for (s in 0 until 16) {
                        val m = rb * 16 + s
                        if (m % 7 == tr.aux % 7) continue
                        val d = sc.cc[m % sc.cc.size]
                        val tt = (t0 + s * step).toInt()
                        val mid = note(pc, q, tr.oct, d)
                        val v = 0.28f * g * (if (s % 4 == 0) 1f else 0.85f)
                        ev(out, tt, ty, v, tr.pan, mid, dec, 0.6f, 0f, tr.slot, (step * 1.8).toInt())
                        ev(out, tt + dt, ty, v * 0.5f, -tr.pan, mid, dec, 0.5f, 0f, tr.slot, (step * 1.8).toInt())
                        ev(out, tt + 2 * dt, ty, v * 0.25f, tr.pan, mid, dec, 0.4f, 0f, tr.slot, (step * 1.8).toInt())
                    }
                }
                R15.TOP -> {
                    var s = 0
                    while (s < 16) {
                        ev(out, (t0 + s * step + (if ((s and 1) == 1) sw * step else 0.0)).toInt(), ty, 0.20f * g * (if (s % 4 == 0) 1f else 0.8f), 0f, sc.topNote, 0.18f, 0.5f, 0f, tr.slot, (step * 1.8).toInt())
                        s += 2
                    }
                }
                R15.MEL -> melody(sc, tr, p, b, rb, t0, step, pc, q, g, out)
            }
        }
    }

    /** 主旋律：AABA か AA'BA'（変奏つき）。強拍は和音の音に寄せる */
    private fun melody(sc: Sec15, tr: Trk15, p: Plan10, b: Int, rb: Int, t0: Int, step: Double, pc: Int, q: Int, g: Float, out: ArrayList<Ev10>) {
        val ri = rb - tr.from
        val mb = sc.melBars
        val sub = mb / 4
        val pIdx = ri / mb
        val w = ri % mb
        val si = w / sub
        val sw = w % sub
        val isB = si == 2
        val variant = when {
            si == 1 && sc.melForm == 1 -> 1
            si == 3 && sc.melForm == 1 -> 2
            si == 3 && pIdx % 2 == 1 -> 3
            else -> 0
        }
        val dur = if (isB) sc.melBd else sc.melAd
        val pit = if (isB) sc.melB else sc.melA
        val n = dur.size
        val shift = if (variant == 2) 4 else 0
        val octDown = if (pIdx % 3 == 2) -12 else 0
        var pos = shift
        for (k in 0 until n) {
            var d = dur[k]
            var idx = pit[k]
            val subSteps = sub * 16
            if (pos >= subSteps) break
            if (k == n - 1) {
                if (variant == 3) idx = (idx + (if (idx > 7) -1 else 1)).coerceIn(4, 10)
                if (pos + d > subSteps) d = subSteps - pos
            }
            if (pos + d > subSteps) d = subSteps - pos
            if (d < 2) break
            val barIn = pos / 16
            if (barIn == sw) {
                val sInBar = pos % 16
                val strong = sInBar % 8 == 0
                val ii = if (strong) snap(sc, idx, pc, q) else idx
                val midi = Sec15.scaleMidi(sc, ii) + octDown
                val tt = (t0 + sInBar * step).toInt()
                val vel = 0.40f * g * (if (strong) 1f else 0.88f)
                if (variant == 1 && k == n - 1 && d >= 8) {
                    ev(out, tt, tr.ty, vel, tr.pan, midi, 0.7f, 0.5f, 0f, 21, (step * (d - 4) * 0.96).toInt())
                    val m2 = Sec15.scaleMidi(sc, (ii + 1).coerceAtMost(11)) + octDown
                    ev(out, (t0 + (sInBar + d - 4) * step).toInt(), tr.ty, vel * 0.8f, tr.pan, m2, 0.7f, 0.5f, 0f, 21, (step * 3.8).toInt())
                } else {
                    ev(out, tt, tr.ty, vel, tr.pan, midi, 0.7f, 0.5f, 0f, 21, (step * d * 0.96).toInt())
                }
            }
            pos += d
        }
    }

    /** 画面用：この小節の、スロットごとの 16 ステップ（音のあるところが 2） */
    fun stepsOf(p: Plan10, b: Int, slot: Int): IntArray {
        val sc = p.sec15
        val r = IntArray(16)
        if (sc == null) return r
        val tmp = ArrayList<Ev10>()
        bar(p, b, 0, 1600.0, tmp)
        for (e in tmp) {
            if (e.x5.toInt() != slot) continue
            val s = (e.t / 100).coerceIn(0, 15)
            r[s] = 2
        }
        return r
    }
}
