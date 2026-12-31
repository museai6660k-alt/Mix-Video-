package com.example

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.VectorDrawable
import android.os.Looper
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.core.content.ContextCompat
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.AudioItem
import com.example.data.preferences.AppPreferences
import com.example.data.repository.AutoMediaScanner
import com.example.data.repository.MediaRepository
import com.example.ui.audio.AudioScreen
import com.example.ui.audio.AudioViewModel
import com.example.ui.language.EnglishStrings
import com.example.ui.language.LocalAppStrings
import com.example.ui.theme.MixVideoTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w360dp-h640dp-xxhdpi")
class LauncherIconAndAudioRowTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var application: Application

    private val sampleAudio = AudioItem(
        id = 901L,
        uri = "content://media/external/audio/media/901",
        title = "Clear_Horizon.mp3",
        artist = "Test Artist",
        album = "Morning Sky",
        durationMs = 205_000L,
        sizeBytes = 5_100_000L,
        dateAdded = 1_700_000_100L
    )

    @Before
    fun setUp() {
        application = ApplicationProvider.getApplicationContext()
        AppPreferences.reloadForTesting(application)
        MediaRepository.invalidateCache()
        AutoMediaScanner.stop()
        AutoMediaScanner.publishAudios(emptyList())
    }

    @After
    fun tearDown() {
        AutoMediaScanner.publishAudios(emptyList())
    }

    @Test
    fun `launcher adaptive icon fills bounds with no white or black box and splash vector is large transparent circle`() {
        // 1. Adaptive launcher icon (full-bleed opaque #00A1FF vector background + bold vector Play foreground)
        val foreground = ContextCompat.getDrawable(application, R.drawable.ic_launcher_foreground)
        val background = ContextCompat.getDrawable(application, R.drawable.ic_launcher_background)
        assertTrue("ic_launcher_foreground must be VectorDrawable", foreground is VectorDrawable)
        assertTrue("ic_launcher_background must be VectorDrawable", background is VectorDrawable)

        listOf(R.mipmap.ic_launcher, R.mipmap.ic_launcher_round).forEach { resId ->
            val drawable = ContextCompat.getDrawable(application, resId)
            assertTrue("Launcher icon must be AdaptiveIconDrawable on SDK 36 (prevents small icon inside white plate)", drawable is AdaptiveIconDrawable)
            val adaptive = drawable as AdaptiveIconDrawable
            assertTrue("Adaptive foreground must be VectorDrawable", adaptive.foreground is VectorDrawable)
            assertTrue("Adaptive background must be VectorDrawable", adaptive.background is VectorDrawable)
            assertTrue("Adaptive monochrome must be VectorDrawable", adaptive.monochrome is VectorDrawable)

            // Render at small Toast size (60x60) to verify crisp full-bleed blue + white Play symbol
            val size = 60
            val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            adaptive.setBounds(0, 0, size, size)
            adaptive.draw(canvas)

            val center = bitmap.getPixel(size / 2, size / 2)
            assertTrue(
                "Center of resId=$resId must be white Play symbol",
                Color.alpha(center) == 255 && Color.red(center) >= 250 && Color.green(center) >= 250 && Color.blue(center) >= 250
            )
            // Cardinal edges must be pure opaque #00A1FF (no white plate, no black corners, no overflow)
            val edge = 8
            listOf(
                Pair(size / 2, edge),
                Pair(size / 2, size - edge),
                Pair(edge, size / 2),
                Pair(size - edge, size / 2)
            ).forEach { (x, y) ->
                val p = bitmap.getPixel(x, y)
                assertTrue(
                    "Edge ($x,$y) of resId=$resId must be opaque #00A1FF blue, was=${Integer.toHexString(p)}",
                    Color.alpha(p) == 255 && Color.blue(p) > 200 && Color.red(p) < 60 && Color.green(p) in 120..200
                )
            }
            bitmap.recycle()
        }

        // 2. Android 12+ splash vector: large #00A1FF circle (r=44 / 88dp) with fully transparent outer corners
        val splashLogo = ContextCompat.getDrawable(application, R.drawable.ic_mix_video_circle_logo)
        assertTrue("ic_mix_video_circle_logo must be VectorDrawable", splashLogo is VectorDrawable)
        val splashSize = 192
        val splashBmp = Bitmap.createBitmap(splashSize, splashSize, Bitmap.Config.ARGB_8888)
        splashLogo!!.setBounds(0, 0, splashSize, splashSize)
        splashLogo.draw(Canvas(splashBmp))

        listOf(
            Pair(0, 0),
            Pair(splashSize - 1, 0),
            Pair(0, splashSize - 1),
            Pair(splashSize - 1, splashSize - 1)
        ).forEach { (x, y) ->
            assertEquals("Splash outer corner ($x,$y) must be fully transparent", 0, Color.alpha(splashBmp.getPixel(x, y)))
        }
        val splashCenter = splashBmp.getPixel(splashSize / 2, splashSize / 2)
        assertEquals("Splash center must be pure white Play icon", Color.WHITE, splashCenter)
        // At 15% from edge (~16.2dp in 108dp canvas), r=44 circle must already be bright #00A1FF blue (large, not tiny!)
        val outerRing = (splashSize * 0.15f).toInt()
        listOf(
            Pair(splashSize / 2, outerRing),
            Pair(splashSize / 2, splashSize - outerRing),
            Pair(outerRing, splashSize / 2),
            Pair(splashSize - outerRing, splashSize / 2)
        ).forEach { (x, y) ->
            val p = splashBmp.getPixel(x, y)
            assertTrue(
                "Splash outer ring ($x,$y) must be #00A1FF blue (large circle), was=${Integer.toHexString(p)}",
                Color.alpha(p) == 255 && Color.blue(p) > 200 && Color.red(p) < 60 && Color.green(p) in 120..200
            )
        }
        splashBmp.recycle()
    }

    @Test
    fun `audio list removes inline favorite heart button while three-dot menu favorite still toggles and updates favorites tab`() {
        val audioVm = AudioViewModel(application)
        val deadline = System.currentTimeMillis() + 5_000L
        while (!audioVm.hasCompletedInitialScan.value && System.currentTimeMillis() < deadline) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(15)
        }
        AutoMediaScanner.publishAudios(listOf(sampleAudio))

        composeTestRule.setContent {
            MixVideoTheme(themeName = AppPreferences.THEME_WHITE_BLUE, isSystemDark = false) {
                CompositionLocalProvider(LocalAppStrings provides EnglishStrings) {
                    AudioScreen(
                        viewModel = audioVm,
                        onOpenFullPlayer = {},
                        onDeleteAudio = {},
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.waitUntil(timeoutMillis = 5_000L) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            audioVm.rawAudios.value.any { it.id == sampleAudio.id }
        }
        composeTestRule.waitForIdle()

        // Track row and three-dot menu button must be present
        composeTestRule.onNodeWithTag("audio_song_item_${sampleAudio.id}").assertIsDisplayed()
        composeTestRule.onNodeWithTag("audio_menu_button_${sampleAudio.id}").assertIsDisplayed()

        // Inline heart button must NOT exist in the audio list row
        composeTestRule.onAllNodesWithContentDescription(EnglishStrings.addToFavorites).assertCountEquals(0)
        composeTestRule.onAllNodesWithContentDescription(EnglishStrings.removeFromFavorites).assertCountEquals(0)

        // Three-dot menu still exposes Add to Favorites and toggles Favorites state
        composeTestRule.onNodeWithTag("audio_menu_button_${sampleAudio.id}").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("audio_menu_favorite").assertIsDisplayed()
        composeTestRule.onNodeWithText(EnglishStrings.addToFavorites).assertIsDisplayed()
        composeTestRule.onNodeWithTag("audio_menu_favorite").performClick()
        composeTestRule.waitForIdle()

        val favDeadline = System.currentTimeMillis() + 5_000L
        while (!audioVm.favoriteUriSet.value.contains(sampleAudio.uri) && System.currentTimeMillis() < favDeadline) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(15)
        }
        assertTrue(
            "Three-dot Add to Favorites must persist favorite URI",
            audioVm.favoriteUriSet.value.contains(sampleAudio.uri)
        )

        // Favorites tab displays the favorited track, still without an inline heart button
        composeTestRule.onNodeWithText(EnglishStrings.favorites).performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("audio_song_item_${sampleAudio.id}").assertIsDisplayed()
        composeTestRule.onAllNodesWithContentDescription(EnglishStrings.removeFromFavorites).assertCountEquals(0)

        // Opening Three-dot menu again shows Remove from Favorites and un-favorites it
        composeTestRule.onNodeWithTag("audio_menu_button_${sampleAudio.id}").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText(EnglishStrings.removeFromFavorites).assertIsDisplayed()
        composeTestRule.onNodeWithTag("audio_menu_favorite").performClick()
        composeTestRule.waitForIdle()

        val unfavDeadline = System.currentTimeMillis() + 5_000L
        while (audioVm.favoriteUriSet.value.contains(sampleAudio.uri) && System.currentTimeMillis() < unfavDeadline) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(15)
        }
        assertTrue(
            "Three-dot Remove from Favorites must remove favorite URI",
            !audioVm.favoriteUriSet.value.contains(sampleAudio.uri)
        )
    }
}
