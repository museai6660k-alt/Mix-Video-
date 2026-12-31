package com.example

import android.app.Application
import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.example.data.preferences.AppPreferences
import com.example.ui.audio.AudioScreen
import com.example.ui.audio.AudioViewModel
import com.example.ui.home.HomeScreen
import com.example.ui.home.HomeViewModel
import com.example.ui.language.EnglishStrings
import com.example.ui.language.FrenchStrings
import com.example.ui.language.GermanStrings
import com.example.ui.language.HindiStrings
import com.example.ui.language.JapaneseStrings
import com.example.ui.language.LocalAppStrings
import com.example.ui.language.SpanishStrings
import com.example.ui.profile.ProfileScreen
import com.example.ui.splash.SplashScreen
import com.example.ui.theme.MixVideoTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xxhdpi")
class CircularIconDesignUpdateTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var application: Application

    @Before
    fun setUp() {
        application = ApplicationProvider.getApplicationContext()
        application.getSharedPreferences("mix_video_prefs", Context.MODE_PRIVATE)
            .edit().clear().commit()
        AppPreferences.reloadForTesting(application)
    }

    @Test
    fun `splash screen shows exact MIX VIDEO title and true square logo bounds`() {
        composeTestRule.mainClock.autoAdvance = false
        var containerWidth by mutableStateOf(360.dp)

        composeTestRule.setContent {
            MixVideoTheme(themeName = AppPreferences.THEME_WHITE_BLUE, isSystemDark = false) {
                CompositionLocalProvider(LocalAppStrings provides EnglishStrings) {
                    Box(modifier = Modifier.width(containerWidth).height(800.dp)) {
                        SplashScreen(onFinishSplash = {})
                    }
                }
            }
        }

        // Advance past Stage 4/5 reveal so logo & MIX VIDEO title reach settled 1.0f bounds
        composeTestRule.mainClock.advanceTimeBy(1650)
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("splash_title")
            .assertIsDisplayed()
            .assertTextEquals("MIX VIDEO")

        val logoCompact = composeTestRule.onNodeWithTag("splash_logo_icon").getUnclippedBoundsInRoot()
        val widthCompact = (logoCompact.right - logoCompact.left).value
        val heightCompact = (logoCompact.bottom - logoCompact.top).value
        assertEquals("Splash logo must be 78dp wide on compact screen", 78f, widthCompact, 1.5f)
        assertEquals("Splash logo must be 78dp tall on compact screen", 78f, heightCompact, 1.5f)
        assertEquals("Splash logo must stay a perfect square (no oval distortion)", widthCompact, heightCompact, 0.5f)

        composeTestRule.runOnUiThread { containerWidth = 840.dp }
        composeTestRule.mainClock.advanceTimeBy(50)
        composeTestRule.waitForIdle()

        val logoTablet = composeTestRule.onNodeWithTag("splash_logo_icon").getUnclippedBoundsInRoot()
        val widthTablet = (logoTablet.right - logoTablet.left).value
        val heightTablet = (logoTablet.bottom - logoTablet.top).value
        assertEquals("Splash logo must remain 78dp square on tablet", 78f, widthTablet, 1.5f)
        assertEquals("Splash logo must remain a perfect square on tablet", widthTablet, heightTablet, 0.5f)
    }

    @Test
    fun `home screen header logo renders square circular bounds across screen widths`() {
        var containerWidth by mutableStateOf(360.dp)
        val viewModel = HomeViewModel(application)

        composeTestRule.setContent {
            MixVideoTheme(themeName = AppPreferences.THEME_WHITE_BLUE, isSystemDark = false) {
                CompositionLocalProvider(LocalAppStrings provides EnglishStrings) {
                    Box(modifier = Modifier.width(containerWidth).height(800.dp)) {
                        HomeScreen(
                            viewModel = viewModel,
                            onVideoClick = { _, _, _ -> }
                        )
                    }
                }
            }
        }
        composeTestRule.waitForIdle()

        for (width in listOf(360.dp, 840.dp)) {
            composeTestRule.runOnUiThread { containerWidth = width }
            composeTestRule.waitForIdle()
            val bounds = composeTestRule.onNodeWithTag("home_logo_icon").getUnclippedBoundsInRoot()
            val w = (bounds.right - bounds.left).value
            val h = (bounds.bottom - bounds.top).value
            assertEquals("Home logo width at $width", 38f, w, 1.5f)
            assertEquals("Home logo height at $width", 38f, h, 1.5f)
            assertEquals("Home logo must remain a perfect square at $width", w, h, 0.5f)
        }
    }

    @Test
    fun `audio screen header headphone icon renders square circular bounds across screen widths`() {
        var containerWidth by mutableStateOf(360.dp)
        val viewModel = AudioViewModel(application)

        composeTestRule.setContent {
            MixVideoTheme(themeName = AppPreferences.THEME_WHITE_BLUE, isSystemDark = false) {
                CompositionLocalProvider(LocalAppStrings provides EnglishStrings) {
                    Box(modifier = Modifier.width(containerWidth).height(800.dp)) {
                        AudioScreen(
                            viewModel = viewModel,
                            onOpenFullPlayer = {}
                        )
                    }
                }
            }
        }
        composeTestRule.waitForIdle()

        for (width in listOf(360.dp, 840.dp)) {
            composeTestRule.runOnUiThread { containerWidth = width }
            composeTestRule.waitForIdle()
            val bounds = composeTestRule.onNodeWithTag("audio_logo_icon").getUnclippedBoundsInRoot()
            val w = (bounds.right - bounds.left).value
            val h = (bounds.bottom - bounds.top).value
            assertEquals("Audio logo width at $width", 38f, w, 1.5f)
            assertEquals("Audio logo height at $width", 38f, h, 1.5f)
            assertEquals("Audio logo must remain a perfect square at $width", w, h, 0.5f)
        }
    }

    @Test
    fun `me and settings screen header logo renders square circular bounds across screen widths`() {
        var containerWidth by mutableStateOf(360.dp)

        composeTestRule.setContent {
            MixVideoTheme(themeName = AppPreferences.THEME_WHITE_BLUE, isSystemDark = false) {
                CompositionLocalProvider(LocalAppStrings provides EnglishStrings) {
                    Box(modifier = Modifier.width(containerWidth).height(800.dp)) {
                        ProfileScreen(
                            onNavigateToHistory = {},
                            preloadedHistory = emptyList()
                        )
                    }
                }
            }
        }
        composeTestRule.waitForIdle()

        for (width in listOf(360.dp, 840.dp)) {
            composeTestRule.runOnUiThread { containerWidth = width }
            composeTestRule.waitForIdle()
            val bounds = composeTestRule.onNodeWithTag("profile_logo_icon").getUnclippedBoundsInRoot()
            val w = (bounds.right - bounds.left).value
            val h = (bounds.bottom - bounds.top).value
            assertEquals("Profile logo width at $width", 48f, w, 1.5f)
            assertEquals("Profile logo height at $width", 48f, h, 1.5f)
            assertEquals("Profile logo must remain a perfect square at $width", w, h, 0.5f)
        }
    }

    @Test
    fun `splash subtitle is updated across all supported languages`() {
        assertEquals("Video & Audio Players", EnglishStrings.mediaPlayerSubtitle)
        for (localized in listOf(
            SpanishStrings.mediaPlayerSubtitle,
            FrenchStrings.mediaPlayerSubtitle,
            GermanStrings.mediaPlayerSubtitle,
            JapaneseStrings.mediaPlayerSubtitle,
            HindiStrings.mediaPlayerSubtitle
        )) {
            assertTrue("Localized subtitle must not be blank", localized.isNotBlank())
            assertNotEquals("Legacy 'Media Player' text must not remain", "Media Player", localized)
        }
    }

    @Test
    fun `splash animation lasts 1800ms and fires onFinishSplash immediately after`() {
        composeTestRule.mainClock.autoAdvance = false
        var finishCount = 0

        assertEquals(1800L, com.example.ui.splash.SPLASH_DURATION_MS)

        composeTestRule.setContent {
            MixVideoTheme(themeName = AppPreferences.THEME_WHITE_BLUE, isSystemDark = false) {
                CompositionLocalProvider(LocalAppStrings provides EnglishStrings) {
                    SplashScreen(onFinishSplash = { finishCount++ })
                }
            }
        }

        // Still visible at 1750ms
        composeTestRule.mainClock.advanceTimeBy(1750L)
        composeTestRule.onNodeWithTag("splash_screen").assertIsDisplayed()
        assertEquals("Splash must not finish early at 1750ms", 0, finishCount)

        // Finishes immediately after 1800ms completes with no extra delay
        composeTestRule.mainClock.advanceTimeBy(100L)
        composeTestRule.waitForIdle()
        assertEquals("Splash must finish exactly once at 1800ms", 1, finishCount)
    }

    @Test
    fun `frame zero renders splash canvas immediately before heavy home content mounts`() {
        composeTestRule.mainClock.autoAdvance = false
        var firstFrameReadyCount = 0
        var mainContentMountedCount = 0

        composeTestRule.setContent {
            MixVideoTheme(themeName = AppPreferences.THEME_WHITE_BLUE, isSystemDark = false) {
                CompositionLocalProvider(LocalAppStrings provides EnglishStrings) {
                    MixVideoApp(
                        onFirstFrameReady = { firstFrameReadyCount++ },
                        onMainContentMounted = { mainContentMountedCount++ }
                    )
                }
            }
        }

        // Advance Frame 0 (zero animation delay beyond the very first rendered frame)
        composeTestRule.mainClock.advanceTimeByFrame()
        composeTestRule.onNodeWithTag("splash_screen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("splash_energy_canvas", useUnmergedTree = true).assertIsDisplayed()
        assertTrue("onFirstFrameReady must signal on initial splash layout", firstFrameReadyCount >= 1)
        assertEquals("Heavy main shell must defer until after Frame 0", 0, mainContentMountedCount)

        // Advance past entrance delay (180ms): main content now mounts silently behind splash
        composeTestRule.mainClock.advanceTimeBy(250L)
        composeTestRule.onNodeWithTag("splash_screen").assertIsDisplayed()
        assertEquals("Main shell must mount inside splash window after Frame 0", 1, mainContentMountedCount)

        // Advance to Stage 5 reveal (~1650ms total): logo & MIX VIDEO title are fully revealed
        composeTestRule.mainClock.advanceTimeBy(1400L)
        composeTestRule.onNodeWithTag("splash_logo_icon", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithTag("splash_title", useUnmergedTree = true)
            .assertIsDisplayed()
            .assertTextEquals("MIX VIDEO")
    }

    @Test
    fun `splash shows subtle blue loading indicator only if initialization continues past 1800ms`() {
        composeTestRule.mainClock.autoAdvance = false
        var isHomeReady by mutableStateOf(false)
        var finishCount = 0

        composeTestRule.setContent {
            MixVideoTheme(themeName = AppPreferences.THEME_WHITE_BLUE, isSystemDark = false) {
                CompositionLocalProvider(LocalAppStrings provides EnglishStrings) {
                    SplashScreen(
                        onFinishSplash = { finishCount++ },
                        isHomeContentReady = isHomeReady
                    )
                }
            }
        }

        // During the 1.8s animation, Stage 6 loader must remain hidden
        composeTestRule.mainClock.advanceTimeBy(1500L)
        assertEquals(0, composeTestRule.onAllNodesWithTag("splash_loading_indicator").fetchSemanticsNodes().size)
        assertEquals(0, finishCount)

        // Past 1800ms while home is still initializing, subtle Stage 6 loading indicator appears
        composeTestRule.mainClock.advanceTimeBy(400L)
        composeTestRule.onNodeWithTag("splash_loading_indicator").assertIsDisplayed()
        assertEquals("Splash must wait for home content before finishing", 0, finishCount)

        // Once home signals ready, splash finishes immediately
        composeTestRule.runOnUiThread { isHomeReady = true }
        composeTestRule.mainClock.advanceTimeBy(50L)
        composeTestRule.waitForIdle()
        assertEquals(1, finishCount)
    }

    @Test
    fun `splash respects Reduced Motion while keeping logo MIX VIDEO title and 1800ms completion`() {
        composeTestRule.mainClock.autoAdvance = false
        var finishCount = 0

        composeTestRule.setContent {
            MixVideoTheme(themeName = AppPreferences.THEME_WHITE_BLUE, isSystemDark = false) {
                CompositionLocalProvider(
                    LocalAppStrings provides EnglishStrings,
                    com.example.ui.theme.LocalReducedMotion provides true
                ) {
                    SplashScreen(onFinishSplash = { finishCount++ })
                }
            }
        }

        composeTestRule.mainClock.advanceTimeByFrame()
        composeTestRule.onNodeWithTag("splash_logo_icon").assertIsDisplayed()
        composeTestRule.onNodeWithTag("splash_title")
            .assertIsDisplayed()
            .assertTextEquals("MIX VIDEO")
        assertEquals(0, finishCount)

        composeTestRule.mainClock.advanceTimeBy(1850L)
        composeTestRule.waitForIdle()
        assertEquals(1, finishCount)
    }
}
