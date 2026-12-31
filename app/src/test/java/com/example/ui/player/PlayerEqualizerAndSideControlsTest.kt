package com.example.ui.player

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.VideoItem
import com.example.playback.AudioEqualizerState
import com.example.playback.CustomEqualizerPresetStore
import com.example.playback.VideoEqualizerState
import com.example.ui.theme.MixVideoTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PlayerEqualizerAndSideControlsTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun sampleVideo() = VideoItem(
        id = 1L,
        uri = "content://media/external/video/media/1",
        title = "Sample Video",
        displayName = "sample.mp4",
        durationMs = 120_000L,
        sizeBytes = 5_000_000L,
        width = 1920,
        height = 1080,
        dateAdded = 1700000000L,
        path = "/storage/emulated/0/Movies/sample.mp4",
        bucketId = "movies",
        bucketName = "Movies"
    )

    @Test
    @Config(sdk = [36], qualifiers = "w360dp-h780dp-xxhdpi")
    fun `portrait side controls mirror Lock-Headphone and Screenshot-Equalizer cleanly`() {
        var eqClicks = 0
        composeRule.setContent {
            MixVideoTheme {
                Box(modifier = Modifier.size(width = 360.dp, height = 780.dp)) {
                    PlayerControlsOverlay(
                        video = sampleVideo(),
                        isPlaying = true,
                        isBuffering = false,
                        currentPositionMs = 15_000L,
                        durationMs = 120_000L,
                        bufferedPositionMs = 60_000L,
                        isMuted = false,
                        isLocked = false,
                        playbackSpeed = 1.0f,
                        isFullscreen = false,
                        hasPrevious = true,
                        hasNext = true,
                        controlsVisible = true,
                        showScreenshotButton = true,
                        showEqualizerButton = true,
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
                        onOpenEqualizer = { eqClicks++ },
                        onBack = {}
                    )
                }
            }
        }

        val lock = composeRule.onNodeWithTag("player_lock_button").assertIsDisplayed().getUnclippedBoundsInRoot()
        val headphone = composeRule.onNodeWithTag("player_background_play_button").assertIsDisplayed().getUnclippedBoundsInRoot()
        val screenshot = composeRule.onNodeWithTag("player_screenshot_button").assertIsDisplayed().getUnclippedBoundsInRoot()
        val equalizer = composeRule.onNodeWithTag("player_equalizer_button").assertIsDisplayed().getUnclippedBoundsInRoot()

        val leftGap = headphone.top.value - lock.bottom.value
        val rightGap = equalizer.top.value - screenshot.bottom.value
        assertTrue("Left gap must be ~6dp (got $leftGap)", abs(leftGap - 6f) <= 1f)
        assertTrue("Right gap must match left gap (got $rightGap)", abs(rightGap - leftGap) <= 1f)
        assertTrue("Screenshot must align horizontally with Lock", abs(screenshot.top.value - lock.top.value) <= 1f)
        assertTrue("Equalizer must align horizontally with Headphone", abs(equalizer.top.value - headphone.top.value) <= 1f)
        assertTrue("Equalizer must sit directly below Screenshot", abs(equalizer.left.value - screenshot.left.value) <= 0.5f)
        assertTrue("Equalizer touch target >= 48dp", (equalizer.right.value - equalizer.left.value) >= 47.5f)

        composeRule.onNodeWithTag("player_equalizer_button").performClick()
        assertEquals(1, eqClicks)
    }

    @Test
    @Config(sdk = [36], qualifiers = "w780dp-h360dp-xxhdpi")
    fun `landscape side controls mirror Lock-Headphone and Screenshot-Equalizer cleanly`() {
        var eqClicks = 0
        composeRule.setContent {
            MixVideoTheme {
                Box(modifier = Modifier.size(width = 780.dp, height = 360.dp)) {
                    PlayerControlsOverlay(
                        video = sampleVideo(),
                        isPlaying = true,
                        isBuffering = false,
                        currentPositionMs = 15_000L,
                        durationMs = 120_000L,
                        bufferedPositionMs = 60_000L,
                        isMuted = false,
                        isLocked = false,
                        playbackSpeed = 1.0f,
                        isFullscreen = true,
                        hasPrevious = true,
                        hasNext = true,
                        controlsVisible = true,
                        showScreenshotButton = true,
                        showEqualizerButton = true,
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
                        onOpenEqualizer = { eqClicks++ },
                        onBack = {}
                    )
                }
            }
        }

        val lock = composeRule.onNodeWithTag("player_lock_button").assertIsDisplayed().getUnclippedBoundsInRoot()
        val headphone = composeRule.onNodeWithTag("player_background_play_button").assertIsDisplayed().getUnclippedBoundsInRoot()
        val screenshot = composeRule.onNodeWithTag("player_screenshot_button").assertIsDisplayed().getUnclippedBoundsInRoot()
        val equalizer = composeRule.onNodeWithTag("player_equalizer_button").assertIsDisplayed().getUnclippedBoundsInRoot()

        val leftGap = headphone.top.value - lock.bottom.value
        val rightGap = equalizer.top.value - screenshot.bottom.value
        assertTrue("Landscape left gap must be ~6dp (got $leftGap)", abs(leftGap - 6f) <= 1f)
        assertTrue("Landscape right gap must match left gap (got $rightGap)", abs(rightGap - leftGap) <= 1f)
        assertTrue("Landscape Screenshot must align vertically with Lock", abs(screenshot.top.value - lock.top.value) <= 1f)
        assertTrue("Landscape Equalizer must align vertically with Headphone", abs(equalizer.top.value - headphone.top.value) <= 1f)

        composeRule.onNodeWithTag("player_equalizer_button").performClick()
        assertEquals(1, eqClicks)
    }

    @Test
    fun `video color matrix math is identity at default and changes when adjusted`() {
        val defaultState = VideoEqualizerState()
        assertTrue(defaultState.isDefault)
        val idMatrix = defaultState.buildColorMatrixArray()
        assertEquals(1f, idMatrix[0], 0.001f)
        assertEquals(1f, idMatrix[6], 0.001f)
        assertEquals(1f, idMatrix[12], 0.001f)
        assertEquals(0f, idMatrix[4], 0.001f)

        val adjusted = VideoEqualizerState(
            brightness = 0.25f,
            contrast = 1.2f,
            saturation = 1.4f,
            hue = 30f,
            sharpness = 0.5f
        )
        assertFalse(adjusted.isDefault)
        val mat = adjusted.buildColorMatrixArray(includeSharpnessContrastFallback = true)
        assertTrue("All matrix values must be finite", mat.all { it.isFinite() })
        assertTrue("Brightness offset must shift matrix translation", mat[4] != 0f)
    }

    @Test
    fun `audio 10-band interpolation treble folding clamping and balance gains work properly`() {
        val freqs = intArrayOf(60_000, 230_000, 910_000, 3_600_000, 14_000_000)
        val flat = AudioEqualizerState().mapToHardwareBands(freqs, -1500, 1500)
        assertTrue("Flat EQ maps all hardware bands to 0", flat.all { it.toInt() == 0 })

        // Extreme combined boost must stay safely clamped (no clipping/distortion)
        val extreme = AudioEqualizerState(
            bandLevelsDb = List(10) { 12f },
            treble = 12f,
            bassBoost = 1000
        ).mapToHardwareBands(freqs, -1500, 1500)
        assertTrue("Boost must not exceed safe ceiling 1200 mB", extreme.all { it <= 1200 })

        // Stereo balance gains never amplify above 1.0f
        assertEquals(1f to 1f, AudioEqualizerState.computeStereoGains(0f))
        val (leftBalL, leftBalR) = AudioEqualizerState.computeStereoGains(-0.6f)
        assertEquals(1f, leftBalL, 0.001f)
        assertEquals(0.4f, leftBalR, 0.001f)
        val (rightBalL, rightBalR) = AudioEqualizerState.computeStereoGains(1f)
        assertEquals(0f, rightBalL, 0.001f)
        assertEquals(1f, rightBalR, 0.001f)
    }

    @Test
    fun `custom preset store persists Video and Audio presets independently`() {
        val context: Context = ApplicationProvider.getApplicationContext()
        val videoState = VideoEqualizerState(brightness = 0.2f, contrast = 1.3f, saturation = 1.1f, hue = 15f, sharpness = 0.4f)
        val audioState = AudioEqualizerState(
            bandLevelsDb = listOf(4f, 3f, 2f, 1f, 0f, 1f, 2f, 3f, 4f, 5f),
            bassBoost = 500,
            treble = 3f,
            balance = -0.25f
        )

        CustomEqualizerPresetStore.saveVideoPreset(context, "My Cinema", videoState)
        CustomEqualizerPresetStore.saveAudioPreset(context, "My Punch", audioState)

        val loadedVideo = CustomEqualizerPresetStore.loadVideoPresets(context)
        val loadedAudio = CustomEqualizerPresetStore.loadAudioPresets(context)
        assertEquals(1, loadedVideo.size)
        assertEquals("My Cinema", loadedVideo.first().name)
        assertEquals(0.2f, loadedVideo.first().state.brightness, 0.001f)
        assertEquals(1, loadedAudio.size)
        assertEquals("My Punch", loadedAudio.first().name)
        assertEquals(500, loadedAudio.first().state.bassBoost)
        assertEquals(-0.25f, loadedAudio.first().state.balance, 0.001f)

        // Deleting Video preset does not affect Audio preset
        CustomEqualizerPresetStore.deleteVideoPreset(context, "My Cinema")
        assertTrue(CustomEqualizerPresetStore.loadVideoPresets(context).isEmpty())
        assertEquals(1, CustomEqualizerPresetStore.loadAudioPresets(context).size)

        // Cleanup
        CustomEqualizerPresetStore.deleteAudioPreset(context, "My Punch")
        assertTrue(CustomEqualizerPresetStore.loadAudioPresets(context).isEmpty())
    }

    @Test
    @Config(sdk = [36], qualifiers = "w360dp-h780dp-xxhdpi")
    fun `equalizer dialog tabs independent resets and save preset flow work properly`() {
        var videoState by mutableStateOf(
            VideoEqualizerState(brightness = 0.3f, contrast = 1.25f, presetName = "Custom")
        )
        var audioState by mutableStateOf(
            AudioEqualizerState(bassBoost = 600, treble = 4f, balance = 0.3f, presetName = "Custom")
        )
        var savedVideoPresetName: String? = null
        var savedAudioPresetName: String? = null

        composeRule.setContent {
            MixVideoTheme {
                PlayerEqualizerDialog(
                    videoState = videoState,
                    audioState = audioState,
                    customVideoPresets = emptyList(),
                    customAudioPresets = emptyList(),
                    onVideoStateChange = { videoState = it },
                    onAudioStateChange = { audioState = it },
                    onResetVideo = { videoState = VideoEqualizerState() },
                    onResetAudio = { audioState = AudioEqualizerState() },
                    onSaveVideoPreset = { savedVideoPresetName = it },
                    onDeleteVideoPreset = {},
                    onSaveAudioPreset = { savedAudioPresetName = it },
                    onDeleteAudioPreset = {},
                    onDismiss = {}
                )
            }
        }

        // Video tab visible first -> save custom video preset
        composeRule.onNodeWithTag("video_eq_slider_brightness").assertIsDisplayed()
        composeRule.onNodeWithTag("equalizer_save_preset_button").performClick()
        composeRule.onNodeWithTag("equalizer_preset_name_input").performTextInput("Bright Look")
        composeRule.onNodeWithTag("equalizer_confirm_save_preset_button").performClick()
        assertEquals("Bright Look", savedVideoPresetName)

        // Reset Video must NOT reset Audio
        composeRule.onNodeWithTag("equalizer_reset_video_button").performClick()
        assertTrue(videoState.isDefault)
        assertEquals(600, audioState.bassBoost)
        assertEquals(0.3f, audioState.balance, 0.001f)

        // Switch to Audio tab -> adjust state back on Video first to verify Audio reset independence
        videoState = VideoEqualizerState(contrast = 1.4f, presetName = "Custom")
        composeRule.onNodeWithTag("equalizer_tab_audio").performClick()
        composeRule.onNodeWithTag("audio_eq_ten_band_container").assertIsDisplayed()

        composeRule.onNodeWithTag("equalizer_save_preset_button").performClick()
        composeRule.onNodeWithTag("equalizer_preset_name_input").performTextInput("Deep Bass")
        composeRule.onNodeWithTag("equalizer_confirm_save_preset_button").performClick()
        assertEquals("Deep Bass", savedAudioPresetName)

        composeRule.onNodeWithTag("equalizer_reset_audio_button").performClick()
        assertTrue(audioState.isDefault)
        assertEquals(1.4f, videoState.contrast, 0.001f)
    }

    @Test
    @Config(sdk = [36], qualifiers = "w780dp-h360dp-xxhdpi")
    fun `equalizer dialog renders cleanly in landscape without clipping action buttons`() {
        composeRule.setContent {
            MixVideoTheme {
                PlayerEqualizerDialog(
                    videoState = VideoEqualizerState(),
                    audioState = AudioEqualizerState(),
                    customVideoPresets = emptyList(),
                    customAudioPresets = emptyList(),
                    onVideoStateChange = {},
                    onAudioStateChange = {},
                    onResetVideo = {},
                    onResetAudio = {},
                    onSaveVideoPreset = {},
                    onDeleteVideoPreset = {},
                    onSaveAudioPreset = {},
                    onDeleteAudioPreset = {},
                    onDismiss = {}
                )
            }
        }

        val card = composeRule.onNodeWithTag("equalizer_dialog_card").assertIsDisplayed().getUnclippedBoundsInRoot()
        val done = composeRule.onNodeWithTag("equalizer_done_button").assertIsDisplayed().getUnclippedBoundsInRoot()
        val brightness = composeRule.onNodeWithTag("video_eq_slider_brightness").assertIsDisplayed().getUnclippedBoundsInRoot()
        assertTrue("Landscape equalizer panel must dock on right side (left=${card.left.value}, right=${card.right.value})", card.right.value >= 756f && card.left.value >= 380f)
        assertTrue("Landscape equalizer panel width must stay compact (<=380dp)", (card.right.value - card.left.value) <= 381f)
        assertTrue("First slider must remain visible without needing to guess/scroll", brightness.bottom.value <= done.top.value + 1f)
        assertTrue("Landscape Done button must sit inside dialog card", done.bottom.value <= card.bottom.value + 1f)
    }

    @Test
    fun `equalizer dialog stays vertically centered with balanced margins in portrait`() {
        composeRule.setContent {
            MixVideoTheme {
                PlayerEqualizerDialog(
                    videoState = VideoEqualizerState(),
                    audioState = AudioEqualizerState(),
                    customVideoPresets = emptyList(),
                    customAudioPresets = emptyList(),
                    onVideoStateChange = {},
                    onAudioStateChange = {},
                    onResetVideo = {},
                    onResetAudio = {},
                    onSaveVideoPreset = {},
                    onDeleteVideoPreset = {},
                    onSaveAudioPreset = {},
                    onDeleteAudioPreset = {},
                    onDismiss = {}
                )
            }
        }

        val backdrop = composeRule.onNodeWithTag("equalizer_dialog_backdrop").getUnclippedBoundsInRoot()
        val card = composeRule.onNodeWithTag("equalizer_dialog_card").assertIsDisplayed().getUnclippedBoundsInRoot()
        val leftMargin = card.left.value - backdrop.left.value
        val rightMargin = backdrop.right.value - card.right.value
        assertTrue("Portrait equalizer left/right margins must be balanced (L=$leftMargin, R=$rightMargin)", abs(leftMargin - rightMargin) <= 1.5f)
        assertTrue("Portrait equalizer must keep >=14dp horizontal margin", leftMargin >= 13.5f && rightMargin >= 13.5f)
        val centerY = (card.top.value + card.bottom.value) / 2f
        val backdropCenterY = (backdrop.top.value + backdrop.bottom.value) / 2f
        assertTrue("Portrait equalizer must be vertically centered near $backdropCenterY (got $centerY)", abs(centerY - backdropCenterY) <= 2f)
    }
}
