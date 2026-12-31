package com.example

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.VideoItem
import com.example.ui.components.VideoInformationDialog
import com.example.ui.player.AudioTrackSelectionDialog
import com.example.ui.player.MoreOptionsBottomSheet
import com.example.ui.player.PlaybackSpeedBottomSheet
import com.example.ui.player.PlayerControlsOverlay
import com.example.ui.player.ResizeModeOption
import com.example.ui.player.VideoPlaylistBottomSheet
import com.example.ui.theme.MixVideoTheme
import com.example.ui.vault.resolveVaultNavBarVisible
import com.example.ui.vault.resolveVaultStatusBarVisible
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w360dp-h780dp-xxhdpi")
class VaultVideoPlayerAuditTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun sampleVideo(id: Long = 1L, title: String = "Private Clip.mp4") = VideoItem(
        id = id,
        uri = "vault://$id",
        title = title,
        displayName = title,
        durationMs = 180_000L,
        sizeBytes = 25_000_000L,
        width = 1920,
        height = 1080,
        dateAdded = 1700000000L,
        path = "Private Folder",
        bucketId = "private_vault",
        bucketName = "Private Folder"
    )

    @Test
    fun `conditional status bar visibility matches exact controls and settings rules`() {
        // Controls visible -> show status bar
        assertTrue(resolveVaultStatusBarVisible(controlsVisible = true, isAudioMode = false, isAnyOverlayOpen = false, isGestureActive = false, hasPlaybackError = false))
        // Controls hidden and no settings interface open -> hide status bar
        assertFalse(resolveVaultStatusBarVisible(controlsVisible = false, isAudioMode = false, isAnyOverlayOpen = false, isGestureActive = false, hasPlaybackError = false))
        // Settings/panel open even if controlsVisible is false -> show status bar
        assertTrue(resolveVaultStatusBarVisible(controlsVisible = false, isAudioMode = false, isAnyOverlayOpen = true, isGestureActive = false, hasPlaybackError = false))
        // Audio mode active -> show status bar
        assertTrue(resolveVaultStatusBarVisible(controlsVisible = false, isAudioMode = true, isAnyOverlayOpen = false, isGestureActive = false, hasPlaybackError = false))
        // Active drag gesture -> hide status bar
        assertFalse(resolveVaultStatusBarVisible(controlsVisible = true, isAudioMode = false, isAnyOverlayOpen = false, isGestureActive = true, hasPlaybackError = false))
        // Playback error screen -> hide status bar
        assertFalse(resolveVaultStatusBarVisible(controlsVisible = true, isAudioMode = false, isAnyOverlayOpen = true, isGestureActive = false, hasPlaybackError = true))

        // Nav bar rules
        assertTrue(resolveVaultNavBarVisible(controlsVisible = true, isAudioMode = false, isAnyOverlayOpen = false, isFullscreen = false, isLandscape = false, hasPlaybackError = false))
        assertTrue(resolveVaultNavBarVisible(controlsVisible = false, isAudioMode = false, isAnyOverlayOpen = true, isFullscreen = false, isLandscape = false, hasPlaybackError = false))
        assertFalse(resolveVaultNavBarVisible(controlsVisible = false, isAudioMode = false, isAnyOverlayOpen = false, isFullscreen = false, isLandscape = false, hasPlaybackError = false))
        assertFalse(resolveVaultNavBarVisible(controlsVisible = true, isAudioMode = false, isAnyOverlayOpen = true, isFullscreen = true, isLandscape = false, hasPlaybackError = false))
        assertFalse(resolveVaultNavBarVisible(controlsVisible = true, isAudioMode = false, isAnyOverlayOpen = true, isFullscreen = false, isLandscape = true, hasPlaybackError = false))
    }

    @Test
    fun `portrait player control buttons all fire callbacks and meet 48dp touch targets`() {
        val video = sampleVideo()
        var backCount = 0
        var playlistCount = 0
        var moreCount = 0
        var lockCount = 0
        var bgPlayCount = 0
        var prevCount = 0
        var playPauseCount = 0
        var nextCount = 0
        var muteCount = 0
        var speedCount = 0
        var rotateCount = 0
        var fullscreenCount = 0

        composeRule.setContent {
            MixVideoTheme {
                Box(modifier = Modifier.size(width = 360.dp, height = 780.dp)) {
                    PlayerControlsOverlay(
                        video = video,
                        isPlaying = true,
                        isBuffering = false,
                        currentPositionMs = 45_000L,
                        durationMs = 180_000L,
                        bufferedPositionMs = 90_000L,
                        isMuted = false,
                        isLocked = false,
                        playbackSpeed = 1.0f,
                        isFullscreen = false,
                        hasPrevious = true,
                        hasNext = true,
                        controlsVisible = true,
                        showTrimmerButton = false,
                        showPipButton = false,
                        onPlayPause = { playPauseCount++ },
                        onSeekTo = {},
                        onPrevious = { prevCount++ },
                        onNext = { nextCount++ },
                        onToggleMute = { muteCount++ },
                        onToggleLock = { lockCount++ },
                        onToggleFullscreen = { fullscreenCount++ },
                        onToggleOrientation = { rotateCount++ },
                        onOpenTrimmer = {},
                        onOpenPlaylist = { playlistCount++ },
                        onOpenSpeedSelector = { speedCount++ },
                        onOpenMoreOptions = { moreCount++ },
                        onBack = { backCount++ },
                        onToggleBackgroundPlay = { bgPlayCount++ }
                    )
                }
            }
        }
        composeRule.waitForIdle()

        val buttonTags = listOf(
            "player_back_button",
            "player_playlist_button",
            "player_more_button",
            "player_lock_button",
            "player_background_play_button",
            "player_previous_button",
            "player_play_pause_button",
            "player_next_button",
            "player_mute_button",
            "player_speed_button",
            "player_rotation_button",
            "player_fullscreen_button"
        )
        for (tag in buttonTags) {
            val bounds = composeRule.onNodeWithTag(tag).assertIsDisplayed().getUnclippedBoundsInRoot()
            val width = bounds.right - bounds.left
            val height = bounds.bottom - bounds.top
            assertTrue("Button $tag width $width < 47dp", width >= 47.dp)
            assertTrue("Button $tag height $height < 47dp", height >= 47.dp)
            composeRule.onNodeWithTag(tag).performClick()
        }
        composeRule.waitForIdle()

        assertEquals(1, backCount)
        assertEquals(1, playlistCount)
        assertEquals(1, moreCount)
        assertEquals(1, lockCount)
        assertEquals(1, bgPlayCount)
        assertEquals(1, prevCount)
        assertEquals(1, playPauseCount)
        assertEquals(1, nextCount)
        assertEquals(1, muteCount)
        assertEquals(1, speedCount)
        assertEquals(1, rotateCount)
        assertEquals(1, fullscreenCount)
    }

    @Test
    @Config(qualifiers = "w780dp-h360dp-xxhdpi")
    fun `landscape player control buttons all fire callbacks and stay visible`() {
        val video = sampleVideo()
        var playPauseCount = 0
        var speedCount = 0
        var playlistCount = 0
        var moreCount = 0
        var lockCount = 0

        composeRule.setContent {
            MixVideoTheme {
                Box(modifier = Modifier.size(width = 780.dp, height = 360.dp)) {
                    PlayerControlsOverlay(
                        video = video,
                        isPlaying = false,
                        isBuffering = false,
                        currentPositionMs = 15_000L,
                        durationMs = 180_000L,
                        bufferedPositionMs = 60_000L,
                        isMuted = true,
                        isLocked = false,
                        playbackSpeed = 1.5f,
                        isFullscreen = true,
                        hasPrevious = true,
                        hasNext = true,
                        controlsVisible = true,
                        showTrimmerButton = false,
                        showPipButton = false,
                        onPlayPause = { playPauseCount++ },
                        onSeekTo = {},
                        onPrevious = {},
                        onNext = {},
                        onToggleMute = {},
                        onToggleLock = { lockCount++ },
                        onToggleFullscreen = {},
                        onToggleOrientation = {},
                        onOpenTrimmer = {},
                        onOpenPlaylist = { playlistCount++ },
                        onOpenSpeedSelector = { speedCount++ },
                        onOpenMoreOptions = { moreCount++ },
                        onBack = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("player_play_pause_button").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("player_speed_button").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("player_playlist_button").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("player_more_button").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("player_lock_button").assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        assertEquals(1, playPauseCount)
        assertEquals(1, speedCount)
        assertEquals(1, playlistCount)
        assertEquals(1, moreCount)
        assertEquals(1, lockCount)
    }

    @Test
    fun `speed sheet selects speed and close button meets 48dp touch target`() {
        var selectedSpeed = 1.0f
        var dismissed = false

        composeRule.setContent {
            MixVideoTheme {
                Box(modifier = Modifier.size(width = 360.dp, height = 780.dp)) {
                    PlaybackSpeedBottomSheet(
                        playbackSpeed = selectedSpeed,
                        onSpeedSelected = { selectedSpeed = it },
                        onDismiss = { dismissed = true }
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("playback_speed_sheet").assertIsDisplayed()
        val closeBounds = composeRule.onNodeWithTag("panel_close_button").getUnclippedBoundsInRoot()
        assertTrue((closeBounds.right - closeBounds.left) >= 47.dp)
        composeRule.onNodeWithTag("speed_option_1.5x").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertEquals(1.5f, selectedSpeed, 0.001f)
        assertTrue(dismissed)
    }

    @Test
    fun `settings sheet toggles loop and triggers audio info and delete actions`() {
        var loopValue = false
        var openedAudio = false
        var openedInfo = false
        var deleted = false

        composeRule.setContent {
            MixVideoTheme {
                Box(modifier = Modifier.size(width = 360.dp, height = 780.dp)) {
                    MoreOptionsBottomSheet(
                        playbackSpeed = 1.0f,
                        onSpeedSelected = {},
                        isLooping = loopValue,
                        onToggleLoop = { loopValue = it },
                        resizeMode = ResizeModeOption.FIT,
                        onResizeModeSelected = {},
                        onOpenAudioTracks = { openedAudio = true },
                        onOpenVideoInfo = { openedInfo = true },
                        onDeleteVideo = { deleted = true },
                        onDismiss = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("player_settings_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("player_setting_loop_switch").assertIsDisplayed().performClick()
        assertTrue(loopValue)
        composeRule.onNodeWithTag("player_setting_audio_track_card").assertIsDisplayed().performClick()
        assertTrue(openedAudio)
        composeRule.onNodeWithTag("player_setting_info_card").assertIsDisplayed().performClick()
        assertTrue(openedInfo)
        composeRule.onNodeWithTag("player_setting_delete_card").assertIsDisplayed().performClick()
        assertTrue(deleted)
    }

    @Test
    fun `audio tracks and playlist panels work cleanly inside dialog window`() {
        val v1 = sampleVideo(1L, "First.mp4")
        val v2 = sampleVideo(2L, "Second.mp4")
        var pickedUri = ""

        composeRule.setContent {
            MixVideoTheme {
                var showSpeed by remember { mutableStateOf(false) }
                var showPlaylist by remember { mutableStateOf(false) }
                var showSettings by remember { mutableStateOf(false) }
                var showAudio by remember { mutableStateOf(false) }
                var showInfo by remember { mutableStateOf(false) }
                var isLocked by remember { mutableStateOf(false) }
                var speed by remember { mutableFloatStateOf(1.0f) }

                Dialog(
                    onDismissRequest = {},
                    properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
                ) {
                    Box(modifier = Modifier.size(width = 360.dp, height = 780.dp)) {
                        val anyOpen = showSpeed || showPlaylist || showSettings || showAudio || showInfo
                        if (!anyOpen) {
                            PlayerControlsOverlay(
                                video = v1,
                                isPlaying = true,
                                isBuffering = false,
                                currentPositionMs = 10_000L,
                                durationMs = 180_000L,
                                bufferedPositionMs = 45_000L,
                                isMuted = false,
                                isLocked = isLocked,
                                playbackSpeed = speed,
                                isFullscreen = false,
                                hasPrevious = false,
                                hasNext = true,
                                controlsVisible = true,
                                showTrimmerButton = false,
                                showPipButton = false,
                                onPlayPause = {},
                                onSeekTo = {},
                                onPrevious = {},
                                onNext = {},
                                onToggleMute = {},
                                onToggleLock = { isLocked = !isLocked },
                                onToggleFullscreen = {},
                                onToggleOrientation = {},
                                onOpenTrimmer = {},
                                onOpenPlaylist = { showPlaylist = true },
                                onOpenSpeedSelector = { showSpeed = true },
                                onOpenMoreOptions = { showSettings = true },
                                onBack = {}
                            )
                        }
                        if (showSpeed) {
                            PlaybackSpeedBottomSheet(
                                playbackSpeed = speed,
                                onSpeedSelected = { speed = it },
                                onDismiss = { showSpeed = false }
                            )
                        }
                        if (showPlaylist) {
                            VideoPlaylistBottomSheet(
                                currentVideo = v1,
                                playlist = listOf(v1, v2),
                                onVideoSelected = { pickedUri = it.uri },
                                onDismiss = { showPlaylist = false }
                            )
                        }
                        if (showSettings) {
                            MoreOptionsBottomSheet(
                                playbackSpeed = speed,
                                onSpeedSelected = { speed = it },
                                isLooping = false,
                                onToggleLoop = {},
                                resizeMode = ResizeModeOption.FIT,
                                onResizeModeSelected = {},
                                onOpenAudioTracks = { showAudio = true },
                                onOpenVideoInfo = { showInfo = true },
                                onDeleteVideo = {},
                                onDismiss = { showSettings = false }
                            )
                        }
                        if (showAudio) {
                            AudioTrackSelectionDialog(
                                tracks = emptyList(),
                                onSelectTrack = {},
                                onDismiss = { showAudio = false }
                            )
                        }
                        if (showInfo) {
                            VideoInformationDialog(
                                video = v1,
                                onDismiss = { showInfo = false },
                                playerGlassStyle = true
                            )
                        }
                    }
                }
            }
        }
        composeRule.waitForIdle()

        // Speed sheet opens visibly INSIDE Dialog
        composeRule.onNodeWithTag("player_speed_button").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("playback_speed_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("speed_option_1.25x").assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        // Playlist sheet opens visibly INSIDE Dialog and selects video
        composeRule.onNodeWithTag("player_playlist_button").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("video_playlist_sheet").assertIsDisplayed()
        composeRule.onNodeWithText("Second.mp4").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertEquals("vault://2", pickedUri)

        // Settings -> Audio Tracks opens visibly INSIDE Dialog
        composeRule.onNodeWithTag("player_more_button").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("player_settings_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("player_setting_audio_track_card").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("audio_tracks_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("panel_close_button").assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        // Lock -> Unlock
        composeRule.onNodeWithTag("player_lock_button").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("player_unlock_button").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("player_play_pause_button").assertIsDisplayed()
    }

    @Test
    fun `fullscreen dialog window pins frame and disables fitInsetsTypes so status bar never shifts controls`() {
        var capturedWindow: android.view.Window? = null

        composeRule.setContent {
            MixVideoTheme {
                Dialog(
                    onDismissRequest = {},
                    properties = DialogProperties(
                        usePlatformDefaultWidth = false,
                        decorFitsSystemWindows = false,
                        securePolicy = androidx.compose.ui.window.SecureFlagPolicy.SecureOn
                    )
                ) {
                    val view = androidx.compose.ui.platform.LocalView.current
                    androidx.compose.runtime.DisposableEffect(view) {
                        val window = (view.parent as? androidx.compose.ui.window.DialogWindowProvider)?.window
                        if (window != null) {
                            com.example.ui.vault.configureFullscreenPlayerDialogWindow(window)
                            capturedWindow = window
                        }
                        onDispose {}
                    }
                    Box(modifier = Modifier.size(width = 360.dp, height = 780.dp))
                }
            }
        }
        composeRule.waitForIdle()

        val window = capturedWindow
        assertTrue("Expected Dialog window to be captured", window != null)
        val lp = window!!.attributes
        assertTrue((lp.flags and android.view.WindowManager.LayoutParams.FLAG_SECURE) != 0)
        assertTrue((lp.flags and android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) != 0)
        assertTrue((lp.flags and android.view.WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN) != 0)
        assertTrue((lp.flags and android.view.WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS) != 0)
        assertEquals(0, lp.flags and android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        assertTrue(
            "Expected width MATCH_PARENT or 1080, got ${lp.width}",
            lp.width == android.view.ViewGroup.LayoutParams.MATCH_PARENT || lp.width == 1080
        )
        assertTrue(
            "Expected height MATCH_PARENT or 2340, got ${lp.height}",
            lp.height == android.view.ViewGroup.LayoutParams.MATCH_PARENT || lp.height == 2340
        )
        assertEquals(android.view.Gravity.FILL, lp.gravity)
        assertEquals(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING, lp.softInputMode)
        assertEquals(0, lp.fitInsetsTypes)
        assertEquals(0, lp.fitInsetsSides)
        assertEquals(
            android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES,
            lp.layoutInDisplayCutoutMode
        )
    }

    @Test
    fun `bottom player controls stay pinned inside screen when status bar toggles repeatedly`() {
        val video = sampleVideo()
        var rootView: android.view.View? = null
        val densityPx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
            .resources.displayMetrics.density
        val statusBarPx = (36 * densityPx).toInt()
        val navBarPx = (24 * densityPx).toInt()

        composeRule.setContent {
            MixVideoTheme {
                rootView = androidx.compose.ui.platform.LocalView.current
                Box(modifier = Modifier.size(width = 360.dp, height = 780.dp)) {
                    PlayerControlsOverlay(
                        video = video,
                        isPlaying = true,
                        isBuffering = false,
                        currentPositionMs = 45_000L,
                        durationMs = 180_000L,
                        bufferedPositionMs = 90_000L,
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
                        onOpenSpeedSelector = {},
                        onOpenMoreOptions = {},
                        onBack = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()

        val bottomTags = listOf(
            "video_progress_slider",
            "player_mute_button",
            "player_speed_button",
            "player_rotation_button",
            "player_fullscreen_button"
        )

        fun dispatchBars(showStatus: Boolean) {
            composeRule.runOnUiThread {
                val insets = androidx.core.view.WindowInsetsCompat.Builder()
                    .setInsets(
                        androidx.core.view.WindowInsetsCompat.Type.statusBars(),
                        androidx.core.graphics.Insets.of(0, if (showStatus) statusBarPx else 0, 0, 0)
                    )
                    .setInsets(
                        androidx.core.view.WindowInsetsCompat.Type.navigationBars(),
                        androidx.core.graphics.Insets.of(0, 0, 0, navBarPx)
                    )
                    .build()
                rootView?.dispatchApplyWindowInsets(insets.toWindowInsets()!!)
            }
            composeRule.waitForIdle()
        }

        // Capture baseline with status bar hidden
        dispatchBars(showStatus = false)
        val baselineTops = bottomTags.associateWith {
            composeRule.onNodeWithTag(it).assertIsDisplayed().getUnclippedBoundsInRoot().top
        }
        val baselineBottoms = bottomTags.associateWith {
            composeRule.onNodeWithTag(it).assertIsDisplayed().getUnclippedBoundsInRoot().bottom
        }

        // Toggle status bar visible/hidden 3 times and assert zero downward movement and full visibility
        repeat(3) {
            dispatchBars(showStatus = true)
            for (tag in bottomTags) {
                val bounds = composeRule.onNodeWithTag(tag).assertIsDisplayed().getUnclippedBoundsInRoot()
                assertTrue("$tag bottom (${bounds.bottom}) exceeds viewport height 780dp", bounds.bottom <= 780.dp)
                assertEquals("$tag top shifted when status bar appeared", baselineTops[tag]!!.value, bounds.top.value, 1.0f)
                assertEquals("$tag bottom shifted when status bar appeared", baselineBottoms[tag]!!.value, bounds.bottom.value, 1.0f)
            }
            dispatchBars(showStatus = false)
            for (tag in bottomTags) {
                val bounds = composeRule.onNodeWithTag(tag).assertIsDisplayed().getUnclippedBoundsInRoot()
                assertTrue("$tag bottom (${bounds.bottom}) exceeds viewport height 780dp", bounds.bottom <= 780.dp)
                assertEquals("$tag top shifted when status bar hid", baselineTops[tag]!!.value, bounds.top.value, 1.0f)
            }
        }
    }

    @Test
    fun `portrait top and bottom right player button groups are compact right-aligned and all clickable`() {
        val video = sampleVideo(title = "ssstik.io_1796874460504")
        var playlistClicks = 0
        var trimClicks = 0
        var pipClicks = 0
        var moreClicks = 0
        var muteClicks = 0
        var speedClicks = 0
        var rotateClicks = 0
        var fullscreenClicks = 0

        composeRule.setContent {
            MixVideoTheme {
                Box(modifier = Modifier.size(width = 360.dp, height = 780.dp)) {
                    PlayerControlsOverlay(
                        video = video,
                        isPlaying = true,
                        isBuffering = false,
                        currentPositionMs = 2_000L,
                        durationMs = 14_000L,
                        bufferedPositionMs = 14_000L,
                        isMuted = false,
                        isLocked = false,
                        playbackSpeed = 1.0f,
                        isFullscreen = false,
                        hasPrevious = true,
                        hasNext = true,
                        controlsVisible = true,
                        showTrimmerButton = true,
                        showPipButton = true,
                        onPlayPause = {},
                        onSeekTo = {},
                        onPrevious = {},
                        onNext = {},
                        onToggleMute = { muteClicks++ },
                        onToggleLock = {},
                        onToggleFullscreen = { fullscreenClicks++ },
                        onToggleOrientation = { rotateClicks++ },
                        onEnterPiP = { pipClicks++ },
                        onOpenTrimmer = { trimClicks++ },
                        onOpenPlaylist = { playlistClicks++ },
                        onOpenSpeedSelector = { speedClicks++ },
                        onOpenMoreOptions = { moreClicks++ },
                        onBack = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()

        val topTags = listOf("player_playlist_button", "player_trim_button", "player_pip_button", "player_more_button")
        val bottomTags = listOf("player_mute_button", "player_ab_repeat_button", "player_speed_button", "player_rotation_button", "player_fullscreen_button")

        val topCenters = topTags.map { tag ->
            val b = composeRule.onNodeWithTag(tag).assertIsDisplayed().getUnclippedBoundsInRoot()
            assertTrue("$tag clipped past right edge: ${b.right}", b.right <= 360.dp)
            composeRule.onNodeWithTag(tag).performClick()
            ((b.left + b.right) / 2f).value
        }
        val bottomCenters = bottomTags.map { tag ->
            val b = composeRule.onNodeWithTag(tag).assertIsDisplayed().getUnclippedBoundsInRoot()
            assertTrue("$tag clipped past right edge: ${b.right}", b.right <= 360.dp)
            composeRule.onNodeWithTag(tag).performClick()
            ((b.left + b.right) / 2f).value
        }
        composeRule.waitForIdle()

        // Verify compact balanced center-to-center spacing (36dp top, 38dp bottom)
        for (i in 0 until 3) {
            assertEquals("Top button gap $i should be 36dp", 36f, topCenters[i + 1] - topCenters[i], 1.5f)
        }
        for (i in 0 until bottomCenters.lastIndex) {
            assertEquals("Bottom button gap $i should be 38dp", 38f, bottomCenters[i + 1] - bottomCenters[i], 1.5f)
        }
        // Verify compact group total width (5 bottom controls @ 48dp with -10dp spacing = 200dp)
        val topRow = composeRule.onNodeWithTag("player_top_right_controls_row").getUnclippedBoundsInRoot()
        val bottomRow = composeRule.onNodeWithTag("player_right_controls_row").getUnclippedBoundsInRoot()
        assertEquals(156f, (topRow.right - topRow.left).value, 2f)
        assertEquals(200f, (bottomRow.right - bottomRow.left).value, 2f)

        assertEquals(1, playlistClicks)
        assertEquals(1, trimClicks)
        assertEquals(1, pipClicks)
        assertEquals(1, moreClicks)
        assertEquals(1, muteClicks)
        assertEquals(1, speedClicks)
        assertEquals(1, rotateClicks)
        assertEquals(1, fullscreenClicks)
    }

    @Test
    @Config(qualifiers = "w780dp-h360dp-xxhdpi")
    fun `landscape top and bottom right player button groups are compact right-aligned and all clickable`() {
        val video = sampleVideo(title = "ssstik.io_1796874460504")
        var playlistClicks = 0
        var trimClicks = 0
        var pipClicks = 0
        var moreClicks = 0
        var muteClicks = 0
        var speedClicks = 0
        var rotateClicks = 0
        var fullscreenClicks = 0

        composeRule.setContent {
            MixVideoTheme {
                Box(modifier = Modifier.size(width = 780.dp, height = 360.dp)) {
                    PlayerControlsOverlay(
                        video = video,
                        isPlaying = true,
                        isBuffering = false,
                        currentPositionMs = 2_000L,
                        durationMs = 14_000L,
                        bufferedPositionMs = 14_000L,
                        isMuted = false,
                        isLocked = false,
                        playbackSpeed = 1.0f,
                        isFullscreen = false,
                        hasPrevious = true,
                        hasNext = true,
                        controlsVisible = true,
                        showTrimmerButton = true,
                        showPipButton = true,
                        onPlayPause = {},
                        onSeekTo = {},
                        onPrevious = {},
                        onNext = {},
                        onToggleMute = { muteClicks++ },
                        onToggleLock = {},
                        onToggleFullscreen = { fullscreenClicks++ },
                        onToggleOrientation = { rotateClicks++ },
                        onEnterPiP = { pipClicks++ },
                        onOpenTrimmer = { trimClicks++ },
                        onOpenPlaylist = { playlistClicks++ },
                        onOpenSpeedSelector = { speedClicks++ },
                        onOpenMoreOptions = { moreClicks++ },
                        onBack = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()

        val topTags = listOf("player_playlist_button", "player_trim_button", "player_pip_button", "player_more_button")
        val bottomTags = listOf("player_mute_button", "player_ab_repeat_button", "player_speed_button", "player_rotation_button", "player_fullscreen_button")

        val topCenters = topTags.map { tag ->
            val b = composeRule.onNodeWithTag(tag).assertIsDisplayed().getUnclippedBoundsInRoot()
            assertTrue("$tag clipped past right edge: ${b.right}", b.right <= 780.dp)
            composeRule.onNodeWithTag(tag).performClick()
            ((b.left + b.right) / 2f).value
        }
        val bottomCenters = bottomTags.map { tag ->
            val b = composeRule.onNodeWithTag(tag).assertIsDisplayed().getUnclippedBoundsInRoot()
            assertTrue("$tag clipped past right edge: ${b.right}", b.right <= 780.dp)
            composeRule.onNodeWithTag(tag).performClick()
            ((b.left + b.right) / 2f).value
        }
        composeRule.waitForIdle()

        for (i in 0 until 3) {
            assertEquals("Landscape top button gap $i should be 36dp", 36f, topCenters[i + 1] - topCenters[i], 1.5f)
        }
        for (i in 0 until bottomCenters.lastIndex) {
            assertEquals("Landscape bottom button gap $i should be 38dp", 38f, bottomCenters[i + 1] - bottomCenters[i], 1.5f)
        }
        assertEquals(1, playlistClicks)
        assertEquals(1, trimClicks)
        assertEquals(1, pipClicks)
        assertEquals(1, moreClicks)
        assertEquals(1, muteClicks)
        assertEquals(1, speedClicks)
        assertEquals(1, rotateClicks)
        assertEquals(1, fullscreenClicks)
    }
}
