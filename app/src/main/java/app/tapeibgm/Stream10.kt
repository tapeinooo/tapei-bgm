package app.tapeibgm

import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

/**
 * v10：v9 の流れ（Stream9.kt のコピー）に、好みの学習・AI の指示・まれなネタ・すかすかの場面・ユークリッドのリズムを足した版（Plan10 / Gen10 / Stream10Renderer）。
 * v9 の Stream9.kt / Stream9Renderer.kt は一切変えない。
 * v8 の Stream8.kt / Stream8Renderer.kt は一切変えない。状態は Plan10.step(p)（8 小節＝1 フレーズごと）で (seed, p) だけから決まる。
 */
object Fl10 {
    const val N = 8
    const val KN = 14
    val ids = arrayOf("micro", "deep", "dub", "clicky", "hood", "rolling", "percussive", "acid")
    val ja = arrayOf(
        "ミニマル・ハウス", "ディープ・ミニマル", "ダブ・ミニマル", "クリッキー・ミニマル",
        "ジャッキング・ミニマル", "ローリング", "パーカッシブ", "アシッド寄り"
    )
    val shortJa = arrayOf("ミニマルハウス", "ディープ", "ダブ", "クリッキー", "ジャッキング", "ローリング", "パーカッシブ", "アシッド")
    val bpmLo = intArrayOf(118, 120, 117, 120, 122, 121, 119, 121)
    val bpmHi = intArrayOf(124, 126, 123, 126, 128, 127, 125, 127)
    val swingBase = floatArrayOf(0.10f, 0.02f, 0.05f, 0.03f, 0.07f, 0.04f, 0.08f, 0.06f)
    val stabPres = floatArrayOf(0.5f, 0.5f, 1.0f, 0.35f, 0.3f, 0.5f, 0.35f, 0.6f)
    val pickWt = floatArrayOf(0.2f, 0.2f, 0.15f, 0.15f, 0.05f, 0.18f, 0.15f, 0.12f)
    /** v17：ダーク・ミニマル。ディープ・ダブ・ローリング・クリッキー・パーカッシブを多めに（ジャッキング・アシッドは少なめ） */
    val pickWt17 = floatArrayOf(0.12f, 0.32f, 0.26f, 0.16f, 0.03f, 0.24f, 0.16f, 0.04f)

    // キック 0=タイト 1=ディープ 2=まるい 3=クリッキー 4=サブ長め 5=パンチ 6=ブーム 7=ドライ
    val kickAff0 = arrayOf(
        floatArrayOf(0.25f, 0.08f, 0.25f, 0.05f, 0.05f, 0.12f, 0.05f, 0.15f),
        floatArrayOf(0.05f, 0.30f, 0.18f, 0.02f, 0.20f, 0.02f, 0.20f, 0.03f),
        floatArrayOf(0.03f, 0.25f, 0.20f, 0.02f, 0.20f, 0.02f, 0.25f, 0.03f),
        floatArrayOf(0.25f, 0.03f, 0.08f, 0.30f, 0.02f, 0.15f, 0.02f, 0.15f),
        floatArrayOf(0.30f, 0.15f, 0.10f, 0.02f, 0.05f, 0.25f, 0.08f, 0.05f),
        floatArrayOf(0.15f, 0.12f, 0.18f, 0.05f, 0.10f, 0.12f, 0.10f, 0.18f),
        floatArrayOf(0.12f, 0.10f, 0.25f, 0.05f, 0.08f, 0.08f, 0.12f, 0.20f),
        floatArrayOf(0.20f, 0.10f, 0.12f, 0.08f, 0.05f, 0.25f, 0.05f, 0.15f)
    )

    val kickAffX = arrayOf(
        floatArrayOf(0.10f, 0.05f, 0.03f), floatArrayOf(0.10f, 0.02f, 0.25f), floatArrayOf(0.12f, 0.02f, 0.22f),
        floatArrayOf(0.05f, 0.15f, 0.02f), floatArrayOf(0.08f, 0.20f, 0.05f), floatArrayOf(0.10f, 0.10f, 0.05f),
        floatArrayOf(0.08f, 0.08f, 0.04f), floatArrayOf(0.05f, 0.18f, 0.05f)
    )

    fun cat(a: Array<FloatArray>, b: Array<FloatArray>): Array<FloatArray> = Array(a.size) { a[it] + b[it] }

    val kickAff = cat(kickAff0, kickAffX)

    // f0, f1 に足す Hz, 減衰, ピッチの時定数, クリック, ドライブ
    // 11 以降は v12 の重低音のキック（11=サブブーム 12=ランブル 13=ふかいまる 14=ダブのどすん 15=パンチ+サブ）
    val kickF0 = floatArrayOf(160f, 110f, 90f, 200f, 75f, 130f, 85f, 120f, 105f, 170f, 70f, 120f, 105f, 85f, 72f, 150f)
    val kickF1 = floatArrayOf(0f, 0f, 0f, 4f, 0f, 5f, 0f, 2f, 0f, 3f, 0f, 0f, 0f, 0f, 0f, 0f)
    val kickDec = floatArrayOf(0.20f, 0.30f, 0.26f, 0.16f, 0.38f, 0.18f, 0.34f, 0.12f, 0.22f, 0.17f, 0.5f, 0.10f, 0.22f, 0.26f, 0.17f, 0.11f)
    val kickTau = floatArrayOf(0.016f, 0.028f, 0.040f, 0.011f, 0.050f, 0.014f, 0.060f, 0.020f, 0.03f, 0.012f, 0.07f, 0.045f, 0.030f, 0.050f, 0.075f, 0.012f)
    val kickClk = floatArrayOf(0f, 0f, 0f, 18f, 0f, 0f, 0f, 0f, 0f, 10f, 0f, 0f, 3f, 0f, 0f, 8f)
    val kickDrv = floatArrayOf(0f, 0f, 0f, 0f, 0f, 0.5f, 0.25f, 0.15f, 0f, 0.7f, 0.1f, 0.12f, 0.30f, 0.05f, 0.22f, 0.45f)
    /** キックの声の種類（Ev10.ty）。0=ふつう 1=サブブーム 2=ランブル 3=まるい 4=どすん 5=パンチ+サブ。v11 までは 0 のまま */
    val kTy = intArrayOf(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 1, 2, 3, 4, 5)
    val kickJa = arrayOf(
        "タイト", "ディープ", "まるい", "クリッキー", "サブ長め", "パンチ", "ブーム", "ドライ", "ソフト", "ハード", "サブドロップ",
        "サブブーム", "ランブル", "ふかいまる", "ダブのどすん", "パンチとサブ"
    )
    val kickEn = arrayOf(
        "TIGHT", "DEEP", "ROUND", "CLICKY", "LONG SUB", "PUNCH", "BOOM", "DRY", "SOFT", "HARD", "SUB DROP",
        "SUB BOOM", "RUMBLE", "DEEP ROUND", "DUB THUD", "PUNCH SUB"
    )
    val kindJa = arrayOf("ハイハット", "オープンハット", "リム", "シェイカー", "タム", "クラップ", "メタル", "スナップ", "カウベル", "コンガ", "ハンドドラム", "ウッド", "チック", "ブラシ")
    val kindEn = arrayOf("HAT", "OPEN", "RIM", "SHAKE", "TOM", "CLAP", "METAL", "SNAP", "BELL", "CONGA", "HAND", "WOOD", "TICK", "BRUSH")
    val kindRank = intArrayOf(100, 96, 74, 92, 50, 80, 90, 76, 72, 58, 60, 70, 98, 86)
    val kindBand = intArrayOf(2, 2, 1, 2, 0, 1, 2, 1, 1, 1, 1, 1, 2, 2)
    val bassJa = arrayOf(
        "ローリング", "裏打ち", "シンコペ", "サブ", "アシッド", "FMプラック", "ロングノート", "跳ねるオクターブ", "ミニパルス", "ダーティ", "ダブ・サブ",
        "サブパルス", "やさしいリース", "ゆっくりサブ", "ドローン", "サブ・ロール"
    )
    val bassEn = arrayOf(
        "ROLLING", "OFFBEAT", "SYNCOPE", "SUB", "ACID", "FM PLUCK", "LONG", "OCTAVE", "MINI PULSE", "DIRTY", "DUB SUB",
        "SUB PULSE", "REESE", "SLOW SUB", "DRONE", "SUB ROLL"
    )
    val stabJa = arrayOf("ダブコード", "m9", "sus4", "オルガン風", "フィルタープラック", "ガラスFM", "ドミナント7", "5度オルガン", "ベルFM")
    val stabEn = arrayOf("DUB CHORD", "M9", "SUS4", "ORGAN", "FILTER PLUCK", "GLASS FM", "DOM7", "FIFTHS", "BELL FM")
    val netaJa = arrayOf("声の切れ端", "金属の音", "逆回しふう", "ノイズ", "ダブのサイレン")
    val netaEn = arrayOf("VOX BLIP", "METAL HIT", "REV SWELL", "NOISE", "SIREN")

    fun isClk(kind: Int): Boolean = kind == 2 || kind == 7 || kind == 8 || kind == 12

    // パーカッションの種類 0=ハット 1=オープン 2=リム 3=シェイカー 4=トム 5=クラップ 6=メタル 7=スナップ 8=カウベル 9=コンガ 10=ハンドドラム
    val kindAff0 = arrayOf(
        floatArrayOf(0.22f, 0.08f, 0.08f, 0.18f, 0.08f, 0.08f, 0.06f, 0.08f, 0.02f, 0.06f, 0.06f),
        floatArrayOf(0.14f, 0.22f, 0.03f, 0.10f, 0.20f, 0.06f, 0.05f, 0.02f, 0.02f, 0.10f, 0.06f),
        floatArrayOf(0.12f, 0.22f, 0.06f, 0.04f, 0.12f, 0.16f, 0.10f, 0.03f, 0.03f, 0.06f, 0.06f),
        floatArrayOf(0.16f, 0.03f, 0.10f, 0.16f, 0.04f, 0.08f, 0.10f, 0.20f, 0.05f, 0.04f, 0.04f),
        floatArrayOf(0.18f, 0.16f, 0.02f, 0.08f, 0.12f, 0.22f, 0.04f, 0.04f, 0.02f, 0.06f, 0.06f),
        floatArrayOf(0.22f, 0.10f, 0.03f, 0.22f, 0.06f, 0.06f, 0.06f, 0.04f, 0.02f, 0.10f, 0.09f),
        floatArrayOf(0.08f, 0.05f, 0.05f, 0.12f, 0.18f, 0.04f, 0.06f, 0.02f, 0.06f, 0.22f, 0.12f),
        floatArrayOf(0.18f, 0.12f, 0.04f, 0.12f, 0.08f, 0.12f, 0.10f, 0.06f, 0.08f, 0.04f, 0.06f)
    )

    val kindAffX = arrayOf(
        floatArrayOf(0.04f, 0.10f, 0.05f), floatArrayOf(0.03f, 0.04f, 0.08f), floatArrayOf(0.03f, 0.03f, 0.08f),
        floatArrayOf(0.08f, 0.12f, 0.03f), floatArrayOf(0.04f, 0.08f, 0.04f), floatArrayOf(0.04f, 0.08f, 0.06f),
        floatArrayOf(0.10f, 0.05f, 0.06f), floatArrayOf(0.05f, 0.08f, 0.04f)
    )
    val kindAff = cat(kindAff0, kindAffX)

    /** リム・スナップ・カウベル・チックは「クリック系」。同時に 1 本まで */
    val CLICK = intArrayOf(2, 7, 8, 12)

    // ベース 0=ローリング 1=裏打ち 2=シンコペ 3=サブ 4=アシッド 5=FM プラック 6=ロングノート 7=跳ねるオクターブ
    val bassAff0 = arrayOf(
        floatArrayOf(0.18f, 0.22f, 0.20f, 0.08f, 0.06f, 0.10f, 0.06f, 0.10f),
        floatArrayOf(0.05f, 0.15f, 0.15f, 0.25f, 0.02f, 0.05f, 0.30f, 0.03f),
        floatArrayOf(0.05f, 0.15f, 0.20f, 0.25f, 0.02f, 0.03f, 0.25f, 0.05f),
        floatArrayOf(0.12f, 0.15f, 0.20f, 0.05f, 0.08f, 0.25f, 0.02f, 0.13f),
        floatArrayOf(0.15f, 0.30f, 0.15f, 0.05f, 0.10f, 0.05f, 0.02f, 0.18f),
        floatArrayOf(0.45f, 0.10f, 0.10f, 0.05f, 0.05f, 0.05f, 0.02f, 0.18f),
        floatArrayOf(0.10f, 0.25f, 0.20f, 0.10f, 0.03f, 0.10f, 0.10f, 0.12f),
        floatArrayOf(0.15f, 0.05f, 0.10f, 0.02f, 0.45f, 0.08f, 0.02f, 0.13f)
    )
    val bassAffX = arrayOf(
        floatArrayOf(0.08f, 0.05f, 0.05f), floatArrayOf(0.08f, 0.03f, 0.15f), floatArrayOf(0.05f, 0.02f, 0.25f),
        floatArrayOf(0.12f, 0.08f, 0.02f), floatArrayOf(0.10f, 0.10f, 0.03f), floatArrayOf(0.05f, 0.10f, 0.03f),
        floatArrayOf(0.10f, 0.05f, 0.05f), floatArrayOf(0.05f, 0.15f, 0.02f)
    )
    val bassAff = cat(bassAff0, bassAffX)
    // 11 以降は v12 の重低音のベース（11=サブパルス 12=リース 13=ゆっくりサブ 14=ドローン 15=サブ・ロール）。声は Bass10 の ty 4〜8
    val bTop = floatArrayOf(900f, 800f, 750f, 400f, 1100f, 1000f, 450f, 900f, 700f, 1000f, 350f, 300f, 300f, 420f, 300f, 400f)
    val bLo = floatArrayOf(130f, 120f, 120f, 100f, 150f, 120f, 100f, 120f, 110f, 130f, 90f, 70f, 110f, 90f, 120f, 80f)
    val bAd = floatArrayOf(0.10f, 0.14f, 0.16f, 0.20f, 0.18f, 0.12f, 0.50f, 0.12f, 0.12f, 0.14f, 0.4f, 0.35f, 0.5f, 0.9f, 8.0f, 0.12f)
    val bCd = floatArrayOf(0.08f, 0.12f, 0.12f, 0.10f, 0.20f, 0.10f, 0.20f, 0.12f, 0.1f, 0.1f, 0.18f, 0.15f, 0.4f, 0.7f, 1.2f, 0.12f)
    val bLen = floatArrayOf(0.8f, 1.2f, 1.5f, 1.6f, 1.0f, 0.9f, 6f, 1.0f, 0.7f, 1.0f, 3.0f, 1.8f, 3.5f, 6f, 15f, 1.0f)
    val bTy = intArrayOf(0, 0, 0, 1, 2, 3, 1, 0, 1, 0, 1, 4, 5, 6, 7, 8)

    /** v12：サブ系のベース（1 オクターブ下の主音で鳴らす） */
    fun isSubBass(d: Int): Boolean = d >= 11

    // v12：味 × 設計の好み（11 列＝これまでの設計、続く 5 列＝重低音の新しい設計）。deep・dub・rolling に多め
    val kickAffLow = arrayOf(
        floatArrayOf(0.06f, 0.04f, 0.06f, 0.05f, 0.10f),
        floatArrayOf(0.18f, 0.16f, 0.20f, 0.08f, 0.03f),
        floatArrayOf(0.16f, 0.12f, 0.12f, 0.24f, 0.03f),
        floatArrayOf(0.02f, 0.02f, 0.03f, 0.02f, 0.12f),
        floatArrayOf(0.06f, 0.04f, 0.05f, 0.04f, 0.14f),
        floatArrayOf(0.10f, 0.20f, 0.08f, 0.06f, 0.08f),
        floatArrayOf(0.04f, 0.06f, 0.05f, 0.06f, 0.08f),
        floatArrayOf(0.05f, 0.06f, 0.04f, 0.03f, 0.10f)
    )
    val kickAff12 = cat(kickAff, kickAffLow)
    val bassAffLow = arrayOf(
        floatArrayOf(0.05f, 0.04f, 0.03f, 0.02f, 0.08f),
        floatArrayOf(0.10f, 0.10f, 0.18f, 0.18f, 0.06f),
        floatArrayOf(0.08f, 0.08f, 0.25f, 0.15f, 0.04f),
        floatArrayOf(0.06f, 0.03f, 0.02f, 0.01f, 0.06f),
        floatArrayOf(0.10f, 0.05f, 0.03f, 0.02f, 0.06f),
        floatArrayOf(0.06f, 0.10f, 0.06f, 0.08f, 0.30f),
        floatArrayOf(0.06f, 0.04f, 0.03f, 0.03f, 0.10f),
        floatArrayOf(0.05f, 0.06f, 0.03f, 0.02f, 0.06f)
    )
    val bassAff12 = cat(bassAff, bassAffLow)

    // スタブ 0=ダブコード 1=m9 2=sus4 3=オルガン風 4=フィルタープラック 5=ガラス FM
    val stabAff0 = arrayOf(
        floatArrayOf(0.15f, 0.2f, 0.15f, 0.2f, 0.15f, 0.15f),
        floatArrayOf(0.1f, 0.3f, 0.2f, 0.1f, 0.1f, 0.2f),
        floatArrayOf(0.45f, 0.15f, 0.1f, 0.1f, 0.05f, 0.15f),
        floatArrayOf(0.05f, 0.1f, 0.1f, 0.15f, 0.35f, 0.25f),
        floatArrayOf(0.1f, 0.05f, 0.2f, 0.35f, 0.2f, 0.1f),
        floatArrayOf(0.1f, 0.15f, 0.2f, 0.1f, 0.3f, 0.15f),
        floatArrayOf(0.1f, 0.1f, 0.15f, 0.3f, 0.15f, 0.2f),
        floatArrayOf(0.1f, 0.15f, 0.2f, 0.1f, 0.25f, 0.2f)
    )
    val stabAffX = arrayOf(
        floatArrayOf(0.10f, 0.12f, 0.10f), floatArrayOf(0.05f, 0.15f, 0.15f), floatArrayOf(0.2f, 0.1f, 0.05f),
        floatArrayOf(0.1f, 0.05f, 0.2f), floatArrayOf(0.15f, 0.05f, 0.1f), floatArrayOf(0.1f, 0.1f, 0.1f),
        floatArrayOf(0.1f, 0.05f, 0.2f), floatArrayOf(0.2f, 0.05f, 0.1f)
    )
    val stabAff = cat(stabAff0, stabAffX)
    val sIv = arrayOf(
        intArrayOf(0, 3, 7, 10), intArrayOf(0, 3, 7, 10, 14), intArrayOf(0, 5, 7, 10),
        intArrayOf(0, 7, 12, 15), intArrayOf(0, 3, 10, 14), intArrayOf(0, 7, 10, 14),
        intArrayOf(0, 4, 7, 10), intArrayOf(0, 7, 12), intArrayOf(0, 3, 10)
    )
    val sTy = intArrayOf(0, 0, 0, 1, 2, 3, 0, 1, 3)
    val sTop = floatArrayOf(1700f, 2000f, 1800f, 3200f, 2600f, 4200f, 1900f, 2800f, 3600f)
    val sDec = floatArrayOf(0.14f, 0.26f, 0.2f, 0.16f, 0.12f, 0.22f, 0.15f, 0.3f, 0.25f)
    val sFd = floatArrayOf(0.10f, 0.14f, 0.12f, 0.2f, 0.07f, 0.2f, 0.11f, 0.2f, 0.18f)
    val sQ = floatArrayOf(0.45f, 0.5f, 0.5f, 0.3f, 0.4f, 0.3f, 0.45f, 0.3f, 0.3f)
    val sLv = floatArrayOf(0.5f, 0.5f, 0.5f, 0.55f, 0.55f, 0.5f, 0.5f, 0.5f, 0.5f)

    fun allMask(): Long = (1L shl N) - 1L

    fun has(id: String): Boolean = ids.contains(id)

    fun maskOf(enabled: Set<String>): Long {
        var m = 0L
        for (i in 0 until N) if (enabled.contains(ids[i])) m = m or (1L shl i)
        if (m == 0L) m = allMask()
        return m
    }

    fun nameOf(w: FloatArray): String {
        var d = 0
        for (i in 1 until N) if (w[i] > w[d]) d = i
        return if (w[d] > 0.38f) shortJa[d] + "寄り" else "ミニマル・ミックス"
    }
}

