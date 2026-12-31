package com.example.playback

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Binder
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import android.view.KeyEvent
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.preferences.AppPreferences
import com.example.ui.language.getAppStrings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

interface BackgroundVideoCallbacks {
    fun onPlay()
    fun onPause()
    fun onNext()
    fun onPrevious()
    fun onStop()
}

data class VideoBackgroundSessionInfo(
    val title: String,
    val subtitle: String,
    val isPlaying: Boolean,
    val positionMs: Long,
    val durationMs: Long
)

class VideoBackgroundPlaybackService : Service() {
    private val binder = LocalBinder()
    private val serviceScope = CoroutineScope(Dispatchers.Main.immediate + SupervisorJob())
    private var sleepTimerWatchJob: Job? = null

    internal var mediaSession: MediaSession? = null
        private set

    internal var lastMetadata: MediaMetadata? = null
        private set

    internal var lastPlaybackState: PlaybackState? = null
        private set

    internal var isForegroundActive: Boolean = false
        private set

    private var currentTitle: String = ""
    private var currentSubtitle: String = ""
    private var isPlaying: Boolean = false
    private var currentPositionMs: Long = 0L
    private var durationMs: Long = 0L

    private var noisyReceiverRegistered: Boolean = false
    private var screenWakeReceiverRegistered: Boolean = false
    private var wakeLock: PowerManager.WakeLock? = null

