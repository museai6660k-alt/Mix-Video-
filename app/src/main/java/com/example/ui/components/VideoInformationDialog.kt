package com.example.ui.components

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Icon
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.data.model.VideoItem
import com.example.data.model.formatDuration
import com.example.playback.DetectedStreamInfo
import com.example.playback.MediaCodecCapabilityInspector
import com.example.ui.player.PlayerPanelBackgroundColor
import com.example.ui.player.PlayerPanelBorder
import com.example.ui.player.PlayerPanelGlassSheen
import com.example.ui.theme.LocalThemeColors
import com.example.ui.theme.MixBlue
import com.example.ui.theme.Press3DStyle
import com.example.ui.theme.panel3DEnter
import com.example.ui.theme.press3D
import com.example.ui.theme.resolveVideoInfoDialogColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class StreamDetail(
    val title: String,
    val type: String,
    val profile: String? = null,
    val resolution: String? = null,
    val frameRate: String? = null,
    val codec: String? = null,
    val bitDepth: String? = null,
    val dynamicRange: String? = null,
    val colorSpace: String? = null,
    val language: String? = null,
    val bitrate: String? = null,
    val channels: String? = null,
    val sampleRate: String? = null,
    val decoderSupport: String? = null
)

data class VideoMetadataDetails(
    val fileName: String,
    val format: String,
    val resolution: String,
    val duration: String,
    val size: String,
    val path: String,
    val frameRate: String,
    val bitrate: String,
    val date: String,
    val dynamicRange: String? = null,
    val activeDecoder: String? = null,
    val streams: List<StreamDetail>
)

