package app.tapeibgm

/**
 * 低音の仕上げ（全部の版の最後に通す）。設定の「低音の強さ」で変わる、音づくりではなく聞こえ方だけの処理なので、
 * 曲の再現（seed・ver・ログ）には関わらない。
 * ・やさしいローシェルフ（約 100Hz 以下をすこし持ち上げる／下げる）
 * ・約 120Hz より下はモノラル
 * ・低域をやわらかく歪ませて 2・3 倍音を足す（スマホのスピーカーでも低音が感じられる。イヤホンではほぼ気にならない）
 * ・やわらかいリミッター（低音が増えても割れない）。全体の大きさは強さに合わせて少し調整する
 * 計算は 1 サンプルずつで、確保はしない。
 */
class LowMaster {
    /** 0=控えめ 1=やや控えめ 2=ふつう 3=やや強め 4=強め */
    @Volatile var level = 3

    private var l1L = 0f
    private var l2L = 0f
    private var l1R = 0f
    private var l2R = 0f
    private var h1 = 0f
    private var h2 = 0f
    private var gCur = 1f
    private var hCur = 0f

    fun process(aL: FloatArray, aR: FloatArray, n: Int) {
        val lv = if (level < 0) 0 else if (level > 4) 4 else level
        val gT = GAIN[lv]
        val hT = HARM[lv]
        for (i in 0 until n) {
            val inL = aL[i]
            val inR = aR[i]
            l1L += (inL - l1L) * LPA
            l2L += (l1L - l2L) * LPA
            l1R += (inR - l1R) * LPA
            l2R += (l1R - l2R) * LPA
            val lowM = (l2L + l2R) * 0.5f
            gCur += (gT - gCur) * 0.0005f
            hCur += (hT - hCur) * 0.0005f

            // 倍音：低域をやわらかく歪ませ、100Hz より上の成分だけ取り出す
            val x = lowM * 3f
            val sat = x / (1f + (if (x < 0f) -x else x))
            val raw = sat * 0.7f + sat * sat * 0.5f
            h1 += (raw - h1) * 0.018f
            h2 += (h1 - h2) * 0.018f
            val harm = (raw - h2) * hCur

            val boost = lowM * (gCur - 1f)
            val comp = 1f / (1f + 0.3f * (gCur - 1f))
            aL[i] = lim((inL - l2L + lowM + boost + harm) * comp)
            aR[i] = lim((inR - l2R + lowM + boost + harm) * comp)
        }
    }

    private fun lim(x: Float): Float {
        val a = if (x < 0f) -x else x
        if (a <= 0.8f) return x
        val t = (a - 0.8f) * 5f
        val y = 0.8f + 0.2f * (t / (1f + t))
        return if (x < 0f) -y else y
    }

    companion object {
        private const val LPA = 0.022f

        /** ローシェルフの量（-3 / -1.5 / 0 / +2.5 / +5 dB を倍率にしたもの） */
        private val GAIN = floatArrayOf(0.708f, 0.841f, 1f, 1.334f, 1.778f)
        private val HARM = floatArrayOf(0.15f, 0.30f, 0.45f, 0.60f, 0.85f)
        val labels = arrayOf("控えめ", "やや控えめ", "ふつう", "やや強め", "強め")
        const val DEFAULT = 3
    }
}
