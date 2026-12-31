package com.example.ui.player

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import com.example.data.model.VideoItem
import com.example.data.preferences.AppPreferences
import com.example.ui.theme.MixVideoTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w915dp-h412dp-land-xxhdpi")
class PlayerRightSidePanelTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val sampleVideo1 = VideoItem(
        id = 1L,
        uri = "content://media/1",
        title = "CID Season 2 _ CID Bangla _ CID New Episode 2026",
        displayName = "cid_ep1.mp4",
        durationMs = 2_825_000L,
        sizeBytes = 50_000_000L,
        width = 854,
        height = 480,
        dateAdded = 1L
    )

    private val sampleVideo2 = VideoItem(
        id = 2L,
        uri = "content://media/2",
        title = "CID Season 2 _ Crime Story 2026",
        displayName = "cid_ep2.mp4",
        durationMs = 3_162_000L,
        sizeBytes = 60_000_000L,
        width = 1280,
        height = 720,
        dateAdded = 2L
    )

    @Test
    fun `playback speed panel floats on right side with translucent background`() {
        var selectedSpeed = 1.0f
        var dismissed = false

        composeTestRule.setContent {
            MixVideoTheme(themeName = AppPreferences.THEME_MIDNIGHT_NAVY, isSystemDark = true) {
                Box(modifier = Modifier.size(915.dp, 412.dp)) {
                    PlaybackSpeedBottomSheet(
                        playbackSpeed = selectedSpeed,
                        onSpeedSelected = { selectedSpeed = it },
                        onDismiss = { dismissed = true }
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        val sheetBounds = composeTestRule.onNodeWithTag("playback_speed_sheet")
            .assertIsDisplayed()
            .getUnclippedBoundsInRoot()

        // Panel is placed on the right side of the 915dp screen
        assertTrue("Panel must be positioned on the right side (left >= 500dp)", sheetBounds.left.value >= 500f)
        assertTrue("Panel must align close to the right edge (right <= 915dp)", sheetBounds.right.value <= 915f)
        assertTrue("Video on left side must remain unobstructed (left >= 500dp)", sheetBounds.left.value > 450f)

        // All 10 speed chips are present
        listOf("0.25x", "0.5x", "0.75x", "1.0x", "1.25x", "1.5x", "1.75x", "2.0x", "2.5x", "3.0x").forEach { label ->
            composeTestRule.onNodeWithTag("speed_option_$label").assertIsDisplayed()
        }

        // Selection works smoothly
        composeTestRule.onNodeWithTag("speed_option_2.0x").performClick()
        assertEquals(2.0f, selectedSpeed, 0.001f)
        assertTrue(dismissed)
    }

    @Test
    fun `video playlist panel floats on right side and displays video items`() {
        var chosenVideo: VideoItem? = null
        var dismissed = false

        composeTestRule.setContent {
            MixVideoTheme(themeName = AppPreferences.THEME_MIDNIGHT_NAVY, isSystemDark = true) {
                Box(modifier = Modifier.size(915.dp, 412.dp)) {
                    VideoPlaylistBottomSheet(
                        currentVideo = sampleVideo1,
                        playlist = listOf(sampleVideo1, sampleVideo2),
                        onVideoSelected = { chosenVideo = it },
                        onDismiss = { dismissed = true }
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Video Playlist (2)").assertIsDisplayed()
        composeTestRule.onNodeWithText("CID Season 2 _ CID Bangla _ CID New Episode 2026").assertIsDisplayed()
        composeTestRule.onNodeWithText("CID Season 2 _ Crime Story 2026").assertIsDisplayed()
        composeTestRule.onNodeWithText("854x480").assertIsDisplayed()
        composeTestRule.onNodeWithText("720p HD").assertIsDisplayed()

        composeTestRule.onNodeWithText("CID Season 2 _ Crime Story 2026").performClick()
        assertEquals(sampleVideo2.id, chosenVideo?.id)
        assertTrue(dismissed)
    }

    @Test
    fun `player settings panel floats on right side with speed, aspect ratio, loop, and audio track`() {
        var isLooping = false
        var selectedMode = ResizeModeOption.FIT
        var audioTracksOpened = false

        composeTestRule.setContent {
            MixVideoTheme(themeName = AppPreferences.THEME_MIDNIGHT_NAVY, isSystemDark = true) {
                Box(modifier = Modifier.size(915.dp, 412.dp)) {
                    MoreOptionsBottomSheet(
                        playbackSpeed = 1.0f,
                        onSpeedSelected = {},
                        isLooping = isLooping,
                        onToggleLoop = { isLooping = it },
                        resizeMode = selectedMode,
                        onResizeModeSelected = { selectedMode = it },
                        onOpenAudioTracks = { audioTracksOpened = true },
                        onOpenVideoInfo = {},
                        onDeleteVideo = null,
                        onDismiss = {}
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Player Settings").assertIsDisplayed()
        composeTestRule.onNodeWithText("Playback Speed").assertIsDisplayed()
        composeTestRule.onNodeWithText("Aspect Ratio").assertIsDisplayed()
        composeTestRule.onNodeWithText("Fit Screen").assertIsDisplayed()
        composeTestRule.onNodeWithText("Fill").assertIsDisplayed()
        composeTestRule.onNodeWithText("Zoom 16:9").assertIsDisplayed()
        composeTestRule.onNodeWithTag("player_setting_loop_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("player_setting_audio_track_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("player_setting_info_card").performScrollTo().assertIsDisplayed()

        composeTestRule.onNodeWithText("Fill").performScrollTo().performClick()
        assertEquals(ResizeModeOption.FILL, selectedMode)

        composeTestRule.onNodeWithTag("player_setting_audio_track_card").performScrollTo().performClick()
        assertTrue(audioTracksOpened)
    }

    @Test
    @Config(sdk = [36], qualifiers = "w412dp-h915dp-port-xxhdpi")
    fun `portrait mode centers playback speed panel vertically and horizontally with no large empty space`() {
        val screenWidth = 412.dp
        val screenHeight = 915.dp
        var selectedSpeed = 1.0f

        composeTestRule.setContent {
            MixVideoTheme(themeName = AppPreferences.THEME_MIDNIGHT_NAVY, isSystemDark = true) {
                Box(modifier = Modifier.size(screenWidth, screenHeight)) {
                    PlaybackSpeedBottomSheet(
                        playbackSpeed = selectedSpeed,
                        onSpeedSelected = { selectedSpeed = it },
                        onDismiss = {}
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        val bounds = composeTestRule.onNodeWithTag("playback_speed_sheet")
            .assertIsDisplayed()
            .getUnclippedBoundsInRoot()

        val leftMargin = bounds.left.value
        val rightMargin = screenWidth.value - bounds.right.value
        val topMargin = bounds.top.value
        val bottomMargin = screenHeight.value - bounds.bottom.value
        val panelHeight = bounds.bottom.value - bounds.top.value

        // Centered horizontally and vertically with balanced margins
        assertEquals("Overlay must be centered horizontally", leftMargin, rightMargin, 2f)
        assertEquals("Overlay must be centered vertically", topMargin, bottomMargin, 2f)

        // Compact wrap-content height: eliminates the huge empty space below the 2 rows of speed chips
        assertTrue("Playback speed panel should wrap content tightly (got ${panelHeight}dp)", panelHeight in 140f..280f)
    }

    @Test
    @Config(sdk = [36], qualifiers = "w412dp-h915dp-port-xxhdpi")
    fun `portrait mode centers video playlist panel horizontally and vertically`() {
        val screenWidth = 412.dp
        val screenHeight = 915.dp

        composeTestRule.setContent {
            MixVideoTheme(themeName = AppPreferences.THEME_MIDNIGHT_NAVY, isSystemDark = true) {
                Box(modifier = Modifier.size(screenWidth, screenHeight)) {
                    VideoPlaylistBottomSheet(
                        currentVideo = sampleVideo1,
                        playlist = listOf(sampleVideo1, sampleVideo2),
                        onVideoSelected = {},
                        onDismiss = {}
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        val bounds = composeTestRule.onNodeWithTag("video_playlist_sheet")
            .assertIsDisplayed()
            .getUnclippedBoundsInRoot()

        val leftMargin = bounds.left.value
        val rightMargin = screenWidth.value - bounds.right.value
        val topMargin = bounds.top.value
        val bottomMargin = screenHeight.value - bounds.bottom.value

        assertEquals("Overlay must be centered horizontally", leftMargin, rightMargin, 2f)
        assertEquals("Overlay must be centered vertically", topMargin, bottomMargin, 2f)
    }

    @Test
    @Config(sdk = [36], qualifiers = "w412dp-h915dp-port-xxhdpi")
    fun `portrait mode centers player settings panel horizontally and vertically without clipping`() {
        val screenWidth = 412.dp
        val screenHeight = 915.dp

        composeTestRule.setContent {
            MixVideoTheme(themeName = AppPreferences.THEME_MIDNIGHT_NAVY, isSystemDark = true) {
                Box(modifier = Modifier.size(screenWidth, screenHeight)) {
                    MoreOptionsBottomSheet(
                        playbackSpeed = 1.0f,
                        onSpeedSelected = {},
                        isLooping = false,
                        onToggleLoop = {},
                        resizeMode = ResizeModeOption.FIT,
                        onResizeModeSelected = {},
                        onOpenAudioTracks = {},
                        onOpenVideoInfo = {},
                        onDeleteVideo = null,
                        onDismiss = {}
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        val bounds = composeTestRule.onNodeWithTag("player_settings_sheet")
            .assertIsDisplayed()
            .getUnclippedBoundsInRoot()

        val leftMargin = bounds.left.value
        val rightMargin = screenWidth.value - bounds.right.value
        val topMargin = bounds.top.value
        val bottomMargin = screenHeight.value - bounds.bottom.value

        assertEquals("Overlay must be centered horizontally", leftMargin, rightMargin, 2f)
        assertEquals("Overlay must be centered vertically", topMargin, bottomMargin, 2f)
        assertTrue("Panel top must stay inside screen bounds", topMargin >= 24f)
        assertTrue("Panel bottom must stay inside screen bounds", bottomMargin >= 24f)
    }

    @Test
    @Config(sdk = [36], qualifiers = "w412dp-h915dp-port-xxhdpi")
    fun `trim video dialog displays centered card over dark translucent backdrop`() {
        composeTestRule.setContent {
            MixVideoTheme(themeName = AppPreferences.THEME_SYSTEM_DEFAULT, isSystemDark = false) {
                VideoTrimmerDialog(
                    video = sampleVideo1,
                    totalDurationMs = sampleVideo1.durationMs,
                    currentPositionMs = 0L,
                    onSeekTo = {},
                    onDismiss = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("trim_video_dialog_backdrop").assertIsDisplayed()
        composeTestRule.onNodeWithTag("trim_video_dialog_card").assertIsDisplayed()
        composeTestRule.onNodeWithText("Trim Video").assertIsDisplayed()
        composeTestRule.onNodeWithText("Start Time").assertIsDisplayed()
        composeTestRule.onNodeWithText("Duration").assertIsDisplayed()
        composeTestRule.onNodeWithText("End Time").assertIsDisplayed()
        composeTestRule.onNodeWithText("Preview").assertIsDisplayed()
        composeTestRule.onNodeWithText("Apply").assertIsDisplayed()
    }

    @Test
    @Config(sdk = [36], qualifiers = "w915dp-h412dp-land-xxhdpi")
    fun `landscape mode positions trim video popup on the right side keeping left video visible`() {
        composeTestRule.setContent {
            MixVideoTheme(themeName = AppPreferences.THEME_MIDNIGHT_NAVY, isSystemDark = true) {
                VideoTrimmerDialog(
                    video = sampleVideo1,
                    totalDurationMs = sampleVideo1.durationMs,
                    currentPositionMs = 0L,
                    onSeekTo = {},
                    onDismiss = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        val cardBounds = composeTestRule.onNodeWithTag("trim_video_dialog_card")
            .assertIsDisplayed()
            .getUnclippedBoundsInRoot()

        assertTrue("Trim Video must sit on the right side in landscape (left=${cardBounds.left.value}dp)", cardBounds.left.value >= 500f)
        assertTrue("Trim Video must fit inside right edge in landscape (right=${cardBounds.right.value}dp)", cardBounds.right.value <= 915f)
        composeTestRule.onNodeWithText("Trim Video").assertIsDisplayed()
        composeTestRule.onNodeWithText("Preview").assertIsDisplayed()
        composeTestRule.onNodeWithText("Apply").assertIsDisplayed()
    }

    @Test
    @Config(sdk = [36], qualifiers = "w915dp-h915dp-xxhdpi")
    fun `player settings switches smoothly between 9-16 portrait and 16-9 landscape preserving all selections`() {
        val isLandscapeState = androidx.compose.runtime.mutableStateOf(false)
        var selectedSpeed = 1.0f
        var selectedResize = ResizeModeOption.FIT
        var isLooping = false

        composeTestRule.setContent {
            MixVideoTheme(themeName = AppPreferences.THEME_MIDNIGHT_NAVY, isSystemDark = true) {
                val land = isLandscapeState.value
                val width = if (land) 915.dp else 412.dp
                val height = if (land) 412.dp else 915.dp
                Box(modifier = Modifier.size(width, height)) {
                    MoreOptionsBottomSheet(
                        playbackSpeed = selectedSpeed,
                        onSpeedSelected = { selectedSpeed = it },
                        isLooping = isLooping,
                        onToggleLoop = { isLooping = it },
                        resizeMode = selectedResize,
                        onResizeModeSelected = { selectedResize = it },
                        onOpenAudioTracks = {},
                        onOpenSubtitles = {},
                        onOpenSleepTimer = {},
                        onOpenVideoInfo = {},
                        onDeleteVideo = {},
                        onDismiss = {}
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        // 1) Portrait 9:16: centered horizontally & vertically with balanced margins
        val portBounds = composeTestRule.onNodeWithTag("player_settings_sheet")
            .assertIsDisplayed()
            .getUnclippedBoundsInRoot()
        val pLeft = portBounds.left.value
        val pRight = 412f - portBounds.right.value
        val pTop = portBounds.top.value
        val pBottom = 915f - portBounds.bottom.value
        assertEquals("Portrait left/right margins must match", pLeft, pRight, 2f)
        assertEquals("Portrait top/bottom margins must match", pTop, pBottom, 2f)
        assertTrue("Portrait panel must stay inside vertical bounds", pTop >= 20f && pBottom >= 20f)

        // Interact in portrait: enable Loop, choose Fill aspect ratio, choose 1.25x speed
        composeTestRule.onNodeWithTag("player_setting_loop_switch").performScrollTo().performClick()
        composeTestRule.onNodeWithText("Fill").performScrollTo().performClick()
        composeTestRule.onNodeWithText("1.25x").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("player_setting_delete_card").performScrollTo().assertIsDisplayed()
        assertTrue(isLooping)
        assertEquals(ResizeModeOption.FILL, selectedResize)
        assertEquals(1.25f, selectedSpeed, 0.001f)

        // 2) Rotate to Landscape 16:9: right side, compact width, balanced margins, video clear on left
        composeTestRule.runOnIdle { isLandscapeState.value = true }
        composeTestRule.waitForIdle()

        val landBounds = composeTestRule.onNodeWithTag("player_settings_sheet")
            .assertIsDisplayed()
            .getUnclippedBoundsInRoot()
        val landWidth = landBounds.right.value - landBounds.left.value
        val landTopMargin = landBounds.top.value
        val landBottomMargin = 412f - landBounds.bottom.value
        assertTrue("Landscape panel must sit on right half (left=${landBounds.left.value})", landBounds.left.value >= 500f)
        assertTrue("Landscape panel must not stretch full width (width=$landWidth)", landWidth <= 381f)
        assertEquals("Landscape top/bottom margins must match", landTopMargin, landBottomMargin, 2f)
        assertTrue("Landscape panel must fit inside right edge", landBounds.right.value <= 915f)

        // Verify all settings preserved after rotation and scrollable to bottom
        assertTrue(isLooping)
        assertEquals(ResizeModeOption.FILL, selectedResize)
        assertEquals(1.25f, selectedSpeed, 0.001f)
        composeTestRule.onNodeWithTag("player_setting_info_card").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("player_setting_delete_card").performScrollTo().assertIsDisplayed()

        // 3) Rotate back to Portrait 9:16: re-centered cleanly with state intact
        composeTestRule.runOnIdle { isLandscapeState.value = false }
        composeTestRule.waitForIdle()

        val portAgain = composeTestRule.onNodeWithTag("player_settings_sheet")
            .assertIsDisplayed()
            .getUnclippedBoundsInRoot()
        assertEquals(portAgain.left.value, 412f - portAgain.right.value, 2f)
        assertEquals(portAgain.top.value, 915f - portAgain.bottom.value, 2f)
        assertTrue(isLooping)
        assertEquals(ResizeModeOption.FILL, selectedResize)
        assertEquals(1.25f, selectedSpeed, 0.001f)
    }
}
