package com.example.ui.player

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.LruCache
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.roundToInt

/**
 * Pure sizing/bucketing helpers for Smart Preview Seek (also unit-testable without MediaMetadataRetriever).
 */
object SeekPreviewMath {
    const val MAX_PREVIEW_WIDTH_PX = 280
    const val MAX_PREVIEW_HEIGHT_PX = 200
    const val DEFAULT_CACHE_MAX_BYTES = 6 * 1024 * 1024 // 6 MB cap for preview bitmaps

    /**
     * Chooses an adaptive bucket size (ms) based on total duration so scrubbing hits the LRU cache
     * smoothly without wasting memory or triggering excessive decodes on long videos.
     */
    fun bucketSizeMs(durationMs: Long): Long = when {
        durationMs <= 0L -> 1_000L
        durationMs <= 5 * 60_000L -> 1_000L       // <= 5 min: 1s buckets
        durationMs <= 30 * 60_000L -> 2_000L      // <= 30 min: 2s buckets
        durationMs <= 120 * 60_000L -> 3_000L     // <= 2 hr: 3s buckets
        else -> 5_000L                            // > 2 hr: 5s buckets
    }

    fun bucketTimestampMs(timestampMs: Long, durationMs: Long): Long {
        val safeTs = timestampMs.coerceIn(0L, durationMs.coerceAtLeast(0L))
        val step = bucketSizeMs(durationMs)
        return (safeTs / step) * step
    }

    /**
     * Computes aspect-ratio-preserving thumbnail dimensions bounded inside [maxW] x [maxH].
     */
    fun computeThumbnailSize(
        videoWidth: Int,
        videoHeight: Int,
        maxW: Int = MAX_PREVIEW_WIDTH_PX,
        maxH: Int = MAX_PREVIEW_HEIGHT_PX
    ): Pair<Int, Int> {
        val safeMaxW = maxW.coerceAtLeast(16)
        val safeMaxH = maxH.coerceAtLeast(16)
        val srcW = if (videoWidth > 0) videoWidth else 16
        val srcH = if (videoHeight > 0) videoHeight else 9
        val scale = minOf(
            safeMaxW.toFloat() / srcW.toFloat(),
            safeMaxH.toFloat() / srcH.toFloat()
        )
        val outW = (srcW * scale).roundToInt().coerceIn(16, safeMaxW)
        val outH = (srcH * scale).roundToInt().coerceIn(16, safeMaxH)
        return outW to outH
    }

    /**
     * Clamps the horizontal start offset of the floating preview card so it tracks the seek thumb
     * while staying strictly inside the track/screen bounds.
     */
    fun computePreviewStartOffsetPx(
        thumbCenterX: Float,
        previewWidthPx: Float,
        trackWidthPx: Float
    ): Float {
        val maxOffset = (trackWidthPx - previewWidthPx).coerceAtLeast(0f)
        return (thumbCenterX - previewWidthPx / 2f).coerceIn(0f, maxOffset)
    }

    fun isLocalMediaSource(uriString: String): Boolean {
        if (uriString.isBlank()) return false
        val lower = uriString.lowercase()
        if (lower.startsWith("content://") || lower.startsWith("file://")) return true
        if (lower.startsWith("http://") || lower.startsWith("https://") || lower.startsWith("rtsp://")) {
            return false
        }
        return File(uriString).exists()
    }
}

/**
 * Lightweight, LRU-cached, single-worker video frame extractor for Smart Preview Seek.
 *
 * - Reuses a single [MediaMetadataRetriever] per video URI and releases it cleanly in [release].
 * - Uses latest-wins coalescing via [MutableStateFlow.collectLatest] so fast drags never build up
 *   a backlog of frame decodes.
 * - Uses [MediaMetadataRetriever.OPTION_CLOSEST_SYNC] and native downscaling on API 27+ to stay
 *   fast and keep RAM strictly under [SeekPreviewMath.DEFAULT_CACHE_MAX_BYTES].
 */