private const val NOT_AVAILABLE = "Not available"

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VideoInformationDialog(
    video: VideoItem,
    liveStreams: List<DetectedStreamInfo> = emptyList(),
    activeDecoderLabel: String? = null,
    onDismiss: () -> Unit,
    playerGlassStyle: Boolean = false
) {
    val context = LocalContext.current
    var details by remember(video.uri) {
        val realFileName = resolveVideoFileName(video)
        val initialExt = com.example.playback.MediaFormatCatalog.extractExtension(
            video.displayName.ifBlank { video.path.ifBlank { video.title } }
        )
        val initialSpec = com.example.playback.MediaFormatCatalog.findContainerByExtension(initialExt)
        val initialFormat = when {
            initialSpec != null && !initialSpec.primaryMime.isNullOrBlank() ->
                "${initialSpec.name} (${initialSpec.primaryMime})"
            initialSpec != null -> initialSpec.name
            initialExt.isNotBlank() -> initialExt.uppercase(Locale.US)
            else -> NOT_AVAILABLE
        }
        mutableStateOf(
            VideoMetadataDetails(
                fileName = realFileName,
                format = initialFormat,
                resolution = formatRealResolution(video.width, video.height),
                duration = formatRealDuration(video.durationMs),
                size = formatFileSize(video.sizeBytes),
                path = resolveVideoPath(video),
                frameRate = NOT_AVAILABLE,
                bitrate = NOT_AVAILABLE,
                date = formatDate(video.dateAdded),
                activeDecoder = activeDecoderLabel,
                streams = emptyList()
            )
        )
    }

    var isMoreExpanded by remember { mutableStateOf(false) }

    LaunchedEffect(video.uri, liveStreams, activeDecoderLabel) {
        val loaded = withContext(Dispatchers.IO) {
            extractVideoMetadata(context, video, liveStreams, activeDecoderLabel)
        }
        details = loaded
    }

    if (playerGlassStyle) {
        BackHandler(onBack = onDismiss)
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTapGestures { onDismiss() }
                }
                .testTag("video_info_dialog_backdrop")
        ) {
            val isLandscape = maxWidth > maxHeight
            val density = LocalDensity.current
            val layoutDirection = LocalLayoutDirection.current
            val navRight = with(density) { WindowInsets.navigationBarsIgnoringVisibility.getRight(density, layoutDirection).toDp() }
            val cutoutRight = with(density) { WindowInsets.displayCutout.getRight(density, layoutDirection).toDp() }
            val cutoutTop = with(density) { WindowInsets.displayCutout.getTop(density).toDp() }
            val cutoutBottom = with(density) { WindowInsets.displayCutout.getBottom(density).toDp() }
            val topInset = with(density) { WindowInsets.statusBarsIgnoringVisibility.getTop(density).toDp() }
            val bottomInset = with(density) { WindowInsets.navigationBarsIgnoringVisibility.getBottom(density).toDp() }

            if (!isLandscape) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0x40000000))
                )
            }

            val cardModifier = if (isLandscape) {
                val panelWidth = minOf(maxWidth * 0.45f, 380.dp).coerceAtLeast(310.dp)
                val panelEndMargin = maxOf(10.dp, navRight, cutoutRight)
                val panelTopMargin = maxOf(10.dp, topInset)
                val panelBottomMargin = maxOf(10.dp, bottomInset)
                val maxCardHeight = (maxHeight - panelTopMargin - panelBottomMargin).coerceAtLeast(200.dp)

                Modifier
                    .align(Alignment.CenterEnd)
                    .padding(
                        top = panelTopMargin,
                        bottom = panelBottomMargin,
                        end = panelEndMargin
                    )
                    .width(panelWidth)
                    .heightIn(max = maxCardHeight)
            } else {
                val safeTopMargin = maxOf(20.dp, topInset + 8.dp, cutoutTop + 8.dp)
                val safeBottomMargin = maxOf(20.dp, bottomInset + 8.dp, cutoutBottom + 8.dp)
                val availableHeight = (maxHeight - safeTopMargin - safeBottomMargin).coerceAtLeast(220.dp)
                val maxPortraitHeight = minOf(
                    availableHeight,
                    maxHeight * 0.78f
                ).coerceAtLeast(220.dp)

                Modifier
                    .align(Alignment.Center)
                    .padding(start = 20.dp, end = 20.dp, top = safeTopMargin, bottom = safeBottomMargin)
                    .widthIn(max = 420.dp)
                    .fillMaxWidth()
                    .heightIn(max = maxPortraitHeight)
            }

            val dialogShape = RoundedCornerShape(16.dp)
            Box(
                modifier = cardModifier
                    .panel3DEnter()
                    .testTag("video_info_dialog_container")
                    .clip(dialogShape)
                    .background(PlayerPanelBackgroundColor)
                    .background(PlayerPanelGlassSheen)
                    .border(1.dp, PlayerPanelBorder, dialogShape)
                    .pointerInput(Unit) {
                        detectTapGestures { }
                    }
                    .padding(20.dp)
            ) {
                VideoInformationContent(
                    details = details,
                    isMoreExpanded = isMoreExpanded,
                    onToggleMore = { isMoreExpanded = !isMoreExpanded },
                    accentColor = MixBlue,
                    primaryTextColor = Color.White,
                    secondaryTextColor = Color.White.copy(alpha = 0.65f),
                    onDismiss = onDismiss
                )
            }
        }
        return
    }

    Dialog(onDismissRequest = onDismiss) {
        val theme = LocalThemeColors.current
        val dialogColors = remember(theme) { resolveVideoInfoDialogColors(theme) }

        val cornerRadius = if (theme.isPremiumLight) 24.dp else 20.dp
        val dialogShape = RoundedCornerShape(cornerRadius)

        Box(
            modifier = Modifier
                .panel3DEnter()
                .testTag("video_info_dialog_container")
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
            VideoInformationContent(
                details = details,
                isMoreExpanded = isMoreExpanded,
                onToggleMore = { isMoreExpanded = !isMoreExpanded },
                accentColor = dialogColors.accent,
                primaryTextColor = dialogColors.primaryText,
                secondaryTextColor = dialogColors.secondaryText,
                onDismiss = onDismiss
            )
        }
    }
}