private object Pat10 {
    val P = arrayOf(
        arrayOf("x.x.x.x.x.x.x.x.", "..x...x...x...x.", "x.xxx.x.x.xxx.x.", "x.x.x.xgx.x.x.xg", "xgxgxgxgxgxgxgxg"),
        arrayOf("..x...x...x...x.", "......x.......x.", "..x.......x.....", "..x...x.........", "...x.......x...."),
        arrayOf("......x.......x.", "...x.......x....", "....x.........x.", "..x.........x...", ".........x...x.."),
        arrayOf("g.xgg.xgg.xgg.xg", ".xg.xg.xg.xg.xg.", "xg.gxg.gxg.gxg.g", "x.g.x.g.x.g.x.gg"),
        arrayOf("..x....x..x.....", "...x.....x..x...", "x.....x...x.....", "..x.....x.....x.", "...x..x.....x..."),
        arrayOf("....x.......x...", "....x.......x..g", "............x...", "....x..........g"),
        arrayOf("..x.....x.....x.", ".x.....x...x....", "....x..x........"),
        arrayOf(".......x.......x", "..x.........x...", "......x...x....."),
        arrayOf("...x......x.....", ".....x.......x..", "x.....x........."),
        arrayOf("..x..x..x.x..x..", ".x..x...x..x.x..", "...x.x..x...x.x."),
        arrayOf("x..x..x...x.x...", "..x.x....x..x.x.", "x.....x.x.....x."),
        arrayOf("..x..x..x.x..x..", ".x..x...x..x.x..", "x..x..x........."),
        arrayOf("x.x.xxx.x.x.xxx.", ".x.xx.x..x.xx.x.", "xxx.xxx.xxx.xxx."),
        arrayOf("x...x...x...x...", "..x...x...x...x.", "x.x.....x.x.....")
    )
    val PULSE = arrayOf("x...x...x...x...", "x..x..x..x..x...", "x.x.x.x.x.x.x.x.", "..x...x...x...x.")
    val KICK = "X...X...X...X..."
    val KALT = arrayOf("X...X...X..x.x..", "X...X...x...X.x.", "X...X...X....xx.", "X...X..xX...X...")
    val BASS = arrayOf(
        arrayOf(".srs.srs.srs.srs", ".sss.rss.sss.rsr", "..rsrsr...rsrsr."),
        arrayOf("..r...r...r...r.", "..r..r..r..r..r.", ".r.r..r..r.r..r."),
        arrayOf("..r..f..r..f..r.", "..r...rf..r...rf", ".r....f..r....f.", "..r.f...r.r.f..."),
        arrayOf("..r...r...r...r.", "..r..r..r.r..r..", ".rr....r.rr....r"),
        arrayOf("..rr.o..r.rr.of.", "..r.rb..r.r.of..", ".rr.or..rr.fo.r."),
        arrayOf("..r...r...r...r.", "..r..r....r..rf.", ".r..r..f.r..r..o"),
        arrayOf("..r.............", "..r.......r.....", "..r.....r......."),
        arrayOf("..r..o..r..o..r.", "..or..o.r.o..r..", ".r.o..r..o.r.o.."),
        arrayOf("..r...r...r...r.", "r.......r.......", "..r.r...r.r....."),
        arrayOf(".rr..rr..rr..rr.", "..rrr..r..rrr..r", ".r.rr.r..r.rr.r."),
        arrayOf("..r.......r.....", "..r.........r...", "r.......r......."),
        arrayOf("..r...r...r...r.", "..s...r...s...r.", "..r...r...r..sr."),
        arrayOf("r.......r.......", "..r.....r.......", "r.....s.r.....s."),
        arrayOf("r.......r.......", "..r.......r.....", "r.......r.....s."),
        arrayOf("r...............", "r...............", "..r............."),
        arrayOf("rsrsrsrsrsrsrsrs", ".srsrsrs.srsrsrs", "..rsrsrs..rsrsrs")
    )
    val STAB = arrayOf(
        "..x.......x.....", "...x......x..x..", ".x.....x....x...", "x.....x.....x...",
        "..x...x.....x...", ".....x.......x.x", "x.......x.....x.", "...x.....x......"
    )
}

class Line10(val id: Int, val kind: Int, val f: Float) {
    val v = IntArray(16)
    val nt = IntArray(16)
    var pan = 0f
    var off = 0f
    var startBar = 0
    var endBar = -1
    var sw = 0f
    var dm = 1f
    var pm = 1f
    var fm = 1f
    var prob = 1f
    var rat = 0
    /** v13：AI が作った設計から作った線（なければ null） */
    var ai: AiItem? = null
    var aiNum = -1
}

class Dir10(var ph: Int, val kind: String) {
    var rid = 0
    var bias: HashMap<String, Float>? = null
    var sw: ArrayList<String>? = null
    var intent = ""
    var flav: FloatArray? = null
    var bpm = -1f
    var swapLanes: ArrayList<String>? = null
    var prefer: ArrayList<String>? = null
    var avoid: ArrayList<String>? = null
    var ev = ""
    var dens = -1
    // v11：リクエスト(q)・つまみ(z)・おやすみの残り(s)・AI の層の強さ(la)と提案(rm)
    var req = 0
    var auto = false
    var nz = 0
    var fr = -1f
    var la: HashMap<String, Float>? = null
    var rm = -1
    /** v13：AI の素材（a=ネタ帳から入れる・i=使った素材の中身・x=ネタ帳から消えた） */
    var item: AiItem? = null
    /** v14：次の区間の過程（0〜4。-1=おまかせ）と区間の長さ（フレーズ。-1=おまかせ） */
    var pt = -1
    var sl = -1
    /** v15：レシピの強制（-1=おまかせ）と、設定の写し（kind "m"：nz=主旋律 0/1・req=場面の長さ 0〜2・rc=レシピの使う印のビット） */
    var rp = -1
    var rc = -1
    /** v24（kind "t"）：nz=トラック番号。型を使うなら番号と名前。中身は、その型がログに初めて出るときだけ */
    var refId = ""
    var refName = ""
    var refData: JSONObject? = null

    fun toJson(): JSONObject {
        val o = JSONObject()
        o.put("p", ph)
        o.put("k", kind)
        if (rid != 0) o.put("r", rid)
        val b = bias
        if (b != null) {
            val m = JSONObject()
            for ((k, v) in b) m.put(k, Math.round(v * 100f) / 100.0)
            o.put("m", m)
        }
        putList(o, "sw", sw)
        if (kind == "q") {
            o.put("rq", req)
            if (auto) o.put("a", 1)
        }
        if (kind == "z" || kind == "x" || kind == "a" || kind == "m") o.put("nz", nz)
        if (kind == "m") {
            o.put("rq", req)
            o.put("rc", rc)
        }
        if (kind == "a") {
            o.put("ty", ev)
            if (req > 0) o.put("g", req)
        }
        if (kind == "i") {
            val it0 = item
            if (it0 != null) o.put("it", it0.toJson())
        }
        if (kind == "t") {
            o.put("nz", nz)
            if (refId.isNotEmpty()) {
                o.put("ri", refId)
                o.put("rn", refName)
                refData?.let { o.put("rd", it) }
            }
        }
        if (kind == "s") o.put("fr", fr.toDouble())
        if (kind == "d") {
            val l = la
            if (l != null && l.isNotEmpty()) {
                val m = JSONObject()
                for ((k, v) in l) m.put(k, Math.round(v * 100f) / 100.0)
                o.put("la", m)
            }
            if (rm >= 0) o.put("rm", rm)
            o.put("i", intent)
            val f = flav
            if (f != null) {
                val a = JSONArray()
                for (x in f) a.put(Math.round(x * 100f) / 100.0)
                o.put("f", a)
            }
            if (bpm > 0f) o.put("t", bpm.toDouble())
            putList(o, "s", swapLanes)
            putList(o, "pf", prefer)
            putList(o, "av", avoid)
            if (ev.isNotEmpty()) o.put("e", ev)
            if (dens >= 0) o.put("d", dens)
            if (pt >= 0) o.put("pt", pt)
            if (sl > 0) o.put("sl", sl)
            if (rp >= 0) o.put("rp", rp)
        }
        return o
    }

    companion object {
        private fun putList(o: JSONObject, k: String, l: List<String>?) {
            if (l == null || l.isEmpty()) return
            val a = JSONArray()
            for (x in l) a.put(x)
            o.put(k, a)
        }

        private fun getList(o: JSONObject, k: String): ArrayList<String>? {
            val a = o.optJSONArray(k) ?: return null
            val out = ArrayList<String>()
            for (i in 0 until a.length()) out.add(a.optString(i))
            return out
        }

        fun fromJson(o: JSONObject): Dir10 {
            val d = Dir10(o.optInt("p", 0), o.optString("k", "n"))
            d.rid = o.optInt("r", 0)
            d.refId = o.optString("ri", "")
            d.refName = o.optString("rn", "")
            d.refData = o.optJSONObject("rd")
            val m = o.optJSONObject("m")
            if (m != null) {
                val h = HashMap<String, Float>()
                val it = m.keys()
                while (it.hasNext()) {
                    val k = it.next()
                    h[k] = m.optDouble(k, 1.0).toFloat()
                }
                d.bias = h
            }
            d.sw = getList(o, "sw")
            d.intent = o.optString("i", "")
            val a = o.optJSONArray("f")
            if (a != null) {
                val f = FloatArray(Fl10.N)
                for (i in 0 until minOf(a.length(), Fl10.N)) f[i] = a.optDouble(i, 0.0).toFloat()
                d.flav = f
            }
            d.bpm = o.optDouble("t", -1.0).toFloat()
            d.swapLanes = getList(o, "s")
            d.prefer = getList(o, "pf")
            d.avoid = getList(o, "av")
            d.ev = o.optString("e", "")
            val ty0 = o.optString("ty", "")
            if (ty0.isNotEmpty()) d.ev = ty0
            val ij = o.optJSONObject("it")
            if (ij != null) d.item = AiItem.fromJson(ij)
            d.dens = o.optInt("d", -1)
            d.req = o.optInt("rq", 0)
            d.auto = o.optInt("a", 0) == 1
            d.nz = o.optInt("nz", 0)
            d.fr = o.optDouble("fr", -1.0).toFloat()
            d.rm = o.optInt("rm", -1)
            d.pt = o.optInt("pt", -1)
            d.sl = o.optInt("sl", -1)
            d.rp = o.optInt("rp", -1)
            d.rc = o.optInt("rc", -1)
            if (o.has("g")) d.req = o.optInt("g", 0)
            val lj = o.optJSONObject("la")
            if (lj != null) {
                val h = HashMap<String, Float>()
                val it2 = lj.keys()
                while (it2.hasNext()) {
                    val k = it2.next()
                    h[k] = lj.optDouble(k, 1.0).toFloat()
                }
                d.la = h
            }
            return d
        }
    }
}

/** 画面に出す層 1 本ぶんの情報（高い音が上になる順に並べて渡す） */
class LaneUi(
    val id: Int, val slot: Int, val key: String, val ja: String, val en: String, val band: Int,
    val note: String, val steps: IntArray, val on: Boolean, val rank: Int, val ai: Boolean = false, val ab: Char = ' '
)

/** v13：流れが知っている AI の素材の目印（番号と種類の文字 K/B/S/P）。中身はログの "i" か ネタ帳から */
class AiRef(val num: Int, val ty: Char, val grp: Int = 0, val ab: Char = ' ')

/** 音を鳴らす予定の 1 音。t は曲の頭からのサンプル位置 */
class Ev10(
    val t: Int, val kind: Int, val ty: Int, val vel: Float, val pan: Float,
    val x1: Float, val x2: Float, val x3: Float, val x4: Float, val x5: Float, val x6: Float,
    val n: Int, val ch: IntArray?
) {
    companion object {
        const val KICK = 0
        const val BASS = 1
        const val PERC = 2
        const val STAB = 3
        const val NETA = 4

        /** v14：セル（音程のある、やわらかい短い音。ty=音色 0〜4、x1=周波数、x2=減衰（秒）、x3=明るさ、x4=声の番号、n=ゲートの長さ） */
        const val CELL = 5

        /** v15：レシピの声（主旋律・パルス・声 1〜3）。ty=音色 0〜13、x1=周波数、x2=減衰（または余韻）の秒、x3=明るさ、x4=立ち上がり（秒。0=音色ごと）、x5=層の番号（18〜22）、n=ゲートの長さ */
        const val V15 = 6
    }
}

internal fun h10(a: Int, b: Int, c: Int): Float {
    var x = a * 374761393 + b * 668265263 + c * 1274126177
    x = (x xor (x ushr 13)) * 1274126177
    x = x xor (x ushr 16)
    return (x and 0xFFFF) / 65536f
}

private fun clampF(x: Float, lo: Float, hi: Float): Float = if (x < lo) lo else if (x > hi) hi else x

class Plan10(val seed: Long, mask: Long, val v11: Boolean = false, val v12: Boolean = false, val v13: Boolean = false, val v14: Boolean = false, val v15: Boolean = false, val v16: Boolean = false, val v17: Boolean = false) {
    private val enabled = ArrayList<Int>()
    var phrase = -1
    var tonic = 9
    var camNum = 8
    val w = FloatArray(Fl10.N)
    private var target = -1
    private var dwellUntil = 0
    private val tgtHist = IntArray(2) { -1 }
    var bpm = 122f
    var bpmFrom = 122f
    val lines = ArrayList<Line10>()
    private var nextId = 0

    // キック
    var kickDesign = 0
    var kickNum = -1
    var kickAi: AiItem? = null
    val kickPat = IntArray(16)
    private val kickAlt = IntArray(16)
    private var kickAltFrom = -1
    private var kickAltTo = -1
    private var kDecM = 1f
    private var kPit = 0f
    private var kDrive = 0f
    private var kClkM = 1f
    var kAcc = 1f
    private val kickHist = IntArray(3) { -1 }

    // ベース
    var bassDesign = 0
    var bassNum = -1
    var bassAi: AiItem? = null
    var bassTy = 0
    var bassFrom = 8
    val bassV = IntArray(16)
    val bassN = IntArray(16)
    var bassLen = 1f
    var bassTop = 800f
    var bassLo = 120f
    var bassCd = 0.12f
    var bassAd = 0.14f
    var bassQ = 0.5f
    var bassSw = 0f
    var dSendB = 0f
    private val bassHist = IntArray(3) { -1 }

    // 低音のお休み・ストリップ
    var lowOffFrom = -1
    var lowOffTo = -1
    var stripFrom = -1
    var stripTo = -1
    var stripKeep = -1

    // スタブ
    var stabOn = false
    var stabDesign = 0
    var stabNum = -1
    var stabAi: AiItem? = null
    var stabTy = 0
    var stabFrom = 0
    var stabCyc = 0
    var stabPh = 0
    val stabV = IntArray(16)
    var stabChord = IntArray(4)
    var stabShift = 0
    var stabCur = IntArray(4)
    var stabTop = 1800f
    var stabMin = 300f
    var stabDec = 0.2f
    var stabFd = 0.12f
    var stabQ = 0.5f
    var stabSend = 0.15f
    var stabPan = 0.2f
    var stabSw = 0f
    var stabAcc = 1f
    private val stabHist = IntArray(2) { -1 }

    var tex = 0
    private var swingBase0 = 0.06f
    var swingAdd15 = 0f
    var swing: Float
        get() = swingBase0 + swingAdd15
        set(v) {
            swingBase0 = v
        }
    private var swBias = 0f
    val dBeats = 0.75f
    var chg = ""
    // ---- v10：好み・指示・ログ ----
    var bias: HashMap<String, Float> = HashMap()
    private val dirBias = HashMap<String, Float>()
    private var dirBiasUntil = -1
    private var dirFlav: FloatArray? = null
    private var dirFlavUntil = -1
    private var bpmGoal = -1f
    var densTarget = 1
    private var densLock = -1
    private val forceSwap = ArrayList<String>()
    private var forceEv = -1
    private var heavyNow = false
    private val lastUsed = HashMap<String, Int>()
    private val sched = ArrayList<Dir10>()
    private val log = ArrayList<Dir10>()
    private val live = java.util.concurrent.ConcurrentLinkedQueue<Dir10>()
    @Volatile var logJson = "[]"
    @Volatile var swapStamp = 0
    @Volatile var aiIntent = ""

    // ---- v13：AI の素材 ----
    private val aiK = ArrayList<AiRef>()
    private val aiB = ArrayList<AiRef>()
    private val aiS = ArrayList<AiRef>()
    private val aiP = ArrayList<AiRef>()
    private val aiNums = HashSet<Int>()
    private val aiData = HashMap<Int, AiItem>()
    private val aiOff = HashSet<Int>()
    private val usedLogged = HashSet<Int>()
    /** A/B の聴き比べ：組ごとの進み（0=A をまだ使っていない 1=A を使った（次の入れ替えで B） 2=B を使った）。選びの結果だけで決まる */
    private val abPhase = HashMap<Int, Int>()
    private var kickSet = false
    private var bassSet = false
    private var stabSet = false

    // ---- v14：プロセス型ミニマル（区間・セル・過程・和音の輪）----
    /** いまの区間。区間の境目（フレーズの区切り）でだけ作り直す */
    @Volatile var sec: Sec14? = null
    /** キーの主音（カメロットの主音）。和音の輪はここからの半音で書く。tonic は区間の和音の根音 */
    var homeTonic = 9
    private var ring: IntArray = Chord14.RINGS[0]
    private var ringPos = 0
    private var ringNum = -1
    private var bnd14 = false
    private var dirProc = -1
    private var dirSecLen = -1
    private val aiC = ArrayList<AiRef>()
    private val aiX = ArrayList<AiRef>()
    private val aiH = ArrayList<AiRef>()
    private val cellHist = IntArray(2) { -1 }
    private val procHist = IntArray(2) { -1 }
    private val timbHist = IntArray(2) { -1 }

    // ---- v15：レシピ・和音ループ・主旋律 ----
    /** いまの場面の v15 の状態（v14 の sec と同じ区間） */
    @Volatile var sec15: Sec15? = null
    var melodyOn15 = true
    var sceneLen15 = 1
    var recMask15 = if (v17) Rec17.DEF else if (v16) 0x3FF else 0xFFF
    private var dirRec15 = -1
    /** v16：インタールードの間隔（テクノの場面が何回続いたか）と、直前の場面のキックの感じ */
    private var sinceInt16 = 0
    private var lastFeel16 = -1
    private val recHist = IntArray(2) { -1 }
    private val loopHist = IntArray(2) { -1 }
    private val melHist = IntArray(2) { -1 }
    private val aiL = ArrayList<AiRef>()
    private val aiY = ArrayList<AiRef>()
    private val aiO = ArrayList<AiRef>()
    private var loopNum15 = -1
    @Volatile var laneKey15 = -1
    val laneSteps15 = Array(5) { IntArray(16) }

    /** キャラクターの反応用：0=なし 1=AI の素材が鳴り始めた 2=好みの更新が届いた 3=A/B の切り替え。bar はそのときの小節 */
    @Volatile var aiEvent = 0
    @Volatile var aiEventBar = -1

    // ---- v11：リクエスト（目標の形に近づく）----
    var reqMode = 0
    var effMode = 1
    private var autoNext = 0
    private var sleepStart = 0
    @Volatile var sleepLeft = -1f
    private var sleepFr = -1f
    private var nzE = 0
    private var bpmOff = 0f
    private var bpmKick = 0f
    private val cur = FloatArray(Req10.SIZE)
    private var curInit = false
    private val laneAdj = floatArrayOf(1f, 1f, 1f, 1f)
    private var kdFrom = -1
    private var kdTo = -1

    // すかすかの場面
    var spFrom = -1
    var spTo = -1
    var spKind = 0
    var spKeep = -1
    val pulseV = IntArray(16)
    var pulseNote = 60

    // ネタ
    var netaKind = -1
    var netaBar = -1
    var netaStep = 0
    var netaPan = 0f
    private var netaNext = 3

    private val kindHist = IntArray(4) { -1 }
    private var rimBlock = 0
    private var nextEvent = 4
    private val evHist = IntArray(3) { -1 }
    private var revoiceLeft = 0
    private val revoiceIds = ArrayList<Int>()
    private val lastOp = IntArray(8)

    private val lfoA = FloatArray(8)
    private val lfoB = FloatArray(8)
    private val lfoP = FloatArray(8)
    private val lfoQ = FloatArray(8)

    init {
        for (i in 0 until Fl10.N) if ((mask and (1L shl i)) != 0L) enabled.add(i)
        if (enabled.isEmpty()) for (i in 0 until Fl10.N) enabled.add(i)
        val r = Random(StreamGen.mix(seed xor 0x9F10L, 0))
        for (k in 0 until 8) {
            lfoA[k] = 18f + r.nextFloat() * 60f
            lfoB[k] = lfoA[k] * 0.43f
            lfoP[k] = r.nextFloat()
            lfoQ[k] = r.nextFloat()
        }
    }

    /** ゆらぎ −1〜1。0=ハットの長さ 1=ベースのカットオフ 2=ベースの減衰 3=スタブのカットオフ 4=スタブの共鳴 5=ディレイ 6=パン 7=タイミング */
    fun au(ch: Int, pos: Float): Float {
        val a = sin(2.0 * PI * (pos / lfoA[ch] + lfoP[ch])).toFloat()
        val b = sin(2.0 * PI * (pos / lfoB[ch] + lfoQ[ch])).toFloat()
        return 0.7f * a + 0.3f * b
    }

    fun nudge() {
        live.add(Dir10(0, "n"))
    }

    /** 画面や AI からの指示を、次のフレーズの区切りで入れる */
    fun queue(d: Dir10) {
        live.add(d)
    }

    /** お気に入りのログを読み込む（再生のやり直し用。advanceTo より前に呼ぶ） */
    fun loadLog(json: String) {
        try {
            val a = JSONArray(json)
            for (i in 0 until a.length()) sched.add(Dir10.fromJson(a.getJSONObject(i)))
        } catch (e: Exception) {
            // 読めなければ何もしない
        }
    }

    /** 取り消し：まだ入っていない指示は消し、入ったものはログから外す（rid は評価の番号） */
    fun removeRating(rid: Int) {
        if (rid == 0) return
        val it = live.iterator()
        while (it.hasNext()) if (it.next().rid == rid) it.remove()
        synchronized(log) {
            val j = log.iterator()
            while (j.hasNext()) if (j.next().rid == rid) j.remove()
            rebuildLog()
        }
    }

    private fun rebuildLog() {
        val a = JSONArray()
        for (d in log) a.put(d.toJson())
        logJson = a.toString()
    }

    private fun applyEvents(p: Int) {
        heavyNow = false
        for (d in sched) if (d.ph == p) {
            synchronized(log) { log.add(d) }
            applyDir(d)
        }
        var d = live.poll()
        while (d != null) {
            d.ph = p
            synchronized(log) { log.add(d) }
            applyDir(d)
            d = live.poll()
        }
        val sl = sleepLeft
        if (v11 && effMode == 5 && sl >= 0f) {
            val sd = Dir10(p, "s")
            sd.fr = sl
            synchronized(log) { log.add(sd) }
            applyDir(sd)
        }
        synchronized(log) { rebuildLog() }
    }

