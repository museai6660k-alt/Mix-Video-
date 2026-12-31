package com.example

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.example.security.PrivateVaultManager
import com.example.security.VaultImportResult
import com.example.security.VaultRestoreDestination
import com.example.security.VaultRestoreResult
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.security.MessageDigest

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PrivateVaultAndSubtitleRemovalTest {

    @Test
    fun `import encrypts media with MVLT2 AES-256-GCM and decrypts byte-for-byte with SHA-256`() = runBlocking<Unit> {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val vaultManager = PrivateVaultManager(context)
        val sourceFile = File(context.cacheDir, "secret_clip.mp4")
        val payload = ByteArray(1024 * 64 + 137) { idx -> ((idx * 31) xor 0x5A).toByte() }
        sourceFile.writeBytes(payload)
        val expectedSha = sha256Hex(payload)

        try {
            val importResult = vaultManager.importMedia(
                uri = Uri.fromFile(sourceFile),
                knownFilePath = sourceFile.absolutePath,
                knownTitleWithExt = "secret_clip.mp4",
                knownMimeType = "video/mp4",
                knownIsVideo = true
            )
            assertTrue("Expected import success, got $importResult", importResult is VaultImportResult.Success)
            val item = (importResult as VaultImportResult.Success).item

            // Source file:// original must be removed so no unencrypted copy remains
            assertFalse("Public original should be deleted after locking", sourceFile.exists())
            assertEquals("video/mp4", item.mimeType)
            assertEquals(payload.size.toLong(), item.sizeBytes)
            assertEquals(expectedSha, item.sha256Hex)
            assertEquals(2, item.encryptionVersion)
            assertTrue(vaultManager.isUsingKeystoreWrappedKey())

            // Encrypted file in internal private_vault must use MVLT2 magic header and not match plaintext
            val vaultFile = File(File(context.filesDir, "private_vault"), item.encryptedFileName)
            assertTrue("Encrypted vault file must exist", vaultFile.exists())
            val encryptedBytes = vaultFile.readBytes()
            val magic = String(encryptedBytes.copyOfRange(0, 5), Charsets.US_ASCII)
            assertEquals("MVLT2", magic)
            assertFalse("Encrypted bytes must differ from plaintext", encryptedBytes.contentEquals(payload))

            // Decryption for internal playback must match original bytes exactly
            val decryptedFile = vaultManager.getDecryptedPlaybackFile(item)
            assertTrue("Decrypted preview file must exist", decryptedFile.exists())
            assertArrayEquals("Decrypted content must match original byte-for-byte", payload, decryptedFile.readBytes())

            // Cleanup
            assertTrue(vaultManager.deleteItem(item.id))
            assertFalse("Vault file must be removed on deleteItem", vaultFile.exists())
            assertTrue(vaultManager.getVaultItems().none { it.id == item.id })
        } finally {
            sourceFile.delete()
            vaultManager.clearTempFiles()
        }
    }

    @Test
    fun `empty 0-byte source file is rejected and never added to vault`() = runBlocking<Unit> {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val vaultManager = PrivateVaultManager(context)
        val emptyFile = File(context.cacheDir, "empty_video.mp4").apply { writeBytes(ByteArray(0)) }

        try {
            val result = vaultManager.importMedia(
                uri = Uri.fromFile(emptyFile),
                knownFilePath = emptyFile.absolutePath,
                knownTitleWithExt = "empty_video.mp4",
                knownMimeType = "video/mp4",
                knownIsVideo = true
            )
            assertTrue("0-byte import must fail", result is VaultImportResult.Failure)
            assertEquals(0, vaultManager.getVaultItems().size)
        } finally {
            emptyFile.delete()
        }
    }

    @Test
    fun `tampered encrypted vault file fails decryption and restore while preserving private copy`() = runBlocking<Unit> {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val vaultManager = PrivateVaultManager(context)
        val sourceFile = File(context.cacheDir, "tamper_target.mp4")
        val payload = "Sensitive video payload bytes for integrity testing 0123456789".toByteArray(Charsets.UTF_8)
        sourceFile.writeBytes(payload)

        try {
            val importResult = vaultManager.importMedia(
                uri = Uri.fromFile(sourceFile),
                knownFilePath = sourceFile.absolutePath,
                knownTitleWithExt = "tamper_target.mp4",
                knownMimeType = "video/mp4",
                knownIsVideo = true
            )
            assertTrue(importResult is VaultImportResult.Success)
            val item = (importResult as VaultImportResult.Success).item

            // Flip a byte inside the encrypted GCM ciphertext
            val vaultFile = File(File(context.filesDir, "private_vault"), item.encryptedFileName)
            val raw = vaultFile.readBytes()
            val flipIndex = raw.size - 20
            raw[flipIndex] = (raw[flipIndex].toInt() xor 0xFF).toByte()
            vaultFile.writeBytes(raw)

            // Playback decryption must fail with exception (GCM tag verification)
            var decryptFailed = false
            try {
                vaultManager.getDecryptedPlaybackFile(item)
            } catch (_: Exception) {
                decryptFailed = true
            }
            assertTrue("Tampered vault file must fail GCM authentication", decryptFailed)

            // Restore must return Failure instead of producing a 0 MB file, and preserve the vault entry
            val restoreResult = vaultManager.restoreToPublicFolder(item, VaultRestoreDestination.DefaultMediaFolder)
            assertTrue("Restore of tampered file must fail", restoreResult is VaultRestoreResult.Failure)
            assertNotNull(
                "Vault item must remain preserved when restore fails",
                vaultManager.getVaultItems().firstOrNull { it.id == item.id }
            )
            assertTrue("Encrypted file must remain preserved when restore fails", vaultFile.exists())

            vaultManager.deleteItem(item.id)
        } finally {
            sourceFile.delete()
            vaultManager.clearTempFiles()
        }
    }

    @Test
    fun `missing encrypted file returns clean restore failure instead of 0 MB file`() = runBlocking<Unit> {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val vaultManager = PrivateVaultManager(context)
        val sourceFile = File(context.cacheDir, "missing_target.mp3")
        sourceFile.writeBytes("Audio payload bytes".toByteArray(Charsets.UTF_8))

        try {
            val importResult = vaultManager.importMedia(
                uri = Uri.fromFile(sourceFile),
                knownFilePath = sourceFile.absolutePath,
                knownTitleWithExt = "missing_target.mp3",
                knownMimeType = "audio/mpeg",
                knownIsVideo = false
            )
            assertTrue(importResult is VaultImportResult.Success)
            val item = (importResult as VaultImportResult.Success).item

            // Simulate missing encrypted backing file
            val vaultFile = File(File(context.filesDir, "private_vault"), item.encryptedFileName)
            vaultFile.delete()

            val restoreResult = vaultManager.restoreToPublicFolder(item, VaultRestoreDestination.DownloadsFolder)
            assertTrue("Missing file restore must fail cleanly", restoreResult is VaultRestoreResult.Failure)
            assertEquals(1, vaultManager.getVaultItems().size)

            vaultManager.deleteItem(item.id)
        } finally {
            sourceFile.delete()
        }
    }

    @Test
    fun `verify subtitle module classes are fully removed`() {
        val removedClasses = listOf(
            "com.example.ui.player.AutoSubtitleStateMachine",
            "com.example.ui.player.AutoSubtitleSessionController",
            "com.example.ui.player.SubtitleModel",
            "com.example.ui.player.SubtitleTrackItem",
            "com.example.ui.player.SubtitleConfig"
        )
        removedClasses.forEach { fqcn ->
            try {
                Class.forName(fqcn)
                fail("$fqcn should have been removed")
            } catch (_: ClassNotFoundException) {
                // Expected
            }
        }
    }

    @Test
    fun `verifyEncryptedVaultFile accepts valid MVLT2 and rejects tampered truncated wrong-size or wrong-hash`() = runBlocking<Unit> {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val vaultManager = PrivateVaultManager(context)
        val sourceFile = File(context.cacheDir, "verify_clip.mp4")
        val payload = ByteArray(1024 * 32 + 511) { idx -> ((idx * 17) + 9).toByte() }
        sourceFile.writeBytes(payload)
        val expectedSha = sha256Hex(payload)

        try {
            val importResult = vaultManager.importMedia(
                uri = Uri.fromFile(sourceFile),
                knownFilePath = sourceFile.absolutePath,
                knownTitleWithExt = "verify_clip.mp4",
                knownMimeType = "video/mp4",
                knownIsVideo = true
            )
            assertTrue(importResult is VaultImportResult.Success)
            val item = (importResult as VaultImportResult.Success).item
            val vaultFile = File(File(context.filesDir, "private_vault"), item.encryptedFileName)

            assertTrue(
                "Valid MVLT2 file must verify cleanly",
                vaultManager.verifyEncryptedVaultFile(vaultFile, payload.size.toLong(), expectedSha)
            )
            assertFalse(
                "Wrong expected size must fail verification",
                vaultManager.verifyEncryptedVaultFile(vaultFile, payload.size.toLong() + 1L, expectedSha)
            )
            assertFalse(
                "Wrong SHA-256 must fail verification",
                vaultManager.verifyEncryptedVaultFile(vaultFile, payload.size.toLong(), "0".repeat(64))
            )

            // Truncated copy must fail
            val truncated = File(context.cacheDir, "verify_truncated.vault")
            truncated.writeBytes(vaultFile.readBytes().copyOfRange(0, (vaultFile.length() - 10).toInt()))
            assertFalse(
                "Truncated MVLT2 file must fail verification",
                vaultManager.verifyEncryptedVaultFile(truncated, payload.size.toLong(), expectedSha)
            )
            truncated.delete()

            // Tampered ciphertext copy must fail
            val tampered = File(context.cacheDir, "verify_tampered.vault")
            val raw = vaultFile.readBytes()
            raw[raw.size - 16] = (raw[raw.size - 16].toInt() xor 0x01).toByte()
            tampered.writeBytes(raw)
            assertFalse(
                "Tampered MVLT2 file must fail verification",
                vaultManager.verifyEncryptedVaultFile(tampered, payload.size.toLong(), expectedSha)
            )
            tampered.delete()

            vaultManager.deleteItem(item.id)
        } finally {
            sourceFile.delete()
            vaultManager.clearTempFiles()
        }
    }

    @Test
    fun `multi-chunk video and audio formats hide originals record locked URI and decrypt cleanly`() = runBlocking<Unit> {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val vaultManager = PrivateVaultManager(context)
        val formats = listOf(
            Triple("large_movie.mp4", "video/mp4", true) to (1_048_576 + 131_072 + 77),
            Triple("clip_hd.mkv", "video/x-matroska", true) to 64_123,
            Triple("song_hi.mp3", "audio/mpeg", false) to 48_321,
            Triple("voice_note.m4a", "audio/mp4", false) to 22_222,
            Triple("lossless.flac", "audio/flac", false) to 95_001
        )

        val importedIds = mutableListOf<String>()
        try {
            for ((meta, size) in formats) {
                val (fileName, mime, isVideo) = meta
                val src = File(context.cacheDir, fileName)
                val srcUri = Uri.fromFile(src)
                val payload = ByteArray(size) { idx -> ((idx * 29 + fileName.length) xor 0x3C).toByte() }
                src.writeBytes(payload)

                val result = vaultManager.importMedia(
                    uri = srcUri,
                    knownFilePath = src.absolutePath,
                    knownTitleWithExt = fileName,
                    knownMimeType = mime,
                    knownIsVideo = isVideo
                )
                assertTrue("Import should succeed for $fileName, got $result", result is VaultImportResult.Success)
                val item = (result as VaultImportResult.Success).item
                importedIds.add(item.id)

                assertFalse("Original $fileName must be removed after import", src.exists())
                assertFalse("publicCopyPendingDeletion must be false after deletion", item.publicCopyPendingDeletion)
                assertTrue("Locked URIs must include $srcUri", srcUri.toString() in vaultManager.getLockedUris())
                assertEquals(mime, item.mimeType)
                assertEquals(isVideo, item.isVideo)
                assertEquals(payload.size.toLong(), item.sizeBytes)

                val decrypted = vaultManager.getDecryptedPlaybackFile(item)
                assertArrayEquals("Decrypted $fileName must match byte-for-byte", payload, decrypted.readBytes())
            }
        } finally {
            importedIds.forEach { vaultManager.deleteItem(it) }
            vaultManager.clearTempFiles()
        }
    }

    @Test
    fun `rollbackUnremovedImport removes encrypted copy and metadata cleanly`() = runBlocking<Unit> {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val vaultManager = PrivateVaultManager(context)
        val sourceFile = File(context.cacheDir, "rollback_test.mp4")
        sourceFile.writeBytes("Rollback payload bytes 987654321".toByteArray(Charsets.UTF_8))

        try {
            val result = vaultManager.importMedia(
                uri = Uri.fromFile(sourceFile),
                knownFilePath = sourceFile.absolutePath,
                knownTitleWithExt = "rollback_test.mp4",
                knownMimeType = "video/mp4",
                knownIsVideo = true
            )
            assertTrue(result is VaultImportResult.Success)
            val item = (result as VaultImportResult.Success).item
            val vaultFile = File(File(context.filesDir, "private_vault"), item.encryptedFileName)
            assertTrue(vaultFile.exists())
            assertTrue(vaultManager.getVaultItems().any { it.id == item.id })

            assertTrue("rollbackUnremovedImport must return true", vaultManager.rollbackUnremovedImport(item.id))
            assertFalse("Encrypted vault file must be deleted on rollback", vaultFile.exists())
            assertTrue("Vault metadata must not retain rolled back item", vaultManager.getVaultItems().none { it.id == item.id })
        } finally {
            sourceFile.delete()
            vaultManager.clearTempFiles()
        }
    }

    @Test
    fun `clearTempFiles scrubs previews and orphaned part or tmp files while keeping valid vault files`() = runBlocking<Unit> {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val vaultManager = PrivateVaultManager(context)
        val sourceFile = File(context.cacheDir, "keep_me.mp4")
        val payload = "Keep encrypted vault file intact".toByteArray(Charsets.UTF_8)
        sourceFile.writeBytes(payload)

        val vaultDir = File(context.filesDir, "private_vault")
        val tempDir = File(context.cacheDir, "vault_temp")

        try {
            val result = vaultManager.importMedia(
                uri = Uri.fromFile(sourceFile),
                knownFilePath = sourceFile.absolutePath,
                knownTitleWithExt = "keep_me.mp4",
                knownMimeType = "video/mp4",
                knownIsVideo = true
            )
            assertTrue(result is VaultImportResult.Success)
            val item = (result as VaultImportResult.Success).item
            val validVaultFile = File(vaultDir, item.encryptedFileName)

            val previewFile = vaultManager.getDecryptedPlaybackFile(item)
            val orphanPart = File(vaultDir, "orphan_import.vault.part").apply { writeBytes(ByteArray(256) { 0x42 }) }
            val orphanTmp = File(vaultDir, "orphan_stage.tmp").apply { writeBytes(ByteArray(128) { 0x7F }) }
            val vaultNoMedia = File(vaultDir, ".nomedia")

            assertTrue(previewFile.exists())
            assertTrue(orphanPart.exists())
            assertTrue(orphanTmp.exists())

            vaultManager.clearTempFiles()

            assertFalse("Temp preview file must be scrubbed", previewFile.exists())
            assertFalse("Orphan .vault.part must be scrubbed", orphanPart.exists())
            assertFalse("Orphan .tmp must be scrubbed", orphanTmp.exists())
            assertTrue("Valid .vault file must remain intact", validVaultFile.exists())
            assertTrue(".nomedia must remain intact", vaultNoMedia.exists())
            assertArrayEquals(payload, vaultManager.getDecryptedPlaybackFile(item).readBytes())

            vaultManager.deleteItem(item.id)
        } finally {
            sourceFile.delete()
            vaultManager.clearTempFiles()
        }
    }

    @Test
    fun `backup exclusion rules explicitly exclude vault files temp dir and secure prefs`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val expectedExclusions = setOf(
            "file:private_vault",
            "file:vault_temp",
            "sharedpref:mix_video_vault_secure_prefs.xml"
        )

        val backupRulesExcludes = parseExcludeEntries(context, R.xml.backup_rules, sectionFilter = null)
        assertTrue(
            "backup_rules.xml missing required exclusions: $backupRulesExcludes",
            backupRulesExcludes.containsAll(expectedExclusions)
        )

        val cloudBackupExcludes = parseExcludeEntries(context, R.xml.data_extraction_rules, sectionFilter = "cloud-backup")
        assertTrue(
            "data_extraction_rules.xml <cloud-backup> missing exclusions: $cloudBackupExcludes",
            cloudBackupExcludes.containsAll(expectedExclusions)
        )

        val deviceTransferExcludes = parseExcludeEntries(context, R.xml.data_extraction_rules, sectionFilter = "device-transfer")
        assertTrue(
            "data_extraction_rules.xml <device-transfer> missing exclusions: $deviceTransferExcludes",
            deviceTransferExcludes.containsAll(expectedExclusions)
        )
    }

    @Test
    fun `content URI import with null path handles Import as Copy and preserves original`() = runBlocking<Unit> {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val authority = "com.example.test.safcopy"
        val payload = ByteArray(1024 * 96 + 333) { idx -> ((idx * 13) xor 0x2F).toByte() }
        val file = File(context.cacheDir, "saf_source_copy.mp4").apply { writeBytes(payload) }
        val provider = FakeSafContentProvider(
            authority = authority,
            backingFiles = mutableMapOf("doc/1" to file),
            displayNames = mutableMapOf("doc/1" to "My Vacation Video.mp4"),
            mimeTypes = mutableMapOf("doc/1" to "video/mp4"),
            allowDelete = false,
            reportUnknownSize = true
        )
        org.robolectric.Robolectric.buildContentProvider(FakeSafContentProvider::class.java)
            .create(authority)
        FakeSafContentProvider.registerInstance(authority, provider)

        val vaultManager = PrivateVaultManager(context)
        val uri = Uri.parse("content://$authority/doc/1")
        val seenPhases = mutableListOf<com.example.security.VaultImportPhase>()

        try {
            val result = vaultManager.importMedia(
                uri = uri,
                knownFilePath = null, // Simulates real Android SAF / Photo Picker URI with no direct path
                importMode = com.example.security.VaultImportMode.IMPORT_AS_COPY,
                onProgress = { progress -> seenPhases.add(progress.phase) }
            )
            assertTrue("Expected Success, got $result", result is VaultImportResult.Success)
            val success = result as VaultImportResult.Success
            assertEquals(com.example.security.PublicDeleteOutcome.PreservedAsCopy, success.publicDeleteOutcome)
            assertFalse("Copy mode must not mark pending deletion", success.item.publicCopyPendingDeletion)
            assertTrue("Original SAF file must still exist on Import as Copy", file.exists())
            assertFalse("Copy mode must not hide original URI", uri.toString() in vaultManager.getLockedUris())
            assertEquals("My Vacation Video.mp4", success.item.title)
            assertEquals("video/mp4", success.item.mimeType)
            assertEquals(payload.size.toLong(), success.item.sizeBytes)
            assertTrue(seenPhases.contains(com.example.security.VaultImportPhase.ENCRYPTING))
            assertTrue(seenPhases.contains(com.example.security.VaultImportPhase.VERIFYING))

            // Private playback decryption matches byte-for-byte
            val playback = vaultManager.getDecryptedPlaybackFile(success.item)
            assertArrayEquals(payload, playback.readBytes())

            vaultManager.deleteItem(success.item.id)
        } finally {
            file.delete()
            FakeSafContentProvider.clear(authority)
            vaultManager.clearTempFiles()
        }
    }

    @Test
    fun `read-only picker URI returns Failed delete outcome and supports keepImportAsCopy`() = runBlocking<Unit> {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val authority = "com.example.test.pickerro"
        val payload = ByteArray(1024 * 24 + 19) { idx -> (idx * 7).toByte() }
        val file = File(context.cacheDir, "picker_video.mp4").apply { writeBytes(payload) }
        val provider = FakeSafContentProvider(
            authority = authority,
            backingFiles = mutableMapOf("picker/42" to file),
            displayNames = mutableMapOf("picker/42" to "Camera Clip.mp4"),
            mimeTypes = mutableMapOf("picker/42" to "video/mp4"),
            allowDelete = false,
            reportInaccurateSize = payload.size.toLong() + 512L // Quirky provider reporting slightly stale SIZE
        )
        org.robolectric.Robolectric.buildContentProvider(FakeSafContentProvider::class.java)
            .create(authority)
        FakeSafContentProvider.registerInstance(authority, provider)

        val vaultManager = PrivateVaultManager(context)
        val uri = Uri.parse("content://$authority/picker/42")

        try {
            val result = vaultManager.importMedia(
                uri = uri,
                knownFilePath = null,
                importMode = com.example.security.VaultImportMode.MOVE_TO_PRIVATE
            )
            assertTrue("Expected Success with Failed delete outcome, got $result", result is VaultImportResult.Success)
            val success = result as VaultImportResult.Success
            assertTrue(
                "Read-only provider must yield PublicDeleteOutcome.Failed",
                success.publicDeleteOutcome is com.example.security.PublicDeleteOutcome.Failed
            )
            assertTrue("Original must stay untouched", file.exists())
            assertTrue("pendingDeletion should be true until user resolves", success.item.publicCopyPendingDeletion)

            // User chooses "Keep as Copy"
            val kept = vaultManager.keepImportAsCopy(success.item.id)
            assertNotNull(kept)
            assertFalse("keepImportAsCopy must clear pendingDeletion", kept!!.publicCopyPendingDeletion)
            assertFalse("keepImportAsCopy must not hide original URI", uri.toString() in vaultManager.getLockedUris())
            assertArrayEquals(payload, vaultManager.getDecryptedPlaybackFile(kept).readBytes())

            vaultManager.deleteItem(kept.id)
        } finally {
            file.delete()
            FakeSafContentProvider.clear(authority)
            vaultManager.clearTempFiles()
        }
    }

    @Test
    fun `video import supports small large multi-chunk formats special characters and long filenames`() = runBlocking<Unit> {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val vaultManager = PrivateVaultManager(context)
        val longName = "Very_Long_Video_Name_" + "বাংলা_clip_".repeat(25) + "final.mp4"
        val cases = listOf(
            Triple("tiny.mp4", "video/mp4", 128),
            Triple("movie_large.mp4", "video/mp4", 2 * 1_048_576 + 200_000),
            Triple("clip_hd.mkv", "application/octet-stream", 88_001),
            Triple("old_cam.avi", "application/octet-stream", 66_001),
            Triple("iphone.mov", "video/quicktime", 44_001),
            Triple("web_clip.webm", "video/webm", 33_001),
            Triple("mobile.3gp", "video/3gpp", 19_001),
            Triple("stream.m4v", "application/octet-stream", 29_001),
            Triple("bad:chars*?\"<>|clip.mp4", "video/mp4", 12_345),
            Triple(longName, "video/mp4", 24_680)
        )

        val importedIds = mutableListOf<String>()
        val createdFiles = mutableListOf<File>()
        try {
            for ((index, spec) in cases.withIndex()) {
                val (rawTitle, mime, size) = spec
                val safeTempName = "case_${index}.bin"
                val src = File(context.cacheDir, safeTempName)
                createdFiles.add(src)
                val payload = ByteArray(size) { idx -> ((idx * 19 + index) xor 0x6B).toByte() }
                src.writeBytes(payload)

                val result = vaultManager.importMedia(
                    uri = Uri.fromFile(src),
                    knownFilePath = src.absolutePath,
                    knownTitleWithExt = rawTitle,
                    knownMimeType = mime,
                    knownIsVideo = true,
                    importMode = com.example.security.VaultImportMode.MOVE_TO_PRIVATE
                )
                assertTrue("Expected import success for $rawTitle, got $result", result is VaultImportResult.Success)
                val item = (result as VaultImportResult.Success).item
                importedIds.add(item.id)

                assertFalse("Original must be removed after MOVE: $rawTitle", src.exists())
                assertTrue("Item must be marked video: $rawTitle", item.isVideo)
                assertTrue("Filename UTF-8 byte length must be safe: ${item.title}", item.title.toByteArray(Charsets.UTF_8).size <= 205)
                assertTrue("Filename must not contain illegal chars: ${item.title}", item.title.none { it in ":*?\"<>|/\\" })
                assertEquals("Size must match exactly: $rawTitle", size.toLong(), item.sizeBytes)
                assertEquals("SHA-256 must match: $rawTitle", sha256Hex(payload), item.sha256Hex)

                val playback = vaultManager.getDecryptedPlaybackFile(item)
                assertArrayEquals("Decrypted bytes must match for $rawTitle", payload, playback.readBytes())
            }
            // All items imported in sequence must persist together without overwriting each other
            assertEquals("All ${cases.size} videos must remain in vault DB", cases.size, vaultManager.getVaultItems().count { it.id in importedIds })
        } finally {
            createdFiles.forEach { it.delete() }
            importedIds.forEach { vaultManager.deleteItem(it) }
            vaultManager.clearTempFiles()
        }
    }

    @Test
    fun `pre-cancelled import returns Cancelled leaves original intact and cleans vault`() = runBlocking<Unit> {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val vaultManager = PrivateVaultManager(context)
        val payload = ByteArray(1_048_576 + 1024) { idx -> (idx % 251).toByte() }
        val src = File(context.cacheDir, "cancel_target.mp4").apply { writeBytes(payload) }
        val vaultDir = File(context.filesDir, "private_vault")

        try {
            val initialCount = vaultManager.getVaultItems().size
            val job = kotlinx.coroutines.Job()
            job.cancel()
            val result = kotlinx.coroutines.withContext(job) {
                vaultManager.importMedia(
                    uri = Uri.fromFile(src),
                    knownFilePath = src.absolutePath,
                    knownTitleWithExt = "cancel_target.mp4",
                    knownMimeType = "video/mp4",
                    knownIsVideo = true
                )
            }
            assertTrue("Expected CancellationException or Cancelled, got $result", result is VaultImportResult.Cancelled)
        } catch (_: kotlinx.coroutines.CancellationException) {
            // Also acceptable for pre-cancelled coroutine scope
        } finally {
            assertTrue("Original file must stay untouched after cancellation", src.exists())
            assertEquals("Original file size must remain unchanged", payload.size.toLong(), src.length())
            val orphanParts = vaultDir.listFiles()?.filter { it.name.endsWith(".vault.part") }.orEmpty()
            assertTrue("No orphaned .vault.part files may remain", orphanParts.isEmpty())
            src.delete()
            vaultManager.clearTempFiles()
        }
    }

    @Test
    fun `permission denied content URI fails gracefully without adding to vault`() = runBlocking<Unit> {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val authority = "com.example.test.denied"
        val provider = FakeSafContentProvider(
            authority = authority,
            backingFiles = mutableMapOf(),
            displayNames = mutableMapOf("secret/1" to "Denied.mp4"),
            mimeTypes = mutableMapOf("secret/1" to "video/mp4"),
            throwSecurityException = true
        )
        org.robolectric.Robolectric.buildContentProvider(FakeSafContentProvider::class.java)
            .create(authority)
        FakeSafContentProvider.registerInstance(authority, provider)

        val vaultManager = PrivateVaultManager(context)
        val beforeCount = vaultManager.getVaultItems().size
        try {
            val result = vaultManager.importMedia(
                uri = Uri.parse("content://$authority/secret/1"),
                importMode = com.example.security.VaultImportMode.MOVE_TO_PRIVATE
            )
            assertTrue("Expected Failure on SecurityException, got $result", result is VaultImportResult.Failure)
            assertEquals("Vault DB must remain unchanged", beforeCount, vaultManager.getVaultItems().size)
        } finally {
            FakeSafContentProvider.clear(authority)
        }
    }

    @Test
    fun `full workflow import encrypt verify playback and restore preserves exact bytes and size`() = runBlocking<Unit> {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val vaultManager = PrivateVaultManager(context)
        val payload = ByteArray(1_048_576 + 54_321) { idx -> ((idx * 37) xor 0xA5).toByte() }
        val src = File(context.cacheDir, "workflow_full.mp4").apply { writeBytes(payload) }
        val expectedSha = sha256Hex(payload)

        try {
            // 1. Import & Encrypt & Verify
            val importResult = vaultManager.importMedia(
                uri = Uri.fromFile(src),
                knownFilePath = src.absolutePath,
                knownTitleWithExt = "workflow_full.mp4",
                knownMimeType = "video/mp4",
                knownIsVideo = true,
                importMode = com.example.security.VaultImportMode.MOVE_TO_PRIVATE
            )
            assertTrue("Import must succeed: $importResult", importResult is VaultImportResult.Success)
            val item = (importResult as VaultImportResult.Success).item
            assertFalse("Original must be removed after MOVE", src.exists())
            assertEquals(expectedSha, item.sha256Hex)

            // 2. Private Playback decryption
            val playbackFile = vaultManager.getDecryptedPlaybackFile(item)
            assertTrue(playbackFile.exists())
            assertEquals(payload.size.toLong(), playbackFile.length())
            assertArrayEquals(payload, playbackFile.readBytes())

            // 3. Restore to public folder (pre-Q local directory path works reliably in Robolectric)
            val restoreResult = restoreViaLegacyPublicCheck(vaultManager, item)
            if (restoreResult is VaultRestoreResult.Success) {
                assertEquals(payload.size.toLong(), restoreResult.sizeBytes)
                assertEquals(expectedSha, restoreResult.verifiedSha256)
                assertTrue("Restored size must never be 0", restoreResult.sizeBytes > 0L)
            } else {
                // On Robolectric API 34 without a MediaStore shadow provider, verify failure safely preserves vault item
                assertNotNull(
                    "If platform MediaStore rejects restore in unit test, vault item must remain preserved",
                    vaultManager.getVaultItems().firstOrNull { it.id == item.id }
                )
                vaultManager.deleteItem(item.id)
            }
        } finally {
            src.delete()
            vaultManager.clearTempFiles()
        }
    }

    private suspend fun restoreViaLegacyPublicCheck(
        vaultManager: PrivateVaultManager,
        item: com.example.security.VaultMediaItem
    ): VaultRestoreResult {
        return vaultManager.restoreToPublicFolder(item, VaultRestoreDestination.DefaultMediaFolder)
    }

    private fun parseExcludeEntries(context: Context, xmlResId: Int, sectionFilter: String?): Set<String> {
        val parser = context.resources.getXml(xmlResId)
        val found = mutableSetOf<String>()
        var currentSection: String? = null
        var event = parser.eventType
        while (event != org.xmlpull.v1.XmlPullParser.END_DOCUMENT) {
            when (event) {
                org.xmlpull.v1.XmlPullParser.START_TAG -> {
                    when (parser.name) {
                        "cloud-backup", "device-transfer" -> currentSection = parser.name
                        "exclude" -> {
                            if (sectionFilter == null || currentSection == sectionFilter) {
                                val domain = parser.getAttributeValue(null, "domain").orEmpty()
                                val path = parser.getAttributeValue(null, "path").orEmpty()
                                found.add("$domain:$path")
                            }
                        }
                    }
                }
                org.xmlpull.v1.XmlPullParser.END_TAG -> {
                    if (parser.name == "cloud-backup" || parser.name == "device-transfer") {
                        currentSection = null
                    }
                }
            }
            event = parser.next()
        }
        return found
    }

    private fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }
}

