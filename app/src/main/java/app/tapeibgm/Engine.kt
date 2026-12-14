package app.tapeibgm

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Process
import android.os.SystemClock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.locks.ReentrantLock
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.tanh
import kotlin.random.Random

/** 画面とサービスが見る「いま流れているもの」 */
data class NowPlaying(
    val playing: Boolean = false,
    val title: String = "たぺいのDJ",
    val seed: Long = 0L,
    val ver: Int = 1,
    /** v3 の流れの何区間目か（お気に入りに保存する） */
    val seg: Int = 0,
    /** v3 の流れが使うジャンルの bit 集合（お気に入りに保存する） */
    val mask: Long = -1L,
    /** v3 の流れか */
    val stream: Boolean = false,
    /** v3：この区間があと何小節で変わるか */
    val barsLeft: Int = 0,
    /** v3：ジャンルが移り変わり中なら「→ 行き先」 */
    val morph: String = "",
    val drumsOnly: Boolean = false,
    val genre: String = "",
    val keyName: String = "",
    val bpm: Int = 0,
    val timeSig: String = "4/4",
    val sectionName: String = "",
    val progName: String = "",
    val progAlt: String = "",
    val progDesc: String = "",
    val progLine: String = "",
    val songs: List<String> = emptyList(),
    val uses: String = "",
    val generated: Boolean = false,
    val chords: List<ChordUi> = emptyList(),
    val chordIndex: Int = 0,
    val chordFrac: Float = 0f,
    val bassPc: Int = -1,
    val tonesPc: IntArray = IntArray(0),
    val flats: Boolean = false,
    val progress: Float = 0f,
    val spectrum: FloatArray = FloatArray(24),
    /** v8：ステップ表示の行の名前と、16 ステップぶんの値（0=なし 1=鳴らない層の音 2=鳴る音）を行ごとに並べたもの。step は今のステップ（なければ -1） */
    val seqNames: List<String> = emptyList(),
    val seqSteps: IntArray = IntArray(0),
    val seqActive: IntArray = IntArray(0),
    val step: Int = -1
)

/** 簡単なスペクトル表示用（512 点 FFT を 24 本の帯にまとめる） */
private class SpectrumAnalyzer {
    private val n = 512
    private val ring = FloatArray(n)
    private var w = 0
    private val re = FloatArray(n)
    private val im = FloatArray(n)
    private val win = FloatArray(n)
    private val cosT = FloatArray(n / 2)
    private val sinT = FloatArray(n / 2)
    private val rev = IntArray(n)
    private val loBin = IntArray(24)
    private val hiBin = IntArray(24)
    val bands = FloatArray(24)

    init {
        for (i in 0 until n) win[i] = (0.5 - 0.5 * cos(2.0 * PI * i / n)).toFloat()
        for (i in 0 until n / 2) {
            cosT[i] = cos(2.0 * PI * i / n).toFloat()
            sinT[i] = -sin(2.0 * PI * i / n).toFloat()
        }
        var bits = 0
        while ((1 shl bits) < n) bits++
        for (i in 0 until n) {
            var x = i
            var r = 0
            for (b in 0 until bits) {
                r = (r shl 1) or (x and 1)
                x = x shr 1
            }
            rev[i] = r
        }
        val binHz = 44100.0 / n
        for (k in 0 until 24) {
            val f0 = 60.0 * Math.pow(10000.0 / 60.0, k / 24.0)
            val f1 = 60.0 * Math.pow(10000.0 / 60.0, (k + 1) / 24.0)
            var lo = (f0 / binHz).toInt()
            var hi = (f1 / binHz).toInt()
            if (lo < 1) lo = 1
            if (hi <= lo) hi = lo + 1
            if (hi > n / 2) hi = n / 2
            loBin[k] = lo
            hiBin[k] = hi
        }
    }

    fun push(x: Float) {
        ring[w] = x
        w = (w + 1) and (n - 1)
    }

