package com.example.audio

import android.content.Context
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.example.data.model.AudioItem
import com.example.playback.DecoderFallbackAction
import com.example.playback.DecoderFallbackController
import com.example.playback.DecoderPlaybackMode
import com.example.playback.MediaCodecCapabilityInspector
import com.example.playback.MixVideoPlayerEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class ActivePlaybackSnapshot(
    val audio: AudioItem?,
    val isPlaying: Boolean,
    val isTransitioning: Boolean,
    val positionMs: Long,
    val durationMs: Long
)

object AudioPlayerManager {
    private const val PROGRESS_SYNC_INTERVAL_MS = 15_000L

    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private val eqDispatcher = Dispatchers.IO.limitedParallelism(1)
    private var tickerJob: Job? = null

    private var appContext: Context? = null
    private var exoPlayerInstance: ExoPlayer? = null
    private var activePlayerListener: Player.Listener? = null
    private var loadedQueueRef: List<AudioItem>? = null
    private var loadedQueueUris: List<String> = emptyList()
    private var consecutiveErrors: Int = 0
    private var isTransitioning: Boolean = false
    private var isSuppressedByFocus: Boolean = false

    private var lastSyncedTrackUri: String? = null
    private var lastSyncedPlaying: Boolean? = null
    private var lastSyncedTransitioning: Boolean? = null
    private var lastSyncedDurationMs: Long = -1L
    private var lastSyncedPositionMs: Long = -1L
    private var lastPositionSyncElapsedMs: Long = 0L

    private val _currentAudio = MutableStateFlow<AudioItem?>(null)
    val currentAudio: StateFlow<AudioItem?> = _currentAudio.asStateFlow()

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _currentPositionMs = MutableStateFlow(0L)
    val currentPositionMs: StateFlow<Long> = _currentPositionMs.asStateFlow()

    private val _durationMs = MutableStateFlow(0L)
    val durationMs: StateFlow<Long> = _durationMs.asStateFlow()

    private val _playlist = MutableStateFlow<List<AudioItem>>(emptyList())
    val playlist: StateFlow<List<AudioItem>> = _playlist.asStateFlow()

    private val _isShuffle = MutableStateFlow(false)
    val isShuffle: StateFlow<Boolean> = _isShuffle.asStateFlow()

    private val _isRepeat = MutableStateFlow(false)
    val isRepeat: StateFlow<Boolean> = _isRepeat.asStateFlow()

    private val _lastPlaybackError = MutableStateFlow<String?>(null)
    val lastPlaybackError: StateFlow<String?> = _lastPlaybackError.asStateFlow()

    private val _activeDecoderMode = MutableStateFlow(DecoderPlaybackMode.HARDWARE_PREFERRED)
    val activeDecoderMode: StateFlow<DecoderPlaybackMode> = _activeDecoderMode.asStateFlow()

    private val fallbackController = DecoderFallbackController()
    private var equalizerObserverStarted = false

    fun clearPlaybackError() {
        _lastPlaybackError.value = null
    }

    val activeAudioSessionId: Int?
        get() = exoPlayerInstance?.audioSessionId?.takeIf { it != C.AUDIO_SESSION_ID_UNSET && it > 0 }

    fun getActivePlaybackSnapshot(): ActivePlaybackSnapshot {
        val player = exoPlayerInstance
        val pos = player?.currentPosition?.coerceAtLeast(0L) ?: _currentPositionMs.value
        val dur = if (player != null) resolveSafeDuration(player.duration) else _durationMs.value
        return ActivePlaybackSnapshot(
            audio = _currentAudio.value,
            isPlaying = player?.isPlaying ?: _isPlaying.value,
            isTransitioning = isTransitioning || isSuppressedByFocus,
            positionMs = pos,
            durationMs = dur
        )
    }

