package app.tapeibgm

import kotlin.random.Random

/** 機能和声（トニック→サブドミナント→ドミナント）で作る、自動生成のコード進行 */
object Generator {
    private class G(val semis: Int, val qual: String)

    private fun phrase(minor: Boolean, rng: Random): MutableList<G> {
        val pat = rng.nextInt(5)
        val out = ArrayList<G>()
        if (!minor) {
            val tonics = listOf(G(0, "M7"), G(9, "m7"), G(4, "m7"), G(0, "6"))
            val subs = listOf(G(5, "M7"), G(2, "m7"), G(5, "M7"))
            val t = tonics[rng.nextInt(2)]
            val t2 = if (rng.nextBoolean()) G(9, "m7") else G(4, "m7")
            val s = subs[rng.nextInt(subs.size)]
            val d = G(7, "7")
            when (pat) {
                0 -> { out.add(t); out.add(s); out.add(d); out.add(if (rng.nextFloat() < 0.5f) G(0, "M7") else t2) }
                1 -> { out.add(s); out.add(d); out.add(G(0, "M7")); out.add(G(9, "m7")) }
                2 -> { out.add(G(0, "M7")); out.add(G(2, "m7")); out.add(G(5, "M7")); out.add(d) }
                3 -> { out.add(G(5, "M7")); out.add(G(4, "m7")); out.add(G(9, "m7")); out.add(d) }
                else -> {
                    // 5 度ずつ下りる循環
                    if (rng.nextBoolean()) {
                        out.add(G(4, "m7")); out.add(G(9, "7")); out.add(G(2, "m7")); out.add(G(7, "7"))
                    } else {
                        out.add(G(9, "m7")); out.add(G(2, "m7")); out.add(G(7, "7")); out.add(G(0, "M7"))
                    }
                }
            }
        } else {
            val d = G(7, "7")
            when (pat) {
                0 -> { out.add(G(0, "m7")); out.add(G(5, "m7")); out.add(d); out.add(G(0, "m7")) }
                1 -> { out.add(G(0, "m7")); out.add(G(8, "M7")); out.add(G(10, "7")); out.add(G(0, "m7")) }
                2 -> { out.add(G(0, "m7")); out.add(G(5, "m7")); out.add(G(8, "M7")); out.add(d) }
                3 -> { out.add(G(0, "m7")); out.add(G(5, "m7")); out.add(G(10, "7")); out.add(G(3, "M7")) }
                else -> { out.add(G(8, "M7")); out.add(d); out.add(G(0, "m7")); out.add(G(5, "m7")) }
            }
        }
        return out
    }

    private fun isMinorQual(q: String): Boolean = q.startsWith("m") && !q.startsWith("mM")

