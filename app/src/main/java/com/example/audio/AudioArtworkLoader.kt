package com.example.audio

import android.content.ComponentCallbacks2
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.LruCache
import android.util.Size
import com.example.data.model.AudioItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.min

/**
 * Extracts original embedded album artwork from audio files (MP3/M4A/FLAC/OGG/WAV/etc.),
 * falls back to Scoped Storage ContentResolver thumbnails and MediaStore album art URIs,
 * center-crops cleanly into a crisp square bitmap without stretching or distortion,
 * and generates a branded Mix Video default music thumbnail when no artwork exists.
 */
object AudioArtworkLoader {

    const val TARGET_ARTWORK_SIZE_PX = 512

    // Adaptive 8-16 MB artwork cache (~8 to 16 full 512x512 ARGB_8888 covers) to prevent LRU thrashing
    private val maxCacheBytes: Int = (Runtime.getRuntime().maxMemory() / 24L)
        .coerceIn(8L * 1024L * 1024L, 16L * 1024L * 1024L)
        .toInt()
    private const val MAX_NEGATIVE_CACHE_SIZE = 512

    private val memoryCache = object : LruCache<String, Bitmap>(maxCacheBytes) {
        override fun sizeOf(key: String, bitmap: Bitmap): Int = bitmap.byteCount
    }

    private val decodeSemaphore = Semaphore(3)
    private val inFlightLoads = ConcurrentHashMap<String, CompletableDeferred<Bitmap>>()
    private val failedKeys = object : LinkedHashSet<String>() {
        override fun add(element: String): Boolean {
            val added = super.add(element)
            while (size > MAX_NEGATIVE_CACHE_SIZE) {
                val eldest = iterator()
                if (eldest.hasNext()) {
                    eldest.next()
                    eldest.remove()
                } else break
            }
            return added
        }
    }

    @Volatile
    private var defaultArtwork: Bitmap? = null

    private val _refreshGeneration = MutableStateFlow(0L)
    val refreshGeneration: StateFlow<Long> = _refreshGeneration.asStateFlow()

    fun invalidateForRefresh() {
        // Evict cached covers without recycling bitmaps that may still be shown in active notifications
        memoryCache.evictAll()
        synchronized(failedKeys) { failedKeys.clear() }
        _refreshGeneration.value = _refreshGeneration.value + 1L
    }

    fun cacheKeyFor(audio: AudioItem): String {
        val uriPart = audio.uri.trim()
        val artPart = audio.albumArtUri?.trim().orEmpty()
        return when {
            uriPart.isNotEmpty() || artPart.isNotEmpty() -> "$uriPart|$artPart"
            else -> "meta:${audio.title}|${audio.artist}|${audio.album}"
        }
    }

    fun getCachedArtwork(audio: AudioItem): Bitmap? {
        val key = cacheKeyFor(audio)
        return memoryCache.get(key)?.takeIf { !it.isRecycled }
    }

    fun normalizeArtist(raw: String?): String {
        val trimmed = raw?.trim().orEmpty()
        return if (trimmed.isEmpty() || trimmed.equals("<unknown>", ignoreCase = true)) {
            "Unknown Artist"
        } else {
            trimmed
        }
    }

    fun normalizeAlbum(raw: String?): String {
        val trimmed = raw?.trim().orEmpty()
        return if (trimmed.isEmpty() ||
            trimmed.equals("<unknown>", ignoreCase = true) ||
            trimmed.equals("Unknown Album", ignoreCase = true)
        ) {
            ""
        } else {
            trimmed
        }
    }

    internal fun isNegativeCached(key: String): Boolean =
        synchronized(failedKeys) { failedKeys.contains(key) }

    suspend fun loadArtworkOrDefault(context: Context, audio: AudioItem): Bitmap {
        val key = cacheKeyFor(audio)
        memoryCache.get(key)?.takeIf { !it.isRecycled }?.let { return it }
        if (synchronized(failedKeys) { failedKeys.contains(key) }) {
            return getOrCreateDefaultArtwork()
        }

        var isOwner = false
        val deferred = inFlightLoads.computeIfAbsent(key) {
            isOwner = true
            CompletableDeferred()
        }
        if (!isOwner) {
            return deferred.await()
        }

        return try {
            val bitmap = withContext(Dispatchers.IO) {
                decodeSemaphore.withPermit {
                    memoryCache.get(key)?.takeIf { !it.isRecycled }?.let { return@withPermit it }
                    if (synchronized(failedKeys) { failedKeys.contains(key) }) {
                        return@withPermit getOrCreateDefaultArtwork()
                    }
                    val extracted = extractEmbeddedOrStoreArtwork(context.applicationContext, audio)
                    if (extracted != null) {
                        val square = centerCropSquareBitmap(extracted, TARGET_ARTWORK_SIZE_PX)
                        if (square !== extracted) {
                            runCatching { extracted.recycle() }
                        }
                        memoryCache.put(key, square)
                        square
                    } else {
                        synchronized(failedKeys) { failedKeys.add(key) }
                        getOrCreateDefaultArtwork()
                    }
                }
            }
            deferred.complete(bitmap)
            bitmap
        } catch (t: Throwable) {
            val fallback = getOrCreateDefaultArtwork()
            deferred.complete(fallback)
            if (t is CancellationException) throw t
            fallback
        } finally {
            inFlightLoads.remove(key, deferred)
        }
    }

