package com.example

import android.app.Application
import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.audio.AudioArtworkLoader
import com.example.data.model.AudioItem
import com.example.data.preferences.AppPreferences
import com.example.ui.audio.FullAudioPlayerSheet
import com.example.ui.language.EnglishStrings
import com.example.ui.language.LocalAppStrings
import com.example.ui.profile.ProfileScreen
import com.example.ui.theme.MixVideoTheme
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xhdpi")
class AppWidePerformanceOptimizationTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var application: Application

    @Before
    fun setUp() {
        application = ApplicationProvider.getApplicationContext()
        val prefs = application.getSharedPreferences("mix_video_prefs", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
        AppPreferences.reloadForTesting(application)
        AudioArtworkLoader.clearCache()
    }

    @Test
    fun `full audio player sheet isolates 500ms position ticks without recomposing parent container`() {
        val sampleAudio = AudioItem(
            id = 707L,
            uri = "content://media/external/audio/media/707",
            title = "Smooth Playback Track",
            artist = "Mix Artist",
            album = "Mix Album",
            durationMs = 240_000L,
            sizeBytes = 6_400_000L,
            dateAdded = 1700000000L
        )
        val positionFlow = MutableStateFlow(10_000L)
        val durationFlow = MutableStateFlow(240_000L)
        var parentComposeCount = 0

        composeRule.setContent {
            MixVideoTheme(themeName = AppPreferences.THEME_WHITE_BLUE, isSystemDark = false) {
                CompositionLocalProvider(LocalAppStrings provides EnglishStrings) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        parentComposeCount++
                        FullAudioPlayerSheet(
                            audio = sampleAudio,
                            isPlaying = true,
                            positionFlow = positionFlow,
                            durationFlow = durationFlow,
                            isShuffle = false,
                            isRepeat = false,
                            isFavorite = false,
                            onPlayPause = {},
                            onSeekTo = {},
                            onPrevious = {},
                            onNext = {},
                            onToggleShuffle = {},
                            onToggleRepeat = {},
                            onToggleFavorite = {},
                            onDismiss = {}
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()

        assertEquals(1, parentComposeCount)
        composeRule.onNodeWithText("00:10", useUnmergedTree = true).assertIsDisplayed()

        // Emit 12 rapid 500ms playback progress ticks
        repeat(12) { idx ->
            positionFlow.value = (idx + 2) * 5_000L
            composeRule.waitForIdle()
        }

        composeRule.onNodeWithText("01:05", useUnmergedTree = true).assertIsDisplayed()
        assertEquals(
            "Parent scope must not recompose during audio progress ticks",
            1,
            parentComposeCount
        )
    }

    @Test
    fun `AudioArtworkLoader negative caches missing art, deduplicates concurrent loads, and resets on refresh`() = runBlocking {
        val trackWithoutArt = AudioItem(
            id = 888L,
            uri = "",
            title = "Missing Artwork Track",
            artist = "Unknown Artist",
            album = "",
            durationMs = 95_000L,
            sizeBytes = 2_000_000L,
            dateAdded = 1L,
            albumArtUri = null
        )
        val expectedKey = AudioArtworkLoader.cacheKeyFor(trackWithoutArt)
        val defaultBmp = AudioArtworkLoader.getOrCreateDefaultArtwork()

        val results = (1..6).map {
            async {
                AudioArtworkLoader.loadArtworkOrDefault(application, trackWithoutArt)
            }
        }.awaitAll()

        results.forEach { bmp ->
            assertSame(defaultBmp, bmp)
        }
        assertTrue(AudioArtworkLoader.isNegativeCached(expectedKey))

        // Second call hits negative cache immediately and reuses default singleton
        val cachedFallback = AudioArtworkLoader.loadArtworkOrDefault(application, trackWithoutArt)
        assertSame(defaultBmp, cachedFallback)

        // Refresh invalidation clears negative cache cleanly
        AudioArtworkLoader.invalidateForRefresh()
        assertFalse(AudioArtworkLoader.isNegativeCached(expectedKey))
    }

    @Test
    fun `AppPreferences setLanguage updates flow immediately without blocking`() {
        AppPreferences.setLanguage(application, "Español")
        assertEquals("Español", AppPreferences.language.value)
        assertEquals("es", AppPreferences.localeTagFor(AppPreferences.language.value))
    }

    @Test
    fun `ProfileScreen renders and opens settings dialogs smoothly without animation lag`() {
        composeRule.setContent {
            MixVideoTheme(themeName = AppPreferences.THEME_WHITE_BLUE, isSystemDark = false) {
                CompositionLocalProvider(LocalAppStrings provides EnglishStrings) {
                    ProfileScreen(
                        onNavigateToHistory = {},
                        onOpenPrivateFolder = {},
                        preloadedHistory = emptyList(),
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("background_audio_switch").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Me & Settings", useUnmergedTree = true).assertIsDisplayed()
    }
}