    fun generate(rng: Random, minor: Boolean, styleId: String, eight: Boolean): Prog {
        val techniques = LinkedHashSet<String>()
        val first = phrase(minor, rng)
        val chords = ArrayList<G>(first)
        if (eight) {
            val second = phrase(minor, rng)
            // 2 つめの前半は同じにして、まとまりを出す
            second[0] = first[0]
            chords.addAll(second)
        }
        val n = chords.size
        // 各小節のコード（1〜2 個）
        val bars = ArrayList<MutableList<G>>()
        for (i in 0 until n) {
            var c = chords[i]
            val next = chords[(i + 1) % n]
            // 裏コード（ドミナントを半音上の7thに置きかえる）
            if (c.qual == "7" && (c.semis + 5) % 12 == next.semis && rng.nextFloat() < 0.18f) {
                c = G((c.semis + 6) % 12, "7")
                techniques.add("裏コード")
            }
            // サブドミナントマイナー
            if (!minor && c.semis == 5 && c.qual == "M7" && rng.nextFloat() < 0.12f) {
                c = G(5, "m6")
                techniques.add("サブドミナントマイナー")
            }
            // 短調のドミナントは♭9
            if (minor && c.semis == 7 && c.qual == "7" && rng.nextFloat() < 0.45f) {
                c = G(7, "7b9")
            }
            val bar = ArrayList<G>()
            bar.add(c)
            val roll = rng.nextFloat()
            if (i > 0 && c.qual != "7" && !c.qual.startsWith("7")) {
                if (roll < 0.2f) {
                    // 関連ツーファイブを入れる
                    val tgt = next.semis
                    val tgtMinor = isMinorQual(next.qual)
                    bar.clear()
                    bar.add(G((tgt + 2) % 12, if (tgtMinor) "m7b5" else "m7"))
                    bar.add(G((tgt + 7) % 12, if (tgtMinor) "7b9" else "7"))
                    techniques.add("関連ツーファイブ")
                } else if (roll < 0.42f && next.semis != 7) {
                    // セカンダリードミナント
                    bar.add(G((next.semis + 7) % 12, "7"))
                    techniques.add("セカンダリードミナント")
                } else if (roll < 0.52f && c.semis == 0 && next.semis == 2) {
                    bar.add(G(1, "dim7"))
                    techniques.add("ディミニッシュ")
                } else if (roll < 0.6f && c.semis == 5 && next.semis == 7) {
                    bar.add(G(6, "dim7"))
                    techniques.add("ディミニッシュ")
                }
            } else if (c.qual == "7" || c.qual == "7b9") {
                if (roll < 0.25f) {
                    bar.clear()
                    bar.add(G(c.semis, "7sus4"))
                    bar.add(c)
                    techniques.add("sus4")
                }
            }
            bars.add(bar)
        }
        // テンションの追加
        val tension = if (styleId == "neosoul" || styleId == "ambient" || styleId == "lofi") 0.55f else 0.3f
        val sb = StringBuilder()
        for (i in bars.indices) {
            if (i > 0) sb.append(' ')
            val bar = bars[i]
            for (j in bar.indices) {
                if (j > 0) sb.append(',')
                val g = bar[j]
                var q = g.qual
                if (rng.nextFloat() < tension) {
                    val up = when (q) {
                        "M7" -> "M9"
                        "m7" -> "m9"
                        "7" -> if (rng.nextBoolean()) "9" else "13"
                        else -> q
                    }
                    if (up != q) {
                        q = up
                        techniques.add("テンション")
                    }
                }
                sb.append(Theory.romanOf(g.semis)).append(q)
            }
        }
        val tech = if (techniques.isEmpty()) "" else "（" + techniques.joinToString("・") + "入り）"
        val desc = "トニック→サブドミナント→ドミナントの流れで、その場で作った進行${tech}。"
        return Prog(
            "gen", "生成進行", "Generated", desc, emptyList(), listOf(styleId), minor,
            sb.toString(), "", false, true
        )
    }

    // ---------------------------------------------------------------
    // v2 以降の生成（v1 の generate は変えないこと）
    // ---------------------------------------------------------------

    private fun pick(rng: Random, vararg opts: String): String = opts[rng.nextInt(opts.size)]

    private fun make2(styleId: String, minor: Boolean, bars: String, kind: String, desc: String): Prog =
        Prog(
            "gen2", "生成進行（$kind）", "Generated: $kind", "$desc（その場で作った進行）", emptyList(),
            listOf(styleId), minor, bars, "", false, true
        )

