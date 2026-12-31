package com.example.ui.player

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.VideoItem
import com.example.ui.theme.MixVideoTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w360dp-h780dp-xxhdpi")
class PlayerPerformanceOptimizationTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun sampleVideo() = VideoItem(
        id = 101L,
        uri = "content://media/external/video/media/101",
        title = "Optimization Sample Video",
        displayName = "optimization_sample.mp4",
        durationMs = 120_000L,
        sizeBytes = 12_000_000L,
        width = 1920,
        height = 1080,
        dateAdded = 1700000000L
    )

    @Test
    fun `position ticks update timestamp without recomposing PlayerControlsOverlay root`() {
        var posMs by mutableLongStateOf(5_000L)
        val durMs by mutableLongStateOf(120_000L)
        var bufferedMs by mutableLongStateOf(15_000L)
        var outerRecomposeCount = 0

        composeRule.setContent {
            MixVideoTheme {
                Box(modifier = Modifier.size(width = 360.dp, height = 780.dp)) {
                    outerRecomposeCount++
                    PlayerControlsOverlay(
                        video = sampleVideo(),
                        isPlaying = true,
                        isBuffering = false,
                        currentPositionMs = 0L,
                        durationMs = 0L,
                        bufferedPositionMs = 0L,
                        positionMsProvider = { posMs },
                        durationMsProvider = { durMs },
                        bufferedPositionMsProvider = { bufferedMs },
                        isMuted = false,
                        isLocked = false,
                        playbackSpeed = 1.0f,
                        isFullscreen = false,
                        hasPrevious = true,
                        hasNext = true,
                        controlsVisible = true,
                        onPlayPause = {},
                        onSeekTo = {},
                        onPrevious = {},
                        onNext = {},
                        onToggleMute = {},
                        onToggleLock = {},
                        onToggleFullscreen = {},
                        onToggleOrientation = {},
                        onOpenTrimmer = {},
                        onOpenPlaylist = {},
                        onOpenMoreOptions = {},
                        onBack = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()

        assertEquals(1, outerRecomposeCount)
        composeRule.onNodeWithText("00:05 / 02:00").assertIsDisplayed()

        // Simulate 10 playback position ticks (250ms loop)
        repeat(10) { step ->
            posMs = (step + 2) * 5_000L
            bufferedMs = posMs + 10_000L
            composeRule.waitForIdle()
        }

        // Timestamp updated cleanly while outer player scope never recomposed
        composeRule.onNodeWithText("00:55 / 02:00").assertIsDisplayed()
        assertEquals(1, outerRecomposeCount)
    }

    @Test
    fun `lock unlock and popup visibility toggles keep persistent PlayerControlsOverlay responsive`() {
        var isLocked by mutableStateOf(false)
        var overlayOpen by mutableStateOf(false)
        var playPauseClicks = 0
        var speedClicks = 0

        composeRule.setContent {
            MixVideoTheme {
                Box(modifier = Modifier.size(width = 360.dp, height = 780.dp)) {
                    PlayerControlsOverlay(
                        video = sampleVideo(),
                        isPlaying = true,
                        isBuffering = false,
                        currentPositionMs = 10_000L,
                        durationMs = 120_000L,
                        bufferedPositionMs = 30_000L,
                        isMuted = false,
                        isLocked = isLocked,
                        playbackSpeed = 1.0f,
                        isFullscreen = false,
                        hasPrevious = true,
                        hasNext = true,
                        controlsVisible = !overlayOpen,
                        onPlayPause = { playPauseClicks++ },
                        onSeekTo = {},
                        onPrevious = {},
                        onNext = {},
                        onToggleMute = {},
                        onToggleLock = { isLocked = !isLocked },
                        onToggleFullscreen = {},
                        onToggleOrientation = {},
                        onOpenTrimmer = {},
                        onOpenPlaylist = {},
                        onOpenSpeedSelector = {
                            speedClicks++
                            overlayOpen = true
                        },
                        onOpenMoreOptions = {},
                        onBack = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()

        // Lock -> Unlock keeps controls responsive
        composeRule.onNodeWithTag("player_lock_button").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("player_unlock_button").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("player_play_pause_button").assertIsDisplayed().performClick()
        assertEquals(1, playPauseClicks)

        // Open overlay (fades out persistent controls) -> close overlay (fades back in immediately)
        composeRule.onNodeWithTag("player_speed_button").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertEquals(1, speedClicks)

        overlayOpen = false
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("player_play_pause_button").assertIsDisplayed().performClick()
        assertEquals(2, playPauseClicks)
    }

    @Test
    fun `seek preview provider toggles prewarm pause state cleanly without blocking release`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val provider = SeekPreviewThumbnailProvider(
            context = context,
            videoUriString = "https://example.com/stream.mp4",
            initialDurationMs = 60_000L,
            initialVideoWidth = 1920,
            initialVideoHeight = 1080
        )
        try {
            provider.setPrewarmPaused(true)
            provider.requestFrame(10_000L)
            provider.setPrewarmPaused(false)
            assertFalse(provider.hasPreviewSupport)
        } finally {
            provider.release()
        }
    }
}