    private val becomingNoisyReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) {
                callbacks?.onPause()
                updatePlaybackState(playing = false, positionMs = currentPositionMs)
            }
        }
    }

    private val screenWakeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val action = intent?.action ?: return
            if (action == Intent.ACTION_SCREEN_ON || action == Intent.ACTION_USER_PRESENT) {
                SleepTimerManager.checkAndTriggerIfExpired()
                refreshSessionAndNotification()
            }
        }
    }

    inner class LocalBinder : Binder() {
        fun getService(): VideoBackgroundPlaybackService = this@VideoBackgroundPlaybackService
    }

    override fun onBind(intent: Intent?): IBinder = binder

    override fun onCreate() {
        super.onCreate()
        isServiceRunning = true
        createNotificationChannel()
        initMediaSession()
        initWakeLock()
        registerNoisyReceiver()
        registerScreenWakeReceiver()
        startSleepTimerWatcher()
    }

    private fun startSleepTimerWatcher() {
        sleepTimerWatchJob?.cancel()
        sleepTimerWatchJob = serviceScope.launch {
            while (isActive) {
                delay(1_000L)
                if (SleepTimerManager.checkAndTriggerIfExpired()) {
                    callbacks?.onPause()
                    updatePlaybackState(playing = false, positionMs = currentPositionMs)
                }
            }
        }
    }

    private fun initWakeLock() {
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
        wakeLock = runCatching {
            pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "MixVideo:VideoBackgroundWakeLock").apply {
                setReferenceCounted(false)
            }
        }.getOrNull()
    }

    private fun updateWakeLock(hold: Boolean) {
        val wl = wakeLock ?: return
        if (hold) {
            runCatching { wl.acquire(WAKE_LOCK_TIMEOUT_MS) }
        } else {
            runCatching { if (wl.isHeld) wl.release() }
        }
    }

    private fun registerNoisyReceiver() {
        if (noisyReceiverRegistered) return
        val filter = IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY)
        runCatching {
            ContextCompat.registerReceiver(
                this,
                becomingNoisyReceiver,
                filter,
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
            noisyReceiverRegistered = true
        }
    }

    private fun registerScreenWakeReceiver() {
        if (screenWakeReceiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        runCatching {
            ContextCompat.registerReceiver(
                this,
                screenWakeReceiver,
                filter,
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
            screenWakeReceiverRegistered = true
        }
    }

    private fun initMediaSession() {
        if (mediaSession != null) return
        val session = MediaSession(this, "MixVideoBgVideoSession")
        session.setCallback(object : MediaSession.Callback() {
            override fun onPlay() {
                callbacks?.onPlay()
                updatePlaybackState(playing = true, positionMs = currentPositionMs)
            }

            override fun onPause() {
                callbacks?.onPause()
                updatePlaybackState(playing = false, positionMs = currentPositionMs)
            }

            override fun onSkipToNext() {
                callbacks?.onNext()
            }

            override fun onSkipToPrevious() {
                callbacks?.onPrevious()
            }

            override fun onStop() {
                callbacks?.onStop()
                stopServiceAndForeground()
            }

            override fun onMediaButtonEvent(mediaButtonIntent: Intent): Boolean {
                val event = getParcelableKeyEvent(mediaButtonIntent)
                if (event != null && event.action == KeyEvent.ACTION_DOWN) {
                    if (handleMediaKeyCode(event.keyCode)) {
                        return true
                    }
                }
                return super.onMediaButtonEvent(mediaButtonIntent)
            }
        })
        session.isActive = true
        mediaSession = session
    }

    private fun handleMediaKeyCode(keyCode: Int): Boolean {
        return when (keyCode) {
            KeyEvent.KEYCODE_MEDIA_PLAY -> {
                callbacks?.onPlay()
                updatePlaybackState(playing = true, positionMs = currentPositionMs)
                true
            }
            KeyEvent.KEYCODE_MEDIA_PAUSE -> {
                callbacks?.onPause()
                updatePlaybackState(playing = false, positionMs = currentPositionMs)
                true
            }
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_HEADSETHOOK -> {
                if (isPlaying) {
                    callbacks?.onPause()
                    updatePlaybackState(playing = false, positionMs = currentPositionMs)
                } else {
                    callbacks?.onPlay()
                    updatePlaybackState(playing = true, positionMs = currentPositionMs)
                }
                true
            }
            KeyEvent.KEYCODE_MEDIA_NEXT -> {
                callbacks?.onNext()
                true
            }
            KeyEvent.KEYCODE_MEDIA_PREVIOUS -> {
                callbacks?.onPrevious()
                true
            }
            KeyEvent.KEYCODE_MEDIA_STOP -> {
                callbacks?.onStop()
                stopServiceAndForeground()
                true
            }
            else -> false
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                callbacks?.onStop()
                stopServiceAndForeground()
                return START_NOT_STICKY
            }
            ACTION_NOTIFICATION_DISMISSED -> {
                if (isPlaying) {
                    refreshSessionAndNotification()
                    return START_STICKY
                }
                callbacks?.onStop()
                stopServiceAndForeground()
                return START_NOT_STICKY
            }
            ACTION_PLAY -> {
                callbacks?.onPlay()
                updatePlaybackState(playing = true, positionMs = currentPositionMs)
                return START_STICKY
            }
            ACTION_PAUSE -> {
                callbacks?.onPause()
                updatePlaybackState(playing = false, positionMs = currentPositionMs)
                return START_STICKY
            }
            ACTION_PREVIOUS -> {
                callbacks?.onPrevious()
                return START_STICKY
            }
            ACTION_NEXT -> {
                callbacks?.onNext()
                return START_STICKY
            }
            ACTION_UPDATE, null -> {
                val title = intent?.getStringExtra(EXTRA_TITLE)
                if (title != null) {
                    val subtitle = intent.getStringExtra(EXTRA_SUBTITLE).orEmpty()
                    val playing = intent.getBooleanExtra(EXTRA_IS_PLAYING, isPlaying)
                    val pos = intent.getLongExtra(EXTRA_POSITION, currentPositionMs).coerceAtLeast(0L)
                    val dur = intent.getLongExtra(EXTRA_DURATION, durationMs).coerceAtLeast(0L)
                    handleSessionUpdate(title, subtitle, playing, pos, dur)
                } else {
                    val fallback = activeSessionInfo
                    if (fallback != null) {
                        handleSessionUpdate(
                            fallback.title,
                            fallback.subtitle,
                            fallback.isPlaying,
                            fallback.positionMs,
                            fallback.durationMs
                        )
                    } else if (currentTitle.isBlank()) {
                        stopServiceAndForeground()
                        return START_NOT_STICKY
                    }
                }
            }
        }
        return if (currentTitle.isNotBlank() || isPlaying) START_STICKY else START_NOT_STICKY
    }

    internal fun handleSessionUpdate(
        title: String,
        subtitle: String,
        playing: Boolean,
        pos: Long,
        dur: Long
    ) {
        currentTitle = title.ifBlank { "Video" }
        currentSubtitle = subtitle
        isPlaying = playing
        currentPositionMs = pos.coerceAtLeast(0L)
        durationMs = dur.coerceAtLeast(0L)
        activeSessionInfo = VideoBackgroundSessionInfo(
            title = currentTitle,
            subtitle = currentSubtitle,
            isPlaying = playing,
            positionMs = currentPositionMs,
            durationMs = durationMs
        )

        updateWakeLock(hold = playing)
        refreshSessionAndNotification()
    }

    private fun updatePlaybackState(playing: Boolean, positionMs: Long) {
        isPlaying = playing
        currentPositionMs = positionMs.coerceAtLeast(0L)
        activeSessionInfo = activeSessionInfo?.copy(isPlaying = playing, positionMs = currentPositionMs)
        updateWakeLock(hold = playing)
        refreshSessionAndNotification()
    }

    private fun refreshSessionAndNotification() {
        val title = currentTitle.ifBlank { return }
        initMediaSession()
        mediaSession?.isActive = true
        updateMediaSession(title, currentSubtitle, isPlaying, currentPositionMs, durationMs)
        val notification = buildNotification(title, currentSubtitle, isPlaying)

        if (isPlaying || !isForegroundActive) {
            val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            } else {
                0
            }
            try {
                ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, fgsType)
                isForegroundActive = true
            } catch (_: Exception) {
                notifyIfPermitted(notification)
            }
            if (isForegroundActive) {
                notifyIfPermitted(notification)
            }
        } else {
            runCatching {
                ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_DETACH)
            }
            isForegroundActive = false
            notifyIfPermitted(notification)
        }
    }

    internal fun updateMediaSession(
        title: String,
        subtitle: String,
        playing: Boolean,
        pos: Long,
        dur: Long
    ) {
        val session = mediaSession ?: return
        val playbackState = PlaybackState.Builder()
            .setActions(
                PlaybackState.ACTION_PLAY or
                    PlaybackState.ACTION_PAUSE or
                    PlaybackState.ACTION_PLAY_PAUSE or
                    PlaybackState.ACTION_SKIP_TO_NEXT or
                    PlaybackState.ACTION_SKIP_TO_PREVIOUS or
                    PlaybackState.ACTION_STOP
            )
            .setState(
                if (playing) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED,
                pos.coerceAtLeast(0L),
                if (playing) 1.0f else 0.0f,
                SystemClock.elapsedRealtime()
            )
            .build()
        lastPlaybackState = playbackState
        session.setPlaybackState(playbackState)

        val displaySubtitle = subtitle.ifBlank { "Background Audio" }
        val metadata = MediaMetadata.Builder()
            .putString(MediaMetadata.METADATA_KEY_TITLE, title)
            .putString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE, title)
            .putString(MediaMetadata.METADATA_KEY_ARTIST, displaySubtitle)
            .putString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE, displaySubtitle)
            .putLong(MediaMetadata.METADATA_KEY_DURATION, dur.coerceAtLeast(0L))
            .build()
        lastMetadata = metadata
        session.setMetadata(metadata)
    }

    internal fun buildNotification(
        title: String,
        subtitle: String,
        playing: Boolean
    ): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentIntent = PendingIntent.getActivity(
            this,
            REQUEST_CONTENT,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val prevIntent = PendingIntent.getService(
            this,
            REQUEST_PREVIOUS,
            Intent(this, VideoBackgroundPlaybackService::class.java).apply { action = ACTION_PREVIOUS },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val playPauseIntent = PendingIntent.getService(
            this,
            REQUEST_PLAY_PAUSE,
            Intent(this, VideoBackgroundPlaybackService::class.java).apply {
                action = if (playing) ACTION_PAUSE else ACTION_PLAY
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val nextIntent = PendingIntent.getService(
            this,
            REQUEST_NEXT,
            Intent(this, VideoBackgroundPlaybackService::class.java).apply { action = ACTION_NEXT },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = PendingIntent.getService(
            this,
            REQUEST_STOP,
            Intent(this, VideoBackgroundPlaybackService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val dismissedIntent = PendingIntent.getService(
            this,
            REQUEST_DISMISSED,
            Intent(this, VideoBackgroundPlaybackService::class.java).apply { action = ACTION_NOTIFICATION_DISMISSED },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        AppPreferences.init(this)
        val strings = getAppStrings(AppPreferences.language.value)
        val playPauseIcon = if (playing) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play
        val playPauseTitle = if (playing) strings.pause else strings.play
        val displaySubtitle = subtitle.ifBlank { strings.backgroundPlayOn }

        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }

        builder
            .setContentTitle(title)
            .setContentText(displaySubtitle)
            .setSmallIcon(R.drawable.ic_music_notification)
            .setContentIntent(contentIntent)
            .setDeleteIntent(dismissedIntent)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setCategory(Notification.CATEGORY_TRANSPORT)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setOngoing(playing)
            .setColor(NOTIFICATION_ACCENT_COLOR)

        mediaSession?.sessionToken?.let { token ->
            builder.setStyle(
                Notification.MediaStyle()
                    .setMediaSession(token)
                    .setShowActionsInCompactView(0, 1, 2)
            )
        }

        builder.addAction(
            Notification.Action.Builder(
                android.R.drawable.ic_media_previous,
                strings.previous,
                prevIntent
            ).build()
        )
        builder.addAction(
            Notification.Action.Builder(
                playPauseIcon,
                playPauseTitle,
                playPauseIntent
            ).build()
        )
        builder.addAction(
            Notification.Action.Builder(
                android.R.drawable.ic_media_next,
                strings.next,
                nextIntent
            ).build()
        )
        builder.addAction(
            Notification.Action.Builder(
                android.R.drawable.ic_menu_close_clear_cancel,
                strings.stop,
                stopIntent
            ).build()
        )

        return builder.build()
    }

    private fun notifyIfPermitted(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        runCatching { manager.notify(NOTIFICATION_ID, notification) }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Background Video Audio",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Controls for background video audio playback"
                setShowBadge(false)
                enableLights(false)
                enableVibration(false)
                setSound(null, null)
            }
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            manager?.createNotificationChannel(channel)
        }
    }

    private fun stopServiceAndForeground() {
        isServiceRunning = false
        activeSessionInfo = null
        updateWakeLock(hold = false)
        runCatching { ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE) }
        isForegroundActive = false
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        runCatching { manager?.cancel(NOTIFICATION_ID) }
        mediaSession?.isActive = false
        stopSelf()
    }

    override fun onDestroy() {
        isServiceRunning = false
        isForegroundActive = false
        sleepTimerWatchJob?.cancel()
        sleepTimerWatchJob = null
        serviceScope.cancel()
        updateWakeLock(hold = false)
        if (noisyReceiverRegistered) {
            runCatching { unregisterReceiver(becomingNoisyReceiver) }
            noisyReceiverRegistered = false
        }
        if (screenWakeReceiverRegistered) {
            runCatching { unregisterReceiver(screenWakeReceiver) }
            screenWakeReceiverRegistered = false
        }
        mediaSession?.isActive = false
        mediaSession?.release()
        mediaSession = null
        super.onDestroy()
    }

    @Suppress("DEPRECATION")
    private fun getParcelableKeyEvent(intent: Intent): KeyEvent? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(Intent.EXTRA_KEY_EVENT, KeyEvent::class.java)
        } else {
            intent.getParcelableExtra(Intent.EXTRA_KEY_EVENT)
        }
    }

    companion object {
        const val CHANNEL_ID = "mix_video_bg_video_channel"
        const val NOTIFICATION_ID = 1002
        const val NOTIFICATION_ACCENT_COLOR = 0xFF0099FF.toInt()
        private const val WAKE_LOCK_TIMEOUT_MS = 30 * 60 * 1000L

        const val ACTION_UPDATE = "com.example.playback.ACTION_VIDEO_BG_UPDATE"
        const val ACTION_PLAY = "com.example.playback.ACTION_VIDEO_BG_PLAY"
        const val ACTION_PAUSE = "com.example.playback.ACTION_VIDEO_BG_PAUSE"
        const val ACTION_NEXT = "com.example.playback.ACTION_VIDEO_BG_NEXT"
        const val ACTION_PREVIOUS = "com.example.playback.ACTION_VIDEO_BG_PREVIOUS"
        const val ACTION_STOP = "com.example.playback.ACTION_VIDEO_BG_STOP"
        const val ACTION_NOTIFICATION_DISMISSED = "com.example.playback.ACTION_VIDEO_BG_DISMISSED"

        const val EXTRA_TITLE = "extra_video_bg_title"
        const val EXTRA_SUBTITLE = "extra_video_bg_subtitle"
        const val EXTRA_IS_PLAYING = "extra_video_bg_playing"
        const val EXTRA_POSITION = "extra_video_bg_pos"
        const val EXTRA_DURATION = "extra_video_bg_dur"

        private const val REQUEST_CONTENT = 200
        private const val REQUEST_PREVIOUS = 201
        private const val REQUEST_PLAY_PAUSE = 202
        private const val REQUEST_NEXT = 203
        private const val REQUEST_STOP = 204
        private const val REQUEST_DISMISSED = 205

        @Volatile
        var isServiceRunning: Boolean = false
            private set

        @Volatile
        var callbacks: BackgroundVideoCallbacks? = null
            private set

        @Volatile
        var activeSessionInfo: VideoBackgroundSessionInfo? = null
            private set

        fun registerCallbacks(cb: BackgroundVideoCallbacks) {
            callbacks = cb
        }

        fun unregisterCallbacks(cb: BackgroundVideoCallbacks) {
            if (callbacks === cb) {
                callbacks = null
            }
        }

        fun startOrUpdate(
            context: Context,
            title: String,
            subtitle: String,
            isPlaying: Boolean,
            positionMs: Long,
            durationMs: Long
        ) {
            val info = VideoBackgroundSessionInfo(
                title = title,
                subtitle = subtitle,
                isPlaying = isPlaying,
                positionMs = positionMs.coerceAtLeast(0L),
                durationMs = durationMs.coerceAtLeast(0L)
            )
            activeSessionInfo = info
            val intent = Intent(context, VideoBackgroundPlaybackService::class.java).apply {
                action = ACTION_UPDATE
                putExtra(EXTRA_TITLE, info.title)
                putExtra(EXTRA_SUBTITLE, info.subtitle)
                putExtra(EXTRA_IS_PLAYING, info.isPlaying)
                putExtra(EXTRA_POSITION, info.positionMs)
                putExtra(EXTRA_DURATION, info.durationMs)
            }
            runCatching {
                ContextCompat.startForegroundService(context.applicationContext, intent)
            }
        }

        fun stop(context: Context) {
            activeSessionInfo = null
            if (!isServiceRunning) return
            val intent = Intent(context, VideoBackgroundPlaybackService::class.java).apply {
                action = ACTION_STOP
            }
            runCatching {
                context.applicationContext.stopService(intent)
            }
            isServiceRunning = false
        }
    }
}
