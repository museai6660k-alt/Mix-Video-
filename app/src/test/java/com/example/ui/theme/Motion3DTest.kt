package com.example.ui.theme

import android.content.Context
import android.provider.Settings
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w360dp-h780dp-xxhdpi")
class Motion3DTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `press3D never consumes pointer events for click`() {
        var clickCount = 0
        composeRule.setContent {
            CompositionLocalProvider(LocalReducedMotion provides false) {
                Button(
                    onClick = { clickCount++ },
                    modifier = Modifier
                        .press3D(
                            style = Press3DStyle.BUTTON,
                            shadowShape = RoundedCornerShape(12.dp),
                            restingElevation = 2.dp,
                            pressedElevation = 6.dp
                        )
                        .testTag("motion_click_button")
                ) {
                    Text("Action")
                }
            }
        }

        composeRule.onNodeWithTag("motion_click_button").performClick()
        composeRule.waitForIdle()
        assertEquals(1, clickCount)
    }

    @OptIn(ExperimentalFoundationApi::class)
    @Test
    fun `press3D never consumes pointer events for long click`() {
        var clicks = 0
        var longClicks = 0
        composeRule.setContent {
            CompositionLocalProvider(LocalReducedMotion provides false) {
                Box(
                    modifier = Modifier
                        .size(80.dp)
                        .press3D(Press3DStyle.CARD)
                        .combinedClickable(
                            onClick = { clicks++ },
                            onLongClick = { longClicks++ }
                        )
                        .testTag("motion_card")
                ) {
                    Text("Card")
                }
            }
        }

        composeRule.onNodeWithTag("motion_card").performTouchInput { longClick() }
        composeRule.waitForIdle()
        assertEquals(1, longClicks)
        assertEquals(0, clicks)

        composeRule.onNodeWithTag("motion_card").performClick()
        composeRule.waitForIdle()
        assertEquals(1, clicks)
    }

    @Test
    fun `reduced motion disables press3D and panel3DEnter cleanly`() {
        var clicked = false
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            CompositionLocalProvider(LocalReducedMotion provides true) {
                Box(
                    modifier = Modifier
                        .panel3DEnter()
                        .testTag("reduced_motion_panel")
                ) {
                    Button(
                        onClick = { clicked = true },
                        modifier = Modifier
                            .press3D(Press3DStyle.PRIMARY_FAB)
                            .testTag("reduced_motion_button")
                    ) {
                        Text("Immediate")
                    }
                }
            }
        }

        // Immediately visible with no fade-in wait when reduced motion is enabled
        composeRule.onNodeWithTag("reduced_motion_panel").assertIsDisplayed()
        composeRule.onNodeWithTag("reduced_motion_button").assertIsDisplayed()
        composeRule.onNodeWithTag("reduced_motion_button").performClick()
        assertTrue(clicked)
    }

    @Test
    fun `panel3DEnter animates cleanly to visible resting state`() {
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            CompositionLocalProvider(LocalReducedMotion provides false) {
                Box(
                    modifier = Modifier
                        .size(160.dp)
                        .panel3DEnter(key = "dialog_a")
                        .testTag("animated_panel")
                ) {
                    Text("Panel Content")
                }
            }
        }

        composeRule.mainClock.advanceTimeBy(250L)
        composeRule.onNodeWithTag("animated_panel").assertIsDisplayed()
    }

    @Test
    fun `theme motion shadows adapt between light and dark themes`() {
        val lightAmbient = themeMotionShadowColor(WhiteBlueThemeColors)
        val lightSpot = themeMotionSpotColor(WhiteBlueThemeColors)

        val navyAmbient = themeMotionShadowColor(DeepMidnightNavyThemeColors)
        val navySpot = themeMotionSpotColor(DeepMidnightNavyThemeColors)

        val amoledAmbient = themeMotionShadowColor(PureDarkAmoledThemeColors)
        val amoledSpot = themeMotionSpotColor(PureDarkAmoledThemeColors)

        assertNotEquals(lightAmbient, navyAmbient)
        assertNotEquals(lightSpot, navySpot)
        assertEquals(navyAmbient, amoledAmbient)
        assertEquals(navySpot, amoledSpot)
    }

    @Test
    fun `readReducedMotionSetting reflects animator duration scale`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val original = Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f
        )
        try {
            Settings.Global.putFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                0f
            )
            assertTrue(readReducedMotionSetting(context))

            Settings.Global.putFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            )
            assertFalse(readReducedMotionSetting(context))
        } finally {
            Settings.Global.putFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                original
            )
        }
    }
}
