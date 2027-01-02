package com.example.audio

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
import android.graphics.Bitmap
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
import com.example.data.model.AudioItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class AudioPlaybackService : Service() {
    private val binder = LocalBinder()
    private val serviceScope = CoroutineScope(Dispatchers.Main.immediate + SupervisorJob())
    private var artworkLoadJob: Job? = null
    private var artworkRequestGeneration: Long = 0L

    internal var mediaSession: MediaSession? = null
        private set

    internal var lastMetadata: MediaMetadata? = null
        private set

    internal var lastPlaybackState: PlaybackState? = null
        private set

    private var currentAudio: AudioItem? = null
    private var currentTrackKey: String? = null
    private var isPlaying: Boolean = false
    private var isTransitioning: Boolean = false
    private var currentPositionMs: Long = 0L
    private var durationMs: Long = 0L
    private var currentArtwork: Bitmap? = null
    private var lastMetadataKey: String? = null
    private var lastDisplayIconSource: Bitmap? = null
    private var lastDisplayIcon: Bitmap? = null
    private var cachedContentPendingIntent: PendingIntent? = null
    private var cachedPrevPendingIntent: PendingIntent? = null
    private var cachedPlayPendingIntent: PendingIntent? = null
    private var cachedPausePendingIntent: PendingIntent? = null
    private var cachedNextPendingIntent: PendingIntent? = null
    private var cachedStopPendingIntent: PendingIntent? = null
    private var cachedDismissedPendingIntent: PendingIntent? = null
    internal var metadataPushCount: Int = 0
        private set
    internal var notificationPostCount: Int = 0
        private set
    internal var isForegroundActive: Boolean = false
        private set
    private var noisyReceiverRegistered: Boolean = false
    private var screenWakeReceiverRegistered: Boolean = false
    private var wakeLock: PowerManager.WakeLock? = null

    private val becomingNoisyReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) {
                AudioPlayerManager.pause()
            }
        }
    }

    /**
     * Re-asserts MediaSession state, metadata, and lock screen notification whenever
     * the device wakes up or unlocks while audio playback is active so OEM lock screens
     * never drop controls after repeated lock/unlock cycles.
     */
    private val screenWakeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val action = intent?.action ?: return
            if (action == Intent.ACTION_SCREEN_ON || action == Intent.ACTION_USER_PRESENT) {
                restoreActiveMediaControls()
            }
        }
    }

    inner class LocalBinder : Binder() {
        fun getService(): AudioPlaybackService = this@AudioPlaybackService
    }

    override fun onBind(intent: Intent?): IBinder = binder

    override fun onCreate() {
        super.onCreate()
        isServiceRunning = true
        com.example.data.preferences.AppPreferences.init(this)
        createNotificationChannel()
        initMediaSession()
        initWakeLock()
        registerNoisyReceiver()
        registerScreenWakeReceiver()
    }

    private fun initWakeLock() {
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
        wakeLock = runCatching {
            pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "MixVideo:AudioPlaybackWakeLock").apply {
                setReferenceCounted(false)
            }
        }.getOrNull()
    }

    private fun updateWakeLock(hold: Boolean) {
        val wl = wakeLock ?: return
        if (hold) {
            runCatching {
                // Renew a bounded 30-minute lock on every active update / track transition
                // so Doze never stalls gapless queue transitions while avoiding permanent leaks.
                wl.acquire(WAKE_LOCK_TIMEOUT_MS)
            }
        } else {
            runCatching {
                if (wl.isHeld) wl.release()
            }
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

    internal fun restoreActiveMediaControls() {
        val snapshot = AudioPlayerManager.getActivePlaybackSnapshot()
        val audio = snapshot.audio ?: currentAudio ?: return
        val playingNow = snapshot.isPlaying || (snapshot.audio == null && isPlaying)
        val transitioningNow = snapshot.isTransitioning || (snapshot.audio == null && isTransitioning)
        val posNow = if (snapshot.audio != null) snapshot.positionMs else currentPositionMs
        val durNow = if (snapshot.durationMs > 0L) snapshot.durationMs else durationMs

        handleTrackOrStateUpdate(
            audio = audio,
            playing = playingNow,
            pos = posNow,
            dur = durNow,
            transitioning = transitioningNow
        )
    }

    private fun initMediaSession() {
        if (mediaSession != null) return

        val mediaButtonIntent = Intent(this, AudioPlaybackService::class.java).apply {
            action = Intent.ACTION_MEDIA_BUTTON
        }
        val mediaButtonPendingIntent = PendingIntent.getService(
            this,
            REQUEST_MEDIA_BUTTON,
            mediaButtonIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val sessionActivityIntent = PendingIntent.getActivity(
            this,
            REQUEST_CONTENT,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        mediaSession = MediaSession(this, "MixVideoMediaSession").apply {
            setSessionActivity(sessionActivityIntent)
            setMediaButtonReceiver(mediaButtonPendingIntent)
            setCallback(object : MediaSession.Callback() {
                override fun onPlay() {
                    AudioPlayerManager.init(this@AudioPlaybackService)
                    AudioPlayerManager.play()
                    syncAfterTransportAction(expectPlaying = true, expectTransitioning = true)
                }

                override fun onPause() {
                    AudioPlayerManager.pause()
                    syncAfterTransportAction(expectPlaying = false, expectTransitioning = false)
                }

                override fun onSkipToNext() {
                    AudioPlayerManager.init(this@AudioPlaybackService)
                    AudioPlayerManager.playNext()
                    syncAfterTransportAction(expectPlaying = true, expectTransitioning = true)
                }

                override fun onSkipToPrevious() {
                    AudioPlayerManager.init(this@AudioPlaybackService)
                    AudioPlayerManager.playPrevious()
                    syncAfterTransportAction(expectPlaying = true, expectTransitioning = true)
                }

                override fun onStop() {
                    AudioPlayerManager.stopFromService()
                    stopPlaybackAndService()
                }

                override fun onSeekTo(pos: Long) {
                    val safePos = pos.coerceAtLeast(0L)
                    AudioPlayerManager.seekTo(safePos)
                    currentAudio?.let { audio ->
                        currentPositionMs = safePos
                        publishStateAndNotification(audio, isPlaying, safePos, durationMs, isTransitioning)
                    }
                }

                override fun onCustomAction(action: String, extras: android.os.Bundle?) {
                    if (action == ACTION_STOP) {
                        AudioPlayerManager.stopFromService()
                        stopPlaybackAndService()
                    }
                }

                override fun onMediaButtonEvent(mediaButtonIntent: Intent): Boolean {
                    val keyEvent = getParcelableKeyEvent(mediaButtonIntent)
                        ?: return super.onMediaButtonEvent(mediaButtonIntent)
                    if (keyEvent.action != KeyEvent.ACTION_DOWN) return true
                    return handleMediaKeyCode(keyEvent.keyCode)
                }
            })
            isActive = true
        }
    }

    private fun syncAfterTransportAction(expectPlaying: Boolean, expectTransitioning: Boolean) {
        val snapshot = AudioPlayerManager.getActivePlaybackSnapshot()
        val audio = snapshot.audio ?: currentAudio ?: return
        handleTrackOrStateUpdate(
            audio = audio,
            playing = if (expectPlaying) true else snapshot.isPlaying,
            pos = snapshot.positionMs,
            dur = if (snapshot.durationMs > 0L) snapshot.durationMs else durationMs,
            transitioning = expectTransitioning || snapshot.isTransitioning
        )
    }

    @Suppress("DEPRECATION")
    private fun getParcelableKeyEvent(intent: Intent): KeyEvent? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(Intent.EXTRA_KEY_EVENT, KeyEvent::class.java)
        } else {
            intent.getParcelableExtra(Intent.EXTRA_KEY_EVENT)
        }
    }

    internal fun handleMediaKeyCode(keyCode: Int): Boolean {
        return when (keyCode) {
            KeyEvent.KEYCODE_MEDIA_PLAY -> {
                AudioPlayerManager.init(this)
                AudioPlayerManager.play()
                true
            }
            KeyEvent.KEYCODE_MEDIA_PAUSE -> {
                AudioPlayerManager.pause()
                true
            }
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_HEADSETHOOK -> {
                AudioPlayerManager.init(this)
                AudioPlayerManager.togglePlayPause()
                true
            }
            KeyEvent.KEYCODE_MEDIA_NEXT -> {
                AudioPlayerManager.init(this)
                AudioPlayerManager.playNext()
                true
            }
            KeyEvent.KEYCODE_MEDIA_PREVIOUS -> {
                AudioPlayerManager.init(this)
                AudioPlayerManager.playPrevious()
                true
            }
            KeyEvent.KEYCODE_MEDIA_STOP -> {
                AudioPlayerManager.stopFromService()
                stopPlaybackAndService()
                true
            }
            else -> false
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        AudioPlayerManager.init(this)

        when (val action = intent?.action) {
            ACTION_STOP -> {
                AudioPlayerManager.stopFromService()
                stopPlaybackAndService()
                return START_NOT_STICKY
            }
            ACTION_NOTIFICATION_DISMISSED -> {
                // Guard against OEM cleanup or accidental dismissal while audio is actively playing/transitioning.
                if (isPlaying || isTransitioning || AudioPlayerManager.isPlaying.value) {
                    restoreActiveMediaControls()
                    return START_STICKY
                }
                AudioPlayerManager.stopFromService()
                stopPlaybackAndService()
                return START_NOT_STICKY
            }
            ACTION_PLAY -> {
                AudioPlayerManager.play()
                syncAfterTransportAction(expectPlaying = true, expectTransitioning = true)
                return START_STICKY
            }
            ACTION_PAUSE -> {
                AudioPlayerManager.pause()
                syncAfterTransportAction(expectPlaying = false, expectTransitioning = false)
                return START_STICKY
            }
            ACTION_PREVIOUS -> {
                AudioPlayerManager.playPrevious()
                syncAfterTransportAction(expectPlaying = true, expectTransitioning = true)
                return START_STICKY
            }
            ACTION_NEXT -> {
                AudioPlayerManager.playNext()
                syncAfterTransportAction(expectPlaying = true, expectTransitioning = true)
                return START_STICKY
            }
            Intent.ACTION_MEDIA_BUTTON -> {
                getParcelableKeyEvent(intent)?.let { ev ->
                    if (ev.action == KeyEvent.ACTION_DOWN) {
                        handleMediaKeyCode(ev.keyCode)
                    }
                }
                return if (currentAudio != null || isPlaying || isTransitioning) START_STICKY else START_NOT_STICKY
            }
            ACTION_REFRESH_LANGUAGE -> {
                com.example.data.preferences.AppPreferences.init(this)
                lastMetadataKey = null
                createNotificationChannel()
                restoreActiveMediaControls()
                return if (currentAudio != null || isPlaying || isTransitioning) START_STICKY else START_NOT_STICKY
            }
            ACTION_SYNC_POSITION -> {
                val pos = intent.getLongExtra(EXTRA_POSITION, currentPositionMs).coerceAtLeast(0L)
                val dur = intent.getLongExtra(EXTRA_DURATION, durationMs).coerceAtLeast(0L)
                currentPositionMs = pos
                if (dur > 0L) durationMs = dur
                val activeAudio = currentAudio
                if (activeAudio != null) {
                    updateMediaSessionState(
                        audio = activeAudio,
                        playing = isPlaying,
                        pos = currentPositionMs,
                        duration = durationMs,
                        artwork = currentArtwork,
                        transitioning = isTransitioning,
                        forceMetadata = false
                    )
                }
                return if (currentAudio != null || isPlaying || isTransitioning) START_STICKY else START_NOT_STICKY
            }
            ACTION_UPDATE, null -> {
                val title = intent?.getStringExtra(EXTRA_TITLE)
                if (title != null) {
                    val audioId = intent.getLongExtra(EXTRA_AUDIO_ID, 0L)
                    val audioUri = intent.getStringExtra(EXTRA_AUDIO_URI).orEmpty()
                    val artist = AudioArtworkLoader.normalizeArtist(intent.getStringExtra(EXTRA_ARTIST))
                    val album = AudioArtworkLoader.normalizeAlbum(intent.getStringExtra(EXTRA_ALBUM))
                    val albumArtUri = intent.getStringExtra(EXTRA_ART_URI)
                    val dur = intent.getLongExtra(EXTRA_DURATION, durationMs).coerceAtLeast(0L)
                    val pos = intent.getLongExtra(EXTRA_POSITION, currentPositionMs).coerceAtLeast(0L)
                    val playing = intent.getBooleanExtra(EXTRA_IS_PLAYING, isPlaying)
                    val transitioning = intent.getBooleanExtra(EXTRA_IS_TRANSITIONING, false)

                    val audio = AudioItem(
                        id = audioId,
                        uri = audioUri,
                        title = title,
                        artist = artist,
                        album = album,
                        durationMs = dur,
                        sizeBytes = 0L,
                        dateAdded = 0L,
                        albumArtUri = albumArtUri
                    )

                    handleTrackOrStateUpdate(audio, playing, pos, dur, transitioning)
                } else if (action == null) {
                    val snapshot = AudioPlayerManager.getActivePlaybackSnapshot()
                    if (snapshot.audio != null) {
                        handleTrackOrStateUpdate(
                            audio = snapshot.audio,
                            playing = snapshot.isPlaying,
                            pos = snapshot.positionMs,
                            dur = snapshot.durationMs,
                            transitioning = snapshot.isTransitioning
                        )
                    } else if (currentAudio == null) {
                        stopPlaybackAndService()
                        return START_NOT_STICKY
                    }
                }
            }
        }

        return if (currentAudio != null || isPlaying || isTransitioning) START_STICKY else START_NOT_STICKY
    }

    internal fun handleTrackOrStateUpdate(
        audio: AudioItem,
        playing: Boolean,
        pos: Long,
        dur: Long,
        transitioning: Boolean = false
    ) {
        val newTrackKey = AudioArtworkLoader.cacheKeyFor(audio)
        val trackChanged = newTrackKey != currentTrackKey

        currentAudio = audio
        currentTrackKey = newTrackKey
        isPlaying = playing
        isTransitioning = transitioning
        currentPositionMs = pos.coerceAtLeast(0L)
        durationMs = dur.coerceAtLeast(0L)

        updateWakeLock(hold = playing || transitioning)

        if (trackChanged || currentArtwork == null || currentArtwork?.isRecycled == true) {
            val cached = AudioArtworkLoader.getCachedArtwork(audio)
            currentArtwork = cached ?: AudioArtworkLoader.getOrCreateDefaultArtwork()
            publishStateAndNotification(audio, isPlaying, currentPositionMs, durationMs, isTransitioning)

            if (cached == null) {
                loadArtworkAsync(audio, newTrackKey)
            }
        } else {
            publishStateAndNotification(audio, isPlaying, currentPositionMs, durationMs, isTransitioning)
        }
    }

    private fun loadArtworkAsync(audio: AudioItem, trackKey: String) {
        artworkLoadJob?.cancel()
        val requestGen = ++artworkRequestGeneration
        artworkLoadJob = serviceScope.launch {
            val loaded = AudioArtworkLoader.loadArtworkOrDefault(applicationContext, audio)
            if (requestGen != artworkRequestGeneration || currentTrackKey != trackKey) return@launch
            val activeAudio = currentAudio ?: return@launch
            currentArtwork = loaded
            val livePos = AudioPlayerManager.currentPositionMs.value
            val liveDur = if (AudioPlayerManager.durationMs.value > 0L) {
                AudioPlayerManager.durationMs.value
            } else {
                durationMs
            }
            updateMediaSessionState(activeAudio, isPlaying, livePos, liveDur, loaded, isTransitioning)
            updateDisplayedNotification(activeAudio, isPlaying, loaded, isTransitioning)
        }
    }

    private fun publishStateAndNotification(
        audio: AudioItem,
        playing: Boolean,
        pos: Long,
        dur: Long,
        transitioning: Boolean = false
    ) {
        val art = currentArtwork?.takeIf { !it.isRecycled } ?: AudioArtworkLoader.getOrCreateDefaultArtwork()
        initMediaSession()
        mediaSession?.isActive = true
        updateMediaSessionState(audio, playing, pos, dur, art, transitioning)
        val notification = buildMediaNotification(audio, playing, art, transitioning)
        val keepForeground = playing || transitioning

        if (keepForeground || !isForegroundActive) {
            val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            } else {
                0
            }
            val wasForeground = isForegroundActive
            try {
                ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, fgsType)
                isForegroundActive = true
                notificationPostCount++
            } catch (_: Exception) {
                notifyIfPermitted(notification)
            }
            // Only fall back to manager.notify when updating an already-active foreground service
            // wasn't needed; startForeground itself already posts the notification atomically.
            if (!wasForeground && !isForegroundActive) {
                notifyIfPermitted(notification)
            }
        } else {
            // Only detach foreground when genuinely paused by the user (never during track transitions
            // or transient audio focus interruptions), keeping the media card visible on lock screen.
            runCatching {
                ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_DETACH)
            }
            isForegroundActive = false
            notifyIfPermitted(notification)
        }
    }

    private fun updateDisplayedNotification(
        audio: AudioItem,
        playing: Boolean,
        artwork: Bitmap,
        transitioning: Boolean = false
    ) {
        val notification = buildMediaNotification(audio, playing, artwork, transitioning)
        notifyIfPermitted(notification)
    }

    private fun notifyIfPermitted(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        runCatching {
            manager.notify(NOTIFICATION_ID, notification)
            notificationPostCount++
        }
    }

    private fun resolveDisplayIcon(artwork: Bitmap): Bitmap {
        if (lastDisplayIconSource === artwork) {
            lastDisplayIcon?.takeIf { !it.isRecycled }?.let { return it }
        }
        val icon = if (artwork.width > DISPLAY_ICON_SIZE_PX || artwork.height > DISPLAY_ICON_SIZE_PX) {
            runCatching {
                Bitmap.createScaledBitmap(artwork, DISPLAY_ICON_SIZE_PX, DISPLAY_ICON_SIZE_PX, true)
            }.getOrDefault(artwork)
        } else {
            artwork
        }
        lastDisplayIconSource = artwork
        lastDisplayIcon = icon
        return icon
    }

    internal fun updateMediaSessionState(
        audio: AudioItem,
        playing: Boolean,
        pos: Long,
        duration: Long,
        artwork: Bitmap?,
        transitioning: Boolean = false,
        forceMetadata: Boolean = false
    ) {
        val session = mediaSession ?: return

        val state = when {
            playing -> PlaybackState.STATE_PLAYING
            transitioning -> PlaybackState.STATE_BUFFERING
            else -> PlaybackState.STATE_PAUSED
        }
        val speed = if (playing) 1.0f else 0.0f
        val safePos = pos.coerceAtLeast(0L)
        val strings = com.example.ui.language.getAppStrings(com.example.data.preferences.AppPreferences.language.value)
        val stopCustomAction = PlaybackState.CustomAction.Builder(
            ACTION_STOP,
            strings.stop,
            android.R.drawable.ic_menu_close_clear_cancel
        ).build()

        val playbackState = PlaybackState.Builder()
            .setActions(
                PlaybackState.ACTION_PLAY or
                    PlaybackState.ACTION_PAUSE or
                    PlaybackState.ACTION_PLAY_PAUSE or
                    PlaybackState.ACTION_SKIP_TO_NEXT or
                    PlaybackState.ACTION_SKIP_TO_PREVIOUS or
                    PlaybackState.ACTION_STOP or
                    PlaybackState.ACTION_SEEK_TO
            )
            .addCustomAction(stopCustomAction)
            .setState(state, safePos, speed, SystemClock.elapsedRealtime())
            .build()
        lastPlaybackState = playbackState
        session.setPlaybackState(playbackState)

        val artist = localizedArtist(audio.artist, strings)
        val album = AudioArtworkLoader.normalizeAlbum(audio.album)
        val safeDuration = duration.coerceAtLeast(0L)
        val artworkId = artwork?.takeIf { !it.isRecycled }?.let { System.identityHashCode(it) } ?: 0
        val metadataKey = "${audio.uri}|${audio.id}|${audio.title}|$artist|$album|$safeDuration|$artworkId"

        if (!forceMetadata && metadataKey == lastMetadataKey && lastMetadata != null) {
            return
        }

        val metadataBuilder = MediaMetadata.Builder()
            .putString(MediaMetadata.METADATA_KEY_MEDIA_ID, audio.uri.ifBlank { audio.id.toString() })
            .putString(MediaMetadata.METADATA_KEY_TITLE, audio.title)
            .putString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE, audio.title)
            .putString(MediaMetadata.METADATA_KEY_ARTIST, artist)
            .putString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE, artist)
            .putLong(MediaMetadata.METADATA_KEY_DURATION, safeDuration)

        if (album.isNotEmpty()) {
            metadataBuilder.putString(MediaMetadata.METADATA_KEY_ALBUM, album)
            metadataBuilder.putString(MediaMetadata.METADATA_KEY_DISPLAY_DESCRIPTION, album)
        }

        if (artwork != null && !artwork.isRecycled) {
            metadataBuilder.putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, artwork)
            metadataBuilder.putBitmap(MediaMetadata.METADATA_KEY_ART, artwork)
            metadataBuilder.putBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON, resolveDisplayIcon(artwork))
        }

        val builtMetadata = metadataBuilder.build()
        lastMetadata = builtMetadata
        lastMetadataKey = metadataKey
        metadataPushCount++
        session.setMetadata(builtMetadata)
    }

    private fun getOrCreateContentPendingIntent(): PendingIntent {
        cachedContentPendingIntent?.let { return it }
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            this,
            REQUEST_CONTENT,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        ).also { cachedContentPendingIntent = it }
    }

    private fun getOrCreateServicePendingIntent(requestCode: Int, actionName: String): PendingIntent {
        return PendingIntent.getService(
            this,
            requestCode,
            Intent(this, AudioPlaybackService::class.java).apply { action = actionName },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    internal fun buildMediaNotification(
        audio: AudioItem,
        playing: Boolean,
        artwork: Bitmap?,
        transitioning: Boolean = false
    ): Notification {
        val contentPendingIntent = getOrCreateContentPendingIntent()
        val prevPendingIntent = cachedPrevPendingIntent
            ?: getOrCreateServicePendingIntent(REQUEST_PREVIOUS, ACTION_PREVIOUS).also { cachedPrevPendingIntent = it }

        val showPauseAction = playing || transitioning
        val playPausePendingIntent = if (showPauseAction) {
            cachedPausePendingIntent
                ?: getOrCreateServicePendingIntent(REQUEST_PAUSE, ACTION_PAUSE).also { cachedPausePendingIntent = it }
        } else {
            cachedPlayPendingIntent
                ?: getOrCreateServicePendingIntent(REQUEST_PLAY_PAUSE, ACTION_PLAY).also { cachedPlayPendingIntent = it }
        }

        val nextPendingIntent = cachedNextPendingIntent
            ?: getOrCreateServicePendingIntent(REQUEST_NEXT, ACTION_NEXT).also { cachedNextPendingIntent = it }

        val stopPendingIntent = cachedStopPendingIntent
            ?: getOrCreateServicePendingIntent(REQUEST_STOP, ACTION_STOP).also { cachedStopPendingIntent = it }

        val dismissedPendingIntent = cachedDismissedPendingIntent
            ?: getOrCreateServicePendingIntent(REQUEST_DISMISSED, ACTION_NOTIFICATION_DISMISSED).also { cachedDismissedPendingIntent = it }

        val strings = com.example.ui.language.getAppStrings(com.example.data.preferences.AppPreferences.language.value)
        val artist = localizedArtist(audio.artist, strings)
        val album = AudioArtworkLoader.normalizeAlbum(audio.album)
        val playPauseIcon = if (showPauseAction) {
            android.R.drawable.ic_media_pause
        } else {
            android.R.drawable.ic_media_play
        }
        val playPauseTitle = if (showPauseAction) strings.pause else strings.play

        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }

        builder
            .setContentTitle(audio.title)
            .setContentText(artist)
            .setSmallIcon(R.drawable.ic_music_notification)
            .setContentIntent(contentPendingIntent)
            .setDeleteIntent(dismissedPendingIntent)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setCategory(Notification.CATEGORY_TRANSPORT)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setOngoing(showPauseAction)
            .setColor(NOTIFICATION_ACCENT_COLOR)

        if (album.isNotEmpty()) {
            builder.setSubText(album)
        }

        if (artwork != null && !artwork.isRecycled) {
            builder.setLargeIcon(artwork)
        }

        val sessionToken = mediaSession?.sessionToken
        if (sessionToken != null) {
            val mediaStyle = Notification.MediaStyle()
                .setMediaSession(sessionToken)
                .setShowActionsInCompactView(0, 1, 2)
            builder.setStyle(mediaStyle)
        }

        builder.addAction(
            Notification.Action.Builder(
                android.R.drawable.ic_media_previous,
                strings.previous,
                prevPendingIntent
            ).build()
        )
        builder.addAction(
            Notification.Action.Builder(
                playPauseIcon,
                playPauseTitle,
                playPausePendingIntent
            ).build()
        )
        builder.addAction(
            Notification.Action.Builder(
                android.R.drawable.ic_media_next,
                strings.next,
                nextPendingIntent
            ).build()
        )
        builder.addAction(
            Notification.Action.Builder(
                android.R.drawable.ic_menu_close_clear_cancel,
                strings.stop,
                stopPendingIntent
            ).build()
        )

        return builder.build()
    }

    private fun localizedArtist(
        rawArtist: String?,
        strings: com.example.ui.language.AppStrings
    ): String {
        val normalized = AudioArtworkLoader.normalizeArtist(rawArtist)
        return if (normalized == "Unknown Artist") strings.unknownArtist else normalized
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            com.example.data.preferences.AppPreferences.init(this)
            val strings = com.example.ui.language.getAppStrings(com.example.data.preferences.AppPreferences.language.value)
            val channel = NotificationChannel(
                CHANNEL_ID,
                strings.musicPlaybackChannelName,
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = strings.musicPlaybackChannelDesc
                setShowBadge(false)
                enableLights(false)
                enableVibration(false)
                setSound(null, null)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(channel)
        }
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        // Keep playing in the background when the user swipes Mix Video away while music plays or transitions.
        if (!isPlaying && !isTransitioning && !AudioPlayerManager.isPlaying.value) {
            AudioPlayerManager.stopFromService()
            stopPlaybackAndService()
        }
        super.onTaskRemoved(rootIntent)
    }

    private fun stopPlaybackAndService() {
        artworkLoadJob?.cancel()
        artworkLoadJob = null
        artworkRequestGeneration++
        currentAudio = null
        currentTrackKey = null
        isPlaying = false
        isTransitioning = false
        currentPositionMs = 0L
        durationMs = 0L
        isForegroundActive = false
        updateWakeLock(hold = false)

        runCatching {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        }
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        runCatching { manager.cancel(NOTIFICATION_ID) }
        mediaSession?.isActive = false
        stopSelf()
    }

    override fun onDestroy() {
        isServiceRunning = false
        isForegroundActive = false
        updateWakeLock(hold = false)
        wakeLock = null
        artworkLoadJob?.cancel()
        artworkLoadJob = null
        serviceScope.cancel()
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
        currentArtwork = null
        lastMetadataKey = null
        lastDisplayIconSource = null
        lastDisplayIcon = null
        cachedContentPendingIntent = null
        cachedPrevPendingIntent = null
        cachedPlayPendingIntent = null
        cachedPausePendingIntent = null
        cachedNextPendingIntent = null
        cachedStopPendingIntent = null
        cachedDismissedPendingIntent = null
        super.onDestroy()
    }

    companion object {
        const val CHANNEL_ID = "mix_video_audio_channel"
        const val NOTIFICATION_ID = 1001
        private const val NOTIFICATION_ACCENT_COLOR = 0xFF079CF5.toInt()
        private const val WAKE_LOCK_TIMEOUT_MS = 30L * 60L * 1000L

        private const val REQUEST_CONTENT = 100
        private const val REQUEST_PREVIOUS = 101
        private const val REQUEST_PLAY_PAUSE = 102
        private const val REQUEST_NEXT = 103
        private const val REQUEST_STOP = 104
        private const val REQUEST_MEDIA_BUTTON = 105
        private const val REQUEST_DISMISSED = 106
        private const val REQUEST_PAUSE = 107
        private const val DISPLAY_ICON_SIZE_PX = 128

        const val ACTION_UPDATE = "com.example.audio.ACTION_UPDATE"
        const val ACTION_SYNC_POSITION = "com.example.audio.ACTION_SYNC_POSITION"
        const val ACTION_PLAY = "com.example.audio.ACTION_PLAY"
        const val ACTION_PAUSE = "com.example.audio.ACTION_PAUSE"
        const val ACTION_PREVIOUS = "com.example.audio.ACTION_PREVIOUS"
        const val ACTION_NEXT = "com.example.audio.ACTION_NEXT"
        const val ACTION_STOP = "com.example.audio.ACTION_STOP"
        const val ACTION_NOTIFICATION_DISMISSED = "com.example.audio.ACTION_NOTIFICATION_DISMISSED"
        const val ACTION_REFRESH_LANGUAGE = "com.example.audio.ACTION_REFRESH_LANGUAGE"

        const val EXTRA_AUDIO_ID = "EXTRA_AUDIO_ID"
        const val EXTRA_AUDIO_URI = "EXTRA_AUDIO_URI"
        const val EXTRA_TITLE = "EXTRA_TITLE"
        const val EXTRA_ARTIST = "EXTRA_ARTIST"
        const val EXTRA_ALBUM = "EXTRA_ALBUM"
        const val EXTRA_ART_URI = "EXTRA_ART_URI"
        const val EXTRA_IS_PLAYING = "EXTRA_IS_PLAYING"
        const val EXTRA_IS_TRANSITIONING = "EXTRA_IS_TRANSITIONING"
        const val EXTRA_POSITION = "EXTRA_POSITION"
        const val EXTRA_DURATION = "EXTRA_DURATION"

        @Volatile
        var isServiceRunning: Boolean = false
            internal set

        fun startMediaService(
            context: Context,
            audio: AudioItem,
            isPlaying: Boolean,
            positionMs: Long,
            durationMs: Long,
            isTransitioning: Boolean = false
        ) {
            val intent = buildUpdateIntent(context, audio, isPlaying, positionMs, durationMs, isTransitioning)
            val shouldStartForeground = !isServiceRunning && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && (isPlaying || isTransitioning)
            try {
                if (shouldStartForeground) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            } catch (_: Exception) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    runCatching { context.startForegroundService(intent) }
                }
            }
        }

        fun refreshLanguage(context: Context) {
            val intent = Intent(context, AudioPlaybackService::class.java).apply {
                action = ACTION_REFRESH_LANGUAGE
            }
            runCatching { context.startService(intent) }
        }

        fun updateMediaPlayback(
            context: Context,
            audio: AudioItem,
            isPlaying: Boolean,
            positionMs: Long,
            durationMs: Long,
            isTransitioning: Boolean = false
        ) {
            startMediaService(context, audio, isPlaying, positionMs, durationMs, isTransitioning)
        }

        fun syncPlaybackPosition(
            context: Context,
            positionMs: Long,
            durationMs: Long
        ) {
            if (!isServiceRunning) return
            val intent = Intent(context, AudioPlaybackService::class.java).apply {
                action = ACTION_SYNC_POSITION
                putExtra(EXTRA_POSITION, positionMs.coerceAtLeast(0L))
                putExtra(EXTRA_DURATION, durationMs.coerceAtLeast(0L))
            }
            runCatching { context.startService(intent) }
        }

        fun stopMediaService(context: Context) {
            if (!isServiceRunning) {
                val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                runCatching { manager.cancel(NOTIFICATION_ID) }
                return
            }
            val intent = Intent(context, AudioPlaybackService::class.java).apply {
                action = ACTION_STOP
            }
            runCatching { context.startService(intent) }
        }

        internal fun buildUpdateIntent(
            context: Context,
            audio: AudioItem,
            isPlaying: Boolean,
            positionMs: Long,
            durationMs: Long,
            isTransitioning: Boolean = false
        ): Intent {
            return Intent(context, AudioPlaybackService::class.java).apply {
                action = ACTION_UPDATE
                putExtra(EXTRA_AUDIO_ID, audio.id)
                putExtra(EXTRA_AUDIO_URI, audio.uri)
                putExtra(EXTRA_TITLE, audio.title)
                putExtra(EXTRA_ARTIST, audio.artist)
                putExtra(EXTRA_ALBUM, audio.album)
                putExtra(EXTRA_ART_URI, audio.albumArtUri)
                putExtra(EXTRA_IS_PLAYING, isPlaying)
                putExtra(EXTRA_IS_TRANSITIONING, isTransitioning)
                putExtra(EXTRA_POSITION, positionMs.coerceAtLeast(0L))
                putExtra(EXTRA_DURATION, durationMs.coerceAtLeast(0L))
            }
        }
    }
}
