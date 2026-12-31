package com.example.speech

import java.text.Normalizer
import java.util.Locale

sealed class FilteredSpeechOutcome {
    data class Accepted(
        val query: String,
        val confidence: Float?,
        val alternativeQueries: List<String>
    ) : FilteredSpeechOutcome()

    data class RejectedLowConfidence(
        val reason: String,
        val confidence: Float?
    ) : FilteredSpeechOutcome()

    data class RejectedUnreliable(
        val reason: String
    ) : FilteredSpeechOutcome()
}

/**
 * Cleans, validates, deduplicates, and confidence-filters SpeechRecognizer hypotheses
 * for Bangla (bn-BD), English (en-US), and mixed Bangla-English voice queries.
 * Preserves the user's intended spoken words while stripping recognizer artifacts.
 */
object SpeechResultFilter {
    const val MIN_CONFIDENCE_THRESHOLD = 0.42f
    const val STRONG_LIBRARY_MATCH_CONFIDENCE = 0.34f
    private const val MAX_QUERY_LENGTH = 120

    fun evaluateResults(
        hypotheses: List<String>?,
        confidenceScores: FloatArray?,
        languageMode: VoiceLanguageMode,
        speechDetectedByVad: Boolean,
        knownVocabulary: Set<String> = emptySet()
    ): FilteredSpeechOutcome {
        if (hypotheses.isNullOrEmpty()) {
            return FilteredSpeechOutcome.RejectedUnreliable(
                "No speech recognized. Please speak clearly and try again."
            )
        }

        data class ScoredCandidate(
            val cleaned: String,
            val confidence: Float?,
            val matchesLibrary: Boolean
        )

        val evaluated = mutableListOf<ScoredCandidate>()
        for (i in hypotheses.indices) {
            val raw = hypotheses[i]
            val cleaned = cleanTranscriptForSearch(raw)
            if (cleaned.isEmpty()) continue
            if (!isMeaningfulText(cleaned, languageMode)) continue

            val score = if (confidenceScores != null && i < confidenceScores.size) {
                val s = confidenceScores[i]
                if (s in 0f..1f) s else null
            } else null

            val vocabHit = hasStrongVocabularyHit(cleaned, knownVocabulary)
            evaluated.add(ScoredCandidate(cleaned, score, vocabHit))
        }

        if (evaluated.isEmpty()) {
            return FilteredSpeechOutcome.RejectedUnreliable(
                "Speech was unclear. Please speak again."
            )
        }

        // Prefer a high-confidence hypothesis, or if scores are absent/tied closely,
        // prefer a hypothesis that genuinely matches an existing media title/folder without altering words.
        val top = evaluated.first()
        val selected = if (top.matchesLibrary || top.confidence == null) {
            evaluated.firstOrNull {
                it.matchesLibrary && (it.confidence == null || it.confidence >= MIN_CONFIDENCE_THRESHOLD)
            } ?: top
        } else {
            val libraryMatchNearTop = evaluated.firstOrNull { cand ->
                cand.matchesLibrary &&
                    cand.confidence != null &&
                    (top.confidence - cand.confidence) <= 0.12f &&
                    cand.confidence >= STRONG_LIBRARY_MATCH_CONFIDENCE
            }
            libraryMatchNearTop ?: top
        }

        val effectiveThreshold = if (selected.matchesLibrary) {
            STRONG_LIBRARY_MATCH_CONFIDENCE
        } else {
            MIN_CONFIDENCE_THRESHOLD
        }

        if (selected.confidence != null && selected.confidence < effectiveThreshold) {
            return FilteredSpeechOutcome.RejectedLowConfidence(
                reason = "Couldn't hear that clearly. Please speak again.",
                confidence = selected.confidence
            )
        }

        // When confidence scores are unavailable from the engine and VAD saw zero speech energy,
        // reject single-character or ultra-short noise artifacts rather than guessing.
        if (selected.confidence == null && !speechDetectedByVad && selected.cleaned.length < 3) {
            return FilteredSpeechOutcome.RejectedLowConfidence(
                reason = "Voice input was too quiet. Please speak closer to the microphone.",
                confidence = null
            )
        }

        val alternatives = evaluated
            .map { it.cleaned }
            .distinctBy { it.lowercase(Locale.ROOT) }

        return FilteredSpeechOutcome.Accepted(
            query = selected.cleaned,
            confidence = selected.confidence,
            alternativeQueries = alternatives
        )
    }

    /**
     * Cleans partial transcript for live preview without running final search.
     */
    fun cleanPartialPreview(rawPartial: String?): String {
        if (rawPartial.isNullOrBlank()) return ""
        return cleanTranscriptForSearch(rawPartial)
    }

