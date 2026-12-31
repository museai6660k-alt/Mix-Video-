package com.example

import android.app.Application
import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.AudioItem
import com.example.data.preferences.AppPreferences
import com.example.ui.audio.FullAudioPlayerSheet
import com.example.ui.components.CurvedBottomNavigation
import com.example.ui.components.NavigationTab
import com.example.ui.language.EnglishStrings
import com.example.ui.language.LocalAppStrings
import com.example.ui.theme.MixVideoTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xxhdpi")
class NavEdgeToEdgeAndAudioProgressTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var application: Application

    @Before
    fun setUp() {
        application = ApplicationProvider.getApplicationContext()
        val prefs = application.getSharedPreferences("mix_video_prefs", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
        AppPreferences.reloadForTesting(application)
    }

    @Test
    fun `bottom navigation bar extends edge-to-edge with zero outer margins on compact phone standard phone and tablet widths`() {
        var containerWidth by mutableStateOf(360.dp)
        var selectedTab by mutableStateOf(NavigationTab.HOME)

        composeTestRule.setContent {
            MixVideoTheme(themeName = AppPreferences.THEME_WHITE_BLUE, isSystemDark = false) {
                Box(
                    modifier = Modifier
                        .width(containerWidth)
                        .height(700.dp)
                        .testTag("edge_root")
                ) {
                    CurvedBottomNavigation(
                        selectedTab = selectedTab,
                        onTabSelected = { selectedTab = it },
                        modifier = Modifier.align(Alignment.BottomCenter)
                    )
                }
            }
        }

        val widthsToVerify = listOf(360.dp, 412.dp, 840.dp)
        widthsToVerify.forEach { widthDp ->
            composeTestRule.runOnUiThread { containerWidth = widthDp }
            composeTestRule.waitForIdle()

            val rootBounds = composeTestRule.onNodeWithTag("edge_root").getUnclippedBoundsInRoot()
            val containerBounds = composeTestRule.onNodeWithTag("bottom_navigation_container").getUnclippedBoundsInRoot()
            val barBounds = composeTestRule.onNodeWithTag("bottom_navigation_bar").getUnclippedBoundsInRoot()

            assertEquals("Container left must be flush at $widthDp", rootBounds.left.value, containerBounds.left.value, 0.5f)
            assertEquals("Container right must be flush at $widthDp", rootBounds.right.value, containerBounds.right.value, 0.5f)
            assertEquals("Container bottom must be flush at $widthDp", rootBounds.bottom.value, containerBounds.bottom.value, 0.5f)

            assertEquals("Tab row left must be flush at $widthDp", rootBounds.left.value, barBounds.left.value, 0.5f)
            assertEquals("Tab row right must be flush at $widthDp", rootBounds.right.value, barBounds.right.value, 0.5f)
            assertEquals("Tab row height must remain 60dp at $widthDp", 60f, barBounds.bottom.value - barBounds.top.value, 0.5f)
        }
    }

    @Test
    fun `bottom navigation bar keeps system navigation bar inset inside background with zero bottom gap`() {
        var hostView: android.view.View? = null
        var navInsetPx = 0

        composeTestRule.setContent {
            hostView = LocalView.current
            navInsetPx = with(LocalDensity.current) { 24.dp.roundToPx() }
            MixVideoTheme(themeName = AppPreferences.THEME_WHITE_BLUE, isSystemDark = false) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("inset_root")
                ) {
                    CurvedBottomNavigation(
                        selectedTab = NavigationTab.HOME,
                        onTabSelected = {},
                        modifier = Modifier.align(Alignment.BottomCenter)
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        val view = hostView!!
        composeTestRule.runOnUiThread {
            val insets = WindowInsetsCompat.Builder()
                .setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, 0, navInsetPx))
                .build()
            ViewCompat.dispatchApplyWindowInsets(view, insets)
        }
        composeTestRule.waitForIdle()

        val rootBounds = composeTestRule.onNodeWithTag("inset_root").getUnclippedBoundsInRoot()
        val containerBounds = composeTestRule.onNodeWithTag("bottom_navigation_container").getUnclippedBoundsInRoot()
        val barBounds = composeTestRule.onNodeWithTag("bottom_navigation_bar").getUnclippedBoundsInRoot()

        assertEquals("Background container must stay flush to screen bottom behind nav bar", rootBounds.bottom.value, containerBounds.bottom.value, 0.5f)
        assertEquals("Background container must include top border + 60dp tabs + 24dp nav inset", 85f, containerBounds.bottom.value - containerBounds.top.value, 1.5f)
        assertEquals("Tab buttons row must sit cleanly above system nav bar inset", rootBounds.bottom.value - 24f, barBounds.bottom.value, 1.5f)
        assertEquals("Tab buttons row height must stay 60dp", 60f, barBounds.bottom.value - barBounds.top.value, 1.0f)
    }

    @Test
    @Config(sdk = [36], qualifiers = "w915dp-h412dp-land-xxhdpi")
    fun `bottom navigation bar keeps landscape side navigation bar insets inside edge-to-edge background`() {
        var hostView: android.view.View? = null
        var sideInsetPx = 0

        composeTestRule.setContent {
            hostView = LocalView.current
            sideInsetPx = with(LocalDensity.current) { 36.dp.roundToPx() }
            MixVideoTheme(themeName = AppPreferences.THEME_WHITE_BLUE, isSystemDark = false) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("land_inset_root")
                ) {
                    CurvedBottomNavigation(
                        selectedTab = NavigationTab.HOME,
                        onTabSelected = {},
                        modifier = Modifier.align(Alignment.BottomCenter)
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        val view = hostView!!
        composeTestRule.runOnUiThread {
            val insets = WindowInsetsCompat.Builder()
                .setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, sideInsetPx, 0))
                .build()
            ViewCompat.dispatchApplyWindowInsets(view, insets)
        }
        composeTestRule.waitForIdle()

        val rootBounds = composeTestRule.onNodeWithTag("land_inset_root").getUnclippedBoundsInRoot()
        val containerBounds = composeTestRule.onNodeWithTag("bottom_navigation_container").getUnclippedBoundsInRoot()
        val barBounds = composeTestRule.onNodeWithTag("bottom_navigation_bar").getUnclippedBoundsInRoot()

        assertEquals("Background must stay edge-to-edge on left in landscape", rootBounds.left.value, containerBounds.left.value, 0.5f)
        assertEquals("Background must stay edge-to-edge on right behind side nav bar", rootBounds.right.value, containerBounds.right.value, 0.5f)
        assertEquals("Tab row must stop before right side nav bar inset", rootBounds.right.value - 36f, barBounds.right.value, 1.5f)
        assertEquals("Tab row height must stay 60dp", 60f, barBounds.bottom.value - barBounds.top.value, 1.0f)
    }

    @Test
    fun `cold start pre-warms Home Audio and Me during splash for instant first-tap switching`() {
        composeTestRule.mainClock.autoAdvance = false
        composeTestRule.setContent {
            MixVideoTheme(themeName = AppPreferences.THEME_SYSTEM_DEFAULT, isSystemDark = false) {
                CompositionLocalProvider(LocalAppStrings provides EnglishStrings) {
                    MixVideoApp()
                }
            }
        }

        // Advance through initial frames inside splash window
        composeTestRule.mainClock.advanceTimeByFrame()
        composeTestRule.onNodeWithTag("splash_screen").assertIsDisplayed()
        // Advance past the 4000ms splash animation duration
        composeTestRule.mainClock.advanceTimeBy(4100L)
        composeTestRule.mainClock.autoAdvance = true
        composeTestRule.waitForIdle()

        assertEquals(0, composeTestRule.onAllNodesWithTag("splash_screen").fetchSemanticsNodes().size)

        // Immediate first tap on Audio, Me, and back to Home
        composeTestRule.onNodeWithTag(NavigationTab.AUDIO.testTag).performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Audio", useUnmergedTree = true).assertIsDisplayed()

        composeTestRule.onNodeWithTag(NavigationTab.ME.testTag).performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Me & Settings", useUnmergedTree = true).assertIsDisplayed()

        composeTestRule.onNodeWithTag(NavigationTab.HOME.testTag).performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("home_search_button").assertIsDisplayed()

        // Rapid alternating taps stay responsive with no crash or duplicate bars
        composeTestRule.onNodeWithTag(NavigationTab.AUDIO.testTag).performClick()
        composeTestRule.onNodeWithTag(NavigationTab.ME.testTag).performClick()
        composeTestRule.onNodeWithTag(NavigationTab.HOME.testTag).performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onAllNodesWithTag("bottom_navigation_bar").assertCountEquals(1)
        composeTestRule.onNodeWithTag("home_search_button").assertIsDisplayed()
    }

    @Test
    fun `FullAudioPlayerSheet progress bar syncs position supports tap drag and semantics seeking without overlapping timestamps`() {
        val sampleAudio = AudioItem(
            id = 42L,
            uri = "content://media/external/audio/media/42",
            title = "Midnight Sky",
            artist = "Test Artist",
            album = "Test Album",
            durationMs = 180_000L, // 03:00
            sizeBytes = 5_000_000L,
            dateAdded = 1L
        )
        var positionMs by mutableLongStateOf(45_000L) // 00:45
        val seekTargets = mutableListOf<Long>()

        composeTestRule.setContent {
            MixVideoTheme(themeName = AppPreferences.THEME_WHITE_BLUE, isSystemDark = false) {
                CompositionLocalProvider(LocalAppStrings provides EnglishStrings) {
                    FullAudioPlayerSheet(
                        audio = sampleAudio,
                        isPlaying = false,
                        currentPositionMs = positionMs,
                        durationMs = sampleAudio.durationMs,
                        isShuffle = false,
                        isRepeat = false,
                        isFavorite = false,
                        onPlayPause = {},
                        onSeekTo = { target ->
                            seekTargets.add(target)
                            positionMs = target
                        },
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
        composeTestRule.waitForIdle()

        val progressNode = composeTestRule.onNodeWithTag("audio_progress_bar")
        progressNode.assertIsDisplayed()

        // Verify accurate initial playback range info and timestamp labels
        val initialInfo = progressNode.fetchSemanticsNode().config[SemanticsProperties.ProgressBarRangeInfo]
        assertEquals(45_000f, initialInfo.current, 1f)
        assertEquals(0f, initialInfo.range.start, 1f)
        assertEquals(180_000f, initialInfo.range.endInclusive, 1f)

        val currentLabelBounds = composeTestRule.onNodeWithText("00:45", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val durationLabelBounds = composeTestRule.onNodeWithText("03:00", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val progressBounds = progressNode.getUnclippedBoundsInRoot()

        assertTrue(
            "Progress bar must not overlap start timestamp (bar bottom=${progressBounds.bottom}, text top=${currentLabelBounds.top})",
            progressBounds.bottom.value <= currentLabelBounds.top.value + 0.5f
        )
        assertTrue(
            "Progress bar must not overlap duration timestamp (bar bottom=${progressBounds.bottom}, text top=${durationLabelBounds.top})",
            progressBounds.bottom.value <= durationLabelBounds.top.value + 0.5f
        )

        // Accessibility setProgress seeking updates playback position
        progressNode.performSemanticsAction(SemanticsActions.SetProgress) { it(90_000f) }
        composeTestRule.waitForIdle()
        assertEquals(90_000L, positionMs)
        composeTestRule.onNodeWithText("01:30", useUnmergedTree = true).assertIsDisplayed()

        // Drag seeking across bar calls onSeekTo proportionally
        progressNode.performTouchInput {
            swipe(
                start = Offset(width * 0.25f, centerY),
                end = Offset(width * 0.75f, centerY),
                durationMillis = 200L
            )
        }
        composeTestRule.waitForIdle()
        val lastSeek = seekTargets.last()
        assertTrue("Expected drag seek near 75% (135_000ms), got $lastSeek", lastSeek in 120_000L..150_000L)

        // Verify semantics range info stays synchronized
        val updatedInfo = progressNode.fetchSemanticsNode().config[SemanticsProperties.ProgressBarRangeInfo]
        assertEquals(lastSeek.toFloat(), updatedInfo.current, 1_000f)
    }
}
