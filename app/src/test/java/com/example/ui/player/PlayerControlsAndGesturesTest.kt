package com.example.ui.player

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.VideoItem
import com.example.data.preferences.AppPreferences
import com.example.ui.theme.MixVideoTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xhdpi")
class PlayerControlsAndGesturesTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private fun sampleVideo() = VideoItem(
        id = 1L,
        uri = "content://media/external/video/media/1",
        title = "Sample Test Video",
        displayName = "sample.mp4",
        durationMs = 120_000L,
        sizeBytes = 10_000_000L,
        width = 1920,
        height = 1080,
        dateAdded = 1700000000L
    )

    @Test
    fun `formatPlaybackSpeedLabel formats all 10 required speeds accurately`() {
        val expected = listOf(
            "0.25x", "0.5x", "0.75x", "1.0x", "1.25x",
            "1.5x", "1.75x", "2.0x", "2.5x", "3.0x"
        )
        assertEquals(expected, PLAYBACK_SPEED_OPTIONS.map(::formatPlaybackSpeedLabel))
    }

    @Test
    fun `double tap zone helpers partition left seek center toggle and right seek accurately`() {
        // Left rewind zone: [0, 0.40 * width)
        assertTrue(isInLeftSeekZone(0f, 1000f))
        assertTrue(isInLeftSeekZone(200f, 1000f))
        assertTrue(isInLeftSeekZone(399f, 1000f))
        assertFalse(isInLeftSeekZone(400f, 1000f))
        assertFalse(isInLeftSeekZone(500f, 1000f))
        assertFalse(isInLeftSeekZone(800f, 1000f))

        // Center play/pause zone: [0.40 * width, 0.60 * width]
        assertFalse(isInCenterTapZone(399f, 1000f))
        assertTrue(isInCenterTapZone(400f, 1000f))
        assertTrue(isInCenterTapZone(500f, 1000f))
        assertTrue(isInCenterTapZone(600f, 1000f))
        assertFalse(isInCenterTapZone(601f, 1000f))

        // Right forward zone: (0.60 * width, width]
        assertFalse(isInRightSeekZone(600f, 1000f))
        assertTrue(isInRightSeekZone(601f, 1000f))
        assertTrue(isInRightSeekZone(800f, 1000f))
        assertTrue(isInRightSeekZone(1000f, 1000f))

        // Same zone helper works across wide viewports
        assertTrue(isSameDoubleTapZone(100f, 350f, 1000f))
        assertTrue(isSameDoubleTapZone(450f, 550f, 1000f))
        assertTrue(isSameDoubleTapZone(650f, 950f, 1000f))
        assertFalse(isSameDoubleTapZone(200f, 800f, 1000f))
    }

    @Test
    fun `bottom speed button displays current speed and opens only speed selector`() {
        var speedSelectorOpened = 0
        var moreOptionsOpened = 0
        var activeSpeed by mutableFloatStateOf(1.0f)

        composeTestRule.setContent {
            MixVideoTheme(themeName = AppPreferences.THEME_PURE_DARK) {
                PlayerControlsOverlay(
                    video = sampleVideo(),
                    isPlaying = true,
                    isBuffering = false,
                    currentPositionMs = 5_000L,
                    durationMs = 120_000L,
                    bufferedPositionMs = 20_000L,
                    isMuted = false,
                    isLocked = false,
                    playbackSpeed = activeSpeed,
                    isFullscreen = false,
                    hasPrevious = false,
                    hasNext = false,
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
                    onOpenSpeedSelector = { speedSelectorOpened++ },
                    onOpenMoreOptions = { moreOptionsOpened++ },
                    onBack = {}
                )
            }
        }

        composeTestRule.onNodeWithTag("player_speed_button").assertIsDisplayed()
        composeTestRule.onNodeWithText("1.0x").assertIsDisplayed()

        composeTestRule.onNodeWithTag("player_speed_button").performClick()
        assertEquals(1, speedSelectorOpened)
        assertEquals(0, moreOptionsOpened)

        activeSpeed = 2.5f
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("2.5x").assertIsDisplayed()
    }

    @Test
    fun `PlaybackSpeedBottomSheet shows strictly 10 speed options with no unrelated controls`() {
        var appliedSpeed = 1.0f
        var dismissed = false

        composeTestRule.setContent {
            MixVideoTheme(themeName = AppPreferences.THEME_PURE_DARK) {
                PlaybackSpeedBottomSheet(
                    playbackSpeed = appliedSpeed,
                    onSpeedSelected = { appliedSpeed = it },
                    onDismiss = { dismissed = true }
                )
            }
        }

        val labels = listOf(
            "0.25x", "0.5x", "0.75x", "1.0x", "1.25x",
            "1.5x", "1.75x", "2.0x", "2.5x", "3.0x"
        )
        labels.forEach { label ->
            composeTestRule.onNodeWithTag("speed_option_$label").assertIsDisplayed()
        }

        composeTestRule.onNodeWithText("Aspect Ratio").assertDoesNotExist()
        composeTestRule.onNodeWithText("Loop Playback").assertDoesNotExist()
        composeTestRule.onNodeWithText("Audio Track").assertDoesNotExist()
        composeTestRule.onNodeWithText("Information").assertDoesNotExist()
        composeTestRule.onNodeWithText("Delete Video").assertDoesNotExist()

        composeTestRule.onNodeWithTag("speed_option_1.75x").performClick()
        assertEquals(1.75f, appliedSpeed, 0.001f)
        assertTrue(dismissed)
    }

    @Test
    fun `rewind and forward seek buttons are completely hidden in portrait with balanced controls`() {
        var rewindClicks = 0
        var forwardClicks = 0

        composeTestRule.setContent {
            MixVideoTheme(themeName = AppPreferences.THEME_PURE_DARK) {
                PlayerControlsOverlay(
                    video = sampleVideo(),
                    isPlaying = true,
                    isBuffering = false,
                    currentPositionMs = 45_000L,
                    durationMs = 120_000L,
                    bufferedPositionMs = 60_000L,
                    isMuted = false,
                    isLocked = false,
                    playbackSpeed = 1.0f,
                    isFullscreen = false,
                    hasPrevious = true,
                    hasNext = true,
                    controlsVisible = true,
                    seekSeconds = 10,
                    onPlayPause = {},
                    onSeekRewind = { rewindClicks++ },
                    onSeekForward = { forwardClicks++ },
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
                    onBack = {},
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("player_rewind_button").assertDoesNotExist()
        composeTestRule.onNodeWithTag("player_forward_button").assertDoesNotExist()
        composeTestRule.onNodeWithText("-10s", useUnmergedTree = true).assertDoesNotExist()
        composeTestRule.onNodeWithText("+10s", useUnmergedTree = true).assertDoesNotExist()

        composeTestRule.onNodeWithTag("player_lock_button").assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("Previous Video").assertIsDisplayed()
        composeTestRule.onNodeWithTag("player_play_pause_button").assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("Next Video").assertIsDisplayed()

        val lockBounds = composeTestRule.onNodeWithTag("player_lock_button").getUnclippedBoundsInRoot()
        val prevBounds = composeTestRule.onNodeWithContentDescription("Previous Video").getUnclippedBoundsInRoot()
        val playBounds = composeTestRule.onNodeWithTag("player_play_pause_button").getUnclippedBoundsInRoot()
        val nextBounds = composeTestRule.onNodeWithContentDescription("Next Video").getUnclippedBoundsInRoot()
        assertTrue(prevBounds.left >= lockBounds.right)
        assertTrue(playBounds.left >= prevBounds.right)
        assertTrue(nextBounds.left >= playBounds.right)

        val leftGap = (playBounds.left - prevBounds.right).value
        val rightGap = (nextBounds.left - playBounds.right).value
        assertTrue("Expected balanced spacing around Play/Pause, got left=$leftGap right=$rightGap", abs(leftGap - rightGap) <= 2f)
        assertEquals(0, rewindClicks)
        assertEquals(0, forwardClicks)
    }

    @Test
    @Config(qualifiers = "w915dp-h412dp-land-xhdpi")
    fun `rewind and forward seek buttons are completely hidden in landscape with balanced controls`() {
        var rewindClicks = 0
        var forwardClicks = 0

        composeTestRule.setContent {
            MixVideoTheme(themeName = AppPreferences.THEME_PURE_DARK) {
                PlayerControlsOverlay(
                    video = sampleVideo(),
                    isPlaying = true,
                    isBuffering = false,
                    currentPositionMs = 45_000L,
                    durationMs = 120_000L,
                    bufferedPositionMs = 60_000L,
                    isMuted = false,
                    isLocked = false,
                    playbackSpeed = 1.0f,
                    isFullscreen = true,
                    hasPrevious = true,
                    hasNext = true,
                    controlsVisible = true,
                    seekSeconds = 10,
                    onPlayPause = {},
                    onSeekRewind = { rewindClicks++ },
                    onSeekForward = { forwardClicks++ },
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
                    onBack = {},
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("player_rewind_button").assertDoesNotExist()
        composeTestRule.onNodeWithTag("player_forward_button").assertDoesNotExist()
        composeTestRule.onNodeWithText("-10s", useUnmergedTree = true).assertDoesNotExist()
        composeTestRule.onNodeWithText("+10s", useUnmergedTree = true).assertDoesNotExist()

        composeTestRule.onNodeWithTag("player_lock_button").assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("Previous Video").assertIsDisplayed()
        composeTestRule.onNodeWithTag("player_play_pause_button").assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("Next Video").assertIsDisplayed()

        val lockBounds = composeTestRule.onNodeWithTag("player_lock_button").getUnclippedBoundsInRoot()
        val prevBounds = composeTestRule.onNodeWithContentDescription("Previous Video").getUnclippedBoundsInRoot()
        val playBounds = composeTestRule.onNodeWithTag("player_play_pause_button").getUnclippedBoundsInRoot()
        val nextBounds = composeTestRule.onNodeWithContentDescription("Next Video").getUnclippedBoundsInRoot()
        assertTrue(prevBounds.left >= lockBounds.right)
        assertTrue(playBounds.left >= prevBounds.right)
        assertTrue(nextBounds.left >= playBounds.right)

        val leftGap = (playBounds.left - prevBounds.right).value
        val rightGap = (nextBounds.left - playBounds.right).value
        assertTrue("Expected balanced spacing around Play/Pause, got left=$leftGap right=$rightGap", abs(leftGap - rightGap) <= 2f)
        assertEquals(0, rewindClicks)
        assertEquals(0, forwardClicks)
    }

    @Test
    fun `boundary double tap touching center zone does not seek and seek HUD auto hides after delay`() {
        val seekDirections = mutableListOf<Boolean>()
        var centerToggleCount = 0

        composeTestRule.setContent {
            MixVideoTheme(themeName = AppPreferences.THEME_PURE_DARK) {
                Box(modifier = Modifier.size(width = 400.dp, height = 300.dp)) {
                    PlayerGestureOverlay(
                        isLocked = false,
                        seekSeconds = 10,
                        isPlayingProvider = { true },
                        onSingleTap = {},
                        onDoubleTapSeek = { isForward -> seekDirections.add(isForward) },
                        onCenterDoubleTapPlayPause = { centerToggleCount++ },
                        modifier = Modifier.testTag("gesture_surface")
                    )
                }
            }
        }

        val node = composeTestRule.onNodeWithTag("gesture_surface")

        // Tap just left of center boundary (0.36f) then inside center play/pause zone (0.45f)
        node.performTouchInput {
            down(Offset(width * 0.36f, height * 0.5f))
            advanceEventTime(30L)
            up()
            advanceEventTime(80L)
            down(Offset(width * 0.45f, height * 0.5f))
            advanceEventTime(30L)
            up()
        }
        composeTestRule.mainClock.advanceTimeBy(200L)
        composeTestRule.waitForIdle()
        assertTrue("Center boundary tap must not trigger seek", seekDirections.isEmpty())
        assertEquals(1, centerToggleCount)

        // Wait for center HUD to clear, then double-tap left and verify temporary HUD auto-hides
        composeTestRule.mainClock.advanceTimeBy(900L)
        composeTestRule.waitForIdle()
        node.performTouchInput {
            down(Offset(width * 0.2f, height * 0.5f))
            advanceEventTime(30L)
            up()
            advanceEventTime(80L)
            down(Offset(width * 0.2f, height * 0.5f))
            advanceEventTime(30L)
            up()
        }
        composeTestRule.mainClock.advanceTimeBy(200L)
        composeTestRule.waitForIdle()
        assertEquals(listOf(false), seekDirections)
        composeTestRule.onNodeWithTag("double_tap_seek_backward_hud").assertIsDisplayed()

        // After 750ms hold + 160ms fade-out animation, seek HUD disappears completely
        composeTestRule.mainClock.advanceTimeBy(1050L)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("double_tap_seek_backward_hud").assertDoesNotExist()
    }

    @Test
    fun `left and right double tap seek triggers backward and forward seek with dynamic interval HUD and streak`() {
        var activeInterval by mutableIntStateOf(10)
        val seekDirections = mutableListOf<Boolean>()
        var singleTapCount = 0
        var centerToggleCount = 0

        composeTestRule.setContent {
            MixVideoTheme(themeName = AppPreferences.THEME_PURE_DARK) {
                Box(modifier = Modifier.size(width = 400.dp, height = 300.dp)) {
                    PlayerGestureOverlay(
                        isLocked = false,
                        seekSeconds = activeInterval,
                        isPlayingProvider = { true },
                        onSingleTap = { singleTapCount++ },
                        onDoubleTapSeek = { isForward -> seekDirections.add(isForward) },
                        onCenterDoubleTapPlayPause = { centerToggleCount++ },
                        modifier = Modifier.testTag("gesture_surface")
                    )
                }
            }
        }

        val node = composeTestRule.onNodeWithTag("gesture_surface")

        // 1. Double-tap left side -> rewind 10s, show -10s HUD, never fire singleTap or play/pause
        node.performTouchInput {
            down(Offset(width * 0.2f, height * 0.5f))
            advanceEventTime(30L)
            up()
            advanceEventTime(80L)
            down(Offset(width * 0.2f, height * 0.5f))
            advanceEventTime(30L)
            up()
        }
        composeTestRule.mainClock.advanceTimeBy(200L)
        composeTestRule.waitForIdle()
        assertEquals(listOf(false), seekDirections)
        assertEquals(0, singleTapCount)
        assertEquals(0, centerToggleCount)
        composeTestRule.onNodeWithTag("double_tap_seek_backward_hud").assertIsDisplayed()
        composeTestRule.onNodeWithText("-10s", useUnmergedTree = true).assertIsDisplayed()

        // 2. Rapid 3rd tap on left during streak -> accumulates -20s
        node.performTouchInput {
            down(Offset(width * 0.2f, height * 0.5f))
            advanceEventTime(30L)
            up()
        }
        composeTestRule.mainClock.advanceTimeBy(200L)
        composeTestRule.waitForIdle()
        assertEquals(listOf(false, false), seekDirections)
        composeTestRule.onNodeWithText("-20s", useUnmergedTree = true).assertIsDisplayed()

        // Wait for left HUD to clear, then change interval to 30s and double-tap right
        composeTestRule.mainClock.advanceTimeBy(900L)
        activeInterval = 30
        composeTestRule.waitForIdle()

        node.performTouchInput {
            down(Offset(width * 0.8f, height * 0.5f))
            advanceEventTime(30L)
            up()
            advanceEventTime(80L)
            down(Offset(width * 0.8f, height * 0.5f))
            advanceEventTime(30L)
            up()
        }
        composeTestRule.mainClock.advanceTimeBy(200L)
        composeTestRule.waitForIdle()
        assertEquals(listOf(false, false, true), seekDirections)
        assertEquals(0, singleTapCount)
        composeTestRule.onNodeWithTag("double_tap_seek_forward_hud").assertIsDisplayed()
        composeTestRule.onNodeWithText("+30s", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun `center double tap toggles play pause without triggering seek or single tap`() {
        var isPlaying by mutableStateOf(true)
        var toggleCount = 0
        var seekCount = 0
        var singleTapCount = 0

        composeTestRule.setContent {
            MixVideoTheme(themeName = AppPreferences.THEME_PURE_DARK) {
                Box(modifier = Modifier.size(width = 400.dp, height = 300.dp)) {
                    PlayerGestureOverlay(
                        isLocked = false,
                        seekSeconds = 10,
                        isPlayingProvider = { isPlaying },
                        onSingleTap = { singleTapCount++ },
                        onDoubleTapSeek = { seekCount++ },
                        onCenterDoubleTapPlayPause = {
                            isPlaying = !isPlaying
                            toggleCount++
                        },
                        modifier = Modifier.testTag("gesture_surface")
                    )
                }
            }
        }

        val node = composeTestRule.onNodeWithTag("gesture_surface")

        // Double tap center -> pauses video and shows feedback icon
        node.performTouchInput {
            down(Offset(width * 0.5f, height * 0.5f))
            advanceEventTime(30L)
            up()
            advanceEventTime(80L)
            down(Offset(width * 0.5f, height * 0.5f))
            advanceEventTime(30L)
            up()
        }
        composeTestRule.mainClock.advanceTimeBy(200L)
        assertEquals(1, toggleCount)
        assertEquals(0, seekCount)
        assertEquals(0, singleTapCount)
        assertFalse(isPlaying)
        composeTestRule.onNodeWithTag("center_double_tap_feedback_icon").assertIsDisplayed()

        // Wait for feedback fade out, then double tap center again -> resumes playback
        composeTestRule.mainClock.advanceTimeBy(700L)
        node.performTouchInput {
            down(Offset(width * 0.5f, height * 0.5f))
            advanceEventTime(30L)
            up()
            advanceEventTime(80L)
            down(Offset(width * 0.5f, height * 0.5f))
            advanceEventTime(30L)
            up()
        }
        composeTestRule.mainClock.advanceTimeBy(200L)
        assertEquals(2, toggleCount)
        assertEquals(0, seekCount)
        assertTrue(isPlaying)
    }

    @Test
    fun `single tap toggles controls after confirmation delay when not followed by second tap`() {
        var singleTapCount = 0
        var seekCount = 0

        composeTestRule.setContent {
            MixVideoTheme(themeName = AppPreferences.THEME_PURE_DARK) {
                Box(modifier = Modifier.size(width = 400.dp, height = 300.dp)) {
                    PlayerGestureOverlay(
                        isLocked = false,
                        seekSeconds = 10,
                        isPlayingProvider = { true },
                        onSingleTap = { singleTapCount++ },
                        onDoubleTapSeek = { seekCount++ },
                        modifier = Modifier.testTag("gesture_surface")
                    )
                }
            }
        }

        val node = composeTestRule.onNodeWithTag("gesture_surface")
        node.performTouchInput {
            down(Offset(width * 0.8f, height * 0.5f))
            advanceEventTime(30L)
            up()
        }
        composeTestRule.mainClock.advanceTimeBy(450L)
        assertEquals(1, singleTapCount)
        assertEquals(0, seekCount)
    }

    @Test
    fun `hold anywhere on left center or right increases speed to 2x and restores previous speed on release`() {
        composeTestRule.setContent {
            MixVideoTheme(themeName = AppPreferences.THEME_PURE_DARK) {
                var selectedSpeed by remember { mutableFloatStateOf(1.25f) }
                var effectiveSpeed by remember { mutableFloatStateOf(1.25f) }
                Box(modifier = Modifier.size(width = 400.dp, height = 300.dp)) {
                    androidx.compose.material3.Text(
                        text = "effective=${formatPlaybackSpeedLabel(effectiveSpeed)}",
                        modifier = Modifier.testTag("effective_speed_probe")
                    )
                    PlayerGestureOverlay(
                        isLocked = false,
                        isPlayingProvider = { true },
                        onSingleTap = {},
                        onCenterDoubleTapPlayPause = {},
                        onHoldSpeedStart = { effectiveSpeed = 2.0f },
                        onHoldSpeedEnd = { effectiveSpeed = selectedSpeed },
                        modifier = Modifier.testTag("gesture_surface")
                    )
                }
            }
        }

        val node = composeTestRule.onNodeWithTag("gesture_surface")
        val zones = listOf(0.15f, 0.5f, 0.85f) // Left, Center, Right

        zones.forEach { xFraction ->
            composeTestRule.onNodeWithText("effective=1.25x").assertIsDisplayed()
            node.performTouchInput {
                down(Offset(width * xFraction, height * 0.5f))
            }
            composeTestRule.mainClock.advanceTimeBy(400L)
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithText("effective=2.0x").assertIsDisplayed()
            composeTestRule.onNodeWithTag("player_hold_2x_indicator").assertIsDisplayed()

            node.performTouchInput {
                up()
            }
            composeTestRule.mainClock.advanceTimeBy(200L)
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithText("effective=1.25x").assertIsDisplayed()
        }
    }

    @Test
    fun `selecting seek interval updates AppPreferences immediately and persists across reload`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        AppPreferences.reloadForTesting(context)

        val cases = listOf(
            "5 seconds" to 5,
            "10 seconds" to 10,
            "15 seconds" to 15,
            "30 seconds" to 30
        )

        cases.forEach { (option, expectedSeconds) ->
            AppPreferences.setSeekDuration(context, option)
            assertEquals(option, AppPreferences.seekDuration.value)
            assertEquals(expectedSeconds, AppPreferences.seekSeconds.value)

            AppPreferences.reloadForTesting(context)
            assertEquals(option, AppPreferences.seekDuration.value)
            assertEquals(expectedSeconds, AppPreferences.seekSeconds.value)
        }
    }
}
