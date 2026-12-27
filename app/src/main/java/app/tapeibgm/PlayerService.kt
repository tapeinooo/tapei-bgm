package app.tapeibgm

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.graphics.drawable.Icon
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/** 画面を消しても鳴らし続けるための前面サービス（音を作る本体は Engine） */
class PlayerService : Service() {
    companion object {
        const val ACTION_PLAY = "app.tapeibgm.PLAY"
        const val ACTION_PAUSE = "app.tapeibgm.PAUSE"
        const val ACTION_TOGGLE = "app.tapeibgm.TOGGLE"
        const val ACTION_NEXT = "app.tapeibgm.NEXT"
        const val ACTION_STOP = "app.tapeibgm.STOP"
        const val ACTION_PLAY_SEED = "app.tapeibgm.PLAY_SEED"
        const val EXTRA_SEED = "seed"
        const val EXTRA_VER = "ver"
        const val EXTRA_SEG = "seg"
        const val EXTRA_MASK = "mask"
        private const val CHANNEL = "play"
        private const val NOTIF_ID = 1
    }

    private var session: MediaSession? = null
    private var wake: PowerManager.WakeLock? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var inForeground = false
    private var commandSeen = false
    private var lastKey = ""

    private val noisy = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) Engine.pause()
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "再生", NotificationManager.IMPORTANCE_LOW))
        val s = MediaSession(this, "tapeibgm")
        s.setCallback(object : MediaSession.Callback() {
            override fun onPlay() {
                commandSeen = true
                ensureForeground()
                Engine.play()
            }

            override fun onPause() {
                Engine.pause()
            }

            override fun onSkipToNext() {
                commandSeen = true
                ensureForeground()
                Engine.next()
            }

            override fun onStop() {
                Engine.pause()
            }
        })
        s.isActive = true
        session = s
        ContextCompat.registerReceiver(
            this, noisy, IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY), ContextCompat.RECEIVER_NOT_EXPORTED
        )
        scope.launch {
            Engine.state.collect { onState(it) }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        commandSeen = true
        when (intent?.action) {
            ACTION_PLAY -> {
                ensureForeground()
                Engine.play()
            }
            ACTION_PLAY_SEED -> {
                ensureForeground()
                Engine.playSeed(
                    intent?.getLongExtra(EXTRA_SEED, 0L) ?: 0L,
                    intent?.getIntExtra(EXTRA_VER, 1) ?: 1,
                    intent?.getIntExtra(EXTRA_SEG, 0) ?: 0,
                    intent?.getLongExtra(EXTRA_MASK, -1L) ?: -1L
                )
            }
            ACTION_PAUSE -> Engine.pause()
            ACTION_TOGGLE -> {
                if (Engine.isPlaying()) {
                    Engine.pause()
                } else {
                    ensureForeground()
                    Engine.play()
                }
            }
            ACTION_NEXT -> {
                ensureForeground()
                Engine.next()
            }
            ACTION_STOP -> {
                Engine.pause()
                stopForeground(Service.STOP_FOREGROUND_REMOVE)
                inForeground = false
                releaseWake()
                stopSelf()
            }
            else -> ensureForeground()
        }
        return START_NOT_STICKY
    }

    private fun ensureForeground() {
        val n = buildNotification(Engine.state.value)
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
            } else {
                startForeground(NOTIF_ID, n)
            }
            inForeground = true
        } catch (e: Exception) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.notify(NOTIF_ID, n)
        }
        acquireWake()
    }

    private fun onState(np: NowPlaying) {
        if (!commandSeen) return
        val key = "${np.playing}|${titleLine(np)}|${np.genre}"
        if (key == lastKey) return
        lastKey = key
        val s = session
        if (s != null) {
            s.setMetadata(
                MediaMetadata.Builder()
                    .putString(MediaMetadata.METADATA_KEY_TITLE, titleLine(np))
                    .putString(MediaMetadata.METADATA_KEY_ARTIST, subLine(np))
                    .build()
            )
            val actions = PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or
                PlaybackState.ACTION_PLAY_PAUSE or PlaybackState.ACTION_SKIP_TO_NEXT or PlaybackState.ACTION_STOP
            s.setPlaybackState(
                PlaybackState.Builder()
                    .setActions(actions)
                    .setState(
                        if (np.playing) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED,
                        PlaybackState.PLAYBACK_POSITION_UNKNOWN,
                        1f
                    )
                    .build()
            )
        }
        if (np.playing) {
            if (!inForeground) {
                ensureForeground()
            } else {
                notifyNow(np)
            }
            acquireWake()
        } else {
            if (inForeground) {
                stopForeground(Service.STOP_FOREGROUND_DETACH)
                inForeground = false
            }
            notifyNow(np)
            releaseWake()
        }
    }

    /** 通知・メタデータの 1 行目。v3 は「ジャンル · キー · BPM」 */
    /** 通知・メタデータの 1 行目：曲ごとの架空の曲名（例 "Cold Signal"）。ジャンル名や中の言葉は出さない */
    private fun titleLine(np: NowPlaying): String = when {
        !np.stream -> np.title
        np.trackName.isNotEmpty() -> np.trackName
        // v17 までの流れには曲の区切りがないので、64 小節（約 2 分）ごとに名前を変える（v8 以降の seg は 8 小節ごと）
        np.ver >= 8 -> TrackName.of(np.seed, (np.seg / 8).toLong())
        else -> TrackName.of(np.seed, np.seg.toLong())
    }

    /** 通知・メタデータの 2 行目（アーティスト）：たぺいのDJ */
    private fun subLine(np: NowPlaying): String = "たぺいのDJ"

    private fun notifyNow(np: NowPlaying) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIF_ID, buildNotification(np))
    }

    private fun action(act: String, req: Int): PendingIntent {
        val i = Intent(this, PlayerService::class.java).setAction(act)
        return PendingIntent.getService(this, req, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    private fun buildNotification(np: NowPlaying): Notification {
        val open = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val toggleIcon = if (np.playing) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play
        val toggle = Notification.Action.Builder(
            Icon.createWithResource(this, toggleIcon),
            if (np.playing) "一時停止" else "再生",
            action(ACTION_TOGGLE, 1)
        ).build()
        val next = Notification.Action.Builder(
            Icon.createWithResource(this, android.R.drawable.ic_media_next),
            "次の変化",
            action(ACTION_NEXT, 2)
        ).build()
        val style = Notification.MediaStyle().setShowActionsInCompactView(0, 1)
        val tok = session?.sessionToken
        if (tok != null) style.setMediaSession(tok)
        val sub = if (np.genre.isEmpty()) "" else subLine(np)
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_notif)
            .setContentTitle(titleLine(np))
            .setContentText(sub)
            .setContentIntent(open)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setOngoing(np.playing)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .addAction(toggle)
            .addAction(next)
            .setStyle(style)
            .build()
    }

    private fun acquireWake() {
        var w = wake
        if (w == null) {
            val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
            w = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "tapeibgm:play")
            w.setReferenceCounted(false)
            wake = w
        }
        if (!w.isHeld) w.acquire()
    }

    private fun releaseWake() {
        val w = wake
        if (w != null && w.isHeld) w.release()
    }

    override fun onDestroy() {
        Engine.pause()
        releaseWake()
        try {
            unregisterReceiver(noisy)
        } catch (e: Exception) {
            // 何もしない
        }
        session?.release()
        session = null
        scope.cancel()
        super.onDestroy()
    }
}