    /** v2: モード・クロマティックメディアント・ラインクリシェ・ペダルポイント・偽終止・ワンコードなどを混ぜる */
    fun generate2(rng: Random, minor: Boolean, styleId: String, eight: Boolean): Prog {
        val minimal = styleId == "mtechno" || styleId == "minimal"
        val roll = rng.nextFloat()
        if (minimal && roll < 0.55f) {
            return if (minor) {
                make2(styleId, true, pick(rng, "Im9", "Im7 bVIIadd9", "Im11 Im11", "Im7 Im7 IVm7 IVm7"), "ヴァンプ", "1〜2個のコードをくり返して、動きは音色にまかせる")
            } else {
                make2(styleId, false, pick(rng, "IM9 IM9", "IM7 IM7 IVM7 IVM7", "IM9 IM9 IVM7sus2 IVM7sus2"), "ヴァンプ", "1〜2個のコードをくり返して、動きは音色にまかせる")
            }
        }
        val pickMode = rng.nextFloat()
        val body: Prog? = when {
            pickMode < 0.16f -> if (minor) {
                make2(
                    styleId, true,
                    pick(rng, "Im9 Im9 IV9 IV9", "Im7 bVIIM7 IV7 Im7", "Im7 bIIM7 Im7 bIIM7", "Im7 bVIM7 bVII Im7", "Im7 IV7 bVIIM7 Im7"),
                    "モード", "ドリアン・フリジアン・エオリアンのいずれかの旋法で作った響き"
                )
            } else {
                make2(
                    styleId, false,
                    pick(rng, "I7 I7 bVII bVII", "I IV bVII IV", "IM7 II IM7 II", "IM7 II7 IM7 IVM7#11", "IM9 IVM7#11 IM9 II"),
                    "モード", "ミクソリディアンやリディアンの旋法で作った響き"
                )
            }
            pickMode < 0.28f -> if (minor) {
                make2(styleId, true, pick(rng, "Im7 bVIM7 bIIIM7 bVII", "Im9 IVm7 bVIM7 IIIM7", "Im7 bIIIM7 bVIM7 V7sus4,V7b9"), "クロマティックメディアント", "3度ずつ離れたコードに飛んで、景色を変える")
            } else {
                make2(styleId, false, pick(rng, "IM7 bIIIM7 IVM7 IM7", "IM9 bVIM9 IVM7 V7sus4,V7", "IM7 IIIM7 bVIM7 V7"), "クロマティックメディアント", "3度ずつ離れたコードに飛んで、景色を変える")
            }
            pickMode < 0.40f -> if (minor) {
                make2(styleId, true, pick(rng, "Im,ImM7 Im7,Im6 IVm7 V7b9", "ImM7 Im7 Im6 IVm7"), "ラインクリシェ", "同じコードのなかの1音が半音ずつ動く")
            } else {
                make2(styleId, false, pick(rng, "I,Iaug I6,I7 IVM7 IVm6", "IM7 IM7^VII IIIm7 IVM7"), "ラインクリシェ", "同じコードのなかの1音が半音ずつ動く")
            }
            pickMode < 0.52f -> if (minor) {
                make2(styleId, true, pick(rng, "Im7 bVIM7^I bIIIM7^I IVm7^I", "Im7 bVII^I bVIM7^I Im7"), "ペダルポイント", "ベースを同じ音にとどめて、上のコードだけを動かす")
            } else {
                make2(styleId, false, pick(rng, "IM7 IIm7^I IVM7^I IM7", "I^V IIm7^V IVM7^V V7"), "ペダルポイント", "ベースを同じ音にとどめて、上のコードだけを動かす")
            }
            pickMode < 0.64f -> if (minor) {
                make2(styleId, true, pick(rng, "IVm7 V7 bVIM7 bIIIM7", "Im7 IVm7 V7b9 bVIM7"), "偽終止", "Vのあと、Iではなく♭VIへ逸れる")
            } else {
                make2(styleId, false, pick(rng, "IIm7 V7 VIm7 IVM7", "IVM7 V7 VIm7 IIm7,V7", "IIm9 V13 bVIM7 IIm7,V7"), "偽終止", "Vのあと、Iではなく別のコードへ逸れる")
            }
            else -> null
        }
        if (body == null) return generate(rng, minor, styleId, eight).let {
            Prog(
                "gen2", it.nameJa, it.nameAlt, it.desc, it.songs, it.genres, it.minor, it.bars, it.uses, false, true
            )
        }
        return if (eight && body.bars.split(" ").size <= 4 && body.bars.split(" ").size > 1) {
            Prog(
                body.id, body.nameJa, body.nameAlt, body.desc, body.songs, body.genres, body.minor,
                body.bars + " " + body.bars, body.uses, false, true
            )
        } else {
            body
        }
    }

    // ---------------------------------------------------------------
    // v3：暗め・切ない系だけ。短調とモード、または切ない長調の 7th。強い V→I の明るい解決は使わない
    // ---------------------------------------------------------------

    /** v3 の生成進行。印（Mood）はつねに DARK */
    fun generate3(rng: Random, minor: Boolean, styleId: String, eight: Boolean): Prog {
        val bars: String
        val kind: String
        if (minor) {
            bars = pick(
                rng,
                "Im9 IVm7 bVIM7 bIIIM7", "Im7 bVIM7 bIIIM7 bVII", "Im7 IVm7 bVIM7 V7sus4", "Im9 bVIM9 IVm9 bVII9",
                "Im7 bIIM7 Im7 bVIM7", "IVm7 bVIIM7 bIIIM7 bVIM7", "Im11 IVm11 Im11 bVII9", "bVIM7 bVII Im7 Im7",
                "Im9 Im9 IV9 IV9", "Im7 bVIIM7 IV7 Im7", "Im7 bVIM7^I bIIIM7^I IVm7^I", "Im7 IVm7 bVIIM7 bIIIM7"
            )
            kind = "短調・モード"
        } else {
            bars = pick(
                rng,
                "IVM7 IIIm7 VIm9 IIm7", "IM9 IIIm7 IVM9 IVm9", "IIm9 IIIm7 IVM9 IIIm7", "VIm9 IVM7 IIIm7 IIm7",
                "IVM7 IIIm7 VIm7 IVm7,bVII7", "IM7 IIm7^I IVM7^I IM7", "VIm7 IIm7 IVM7 IIIm7"
            )
            kind = "切ない長調"
        }
        val n = bars.split(" ").size
        val full = if (eight && n == 4) "$bars $bars" else bars
        return Prog(
            "gen3", "生成進行（$kind）", "Generated (dark): $kind", "暗めの色だけで、その場で作った進行", emptyList(),
            listOf(styleId), minor, full, "", false, true
        )
    }
}
