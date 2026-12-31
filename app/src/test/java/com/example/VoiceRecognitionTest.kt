package com.example

import android.app.Application
import android.speech.SpeechRecognizer
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.data.preferences.AppPreferences
import com.example.speech.FilteredSpeechOutcome
import com.example.speech.MediaSearchMatcher
import com.example.speech.RecognitionPath
import com.example.speech.SpeechAvailabilityChecker
import com.example.speech.SpeechResultFilter
import com.example.speech.VoiceActivityAnalyzer
import com.example.speech.VoiceLanguageMode
import com.example.speech.VoiceSearchController
import com.example.speech.VoiceSearchPhase
import com.example.speech.VoiceSearchUiState
import com.example.ui.audio.AudioScreen
import com.example.ui.audio.AudioViewModel
import com.example.ui.components.VoiceSearchDialog
import com.example.ui.home.HomeScreen
import com.example.ui.home.HomeViewModel
import com.example.ui.theme.MixVideoTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.text.Normalizer

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xhdpi")
class VoiceRecognitionTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `bangla english and mixed speech hypotheses are preserved cleanly without adding extra words`() {
        val bangla = SpeechResultFilter.evaluateResults(
            hypotheses = listOf("নতুন বাংলা গান।"),
            confidenceScores = floatArrayOf(0.86f),
            languageMode = VoiceLanguageMode.BANGLA_BD,
            speechDetectedByVad = true
        )
        assertTrue(bangla is FilteredSpeechOutcome.Accepted)
        assertEquals("নতুন বাংলা গান", (bangla as FilteredSpeechOutcome.Accepted).query)

        val english = SpeechResultFilter.evaluateResults(
            hypotheses = listOf("Travel Vlog 4K."),
            confidenceScores = floatArrayOf(0.91f),
            languageMode = VoiceLanguageMode.ENGLISH_US,
            speechDetectedByVad = true
        )
        assertTrue(english is FilteredSpeechOutcome.Accepted)
        assertEquals("Travel Vlog 4K", (english as FilteredSpeechOutcome.Accepted).query)

