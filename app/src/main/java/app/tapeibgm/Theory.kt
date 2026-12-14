package app.tapeibgm

/** 音名・コードの種類・ローマ数字（度数）の読み取り */
object Theory {
    private val SHARP = arrayOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")
    private val FLAT = arrayOf("C", "Db", "D", "Eb", "E", "F", "Gb", "G", "Ab", "A", "Bb", "B")

    fun noteName(pc: Int, flats: Boolean): String {
        val p = ((pc % 12) + 12) % 12
        return if (flats) FLAT[p] else SHARP[p]
    }

    /** そのキーで♭表記を使うか（平行調の長調で決める） */
    fun useFlats(tonic: Int, minor: Boolean): Boolean {
        val major = if (minor) (tonic + 3) % 12 else tonic
        return major == 5 || major == 10 || major == 3 || major == 8 || major == 1 || major == 6
    }

    /** コードの種類 → ルートからの音程（半音）。9 度以上は 12 を超えて書く */
    private val QUALS: Map<String, IntArray> = mapOf(
        "" to intArrayOf(0, 4, 7),
        "m" to intArrayOf(0, 3, 7),
        "dim" to intArrayOf(0, 3, 6),
        "sus4" to intArrayOf(0, 5, 7),
        "M7" to intArrayOf(0, 4, 7, 11),
        "m7" to intArrayOf(0, 3, 7, 10),
        "7" to intArrayOf(0, 4, 7, 10),
        "m7b5" to intArrayOf(0, 3, 6, 10),
        "dim7" to intArrayOf(0, 3, 6, 9),
        "6" to intArrayOf(0, 4, 7, 9),
        "m6" to intArrayOf(0, 3, 7, 9),
        "9" to intArrayOf(0, 4, 7, 10, 14),
        "M9" to intArrayOf(0, 4, 7, 11, 14),
        "m9" to intArrayOf(0, 3, 7, 10, 14),
        "7sus4" to intArrayOf(0, 5, 7, 10),
        "13" to intArrayOf(0, 4, 7, 10, 14, 21),
        "7b9" to intArrayOf(0, 4, 7, 10, 13),
        "add9" to intArrayOf(0, 4, 7, 14),
        "mM7" to intArrayOf(0, 3, 7, 11),
        "m11" to intArrayOf(0, 3, 7, 10, 14, 17),
        "7#9" to intArrayOf(0, 4, 7, 10, 15),
        "7#11" to intArrayOf(0, 4, 7, 10, 18),
        "M7#11" to intArrayOf(0, 4, 7, 11, 18),
        "7b13" to intArrayOf(0, 4, 7, 10, 20),
        // v2 で追加（旧い曲に影響しない）
        "sus2" to intArrayOf(0, 2, 7),
        "69" to intArrayOf(0, 4, 7, 9, 14),
        "9sus4" to intArrayOf(0, 5, 7, 10, 14),
        "aug" to intArrayOf(0, 4, 8),
        "m7add11" to intArrayOf(0, 3, 7, 10, 17),
        "M7sus2" to intArrayOf(0, 2, 7, 11),
        "7alt" to intArrayOf(0, 4, 10, 13, 20),
        "5" to intArrayOf(0, 7, 12)
    )

    private val DEFAULT_Q = intArrayOf(0, 4, 7, 11)

    fun intervals(q: String): IntArray = QUALS[q] ?: DEFAULT_Q

