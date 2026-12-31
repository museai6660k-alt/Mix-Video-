package com.example.speech

import java.text.Normalizer
import java.util.Locale

/**
 * Normalizes Bangla (Unicode NFC) and English strings and matches natural spoken queries
 * accurately against filenames, folder names, and audio metadata (handling '_', '-', '.', etc.).
 */
object MediaSearchMatcher {
    private val SEPARATORS_REGEX = Regex("[_\\-.|/\\\\]+")
    private val MULTI_SPACE_REGEX = Regex("\\s+")

    fun normalizeForMatch(text: String): String {
        if (text.isBlank()) return ""
        val nfc = Normalizer.normalize(text, Normalizer.Form.NFC)
        return nfc
            .lowercase(Locale.ROOT)
            .replace(MULTI_SPACE_REGEX, " ")
            .trim()
    }

    fun normalizeFilenameSeparators(text: String): String {
        if (text.isBlank()) return ""
        val nfc = Normalizer.normalize(text, Normalizer.Form.NFC)
        return nfc
            .lowercase(Locale.ROOT)
            .replace(SEPARATORS_REGEX, " ")
            .replace(MULTI_SPACE_REGEX, " ")
            .trim()
    }

    fun matchesQuery(candidateText: String, query: String): Boolean {
        val normQuery = normalizeForMatch(query)
        if (normQuery.isEmpty()) return true

        val normTarget = normalizeForMatch(candidateText)
        if (normTarget.contains(normQuery)) return true

        val sepQuery = normalizeFilenameSeparators(query)
        val sepTarget = normalizeFilenameSeparators(candidateText)
        if (sepQuery.isNotEmpty() && sepTarget.contains(sepQuery)) return true

        // Multi-word / mixed Bangla-English query token match (all query tokens present in target)
        val queryTokens = sepQuery.split(" ").filter { it.isNotBlank() }
        if (queryTokens.size > 1) {
            return queryTokens.all { token -> sepTarget.contains(token) }
        }
        return false
    }

    fun matchesAnyField(query: String, vararg fields: String?): Boolean {
        val normQuery = normalizeForMatch(query)
        if (normQuery.isEmpty()) return true

        val nonBlankFields = fields.filterNotNull().filter { it.isNotBlank() }
        if (nonBlankFields.any { matchesQuery(it, query) }) return true

        // Allow multi-word mixed queries spanning artist + title (e.g. "Arijit Bangla Song")
        val sepQuery = normalizeFilenameSeparators(query)
        val queryTokens = sepQuery.split(" ").filter { it.isNotBlank() }
        if (queryTokens.size > 1) {
            val combinedFields = nonBlankFields.joinToString(" ") { normalizeFilenameSeparators(it) }
            return queryTokens.all { token -> combinedFields.contains(token) }
        }
        return false
    }
}
