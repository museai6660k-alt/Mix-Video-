package com.example.util

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.core.content.FileProvider
import com.example.data.model.AudioItem
import com.example.data.model.VideoItem
import com.example.security.PrivateVaultManager
import com.example.ui.language.AppStrings
import java.io.File
import java.util.Locale

enum class ShareResult {
    LAUNCHED,
    BLOCKED_PRIVATE_VAULT,
    INVALID_MEDIA,
    FAILED
}

/**
 * Safely launches the native Android Sharesheet for normal device media files using
 * content URIs and read-permission grants, while strictly blocking Private Vault files.
 */
object MediaShareHelper {

    fun isBlockedVaultMedia(
        context: Context,
        uriString: String,
        filePath: String? = null,
        lockedUrisOverride: Set<String>? = null
    ): Boolean {
        val trimmedUri = uriString.trim()
        if (trimmedUri.isEmpty()) return false

        val normalizedUri = trimmedUri.lowercase(Locale.US)
        val normalizedPath = filePath?.trim()?.lowercase(Locale.US).orEmpty()

        if (containsVaultMarker(normalizedUri) || containsVaultMarker(normalizedPath)) {
            return true
        }

        val vaultRoot = runCatching { File(context.filesDir, "private_vault").canonicalPath }.getOrNull()
        val vaultTempRoot = runCatching { File(context.cacheDir, "vault_temp").canonicalPath }.getOrNull()

        val candidates = buildList {
            if (!filePath.isNullOrBlank()) add(filePath)
            val parsed = runCatching { Uri.parse(trimmedUri) }.getOrNull()
            if (parsed?.scheme.equals("file", ignoreCase = true)) {
                parsed?.path?.let { add(it) }
            }
        }
        for (candidate in candidates) {
            val canonical = runCatching { File(candidate).canonicalPath }.getOrNull() ?: continue
            if (vaultRoot != null && (canonical == vaultRoot || canonical.startsWith("$vaultRoot${File.separator}"))) {
                return true
            }
            if (vaultTempRoot != null && (canonical == vaultTempRoot || canonical.startsWith("$vaultTempRoot${File.separator}"))) {
                return true
            }
        }

        val lockedUris = lockedUrisOverride ?: runCatching { PrivateVaultManager(context).getLockedUris() }.getOrDefault(emptySet())
        if (lockedUris.contains(trimmedUri)) {
            return true
        }

        return false
    }

    private fun containsVaultMarker(value: String): Boolean {
        if (value.isEmpty()) return false
        return value.contains("/private_vault") ||
            value.contains("/vault_temp") ||
            value.endsWith(".mvlt") ||
            value.endsWith(".mvlt2")
    }

    fun resolveShareUri(
        context: Context,
        uriString: String,
        filePath: String? = null
    ): Uri? {
        val trimmed = uriString.trim()
        if (trimmed.isEmpty()) return null

        val parsed = runCatching { Uri.parse(trimmed) }.getOrNull() ?: return null
        return when (parsed.scheme?.lowercase(Locale.US)) {
            "content" -> parsed
            "file" -> {
                val path = parsed.path ?: filePath ?: return null
                val file = File(path)
                if (!file.exists() || !file.isFile) return null
                runCatching {
                    FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                }.getOrNull()
            }
            null -> {
                val path = filePath?.takeIf { it.isNotBlank() } ?: trimmed
                val file = File(path)
                if (!file.exists() || !file.isFile) return null
                runCatching {
                    FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                }.getOrNull()
            }
            else -> null
        }
    }

    fun resolveMimeType(
        context: Context,
        uri: Uri,
        defaultMimeType: String,
        displayName: String? = null
    ): String {
        if (uri.scheme.equals("content", ignoreCase = true)) {
            val fromResolver = runCatching { context.contentResolver.getType(uri) }.getOrNull()
            if (!fromResolver.isNullOrBlank() && fromResolver.contains('/')) {
                return fromResolver
            }
        }

        val nameHint = displayName?.takeIf { it.isNotBlank() } ?: uri.lastPathSegment.orEmpty()
        val ext = nameHint.substringAfterLast('.', "").lowercase(Locale.US)
        if (ext.isNotEmpty()) {
            val mapped = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
            if (!mapped.isNullOrBlank()) {
                return mapped
            }
        }
        return defaultMimeType
    }

    fun buildShareChooserIntent(
        context: Context,
        uriString: String,
        defaultMimeType: String,
        chooserTitle: String,
        displayName: String? = null,
        filePath: String? = null,
        lockedUrisOverride: Set<String>? = null
    ): Pair<ShareResult, Intent?> {
        if (isBlockedVaultMedia(context, uriString, filePath, lockedUrisOverride)) {
            return ShareResult.BLOCKED_PRIVATE_VAULT to null
        }

        val shareUri = resolveShareUri(context, uriString, filePath)
            ?: return ShareResult.INVALID_MEDIA to null

        val mimeType = resolveMimeType(context, shareUri, defaultMimeType, displayName)
        val label = displayName?.takeIf { it.isNotBlank() } ?: "Media"

        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, shareUri)
            clipData = ClipData.newRawUri(label, shareUri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }

        val chooser = Intent.createChooser(sendIntent, chooserTitle).apply {
            clipData = ClipData.newRawUri(label, shareUri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (context !is Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        return ShareResult.LAUNCHED to chooser
    }

    fun shareVideo(
        context: Context,
        video: VideoItem,
        strings: AppStrings
    ): ShareResult {
        return launchShare(
            context = context,
            uriString = video.uri,
            defaultMimeType = "video/*",
            displayName = video.displayName.ifBlank { video.title },
            filePath = video.path.takeIf { it.isNotBlank() },
            strings = strings
        )
    }

    fun shareAudio(
        context: Context,
        audio: AudioItem,
        strings: AppStrings
    ): ShareResult {
        return launchShare(
            context = context,
            uriString = audio.uri,
            defaultMimeType = "audio/*",
            displayName = audio.title,
            filePath = null,
            strings = strings
        )
    }

    fun buildMultiShareChooserIntent(
        context: Context,
        entries: List<Triple<String, String?, String?>>, // (uriString, filePath, displayName)
        defaultMimeType: String,
        chooserTitle: String,
        lockedUrisOverride: Set<String>? = null
    ): Pair<ShareResult, Intent?> {
        if (entries.isEmpty()) return ShareResult.INVALID_MEDIA to null
        if (entries.size == 1) {
            val (uriStr, path, name) = entries.first()
            return buildShareChooserIntent(
                context = context,
                uriString = uriStr,
                defaultMimeType = defaultMimeType,
                chooserTitle = chooserTitle,
                displayName = name,
                filePath = path,
                lockedUrisOverride = lockedUrisOverride
            )
        }

        val shareUris = ArrayList<Uri>(entries.size)
        val mimeTypes = HashSet<String>()
        var clipData: ClipData? = null
        val lockedUris = lockedUrisOverride
            ?: runCatching { PrivateVaultManager(context).getLockedUris() }.getOrDefault(emptySet())

        for ((uriStr, path, name) in entries) {
            if (isBlockedVaultMedia(context, uriStr, path, lockedUris)) {
                return ShareResult.BLOCKED_PRIVATE_VAULT to null
            }
            val resolved = resolveShareUri(context, uriStr, path) ?: continue
            shareUris.add(resolved)
            mimeTypes.add(resolveMimeType(context, resolved, defaultMimeType, name))
            val label = name?.takeIf { it.isNotBlank() } ?: "Media"
            if (clipData == null) {
                clipData = ClipData.newRawUri(label, resolved)
            } else {
                clipData.addItem(ClipData.Item(resolved))
            }
        }

        if (shareUris.isEmpty()) return ShareResult.INVALID_MEDIA to null

        val commonMime = when {
            mimeTypes.size == 1 -> mimeTypes.first()
            mimeTypes.all { it.startsWith("video/") } -> "video/*"
            mimeTypes.all { it.startsWith("audio/") } -> "audio/*"
            else -> "*/*"
        }

        val sendIntent = if (shareUris.size == 1) {
            Intent(Intent.ACTION_SEND).apply {
                type = commonMime
                putExtra(Intent.EXTRA_STREAM, shareUris.first())
                this.clipData = clipData
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                type = commonMime
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, shareUris)
                this.clipData = clipData
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }

        val chooser = Intent.createChooser(sendIntent, chooserTitle).apply {
            this.clipData = clipData
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (context !is Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        return ShareResult.LAUNCHED to chooser
    }

    fun shareVideos(
        context: Context,
        videos: List<VideoItem>,
        strings: AppStrings
    ): ShareResult {
        val entries = videos.map {
            Triple(it.uri, it.path.takeIf { p -> p.isNotBlank() }, it.displayName.ifBlank { it.title })
        }
        return launchMultiShare(context, entries, "video/*", strings)
    }

    fun shareAudios(
        context: Context,
        audios: List<AudioItem>,
        strings: AppStrings
    ): ShareResult {
        val entries = audios.map { Triple(it.uri, null, it.title) }
        return launchMultiShare(context, entries, "audio/*", strings)
    }

    private fun launchMultiShare(
        context: Context,
        entries: List<Triple<String, String?, String?>>,
        defaultMimeType: String,
        strings: AppStrings
    ): ShareResult {
        val (status, chooser) = buildMultiShareChooserIntent(
            context = context,
            entries = entries,
            defaultMimeType = defaultMimeType,
            chooserTitle = strings.shareVia
        )
        return handleChooserLaunch(context, status, chooser, strings)
    }

    private fun launchShare(
        context: Context,
        uriString: String,
        defaultMimeType: String,
        displayName: String?,
        filePath: String?,
        strings: AppStrings
    ): ShareResult {
        val (status, chooser) = buildShareChooserIntent(
            context = context,
            uriString = uriString,
            defaultMimeType = defaultMimeType,
            chooserTitle = strings.shareVia,
            displayName = displayName,
            filePath = filePath
        )
        return handleChooserLaunch(context, status, chooser, strings)
    }

    private fun handleChooserLaunch(
        context: Context,
        status: ShareResult,
        chooser: Intent?,
        strings: AppStrings
    ): ShareResult {
        when (status) {
            ShareResult.BLOCKED_PRIVATE_VAULT -> {
                Toast.makeText(context, strings.cannotSharePrivateFile, Toast.LENGTH_LONG).show()
                return ShareResult.BLOCKED_PRIVATE_VAULT
            }
            ShareResult.INVALID_MEDIA, ShareResult.FAILED -> {
                Toast.makeText(context, strings.unableToShareFile, Toast.LENGTH_SHORT).show()
                return ShareResult.INVALID_MEDIA
            }
            ShareResult.LAUNCHED -> Unit
        }

        val intent = chooser ?: return ShareResult.INVALID_MEDIA
        return try {
            context.startActivity(intent)
            ShareResult.LAUNCHED
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(context, strings.unableToShareFile, Toast.LENGTH_SHORT).show()
            ShareResult.FAILED
        } catch (_: SecurityException) {
            Toast.makeText(context, strings.unableToShareFile, Toast.LENGTH_SHORT).show()
            ShareResult.FAILED
        } catch (_: IllegalArgumentException) {
            Toast.makeText(context, strings.unableToShareFile, Toast.LENGTH_SHORT).show()
            ShareResult.FAILED
        }
    }
}