    /** コードのやさしい一言（響きの特徴） */
    fun nuance(q: String): String = when (q) {
        "M7" -> "透明感のある、おしゃれな響き"
        "m7" -> "やわらかく、少し切ない"
        "7" -> "次へ進みたくなる、ブルージーな緊張"
        "m7b5" -> "影のある不安定さ"
        "dim7" -> "ふわっと通り抜ける経過の色"
        "6" -> "安心感のある明るさ"
        "m6" -> "切なさと品のよさ"
        "9" -> "こなれた大人っぽい張り"
        "M9" -> "とろけるような上品さ"
        "m9" -> "深く落ち着いたムード"
        "7sus4" -> "解決を待つ、宙ぶらりんの時間"
        "13" -> "ジャジーで厚みのある緊張"
        "7b9" -> "影のある強い緊張"
        "add9" -> "きらきらした開放感"
        "mM7" -> "ミステリアスな陰り"
        "m11" -> "広がりのある深い響き"
        "7#9" -> "ファンキーで荒っぽい緊張"
        "7#11" -> "浮遊感のあるドミナント"
        "M7#11" -> "夢見るような浮遊感（リディアン）"
        "7b13" -> "ほろ苦い緊張"
        "" -> "素直でまっすぐな響き"
        "m" -> "素朴な切なさ"
        "dim" -> "不安定な通り道"
        "sus4" -> "解決を待つ静けさ"
        "sus2" -> "開けた、澄んだ宙づり"
        "69" -> "おだやかで洗練された明るさ"
        "9sus4" -> "ソウルフルに宙に浮く響き"
        "aug" -> "ふくらんで先へ進みたくなる響き"
        "m7add11" -> "ひんやり広がるモーダルな響き"
        "M7sus2" -> "透きとおった静かな浮遊感"
        "7alt" -> "ねじれた強い緊張（オルタード）"
        "5" -> "力強い、芯だけの響き"
        else -> "やわらかい響き"
    }

    /** bass が 0 以上なら、ルートとは別の音をベースに置く（ペダルポイント・分数コード） */
    class Chord(val root: Int, val qual: String, val bass: Int = -1) {
        fun symbol(flats: Boolean): String =
            noteName(root, flats) + qual + (if (bass >= 0 && bass != root) "/" + noteName(bass, flats) else "")

        /** ベースが弾く音（ピッチクラス） */
        fun bassPc(): Int = if (bass >= 0) bass else root

        /** 構成音（ピッチクラス、重複なし） */
        fun pcs(): IntArray {
            val iv = intervals(qual)
            val out = ArrayList<Int>()
            for (x in iv) {
                val p = (root + x) % 12
                if (!out.contains(p)) out.add(p)
            }
            return out.toIntArray()
        }
    }

    /** ローマ数字 1 個の読み取り結果。semis はキーのトニックからの半音、rootSemis はコードのルート */
    class Roman(
        val label: String, val semis: Int, val qual: String, val secondary: Boolean, val rootSemis: Int,
        val bassSemis: Int = -1
    )

    private val NUM = mapOf("I" to 0, "II" to 2, "III" to 4, "IV" to 5, "V" to 7, "VI" to 9, "VII" to 11)

    private fun parseNum(s: String): Int {
        var i = 0
        var acc = 0
        while (i < s.length && (s[i] == 'b' || s[i] == '#')) {
            acc += if (s[i] == 'b') -1 else 1
            i++
        }
        val base = NUM[s.substring(i).uppercase()] ?: 0
        return base + acc
    }

    /** 例: "IVM7" "V7/ii" "bVII7" "#Idim7" */
    fun parseRoman(tok: String): Roman {
        var s = tok
        var bassTok: String? = null
        val ca = s.indexOf('^')
        if (ca >= 0) {
            bassTok = s.substring(ca + 1)
            s = s.substring(0, ca)
        }
        var tgt: String? = null
        val sl = s.indexOf('/')
        if (sl >= 0) {
            tgt = s.substring(sl + 1)
            s = s.substring(0, sl)
        }
        var i = 0
        var acc = 0
        while (i < s.length && (s[i] == 'b' || s[i] == '#')) {
            acc += if (s[i] == 'b') -1 else 1
            i++
        }
        val st = i
        while (i < s.length && (s[i] == 'I' || s[i] == 'V')) i++
        val numStr = s.substring(st, i)
        val qual = s.substring(i)
        val numeral = (NUM[numStr] ?: 0) + acc
        val root = if (tgt != null) parseNum(tgt) + numeral else numeral
        val bassSemis = if (bassTok != null) ((parseNum(bassTok) % 12) + 12) % 12 else -1
        return Roman(tok, ((numeral % 12) + 12) % 12, qual, tgt != null, ((root % 12) + 12) % 12, bassSemis)
    }