    fun update() {
        for (i in 0 until n) {
            re[rev[i]] = ring[(w + i) and (n - 1)] * win[i]
            im[rev[i]] = 0f
        }
        var size = 2
        while (size <= n) {
            val half = size / 2
            val step = n / size
            var start = 0
            while (start < n) {
                var k = 0
                for (j in start until start + half) {
                    val wr = cosT[k]
                    val wi = sinT[k]
                    val tr = re[j + half] * wr - im[j + half] * wi
                    val ti = re[j + half] * wi + im[j + half] * wr
                    re[j + half] = re[j] - tr
                    im[j + half] = im[j] - ti
                    re[j] += tr
                    im[j] += ti
                    k += step
                }
                start += size
            }
            size *= 2
        }
        for (k in 0 until 24) {
            var m = 0f
            for (b in loBin[k] until hiBin[k]) {
                val a = re[b] * re[b] + im[b] * im[b]
                if (a > m) m = a
            }
            val amp = kotlin.math.sqrt(m) / (n / 4f)
            val db = 20f * log10(amp + 1e-5f)
            var v = (db + 62f) / 52f
            if (v < 0f) v = 0f
            if (v > 1f) v = 1f
            val old = bands[k] * 0.82f
            bands[k] = if (v > old) v else old
        }
    }
}

/** 曲を作って鳴らす本体。画面とサービスから使う（1 つだけ） */
object Engine {
    private val _state = MutableStateFlow(NowPlaying())
    val state: StateFlow<NowPlaying> = _state.asStateFlow()

    /** おやすみタイマーの終わる時刻（elapsedRealtime）。0 ならオフ */
    val sleepEnd = MutableStateFlow(0L)

    @Volatile private var wantPlay = false
    @Volatile private var running = false
    @Volatile private var skipReq = false
    @Volatile private var hasPending = false
    @Volatile private var pendingSeed = 0L
    @Volatile private var pendingVer = 1
    @Volatile private var pendingSeg = 0
    @Volatile private var pendingMask = -1L
    @Volatile private var volume = 0.8f
    @Volatile private var duckTarget = 1f

    private var thread: Thread? = null
    private val rl = ReentrantLock()
    private val cond = rl.newCondition()

    private var appCtx: Context? = null
    private var am: AudioManager? = null
    private var focusReq: AudioFocusRequest? = null
    private var resumeOnGain = false
    private var firstSeed = 0L
    private var firstVer = SongPlan.CURRENT_VER
    private var firstMask = -1L

    private const val SR = 44100
    private const val B = 1024

    fun attach(ctx: Context) {
        appCtx = ctx.applicationContext
        am = ctx.applicationContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        volume = Prefs.volume
        prepare()
    }

    /** まだ鳴らしていなくても、最初の状態を画面に出しておく */
    fun prepare() {
        if (firstSeed != 0L) return
        firstSeed = newStreamSeed()
        firstVer = SongPlan.CURRENT_VER
        firstMask = Prefs.streamMask()
        try {
            _state.value = StreamGen.preview(firstSeed, 0, firstMask, firstVer)
        } catch (e: Exception) {
            // 表示用なので失敗しても何もしない
        }
    }

    /** v3 の流れの出発点の seed */
    fun newStreamSeed(): Long {
        val rnd = Random(System.nanoTime() xor (System.currentTimeMillis() shl 17))
        var s = rnd.nextLong()
        if (s == 0L) s = 1L
        return s
    }

    /** 古い版（v1・v2）の曲の seed（古い曲を作り直すときのために残してある） */
    fun randomSeed(): Long {
        val rnd = Random(System.nanoTime() xor (System.currentTimeMillis() shl 17))
        val idx = Prefs.enabledGenreIdx()
        val g = idx[rnd.nextInt(idx.size)]
        return SongPlan.makeSeed(rnd, g, Prefs.songLength)
    }

