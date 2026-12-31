package com.example.ui.audio

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.webkit.MimeTypeMap
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.data.model.AudioItem
import com.example.data.model.formatDuration
import com.example.ui.language.LocalAppStrings
import com.example.ui.theme.LocalThemeColors
import com.example.ui.theme.Press3DStyle
import com.example.ui.theme.panel3DEnter
import com.example.ui.theme.press3D
import com.example.ui.theme.resolveVideoInfoDialogColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val AUDIO_NOT_AVAILABLE = "Not available"

data class AudioMetadataDetails(
    val fileName: String,
    val artist: String,
    val album: String,
    val format: String,
    val duration: String,
    val size: String,
    val bitrate: String,
    val sampleRate: String,
    val date: String
)

/**
 * Scrollable Audio Information dialog matching the VideoInformationDialog aesthetic,
 * loading detailed audio metadata off the main thread.
 */
@Composable
fun AudioInformationDialog(
    audio: AudioItem,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val realFileName = remember(audio.displayName, audio.path, audio.title) {
        resolveAudioFileName(audio)
    }
    val displayArtist = remember(audio.artist) {
        audio.artist.trim()
            .takeIf {
                it.isNotBlank() &&
                    !it.equals("<unknown>", ignoreCase = true) &&
                    !it.equals("Unknown Artist", ignoreCase = true)
            } ?: AUDIO_NOT_AVAILABLE
    }
    val displayAlbum = remember(audio.album) {
        audio.album.trim()
            .takeIf {
                it.isNotBlank() &&
                    !it.equals("<unknown>", ignoreCase = true) &&
                    !it.equals("Unknown Album", ignoreCase = true)
            } ?: AUDIO_NOT_AVAILABLE
    }

    var details by remember(audio.uri) {
        mutableStateOf(
            AudioMetadataDetails(
                fileName = realFileName,
                artist = displayArtist,
                album = displayAlbum,
                format = inferAudioFormat(context, audio),
                duration = formatAudioDuration(audio.durationMs),
                size = formatAudioSize(audio.sizeBytes),
                bitrate = AUDIO_NOT_AVAILABLE,
                sampleRate = AUDIO_NOT_AVAILABLE,
                date = formatAudioDate(audio.dateAdded)
            )
        )
    }

    LaunchedEffect(audio.uri) {
        val loaded = withContext(Dispatchers.IO) {
            extractAudioMetadata(context, audio, realFileName, displayArtist, displayAlbum)
        }
        details = loaded
    }

    Dialog(onDismissRequest = onDismiss) {
        val theme = LocalThemeColors.current
        val dialogColors = remember(theme) { resolveVideoInfoDialogColors(theme) }
        val cornerRadius = if (theme.isPremiumLight) 24.dp else 20.dp
        val dialogShape = RoundedCornerShape(cornerRadius)

        Box(
            modifier = Modifier
                .panel3DEnter()
                .testTag("audio_info_dialog_container")
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 20.dp)
                .shadow(
                    elevation = 16.dp,
                    shape = dialogShape,
                    ambientColor = dialogColors.shadowColor,
                    spotColor = dialogColors.shadowColor
                )
                .clip(dialogShape)
                .background(dialogColors.background)
                .border(1.dp, dialogColors.border, dialogShape)
                .padding(22.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                Text(
                    text = strings.audioInformation,
                    color = dialogColors.accent,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )

                Spacer(modifier = Modifier.height(18.dp))

                AudioInfoRow(label = "File name", value = details.fileName, labelColor = dialogColors.secondaryText, valueColor = dialogColors.primaryText)
                AudioInfoRow(label = strings.infoArtist, value = details.artist, labelColor = dialogColors.secondaryText, valueColor = dialogColors.primaryText)
                AudioInfoRow(label = strings.infoAlbum, value = details.album, labelColor = dialogColors.secondaryText, valueColor = dialogColors.primaryText)
                AudioInfoRow(label = strings.infoFormat, value = details.format, labelColor = dialogColors.secondaryText, valueColor = dialogColors.primaryText)
                AudioInfoRow(label = strings.infoDuration, value = details.duration, labelColor = dialogColors.secondaryText, valueColor = dialogColors.primaryText)
                AudioInfoRow(label = strings.infoSize, value = details.size, labelColor = dialogColors.secondaryText, valueColor = dialogColors.primaryText)
                AudioInfoRow(label = strings.infoBitrate, value = details.bitrate, labelColor = dialogColors.secondaryText, valueColor = dialogColors.primaryText)
                AudioInfoRow(label = strings.infoSampleRate, value = details.sampleRate, labelColor = dialogColors.secondaryText, valueColor = dialogColors.primaryText)
                AudioInfoRow(label = strings.infoDate, value = details.date, labelColor = dialogColors.secondaryText, valueColor = dialogColors.primaryText)

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .press3D(style = Press3DStyle.BUTTON)
                            .testTag("audio_info_close_button")
                    ) {
                        Text(
                            text = strings.closeCaps,
                            color = dialogColors.accent,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AudioInfoRow(
    label: String,
    value: String,
    labelColor: Color,
    valueColor: Color
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            color = labelColor,
            fontSize = 13.sp,
            fontWeight = FontWeight.Normal,
            modifier = Modifier.width(96.dp)
        )
        Text(
            text = value,
            color = valueColor,
            fontSize = 13.sp,
            fontWeight = FontWeight.Normal,
            modifier = Modifier.weight(1f)
        )
    }
}

private fun resolveAudioFileName(audio: AudioItem): String {
    return audio.displayName.trim()
        .ifBlank { audio.path.substringAfterLast('/').trim() }
        .ifBlank { audio.title.trim() }
        .ifBlank { AUDIO_NOT_AVAILABLE }
}

private fun formatAudioDuration(durationMs: Long): String {
    return if (durationMs > 0L) formatDuration(durationMs) else AUDIO_NOT_AVAILABLE
}

private fun formatAudioSize(bytes: Long): String {
    if (bytes <= 0L) return AUDIO_NOT_AVAILABLE
    val kb = bytes / 1024.0
    val mb = kb / 1024.0
    val gb = mb / 1024.0
    return when {
        gb >= 1.0 -> String.format(Locale.US, "%.2fGB", gb)
        mb >= 1.0 -> String.format(Locale.US, "%.2fMB", mb)
        kb >= 1.0 -> String.format(Locale.US, "%.1fKB", kb)
        else -> "$bytes B"
    }
}

private fun formatAudioDate(timestampSeconds: Long): String {
    if (timestampSeconds <= 0L) return AUDIO_NOT_AVAILABLE
    val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
    return sdf.format(Date(timestampSeconds * 1000L))
}

private fun inferAudioFormat(context: Context, audio: AudioItem): String {
    val parsed = runCatching { Uri.parse(audio.uri) }.getOrNull()
    if (parsed?.scheme.equals("content", ignoreCase = true)) {
        val resolverMime = runCatching { context.contentResolver.getType(parsed!!) }.getOrNull()
        if (!resolverMime.isNullOrBlank() && !resolverMime.equals("application/octet-stream", ignoreCase = true)) {
            return resolverMime
        }
    }
    val nameCandidate = audio.displayName.ifBlank { audio.path.ifBlank { audio.title } }
    val ext = nameCandidate.substringAfterLast('.', "").lowercase(Locale.US)
    if (ext.isNotEmpty()) {
        val mapped = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
        if (!mapped.isNullOrBlank()) return mapped
    }
    return AUDIO_NOT_AVAILABLE
}

private fun extractAudioMetadata(
    context: Context,
    audio: AudioItem,
    fileName: String,
    fallbackArtist: String,
    fallbackAlbum: String
): AudioMetadataDetails {
    var artist = fallbackArtist
    var album = fallbackAlbum
    var bitrateLabel: String? = null
    var sampleRateLabel: String? = null
    var resolvedMime = inferAudioFormat(context, audio)
    var durationMs = audio.durationMs

    val uri = runCatching { Uri.parse(audio.uri) }.getOrNull()
    val scheme = uri?.scheme?.lowercase(Locale.US)
    val rawFilePath = when {
        scheme == "file" -> uri?.path?.takeIf { it.isNotBlank() }
        scheme.isNullOrBlank() && audio.uri.startsWith("/") -> audio.uri
        else -> null
    }

    val retriever = MediaMetadataRetriever()
    try {
        if (rawFilePath != null) {
            retriever.setDataSource(rawFilePath)
        } else if (uri != null) {
            retriever.setDataSource(context, uri)
        }
        retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_MIMETYPE)
            ?.takeIf { it.isNotBlank() && !it.equals("application/octet-stream", ignoreCase = true) }
            ?.let { resolvedMime = it }
        retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)
            ?.toLongOrNull()
            ?.takeIf { it > 0L }
            ?.let { bitrateLabel = "${it / 1000L} kbps" }
        retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_SAMPLERATE)
            ?.toIntOrNull()
            ?.takeIf { it > 0 }
            ?.let { sampleRateLabel = "$it Hz" }
        if (artist == AUDIO_NOT_AVAILABLE) {
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                ?.trim()
                ?.takeIf { it.isNotBlank() && !it.equals("<unknown>", ignoreCase = true) }
                ?.let { artist = it }
        }
        if (album == AUDIO_NOT_AVAILABLE) {
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)
                ?.trim()
                ?.takeIf { it.isNotBlank() && !it.equals("<unknown>", ignoreCase = true) }
                ?.let { album = it }
        }
        if (durationMs <= 0L) {
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()
                ?.takeIf { it > 0L }
                ?.let { durationMs = it }
        }
    } catch (_: Throwable) {
        // Leave unavailable fields as "Not available".
    } finally {
        runCatching { retriever.release() }
    }

    if (bitrateLabel == null || sampleRateLabel == null || resolvedMime == AUDIO_NOT_AVAILABLE) {
        val extractor = MediaExtractor()
        try {
            if (rawFilePath != null) {
                extractor.setDataSource(rawFilePath)
            } else if (uri != null) {
                extractor.setDataSource(context, uri, null)
            }
            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val trackMime = runCatching { format.getString(MediaFormat.KEY_MIME) }.getOrNull() ?: continue
                if (!trackMime.startsWith("audio/")) continue
                if (resolvedMime == AUDIO_NOT_AVAILABLE) {
                    resolvedMime = trackMime
                }
                if (bitrateLabel == null && format.containsKey(MediaFormat.KEY_BIT_RATE)) {
                    runCatching { format.getInteger(MediaFormat.KEY_BIT_RATE) }.getOrNull()
                        ?.takeIf { it > 0 }
                        ?.let { bitrateLabel = "${it / 1000} kbps" }
                }
                if (sampleRateLabel == null && format.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                    runCatching { format.getInteger(MediaFormat.KEY_SAMPLE_RATE) }.getOrNull()
                        ?.takeIf { it > 0 }
                        ?.let { sampleRateLabel = "$it Hz" }
                }
                break
            }
        } catch (_: Throwable) {
            // Leave unavailable fields as "Not available".
        } finally {
            runCatching { extractor.release() }
        }
    }

    return AudioMetadataDetails(
        fileName = fileName,
        artist = artist,
        album = album,
        format = resolvedMime,
        duration = formatAudioDuration(durationMs),
        size = formatAudioSize(audio.sizeBytes),
        bitrate = bitrateLabel ?: AUDIO_NOT_AVAILABLE,
        sampleRate = sampleRateLabel ?: AUDIO_NOT_AVAILABLE,
        date = formatAudioDate(audio.dateAdded)
    )
}