    /** ローマ数字（半音位置 → 表記） */
    private val ROMAN_OF = arrayOf("I", "bII", "II", "bIII", "III", "IV", "bV", "V", "bVI", "VI", "bVII", "VII")
    fun romanOf(semis: Int): String = ROMAN_OF[((semis % 12) + 12) % 12]

    /** コードの働き（ひとこと） */
    fun funcLabel(r: Roman, minor: Boolean): String {
        val q = r.qual
        val isDom = q.startsWith("7") || q == "9" || q == "13"
        val isMin = q.startsWith("m")
        if (r.secondary) return "セカンダリードミナント（一時的な転調感）"
        if (q.contains("dim")) return "パッシングディミニッシュ（つなぎ役）"
        return when (r.semis) {
            0 -> "トニック（安定・帰る場所）"
            1 -> if (isDom) "裏コード（Vの代わり）" else "ナポリ（劇的なサブドミナント）"
            2 -> if (isDom) "セカンダリードミナント（Vへ向かう）" else "サブドミナント（ツーファイブの入口）"
            3 -> if (minor) "トニック代理（平行調・明るい影）" else "借用和音（♭III・ほろ苦い色）"
            4 -> if (isDom) "セカンダリードミナント（VIへ向かう）" else "トニック代理（やさしい安定）"
            5 -> if (isMin) "サブドミナントマイナー（切なさ）" else "サブドミナント（広がり）"
            6 -> "経過・浮遊（♭V）"
            7 -> if (q.startsWith("7sus")) "ドミナント（溜めてから解決）"
            else if (isMin) "マイナードミナント（モーダルな揺れ）"
            else "ドミナント（解決へ向かう緊張）"
            8 -> if (minor) "サブドミナント代理（広がる切なさ）" else "借用和音（♭VI・壮大な切なさ）"
            9 -> if (isDom) "セカンダリードミナント（IIへ向かう）" else "トニック代理（やさしい安定）"
            10 -> if (isDom && !minor) "バックドア・ドミナント（Iへ入る別ルート）"
            else if (minor) "サブトニック（主和音へ向かう）"
            else "借用和音（♭VII・ひらける）"
            11 -> if (q.startsWith("m7b5")) "ドミナント代理（Vの代わり）" else "導音（Iへ引っぱる）"
            else -> ""
        }
    }

    /** 1 小節に収まるコード 1 個ぶんの情報 */
    class ChordSlot(
        val chord: Chord,
        val degree: String,
        val bar: Int,
        val startStep: Int,
        val lenSteps: Int,
        val func: String,
        val nuance: String,
        val index: Int
    )

    class ResolvedProg(val prog: Prog, val bars: Int, val slots: List<ChordSlot>) {
        val byBar: Array<List<ChordSlot>> = Array(bars) { b -> slots.filter { it.bar == b } }
    }

    /** 進行（ローマ数字）をキーのコードに直す。spb は 1 小節の 16 分ステップ数 */
    fun resolve(prog: Prog, tonic: Int, spb: Int): ResolvedProg {
        val barToks = prog.bars.trim().split(Regex("\\s+"))
        val slots = ArrayList<ChordSlot>()
        var idx = 0
        for (b in barToks.indices) {
            val cs = barToks[b].split(",")
            val len = spb / cs.size
            for (j in cs.indices) {
                val r = parseRoman(cs[j])
                val chord = Chord((tonic + r.rootSemis) % 12, r.qual, if (r.bassSemis >= 0) (tonic + r.bassSemis) % 12 else -1)
                val start = j * len
                val l = if (j == cs.size - 1) spb - start else len
                slots.add(ChordSlot(chord, cs[j].replace('^', '/'), b, start, l, funcLabel(r, prog.minor), nuance(r.qual), idx))
                idx++
            }
        }
        return ResolvedProg(prog, barToks.size, slots)
    }
}