    private fun applyDir(d: Dir10) {
        when (d.kind) {
            "n" -> heavyNow = true
            "q" -> if (v11) {
                if (d.auto) {
                    if (reqMode == 0) {
                        setEff(5)
                        autoNext = Int.MAX_VALUE
                    }
                } else {
                    reqMode = d.req.coerceIn(0, 5)
                    nzE = 0
                    bpmOff = 0f
                    if (reqMode == 0) autoNext = phrase else setEff(reqMode)
                }
            }
            "z" -> if (v11) {
                when (d.nz) {
                    0 -> nzE = maxOf(-3, nzE - 1)
                    1 -> nzE = minOf(3, nzE + 1)
                    2 -> {
                        bpmOff = minOf(6f, bpmOff + 2f)
                        bpmKick += 2f
                    }
                    else -> {
                        bpmOff = maxOf(-6f, bpmOff - 2f)
                        bpmKick -= 2f
                    }
                }
            }
            "m" -> if (v15) {
                melodyOn15 = d.nz != 0
                sceneLen15 = d.req.coerceIn(0, 2)
                if (v17) {
                    if (d.rc >= 0) recMask15 = d.rc and 0x3FFFFFF
                    if ((recMask15 and 0x3C003FF) == 0) recMask15 = Rec17.DEF
                } else if (v16) {
                    if (d.rc >= 0) recMask15 = d.rc and 0x3FFFFF
                    if (recMask15 == 0) recMask15 = 0x3FF
                } else {
                    if (d.rc >= 0) recMask15 = d.rc and 0xFFF
                    if (recMask15 == 0) recMask15 = 0xFFF
                }
            }
            "s" -> sleepFr = d.fr
            "a" -> if (v13) registerAi(d.nz, d.ev, d.req, d.item)
            "i" -> if (v13) {
                val x = d.item
                if (x != null) {
                    aiData[x.num] = x
                    usedLogged.add(x.num)
                }
            }
            "x" -> if (v13) aiOff.add(d.nz)
            "b" -> {
                val b = d.bias
                if (b != null) bias = b
                val sw = d.sw
                if (sw != null && sw.isNotEmpty()) {
                    forceSwap.addAll(sw)
                    swapStamp++
                }
            }
            else -> {
                val f = d.flav
                if (f != null) {
                    dirFlav = f
                    dirFlavUntil = phrase + 10
                }
                if (d.bpm > 0f) bpmGoal = clampF(d.bpm, if (v17) 120f else 116f, if (v17) 128f else 129f)
                val sl = d.swapLanes
                if (sl != null) forceSwap.addAll(sl)
                dirBias.clear()
                dirBiasUntil = phrase + 12
                val pf = d.prefer
                if (pf != null) for (k in pf) dirBias[k] = 1.8f
                val av = d.avoid
                if (av != null) for (k in av) dirBias[k] = 0.4f
                forceEv = when (d.ev) {
                    "breakdown" -> 0
                    "strip" -> 1
                    "revoice" -> 2
                    "key" -> 3
                    "kickalt" -> 4
                    "tempo" -> 5
                    "kick_only" -> 6
                    "kick_click" -> 7
                    "bass_only" -> 8
                    "pulse" -> 9
                    "sparse" -> 6 + (d.ph and 3)
                    else -> -1
                }
                if (d.dens in 0..2) {
                    densTarget = d.dens
                    densLock = phrase + 6
                }
                aiIntent = d.intent
                if (v14) {
                    if (d.pt in 0..4) dirProc = d.pt
                    if (d.sl in 8..22) dirSecLen = d.sl
                    if (v15 && d.rp in 0 until (if (v17) Rec17.N else if (v16) Rec16.N else Rec15.N) && ((recMask15 shr d.rp) and 1) == 1) dirRec15 = d.rp
                }
                if (v11) {
                    val la = d.la
                    if (la != null) {
                        for ((k, x) in la) {
                            val i = when (k) {
                                "kick" -> 0
                                "bass" -> 1
                                "stab" -> 2
                                "perc" -> 3
                                else -> -1
                            }
                            if (i >= 0) laneAdj[i] = clampF(x, 0.4f, 1.4f)
                        }
                    }
                    if (d.rm in 1..5 && reqMode == 0 && effMode != d.rm) {
                        setEff(d.rm)
                        autoNext = phrase + 24
                    }
                }
            }
        }
    }

    /** v13：ネタ帳の素材を流れに知らせる（同じ番号を もう一度＝戻す）。中身は live のときだけ付いてくる */
    private fun registerAi(num: Int, ty: String, grp: Int, item: AiItem?) {
        if (num < AiLib.BASE) return
        if (aiNums.contains(num)) {
            aiOff.remove(num)
            if (item != null && !aiData.containsKey(num)) aiData[num] = item
            return
        }
        val c = if (ty.isEmpty()) 'K' else ty[0]
        val list = when (c) {
            'K' -> aiK
            'B' -> aiB
            'S' -> aiS
            'P' -> aiP
            'C' -> if (v14) aiC else return
            'X' -> if (v14) aiX else return
            'H' -> if (v14) aiH else return
            'L' -> if (v15) aiL else return
            'Y' -> if (v15) aiY else return
            'O' -> if (v15) aiO else return
            else -> return
        }
        if (v17 && Dark17.tooBright(c, item)) return
        aiNums.add(num)
        val ab = if (ty.length > 1) ty[1] else ' '
        val isAb = grp > 0 && (ab == 'A' || ab == 'B')
        list.add(AiRef(num, c, if (isAb) grp else 0, if (isAb) ab else ' '))
        if (item != null) aiData[num] = item
    }

    /** 流れがいま知っている AI 素材の番号（お気に入りを再生し終えたあと、足りないものだけ足すため） */
    fun registeredNums(): Set<Int> = HashSet(aiNums)

    /** 表に AI の素材の列を足す。重みは数だけで決める（中身は見ない）。使えなくなったものは 0 */
    private fun withAi(tab: FloatArray, list: ArrayList<AiRef>): FloatArray {
        if (list.isEmpty()) return tab
        val w = minOf(0.05f, 0.3f / list.size)
        val out = FloatArray(tab.size + list.size)
        for (i in tab.indices) out[i] = tab[i]
        for (j in list.indices) out[tab.size + j] = if (aiOff.contains(list[j].num) || abHeld(list[j], list)) 0f else w
        return out
    }

    /** A/B：A が生きていて B がまだ使われていない間は、B はふつうの選びに出さない（入れ替えの場面でだけ入れる） */
    private fun abHeld(ref: AiRef, list: ArrayList<AiRef>): Boolean {
        if (ref.ab != 'B' || ref.grp <= 0) return false
        if ((abPhase[ref.grp] ?: 0) >= 2) return false
        for (o in list) if (o.grp == ref.grp && o.ab == 'A' && !aiOff.contains(o.num)) return true
        return false
    }

    /** A を使ったあとの次の入れ替えでは、B を入れる */
    private fun abOverride(d: Int, list: ArrayList<AiRef>, nb: Int): Int {
        if (!v13) return d
        for (j in list.indices) {
            val r = list[j]
            if (r.ab == 'B' && r.grp > 0 && (abPhase[r.grp] ?: 0) == 1 && !aiOff.contains(r.num)) return nb + j
        }
        return d
    }

    private fun aiPick(list: ArrayList<AiRef>, d: Int, nb: Int): AiRef? {
        val ref = if (v13 && d >= nb && d - nb < list.size) list[d - nb] else null
        if (ref != null) {
            var ev = 1
            if (ref.grp > 0) {
                val ph = abPhase[ref.grp] ?: 0
                if (ref.ab == 'A' && ph == 0) abPhase[ref.grp] = 1
                if (ref.ab == 'B') {
                    if (ph == 1) ev = 3
                    abPhase[ref.grp] = 2
                }
            }
            aiEvent = ev
            aiEventBar = phrase * 8
        }
        return ref
    }

    fun noteEvent(ev: Int) {
        aiEvent = ev
        aiEventBar = phrase * 8
    }

    /** 流れで使った素材の番号（中身がログに入ったもの）と、いま鳴っている素材の番号 */
    fun usedNums(): Set<Int> = HashSet(usedLogged)

    fun activeAiNums(): Set<Int> {
        val out = HashSet<Int>()
        if (kickNum >= 0) out.add(kickNum)
        if (bassNum >= 0) out.add(bassNum)
        if (stabNum >= 0) out.add(stabNum)
        for (l in lines) if (l.endBar < 0 && l.aiNum >= 0) out.add(l.aiNum)
        val sc = sec
        if (v14 && sc != null) {
            if (sc.cellNum >= 0) out.add(sc.cellNum)
            if (sc.procNum >= 0) out.add(sc.procNum)
            if (ringNum >= 0) out.add(ringNum)
        }
        val s15 = sec15
        if (v15 && s15 != null) {
            if (loopNum15 >= 0) out.add(loopNum15)
            if (s15.melNum >= 0 && s15.melOn) out.add(s15.melNum)
            if (s15.modNum >= 0 && (s15.rec == 5 || s15.rec16 == 3)) out.add(s15.modNum)
        }
        return out
    }

    /** ライン行に出す A / B の印（聴き比べのあいだだけ。相手がまだいるとき） */
    fun abTag(num: Int): Char {
        if (!v13 || num < 0) return ' '
        val all = arrayOf(aiK, aiB, aiS, aiP)
        for (list in all) for (r in list) if (r.num == num && r.grp > 0) {
            for (o in list) if (o.grp == r.grp && o.num != num && !aiOff.contains(o.num)) return r.ab
        }
        return ' '
    }

    // ---- v13：ペア（組み合わせ）の好み ----
    private fun kickKeyNow(): String = "K" + (if (kickNum >= 0) kickNum else kickDesign)
    private fun bassKeyNow(): String = "B" + (if (bassNum >= 0) bassNum else bassDesign)
    private fun stabKeyNow(): String = "S" + (if (stabNum >= 0) stabNum else stabDesign)

    private fun pb(a: String, b: String): Float = bias[pairKey10(a, b)] ?: 1f

    /** いま鳴っている ほかの層との相性の倍率（0.5〜1.6）。キック×ベース・ベース×和音・パーカッション×パーカッション */
    private fun pairF(pre: String, key: String): Float {
        if (bias.isEmpty()) return 1f
        var f = 1f
        when (pre) {
            "K" -> if (bassSet) f *= pb(key, bassKeyNow())
            "B" -> {
                if (kickSet) f *= pb(key, kickKeyNow())
                if (stabSet && stabOn) f *= pb(key, stabKeyNow())
            }
            "S" -> if (bassSet) f *= pb(key, bassKeyNow())
            "P" -> for (l in lines) if (l.endBar < 0) f *= pb(key, "P" + (if (l.aiNum >= 0) l.aiNum else l.kind))
        }
        return clampF(f, 0.5f, 1.6f)
    }

    /** 使った素材の中身を、お気に入りのログに 1 度だけ入れる（あとでネタ帳から消えても同じに鳴る） */
    private fun logUse(a: AiItem?) {
        if (a == null || usedLogged.contains(a.num)) return
        usedLogged.add(a.num)
        val d = Dir10(phrase, "i")
        d.item = a
        synchronized(log) {
            log.add(d)
            rebuildLog()
        }
    }

    private fun setEff(m: Int) {
        effMode = m
        if (m == 5) {
            sleepStart = phrase
            sleepFr = -1f
        }
    }

    /** おやすみの勢い（1=ふつう → 0=ほぼ無音）。タイマーがあれば残り時間、なければ約 9 分かけて下げる */
    private fun sleepE(p: Int): Float {
        if (effMode != 5) return 1f
        if (sleepFr >= 0f) return clampF(sleepFr, 0f, 1f)
        return clampF(1f - (p - sleepStart) / 36f, 0.12f, 1f)
    }

    private fun pickAuto(rq: Random, p: Int) {
        val ps = FloatArray(6)
        for (i in 1..4) ps[i] = 1f
        if (p > 0 && effMode in 1..4) ps[effMode] = 0f
        if (rq.nextFloat() >= 0.25f) for (i in 1..4) ps[i] *= bf("R$i")
        val m = weighted(rq, ps).coerceIn(1, 4)
        lastUsed["R$m"] = p
        setEff(m)
        autoNext = p + 19 + rq.nextInt(39)
    }

    /** v11：リクエストの目標へ 1 フレーズごとに近づく（1〜3 フレーズでなめらかに） */
    private fun v11Update(p: Int) {
        val rq = Random(StreamGen.mix(seed xor 0x9E11L, p))
        if (reqMode == 0 && p >= autoNext) pickAuto(rq, p)
        val tgt = Req10.target(effMode, sleepE(p))
        if (!curInit) {
            for (i in cur.indices) cur[i] = tgt[i]
            curInit = true
        } else {
            for (i in cur.indices) cur[i] += (tgt[i] - cur[i]) * 0.45f
        }
        for (i in laneAdj.indices) laneAdj[i] += (1f - laneAdj[i]) * 0.12f
        if (p >= densLock) {
            val dn = cur[Req10.DN] + 0.4f * nzE
            densTarget = if (dn < 0.6f) 0 else if (dn < 1.4f) 1 else 2
        }
        if (p == 0) return
        val bar0 = 8 * p
        val kk = cur[Req10.KK]
        val kr = rq.nextFloat()
        val kl = rq.nextInt(4)
        if (kk < 0.8f && bar0 >= kdTo + (if (kk > 0.25f) 8 else 0) && kr < 0.85f - kk && (!v14 || bnd14)) {
            kdFrom = bar0
            kdTo = bar0 + 8 * (if (kk <= 0.1f) 2 else 1 + kl % (if (kk < 0.3f) 3 else 2))
        }
        val pr = rq.nextInt(3)
        if (effMode == 5 && sleepE(p) < 0.35f && forceEv < 0 && pr == 0 && evFree(bar0) && (!v14 || bnd14)) {
            forceEv = if (rq.nextBoolean()) 9 else 6
        }
    }

    private fun isHighPerc(k: Int): Boolean = k == 0 || k == 1 || k == 3 || k == 6 || k == 12 || k == 13

    private fun netaPct(): Int = if (v11 && curInit) (60f * clampF(cur[Req10.NT], 0f, 1.2f)).toInt() else 60

    /** 好みの倍率（学習済みの値。まだ評価のないものは少し有利、最近使っていないものも少し有利） */
    private fun bf(k: String): Float {
        val b = bias[k]
        var f = b ?: 1.2f
        val lu = lastUsed[k]
        f *= if (lu == null) 1.1f else 1f + minOf(0.2f, (phrase - lu) / 60f * 0.2f)
        if (phrase <= dirBiasUntil) f *= dirBias[k] ?: 1f
        return f
    }

    /** 約 25% は好みを無視して選ぶ（新しい音を試す）。それ以外は倍率をかける。0 にはしない */
    private fun applyBias(r: Random, ps: FloatArray, pre: String, ai: ArrayList<AiRef>? = null): FloatArray {
        val explore = r.nextFloat() < 0.25f
        if (explore) return ps
        val q = ps.copyOf()
        val nb = if (ai == null) q.size else q.size - ai.size
        for (i in q.indices) {
            val key = if (ai != null && i >= nb) pre + ai[i - nb].num else pre + i
            val m = bf(key)
            q[i] *= if (v13) m * pairF(pre, key) else m
        }
        return q
    }

    fun density(b: Int): Int {
        var n = 0
        if (kickOn(b)) n++
        if (bassOn(b)) n++
        if (stabActive(b)) n++
        for (l in lines) if (lineOn(l, b) && lineGain(l, b) > 0f) n++
        if (pulseOn(b)) n++
        return if (n <= 3) 0 else if (n <= 5) 1 else 2
    }

    fun bpmBand(): Int = if (bpm < 119.5f) 0 else if (bpm < 122.5f) 1 else if (bpm < 125.5f) 2 else 3

    fun advanceTo(p: Int) {
        while (phrase < p) step(phrase + 1)
    }

    // ---- 道具 ----
    private fun weighted(r: Random, ps: FloatArray): Int {
        var sum = 0f
        for (x in ps) sum += x
        if (sum <= 0f) return 0
        var t = r.nextFloat() * sum
        for (i in ps.indices) {
            t -= ps[i]
            if (t <= 0f) return i
        }
        return ps.size - 1
    }

    private fun pushHist(h: IntArray, v: Int) {
        for (i in h.size - 1 downTo 1) h[i] = h[i - 1]
        h[0] = v
    }

    /** 直近に使ったものを外して選ぶ（外すと何も残らないときだけ元のまま） */
    private fun pickAvoid(r: Random, ps: FloatArray, hist: IntArray): Int {
        val q = ps.copyOf()
        for (h in hist) if (h >= 0 && h < q.size) q[h] = 0f
        var s = 0f
        for (x in q) s += x
        return if (s <= 0f) weighted(r, ps) else weighted(r, q)
    }

    private fun normW() {
        var s = 0f
        for (i in 0 until Fl10.N) s += w[i]
        if (s <= 0f) {
            w[enabled[0]] = 1f
            return
        }
        for (i in 0 until Fl10.N) w[i] /= s
    }

    private fun mixTab(tab: Array<FloatArray>): FloatArray {
        val ws = FloatArray(Fl10.N)
        var s = 0f
        for (i in 0 until Fl10.N) {
            ws[i] = w[i].pow(1.6f)
            s += ws[i]
        }
        if (s > 0f) for (i in 0 until Fl10.N) ws[i] /= s
        val n = tab[0].size
        val ps = FloatArray(n)
        for (f in 0 until Fl10.N) for (k in 0 until n) ps[k] += ws[f] * tab[f][k]
        return ps
    }

    private fun pickFlavour(r: Random): Int {
        val ps = FloatArray(Fl10.N)
        for (i in enabled) ps[i] = if (v17) Fl10.pickWt17[i] else Fl10.pickWt[i]
        if (v11 && curInit) for (i in enabled) ps[i] *= 0.15f + 3f * cur[Req10.FL + i]
        if (enabled.size > 2) {
            for (h in tgtHist) if (h >= 0) ps[h] = 0f
            if (target >= 0) ps[target] = 0f
        } else if (enabled.size > 1 && target >= 0) ps[target] = 0f
        var s = 0f
        for (x in ps) s += x
        if (s <= 0f) ps[enabled[0]] = 1f
        return weighted(r, applyBias(r, ps, "F"))
    }

    private fun parse(s: String, dst: IntArray) {
        for (i in 0 until 16) {
            val c = if (i < s.length) s[i] else '.'
            dst[i] = when (c) {
                'X' -> 112
                'x' -> 82
                'g' -> 46
                else -> 0
            }
        }
    }

    private fun countHits(v: IntArray): Int {
        var n = 0
        for (x in v) if (x > 0) n++
        return n
    }

    private fun hitIdx(v: IntArray, r: Random): Int {
        if (countHits(v) == 0) return -1
        var i = r.nextInt(16)
        while (v[i] == 0) i = (i + 1) % 16
        return i
    }

    // ---- キック ----
    /** v12：重低音の設計に重みをかける（チル・ディープ・おやすみのときは多め。11 列目から後ろが新しい設計） */
    private fun lowBoost12(ps: FloatArray): FloatArray {
        val m = if (effMode == 3 || effMode == 4) 1.7f else if (effMode == 5) 1.4f else 1f
        for (i in 11 until ps.size) ps[i] *= m
        return ps
    }

    /** v12：キックの尾やサブベースの高さ。主音（41〜62Hz に収める。高いときは 5 度下）に合わせる */
    fun subFreq(): Float {
        var f = mf8(28 + (((tonic - 4) % 12) + 12) % 12)
        if (f > 62f) f *= 0.6667f
        return f
    }

    /** v12：キックの声の種類（v11 まではいつも 0） */
    fun kickTy(): Int = if (v12) Fl10.kTy[kickDesign] else 0

    fun kickParams(): FloatArray {
        val d = kickDesign
        val a = kickAi?.p
        if (a != null) {
            val g1 = (if (v12 && d >= 11) subFreq() else mf8(28 + (((tonic - 4) % 12) + 12) % 12)) + a[1]
            return floatArrayOf(a[0] + kPit * 4f, g1, a[2] * kDecM, a[3], a[4] * kClkM, clampF(a[5] + kDrive, 0f, 0.8f))
        }
        val f1 = (if (v12 && d >= 11) subFreq() else mf8(28 + (((tonic - 4) % 12) + 12) % 12)) + Fl10.kickF1[d]
        return floatArrayOf(
            Fl10.kickF0[d] + kPit * 4f, f1, Fl10.kickDec[d] * kDecM, Fl10.kickTau[d],
            Fl10.kickClk[d] * kClkM, clampF(Fl10.kickDrv[d] + kDrive, 0f, 0.8f)
        )
    }

    fun bassMidi(): Int = 40 + (((tonic - 4) % 12) + 12) % 12

    /** 実際に鳴らす根音（v12 のサブ系は 1 オクターブ下） */
    fun bassRoot(): Int = if (v12 && Fl10.isSubBass(bassDesign)) bassMidi() - 12 else bassMidi()

    /** v12：低い持続音（ドローン）の強さの目標（0〜0.8）。味の重みと雰囲気から決める。乱数は使わない */
    fun droneLevel(): Float {
        if (!v12) return 0f
        val base = 0.55f * w[1] + 0.6f * w[2] + 0.25f * w[5]
        val mood = if (effMode == 3 || effMode == 4) 0.25f else if (effMode == 5) 0.15f else 0f
        val h = h10(phrase / 3, (seed and 0x7FFFFFFFL).toInt(), 12)
        if (h >= 0.25f + base + mood) return 0f
        return clampF(0.3f + base + mood, 0f, 0.8f)
    }

    fun tomBase(): Int = 53 + (((tonic - 5) % 12) + 12) % 12

    private fun newKick(r: Random) {
        val kt = if (v12) lowBoost12(mixTab(Fl10.kickAff12)) else mixTab(Fl10.kickAff)
        if (v17) Dark17.tiltKick(kt)
        val nb = kt.size
        val d = abOverride(pickAvoid(r, applyBias(r, if (v13) withAi(kt, aiK) else kt, "K", if (v13) aiK else null), kickHist), aiK, nb)
        pushHist(kickHist, d)
        val ref = aiPick(aiK, d, nb)
        val ai = if (ref != null) aiData[ref.num] else null
        lastUsed["K" + (if (ref != null) ref.num else d)] = phrase
        kickDesign = if (ref != null) (if (ai != null) ai.base else 0) else d
        kickNum = if (ref != null) ref.num else -1
        kickAi = ai
        kickSet = true
        logUse(ai)
        kDecM = 1f
        kPit = 0f
        kDrive = 0f
        kClkM = 1f
    }

    fun kickAltOn(b: Int): Boolean = kickAltFrom >= 0 && b >= kickAltFrom && b < kickAltTo

    fun kickRow(b: Int): IntArray {
        if (!kickAltOn(b)) return kickPat
        val a = IntArray(16)
        for (s in 0 until 16) a[s] = if (s < 8) kickPat[s] else kickAlt[s]
        return a
    }

