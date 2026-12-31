package com.example

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import com.example.data.model.AudioItem
import com.example.data.model.VideoItem
import com.example.ui.audio.AudioInformationDialog
import com.example.ui.components.VideoInformationDialog
import com.example.ui.language.EnglishStrings
import com.example.ui.language.LocalAppStrings
import com.example.ui.theme.MixVideoTheme
import com.example.data.preferences.AppPreferences
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class InformationMenuAndMetadataTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun `VideoInformationDialog shows Not available instead of invented defaults`() {
        val sparseVideo = VideoItem(
            id = 99L,
            uri = "content://media/external/video/media/99",
            title = "ClipWithoutExt",
            displayName = "ClipWithoutExt",
            durationMs = 0L,
            sizeBytes = 0L,
            width = 0,
            height = 0,
            dateAdded = 0L,
            path = "",
            bucketName = ""
        )

        composeRule.setContent {
            MixVideoTheme(themeName = AppPreferences.THEME_WHITE_BLUE, isSystemDark = false) {
                CompositionLocalProvider(LocalAppStrings provides EnglishStrings) {
                    VideoInformationDialog(
                        video = sparseVideo,
                        onDismiss = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("File name", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("ClipWithoutExt", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onAllNodesWithText("Not available", useUnmergedTree = true)
            .fetchSemanticsNodes().size.let { count ->
                assertTrue("Expected multiple 'Not available' fields, got $count", count >= 7)
            }
        composeRule.onAllNodesWithText("0.00MB", useUnmergedTree = true).assertCountEquals(0)
        composeRule.onAllNodesWithText("00:00", useUnmergedTree = true).assertCountEquals(0)
        composeRule.onAllNodesWithText("video/mp4", useUnmergedTree = true).assertCountEquals(0)
        composeRule.onAllNodesWithText("HD", useUnmergedTree = true).assertCountEquals(0)
        composeRule.onAllNodesWithText("Unknown", useUnmergedTree = true).assertCountEquals(0)
        composeRule.onAllNodesWithTag("video_info_more_toggle", useUnmergedTree = true).assertCountEquals(0)
    }

    @Test
    fun `AudioInformationDialog shows Not available instead of invented defaults`() {
        val sparseAudio = AudioItem(
            id = 88L,
            uri = "content://media/external/audio/media/88",
            title = "TrackWithoutExt",
            displayName = "TrackWithoutExt",
            artist = "Unknown Artist",
            album = "<unknown>",
            durationMs = 0L,
            sizeBytes = 0L,
            dateAdded = 0L
        )

        composeRule.setContent {
            MixVideoTheme(themeName = AppPreferences.THEME_WHITE_BLUE, isSystemDark = false) {
                CompositionLocalProvider(LocalAppStrings provides EnglishStrings) {
                    AudioInformationDialog(
                        audio = sparseAudio,
                        onDismiss = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("File name", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("TrackWithoutExt", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onAllNodesWithText("Not available", useUnmergedTree = true)
            .fetchSemanticsNodes().size.let { count ->
                assertTrue("Expected multiple 'Not available' fields, got $count", count >= 7)
            }
        composeRule.onAllNodesWithText("0.00MB", useUnmergedTree = true).assertCountEquals(0)
        composeRule.onAllNodesWithText("00:00", useUnmergedTree = true).assertCountEquals(0)
        composeRule.onAllNodesWithText("audio/*", useUnmergedTree = true).assertCountEquals(0)
        composeRule.onAllNodesWithText("Unknown", useUnmergedTree = true).assertCountEquals(0)
        composeRule.onAllNodesWithText("Unknown Artist", useUnmergedTree = true).assertCountEquals(0)
    }
}
