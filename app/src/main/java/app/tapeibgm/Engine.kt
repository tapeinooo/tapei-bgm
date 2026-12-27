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
    /** ロック画面・通知に出す架空の曲名（v18 以降の流れ。空なら PlayerService が種から作る） */
    val trackName: String = "",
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
    val step: Int = -1,
    /** v10：画面に出す層（高い音が上）・味の重み・密度（0〜2）・テンポの帯・小節番号・拍の中の位置（0〜1） */
    val lanes: List<LaneUi> = emptyList(),
    val flavW: FloatArray = FloatArray(0),
    val dens: Int = -1,
    val bpmBand: Int = 0,
    val bar: Int = 0,
    val beatPhase: Float = 0f,
    /** v11：選んだリクエスト（0=おまかせ）と、いま実際に使っているリクエスト（1〜5） */
    val reqMode: Int = 0,
    val reqEff: Int = 0,
    /** v24：いまのトラックのもとになった型の番号（型でなければ空） */
    val refId: String = "",
    /** v13：キャラクターの反応用（0=なし 1=AI の素材が鳴り始めた 2=好みの更新が届いた 3=A/B の切り替え）と、そのときの小節 */
    val aiEvent: Int = 0,
    val aiEventBar: Int = -1
)

/** 曲を作って鳴らす本体。画面とサービスから使う（1 つだけ） */
object Engine {
    private val _state = MutableStateFlow(NowPlaying())
    val state: StateFlow<NowPlaying> = _state.asStateFlow()

    /** おやすみタイマーの終わる時刻（elapsedRealtime）。0 ならオフ */
    val sleepEnd = MutableStateFlow(0L)

    /** 試し聴き中の音（「K3」など）。なければ空 */
    val previewKey = MutableStateFlow("")
    @Volatile private var pv: PvSrc? = null
    @Volatile private var pvTarget = 1f

    /** 設定の「試し聴き」：その音だけを 2 小節鳴らし、流れは小さく下げる。もう一度押すと止まる（流れの乱数・状態には触れない） */
    fun previewDesign(key: String) {
        if (previewKey.value == key) {
            stopPreview()
            return
        }
        if (!running) return
        val st = _state.value
        val tonic = live?.previewTonic() ?: 9
        val pbpm = if (st.bpm > 0) st.bpm else 124
        if (Preview18.isKey(key)) {
            val b18 = Preview18.build(key, pbpm, tonic) ?: return
            pv = PreviewPlayer18(b18.first, b18.second)
        } else {
            val built = Preview10.build(key, pbpm, tonic) ?: return
            pv = PreviewPlayer(built.first, built.second)
        }
        pvTarget = 0.15f
        previewKey.value = key
    }

    fun stopPreview() {
        pv = null
        pvTarget = 1f
        previewKey.value = ""
    }

    @Volatile private var wantPlay = false
    @Volatile private var running = false
    @Volatile private var skipReq = false
    @Volatile private var hasPending = false
    @Volatile private var pendingSeed = 0L
    @Volatile private var pendingVer = 1
    @Volatile private var pendingSeg = 0
    @Volatile private var pendingMask = -1L
    @Volatile private var volume = 0.8f
    private val lowMaster = LowMaster()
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
    private val NO_BANDS = FloatArray(24)

    /** いま画面に出している v10 の流れ（評価・指示の宛先） */
    @Volatile private var live: DjLive? = null
    private const val B = 1024