@Stable
class SeekPreviewThumbnailProvider(
    private val context: Context,
    private val videoUriString: String,
    initialDurationMs: Long,
    initialVideoWidth: Int,
    initialVideoHeight: Int,
    maxCacheBytes: Int = SeekPreviewMath.DEFAULT_CACHE_MAX_BYTES
) {
    @Volatile
    private var durationMs: Long = initialDurationMs
    @Volatile
    private var videoWidth: Int = initialVideoWidth
    @Volatile
    private var videoHeight: Int = initialVideoHeight

    fun updateVideoMetadata(durationMs: Long, videoWidth: Int, videoHeight: Int) {
        if (durationMs > 0L) this.durationMs = durationMs
        if (videoWidth > 0) this.videoWidth = videoWidth
        if (videoHeight > 0) this.videoHeight = videoHeight
    }

    private val appContext = context.applicationContext
    private val cache = object : LruCache<Long, ImageBitmap>(maxCacheBytes) {
        override fun sizeOf(key: Long, value: ImageBitmap): Int {
            // ARGB_8888 worst-case estimate; guarantees hard ceiling even on RGB_565 frames.
            return (value.width * value.height * 4).coerceAtLeast(1)
        }
    }

    private val workerDispatcher = Dispatchers.IO.limitedParallelism(1)
    private val scope = CoroutineScope(SupervisorJob() + workerDispatcher)
    private val requestedBucket = MutableStateFlow<Long?>(null)
    private val isLocalSource = SeekPreviewMath.isLocalMediaSource(videoUriString)

    private var retriever: MediaMetadataRetriever? = null
    private var retrieverInitAttempted = false
    @Volatile
    private var isReleased = false

    var currentThumbnail by mutableStateOf<ImageBitmap?>(null)
        private set

    var isLoading by mutableStateOf(false)
        private set

    var hasPreviewSupport by mutableStateOf(isLocalSource)
        private set

    init {
        if (isLocalSource) {
            scope.launch {
                requestedBucket
                    .filterNotNull()
                    .collectLatest { bucketMs ->
                        if (isReleased) return@collectLatest
                        val cached = synchronized(cache) { cache.get(bucketMs) }
                        if (cached != null) {
                            currentThumbnail = cached
                            isLoading = false
                            return@collectLatest
                        }

                        isLoading = true
                        val frame = extractScaledFrame(bucketMs)
                        if (isReleased) return@collectLatest
                        if (frame != null) {
                            val imageBitmap = frame.asImageBitmap()
                            synchronized(cache) { cache.put(bucketMs, imageBitmap) }
                            currentThumbnail = imageBitmap
                        }
                        isLoading = false
                    }
            }
        }
    }

    /**
     * Requests a preview frame for [timestampMs]. Returns immediately if cached; otherwise schedules
     * a coalesced background decode (never blocks the UI thread or interrupts playback).
     */
    fun requestFrame(timestampMs: Long) {
        if (isReleased || !hasPreviewSupport) return
        val bucketMs = SeekPreviewMath.bucketTimestampMs(timestampMs, durationMs)
        val cached = synchronized(cache) { cache.get(bucketMs) }
        if (cached != null) {
            currentThumbnail = cached
            isLoading = false
            return
        }
        requestedBucket.value = bucketMs
    }

    /**
     * Clears the transient display state when scrubbing ends without discarding the warm LRU cache.
     */
    fun clearActiveRequest() {
        requestedBucket.value = null
        isLoading = false
    }

    fun release() {
        if (isReleased) return
        isReleased = true
        requestedBucket.value = null
        isLoading = false
        currentThumbnail = null
        synchronized(cache) { cache.evictAll() }
        val r = retriever
        retriever = null
        scope.cancel()
        if (r != null) {
            runCatching { r.release() }
        }
    }

    private fun ensureRetriever(): MediaMetadataRetriever? {
        if (isReleased) return null
        retriever?.let { return it }
        if (retrieverInitAttempted) return null
        retrieverInitAttempted = true
        return try {
            val instance = MediaMetadataRetriever()
            when {
                videoUriString.startsWith("content://", ignoreCase = true) -> {
                    instance.setDataSource(appContext, Uri.parse(videoUriString))
                }
                videoUriString.startsWith("file://", ignoreCase = true) -> {
                    val path = Uri.parse(videoUriString).path
                    if (path.isNullOrBlank()) {
                        instance.release()
                        hasPreviewSupport = false
                        return null
                    }
                    instance.setDataSource(path)
                }
                else -> {
                    instance.setDataSource(videoUriString)
                }
            }
            if (isReleased) {
                runCatching { instance.release() }
                return null
            }
            retriever = instance
            instance
        } catch (_: Exception) {
            hasPreviewSupport = false
            null
        }
    }

    private fun extractScaledFrame(timestampMs: Long): Bitmap? {
        val mmr = ensureRetriever() ?: return null
        val timeUs = timestampMs.coerceAtLeast(0L) * 1000L
        val (targetW, targetH) = SeekPreviewMath.computeThumbnailSize(videoWidth, videoHeight)

        return try {
            val raw = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                mmr.getScaledFrameAtTime(
                    timeUs,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                    targetW,
                    targetH
                )
            } else {
                val full = mmr.getFrameAtTime(
                    timeUs,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC
                ) ?: return null
                if (full.width <= targetW && full.height <= targetH) {
                    full
                } else {
                    val scaled = Bitmap.createScaledBitmap(full, targetW, targetH, true)
                    if (scaled !== full) {
                        full.recycle()
                    }
                    scaled
                }
            }
            // Convert to RGB_565 when possible to halve RAM usage on preview thumbnails
            if (raw != null && raw.config != Bitmap.Config.RGB_565 && !raw.isRecycled) {
                val compact = raw.copy(Bitmap.Config.RGB_565, false)
                if (compact != null) {
                    raw.recycle()
                    compact
                } else {
                    raw
                }
            } else {
                raw
            }
        } catch (_: Exception) {
            null
        }
    }
}
