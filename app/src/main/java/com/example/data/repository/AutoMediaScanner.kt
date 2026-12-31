package com.example.data.repository

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import com.example.data.model.AudioItem
import com.example.data.model.VideoItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Battery-efficient, lifecycle-aware automatic media scanner backed by MediaStore
 * ContentObservers on a dedicated background HandlerThread.
 *
 * Features:
 * - Real-time detection of newly downloaded, copied, transferred, updated, or deleted media.
 * - Debounced event coalescing (avoids scan storms during large downloads or batch copies).
 * - Single-flight scan guards (prevents duplicate concurrent scanning jobs).
 * - Permission-safe & scoped-storage compliant (never scans inaccessible locations).
 * - Automatic foreground/reopen incremental sync with zero main-thread blocking.
 */
object AutoMediaScanner {

    private const val DEBOUNCE_MS = 750L

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val observerLock = Any()

    private var observerThread: HandlerThread? = null
    private var observerHandler: Handler? = null
    private var videoObserver: ContentObserver? = null
    private var audioObserver: ContentObserver? = null
    private var isVideoObserverRegistered = false
    private var isAudioObserverRegistered = false
    private var appContext: Context? = null
    private var isActive = false

    private var videoDebounceJob: Job? = null
    private var audioDebounceJob: Job? = null

    private val videoScanMutex = Mutex()
    private val audioScanMutex = Mutex()
    private val videoRescanQueued = AtomicBoolean(false)
    private val audioRescanQueued = AtomicBoolean(false)

    private val _videos = MutableStateFlow<List<VideoItem>?>(null)
    val videos: StateFlow<List<VideoItem>?> = _videos.asStateFlow()

    private val _audios = MutableStateFlow<List<AudioItem>?>(null)
    val audios: StateFlow<List<AudioItem>?> = _audios.asStateFlow()

