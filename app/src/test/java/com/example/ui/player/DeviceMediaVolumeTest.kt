package com.example.ui.player

import android.content.Context
import android.media.AudioManager
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import com.example.ui.language.EnglishStrings
import com.example.ui.language.LocalAppStrings
import com.example.ui.language.getAppStrings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xxhdpi")
class DeviceMediaVolumeTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun `adapts across different device max volume scales without artificial 100 cap`() {
        val audioManager = composeTestRule.activity.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val shadowAudio = shadowOf(audioManager)

        for (deviceMax in listOf(15, 25, 30, 120)) {
            shadowAudio.setStreamMaxVolume(deviceMax)
            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, deviceMax / 2, 0)

            val initial = DeviceMediaVolumeHelper.readState(audioManager)
            assertEquals(deviceMax, initial.maxStep)
            assertEquals(deviceMax / 2, initial.currentStep)
            assertEquals("$deviceMax", initial.formatStepRatio().substringAfter("/"))

            // Full upward swipe reaches the device's real maximum (even when > 100)
            val targetMax = DeviceMediaVolumeHelper.computeTargetStep(
                initialStep = initial.currentStep,
                dragFraction = 1.0f,
                state = initial
            )
            assertEquals(deviceMax, targetMax)

            val appliedMax = DeviceMediaVolumeHelper.applyVolumeStep(audioManager, targetMax)
            assertEquals(deviceMax, appliedMax.currentStep)
            assertEquals(deviceMax, audioManager.getStreamVolume(AudioManager.STREAM_MUSIC))
            assertEquals(1.0f, appliedMax.normalizedFraction, 0.0001f)
            assertFalse(appliedMax.isEffectivelyMuted)

            // Full downward swipe reaches device minimum and reports muted state
            val targetMin = DeviceMediaVolumeHelper.computeTargetStep(
                initialStep = appliedMax.currentStep,
                dragFraction = -1.0f,
                state = appliedMax
            )
            val appliedMin = DeviceMediaVolumeHelper.applyVolumeStep(audioManager, targetMin)
            assertEquals(initial.minStep, appliedMin.currentStep)
            assertEquals(0.0f, appliedMin.normalizedFraction, 0.0001f)
            assertTrue(appliedMin.isEffectivelyMuted)
        }
    }

    @Test
    fun `fixed volume and non-zero minimum ranges behave accurately`() {
        val fixedState = DeviceMediaVolumeState(
            currentStep = 12,
            minStep = 0,
            maxStep = 25,
            isFixedVolume = true,
            isMuted = false
        )
        assertFalse(fixedState.supportsAdjustableRange)
        assertEquals(12, DeviceMediaVolumeHelper.computeTargetStep(12, 1.0f, fixedState))
        assertEquals(12, DeviceMediaVolumeHelper.computeTargetStep(12, -1.0f, fixedState))
        assertEquals(12f / 25f, fixedState.normalizedFraction, 0.0001f)

        val nonZeroMinState = DeviceMediaVolumeState(
            currentStep = 5,
            minStep = 5,
            maxStep = 25,
            isFixedVolume = false,
            isMuted = false
        )
        assertTrue(nonZeroMinState.supportsAdjustableRange)
        assertTrue(nonZeroMinState.isEffectivelyMuted)
        assertEquals(0.0f, nonZeroMinState.normalizedFraction, 0.0001f)
        assertEquals(15, DeviceMediaVolumeHelper.computeTargetStep(5, 0.5f, nonZeroMinState))
        assertEquals(25, DeviceMediaVolumeHelper.computeTargetStep(5, 1.5f, nonZeroMinState))
        assertEquals(5, DeviceMediaVolumeHelper.computeTargetStep(15, -2.0f, nonZeroMinState))
    }

    @Test
    fun `right-side gesture uses actual device scale and displays native step ratio`() {
        val audioManager = composeTestRule.activity.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val shadowAudio = shadowOf(audioManager)
        shadowAudio.setStreamMaxVolume(25)
        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, 5, 0)

        var lastNotifiedState: DeviceMediaVolumeState? = null
        var notifiedIncrease = false

        composeTestRule.setContent {
            CompositionLocalProvider(LocalAppStrings provides EnglishStrings) {
                Box(modifier = Modifier.fillMaxSize()) {
                    PlayerGestureOverlay(
                        isLocked = false,
                        onSingleTap = {},
                        onNativeVolumeChanged = { state, increased ->
                            lastNotifiedState = state
                            if (increased) notifiedIncrease = true
                        },
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("player_gesture_overlay")
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("player_gesture_overlay").performTouchInput {
            swipe(
                start = Offset(width * 0.8f, height * 0.75f),
                end = Offset(width * 0.8f, height * 0.2f),
                durationMillis = 250L
            )
        }
        composeTestRule.waitForIdle()

        val actualStep = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        assertTrue("Expected volume to rise above initial 5/25, got $actualStep/25", actualStep > 5)
        assertTrue(notifiedIncrease)
        assertEquals(25, lastNotifiedState?.maxStep)
        assertEquals(actualStep, lastNotifiedState?.currentStep)

        val expectedPct = lastNotifiedState?.percent ?: 0
        composeTestRule.onNodeWithTag("volume_hud_label").assertIsDisplayed()
        composeTestRule.onNodeWithText("Volume $expectedPct%").assertIsDisplayed()
    }

    @Test
    fun `formatVolumeStep preserves localized prefix and existing formatVolumePct`() {
        val en = getAppStrings("English (US)")
        assertEquals("Volume 18/25", en.formatVolumeStep(18, 25))
        assertTrue(en.formatVolumePct(40).contains("40"))

        val es = getAppStrings("Español")
        assertEquals("Volumen 12/15", es.formatVolumeStep(12, 15))
    }
}
