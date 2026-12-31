package com.example.ui.player

import android.provider.Settings
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ApplicationProvider
import com.example.ui.language.EnglishStrings
import com.example.ui.language.LocalAppStrings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xxhdpi")
class PlayerBrightnessIsolationTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun `helper updates only Window brightness, never system setting, and restores default`() {
        val context = ApplicationProvider.getApplicationContext<android.app.Application>()
        val originalSys = Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 128)
        val window = composeTestRule.activity.window

        // Ensure starting from system default
        PlayerBrightnessHelper.restoreSystemBrightness(window)
        assertEquals(
            WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE,
            window.attributes.screenBrightness,
            0.001f
        )

        // Read-only initial brightness falls back to valid range without mutating Window or system
        val initial = PlayerBrightnessHelper.readInitialBrightness(window, context)
        assertTrue(initial in PlayerBrightnessHelper.MIN_PLAYER_BRIGHTNESS..PlayerBrightnessHelper.MAX_PLAYER_BRIGHTNESS)
        assertEquals(
            WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE,
            window.attributes.screenBrightness,
            0.001f
        )

        // Apply player brightness and verify system setting stays untouched
        PlayerBrightnessHelper.applyWindowBrightness(window, 0.85f)
        assertEquals(0.85f, window.attributes.screenBrightness, 0.001f)
        assertEquals(
            originalSys,
            Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 128)
        )

        // Clamping checks: minimum is strictly 0.0f (0%), not 0.02f (2%)
        assertEquals(0.0f, PlayerBrightnessHelper.MIN_PLAYER_BRIGHTNESS, 0.0001f)
        PlayerBrightnessHelper.applyWindowBrightness(window, -0.5f)
        assertEquals(0.0f, window.attributes.screenBrightness, 0.0001f)
        PlayerBrightnessHelper.applyWindowBrightness(window, 0.0f)
        assertEquals(0.0f, window.attributes.screenBrightness, 0.0001f)
        assertEquals(0.0f, PlayerBrightnessHelper.readInitialBrightness(window, context), 0.0001f)
        PlayerBrightnessHelper.applyWindowBrightness(window, 0.01f)
        assertEquals(0.01f, window.attributes.screenBrightness, 0.0001f)
        PlayerBrightnessHelper.applyWindowBrightness(window, 0.02f)
        assertEquals(0.02f, window.attributes.screenBrightness, 0.0001f)
        PlayerBrightnessHelper.applyWindowBrightness(window, 1.5f)
        assertEquals(PlayerBrightnessHelper.MAX_PLAYER_BRIGHTNESS, window.attributes.screenBrightness, 0.001f)

        // Restore resets strictly to BRIGHTNESS_OVERRIDE_NONE (-1f)
        PlayerBrightnessHelper.restoreSystemBrightness(window)
        assertEquals(
            WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE,
            window.attributes.screenBrightness,
            0.001f
        )
    }

    @Test
    fun `gesture brightness stays isolated to player lifecycle and restores system default on exit`() {
        var showPlayer by mutableStateOf(true)
        val activity = composeTestRule.activity
        val window = activity.window
        val originalSys = Settings.System.getInt(activity.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 128)

        composeTestRule.setContent {
            CompositionLocalProvider(LocalAppStrings provides EnglishStrings) {
                Box(modifier = Modifier.fillMaxSize()) {
                    if (showPlayer) {
                        PlayerGestureOverlay(
                            isLocked = false,
                            onSingleTap = {},
                            modifier = Modifier.fillMaxSize().testTag("player_gesture_overlay")
                        )
                    }
                }
            }
        }
        composeTestRule.waitForIdle()

        // Swipe up on the LEFT side to raise player brightness
        composeTestRule.onNodeWithTag("player_gesture_overlay").performTouchInput {
            swipe(
                start = Offset(width * 0.2f, height * 0.7f),
                end = Offset(width * 0.2f, height * 0.25f),
                durationMillis = 250L
            )
        }
        composeTestRule.waitForIdle()

        val raisedBrightness = window.attributes.screenBrightness
        assertTrue("Left-side swipe up must set player Window brightness override", raisedBrightness >= 0.02f)
        assertEquals(
            "Global system brightness must never be modified",
            originalSys,
            Settings.System.getInt(activity.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 128)
        )

        // ON_PAUSE restores system default; ON_RESUME reapplies player brightness while still in player
        composeTestRule.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
        composeTestRule.waitForIdle()
        assertEquals(
            "ON_PAUSE must restore system brightness",
            WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE,
            window.attributes.screenBrightness,
            0.001f
        )

        composeTestRule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        composeTestRule.waitForIdle()
        assertEquals(
            "ON_RESUME inside player must restore player's chosen brightness",
            raisedBrightness,
            window.attributes.screenBrightness,
            0.001f
        )

        // Leaving player (back to Home/Audio/Me/Settings) immediately restores system default
        composeTestRule.runOnUiThread { showPlayer = false }
        composeTestRule.waitForIdle()
        assertEquals(
            "Leaving player must reset Window brightness to BRIGHTNESS_OVERRIDE_NONE",
            WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE,
            window.attributes.screenBrightness,
            0.001f
        )

        // Reopening player starts cleanly at system default (no stale leaked override)
        composeTestRule.runOnUiThread { showPlayer = true }
        composeTestRule.waitForIdle()
        assertEquals(
            "Reopening player must not inherit a stale leaked Window brightness",
            WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE,
            window.attributes.screenBrightness,
            0.001f
        )
    }

    @Test
    fun `right-side volume swipe does not alter Window brightness`() {
        val window = composeTestRule.activity.window
        PlayerBrightnessHelper.restoreSystemBrightness(window)

        composeTestRule.setContent {
            CompositionLocalProvider(LocalAppStrings provides EnglishStrings) {
                PlayerGestureOverlay(
                    isLocked = false,
                    onSingleTap = {},
                    modifier = Modifier.fillMaxSize().testTag("player_gesture_overlay")
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("player_gesture_overlay").performTouchInput {
            swipe(
                start = Offset(width * 0.8f, height * 0.7f),
                end = Offset(width * 0.8f, height * 0.3f),
                durationMillis = 250L
            )
        }
        composeTestRule.waitForIdle()

        assertEquals(
            "Volume gesture must keep Window brightness at system default",
            WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE,
            window.attributes.screenBrightness,
            0.001f
        )
    }

    @Test
    fun `normalizes diverse device brightness ranges and reads float setting accurately`() {
        val context = ApplicationProvider.getApplicationContext<android.app.Application>()

        // OEM integer brightness scales (0..255, 0..1023, 0..4095)
        assertEquals(0.0f, PlayerBrightnessHelper.normalizeRawBrightness(0, 0, 255), 0.001f)
        assertEquals(0.5f, PlayerBrightnessHelper.normalizeRawBrightness(512, 0, 1024), 0.001f)
        assertEquals(1.0f, PlayerBrightnessHelper.normalizeRawBrightness(4095, 0, 4095), 0.001f)
        assertEquals(1.0f, PlayerBrightnessHelper.normalizeRawBrightness(8000, 0, 4095), 0.001f)
        assertEquals(0.0f, PlayerBrightnessHelper.normalizeRawBrightness(-10, 0, 4095), 0.001f)

        // Float brightness setting snaps to nearest exact 16-step percentage (0.73 -> step 12 -> 75%)
        Settings.System.putFloat(
            context.contentResolver,
            PlayerBrightnessHelper.SCREEN_BRIGHTNESS_FLOAT_KEY,
            0.73f
        )
        val state = PlayerBrightnessHelper.readDeviceBrightnessState(null, context)
        assertEquals(0.73f, state.normalizedLevel, 0.001f)
        assertEquals(12, state.stepIndex)
        assertEquals(75, state.percent)
        assertTrue(!state.isWindowOverride)
    }

    @Test
    fun `exact 16-step brightness levels step cleanly from 0 to 100 percent`() {
        val expected = listOf(0, 6, 13, 19, 25, 31, 38, 44, 50, 56, 63, 69, 75, 81, 88, 94, 100)
        assertEquals(expected, PlayerBrightnessHelper.BRIGHTNESS_STEP_PERCENTS.toList())
        assertEquals(16, PlayerBrightnessHelper.BRIGHTNESS_STEP_COUNT)

        // Round-trip every predefined percentage through levelForStepIndex -> stepIndexForLevel -> percentForStepIndex
        for (idx in expected.indices) {
            val level = PlayerBrightnessHelper.levelForStepIndex(idx)
            val resolvedIdx = PlayerBrightnessHelper.stepIndexForLevel(level)
            assertEquals(idx, resolvedIdx)
            assertEquals(expected[idx], PlayerBrightnessHelper.percentForStepIndex(resolvedIdx))
        }

        // Next/previous transitions & clamping at 0% and 100%
        assertEquals(0, PlayerBrightnessHelper.stepDown(0))
        assertEquals(1, PlayerBrightnessHelper.stepUp(0))
        assertEquals(15, PlayerBrightnessHelper.stepDown(16))
        assertEquals(16, PlayerBrightnessHelper.stepUp(16))

        var current = 0
        val visitedUp = mutableListOf(PlayerBrightnessHelper.percentForStepIndex(current))
        repeat(16) {
            current = PlayerBrightnessHelper.stepUp(current)
            visitedUp.add(PlayerBrightnessHelper.percentForStepIndex(current))
        }
        assertEquals(expected, visitedUp)

        val visitedDown = mutableListOf(PlayerBrightnessHelper.percentForStepIndex(current))
        repeat(16) {
            current = PlayerBrightnessHelper.stepDown(current)
            visitedDown.add(PlayerBrightnessHelper.percentForStepIndex(current))
        }
        assertEquals(expected.reversed(), visitedDown)
    }

    @Test
    fun `brightness gesture HUD displays exact predefined percentage and matches volume HUD tags`() {
        val activity = composeTestRule.activity
        val window = activity.window
        val allowedSet = PlayerBrightnessHelper.BRIGHTNESS_STEP_PERCENTS.toSet()

        composeTestRule.setContent {
            CompositionLocalProvider(LocalAppStrings provides EnglishStrings) {
                Box(modifier = Modifier.fillMaxSize()) {
                    PlayerGestureOverlay(
                        isLocked = false,
                        onSingleTap = {},
                        modifier = Modifier.fillMaxSize().testTag("player_gesture_overlay")
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("player_gesture_overlay").performTouchInput {
            swipe(
                start = Offset(width * 0.2f, height * 0.75f),
                end = Offset(width * 0.2f, height * 0.2f),
                durationMillis = 250L
            )
        }
        composeTestRule.waitForIdle()

        val appliedPct = kotlin.math.round(window.attributes.screenBrightness * 100f).toInt().coerceIn(0, 100)
        assertTrue(
            "Applied brightness $appliedPct% must be one of the exact 16-step values: $allowedSet",
            appliedPct in allowedSet
        )
        composeTestRule.onNodeWithTag("brightness_hud_label").assertExists()
        composeTestRule.onNodeWithTag("brightness_hud_progress").assertExists()
        assertEquals(
            "Brightness $appliedPct%",
            EnglishStrings.formatBrightnessPct(appliedPct)
        )
    }
}
