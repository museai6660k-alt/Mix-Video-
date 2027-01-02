package com.example.ui.theme

import android.content.Context
import android.provider.Settings
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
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

    @Test
    fun `device motion profile classifies hardware tiers accurately`() {
        assertEquals(
            MotionPerformanceTier.REDUCED,
            DeviceMotionProfile.classify(totalRamMb = 12288L, cpuCores = 8, isLowRamDevice = false, isReducedMotion = true)
        )
        assertEquals(
            MotionPerformanceTier.LOW,
            DeviceMotionProfile.classify(totalRamMb = 8192L, cpuCores = 8, isLowRamDevice = true, isReducedMotion = false)
        )
        assertEquals(
            MotionPerformanceTier.LOW,
            DeviceMotionProfile.classify(totalRamMb = 2048L, cpuCores = 8, isLowRamDevice = false, isReducedMotion = false)
        )
        assertEquals(
            MotionPerformanceTier.LOW,
            DeviceMotionProfile.classify(totalRamMb = 6144L, cpuCores = 4, isLowRamDevice = false, isReducedMotion = false)
        )
        assertEquals(
            MotionPerformanceTier.MID,
            DeviceMotionProfile.classify(totalRamMb = 4096L, cpuCores = 8, isLowRamDevice = false, isReducedMotion = false)
        )
        assertEquals(
            MotionPerformanceTier.HIGH,
            DeviceMotionProfile.classify(totalRamMb = 8192L, cpuCores = 8, isLowRamDevice = false, isReducedMotion = false)
        )
    }

    @OptIn(ExperimentalFoundationApi::class)
    @Test
    fun `press3D handles click and touch slop drag across all motion tiers`() {
        var activeTier by mutableStateOf(MotionPerformanceTier.HIGH)
        var clicks = 0
        composeRule.setContent {
            val tier = activeTier
            CompositionLocalProvider(
                LocalReducedMotion provides (tier == MotionPerformanceTier.REDUCED),
                LocalMotionTier provides tier
            ) {
                Column(
                    modifier = Modifier
                        .size(width = 160.dp, height = 200.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    Box(
                        modifier = Modifier
                            .size(96.dp)
                            .press3D(
                                style = Press3DStyle.NAV_TAB,
                                shadowShape = RoundedCornerShape(16.dp),
                                restingElevation = 1.dp,
                                pressedElevation = 5.dp
                            )
                            .combinedClickable(onClick = { clicks++ })
                            .testTag("tier_button")
                    ) {
                        Text(tier.name)
                    }
                    Box(modifier = Modifier.size(400.dp))
                }
            }
        }

        MotionPerformanceTier.entries.forEach { tier ->
            clicks = 0
            composeRule.runOnUiThread { activeTier = tier }
            composeRule.waitForIdle()

            // Drag beyond touch slop in a scrollable container should cancel press without triggering click
            composeRule.onNodeWithTag("tier_button").performTouchInput {
                down(center)
                moveBy(Offset(0f, -120f))
                moveBy(Offset(0f, 120f))
                up()
            }
            composeRule.waitForIdle()
            assertEquals("Drag should not trigger click on tier $tier", 0, clicks)

            // Normal tap should still trigger click immediately on all tiers
            composeRule.onNodeWithTag("tier_button").performClick()
            composeRule.waitForIdle()
            assertEquals("Tap should trigger click on tier $tier", 1, clicks)
        }
    }

    @Test
    fun `screen3DEnter settles cleanly across motion tiers`() {
        var activeTier by mutableStateOf(MotionPerformanceTier.HIGH)
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            val tier = activeTier
            CompositionLocalProvider(
                LocalReducedMotion provides (tier == MotionPerformanceTier.REDUCED),
                LocalMotionTier provides tier
            ) {
                Box(
                    modifier = Modifier
                        .size(180.dp)
                        .screen3DEnter(key = "screen_${tier.name}", direction = 1)
                        .testTag("screen_enter")
                ) {
                    Text("Screen ${tier.name}")
                }
            }
        }

        MotionPerformanceTier.entries.forEach { tier ->
            composeRule.runOnUiThread { activeTier = tier }
            if (tier == MotionPerformanceTier.REDUCED) {
                composeRule.mainClock.advanceTimeByFrame()
                composeRule.onNodeWithTag("screen_enter").assertIsDisplayed()
            } else {
                composeRule.mainClock.advanceTimeBy(260L)
                composeRule.onNodeWithTag("screen_enter").assertIsDisplayed()
            }
        }
    }

    @Test
    fun `all Press3DStyle presets stay within subtle scale range`() {
        Press3DStyle.entries.forEach { style ->
            assertTrue(
                "${style.name}.pressedScale (${style.pressedScale}) should be in 0.94..0.97",
                style.pressedScale in 0.94f..0.97f
            )
        }
    }

    @Test
    fun `press3D handles rapid repeated taps without dropping clicks`() {
        var clickCount = 0
        composeRule.setContent {
            CompositionLocalProvider(
                LocalReducedMotion provides false,
                LocalMotionTier provides MotionPerformanceTier.HIGH
            ) {
                Button(
                    onClick = { clickCount++ },
                    modifier = Modifier
                        .press3D(style = Press3DStyle.BUTTON)
                        .testTag("rapid_tap_button")
                ) {
                    Text("Rapid")
                }
            }
        }

        val node = composeRule.onNodeWithTag("rapid_tap_button")
        repeat(5) {
            node.performClick()
        }
        composeRule.waitForIdle()
        assertEquals(5, clickCount)
    }

    @Test
    fun `icon3DSelect settles cleanly across motion tiers and respects reduced motion`() {
        var activeTier by mutableStateOf(MotionPerformanceTier.HIGH)
        var selected by mutableStateOf(false)
        composeRule.setContent {
            val tier = activeTier
            CompositionLocalProvider(
                LocalReducedMotion provides (tier == MotionPerformanceTier.REDUCED),
                LocalMotionTier provides tier
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .icon3DSelect(selected = selected)
                        .testTag("icon_3d_select_box")
                ) {
                    Text("Icon")
                }
            }
        }

        MotionPerformanceTier.entries.forEach { tier ->
            composeRule.runOnIdle {
                activeTier = tier
                selected = !selected
            }
            composeRule.mainClock.advanceTimeBy(250L)
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("icon_3d_select_box").assertIsDisplayed()
        }
    }

    @Test
    fun `switch3DToggle settles cleanly across motion tiers and respects reduced motion`() {
        var activeTier by mutableStateOf(MotionPerformanceTier.HIGH)
        var checked by mutableStateOf(false)
        composeRule.setContent {
            val tier = activeTier
            CompositionLocalProvider(
                LocalReducedMotion provides (tier == MotionPerformanceTier.REDUCED),
                LocalMotionTier provides tier
            ) {
                Box(
                    modifier = Modifier
                        .size(52.dp, 32.dp)
                        .switch3DToggle(checked = checked)
                        .testTag("switch_3d_toggle_box")
                ) {
                    Text("Switch")
                }
            }
        }

        MotionPerformanceTier.entries.forEach { tier ->
            composeRule.runOnIdle {
                activeTier = tier
                checked = !checked
            }
            composeRule.mainClock.advanceTimeBy(220L)
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("switch_3d_toggle_box").assertIsDisplayed()
        }
    }

    @Test
    fun `heading3DEnter settles cleanly across motion tiers and respects reduced motion`() {
        var activeTier by mutableStateOf(MotionPerformanceTier.HIGH)
        composeRule.setContent {
            val tier = activeTier
            CompositionLocalProvider(
                LocalReducedMotion provides (tier == MotionPerformanceTier.REDUCED),
                LocalMotionTier provides tier
            ) {
                Text(
                    text = "Mix Video",
                    modifier = Modifier
                        .heading3DEnter(key = "heading_${tier.name}")
                        .testTag("heading_3d_text")
                )
            }
        }

        MotionPerformanceTier.entries.forEach { tier ->
            composeRule.runOnIdle { activeTier = tier }
            composeRule.mainClock.advanceTimeBy(260L)
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("heading_3d_text").assertIsDisplayed()
        }
    }

    @Test
    fun `screen3DEnter with null key stays immediately idle without animation`() {
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            CompositionLocalProvider(
                LocalReducedMotion provides false,
                LocalMotionTier provides MotionPerformanceTier.HIGH
            ) {
                Box(
                    modifier = Modifier
                        .size(160.dp)
                        .screen3DEnter(key = null, direction = 1)
                        .testTag("screen_enter_idle")
                ) {
                    Text("Idle Pane")
                }
            }
        }

        // Displayed immediately without advancing animation clock
        composeRule.onNodeWithTag("screen_enter_idle").assertIsDisplayed()
    }

    @OptIn(ExperimentalFoundationApi::class)
    @Test
    fun `press3D CARD keeps instant tap dispatch and cancels cleanly on drag`() {
        var clicks = 0
        composeRule.setContent {
            CompositionLocalProvider(
                LocalReducedMotion provides false,
                LocalMotionTier provides MotionPerformanceTier.HIGH
            ) {
                Column(
                    modifier = Modifier
                        .size(width = 160.dp, height = 220.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = 160.dp, height = 72.dp)
                            .press3D(style = Press3DStyle.CARD)
                            .combinedClickable(onClick = { clicks++ })
                            .testTag("card_item")
                    ) {
                        Text("Video Row")
                    }
                    Box(modifier = Modifier.size(400.dp))
                }
            }
        }

        // Immediate tap (< SCROLLABLE_PRESS_DELAY_MS) must still click reliably
        composeRule.onNodeWithTag("card_item").performClick()
        composeRule.waitForIdle()
        assertEquals(1, clicks)

        // Scroll drag past touch slop must not trigger click
        composeRule.onNodeWithTag("card_item").performTouchInput {
            down(center)
            moveBy(Offset(0f, -140f))
            up()
        }
        composeRule.waitForIdle()
        assertEquals(1, clicks)
    }

    @Test
    fun `panel3DEnter replays cleanly on key change`() {
        var keyCounter by mutableStateOf(0)
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            CompositionLocalProvider(
                LocalReducedMotion provides false,
                LocalMotionTier provides MotionPerformanceTier.HIGH
            ) {
                Box(
                    modifier = Modifier
                        .size(140.dp)
                        .panel3DEnter(key = keyCounter)
                        .testTag("panel_key_replay")
                ) {
                    Text("Menu $keyCounter")
                }
            }
        }

        composeRule.mainClock.advanceTimeBy(220L)
        composeRule.onNodeWithTag("panel_key_replay").assertIsDisplayed()

        composeRule.runOnUiThread { keyCounter = 1 }
        composeRule.mainClock.advanceTimeBy(220L)
        composeRule.onNodeWithTag("panel_key_replay").assertIsDisplayed()
    }
}

