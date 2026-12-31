package com.example.ui.player

import android.graphics.Rect
import android.view.View
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.core.view.DisplayCutoutCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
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
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w915dp-h412dp-land-xxhdpi")
class PlayerRightControlsAlignmentTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val sampleVideo = VideoItem(
        id = 101L,
        uri = "content://media/external/video/media/101",
        title = "Sample Alignment Video",
        displayName = "Sample Alignment Video.mp4",
        durationMs = 2_781_000L, // 46:21
        sizeBytes = 50_000_000L,
        width = 1920,
        height = 1080,
        dateAdded = 1L
    )

    private fun renderOverlay(
        widthDp: Int,
        heightDp: Int,
        leftCutoutDp: Float = 0f,
        isLocked: Boolean = false
    ) {
        var hostView: View? = null
        var leftCutoutPx = 0
        composeTestRule.setContent {
            val view = LocalView.current
            val density = LocalDensity.current
            SideEffect {
                hostView = view
                leftCutoutPx = with(density) { leftCutoutDp.dp.roundToPx() }
            }
            MixVideoTheme(themeName = AppPreferences.THEME_MIDNIGHT_NAVY, isSystemDark = true) {
                Box(modifier = Modifier.size(widthDp.dp, heightDp.dp)) {
                    PlayerControlsOverlay(
                        video = sampleVideo,
                        isPlaying = false,
                        isBuffering = false,
                        currentPositionMs = 1_784_000L, // 29:44
                        durationMs = sampleVideo.durationMs,
                        bufferedPositionMs = 2_000_000L,
                        isMuted = false,
                        isLocked = isLocked,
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
        if (leftCutoutDp > 0f) {
            composeTestRule.runOnUiThread {
                val target = (hostView?.parent as? View) ?: hostView
                if (target != null) {
                    val safeInsets = androidx.core.graphics.Insets.of(leftCutoutPx, 0, 0, 0)
                    val cutout = DisplayCutoutCompat(
                        safeInsets,
                        Rect(0, 120, leftCutoutPx, 280),
                        null,
                        null,
                        null,
                        androidx.core.graphics.Insets.NONE
                    )
                    val compatInsets = WindowInsetsCompat.Builder()
                        .setDisplayCutout(cutout)
                        .setInsets(WindowInsetsCompat.Type.displayCutout(), safeInsets)
                        .build()
                    ViewCompat.dispatchApplyWindowInsets(target.rootView, compatInsets)
                    ViewCompat.dispatchApplyWindowInsets(target, compatInsets)
                }
            }
            composeTestRule.waitForIdle()
        }
    }

    private fun assertControlsRightAlignedWithBalancedSpacing(containerWidth: Float) {
        val muteBounds = composeTestRule.onNodeWithTag("player_mute_button").assertIsDisplayed().getUnclippedBoundsInRoot()
        val abRepeatBounds = composeTestRule.onNodeWithTag("player_ab_repeat_button").assertIsDisplayed().getUnclippedBoundsInRoot()
        val speedBounds = composeTestRule.onNodeWithTag("player_speed_button").assertIsDisplayed().getUnclippedBoundsInRoot()
        val rotateBounds = composeTestRule.onNodeWithTag("player_rotation_button").assertIsDisplayed().getUnclippedBoundsInRoot()
        val fullscreenBounds = composeTestRule.onNodeWithTag("player_fullscreen_button").assertIsDisplayed().getUnclippedBoundsInRoot()
        val sliderBounds = composeTestRule.onNodeWithTag("video_progress_slider").assertIsDisplayed().getUnclippedBoundsInRoot()

        // Fullscreen right edge aligns cleanly flush with the bottom row right edge (2dp inside progress slider)
        val rightShiftFromSlider = sliderBounds.right.value - fullscreenBounds.right.value
        assertEquals("Controls must align right with the progress bar row (+2dp row padding)", 2f, rightShiftFromSlider, 1.0f)

        // Screen-edge clearance is symmetric with the left time text (16dp outer + 2dp row = 18dp)
        val screenRightClearance = containerWidth - fullscreenBounds.right.value
        assertEquals("Fullscreen button touch box must stay 18dp from right edge", 18f, screenRightClearance, 1.0f)
        assertTrue("All controls must remain strictly within screen width", fullscreenBounds.right.value <= containerWidth)

        // Strict left-to-right ordering: Volume -> A-B Repeat -> Playback Speed -> Rotate -> Fullscreen
        val muteCenterX = (muteBounds.left.value + muteBounds.right.value) / 2f
        val abCenterX = (abRepeatBounds.left.value + abRepeatBounds.right.value) / 2f
        val speedCenterX = (speedBounds.left.value + speedBounds.right.value) / 2f
        val rotateCenterX = (rotateBounds.left.value + rotateBounds.right.value) / 2f
        val fullscreenCenterX = (fullscreenBounds.left.value + fullscreenBounds.right.value) / 2f

        val muteToAbGap = abCenterX - muteCenterX
        val abToSpeedGap = speedCenterX - abCenterX
        val speedToRotateGap = rotateCenterX - speedCenterX
        val rotateToFullscreenCenterGap = fullscreenCenterX - rotateCenterX
        val rotateToFullscreenGap = fullscreenBounds.left.value - rotateBounds.right.value

        assertTrue("A-B Repeat must sit strictly between Volume and Speed", abCenterX > muteCenterX && abCenterX < speedCenterX)
        assertEquals("A-B Repeat must be evenly spaced between Volume and Speed", muteToAbGap, abToSpeedGap, 1.5f)
        assertEquals("Speed must be evenly spaced between A-B Repeat and Rotate", abToSpeedGap, speedToRotateGap, 1.5f)
        assertEquals("All 5 controls must maintain equal 38dp center-to-center spacing", 38f, muteToAbGap, 1.5f)
        assertEquals("All 5 controls must maintain equal 38dp center-to-center spacing", 38f, rotateToFullscreenCenterGap, 1.5f)
        assertTrue("Visual icons must not overlap", muteToAbGap >= 36f && abToSpeedGap >= 36f && speedToRotateGap >= 36f && rotateToFullscreenCenterGap >= 36f)
        assertEquals("Rotate to Fullscreen spacing must match compact Arrangement.spacedBy((-10).dp)", -10f, rotateToFullscreenGap, 0.5f)

        // All five controls share the exact same vertical center baseline
        val muteCenterY = (muteBounds.top.value + muteBounds.bottom.value) / 2f
        val abCenterY = (abRepeatBounds.top.value + abRepeatBounds.bottom.value) / 2f
        val speedCenterY = (speedBounds.top.value + speedBounds.bottom.value) / 2f
        val rotateCenterY = (rotateBounds.top.value + rotateBounds.bottom.value) / 2f
        val fullscreenCenterY = (fullscreenBounds.top.value + fullscreenBounds.bottom.value) / 2f

        assertTrue("A-B Repeat baseline mismatch", abs(abCenterY - muteCenterY) <= 0.5f)
        assertTrue("Speed baseline mismatch", abs(speedCenterY - muteCenterY) <= 0.5f)
        assertTrue("Rotate baseline mismatch", abs(rotateCenterY - muteCenterY) <= 0.5f)
        assertTrue("Fullscreen baseline mismatch", abs(fullscreenCenterY - muteCenterY) <= 0.5f)

        // All five controls share identical 48dp x 48dp touch boxes
        listOf(muteBounds, abRepeatBounds, speedBounds, rotateBounds, fullscreenBounds).forEach { b ->
            assertEquals("Control width must be uniform 48dp", 48f, b.right.value - b.left.value, 0.5f)
            assertEquals("Control height must be uniform 48dp", 48f, b.bottom.value - b.top.value, 0.5f)
        }

        // Compact vertical gap between progress bar track center and bottom controls center (~29dp vs old 44dp)
        val sliderCenterY = (sliderBounds.top.value + sliderBounds.bottom.value) / 2f
        val verticalCenterGap = muteCenterY - sliderCenterY
        assertEquals(
            "Vertical gap from progress bar center to bottom controls center must stay compact at 29dp",
            29f,
            verticalCenterGap,
            1.5f
        )
        assertTrue("Slider bottom must clear visible 24dp fullscreen icon top", sliderBounds.bottom.value <= (fullscreenCenterY - 12f) + 0.5f)
    }

    @Test
    fun `bottom-right controls align right with equal spacing and shared baseline in 16_9 landscape`() {
        renderOverlay(widthDp = 915, heightDp = 412)
        assertControlsRightAlignedWithBalancedSpacing(containerWidth = 915f)
    }

    @Test
    fun `unified HUD group aligns all left, center, and right controls together in landscape`() {
        renderOverlay(widthDp = 915, heightDp = 412)
        val backBounds = composeTestRule.onNodeWithTag("player_back_button").assertIsDisplayed().getUnclippedBoundsInRoot()
        val lockBounds = composeTestRule.onNodeWithTag("player_lock_button").assertIsDisplayed().getUnclippedBoundsInRoot()
        val sliderBounds = composeTestRule.onNodeWithTag("video_progress_slider").assertIsDisplayed().getUnclippedBoundsInRoot()
        val playBounds = composeTestRule.onNodeWithTag("player_play_pause_button").assertIsDisplayed().getUnclippedBoundsInRoot()

        assertEquals("Top back button must align with group left edge", 16f, backBounds.left.value, 1.0f)
        assertEquals("Left lock button must align with group left edge", 16f, lockBounds.left.value, 1.0f)
        assertEquals("Progress slider must align with group left edge", 16f, sliderBounds.left.value, 1.0f)
        assertEquals("Progress slider right margin must match left margin", 16f, 915f - sliderBounds.right.value, 1.0f)
        val playCenterX = (playBounds.left.value + playBounds.right.value) / 2f
        assertEquals("Center playback button must be centered between balanced edges", 915f / 2f, playCenterX, 1.0f)
    }

    @Test
    fun `asymmetric left landscape cutout shifts interface left with balanced spacing on both sides`() {
        renderOverlay(widthDp = 915, heightDp = 412, leftCutoutDp = 32f)
        val backBounds = composeTestRule.onNodeWithTag("player_back_button").assertIsDisplayed().getUnclippedBoundsInRoot()
        val lockBounds = composeTestRule.onNodeWithTag("player_lock_button").assertIsDisplayed().getUnclippedBoundsInRoot()
        val sliderBounds = composeTestRule.onNodeWithTag("video_progress_slider").assertIsDisplayed().getUnclippedBoundsInRoot()
        val fullscreenBounds = composeTestRule.onNodeWithTag("player_fullscreen_button").assertIsDisplayed().getUnclippedBoundsInRoot()
        val moreBounds = composeTestRule.onNodeWithContentDescription("More options").assertIsDisplayed().getUnclippedBoundsInRoot()
        val playBounds = composeTestRule.onNodeWithTag("player_play_pause_button").assertIsDisplayed().getUnclippedBoundsInRoot()

        // Left elements sit cleanly at cutout edge (32dp) without extra stacked 12dp/16dp/24dp gap
        assertEquals("Back button must sit cleanly at 32dp left cutout edge", 32f, backBounds.left.value, 1.5f)
        assertEquals("Lock button must sit cleanly at 32dp left cutout edge", 32f, lockBounds.left.value, 1.5f)
        assertEquals("Slider left edge must sit cleanly at 32dp left cutout edge", 32f, sliderBounds.left.value, 1.5f)

        // Right edge balances symmetrically with left edge (32dp on both sides)
        assertEquals("Slider right margin must balance left margin", sliderBounds.left.value, 915f - sliderBounds.right.value, 1.5f)
        assertEquals("Top More button right edge must balance left Back button edge", backBounds.left.value, 915f - moreBounds.right.value, 1.5f)
        assertEquals("Bottom Fullscreen button must stay aligned 2dp inside slider right edge", 2f, sliderBounds.right.value - fullscreenBounds.right.value, 1.0f)

        // Center playback controls remain centered inside the balanced group
        val playCenterX = (playBounds.left.value + playBounds.right.value) / 2f
        val groupCenterX = (sliderBounds.left.value + sliderBounds.right.value) / 2f
        assertEquals("Center controls must stay centered inside balanced group", groupCenterX, playCenterX, 1.0f)
    }

    @Test
    fun `locked unlock button preserves exact horizontal alignment with unlocked controls`() {
        renderOverlay(widthDp = 915, heightDp = 412, leftCutoutDp = 32f, isLocked = true)
        val unlockBounds = composeTestRule.onNodeWithTag("player_unlock_button").assertIsDisplayed().getUnclippedBoundsInRoot()
        assertEquals("Unlock button must match group start padding at 32dp", 32f, unlockBounds.left.value, 1.5f)
    }

    @Test
    @Config(sdk = [36], qualifiers = "w412dp-h915dp-xxhdpi")
    fun `bottom-right controls align right cleanly without clipping in 9_16 portrait`() {
        renderOverlay(widthDp = 412, heightDp = 915)
        assertControlsRightAlignedWithBalancedSpacing(containerWidth = 412f)
    }

    @Test
    @Config(sdk = [36], qualifiers = "w360dp-h640dp-xhdpi")
    fun `bottom-right controls align right cleanly without clipping in narrow portrait`() {
        renderOverlay(widthDp = 360, heightDp = 640)
        assertControlsRightAlignedWithBalancedSpacing(containerWidth = 360f)
    }

    @Test
    fun `ABRepeatState cycles OFF to Point A to active A-B loop to reset OFF and validates points`() {
        val initial = ABRepeatState()
        assertEquals(ABRepeatPhase.OFF, initial.phase)

        // 1st tap sets Point A at 5s
        val setA = initial.nextOnTap(currentPosMs = 5_000L, durationMs = 43_000L)
        assertEquals(ABRepeatPhase.POINT_A_SET, setA.nextState.phase)
        assertEquals(5_000L, setA.nextState.pointAMs)

        // Too-close tap keeps Point A waiting safely
        val tooClose = setA.nextState.nextOnTap(currentPosMs = 5_100L, durationMs = 43_000L)
        assertEquals(ABRepeatPhase.POINT_A_SET, tooClose.nextState.phase)

        // 2nd tap sets Point B at 18s -> Active loop, jumps back to A
        val setB = setA.nextState.nextOnTap(currentPosMs = 18_000L, durationMs = 43_000L)
        assertEquals(ABRepeatPhase.ACTIVE, setB.nextState.phase)
        assertEquals(5_000L, setB.nextState.pointAMs)
        assertEquals(18_000L, setB.nextState.pointBMs)
        assertEquals(5_000L, setB.seekTargetMs)
        assertTrue(setB.nextState.shouldLoopAt(18_000L))
        assertTrue(setB.nextState.shouldLoopAt(19_500L))
        assertTrue(!setB.nextState.shouldLoopAt(12_000L))

        // Reversed taps (B earlier than A) still normalize cleanly to [start, end]
        val reversed = setA.nextState.nextOnTap(currentPosMs = 2_000L, durationMs = 43_000L)
        assertEquals(2_000L, reversed.nextState.pointAMs)
        assertEquals(5_000L, reversed.nextState.pointBMs)

        // 3rd tap disables and resets A-B Repeat
        val reset = setB.nextState.nextOnTap(currentPosMs = 10_000L, durationMs = 43_000L)
        assertEquals(ABRepeatPhase.OFF, reset.nextState.phase)
        assertEquals(null, reset.nextState.pointAMs)
        assertEquals(null, reset.nextState.pointBMs)
    }
}