    private fun makeSource(seed: Long, ver: Int, seg: Int, mask: Long): Source =
        if (ver >= 9) Stream9Renderer(seed, seg, mask)
        else if (ver >= 8) Stream8Renderer(seed, seg, mask)
        else if (ver >= 7) Stream7Renderer(seed, seg, mask)
        else if (ver >= 6) Stream6Renderer(seed, seg, mask)
        else if (ver >= 3) StreamRenderer(seed, seg, mask, if (ver >= 5) 5 else if (ver >= 4) 4 else 3) else SongRenderer(SongPlan(seed, ver))

    /** いまの設定で、新しい流れを最初から */
    private fun newStream(): Source = makeSource(newStreamSeed(), SongPlan.CURRENT_VER, 0, Prefs.streamMask())

    // ---- 操作 ----
    fun play() {
        requestFocus()
        wantPlay = true
        startThread()
        signal()
        _state.value = _state.value.copy(playing = true)
    }

    fun pause() {
        wantPlay = false
        resumeOnGain = false
        abandonFocus()
        _state.value = _state.value.copy(playing = false)
    }

    fun toggle() {
        if (wantPlay) pause() else play()
    }

    fun isPlaying(): Boolean = wantPlay

    fun next() {
        skipReq = true
        if (!wantPlay) play() else signal()
    }

    fun playSeed(seed: Long, ver: Int, seg: Int = 0, mask: Long = -1L) {
        pendingSeed = seed
        pendingVer = ver
        pendingSeg = seg
        pendingMask = mask
        hasPending = true
        if (!wantPlay) play() else signal()
    }

    fun setVolume(v: Float) {
        volume = if (v < 0f) 0f else if (v > 1f) 1f else v
        Prefs.volume = volume
    }

    fun setSleepMinutes(min: Int) {
        sleepEnd.value = if (min <= 0) 0L else SystemClock.elapsedRealtime() + min * 60_000L
    }

    fun shutdown() {
        pause()
    }

    // ---- 音声フォーカス ----
    private val focusListener = AudioManager.OnAudioFocusChangeListener { change ->
        when (change) {
            AudioManager.AUDIOFOCUS_GAIN -> {
                duckTarget = 1f
                if (resumeOnGain) {
                    resumeOnGain = false
                    play()
                }
            }
            AudioManager.AUDIOFOCUS_LOSS -> {
                resumeOnGain = false
                wantPlay = false
                _state.value = _state.value.copy(playing = false)
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                resumeOnGain = wantPlay
                wantPlay = false
                _state.value = _state.value.copy(playing = false)
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                duckTarget = 0.3f
            }
            else -> {}
        }
    }

    private fun requestFocus() {
        val m = am ?: return
        var r = focusReq
        if (r == null) {
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build()
            r = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(attrs)
                .setOnAudioFocusChangeListener(focusListener)
                .build()
            focusReq = r
        }
        m.requestAudioFocus(r)
    }

    private fun abandonFocus() {
        val m = am ?: return
        val r = focusReq ?: return
        m.abandonAudioFocusRequest(r)
    }

    // ---- スレッド ----
    private fun startThread() {
        if (thread != null) return
        running = true
        val t = Thread({ audioLoop() }, "tapei-audio")
        thread = t
        t.start()
    }

    private fun signal() {
        rl.lock()
        try {
            cond.signalAll()
        } finally {
            rl.unlock()
        }
    }

    private fun waitForPlay() {
        rl.lock()
        try {
            while (!wantPlay && running) cond.await()
        } finally {
            rl.unlock()
        }
    }

    private fun softClip(x: Float): Float {
        val a = abs(x)
        if (a < 0.6f) return x
        val s = 0.6f + 0.4f * tanh((a - 0.6f) / 0.4f)
        return if (x < 0f) -s else s
    }

    private fun audioLoop() {
        Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO)
        var track: AudioTrack? = null
        try {
            val minBuf = AudioTrack.getMinBufferSize(SR, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT)
            val bufBytes = if (minBuf > B * 16) minBuf else B * 16
            val tr = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(SR)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                        .build()
                )
                .setBufferSizeInBytes(bufBytes)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
            track = tr