    /**
     * Preserves original Bangla/English words while normalizing Unicode NFC,
     * removing stray STT trailing punctuation (।, ., ?, !), and collapsing recognizer
     * stutters / duplicate repeated segments (e.g., "bangla song bangla song").
     */
    fun cleanTranscriptForSearch(raw: String): String {
        val nfc = Normalizer.normalize(raw, Normalizer.Form.NFC)
        // Strip leading/trailing punctuation such as Bangla dari (।) or periods appended by STT
        val stripped = nfc
            .trim()
            .trim { ch -> ch == '।' || ch == '.' || ch == ',' || ch == '?' || ch == '!' || ch == ';' || ch == ':' }
            .replace(Regex("\\s+"), " ")
            .trim()

        if (stripped.isEmpty()) return ""

        val deduped = collapseRepeatedRecognizerSegments(stripped)
        return if (deduped.length > MAX_QUERY_LENGTH) {
            deduped.take(MAX_QUERY_LENGTH).trimEnd()
        } else {
            deduped
        }
    }

    /**
     * Removes consecutive duplicate recognizer loops like "নতুন গান নতুন গান" -> "নতুন গান"
     * and immediate triple/double STT echoes ("hello hello hello" -> "hello"),
     * while leaving genuine mixed queries intact.
     */
    internal fun collapseRepeatedRecognizerSegments(input: String): String {
        val tokens = input.split(" ").filter { it.isNotBlank() }
        if (tokens.size <= 1) return input

        // 1. Check exact repeated whole-phrase half/third (e.g. A B A B -> A B)
        for (repeats in listOf(3, 2)) {
            if (tokens.size % repeats == 0) {
                val unitLen = tokens.size / repeats
                val firstUnit = tokens.subList(0, unitLen)
                var allEqual = true
                for (r in 1 until repeats) {
                    val slice = tokens.subList(r * unitLen, (r + 1) * unitLen)
                    if (!slicesMatchIgnoreCase(firstUnit, slice)) {
                        allEqual = false
                        break
                    }
                }
                if (allEqual) {
                    return firstUnit.joinToString(" ")
                }
            }
        }

        // 2. Collapse consecutive duplicate words (STT double-emission artifact)
        val out = ArrayList<String>(tokens.size)
        for (token in tokens) {
            val prev = out.lastOrNull()
            if (prev == null || !prev.equals(token, ignoreCase = true)) {
                out.add(token)
            }
        }
        return out.joinToString(" ")
    }

    private fun slicesMatchIgnoreCase(a: List<String>, b: List<String>): Boolean {
        if (a.size != b.size) return false
        for (i in a.indices) {
            if (!a[i].equals(b[i], ignoreCase = true)) return false
        }
        return true
    }

    /**
     * Ensures recognized text contains real Bangla or Latin/digit speech characters
     * rather than random symbols, lone single letters, or corrupted script mismatches.
     */
    fun isMeaningfulText(text: String, mode: VoiceLanguageMode): Boolean {
        if (text.isBlank()) return false
        var banglaChars = 0
        var latinOrDigitChars = 0
        var otherScriptChars = 0

        for (ch in text) {
            when {
                ch.isWhitespace() -> Unit
                ch in '\u0980'..'\u09FF' -> banglaChars++
                ch in 'a'..'z' || ch in 'A'..'Z' || ch in '0'..'9' -> latinOrDigitChars++
                Character.isLetter(ch) -> otherScriptChars++
            }
        }

        val meaningfulCount = banglaChars + latinOrDigitChars
        if (meaningfulCount == 0) return false

        // Reject unrelated third scripts (e.g. Arabic/Cyrillic noise hallucination) when Bangla/English expected
        if (otherScriptChars > meaningfulCount) return false

        // Single isolated consonant/character noise (except valid digits 0-9) is too ambiguous for voice search
        val nonSpaceTotal = text.count { !it.isWhitespace() }
        if (nonSpaceTotal == 1 && text[0] !in '0'..'9') return false

        // In strict English mode, reject stray pure-symbol or non-English noise if zero Latin/digits
        if (mode == VoiceLanguageMode.ENGLISH_US && latinOrDigitChars == 0) return false

        return true
    }

    private fun hasStrongVocabularyHit(candidate: String, knownVocabulary: Set<String>): Boolean {
        if (knownVocabulary.isEmpty()) return false
        val normCandidate = MediaSearchMatcher.normalizeForMatch(candidate)
        if (normCandidate.length < 2) return false
        return knownVocabulary.any { vocab ->
            vocab.contains(normCandidate) || MediaSearchMatcher.matchesQuery(vocab, normCandidate)
        }
    }
}