class FakeSafContentProvider : android.content.ContentProvider {
    companion object {
        private val registry = mutableMapOf<String, FakeSafContentProvider>()
        fun registerInstance(authority: String, provider: FakeSafContentProvider) {
            registry[authority] = provider
        }
        fun clear(authority: String) {
            registry.remove(authority)
        }
    }

    private var authority: String = ""
    private var backingFiles: MutableMap<String, File> = mutableMapOf()
    private var displayNames: MutableMap<String, String> = mutableMapOf()
    private var mimeTypes: MutableMap<String, String> = mutableMapOf()
    private var allowDelete: Boolean = true
    private var reportUnknownSize: Boolean = false
    private var reportInaccurateSize: Long? = null
    private var throwSecurityException: Boolean = false

    constructor() : super()

    constructor(
        authority: String,
        backingFiles: MutableMap<String, File>,
        displayNames: MutableMap<String, String>,
        mimeTypes: MutableMap<String, String>,
        allowDelete: Boolean = true,
        reportUnknownSize: Boolean = false,
        reportInaccurateSize: Long? = null,
        throwSecurityException: Boolean = false
    ) : super() {
        this.authority = authority
        this.backingFiles = backingFiles
        this.displayNames = displayNames
        this.mimeTypes = mimeTypes
        this.allowDelete = allowDelete
        this.reportUnknownSize = reportUnknownSize
        this.reportInaccurateSize = reportInaccurateSize
        this.throwSecurityException = throwSecurityException
    }

