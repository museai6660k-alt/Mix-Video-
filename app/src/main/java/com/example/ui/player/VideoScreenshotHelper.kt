package com.example.ui.player

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.provider.MediaStore
import android.view.PixelCopy
import android.view.SurfaceView
import android.view.TextureView
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.coroutines.resume
import kotlin.math.roundToInt

sealed class VideoScreenshotResult {
    data class Success(val displayName: String, val uri: Uri?) : VideoScreenshotResult()
    data object DuplicateIgnored : VideoScreenshotResult()
    data class Failure(val reason: String) : VideoScreenshotResult()
}

/**
 * Captures the active video frame cleanly (no UI overlays or black margins), preserving original
 * aspect ratio and high quality, and saves it directly to the device Gallery (Pictures/Mix Video).
 */
object VideoScreenshotHelper {
    private const val GALLERY_FOLDER = "Mix Video"
    private const val JPEG_QUALITY = 98
    private const val MAX_OUTPUT_DIMENSION_PX = 4096
    private const val DUPLICATE_COOLDOWN_MS = 700L

    private val isCapturing = AtomicBoolean(false)
    private val lastCaptureCompletedAtMs = AtomicLong(0L)

    /**
     * Computes clean screenshot bitmap dimensions preserving the original video aspect ratio
     * while capping extreme dimensions safely to prevent OOM.
     */
    fun resolveScreenshotDimensions(
        videoWidth: Int,
        videoHeight: Int,
        surfaceWidth: Int,
        surfaceHeight: Int,
        maxDimension: Int = MAX_OUTPUT_DIMENSION_PX
    ): Pair<Int, Int>? {
        val baseW = when {
            videoWidth > 0 && videoHeight > 0 -> videoWidth
            surfaceWidth > 0 && surfaceHeight > 0 -> surfaceWidth
            else -> return null
        }
        val baseH = when {
            videoWidth > 0 && videoHeight > 0 -> videoHeight
            surfaceWidth > 0 && surfaceHeight > 0 -> surfaceHeight
            else -> return null
        }
        val safeMax = maxDimension.coerceAtLeast(16)
        val longest = maxOf(baseW, baseH)
        return if (longest <= safeMax) {
            baseW to baseH
        } else {
            val scale = safeMax.toFloat() / longest.toFloat()
            val outW = (baseW * scale).roundToInt().coerceIn(16, safeMax)
            val outH = (baseH * scale).roundToInt().coerceIn(16, safeMax)
            outW to outH
        }
    }

