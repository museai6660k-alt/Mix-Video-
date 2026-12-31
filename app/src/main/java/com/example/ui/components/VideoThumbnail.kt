package com.example.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.data.model.VideoItem
import com.example.ui.theme.MixBlue
import com.example.util.ThumbnailManager

private val ThumbnailPlaceholderBrush = Brush.linearGradient(
    colors = listOf(
        Color(0xFF1E2638),
        Color(0xFF0F1522),
        Color(0xFF070B14)
    )
)
private val PlaceholderCircleColor = Color.Black.copy(alpha = 0.5f)

@Composable
fun VideoThumbnail(
    video: VideoItem,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val refreshGen by ThumbnailManager.refreshGeneration.collectAsState()
    // Fast path: synchronous cached ImageBitmap lookup (0ms delay, zero wrapper allocation)
    var imageBitmap by remember(video.uri, refreshGen) {
        mutableStateOf<ImageBitmap?>(ThumbnailManager.getCachedImageBitmap(video.uri))
    }

    LaunchedEffect(video.uri, video.sizeBytes, video.durationMs, refreshGen) {
        if (imageBitmap == null) {
            val loaded = ThumbnailManager.loadThumbnail(
                context = context,
                uriString = video.uri,
                targetWidth = 256,
                targetHeight = 144
            )
            if (loaded != null) {
                imageBitmap = ThumbnailManager.getCachedImageBitmap(video.uri)
            }
        }
    }

    Box(
        modifier = modifier.background(ThumbnailPlaceholderBrush),
        contentAlignment = Alignment.Center
    ) {
        val currentImage = imageBitmap
        if (currentImage != null) {
            Image(
                bitmap = currentImage,
                contentDescription = video.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            // Sleek cinematic placeholder
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .background(PlaceholderCircleColor, shape = CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = null,
                    tint = MixBlue,
                    modifier = Modifier.size(24.dp)
                )
            }
        }
    }
}