@Composable
private fun VideoInformationContent(
    details: VideoMetadataDetails,
    isMoreExpanded: Boolean,
    onToggleMore: () -> Unit,
    accentColor: Color,
    primaryTextColor: Color,
    secondaryTextColor: Color,
    onDismiss: () -> Unit
) {
    val strings = com.example.ui.language.LocalAppStrings.current

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
    ) {
        Text(
            text = strings.information,
            color = accentColor,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold
        )

        Spacer(modifier = Modifier.height(18.dp))

        // Core Metadata Key-Value pairs
        InfoRow(label = "File name", value = details.fileName, labelColor = secondaryTextColor, valueColor = primaryTextColor)
        InfoRow(label = strings.infoFormat, value = details.format, labelColor = secondaryTextColor, valueColor = primaryTextColor)
        InfoRow(label = strings.infoResolution, value = details.resolution, labelColor = secondaryTextColor, valueColor = primaryTextColor)
        InfoRow(label = strings.infoDuration, value = details.duration, labelColor = secondaryTextColor, valueColor = primaryTextColor)
        InfoRow(label = strings.infoSize, value = details.size, labelColor = secondaryTextColor, valueColor = primaryTextColor)
        InfoRow(label = strings.infoPath, value = details.path, labelColor = secondaryTextColor, valueColor = primaryTextColor)
        InfoRow(label = strings.infoFrameRate, value = details.frameRate, labelColor = secondaryTextColor, valueColor = primaryTextColor)
        InfoRow(label = strings.infoBitrate, value = details.bitrate, labelColor = secondaryTextColor, valueColor = primaryTextColor)
        details.dynamicRange?.let {
            InfoRow(label = strings.infoColorRange, value = it, labelColor = secondaryTextColor, valueColor = primaryTextColor)
        }
        details.activeDecoder?.let {
            InfoRow(label = strings.infoDecoder, value = it, labelColor = secondaryTextColor, valueColor = primaryTextColor)
        }
        InfoRow(label = strings.infoDate, value = details.date, labelColor = secondaryTextColor, valueColor = primaryTextColor)

        Spacer(modifier = Modifier.height(10.dp))

        // Expandable "More" section shown only when real stream metadata is available
        if (details.streams.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .press3D(style = Press3DStyle.BUTTON)
                    .testTag("video_info_more_toggle")
                    .clickable { onToggleMore() }
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = strings.more,
                    color = accentColor,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                    imageVector = if (isMoreExpanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                    contentDescription = if (isMoreExpanded) strings.collapse else strings.expand,
                    tint = accentColor
                )
            }
        }

        AnimatedVisibility(
            visible = isMoreExpanded && details.streams.isNotEmpty(),
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                details.streams.forEach { stream ->
                    Column {
                        Text(
                            text = stream.title,
                            color = primaryTextColor,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(6.dp))

                        InfoRow(label = strings.infoType, value = stream.type, labelColor = secondaryTextColor, valueColor = primaryTextColor)
                        stream.codec?.let { InfoRow(label = strings.infoCodec, value = it, labelColor = secondaryTextColor, valueColor = primaryTextColor) }
                        stream.profile?.let { InfoRow(label = strings.infoProfile, value = it, labelColor = secondaryTextColor, valueColor = primaryTextColor) }
                        stream.resolution?.let { InfoRow(label = strings.infoResolution, value = it, labelColor = secondaryTextColor, valueColor = primaryTextColor) }
                        stream.frameRate?.let { InfoRow(label = strings.infoFrameRate, value = it, labelColor = secondaryTextColor, valueColor = primaryTextColor) }
                        stream.bitDepth?.let { InfoRow(label = strings.infoBitDepth, value = it, labelColor = secondaryTextColor, valueColor = primaryTextColor) }
                        stream.dynamicRange?.let { InfoRow(label = strings.infoDynamicRange, value = it, labelColor = secondaryTextColor, valueColor = primaryTextColor) }
                        stream.colorSpace?.let { InfoRow(label = strings.infoColorSpace, value = it, labelColor = secondaryTextColor, valueColor = primaryTextColor) }
                        stream.language?.let { InfoRow(label = strings.infoLanguage, value = it, labelColor = secondaryTextColor, valueColor = primaryTextColor) }
                        stream.bitrate?.let { InfoRow(label = strings.infoBitrate, value = it, labelColor = secondaryTextColor, valueColor = primaryTextColor) }
                        stream.channels?.let { InfoRow(label = strings.infoChannels, value = it, labelColor = secondaryTextColor, valueColor = primaryTextColor) }
                        stream.sampleRate?.let { InfoRow(label = strings.infoSampleRate, value = it, labelColor = secondaryTextColor, valueColor = primaryTextColor) }
                        stream.decoderSupport?.let { InfoRow(label = strings.infoCapability, value = it, labelColor = secondaryTextColor, valueColor = primaryTextColor) }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier
                    .press3D(style = Press3DStyle.BUTTON)
                    .testTag("video_info_close_button")
            ) {
                Text(
                    text = strings.closeCaps,
                    color = accentColor,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun InfoRow(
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

private fun resolveVideoFileName(video: VideoItem): String {
    return video.displayName.trim()
        .ifBlank { video.path.substringAfterLast('/').trim() }
        .ifBlank { video.title.trim() }
        .ifBlank { NOT_AVAILABLE }
}

private fun resolveVideoPath(video: VideoItem): String {
    val cleanPath = video.path.trim()
    return when {
        cleanPath.isNotBlank() && !cleanPath.startsWith("vault://") -> {
            cleanPath.substringBeforeLast('/').ifBlank { cleanPath }
        }
        video.bucketName.isNotBlank() -> video.bucketName.trim()
        else -> NOT_AVAILABLE
    }
}

private fun formatRealResolution(width: Int, height: Int): String {
    return if (width > 0 && height > 0) "${width}x${height}" else NOT_AVAILABLE
}

private fun formatRealDuration(durationMs: Long): String {
    return if (durationMs > 0L) formatDuration(durationMs) else NOT_AVAILABLE
}

private fun formatFileSize(bytes: Long): String {
    if (bytes <= 0L) return NOT_AVAILABLE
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

private fun formatDate(timestampSeconds: Long): String {
    if (timestampSeconds <= 0L) return NOT_AVAILABLE
    val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
    return sdf.format(Date(timestampSeconds * 1000L))
}

private fun extractVideoMetadata(
    context: Context,
    video: VideoItem,
    liveStreams: List<DetectedStreamInfo>,
    activeDecoderLabel: String?
): VideoMetadataDetails {
    val inspected = MediaCodecCapabilityInspector.inspectMedia(
        context = context,
        uriString = video.uri,
        titleHint = video.displayName.ifBlank { video.path.ifBlank { video.title } },
        fallbackWidth = video.width,
        fallbackHeight = video.height,
        fallbackDurationMs = video.durationMs
    )

    val chosenStreams = if (liveStreams.isNotEmpty()) liveStreams else inspected.streams
    val mappedStreams = chosenStreams.map { s ->
        StreamDetail(
            title = s.title,
            type = if (s.isVideo) "video" else "audio",
            profile = s.profileLevel,
            resolution = s.resolution,
            frameRate = s.frameRate,
            codec = s.codecName,
            bitDepth = s.bitDepth,
            dynamicRange = s.dynamicRange,
            colorSpace = s.colorSpace,
            language = s.language,
            bitrate = s.bitrate,
            channels = s.channels,
            sampleRate = s.sampleRate,
            decoderSupport = s.decoderSupport
        )
    }

    val videoStream = chosenStreams.firstOrNull { it.isVideo }
    val rangeSummary = listOfNotNull(
        videoStream?.dynamicRange ?: inspected.dynamicRangeLabel,
        videoStream?.bitDepth ?: inspected.bitDepthLabel,
        videoStream?.colorSpace ?: inspected.colorSpaceLabel
    ).distinct().joinToString(" • ").takeIf { it.isNotBlank() }

    val resStr = when {
        inspected.width > 0 && inspected.height > 0 -> "${inspected.width}x${inspected.height}"
        !videoStream?.resolution.isNullOrBlank() -> videoStream!!.resolution!!
        else -> formatRealResolution(video.width, video.height)
    }
    val formatStr = when {
        inspected.containerLabel.isNotBlank() && !inspected.containerMime.isNullOrBlank() ->
            "${inspected.containerLabel} (${inspected.containerMime})"
        inspected.containerLabel.isNotBlank() -> inspected.containerLabel
        !inspected.containerMime.isNullOrBlank() -> inspected.containerMime!!
        else -> NOT_AVAILABLE
    }
    val frameRateStr = (videoStream?.frameRate ?: inspected.frameRateLabel)
        ?.takeIf { it.isNotBlank() }
        ?: NOT_AVAILABLE
    val bitrateStr = (videoStream?.bitrate ?: inspected.overallBitrateLabel)
        ?.takeIf { it.isNotBlank() }
        ?: NOT_AVAILABLE
    val finalDate = inspected.dateLabel?.takeIf { it.isNotBlank() } ?: formatDate(video.dateAdded)

    return VideoMetadataDetails(
        fileName = resolveVideoFileName(video),
        format = formatStr,
        resolution = resStr,
        duration = formatRealDuration(inspected.durationMs),
        size = formatFileSize(video.sizeBytes),
        path = resolveVideoPath(video),
        frameRate = frameRateStr,
        bitrate = bitrateStr,
        date = finalDate,
        dynamicRange = rangeSummary,
        activeDecoder = activeDecoderLabel?.takeIf { it.isNotBlank() },
        streams = mappedStreams
    )
}