            val aL = FloatArray(B)
            val aR = FloatArray(B)
            val bL = FloatArray(B)
            val bR = FloatArray(B)
            val pcm = ShortArray(B * 2)
            val spec = SpectrumAnalyzer()
            var cur: Source? = null
            var nxt: Source? = null
            var fadePos = 0
            var fadeTotal = SR
            var gain = 0f
            var duckGain = 1f
            var volCur = volume
            var started = false
            var blockCount = 0
            val upStep = 1f / (0.25f * SR)
            val downStep = 1f / (0.15f * SR)

            while (running) {
                if (!wantPlay && gain <= 0.0005f) {
                    if (started) {
                        tr.pause()
                        tr.flush()
                        started = false
                    }
                    val c0 = cur
                    if (c0 != null) {
                        _state.value = _state.value.copy(playing = false)
                    }
                    waitForPlay()
                    continue
                }
                if (!started) {
                    tr.play()
                    started = true
                }
                var c = cur
                if (c == null) {
                    c = if (hasPending) {
                        hasPending = false
                        makeSource(pendingSeed, pendingVer, pendingSeg, pendingMask)
                    } else if (firstSeed != 0L) {
                        val s = firstSeed
                        firstSeed = 0L
                        makeSource(s, firstVer, 0, firstMask)
                    } else {
                        newStream()
                    }
                    skipReq = false
                    cur = c
                } else if (skipReq && !hasPending && nxt == null && c is Stream9Renderer) {
                    // v9：⏭ は「いま変える」（v8 より大きく）
                    c.nudge()
                    skipReq = false
                } else if (skipReq && !hasPending && nxt == null && c is Stream8Renderer) {
                    // v8：⏭ は「いま変える」。次のフレーズの区切りで、いくつかの層がまとめて変わる
                    c.nudge()
                    skipReq = false
                } else if (hasPending || skipReq) {
                    if (nxt != null) {
                        c = nxt
                        cur = c
                        nxt = null
                    }
                    if (hasPending) {
                        hasPending = false
                        nxt = makeSource(pendingSeed, pendingVer, pendingSeg, pendingMask)
                        fadeTotal = (1.2f * SR).toInt()
                    } else {
                        // ⏭：すこし長めのなめらかな切り替えで、大きく違う状態へ
                        nxt = newStream()
                        fadeTotal = (2.5f * SR).toInt()
                    }
                    skipReq = false
                    fadePos = 0
                }
                val cf = if (Prefs.crossfade) 5 * SR else (0.6f * SR).toInt()
                if (nxt == null && c != null && c.nearEnd(cf)) {
                    // 古い曲が終わったら、v3 の流れにつなぐ
                    nxt = newStream()
                    fadePos = 0
                    fadeTotal = cf
                }
                val cc = c ?: continue
                cc.render(aL, aR, B)
                val nn = nxt
                if (nn != null) {
                    nn.render(bL, bR, B)
                    val t0 = fadePos.toFloat() / fadeTotal
                    val t1 = (fadePos + B).toFloat() / fadeTotal
                    for (i in 0 until B) {
                        var t = t0 + (t1 - t0) * i / B
                        if (t > 1f) t = 1f
                        val gIn = Dsp.sinT(t * 0.25f)
                        val gOut = Dsp.sinT(0.25f - t * 0.25f)
                        aL[i] = aL[i] * gOut + bL[i] * gIn
                        aR[i] = aR[i] * gOut + bR[i] * gIn
                    }
                    fadePos += B
                    if (fadePos >= fadeTotal) {
                        cur = nn
                        nxt = null
                    }
                }

                // おやすみタイマー
                val se = sleepEnd.value
                if (se > 0L && SystemClock.elapsedRealtime() >= se) {
                    sleepEnd.value = 0L
                    pause()
                }

                val target = if (wantPlay) 1f else 0f
                for (i in 0 until B) {
                    var d = target - gain
                    if (d > upStep) d = upStep
                    if (d < -downStep) d = -downStep
                    gain += d
                    duckGain += (duckTarget - duckGain) * 0.0005f
                    volCur += (volume - volCur) * 0.002f
                    val gg = gain * duckGain * volCur * 0.9f
                    val l = softClip(aL[i] * gg)
                    val r = softClip(aR[i] * gg)
                    spec.push((l + r) * 0.5f)
                    var vl = (l * 32767f).toInt()
                    var vr = (r * 32767f).toInt()
                    if (vl > 32767) vl = 32767
                    if (vl < -32768) vl = -32768
                    if (vr > 32767) vr = 32767
                    if (vr < -32768) vr = -32768
                    pcm[2 * i] = vl.toShort()
                    pcm[2 * i + 1] = vr.toShort()
                }
                tr.write(pcm, 0, B * 2)

                blockCount++
                if (blockCount % 2 == 0) {
                    spec.update()
                    val show = if (nxt != null && fadePos > fadeTotal / 2) nxt else cur
                    if (show != null) {
                        _state.value = show.snapshot(wantPlay, spec.bands.copyOf())
                    }
                }
            }
        } catch (e: Exception) {
            wantPlay = false
            _state.value = _state.value.copy(playing = false)
        } finally {
            try {
                track?.stop()
            } catch (e: Exception) {
                // 何もしない
            }
            track?.release()
            thread = null
            running = false
        }
    }

    fun buildState(plan: SongPlan, pos: Int, playing: Boolean, bands: FloatArray): NowPlaying {
        val barF = pos / plan.barSamples
        var bar = barF.toInt()
        if (bar >= plan.totalBars) bar = plan.totalBars - 1
        if (bar < 0) bar = 0
        val si = plan.sectionIndexOfBar(bar)
        val sec = plan.sections[si]
        val barIn = bar - sec.startBar
        val loopBar = barIn % sec.rp.bars
        val stepPos = (barF - bar) * plan.spb
        var idx = 0
        var frac = 0f
        for (s in sec.rp.byBar[loopBar]) {
            if (stepPos >= s.startStep) {
                idx = s.index
                var f = ((stepPos - s.startStep) / s.lenSteps).toFloat()
                if (f < 0f) f = 0f
                if (f > 1f) f = 1f
                frac = f
            }
        }
        if (sec.rp.byBar[loopBar].isEmpty()) idx = 0
        val slot = sec.rp.slots[idx]
        val prog = sec.rp.prog
        val dOnly = sec.mode == 1
        var progress = pos.toFloat() / plan.totalSamples
        if (progress > 1f) progress = 1f
        return NowPlaying(
            playing = playing,
            title = if (plan.drumTrack) plan.title + "（ドラムだけ）" else plan.title,
            seed = plan.seed,
            ver = plan.ver,
            drumsOnly = dOnly,
            genre = plan.style.ja,
            keyName = if (plan.drumTrack) "ドラムだけ" else plan.keyName(sec),
            bpm = plan.bpm,
            timeSig = if (plan.waltz) "3/4" else "4/4",
            sectionName = sec.name,
            progName = if (dOnly) "ドラムだけ" else prog.nameJa,
            progAlt = if (dOnly) "Drums only" else prog.nameAlt,
            progDesc = if (dOnly) "コードもベースもお休みして、ビートだけで進む時間です。" else prog.desc,
            progLine = if (dOnly) "" else sec.progLine,
            songs = if (dOnly) emptyList() else prog.songs,
            uses = if (dOnly) "" else if (prog.generated) plan.style.uses else prog.uses,
            generated = if (dOnly) false else prog.generated,
            chords = sec.ui,
            chordIndex = if (dOnly) -1 else idx,
            chordFrac = if (dOnly) 0f else frac,
            bassPc = if (dOnly) -1 else slot.chord.bassPc(),
            tonesPc = if (dOnly) IntArray(0) else slot.chord.pcs(),
            flats = sec.flats,
            progress = progress,
            spectrum = bands
        )
    }
}
