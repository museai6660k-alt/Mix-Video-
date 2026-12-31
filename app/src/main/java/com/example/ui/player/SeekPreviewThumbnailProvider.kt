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
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.yield
import java.io.File
import java.util.TreeMap
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Pure sizing/bucketing helpers for Smart Preview Seek (also unit-testable without MediaMetadataRetriever).
 */
object SeekPreviewMath {
    const val MAX_PREVIEW_WIDTH_PX = 280
    const val MAX_PREVIEW_HEIGHT_PX = 200
    const val PREWARM_MAX_WIDTH_PX = 200
    const val PREWARM_MAX_HEIGHT_PX = 120
    const val DEFAULT_CACHE_MAX_BYTES = 6 * 1024 * 1024 // 6 MB cap for preview bitmaps
    const val DEFAULT_PREWARM_COUNT = 48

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
     * Builds progressive coarse-to-fine pre-warm timestamps spanning [0, durationMs].
     * Early passes cover the entire timeline immediately so even first-second scrubbing has a
     * nearby cached thumbnail ready; later passes fill in finer detail without duplicates.
     */
    fun buildPrewarmTimestamps(
        durationMs: Long,
        targetCount: Int = DEFAULT_PREWARM_COUNT
    ): List<Long> {
        if (durationMs <= 0L) return listOf(0L)
        val safeTarget = targetCount.coerceIn(1, 96)
        if (safeTarget == 1) return listOf(0L)

        // Build one evenly spaced, deduplicated grid capped strictly at safeTarget.
        val gridSet = LinkedHashSet<Long>(safeTarget)
        for (i in 0 until safeTarget) {
            val fraction = i.toDouble() / (safeTarget - 1).toDouble()
            val rawTs = (durationMs.toDouble() * fraction).toLong()
            gridSet.add(bucketTimestampMs(rawTs, durationMs))
        }
        val grid = gridSet.toList()
        if (grid.size <= 8) return grid

        // Emit indices in coarse-to-fine passes so the first 8 frames already span 0%..100%.
        val result = LinkedHashSet<Long>(grid.size)
        val lastIdx = grid.lastIndex
        val firstPassCount = 8
        for (k in 0 until firstPassCount) {
            val idx = ((k.toDouble() * lastIdx) / (firstPassCount - 1)).roundToInt()
                .coerceIn(0, lastIdx)
            result.add(grid[idx])
        }
        if (grid.size > 24) {
            for (i in 0..lastIdx step 2) {
                result.add(grid[i])
            }
        }
        result.addAll(grid)
        return result.toList()
    }

