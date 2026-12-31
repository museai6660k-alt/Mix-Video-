package com.example

import android.content.Context
import android.content.pm.PackageManager
import android.content.res.XmlResourceParser
import android.net.Uri
import android.os.Build
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.FavoriteEntity
import com.example.security.AppIntegrityGuard
import com.example.security.PinChangeResult
import com.example.security.PinCheckResult
import com.example.security.PinRecoveryResult
import com.example.security.PrivateVaultManager
import com.example.security.VaultImportMode
import com.example.security.VaultImportResult
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.security.MessageDigest

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AppSecurityAuditTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("mix_video_vault_secure_prefs", Context.MODE_PRIVATE)
            .edit().clear().commit()
        AppIntegrityGuard.resetCacheForTesting()
    }

    @Test
    fun `PIN uses salted PBKDF2-HMAC-SHA256 never plaintext and uses unique salts`() {
        val vault = PrivateVaultManager(context)
        vault.setupPin("2580")

        val prefs = context.getSharedPreferences("mix_video_vault_secure_prefs", Context.MODE_PRIVATE)
        val storedHash1 = prefs.getString("pref_pin_hash", null)
        val storedSalt1 = prefs.getString("pref_pin_salt", null)

        assertNotNull(storedHash1)
        assertNotNull(storedSalt1)
        assertFalse("PIN must never be stored in plaintext", storedHash1!!.contains("2580"))
        assertEquals(64, storedHash1.length) // 256-bit derived key hex
        assertEquals(2, vault.getPinHashVersionForTesting())

        // Re-setting same PIN must produce a new random salt and distinct derived hash
        vault.setupPin("2580")
        val storedHash2 = prefs.getString("pref_pin_hash", null)
        val storedSalt2 = prefs.getString("pref_pin_salt", null)
        assertNotEquals(storedSalt1, storedSalt2)
        assertNotEquals(storedHash1, storedHash2)

        assertEquals(PinCheckResult.Success, vault.verifyPin("2580"))
        assertTrue(vault.verifyPin("1111") is PinCheckResult.Incorrect)
    }

    @Test
    fun `legacy SHA-256 PIN automatically migrates to PBKDF2 v2 on successful unlock`() {
        val prefs = context.getSharedPreferences("mix_video_vault_secure_prefs", Context.MODE_PRIVATE)
        val legacySalt = "0123456789abcdef0123456789abcdef"
        val md = MessageDigest.getInstance("SHA-256")
        md.update(legacySalt.toByteArray(Charsets.UTF_8))
        val legacyHash = md.digest("4321".toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }

        prefs.edit()
            .putString("pref_pin_salt", legacySalt)
            .putString("pref_pin_hash", legacyHash)
            .putBoolean("pref_is_pin_set", true)
            .remove("pref_pin_hash_version")
            .commit()

        val vault = PrivateVaultManager(context)
        assertEquals(1, vault.getPinHashVersionForTesting())
        assertEquals(PinCheckResult.Success, vault.verifyPin("4321"))
        assertEquals("Legacy PIN hash must auto-upgrade to PBKDF2 v2", 2, vault.getPinHashVersionForTesting())
        assertNotEquals("Upgraded hash must differ from legacy SHA-256", legacyHash, prefs.getString("pref_pin_hash", ""))
        assertEquals(PinCheckResult.Success, vault.verifyPin("4321"))
    }

    @Test
    fun `PIN change validates current PIN format and updates credentials securely`() {
        val vault = PrivateVaultManager(context)
        vault.setupPin("1357")

        assertTrue(vault.changePin("9999", "2468") is PinChangeResult.CurrentPinIncorrect)
        assertEquals(PinChangeResult.InvalidNewPin, vault.changePin("1357", "12"))
        assertEquals(PinChangeResult.InvalidNewPin, vault.changePin("1357", "abcd"))
        assertEquals(PinChangeResult.Success, vault.changePin("1357", "2468"))

        assertTrue(vault.verifyPin("1357") is PinCheckResult.Incorrect)
        assertEquals(PinCheckResult.Success, vault.verifyPin("2468"))
    }

    @Test
    fun `single-use recovery code is hashed never plaintext resets PIN clears lockout and rotates`() {
        val vault = PrivateVaultManager(context)
        vault.setupPin("1234")
        val recoveryCode = vault.setupRecoveryCode()

        assertTrue(vault.isRecoveryCodeConfigured())
        val prefs = context.getSharedPreferences("mix_video_vault_secure_prefs", Context.MODE_PRIVATE)
        val rawAllPrefs = prefs.all.values.joinToString(" ")
        assertFalse("Recovery code must never be stored in plaintext", rawAllPrefs.contains(recoveryCode))
        assertFalse("Unformatted recovery code must never be stored in plaintext", rawAllPrefs.contains(recoveryCode.replace("-", "")))

        // Trigger lockout via 5 wrong PIN attempts
        repeat(5) { vault.verifyPin("0000") }
        assertTrue(vault.verifyPin("1234") is PinCheckResult.LockedOut)

        // While locked out, even recovery is blocked to prevent brute force
        assertTrue(vault.recoverPinWithCode(recoveryCode, "7777") is PinRecoveryResult.LockedOut)

        // Expire lockout window and test recovery with lowercase + spaces
        prefs.edit().putLong("pref_lockout_until_ms", System.currentTimeMillis() - 1000L).commit()
        val spacedLower = recoveryCode.lowercase().replace("-", " ")
        val recoveryResult = vault.recoverPinWithCode(spacedLower, "7777")
        assertTrue(recoveryResult is PinRecoveryResult.Success)
        val rotatedCode = (recoveryResult as PinRecoveryResult.Success).newRecoveryCode
        assertNotEquals("Recovery code must rotate after use", recoveryCode, rotatedCode)

        // Old PIN and old recovery code must no longer work
        assertTrue(vault.verifyPin("1234") is PinCheckResult.Incorrect)
        assertEquals(PinCheckResult.Success, vault.verifyPin("7777"))
        assertTrue(vault.recoverPinWithCode(recoveryCode, "8888") is PinRecoveryResult.InvalidCode)
        assertTrue(vault.recoverPinWithCode(rotatedCode, "8888") is PinRecoveryResult.Success)
    }

    @Test
    fun `lockout escalates duration on repeated failed cycles`() {
        val vault = PrivateVaultManager(context)
        vault.setupPin("1234")
        val prefs = context.getSharedPreferences("mix_video_vault_secure_prefs", Context.MODE_PRIVATE)

        repeat(4) { vault.verifyPin("9999") }
        val firstLock = vault.verifyPin("9999") as PinCheckResult.LockedOut
        assertEquals(30, firstLock.remainingSeconds)

        prefs.edit().putLong("pref_lockout_until_ms", System.currentTimeMillis() - 1000L).commit()
        repeat(4) { vault.verifyPin("9999") }
        val secondLock = vault.verifyPin("9999") as PinCheckResult.LockedOut
        assertEquals(60, secondLock.remainingSeconds)
    }

    @Test
    fun `vault resolves safe filenames and blocks path traversal attacks`() {
        val vault = PrivateVaultManager(context)
        assertNotNull(vault.resolveVaultFile("123e4567-e89b-12d3-a456-426614174000.vault"))
        assertNull(vault.resolveVaultFile("../shared_prefs/mix_video_vault_secure_prefs.xml"))
        assertNull(vault.resolveVaultFile("../../etc/passwd"))
        assertNull(vault.resolveVaultFile("/data/data/evil.vault"))
        assertNull(vault.resolveVaultFile("sub/dir/file.vault"))
        assertNull(vault.resolveVaultFile("bad\\path.vault"))
        assertNull(vault.resolveVaultFile("bad\u0000name.vault"))
        assertNull(vault.resolveVaultFile(""))
    }

    @Test
    fun `AES-256-GCM detects tampered encrypted vault file bytes`() = runBlocking<Unit> {
        val vault = PrivateVaultManager(context)
        val source = File(context.cacheDir, "audit_sample_secret.mp4")
        val payload = ByteArray(2048) { (it * 31).toByte() }
        source.writeBytes(payload)

        try {
            val result = vault.importMedia(
                uri = Uri.fromFile(source),
                knownFilePath = source.absolutePath,
                knownTitleWithExt = "audit_sample_secret.mp4",
                knownIsVideo = true,
                importMode = VaultImportMode.IMPORT_AS_COPY
            )
            assertTrue(result is VaultImportResult.Success)
            val item = (result as VaultImportResult.Success).item
            val vaultFile = vault.resolveVaultFile(item.encryptedFileName)!!
            assertTrue(vault.verifyEncryptedVaultFile(vaultFile, item.sizeBytes, item.sha256Hex))

            // Tamper with a single byte inside ciphertext payload
            val tampered = vaultFile.readBytes()
            val flipIndex = tampered.size / 2
            tampered[flipIndex] = (tampered[flipIndex].toInt() xor 0xFF).toByte()
            vaultFile.writeBytes(tampered)

            assertFalse(
                "Tampered AES-256-GCM ciphertext must fail integrity verification",
                vault.verifyEncryptedVaultFile(vaultFile, item.sizeBytes, item.sha256Hex)
            )
            val decryptFailed = runCatching { vault.getDecryptedPlaybackFile(item) }.isFailure
            assertTrue("Decrypting tampered vault file must throw", decryptFailed)

            vault.deleteItem(item.id)
        } finally {
            source.delete()
            vault.clearTempFiles()
        }
    }

    @Test
    fun `backup and data extraction rules exclude vault files keys and database`() {
        val requiredExclusions = setOf(
            "file:private_vault",
            "file:vault_temp",
            "sharedpref:mix_video_vault_secure_prefs.xml",
            "database:mix_video_database",
            "database:mix_video_database-wal",
            "database:mix_video_database-shm"
        )

        val backupRules = parseXmlExcludes(R.xml.backup_rules, section = null)
        assertTrue("backup_rules missing exclusions: $backupRules", backupRules.containsAll(requiredExclusions))

        val cloudBackup = parseXmlExcludes(R.xml.data_extraction_rules, section = "cloud-backup")
        assertTrue("cloud-backup missing exclusions: $cloudBackup", cloudBackup.containsAll(requiredExclusions))

        val deviceTransfer = parseXmlExcludes(R.xml.data_extraction_rules, section = "device-transfer")
        assertTrue("device-transfer missing exclusions: $deviceTransfer", deviceTransfer.containsAll(requiredExclusions))
    }

    @Test
    fun `network security config enforces HTTPS only`() {
        val parser = context.resources.getXml(R.xml.network_security_config)
        var foundBaseConfig = false
        var cleartextPermitted: String? = null
        while (parser.eventType != XmlResourceParser.END_DOCUMENT) {
            if (parser.eventType == XmlResourceParser.START_TAG && parser.name == "base-config") {
                foundBaseConfig = true
                cleartextPermitted = parser.getAttributeValue(null, "cleartextTrafficPermitted")
            }
            parser.next()
        }
        assertTrue("base-config must exist in network_security_config.xml", foundBaseConfig)
        assertEquals("false", cleartextPermitted)
    }

    @Test
    fun `manifest disables backup and cleartext keeps service and provider non-exported and minimizes permissions`() {
        val appInfo = context.applicationInfo
        assertEquals("com.aistudio.mixvideo.pvqjlt", BuildConfig.APPLICATION_ID)
        assertEquals("20.9.40", BuildConfig.VERSION_NAME)
        assertEquals(200940, BuildConfig.VERSION_CODE)

        val pkgInfo = context.packageManager.getPackageInfo(
            context.packageName,
            PackageManager.GET_SERVICES or PackageManager.GET_PROVIDERS or PackageManager.GET_PERMISSIONS
        )

        val perms = pkgInfo.requestedPermissions?.toSet().orEmpty()
        assertFalse("Unused READ_MEDIA_IMAGES must be removed", perms.contains("android.permission.READ_MEDIA_IMAGES"))

        val allowBackup = (appInfo.flags and android.content.pm.ApplicationInfo.FLAG_ALLOW_BACKUP) != 0
        assertFalse("allowBackup must be false", allowBackup)

        val audioService = pkgInfo.services?.firstOrNull { it.name.endsWith("AudioPlaybackService") }
        assertNotNull(audioService)
        assertFalse("AudioPlaybackService must not be exported", audioService!!.exported)

        val fileProvider = pkgInfo.providers?.firstOrNull { it.name.contains("FileProvider") }
        assertNotNull(fileProvider)
        assertFalse("FileProvider must not be exported", fileProvider!!.exported)
    }

    @Test
    fun `incoming ACTION_VIEW URI guard blocks vault internal paths and dangerous schemes`() {
        val appData = context.applicationInfo.dataDir ?: context.filesDir.parentFile!!.absolutePath
        assertFalse(AppIntegrityGuard.isAllowedExternalMediaUri(context, "file://$appData/files/private_vault/x.vault"))
        assertFalse(AppIntegrityGuard.isAllowedExternalMediaUri(context, "file://${context.cacheDir.absolutePath}/vault_temp/a.mp4"))
        assertFalse(AppIntegrityGuard.isAllowedExternalMediaUri(context, "file://$appData/databases/mix_video_database"))
        assertFalse(AppIntegrityGuard.isAllowedExternalMediaUri(context, "file://$appData/shared_prefs/mix_video_vault_secure_prefs.xml"))
        assertFalse(AppIntegrityGuard.isAllowedExternalMediaUri(context, "content://${context.packageName}.fileprovider/external_media/a.mp4"))
        assertFalse(AppIntegrityGuard.isAllowedExternalMediaUri(context, "javascript:alert(1)"))
        assertFalse(AppIntegrityGuard.isAllowedExternalMediaUri(context, "http://insecure.example.com/v.mp4"))

        // Legitimate media URIs remain allowed
        assertTrue(AppIntegrityGuard.isAllowedExternalMediaUri(context, "content://media/external/video/media/42"))
        assertTrue(AppIntegrityGuard.isAllowedExternalMediaUri(context, "https://example.com/stream/video.mp4"))
        assertTrue(AppIntegrityGuard.isAllowedExternalMediaUri(context, "file:///storage/emulated/0/Movies/sample.mp4"))
    }

    @Test
    fun `integrity guard reports real metadata caches result and avoids false blocking`() {
        val first = AppIntegrityGuard.inspect(context, computeApkDigest = false)
        assertTrue(first.packageNameValid)
        assertFalse("Advisory check must not falsely block legitimate build", first.hasAdvisoryWarning)
        assertNull(first.expectedCertMatched)

        val second = AppIntegrityGuard.inspect(context, computeApkDigest = false)
        assertEquals("Report must be cached per session", first.checkedAtMs, second.checkedAtMs)
    }

    @Test
    fun `room database uses parameterized queries and retains user records safely`() = runBlocking {
        val db = AppDatabase.getDatabase(context)
        val dao = db.mediaDao()
        val maliciousUri = "content://media/test'; DROP TABLE favorites; --"
        dao.addFavorite(
            FavoriteEntity(
                uri = maliciousUri,
                mediaType = "video",
                title = "Safe Test Clip",
                addedTimestamp = 123456L
            )
        )
        assertTrue("Parameterized Room query must safely store/match literal SQL metacharacters", dao.isFavorite(maliciousUri))
        dao.removeFavorite(maliciousUri)
        assertFalse(dao.isFavorite(maliciousUri))
    }

    private fun parseXmlExcludes(xmlResId: Int, section: String?): Set<String> {
        val parser = context.resources.getXml(xmlResId)
        val excludes = mutableSetOf<String>()
        var inSection = section == null
        while (parser.eventType != XmlResourceParser.END_DOCUMENT) {
            when (parser.eventType) {
                XmlResourceParser.START_TAG -> {
                    if (section != null && parser.name == section) {
                        inSection = true
                    } else if (inSection && parser.name == "exclude") {
                        val domain = parser.getAttributeValue(null, "domain").orEmpty()
                        val path = parser.getAttributeValue(null, "path").orEmpty()
                        excludes.add("$domain:$path")
                    }
                }
                XmlResourceParser.END_TAG -> {
                    if (section != null && parser.name == section) {
                        inSection = false
                    }
                }
            }
            parser.next()
        }
        return excludes
    }
}