    fun init(context: Context) {
        val ctx = context.applicationContext
        if (appContext == null) {
            appContext = ctx
        }
        // Defer ExoPlayer instantiation until playback starts to avoid blocking the main thread on startup.
        if (!equalizerObserverStarted) {
            equalizerObserverStarted = true
            scope.launch {
                com.example.data.preferences.AppPreferences.equalizerPreset.collect { preset ->
                    activeAudioSessionId?.let { sid ->
                        launch(eqDispatcher) {
                            EqualizerManager.attachAudioSession(sid, preset)
                        }
                    }
                }
            }
        }
    }

    fun getOrCreatePlayer(context: Context): ExoPlayer {
        if (exoPlayerInstance == null) {
            val ctx = context.applicationContext
            appContext = ctx
            exoPlayerInstance = buildConfiguredAudioPlayer(
                ctx = ctx,
                mode = fallbackController.currentMode,
                excludedDecoderNames = fallbackController.excludedDecoderNames
            )
        }
        return exoPlayerInstance!!
    }

    private fun releasePlayerInstance(player: ExoPlayer?) {
        if (player == null) return
        activePlayerListener?.let { listener ->
            runCatching { player.removeListener(listener) }
        }
        activePlayerListener = null
        loadedQueueUris = emptyList()
        runCatching {
            player.playWhenReady = false
            player.stop()
            player.clearMediaItems()
            player.release()
        }
    }

    private fun resolveRepeatMode(): Int {
        return if (_isRepeat.value) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_ALL
    }

    private fun findTrackByMediaItem(mediaItem: MediaItem?): AudioItem? {
        val key = mediaItem?.mediaId?.takeIf { it.isNotBlank() }
            ?: mediaItem?.localConfiguration?.uri?.toString()
            ?: return null
        return _playlist.value.firstOrNull { it.uri == key }
            ?: _currentAudio.value?.takeIf { it.uri == key }
    }

    private fun buildConfiguredAudioPlayer(
        ctx: Context,
        mode: DecoderPlaybackMode,
        excludedDecoderNames: Set<String>
    ): ExoPlayer {
        _activeDecoderMode.value = mode
        val player = MixVideoPlayerEngine.buildAudioPlayer(
            context = ctx,
            mode = mode,
            excludedDecoderNames = excludedDecoderNames
        )
        player.playWhenReady = false
        player.repeatMode = resolveRepeatMode()
        player.shuffleModeEnabled = _isShuffle.value

        val listener = object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                if (exoPlayerInstance !== player) return
                val nextTrack = findTrackByMediaItem(mediaItem) ?: return
                val trackChanged = nextTrack.uri != _currentAudio.value?.uri
                if (trackChanged || reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO || reason == Player.MEDIA_ITEM_TRANSITION_REASON_SEEK) {
                    _currentAudio.value = nextTrack
                    _currentPositionMs.value = 0L
                    _durationMs.value = nextTrack.durationMs.coerceAtLeast(0L)
                    _lastPlaybackError.value = null
                    isTransitioning = player.playWhenReady
                    fallbackController.reset()
                    syncServiceIfChanged(
                        force = true,
                        isPlaying = player.isPlaying,
                        positionMs = 0L,
                        durationMs = resolveSafeDuration(player.duration).takeIf { it > 0L }
                            ?: nextTrack.durationMs.coerceAtLeast(0L),
                        isTransitioning = isTransitioning,
                        overrideTrack = nextTrack
                    )
                }
            }

            override fun onIsPlayingChanged(playing: Boolean) {
                if (exoPlayerInstance !== player) return
                _isPlaying.value = playing
                val pos = player.currentPosition.coerceAtLeast(0L)
                val dur = resolveSafeDuration(player.duration)
                _currentPositionMs.value = pos
                if (dur > 0L) _durationMs.value = dur

                if (playing) {
                    isTransitioning = false
                    isSuppressedByFocus = false
                    consecutiveErrors = 0
                    _lastPlaybackError.value = null
                    fallbackController.recordSuccessfulStart()
                    startTicker()
                } else {
                    stopTicker()
                    isTransitioning = player.playWhenReady &&
                        (player.playbackState == Player.STATE_BUFFERING || isSuppressedByFocus)
                }

                syncServiceIfChanged(
                    force = false,
                    isPlaying = playing,
                    positionMs = pos,
                    durationMs = dur,
                    isTransitioning = isTransitioning
                )
            }

