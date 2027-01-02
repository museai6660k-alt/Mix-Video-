package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.LruCache
import android.util.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap

/**
 * High-performance, low-memory thumbnail manager with two-level caching
 * (in-memory LRU cache + deduplicated, concurrency-capped asynchronous downsampling)
 * to eliminate scrolling stutter and binder IPC saturation.
 */
object ThumbnailManager {

    // Allocate 1/16th of heap for thumbnail LRU cache, strictly bounded between 8 MB and 24 MB
    private val maxMemoryKb = (Runtime.getRuntime().maxMemory() / 1024).toInt()
    private val cacheSizeKb = (maxMemoryKb / 16).coerceIn(8 * 1024, 24 * 1024)

    private val memoryCache = object : LruCache<String, Bitmap>(cacheSizeKb) {
        override fun sizeOf(key: String, bitmap: Bitmap): Int {
            return bitmap.byteCount / 1024
        }

        override fun entryRemoved(evicted: Boolean, key: String, oldValue: Bitmap, newValue: Bitmap?) {
            if (newValue == null) {
                imageBitmapCache.remove(key)
            }
        }
    }
    private val imageBitmapCache = object : LruCache<String, ImageBitmap>(512) {}

    // Cap concurrent MediaMetadataRetriever / ContentResolver thumbnail decodes
    private val decodeSemaphore = Semaphore(permits = 3)
    private val inFlightLoads = ConcurrentHashMap<String, CompletableDeferred<Bitmap?>>()
    private val failedKeys: MutableSet<String> = Collections.newSetFromMap(
        object : LinkedHashMap<String, Boolean>(64, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Boolean>?): Boolean = size > 128
        }
    ).let { Collections.synchronizedSet(it) }

    private val _refreshGeneration = MutableStateFlow(0L)
    val refreshGeneration: StateFlow<Long> = _refreshGeneration.asStateFlow()

    /**
     * Synchronous check in fast memory cache. Returns immediately if present (0ms delay).
     */
    fun getCachedThumbnail(key: String): Bitmap? {
        val cached = memoryCache.get(key)
        if (cached != null && cached.isRecycled) {
            memoryCache.remove(key)
            imageBitmapCache.remove(key)
            return null
        }
        return cached
    }

    /**
     * Synchronous lookup returning a cached Compose ImageBitmap wrapper to avoid
     * repeated allocations while fast-scrolling video/folder lists.
     */
    fun getCachedImageBitmap(key: String): ImageBitmap? {
        val bmp = getCachedThumbnail(key) ?: return null
        imageBitmapCache.get(key)?.let { return it }
        return bmp.asImageBitmap().also { imageBitmapCache.put(key, it) }
    }

    /**
     * Put a bitmap into the memory cache.
     */
    fun putThumbnail(key: String, bitmap: Bitmap) {
        if (bitmap.isRecycled) return
        failedKeys.remove(key)
        memoryCache.put(key, bitmap)
        imageBitmapCache.put(key, bitmap.asImageBitmap())
    }

    /**
     * Asynchronously loads and downsamples a video thumbnail without blocking the main UI thread.
     * Deduplicates concurrent loads for the same URI and bounds parallel decodes.
     */
    suspend fun loadThumbnail(
        context: Context,
        uriString: String,
        targetWidth: Int = 256,
        targetHeight: Int = 144
    ): Bitmap? {
        // Fast path: memory cache hit or known unreadable URI
        memoryCache.get(uriString)?.takeIf { !it.isRecycled }?.let { return it }
        if (failedKeys.contains(uriString)) return null

        val newDeferred = CompletableDeferred<Bitmap?>()
        val existing = inFlightLoads.putIfAbsent(uriString, newDeferred)
        if (existing != null) {
            return existing.await()
        }

        val appContext = context.applicationContext
        var completed = false
        val result = try {
            withContext(Dispatchers.IO) {
                decodeSemaphore.withPermit {
                    memoryCache.get(uriString)?.takeIf { !it.isRecycled }?.let { return@withPermit it }
                    var bitmap: Bitmap? = null
                    try {
                        val uri = Uri.parse(uriString)
                        if (uriString.startsWith("content://") && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            bitmap = appContext.contentResolver.loadThumbnail(uri, Size(targetWidth, targetHeight), null)
                        } else if (uriString.startsWith("content://") || uriString.startsWith("file://") || uriString.startsWith("/")) {
                            val retriever = MediaMetadataRetriever()
                            try {
                                if (uriString.startsWith("content://")) {
                                    retriever.setDataSource(appContext, uri)
                                } else {
                                    val path = if (uriString.startsWith("file://")) {
                                        uri.path ?: uriString.removePrefix("file://")
                                    } else {
                                        uriString
                                    }
                                    retriever.setDataSource(path)
                                }

                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                                    bitmap = retriever.getScaledFrameAtTime(
                                        1_000_000L,
                                        MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                                        targetWidth,
                                        targetHeight
                                    )
                                } else {
                                    val fullBitmap = retriever.getFrameAtTime(1_000_000L)
                                    if (fullBitmap != null) {
                                        val ratio = minOf(
                                            targetWidth.toFloat() / fullBitmap.width.coerceAtLeast(1),
                                            targetHeight.toFloat() / fullBitmap.height.coerceAtLeast(1),
                                            1f
                                        )
                                        val dstW = (fullBitmap.width * ratio).toInt().coerceAtLeast(1)
                                        val dstH = (fullBitmap.height * ratio).toInt().coerceAtLeast(1)
                                        val scaled = Bitmap.createScaledBitmap(fullBitmap, dstW, dstH, true)
                                        if (scaled !== fullBitmap) {
                                            fullBitmap.recycle()
                                        }
                                        bitmap = scaled
                                    }
                                }
                            } finally {
                                runCatching { retriever.release() }
                            }
                        }
                    } catch (_: Exception) {
                        // Graceful fallback: return null to display placeholder
                    }

                    // Clamp oversized bitmaps returned by some OEM ContentResolver.loadThumbnail() implementations
                    val sizedBitmap = if (bitmap != null && !bitmap.isRecycled &&
                        (bitmap.width > (targetWidth * 3) / 2 || bitmap.height > (targetHeight * 3) / 2)
                    ) {
                        val safeSrc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                            bitmap.config == Bitmap.Config.HARDWARE
                        ) {
                            bitmap.copy(Bitmap.Config.RGB_565, false)?.also { bitmap.recycle() } ?: bitmap
                        } else {
                            bitmap
                        }
                        val ratio = minOf(
                            targetWidth.toFloat() / safeSrc.width.coerceAtLeast(1),
                            targetHeight.toFloat() / safeSrc.height.coerceAtLeast(1),
                            1f
                        )
                        val dstW = (safeSrc.width * ratio).toInt().coerceAtLeast(1)
                        val dstH = (safeSrc.height * ratio).toInt().coerceAtLeast(1)
                        val scaled = runCatching { Bitmap.createScaledBitmap(safeSrc, dstW, dstH, true) }.getOrNull()
                        if (scaled != null && scaled !== safeSrc) {
                            safeSrc.recycle()
                            scaled
                        } else {
                            safeSrc
                        }
                    } else {
                        bitmap
                    }

                    // Convert opaque software thumbnails to RGB_565 to cut RAM usage in half and double effective cache hit rate
                    val optimizedBitmap = if (sizedBitmap != null && !sizedBitmap.isRecycled &&
                        sizedBitmap.config == Bitmap.Config.ARGB_8888 && !sizedBitmap.hasAlpha()
                    ) {
                        val copy565 = runCatching { sizedBitmap.copy(Bitmap.Config.RGB_565, false) }.getOrNull()
                        if (copy565 != null) {
                            sizedBitmap.recycle()
                            copy565
                        } else {
                            sizedBitmap
                        }
                    } else {
                        sizedBitmap
                    }

                    if (optimizedBitmap != null && !optimizedBitmap.isRecycled) {
                        memoryCache.put(uriString, optimizedBitmap)
                        imageBitmapCache.put(uriString, optimizedBitmap.asImageBitmap())
                    } else {
                        failedKeys.add(uriString)
                    }
                    optimizedBitmap
                }
            }
        } catch (t: Throwable) {
            inFlightLoads.remove(uriString, newDeferred)
            newDeferred.complete(null)
            completed = true
            throw t
        } finally {
            inFlightLoads.remove(uriString, newDeferred)
        }

        if (!completed) {
            newDeferred.complete(result)
        }
        return result
    }

    /**
     * Decode downsampled album artwork bitmap from URI without loading uncompressed high-res images into RAM.
     */
    suspend fun loadDownsampledArtwork(
        context: Context,
        uriString: String,
        maxDimension: Int = 256
    ): Bitmap? = withContext(Dispatchers.IO) {
        memoryCache.get(uriString)?.let { return@withContext it }

        var bitmap: Bitmap? = null
        try {
            val uri = Uri.parse(uriString)
            // First decode bounds
            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { input ->
                BitmapFactory.decodeStream(input, null, options)
            }

            var inSampleSize = 1
            if (options.outHeight > maxDimension || options.outWidth > maxDimension) {
                val halfHeight = options.outHeight / 2
                val halfWidth = options.outWidth / 2
                while ((halfHeight / inSampleSize) >= maxDimension && (halfWidth / inSampleSize) >= maxDimension) {
                    inSampleSize *= 2
                }
            }

            // Decode actual downsampled bitmap
            val decodeOptions = BitmapFactory.Options().apply {
                this.inSampleSize = inSampleSize
                inPreferredConfig = Bitmap.Config.RGB_565 // Low memory footprint for thumbnails
            }

            context.contentResolver.openInputStream(uri)?.use { input ->
                bitmap = BitmapFactory.decodeStream(input, null, decodeOptions)
            }
        } catch (e: Exception) {
            // Ignore failure
        }

        if (bitmap != null) {
            memoryCache.put(uriString, bitmap)
        }

        bitmap
    }

    /**
     * Clear all cached bitmaps on low memory signals.
     */
    fun clearCache() {
        memoryCache.evictAll()
        imageBitmapCache.evictAll()
    }

    /**
     * Invalidate thumbnail cache and retryable failures during a user pull-to-refresh.
     */
    fun invalidateForRefresh() {
        failedKeys.clear()
        memoryCache.evictAll()
        imageBitmapCache.evictAll()
        _refreshGeneration.value += 1L
    }

    /**
     * Trim memory to percentage.
     */
    fun trimMemory(level: Int) {
        if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_MODERATE ||
            level == android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL
        ) {
            memoryCache.evictAll()
            imageBitmapCache.evictAll()
        } else if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN ||
            level >= android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW
        ) {
            memoryCache.trimToSize(cacheSizeKb / 2)
            imageBitmapCache.trimToSize(64)
        }
    }
}
