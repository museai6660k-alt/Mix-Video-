package com.example.ui.player

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.example.data.model.VideoItem
import com.example.ui.components.DeleteConfirmationDialog
import com.example.ui.components.VideoInformationDialog
import com.example.ui.language.EnglishStrings
import com.example.ui.language.LocalAppStrings
import com.example.ui.theme.MixVideoTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w915dp-h412dp-land-xxhdpi")
class PlayerGlassDialogsTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    private val sampleVideo = VideoItem(
        id = 1L,
        uri = "content://media/external/video/media/1",
        title = "Sample Episode 720p",
        displayName = "sample_episode.mp4",
        durationMs = 125_000L,
        sizeBytes = 42_000_000L,
        dateAdded = 1_700_000_000L,
        width = 1280,
        height = 720,
        path = "/storage/emulated/0/Movies/sample_episode.mp4",
        bucketName = "Movies"
    )

    @Test
    fun `delete dialog in landscape glass mode sits on right side keeping video area open`() {
        var confirmed = false
        var dismissed = false

        composeTestRule.setContent {
            MixVideoTheme(themeName = "White Blue", isSystemDark = false) {
                CompositionLocalProvider(LocalAppStrings provides EnglishStrings) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        DeleteConfirmationDialog(
                            title = "Delete Video?",
                            message = "Are you sure you want to permanently delete this video?",
                            onConfirm = { confirmed = true },
                            onDismiss = { dismissed = true },
                            playerGlassStyle = true
                        )
                    }
                }
            }
        }
        composeTestRule.waitForIdle()

        val cardBounds = composeTestRule.onNodeWithTag("player_delete_dialog_card").getUnclippedBoundsInRoot()
        val width = cardBounds.right - cardBounds.left
        assertTrue("Delete card should sit on the right half in landscape: left=${cardBounds.left}", cardBounds.left.value >= 400f)
        assertTrue("Delete card should not stretch across the screen: width=$width", width.value <= 400f)

        composeTestRule.onNodeWithTag("cancel_delete_button").assertIsDisplayed().performClick()
        assertTrue(dismissed)

        composeTestRule.onNodeWithTag("confirm_delete_button").assertIsDisplayed().performClick()
        assertTrue(confirmed)
    }

    @Test
    @Config(sdk = [36], qualifiers = "w412dp-h915dp-port-xxhdpi")
    fun `delete dialog in portrait glass mode remains centered`() {
        composeTestRule.setContent {
            MixVideoTheme(themeName = "White Blue", isSystemDark = false) {
                CompositionLocalProvider(LocalAppStrings provides EnglishStrings) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        DeleteConfirmationDialog(
                            title = "Delete Video?",
                            message = "Permanent delete confirmation.",
                            onConfirm = {},
                            onDismiss = {},
                            playerGlassStyle = true
                        )
                    }
                }
            }
        }
        composeTestRule.waitForIdle()

        val cardBounds = composeTestRule.onNodeWithTag("player_delete_dialog_card").getUnclippedBoundsInRoot()
        val centerX = (cardBounds.left.value + cardBounds.right.value) / 2f
        val centerY = (cardBounds.top.value + cardBounds.bottom.value) / 2f
        assertEquals(206f, centerX, 24f)
        assertEquals(457.5f, centerY, 40f)
    }

    @Test
    fun `info dialog in landscape glass mode sits on right side with metadata and close action`() {
        var dismissed = false

        composeTestRule.setContent {
            MixVideoTheme(themeName = "White Blue", isSystemDark = false) {
                CompositionLocalProvider(LocalAppStrings provides EnglishStrings) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        VideoInformationDialog(
                            video = sampleVideo,
                            activeDecoderLabel = "Media3 • Hardware Decoder",
                            onDismiss = { dismissed = true },
                            playerGlassStyle = true
                        )
                    }
                }
            }
        }
        composeTestRule.waitForIdle()

        val cardBounds = composeTestRule.onNodeWithTag("video_info_dialog_container").getUnclippedBoundsInRoot()
        val width = cardBounds.right - cardBounds.left
        assertTrue("Info card should sit on the right half in landscape: left=${cardBounds.left}", cardBounds.left.value >= 400f)
        assertTrue("Info card should not stretch across the screen: width=$width", width.value <= 400f)

        composeTestRule.onNodeWithText("sample_episode.mp4").assertIsDisplayed()
        composeTestRule.onNode(
            androidx.compose.ui.test.hasText("1280x720")
        ).performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Frame rate")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithText("Bitrate")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithText("Media3 • Hardware Decoder")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithTag("video_info_close_button")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        assertTrue(dismissed)
    }
}