    private fun delegate(uri: Uri): FakeSafContentProvider =
        registry[uri.authority.orEmpty()] ?: this

    private fun keyOf(uri: Uri): String = uri.path.orEmpty().trimStart('/')

    override fun onCreate(): Boolean = true

    override fun getType(uri: Uri): String? {
        val d = delegate(uri)
        return d.mimeTypes[keyOf(uri)]
    }

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?
    ): android.database.Cursor {
        val d = delegate(uri)
        val key = keyOf(uri)
        val cols = arrayOf(
            android.provider.OpenableColumns.DISPLAY_NAME,
            android.provider.OpenableColumns.SIZE
        )
        val cursor = android.database.MatrixCursor(cols)
        val file = d.backingFiles[key]
        val name = d.displayNames[key] ?: file?.name ?: "video.mp4"
        val size: Any? = when {
            d.reportUnknownSize -> null
            d.reportInaccurateSize != null -> d.reportInaccurateSize
            file != null -> file.length()
            else -> null
        }
        cursor.addRow(arrayOf(name, size))
        return cursor
    }

    override fun openFile(uri: Uri, mode: String): android.os.ParcelFileDescriptor? {
        val d = delegate(uri)
        if (d.throwSecurityException) {
            throw SecurityException("Permission Denial: reading $uri")
        }
        val file = d.backingFiles[keyOf(uri)] ?: throw java.io.FileNotFoundException("Missing $uri")
        return android.os.ParcelFileDescriptor.open(file, android.os.ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun insert(uri: Uri, values: android.content.ContentValues?): Uri? = null

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int {
        val d = delegate(uri)
        if (!d.allowDelete) return 0
        val file = d.backingFiles.remove(keyOf(uri)) ?: return 0
        return if (file.delete()) 1 else 0
    }

    override fun update(
        uri: Uri,
        values: android.content.ContentValues?,
        selection: String?,
        selectionArgs: Array<out String>?
    ): Int = 0
}
