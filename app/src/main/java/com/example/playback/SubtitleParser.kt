package com.example.playback

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import java.io.ByteArrayOutputStream
import java.nio.charset.Charset
import java.util.Locale

data class SubtitleCue(
    val startMs: Long,
    val endMs: Long,
    val text: String
)

data class SubtitleDocument(
    val displayName: String,
    val cues: List<SubtitleCue>
)

data class SubtitleTrackOption(
    val id: String,
    val label: String,
    val languageCode: String = "",
    val isExternal: Boolean = false,
    val isSelected: Boolean = false,
    val trackIndex: Int = -1,
    val groupIndex: Int = -1,
    val isOff: Boolean = false
)

data class SubtitleStyleConfig(
    val fontSizeSp: Float = 18f,
    val textColorHex: Long = 0xFFFFFFFFL,
    val bottomMarginPct: Int = 12,
    val timingOffsetMs: Long = 0L
)

object SubtitleParser {
    private val HTML_TAG_REGEX = Regex("<[^>]+>")
    private val ASS_OVERRIDE_REGEX = Regex("\\{[^}]*\\}")
    private val SRT_OR_VTT_TIMESTAMP_LINE = Regex(
        """^\s*(?:\d+:)?\d{1,2}:\d{2}[.,]\d{1,3}\s*-->\s*(?:\d+:)?\d{1,2}:\d{2}[.,]\d{1,3}.*$"""
    )
    private val MICRODVD_LINE_REGEX = Regex("""^\{(\d+)\}\{(\d+)\}(.*)$""")
    private val SUBVIEWER_TIME_LINE_REGEX = Regex(
        """^\[(\d{1,2}:\d{2}:\d{2}(?:[.,:]\d{1,3})?)\].*?(\d{1,2}:\d{2}:\d{2}(?:[.,:]\d{1,3})?)?.*$"""
    )

    fun loadFromUri(context: Context, uri: Uri): SubtitleDocument? {
        return runCatching {
            val resolver = context.contentResolver
            val displayName = resolveDisplayName(context, uri)
            val bytes = resolver.openInputStream(uri)?.use { input ->
                val buffer = ByteArrayOutputStream()
                val chunk = ByteArray(8192)
                var total = 0
                val maxBytes = 8 * 1024 * 1024
                while (true) {
                    val read = input.read(chunk)
                    if (read <= 0) break
                    total += read
                    if (total > maxBytes) break
                    buffer.write(chunk, 0, read)
                }
                buffer.toByteArray()
            } ?: return null

            val rawText = decodeBytes(bytes)
            val cues = parseText(rawText, fileName = displayName)
            SubtitleDocument(displayName = displayName, cues = cues)
        }.getOrNull()
    }

    internal fun decodeBytes(bytes: ByteArray): String {
        if (bytes.size >= 2) {
            if (bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) {
                return String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
            }
            if (bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) {
                return String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
            }
        }
        val offset = if (bytes.size >= 3 &&
            bytes[0] == 0xEF.toByte() &&
            bytes[1] == 0xBB.toByte() &&
            bytes[2] == 0xBF.toByte()
        ) 3 else 0

        val utf8 = String(bytes, offset, bytes.size - offset, Charsets.UTF_8)
        return if (utf8.contains('\uFFFD')) {
            String(bytes, offset, bytes.size - offset, Charset.forName("ISO-8859-1"))
        } else {
            utf8
        }
    }