    fun hasVideoPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val fullVideo = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_MEDIA_VIDEO
            ) == PackageManager.PERMISSION_GRANTED
            val partialVisual = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
                ) == PackageManager.PERMISSION_GRANTED
            fullVideo || partialVisual
        } else {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_EXTERNAL_STORAGE
            ) == PackageManager.PERMISSION_GRANTED
        }
    }

    fun hasAudioPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_MEDIA_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_EXTERNAL_STORAGE
            ) == PackageManager.PERMISSION_GRANTED
        }
    }

    /**
     * Start observing MediaStore changes and immediately perform a lightweight incremental
     * check for media added/updated/deleted while the app was closed or in the background.
     * Safe to call repeatedly (e.g. from Activity.onStart and permission callbacks).
     */
    fun start(context: Context) {
        val ctx = context.applicationContext
        synchronized(observerLock) {
            appContext = ctx
            isActive = true
        }
        scope.launch {
            val hasVideo: Boolean
            val hasAudio: Boolean
            synchronized(observerLock) {
                if (!isActive) return@launch
                ensureHandlerLocked()
                hasVideo = hasVideoPermission(ctx)
                hasAudio = hasAudioPermission(ctx)
                registerObserversIfPermittedLocked(ctx)
            }
            // Lightweight foreground/reopen sync (O(1) MediaStore version check when unchanged)
            if (hasVideo) {
                triggerVideoSync(ctx, debounced = false)
            }
            if (hasAudio) {
                triggerAudioSync(ctx, debounced = false)
            }
        }
    }

    /**
     * Unregister ContentObservers and cancel pending debounce timers while the app is
     * completely in the background to minimize battery and memory usage.
     */
    fun stop() {
        synchronized(observerLock) {
            isActive = false
            videoDebounceJob?.cancel()
            videoDebounceJob = null
            audioDebounceJob?.cancel()
            audioDebounceJob = null

            val ctx = appContext
            if (ctx != null) {
                val resolver = ctx.contentResolver
                if (isVideoObserverRegistered && videoObserver != null) {
                    runCatching { resolver.unregisterContentObserver(videoObserver!!) }
                    isVideoObserverRegistered = false
                }
                if (isAudioObserverRegistered && audioObserver != null) {
                    runCatching { resolver.unregisterContentObserver(audioObserver!!) }
                    isAudioObserverRegistered = false
                }
            }
        }
    }

    /**
     * Update the shared video snapshot (e.g. after a manual refresh or deletion)
     * so ViewModels remain consistent without redundant scans.
     */
    fun publishVideos(list: List<VideoItem>) {
        if (_videos.value != list) {
            _videos.value = list
        }
    }

    /**
     * Update the shared audio snapshot (e.g. after a manual refresh or deletion)
     * so ViewModels remain consistent without redundant scans.
     */
    fun publishAudios(list: List<AudioItem>) {
        if (_audios.value != list) {
            _audios.value = list
        }
    }

    fun triggerVideoSync(context: Context, debounced: Boolean = true, forceFull: Boolean = false) {
        val ctx = context.applicationContext
        if (!hasVideoPermission(ctx)) return

        if (debounced) {
            synchronized(observerLock) {
                videoDebounceJob?.cancel()
                videoDebounceJob = scope.launch {
                    delay(DEBOUNCE_MS)
                    runVideoSyncSingleFlight(ctx, forceFull)
                }
            }
        } else {
            scope.launch {
                runVideoSyncSingleFlight(ctx, forceFull)
            }
        }
    }

    fun triggerAudioSync(context: Context, debounced: Boolean = true, forceFull: Boolean = false) {
        val ctx = context.applicationContext
        if (!hasAudioPermission(ctx)) return

        if (debounced) {
            synchronized(observerLock) {
                audioDebounceJob?.cancel()
                audioDebounceJob = scope.launch {
                    delay(DEBOUNCE_MS)
                    runAudioSyncSingleFlight(ctx, forceFull)
                }
            }
        } else {
            scope.launch {
                runAudioSyncSingleFlight(ctx, forceFull)
            }
        }
    }

    private suspend fun runVideoSyncSingleFlight(context: Context, forceFull: Boolean) {
        if (!videoScanMutex.tryLock()) {
            // A scan is already running; coalesce into one follow-up incremental check
            videoRescanQueued.set(true)
            return
        }
        try {
            val repository = MediaRepository(context)
            var currentForce = forceFull
            do {
                videoRescanQueued.set(false)
                val result = repository.syncVideosIncremental(forceRefresh = currentForce)
                if (result.changed || _videos.value == null) {
                    _videos.value = result.items
                }
                currentForce = false
            } while (videoRescanQueued.get() && isActive)
        } finally {
            videoScanMutex.unlock()
        }
    }

    private suspend fun runAudioSyncSingleFlight(context: Context, forceFull: Boolean) {
        if (!audioScanMutex.tryLock()) {
            audioRescanQueued.set(true)
            return
        }
        try {
            val repository = MediaRepository(context)
            var currentForce = forceFull
            do {
                audioRescanQueued.set(false)
                val result = repository.syncAudiosIncremental(forceRefresh = currentForce)
                if (result.changed || _audios.value == null) {
                    _audios.value = result.items
                }
                currentForce = false
            } while (audioRescanQueued.get() && isActive)
        } finally {
            audioScanMutex.unlock()
        }
    }

    private fun ensureHandlerLocked() {
        if (observerThread == null || observerThread?.isAlive != true) {
            observerThread = HandlerThread("MixVideoMediaObserver").apply { start() }
            observerHandler = Handler(observerThread!!.looper)
        }
    }

    private fun registerObserversIfPermittedLocked(context: Context) {
        val handler = observerHandler ?: return
        val resolver = context.contentResolver

        if (hasVideoPermission(context) && !isVideoObserverRegistered) {
            val observer = object : ContentObserver(handler) {
                override fun onChange(selfChange: Boolean) {
                    onChange(selfChange, null)
                }

                override fun onChange(selfChange: Boolean, uri: Uri?) {
                    if (!isActive) return
                    val ctx = appContext ?: return
                    triggerVideoSync(ctx, debounced = true)
                }
            }
            val registered = runCatching {
                resolver.registerContentObserver(
                    MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                    true,
                    observer
                )
            }.isSuccess
            if (registered) {
                videoObserver = observer
                isVideoObserverRegistered = true
            }
        }

        if (hasAudioPermission(context) && !isAudioObserverRegistered) {
            val observer = object : ContentObserver(handler) {
                override fun onChange(selfChange: Boolean) {
                    onChange(selfChange, null)
                }

                override fun onChange(selfChange: Boolean, uri: Uri?) {
                    if (!isActive) return
                    val ctx = appContext ?: return
                    triggerAudioSync(ctx, debounced = true)
                }
            }
            val registered = runCatching {
                resolver.registerContentObserver(
                    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                    true,
                    observer
                )
            }.isSuccess
            if (registered) {
                audioObserver = observer
                isAudioObserverRegistered = true
            }
        }
    }

    /**
     * Exposed for testing / diagnostics.
     */
    fun isObservingVideos(): Boolean = synchronized(observerLock) { isVideoObserverRegistered }
    fun isObservingAudios(): Boolean = synchronized(observerLock) { isAudioObserverRegistered }
}
