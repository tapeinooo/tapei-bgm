package app.tapeibgm

import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.tanh
import kotlin.system.exitProcess

private const val SR = 44100
private const val B = 1024 // Engine.kt と同じブロック長

private class Args(
    val seed: Long, val minutes: Double, val ver: Int, val out: File, val mood: Int, val stems: Boolean, val volume: Float, val bass: Int,
    val refShare: Int?, val presets: File, val logIn: File?, val logOut: File?
)

private fun usage(msg: String): Nothing {
    System.err.println(msg)
    System.err.println("usage: java -jar render.jar --seed N --minutes M [--ver V] --out file.wav [--mood 0-5|auto|focus|groove|chill|deep|sleep|ノリ] [--stems] [--volume 0.8] [--bass 0-4] [--ref-share 0-100] [--presets ref_presets.json] [--log-out log.json] [--log-in log.json]")
    exitProcess(2)
}

private fun parse(a: Array<String>): Args {
    val m = HashMap<String, String>()
    var stems = false
    var i = 0
    while (i < a.size) {
        if (a[i] == "--stems") { stems = true; i++; continue }
        if (!a[i].startsWith("--") || i + 1 >= a.size) usage("bad argument: ${a[i]}")
        m[a[i].substring(2)] = a[i + 1]
        i += 2
    }
    val mood = m["mood"]?.let { s ->
        s.toIntOrNull() ?: Req10.names.indexOf(s).takeIf { it >= 0 } ?: Req10.idOf(s.lowercase()).takeIf { it >= 0 } ?: usage("unknown mood: $s")
    } ?: 0
    return Args(
        m["seed"]?.toLong() ?: 1L, m["minutes"]?.toDouble() ?: 4.0, m["ver"]?.toInt() ?: SongPlan.CURRENT_VER,
        File(m["out"] ?: usage("--out が必要")), mood, stems, m["volume"]?.toFloat() ?: 0.8f, m["bass"]?.toInt() ?: LowMaster.DEFAULT,
        m["ref-share"]?.toInt(), File(m["presets"] ?: defaultPresets()),
        m["log-in"]?.let { File(it) }, m["log-out"]?.let { File(it) }
    )
}

/** render.jar の場所から見た、アプリの内蔵の型 */
private fun defaultPresets(): String {
    val jar = File(object {}.javaClass.protectionDomain.codeSource.location.toURI())
    return File(jar.parentFile, "../../../app/src/main/assets/ref_presets.json").path
}

/** Engine.softClip と同じ */
private fun softClip(x: Float): Float {
    val a = abs(x)
    if (a < 0.6f) return x
    val s = 0.6f + 0.4f * tanh((a - 0.6f) / 0.4f)
    return if (x < 0f) -s else s
}

private fun field(o: Any, name: String): Any? = o.javaClass.getDeclaredField(name).apply { isAccessible = true }.get(o)

private fun wavHeader(frames: Long): ByteArray {
    val data = (frames * 4).toInt()
    return ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        .put("RIFF".toByteArray()).putInt(36 + data).put("WAVEfmt ".toByteArray())
        .putInt(16).putShort(1).putShort(2).putInt(SR).putInt(SR * 4).putShort(4).putShort(16)
        .put("data".toByteArray()).putInt(data).array()
}