            override fun onPlayerError(error: PlaybackException) {
                if (exoPlayerInstance !== player) return
                val track = _currentAudio.value ?: return
                val savedPos = player.currentPosition.coerceAtLeast(0L)
                val errCtx = MixVideoPlayerEngine.extractErrorDetails(error)
                val caps = MediaCodecCapabilityInspector.probeMimeCapability(errCtx.failingMime)
                val action = fallbackController.evaluateFailure(
                    errorCode = errCtx.errorCode,
                    errorCodeName = errCtx.errorCodeName,
                    failingMime = errCtx.failingMime,
                    isVideoTrack = false,
                    isAudioTrack = true,
                    failedDecoderName = errCtx.failedDecoderName,
                    fileNameOrUri = track.title.ifBlank { track.uri },
                    hasSoftwareDecoderForMime = caps.hasSoftwareDecoder,
                    hasAlternateDecoderForMime = (caps.hardwareDecoders.size + caps.softwareDecoders.size) > 1,
                    isVideoOnlyAllowed = false,
                    rawMessage = errCtx.rawMessage
                )
                when (action) {
                    is DecoderFallbackAction.RetryWithMode -> {
                        isTransitioning = true
                        retryCurrentTrackWithFallback(
                            ctx = ctx,
                            track = track,
                            resumePositionMs = savedPos,
                            mode = action.nextMode
                        )
                    }
                    is DecoderFallbackAction.ShowFailure -> {
                        val queueSize = _playlist.value.size
                        if (shouldSkipUnplayableTrack(queueSize, consecutiveErrors)) {
                            consecutiveErrors++
                            fallbackController.reset()
                            isTransitioning = true
                            _lastPlaybackError.value = "${action.diagnosis.title}: skipped ${track.title}"
                            if (player.mediaItemCount > 1) {
                                player.seekToNextMediaItem()
                                player.prepare()
                                player.playWhenReady = true
                                player.play()
                            } else {
                                selectNextTrack(_playlist.value, track, _isShuffle.value)?.let { next ->
                                    playAudio(next)
                                }
                            }
                        } else {
                            isTransitioning = false
                            _isPlaying.value = false
                            _lastPlaybackError.value = "${action.diagnosis.title}: ${action.diagnosis.reason}"
                            syncServiceIfChanged(
                                force = true,
                                isPlaying = false,
                                positionMs = savedPos,
                                durationMs = resolveSafeDuration(player.duration),
                                isTransitioning = false,
                                overrideTrack = track
                            )
                        }
                    }
                }
            }

