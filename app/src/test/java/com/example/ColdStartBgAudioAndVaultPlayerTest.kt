package com.example

import android.app.Application
import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.VideoItem
import com.example.data.preferences.AppPreferences
import com.example.ui.components.NavigationTab
import com.example.ui.player.PlayerControlsOverlay
import com.example.ui.profile.ProfileScreen
import com.example.ui.theme.MixVideoTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w360dp-h640dp-xhdpi")
class ColdStartBgAudioAndVaultPlayerTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var application: Application

    @Before
    fun setUp() {
        application = ApplicationProvider.getApplicationContext()
        val prefs = application.getSharedPreferences("mix_video_prefs", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
        AppPreferences.reloadForTesting(application)
    }

    @Test
    fun `fresh install defaults Background Audio to OFF and never auto-enables`() {
        assertFalse(AppPreferences.DEFAULT_BACKGROUND_AUDIO)
        assertFalse(AppPreferences.backgroundAudio.value)

        // Calling init again on a fresh install must keep it OFF
        AppPreferences.init(application)
        assertFalse(AppPreferences.backgroundAudio.value)
    }

    @Test
    fun `Background Audio toggle starts OFF responds immediately and persists across restart`() {
        composeTestRule.setContent {
            MixVideoTheme(themeName = AppPreferences.THEME_SYSTEM_DEFAULT, isSystemDark = false) {
                ProfileScreen(
                    onNavigateToHistory = {},
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
        composeTestRule.waitForIdle()

        val switchNode = composeTestRule.onNodeWithTag("background_audio_switch")
        switchNode.performScrollTo()
        switchNode.assertIsDisplayed()
        switchNode.assertIsOff()

        // Turn ON
        switchNode.performClick()
        composeTestRule.waitForIdle()
        assertTrue(AppPreferences.backgroundAudio.value)
        switchNode.assertIsOn()

        // Simulate restart
        AppPreferences.reloadForTesting(application)
        assertTrue(AppPreferences.backgroundAudio.value)

        // Turn back OFF
        switchNode.performClick()
        composeTestRule.waitForIdle()
        assertFalse(AppPreferences.backgroundAudio.value)
        switchNode.assertIsOff()

        // Simulate restart again
        AppPreferences.reloadForTesting(application)
        assertFalse(AppPreferences.backgroundAudio.value)
    }

    @Test
    fun `cold start splash shows and after finish Home Audio Me tabs respond on first tap`() {
        composeTestRule.mainClock.autoAdvance = false
        composeTestRule.setContent {
            MixVideoTheme(themeName = AppPreferences.THEME_SYSTEM_DEFAULT, isSystemDark = false) {
                MixVideoApp()
            }
        }

        // Splash is visible initially while main navigation mounts underneath
        composeTestRule.mainClock.advanceTimeByFrame()
        composeTestRule.onNodeWithTag("splash_screen").assertIsDisplayed()

        // Splash remains visible just before 1800ms and dismisses right after 1800ms
        composeTestRule.mainClock.advanceTimeBy(1700L)
        composeTestRule.onNodeWithTag("splash_screen").assertIsDisplayed()
        composeTestRule.mainClock.advanceTimeBy(200L)
        composeTestRule.mainClock.autoAdvance = true
        composeTestRule.waitForIdle()

        // Splash dismissed and bottom navigation is ready
        assertEquals(0, composeTestRule.onAllNodesWithTag("splash_screen").fetchSemanticsNodes().size)
        composeTestRule.onNodeWithTag(NavigationTab.HOME.testTag).assertIsDisplayed()
        composeTestRule.onNodeWithTag(NavigationTab.AUDIO.testTag).assertIsDisplayed()
        composeTestRule.onNodeWithTag(NavigationTab.ME.testTag).assertIsDisplayed()

        // First tap on Audio opens Audio screen immediately
        composeTestRule.onNodeWithTag(NavigationTab.AUDIO.testTag).performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Audio", useUnmergedTree = true).assertIsDisplayed()

        // First tap on Me opens Me & Settings screen immediately with Background Audio OFF
        composeTestRule.onNodeWithTag(NavigationTab.ME.testTag).performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Me & Settings", useUnmergedTree = true).assertIsDisplayed()

        // Tap back to Home
        composeTestRule.onNodeWithTag(NavigationTab.HOME.testTag).performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("home_search_button").assertIsDisplayed()
    }

    @Test
    fun `PlayerControlsOverlay keeps all controls visible and unclipped on narrow portrait with long timestamps`() {
        val sampleVideo = VideoItem(
            id = 1L,
            uri = "file:///vault/secret.mp4",
            title = "Very Long Private Folder Video Title For Clipping Verification",
            displayName = "Very Long Private Folder Video Title For Clipping Verification.mp4",
            durationMs = 86_399_000L, // 23:59:59
            sizeBytes = 100_000_000L,
            width = 1920,
            height = 1080,
            dateAdded = 1L,
            path = "/vault/secret.mp4",
            bucketId = "private_vault",
            bucketName = "Private Folder"
        )

        composeTestRule.setContent {
            MixVideoTheme(themeName = AppPreferences.THEME_MIDNIGHT_NAVY, isSystemDark = true) {
                Box(modifier = Modifier.size(360.dp, 640.dp)) {
                    PlayerControlsOverlay(
                        video = sampleVideo,
                        isPlaying = true,
                        isBuffering = false,
                        currentPositionMs = 45_296_000L, // 12:34:56
                        durationMs = 86_399_000L, // 23:59:59
                        bufferedPositionMs = 50_000_000L,
                        isMuted = false,
                        isLocked = false,
                        playbackSpeed = 1.0f,
                        isFullscreen = false,
                        hasPrevious = true,
                        hasNext = true,
                        controlsVisible = true,
                        showTrimmerButton = false,
                        showPipButton = false,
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
        composeTestRule.waitForIdle()

        val requiredTags = listOf(
            "player_back_button",
            "player_play_pause_button",
            "player_lock_button",
            "player_background_play_button",
            "player_mute_button",
            "player_speed_button",
            "player_rotation_button",
            "player_fullscreen_button"
        )
        for (tag in requiredTags) {
            val bounds = composeTestRule.onNodeWithTag(tag)
                .assertIsDisplayed()
                .getUnclippedBoundsInRoot()
            assertTrue("Control $tag left edge clipped: $bounds", bounds.left.value >= -0.5f)
            assertTrue("Control $tag right edge clipped: $bounds", bounds.right.value <= 360.5f)
            assertTrue("Control $tag top edge clipped: $bounds", bounds.top.value >= -0.5f)
            assertTrue("Control $tag bottom edge clipped: $bounds", bounds.bottom.value <= 640.5f)
        }
    }

    @Test
    @Config(sdk = [36], qualifiers = "w640dp-h360dp-xhdpi")
    fun `PlayerControlsOverlay keeps all controls visible and unclipped in landscape`() {
        val sampleVideo = VideoItem(
            id = 2L,
            uri = "file:///vault/landscape.mp4",
            title = "Private Landscape Video",
            displayName = "Private Landscape Video.mp4",
            durationMs = 3_661_000L,
            sizeBytes = 50_000_000L,
            width = 1920,
            height = 1080,
            dateAdded = 1L,
            path = "/vault/landscape.mp4",
            bucketId = "private_vault",
            bucketName = "Private Folder"
        )

        composeTestRule.setContent {
            MixVideoTheme(themeName = AppPreferences.THEME_MIDNIGHT_NAVY, isSystemDark = true) {
                Box(modifier = Modifier.size(640.dp, 360.dp)) {
                    PlayerControlsOverlay(
                        video = sampleVideo,
                        isPlaying = true,
                        isBuffering = false,
                        currentPositionMs = 1_234_000L,
                        durationMs = 3_661_000L,
                        bufferedPositionMs = 2_000_000L,
                        isMuted = false,
                        isLocked = false,
                        playbackSpeed = 1.0f,
                        isFullscreen = false,
                        hasPrevious = true,
                        hasNext = true,
                        controlsVisible = true,
                        showTrimmerButton = false,
                        showPipButton = false,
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
        composeTestRule.waitForIdle()

        val requiredTags = listOf(
            "player_back_button",
            "player_play_pause_button",
            "player_lock_button",
            "player_background_play_button",
            "player_mute_button",
            "player_speed_button",
            "player_rotation_button",
            "player_fullscreen_button"
        )
        for (tag in requiredTags) {
            val bounds = composeTestRule.onNodeWithTag(tag)
                .assertIsDisplayed()
                .getUnclippedBoundsInRoot()
            assertTrue("Control $tag left edge clipped: $bounds", bounds.left.value >= -0.5f)
            assertTrue("Control $tag right edge clipped: $bounds", bounds.right.value <= 640.5f)
            assertTrue("Control $tag top edge clipped: $bounds", bounds.top.value >= -0.5f)
            assertTrue("Control $tag bottom edge clipped: $bounds", bounds.bottom.value <= 360.5f)
        }
    }

    @Test
    fun `Background Audio toggle controls video background playback only`() {
        // Toggle OFF -> video pauses on minimize (unless actively in PiP)
        assertTrue(
            "Video must pause on ON_STOP when Background Audio is OFF",
            com.example.ui.player.shouldPauseVideoOnStop(
                isInPip = false,
                wasInPipSession = false,
                backgroundAudioActive = false
            )
        )
        // Toggle ON -> video continues playing audio in background
        assertFalse(
            "Video must keep playing on ON_STOP when Background Audio is ON",
            com.example.ui.player.shouldPauseVideoOnStop(
                isInPip = false,
                wasInPipSession = false,
                backgroundAudioActive = true
            )
        )
        // Active PiP -> always keep playing regardless of toggle
        assertFalse(
            com.example.ui.player.shouldPauseVideoOnStop(
                isInPip = true,
                wasInPipSession = true,
                backgroundAudioActive = false
            )
        )
        // Closing floating PiP window -> pause cleanly even if Background Audio is ON
        assertTrue(
            com.example.ui.player.shouldPauseVideoOnStop(
                isInPip = false,
                wasInPipSession = true,
                backgroundAudioActive = true
            )
        )
    }

    @Test
    fun `audio music playback continues when app is minimized regardless of Background Audio toggle`() {
        val isPlayingField = com.example.audio.AudioPlayerManager::class.java
            .getDeclaredField("_isPlaying")
            .apply { isAccessible = true }
        @Suppress("UNCHECKED_CAST")
        val isPlayingFlow = isPlayingField.get(com.example.audio.AudioPlayerManager)
            as kotlinx.coroutines.flow.MutableStateFlow<Boolean>
        val originalPlaying = isPlayingFlow.value
        val shadowApp = org.robolectric.Shadows.shadowOf(application)

        try {
            // Case 1: Background Audio OFF (fresh default) -> minimize app
            AppPreferences.setBackgroundAudio(application, false)
            isPlayingFlow.value = true
            val controllerOff = org.robolectric.Robolectric.buildActivity(MainActivity::class.java)
                .create().start().resume()
            controllerOff.pause().stop()
            assertTrue(
                "Audio playback must NOT pause when app is minimized with Background Audio OFF",
                com.example.audio.AudioPlayerManager.isPlaying.value
            )
            // Ensure no pause/stop intent was sent to AudioPlaybackService
            var nextIntent = shadowApp.nextStartedService
            while (nextIntent != null) {
                assertFalse(
                    "Unexpected pause/stop intent sent to AudioPlaybackService: ${nextIntent.action}",
                    nextIntent.action == com.example.audio.AudioPlaybackService.ACTION_PAUSE ||
                        nextIntent.action == com.example.audio.AudioPlaybackService.ACTION_STOP
                )
                nextIntent = shadowApp.nextStartedService
            }
            controllerOff.destroy()

            // Case 2: Background Audio ON -> minimize app
            AppPreferences.setBackgroundAudio(application, true)
            isPlayingFlow.value = true
            val controllerOn = org.robolectric.Robolectric.buildActivity(MainActivity::class.java)
                .create().start().resume()
            controllerOn.pause().stop()
            assertTrue(
                "Audio playback must keep playing when app is minimized with Background Audio ON",
                com.example.audio.AudioPlayerManager.isPlaying.value
            )
            nextIntent = shadowApp.nextStartedService
            while (nextIntent != null) {
                assertFalse(
                    "Unexpected pause/stop intent sent to AudioPlaybackService: ${nextIntent.action}",
                    nextIntent.action == com.example.audio.AudioPlaybackService.ACTION_PAUSE ||
                        nextIntent.action == com.example.audio.AudioPlaybackService.ACTION_STOP
                )
                nextIntent = shadowApp.nextStartedService
            }
            controllerOn.destroy()
        } finally {
            isPlayingFlow.value = originalPlaying
        }
    }

    @Test
    fun `version metadata is updated to 20_9_34`() {
        assertEquals("20.9.41", BuildConfig.VERSION_NAME)
        assertEquals(200941, BuildConfig.VERSION_CODE)
    }
}