    // ---- ベース ----
    private fun newBass(r: Random, bar0: Int) {
        val bt = if (v12) lowBoost12(mixTab(Fl10.bassAff12)) else mixTab(Fl10.bassAff)
        if (v17) Dark17.tiltBass(bt)
        val nb = bt.size
        val d0 = abOverride(pickAvoid(r, applyBias(r, if (v13) withAi(bt, aiB) else bt, "B", if (v13) aiB else null), bassHist), aiB, nb)
        pushHist(bassHist, d0)
        val ref = aiPick(aiB, d0, nb)
        val ai = if (ref != null) aiData[ref.num] else null
        val d = if (ref != null) (if (ai != null) ai.base else 0) else d0
        lastUsed["B" + (if (ref != null) ref.num else d0)] = phrase
        bassDesign = d
        bassNum = if (ref != null) ref.num else -1
        bassAi = ai
        bassSet = true
        logUse(ai)
        bassTy = Fl10.bTy[d]
        val set = Pat10.BASS[d]
        val s = set[r.nextInt(set.size)]
        for (i in 0 until 16) {
            val c = if (i < s.length) s[i] else '.'
            bassV[i] = when (c) {
                '.' -> 0
                's' -> 62
                else -> 100
            }
            bassN[i] = when (c) {
                'f' -> 7
                'o' -> 12
                'b' -> 10
                else -> 0
            }
        }
        val bp = if (ai != null) ai.p else null
        if (ai != null) {
            val ap = ai.pat
            if (ap != null) for (i in 0 until 16) {
                bassV[i] = ap[i]
                bassN[i] = if (ai.nt != null) ai.nt[i] else 0
            }
        }
        bassTop = (if (bp != null) bp[0] else Fl10.bTop[d]) * (0.85f + r.nextFloat() * 0.3f)
        bassLo = if (bp != null) bp[1] else Fl10.bLo[d]
        bassAd = (if (bp != null) bp[2] else Fl10.bAd[d]) * (0.85f + r.nextFloat() * 0.3f)
        bassCd = (if (bp != null) bp[3] else Fl10.bCd[d]) * (0.85f + r.nextFloat() * 0.3f)
        bassLen = (if (bp != null) bp[4] else Fl10.bLen[d]) * (0.85f + r.nextFloat() * 0.3f)
        bassQ = 0.4f + r.nextFloat() * 0.3f
        bassSw = 0f
        dSendB = if (r.nextInt(4) == 0) 0.08f else 0f
        bassFrom = bar0
    }

    // ---- スタブ ----
    private fun newStab(r: Random, bar0: Int, forceOn: Boolean) {
        var pres = 0f
        for (i in 0 until Fl10.N) pres += w[i] * Fl10.stabPres[i]
        stabOn = forceOn || r.nextFloat() < pres * (0.6f + 0.4f * densTarget)
        stabFrom = bar0
        val st0 = mixTab(Fl10.stabAff)
        if (v17) Dark17.tiltStab(st0)
        val nb = st0.size
        val d0 = abOverride(pickAvoid(r, applyBias(r, if (v13) withAi(st0, aiS) else st0, "S", if (v13) aiS else null), stabHist), aiS, nb)
        pushHist(stabHist, d0)
        val ref = aiPick(aiS, d0, nb)
        val ai = if (ref != null) aiData[ref.num] else null
        val d = if (ref != null) (if (ai != null) ai.base else 0) else d0
        lastUsed["S" + (if (ref != null) ref.num else d0)] = phrase
        stabDesign = d
        stabNum = if (ref != null) ref.num else -1
        stabAi = ai
        stabSet = true
        logUse(ai)
        stabTy = Fl10.sTy[d]
        val iv = (if (ai != null && ai.chord != null) ai.chord else Fl10.sIv[d]) ?: Fl10.sIv[d]
        val rt = 48 + tonic
        val iv17 = if (v17) Dark17.darkIv(iv) else iv
        stabChord = IntArray(iv17.size)
        for (k in iv17.indices) {
            var n = rt + (if (v17) 0 else 12) + iv17[k]
            while (n > (if (v17) 67 else 74)) n -= 12
            stabChord[k] = n
        }
        stabShift = 0
        rebuildStab()
        if (r.nextInt(10) < 4) {
            val cs = intArrayOf(3, 5, 5, 7, 7)
            stabCyc = cs[r.nextInt(cs.size)]
            stabPh = r.nextInt(stabCyc)
            parse("", stabV)
        } else {
            stabCyc = 0
            if (r.nextInt(100) < 25) parse(euclidFor(r, 7), stabV) else parse(Pat10.STAB[r.nextInt(Pat10.STAB.size)], stabV)
        }
        val sp = if (ai != null) ai.p else null
        if (ai != null) {
            val ap = ai.pat
            if (ap != null) {
                stabCyc = 0
                for (i in 0 until 16) stabV[i] = ap[i]
            }
        }
        stabTop = (if (sp != null) sp[0] else Fl10.sTop[d]) * (0.8f + r.nextFloat() * 0.4f)
        stabDec = (if (sp != null) sp[1] else Fl10.sDec[d]) * (0.8f + r.nextFloat() * 0.4f)
        stabFd = (if (sp != null) sp[2] else Fl10.sFd[d]) * (0.8f + r.nextFloat() * 0.4f)
        stabQ = (if (sp != null) sp[3] else Fl10.sQ[d]) * (0.8f + r.nextFloat() * 0.4f)
        stabSend = 0.12f + 0.25f * w[2] + (if (d == 0) 0.08f else 0f)
        if (v17) {
            stabTop *= 0.7f
            stabSend *= 0.75f
        }
        stabPan = (r.nextFloat() - 0.5f) * 0.5f
        stabSw = 0f
        stabAcc = 1f
    }

    private fun rebuildStab() {
        stabCur = IntArray(stabChord.size)
        for (k in stabChord.indices) stabCur[k] = stabChord[k] + stabShift
    }

    private fun pickTex(r: Random) {
        val x = r.nextFloat()
        tex = if (x < 0.5f) 0 else if (x < 0.8f) 1 else 2
    }

    private fun moveKey(r: Random) {
        val x = r.nextFloat()
        val dn = if (x < 0.4f) 1 else if (x < 0.8f) -1 else 7
        camNum = (((camNum - 1 + dn) % 12) + 12) % 12 + 1
        tonic = Camelot.tonicOf(camNum, true)
    }

    // ---- パーカッション ----
    private fun activeList(): ArrayList<Line10> {
        val a = ArrayList<Line10>()
        for (l in lines) if (l.endBar < 0) a.add(l)
        return a
    }

    private fun activeCount(): Int = activeList().size

    private fun kindsInUse(except: Line10?): BooleanArray {
        val a = BooleanArray(Fl10.KN)
        for (l in lines) if (l.endBar < 0 && l !== except) a[l.kind] = true
        return a
    }

    private fun maxHits(kind: Int): Int = when (kind) {
        2, 7, 8, 12 -> 3
        5, 6 -> 4
        4, 9, 10, 11 -> 6
        else -> 9
    }

    /** ユークリッドのリズム（E(3,8)・E(3,16)・E(5,16)・E(7,16) など。回転つき）を 16 ステップの文字列に */
    private fun euclidFor(r: Random, maxH: Int): String {
        val ks = intArrayOf(3, 5, 7, 3, 2)
        val ns = intArrayOf(16, 16, 16, 8, 8)
        val hits = intArrayOf(3, 5, 7, 6, 4)
        var i = r.nextInt(ks.size)
        var guard = 0
        while (hits[i] > maxH && guard < 6) {
            i = (i + 1) % ks.size
            guard++
        }
        val n = ns[i]
        val rot = r.nextInt(n)
        val k = ks[i]
        val c = CharArray(16) { '.' }
        for (j in 0 until 16) {
            val pos = (j % n + rot) % n
            if ((pos * k) % n < k) c[j] = 'x'
        }
        return String(c)
    }

    private fun newLine(r: Random, bar0: Int, except: Line10?): Line10 {
        val pt0 = mixTab(Fl10.kindAff)
        if (v17) Dark17.tiltKind(pt0)
        val nbp = pt0.size
        val ps = applyBias(r, if (v13) withAi(pt0, aiP) else pt0, "P", if (v13) aiP else null)
        val use = kindsInUse(except)
        var click = false
        for (k in Fl10.CLICK) if (use[k]) click = true
        for (k in 0 until Fl10.KN) {
            if (use[k]) ps[k] *= 0.05f
            for (h in kindHist) if (h == k) ps[k] *= 0.3f
        }
        if (click) for (k in Fl10.CLICK) ps[k] = 0f
        if (phrase < rimBlock) ps[2] = 0f
        ps[2] *= 0.4f
        val kpos = abOverride(weighted(r, ps), aiP, nbp)
        val pref = aiPick(aiP, kpos, nbp)
        val pai = if (pref != null) aiData[pref.num] else null
        val kind = if (pref != null) (if (pai != null) pai.base else 0) else kpos
        pushHist(kindHist, kind)
        lastUsed["P" + (if (pref != null) pref.num else kind)] = phrase
        val ln = Line10(nextId++, kind, 1400f + r.nextFloat() * 1000f)
        val set = Pat10.P[kind]
        val pickPat = set[r.nextInt(set.size)]
        if (r.nextInt(100) < 35) parse(euclidFor(r, maxHits(kind)), ln.v) else parse(pickPat, ln.v)
        val nts = if (kind == 9) intArrayOf(0, 5, 7) else intArrayOf(0, 7, 12)
        for (i in 0 until 16) ln.nt[i] = nts[r.nextInt(3)]
        ln.pan = (r.nextFloat() - 0.5f) * 1.2f
        ln.off = (r.nextFloat() - 0.5f) * 0.2f
        ln.startBar = bar0
        ln.sw = if (r.nextInt(3) == 0) r.nextFloat() * 0.08f else 0f
        ln.dm = 0.85f + r.nextFloat() * 0.3f
        ln.fm = 0.8f + r.nextFloat() * 0.4f
        val isClick = Fl10.isClk(kind)
        ln.prob = if (isClick) 0.7f + r.nextFloat() * 0.25f else if (r.nextInt(4) == 0) 0.8f + r.nextFloat() * 0.15f else 1f
        if (pref != null) {
            ln.aiNum = pref.num
            ln.ai = pai
            if (pai != null) {
                val ap = pai.pat
                if (ap != null) for (i in 0 until 16) ln.v[i] = ap[i]
                val pp = pai.p
                if (pp != null) {
                    ln.dm *= pp[0]
                    ln.pm = pp[1]
                    ln.fm *= pp[2]
                }
                logUse(pai)
            }
        }
        return ln
    }

    private fun retire(r: Random, old: Line10, bar0: Int, len: Int) {
        old.endBar = bar0 + len
        if (old.kind == 2) rimBlock = phrase + 6 + r.nextInt(6)
    }

    private fun replaceLine(r: Random, old: Line10, bar0: Int) {
        val nl = newLine(r, bar0, old)
        lines.add(nl)
        retire(r, old, bar0, 8)
    }

    private fun churn(r: Random, bar0: Int) {
        val n = activeCount()
        val x = r.nextFloat()
        val cap = 2 + densTarget
        if (n < cap && (n <= 1 || x < 0.45f)) {
            lines.add(newLine(r, bar0, null))
            chg = "パーカッション追加"
            return
        }
        val c = activeList()
        val old = c[r.nextInt(c.size)]
        if (n > cap || (n > 2 && x > 0.7f)) {
            retire(r, old, bar0, 8 * (1 + r.nextInt(2)))
            chg = "パーカッション抜け"
            return
        }
        replaceLine(r, old, bar0)
        chg = "パーカッション入れ替え中"
    }

    // ---- 初期状態 ----
    private fun initState(r: Random) {
        target = pickFlavour(r)
        dwellUntil = 8 + r.nextInt(10)
        for (i in enabled) w[i] = 0.3f / enabled.size
        w[target] += 0.7f
        normW()
        val lo = Fl10.bpmLo[target]
        val hi = Fl10.bpmHi[target]
        bpm = lo + r.nextFloat() * (hi - lo)
        if (v17) bpm = clampF(bpm, 121f, 127f)
        bpmFrom = bpm
        camNum = 1 + r.nextInt(12)
        tonic = Camelot.tonicOf(camNum, true)
        if (v14) initHarmony14()
        rimBlock = 3 + r.nextInt(5)
        nextEvent = 3 + r.nextInt(3)
        netaNext = 2 + r.nextInt(3)
        newKick(r)
        parse(Pat10.KICK, kickPat)
        newBass(r, 8)
        lines.clear()
        lines.add(newLine(r, 0, null))
        lines.add(newLine(r, 8, null))
        lines.add(newLine(r, 16 + 8 * r.nextInt(2), null))
        newStab(r, 32, false)
        if (stabOn) stabFrom = 24 + 8 * r.nextInt(3)
        pickTex(r)
        swing = 0.06f
    }

    // ---- 変化 ----
    private fun mutPat10(v: IntArray, nt: IntArray?, nts: IntArray, r: Random, op: Int, avoid4: Boolean, maxH: Int, minH: Int) {
        when (op) {
            0 -> {
                val i = hitIdx(v, r)
                if (i >= 0) {
                    val j = (i + (if (r.nextBoolean()) 1 else 15)) % 16
                    if (v[j] == 0 && !(avoid4 && j % 4 == 0)) {
                        v[j] = v[i]
                        v[i] = 0
                        if (nt != null) nt[j] = nt[i]
                    }
                }
            }
            1 -> {
                val j = r.nextInt(16)
                if (v[j] == 0 && countHits(v) < maxH && !(avoid4 && j % 4 == 0)) {
                    v[j] = 45 + r.nextInt(35)
                    if (nt != null) nt[j] = nts[r.nextInt(nts.size)]
                }
            }
            2 -> {
                if (countHits(v) > minH) {
                    val i = hitIdx(v, r)
                    if (i >= 0) v[i] = 0
                }
            }
            3 -> {
                val i = hitIdx(v, r)
                if (i >= 0) v[i] = if (v[i] >= 80) 55 else 100
            }
            4 -> {
                val i = hitIdx(v, r)
                if (i >= 0 && nt != null) nt[i] = nts[r.nextInt(nts.size)]
            }
            else -> {
                val d = 1 + r.nextInt(2)
                val dd = if (r.nextBoolean()) d else 16 - d
                val tmp = IntArray(16)
                val tn = IntArray(16)
                for (i in 0 until 16) {
                    tmp[(i + dd) % 16] = v[i]
                    if (nt != null) tn[(i + dd) % 16] = nt[i]
                }
                var ok = true
                if (avoid4) for (i in 0 until 16) if (tmp[i] > 0 && i % 4 == 0) ok = false
                if (ok) {
                    for (i in 0 until 16) {
                        v[i] = tmp[i]
                        if (nt != null) nt[i] = tn[i]
                    }
                }
            }
        }
    }

    private val ghostSteps = intArrayOf(3, 6, 7, 10, 11, 14, 15)

    private fun ghostIdx(r: Random): Int {
        val c = ArrayList<Int>()
        for (s in 0 until 16) if (s % 4 != 0 && kickPat[s] > 0) c.add(s)
        return if (c.isEmpty()) -1 else c[r.nextInt(c.size)]
    }

    private fun addGhost(r: Random) {
        if (ghostIdx(r) >= 0 && countHits(kickPat) >= 6) return
        val j = ghostSteps[r.nextInt(ghostSteps.size)]
        if (kickPat[j] == 0) kickPat[j] = 36 + r.nextInt(18)
    }

    private fun mutKick(r: Random, op: Int) {
        when (op) {
            0 -> {
                val i = ghostIdx(r)
                if (i >= 0) {
                    val j = ghostSteps[r.nextInt(ghostSteps.size)]
                    if (kickPat[j] == 0) {
                        kickPat[j] = kickPat[i]
                        kickPat[i] = 0
                    }
                } else addGhost(r)
            }
            1, 3 -> addGhost(r)
            2 -> {
                val i = ghostIdx(r)
                if (i >= 0) kickPat[i] = 0 else addGhost(r)
            }
            4 -> swBias = clampF(swBias + (r.nextFloat() - 0.5f) * 0.05f, -0.02f, 0.08f)
            5 -> kAcc = 0.8f + r.nextFloat() * 0.2f
            else -> {
                kDecM = clampF(kDecM * (0.85f + r.nextFloat() * 0.3f), 0.7f, 1.35f)
                kPit = clampF(kPit + (r.nextFloat() - 0.5f) * 3f, -2f, 2f)
                kDrive = if (r.nextBoolean()) 0f else 0.1f + r.nextFloat() * 0.5f
                kClkM = 0.6f + r.nextFloat() * 0.8f
            }
        }
    }

    private val bassNts = intArrayOf(0, 7, 10, 12)

    private fun mutBass(r: Random, op: Int) {
        when (op) {
            0 -> mutPat10(bassV, bassN, bassNts, r, 5, true, 12, 1)
            1 -> mutPat10(bassV, bassN, bassNts, r, 1, true, 12, 1)
            2 -> mutPat10(bassV, bassN, bassNts, r, 2, true, 12, 1)
            3 -> {
                val add = countHits(bassV) < 6 && r.nextBoolean()
                for (k in 0 until 2) mutPat10(bassV, bassN, bassNts, r, if (add) 1 else 2, true, 12, 1)
            }
            4 -> bassSw = clampF(bassSw + (r.nextFloat() - 0.5f) * 0.1f, 0f, 0.12f)
            5 -> mutPat10(bassV, bassN, bassNts, r, 3, true, 12, 1)
            6, 7 -> when (r.nextInt(4)) {
                0 -> bassTop = clampF(bassTop * (0.8f + r.nextFloat() * 0.4f), 300f, 1600f)
                1 -> bassAd = clampF(bassAd * (0.8f + r.nextFloat() * 0.4f), 0.06f, 0.7f)
                2 -> bassCd = clampF(bassCd * (0.8f + r.nextFloat() * 0.4f), 0.05f, 0.4f)
                else -> bassQ = 0.35f + r.nextFloat() * 0.35f
            }
            else -> mutPat10(bassV, bassN, bassNts, r, 4, true, 12, 1)
        }
    }

    private val stabNts = intArrayOf(0)

    private fun newCyc(r: Random) {
        val cs = intArrayOf(3, 5, 7)
        var c = cs[r.nextInt(3)]
        if (c == stabCyc) c = cs[(cs.indexOf(c) + 1) % 3]
        stabCyc = c
        stabPh = r.nextInt(c)
    }

    private fun mutStab(r: Random, op: Int) {
        when (op) {
            0 -> if (stabCyc > 0) stabPh = (stabPh + 1 + r.nextInt(stabCyc)) % stabCyc
            else mutPat10(stabV, null, stabNts, r, 5, false, 7, 1)
            1 -> if (stabCyc > 0) newCyc(r) else mutPat10(stabV, null, stabNts, r, 1, false, 7, 1)
            2 -> if (stabCyc > 0) {
                stabCyc = 0
                parse(Pat10.STAB[r.nextInt(Pat10.STAB.size)], stabV)
            } else mutPat10(stabV, null, stabNts, r, 2, false, 7, 1)
            3 -> if (r.nextInt(4) == 0) {
                if (stabCyc > 0) {
                    stabCyc = 0
                    parse(Pat10.STAB[r.nextInt(Pat10.STAB.size)], stabV)
                } else {
                    newCyc(r)
                    parse("", stabV)
                }
            } else if (stabCyc > 0) newCyc(r)
            else mutPat10(stabV, null, stabNts, r, if (countHits(stabV) < 4) 1 else 2, false, 7, 1)
            4 -> stabSw = clampF(stabSw + (r.nextFloat() - 0.5f) * 0.1f, 0f, 0.12f)
            5 -> stabAcc = 0.7f + r.nextFloat() * 0.4f
            6 -> when (r.nextInt(4)) {
                0 -> stabTop = clampF(stabTop * (0.8f + r.nextFloat() * 0.4f), 900f, if (v17) 3000f else 4800f)
                1 -> stabDec = clampF(stabDec * (0.8f + r.nextFloat() * 0.4f), 0.07f, 0.4f)
                2 -> stabFd = clampF(stabFd * (0.8f + r.nextFloat() * 0.4f), 0.05f, 0.25f)
                else -> stabQ = clampF(stabQ * (0.8f + r.nextFloat() * 0.4f), 0.25f, 0.7f)
            }
            7 -> stabPan = clampF(stabPan + (r.nextFloat() - 0.5f) * 0.6f, -0.6f, 0.6f)
            else -> {
                val sh = intArrayOf(0, 2, 5, -2, -5)
                stabShift = sh[r.nextInt(sh.size)]
                rebuildStab()
            }
        }
    }

    private fun mutPerc(r: Random, l: Line10, op: Int) {
        val nts = if (l.kind == 9) intArrayOf(0, 5, 7) else intArrayOf(0, 7, 12)
        val mx = maxHits(l.kind)
        val mn = if (Fl10.isClk(l.kind)) 1 else 2
        when (op) {
            0 -> mutPat10(l.v, l.nt, nts, r, 5, false, mx, mn)
            1 -> mutPat10(l.v, l.nt, nts, r, 1, false, mx, mn)
            2 -> mutPat10(l.v, l.nt, nts, r, 2, false, mx, mn)
            3 -> {
                val add = countHits(l.v) <= 3 || (countHits(l.v) < mx - 1 && r.nextBoolean())
                for (k in 0 until 2) mutPat10(l.v, l.nt, nts, r, if (add) 1 else 2, false, mx, mn)
            }
            4 -> l.sw = clampF(l.sw + (r.nextFloat() - 0.5f) * 0.12f, 0f, 0.14f)
            5 -> mutPat10(l.v, l.nt, nts, r, 3, false, mx, mn)
            6 -> when (r.nextInt(3)) {
                0 -> l.dm = clampF(l.dm * (0.8f + r.nextFloat() * 0.4f), 0.6f, 1.6f)
                1 -> l.pm = clampF(l.pm * (0.92f + r.nextFloat() * 0.16f), 0.85f, 1.2f)
                else -> l.fm = clampF(l.fm * (0.8f + r.nextFloat() * 0.4f), 0.6f, 1.25f)
            }
            7 -> l.pan = clampF(l.pan + (r.nextFloat() - 0.5f) * 0.8f, -0.8f, 0.8f)
            else -> {
                if (r.nextBoolean()) {
                    l.prob = clampF(0.65f + r.nextFloat() * 0.3f, 0.6f, 1f)
                } else if (l.kind != 2 && l.kind != 7 && l.kind != 8) {
                    val i = hitIdx(l.v, r)
                    if (i >= 0) l.rat = l.rat xor (1 shl i)
                }
            }
        }
    }

