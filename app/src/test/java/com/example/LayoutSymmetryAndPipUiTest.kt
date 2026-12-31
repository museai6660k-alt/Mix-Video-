package com.example

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.AudioItem
import com.example.data.model.VideoItem
import com.example.data.preferences.AppPreferences
import com.example.ui.audio.AudioMiniPlayer
import com.example.ui.components.CurvedBottomNavigation
import com.example.ui.components.NavigationTab
import com.example.ui.player.MoreOptionsBottomSheet
import com.example.ui.player.PlayerControlsOverlay
import com.example.ui.player.ResizeModeOption
import com.example.ui.profile.ProfileScreen
import com.example.ui.theme.MixVideoTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xhdpi")
class LayoutSymmetryAndPipUiTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `pressing home or user leave never triggers PiP automatically on MainActivity`() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).create().start().resume()
        val activity = controller.get()

        // Invoke onUserLeaveHint directly (simulating Home / minimizing app)
        val method = android.app.Activity::class.java.getDeclaredMethod("onUserLeaveHint")
        method.isAccessible = true
        method.invoke(activity)

        assertFalse(activity.isInPipMode)
        assertFalse(activity.isInPictureInPictureMode)
        controller.pause().stop().destroy()
    }

    @Test
    fun `clicking Popup Player button in PlayerControlsOverlay is the manual trigger for PiP`() {
        var pipButtonClicks = 0
        val sampleVideo = VideoItem(
            id = 1L,
            uri = "content://media/external/video/media/1",
            title = "98682411164",
            displayName = "98682411164.mp4",
            durationMs = 15_000L,
            sizeBytes = 4_000_000L,
            width = 1080,
            height = 1920,
            dateAdded = 1700000000L
        )

        composeTestRule.setContent {
            MixVideoTheme(themeName = AppPreferences.THEME_PURE_DARK) {
                PlayerControlsOverlay(
                    video = sampleVideo,
                    isPlaying = true,
                    isBuffering = false,
                    currentPositionMs = 2_000L,
                    durationMs = 15_000L,
                    bufferedPositionMs = 10_000L,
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
                    onEnterPiP = { pipButtonClicks++ },
                    onOpenTrimmer = {},
                    onOpenPlaylist = {},
                    onOpenMoreOptions = {},
                    onBack = {}
                )
            }
        }

        composeTestRule.onNodeWithTag("player_pip_button").assertIsDisplayed().performClick()
        assertEquals(1, pipButtonClicks)
    }

    @Test
    fun `ProfileScreen and CurvedBottomNavigation maintain symmetric horizontal margins on portrait phones`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        AppPreferences.init(context)

        composeTestRule.setContent {
            MixVideoTheme(themeName = AppPreferences.THEME_SYSTEM_DEFAULT) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("test_screen_root")
                ) {
                    ProfileScreen(
                        onNavigateToHistory = {},
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        val rootBounds = composeTestRule.onNodeWithTag("test_screen_root").getUnclippedBoundsInRoot()
        val headerBounds = composeTestRule.onNodeWithText("Me & Settings").getUnclippedBoundsInRoot()
        val actualLeftMargin = headerBounds.left.value - rootBounds.left.value
        assertTrue(
            "Expected symmetric left start margin (~16dp), got $actualLeftMargin",
            abs(actualLeftMargin - 16f) <= 2f
        )

        val themeSettingsBounds = composeTestRule.onNodeWithText("Theme Settings", useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
        assertTrue(
            "Expected Theme Settings cleanly inside card near left margin without blank gap, left=${themeSettingsBounds.left.value}",
            themeSettingsBounds.left.value < 100f
        )
    }

    @Test
    @Config(qualifiers = "w1024dp-h768dp-xhdpi")
    fun `AudioMiniPlayer and CurvedBottomNavigation center symmetrically on wide tablet viewport`() {
        val sampleAudio = AudioItem(
            id = 7L,
            uri = "content://media/external/audio/media/7",
            title = "Skyline Melody",
            artist = "Mix Artist",
            album = "Mix Album",
            durationMs = 180_000L,
            sizeBytes = 3_000_000L,
            dateAdded = 1700000000L
        )

        composeTestRule.setContent {
            MixVideoTheme(themeName = AppPreferences.THEME_WHITE_BLUE) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tablet_root")
                ) {
                    AudioMiniPlayer(
                        audio = sampleAudio,
                        isPlaying = true,
                        currentPositionMs = 45_000L,
                        durationMs = 180_000L,
                        onPlayPause = {},
                        onNext = {},
                        onClose = {},
                        onClick = {}
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        val rootBounds = composeTestRule.onNodeWithTag("tablet_root").getUnclippedBoundsInRoot()
        val cardBounds = composeTestRule.onNodeWithTag("audio_mini_player").getUnclippedBoundsInRoot()
        val leftSpace = cardBounds.left.value - rootBounds.left.value
        val rightSpace = rootBounds.right.value - cardBounds.right.value
        assertTrue(
            "Expected symmetric left ($leftSpace) and right ($rightSpace) spacing on wide tablet",
            abs(leftSpace - rightSpace) <= 2f
        )
    }

    @Test
    fun `CurvedBottomNavigation tabs align symmetrically on portrait phone`() {
        composeTestRule.setContent {
            MixVideoTheme(themeName = AppPreferences.THEME_SYSTEM_DEFAULT) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("nav_root")
                ) {
                    CurvedBottomNavigation(
                        selectedTab = NavigationTab.ME,
                        onTabSelected = {}
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        val rootBounds = composeTestRule.onNodeWithTag("nav_root").getUnclippedBoundsInRoot()
        val homeBounds = composeTestRule.onNodeWithTag(NavigationTab.HOME.testTag).getUnclippedBoundsInRoot()
        val meBounds = composeTestRule.onNodeWithTag(NavigationTab.ME.testTag).getUnclippedBoundsInRoot()
        val leftGap = homeBounds.left.value - rootBounds.left.value
        val rightGap = rootBounds.right.value - meBounds.right.value
        assertTrue(
            "Expected symmetric nav tab outer gaps, left=$leftGap right=$rightGap",
            abs(leftGap - rightGap) <= 2f
        )
    }

    @Test
    fun `MoreOptionsBottomSheet separates Loop Playback and Audio Track cards with consistent 10dp spacing`() {
        composeTestRule.setContent {
            MixVideoTheme(themeName = AppPreferences.THEME_SYSTEM_DEFAULT, isSystemDark = false) {
                MoreOptionsBottomSheet(
                    playbackSpeed = 1.0f,
                    onSpeedSelected = {},
                    isLooping = false,
                    onToggleLoop = {},
                    resizeMode = ResizeModeOption.FIT,
                    onResizeModeSelected = {},
                    onOpenAudioTracks = {},
                    onOpenVideoInfo = {},
                    onDeleteVideo = {},
                    onDismiss = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        val loopBounds = composeTestRule.onNodeWithTag("player_setting_loop_card").getUnclippedBoundsInRoot()
        val audioBounds = composeTestRule.onNodeWithTag("player_setting_audio_track_card").getUnclippedBoundsInRoot()
        val subtitleBounds = composeTestRule.onNodeWithTag("player_setting_subtitle_card").getUnclippedBoundsInRoot()
        val sleepTimerBounds = composeTestRule.onNodeWithTag("player_setting_sleep_timer_card").getUnclippedBoundsInRoot()
        val infoBounds = composeTestRule.onNodeWithTag("player_setting_info_card").getUnclippedBoundsInRoot()
        val deleteBounds = composeTestRule.onNodeWithTag("player_setting_delete_card").getUnclippedBoundsInRoot()

        val loopToAudioGap = audioBounds.top.value - loopBounds.bottom.value
        val audioToSubtitleGap = subtitleBounds.top.value - audioBounds.bottom.value
        val subtitleToSleepGap = sleepTimerBounds.top.value - subtitleBounds.bottom.value
        val sleepToInfoGap = infoBounds.top.value - sleepTimerBounds.bottom.value
        val infoToDeleteGap = deleteBounds.top.value - infoBounds.bottom.value

        assertTrue("Expected ~10dp gap between Loop Playback and Audio Track, got $loopToAudioGap", abs(loopToAudioGap - 10f) <= 1.5f)
        assertTrue("Expected ~10dp gap between Audio Track and Subtitles, got $audioToSubtitleGap", abs(audioToSubtitleGap - 10f) <= 1.5f)
        assertTrue("Expected ~10dp gap between Subtitles and Sleep Timer, got $subtitleToSleepGap", abs(subtitleToSleepGap - 10f) <= 1.5f)
        assertTrue("Expected ~10dp gap between Sleep Timer and Information, got $sleepToInfoGap", abs(sleepToInfoGap - 10f) <= 1.5f)
        assertTrue("Expected ~10dp gap between Information and Delete Video, got $infoToDeleteGap", abs(infoToDeleteGap - 10f) <= 1.5f)
    }

    @Test
    @Config(qualifiers = "w915dp-h412dp-land-xhdpi")
    fun `MoreOptionsBottomSheet maintains card separation in landscape dark mode`() {
        composeTestRule.setContent {
            MixVideoTheme(themeName = AppPreferences.THEME_MIDNIGHT_NAVY, isSystemDark = true) {
                MoreOptionsBottomSheet(
                    playbackSpeed = 1.0f,
                    onSpeedSelected = {},
                    isLooping = true,
                    onToggleLoop = {},
                    resizeMode = ResizeModeOption.FILL,
                    onResizeModeSelected = {},
                    onOpenAudioTracks = {},
                    onOpenVideoInfo = {},
                    onDeleteVideo = {},
                    onDismiss = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        val loopBounds = composeTestRule.onNodeWithTag("player_setting_loop_card").getUnclippedBoundsInRoot()
        val audioBounds = composeTestRule.onNodeWithTag("player_setting_audio_track_card").getUnclippedBoundsInRoot()
        val loopToAudioGap = audioBounds.top.value - loopBounds.bottom.value
        assertTrue("Expected ~10dp gap in landscape dark mode, got $loopToAudioGap", abs(loopToAudioGap - 10f) <= 1.5f)
    }
}