    fun attach(ctx: Context) {
        appCtx = ctx.applicationContext
        am = ctx.applicationContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        volume = Prefs.volume
        lowMaster.level = Prefs.bassLevel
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
        if (ver >= 18) Stream18Renderer(seed, seg, mask, Prefs.favLog(seed, ver, seg), ver)
        else if (ver >= 10) Stream10Renderer(seed, seg, mask, Prefs.favLog(seed, ver, seg), ver >= 11, ver >= 12, ver >= 13, ver >= 14, ver >= 15, ver >= 16, ver >= 17)
        else if (ver >= 9) Stream9Renderer(seed, seg, mask)
        else if (ver >= 8) Stream8Renderer(seed, seg, mask)
        else if (ver >= 7) Stream7Renderer(seed, seg, mask)
        else if (ver >= 6) Stream6Renderer(seed, seg, mask)
        else if (ver >= 3) StreamRenderer(seed, seg, mask, if (ver >= 5) 5 else if (ver >= 4) 4 else 3) else SongRenderer(SongPlan(seed, ver))

    /** いまの設定で、新しい流れを最初から */
    private fun newStream(): Source = makeSource(newStreamSeed(), SongPlan.CURRENT_VER, 0, Prefs.streamMask())

    // ---- 操作 ----
    @Volatile private var pausedAtMs = 0L
    @Volatile private var lastCx = -1

    fun play() {
        val pa = pausedAtMs
        if (pa > 0L && !wantPlay && System.currentTimeMillis() - pa > 60_000L) Learn.implicit("resume", _state.value)
        pausedAtMs = 0L
        requestFocus()
        wantPlay = true
        startThread()
        signal()
        _state.value = _state.value.copy(playing = true)
    }

    fun pause() {
        if (wantPlay) {
            Learn.implicit("pause", _state.value)
            pausedAtMs = System.currentTimeMillis()
        }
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

    // ---- v10：評価（好みの学習）----
    private fun pushBias(c: DjLive, rid: Int, swap: ArrayList<String>?) {
        val d = Learn.snapshotDir(_state.value.ver >= 13)
        d.rid = rid
        d.sw = swap
        c.queue(d)
    }

    private fun onSkipped(c: DjLive) {
        if (_state.value.ver >= 13 && Learn.comboMinutes() < 0.5f) Learn.implicit("skipfast", _state.value)
        val rid = Learn.skip(Learn.snapOf(_state.value))
        pushBias(c, rid, null)
        AiDj.request(_state.value, c)
    }

    /** 音への 👍(+1)・👎(-1)。同じ向きをもう一度で取り消し、反対向きで切り替え */
    fun rateLane(lane: LaneUi, sign: Int) {
        val c = live
        val (removed, added) = Learn.toggleLane(lane.key, Names10.ja(lane.key), sign)
        if (c == null) return
        if (removed != 0) c.removeRating(removed)
        if (added != 0) {
            pushBias(c, added, if (sign < 0) arrayListOf(lane.key) else null)
            c.duck(lane.slot, if (sign < 0) 0.65f else 1f)
            AiDj.request(_state.value, c)
        } else {
            pushBias(c, 0, null)
            c.duck(lane.slot, 1f)
        }
    }

    /** 設定から：層の画面なしで、音のデザインに 👍(+1)・👎(-1)（同じ向きでもう一度＝取り消し） */
    fun rateKey(key: String, sign: Int) {
        val c = live
        val (removed, added) = Learn.toggleLane(key, Names10.ja(key), sign)
        if (c == null) return
        if (removed != 0) c.removeRating(removed)
        pushBias(c, added, if (added != 0 && sign < 0) arrayListOf(key) else null)
    }

    /** いまの全体への 👍(+1)・👎(-1) */
    fun rateAll(sign: Int) {
        val c = live
        val before = Learn.allState()
        val ref = _state.value.refId
        val (removed, added) = Learn.toggleAll(sign, Learn.snapOf(_state.value))
        // v24：型から作ったトラックへの評価は、その型の点にも足す（取り消し・切り替えぶんも）
        val delta = (if (added != 0) sign else 0) - before
        if (ref.isNotEmpty() && delta != 0) {
            Prefs.likeRef(ref, delta)
            // 「元に戻す」は、この評価の分（sign）だけを戻す
            if (added != 0) refRated[added] = Pair(ref, sign)
        }
        if (c == null) return
        if (removed != 0) c.removeRating(removed)
        pushBias(c, added, null)
        if (added != 0) AiDj.request(_state.value, c, true)
    }

    /** v24：型の点を足した評価（番号 → 型と足した点）。「元に戻す」で戻す */
    private val refRated = HashMap<Int, Pair<String, Int>>()

    /** 「元に戻す」・最近の評価の ✕：評価を取り消し、お気に入りのログからも外す */
    fun undoRating(rid: Int) {
        val c = live
        if (!Learn.undo(rid)) return
        refRated.remove(rid)?.let { Prefs.likeRef(it.first, -it.second) }
        if (c != null) {
            c.removeRating(rid)
            pushBias(c, 0, null)
            c.duck(0, 1f)
        }
    }

    /** お気に入りに残す指示のログ（v10 だけ） */
    fun currentLog(): String = live?.logJson() ?: ""

    fun aiIntent(): String = live?.aiIntent() ?: ""

    /** 画面が約 30fps で読む、層ごとの音の強さ */
    fun laneLevels(): FloatArray? = live?.lv

    fun playSeed(seed: Long, ver: Int, seg: Int = 0, mask: Long = -1L) {
        pendingSeed = seed
        pendingVer = ver
        pendingSeg = seg
        pendingMask = mask
        hasPending = true
        if (!wantPlay) play() else signal()
    }

    fun setVolume(v: Float) {
        if (v < volume - 0.05f && wantPlay) Learn.implicit("vollow", _state.value)
        volume = if (v < 0f) 0f else if (v > 1f) 1f else v
        Prefs.volume = volume
    }

    /** 低音の強さ（0〜4）。すぐ聞こえ方が変わる */
    fun setBassLevel(v: Int) {
        val x = if (v < 0) 0 else if (v > 4) 4 else v
        lowMaster.level = x
        Prefs.bassLevel = x
    }

    fun setSleepMinutes(min: Int) {
        sleepEnd.value = if (min <= 0) 0L else SystemClock.elapsedRealtime() + min * 60_000L
        autoSleepFor = 0L
        sleepTotalMs = min * 60_000L
        if (min <= 0 && Prefs.request == 0) live?.setRequest(0)
    }

    /** v15：設定（主旋律・場面の長さ・レシピ）が変わった。流れには次のフレーズの区切りで入り、次の場面から効く */
    fun styleChanged15() {
        live?.setStyle15()
    }

    // ---- v11：リクエスト ----
    @Volatile private var autoSleepFor = 0L
    @Volatile private var sleepTotalMs = 0L

    /** リクエストを選ぶ（0=おまかせ）。選びは端末の中に残る */
    fun setRequest(m: Int) {
        Prefs.request = m
        live?.setRequest(m)
    }

    /** 0=もっと静かに 1=もっと動きを 2=テンポ↑ 3=テンポ↓ */
    fun nudgeReq(n: Int) {
        live?.nudgeReq(n)
    }

    /** おやすみタイマーの残り（1→0）。タイマーがなければ -1 */
    fun sleepFrac(): Float {
        val se = sleepEnd.value
        if (se <= 0L) return -1f
        val left = se - SystemClock.elapsedRealtime()
        val tot = if (sleepTotalMs > 0L) sleepTotalMs else Prefs.sleepMinutes * 60_000L
        if (tot <= 0L) return -1f
        val f = left.toFloat() / tot.toFloat()
        return if (f < 0f) 0f else if (f > 1f) 1f else f
    }

    private fun v11Tick(l: DjLive) {
        l.setSleepLeft(sleepFrac())
        val se = sleepEnd.value
        if (se > 0L && Prefs.request == 0 && autoSleepFor != se && se - SystemClock.elapsedRealtime() < 10 * 60_000L) {
            autoSleepFor = se
            l.autoSleep()
        }
        Learn.curMode = _state.value.reqEff
        Learn.curNp = _state.value
        if (_state.value.ver >= 13) {
            // 時間帯が変わったら、その時間帯の好みの倍率を流れに渡す（ログに入る）
            val cx = Ctx.now()
            if (cx != lastCx) {
                if (lastCx >= 0) pushBias(l, 0, null)
                lastCx = cx
            }
        }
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
            val pL = FloatArray(B)
            val pR = FloatArray(B)
            var pvMul = 1f
            val pcm = ShortArray(B * 2)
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
                } else if (skipReq && !hasPending && nxt == null && c is DjLive) {
                    // v10：⏭ は「いま変える」。弱いマイナスとして好みにも記録し、AI にも知らせる
                    c.nudge()
                    skipReq = false
                    onSkipped(c)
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

                lowMaster.process(aL, aR, B)
                val pp = pv
                if (pp != null) {
                    pp.render(pL, pR, B)
                    if (pp.done && pv === pp) {
                        pv = null
                        pvTarget = 1f
                        previewKey.value = ""
                    }
                }
                val target = if (wantPlay) 1f else 0f
                for (i in 0 until B) {
                    var d = target - gain
                    if (d > upStep) d = upStep
                    if (d < -downStep) d = -downStep
                    gain += d
                    duckGain += (duckTarget - duckGain) * 0.0005f
                    volCur += (volume - volCur) * 0.002f
                    pvMul += (pvTarget - pvMul) * 0.0008f
                    val gg = gain * duckGain * volCur * 0.9f * pvMul
                    val pg = if (pp != null) volCur * 0.9f else 0f
                    val l = softClip(aL[i] * gg + pL[i] * pg)
                    val r = softClip(aR[i] * gg + pR[i] * pg)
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
                    val show = if (nxt != null && fadePos > fadeTotal / 2) nxt else cur
                    if (show != null) {
                        _state.value = show.snapshot(wantPlay, NO_BANDS)
                        val l10 = show as? DjLive
                        live = l10
                        if (l10 != null && wantPlay) {
                            Learn.tick(2f * B / SR / 60f)
                            if (_state.value.ver >= 11) v11Tick(l10)
                            AiDj.tick(_state.value, l10)
                        }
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