    private fun mutLane(r: Random, lane: Int, act: ArrayList<Line10>) {
        var op = r.nextInt(9)
        val li = if (lane > 7) 7 else lane
        if (op == lastOp[li]) op = (op + 1 + r.nextInt(8)) % 9
        lastOp[li] = op
        when (lane) {
            0 -> {
                mutKick(r, op)
                chg = "キック変化"
            }
            1 -> {
                mutBass(r, op)
                chg = "ベース変化"
            }
            2 -> {
                mutStab(r, op)
                chg = "スタブ変化"
            }
            else -> {
                val i = lane - 3
                if (i < act.size) {
                    mutPerc(r, act[i], op)
                    chg = "パーカッション変化"
                }
            }
        }
    }

    /** 1 フレーズに 1〜3 本の層が何かする（⏭ では 4〜5 本が 2 回ずつ） */
    private fun mutateLanes(r: Random, heavy: Boolean) {
        val act = activeList()
        val cand = ArrayList<Int>()
        cand.add(0)
        cand.add(1)
        if (stabOn) {
            cand.add(2)
            cand.add(2)
        }
        for (i in act.indices) {
            cand.add(3 + i)
            cand.add(3 + i)
        }
        val x = r.nextInt(10)
        val nl = if (heavy) 4 + r.nextInt(2) else if (x < 4) 1 else if (x < 8) 2 else 3
        val chosen = ArrayList<Int>()
        var guard = 0
        while (chosen.size < nl && guard < 40) {
            guard++
            val c = cand[r.nextInt(cand.size)]
            if (!chosen.contains(c)) chosen.add(c)
        }
        for (c in chosen) {
            mutLane(r, c, act)
            if (heavy) mutLane(r, c, act)
        }
    }

    // ---- 大きな出来事（32〜64 小節ごと） ----
    private fun evFree(bar0: Int): Boolean =
        bar0 >= lowOffTo && bar0 >= stripTo && bar0 >= kickAltTo && bar0 >= spTo && revoiceLeft == 0

    private fun pulseBuild(r: Random) {
        var n = 60 + tonic
        if (n > 70) n -= 12
        pulseNote = n
        if (r.nextInt(3) == 0) parse(euclidFor(r, 7), pulseV) else parse(Pat10.PULSE[r.nextInt(Pat10.PULSE.size)], pulseV)
    }

    private fun arrangeEvent(r: Random, bar0: Int, forced: Int = -1) {
        val free = evFree(bar0)
        val ps = floatArrayOf(1f, 0.8f, 0.8f, 0.7f, 0.9f, 0.9f, 0.9f, 0.9f, 0.7f, 0.8f)
        val dm = if (densTarget == 0) 1.6f else if (densTarget == 2) 0.6f else 1f
        for (i in 6..9) ps[i] *= dm
        if (v11 && curInit) {
            val f = clampF(cur[Req10.EV] * (1f + 0.15f * nzE), 0.2f, 1.5f)
            ps[0] *= f * f
            ps[1] *= f
            ps[3] *= f
            if (f < 0.65f) ps[0] = 0f
        }
        if (v14) ps[3] = 0f
        if (!free) {
            ps[0] = 0f
            ps[1] = 0f
            ps[2] = 0f
            ps[4] = 0f
            for (i in 6..9) ps[i] = 0f
        }
        if (activeCount() < 2) ps[1] = 0f
        for (h in evHist) if (h >= 0) ps[h] = 0f
        var s = 0f
        for (x in ps) s += x
        if (s <= 0f && forced < 0) return
        val e = if (forced >= 0) forced else weighted(r, ps)
        pushHist(evHist, e)
        when (e) {
            0 -> {
                lowOffFrom = bar0
                lowOffTo = bar0 + 8 * (1 + r.nextInt(2))
                chg = "ブレイクダウン"
            }
            1 -> {
                val act = activeList()
                stripKeep = act[r.nextInt(act.size)].id
                stripFrom = bar0
                stripTo = bar0 + 8 * (1 + r.nextInt(2))
                chg = "ストリップ（キックと 1 本だけ）"
            }
            2 -> {
                val act = activeList()
                revoiceIds.clear()
                for (i in act.indices) if (i % 2 == 1) revoiceIds.add(act[i].id)
                for (i in act.indices) if (i % 2 == 0) replaceLine(r, act[i], bar0)
                revoiceLeft = 1
                chg = "パーカッション総入れ替え"
            }
            3 -> {
                moveKey(r)
                newStab(r, bar0, stabOn)
                chg = "キー移動"
            }
            4 -> {
                val a = Pat10.KALT[r.nextInt(Pat10.KALT.size)]
                parse(a, kickAlt)
                kickAltFrom = bar0
                kickAltTo = bar0 + 8 * (1 + r.nextInt(2))
                chg = "キックのリズム変化"
            }
            6, 7, 8, 9 -> {
                spKind = e - 6
                spFrom = bar0
                spTo = bar0 + 8 * (1 + r.nextInt(2))
                spKeep = -1
                if (spKind == 1) {
                    val act = activeList()
                    if (act.isEmpty()) {
                        spKind = 0
                    } else {
                        var pick = act[r.nextInt(act.size)]
                        for (l in act) if (Fl10.isClk(l.kind)) pick = l
                        spKeep = pick.id
                    }
                }
                if (spKind == 3) pulseBuild(r)
                chg = when (spKind) {
                    0 -> "すかすか：キックだけ"
                    1 -> "すかすか：キックとクリック"
                    2 -> "すかすか：ベースだけ"
                    else -> "すかすか：パルスだけ"
                }
            }
            else -> {
                val d = (1f + r.nextFloat()) * (if (r.nextBoolean()) 1f else -1f)
                bpm = clampF(bpm + d, 116f, 129f)
                chg = if (d > 0f) "テンポ上げ" else "テンポ下げ"
            }
        }
    }

    /** 苦手にした音・AI の指示で、層を入れ替える（トークンは "kick" "bass" "stab" "perc" か、設計の鍵 "K3" "B2" "S1" "P9"） */
    private fun doSwaps(r: Random, bar0: Int) {
        var kickDone = false
        var bassDone = false
        var stabDone = false
        for (t in forceSwap) {
            if (t.isEmpty()) continue
            val num = t.substring(1).toIntOrNull() ?: -1
            if ((t == "kick" || (t[0] == 'K' && num == (if (kickNum >= 0) kickNum else kickDesign))) && !kickDone) {
                kickDone = true
                newKick(r)
            } else if ((t == "bass" || (t[0] == 'B' && num == (if (bassNum >= 0) bassNum else bassDesign))) && !bassDone) {
                bassDone = true
                newBass(r, bar0)
            } else if ((t == "stab" || (t[0] == 'S' && num == (if (stabNum >= 0) stabNum else stabDesign))) && !stabDone) {
                stabDone = true
                newStab(r, bar0, stabOn)
            } else if (t == "perc" || t[0] == 'P') {
                val act = activeList()
                if (act.isNotEmpty()) {
                    var pick = act[r.nextInt(act.size)]
                    if (t[0] == 'P') {
                        var found = false
                        for (l in act) if ((if (l.aiNum >= 0) l.aiNum else l.kind) == num) {
                            pick = l
                            found = true
                        }
                        if (!found) continue
                    }
                    replaceLine(r, pick, bar0)
                    chg = "パーカッション入れ替え中"
                }
            }
        }
    }

    private fun step(p: Int) {
        phrase = p
        chg = ""
        val r = Random(StreamGen.mix(seed xor 0x9D44L, p))
        val rq11 = Random(StreamGen.mix(seed xor 0x9E12L, p))
        applyEvents(p)
        val sec0 = sec
        bnd14 = v14 && p > 0 && (heavyNow || (sec0 != null && 8 * p >= sec0.endBar))
        if (v11) v11Update(p)
        if (p == 0) {
            initState(r)
            if (v11) {
                bpm = clampF(bpm, bpmLo11(), bpmHi11())
                bpmFrom = bpm
            }
            if (v14) newSection14(true)
            return
        }
        val bar0 = 8 * p
        val heavy = heavyNow
        heavyNow = false
        val bnd = bnd14

        // テンポ（1 フレーズで少し動く）
        bpmFrom = bpm
        var tb = 0f
        for (i in 0 until Fl10.N) tb += w[i] * (Fl10.bpmLo[i] + Fl10.bpmHi[i]) * 0.5f
        var bw = 0f
        var bc = 0f
        val ctr = floatArrayOf(117.5f, 121f, 124f, 127f)
        for (i in 0 until 4) {
            val f = bias["T$i"] ?: 1f
            bw += f
            bc += f * ctr[i]
        }
        if (bw > 0f) tb = tb * 0.7f + (bc / bw) * 0.3f
        if (v17) tb = tb * 0.4f + 124f * 0.6f
        val bj = (r.nextFloat() - 0.5f) * 0.8f
        bpm += (if (v14 && !bnd) bj * 0.25f else bj) + (tb - bpm) * 0.05f
        if (v11) {
            bpm += bpmKick
            bpmKick = 0f
        }
        if (bpmGoal > 0f) {
            bpm += clampF(bpmGoal - bpm, -0.8f, 0.8f)
            if (abs(bpm - bpmGoal) < 0.3f) bpmGoal = -1f
        }
        if (v11) bpm += clampF(clampF(bpm, bpmLo11(), bpmHi11()) - bpm, -1.5f, 1.5f)
        bpm = clampF(bpm, if (v17) 120f else 116f, if (v17) 128f else 129f)
        if (!v11 && p >= densLock && p % 4 == 1) densTarget = weighted(r, applyBias(r, floatArrayOf(0.25f, 0.45f, 0.3f), "D"))

        // 味の重みは、3〜5 分ごとに目標が変わり、はっきり動く
        if (heavy || p >= dwellUntil) {
            pushHist(tgtHist, target)
            target = pickFlavour(r)
            dwellUntil = p + 8 + r.nextInt(12)
        }
        val rate = if (heavy) 0.45f else 0.16f
        val df = dirFlav
        val useDf = df != null && p <= dirFlavUntil
        for (i in 0 until Fl10.N) {
            val g0 = if (useDf && df != null) df[i] else if (i == target) 1f else 0f
            val goal = if (v11 && curInit) 0.55f * g0 + 0.45f * cur[Req10.FL + i] else g0
            w[i] += (goal - w[i]) * rate
            if (!enabled.contains(i)) w[i] = 0f
        }
        normW()
        var sw = 0f
        for (i in 0 until Fl10.N) sw += w[i] * Fl10.swingBase[i]
        swing = clampF(if (v17) 0.5f * (sw + swBias) else sw + swBias, 0f, 0.14f)

        // パーカッション総入れ替えの後半
        if (revoiceLeft > 0) {
            revoiceLeft = 0
            for (id in revoiceIds) {
                for (l in lines) if (l.id == id && l.endBar < 0) {
                    replaceLine(r, l, bar0)
                    break
                }
            }
            revoiceIds.clear()
            chg = "パーカッション総入れ替え（後半）"
        }

        // 長く居座るリムは抜ける
        for (l in lines) {
            if (l.kind == 2 && l.endBar < 0 && bar0 - l.startBar >= 24 && (!v14 || bnd) && r.nextInt(2) == 0) {
                retire(r, l, bar0, 8)
                chg = "リム抜け"
            }
        }
        if (activeCount() < 2) lines.add(newLine(r, bar0, null))

        // 1〜3 本の層が小さな変化
        val mf = if (v11 && curInit) clampF(cur[Req10.MU] * (1f + 0.15f * nzE), 0.3f, 1.6f) else 1f
        // v14：区間の途中では、ランダムな変化はしない（過程だけが動く）。境目でだけ変える
        if (!v14 || bnd) {
            if (!v11 || heavy || rq11.nextFloat() < 0.45f + 0.55f * minOf(mf, 1f)) mutateLanes(r, heavy)
            if (v11 && !heavy && mf > 1f && rq11.nextFloat() < mf - 1f) mutateLanes(r, false)
        }

        // パーカッションの出入り・入れ替え（16 小節の区切り。v14 は区間の境目だけ）
        val doChurn = if (v14) (heavy || (bnd && r.nextFloat() < 0.6f * mf)) else (heavy || (p % 2 == 0 && r.nextFloat() < 0.45f * mf))
        if (doChurn) churn(r, bar0)

        // ベース（と、ときどきキックとキー）の入れ替え（32 小節の区切り）
        var keyMoved = false
        val doBass = if (v14) (heavy || (bnd && r.nextFloat() < 0.4f * mf)) else (heavy || (p % 4 == 0 && r.nextFloat() < 0.45f * mf))
        if (doBass) {
            newBass(r, bar0)
            chg = "ベース入れ替え中"
            if (r.nextInt(if (heavy) 2 else 3) == 0) newKick(r)
            if (r.nextFloat() < (if (heavy) 0.5f else 0.25f) && !v14) {
                moveKey(r)
                keyMoved = true
                chg = "ベース入れ替え中 · キー移動"
            }
        }
        if (keyMoved) {
            newStab(r, bar0, stabOn)
        } else if (if (v14) ((heavy && r.nextBoolean()) || (bnd && r.nextFloat() < 0.5f * mf)) else ((heavy && r.nextBoolean()) || (p % 4 == 2 && r.nextFloat() < 0.45f * mf))) {
            newStab(r, bar0, false)
            chg = if (stabOn) "スタブ入れ替え中" else "スタブ抜け"
        }

        // 苦手・AI の指示による入れ替え
        if (forceSwap.isNotEmpty()) {
            doSwaps(r, bar0)
            forceSwap.clear()
        }

        // 大きな出来事
        if (forceEv >= 0) {
            arrangeEvent(r, bar0, forceEv)
            forceEv = -1
        } else if (heavy) {
            if (r.nextBoolean()) arrangeEvent(r, bar0)
        } else if (if (v14) (bnd && r.nextFloat() < 0.45f) else p >= nextEvent) {
            arrangeEvent(r, bar0)
            val ei = 4 + r.nextInt(5)
            nextEvent = if (v11 && curInit) p + Math.round(ei / clampF(cur[Req10.EV] * (1f + 0.15f * nzE), 0.3f, 2f)) else p + ei
        }

        // まれなネタ（小さな音の一発もの）
        if (netaKind >= 0 && bar0 > netaBar) netaKind = -1
        val nx = r.nextInt(6)
        val nq = r.nextInt(100)
        if (netaKind < 0 && p >= netaNext && !v14) {
            netaNext = p + 3 + nx
            if (nq < netaPct()) {
                netaKind = weighted(r, applyBias(r, floatArrayOf(1f, 0.8f, 0.6f, 0.8f, 0.7f), "N"))
                lastUsed["N$netaKind"] = p
                netaBar = bar0 + r.nextInt(8)
                netaStep = r.nextInt(16)
                netaPan = (r.nextFloat() - 0.5f) * 1.2f
            }
        }

        if (if (v14) (bnd && r.nextFloat() < 0.5f) else (p % 4 == 3 && r.nextFloat() < 0.25f)) pickTex(r)

        var i = lines.size - 1
        while (i >= 0) {
            val e = lines[i].endBar
            if (e in 0..bar0) lines.removeAt(i)
            i--
        }
        if (v14 && bnd) newSection14(false)
    }

    // ---- v14：区間・和声・過程 ----
    /** セルの音量（おやすみで小さく、AI の「和音の強さ」にも従う）。ドラムより少し下に置く */
    fun cellGain14(): Float {
        var g = 0.85f
        if (v11) {
            g *= laneAdj[2]
            if (effMode == 5) g *= 0.35f + 0.65f * sleepE(phrase)
        }
        return g
    }

    fun qual14(b: Int): Int = sec?.qAt(b) ?: 0

    /** 振り子のとき、この小節の和音の根音の、区間の和音（tonic）からのずれ（半音）。ベースと和音が使う */
    fun chShift14(b: Int): Int = sec?.shiftAt(b) ?: 0

    fun layerOk14(l: Line10, b: Int, s: Int): Boolean {
        val sc = sec ?: return true
        return sc.layerOk(l.id, b, s)
    }

    /** ホームの STATUS に出す短い英語（例「PHASE 5/16 · Am7」） */
    fun status14(b: Int): String {
        val s = sec ?: return ""
        val s15 = sec15
        if (v15 && s15 != null) {
            val nx = Chord14.name(s.pcAt(b + s.loopBars), s.qAt(b + s.loopBars))
            val cur = Chord14.name(s.pcAt(b), s.qAt(b))
            val pg = s15.prog(b)
            if (v16 && s15.rec16 >= 0) {
                val rb = b - s15.startBar
                val tail16 = if (s15.rec16 == 6 || s15.rec16 == 19) s.procText(b) else if (Rec17.tech(s15.rec16)) Gen16.prog(s15, rb) else pg
                return Rec17.label(s15.rec16) + " · " + cur + " > " + nx + (if (tail16.isNotEmpty()) " · $tail16" else "")
            }
            val tail = if (s15.rec == 9) s.procText(b) else pg
            return Rec15.label(s15.rec) + " · " + cur + " > " + nx + (if (tail.isNotEmpty()) " · $tail" else "")
        }
        return s.procText(b) + " · " + Chord14.name(s.pcAt(b), s.qAt(b))
    }

    /** 次の過程の一歩までの小節数（NEXT CHANGE の表示用。0〜stepBars-1） */
    fun barsToStep14(b: Int): Int {
        val s = sec ?: return 0
        if (v15) {
            val rr = (b - s.startBar) % 4
            return if (rr < 0) 0 else 3 - rr
        }
        val r = (b - s.startBar) % s.stepBars
        return if (r < 0) 0 else s.stepBars - 1 - r
    }

    private fun initHarmony14() {
        homeTonic = tonic
        val rr = Random(StreamGen.mix(seed xor 0x14C0L, 0))
        pickRing14(rr)
        ringPos = rr.nextInt(ring.size / 2)
        tonic = (homeTonic + ring[2 * ringPos]) % 12
    }

    /** 和音の輪を選ぶ（好みと AI の輪が効く。約 25% は好みを無視） */
    private fun pickRing14(rr: Random) {
        val tab = floatArrayOf(1f, 1f, 1f)
        val nb = tab.size
        val d0 = abOverride(weighted(rr, applyBias(rr, withAi(tab, aiH), "H", aiH)), aiH, nb)
        val ref = aiPick(aiH, d0, nb)
        val ai = if (ref != null) aiData[ref.num] else null
        val st = if (ai != null) ai.steps else null
        if (ref != null && ai != null && st != null && st.size >= 4) {
            val a = IntArray(st.size * 2)
            for (i in st.indices) {
                a[2 * i] = ((st[i][0] % 12) + 12) % 12
                a[2 * i + 1] = st[i][1].coerceIn(0, 4)
            }
            ring = a
            ringNum = ref.num
            lastUsed["H" + ref.num] = phrase
            logUse(ai)
        } else {
            val di = if (d0 in 0 until nb) d0 else 0
            ring = Chord14.RINGS[di]
            ringNum = -1
            lastUsed["H$di"] = phrase
        }
        ringPos = 0
    }

    private fun moveHome14(rr: Random) {
        val x = rr.nextFloat()
        val dn = if (x < 0.4f) 1 else if (x < 0.8f) -1 else 7
        camNum = (((camNum - 1 + dn) % 12) + 12) % 12 + 1
        homeTonic = Camelot.tonicOf(camNum, true)
    }

    /** 区間の境目：輪の次の和音へ（ときどき輪を替え、キーを動かす） */
    private fun advanceHarmony14(rr: Random) {
        ringPos = (ringPos + 1) % (ring.size / 2)
        val wrapped = ringPos == 0
        if (wrapped || rr.nextFloat() < 0.1f) pickRing14(rr)
        if (rr.nextFloat() < (if (wrapped) 0.5f else 0.12f)) moveHome14(rr)
    }

    /** 区間の和音の根音に移る。和音（スタブ）は形を保ったまま、近い高さで写す（ベースは bassRoot が tonic から決める） */
    private fun retonic14(np: Int) {
        if (np == tonic) return
        val d = ((np - tonic + 18) % 12) - 6
        tonic = np
        for (k in stabChord.indices) {
            var n = stabChord[k] + d
            if (n > 74) n -= 12
            if (n < 46) n += 12
            stabChord[k] = n
        }
        rebuildStab()
    }