private fun render(a: Args, out: File, barsOut: File?) {
    val mask = Prefs.streamMask()
    val r = Stream18Renderer(a.seed, 0, mask, a.logIn?.readText() ?: Prefs.favLog(a.seed, a.ver, 0), a.ver)
    val plan = field(r, "plan") as Plan18
    val recs = field(r, "recs") as List<*>
    val low = LowMaster().also { it.level = a.bass }

    val total = (a.minutes * 60 * SR).toLong()
    val aL = FloatArray(B)
    val aR = FloatArray(B)
    val buf = ByteBuffer.allocate(B * 4).order(ByteOrder.LITTLE_ENDIAN)
    var gain = 0f
    val upStep = 1f / (0.25f * SR)
    var done = 0L
    var lastBar = -1
    val bars = StringBuilder()
    val raf = RandomAccessFile(out, "rw")
    raf.setLength(0)
    raf.write(wavHeader(total))
    while (done < total) {
        r.render(aL, aR, B)
        low.process(aL, aR, B)
        buf.clear()
        val n = minOf(B.toLong(), total - done).toInt()
        for (i in 0 until n) {
            var d = 1f - gain
            if (d > upStep) d = upStep
            gain += d
            val gg = gain * a.volume * 0.9f
            val l = softClip(aL[i] * gg)
            val rr = softClip(aR[i] * gg)
            buf.putShort((l * 32767f).toInt().coerceIn(-32768, 32767).toShort())
            buf.putShort((rr * 32767f).toInt().coerceIn(-32768, 32767).toShort())
        }
        raf.write(buf.array(), 0, n * 4)

        // 小節の記録（recs はレンダラーが持つ、これから鳴る小節の一覧）
        if (barsOut != null) for (rec in recs) {
            val bar = field(rec!!, "bar") as Int
            val t = field(rec, "t") as Int
            if (bar <= lastBar || t >= done + n) continue
            lastBar = bar
            val bpm = plan.bpmAt(bar)
            val tl = plan.tracksAt(bar)
            val tk = if (tl.isEmpty()) plan.tracks.lastOrNull() else tl.last()
            if (tk == null) continue
            val rb = bar - tk.start
            val blk = arrayOf("INTRO", "HOOK", "GROOVE 1", "BREAK", "DROP", "GROOVE 2", "OUTRO", "MIX")
            val block = nowPlaying18(a.seed, mask, plan, bar, 0f, true, FloatArray(24), Math.round(bpm)).progAlt
            val z = if (a.ver >= 22) Trk22.of(plan, tk) else null
            val ref = z?.ref?.pick?.id ?: ""
            val groove = z?.let { (if (it.ref != null) "REF " else "") + it.name } ?: "-"
            val hook = tk.hookEn()
            val mode = if (a.ver >= 20) Trk20.of(plan, tk).modeName else "minor"
            val key = Theory.noteName(tk.tonic, Theory.useFlats(tk.tonic, true))
            if (bars.isNotEmpty()) bars.append(",\n")
            bars.append("""{"bar":$bar,"sample":$t,"bpm":${"%.2f".format(bpm)},"track":${tk.idx},"rb":$rb,"len":${tk.len},"block":"$block","bass":"$groove","hook":"$hook","key":"$key","mode":"$mode","ref":"$ref","int":${"%.2f".format(z?.ref?.intensity ?: -1f)},"thin":${z?.ref?.thinned == true},"req":${plan.effMode}}""")
            if (bar % 8 == 0) {
                val sec = t.toDouble() / SR
                println("bar %4d  %2d:%05.2f  track %d (%3d/%3d)  %-9s %6.2f BPM  bass=%-10s hook=%-14s %s %s  mood=%s".format(
                    bar, (sec / 60).toInt(), sec % 60, tk.idx, rb, tk.len, block, bpm, groove, hook, key, mode, Req10.en[plan.effMode]))
            }
        }
        done += n
    }
    raf.close()
    if (barsOut != null) a.logOut?.writeText(r.logJson())
    barsOut?.writeText("[\n$bars\n]\n")
}

/** --intensity：内蔵の型の激しさ（v25）の分布と、ムードごとに選ばれる重みの割合を出す */
private fun printIntensity(presets: File) {
    RefPresets.loader = { presets.readText() }
    val all = RefPresets.base().map { Ref25.intensity(it.data) }
    val sorted = all.sorted()
    println("presets=${all.size} min=%.2f p10=%.2f p25=%.2f p50=%.2f p75=%.2f p90=%.2f max=%.2f".format(
        sorted.first(), sorted[all.size / 10], sorted[all.size / 4], sorted[all.size / 2], sorted[all.size * 3 / 4], sorted[all.size * 9 / 10], sorted.last()))
    for (i in 0 until 20) {
        val n = all.count { minOf(19, (it * 20f).toInt()) == i }
        println("%.2f-%.2f %4d %s".format(i / 20f, (i + 1) / 20f, n, "#".repeat((n + 1) / 2)))
    }
    for (m in Req10.names.indices) {
        val w = all.map { Ref25.weight(0, it, m) }
        val sum = w.sum()
        var mean = 0f
        for (i in all.indices) mean += all[i] * w[i] / sum
        println("${Req10.en[m]} target=%.2f excluded=%d weighted-mean=%.2f".format(Ref25.target(m), w.count { it == 0f }, mean))
    }
}

fun main(argv: Array<String>) {
    if (argv.firstOrNull() == "--intensity") {
        printIntensity(File(argv.getOrNull(1) ?: defaultPresets()))
        return
    }
    val a = parse(argv)
    a.out.absoluteFile.parentFile.mkdirs()
    Prefs.init(android.content.Context())
    Prefs.request = a.mood
    a.refShare?.let { Prefs.refShare = it }
    RefPresets.loader = { if (a.presets.isFile) a.presets.readText() else null }
    val base = a.out.absolutePath.removeSuffix(".wav")

    Stem.solo(null)
    val t0 = System.nanoTime()
    println("seed=${a.seed} ver=${a.ver} minutes=${a.minutes} mood=${Req10.en[a.mood]} mask=${Prefs.streamMask()} volume=${a.volume} bass=${a.bass}")
    render(a, a.out, File("$base.bars.json"))
    val sec = (System.nanoTime() - t0) / 1e9
    println("rendered ${a.out} in %.1fs (%.1fx realtime)".format(sec, a.minutes * 60 / sec))

    if (a.stems) {
        if (a.ver < 21) { println("stems は ver 21 以降のみ対応。スキップ"); return }
        for (name in Stem.names) {
            Stem.solo(name)
            render(a, File("${base}_$name.wav"), null)
            println("stem: ${base}_$name.wav")
        }
    }
}