    fun buildFileName(timestampMillis: Long = System.currentTimeMillis()): String {
        val formatter = SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US)
        return "MixVideo_${formatter.format(Date(timestampMillis))}.jpg"
    }

    fun canStartCapture(nowUptimeMs: Long = SystemClock.uptimeMillis()): Boolean {
        if (isCapturing.get()) return false
        val last = lastCaptureCompletedAtMs.get()
        return last == 0L || (nowUptimeMs - last) >= DUPLICATE_COOLDOWN_MS
    }

    suspend fun captureAndSaveToGallery(
        context: Context,
        playerRootView: View?,
        videoUriString: String,
        currentPositionMs: Long,
        videoWidth: Int,
        videoHeight: Int
    ): VideoScreenshotResult {
        val now = SystemClock.uptimeMillis()
        if (!canStartCapture(now) || !isCapturing.compareAndSet(false, true)) {
            return VideoScreenshotResult.DuplicateIgnored
        }

        var capturedBitmap: Bitmap? = null
        try {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                val granted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.WRITE_EXTERNAL_STORAGE
                ) == PackageManager.PERMISSION_GRANTED
                if (!granted) {
                    return VideoScreenshotResult.Failure("Storage permission required to save screenshot")
                }
            }

            // 1. Try direct hardware-surface / TextureView frame capture (exact displayed frame)
            capturedBitmap = captureFromViewHierarchy(
                root = playerRootView,
                videoWidth = videoWidth,
                videoHeight = videoHeight
            )

            // 2. Fallback to exact frame extraction via MediaMetadataRetriever for local media
            if (capturedBitmap == null && SeekPreviewMath.isLocalMediaSource(videoUriString)) {
                capturedBitmap = withContext(Dispatchers.IO) {
                    extractExactFrameFallback(
                        context = context.applicationContext,
                        videoUriString = videoUriString,
                        positionMs = currentPositionMs
                    )
                }
            }

            val bitmap = capturedBitmap
                ?: return VideoScreenshotResult.Failure("Could not capture current video frame")

            val fileName = buildFileName()
            val savedUri = withContext(Dispatchers.IO) {
                saveBitmapToGallery(
                    context = context.applicationContext,
                    bitmap = bitmap,
                    fileName = fileName
                )
            }

            return if (savedUri != null) {
                VideoScreenshotResult.Success(displayName = fileName, uri = savedUri)
            } else {
                VideoScreenshotResult.Failure("Could not save screenshot to Gallery")
            }
        } catch (e: Exception) {
            return VideoScreenshotResult.Failure(e.localizedMessage ?: "Screenshot failed")
        } finally {
            capturedBitmap?.let { bmp ->
                if (!bmp.isRecycled) {
                    bmp.recycle()
                }
            }
            lastCaptureCompletedAtMs.set(SystemClock.uptimeMillis())
            isCapturing.set(false)
        }
    }

    private suspend fun captureFromViewHierarchy(
        root: View?,
        videoWidth: Int,
        videoHeight: Int
    ): Bitmap? {
        if (root == null) return null

        // TextureView captures synchronously on main thread and preserves crispness
        val textureView = findFirstViewOfType<TextureView>(root)
        if (textureView != null && textureView.isAvailable && textureView.width > 0 && textureView.height > 0) {
            val dims = resolveScreenshotDimensions(
                videoWidth = videoWidth,
                videoHeight = videoHeight,
                surfaceWidth = textureView.width,
                surfaceHeight = textureView.height
            ) ?: return null
            val bmp = withContext(Dispatchers.Main.immediate) {
                runCatching { textureView.getBitmap(dims.first, dims.second) }.getOrNull()
            }
            if (bmp != null) return bmp
        }

        // SurfaceView (default for Media3 PlayerView & LibVLC) via PixelCopy on API 26+
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val surfaceView = findBestSurfaceView(root)
            if (surfaceView != null &&
                surfaceView.width > 0 &&
                surfaceView.height > 0 &&
                surfaceView.holder?.surface?.isValid == true
            ) {
                val dims = resolveScreenshotDimensions(
                    videoWidth = videoWidth,
                    videoHeight = videoHeight,
                    surfaceWidth = surfaceView.width,
                    surfaceHeight = surfaceView.height
                ) ?: return null
                return copySurfaceBitmap(surfaceView, dims.first, dims.second)
            }
        }

        return null
    }

    private fun findBestSurfaceView(root: View): SurfaceView? {
        val candidates = ArrayList<SurfaceView>()
        collectViewsOfType(root, SurfaceView::class.java, candidates)
        return candidates
            .filter { it.visibility == View.VISIBLE && it.width > 0 && it.height > 0 }
            .maxByOrNull { it.width.toLong() * it.height.toLong() }
    }

    private inline fun <reified T : View> findFirstViewOfType(root: View): T? {
        val list = ArrayList<T>()
        collectViewsOfType(root, T::class.java, list)
        return list.firstOrNull { it.visibility == View.VISIBLE && it.width > 0 && it.height > 0 }
    }

    private fun <T : View> collectViewsOfType(node: View, clazz: Class<T>, out: MutableList<T>) {
        if (clazz.isInstance(node)) {
            @Suppress("UNCHECKED_CAST")
            out.add(node as T)
        }
        if (node is ViewGroup) {
            for (i in 0 until node.childCount) {
                collectViewsOfType(node.getChildAt(i), clazz, out)
            }
        }
    }

    private suspend fun copySurfaceBitmap(
        surfaceView: SurfaceView,
        targetWidth: Int,
        targetHeight: Int
    ): Bitmap? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return null
        val bitmap = try {
            Bitmap.createBitmap(targetWidth, targetHeight, Bitmap.Config.ARGB_8888)
        } catch (_: OutOfMemoryError) {
            return null
        }

        return suspendCancellableCoroutine { cont ->
            val thread = HandlerThread("MixVideoPixelCopy").apply { start() }
            val handler = Handler(thread.looper)

            fun cleanupThread() {
                runCatching { thread.quitSafely() }
            }

            cont.invokeOnCancellation {
                cleanupThread()
            }

            try {
                PixelCopy.request(
                    surfaceView,
                    bitmap,
                    { copyResult ->
                        cleanupThread()
                        if (cont.isActive) {
                            if (copyResult == PixelCopy.SUCCESS) {
                                cont.resume(bitmap)
                            } else {
                                if (!bitmap.isRecycled) bitmap.recycle()
                                cont.resume(null)
                            }
                        } else {
                            if (!bitmap.isRecycled) bitmap.recycle()
                        }
                    },
                    handler
                )
            } catch (_: Exception) {
                cleanupThread()
                if (!bitmap.isRecycled) bitmap.recycle()
                if (cont.isActive) {
                    cont.resume(null)
                }
            }
        }
    }

    private fun extractExactFrameFallback(
        context: Context,
        videoUriString: String,
        positionMs: Long
    ): Bitmap? {
        val mmr = MediaMetadataRetriever()
        return try {
            when {
                videoUriString.startsWith("content://", ignoreCase = true) -> {
                    mmr.setDataSource(context, Uri.parse(videoUriString))
                }
                videoUriString.startsWith("file://", ignoreCase = true) -> {
                    val path = Uri.parse(videoUriString).path ?: return null
                    mmr.setDataSource(path)
                }
                else -> mmr.setDataSource(videoUriString)
            }
            val timeUs = positionMs.coerceAtLeast(0L) * 1000L
            mmr.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST)
                ?: mmr.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
        } catch (_: Exception) {
            null
        } finally {
            runCatching { mmr.release() }
        }
    }

    private fun saveBitmapToGallery(
        context: Context,
        bitmap: Bitmap,
        fileName: String
    ): Uri? {
        val resolver = context.contentResolver
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                put(
                    MediaStore.Images.Media.RELATIVE_PATH,
                    "${Environment.DIRECTORY_PICTURES}/$GALLERY_FOLDER"
                )
                put(MediaStore.Images.Media.WIDTH, bitmap.width)
                put(MediaStore.Images.Media.HEIGHT, bitmap.height)
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: return null
            val ok = try {
                resolver.openOutputStream(uri)?.use { out ->
                    bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
                } == true
            } catch (_: Exception) {
                false
            }
            if (ok) {
                val finalizeValues = ContentValues().apply {
                    put(MediaStore.Images.Media.IS_PENDING, 0)
                }
                runCatching { resolver.update(uri, finalizeValues, null, null) }
                uri
            } else {
                runCatching { resolver.delete(uri, null, null) }
                null
            }
        } else {
            @Suppress("DEPRECATION")
            val picturesDir = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
                GALLERY_FOLDER
            )
            if (!picturesDir.exists() && !picturesDir.mkdirs()) {
                return null
            }
            val destFile = File(picturesDir, fileName)
            val ok = try {
                FileOutputStream(destFile).use { out ->
                    bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
                }
            } catch (_: Exception) {
                runCatching { destFile.delete() }
                false
            }
            if (!ok) return null
            MediaScannerConnection.scanFile(
                context,
                arrayOf(destFile.absolutePath),
                arrayOf("image/jpeg"),
                null
            )
            Uri.fromFile(destFile)
        }
    }
}
