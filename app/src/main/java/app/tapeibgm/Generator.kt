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
}