    /** 新しい区間を作る（フレーズの区切りで、乱数は seed と区間の頭のフレーズだけから） */
    private fun newSection14(first: Boolean) {
        val bar0 = 8 * phrase
        val rr = Random(StreamGen.mix(seed xor 0x14A1L, phrase))
        val mood = if (effMode in 1..5) effMode else 1
        val s = Sec14()
        s.startBar = bar0
        // v15：レシピ（乱数は別。v14 までの引き方は変えない）
        val r15 = Random(StreamGen.mix(seed xor 0x15A1L, phrase))
        val dsl15 = dirSecLen
        val rec15 = if (v17) pickRecipe17(r15, mood) else if (v16) pickRecipe16(r15, mood) else if (v15) pickRecipe15(r15, mood) else 0

        // 和声：輪の次の和音（振り子のときは、その次との行き来）
        if (!first && !v15) advanceHarmony14(rr)
        val nr = ring.size / 2
        val a = ringPos % nr
        val bi = (a + 1) % nr
        s.pcA = (homeTonic + ring[2 * a]) % 12
        s.qA = ring[2 * a + 1]
        s.pcB = (homeTonic + ring[2 * bi]) % 12
        s.qB = ring[2 * bi + 1]
        s.pend = rr.nextFloat() < (if (mood == 4) 0.45f else if (mood == 1) 0.15f else 0.3f)
        if (v17) harmony17(s, r15, rec15, first) else if (v16) harmony16(s, r15, rec15, first) else if (v15) harmony15(s, r15, rec15, first)
        retonic14(s.pcA)

        // 音色とセル
        val tp = applyBias(rr, Cel14.timbreTab(mood), "M")
        var ti = pickAvoid(rr, tp, timbHist)
        pushHist(timbHist, ti)
        val nCell = Cel14.N
        val ctab = Cel14.cellTab(mood, ti >= 5)
        val ct = abOverride(pickAvoid(rr, applyBias(rr, withAi(ctab, aiC), "C", aiC), cellHist), aiC, nCell)
        pushHist(cellHist, ct)
        val cref = aiPick(aiC, ct, nCell)
        val cai = if (cref != null) aiData[cref.num] else null
        val cell: Cell14
        if (cref != null && cai != null) {
            cell = Cel14.fromAi(cai)
            s.cellNum = cref.num
            ti = cai.base.coerceIn(0, 7)
            lastUsed["C" + cref.num] = phrase
            logUse(cai)
        } else {
            val di = if (ct in 0 until nCell) ct else 0
            cell = Cel14.design(di)
            s.cellDesign = di
            lastUsed["C$di"] = phrase
        }
        lastUsed["M$ti"] = phrase
        s.timbre = ti
        s.cell = cell
        cell.shuffleRank(rr)

        // 過程（フェーズ・ビルド・足して引く・かみ合い・のびていく）
        val pitched = ti < 5
        val canInter = cell.cyc >= 12 && cell.cyc - cell.n >= 3
        val ptab = Cel14.procTab(mood, canInter, pitched, cell.n)
        var pi: Int
        var pnum = -1
        var aiSb = -1
        var aiMin = -1
        if (dirProc in 0..4) {
            pi = dirProc
        } else {
            val pd = abOverride(pickAvoid(rr, applyBias(rr, withAi(ptab, aiX), "X", aiX), procHist), aiX, 5)
            pushHist(procHist, pd)
            val pref = aiPick(aiX, pd, 5)
            val pai = if (pref != null) aiData[pref.num] else null
            if (pref != null && pai != null) {
                pi = pai.base.coerceIn(0, 4)
                pnum = pref.num
                val pp = pai.p
                if (pp != null && pp.size >= 2) {
                    aiSb = if (pp[0] < 6f) 4 else 8
                    aiMin = pp[1].toInt()
                }
                lastUsed["X" + pref.num] = phrase
                logUse(pai)
            } else {
                pi = if (pd in 0..4) pd else 0
                lastUsed["X$pi"] = phrase
            }
        }
        dirProc = -1
        if (pi == 3 && !canInter) pi = 0
        if (pi == 4 && !pitched) pi = 1
        if (cell.n < 3 && (pi == 1 || pi == 2)) pi = 0
        if (mood == 5 && pi == 1) pi = 2
        if (pi == 3) {
            val c2 = Cell14.complement(cell, rr)
            if (c2 == null) pi = 0 else s.cell2 = c2
        }
        s.proc = pi
        s.procNum = pnum

        // 歩の間隔（4 か 8 小節）と区間の長さ（約 2〜6 分）
        var sb = if (mood == 2) 4 else 8
        if (mood != 5 && rr.nextFloat() < 0.2f) sb = 12 - sb
        if (aiSb > 0) sb = aiSb
        var mb = when (mood) {
            1 -> 112
            2 -> 64
            3 -> 80
            4 -> 144
            else -> 96
        }
        if (aiMin in 8..22) mb = aiMin * 8
        if (dirSecLen in 8..22) mb = dirSecLen * 8
        dirSecLen = -1
        s.subOnly = mood == 5 && pi == 2
        s.rev = !s.subOnly && pi == 1 && (mood == 3 || mood == 4) && rr.nextFloat() < 0.3f
        s.fadeOut = mood == 5
        val c2n = s.cell2
        val period = when (pi) {
            0 -> cell.cyc
            1, 2 -> 2 * (cell.n - 1)
            3 -> 2 * ((if (c2n != null) c2n.n else 2) - 1)
            else -> 16
        }
        val per = if (period < 2) 2 else period
        var total = 1
        var secBars = 16
        while (true) {
            var loops = if (s.subOnly) 1 else maxOf(1, (mb + per * sb - 1) / (per * sb))
            while (loops > 1 && ((per * loops * sb + 8 + 7) / 8) * 8 > 176) loops--
            val tt = if (s.subOnly) maxOf(1, cell.n - 1) else per * loops
            secBars = ((tt * sb + 8 + 7) / 8) * 8
            total = tt
            if (secBars <= 176 || sb <= 4) break
            sb = 4
        }
        if (secBars < mb) secBars = minOf(176, ((mb + 7) / 8) * 8)
        s.stepBars = sb
        s.total = total
        s.period = per
        s.endBar = bar0 + secBars
        s.two = pi == 0 || pi == 3
        s.emerge = pi == 0 && pitched && mood != 5 && rr.nextFloat() < 0.5f
        s.oct = if (mood == 4) -12 else 0

        // 打楽器 1 本の過程（LAYER）：休符を音に置き換えていく（おやすみは逆に減らす）
        s.layerId = -1
        val lpct = if (mood == 2) 0.7f else if (mood == 5) 0.4f else 0.5f
        if (rr.nextFloat() < lpct) {
            val cand = ArrayList<Line10>()
            for (l in lines) {
                if (l.endBar >= 0 || Fl10.isClk(l.kind) || l.id == stripKeep) continue
                var h = 0
                for (x in 0 until 16) if (l.v[x] > 0) h++
                if (h in 4..12) cand.add(l)
            }
            if (cand.isNotEmpty()) {
                val l = cand[rr.nextInt(cand.size)]
                val order = ArrayList<Int>()
                for (x in 0 until 16) if (l.v[x] > 0) order.add(x)
                for (i in order.size - 1 downTo 1) {
                    val j = rr.nextInt(i + 1)
                    val t = order[i]
                    order[i] = order[j]
                    order[j] = t
                }
                for (x in 0 until 16) s.layerRank[x] = -1
                for (k in order.indices) s.layerRank[order[k]] = k
                s.layerHits = order.size
                s.layerId = l.id
                s.layerRev = mood == 5
            }
        }
        if (v16) finish16(s, bar0, r15, mood, rec15, dsl15) else if (v15) finish15(s, bar0, r15, mood, rec15, dsl15)
        sec = s
    }

    // ---- v15：レシピ・和音ループ・場面の長さ ----
    private fun pickRecipe15(r: Random, mood: Int): Int {
        val tab = Rec15.tab(mood)
        for (i in tab.indices) if (((recMask15 shr i) and 1) == 0) tab[i] = 0f
        val forced = dirRec15
        dirRec15 = -1
        if (forced in 0 until Rec15.N && ((recMask15 shr forced) and 1) == 1) {
            pushHist(recHist, forced)
            lastUsed["Z$forced"] = phrase
            return forced
        }
        var sum = 0f
        for (x in tab) sum += x
        if (sum <= 0f) tab[9] = 1f
        val d = pickAvoid(r, applyBias(r, tab, "Z"), recHist)
        pushHist(recHist, d)
        val k = if (d in 0 until Rec15.N) d else 9
        lastUsed["Z$k"] = phrase
        return k
    }

    /** Glass 風の和音ループ（2〜4 和音を 1〜2 小節ごと。レシピによっては輪・2 つの調）。4/8 小節サイクルの終わりに「ループ・ブレーカー」を入れることがある */
    private fun harmony15(s: Sec14, r: Random, rec: Int, first: Boolean) {
        if (!first && r.nextFloat() < 0.3f) moveHome14(r)
        val kind = Loop15.kind[rec]
        var pcs: IntArray
        var qs: IntArray
        var bars = 1
        loopNum15 = -1
        if (kind == 1) {
            pickRing14(r)
            val n = ring.size / 2
            val rot = r.nextInt(n)
            pcs = IntArray(n) { (homeTonic + ring[2 * ((it + rot) % n)]) % 12 }
            qs = IntArray(n) { ring[2 * ((it + rot) % n) + 1].coerceIn(0, 4) }
            bars = 4
        } else if (kind == 2) {
            val a = Loop15.TWO[r.nextInt(Loop15.TWO.size)]
            val sh = if (r.nextBoolean()) 0 else 7
            pcs = IntArray(2) { (homeTonic + sh * it + a[2 * it]) % 12 }
            qs = IntArray(2) { a[2 * it + 1] }
            bars = 8
        } else {
            val nb = Loop15.N
            val tab = FloatArray(nb) { 1f }
            if (kind == 3) for (i in 0 until nb) if (i < 5 || i > 8) tab[i] = 0f
            if (rec == 6) for (i in 0 until nb) if (i != 4 && i != 9 && i != 2 && i != 3) tab[i] = 0f
            val d0 = abOverride(pickAvoid(r, applyBias(r, withAi(tab, aiL), "L", aiL), loopHist), aiL, nb)
            pushHist(loopHist, d0)
            val ref = aiPick(aiL, d0, nb)
            val ai = if (ref != null) aiData[ref.num] else null
            val st = if (ai != null) ai.steps else null
            var arr: IntArray? = null
            if (ref != null && ai != null && st != null && st.size >= 2) {
                val a = IntArray(minOf(st.size, 4) * 2)
                for (i in 0 until a.size / 2) {
                    a[2 * i] = ((st[i][0] % 12) + 12) % 12
                    a[2 * i + 1] = st[i][1].coerceIn(0, 4)
                }
                arr = a
                loopNum15 = ref.num
                lastUsed["L" + ref.num] = phrase
                logUse(ai)
            } else {
                val di = if (d0 in 0 until nb) d0 else 0
                arr = Loop15.L[di]
                lastUsed["L$di"] = phrase
            }
            val a = arr ?: Loop15.L[0]
            val n = a.size / 2
            pcs = IntArray(n) { (homeTonic + a[2 * it]) % 12 }
            qs = IntArray(n) { a[2 * it + 1].coerceIn(0, 4) }
            bars = if (kind == 3) (if (rec == 2) 8 else 4) else (if (r.nextInt(3) == 0) 2 else 1)
        }
        s.loopPc = pcs
        s.loopQ = qs
        s.loopBars = bars
        s.brkEvery = 0
        if (kind == 0 && pcs.size >= 3 && r.nextFloat() < 0.35f) {
            val be = if (bars * pcs.size <= 4) 8 else 16
            val bk = Loop15.BRK[r.nextInt(Loop15.BRK.size)]
            s.brkEvery = be
            s.brkPc = (homeTonic + bk[0]) % 12
            s.brkQ = bk[1]
        }
        s.pcA = pcs[0]
        s.qA = qs[0]
        s.pcB = s.pcA
        s.qB = s.qA
        s.pend = false
    }

    /** 場面の長さ・レシピの状態・ドラムの感じ・テンポの移りを決める（乱数は r だけ） */
    private fun finish15(s: Sec14, bar0: Int, r: Random, mood: Int, rec: Int, dsl: Int) {
        val lo = intArrayOf(24, 48, 96)[sceneLen15.coerceIn(0, 2)]
        val hi = intArrayOf(40, 72, 120)[sceneLen15.coerceIn(0, 2)]
        var len = lo + 8 * r.nextInt((hi - lo) / 8 + 1)
        len = when (mood) {
            1 -> len * 5 / 4
            2 -> len * 4 / 5
            5 -> len * 11 / 10
            else -> len
        }
        if (dsl in 8..22) len = dsl * 8
        len = ((len + 4) / 8) * 8
        if (len < 24) len = 24
        if (len > 176) len = 176
        s.endBar = bar0 + len
        if (s.total < 512) s.total = 512
        // 選んだ素材の印（レシピ 9 以外はセルと過程を使わない）
        if (rec != 9) {
            s.cellNum = -1
            s.procNum = -1
        }
        // 主旋律の音色（好みが効く。AI のも）
        val mt = floatArrayOf(0.35f, 0.2f, 0.25f, 0.2f)
        if (mood == 5) mt[2] += 0.3f
        val nb = mt.size
        val md = abOverride(pickAvoid(r, applyBias(r, withAi(mt, aiY), "Y", aiY), melHist), aiY, nb)
        pushHist(melHist, md)
        val mref = aiPick(aiY, md, nb)
        val mai = if (mref != null) aiData[mref.num] else null
        var melTy = if (md in 0 until nb) md else 0
        if (mref != null && mai != null) {
            melTy = mai.base.coerceIn(0, 3)
            lastUsed["Y" + mref.num] = phrase
            logUse(mai)
        } else {
            lastUsed["Y$melTy"] = phrase
        }
        // モジュールの AI 素材
        var oai: AiItem? = null
        if (rec == 5 && aiO.isNotEmpty()) {
            val ot = floatArrayOf(0.6f)
            val od = abOverride(pickAvoid(r, applyBias(r, withAi(ot, aiO), "O", aiO), IntArray(1) { -1 }), aiO, 1)
            val oref = aiPick(aiO, od, 1)
            val oa = if (oref != null) aiData[oref.num] else null
            if (oref != null && oa != null) {
                oai = oa
                lastUsed["O" + oref.num] = phrase
                logUse(oa)
            }
        }
        val blend = mood == 2 && r.nextFloat() < 0.6f
        val sc = Sec15.make(rec, mood, len, r, bar0, homeTonic, s.loopBars, melodyOn15, melTy, if (mref != null) mai else null, oai, blend)
        // ドラムの感じ（4 つ打ち・ブロークン・ハーフタイム・なし）と、ゆれ（シャッフル）
        sc.feel = 4
        sc.swingAdd = 0f
        if (sc.drum == 2) {
            val x = r.nextFloat()
            sc.feel = if (x < 0.35f) 0 else if (x < 0.6f) 1 else if (x < 0.8f) 2 else 3
            if (r.nextFloat() < 0.3f) sc.swingAdd = 0.06f
        } else if (sc.drum == 3) {
            sc.feel = 3
        } else if (sc.drum == 1) {
            sc.feel = 0
        }
        sc.dropBar = sc.drum >= 2 && len >= 32 && r.nextFloat() < 0.5f
        sc.loopId = loopHist[0]
        swingAdd15 = sc.swingAdd
        // テンポの移り（ときどき）
        if (r.nextFloat() < 0.35f) bpmGoal = clampF(bpm + (if (r.nextBoolean()) 3f else -3f), if (v17) 120f else 116f, if (v17) 128f else 129f)
        sec15 = sc
    }

    // ---- v16：ミニマルテクノ first（テクノのレシピ 10 個。v15 のレシピはまれなインタールード）----
    private fun pickRecipe16(r: Random, mood: Int): Int {
        val mask = if ((recMask15 and 0x3FFFFF) == 0) 0x3FF else (recMask15 and 0x3FFFFF)
        val techMask = mask and 0x3FF
        val intMask = (mask shr Rec16.NT) and 0xFFF
        val xi = r.nextFloat()
        val forced = dirRec15
        dirRec15 = -1
        if (forced in 0 until Rec16.N && ((mask shr forced) and 1) == 1) {
            pushHist(recHist, forced)
            lastUsed["Q$forced"] = phrase
            sinceInt16 = if (forced >= Rec16.NT) 0 else sinceInt16 + 1
            return forced
        }
        val wantInt = intMask != 0 && sinceInt16 >= 3 && xi < 0.22f
        val tab = FloatArray(Rec16.N)
        if (wantInt) {
            val t15 = Rec15.tab(mood)
            for (i in 0 until Rec15.N) if (((intMask shr i) and 1) == 1) tab[Rec16.NT + i] = t15[i]
        } else {
            val t = Rec16.tab(mood)
            for (i in 0 until Rec16.NT) if (((techMask shr i) and 1) == 1) tab[i] = t[i]
        }
        var sum = 0f
        for (x in tab) sum += x
        if (sum <= 0f) {
            for (i in 0 until Rec16.N) if (((mask shr i) and 1) == 1) tab[i] = 1f
            sum = 0f
            for (x in tab) sum += x
            if (sum <= 0f) tab[0] = 1f
        }
        val d = pickAvoid(r, applyBias(r, tab, "Q"), recHist)
        pushHist(recHist, d)
        val k = if (d in 0 until Rec16.N) d else 0
        lastUsed["Q$k"] = phrase
        sinceInt16 = if (k >= Rec16.NT) 0 else sinceInt16 + 1
        return k
    }

    // ---- v17：ダーク・ミニマル・テクノ（レシピは 0〜9 と 22〜25 がテクノ。インタールードは v16 のまま）----
    private fun pickRecipe17(r: Random, mood: Int): Int {
        var mask = recMask15 and 0x3FFFFFF
        if ((mask and 0x3C003FF) == 0) mask = Rec17.DEF
        val intMask = (mask shr Rec16.NT) and 0xFFF
        val xi = r.nextFloat()
        val forced = dirRec15
        dirRec15 = -1
        if (forced in 0 until Rec17.N && ((mask shr forced) and 1) == 1) {
            pushHist(recHist, forced)
            lastUsed["Q$forced"] = phrase
            sinceInt16 = if (!Rec17.tech(forced)) 0 else sinceInt16 + 1
            return forced
        }
        val wantInt = intMask != 0 && sinceInt16 >= 3 && xi < 0.22f
        val tab = FloatArray(Rec17.N)
        if (wantInt) {
            val t15 = Rec15.tab(mood)
            for (i in 0 until Rec15.N) if (((intMask shr i) and 1) == 1) tab[Rec16.NT + i] = t15[i]
        } else {
            val t = Rec17.tab(mood)
            for (i in t.indices) {
                val k = Rec17.idx(i)
                if (((mask shr k) and 1) == 1) tab[k] = t[i]
            }
        }
        var sum = 0f
        for (x in tab) sum += x
        if (sum <= 0f) {
            for (i in 0 until Rec17.N) if (Rec17.tech(i) && ((mask shr i) and 1) == 1) tab[i] = 1f
            sum = 0f
            for (x in tab) sum += x
            if (sum <= 0f) tab[0] = 1f
        }
        val d = pickAvoid(r, applyBias(r, tab, "Q"), recHist)
        pushHist(recHist, d)
        val k = if (d in 0 until Rec17.N) d else 0
        lastUsed["Q$k"] = phrase
        sinceInt16 = if (!Rec17.tech(k)) 0 else sinceInt16 + 1
        return k
    }

    /** v17 の和音：暗い質（m(add11)・m7・sus2・5度・4度の積み重ね）。1 つの和音を長く、か b2 / bVI / bVII の振り子。インタールードは v15 の和音を暗い質に置き換える */
    private fun harmony17(s: Sec14, r: Random, rec: Int, first: Boolean) {
        if (!Rec17.tech(rec)) {
            harmony15(s, r, rec - Rec16.NT, first)
            val lq = s.loopQ
            if (lq != null) s.loopQ = IntArray(lq.size) { Dark17.darkQ(lq[it]) }
            s.qA = Dark17.darkQ(s.qA)
            s.qB = Dark17.darkQ(s.qB)
            return
        }
        if (!first && r.nextFloat() < 0.3f) moveHome14(r)
        loopNum15 = -1
        val pcs: IntArray
        val qs: IntArray
        val bars: Int
        if (r.nextFloat() < 0.5f) {
            pcs = intArrayOf(homeTonic % 12)
            qs = intArrayOf(Pend17.ONE[r.nextInt(Pend17.ONE.size)])
            bars = 8
        } else {
            val pd = Pend17.L[r.nextInt(Pend17.L.size)]
            pcs = IntArray(2) { (homeTonic + pd[2 * it]) % 12 }
            qs = IntArray(2) { pd[2 * it + 1] }
            bars = if (r.nextFloat() < 0.7f) 8 else 4
        }
        s.loopPc = pcs
        s.loopQ = qs
        s.loopBars = bars
        s.brkEvery = 0
        s.pcA = pcs[0]
        s.qA = qs[0]
        s.pcB = s.pcA
        s.qB = s.qA
        s.pend = false
    }

    /** テクノの和音：1 つの和音か 2 和音の振り子（4〜8 小節ごと）、PULSE・DUB は 3〜4 和音のゆっくりしたループ。インタールードは v15 のまま */
    private fun harmony16(s: Sec14, r: Random, rec: Int, first: Boolean) {
        if (rec >= Rec16.NT) {
            harmony15(s, r, rec - Rec16.NT, first)
            return
        }
        if (!first && r.nextFloat() < 0.3f) moveHome14(r)
        loopNum15 = -1
        val pcs: IntArray
        val qs: IntArray
        val bars: Int
        if (rec == 1 || rec == 5) {
            val nb = Loop15.N
            val tab = FloatArray(nb)
            for (i in Pend16.SLOW) tab[i] = 1f
            val d0 = abOverride(pickAvoid(r, applyBias(r, withAi(tab, aiL), "L", aiL), loopHist), aiL, nb)
            pushHist(loopHist, d0)
            val ref = aiPick(aiL, d0, nb)
            val ai = if (ref != null) aiData[ref.num] else null
            val st = if (ai != null) ai.steps else null
            val arr: IntArray
            if (ref != null && ai != null && st != null && st.size >= 2) {
                val a = IntArray(minOf(st.size, 4) * 2)
                for (i in 0 until a.size / 2) {
                    a[2 * i] = ((st[i][0] % 12) + 12) % 12
                    a[2 * i + 1] = st[i][1].coerceIn(0, 4)
                }
                arr = a
                loopNum15 = ref.num
                lastUsed["L" + ref.num] = phrase
                logUse(ai)
            } else {
                val di = if (d0 in 0 until nb) d0 else 0
                arr = Loop15.L[di]
                lastUsed["L$di"] = phrase
            }
            val n = arr.size / 2
            pcs = IntArray(n) { (homeTonic + arr[2 * it]) % 12 }
            qs = IntArray(n) { arr[2 * it + 1].coerceIn(0, 4) }
            bars = 4
        } else if (r.nextFloat() < 0.4f) {
            pcs = intArrayOf(homeTonic % 12)
            qs = intArrayOf(Pend16.ONE[r.nextInt(Pend16.ONE.size)])
            bars = 8
        } else {
            val pd = Pend16.L[r.nextInt(Pend16.L.size)]
            pcs = IntArray(2) { (homeTonic + pd[2 * it]) % 12 }
            qs = IntArray(2) { pd[2 * it + 1] }
            bars = if (r.nextBoolean()) 4 else 8
        }
        s.loopPc = pcs
        s.loopQ = qs
        s.loopBars = bars
        s.brkEvery = 0
        s.pcA = pcs[0]
        s.qA = qs[0]
        s.pcB = s.pcA
        s.qB = s.qA
        s.pend = false
    }

