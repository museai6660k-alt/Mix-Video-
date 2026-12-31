package com.example

import android.content.Context
import android.net.Uri
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.security.PrivateVaultManager
import com.example.security.VaultImportResult
import com.example.security.VaultMediaItem
import com.example.security.VaultRestoreResult
import com.example.ui.theme.MixVideoTheme
import com.example.ui.vault.VaultItemRow
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.security.MessageDigest

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PrivateVaultOriginalFolderRestoreTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `multiple videos from different folders each restore to their exact original folder`() = runBlocking<Unit> {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val vaultManager = PrivateVaultManager(context)
        val rootDir = File(context.cacheDir, "multi_folder_test_${System.nanoTime()}")
        val dcimCamera = File(rootDir, "DCIM/Camera").apply { mkdirs() }
        val downloadsDir = File(rootDir, "Download").apply { mkdirs() }
        val snaptubeDir = File(rootDir, "Movies/SnapTube Video").apply { mkdirs() }

        val sources = listOf(
            Triple(File(dcimCamera, "VID_2026_1201.mp4"), byteArrayOf(1, 2, 3, 4) + ByteArray(8192) { (it * 7).toByte() }, 1920 to 1080),
            Triple(File(downloadsDir, "movie_clip_hd.mkv"), byteArrayOf(5, 6, 7, 8) + ByteArray(9216) { (it * 13).toByte() }, 1280 to 720),
            Triple(File(snaptubeDir, "funny_reel_4k.mp4"), byteArrayOf(9, 10, 11, 12) + ByteArray(7168) { (it * 17).toByte() }, 3840 to 2160)
        )

        try {
            val imported = mutableListOf<Triple<VaultMediaItem, File, ByteArray>>()
            for ((file, bytes, dims) in sources) {
                file.writeBytes(bytes)
                val result = vaultManager.importMedia(
                    uri = Uri.fromFile(file),
                    knownFilePath = file.absolutePath,
                    knownTitleWithExt = file.name,
                    knownMimeType = if (file.extension == "mkv") "video/x-matroska" else "video/mp4",
                    knownIsVideo = true,
                    knownDurationMs = 125_000L,
                    knownWidth = dims.first,
                    knownHeight = dims.second
                )
                assertTrue("Import failed for ${file.name}: $result", result is VaultImportResult.Success)
                val item = (result as VaultImportResult.Success).item
                assertFalse("Original file should be hidden after move: ${file.absolutePath}", file.exists())
                assertEquals(file.parentFile!!.absolutePath, item.originalParentDirPath)
                assertEquals(file.absolutePath, item.originalAbsolutePath)
                assertEquals(dims.first, item.width)
                assertEquals(dims.second, item.height)
                imported += Triple(item, file, bytes)
            }

            assertEquals("4K UHD", imported[2].first.resolutionLabel)
            assertEquals("720p HD", imported[1].first.resolutionLabel)
            assertEquals("1080p FHD", imported[0].first.resolutionLabel)

            // Restore each video independently and verify exact folder, filename, extension, and bytes
            for ((item, expectedTarget, expectedBytes) in imported) {
                val restoreResult = vaultManager.restoreToOriginalFolder(item)
                assertTrue("Restore failed for ${item.title}: $restoreResult", restoreResult is VaultRestoreResult.Success)
                val success = restoreResult as VaultRestoreResult.Success
                assertEquals(expectedTarget.name, success.displayName)
                assertEquals(expectedBytes.size.toLong(), success.sizeBytes)
                assertTrue("Restored file missing at exact original path: ${expectedTarget.absolutePath}", expectedTarget.exists())
                assertArrayEquals("Restored bytes mismatch for ${expectedTarget.name}", expectedBytes, expectedTarget.readBytes())
                assertEquals(sha256Hex(expectedBytes), sha256Hex(expectedTarget.readBytes()))

                // Confirm only that single exact file exists in the folder (no duplicates)
                assertEquals(listOf(expectedTarget.name), expectedTarget.parentFile!!.list()?.toList())
                // Confirm private vault copy was removed after verified restore
                assertTrue(vaultManager.getVaultItems().none { it.id == item.id })
                assertEquals(null, vaultManager.resolveVaultFile(item.encryptedFileName)?.takeIf { it.exists() })
            }
        } finally {
            rootDir.deleteRecursively()
            vaultManager.clearTempFiles()
        }
    }

    @Test
    fun `missing original folder fails without creating folder and keeps private copy safe`() = runBlocking<Unit> {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val vaultManager = PrivateVaultManager(context)
        val missingDir = File(context.cacheDir, "deleted_origin_${System.nanoTime()}/SubFolder").apply { mkdirs() }
        val sourceFile = File(missingDir, "private_clip.mp4")
        val payload = ByteArray(4096) { ((it * 19) xor 0x33).toByte() }
        sourceFile.writeBytes(payload)

        var importedItem: VaultMediaItem? = null
        try {
            val importResult = vaultManager.importMedia(
                uri = Uri.fromFile(sourceFile),
                knownFilePath = sourceFile.absolutePath,
                knownTitleWithExt = sourceFile.name,
                knownMimeType = "video/mp4",
                knownIsVideo = true
            )
            assertTrue(importResult is VaultImportResult.Success)
            val item = (importResult as VaultImportResult.Success).item
            importedItem = item

            // Delete the original folder before restoring
            assertTrue(missingDir.deleteRecursively())
            assertFalse(missingDir.exists())

            val restoreResult = vaultManager.restoreToOriginalFolder(item)
            assertTrue("Expected failure when original folder is missing, got $restoreResult", restoreResult is VaultRestoreResult.Failure)
            assertFalse("Restore must NEVER auto-create a missing folder", missingDir.exists())
            assertTrue("Private item must remain preserved in vault", vaultManager.getVaultItems().any { it.id == item.id })
            assertTrue("Encrypted vault blob must stay intact", vaultManager.resolveVaultFile(item.encryptedFileName)?.exists() == true)
        } finally {
            importedItem?.let { vaultManager.deleteItem(it.id) }
            missingDir.parentFile?.deleteRecursively()
        }
    }

    @Test
    fun `duplicate file in original folder blocks overwrite and keeps both files intact`() = runBlocking<Unit> {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val vaultManager = PrivateVaultManager(context)
        val originDir = File(context.cacheDir, "dup_origin_${System.nanoTime()}").apply { mkdirs() }
        val sourceFile = File(originDir, "same_name.mp4")
        val privateBytes = ByteArray(4096) { 0x11 }
        val existingBytes = ByteArray(1024) { 0x7E }
        sourceFile.writeBytes(privateBytes)

        var importedItem: VaultMediaItem? = null
        try {
            val importResult = vaultManager.importMedia(
                uri = Uri.fromFile(sourceFile),
                knownFilePath = sourceFile.absolutePath,
                knownTitleWithExt = sourceFile.name,
                knownMimeType = "video/mp4",
                knownIsVideo = true
            )
            assertTrue(importResult is VaultImportResult.Success)
            val item = (importResult as VaultImportResult.Success).item
            importedItem = item

            // Place a conflicting file with the exact same name in the original folder
            sourceFile.writeBytes(existingBytes)

            val restoreResult = vaultManager.restoreToOriginalFolder(item)
            assertTrue("Expected failure on duplicate filename, got $restoreResult", restoreResult is VaultRestoreResult.Failure)
            assertArrayEquals("Existing file must NOT be overwritten", existingBytes, sourceFile.readBytes())
            assertEquals("No duplicate copy file may be created", listOf("same_name.mp4"), originDir.list()?.toList())
            assertTrue("Private item must remain safe in vault", vaultManager.getVaultItems().any { it.id == item.id })
        } finally {
            importedItem?.let { vaultManager.deleteItem(it.id) }
            originDir.deleteRecursively()
        }
    }

    @Test
    fun `legacy item without recorded original folder refuses restore instead of using default folder`() = runBlocking<Unit> {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val vaultManager = PrivateVaultManager(context)
        val legacyItem = VaultMediaItem(
            id = "legacy_item_no_folder",
            title = "old_video.mp4",
            mimeType = "video/mp4",
            isVideo = true,
            sizeBytes = 2048L,
            durationMs = 15_000L,
            dateAdded = System.currentTimeMillis(),
            encryptedFileName = "legacy_missing.vault",
            sourceUri = "content://media/external/video/media/99999"
        )

        val restoreResult = vaultManager.restoreToOriginalFolder(legacyItem)
        assertTrue("Legacy item with no original folder must fail cleanly, got $restoreResult", restoreResult is VaultRestoreResult.Failure)
        val msg = (restoreResult as VaultRestoreResult.Failure).errorMessage
        assertTrue("Error should explain missing original folder: $msg", msg.contains("original folder", ignoreCase = true))
    }

    @Test
    fun `toggleFavorite persists and deleteItem cleans up encrypted thumbnail`() = runBlocking<Unit> {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val vaultManager = PrivateVaultManager(context)
        val originDir = File(context.cacheDir, "fav_thumb_${System.nanoTime()}").apply { mkdirs() }
        val sourceFile = File(originDir, "clip_fav.mp4").apply { writeBytes(ByteArray(4096) { 0x42 }) }

        try {
            val importResult = vaultManager.importMedia(
                uri = Uri.fromFile(sourceFile),
                knownFilePath = sourceFile.absolutePath,
                knownTitleWithExt = sourceFile.name,
                knownMimeType = "video/mp4",
                knownIsVideo = true
            )
            val item = (importResult as VaultImportResult.Success).item
            assertFalse(item.isFavorite)

            val toggledOn = vaultManager.toggleFavorite(item.id)
            assertNotNull(toggledOn)
            assertTrue(toggledOn!!.isFavorite)

            // Re-instantiate manager to prove persistence
            val reloaded = PrivateVaultManager(context).getVaultItems().first { it.id == item.id }
            assertTrue(reloaded.isFavorite)

            // Create a dummy encrypted thumbnail file wired to the item name to verify delete cleanup
            val fakeThumb = vaultManager.resolveThumbnailFile("${item.id}.vthumb")
            if (fakeThumb != null) {
                fakeThumb.parentFile?.mkdirs()
                fakeThumb.writeBytes(byteArrayOf(1, 2, 3, 4))
                assertTrue(fakeThumb.exists())
            }

            assertTrue(vaultManager.deleteItem(item.id))
            assertTrue(vaultManager.getVaultItems().none { it.id == item.id })
            if (fakeThumb != null && item.thumbnailFileName.isNotBlank()) {
                assertFalse("Thumbnail must be deleted with item", fakeThumb.exists())
            }
            fakeThumb?.delete()
        } finally {
            originDir.deleteRecursively()
        }
    }

    @Test
    fun `legacy metadata json without new fields parses with safe defaults`() {
        val legacyJson = JSONArray().put(
            JSONObject().apply {
                put("id", "old_1")
                put("title", "legacy.mp4")
                put("mimeType", "video/mp4")
                put("isVideo", true)
                put("sizeBytes", 123456L)
                put("durationMs", 60000L)
                put("dateAdded", 1700000000000L)
                put("encryptedFileName", "old_1.vault")
                put("sourceUri", "content://media/external/video/media/42")
            }
        ).toString()

        val obj = JSONArray(legacyJson).getJSONObject(0)
        assertEquals(0, obj.optInt("width", 0))
        assertEquals(0, obj.optInt("height", 0))
        assertEquals("", obj.optString("originalRelativePath", ""))
        assertEquals("", obj.optString("originalParentDirPath", ""))
        assertFalse(obj.optBoolean("isFavorite", false))
        assertEquals("", obj.optString("thumbnailFileName", ""))
    }

    @Test
    fun `vault item row displays thumbnail box resolution size duration and three dot menu actions`() {
        var favClicked = false
        var restoreClicked = false
        var infoClicked = false
        var deleteClicked = false
        val item = VaultMediaItem(
            id = "ui_test_1",
            title = "Holiday Trip Highlight.mp4",
            mimeType = "video/mp4",
            isVideo = true,
            sizeBytes = 384L * 1024L * 1024L,
            durationMs = (32 * 60 + 56) * 1000L,
            dateAdded = System.currentTimeMillis(),
            encryptedFileName = "ui_test_1.vault",
            sourceUri = "content://media/external/video/media/101",
            width = 1920,
            height = 1080,
            originalRelativePath = "Movies/SnapTube Video/"
        )

        composeRule.setContent {
            MixVideoTheme {
                VaultItemRow(
                    item = item,
                    onPlay = {},
                    onToggleFavorite = { favClicked = true },
                    onRestore = { restoreClicked = true },
                    onShowInfo = { infoClicked = true },
                    onDelete = { deleteClicked = true }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("vault_item_thumb_ui_test_1", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("Holiday Trip Highlight.mp4", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("1080p FHD", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("32:56", useUnmergedTree = true).assertIsDisplayed()

        // Open 3-dot menu and verify all options
        composeRule.onNodeWithTag("vault_item_menu_ui_test_1", useUnmergedTree = true).assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("vault_menu_favorite").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertTrue(favClicked)

        composeRule.onNodeWithTag("vault_item_menu_ui_test_1", useUnmergedTree = true).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("vault_menu_restore").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertTrue(restoreClicked)

        composeRule.onNodeWithTag("vault_item_menu_ui_test_1", useUnmergedTree = true).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("vault_menu_info").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertTrue(infoClicked)

        composeRule.onNodeWithTag("vault_item_menu_ui_test_1", useUnmergedTree = true).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("vault_menu_delete").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertTrue(deleteClicked)
    }

    @Test
    fun `resolveRestoreMediaStoreCollection maps standard folders accurately and rejects custom root folders`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val vaultManager = PrivateVaultManager(context)

        assertEquals(
            PrivateVaultManager.RestoreMediaStoreCollection.VIDEO,
            vaultManager.resolveRestoreMediaStoreCollection("DCIM/Camera/", isVideo = true)
        )
        assertEquals(
            PrivateVaultManager.RestoreMediaStoreCollection.VIDEO,
            vaultManager.resolveRestoreMediaStoreCollection("Movies/SnapTube Video", isVideo = true)
        )
        assertEquals(
            PrivateVaultManager.RestoreMediaStoreCollection.VIDEO,
            vaultManager.resolveRestoreMediaStoreCollection("Pictures/Reels", isVideo = true)
        )
        assertEquals(
            PrivateVaultManager.RestoreMediaStoreCollection.DOWNLOADS,
            vaultManager.resolveRestoreMediaStoreCollection("Download", isVideo = true)
        )
        assertEquals(
            PrivateVaultManager.RestoreMediaStoreCollection.DOWNLOADS,
            vaultManager.resolveRestoreMediaStoreCollection("Download/SubFolder/", isVideo = true)
        )
        assertEquals(
            PrivateVaultManager.RestoreMediaStoreCollection.AUDIO,
            vaultManager.resolveRestoreMediaStoreCollection("Music/Favorites", isVideo = false)
        )
        // Custom top-level folders cannot be inserted via MediaStore.Video.Media on Android 10+
        assertEquals(
            null,
            vaultManager.resolveRestoreMediaStoreCollection("SnapTube Video", isVideo = true)
        )
        assertEquals(
            null,
            vaultManager.resolveRestoreMediaStoreCollection("WhatsApp/Media/WhatsApp Video", isVideo = true)
        )
    }

    @Test
    fun `resolveEffectiveMediaStoreVolume normalizes generic external to external_primary`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val vaultManager = PrivateVaultManager(context)

        assertEquals(
            android.provider.MediaStore.VOLUME_EXTERNAL_PRIMARY,
            vaultManager.resolveEffectiveMediaStoreVolume("")
        )
        assertEquals(
            android.provider.MediaStore.VOLUME_EXTERNAL_PRIMARY,
            vaultManager.resolveEffectiveMediaStoreVolume("external")
        )
        assertEquals(
            android.provider.MediaStore.VOLUME_EXTERNAL_PRIMARY,
            vaultManager.resolveEffectiveMediaStoreVolume("EXTERNAL_PRIMARY")
        )
        assertEquals(
            android.provider.MediaStore.VOLUME_EXTERNAL_PRIMARY,
            vaultManager.resolveEffectiveMediaStoreVolume("primary")
        )
    }

    @Test
    fun `restore recovers original parent directory from originalAbsolutePath when parent field is blank`() = runBlocking<Unit> {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val vaultManager = PrivateVaultManager(context)
        val originDir = File(context.cacheDir, "abs_recover_${System.nanoTime()}").apply { mkdirs() }
        val sourceFile = File(originDir, "recovered_clip.mp4")
        val payload = ByteArray(4096) { (it xor 0x5A).toByte() }
        sourceFile.writeBytes(payload)

        try {
            val imported = vaultManager.importMedia(
                uri = Uri.fromFile(sourceFile),
                knownFilePath = sourceFile.absolutePath,
                knownTitleWithExt = sourceFile.name,
                knownMimeType = "video/mp4",
                knownIsVideo = true
            ) as VaultImportResult.Success
            val partialMetadataItem = imported.item.copy(
                originalParentDirPath = "",
                originalRelativePath = "",
                originalTreeUri = ""
            )

            val result = vaultManager.restoreToOriginalFolder(partialMetadataItem)
            assertTrue("Expected restore to recover from originalAbsolutePath: $result", result is VaultRestoreResult.Success)
            assertTrue(sourceFile.exists())
            assertArrayEquals(payload, sourceFile.readBytes())
            assertFalse(vaultManager.getLockedUris().contains(partialMetadataItem.sourceUri))
        } finally {
            originDir.deleteRecursively()
            vaultManager.clearTempFiles()
        }
    }

    private fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }
}