    private fun extractEmbeddedOrStoreArtwork(context: Context, audio: AudioItem): Bitmap? {
        val audioUriStr = audio.uri.trim()

        // 1. Primary: Extract embedded artwork bytes directly from the audio container
        //    (ID3v2 APIC for MP3, covr atom for M4A/MP4, FLAC picture block, OGG/Opus, etc.)
        if (audioUriStr.isNotEmpty()) {
            decodeEmbeddedPicture(context, audioUriStr)?.let { return it }
        }

        // 2. Secondary (API 29+): Scoped Storage ContentResolver thumbnail loader
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && audioUriStr.startsWith("content://")) {
            val thumb = runCatching {
                context.contentResolver.loadThumbnail(
                    Uri.parse(audioUriStr),
                    Size(TARGET_ARTWORK_SIZE_PX, TARGET_ARTWORK_SIZE_PX),
                    null
                )
            }.getOrNull()
            if (thumb != null && thumb.width > 0 && thumb.height > 0) {
                return thumb
            }
        }

        // 3. Tertiary: MediaStore album art URI (content://media/external/audio/albumart/<albumId>)
        val albumArtUriStr = audio.albumArtUri?.trim().orEmpty()
        if (albumArtUriStr.isNotEmpty()) {
            decodeBitmapFromUri(context, Uri.parse(albumArtUriStr), TARGET_ARTWORK_SIZE_PX)?.let {
                return it
            }
        }

