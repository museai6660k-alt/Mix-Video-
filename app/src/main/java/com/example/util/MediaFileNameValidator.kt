package com.example.util

import java.util.Locale

data class FileNameParts(
    val baseName: String,
    val extensionWithDot: String
)

/**
 * Validates and preserves media filenames across videos, audio tracks, and Private Folder items.
 */
object MediaFileNameValidator {
    private val INVALID_CHARS = charArrayOf('/', '\\', ':', '*', '?', '"', '<', '>', '|', '\u0000')
    private const val MAX_BASE_NAME_LENGTH = 180

    fun splitBaseAndExtension(fileName: String): FileNameParts {
        val trimmed = fileName.trim()
        val lastDot = trimmed.lastIndexOf('.')
        // Only treat suffix as extension when there is a valid non-empty stem and short alphanumeric extension
        return if (lastDot > 0 && lastDot < trimmed.length - 1) {
            val ext = trimmed.substring(lastDot + 1)
            if (ext.length in 1..8 && ext.all { it.isLetterOrDigit() }) {
                FileNameParts(
                    baseName = trimmed.substring(0, lastDot),
                    extensionWithDot = trimmed.substring(lastDot)
                )
            } else {
                FileNameParts(trimmed, "")
            }
        } else {
            FileNameParts(trimmed, "")
        }
    }

    /**
     * Returns a user-facing error message if [rawBaseName] is invalid or duplicates an existing
     * filename in the same folder; returns null when valid.
     */
    fun validateNewBaseName(
        rawBaseName: String,
        originalExtensionWithDot: String,
        existingFileNamesLower: Set<String>
    ): String? {
        val cleaned = rawBaseName.trim()
        if (cleaned.isEmpty()) {
            return "File name cannot be empty."
        }
        if (cleaned == "." || cleaned == "..") {
            return "Please enter a valid file name."
        }
        if (cleaned.any { it in INVALID_CHARS || it.code < 0x20 }) {
            return "File name cannot contain / \\ : * ? \" < > | or control characters."
        }
        if (cleaned.length > MAX_BASE_NAME_LENGTH) {
            return "File name is too long (maximum $MAX_BASE_NAME_LENGTH characters)."
        }

        val candidateFull = buildFinalFileName(cleaned, originalExtensionWithDot)
        if (candidateFull.lowercase(Locale.ROOT) in existingFileNamesLower) {
            return "A file named \"$candidateFull\" already exists in this folder."
        }
        return null
    }

    /**
     * Preserves the original file extension even if the user accidentally types the same extension
     * again at the end of [newBaseName].
     */
    fun buildFinalFileName(newBaseName: String, originalExtensionWithDot: String): String {
        val trimmed = newBaseName.trim().trimEnd('.')
        val safeBase = trimmed.ifEmpty { newBaseName.trim() }
        if (originalExtensionWithDot.isEmpty()) return safeBase
        return if (safeBase.endsWith(originalExtensionWithDot, ignoreCase = true)) {
            safeBase.dropLast(originalExtensionWithDot.length) + originalExtensionWithDot
        } else {
            safeBase + originalExtensionWithDot
        }
    }
}
