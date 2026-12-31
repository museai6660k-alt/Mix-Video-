package com.example

import android.content.Context
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.audio.EqualizerManager
import com.example.data.model.VideoItem
import com.example.data.preferences.AppPreferences
import com.example.ui.components.VideoListCard
import com.example.ui.theme.MixVideoTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MixVideoPreferencesAndListTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @After
    fun tearDown() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences("mix_video_preferences", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
        AppPreferences.reloadForTesting(context)
        EqualizerManager.applyPreset(AppPreferences.DEFAULT_EQUALIZER)
    }

    @Test
    fun `first install defaults are System Default theme and Flat Neutral equalizer`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences("mix_video_preferences", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()

        AppPreferences.reloadForTesting(context)

        assertEquals(AppPreferences.THEME_SYSTEM_DEFAULT, AppPreferences.DEFAULT_THEME)
        assertEquals(AppPreferences.THEME_SYSTEM_DEFAULT, AppPreferences.theme.value)
        assertEquals("Flat / Neutral", AppPreferences.DEFAULT_EQUALIZER)
        assertEquals("Flat / Neutral", AppPreferences.equalizerPreset.value)
        assertEquals("Flat / Neutral", EqualizerManager.currentPresetName())
    }

    @Test
    fun `theme settings expose only System Default and Dark Mode and migrate legacy Winter Theme cleanly`() {
        assertEquals(
            listOf(
                AppPreferences.THEME_SYSTEM_DEFAULT,
                AppPreferences.THEME_MIDNIGHT_NAVY
            ),
            AppPreferences.THEME_OPTIONS
        )

        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = context.getSharedPreferences("mix_video_preferences", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
        AppPreferences.reloadForTesting(context)

        // Legacy saved Winter Theme and winter settings migrate cleanly to System Default while preserving other settings
        prefs.edit()
            .putString("pref_theme", "Winter Theme")
            .putString("pref_equalizer_preset", "Bass Boost")
            .putString("pref_language", "Hindi")
            .putString("pref_seek_duration", "15 seconds")
            .putBoolean("pref_background_audio", false)
            .putBoolean("pref_winter_ambient_sound", true)
            .putFloat("pref_winter_ambient_volume", 0.8f)
            .commit()
        AppPreferences.reloadForTesting(context)
        assertEquals(AppPreferences.THEME_SYSTEM_DEFAULT, AppPreferences.theme.value)
        assertEquals("Bass Boost", AppPreferences.equalizerPreset.value)
        assertEquals("Hindi", AppPreferences.language.value)
        assertEquals("15 seconds", AppPreferences.seekDuration.value)
        assertEquals(false, AppPreferences.backgroundAudio.value)
        assertEquals(false, prefs.contains("pref_winter_ambient_sound"))
        assertEquals(false, prefs.contains("pref_winter_ambient_volume"))

        // Legacy saved Light Mode migrates cleanly to System Default
        AppPreferences.setTheme(context, AppPreferences.THEME_WHITE_BLUE)
        AppPreferences.reloadForTesting(context)
        assertEquals(AppPreferences.THEME_SYSTEM_DEFAULT, AppPreferences.theme.value)

        // Select Dark Mode manually and persist across restart
        AppPreferences.setTheme(context, AppPreferences.THEME_MIDNIGHT_NAVY)
        AppPreferences.reloadForTesting(context)
        assertEquals(AppPreferences.THEME_MIDNIGHT_NAVY, AppPreferences.theme.value)

        // Return to System Default manually and persist across restart
        AppPreferences.setTheme(context, AppPreferences.THEME_SYSTEM_DEFAULT)
        AppPreferences.reloadForTesting(context)
        assertEquals(AppPreferences.THEME_SYSTEM_DEFAULT, AppPreferences.theme.value)
    }

    @Test
    fun `manual equalizer preset selection persists across restart and updates EqualizerManager`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences("mix_video_preferences", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
        AppPreferences.reloadForTesting(context)

        // Initially Flat / Neutral
        assertEquals("Flat / Neutral", AppPreferences.equalizerPreset.value)
        assertEquals("Flat / Neutral", AppPreferences.EQUALIZER_PRESETS.first())

        // Switch to Bass Boost and reload
        AppPreferences.setEqualizerPreset(context, "Bass Boost")
        EqualizerManager.applyPreset("Bass Boost")
        AppPreferences.reloadForTesting(context)
        assertEquals("Bass Boost", AppPreferences.equalizerPreset.value)
        assertEquals("Bass Boost", EqualizerManager.currentPresetName())

        // Switch back to Flat / Neutral and reload
        AppPreferences.setEqualizerPreset(context, "Flat / Neutral")
        EqualizerManager.applyPreset("Flat / Neutral")
        AppPreferences.reloadForTesting(context)
        assertEquals("Flat / Neutral", AppPreferences.equalizerPreset.value)
        assertEquals("Flat / Neutral", EqualizerManager.currentPresetName())
    }

    @Test
    fun `video list card renders all metadata and menu button cleanly across themes`() {
        val sampleVideo = VideoItem(
            id = 42L,
            uri = "content://media/external/video/media/42",
            title = "videoplayback (1)",
            displayName = "videoplayback (1).mp4",
            durationMs = 10_000L,
            sizeBytes = 2L * 1024L * 1024L,
            width = 1920,
            height = 1080,
            dateAdded = 1700000000L
        )

        val activeTheme = androidx.compose.runtime.mutableStateOf(AppPreferences.THEME_SYSTEM_DEFAULT)
        composeTestRule.setContent {
            MixVideoTheme(themeName = activeTheme.value) {
                VideoListCard(
                    video = sampleVideo,
                    isFavorite = false,
                    onClick = {},
                    onToggleFavorite = {}
                )
            }
        }

        listOf(
            AppPreferences.THEME_SYSTEM_DEFAULT,
            AppPreferences.THEME_WHITE_BLUE,
            AppPreferences.THEME_MIDNIGHT_NAVY,
            AppPreferences.THEME_PURE_DARK
        ).forEach { themeName ->
            composeTestRule.runOnIdle {
                activeTheme.value = themeName
            }
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("video_card_42").assertIsDisplayed()
            composeTestRule.onNodeWithText("videoplayback (1)").assertIsDisplayed()
            composeTestRule.onNodeWithText("1080p FHD").assertIsDisplayed()
            composeTestRule.onNodeWithContentDescription("Options for videoplayback (1)").assertIsDisplayed()
        }
    }

    @Test
    fun `soft sky blue palette and navigation bar colors match every theme`() {
        val light = com.example.ui.theme.getThemeColors(AppPreferences.THEME_WHITE_BLUE, isSystemDark = false)
        assertEquals(androidx.compose.ui.graphics.Color(0xFFFFFFFF), light.navBackground)
        assertEquals(androidx.compose.ui.graphics.Color(0xFF00A2FF), light.primary)
        assertEquals(androidx.compose.ui.graphics.Color(0xFFFFFFFF), light.background)
        assertEquals(androidx.compose.ui.graphics.Color(0xFFFFFFFF), light.surface)
        assertEquals(androidx.compose.ui.graphics.Color(0xFFFFFFFF), light.card)
        assertEquals(false, light.isDark)

        val dark = com.example.ui.theme.getThemeColors(AppPreferences.THEME_MIDNIGHT_NAVY, isSystemDark = false)
        assertEquals(true, dark.isDark)
        assertEquals(androidx.compose.ui.graphics.Color(0xFF38B6FF), dark.primary)
        assertEquals(androidx.compose.ui.graphics.Color(0xFF0E1626), dark.navBackground)

        val amoled = com.example.ui.theme.getThemeColors(AppPreferences.THEME_PURE_DARK, isSystemDark = false)
        assertEquals(true, amoled.isDark)
        assertEquals(androidx.compose.ui.graphics.Color(0xFF38B6FF), amoled.primary)
        assertEquals(androidx.compose.ui.graphics.Color(0xFF0B0E14), amoled.navBackground)

        val sysLight = com.example.ui.theme.getThemeColors(AppPreferences.THEME_SYSTEM_DEFAULT, isSystemDark = false)
        val sysDark = com.example.ui.theme.getThemeColors(AppPreferences.THEME_SYSTEM_DEFAULT, isSystemDark = true)
        assertEquals(light.navBackground, sysLight.navBackground)
        assertEquals(dark.navBackground, sysDark.navBackground)
    }

    @Test
    @Config(qualifiers = "w412dp-h915dp-xhdpi")
    fun `profile theme settings expose only System Default and Dark Mode without winter UI`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        AppPreferences.reloadForTesting(context)

        composeTestRule.setContent {
            val activeTheme by AppPreferences.theme.collectAsState()
            MixVideoTheme(themeName = activeTheme, isSystemDark = false) {
                com.example.ui.profile.ProfileScreen(onNavigateToHistory = {})
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Winter Theme").assertDoesNotExist()
        composeTestRule.onNodeWithText("Winter Ambient Sound").assertDoesNotExist()

        composeTestRule.onNodeWithText("Theme Settings").performScrollTo().assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Dark Mode").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        assertEquals(AppPreferences.THEME_MIDNIGHT_NAVY, AppPreferences.theme.value)
    }

    @Test
    @Config(qualifiers = "w412dp-h915dp-xhdpi")
    fun `audio screen renders unified pill tabs cleanly without winter tab`() {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val audioVm = com.example.ui.audio.AudioViewModel(app)

        composeTestRule.setContent {
            MixVideoTheme(themeName = AppPreferences.THEME_SYSTEM_DEFAULT, isSystemDark = false) {
                com.example.ui.audio.AudioScreen(
                    viewModel = audioVm,
                    onOpenFullPlayer = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("All Songs").assertIsDisplayed()
        composeTestRule.onNodeWithText("Playlists").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Create New Playlist").assertIsDisplayed()
        composeTestRule.onNodeWithText("Favorites").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("No Favorite Audio").assertIsDisplayed()
    }
}
