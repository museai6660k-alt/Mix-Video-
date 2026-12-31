package com.example.ui.player

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.example.data.model.VideoItem
import com.example.ui.theme.MixVideoTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w360dp-h780dp-xxhdpi")
class SmartPreviewSeekAndScreenshotTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun sampleVideo() = VideoItem(
        id = 10L,
        uri = "content://media/external/video/media/10",
        title = "Sample Clip.mp4",
        displayName = "Sample Clip.mp4",
        durationMs = 120_000L,
        sizeBytes = 15_000_000L,
        width = 1920,
        height = 1080,
        dateAdded = 1700000000L,
        path = "/storage/emulated/0/Movies/Sample Clip.mp4",
        bucketId = "movies",
        bucketName = "Movies"
    )

    @Test
    fun `seek preview math buckets adaptively and preserves aspect ratio`() {
        assertEquals(1_000L, SeekPreviewMath.bucketSizeMs(60_000L))
        assertEquals(2_000L, SeekPreviewMath.bucketSizeMs(10 * 60_000L))
        assertEquals(3_000L, SeekPreviewMath.bucketSizeMs(60 * 60_000L))
        assertEquals(5_000L, SeekPreviewMath.bucketSizeMs(180 * 60_000L))

        assertEquals(12_000L, SeekPreviewMath.bucketTimestampMs(12_750L, 60_000L))
        assertEquals(0L, SeekPreviewMath.bucketTimestampMs(-500L, 60_000L))
        assertEquals(60_000L, SeekPreviewMath.bucketTimestampMs(90_000L, 60_000L))

        // Landscape 16:9 bounded inside 280x200
        val (lw, lh) = SeekPreviewMath.computeThumbnailSize(1920, 1080)
        assertEquals(280, lw)
        assertTrue(lh in 155..160)

        // Portrait 9:16 bounded inside 280x200
        val (pw, ph) = SeekPreviewMath.computeThumbnailSize(1080, 1920)
        assertEquals(200, ph)
        assertTrue(pw in 110..115)

        // Edge clamping keeps preview strictly inside track
        assertEquals(0f, SeekPreviewMath.computePreviewStartOffsetPx(5f, 136f, 328f), 0.01f)
        assertEquals(192f, SeekPreviewMath.computePreviewStartOffsetPx(325f, 136f, 328f), 0.01f)
        assertEquals(96f, SeekPreviewMath.computePreviewStartOffsetPx(164f, 136f, 328f), 0.01f)

        // Local vs network detection
        assertTrue(SeekPreviewMath.isLocalMediaSource("content://media/external/video/1"))
        assertTrue(SeekPreviewMath.isLocalMediaSource("file:///data/user/0/cache/tmp.mp4"))
        assertFalse(SeekPreviewMath.isLocalMediaSource("https://example.com/video.mp4"))
        assertFalse(SeekPreviewMath.isLocalMediaSource(""))
    }

    @Test
    fun `prewarm schedule covers full timeline progressively and finds nearest cached frame`() {
        // Zero duration yields single safe start frame
        assertEquals(listOf(0L), SeekPreviewMath.buildPrewarmTimestamps(0L))

        // Long 52m 47s video (matching reported case) produces deduplicated progressive coverage
        val longDurationMs = (52 * 60 + 47) * 1_000L
        val longSchedule = SeekPreviewMath.buildPrewarmTimestamps(longDurationMs)
        assertTrue("Schedule should be unique", longSchedule.size == longSchedule.toSet().size)
        assertTrue("Schedule should span comfortably under 48 frames", longSchedule.size in 40..48)
        // First 8 entries must already span from 0% to 100% of the timeline
        val firstPass = longSchedule.take(8)
        assertEquals(0L, firstPass.first())
        assertTrue("First pass end should be near total duration", firstPass.last() >= longDurationMs - 5_000L)
        assertTrue("First pass should include middle range", firstPass.any { it in (longDurationMs / 3)..(longDurationMs * 2 / 3) })

        // Short 10s video deduplicates tightly without redundant buckets
        val shortSchedule = SeekPreviewMath.buildPrewarmTimestamps(10_000L)
        assertTrue("Short video schedule must deduplicate to <= 11 1s buckets", shortSchedule.size <= 11)
        assertEquals(0L, shortSchedule.first())
        assertEquals(10_000L, shortSchedule.maxOrNull())

        // Nearest cached bucket instant lookup
        assertNull(SeekPreviewMath.findNearestCachedBucket(15_000L, emptySet()))
        val cached = setOf(0L, 60_000L, 120_000L, 180_000L)
        assertEquals(60_000L, SeekPreviewMath.findNearestCachedBucket(60_000L, cached))
        assertEquals(60_000L, SeekPreviewMath.findNearestCachedBucket(80_000L, cached))
        assertEquals(120_000L, SeekPreviewMath.findNearestCachedBucket(105_000L, cached))
        // Tie prefers earlier timestamp
        assertEquals(60_000L, SeekPreviewMath.findNearestCachedBucket(90_000L, cached))
    }

    @Test
    fun `screenshot helper preserves aspect ratio and caps extreme sizes`() {
        assertEquals(1920 to 1080, VideoScreenshotHelper.resolveScreenshotDimensions(1920, 1080, 800, 400))
        assertEquals(1080 to 1920, VideoScreenshotHelper.resolveScreenshotDimensions(1080, 1920, 400, 800))
        assertEquals(1280 to 720, VideoScreenshotHelper.resolveScreenshotDimensions(0, 0, 1280, 720))
        assertNull(VideoScreenshotHelper.resolveScreenshotDimensions(0, 0, 0, 0))

        val (cappedW, cappedH) = VideoScreenshotHelper.resolveScreenshotDimensions(7680, 4320, 1080, 608)!!
        assertEquals(4096, cappedW)
        assertEquals(2304, cappedH)

        val fileName = VideoScreenshotHelper.buildFileName()
        assertTrue(fileName.startsWith("MixVideo_"))
        assertTrue(fileName.endsWith(".jpg"))
    }

    @Test
    fun `screenshot button is placed on right center margin without overlapping next button in portrait`() {
        var screenshotTaps = 0
        composeRule.setContent {
            MixVideoTheme {
                Box(modifier = Modifier.size(width = 360.dp, height = 780.dp)) {
                    PlayerControlsOverlay(
                        video = sampleVideo(),
                        isPlaying = true,
                        isBuffering = false,
                        currentPositionMs = 30_000L,
                        durationMs = 120_000L,
                        bufferedPositionMs = 60_000L,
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
                        onBack = {},
                        showScreenshotButton = true,
                        onTakeScreenshot = { screenshotTaps++ }
                    )
                }
            }
        }

        val shotBounds = composeRule.onNodeWithTag("player_screenshot_button")
            .assertIsDisplayed()
            .getUnclippedBoundsInRoot()
        val eqBounds = composeRule.onNodeWithTag("player_equalizer_button")
            .assertIsDisplayed()
            .getUnclippedBoundsInRoot()
        val nextBounds = composeRule.onNodeWithTag("player_next_button")
            .assertIsDisplayed()
            .getUnclippedBoundsInRoot()
        val lockBounds = composeRule.onNodeWithTag("player_lock_button")
            .assertIsDisplayed()
            .getUnclippedBoundsInRoot()

        val rightGroupCenterY = (shotBounds.top.value + eqBounds.bottom.value) / 2f
        val lockCenterY = (lockBounds.top.value + lockBounds.bottom.value) / 2f
        val shotCenterY = (shotBounds.top.value + shotBounds.bottom.value) / 2f
        assertTrue("Right side group must be vertically centered near 390dp (got $rightGroupCenterY)", abs(rightGroupCenterY - 390f) <= 2f)
        assertTrue("Screenshot button must align vertically with Lock button", abs(shotCenterY - lockCenterY) <= 1.5f)
        assertTrue("Screenshot button must sit cleanly to the right of Next button", shotBounds.left.value >= nextBounds.right.value - 0.5f)
        assertTrue("Screenshot button must be right-aligned on the margin", shotBounds.right.value >= 336f)
        assertTrue("Screenshot button must keep >=48dp touch target", (shotBounds.right.value - shotBounds.left.value) >= 47.5f)
        assertTrue("Lock button remains positioned on the left", lockBounds.left.value <= 24f && lockCenterY < 410f)

        composeRule.onNodeWithTag("player_screenshot_button").performClick()
        assertEquals(1, screenshotTaps)
    }

    @Test
    @Config(sdk = [36], qualifiers = "w780dp-h360dp-xxhdpi")
    fun `screenshot button is placed on right center margin in landscape`() {
        var screenshotTaps = 0
        composeRule.setContent {
            MixVideoTheme {
                Box(modifier = Modifier.size(width = 780.dp, height = 360.dp)) {
                    PlayerControlsOverlay(
                        video = sampleVideo(),
                        isPlaying = true,
                        isBuffering = false,
                        currentPositionMs = 30_000L,
                        durationMs = 120_000L,
                        bufferedPositionMs = 60_000L,
                        isMuted = false,
                        isLocked = false,
                        playbackSpeed = 1.0f,
                        isFullscreen = true,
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
                        onBack = {},
                        showScreenshotButton = true,
                        onTakeScreenshot = { screenshotTaps++ }
                    )
                }
            }
        }

        val shotBounds = composeRule.onNodeWithTag("player_screenshot_button")
            .assertIsDisplayed()
            .getUnclippedBoundsInRoot()
        val eqBounds = composeRule.onNodeWithTag("player_equalizer_button")
            .assertIsDisplayed()
            .getUnclippedBoundsInRoot()
        val lockBounds = composeRule.onNodeWithTag("player_lock_button")
            .assertIsDisplayed()
            .getUnclippedBoundsInRoot()
        val nextBounds = composeRule.onNodeWithTag("player_next_button")
            .assertIsDisplayed()
            .getUnclippedBoundsInRoot()

        val rightGroupCenterY = (shotBounds.top.value + eqBounds.bottom.value) / 2f
        val shotCenterY = (shotBounds.top.value + shotBounds.bottom.value) / 2f
        val lockCenterY = (lockBounds.top.value + lockBounds.bottom.value) / 2f
        assertTrue("Landscape right side group must be vertically centered near 180dp (got $rightGroupCenterY)", abs(rightGroupCenterY - 180f) <= 2f)
        assertTrue("Landscape Screenshot button must align vertically with Lock button", abs(shotCenterY - lockCenterY) <= 1.5f)
        assertTrue("Landscape screenshot button must be far right of Next button", shotBounds.left.value > nextBounds.right.value + 100f)
        assertTrue("Landscape screenshot button must sit on right black margin", shotBounds.right.value >= 756f)

        composeRule.onNodeWithTag("player_screenshot_button").performClick()
        assertEquals(1, screenshotTaps)
    }

    @Test
    fun `smart preview seek shows timestamp while dragging seeks on release and hides after release`() {
        val seekCalls = mutableListOf<Long>()
        composeRule.setContent {
            MixVideoTheme {
                var pos by remember { mutableLongStateOf(20_000L) }
                Box(modifier = Modifier.size(width = 360.dp, height = 780.dp)) {
                    PlayerControlsOverlay(
                        video = sampleVideo(),
                        isPlaying = true,
                        isBuffering = false,
                        currentPositionMs = pos,
                        durationMs = 120_000L,
                        bufferedPositionMs = 60_000L,
                        isMuted = false,
                        isLocked = false,
                        playbackSpeed = 1.0f,
                        isFullscreen = false,
                        hasPrevious = true,
                        hasNext = true,
                        controlsVisible = true,
                        onPlayPause = {},
                        onSeekTo = { target ->
                            seekCalls.add(target)
                            pos = target
                        },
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
                        showScreenshotButton = false
                    )
                }
            }
        }

        // Hidden initially (and screenshot hidden when showScreenshotButton = false)
        composeRule.onNodeWithTag("seek_preview_popup").assertDoesNotExist()
        composeRule.onNodeWithTag("player_screenshot_button").assertDoesNotExist()

        // Touch & hold drag on progress bar shows preview popup without seeking yet
        val sliderNode = composeRule.onNodeWithTag("video_progress_slider")
        val initialSliderBounds = sliderNode.getUnclippedBoundsInRoot()
        sliderNode.performTouchInput {
            down(Offset(width * 0.5f, centerY))
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("seek_preview_popup").assertIsDisplayed()
        composeRule.onNodeWithTag("seek_preview_timestamp").assertIsDisplayed()
        assertTrue("Video must NOT seek before finger release", seekCalls.isEmpty())

        // Slider layout bounds must not shift when preview appears
        val draggingSliderBounds = sliderNode.getUnclippedBoundsInRoot()
        assertEquals(initialSliderBounds.top.value, draggingSliderBounds.top.value, 0.5f)
        assertEquals(initialSliderBounds.bottom.value, draggingSliderBounds.bottom.value, 0.5f)

        // Move to 75% and release -> seeks once to ~90s and hides preview popup
        sliderNode.performTouchInput {
            moveTo(Offset(width * 0.75f, centerY))
            up()
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("seek_preview_popup").assertDoesNotExist()
        assertEquals(1, seekCalls.size)
        assertTrue("Expected seek near 90_000ms, got ${seekCalls.first()}", seekCalls.first() in 82_000L..98_000L)
    }
}
