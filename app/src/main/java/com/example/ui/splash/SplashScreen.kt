package com.example.ui.splash

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.LocalThemeColors
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

const val SPLASH_DURATION_MS = 4000L

@Composable
fun SplashScreen(
    onFinishSplash: () -> Unit,
    modifier: Modifier = Modifier
) {
    val theme = LocalThemeColors.current
    val strings = com.example.ui.language.LocalAppStrings.current
    val scale = remember { Animatable(0.92f) }
    val ambientShadow = remember(theme.primary) { theme.primary.copy(alpha = 0.35f) }
    val spotShadow = remember(theme.primary) { theme.primary.copy(alpha = 0.45f) }

    LaunchedEffect(Unit) {
        coroutineScope {
            launch {
                scale.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing)
                )
            }
            delay(SPLASH_DURATION_MS)
        }
        onFinishSplash()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(theme.background)
            .testTag("splash_screen"),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.graphicsLayer {
                val s = scale.value
                scaleX = s
                scaleY = s
            }
        ) {
            // Existing Mix Video brand logo
            Box(
                modifier = Modifier
                    .size(78.dp)
                    .then(
                        if (theme.isPremiumLight) {
                            Modifier.graphicsLayer {
                                shadowElevation = 18f
                                shape = CircleShape
                                ambientShadowColor = ambientShadow
                                spotShadowColor = spotShadow
                            }
                        } else Modifier
                    )
                    .clip(CircleShape)
                    .background(theme.primary)
                    .testTag("splash_logo_icon"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = strings.appName,
                    tint = Color.White,
                    modifier = Modifier.size(44.dp)
                )
            }

            Spacer(modifier = Modifier.height(20.dp))

            Text(
                text = strings.appName,
                color = theme.textPrimary,
                fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.3).sp
            )

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = strings.mediaPlayerSubtitle,
                color = theme.textSecondary,
                fontFamily = com.example.ui.theme.LocalAppFontFamily.current,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 0.4.sp,
                modifier = Modifier.testTag("splash_subtitle")
            )
        }
    }
}
