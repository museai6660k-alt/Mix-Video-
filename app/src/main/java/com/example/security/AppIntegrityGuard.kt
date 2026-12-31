package com.example.security

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import com.example.BuildConfig
import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest

enum class PlayIntegrityStatus {
    /** Google Play Integrity SDK / cloud verification is not configured for this offline build. */
    NOT_CONFIGURED,
    /** Device appears to have Play Store / GMS installed for optional future Play Integrity hookup. */
    PLAY_SERVICES_PRESENT_UNVERIFIED
}

data class IntegrityReport(
    val packageNameValid: Boolean,
    val isDebuggableFlagSet: Boolean,
    val unexpectedDebuggableInRelease: Boolean,
    val signingCertSha256List: List<String>,
    val expectedCertMatched: Boolean?,
    val baseApkSha256: String?,
    val playIntegrityStatus: PlayIntegrityStatus,
    val checkedAtMs: Long
) {
    /**
     * Conservative advisory signal only: never used to falsely block legitimate users on custom
     * ROMs, test builds, or rooted devices.
     */
    val hasAdvisoryWarning: Boolean
        get() = !packageNameValid || unexpectedDebuggableInRelease || expectedCertMatched == false
}

/**
 * Lightweight, off-main-thread APK integrity and signing certificate verifier.
 *
 * Results are cached per process session to avoid repeated APK hashing overhead and are strictly
 * advisory so legitimate users are never locked out by unreliable device checks.
 */
object AppIntegrityGuard {
    private const val TAG = "AppIntegrityGuard"
    private const val PLAY_STORE_PACKAGE = "com.android.vending"
    private const val GMS_PACKAGE = "com.google.android.gms"

    @Volatile
    private var cachedReport: IntegrityReport? = null

    fun getCachedReport(): IntegrityReport? = cachedReport

    /**
     * Clears cached report (intended strictly for unit tests).
     */
    internal fun resetCacheForTesting() {
        cachedReport = null
    }