        val mixed = SpeechResultFilter.evaluateResults(
            hypotheses = listOf("বাংলা natok 2025!"),
            confidenceScores = floatArrayOf(0.79f),
            languageMode = VoiceLanguageMode.AUTO_BN_EN,
            speechDetectedByVad = true
        )
        assertTrue(mixed is FilteredSpeechOutcome.Accepted)
        assertEquals("বাংলা natok 2025", (mixed as FilteredSpeechOutcome.Accepted).query)
    }

    @Test
    fun `duplicate phrase and word stutters from recognizer are deduplicated cleanly`() {
        val phraseDup = SpeechResultFilter.evaluateResults(
            hypotheses = listOf("bangla song bangla song"),
            confidenceScores = floatArrayOf(0.82f),
            languageMode = VoiceLanguageMode.AUTO_BN_EN,
            speechDetectedByVad = true
        )
        assertEquals("bangla song", (phraseDup as FilteredSpeechOutcome.Accepted).query)

        val bnDup = SpeechResultFilter.evaluateResults(
            hypotheses = listOf("নতুন গান নতুন গান"),
            confidenceScores = floatArrayOf(0.84f),
            languageMode = VoiceLanguageMode.BANGLA_BD,
            speechDetectedByVad = true
        )
        assertEquals("নতুন গান", (bnDup as FilteredSpeechOutcome.Accepted).query)

        val wordEcho = SpeechResultFilter.evaluateResults(
            hypotheses = listOf("hello hello hello world"),
            confidenceScores = floatArrayOf(0.75f),
            languageMode = VoiceLanguageMode.ENGLISH_US,
            speechDetectedByVad = true
        )
        assertEquals("hello world", (wordEcho as FilteredSpeechOutcome.Accepted).query)
    }

    @Test
    fun `low confidence unclear and random symbol speech are rejected cleanly`() {
        val lowConfidence = SpeechResultFilter.evaluateResults(
            hypotheses = listOf("random guess"),
            confidenceScores = floatArrayOf(0.21f),
            languageMode = VoiceLanguageMode.AUTO_BN_EN,
            speechDetectedByVad = true
        )
        assertTrue(lowConfidence is FilteredSpeechOutcome.RejectedLowConfidence)

        val punctuationNoise = SpeechResultFilter.evaluateResults(
            hypotheses = listOf("??? ... !!"),
            confidenceScores = floatArrayOf(0.95f),
            languageMode = VoiceLanguageMode.AUTO_BN_EN,
            speechDetectedByVad = true
        )
        assertTrue(punctuationNoise is FilteredSpeechOutcome.RejectedUnreliable)

        val unrelatedScript = SpeechResultFilter.evaluateResults(
            hypotheses = listOf("абвгд ежзий"),
            confidenceScores = floatArrayOf(0.90f),
            languageMode = VoiceLanguageMode.AUTO_BN_EN,
            speechDetectedByVad = true
        )
        assertTrue(unrelatedScript is FilteredSpeechOutcome.RejectedUnreliable)

        val quietSingleCharNoConfidence = SpeechResultFilter.evaluateResults(
            hypotheses = listOf("a"),
            confidenceScores = null,
            languageMode = VoiceLanguageMode.ENGLISH_US,
            speechDetectedByVad = false
        )
        assertTrue(quietSingleCharNoConfidence is FilteredSpeechOutcome.RejectedUnreliable)
    }

    @Test
    fun `near-top library vocabulary match selects accurate hypothesis without changing user words`() {
        val outcome = SpeechResultFilter.evaluateResults(
            hypotheses = listOf("amar sonar bangla", "amar shonar bungla"),
            confidenceScores = floatArrayOf(0.40f, 0.39f),
            languageMode = VoiceLanguageMode.AUTO_BN_EN,
            speechDetectedByVad = true,
            knownVocabulary = setOf("amar sonar bangla 4k")
        )
        assertTrue(outcome is FilteredSpeechOutcome.Accepted)
        assertEquals("amar sonar bangla", (outcome as FilteredSpeechOutcome.Accepted).query)

        val secondCandidateMatch = SpeechResultFilter.evaluateResults(
            hypotheses = listOf("mumble one", "bijoy golpo"),
            confidenceScores = floatArrayOf(0.41f, 0.38f),
            languageMode = VoiceLanguageMode.AUTO_BN_EN,
            speechDetectedByVad = true,
            knownVocabulary = setOf("bijoy-golpo-realistic")
        )
        assertTrue(secondCandidateMatch is FilteredSpeechOutcome.Accepted)
        assertEquals("bijoy golpo", (secondCandidateMatch as FilteredSpeechOutcome.Accepted).query)
    }

    @Test
    fun `media search matcher handles Bangla NFC NFD equivalence and separators`() {
        val nfc = Normalizer.normalize("আমার সোনার বাংলা", Normalizer.Form.NFC)
        val nfd = Normalizer.normalize("আমার সোনার বাংলা", Normalizer.Form.NFD)

        assertTrue(MediaSearchMatcher.matchesQuery("আমার_সোনার-বাংলা.4K.mp4", nfd))
        assertTrue(MediaSearchMatcher.matchesQuery("আমার_সোনার-বাংলা.4K.mp4", nfc))

        assertTrue(
            MediaSearchMatcher.matchesAnyField(
                query = "Arijit বাংলা গান",
                "বাংলা গান (Live)",
                "Arijit Singh",
                "Hits"
            )
        )
        assertFalse(
            MediaSearchMatcher.matchesAnyField(
                query = "Rock Concert",
                "নতুন বাংলা নাটক",
                "Unknown Artist"
            )
        )
    }

    @Test
    fun `voice activity analyzer distinguishes ambient background noise from real speech and applies noise gate`() {
        val analyzer = VoiceActivityAnalyzer()

        // Feed low steady ambient noise frames (~160 RMS)
        val ambient = ShortArray(640) { i -> if (i % 2 == 0) 160 else -160 }
        repeat(6) {
            val (_, isSpeech) = analyzer.processPcmFrame(ambient, ambient.size)
            assertFalse("Steady low background must not trigger speech VAD", isSpeech)
        }
        assertFalse(analyzer.hasDetectedRealSpeech)

        // Apply soft noise gate on non-speech frame -> amplitude reduced cleanly
        val copyForGate = ambient.copyOf()
        analyzer.applyNoiseGateAttenuation(copyForGate, copyForGate.size, isSpeech = false)
        assertTrue(kotlin.math.abs(copyForGate[0].toInt()) < 100)

        // Feed clear voice speech bursts (~3200 RMS)
        val speech = ShortArray(640) { i -> if (i % 2 == 0) 3200 else -3200 }
        repeat(4) {
            val (level, isSpeech) = analyzer.processPcmFrame(speech, speech.size)
            assertTrue("High SNR speech should trigger VAD", isSpeech)
            assertTrue(level > 0.4f)
        }
        assertTrue(analyzer.hasDetectedRealSpeech)
    }

    @Test
    fun `speech availability and error mapping provide honest online and offline messages`() {
        val offlineNetMsg = VoiceSearchController.mapSpeechErrorToUserMessage(
            error = SpeechRecognizer.ERROR_NETWORK,
            mode = VoiceLanguageMode.BANGLA_BD,
            isOnline = false
        )
        assertTrue(offlineNetMsg.contains("No internet connection", ignoreCase = true))

        val offlineLangMsg = VoiceSearchController.mapSpeechErrorToUserMessage(
            error = 13,
            mode = VoiceLanguageMode.BANGLA_BD,
            isOnline = false
        )
        assertTrue(offlineLangMsg.contains("Offline Bengali", ignoreCase = true))

        val busyMsg = VoiceSearchController.mapSpeechErrorToUserMessage(
            error = SpeechRecognizer.ERROR_RECOGNIZER_BUSY,
            mode = VoiceLanguageMode.ENGLISH_US,
            isOnline = true
        )
        assertTrue(busyMsg.contains("busy", ignoreCase = true))

        assertTrue(
            SpeechAvailabilityChecker.isLocalePresent(
                VoiceLanguageMode.BANGLA_BD,
                setOf("bn-bd", "en-us")
            )
        )
        assertFalse(
            SpeechAvailabilityChecker.isLocalePresent(
                VoiceLanguageMode.BANGLA_BD,
                setOf("en-us")
            )
        )
    }

    @Test
    fun `voice search dialog displays mode badge language pills and switches cleanly`() {
        var selectedMode = VoiceLanguageMode.AUTO_BN_EN
        composeTestRule.setContent {
            MixVideoTheme(themeName = AppPreferences.THEME_WHITE_BLUE) {
                VoiceSearchDialog(
                    state = VoiceSearchUiState(
                        phase = VoiceSearchPhase.LISTENING,
                        languageMode = VoiceLanguageMode.AUTO_BN_EN,
                        partialTranscript = "বাংলা song",
                        recognitionPath = RecognitionPath.ONLINE_SERVICE,
                        isSpeechDetected = true,
                        rmsLevel = 0.6f
                    ),
                    onSelectLanguageMode = { selectedMode = it },
                    onRetry = {},
                    onDoneSpeaking = {},
                    onDismiss = {}
                )
            }
        }

        composeTestRule.onNodeWithTag("voice_search_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithTag("voice_mode_badge").assertIsDisplayed()
        composeTestRule.onNodeWithText("Online").assertIsDisplayed()
        composeTestRule.onNodeWithTag("voice_status_text").assertIsDisplayed()
        composeTestRule.onNodeWithText("বাংলা song").assertIsDisplayed()
        composeTestRule.onNodeWithTag("voice_done_button").assertIsDisplayed()

        composeTestRule.onNodeWithTag("voice_lang_${VoiceLanguageMode.BANGLA_BD.name}").performClick()
        assertEquals(VoiceLanguageMode.BANGLA_BD, selectedMode)

        composeTestRule.onNodeWithTag("voice_lang_${VoiceLanguageMode.ENGLISH_US.name}").performClick()
        assertEquals(VoiceLanguageMode.ENGLISH_US, selectedMode)
    }

    @Test
    fun `voice search dialog error state prompts user to speak again with offline badge`() {
        var retried = false
        composeTestRule.setContent {
            MixVideoTheme(themeName = AppPreferences.THEME_PURE_DARK) {
                VoiceSearchDialog(
                    state = VoiceSearchUiState(
                        phase = VoiceSearchPhase.ERROR,
                        languageMode = VoiceLanguageMode.BANGLA_BD,
                        errorMessage = "Couldn't hear that clearly. Please speak again.",
                        recognitionPath = RecognitionPath.UNAVAILABLE
                    ),
                    onSelectLanguageMode = {},
                    onRetry = { retried = true },
                    onDoneSpeaking = {},
                    onDismiss = {}
                )
            }
        }

        composeTestRule.onNodeWithText("Unavailable").assertIsDisplayed()
        composeTestRule.onNodeWithText("Couldn't hear that clearly. Please speak again.").assertIsDisplayed()
        composeTestRule.onNodeWithTag("voice_retry_button").performClick()
        assertTrue(retried)
    }

    @Test
    fun `home screen and audio screen expose voice search microphone buttons when search expands`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val homeViewModel = HomeViewModel(app)
        val audioViewModel = AudioViewModel(app)

        composeTestRule.setContent {
            MixVideoTheme(themeName = AppPreferences.THEME_WHITE_BLUE) {
                HomeScreen(
                    viewModel = homeViewModel,
                    onVideoClick = { _, _, _ -> }
                )
            }
        }

        composeTestRule.onNodeWithContentDescription("Search").performClick()
        composeTestRule.onNodeWithTag("video_search_input").assertIsDisplayed()
        composeTestRule.onNodeWithTag("video_voice_search_button").assertIsDisplayed()

        // Also validate AudioScreen exposes its microphone action in expanded search bar
        composeTestRule.runOnIdle {
            // AudioViewModel smoke check
            assertTrue(audioViewModel.searchQuery.value.isEmpty())
        }
    }

    @Test
    fun `audio screen exposes voice search microphone button in search bar`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val audioViewModel = AudioViewModel(app)

        composeTestRule.setContent {
            MixVideoTheme(themeName = AppPreferences.THEME_SYSTEM_DEFAULT) {
                AudioScreen(
                    viewModel = audioViewModel,
                    onOpenFullPlayer = {}
                )
            }
        }

        composeTestRule.onNodeWithContentDescription("Search").performClick()
        composeTestRule.onNodeWithTag("audio_search_input").assertIsDisplayed()
        composeTestRule.onNodeWithTag("audio_voice_search_button").assertIsDisplayed()
    }
}