    fun resolveDisplayName(context: Context, uri: Uri): String {
        runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) {
                        val name = cursor.getString(idx)
                        if (!name.isNullOrBlank()) return name
                    }
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/')?.ifBlank { null } ?: "subtitle.srt"
    }

    fun parseText(rawText: String, fileName: String = ""): List<SubtitleCue> {
        val cleaned = rawText
            .removePrefix("\uFEFF")
            .replace("\r\n", "\n")
            .replace('\r', '\n')
        if (cleaned.isBlank()) return emptyList()

        val ext = fileName.substringAfterLast('.', "").lowercase(Locale.US)
        val cues = when {
            ext == "ass" || ext == "ssa" || cleaned.contains("[Events]", ignoreCase = true) -> {
                parseAss(cleaned)
            }
            ext == "vtt" || cleaned.trimStart().startsWith("WEBVTT", ignoreCase = true) -> {
                parseSrtOrVtt(cleaned)
            }
            ext == "sub" -> {
                val micro = parseMicroDvd(cleaned)
                if (micro.isNotEmpty()) micro else parseSrtOrVtt(cleaned)
            }
            else -> {
                val srtVtt = parseSrtOrVtt(cleaned)
                if (srtVtt.isNotEmpty()) srtVtt else parseMicroDvd(cleaned)
            }
        }

        return cues.filter { it.text.isNotBlank() && it.endMs > it.startMs }
            .sortedBy { it.startMs }
    }

    private fun parseSrtOrVtt(text: String): List<SubtitleCue> {
        val result = mutableListOf<SubtitleCue>()
        val lines = text.split('\n')
        var i = 0
        while (i < lines.size) {
            val line = lines[i].trim()
            if (SRT_OR_VTT_TIMESTAMP_LINE.matches(line)) {
                val arrowIdx = line.indexOf("-->")
                val startPart = line.substring(0, arrowIdx).trim()
                val endPartRaw = line.substring(arrowIdx + 3).trim()
                val endPart = endPartRaw.split(Regex("\\s+")).firstOrNull().orEmpty()
                val startMs = parseTimestampMs(startPart)
                val endMs = parseTimestampMs(endPart)

                i++
                val bodyLines = mutableListOf<String>()
                while (i < lines.size && lines[i].isNotBlank()) {
                    bodyLines.add(lines[i])
                    i++
                }
                if (startMs != null && endMs != null && bodyLines.isNotEmpty()) {
                    val sanitized = sanitizeCueText(bodyLines.joinToString("\n"))
                    if (sanitized.isNotBlank()) {
                        result.add(SubtitleCue(startMs, endMs, sanitized))
                    }
                }
            } else {
                i++
            }
        }
        return result
    }

    private fun parseAss(text: String): List<SubtitleCue> {
        val result = mutableListOf<SubtitleCue>()
        var inEvents = false
        var startCol = 1
        var endCol = 2
        var textCol = 9
        var columnCount = 10

        text.lineSequence().forEach { rawLine ->
            val trimmed = rawLine.trim()
            if (trimmed.startsWith("[")) {
                inEvents = trimmed.equals("[Events]", ignoreCase = true)
                return@forEach
            }
            if (!inEvents && !trimmed.startsWith("Dialogue:", ignoreCase = true)) {
                return@forEach
            }
            if (trimmed.startsWith("Format:", ignoreCase = true)) {
                val cols = trimmed.substringAfter(':').split(',').map { it.trim().lowercase(Locale.US) }
                columnCount = cols.size.coerceAtLeast(1)
                cols.indexOf("start").takeIf { it >= 0 }?.let { startCol = it }
                cols.indexOf("end").takeIf { it >= 0 }?.let { endCol = it }
                cols.indexOf("text").takeIf { it >= 0 }?.let { textCol = it }
            } else if (trimmed.startsWith("Dialogue:", ignoreCase = true)) {
                val payload = trimmed.substringAfter(':')
                val parts = payload.split(',', limit = columnCount)
                if (parts.size > maxOf(startCol, endCol, textCol)) {
                    val startMs = parseTimestampMs(parts[startCol].trim())
                    val endMs = parseTimestampMs(parts[endCol].trim())
                    val rawBody = parts[textCol]
                        .replace("\\N", "\n")
                        .replace("\\n", "\n")
                        .replace("\\h", " ")
                    val sanitized = sanitizeCueText(rawBody)
                    if (startMs != null && endMs != null && sanitized.isNotBlank()) {
                        result.add(SubtitleCue(startMs, endMs, sanitized))
                    }
                }
            }
        }
        return result
    }

    private fun parseMicroDvd(text: String, fps: Double = 25.0): List<SubtitleCue> {
        val result = mutableListOf<SubtitleCue>()
        text.lineSequence().forEach { line ->
            val match = MICRODVD_LINE_REGEX.matchEntire(line.trim()) ?: return@forEach
            val startFrame = match.groupValues[1].toLongOrNull() ?: return@forEach
            val endFrame = match.groupValues[2].toLongOrNull() ?: return@forEach
            val body = sanitizeCueText(match.groupValues[3].replace("|", "\n"))
            val startMs = ((startFrame * 1000.0) / fps).toLong()
            val endMs = ((endFrame * 1000.0) / fps).toLong()
            if (endMs > startMs && body.isNotBlank()) {
                result.add(SubtitleCue(startMs, endMs, body))
            }
        }
        if (result.isNotEmpty()) return result

        // Fallback SubViewer [HH:MM:SS.xx] ... [HH:MM:SS.xx]
        val lines = text.split('\n')
        var idx = 0
        while (idx < lines.size) {
            val line = lines[idx].trim()
            if (line.startsWith("[") && SUBVIEWER_TIME_LINE_REGEX.matches(line)) {
                val timeMatches = Regex("""\d{1,2}:\d{2}:\d{2}(?:[.,:]\d{1,3})?""").findAll(line).toList()
                val startMs = timeMatches.getOrNull(0)?.value?.let { parseTimestampMs(it) }
                val endMs = timeMatches.getOrNull(1)?.value?.let { parseTimestampMs(it) }
                idx++
                val body = mutableListOf<String>()
                while (idx < lines.size && lines[idx].isNotBlank() && !lines[idx].trimStart().startsWith("[")) {
                    body.add(lines[idx])
                    idx++
                }
                if (startMs != null && endMs != null && body.isNotEmpty()) {
                    val sanitized = sanitizeCueText(body.joinToString("\n").replace("[br]", "\n"))
                    if (sanitized.isNotBlank()) {
                        result.add(SubtitleCue(startMs, endMs, sanitized))
                    }
                }
            } else {
                idx++
            }
        }
        return result
    }

    internal fun parseTimestampMs(raw: String): Long? {
        val normalized = raw.trim().replace(',', '.')
        val parts = normalized.split(':')
        return when (parts.size) {
            3 -> {
                val hours = parts[0].toLongOrNull() ?: return null
                val mins = parts[1].toLongOrNull() ?: return null
                val secParts = parts[2].split('.')
                val secs = secParts[0].toLongOrNull() ?: return null
                val millis = parseFractionToMillis(secParts.getOrNull(1))
                ((hours * 3600L) + (mins * 60L) + secs) * 1000L + millis
            }
            2 -> {
                val mins = parts[0].toLongOrNull() ?: return null
                val secParts = parts[1].split('.')
                val secs = secParts[0].toLongOrNull() ?: return null
                val millis = parseFractionToMillis(secParts.getOrNull(1))
                ((mins * 60L) + secs) * 1000L + millis
            }
            else -> null
        }
    }

    private fun parseFractionToMillis(fraction: String?): Long {
        if (fraction.isNullOrBlank()) return 0L
        val digits = fraction.filter { it.isDigit() }
        if (digits.isEmpty()) return 0L
        return when (digits.length) {
            1 -> digits.toLong() * 100L
            2 -> digits.toLong() * 10L
            else -> digits.take(3).toLong()
        }
    }

    private fun sanitizeCueText(input: String): String {
        return input
            .replace(ASS_OVERRIDE_REGEX, "")
            .replace(HTML_TAG_REGEX, "")
            .lines()
            .joinToString("\n") { it.trim() }
            .trim()
    }

    fun activeCueAt(cues: List<SubtitleCue>, positionMs: Long, offsetMs: Long = 0L): String? {
        if (cues.isEmpty()) return null
        val adjustedPos = positionMs - offsetMs
        if (adjustedPos < cues.first().startMs) return null

        var low = 0
        var high = cues.lastIndex
        var candidateIdx = -1
        while (low <= high) {
            val mid = (low + high) ushr 1
            val cue = cues[mid]
            if (cue.startMs <= adjustedPos) {
                candidateIdx = mid
                low = mid + 1
            } else {
                high = mid - 1
            }
        }
        if (candidateIdx < 0) return null

        val activeLines = mutableListOf<String>()
        var scan = candidateIdx
        while (scan >= 0 && cues[scan].startMs <= adjustedPos) {
            val cue = cues[scan]
            if (adjustedPos <= cue.endMs) {
                activeLines.add(0, cue.text)
            } else if (adjustedPos - cue.endMs > 12_000L) {
                break
            }
            scan--
        }
        return if (activeLines.isEmpty()) null else activeLines.joinToString("\n")
    }
}
