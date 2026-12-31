package com.example.ui.audio

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.example.data.model.AudioItem
import com.example.data.preferences.AppPreferences
import com.example.ui.theme.MixVideoTheme
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w360dp-h780dp-xxhdpi")
class MiniPlayerCloseButtonAndPerfTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun sampleAudio() = AudioItem(
        id = 1L,
        uri = "content://media/external/audio/media/1",
        title = "Saiyaara - Slowed + Reverb",
        displayName = "saiyaara.mp3",
        artist = "Kartik Lofi Mp3",
        album = "Singles",
        durationMs = 210_000L,
        sizeBytes = 4_200_000L,
        dateAdded = 1700000000L
    )

    @Test
    fun `close button sits strictly inside top-right corner of mini player card in light mode without overlapping next`() {
        var closedCount = 0
        var nextCount = 0
        val posFlow = MutableStateFlow(45_000L)
        val durFlow = MutableStateFlow(210_000L)

        composeRule.setContent {
            MixVideoTheme(themeName = AppPreferences.THEME_WHITE_BLUE, isSystemDark = false) {
                Box(modifier = Modifier.width(360.dp)) {
                    AudioMiniPlayer(
                        audio = sampleAudio(),
                        isPlaying = true,
                        positionFlow = posFlow,
                        durationFlow = durFlow,
                        onPlayPause = {},
                        onNext = { nextCount++ },
                        onClose = { closedCount++ },
                        onClick = {}
                    )
                }
            }
        }

        composeRule.waitForIdle()
        val cardBounds = composeRule.onNodeWithTag("audio_mini_player").getUnclippedBoundsInRoot()
        val closeBounds = composeRule.onNodeWithTag("audio_mini_player_close_button").getUnclippedBoundsInRoot()
        val nextBounds = composeRule.onNodeWithTag("audio_mini_player_next_button").getUnclippedBoundsInRoot()

        // Strictly inside card bounds with clean top/right inset
        assertTrue("Close button left must be inside card", closeBounds.left >= cardBounds.left + 4.dp)
        assertTrue("Close button top must be inside card (top=${closeBounds.top}, cardTop=${cardBounds.top})", closeBounds.top >= cardBounds.top + 3.dp)
        assertTrue("Close button right must be inside card (right=${closeBounds.right}, cardRight=${cardBounds.right})", closeBounds.right <= cardBounds.right - 3.dp)
        assertTrue("Close button bottom must be inside card", closeBounds.bottom <= cardBounds.bottom - 4.dp)

        // Zero overlap with Next button
        assertTrue("Next button must not overlap close button (nextRight=${nextBounds.right}, closeLeft=${closeBounds.left})", nextBounds.right <= closeBounds.left + 0.5.dp)

        // Immediate click handling
        composeRule.onNodeWithTag("audio_mini_player_close_button").performClick()
        assertEquals(1, closedCount)
        composeRule.onNodeWithTag("audio_mini_player_next_button").performClick()
        assertEquals(1, nextCount)
    }

    @Test
    fun `close button sits strictly inside top-right corner of mini player card in dark mode`() {
        var closedCount = 0
        composeRule.setContent {
            MixVideoTheme(themeName = AppPreferences.THEME_PURE_DARK, isSystemDark = true) {
                Box(modifier = Modifier.width(360.dp)) {
                    AudioMiniPlayer(
                        audio = sampleAudio(),
                        isPlaying = false,
                        currentPositionMs = 15_000L,
                        durationMs = 210_000L,
                        onPlayPause = {},
                        onNext = {},
                        onClose = { closedCount++ },
                        onClick = {}
                    )
                }
            }
        }

        composeRule.waitForIdle()
        val cardBounds = composeRule.onNodeWithTag("audio_mini_player").getUnclippedBoundsInRoot()
        val closeBounds = composeRule.onNodeWithTag("audio_mini_player_close_button").getUnclippedBoundsInRoot()
        assertTrue("Close top must be inside dark card", closeBounds.top >= cardBounds.top + 3.dp)
        assertTrue("Close right must be inside dark card", closeBounds.right <= cardBounds.right - 3.dp)
        composeRule.onNodeWithTag("audio_mini_player_close_button").performClick()
        assertEquals(1, closedCount)
    }
}
