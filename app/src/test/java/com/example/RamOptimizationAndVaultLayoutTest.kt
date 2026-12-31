package com.example

import android.content.ComponentCallbacks2
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.audio.AudioArtworkLoader
import com.example.data.preferences.AppPreferences
import com.example.playback.MixVideoPlayerEngine
import com.example.ui.theme.MixVideoTheme
import com.example.ui.vault.PrivateFolderScreen
import com.example.util.ThumbnailManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36], qualifiers = "w360dp-h540dp-xhdpi")
@Suppress("DEPRECATION")
class RamOptimizationAndVaultLayoutTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun versionIs20_9_33() {
        assertEquals("20.9.41", BuildConfig.VERSION_NAME)
        assertEquals(200941, BuildConfig.VERSION_CODE)
    }

    @Test
    fun bufferConfig_enforcesStrictByteCapsForVideoAndAudio() {
        val normalVideo = MixVideoPlayerEngine.computeBufferConfig(isLowRamDevice = false, audioOnly = false)
        val lowRamVideo = MixVideoPlayerEngine.computeBufferConfig(isLowRamDevice = true, audioOnly = false)
        val normalAudio = MixVideoPlayerEngine.computeBufferConfig(isLowRamDevice = false, audioOnly = true)
        val lowRamAudio = MixVideoPlayerEngine.computeBufferConfig(isLowRamDevice = true, audioOnly = true)

        assertTrue(normalVideo.targetBufferBytes in 1..(24 * 1024 * 1024))
        assertTrue(lowRamVideo.targetBufferBytes in 1..(8 * 1024 * 1024))
        assertTrue(normalAudio.targetBufferBytes in 1..(8 * 1024 * 1024))
        assertTrue(lowRamAudio.targetBufferBytes in 1..(4 * 1024 * 1024))

        assertTrue(normalVideo.maxBufferMs <= 12_000)
        assertTrue(normalVideo.backBufferMs <= 6_000)
        assertTrue(lowRamVideo.targetBufferBytes < normalVideo.targetBufferBytes)
        assertTrue(lowRamAudio.targetBufferBytes < normalAudio.targetBufferBytes)
    }

    @Test
    fun cacheTrimMemory_handlesAllMemoryPressureLevelsSafely() {
        ThumbnailManager.trimMemory(ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW)
        ThumbnailManager.trimMemory(ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN)
        ThumbnailManager.trimMemory(ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL)
        ThumbnailManager.trimMemory(ComponentCallbacks2.TRIM_MEMORY_MODERATE)

        AudioArtworkLoader.trimMemory(ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW)
        AudioArtworkLoader.trimMemory(ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN)
        AudioArtworkLoader.trimMemory(ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL)
        AudioArtworkLoader.trimMemory(ComponentCallbacks2.TRIM_MEMORY_MODERATE)
    }

    @Test
    fun privateFolderPinKeypad_onCompactPortrait_allBottomKeysScrollableAndAccessible() {
        val appContext = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        appContext.getSharedPreferences("mix_video_vault_secure_prefs", android.content.Context.MODE_PRIVATE).edit().clear().commit()

        composeRule.setContent {
            MixVideoTheme(themeName = AppPreferences.THEME_SYSTEM_DEFAULT, isSystemDark = false) {
                PrivateFolderScreen(
                    onBack = {},
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("vault_pin_scroll_container").assertExists()
        composeRule.onNodeWithTag("vault_pin_key_1").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("vault_pin_key_bio").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("vault_pin_key_0").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("vault_pin_key_del").performScrollTo().assertIsDisplayed()

        // Create and confirm a 4-digit PIN on compact screen, verify unlocked Empty state & Import FAB are reachable
        repeat(4) { composeRule.onNodeWithTag("vault_pin_key_1").performScrollTo().performClick() }
        composeRule.waitForIdle()
        repeat(4) { composeRule.onNodeWithTag("vault_pin_key_1").performScrollTo().performClick() }
        composeRule.waitForIdle()

        composeRule.waitUntil(15_000) {
            runCatching {
                composeRule.onNodeWithTag("vault_empty_import_button").assertExists()
                true
            }.getOrDefault(false)
        }

        composeRule.onNodeWithTag("vault_empty_import_button").assertIsDisplayed()
        composeRule.onNodeWithTag("vault_import_fab").assertIsDisplayed()
    }
}
