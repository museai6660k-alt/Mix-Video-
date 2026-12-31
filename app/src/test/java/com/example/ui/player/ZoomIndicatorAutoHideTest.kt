package com.example.ui.player

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.BuildConfig
import com.example.ui.theme.MixVideoTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import kotlin.math.roundToInt

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class ZoomIndicatorAutoHideTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun versionMetadata_isUpdatedTo20_9_33_withSamePackageName() {
        assertEquals("com.aistudio.mixvideo.pvqjlt", BuildConfig.APPLICATION_ID)
        assertEquals("20.9.41", BuildConfig.VERSION_NAME)
        assertEquals(200941, BuildConfig.VERSION_CODE)
        assertEquals(2500L, DEFAULT_ZOOM_INDICATOR_HIDE_DELAY_MS)
    }

    @Test
    fun zoomIndicator_appearsOnZoom_autoHidesAfter2500ms_andPreservesZoomScale() {
        val controller = ZoomIndicatorController()
        val videoScale = mutableFloatStateOf(1.0f)

        composeRule.setContent {
            MixVideoTheme {
                Box(modifier = Modifier.fillMaxSize()) {
                    AutoHideZoomIndicator(
                        controller = controller,
                        zoomLabelTenths = (videoScale.floatValue * 10f).roundToInt(),
                        canDisplay = true,
                        onResetClick = {
                            videoScale.floatValue = 1.0f
                            controller.showAndRestartTimer()
                        },
                        modifier = Modifier.align(Alignment.TopCenter)
                    )
                }
            }
        }
        composeRule.waitForIdle()
        assertFalse(controller.isVisible)
        composeRule.onNodeWithTag("zoom_indicator_overlay", useUnmergedTree = true).assertDoesNotExist()

        // Zoom in to 1.6x -> appears immediately
        composeRule.runOnIdle {
            videoScale.floatValue = 1.6f
            controller.showAndRestartTimer()
        }
        composeRule.mainClock.advanceTimeBy(150L)
        assertTrue(controller.isVisible)
        composeRule.onNodeWithText("1.6x • Reset", useUnmergedTree = true).assertIsDisplayed()

        // Still visible before 2500ms elapses
        composeRule.mainClock.advanceTimeBy(1500L)
        assertTrue(controller.isVisible)

        // Zoom again to 1.8x -> restarts the 2500ms timer cleanly (stale timer must NOT hide overlay)
        composeRule.runOnIdle {
            videoScale.floatValue = 1.8f
            controller.showAndRestartTimer()
        }
        composeRule.mainClock.advanceTimeBy(1500L)
        assertTrue(controller.isVisible)
        composeRule.onNodeWithText("1.8x • Reset", useUnmergedTree = true).assertIsDisplayed()

        // After full 2500ms of inactivity -> overlay hides automatically while videoScale stays 1.8f
        composeRule.mainClock.advanceTimeBy(2600L)
        assertFalse(controller.isVisible)
        assertEquals(1.8f, videoScale.floatValue, 0.001f)
        composeRule.mainClock.advanceTimeBy(500L)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("zoom_indicator_overlay", useUnmergedTree = true).assertDoesNotExist()

        // Zooming again re-shows the indicator immediately
        composeRule.runOnIdle {
            videoScale.floatValue = 1.1f
            controller.showAndRestartTimer()
        }
        composeRule.mainClock.advanceTimeBy(150L)
        assertTrue(controller.isVisible)
        composeRule.onNodeWithText("1.1x • Reset", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun zoomIndicator_resetResetsScaleTo1x_showsBriefly_thenAutoHides() {
        val controller = ZoomIndicatorController()
        val videoScale = mutableFloatStateOf(1.5f)

        composeRule.setContent {
            MixVideoTheme {
                Box(modifier = Modifier.fillMaxSize()) {
                    AutoHideZoomIndicator(
                        controller = controller,
                        zoomLabelTenths = (videoScale.floatValue * 10f).roundToInt(),
                        canDisplay = true,
                        onResetClick = {
                            videoScale.floatValue = 1.0f
                            controller.showAndRestartTimer()
                        },
                        modifier = Modifier.align(Alignment.TopCenter)
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.runOnIdle {
            controller.showAndRestartTimer()
        }
        composeRule.mainClock.advanceTimeBy(150L)
        composeRule.onNodeWithText("1.5x • Reset", useUnmergedTree = true).assertIsDisplayed()

        // Tap Reset -> resets zoom to 1.0x and keeps indicator visible briefly
        composeRule.onNodeWithTag("zoom_indicator_reset_button", useUnmergedTree = true).performClick()
        composeRule.mainClock.advanceTimeBy(200L)
        assertEquals(1.0f, videoScale.floatValue, 0.001f)
        assertTrue(controller.isVisible)
        composeRule.onNodeWithText("1.0x • Reset", useUnmergedTree = true).assertIsDisplayed()

        // Auto-hides after 2500ms from Reset tap
        composeRule.mainClock.advanceTimeBy(2600L)
        assertFalse(controller.isVisible)
        assertEquals(1.0f, videoScale.floatValue, 0.001f)
    }
}
