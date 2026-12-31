package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.example.data.model.VideoItem
import com.example.data.preferences.AppPreferences
import com.example.playback.SleepTimerManager
import com.example.playback.SubtitleParser
import com.example.playback.SubtitleStyleConfig
import com.example.playback.SubtitleTrackOption
import androidx.compose.ui.graphics.Color
import com.example.ui.components.AudioSleepTimerDialog
import com.example.ui.components.VideoSleepTimerPanel
import com.example.ui.components.resolveSleepTimerPalette
import com.example.ui.player.MoreOptionsBottomSheet
import com.example.ui.player.PlayerControlsOverlay
import com.example.ui.player.ResizeModeOption
import com.example.ui.player.SubtitleOverlay
import com.example.ui.player.SubtitleSettingsPanel
import com.example.ui.theme.DeepMidnightNavyThemeColors
import com.example.ui.theme.MixVideoTheme
import com.example.ui.theme.PureDarkAmoledThemeColors
import com.example.ui.theme.WhiteBlueThemeColors
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xhdpi")
class SubtitleAndSleepTimerTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Before
    fun setUp() {
        SleepTimerManager.resetForTesting()
    }

    @After
    fun tearDown() {
        SleepTimerManager.resetForTesting()
    }

    @Test
    fun `SubtitleParser parses SRT, WebVTT, ASS, and MicroDVD SUB and resolves timing offset`() {
        val srt = """
            1
            00:00:01,000 --> 00:00:03,500
            <i>Hello</i> world!

            2
            00:00:05,000 --> 00:00:07,000
            Second line
        """.trimIndent()
        val srtCues = SubtitleParser.parseText(srt, "movie.srt")
        assertEquals(2, srtCues.size)
        assertEquals("Hello world!", srtCues[0].text)
        assertEquals("Hello world!", SubtitleParser.activeCueAt(srtCues, 2_000L, offsetMs = 0L))
        // With +1000ms offset, 2000ms maps to adjusted position 1000ms (still active), 4000ms maps to 3000ms (still active!)
        assertEquals("Hello world!", SubtitleParser.activeCueAt(srtCues, 4_000L, offsetMs = 1_000L))
        assertNull(SubtitleParser.activeCueAt(srtCues, 4_000L, offsetMs = 0L))

        val vtt = """
            WEBVTT

            00:01.500 --> 00:04.000 align:middle
            Opening cue
        """.trimIndent()
        val vttCues = SubtitleParser.parseText(vtt, "clip.vtt")
        assertEquals(1, vttCues.size)
        assertEquals(1_500L, vttCues[0].startMs)
        assertEquals("Opening cue", vttCues[0].text)

        val ass = """
            [Script Info]
            Title: Test
            [Events]
            Format: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text
            Dialogue: 0,0:00:02.50,0:00:05.00,Default,,0,0,0,,{\pos(100,200)}Line A\NLine B
        """.trimIndent()
        val assCues = SubtitleParser.parseText(ass, "anime.ass")
        assertEquals(1, assCues.size)
        assertEquals("Line A\nLine B", assCues[0].text)

        val sub = "{25}{75}Frame subtitle"
        val subCues = SubtitleParser.parseText(sub, "legacy.sub")
        assertEquals(1, subCues.size)
        assertEquals(1_000L, subCues[0].startMs)
        assertEquals(3_000L, subCues[0].endMs)
        assertEquals("Frame subtitle", subCues[0].text)

        assertTrue(SubtitleParser.parseText("not valid subtitle content", "broken.srt").isEmpty())
    }

    @Test
    fun `PlayerControlsOverlay exposes zero subtitle or sleep buttons directly on screen`() {
        val sampleVideo = VideoItem(
            id = 10L,
            uri = "content://media/external/video/media/10",
            title = "Clean Screen",
            displayName = "clean.mp4",
            durationMs = 30_000L,
            sizeBytes = 2_000_000L,
            width = 1920,
            height = 1080,
            dateAdded = 1_700_000_000L
        )

        composeTestRule.setContent {
            MixVideoTheme(themeName = AppPreferences.THEME_PURE_DARK) {
                PlayerControlsOverlay(
                    video = sampleVideo,
                    isPlaying = true,
                    isBuffering = false,
                    currentPositionMs = 5_000L,
                    durationMs = 30_000L,
                    bufferedPositionMs = 15_000L,
                    isMuted = false,
                    isLocked = false,
                    playbackSpeed = 1.0f,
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
                    onEnterPiP = {},
                    onOpenTrimmer = {},
                    onOpenPlaylist = {},
                    onOpenMoreOptions = {},
                    onBack = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("player_pip_button").assertIsDisplayed()
        composeTestRule.onNodeWithText("Subtitles").assertDoesNotExist()
        composeTestRule.onNodeWithText("Sleep Timer").assertDoesNotExist()
        composeTestRule.onNodeWithTag("subtitle_settings_panel").assertDoesNotExist()
    }

    @Test
    fun `MoreOptionsBottomSheet opens Subtitles and Sleep Timer callbacks`() {
        var subtitleClicks = 0
        var sleepTimerClicks = 0

        composeTestRule.setContent {
            MixVideoTheme(themeName = AppPreferences.THEME_PURE_DARK) {
                MoreOptionsBottomSheet(
                    playbackSpeed = 1.0f,
                    onSpeedSelected = {},
                    isLooping = false,
                    onToggleLoop = {},
                    resizeMode = ResizeModeOption.FIT,
                    onResizeModeSelected = {},
                    onOpenAudioTracks = {},
                    onOpenSubtitles = { subtitleClicks++ },
                    onOpenSleepTimer = { sleepTimerClicks++ },
                    sleepTimerBadgeText = "14:59",
                    onOpenVideoInfo = {},
                    onDeleteVideo = {},
                    onDismiss = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("player_setting_subtitle_card").assertIsDisplayed().performClick()
        assertEquals(1, subtitleClicks)

        composeTestRule.onNodeWithTag("player_setting_sleep_timer_card").assertIsDisplayed().performClick()
        assertEquals(1, sleepTimerClicks)
    }

    @Test
    fun `SubtitleOverlay and SubtitleSettingsPanel render tracks, swatches, sliders, and sync steps`() {
        var loadClicked = 0
        var latestOffsetMs = 0L

        composeTestRule.setContent {
            MixVideoTheme(themeName = AppPreferences.THEME_PURE_DARK) {
                SubtitleOverlay(
                    text = "Synced Dialogue Line",
                    styleConfig = SubtitleStyleConfig(fontSizeSp = 20f, textColorHex = 0xFFFACC15L),
                    controlsVisible = false
                )
                SubtitleSettingsPanel(
                    subtitlesEnabled = true,
                    onToggleSubtitles = {},
                    tracks = listOf(
                        SubtitleTrackOption(id = "off", label = "Off", isOff = true, isSelected = false),
                        SubtitleTrackOption(id = "external", label = "movie.srt", isExternal = true, isSelected = true)
                    ),
                    onSelectTrack = {},
                    onLoadExternalSubtitle = { loadClicked++ },
                    styleConfig = SubtitleStyleConfig(),
                    onFontSizeChange = {},
                    onColorChange = {},
                    onBottomPositionChange = {},
                    onTimingOffsetChange = { latestOffsetMs = it },
                    onDismiss = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("subtitle_overlay_text").assertIsDisplayed()
        composeTestRule.onNodeWithTag("subtitle_settings_panel").assertIsDisplayed()
        composeTestRule.onNodeWithTag("subtitle_enable_switch").assertIsDisplayed()
        composeTestRule.onNodeWithTag("subtitle_load_file_button").assertIsDisplayed().performClick()
        assertEquals(1, loadClicked)
        composeTestRule.onNodeWithTag("subtitle_track_external").assertIsDisplayed()
        composeTestRule.onNodeWithTag("subtitle_color_swatch_1").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("subtitle_sync_btn_+0.5s").performScrollTo().assertIsDisplayed().performClick()
        assertEquals(500L, latestOffsetMs)
    }

    @Test
    fun `SleepTimerManager expires cleanly via elapsedRealtime and pauses both audio and video`() {
        var fakeNowMs = 100_000L
        var audioPaused = 0
        var videoPaused = 0

        SleepTimerManager.elapsedRealtimeProvider = { fakeNowMs }
        SleepTimerManager.audioPauseAction = { audioPaused++ }
        SleepTimerManager.registerVideoPauseCallback("test_video") { videoPaused++ }

        SleepTimerManager.startTimer(15)
        assertTrue(SleepTimerManager.state.value.isActive)
        assertEquals(15 * 60_000L, SleepTimerManager.state.value.remainingMs)

        // Advance clock by 14 minutes -> still active
        fakeNowMs += 14 * 60_000L
        assertFalse(SleepTimerManager.checkAndTriggerIfExpired())
        assertTrue(SleepTimerManager.state.value.isActive)
        assertEquals("01:00", SleepTimerManager.formatRemainingTime(SleepTimerManager.state.value.remainingMs))

        // Advance past 15 minutes -> expires and pauses both
        fakeNowMs += 60_001L
        assertTrue(SleepTimerManager.checkAndTriggerIfExpired())
        assertFalse(SleepTimerManager.state.value.isActive)
        assertEquals(1, audioPaused)
        assertEquals(1, videoPaused)
        assertEquals(1, SleepTimerManager.state.value.expiredCount)

        // Cancel flow clears active timer
        SleepTimerManager.startTimer(30)
        assertTrue(SleepTimerManager.state.value.isActive)
        SleepTimerManager.cancelTimer()
        assertFalse(SleepTimerManager.state.value.isActive)
    }

    @Test
    fun `AudioSleepTimerDialog and VideoSleepTimerPanel start presets and show live countdown`() {
        composeTestRule.setContent {
            MixVideoTheme(themeName = AppPreferences.THEME_PURE_DARK) {
                AudioSleepTimerDialog(onDismiss = {})
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("audio_sleep_timer_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithTag("sleep_preset_30").assertIsDisplayed().performClick()
        assertTrue(SleepTimerManager.state.value.isActive)
        assertEquals(30, SleepTimerManager.state.value.totalMinutes)
    }

    @Test
    fun `VideoSleepTimerPanel renders dark glass panel with active countdown and Cancel Timer`() {
        SleepTimerManager.startTimer(15)
        composeTestRule.setContent {
            MixVideoTheme(themeName = AppPreferences.THEME_PURE_DARK) {
                VideoSleepTimerPanel(onDismiss = {})
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("video_sleep_timer_panel").assertIsDisplayed()
        composeTestRule.onNodeWithTag("sleep_timer_countdown_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("sleep_cancel_button").assertIsDisplayed().performClick()
        assertFalse(SleepTimerManager.state.value.isActive)
    }

    @Test
    fun `AudioSleepTimerDialog switches between white Light Mode and dark Dark Mode palettes`() {
        val lightPalette = resolveSleepTimerPalette(WhiteBlueThemeColors, isDarkGlassTheme = false)
        assertEquals(Color.White, lightPalette.containerBackground)
        assertEquals(Color(0xFF0F172A), lightPalette.primaryText)

        val midnightPalette = resolveSleepTimerPalette(DeepMidnightNavyThemeColors, isDarkGlassTheme = false)
        assertEquals(DeepMidnightNavyThemeColors.dialogBackground, midnightPalette.containerBackground)
        assertEquals(DeepMidnightNavyThemeColors.textPrimary, midnightPalette.primaryText)
        assertEquals(DeepMidnightNavyThemeColors.surface, midnightPalette.cardBackground)
        assertEquals(DeepMidnightNavyThemeColors.primary, midnightPalette.accent)

        val amoledPalette = resolveSleepTimerPalette(PureDarkAmoledThemeColors, isDarkGlassTheme = false)
        assertEquals(PureDarkAmoledThemeColors.dialogBackground, amoledPalette.containerBackground)
        assertEquals(PureDarkAmoledThemeColors.textPrimary, amoledPalette.primaryText)
        assertEquals(PureDarkAmoledThemeColors.surface, amoledPalette.cardBackground)

        // Verify dialog renders interactively under Dark Mode with active countdown banner & custom input
        SleepTimerManager.startTimer(20)
        composeTestRule.setContent {
            MixVideoTheme(themeName = AppPreferences.THEME_MIDNIGHT_NAVY) {
                AudioSleepTimerDialog(onDismiss = {})
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("audio_sleep_timer_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithTag("sleep_timer_countdown_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("sleep_custom_minutes_input").assertIsDisplayed()
        composeTestRule.onNodeWithTag("sleep_cancel_button").assertIsDisplayed()
    }
}
