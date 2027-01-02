package com.example.data.model

import androidx.compose.runtime.Immutable
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val DateFormatterLocal = object : ThreadLocal<SimpleDateFormat>() {
    override fun initialValue(): SimpleDateFormat = SimpleDateFormat("MMM dd, yyyy", Locale.getDefault())
}

@Immutable
data class VideoItem(
    val id: Long,
    val uri: String,
    val title: String,
    val displayName: String,
    val durationMs: Long,
    val sizeBytes: Long,
    val width: Int,
    val height: Int,
    val dateAdded: Long,
    val path: String = "",
    val bucketId: String = "",
    val bucketName: String = "",
    val isSample: Boolean = false,
    val isFavorite: Boolean = false,
    val lastPositionMs: Long = 0L
) {
    val resolution: String by lazy(LazyThreadSafetyMode.PUBLICATION) {
        when {
            width >= 3840 || height >= 2160 -> "4K UHD"
            width >= 2560 || height >= 1440 -> "2K QHD"
            width >= 1920 || height >= 1080 -> "1080p FHD"
            width >= 1280 || height >= 720 -> "720p HD"
            width > 0 && height > 0 -> "${width}x${height}"
            else -> "HD"
        }
    }

    val isHdr: Boolean
        get() = width >= 2560 || height >= 1440

    val formattedDuration: String by lazy(LazyThreadSafetyMode.PUBLICATION) {
        formatDuration(durationMs)
    }

    val formattedSize: String by lazy(LazyThreadSafetyMode.PUBLICATION) {
        formatFileSize(sizeBytes)
    }

    val formattedDate: String by lazy(LazyThreadSafetyMode.PUBLICATION) {
        if (dateAdded <= 0) return@lazy "Recent"
        DateFormatterLocal.get()?.format(Date(dateAdded * 1000L)) ?: "Recent"
    }
}

@Immutable
data class AudioItem(
    val id: Long,
    val uri: String,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val sizeBytes: Long,
    val dateAdded: Long,
    val albumArtUri: String? = null,
    val isSample: Boolean = false,
    val isFavorite: Boolean = false,
    val displayName: String = "",
    val path: String = ""
) {
    val formattedDuration: String by lazy(LazyThreadSafetyMode.PUBLICATION) {
        formatDuration(durationMs)
    }

    val formattedArtist: String by lazy(LazyThreadSafetyMode.PUBLICATION) {
        if (artist.isBlank() || artist.equals("<unknown>", ignoreCase = true)) "Unknown Artist" else artist
    }
}

fun formatDuration(durationMs: Long): String {
    if (durationMs <= 0) return "00:00"
    val totalSeconds = durationMs / 1000L
    val seconds = (totalSeconds % 60L).toInt()
    val minutes = ((totalSeconds / 60L) % 60L).toInt()
    val hours = totalSeconds / 3600L
    return if (hours > 0L) {
        buildString(10) {
            append(hours)
            append(':')
            if (minutes < 10) append('0')
            append(minutes)
            append(':')
            if (seconds < 10) append('0')
            append(seconds)
        }
    } else {
        buildString(5) {
            if (minutes < 10) append('0')
            append(minutes)
            append(':')
            if (seconds < 10) append('0')
            append(seconds)
        }
    }
}

private fun formatTenths(value: Double, unit: String): String {
    val scaled = Math.round(value * 10.0)
    val whole = scaled / 10L
    val frac = scaled % 10L
    return buildString(12) {
        append(whole)
        append('.')
        append(frac)
        append(' ')
        append(unit)
    }
}

fun formatFileSize(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    return when {
        bytes >= 1_073_741_824L -> formatTenths(bytes / 1_073_741_824.0, "GB")
        bytes >= 1_048_576L -> formatTenths(bytes / 1_048_576.0, "MB")
        bytes >= 1_024L -> formatTenths(bytes / 1_024.0, "KB")
        else -> "$bytes B"
    }
}

@Immutable
data class VideoFolder(
    val id: String,
    val name: String,
    val path: String = "",
    val videoCount: Int = 0,
    val totalSizeBytes: Long = 0L,
    val latestVideo: VideoItem? = null
) {
    val formattedSize: String by lazy(LazyThreadSafetyMode.PUBLICATION) {
        formatFileSize(totalSizeBytes)
    }
}
