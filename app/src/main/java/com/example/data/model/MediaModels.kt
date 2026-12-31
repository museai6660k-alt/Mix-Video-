package com.example.data.model

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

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
    val resolution: String
        get() = when {
            width >= 3840 || height >= 2160 -> "4K UHD"
            width >= 2560 || height >= 1440 -> "2K QHD"
            width >= 1920 || height >= 1080 -> "1080p FHD"
            width >= 1280 || height >= 720 -> "720p HD"
            width > 0 && height > 0 -> "${width}x${height}"
            else -> "HD"
        }

    val isHdr: Boolean
        get() = resolution.contains("4K") || resolution.contains("2K")

    val formattedDuration: String
        get() = formatDuration(durationMs)

    val formattedSize: String
        get() = formatFileSize(sizeBytes)

    val formattedDate: String
        get() {
            if (dateAdded <= 0) return "Recent"
            val sdf = SimpleDateFormat("MMM dd, yyyy", Locale.getDefault())
            return sdf.format(Date(dateAdded * 1000L))
        }
}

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
    val formattedDuration: String
        get() = formatDuration(durationMs)

    val formattedArtist: String
        get() = if (artist.isBlank() || artist.equals("<unknown>", ignoreCase = true)) "Unknown Artist" else artist
}

fun formatDuration(durationMs: Long): String {
    if (durationMs <= 0) return "00:00"
    val totalSeconds = durationMs / 1000
    val seconds = totalSeconds % 60
    val minutes = (totalSeconds / 60) % 60
    val hours = totalSeconds / 3600
    return if (hours > 0) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%02d:%02d", minutes, seconds)
    }
}

fun formatFileSize(bytes: Long): String {
    if (bytes <= 0) return "0 B"
    val kb = bytes / 1024.0
    val mb = kb / 1024.0
    val gb = mb / 1024.0
    return when {
        gb >= 1.0 -> String.format(Locale.US, "%.1f GB", gb)
        mb >= 1.0 -> String.format(Locale.US, "%.1f MB", mb)
        kb >= 1.0 -> String.format(Locale.US, "%.1f KB", kb)
        else -> "$bytes B"
    }
}

data class VideoFolder(
    val id: String,
    val name: String,
    val path: String = "",
    val videoCount: Int = 0,
    val totalSizeBytes: Long = 0L,
    val latestVideo: VideoItem? = null
) {
    val formattedSize: String
        get() = formatFileSize(totalSizeBytes)
}