    /** テクノの場面：長さ・レシピの状態・キックの感じ・テンポの移りを決める（乱数は r だけ）。インタールードは 16〜32 小節 */
    private fun finish16(s: Sec14, bar0: Int, r: Random, mood: Int, rec: Int, dsl: Int) {
        val inter = !Rec17.tech(rec)
        var len: Int
        if (inter) {
            len = 16 + 8 * r.nextInt(3)
        } else {
            val lo = intArrayOf(24, 48, 96)[sceneLen15.coerceIn(0, 2)]
            val hi = intArrayOf(40, 72, 120)[sceneLen15.coerceIn(0, 2)]
            len = lo + 8 * r.nextInt((hi - lo) / 8 + 1)
            len = when (mood) {
                1 -> len * 5 / 4
                2 -> len * 4 / 5
                5 -> len * 11 / 10
                else -> len
            }
            if (dsl in 8..22) len = dsl * 8
            len = ((len + 4) / 8) * 8
            if (len < 24) len = 24
            if (len > 176) len = 176
        }
        s.endBar = bar0 + len
        if (s.total < 512) s.total = 512
        // セルと過程は、CLICK / MICRO（と v15 の MINIMAL TECHNO のインタールード）だけが使う
        if (!(rec == 6 || rec == 19)) {
            s.cellNum = -1
            s.procNum = -1
        }
        if (rec == 6) {
            s.timbre = 5 + r.nextInt(3)
            if (s.proc == 4) s.proc = if (s.cell.n >= 3) 1 else 0
        }
        // フック・主旋律の音色（好みが効く。AI のも）
        val mt = floatArrayOf(0.35f, 0.2f, 0.25f, 0.2f)
        if (mood == 5) mt[2] += 0.3f
        val nb = mt.size
        val md = abOverride(pickAvoid(r, applyBias(r, withAi(mt, aiY), "Y", aiY), melHist), aiY, nb)
        pushHist(melHist, md)
        val mref = aiPick(aiY, md, nb)
        val mai = if (mref != null) aiData[mref.num] else null
        var melTy = if (md in 0 until nb) md else 0
        if (mref != null && mai != null) {
            melTy = mai.base.coerceIn(0, 3)
            lastUsed["Y" + mref.num] = phrase
            logUse(mai)
        } else {
            lastUsed["Y$melTy"] = phrase
        }
        // モジュールの AI 素材（MODULE TECHNO と MODULES のインタールード）
        var oai: AiItem? = null
        if ((rec == 3 || rec == 22 || rec == Rec16.NT + 5) && aiO.isNotEmpty()) {
            val ot = floatArrayOf(0.6f)
            val od = abOverride(pickAvoid(r, applyBias(r, withAi(ot, aiO), "O", aiO), IntArray(1) { -1 }), aiO, 1)
            val oref = aiPick(aiO, od, 1)
            val oa = if (oref != null) aiData[oref.num] else null
            if (oref != null && oa != null) {
                oai = oa
                lastUsed["O" + oref.num] = phrase
                logUse(oa)
            }
        }
        val sc: Sec15
        if (inter) {
            sc = Sec15.make(rec - Rec16.NT, mood, len, r, bar0, homeTonic, s.loopBars, melodyOn15, melTy, if (mref != null) mai else null, oai, true)
            sc.rec16 = rec
            if (sc.drum == 3 && r.nextFloat() < 0.3f) sc.drum = 0
            sc.feel = if (sc.drum == 3) 3 else if (sc.drum == 2) 1 else if (sc.drum == 1) 0 else 4
            sc.swingAdd = 0f
            sc.dropBar = false
        } else {
            sc = if (v17) Sec17.make(rec, mood, len, r, bar0, homeTonic, melodyOn15, melTy, oai, Random(StreamGen.mix(seed xor 0x17A1L, phrase))) else Sec16.make(rec, mood, len, r, bar0, homeTonic, melodyOn15, melTy, oai)
            // キックの感じ：4 つ打ちが多く、ときどきブロークン・ハーフタイム（直前と同じ感じは避ける）
            val x = r.nextFloat()
            var f = if (x < 0.2f) 0 else if (x < 0.75f) 1 else if (x < 0.9f) 2 else 3
            if (f == lastFeel16 && r.nextFloat() < 0.6f) f = if (f == 1) 0 else 1
            lastFeel16 = f
            sc.feel = f
            sc.swingAdd = if (r.nextFloat() < 0.25f) 0.06f else 0f
            sc.dropBar = len >= 32 && r.nextFloat() < 0.35f
            if (v17) Sec17.finish(sc, rec, Random(StreamGen.mix(seed xor 0x17B1L, phrase)))
        }
        sc.loopId = loopHist[0]
        swingAdd15 = sc.swingAdd
        // テンポの移り（ときどき）
        if (r.nextFloat() < 0.35f) bpmGoal = clampF(bpm + (if (r.nextBoolean()) 3f else -3f), if (v17) 120f else 116f, if (v17) 128f else 129f)
        sec15 = sc
    }

    fun rec15(): Int = sec15?.rec ?: 9

    /** v15：セル（v14 の過程）はミニマルテクノのレシピだけ。ほかは Gen15 の層が鳴る */
    fun useCell14(): Boolean {
        if (v16) {
            val sc = sec15 ?: return true
            return sc.rec16 == 6 || sc.rec16 == 19
        }
        return !v15 || rec15() == 9
    }

    /** v16：ドラムなしのブレイクダウンの中か */
    private fun inBreak16(s: Sec15, b: Int): Boolean {
        val t = s.t16 ?: return false
        return t.inBreak(b - s.startBar)
    }

    private fun isTechno16(s: Sec15): Boolean = v16 && Rec17.tech(s.rec16) && s.t16 != null

    private val K_FLOOR = intArrayOf(112, 0, 0, 0, 100, 0, 0, 0, 100, 0, 0, 0, 100, 0, 0, 0)
    private val K_BROKEN = intArrayOf(112, 0, 0, 100, 0, 0, 100, 0, 0, 0, 100, 0, 0, 0, 90, 0)
    private val K_HALF = intArrayOf(112, 0, 0, 0, 0, 0, 0, 0, 0, 0, 100, 0, 0, 0, 0, 0)

    fun kickRow15(row: IntArray, b: Int): IntArray {
        val s = sec15 ?: return row
        val t16 = s.t16
        if (isTechno16(s) && s.rec16 == 9 && t16 != null) {
            return when (t16.kitStage(b - s.startBar)) {
                0 -> K_HALF
                1 -> K_BROKEN
                else -> K_FLOOR
            }
        }
        return when (s.feel) {
            1 -> K_FLOOR
            2 -> K_BROKEN
            3 -> K_HALF
            else -> row
        }
    }

    fun kick15(b: Int): Float {
        val s = sec15 ?: return 1f
        if (isTechno16(s) && inBreak16(s, b)) return 0f
        if (s.dropBar && b == s.endBar() - 2) return 0f
        return when (s.drum) {
            2 -> 1f
            3 -> 0.35f
            else -> 0f
        }
    }

    fun bass15(b: Int): Float {
        val s = sec15 ?: return 1f
        if (isTechno16(s)) {
            if (inBreak16(s, b)) return 0f
            val t = s.t16
            return if (t != null) t.bassMulAt(b - s.startBar) else 1f
        }
        return when (s.drum) {
            2 -> 1f
            3 -> 0.5f
            else -> 0f
        }
    }

    fun stab15(b: Int): Float {
        val s = sec15 ?: return 1f
        if (isTechno16(s)) {
            if (inBreak16(s, b)) return 0f
            val t = s.t16
            return if (t != null) t.stabMulAt(b - s.startBar) else 1f
        }
        return if (s.drum == 2) 1f else 0f
    }

    fun perc15(b: Int): Float {
        val s = sec15 ?: return 1f
        if (isTechno16(s)) {
            if (inBreak16(s, b)) return 0f
            val t = s.t16
            return if (t != null) t.percMul else 1f
        }
        return when (s.drum) {
            2 -> 1f
            3 -> 0.5f
            1 -> 0.3f
            else -> 0f
        }
    }

    fun percStep15(s: Int): Boolean {
        val sc = sec15 ?: return true
        return if (sc.feel == 3) (s and 1) == 0 else true
    }

    /** v16：テクノのレシピ（BEAT SUBSTITUTION）はステップを置き換えながら増やす。ほかは v15 と同じ */
    fun percStep16(b: Int, s: Int): Boolean {
        val sc = sec15 ?: return true
        val t = sc.t16
        if (isTechno16(sc) && t != null) return t.kitOn(b - sc.startBar, s)
        return if (sc.feel == 3) (s and 1) == 0 else true
    }

    // ---- 小節ごとの層の状態 ----
    private fun ramp(b: Int, from: Int, to: Int): Float =
        if (from < 0 || to <= from) 1f else if (b >= from && b < to) 0f else if (b == from - 1 || b == to) 0.6f else 1f

    fun lowMul(b: Int): Float = ramp(b, lowOffFrom, lowOffTo)

    private fun stripMul(b: Int): Float = ramp(b, stripFrom, stripTo)

    private fun supp(b: Int, keep: Boolean): Float = if (keep) 1f else ramp(b, spFrom, spTo)

    private fun bpmLo11(): Float = clampF(cur[Req10.BL] + bpmOff, if (v17) 120f else 116f, if (v17) 127.5f else 128.5f)

    private fun bpmHi11(): Float = clampF(cur[Req10.BH] + bpmOff, bpmLo11() + 0.5f, if (v17) 128f else 129f)

    /** v14：区間の最後の 1 小節は「ひと息（ブレイク）」。キック・ベース・和音・セルを抜く（打楽器は小さく残す）。v13 以前は 1 */
    private fun brk14(b: Int): Float {
        if (!v14) return 1f
        val s = sec ?: return 1f
        if (v16) {
            // v16：フィルターのなじませ（4〜8 小節）を選んだ場面は、1 小節のドロップをしない
            val t16 = sec15?.t16
            if (t16 != null && t16.blend > 0) return 1f
        }
        return if (b == s.endBar - 1) 0f else 1f
    }

    private fun rawKick(b: Int): Float {
        val m = lowMul(b) * supp(b, spKind <= 1) * brk14(b)
        if (!v11 || !curInit) return m
        return m * (0.5f + 0.5f * clampF(cur[Req10.KK], 0f, 1f)) * laneAdj[0] * ramp(b, kdFrom, kdTo)
    }

    private fun rawBass(b: Int): Float = lowMul(b) * stripMul(b) * supp(b, spKind == 2) * (if (v11) laneAdj[1] else 1f) * brk14(b)

    private fun rawLine(l: Line10, b: Int): Float {
        var g = 1f
        if (b < l.startBar + 4) g = (b - l.startBar + 1) / 4f
        if (l.endBar >= 0) {
            val o = (l.endBar - b) / 4f
            if (o < g) g = o
        }
        if (g < 0.2f) g = 0.2f
        if (g > 1f) g = 1f
        var m = (if (l.id == stripKeep) g else g * stripMul(b)) * supp(b, l.id == spKeep)
        if (v14 && brk14(b) == 0f) m *= 0.6f
        if (v11 && curInit) {
            m *= laneAdj[3]
            if (isHighPerc(l.kind)) m *= clampF(cur[Req10.HT], 0.15f, 1.3f)
        }
        return m
    }

    // 無音よけ：抜く仕組み（ブレイク・引き算・すかすか・キック抜き）が重なって全部の音が 0 になる小節では、
    // キック（「ベースだけ」の最中ならベース）を残す。乱数は使わないので、流れの再現は変わらない。
    @Volatile private var guardKey = Long.MIN_VALUE

    private fun guard(b: Int): Int {
        val k = guardKey
        if (k != Long.MIN_VALUE && (k shr 2).toInt() == b) return (k and 3L).toInt()
        var any = rawKick(b) > 0f || (b >= bassFrom && rawBass(b) > 0f) || pulseOn(b) ||
            (stabOn && b >= stabFrom && stripMul(b) * supp(b, false) > 0f)
        if (!any) for (l in lines) if (lineOn(l, b) && rawLine(l, b) > 0f) { any = true; break }
        val mode = if (any) 0 else if (spKind == 2 && spFrom >= 0 && b >= spFrom && b < spTo && b >= bassFrom) 2 else 1
        guardKey = (b.toLong() shl 2) or mode.toLong()
        return mode
    }

    fun kickMul(b: Int): Float {
        val m = rawKick(b)
        if (m > 0f || guard(b) != 1) return m
        return 0.7f * (if (v11) laneAdj[0] else 1f)
    }

    fun kickOn(b: Int): Boolean = kickMul(b) > 0f

    fun bassMul(b: Int): Float {
        val m = rawBass(b)
        if (m > 0f || guard(b) != 2) return m
        return 0.8f * (if (v11) laneAdj[1] else 1f)
    }

    fun bassOn(b: Int): Boolean = b >= bassFrom && bassMul(b) > 0f

    fun lineOn(l: Line10, b: Int): Boolean = b >= l.startBar && (l.endBar < 0 || b < l.endBar)

    fun lineGain(l: Line10, b: Int): Float = rawLine(l, b)

    fun stabActive(b: Int): Boolean = stabOn && b >= stabFrom && stripMul(b) * supp(b, false) > 0f

    fun pulseOn(b: Int): Boolean = spKind == 3 && spFrom >= 0 && b >= spFrom && b < spTo

    fun pulseGain(b: Int): Float = if (b == spFrom || b == spTo - 1) 0.7f else 1f

    fun stabGain(b: Int): Float {
        val g = (b - stabFrom + 1) / 4f
        val gg = if (g > 1f) 1f else if (g < 0.25f) 0.25f else g
        return gg * stripMul(b) * supp(b, false) * (if (v11) laneAdj[2] else 1f) * brk14(b)
    }

    fun stabHit(b: Int, s: Int): Boolean {
        if (stabCyc > 0) {
            val m = b * 16 + s + stabPh
            return m % stabCyc == 0 && (stabCyc > 3 || (m / stabCyc) % 2 == 0)
        }
        return stabV[s] > 0
    }

    fun stabVel(b: Int, s: Int): Float = if (stabCyc > 0) 0.8f else stabV[s] / 127f
}

object Gen10 {
    private val LV = floatArrayOf(0.17f, 0.16f, 0.11f, 0.15f, 0.30f, 0.22f, 0.12f, 0.12f, 0.08f, 0.28f, 0.26f, 0.22f, 0.07f, 0.14f)

    /** 小節 b の演奏データを作る（bs は 1 小節のサンプル数） */
    fun bar(p: Plan10, b: Int, t0: Int, bs: Double, out: ArrayList<Ev10>) {
        p.advanceTo(b / 8)
        val step = bs / 16.0
        val kMul = p.kickMul(b) * p.kick15(b)
        val bMul = p.bassMul(b) * p.bass15(b)
        val bOn = p.bassOn(b)
        val sOn = p.stabActive(b)
        val kp = p.kickParams()
        val bm = p.bassRoot()
        val tb = p.tomBase()
        val kty = p.kickTy()
        val row = if (p.v15) p.kickRow15(p.kickRow(b), b) else p.kickRow(b)
        val v14 = p.v14
        val bsh = if (v14) p.chShift14(b) else 0
        val maj14 = v14 && p.qual14(b) == 1
        val stabCh = if (bsh == 0) p.stabCur else IntArray(p.stabCur.size) { p.stabCur[it] + bsh }
        for (s in 0 until 16) {
            val pos = b + s / 16f
            val odd = (s and 1) == 1
            val base = t0 + s * step + (if (odd) p.swing * step else 0.0)
            if (kMul > 0f && row[s] > 0) {
                val kv = 0.9f * (if (row[s] >= 112) 1f else row[s] / 112f) * kMul * (if (row[s] >= 112) p.kAcc else 1f)
                out.add(Ev10(base.toInt(), Ev10.KICK, kty, kv, 0f, kp[0], kp[1], kp[2], kp[3], kp[4], kp[5], 0, null))
            }
            if (bOn && bMul > 0f && p.bassV[s] > 0) {
                val tt = (base + 0.01 * step + (if (odd) p.bassSw * step else 0.0)).toInt()
                val len = (step * p.bassLen * 0.9).toInt()
                val bn0 = p.bassN[s]
                val bn = if (maj14 && bn0 == 10) 7 else bn0
                out.add(
                    Ev10(
                        tt, Ev10.BASS, p.bassTy, p.bassV[s] / 127f * 0.9f * bMul, 0f, mf8(bm + bsh + bn), p.bassAd,
                        p.bassTop * (1f + 0.4f * p.au(1, pos)), p.bassCd * (1f + 0.35f * p.au(2, pos)), p.bassLo, p.bassQ, len, null
                    )
                )
            }
            for (ln in p.lines) {
                val v = ln.v[s]
                if (v == 0 || !p.lineOn(ln, b)) continue
                if (ln.prob < 1f && s % 4 != 0 && h10(b, s, ln.id + 7) > ln.prob) continue
                if (v14 && !p.layerOk14(ln, b, s)) continue
                if (p.v15 && !(if (p.v16) p.percStep16(b, s) else p.percStep15(s))) continue
                val g = p.lineGain(ln, b) * p.perc15(b)
                if (g <= 0f) continue
                val sw = if (odd) (p.swing + ln.sw) * step else 0.0
                val tt = (t0 + s * step + sw + (ln.off + 0.05f * p.au(7, pos)).toDouble() * step).toInt()
                var pan = ln.pan + 0.2f * p.au(6, pos)
                if (pan > 0.9f) pan = 0.9f
                if (pan < -0.9f) pan = -0.9f
                val soft = Fl10.isClk(ln.kind)
                val hv = h10(b, s, ln.id)
                val jit = if (soft) 0.5f + 0.5f * hv else 0.88f + 0.24f * hv
                val vel = v / 127f * LV[ln.kind] * g * jit
                var x1 = 0f
                var x2 = 0.05f
                when (ln.kind) {
                    0 -> x2 = (0.028f + 0.009f * p.au(0, pos)) * ln.dm
                    1 -> x2 = (0.17f + 0.11f * p.au(0, pos)) * ln.dm
                    2 -> {
                        x1 = (820f + (ln.f - 1400f) * 0.6f) * ln.pm
                        x2 = 0.014f * ln.dm
                    }
                    3 -> x2 = 0.05f * ln.dm
                    4 -> {
                        x1 = mf8(tb + ln.nt[s]) * ln.pm
                        x2 = 0.11f * ln.dm
                    }
                    5 -> x2 = 0.09f * ln.dm
                    6 -> {
                        x1 = ln.f * 0.45f * ln.pm
                        x2 = 0.07f * ln.dm
                    }
                    7 -> x2 = 0.018f * ln.dm
                    8 -> {
                        x1 = mf8(tb + 19 + (ln.nt[s] / 7)) * ln.pm
                        x2 = 0.07f * ln.dm
                    }
                    9 -> {
                        x1 = mf8(tb + 12 + ln.nt[s]) * ln.pm
                        x2 = 0.09f * ln.dm
                    }
                    11 -> {
                        x1 = mf8(tb + 12 + ln.nt[s]) * ln.pm
                        x2 = 0.05f * ln.dm
                    }
                    12 -> x2 = 0.012f * ln.dm
                    13 -> x2 = 0.14f * ln.dm
                    else -> {
                        x1 = mf8(tb + 7 + ln.nt[s]) * ln.pm
                        x2 = 0.14f * ln.dm
                    }
                }
                out.add(Ev10(tt, Ev10.PERC, ln.kind, vel, pan, x1, x2, 0f, ln.fm, 0f, 0f, 0, null))
                if (((ln.rat shr s) and 1) == 1 && !soft) {
                    out.add(Ev10(tt + (step * 0.5).toInt(), Ev10.PERC, ln.kind, vel * 0.5f, pan, x1, x2, 0f, ln.fm, 0f, 0f, 0, null))
                }
            }
            if (p.pulseOn(b) && p.pulseV[s] > 0) {
                val tt = (base + 0.02 * step).toInt()
                out.add(
                    Ev10(
                        tt, Ev10.STAB, 2, 0.55f * p.pulseGain(b), 0f, 1500f * (1f + 0.3f * p.au(3, pos)), 0.2f, 0.09f, 0.4f, 300f, 0f, 0,
                        intArrayOf(p.pulseNote)
                    )
                )
            }
            if (p.netaKind >= 0 && b == p.netaBar && s == p.netaStep) {
                val vox = (h10(b, s, 3) * 5f).toInt().toFloat()
                out.add(
                    Ev10(
                        (t0 + s * step).toInt(), Ev10.NETA, p.netaKind, 0.12f, p.netaPan,
                        mf8(bm + 12 + (if (p.netaKind == 0) 0 else 7)), vox, 0f, 0f, 0f, 0f, (step * 8).toInt(), null
                    )
                )
            }
            if (sOn && p.stabHit(b, s) && (!v14 || p.stabGain(b) > 0f) && p.stab15(b) > 0f) {
                val tt = (base + 0.02 * step + (if (odd) p.stabSw * step else 0.0)).toInt()
                var q = p.stabQ + 0.15f * p.au(4, pos)
                if (q < 0.25f) q = 0.25f
                var pan = p.stabPan + 0.15f * p.au(6, pos)
                if (pan > 0.8f) pan = 0.8f
                if (pan < -0.8f) pan = -0.8f
                out.add(
                    Ev10(
                        tt, Ev10.STAB, p.stabTy, p.stabVel(b, s) * Fl10.sLv[p.stabDesign] * p.stabGain(b) * p.stabAcc * p.stab15(b), pan,
                        p.stabTop * (1f + 0.35f * p.au(3, pos)), p.stabDec, p.stabFd, q, p.stabMin, 0f, 0, stabCh
                    )
                )
            }
        }
        if (v14 && p.useCell14()) Min14.bar(p, b, t0, bs, out)
        if (p.v16) Gen16.bar(p, b, t0, bs, out) else if (p.v15) Gen15.bar(p, b, t0, bs, out)
    }
}