        return null
    }

    private fun decodeEmbeddedPicture(context: Context, audioUriStr: String): Bitmap? {
        val retriever = MediaMetadataRetriever()
        return try {
            when {
                audioUriStr.startsWith("content://") -> {
                    retriever.setDataSource(context, Uri.parse(audioUriStr))
                }
                audioUriStr.startsWith("file://") -> {
                    val path = Uri.parse(audioUriStr).path ?: return null
                    retriever.setDataSource(path)
                }
                audioUriStr.startsWith("/") -> {
                    retriever.setDataSource(audioUriStr)
                }
                else -> return null
            }

            val pictureBytes = retriever.embeddedPicture ?: return null
            if (pictureBytes.isEmpty()) return null
            decodeSampledByteArray(pictureBytes, TARGET_ARTWORK_SIZE_PX)
        } catch (_: Exception) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun decodeSampledByteArray(data: ByteArray, targetSize: Int): Bitmap? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(data, 0, data.size, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            val options = BitmapFactory.Options().apply {
                inSampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, targetSize)
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            BitmapFactory.decodeByteArray(data, 0, data.size, options)
        } catch (_: OutOfMemoryError) {
            null
        } catch (_: Exception) {
            null
        }
    }

    private fun decodeBitmapFromUri(context: Context, uri: Uri, targetSize: Int): Bitmap? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { input ->
                BitmapFactory.decodeStream(input, null, bounds)
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            val options = BitmapFactory.Options().apply {
                inSampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, targetSize)
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            context.contentResolver.openInputStream(uri)?.use { input ->
                BitmapFactory.decodeStream(input, null, options)
            }
        } catch (_: OutOfMemoryError) {
            null
        } catch (_: Exception) {
            null
        }
    }

    internal fun calculateInSampleSize(rawWidth: Int, rawHeight: Int, targetSize: Int): Int {
        var inSampleSize = 1
        val minDim = min(rawWidth, rawHeight)
        while (minDim / (inSampleSize * 2) >= targetSize) {
            inSampleSize *= 2
        }
        return inSampleSize.coerceAtLeast(1)
    }

    /**
     * Produces a crisp square bitmap of [sizePx] x [sizePx] by center-cropping the source image
     * first so portrait and landscape covers are NEVER stretched or distorted.
     * Uses RGB_565 for opaque artwork to halve RAM footprint and double effective cache capacity.
     */
    internal fun centerCropSquareBitmap(source: Bitmap, sizePx: Int = TARGET_ARTWORK_SIZE_PX): Bitmap {
        val srcW = source.width
        val srcH = source.height
        if (srcW <= 0 || srcH <= 0) return getOrCreateDefaultArtwork()

        // Guard API 26+ HARDWARE bitmaps before drawing onto a software Canvas
        val drawableSource = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            source.config == Bitmap.Config.HARDWARE
        ) {
            source.copy(if (source.hasAlpha()) Bitmap.Config.ARGB_8888 else Bitmap.Config.RGB_565, false)
                ?: return getOrCreateDefaultArtwork()
        } else {
            source
        }

        val targetConfig = if (drawableSource.hasAlpha()) Bitmap.Config.ARGB_8888 else Bitmap.Config.RGB_565
        if (srcW == sizePx && srcH == sizePx && drawableSource.config == targetConfig) {
            return drawableSource
        }

        val cropSize = min(srcW, srcH)
        val left = (srcW - cropSize) / 2
        val top = (srcH - cropSize) / 2
        val srcRect = Rect(left, top, left + cropSize, top + cropSize)
        val dstRect = Rect(0, 0, sizePx, sizePx)

        val output = Bitmap.createBitmap(sizePx, sizePx, targetConfig)
        val canvas = Canvas(output)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
        canvas.drawBitmap(drawableSource, srcRect, dstRect, paint)
        if (drawableSource !== source) {
            runCatching { drawableSource.recycle() }
        }
        return output
    }

    /**
     * Generates a crisp, high-resolution default Mix Video music thumbnail (512x512).
     * Reused from a cached instance to minimize allocations and memory churn.
     */
    fun getOrCreateDefaultArtwork(): Bitmap {
        defaultArtwork?.takeIf { !it.isRecycled }?.let { return it }
        synchronized(this) {
            defaultArtwork?.takeIf { !it.isRecycled }?.let { return it }

            val size = TARGET_ARTWORK_SIZE_PX
            val s = size.toFloat()
            val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)

            // Deep midnight-blue gradient base matching Mix Video brand palette
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG).apply {
                shader = LinearGradient(
                    0f, 0f, s, s,
                    intArrayOf(0xFF0A2444.toInt(), 0xFF0B1528.toInt(), 0xFF06101E.toInt()),
                    floatArrayOf(0f, 0.55f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(0f, 0f, s, s, bgPaint)

            // Soft electric-blue ambient glow behind center emblem
            val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    s * 0.5f,
                    s * 0.5f,
                    s * 0.48f,
                    intArrayOf(0x55079CF5, 0x1A079CF5, 0x00079CF5),
                    floatArrayOf(0f, 0.52f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawCircle(s * 0.5f, s * 0.5f, s * 0.48f, glowPaint)

            // Subtle concentric vinyl/soundwave rings
            val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = s * 0.0045f
            }
            listOf(0.41f to 0x26FFFFFF, 0.34f to 0x33079CF5, 0.27f to 0x20FFFFFF).forEach { (ratio, col) ->
                ringPaint.color = col
                canvas.drawCircle(s * 0.5f, s * 0.5f, s * ratio, ringPaint)
            }

            // Rounded center emblem card in Mix Video Blue
            val badgeSize = s * 0.40f
            val badgeLeft = (s - badgeSize) * 0.5f
            val badgeTop = (s - badgeSize) * 0.5f
            val badgeRect = RectF(badgeLeft, badgeTop, badgeLeft + badgeSize, badgeTop + badgeSize)
            val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    badgeRect.left,
                    badgeRect.top,
                    badgeRect.right,
                    badgeRect.bottom,
                    intArrayOf(0xFF21B0FF.toInt(), 0xFF079CF5.toInt(), 0xFF0369C9.toInt()),
                    floatArrayOf(0f, 0.5f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRoundRect(badgeRect, s * 0.085f, s * 0.085f, badgePaint)

            // Subtle crisp highlight border on the badge
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = s * 0.004f
                color = 0x55FFFFFF
            }
            canvas.drawRoundRect(badgeRect, s * 0.085f, s * 0.085f, borderPaint)

            // Crisp vector beamed double-eighth music note in pure white
            val notePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFFFFFFFF.toInt()
                style = Paint.Style.FILL
            }
            val cx = s * 0.5f
            val cy = s * 0.5f
            val notePath = Path().apply {
                // Stem left
                addRect(cx - s * 0.058f, cy - s * 0.086f, cx - s * 0.036f, cy + s * 0.068f, Path.Direction.CW)
                // Stem right
                addRect(cx + s * 0.050f, cy - s * 0.112f, cx + s * 0.072f, cy + s * 0.044f, Path.Direction.CW)
                // Slanted top beam
                moveTo(cx - s * 0.058f, cy - s * 0.086f)
                lineTo(cx + s * 0.072f, cy - s * 0.116f)
                lineTo(cx + s * 0.072f, cy - s * 0.078f)
                lineTo(cx - s * 0.058f, cy - s * 0.048f)
                close()
            }
            canvas.drawPath(notePath, notePaint)
            canvas.drawOval(
                RectF(cx - s * 0.106f, cy + s * 0.042f, cx - s * 0.036f, cy + s * 0.098f),
                notePaint
            )
            canvas.drawOval(
                RectF(cx + s * 0.002f, cy + s * 0.018f, cx + s * 0.072f, cy + s * 0.074f),
                notePaint
            )

            defaultArtwork = bitmap
            return bitmap
        }
    }

    fun trimMemory(level: Int) {
        if (level >= ComponentCallbacks2.TRIM_MEMORY_MODERATE ||
            level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL
        ) {
            memoryCache.evictAll()
            synchronized(failedKeys) { failedKeys.clear() }
        } else if (level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN ||
            level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW
        ) {
            memoryCache.trimToSize(maxCacheBytes / 2)
        }
    }

    fun clearCache() {
        memoryCache.evictAll()
        synchronized(failedKeys) { failedKeys.clear() }
        defaultArtwork = null
    }
}
