package com.example

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Looper
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.AudioItem
import com.example.data.model.VideoItem
import com.example.data.preferences.AppPreferences
import com.example.data.repository.AutoMediaScanner
import com.example.data.repository.MediaRepository
import com.example.security.PrivateVaultManager
import com.example.ui.audio.AudioInformationDialog
import com.example.ui.audio.AudioScreen
import com.example.ui.audio.AudioViewModel
import com.example.ui.components.VideoListCard
import com.example.ui.language.EnglishStrings
import com.example.ui.language.LocalAppStrings
import com.example.ui.language.getAppStrings
import com.example.ui.theme.MixVideoTheme
import com.example.util.MediaShareHelper
import com.example.util.ShareResult
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w360dp-h640dp-xhdpi")
class UnifiedMenuAndShareTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var application: Application

    private val sampleVideo = VideoItem(
        id = 701L,
        uri = "content://media/external/video/media/701",
        title = "Sample_Share_Video.mp4",
        displayName = "Sample_Share_Video.mp4",
        durationMs = 95_000L,
        sizeBytes = 12_500_000L,
        width = 1920,
        height = 1080,
        dateAdded = 1_700_000_000L,
        path = "/storage/emulated/0/DCIM/Camera/Sample_Share_Video.mp4",
        bucketId = "cam",
        bucketName = "Camera"
    )

    private val sampleAudio = AudioItem(
        id = 801L,
        uri = "content://media/external/audio/media/801",
        title = "Midnight_Echo.mp3",
        artist = "Test Artist",
        album = "Night Lights",
        durationMs = 215_000L,
        sizeBytes = 6_400_000L,
        dateAdded = 1_700_000_000L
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
        AutoMediaScanner.stop()
        AutoMediaScanner.publishAudios(emptyList())
        MediaRepository.invalidateCache()
    }

    @Suppress("DEPRECATION")
    private fun extractParcelableIntent(chooser: Intent): Intent? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            chooser.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
        } else {
            chooser.getParcelableExtra(Intent.EXTRA_INTENT)
        }
    }

    @Suppress("DEPRECATION")
    private fun extractStreamUri(intent: Intent): Uri? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        } else {
            intent.getParcelableExtra(Intent.EXTRA_STREAM)
        }
    }

    @Test
    fun `video three-dot menu shows all 5 options in order and triggers favorite info delete and share`() {
        var isFav by mutableStateOf(false)
        var deleteCalled = false

        composeTestRule.setContent {
            MixVideoTheme(themeName = AppPreferences.THEME_MIDNIGHT_NAVY, isSystemDark = true) {
                CompositionLocalProvider(LocalAppStrings provides EnglishStrings) {
                    VideoListCard(
                        video = sampleVideo,
                        isFavorite = isFav,
                        onClick = {},
                        onToggleFavorite = { isFav = !isFav },
                        onDelete = { deleteCalled = true }
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        // Open Video 3-dot menu
        composeTestRule.onNodeWithTag("video_menu_button_${sampleVideo.id}").performClick()
        composeTestRule.waitForIdle()

        val favBounds = composeTestRule.onNodeWithTag("video_menu_favorite").assertIsDisplayed().getUnclippedBoundsInRoot()
        val vaultBounds = composeTestRule.onNodeWithTag("video_menu_vault").assertIsDisplayed().getUnclippedBoundsInRoot()
        val infoBounds = composeTestRule.onNodeWithTag("video_menu_info").assertIsDisplayed().getUnclippedBoundsInRoot()
        val shareBounds = composeTestRule.onNodeWithTag("video_menu_share").assertIsDisplayed().getUnclippedBoundsInRoot()
        val deleteBounds = composeTestRule.onNodeWithTag("video_menu_delete").assertIsDisplayed().getUnclippedBoundsInRoot()

        assertTrue(favBounds.top < vaultBounds.top)
        assertTrue(vaultBounds.top < infoBounds.top)
        assertTrue(infoBounds.top < shareBounds.top)
        assertTrue(shareBounds.top < deleteBounds.top)

        // Toggle favorite
        composeTestRule.onNodeWithTag("video_menu_favorite").performClick()
        composeTestRule.waitForIdle()
        assertTrue(isFav)

        // Re-open menu and confirm label flipped to Remove from Favorites
        composeTestRule.onNodeWithTag("video_menu_button_${sampleVideo.id}").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Remove from Favorites", useUnmergedTree = true).assertIsDisplayed()

        // Open Information dialog
        composeTestRule.onNodeWithTag("video_menu_info").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("video_info_dialog_container").assertIsDisplayed()
        composeTestRule.onNodeWithTag("video_info_close_button").performClick()
        composeTestRule.waitForIdle()

        // Trigger Delete callback
        composeTestRule.onNodeWithTag("video_menu_button_${sampleVideo.id}").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("video_menu_delete").performClick()
        composeTestRule.waitForIdle()
        assertTrue(deleteCalled)
    }

    @Test
    fun `audio three-dot menu shows all 6 options in exact order without clipping on compact screen`() {
        val audioVm = AudioViewModel(application)
        val deadline = System.currentTimeMillis() + 5_000L
        while (!audioVm.hasCompletedInitialScan.value && System.currentTimeMillis() < deadline) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(15)
        }
        AutoMediaScanner.publishAudios(listOf(sampleAudio))
        var deletedAudio: AudioItem? = null

        composeTestRule.setContent {
            MixVideoTheme(themeName = AppPreferences.THEME_WHITE_BLUE, isSystemDark = false) {
                CompositionLocalProvider(LocalAppStrings provides EnglishStrings) {
                    AudioScreen(
                        viewModel = audioVm,
                        onOpenFullPlayer = {},
                        onDeleteAudio = { deletedAudio = it },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }
        composeTestRule.waitForIdle()
        val listDeadline = System.currentTimeMillis() + 5_000L
        while (audioVm.rawAudios.value.isEmpty() && System.currentTimeMillis() < listDeadline) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(15)
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("audio_menu_button_${sampleAudio.id}").performClick()
        composeTestRule.waitForIdle()

        val playlistBounds = composeTestRule.onNodeWithTag("audio_menu_playlist").assertIsDisplayed().getUnclippedBoundsInRoot()
        val favBounds = composeTestRule.onNodeWithTag("audio_menu_favorite").assertIsDisplayed().getUnclippedBoundsInRoot()
        val vaultBounds = composeTestRule.onNodeWithTag("audio_menu_vault").assertIsDisplayed().getUnclippedBoundsInRoot()
        val infoBounds = composeTestRule.onNodeWithTag("audio_menu_info").assertIsDisplayed().getUnclippedBoundsInRoot()
        val shareBounds = composeTestRule.onNodeWithTag("audio_menu_share").assertIsDisplayed().getUnclippedBoundsInRoot()
        val deleteBounds = composeTestRule.onNodeWithTag("audio_menu_delete").assertIsDisplayed().getUnclippedBoundsInRoot()

        assertTrue(playlistBounds.top < favBounds.top)
        assertTrue(favBounds.top < vaultBounds.top)
        assertTrue(vaultBounds.top < infoBounds.top)
        assertTrue(infoBounds.top < shareBounds.top)
        assertTrue(shareBounds.top < deleteBounds.top)

        // All 6 options fit cleanly inside 360dp x 640dp screen bounds
        assertTrue("Menu extends beyond right edge", deleteBounds.right.value <= 360.5f)
        assertTrue("Menu extends beyond bottom edge", deleteBounds.bottom.value <= 640.5f)

        // Open Information dialog and verify accurate audio metadata
        composeTestRule.onNodeWithTag("audio_menu_info").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("audio_info_dialog_container").assertIsDisplayed()
        composeTestRule.onNode(hasText("Midnight_Echo.mp3") and hasAnyAncestor(isDialog()), useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNode(hasText("Test Artist") and hasAnyAncestor(isDialog()), useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNode(hasText("Night Lights") and hasAnyAncestor(isDialog()), useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNode(hasText("03:35") and hasAnyAncestor(isDialog()), useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithTag("audio_info_close_button").performClick()
        composeTestRule.waitForIdle()

        // Delete forwards selected audio to confirmation handler
        composeTestRule.onNodeWithTag("audio_menu_button_${sampleAudio.id}").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("audio_menu_delete").performClick()
        composeTestRule.waitForIdle()
        assertEquals(sampleAudio.uri, deletedAudio?.uri)
    }

    @Test
    fun `AudioInformationDialog renders accurate metadata standalone`() {
        composeTestRule.setContent {
            MixVideoTheme(themeName = AppPreferences.THEME_WHITE_BLUE, isSystemDark = false) {
                CompositionLocalProvider(LocalAppStrings provides EnglishStrings) {
                    AudioInformationDialog(
                        audio = sampleAudio,
                        onDismiss = {}
                    )
                }
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Audio Information", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("Midnight_Echo.mp3", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("Test Artist", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("Night Lights", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("03:35", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("6.10MB", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun `MediaShareHelper builds valid Android Sharesheet chooser intents with read grants for video and audio`() {
        val (videoStatus, videoChooser) = MediaShareHelper.buildShareChooserIntent(
            context = application,
            uriString = sampleVideo.uri,
            defaultMimeType = "video/*",
            chooserTitle = EnglishStrings.shareVia,
            displayName = sampleVideo.displayName,
            filePath = sampleVideo.path,
            lockedUrisOverride = emptySet()
        )
        assertEquals(ShareResult.LAUNCHED, videoStatus)
        assertNotNull(videoChooser)
        assertEquals(Intent.ACTION_CHOOSER, videoChooser!!.action)
        assertTrue((videoChooser.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION) != 0)

        val innerVideo = extractParcelableIntent(videoChooser)
        assertNotNull(innerVideo)
        assertEquals(Intent.ACTION_SEND, innerVideo!!.action)
        assertEquals("video/mp4", innerVideo.type)
        assertEquals(Uri.parse(sampleVideo.uri), extractStreamUri(innerVideo))
        assertNotNull(innerVideo.clipData)
        assertTrue((innerVideo.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION) != 0)
        assertNull("Must not share raw file path as text", innerVideo.getStringExtra(Intent.EXTRA_TEXT))

        val (audioStatus, audioChooser) = MediaShareHelper.buildShareChooserIntent(
            context = application,
            uriString = sampleAudio.uri,
            defaultMimeType = "audio/*",
            chooserTitle = EnglishStrings.shareVia,
            displayName = sampleAudio.title,
            filePath = null,
            lockedUrisOverride = emptySet()
        )
        assertEquals(ShareResult.LAUNCHED, audioStatus)
        assertNotNull(audioChooser)
        val innerAudio = extractParcelableIntent(audioChooser!!)
        assertNotNull(innerAudio)
        assertEquals(Intent.ACTION_SEND, innerAudio!!.action)
        assertEquals("audio/mpeg", innerAudio.type)
        assertEquals(Uri.parse(sampleAudio.uri), extractStreamUri(innerAudio))
        assertNotNull(innerAudio.clipData)
        assertTrue((innerAudio.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION) != 0)
    }

    @Test
    fun `MediaShareHelper strictly blocks Private Vault files locked URIs and invalid paths`() {
        val vaultFile = File(application.filesDir, "private_vault/secret_clip.mvlt2")
        val tempVaultFile = File(application.cacheDir, "vault_temp/decrypted_preview.mp4")

        val (vaultStatus, vaultChooser) = MediaShareHelper.buildShareChooserIntent(
            context = application,
            uriString = Uri.fromFile(vaultFile).toString(),
            defaultMimeType = "video/*",
            chooserTitle = "Share via",
            filePath = vaultFile.absolutePath,
            lockedUrisOverride = emptySet()
        )
        assertEquals(ShareResult.BLOCKED_PRIVATE_VAULT, vaultStatus)
        assertNull(vaultChooser)

        val (tempStatus, tempChooser) = MediaShareHelper.buildShareChooserIntent(
            context = application,
            uriString = Uri.fromFile(tempVaultFile).toString(),
            defaultMimeType = "video/*",
            chooserTitle = "Share via",
            filePath = tempVaultFile.absolutePath,
            lockedUrisOverride = emptySet()
        )
        assertEquals(ShareResult.BLOCKED_PRIVATE_VAULT, tempStatus)
        assertNull(tempChooser)

        val vaultManager = PrivateVaultManager(application)
        vaultManager.addLockedUri(sampleVideo.uri)
        try {
            val (lockedStatus, lockedChooser) = MediaShareHelper.buildShareChooserIntent(
                context = application,
                uriString = sampleVideo.uri,
                defaultMimeType = "video/*",
                chooserTitle = "Share via",
                filePath = sampleVideo.path
            )
            assertEquals(ShareResult.BLOCKED_PRIVATE_VAULT, lockedStatus)
            assertNull(lockedChooser)
        } finally {
            vaultManager.removeLockedUri(sampleVideo.uri)
        }

        val (blankStatus, blankChooser) = MediaShareHelper.buildShareChooserIntent(
            context = application,
            uriString = "",
            defaultMimeType = "video/*",
            chooserTitle = "Share via",
            lockedUrisOverride = emptySet()
        )
        assertEquals(ShareResult.INVALID_MEDIA, blankStatus)
        assertNull(blankChooser)

        val (httpStatus, httpChooser) = MediaShareHelper.buildShareChooserIntent(
            context = application,
            uriString = "https://example.com/video.mp4",
            defaultMimeType = "video/*",
            chooserTitle = "Share via",
            lockedUrisOverride = emptySet()
        )
        assertEquals(ShareResult.INVALID_MEDIA, httpStatus)
        assertNull(httpChooser)
    }

    @Test
    fun `all 6 languages provide non-empty Share and Audio Information translations`() {
        AppPreferences.LANGUAGE_OPTIONS.forEach { lang ->
            val strings = getAppStrings(lang)
            assertTrue("Missing share translation for $lang", strings.share.isNotBlank())
            assertTrue("Missing shareVia translation for $lang", strings.shareVia.isNotBlank())
            assertTrue("Missing unableToShareFile translation for $lang", strings.unableToShareFile.isNotBlank())
            assertTrue("Missing cannotSharePrivateFile translation for $lang", strings.cannotSharePrivateFile.isNotBlank())
            assertTrue("Missing audioInformation translation for $lang", strings.audioInformation.isNotBlank())
            assertTrue("Missing infoArtist translation for $lang", strings.infoArtist.isNotBlank())
            assertTrue("Missing infoAlbum translation for $lang", strings.infoAlbum.isNotBlank())
        }
    }
}