            override fun onPlaybackSuppressionReasonChanged(playbackSuppressionReason: Int) {
                if (exoPlayerInstance !== player) return
                val track = _currentAudio.value ?: return
                if (playbackSuppressionReason != Player.PLAYBACK_SUPPRESSION_REASON_NONE) {
                    // Keep the foreground service and lock screen card alive during transient
                    // interruptions (incoming calls, notification chimes, voice notes).
                    isSuppressedByFocus = true
                    isTransitioning = player.playWhenReady
                    _isPlaying.value = false
                    syncServiceIfChanged(
                        force = true,
                        isPlaying = false,
                        positionMs = player.currentPosition.coerceAtLeast(0L),
                        durationMs = resolveSafeDuration(player.duration),
                        isTransitioning = isTransitioning,
                        overrideTrack = track
                    )
                } else {
                    isSuppressedByFocus = false
                    val playingNow = player.isPlaying
                    isTransitioning = player.playWhenReady && !playingNow && player.playbackState == Player.STATE_BUFFERING
                    _isPlaying.value = playingNow
                    syncServiceIfChanged(
                        force = true,
                        isPlaying = playingNow,
                        positionMs = player.currentPosition.coerceAtLeast(0L),
                        durationMs = resolveSafeDuration(player.duration),
                        isTransitioning = isTransitioning,
                        overrideTrack = track
                    )
                }
            }

            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                if (exoPlayerInstance !== player) return
                if (audioSessionId != C.AUDIO_SESSION_ID_UNSET && audioSessionId > 0) {
                    val preset = com.example.data.preferences.AppPreferences.equalizerPreset.value
                    scope.launch(eqDispatcher) {
                        EqualizerManager.attachAudioSession(audioSessionId, preset)
                    }
                }
            }

            override fun onMediaMetadataChanged(mediaMetadata: MediaMetadata) {
                if (exoPlayerInstance !== player) return
                val current = _currentAudio.value ?: return
                val embeddedArtist = mediaMetadata.artist?.toString()?.trim().orEmpty()
                val embeddedAlbum = mediaMetadata.albumTitle?.toString()?.trim().orEmpty()
                var updated = current
                if (AudioArtworkLoader.normalizeArtist(current.artist) == "Unknown Artist" &&
                    embeddedArtist.isNotEmpty()
                ) {
                    updated = updated.copy(artist = embeddedArtist)
                }
                if (AudioArtworkLoader.normalizeAlbum(current.album).isEmpty() &&
                    embeddedAlbum.isNotEmpty()
                ) {
                    updated = updated.copy(album = embeddedAlbum)
                }
                if (updated != current) {
                    _currentAudio.value = updated
                    syncServiceIfChanged(
                        force = true,
                        isPlaying = player.isPlaying,
                        positionMs = player.currentPosition.coerceAtLeast(0L),
                        durationMs = resolveSafeDuration(player.duration),
                        isTransitioning = isTransitioning,
                        overrideTrack = updated
                    )
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (exoPlayerInstance !== player) return
                when (playbackState) {
                    Player.STATE_BUFFERING -> {
                        if (player.playWhenReady) {
                            isTransitioning = true
                            syncServiceIfChanged(
                                force = false,
                                isPlaying = player.isPlaying,
                                positionMs = player.currentPosition.coerceAtLeast(0L),
                                durationMs = resolveSafeDuration(player.duration),
                                isTransitioning = true
                            )
                        }
                    }
                    Player.STATE_READY -> {
                        isTransitioning = false
                        _lastPlaybackError.value = null
                        val resolvedDur = resolveSafeDuration(player.duration)
                        _durationMs.value = resolvedDur
                        val sessionId = player.audioSessionId
                        if (sessionId != C.AUDIO_SESSION_ID_UNSET && sessionId > 0) {
                            val preset = com.example.data.preferences.AppPreferences.equalizerPreset.value
                            scope.launch(eqDispatcher) {
                                EqualizerManager.attachAudioSession(sessionId, preset)
                            }
                        }
                        if (resolvedDur > 0L && kotlin.math.abs(resolvedDur - lastSyncedDurationMs) > 500L) {
                            syncServiceIfChanged(
                                force = true,
                                isPlaying = player.isPlaying,
                                positionMs = player.currentPosition.coerceAtLeast(0L),
                                durationMs = resolvedDur,
                                isTransitioning = false
                            )
                        }
                    }
                    Player.STATE_ENDED -> {
                        // Safety fallback in case a single-item queue or OEM quirk ends playback
                        if (_currentAudio.value != null) {
                            isTransitioning = true
                            if (_isRepeat.value) {
                                player.seekTo(0L)
                                player.playWhenReady = true
                                player.play()
                            } else {
                                playNext()
                            }
                        }
                    }
                    else -> {}
                }
            }
        }

        activePlayerListener = listener
        player.addListener(listener)
        return player
    }

    internal fun shouldSkipUnplayableTrack(queueSize: Int, consecutiveErrorCount: Int): Boolean {
        return queueSize > 1 && consecutiveErrorCount < (queueSize - 1)
    }

    private fun retryCurrentTrackWithFallback(
        ctx: Context,
        track: AudioItem,
        resumePositionMs: Long,
        mode: DecoderPlaybackMode
    ) {
        val oldPlayer = exoPlayerInstance
        exoPlayerInstance = null
        releasePlayerInstance(oldPlayer)

        val newPlayer = buildConfiguredAudioPlayer(
            ctx = ctx,
            mode = mode,
            excludedDecoderNames = fallbackController.excludedDecoderNames
        )
        exoPlayerInstance = newPlayer

        val activeQueue = _playlist.value.ifEmpty { listOf(track) }
        val startIdx = activeQueue.indexOfFirst { it.uri == track.uri }.coerceAtLeast(0)
        val mediaItems = activeQueue.map { MixVideoPlayerEngine.createMediaItem(it.uri, it.title) }
        loadedQueueRef = activeQueue
        loadedQueueUris = activeQueue.map { it.uri }

        newPlayer.setMediaItems(mediaItems, startIdx, resumePositionMs.coerceAtLeast(0L))
        newPlayer.prepare()
        newPlayer.playWhenReady = true
        newPlayer.play()
    }

    private fun resolveSafeDuration(playerDuration: Long): Long {
        return when {
            playerDuration != C.TIME_UNSET && playerDuration > 0L -> playerDuration
            else -> _currentAudio.value?.durationMs?.coerceAtLeast(0L) ?: 0L
        }
    }

    private fun syncServiceIfChanged(
        force: Boolean,
        isPlaying: Boolean,
        positionMs: Long,
        durationMs: Long,
        isTransitioning: Boolean = false,
        overrideTrack: AudioItem? = null
    ) {
        val ctx = appContext ?: return
        val track = overrideTrack ?: _currentAudio.value ?: return
        val trackChanged = track.uri != lastSyncedTrackUri
        val playingChanged = isPlaying != lastSyncedPlaying
        val transitioningChanged = isTransitioning != lastSyncedTransitioning
        val durChanged = kotlin.math.abs(durationMs - lastSyncedDurationMs) > 500L

        if (!force && !trackChanged && !playingChanged && !transitioningChanged && !durChanged) {
            return
        }

        lastSyncedTrackUri = track.uri
        lastSyncedPlaying = isPlaying
        lastSyncedTransitioning = isTransitioning
        lastSyncedDurationMs = durationMs
        lastSyncedPositionMs = positionMs.coerceAtLeast(0L)
        lastPositionSyncElapsedMs = android.os.SystemClock.elapsedRealtime()

        AudioPlaybackService.updateMediaPlayback(
            context = ctx,
            audio = track,
            isPlaying = isPlaying,
            positionMs = lastSyncedPositionMs,
            durationMs = durationMs.coerceAtLeast(0L),
            isTransitioning = isTransitioning
        )
    }

    private fun startTicker() {
        stopTicker()
        tickerJob = scope.launch {
            while (isActive) {
                exoPlayerInstance?.let { player ->
                    if (player.isPlaying) {
                        val pos = player.currentPosition.coerceAtLeast(0L)
                        if (_currentPositionMs.value != pos) {
                            _currentPositionMs.value = pos
                        }
                        val dur = resolveSafeDuration(player.duration)
                        if (dur > 0L && _durationMs.value != dur) _durationMs.value = dur

                        val now = android.os.SystemClock.elapsedRealtime()
                        if (now - lastPositionSyncElapsedMs >= PROGRESS_SYNC_INTERVAL_MS &&
                            kotlin.math.abs(pos - lastSyncedPositionMs) >= 10_000L
                        ) {
                            lastSyncedPositionMs = pos
                            lastPositionSyncElapsedMs = now
                            appContext?.let { ctx ->
                                AudioPlaybackService.syncPlaybackPosition(ctx, pos, dur)
                            }
                        }
                    }
                }
                delay(500L)
            }
        }
    }

    private fun stopTicker() {
        tickerJob?.cancel()
        tickerJob = null
    }

    fun setPlaylist(list: List<AudioItem>) {
        _playlist.value = list
    }

    /**
     * Refreshes queue and current-track metadata after a MediaStore rescan without
     * pausing, seeking, stopping, or interrupting active playback or notifications.
     */
    fun syncLibraryWithoutInterruptingPlayback(latestLibrary: List<AudioItem>) {
        if (latestLibrary.isEmpty() && _currentAudio.value != null) {
            return
        }
        val latestByUri = latestLibrary.associateBy { it.uri }
        val current = _currentAudio.value

        if (_playlist.value.isEmpty()) {
            if (latestLibrary.isNotEmpty()) {
                _playlist.value = latestLibrary
            }
        } else {
            val updatedQueue = _playlist.value.mapNotNull { existing ->
                latestByUri[existing.uri] ?: existing.takeIf { current?.uri == it.uri }
            }
            if (updatedQueue != _playlist.value) {
                _playlist.value = updatedQueue
            }
        }

        if (current != null) {
            val updatedCurrent = latestByUri[current.uri]
            if (updatedCurrent != null && updatedCurrent != current) {
                _currentAudio.value = updatedCurrent
                val player = exoPlayerInstance
                val activePlaying = player?.isPlaying ?: _isPlaying.value
                val activePos = player?.currentPosition?.coerceAtLeast(0L) ?: _currentPositionMs.value
                val activeDur = if (player != null) {
                    resolveSafeDuration(player.duration)
                } else {
                    updatedCurrent.durationMs.coerceAtLeast(0L)
                }
                if (activeDur > 0L) {
                    _durationMs.value = activeDur
                }
                syncServiceIfChanged(
                    force = true,
                    isPlaying = activePlaying,
                    positionMs = activePos,
                    durationMs = activeDur,
                    isTransitioning = isTransitioning,
                    overrideTrack = updatedCurrent
                )
            }
        }
    }

    fun notifyTrackRenamed(
        oldUri: String,
        newUri: String,
        newTitle: String,
        newDisplayName: String,
        newPath: String? = null
    ) {
        val currentQueue = _playlist.value
        if (currentQueue.isNotEmpty()) {
            val updatedQueue = currentQueue.map { item ->
                if (item.uri == oldUri) {
                    item.copy(
                        uri = newUri,
                        title = newTitle,
                        displayName = newDisplayName.ifBlank { item.displayName },
                        path = newPath?.takeIf { it.isNotBlank() } ?: item.path
                    )
                } else {
                    item
                }
            }
            if (updatedQueue != currentQueue) {
                _playlist.value = updatedQueue
            }
        }

        val current = _currentAudio.value
        if (current != null && current.uri == oldUri) {
            val updatedCurrent = current.copy(
                uri = newUri,
                title = newTitle,
                displayName = newDisplayName.ifBlank { current.displayName },
                path = newPath?.takeIf { it.isNotBlank() } ?: current.path
            )
            _currentAudio.value = updatedCurrent
            val player = exoPlayerInstance
            val activePlaying = player?.isPlaying ?: _isPlaying.value
            val activePos = player?.currentPosition?.coerceAtLeast(0L) ?: _currentPositionMs.value
            val activeDur = if (player != null) {
                resolveSafeDuration(player.duration)
            } else {
                updatedCurrent.durationMs.coerceAtLeast(0L)
            }
            syncServiceIfChanged(
                force = true,
                isPlaying = activePlaying,
                positionMs = activePos,
                durationMs = activeDur,
                isTransitioning = isTransitioning,
                overrideTrack = updatedCurrent
            )
        }
    }

    fun playAudio(audio: AudioItem, playlist: List<AudioItem> = emptyList()) {
        val ctx = appContext ?: return
        val needsResetToHw = fallbackController.currentMode != DecoderPlaybackMode.HARDWARE_PREFERRED
        fallbackController.reset()
        consecutiveErrors = 0
        isSuppressedByFocus = false
        isTransitioning = true
        _lastPlaybackError.value = null

        if (needsResetToHw && exoPlayerInstance != null) {
            val oldPlayer = exoPlayerInstance
            exoPlayerInstance = null
            releasePlayerInstance(oldPlayer)
        }

        val player = getOrCreatePlayer(ctx)
        val effectiveQueue = when {
            playlist.isNotEmpty() -> {
                if (playlist.any { it.uri == audio.uri }) playlist else listOf(audio) + playlist
            }
            _playlist.value.any { it.uri == audio.uri } -> _playlist.value
            else -> listOf(audio)
        }
        _playlist.value = effectiveQueue

        val startIndex = effectiveQueue.indexOfFirst { it.uri == audio.uri }.coerceAtLeast(0)

        _currentAudio.value = audio
        _currentPositionMs.value = 0L
        _durationMs.value = audio.durationMs.coerceAtLeast(0L)

        player.repeatMode = resolveRepeatMode()
        player.shuffleModeEnabled = _isShuffle.value

        val sameQueueFastPath = loadedQueueRef === effectiveQueue && player.mediaItemCount == effectiveQueue.size
        val queueUris = if (sameQueueFastPath) loadedQueueUris else effectiveQueue.map { it.uri }

        if (sameQueueFastPath || (player.mediaItemCount == queueUris.size && loadedQueueUris == queueUris)) {
            // Fast path: seek directly inside the already-loaded ExoPlayer queue without tearing down buffers.
            player.seekToDefaultPosition(startIndex)
            if (player.playbackState == Player.STATE_IDLE) {
                player.prepare()
            }
        } else {
            // Load full playlist queue so ExoPlayer advances gaplessly on its playback thread
            // without ever hitting STATE_ENDED or dropping the foreground service between tracks.
            val mediaItems = effectiveQueue.map { MixVideoPlayerEngine.createMediaItem(it.uri, it.title) }
            loadedQueueRef = effectiveQueue
            loadedQueueUris = queueUris
            player.setMediaItems(mediaItems, startIndex, 0L)
            player.prepare()
        }
        player.playWhenReady = true
        player.play()

        syncServiceIfChanged(
            force = true,
            isPlaying = player.isPlaying,
            positionMs = 0L,
            durationMs = audio.durationMs.coerceAtLeast(0L),
            isTransitioning = true,
            overrideTrack = audio
        )
    }

    fun play() {
        val ctx = appContext
        val player = exoPlayerInstance
        if (player != null && _currentAudio.value != null) {
            isSuppressedByFocus = false
            isTransitioning = true
            if (player.playbackState == Player.STATE_IDLE) {
                player.prepare()
            }
            if (player.playbackState == Player.STATE_ENDED) {
                player.seekTo(0L)
            }
            player.playWhenReady = true
            player.play()
        } else if (ctx != null) {
            _playlist.value.firstOrNull()?.let { playAudio(it) }
        }
    }

    fun pause() {
        exoPlayerInstance?.let { player ->
            isTransitioning = false
            isSuppressedByFocus = false
            player.playWhenReady = false
            if (player.isPlaying) {
                player.pause()
            } else {
                _isPlaying.value = false
                syncServiceIfChanged(
                    force = true,
                    isPlaying = false,
                    positionMs = player.currentPosition.coerceAtLeast(0L),
                    durationMs = resolveSafeDuration(player.duration),
                    isTransitioning = false
                )
            }
        }
    }

    fun togglePlayPause() {
        val player = exoPlayerInstance
        if (player != null && player.isPlaying) {
            pause()
        } else {
            play()
        }
    }

    fun seekTo(positionMs: Long) {
        exoPlayerInstance?.let { player ->
            val dur = resolveSafeDuration(player.duration)
            val target = if (dur > 0L) positionMs.coerceIn(0L, dur) else positionMs.coerceAtLeast(0L)
            player.seekTo(target)
            _currentPositionMs.value = target
            syncServiceIfChanged(
                force = true,
                isPlaying = player.isPlaying,
                positionMs = target,
                durationMs = dur,
                isTransitioning = isTransitioning
            )
        }
    }

    fun selectNextTrack(
        playlist: List<AudioItem>,
        current: AudioItem,
        shuffle: Boolean
    ): AudioItem? {
        if (playlist.isEmpty()) return null
        if (playlist.size == 1) return playlist.first()
        val currentIndex = playlist.indexOfFirst { it.uri == current.uri }
        return if (shuffle) {
            val candidates = playlist.filterNot { it.uri == current.uri }
            candidates.randomOrNull() ?: playlist.first()
        } else if (currentIndex >= 0 && currentIndex < playlist.size - 1) {
            playlist[currentIndex + 1]
        } else {
            playlist.first()
        }
    }

    fun selectPreviousTrack(
        playlist: List<AudioItem>,
        current: AudioItem
    ): AudioItem? {
        if (playlist.isEmpty()) return null
        val currentIndex = playlist.indexOfFirst { it.uri == current.uri }
        return if (currentIndex > 0) {
            playlist[currentIndex - 1]
        } else {
            playlist.last()
        }
    }

    fun playNext() {
        val current = _currentAudio.value ?: return
        val player = exoPlayerInstance
        consecutiveErrors = 0
        if (player != null && player.mediaItemCount > 1) {
            isTransitioning = true
            player.seekToNextMediaItem()
            if (player.playbackState == Player.STATE_IDLE) {
                player.prepare()
            }
            player.playWhenReady = true
            player.play()
            return
        }
        val nextAudio = selectNextTrack(_playlist.value, current, _isShuffle.value) ?: return
        playAudio(nextAudio)
    }

    fun playPrevious() {
        val current = _currentAudio.value ?: return
        val player = exoPlayerInstance
        consecutiveErrors = 0
        if (player != null && player.mediaItemCount > 1) {
            isTransitioning = true
            player.seekToPreviousMediaItem()
            if (player.playbackState == Player.STATE_IDLE) {
                player.prepare()
            }
            player.playWhenReady = true
            player.play()
            return
        }
        val prevAudio = selectPreviousTrack(_playlist.value, current) ?: return
        playAudio(prevAudio)
    }

    fun toggleShuffle() {
        _isShuffle.value = !_isShuffle.value
        exoPlayerInstance?.shuffleModeEnabled = _isShuffle.value
    }

    fun toggleRepeat() {
        _isRepeat.value = !_isRepeat.value
        exoPlayerInstance?.repeatMode = resolveRepeatMode()
    }

    private fun stopPlaybackAndReleaseInternal() {
        stopTicker()
        isTransitioning = false
        isSuppressedByFocus = false
        consecutiveErrors = 0
        // Clear state BEFORE stopping/releasing ExoPlayer so listener callbacks never restart the service.
        _currentAudio.value = null
        _isPlaying.value = false
        _currentPositionMs.value = 0L
        _durationMs.value = 0L
        lastSyncedTrackUri = null
        lastSyncedPlaying = null
        lastSyncedTransitioning = null
        lastSyncedDurationMs = -1L
        lastSyncedPositionMs = -1L
        lastPositionSyncElapsedMs = 0L

        val player = exoPlayerInstance
        exoPlayerInstance = null
        releasePlayerInstance(player)
    }

    fun stop() {
        stopPlaybackAndReleaseInternal()
        appContext?.let { ctx ->
            AudioPlaybackService.stopMediaService(ctx)
        }
    }

    fun stopFromService() {
        stopPlaybackAndReleaseInternal()
    }

    fun release() {
        stopPlaybackAndReleaseInternal()
    }
}