    /**
     * Returns the cached bucket closest to [targetMs], or null when [cachedBuckets] is empty.
     * Ties prefer the earlier timestamp.
     */
    fun findNearestCachedBucket(
        targetMs: Long,
        cachedBuckets: Set<Long>
    ): Long? {
        if (cachedBuckets.isEmpty()) return null
        if (targetMs in cachedBuckets) return targetMs
        var best: Long? = null
        var bestDist = Long.MAX_VALUE
        for (candidate in cachedBuckets) {
            val dist = abs(candidate - targetMs)
            if (dist < bestDist || (dist == bestDist && (best == null || candidate < best))) {
                best = candidate
                bestDist = dist
            }
        }
        return best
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

private data class CachedPreviewFrame(
    val bitmap: ImageBitmap,
    val byteSize: Int
)

/**
 * Lightweight, LRU-cached, pre-warming video frame extractor for instant Smart Preview Seek.
 *
 * - Pre-initializes [MediaMetadataRetriever] and progressively pre-warms coarse-to-fine keyframes
 *   in the background so touching the progress bar shows a thumbnail immediately.
 * - Preempts background pre-warming instantly whenever the user actively scrubs so active seek
 *   decodes get full priority on the single background worker thread.
 * - Uses an O(log N) sorted index alongside the bounded LRU cache so cache misses immediately
 *   display the closest cached frame while refining to the exact bucket in the background.
 * - Tracks real RGB_565 byte sizes and uses [MediaMetadataRetriever.BitmapParams] on API 30+
 *   to avoid extra bitmap allocations while staying strictly under [SeekPreviewMath.DEFAULT_CACHE_MAX_BYTES].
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

    private val durationFlow = MutableStateFlow(initialDurationMs.coerceAtLeast(0L))

    fun updateVideoMetadata(durationMs: Long, videoWidth: Int, videoHeight: Int) {
        if (durationMs > 0L) {
            this.durationMs = durationMs
            if (durationFlow.value != durationMs) {
                durationFlow.value = durationMs
            }
        }
        if (videoWidth > 0) this.videoWidth = videoWidth
        if (videoHeight > 0) this.videoHeight = videoHeight
    }

    private val appContext = context.applicationContext
    private val cacheLock = Any()
    private val sortedIndex = TreeMap<Long, CachedPreviewFrame>()
    private val cache = object : LruCache<Long, CachedPreviewFrame>(maxCacheBytes) {
        override fun sizeOf(key: Long, value: CachedPreviewFrame): Int {
            return value.byteSize.coerceAtLeast(1)
        }

        override fun entryRemoved(
            evicted: Boolean,
            key: Long,
            oldValue: CachedPreviewFrame,
            newValue: CachedPreviewFrame?
        ) {
            if (evicted && newValue == null) {
                sortedIndex.remove(key)
            }
        }
    }

    private val workerDispatcher = Dispatchers.IO.limitedParallelism(1)
    private val scope = CoroutineScope(SupervisorJob() + workerDispatcher)
    private val requestedBucket = MutableStateFlow<Long?>(null)
    private val isLocalSource = SeekPreviewMath.isLocalMediaSource(videoUriString)

    private val retrieverLock = Any()
    private var retriever: MediaMetadataRetriever? = null
    private var retrieverInitAttempted = false
    private val prewarmPaused = MutableStateFlow(false)
    @Volatile
    private var isReleased = false
    @Volatile
    private var activeTargetBucketMs: Long? = null
    @Volatile
    private var displayedBucketMs: Long? = null

    var currentThumbnail by mutableStateOf<ImageBitmap?>(null)
        private set

    var isLoading by mutableStateOf(false)
        private set

    var hasPreviewSupport by mutableStateOf(isLocalSource)
        private set

    /**
     * Pauses background timeline pre-warming while player dialogs/menus are open so
     * MediaMetadataRetriever decoding never competes with interactive panel rendering.
     * Active finger scrubbing ([requestFrame]) still works immediately.
     */
    fun setPrewarmPaused(paused: Boolean) {
        if (prewarmPaused.value != paused) {
            prewarmPaused.value = paused
        }
    }

    init {
        if (isLocalSource) {
            // Priority scrub worker: latest-wins coalescing for active finger drags.
            scope.launch {
                requestedBucket
                    .filterNotNull()
                    .collectLatest { bucketMs ->
                        if (isReleased) return@collectLatest
                        val cached = getCachedFrame(bucketMs)
                        if (cached != null) {
                            showFrameIfCloserOrExact(bucketMs, cached.bitmap, force = true)
                            isLoading = false
                            return@collectLatest
                        }

                        val frame = extractScaledFrame(
                            timestampMs = bucketMs,
                            maxW = SeekPreviewMath.MAX_PREVIEW_WIDTH_PX,
                            maxH = SeekPreviewMath.MAX_PREVIEW_HEIGHT_PX
                        )
                        if (isReleased) {
                            frame?.recycle()
                            return@collectLatest
                        }
                        if (frame != null) {
                            val entry = putCachedFrame(bucketMs, frame)
                            if (activeTargetBucketMs != null) {
                                showFrameIfCloserOrExact(bucketMs, entry.bitmap, force = false)
                            }
                        }
                        isLoading = false
                    }
            }

            // Background pre-warmer: yields briefly at startup and whenever UI panels/scrubbing are active.
            scope.launch {
                if (isReleased || !hasPreviewSupport) return@launch
                if (requestedBucket.value == null) {
                    delay(PREWARM_STARTUP_DELAY_MS)
                }
                if (isReleased || !hasPreviewSupport) return@launch
                if (prewarmPaused.value && requestedBucket.value == null) {
                    prewarmPaused.first { !it || requestedBucket.value != null || isReleased }
                }
                if (isReleased || !hasPreviewSupport) return@launch

                val mmr = synchronized(retrieverLock) { ensureRetrieverLocked() }
                if (mmr == null || isReleased) return@launch

                // Pull real metadata directly if the player hasn't reported it yet.
                readMetadataIfMissingLocked()

                // React if duration becomes known later (e.g. ExoPlayer finishes preparing).
                val effectiveDuration = if (durationMs > 0L) {
                    durationMs
                } else {
                    durationFlow.first { it > 0L || isReleased }
                }
                if (isReleased || effectiveDuration <= 0L) return@launch

                val schedule = SeekPreviewMath.buildPrewarmTimestamps(effectiveDuration)
                for (bucketMs in schedule) {
                    if (isReleased || !hasPreviewSupport) break
                    // Yield immediately whenever the user is actively scrubbing or an overlay is open.
                    if (requestedBucket.value != null) {
                        requestedBucket.first { it == null || isReleased }
                        if (isReleased) break
                    }
                    if (prewarmPaused.value) {
                        prewarmPaused.first { !it || isReleased }
                        if (isReleased) break
                    }
                    if (getCachedFrame(bucketMs) != null) continue

                    val frame = extractScaledFrame(
                        timestampMs = bucketMs,
                        maxW = SeekPreviewMath.PREWARM_MAX_WIDTH_PX,
                        maxH = SeekPreviewMath.PREWARM_MAX_HEIGHT_PX
                    )
                    if (isReleased) {
                        frame?.recycle()
                        break
                    }
                    if (frame != null) {
                        val entry = putCachedFrame(bucketMs, frame)
                        // If a user happens to be scrubbing with no frame displayed yet, populate immediately.
                        val target = activeTargetBucketMs
                        if (target != null && currentThumbnail == null) {
                            showFrameIfCloserOrExact(bucketMs, entry.bitmap, force = true)
                        }
                    }
                    yield()
                    delay(PREWARM_FRAME_DELAY_MS)
                }
            }
        }
    }

    /**
     * Requests a preview frame for [timestampMs].
     * Immediately serves the exact cached frame or the closest pre-warmed frame (<1ms, zero delay),
     * then refines to the exact bucket on the background worker if needed.
     */
    fun requestFrame(timestampMs: Long) {
        if (isReleased || !hasPreviewSupport) return
        val bucketMs = SeekPreviewMath.bucketTimestampMs(timestampMs, durationMs)
        activeTargetBucketMs = bucketMs

        val (exact, nearest) = synchronized(cacheLock) {
            val hit = cache.get(bucketMs)
            if (hit != null) {
                hit to null
            } else {
                val floor = sortedIndex.floorEntry(bucketMs)
                val ceil = sortedIndex.ceilingEntry(bucketMs)
                val closest = when {
                    floor == null -> ceil
                    ceil == null -> floor
                    abs(bucketMs - floor.key) <= abs(ceil.key - bucketMs) -> floor
                    else -> ceil
                }
                null to closest
            }
        }

        if (exact != null) {
            currentThumbnail = exact.bitmap
            displayedBucketMs = bucketMs
            isLoading = false
            // Clear pending decode request when exact frame is already warm.
            requestedBucket.value = null
            return
        }

        if (nearest != null) {
            currentThumbnail = nearest.value.bitmap
            displayedBucketMs = nearest.key
            isLoading = false
        }
        requestedBucket.value = bucketMs
    }

    /**
     * Clears the transient display state when scrubbing ends without discarding the warm LRU cache.
     */
    fun clearActiveRequest() {
        requestedBucket.value = null
        activeTargetBucketMs = null
        displayedBucketMs = null
        currentThumbnail = null
        isLoading = false
    }

    fun release() {
        if (isReleased) return
        isReleased = true
        requestedBucket.value = null
        activeTargetBucketMs = null
        displayedBucketMs = null
        isLoading = false
        currentThumbnail = null
        synchronized(cacheLock) {
            cache.evictAll()
            sortedIndex.clear()
        }
        scope.cancel()
        // Release MediaMetadataRetriever off the UI thread under retrieverLock so an in-flight decode cannot crash natively.
        CoroutineScope(Dispatchers.IO).launch {
            synchronized(retrieverLock) {
                val r = retriever
                retriever = null
                if (r != null) {
                    runCatching { r.release() }
                }
            }
        }
    }

    private fun getCachedFrame(bucketMs: Long): CachedPreviewFrame? = synchronized(cacheLock) {
        cache.get(bucketMs)
    }

    private fun putCachedFrame(bucketMs: Long, bitmap: Bitmap): CachedPreviewFrame {
        val bytes = bitmap.allocationByteCount.takeIf { it > 0 }
            ?: (bitmap.width * bitmap.height * if (bitmap.config == Bitmap.Config.RGB_565) 2 else 4)
        val entry = CachedPreviewFrame(
            bitmap = bitmap.asImageBitmap(),
            byteSize = bytes.coerceAtLeast(1)
        )
        synchronized(cacheLock) {
            if (!isReleased) {
                sortedIndex[bucketMs] = entry
                cache.put(bucketMs, entry)
            }
        }
        return entry
    }

    private fun showFrameIfCloserOrExact(bucketMs: Long, bitmap: ImageBitmap, force: Boolean) {
        val target = activeTargetBucketMs ?: return
        val currentBucket = displayedBucketMs
        if (
            force ||
            currentThumbnail == null ||
            currentBucket == null ||
            abs(bucketMs - target) <= abs(currentBucket - target)
        ) {
            currentThumbnail = bitmap
            displayedBucketMs = bucketMs
        }
    }

    private fun readMetadataIfMissingLocked() {
        synchronized(retrieverLock) {
            val mmr = retriever ?: return
            if (isReleased) return
            if (durationMs <= 0L) {
                val parsedDur = runCatching {
                    mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
                }.getOrNull()
                if (parsedDur != null && parsedDur > 0L) {
                    durationMs = parsedDur
                    durationFlow.value = parsedDur
                }
            }
            if (videoWidth <= 0) {
                val parsedW = runCatching {
                    mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull()
                }.getOrNull()
                if (parsedW != null && parsedW > 0) videoWidth = parsedW
            }
            if (videoHeight <= 0) {
                val parsedH = runCatching {
                    mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull()
                }.getOrNull()
                if (parsedH != null && parsedH > 0) videoHeight = parsedH
            }
        }
    }

    private fun ensureRetrieverLocked(): MediaMetadataRetriever? {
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

    private fun extractScaledFrame(
        timestampMs: Long,
        maxW: Int,
        maxH: Int
    ): Bitmap? = synchronized(retrieverLock) {
        if (isReleased) return@synchronized null
        val mmr = ensureRetrieverLocked() ?: return@synchronized null
        if (isReleased) return@synchronized null
        val timeUs = timestampMs.coerceAtLeast(0L) * 1000L
        val (targetW, targetH) = SeekPreviewMath.computeThumbnailSize(
            videoWidth = videoWidth,
            videoHeight = videoHeight,
            maxW = maxW,
            maxH = maxH
        )

        try {
            val raw = when {
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.R -> {
                    val params = MediaMetadataRetriever.BitmapParams().apply {
                        preferredConfig = Bitmap.Config.RGB_565
                    }
                    mmr.getScaledFrameAtTime(
                        timeUs,
                        MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                        targetW,
                        targetH,
                        params
                    )
                }
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1 -> {
                    mmr.getScaledFrameAtTime(
                        timeUs,
                        MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                        targetW,
                        targetH
                    )
                }
                else -> {
                    val full = mmr.getFrameAtTime(
                        timeUs,
                        MediaMetadataRetriever.OPTION_CLOSEST_SYNC
                    ) ?: return@synchronized null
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
            }
            // Convert to RGB_565 on pre-R devices when needed to halve RAM usage without extra copies on R+.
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

    private companion object {
        const val PREWARM_FRAME_DELAY_MS = 28L
        const val PREWARM_STARTUP_DELAY_MS = 350L
    }
}

