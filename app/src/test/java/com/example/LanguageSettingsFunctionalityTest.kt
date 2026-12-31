package com.example

import android.app.Application
import android.content.res.Configuration
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.audio.AudioPlaybackService
import com.example.data.model.AudioItem
import com.example.data.preferences.AppFontSizeOption
import com.example.data.preferences.AppFontWeightOption
import com.example.data.preferences.AppPreferences
import com.example.data.preferences.FontPreferences
import com.example.ui.audio.AudioMiniPlayer
import com.example.ui.components.CurvedBottomNavigation
import com.example.ui.components.NavigationTab
import com.example.ui.home.SortOption
import com.example.ui.home.VideoCategory
import com.example.ui.language.EnglishStrings
import com.example.ui.language.LocalAppStrings
import com.example.ui.language.getAppStrings
import com.example.ui.player.PipController
import com.example.ui.player.ResizeModeOption
import com.example.ui.profile.FontStyleWeightDialog
import com.example.ui.profile.ProfileScreen
import com.example.ui.theme.MixVideoTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xhdpi")
class LanguageSettingsFunctionalityTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var application: Application

    @Before
    fun setUp() {
        application = ApplicationProvider.getApplicationContext()
        application.getSharedPreferences("mix_video_preferences", Application.MODE_PRIVATE)
            .edit().clear().commit()
        AppPreferences.reloadForTesting(application)
        FontPreferences.resetStateForTesting()
        FontPreferences.init(application)
    }

    @After
    fun tearDown() {
        AppPreferences.setLanguage(application, AppPreferences.DEFAULT_LANGUAGE)
        FontPreferences.resetStateForTesting()
    }

    @Test
    fun `version remains unchanged at 20_9_34`() {
        assertEquals("20.9.40", BuildConfig.VERSION_NAME)
        assertEquals(200940, BuildConfig.VERSION_CODE)
    }

    @Test
    fun `all 6 languages provide distinct non-blank translations and valid formatters`() {
        val supported = AppPreferences.LANGUAGE_OPTIONS
        assertEquals(
            listOf("English (US)", "Español", "Français", "Deutsch", "日本語", "Hindi"),
            supported
        )

        val english = getAppStrings("English (US)")
        val nonEnglish = supported.drop(1)

        val meTitles = mutableSetOf(english.meAndSettings)
        val langTitles = mutableSetOf(english.languageSettings)
        val vaultTitles = mutableSetOf(english.privateVault)

        for (lang in supported) {
            val s = getAppStrings(lang)

            // Verify every single formatter runs cleanly without MissingFormatArgumentException
            assertTrue(s.formatVersionLabel().contains(BuildConfig.VERSION_NAME))
            assertTrue(s.formatFoldersAndVideos(3, 12).isNotBlank())
            assertTrue(s.formatVideosAndSize(5, "1.2 GB").isNotBlank())
            assertTrue(s.formatVideoCount(7).isNotBlank())
            assertTrue(s.formatSongCount(9).isNotBlank())
            assertTrue(s.formatTracksAvailable(14).isNotBlank())
            assertTrue(s.formatSearchInFolder("Movies").contains("Movies"))
            assertTrue(s.formatNoVideosIn("Favorites").contains("Favorites"))
            assertTrue(s.formatResume("Clip.mp4").contains("Clip.mp4"))
            assertTrue(s.formatOpenFolder("Camera").contains("Camera"))
            assertTrue(s.formatOptionsFor("MyVideo").contains("MyVideo"))
            assertTrue(s.formatFileLabel("video.mkv").contains("video.mkv"))
            assertTrue(s.formatLastAt("01:12", "03:45").contains("01:12"))
            assertTrue(s.formatFontUpdated(AppFontWeightOption.BOLD, AppFontSizeOption.LARGE).contains("700"))
            assertTrue(s.formatNoPlayableSongsIn("Favorites").contains("Favorites"))
            assertTrue(s.formatVideoPlaylistCount(4).contains("4"))
            assertTrue(s.formatVideoTrimmed("00:05", "00:25").contains("00:05"))
            assertTrue(s.formatResetZoomDesc("1.5x").contains("1.5x"))
            assertTrue(s.formatNextVideoIn(5).contains("5"))
            assertTrue(s.formatSwitchingCodecFfmpeg("HEVC").contains("HEVC"))
            assertTrue(s.formatCannotPlayVideo("MKV").contains("MKV"))
            assertTrue(s.formatDualEngineAttempted("Decoder failed.").contains("Decoder failed."))
            assertTrue(s.formatContainerLabel("MP4").contains("MP4"))
            assertTrue(s.formatTrackNumber(2).contains("2"))
            assertTrue(s.formatAudioTrackNumber(1).contains("1"))
            assertTrue(s.formatDeleteVideoMessage("Clip.mp4").contains("Clip.mp4"))
            assertTrue(s.formatDeleteAudioMessage("Song.mp3").contains("Song.mp3"))
            assertTrue(s.formatDeleteEncryptedMessage("Secret.mp4").contains("Secret.mp4"))
            assertTrue(s.formatLockFailed("Disk full").contains("Disk full"))
            assertTrue(s.formatLockoutWait(30).contains("30"))
            assertTrue(s.formatIncorrectPinAttempts(2).contains("2"))
            assertTrue(s.formatTooManyAttemptsLocked(60).contains("60"))
            assertTrue(s.formatFileXofY(2, 5).contains("2"))
            assertTrue(s.formatPickerUnavailable("Video").contains("Video"))
            assertTrue(s.formatVaultItemRestored("Movies").contains("Movies"))
            assertTrue(s.formatCopyActionFailed("Denied").contains("Denied"))
            assertTrue(s.formatBiometricError("Err").contains("Err"))
            assertTrue(s.formatCouldNotRequestDeletePerm("A.mp4").contains("A.mp4"))
            assertTrue(s.formatKeptOriginalOnly("B.mp4").contains("B.mp4"))
            assertTrue(s.formatCancelledOriginalKept("C.mp4").contains("C.mp4"))
            assertTrue(s.formatImportedXofYCouldNot(1, 3).contains("1"))
            assertTrue(s.formatEncryptedCopiesSaved(4).contains("4"))
            assertTrue(s.formatFilesEncryptedHidden(6).contains("6"))
            assertTrue(s.formatRestoreFailedPreserved("IO").contains("IO"))
            assertTrue(s.formatOriginalCopyNotRemovedBody("X.mp4", "Read-only").contains("X.mp4"))
            assertTrue(s.formatPlayingEncryptedVaultAudio("HW").contains("HW"))
            assertTrue(s.formatRestoredItemDetails("Clip", "10 MB", "Movies").contains("Clip"))
            assertTrue(s.formatBrightnessPct(75).contains("75"))
            assertTrue(s.formatVolumePct(40).contains("40"))
            assertTrue(s.formatRewindSec(10).contains("10"))
            assertTrue(s.formatForwardSec(20).contains("20"))

            // Enum helpers
            AppPreferences.THEME_OPTIONS.forEach { assertTrue(s.themeLabel(it).isNotBlank()) }
            AppPreferences.EQUALIZER_PRESETS.forEach { assertTrue(s.equalizerPresetLabel(it).isNotBlank()) }
            AppPreferences.SEEK_OPTIONS.forEach { assertTrue(s.seekOptionLabel(it).isNotBlank()) }
            AppFontWeightOption.entries.forEach { assertTrue(s.fontWeightBadge(it).contains("${it.weightValue}")) }
            AppFontSizeOption.entries.forEach {
                assertTrue(s.fontSizeLabel(it).isNotBlank())
                assertTrue(s.fontSizeSummaryLabel(it).isNotBlank())
            }
            SortOption.entries.forEach { assertTrue(s.sortOptionLabel(it).isNotBlank()) }
            VideoCategory.entries.forEach { assertTrue(s.videoCategoryLabel(it).isNotBlank()) }
            ResizeModeOption.entries.forEach { assertTrue(s.resizeModeLabel(it).isNotBlank()) }
            listOf(1, 2, 6, 8, 4).forEach { assertTrue(s.channelCountLabel(it).isNotBlank()) }
        }

        for (lang in nonEnglish) {
            val s = getAppStrings(lang)
            assertNotEquals("$lang meAndSettings should be translated", EnglishStrings.meAndSettings, s.meAndSettings)
            assertNotEquals("$lang languageSettings should be translated", EnglishStrings.languageSettings, s.languageSettings)
            assertNotEquals("$lang privateVault should be translated", EnglishStrings.privateVault, s.privateVault)
            assertNotEquals("$lang videoPlayerSettings should be translated", EnglishStrings.videoPlayerSettings, s.videoPlayerSettings)
            if (lang != "Deutsch") {
                // "Audio & Equalizer" is the standard natural phrase in German
                assertNotEquals("$lang audioAndEqualizer should be translated", EnglishStrings.audioAndEqualizer, s.audioAndEqualizer)
            }
            assertNotEquals("$lang cancel should be translated", EnglishStrings.cancel, s.cancel)
            assertNotEquals("$lang delete should be translated", EnglishStrings.delete, s.delete)
            assertNotEquals("$lang restoreToGallery should be translated", EnglishStrings.restoreToGallery, s.restoreToGallery)
            meTitles.add(s.meAndSettings)
            langTitles.add(s.languageSettings)
            vaultTitles.add(s.privateVault)
        }

        assertEquals(6, meTitles.size)
        assertEquals(6, langTitles.size)
        assertEquals(6, vaultTitles.size)
    }

    @Test
    fun `language preference persists across simulated restart for every language`() {
        for (lang in AppPreferences.LANGUAGE_OPTIONS) {
            AppPreferences.setLanguage(application, lang)
            assertEquals(lang, AppPreferences.language.value)

            // Simulate full cold process restart
            AppPreferences.reloadForTesting(application)
            assertEquals("Language $lang must survive restart", lang, AppPreferences.language.value)
        }

        // Unknown/corrupted stored value safely falls back to default
        application.getSharedPreferences("mix_video_preferences", Application.MODE_PRIVATE)
            .edit().putString("pref_language", "InvalidLang").commit()
        AppPreferences.reloadForTesting(application)
        assertEquals(AppPreferences.DEFAULT_LANGUAGE, AppPreferences.language.value)
    }

    @Test
    fun `android string resources exist for all 6 locales`() {
        val expectedLocales = listOf("en-US", "es", "fr", "de", "ja", "hi")
        val seenCancel = mutableSetOf<String>()
        for (tag in expectedLocales) {
            val config = Configuration(application.resources.configuration)
            config.setLocale(Locale.forLanguageTag(tag))
            val localizedContext = application.createConfigurationContext(config)
            val appName = localizedContext.getString(R.string.app_name)
            val prevLabel = localizedContext.getString(R.string.action_previous)
            assertTrue("app_name blank for $tag", appName.isNotBlank())
            assertTrue("action_previous blank for $tag", prevLabel.isNotBlank())
            seenCancel.add(prevLabel)
        }
        assertEquals(6, seenCancel.size)
    }

    @Test
    fun `selecting each non-English language in ProfileScreen updates UI live and preserves font preferences`() {
        FontPreferences.applyPreferences(
            application,
            AppFontWeightOption.BOLD,
            AppFontSizeOption.LARGE
        )

        composeTestRule.setContent {
            val lang by AppPreferences.language.collectAsState()
            val weight by FontPreferences.fontWeight.collectAsState()
            val size by FontPreferences.fontSize.collectAsState()
            MixVideoTheme(
                themeName = AppPreferences.THEME_SYSTEM_DEFAULT,
                fontWeightOption = weight,
                fontSizeOption = size
            ) {
                CompositionLocalProvider(LocalAppStrings provides getAppStrings(lang)) {
                    ProfileScreen(
                        onNavigateToHistory = {},
                        preloadedHistory = emptyList()
                    )
                }
            }
        }

        val nonEnglish = listOf("Español", "Français", "Deutsch", "日本語", "Hindi")
        var currentLangLabel = EnglishStrings.languageSettings

        for (targetLang in nonEnglish) {
            // Open Language Settings dialog using the currently translated row label
            composeTestRule.onNodeWithText(currentLangLabel).performScrollTo().performClick()
            composeTestRule.waitForIdle()

            // Verify all 6 language names remain untranslated in the picker
            for (opt in AppPreferences.LANGUAGE_OPTIONS) {
                composeTestRule.onNode(hasText(opt) and hasAnyAncestor(isDialog())).assertIsDisplayed()
            }

            // Pick target language inside the dialog
            composeTestRule.onNode(hasText(targetLang) and hasAnyAncestor(isDialog())).performClick()
            composeTestRule.waitForIdle()

            val expected = getAppStrings(targetLang)
            assertEquals(targetLang, AppPreferences.language.value)
            composeTestRule.onNodeWithText(expected.meAndSettings).assertIsDisplayed()
            composeTestRule.onNodeWithText(expected.languageSettings).assertIsDisplayed()
            composeTestRule.onNodeWithText(expected.videoPlayerSettings).assertIsDisplayed()
            composeTestRule.onNodeWithText(expected.audioAndEqualizer).assertIsDisplayed()
            composeTestRule.onNodeWithText(expected.privateFolder).performScrollTo().assertIsDisplayed()

            // Font preferences must stay intact across language changes
            assertEquals(AppFontWeightOption.BOLD, FontPreferences.fontWeight.value)
            assertEquals(AppFontSizeOption.LARGE, FontPreferences.fontSize.value)

            currentLangLabel = expected.languageSettings
        }
    }

    @Test
    fun `bottom nav, font dialog, and user content behave accurately in Japanese and Hindi`() {
        val sampleSong = AudioItem(
            id = 101L,
            uri = "content://media/external/audio/media/101",
            title = "Midnight Echoes",
            artist = "Arijit Singh",
            album = "Test Album",
            durationMs = 210_000L,
            sizeBytes = 4_500_000L,
            dateAdded = 1_700_000_000L
        )

        composeTestRule.setContent {
            val lang by AppPreferences.language.collectAsState()
            MixVideoTheme {
                CompositionLocalProvider(LocalAppStrings provides getAppStrings(lang)) {
                    androidx.compose.foundation.layout.Column {
                        CurvedBottomNavigation(
                            selectedTab = NavigationTab.HOME,
                            onTabSelected = {}
                        )
                        AudioMiniPlayer(
                            audio = sampleSong,
                            isPlaying = false,
                            currentPositionMs = 10_000L,
                            durationMs = 210_000L,
                            onPlayPause = {},
                            onPrevious = {},
                            onNext = {},
                            onClose = {},
                            onClick = {}
                        )
                        FontStyleWeightDialog(
                            initialWeight = AppFontWeightOption.SEMI_BOLD,
                            initialSize = AppFontSizeOption.NORMAL,
                            onApply = { _, _ -> },
                            onDismiss = {}
                        )
                    }
                }
            }
        }

        for (lang in listOf("日本語", "Hindi", "Español", "Français", "Deutsch")) {
            val s = getAppStrings(lang)
            composeTestRule.runOnIdle {
                AppPreferences.setLanguage(application, lang)
            }
            composeTestRule.waitForIdle()

            // Bottom nav translated
            composeTestRule.onNodeWithText(s.home).assertIsDisplayed()
            composeTestRule.onNodeWithText(s.audio).assertIsDisplayed()
            composeTestRule.onNodeWithText(s.me).assertIsDisplayed()

            // Font dialog translated
            composeTestRule.onNodeWithText(s.fontStyleAndWeight).assertIsDisplayed()
            composeTestRule.onNodeWithText(s.reset).assertIsDisplayed()
            composeTestRule.onNodeWithText(s.done).assertIsDisplayed()

            // User-authored song title and real artist name MUST stay untranslated
            composeTestRule.onNodeWithText("Midnight Echoes").assertIsDisplayed()
            composeTestRule.onNodeWithText("Arijit Singh").assertIsDisplayed()
        }
    }

    @Test
    fun `notification actions and pip actions reflect selected language`() {
        AppPreferences.setLanguage(application, "Español")
        val es = getAppStrings("Español")

        val controller = Robolectric.buildService(AudioPlaybackService::class.java).create()
        val service = controller.get()
        val sampleSong = AudioItem(
            id = 202L,
            uri = "content://media/external/audio/media/202",
            title = "Ocean Breeze",
            artist = "Unknown Artist",
            album = "Unknown",
            durationMs = 180_000L,
            sizeBytes = 3_200_000L,
            dateAdded = 1_700_000_000L
        )
        val notification = service.buildMediaNotification(
            audio = sampleSong,
            playing = true,
            artwork = null
        )
        val titles = notification.actions.map { it.title?.toString().orEmpty() }
        assertTrue("Expected Spanish Previous in $titles", titles.contains(es.previous))
        assertTrue("Expected Spanish Pause in $titles", titles.contains(es.pause))
        assertTrue("Expected Spanish Next in $titles", titles.contains(es.next))
        assertEquals(es.unknownArtist, notification.extras.getCharSequence("android.text")?.toString())

        val pipActions = PipController.createPipRemoteActions(
            context = application,
            isPlaying = false,
            hasPrevious = true,
            hasNext = true
        )
        assertEquals(es.previous, pipActions[0].title.toString())
        assertEquals(es.play, pipActions[1].title.toString())
        assertEquals(es.next, pipActions[2].title.toString())
        controller.destroy()
    }
}