    /**
     * Runs APK signing certificate, package identity, debuggable-flag, and base APK checksum
     * inspection. Safe to call from a background thread; results are cached per session.
     *
     * @param expectedCertSha256Hex Optional lowercase/uppercase SHA-256 hex digest of an expected
     * release signing certificate. When null/blank, certificate presence is still verified without
     * rejecting local/debug builds.
     */
    fun inspect(
        context: Context,
        expectedCertSha256Hex: String? = null,
        computeApkDigest: Boolean = true,
        forceRefresh: Boolean = false
    ): IntegrityReport {
        if (!forceRefresh) {
            cachedReport?.let { return it }
        }

        val appContext = context.applicationContext
        val packageValid = appContext.packageName == BuildConfig.APPLICATION_ID
        val isDebuggable = (appContext.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
        val unexpectedDebug = !BuildConfig.DEBUG && isDebuggable

        val certDigests = readSigningCertSha256Digests(appContext)
        val normalizedExpected = expectedCertSha256Hex?.replace(":", "")?.lowercase()?.takeIf { it.isNotBlank() }
        val certMatched = if (normalizedExpected != null) {
            certDigests.any { it.equals(normalizedExpected, ignoreCase = true) }
        } else {
            null
        }

        val apkDigest = if (computeApkDigest) {
            computeFileSha256(appContext.applicationInfo.sourceDir)
        } else {
            null
        }

        val playStatus = detectPlayServicesAvailability(appContext)

        val report = IntegrityReport(
            packageNameValid = packageValid,
            isDebuggableFlagSet = isDebuggable,
            unexpectedDebuggableInRelease = unexpectedDebug,
            signingCertSha256List = certDigests,
            expectedCertMatched = certMatched,
            baseApkSha256 = apkDigest,
            playIntegrityStatus = playStatus,
            checkedAtMs = System.currentTimeMillis()
        )
        cachedReport = report

        if (report.hasAdvisoryWarning) {
            SafeLog.w(TAG, "Integrity advisory check flagged unexpected runtime metadata")
        }
        return report
    }

    /**
     * Validates an incoming ACTION_VIEW URI so external callers cannot trick Mix Video into
     * opening its own internal private storage, vault temp files, or non-media schemes.
     */
    fun isAllowedExternalMediaUri(context: Context, rawUriString: String?): Boolean {
        val trimmed = rawUriString?.trim().orEmpty()
        if (trimmed.isEmpty()) return false
        val uri = runCatching { android.net.Uri.parse(trimmed) }.getOrNull() ?: return false
        val scheme = uri.scheme?.lowercase() ?: return false

        if (scheme != "content" && scheme != "file" && scheme != "https") {
            return false
        }

        val lower = trimmed.lowercase()
        if (lower.contains("/private_vault") ||
            lower.contains("/vault_temp") ||
            lower.contains("/shared_prefs") ||
            lower.contains("/databases") ||
            lower.endsWith(".mvlt") ||
            lower.endsWith(".mvlt2") ||
            lower.endsWith(".vault")
        ) {
            return false
        }

        // Block external intents targeting this app's own FileProvider authority
        val ownProviderAuthority = "${context.packageName}.fileprovider"
        if (scheme == "content" && uri.authority.equals(ownProviderAuthority, ignoreCase = true)) {
            return false
        }

        if (scheme == "file") {
            val path = uri.path ?: return false
            val canonicalTarget = runCatching { File(path).canonicalPath }.getOrNull() ?: return false
            val appDataDir = runCatching { context.applicationInfo.dataDir?.let { File(it).canonicalPath } }.getOrNull()
            val filesDir = runCatching { context.filesDir.canonicalPath }.getOrNull()
            val cacheDir = runCatching { context.cacheDir.canonicalPath }.getOrNull()

            if (appDataDir != null && isInsideDir(canonicalTarget, appDataDir)) return false
            if (filesDir != null && isInsideDir(canonicalTarget, filesDir)) return false
            if (cacheDir != null && isInsideDir(canonicalTarget, cacheDir)) return false
        }

        return true
    }

    private fun isInsideDir(canonicalPath: String, canonicalRoot: String): Boolean {
        return canonicalPath == canonicalRoot || canonicalPath.startsWith("$canonicalRoot${File.separator}")
    }

    @Suppress("DEPRECATION")
    private fun readSigningCertSha256Digests(context: Context): List<String> {
        return runCatching {
            val pm = context.packageManager
            val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val pkgInfo = pm.getPackageInfo(
                    context.packageName,
                    PackageManager.GET_SIGNING_CERTIFICATES
                )
                val signingInfo = pkgInfo.signingInfo
                when {
                    signingInfo == null -> emptyArray()
                    signingInfo.hasMultipleSigners() -> signingInfo.apkContentsSigners
                    else -> signingInfo.signingCertificateHistory
                }
            } else {
                pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES).signatures
                    ?: emptyArray()
            }

            signatures.map { sig -> sha256Hex(sig.toByteArray()) }
        }.getOrDefault(emptyList())
    }

    private fun detectPlayServicesAvailability(context: Context): PlayIntegrityStatus {
        val pm = context.packageManager
        val hasPlayStore = runCatching { pm.getPackageInfo(PLAY_STORE_PACKAGE, 0); true }.getOrDefault(false)
        val hasGms = runCatching { pm.getPackageInfo(GMS_PACKAGE, 0); true }.getOrDefault(false)
        return if (hasPlayStore && hasGms) {
            PlayIntegrityStatus.PLAY_SERVICES_PRESENT_UNVERIFIED
        } else {
            PlayIntegrityStatus.NOT_CONFIGURED
        }
    }

    private fun computeFileSha256(path: String?): String? {
        if (path.isNullOrBlank()) return null
        val file = File(path)
        if (!file.exists() || !file.isFile || !file.canRead()) return null
        return runCatching {
            val digest = MessageDigest.getInstance("SHA-256")
            val buffer = ByteArray(65_536)
            FileInputStream(file).use { fis ->
                var read: Int
                while (fis.read(buffer).also { read = it } != -1) {
                    if (read > 0) digest.update(buffer, 0, read)
                }
            }
            bytesToHex(digest.digest())
        }.getOrNull()
    }

    private fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return bytesToHex(digest)
    }

    private fun bytesToHex(bytes: ByteArray): String {
        val hexChars = "0123456789abcdef"
        val out = StringBuilder(bytes.size * 2)
        for (b in bytes) {
            val i = b.toInt() and 0xFF
            out.append(hexChars[i ushr 4])
            out.append(hexChars[i and 0x0F])
        }
        return out.toString()
    }
}