fun layersJa10(p: Plan10, b: Int): String {
    val sb = StringBuilder()
    fun put(s: String) {
        if (sb.isNotEmpty()) sb.append("・")
        sb.append(s)
    }
    if (p.kickOn(b)) put("キック")
    if (p.bassOn(b)) put("ベース")
    var np = 0
    for (l in p.lines) if (p.lineOn(l, b)) np++
    put("パーカッション×$np")
    if (p.stabActive(b)) put("スタブ")
    return sb.toString()
}

private val NN10 = arrayOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")

internal fun noteStr10(m: Int): String = NN10[((m % 12) + 12) % 12] + (m / 12 - 1)

private fun stepsOf(v: IntArray, act: Boolean): IntArray = IntArray(16) { if (v[it] > 0) (if (act) 2 else 1) else 0 }

/** v15：声（VOICE 1〜3）・主旋律（MELODY）・パルス（PULSE）の層 */
private fun lanes15(p: Plan10, s15: Sec15, bar: Int, out: ArrayList<LaneUi>) {
    val rb = bar - s15.startBar
    if (rb < 0 || rb >= s15.len) return
    if (p.laneKey15 != bar) {
        for (a in p.laneSteps15) a.fill(0)
        val tmp = ArrayList<Ev10>()
        if (p.v16) Gen16.bar(p, bar, 0, 1600.0, tmp) else Gen15.bar(p, bar, 0, 1600.0, tmp)
        for (e in tmp) {
            val sl = e.x5.toInt() - 18
            if (sl in 0..4) p.laneSteps15[sl][(e.t / 100).coerceIn(0, 15)] = 2
        }
        p.laneKey15 = bar
    }
    for (slot in 18..22) {
        var any = false
        for (t in s15.tracks) if (t.slot == slot && rb >= t.from && rb < t.to) any = true
        if (!any) continue
        val st = p.laneSteps15[slot - 18]
        val key = if (slot == 21 && s15.rec != 7 && s15.rec != 11) "Y" + s15.melTy else if (slot == 22) "U0" else if (s15.rec16 >= 0) "Q" + s15.rec16 else "Z" + s15.rec
        val ja = if (slot == 21) "主旋律" else if (slot == 22) "パルス" else "声" + (slot - 17)
        val en = if (slot == 21) "MELODY" else if (slot == 22) "PULSE" else "VOICE " + (slot - 17)
        val rank = if (slot == 21) 44 else if (slot == 22) 43 else 42 - (slot - 18)
        out.add(LaneUi(9010 + slot, slot, key, ja, en, 1, "", st, true, rank, false, ' '))
    }
}

/** 画面に出す層の一覧（高い音が上になる順） */
fun lanes10(p: Plan10, bar: Int): List<LaneUi> {
    val out = ArrayList<LaneUi>()
    val kd = p.kickDesign
    val kai = p.kickAi
    out.add(
        LaneUi(
            0, 0, "K" + (if (p.kickNum >= 0) p.kickNum else kd), "キック", if (kai != null) kai.name else Fl10.kickEn[kd], 0,
            noteStr10(28 + (((p.tonic - 4) % 12) + 12) % 12),
            stepsOf(p.kickRow(bar), p.kickOn(bar)), p.kickOn(bar), 10, p.kickNum >= 0, p.abTag(p.kickNum)
        )
    )
    val bd = p.bassDesign
    val bai = p.bassAi
    out.add(
        LaneUi(
            1, 1, "B" + (if (p.bassNum >= 0) p.bassNum else bd), "ベース", if (bai != null) bai.name else Fl10.bassEn[bd], 0,
            noteStr10(p.bassRoot()), stepsOf(p.bassV, p.bassOn(bar)), p.bassOn(bar), 20, p.bassNum >= 0, p.abTag(p.bassNum)
        )
    )
    if (p.pulseOn(bar)) {
        out.add(LaneUi(2, 2, "U0", "パルス", "PULSE", 1, noteStr10(p.pulseNote), stepsOf(p.pulseV, true), true, 45))
    } else if (p.stabActive(bar)) {
        val sv = IntArray(16)
        for (s in 0 until 16) if (p.stabHit(bar, s)) sv[s] = 100
        val sd = p.stabDesign
        val sai = p.stabAi
        out.add(
            LaneUi(
                2, 2, "S" + (if (p.stabNum >= 0) p.stabNum else sd), "和音", if (sai != null) sai.name else Fl10.stabEn[sd], 1,
                noteStr10(p.stabCur[0]), stepsOf(sv, true), true, 40, p.stabNum >= 0, p.abTag(p.stabNum)
            )
        )
    }
    val sc14 = p.sec
    val s15 = p.sec15
    if (p.v15 && s15 != null) lanes15(p, s15, bar, out)
    if (p.v14 && sc14 != null && p.useCell14()) {
        val kk = sc14.k(bar)
        val bb = bar - sc14.startBar
        val con = bar >= sc14.startBar && bar < sc14.endBar - 1
        val v1 = IntArray(16)
        val v2 = IntArray(16)
        if (bb >= 0) {
            for (s in 0 until 16) {
                val m = bb * 16 + s
                if (sc14.deg1(m % sc14.cell.cyc, kk) >= 0) v1[s] = 100
                if (sc14.deg2(m, kk) >= 0) v2[s] = 100
            }
        }
        val ck = if (sc14.cellNum >= 0) "C" + sc14.cellNum else "M" + sc14.timbre
        val ti = sc14.timbre.coerceIn(0, 7)
        val cja = if (sc14.cellNum >= 0) (AiLib.nameJa(sc14.cellNum) ?: "AIのセル") else Cel14.tJa[ti]
        val cen = if (sc14.cellNum >= 0) (AiLib.nameEn(sc14.cellNum) ?: "AI CELL") else Cel14.tEn[ti]
        val cnote = if (sc14.pitched) noteStr10(Min14.cellBase(sc14.pcAt(bar), sc14.oct)) else ""
        out.add(LaneUi(9000, 18, ck, cja, cen, 1, cnote, stepsOf(v1, con), con, 42, sc14.cellNum >= 0, ' '))
        if (sc14.two) out.add(LaneUi(9001, 19, ck, "セル2", cen, 1, cnote, stepsOf(v2, con), con, 41, sc14.cellNum >= 0, ' '))
    }
    for (l in p.lines) {
        if (!p.lineOn(l, bar)) continue
        val on = p.lineGain(l, bar) > 0f
        val k = l.kind
        val note = when (k) {
            4 -> noteStr10(p.tomBase())
            8 -> noteStr10(p.tomBase() + 19)
            9, 11 -> noteStr10(p.tomBase() + 12)
            10 -> noteStr10(p.tomBase() + 7)
            else -> ""
        }
        val lai = l.ai
        out.add(
            LaneUi(
                10 + l.id, 4 + k, "P" + (if (l.aiNum >= 0) l.aiNum else k), if (lai != null) lai.ja else Fl10.kindJa[k],
                if (lai != null) lai.name else Fl10.kindEn[k], Fl10.kindBand[k], note, stepsOf(l.v, on), on, Fl10.kindRank[k], l.aiNum >= 0, p.abTag(l.aiNum)
            )
        )
    }
    if (p.netaKind >= 0 && bar / 8 == p.netaBar / 8) {
        val nv = IntArray(16)
        if (bar == p.netaBar) nv[p.netaStep] = 100
        out.add(LaneUi(3, 3, "N${p.netaKind}", "ネタ", Fl10.netaEn[p.netaKind], 1, "", stepsOf(nv, true), true, 120))
    }
    out.sortByDescending { it.rank }
    return out
}

fun nowPlaying10(
    seed: Long, mask: Long, p: Plan10, bar: Int, stepPos: Float, playing: Boolean, bands: FloatArray, bpm: Int, chg: String
): NowPlaying {
    val kt = if (p.v14) p.homeTonic else p.tonic
    val key = Theory.noteName(kt, Theory.useFlats(kt, true)) + "m"
    val flav = Fl10.nameOf(p.w)
    val lay = layersJa10(p, bar)
    return NowPlaying(
        playing = playing,
        title = "$flav · $key",
        seed = seed,
        ver = if (p.v17) 17 else if (p.v16) 16 else if (p.v15) 15 else if (p.v14) 14 else if (p.v13) 13 else if (p.v12) 12 else if (p.v11) 11 else 10,
        seg = bar / 8,
        mask = mask,
        genre = "ミニマルテクノ",
        keyName = key + " " + Camelot.code(kt, true),
        bpm = bpm,
        timeSig = "4/4",
        progName = flav,
        progAlt = lay,
        generated = true,
        stream = true,
        barsLeft = if (p.v14) p.barsToStep14(bar) else 7 - (bar % 8),
        morph = if (p.v14) {
            val ev = if (chg.isNotEmpty()) PixText.tag(chg) else ""
            p.status14(bar) + (if (ev.isNotEmpty()) " · $ev" else "")
        } else if (chg.isNotEmpty()) chg else lay,
        spectrum = bands,
        step = stepPos.toInt().coerceIn(0, 15),
        lanes = lanes10(p, bar),
        aiEvent = p.aiEvent,
        aiEventBar = p.aiEventBar,
        flavW = p.w.copyOf(),
        dens = p.density(bar),
        bpmBand = p.bpmBand(),
        bar = bar,
        beatPhase = (stepPos / 4f) - (stepPos / 4f).toInt(),
        reqMode = p.reqMode,
        reqEff = p.effMode
    )
}

object Stream10 {
    /** 再生前の表示用（フレーズ seg の頭） */
    fun preview(seed: Long, seg: Int, mask: Long, v11: Boolean = false, v12: Boolean = false, v13: Boolean = false, v14: Boolean = false, v15: Boolean = false, v16: Boolean = false, v17: Boolean = false): NowPlaying {
        val p = Plan10(seed, mask, v11, v12, v13, v14, v15, v16, v17)
        p.advanceTo(seg)
        return nowPlaying10(seed, mask, p, seg * 8, 0f, false, FloatArray(24), Math.round(p.bpm), "")
    }
}

/**
 * 設定の「試し聴き」用：ひとつの音のデザインを、いまのテンポ・キーで 2 小節だけ鳴らす演奏データを作る。
 * 流れの乱数・状態（Plan10）には触れない（お気に入りの再生は変わらない）。
 */
object Preview10 {
    private val LV = floatArrayOf(0.17f, 0.16f, 0.11f, 0.15f, 0.30f, 0.22f, 0.12f, 0.12f, 0.08f, 0.28f, 0.26f, 0.22f, 0.07f, 0.14f)

    private fun steps(s: String): IntArray = IntArray(16) {
        when (if (it < s.length) s[it] else '.') {
            'X' -> 112
            'x' -> 82
            'g' -> 46
            else -> 0
        }
    }

    /** v13：AI の素材の試し聴き（中身はネタ帳から。なければ null） */
    private fun buildAi(letter: Char, num: Int, bpm: Int, tonic: Int): Pair<List<Ev10>, Int>? {
        val it = AiLib.find(num) ?: return null
        if (it.isSet || AiLib.letter(it.type) != letter) return null
        if (letter == 'C') return Min14.previewAi(it, bpm, tonic)
        val p = it.p ?: return null
        val b = it.base
        val bs = 240.0 / bpm.coerceIn(60, 200) * Dsp.SRD
        val step = bs / 16.0
        val total = (bs * 2).toInt()
        val out = ArrayList<Ev10>()
        val pc = (((tonic - 4) % 12) + 12) % 12
        when (letter) {
            'K' -> {
                var sf = mf8(28 + pc)
                if (b >= 11 && sf > 62f) sf *= 0.6667f
                for (bb in 0 until 2) for (q in 0 until 4) {
                    out.add(Ev10((bs * bb + q * 4 * step).toInt(), Ev10.KICK, Fl10.kTy[b], 0.9f, 0f, p[0], sf + p[1], p[2], p[3], p[4], p[5], 0, null))
                }
            }
            'B' -> {
                val pv = it.pat
                val pt = Pat10.BASS[b][0]
                val bm = 40 + pc - (if (Fl10.isSubBass(b)) 12 else 0)
                for (bb in 0 until 2) for (s in 0 until 16) {
                    var v = 0
                    var nt = 0
                    if (pv != null) {
                        v = pv[s]
                        val na = it.nt
                        nt = if (na != null) na[s] else 0
                    } else {
                        val c = if (s < pt.length) pt[s] else '.'
                        v = if (c == '.') 0 else if (c == 's') 62 else 100
                        nt = when (c) {
                            'f' -> 7
                            'o' -> 12
                            'b' -> 10
                            else -> 0
                        }
                    }
                    if (v <= 0) continue
                    val len = (step * p[4] * 0.9).toInt()
                    out.add(Ev10((bs * bb + s * step).toInt(), Ev10.BASS, Fl10.bTy[b], v / 127f * 0.9f, 0f, mf8(bm + nt), p[2], p[0], p[3], p[1], 0.55f, len, null))
                }
            }
            'S' -> {
                val iv = it.chord ?: Fl10.sIv[b]
                val ch = IntArray(iv.size)
                for (k in iv.indices) {
                    var m = 48 + tonic + 12 + iv[k]
                    while (m > 74) m -= 12
                    ch[k] = m
                }
                val pv = it.pat
                for (bb in 0 until 2) for (s in 0 until 16) {
                    val hit = if (pv != null) pv[s] > 0 else (s == 0 || s == 6 || s == 10)
                    if (!hit) continue
                    val vel = if (pv != null) pv[s] / 127f else 0.8f
                    out.add(Ev10((bs * bb + s * step).toInt(), Ev10.STAB, Fl10.sTy[b], vel * Fl10.sLv[b], 0f, p[0], p[1], p[2], p[3], 300f, 0f, 0, ch))
                }
            }
            else -> {
                val pv = it.pat ?: steps(Pat10.P[b][0])
                val tb = 53 + (((tonic - 5) % 12) + 12) % 12
                for (bb in 0 until 2) for (s in 0 until 16) {
                    if (pv[s] == 0) continue
                    val soft = Fl10.isClk(b)
                    val vel = pv[s] / 127f * LV[b] * (if (soft) 0.8f else 1f)
                    var x1 = 0f
                    var x2 = 0.05f
                    when (b) {
                        0 -> x2 = 0.028f
                        1 -> x2 = 0.17f
                        2 -> {
                            x1 = 820f + (1900f - 1400f) * 0.6f
                            x2 = 0.014f
                        }
                        3 -> x2 = 0.05f
                        4 -> {
                            x1 = mf8(tb + (if (s % 8 == 0) 0 else 7))
                            x2 = 0.11f
                        }
                        5 -> x2 = 0.09f
                        6 -> {
                            x1 = 1900f * 0.45f
                            x2 = 0.07f
                        }
                        7 -> x2 = 0.018f
                        8 -> {
                            x1 = mf8(tb + 19)
                            x2 = 0.07f
                        }
                        9 -> {
                            x1 = mf8(tb + 12 + (if (s % 8 == 0) 0 else 7))
                            x2 = 0.09f
                        }
                        11 -> {
                            x1 = mf8(tb + 12)
                            x2 = 0.05f
                        }
                        12 -> x2 = 0.012f
                        13 -> x2 = 0.14f
                        else -> {
                            x1 = mf8(tb + 7)
                            x2 = 0.14f
                        }
                    }
                    out.add(Ev10((bs * bb + s * step).toInt(), Ev10.PERC, b, vel, 0f, x1 * p[1], x2 * p[0], 0f, p[2], 0f, 0f, 0, null))
                }
            }
        }
        out.sortBy { x -> x.t }
        return Pair(out, total)
    }

    /** key は「K3」「B2」「S1」「P0」「U0」「N2」のかたち。作れなければ null。返すのは（演奏データ, 長さのサンプル数） */
    fun build(key: String, bpm: Int, tonic: Int): Pair<List<Ev10>, Int>? {
        if (key.length < 2) return null
        val n = key.substring(1).toIntOrNull() ?: return null
        if (n >= AiLib.BASE) return buildAi(key[0], n, bpm, tonic)
        val bs = 240.0 / bpm.coerceIn(60, 200) * Dsp.SRD
        val step = bs / 16.0
        val total = (bs * 2).toInt()
        val out = ArrayList<Ev10>()
        val pc = (((tonic - 4) % 12) + 12) % 12
        when (key[0]) {
            'K' -> {
                if (n !in Fl10.kickF0.indices) return null
                var sf = mf8(28 + pc)
                if (n >= 11 && sf > 62f) sf *= 0.6667f
                val kty = Fl10.kTy[n]
                val kp = floatArrayOf(
                    Fl10.kickF0[n], sf + Fl10.kickF1[n], Fl10.kickDec[n], Fl10.kickTau[n], Fl10.kickClk[n],
                    if (Fl10.kickDrv[n] > 0.8f) 0.8f else Fl10.kickDrv[n]
                )
                for (b in 0 until 2) for (q in 0 until 4) {
                    out.add(Ev10((bs * b + q * 4 * step).toInt(), Ev10.KICK, kty, 0.9f, 0f, kp[0], kp[1], kp[2], kp[3], kp[4], kp[5], 0, null))
                }
            }
            'B' -> {
                if (n !in Pat10.BASS.indices) return null
                val pat = Pat10.BASS[n][0]
                val bm = 40 + (((tonic - 4) % 12) + 12) % 12 - (if (Fl10.isSubBass(n)) 12 else 0)
                for (b in 0 until 2) for (s in 0 until 16) {
                    val c = if (s < pat.length) pat[s] else '.'
                    if (c == '.') continue
                    val v = if (c == 's') 62 else 100
                    val nt = when (c) {
                        'f' -> 7
                        'o' -> 12
                        'b' -> 10
                        else -> 0
                    }
                    val len = (step * Fl10.bLen[n] * 0.9).toInt()
                    out.add(
                        Ev10(
                            (bs * b + s * step).toInt(), Ev10.BASS, Fl10.bTy[n], v / 127f * 0.9f, 0f, mf8(bm + nt), Fl10.bAd[n],
                            Fl10.bTop[n], Fl10.bCd[n], Fl10.bLo[n], 0.55f, len, null
                        )
                    )
                }
            }
            'S' -> {
                if (n !in Fl10.sIv.indices) return null
                val iv = Fl10.sIv[n]
                val ch = IntArray(iv.size)
                for (k in iv.indices) {
                    var m = 48 + tonic + 12 + iv[k]
                    while (m > 74) m -= 12
                    ch[k] = m
                }
                for (b in 0 until 2) for (s in intArrayOf(0, 6, 10)) {
                    out.add(
                        Ev10(
                            (bs * b + s * step).toInt(), Ev10.STAB, Fl10.sTy[n], 0.8f * Fl10.sLv[n], 0f, Fl10.sTop[n], Fl10.sDec[n],
                            Fl10.sFd[n], Fl10.sQ[n], 300f, 0f, 0, ch
                        )
                    )
                }
            }
            'U' -> {
                for (b in 0 until 2) for (s in intArrayOf(0, 4, 8, 12)) {
                    out.add(Ev10((bs * b + s * step).toInt(), Ev10.STAB, 2, 0.55f, 0f, 1500f, 0.2f, 0.09f, 0.4f, 300f, 0f, 0, intArrayOf(60 + tonic % 12)))
                }
            }
            'N' -> {
                for (b in 0 until 2) {
                    out.add(Ev10((bs * b).toInt(), Ev10.NETA, n, 0.3f, 0f, mf8(40 + pc + 12 + (if (n == 0) 0 else 7)), 1f, 0f, 0f, 0f, 0f, (step * 8).toInt(), null))
                }
            }
            'P' -> {
                if (n !in Pat10.P.indices) return null
                val v = steps(Pat10.P[n][0])
                val tb = 53 + (((tonic - 5) % 12) + 12) % 12
                for (b in 0 until 2) for (s in 0 until 16) {
                    if (v[s] == 0) continue
                    val soft = Fl10.isClk(n)
                    val vel = v[s] / 127f * LV[n] * (if (soft) 0.8f else 1f)
                    var x1 = 0f
                    var x2 = 0.05f
                    when (n) {
                        0 -> x2 = 0.028f
                        1 -> x2 = 0.17f
                        2 -> {
                            x1 = 820f + (1900f - 1400f) * 0.6f
                            x2 = 0.014f
                        }
                        3 -> x2 = 0.05f
                        4 -> {
                            x1 = mf8(tb + (if (s % 8 == 0) 0 else 7))
                            x2 = 0.11f
                        }
                        5 -> x2 = 0.09f
                        6 -> {
                            x1 = 1900f * 0.45f
                            x2 = 0.07f
                        }
                        7 -> x2 = 0.018f
                        8 -> {
                            x1 = mf8(tb + 19)
                            x2 = 0.07f
                        }
                        9 -> {
                            x1 = mf8(tb + 12 + (if (s % 8 == 0) 0 else 7))
                            x2 = 0.09f
                        }
                        11 -> {
                            x1 = mf8(tb + 12)
                            x2 = 0.05f
                        }
                        12 -> x2 = 0.012f
                        13 -> x2 = 0.14f
                        else -> {
                            x1 = mf8(tb + 7)
                            x2 = 0.14f
                        }
                    }
                    out.add(Ev10((bs * b + s * step).toInt(), Ev10.PERC, n, vel, 0f, x1, x2, 0f, 1f, 0f, 0f, 0, null))
                }
            }
            'M', 'C' -> {
                val di = if (key[0] == 'C') n else (if (n >= 5) 12 else 0)
                val ti = if (key[0] == 'M') n else (if (di == 12) 5 else 0)
                if (ti !in 0..7 || di !in 0 until Cel14.N) return null
                return Min14.preview(Cel14.design(di), ti, bpm, tonic)
            }
            else -> return null
        }
        out.sortBy { it.t }
        return Pair(out, total)
    }
}


/** AI への説明に、既存のパターンの例を渡すための入り口（Pat10 は外に出さない） */
internal object Catalog10 {
    fun percPatterns(kind: Int): List<String> = if (kind in Pat10.P.indices) Pat10.P[kind].toList() else emptyList()

    fun bassPatterns(d: Int): List<String> = if (d in Pat10.BASS.indices) Pat10.BASS[d].toList() else emptyList()

    fun stabPatterns(): List<String> = Pat10.STAB.toList()
}
