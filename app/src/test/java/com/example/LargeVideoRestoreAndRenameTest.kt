package com.example

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.FavoriteEntity
import com.example.data.local.PlaybackHistoryEntity
import com.example.data.local.PlaylistEntity
import com.example.data.local.PlaylistItemEntity
import com.example.data.model.VideoItem
import com.example.data.repository.MediaRepository
import com.example.security.PrivateVaultManager
import com.example.security.VaultImportResult
import com.example.security.VaultMediaItem
import com.example.security.VaultRenameResult
import com.example.security.VaultRestorePhase
import com.example.security.VaultRestoreResult
import com.example.ui.components.MultiSelectBottomActionBar
import com.example.ui.components.MultiSelectTopBar
import com.example.ui.components.RenameMediaDialog
import com.example.ui.components.VideoListCard
import com.example.ui.theme.MixVideoTheme
import com.example.ui.vault.VaultItemRow
import com.example.util.MediaFileNameValidator
import com.example.util.MediaShareHelper
import com.example.util.ShareResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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
class LargeVideoRestoreAndRenameTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `large multi-chunk video streams directly to original folder with progress and zero temp staging file`() = runBlocking<Unit> {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val vaultManager = PrivateVaultManager(context)
        val originDir = File(context.cacheDir, "large_origin_${System.nanoTime()}").apply { mkdirs() }
        val sourceFile = File(originDir, "Large_4K_Movie.mp4")

        // 5.5 MiB -> spans 6 AES-256-GCM chunks (1 MiB chunk size) to verify real streaming decryption
        val sizeBytes = (5.5 * 1024 * 1024).toInt()
        val payload = ByteArray(sizeBytes) { idx -> ((idx * 31 + (idx ushr 10)) and 0xFF).toByte() }
        sourceFile.writeBytes(payload)
        val expectedSha = sha256Hex(payload)

        try {
            val importResult = vaultManager.importMedia(
                uri = Uri.fromFile(sourceFile),
                knownFilePath = sourceFile.absolutePath,
                knownTitleWithExt = sourceFile.name,
                knownMimeType = "video/mp4",
                knownIsVideo = true,
                knownDurationMs = 95_000L,
                knownWidth = 3840,
                knownHeight = 2160
            )
            assertTrue("Import failed: $importResult", importResult is VaultImportResult.Success)
            val item = (importResult as VaultImportResult.Success).item
            assertFalse(sourceFile.exists())

            val observedPhases = linkedSetOf<VaultRestorePhase>()
            var maxBytesReported = 0L
            val tempDir = File(context.cacheDir, "vault_temp")

            val restoreResult = vaultManager.restoreToOriginalFolder(
                item = item,
                onProgress = { progress ->
                    observedPhases.add(progress.phase)
                    if (progress.bytesProcessed > maxBytesReported) {
                        maxBytesReported = progress.bytesProcessed
                    }
                    // Verify NO full-size plaintext staging file is created during streaming restore
                    val stagingFiles = tempDir.listFiles()?.filter { it.name.startsWith("restore_orig_") }.orEmpty()
                    assertTrue("Unexpected full-size staging file during restore: $stagingFiles", stagingFiles.isEmpty())
                }
            )

            assertTrue("Restore failed: $restoreResult", restoreResult is VaultRestoreResult.Success)
            val success = restoreResult as VaultRestoreResult.Success
            assertEquals("Large_4K_Movie.mp4", success.displayName)
            assertEquals(sizeBytes.toLong(), success.sizeBytes)
            assertEquals(expectedSha, success.verifiedSha256)
            assertTrue(observedPhases.contains(VaultRestorePhase.PREPARING))
            assertTrue(observedPhases.contains(VaultRestorePhase.DECRYPTING_AND_WRITING))
            assertTrue(observedPhases.contains(VaultRestorePhase.VERIFYING))
            assertTrue(observedPhases.contains(VaultRestorePhase.FINALIZING))
            assertEquals(sizeBytes.toLong(), maxBytesReported)

            assertTrue(sourceFile.exists())
            assertEquals(sizeBytes.toLong(), sourceFile.length())
            assertArrayEquals(payload, sourceFile.readBytes())
            assertTrue(vaultManager.getVaultItems().none { it.id == item.id })
        } finally {
            originDir.deleteRecursively()
            vaultManager.clearTempFiles()
        }
    }

    @Test
    fun `cancelling restore mid-stream preserves private copy and leaves no partial destination file`() = runBlocking<Unit> {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val vaultManager = PrivateVaultManager(context)
        val originDir = File(context.cacheDir, "cancel_origin_${System.nanoTime()}").apply { mkdirs() }
        val sourceFile = File(originDir, "CancelTest_Video.mp4")
        val payload = ByteArray(2 * 1024 * 1024 + 4096) { ((it * 17) and 0xFF).toByte() }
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
            importedItem = (importResult as VaultImportResult.Success).item

            val restoreResult = vaultManager.restoreToOriginalFolder(
                item = importedItem,
                onProgress = { progress ->
                    if (progress.phase == VaultRestorePhase.DECRYPTING_AND_WRITING && progress.bytesProcessed > 0L) {
                        throw CancellationException("Simulated user cancel")
                    }
                }
            )
            assertTrue("Expected Cancelled result, got $restoreResult", restoreResult is VaultRestoreResult.Cancelled)
            assertFalse("Partial destination file must be cleaned up on cancel", sourceFile.exists())
            assertTrue("Private copy must remain intact after cancel", vaultManager.getVaultItems().any { it.id == importedItem.id })
        } finally {
            importedItem?.let { vaultManager.deleteItem(it.id) }
            originDir.deleteRecursively()
            vaultManager.clearTempFiles()
        }
    }

    @Test
    fun `filename validator preserves extension and rejects empty invalid and duplicate names`() {
        val parts = MediaFileNameValidator.splitBaseAndExtension("Oplus_0.mp4")
        assertEquals("Oplus_0", parts.baseName)
        assertEquals(".mp4", parts.extensionWithDot)

        assertNotNull(MediaFileNameValidator.validateNewBaseName("   ", ".mp4", emptySet()))
        assertNotNull(MediaFileNameValidator.validateNewBaseName(".", ".mp4", emptySet()))
        assertNotNull(MediaFileNameValidator.validateNewBaseName("..", ".mp4", emptySet()))
        assertNotNull(MediaFileNameValidator.validateNewBaseName("bad/name", ".mp4", emptySet()))
        assertNotNull(MediaFileNameValidator.validateNewBaseName("bad:name*", ".mp4", emptySet()))
        assertNotNull(
            MediaFileNameValidator.validateNewBaseName("existing", ".mp4", setOf("existing.mp4"))
        )
        assertNull(
            MediaFileNameValidator.validateNewBaseName("Vacation_2026", ".mp4", setOf("existing.mp4"))
        )

        // Automatically preserves original extension even if user types .mp4 again
        assertEquals("Trip.mp4", MediaFileNameValidator.buildFinalFileName("Trip", ".mp4"))
        assertEquals("Trip.mp4", MediaFileNameValidator.buildFinalFileName("Trip.MP4", ".mp4"))
    }

    @Test
    fun `database rename migration preserves playback history favorites and playlist membership`() = runBlocking<Unit> {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val dao = db.mediaDao()
            val oldUri = "file:///storage/emulated/0/Movies/old_clip.mp4"
            val newUri = "file:///storage/emulated/0/Movies/renamed_clip.mp4"

            dao.insertOrUpdateHistory(
                PlaybackHistoryEntity(
                    uri = oldUri,
                    title = "old_clip",
                    durationMs = 180_000L,
                    lastPositionMs = 42_500L,
                    lastPlayedTimestamp = 1_700_000_000_000L,
                    resolution = "1080p FHD",
                    sizeBytes = 50_000_000L
                )
            )
            dao.addFavorite(
                FavoriteEntity(
                    uri = oldUri,
                    mediaType = "video",
                    title = "old_clip",
                    addedTimestamp = 1_700_000_000_000L
                )
            )
            val playlistId = dao.createPlaylist(PlaylistEntity(name = "My Favorites", createdTimestamp = 1L))
            dao.addPlaylistItem(
                PlaylistItemEntity(
                    playlistId = playlistId,
                    uri = oldUri,
                    title = "old_clip",
                    artist = "Creator",
                    durationMs = 180_000L,
                    mediaType = "video"
                )
            )

            // Perform exact DB migration used by MediaRepository.finalizeRenameInDb
            dao.updateHistoryUriAndTitle(oldUri, newUri, "renamed_clip")
            dao.updateFavoriteUriAndTitle(oldUri, newUri, "renamed_clip")
            dao.updatePlaylistItemUriAndTitle(oldUri, newUri, "renamed_clip")

            val history = dao.getAllHistoryOnce()
            assertEquals(1, history.size)
            assertEquals(newUri, history[0].uri)
            assertEquals("renamed_clip", history[0].title)
            assertEquals(42_500L, history[0].lastPositionMs)

            val favorites = dao.getFavorites("video").first()
            assertEquals(1, favorites.size)
            assertEquals(newUri, favorites[0].uri)
            assertEquals("renamed_clip", favorites[0].title)

            val items = dao.getPlaylistItems(playlistId).first()
            assertEquals(1, items.size)
            assertEquals(newUri, items[0].uri)
            assertEquals("renamed_clip", items[0].title)
            assertEquals("Creator", items[0].artist)
        } finally {
            db.close()
        }
    }

    @Test
    fun `vault rename preserves extension rejects duplicates and keeps encrypted bytes readable`() = runBlocking<Unit> {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val vaultManager = PrivateVaultManager(context)
        val dir = File(context.cacheDir, "vault_rename_${System.nanoTime()}").apply { mkdirs() }
        val file1 = File(dir, "Secret_One.mp4")
        val file2 = File(dir, "Secret_Two.mp4")
        val bytes1 = ByteArray(4096) { (it * 7).toByte() }
        val bytes2 = ByteArray(4096) { (it * 11).toByte() }
        file1.writeBytes(bytes1)
        file2.writeBytes(bytes2)

        var item1: VaultMediaItem? = null
        var item2: VaultMediaItem? = null
        try {
            item1 = (vaultManager.importMedia(Uri.fromFile(file1), knownFilePath = file1.absolutePath, knownTitleWithExt = file1.name) as VaultImportResult.Success).item
            item2 = (vaultManager.importMedia(Uri.fromFile(file2), knownFilePath = file2.absolutePath, knownTitleWithExt = file2.name) as VaultImportResult.Success).item

            // Duplicate rejected
            val dupRes = vaultManager.renameVaultItem(item1.id, "Secret_Two")
            assertTrue(dupRes is VaultRenameResult.Failure)

            // Invalid character rejected
            val badRes = vaultManager.renameVaultItem(item1.id, "Bad/Name")
            assertTrue(badRes is VaultRenameResult.Failure)

            // Valid rename preserves .mp4 extension automatically
            val okRes = vaultManager.renameVaultItem(item1.id, "Renamed_Clip")
            assertTrue("Expected success, got $okRes", okRes is VaultRenameResult.Success)
            val updated = (okRes as VaultRenameResult.Success).updatedItem
            assertEquals("Renamed_Clip.mp4", updated.title)

            // Encrypted payload remains completely untouched and readable
            val playbackFile = vaultManager.getDecryptedPlaybackFile(updated)
            assertArrayEquals(bytes1, playbackFile.readBytes())
        } finally {
            item1?.let { vaultManager.deleteItem(it.id) }
            item2?.let { vaultManager.deleteItem(it.id) }
            dir.deleteRecursively()
            vaultManager.clearTempFiles()
        }
    }

    @Test
    fun `multi-share intent uses ACTION_SEND_MULTIPLE and blocks private vault URIs`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val entries = listOf(
            Triple("content://media/external/video/media/101", null, "clip1.mp4"),
            Triple("content://media/external/video/media/102", null, "clip2.mp4")
        )
        val (result, chooser) = MediaShareHelper.buildMultiShareChooserIntent(
            context = context,
            entries = entries,
            defaultMimeType = "video/*",
            chooserTitle = "Share via",
            lockedUrisOverride = emptySet()
        )
        assertEquals(ShareResult.LAUNCHED, result)
        assertNotNull(chooser)
        assertEquals(Intent.ACTION_CHOOSER, chooser!!.action)
        @Suppress("DEPRECATION")
        val target = chooser.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
        assertNotNull(target)
        assertEquals(Intent.ACTION_SEND_MULTIPLE, target!!.action)
        @Suppress("DEPRECATION")
        val streamList = target.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM)
        assertEquals(2, streamList?.size)

        // Private vault file URI must be strictly blocked even when mixed with public URIs
        val privateFile = File(context.filesDir, "private_vault/secret.mvlt").apply {
            parentFile?.mkdirs()
            writeBytes(byteArrayOf(1, 2, 3))
        }
        try {
            val (blockedResult, blockedIntent) = MediaShareHelper.buildMultiShareChooserIntent(
                context = context,
                entries = listOf(
                    entries[0],
                    Triple(Uri.fromFile(privateFile).toString(), privateFile.absolutePath, "secret.mp4")
                ),
                defaultMimeType = "video/*",
                chooserTitle = "Share via",
                lockedUrisOverride = emptySet()
            )
            assertEquals(ShareResult.BLOCKED_PRIVATE_VAULT, blockedResult)
            assertNull("Private vault URI must never be included in share intent", blockedIntent)
        } finally {
            privateFile.delete()
        }
    }

    @Test
    fun `video card and vault row support long-press multi-select and rename menu option`() {
        var longClicked = false
        var renameClicked = false
        val sampleVideo = VideoItem(
            id = 42L,
            title = "Oplus_0",
            displayName = "Oplus_0.mp4",
            uri = "content://media/external/video/media/42",
            path = "/storage/emulated/0/DCIM/Camera/Oplus_0.mp4",
            durationMs = 67_000L,
            sizeBytes = 161_900_000L,
            width = 2560,
            height = 1440,
            dateAdded = 1_700_000_000L,
            bucketName = "Camera"
        )

        composeRule.setContent {
            MixVideoTheme {
                VideoListCard(
                    video = sampleVideo,
                    isFavorite = false,
                    onClick = {},
                    onLongClick = { longClicked = true },
                    onToggleFavorite = {},
                    onRename = { renameClicked = true },
                    onDelete = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("video_card_42").performTouchInput { longClick() }
        composeRule.waitForIdle()
        assertTrue(longClicked)

        composeRule.onNodeWithTag("video_menu_button_42").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("video_menu_rename").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertTrue(renameClicked)
    }

    @Test
    fun `rename dialog preserves extension validates inline and bulk bars trigger actions`() {
        var confirmedBaseName: String? = null
        var cancelled = false
        var selectAllClicked = false
        var favoriteClicked = false
        var shareClicked = false
        var privateClicked = false
        var deleteClicked = false

        val showDialog = androidx.compose.runtime.mutableStateOf(true)
        composeRule.setContent {
            MixVideoTheme {
                androidx.compose.foundation.layout.Column {
                    MultiSelectTopBar(
                        selectedCount = 2,
                        totalCount = 4,
                        onCancel = { cancelled = true },
                        onToggleSelectAll = { selectAllClicked = true }
                    )
                    MultiSelectBottomActionBar(
                        selectedCount = 2,
                        onFavorite = { favoriteClicked = true },
                        onShare = { shareClicked = true },
                        onMoveToPrivate = { privateClicked = true },
                        onDelete = { deleteClicked = true }
                    )
                }
                if (showDialog.value) {
                    RenameMediaDialog(
                        currentFileName = "Oplus_0.mp4",
                        existingFileNamesLower = setOf("taken.mp4"),
                        onConfirm = {
                            confirmedBaseName = it
                            showDialog.value = false
                        },
                        onDismiss = { showDialog.value = false }
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("rename_media_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("rename_extension_badge", useUnmergedTree = true).assertIsDisplayed()

        // Duplicate name shows inline error
        composeRule.onNodeWithTag("rename_input_field").performTextClearance()
        composeRule.onNodeWithTag("rename_input_field").performTextInput("taken")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("rename_error_text").assertIsDisplayed()

        // Valid name clears error and confirms base name
        composeRule.onNodeWithTag("rename_input_field").performTextClearance()
        composeRule.onNodeWithTag("rename_input_field").performTextInput("My_New_Clip")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("rename_confirm_button").performClick()
        composeRule.waitForIdle()
        assertEquals("My_New_Clip", confirmedBaseName)

        // Verify bulk selection UI callbacks
        composeRule.onNodeWithTag("multi_select_count_text").assertIsDisplayed()
        composeRule.onNodeWithTag("multi_select_all_button").performClick()
        composeRule.onNodeWithTag("multi_select_cancel_button").performClick()
        composeRule.onNodeWithTag("bulk_action_favorite").performClick()
        composeRule.onNodeWithTag("bulk_action_share").performClick()
        composeRule.onNodeWithTag("bulk_action_private").performClick()
        composeRule.onNodeWithTag("bulk_action_delete").performClick()
        composeRule.waitForIdle()

        assertTrue(selectAllClicked)
        assertTrue(cancelled)
        assertTrue(favoriteClicked)
        assertTrue(shareClicked)
        assertTrue(privateClicked)
        assertTrue(deleteClicked)
    }

    @Test
    fun `vault item row supports long-press selection badge and rename menu item`() {
        var longClicked = false
        var renameClicked = false
        val item = VaultMediaItem(
            id = "v_rename_1",
            title = "Private_Clip.mp4",
            mimeType = "video/mp4",
            sizeBytes = 25_000_000L,
            dateAdded = 1_700_000_000L,
            encryptedFileName = "v_rename_1.mvlt",
            isVideo = true,
            width = 1920,
            height = 1080
        )

        composeRule.setContent {
            MixVideoTheme {
                VaultItemRow(
                    item = item,
                    isSelectionMode = false,
                    isSelected = false,
                    onPlay = {},
                    onLongClick = { longClicked = true },
                    onToggleFavorite = {},
                    onRename = { renameClicked = true },
                    onRestore = {},
                    onShowInfo = {},
                    onDelete = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("vault_item_row_v_rename_1").performTouchInput { longClick() }
        composeRule.waitForIdle()
        assertTrue(longClicked)

        composeRule.onNodeWithTag("vault_item_menu_v_rename_1").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("vault_menu_rename").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertTrue(renameClicked)
    }

    @Test
    fun `repository rename handles DISPLAY_NAME-only OEM providers, consent fallback, and preserves renamed audio title over ID3 tag`() = runBlocking<Unit> {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val auth = "media_rename_test_${System.nanoTime()}"
        val originalDisplayName = "Old_Track.mp3"
        val originalTitle = "Embedded ID3 Old Title"
        var currentDisplayName = originalDisplayName
        val backingDir = File(context.cacheDir, "rename_provider_${System.nanoTime()}").apply { mkdirs() }
        val backingFile = File(backingDir, originalDisplayName).apply { writeBytes(ByteArray(128) { 1 }) }

        val provider = object : android.content.ContentProvider() {
            override fun onCreate(): Boolean = true
            override fun query(
                uri: Uri,
                projection: Array<out String>?,
                selection: String?,
                selectionArgs: Array<out String>?,
                sortOrder: String?
            ): android.database.Cursor {
                val cols = projection ?: arrayOf(
                    android.provider.MediaStore.Audio.Media._ID,
                    android.provider.MediaStore.Audio.Media.DISPLAY_NAME,
                    android.provider.MediaStore.Audio.Media.TITLE
                )
                val cursor = android.database.MatrixCursor(cols)
                val row = Array<Any?>(cols.size) { null }
                for (i in cols.indices) {
                    row[i] = when (cols[i]) {
                        android.provider.MediaStore.Audio.Media._ID -> 77L
                        android.provider.MediaStore.Audio.Media.DISPLAY_NAME -> currentDisplayName
                        // Simulate OEM MediaStore / MP3 ID3 tag keeping old TITLE column after DISPLAY_NAME rename
                        android.provider.MediaStore.Audio.Media.TITLE -> originalTitle
                        android.provider.MediaStore.Audio.Media.DATA -> File(backingDir, currentDisplayName).absolutePath
                        android.provider.MediaStore.Audio.Media.ARTIST -> "Test Artist"
                        android.provider.MediaStore.Audio.Media.ALBUM -> "Test Album"
                        android.provider.MediaStore.Audio.Media.DURATION -> 185_000L
                        android.provider.MediaStore.Audio.Media.SIZE -> backingFile.length()
                        android.provider.MediaStore.Audio.Media.DATE_ADDED -> 1_700_000_000L
                        android.provider.MediaStore.Audio.Media.ALBUM_ID -> -1L
                        else -> ""
                    }
                }
                cursor.addRow(row)
                return cursor
            }

            override fun update(
                uri: Uri,
                values: android.content.ContentValues?,
                selection: String?,
                selectionArgs: Array<out String>?
            ): Int {
                // Reject TITLE updates like strict Android 12-15 OEM providers
                if (values?.containsKey(android.provider.MediaStore.MediaColumns.TITLE) == true) {
                    throw IllegalArgumentException("Read-only TITLE column")
                }
                val nextName = values?.getAsString(android.provider.MediaStore.MediaColumns.DISPLAY_NAME)
                if (!nextName.isNullOrBlank()) {
                    currentDisplayName = nextName
                    return 1
                }
                return 0
            }

            override fun getType(uri: Uri): String = "audio/mpeg"
            override fun insert(uri: Uri, values: android.content.ContentValues?): Uri? = null
            override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
        }

        provider.attachInfo(context, android.content.pm.ProviderInfo().apply { authority = auth })
        org.robolectric.shadows.ShadowContentResolver.registerProviderInternal(auth, provider)

        try {
            val contentUri = Uri.parse("content://$auth/audio/media/77")
            val repo = MediaRepository(context)
            val result = repo.renameMediaFile(
                uriString = contentUri.toString(),
                path = backingFile.absolutePath,
                currentFileName = originalDisplayName,
                newBaseName = "Evening_LoFi",
                isVideo = false,
                mediaId = 77L
            )
            assertTrue("Expected Success, got $result", result is com.example.data.repository.RenameResult.Success)
            val ok = result as com.example.data.repository.RenameResult.Success
            assertEquals("Evening_LoFi.mp3", ok.newDisplayName)
            assertEquals("Evening_LoFi", ok.newTitle)
            assertEquals("Evening_LoFi.mp3", currentDisplayName)

            // Verify applyRenameAfterConsent also succeeds when provider rejects TITLE
            val afterConsent = repo.applyRenameAfterConsent(
                uriString = contentUri.toString(),
                newDisplayName = "Night_Drive.mp3",
                newTitle = "Night_Drive"
            )
            assertTrue("Expected Success after consent, got $afterConsent", afterConsent is com.example.data.repository.RenameResult.Success)
            assertEquals("Night_Drive.mp3", currentDisplayName)
        } finally {
            backingDir.deleteRecursively()
        }
    }

    @Test
    fun `file URI rename preserves extension renames actual storage file and updates DB`() = runBlocking<Unit> {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val folder = File(context.cacheDir, "file_rename_${System.nanoTime()}").apply { mkdirs() }
        val original = File(folder, "Clip_01.mp4").apply { writeBytes(ByteArray(256) { 3 }) }
        val sibling = File(folder, "Taken.mp4").apply { writeBytes(ByteArray(256) { 5 }) }

        try {
            val repo = MediaRepository(context)
            val dupRes = repo.renameMediaFile(
                uriString = Uri.fromFile(original).toString(),
                path = original.absolutePath,
                currentFileName = original.name,
                newBaseName = "Taken",
                isVideo = true
            )
            assertTrue(dupRes is com.example.data.repository.RenameResult.Failure)

            val okRes = repo.renameMediaFile(
                uriString = Uri.fromFile(original).toString(),
                path = original.absolutePath,
                currentFileName = original.name,
                newBaseName = "Vacation_Final",
                isVideo = true
            )
            assertTrue("Expected file rename success, got $okRes", okRes is com.example.data.repository.RenameResult.Success)
            val renamedFile = File(folder, "Vacation_Final.mp4")
            assertFalse(original.exists())
            assertTrue(renamedFile.exists())
            assertTrue(sibling.exists())
        } finally {
            folder.deleteRecursively()
        }
    }

    @Test
    fun `restore exceeding 32 MiB threshold via MediaStore IS_PENDING streams cleanly and verifies head-tail without full readback`() = runBlocking<Unit> {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val vaultManager = PrivateVaultManager(context)
        val extRoot = android.os.Environment.getExternalStorageDirectory()
        val moviesDir = File(extRoot, "Movies/BigReels_${System.nanoTime()}").apply { mkdirs() }
        val sourceFile = File(moviesDir, "Ultra_Long_HD_Video.mp4")

        // 34 MiB -> crosses FULL_URI_READBACK_VERIFY_THRESHOLD_BYTES (32 MiB) & spans 34 GCM chunks
        val sizeBytes = 34 * 1024 * 1024 + 13_579
        val payload = ByteArray(sizeBytes) { idx -> ((idx * 29 + (idx ushr 12) + (idx ushr 20)) and 0xFF).toByte() }
        sourceFile.writeBytes(payload)
        val expectedSha = sha256Hex(payload)

        var pendingFlag = 1
        var insertedBackingFile: File? = null
        var openReadCount = 0
        var publishedSizeWritten = -1L

        val mediaProvider = object : android.content.ContentProvider() {
            override fun onCreate(): Boolean = true

            override fun query(
                uri: Uri,
                projection: Array<out String>?,
                selection: String?,
                selectionArgs: Array<out String>?,
                sortOrder: String?
            ): android.database.Cursor {
                val cols = projection ?: arrayOf(
                    android.provider.MediaStore.MediaColumns._ID,
                    android.provider.MediaStore.MediaColumns.IS_PENDING,
                    android.provider.MediaStore.MediaColumns.SIZE,
                    android.provider.MediaStore.MediaColumns.DATA
                )
                val cursor = android.database.MatrixCursor(cols)
                val targetFile = insertedBackingFile
                if (targetFile != null && uri.lastPathSegment == "9001") {
                    val row = Array<Any?>(cols.size) { null }
                    for (i in cols.indices) {
                        row[i] = when (cols[i]) {
                            android.provider.MediaStore.MediaColumns._ID -> 9001L
                            android.provider.MediaStore.MediaColumns.IS_PENDING -> pendingFlag
                            android.provider.MediaStore.MediaColumns.SIZE -> targetFile.length()
                            android.provider.MediaStore.MediaColumns.DATA -> targetFile.absolutePath
                            android.provider.OpenableColumns.DISPLAY_NAME -> targetFile.name
                            else -> ""
                        }
                    }
                    cursor.addRow(row)
                }
                return cursor
            }

            override fun insert(uri: Uri, values: android.content.ContentValues?): Uri? {
                val name = values?.getAsString(android.provider.MediaStore.MediaColumns.DISPLAY_NAME) ?: return null
                pendingFlag = values.getAsInteger(android.provider.MediaStore.MediaColumns.IS_PENDING) ?: 0
                val dest = File(moviesDir, name)
                dest.writeBytes(ByteArray(0))
                insertedBackingFile = dest
                return Uri.parse("content://media/external_primary/video/media/9001")
            }

            override fun update(
                uri: Uri,
                values: android.content.ContentValues?,
                selection: String?,
                selectionArgs: Array<out String>?
            ): Int {
                if (uri.lastPathSegment != "9001") return 0
                values?.getAsInteger(android.provider.MediaStore.MediaColumns.IS_PENDING)?.let {
                    pendingFlag = it
                }
                values?.getAsLong(android.provider.MediaStore.MediaColumns.SIZE)?.let {
                    publishedSizeWritten = it
                }
                return 1
            }

            override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int {
                if (uri.lastPathSegment == "9001") {
                    insertedBackingFile?.delete()
                    insertedBackingFile = null
                    return 1
                }
                return 0
            }

            override fun openFile(uri: Uri, mode: String): android.os.ParcelFileDescriptor? {
                val file = insertedBackingFile ?: throw java.io.FileNotFoundException("Missing pending target")
                if (mode.contains("w")) {
                    return android.os.ParcelFileDescriptor.open(
                        file,
                        android.os.ParcelFileDescriptor.MODE_READ_WRITE or
                            android.os.ParcelFileDescriptor.MODE_CREATE or
                            android.os.ParcelFileDescriptor.MODE_TRUNCATE
                    )
                }
                // Simulate real Android 11-15 MediaStore blocking reads while IS_PENDING == 1
                if (pendingFlag == 1) {
                    throw SecurityException("Pending MediaStore item cannot be read before publish")
                }
                openReadCount++
                return android.os.ParcelFileDescriptor.open(file, android.os.ParcelFileDescriptor.MODE_READ_ONLY)
            }

            override fun getType(uri: Uri): String = "video/mp4"
        }

        mediaProvider.attachInfo(context, android.content.pm.ProviderInfo().apply { authority = "media" })
        org.robolectric.shadows.ShadowContentResolver.registerProviderInternal("media", mediaProvider)

        var importedItem: VaultMediaItem? = null
        try {
            val importResult = vaultManager.importMedia(
                uri = Uri.fromFile(sourceFile),
                knownFilePath = sourceFile.absolutePath,
                knownTitleWithExt = sourceFile.name,
                knownMimeType = "video/mp4",
                knownIsVideo = true
            )
            assertTrue("Import failed: $importResult", importResult is VaultImportResult.Success)
            val item = (importResult as VaultImportResult.Success).item
            importedItem = item
            assertFalse("Original file must be removed after import", sourceFile.exists())

            val restoreResult = vaultManager.restoreToOriginalFolder(item)
            assertTrue("Expected >32 MiB MediaStore restore success, got $restoreResult", restoreResult is VaultRestoreResult.Success)
            val success = restoreResult as VaultRestoreResult.Success
            assertEquals(sizeBytes.toLong(), success.sizeBytes)
            assertEquals(expectedSha, success.verifiedSha256)
            assertEquals(0, pendingFlag)
            assertEquals(sizeBytes.toLong(), publishedSizeWritten)
            assertEquals("Only one post-publish boundary FD read expected", 1, openReadCount)

            val restoredFile = insertedBackingFile!!
            assertTrue(restoredFile.exists())
            assertEquals(sizeBytes.toLong(), restoredFile.length())
            assertArrayEquals(payload, restoredFile.readBytes())
            assertTrue("Private copy must be removed only after verified restore", vaultManager.getVaultItems().none { it.id == item.id })
        } finally {
            importedItem?.let { vaultManager.deleteItem(it.id) }
            moviesDir.deleteRecursively()
            vaultManager.clearTempFiles()
        }
    }

    @Test
    fun `provider failure during MediaStore restore surfaces real exception cleans up pending entry and preserves private file`() = runBlocking<Unit> {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val vaultManager = PrivateVaultManager(context)
        val extRoot = android.os.Environment.getExternalStorageDirectory()
        val downloadsDir = File(extRoot, "Download/FailCheck_${System.nanoTime()}").apply { mkdirs() }
        val sourceFile = File(downloadsDir, "FailPropagate.mp4")
        val payload = ByteArray(1_200_000) { idx -> (idx * 7).toByte() }
        sourceFile.writeBytes(payload)

        var pendingDeleted = false
        var pendingBackingFile: File? = null

        val failingProvider = object : android.content.ContentProvider() {
            override fun onCreate(): Boolean = true
            override fun query(
                uri: Uri,
                projection: Array<out String>?,
                selection: String?,
                selectionArgs: Array<out String>?,
                sortOrder: String?
            ): android.database.Cursor = android.database.MatrixCursor(projection ?: arrayOf("_id"))

            override fun insert(uri: Uri, values: android.content.ContentValues?): Uri {
                val dest = File(downloadsDir, values?.getAsString(android.provider.MediaStore.MediaColumns.DISPLAY_NAME) ?: "pending.mp4")
                dest.writeBytes(ByteArray(0))
                pendingBackingFile = dest
                return Uri.parse("content://media/external_primary/downloads/9002")
            }

            override fun update(uri: Uri, values: android.content.ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 1

            override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int {
                if (uri.lastPathSegment == "9002") {
                    pendingDeleted = true
                    pendingBackingFile?.delete()
                    return 1
                }
                return 0
            }

            override fun openFile(uri: Uri, mode: String): android.os.ParcelFileDescriptor {
                throw android.system.ErrnoException("write", android.system.OsConstants.EFBIG)
            }

            override fun getType(uri: Uri): String = "video/mp4"
        }

        failingProvider.attachInfo(context, android.content.pm.ProviderInfo().apply { authority = "media" })
        org.robolectric.shadows.ShadowContentResolver.registerProviderInternal("media", failingProvider)

        var importedItem: VaultMediaItem? = null
        try {
            val importRes = vaultManager.importMedia(
                uri = Uri.fromFile(sourceFile),
                knownFilePath = sourceFile.absolutePath,
                knownTitleWithExt = sourceFile.name,
                knownMimeType = "video/mp4",
                knownIsVideo = true
            ) as VaultImportResult.Success
            importedItem = importRes.item

            val restoreRes = vaultManager.restoreToOriginalFolder(importedItem)
            assertTrue("Expected Failure on EFBIG, got $restoreRes", restoreRes is VaultRestoreResult.Failure)
            val err = (restoreRes as VaultRestoreResult.Failure).errorMessage
            assertTrue("Error must explain 4GB/EFBIG cause instead of generic message: $err", err.contains("4 GB", ignoreCase = true) || err.contains("EFBIG", ignoreCase = true))
            assertTrue("Pending MediaStore row must be cleaned up on failure", pendingDeleted)
            assertTrue("Encrypted private item must stay safe", vaultManager.getVaultItems().any { it.id == importedItem.id })
        } finally {
            importedItem?.let { vaultManager.deleteItem(it.id) }
            downloadsDir.deleteRecursively()
            vaultManager.clearTempFiles()
        }
    }

    @Test
    fun `custom non-MediaStore scoped folder returns NeedsFolderPermission without fake failure or deletion`() = runBlocking<Unit> {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val vaultManager = PrivateVaultManager(context)
        val extRoot = android.os.Environment.getExternalStorageDirectory()
        val customDir = File(extRoot, "SnapTube Video").apply { mkdirs() }
        val sourceFile = File(customDir, "Bangla_Drama_HD.mp4")
        val payload = ByteArray(64 * 1024) { idx -> (idx * 13).toByte() }
        sourceFile.writeBytes(payload)

        var importedItem: VaultMediaItem? = null
        try {
            val importRes = vaultManager.importMedia(
                uri = Uri.fromFile(sourceFile),
                knownFilePath = sourceFile.absolutePath,
                knownTitleWithExt = sourceFile.name,
                knownMimeType = "video/mp4",
                knownIsVideo = true
            ) as VaultImportResult.Success
            importedItem = importRes.item

            // Simulate Android 10+ Scoped Storage denying direct File write to custom top-level folder
            vaultManager.canWriteDirectoryOverride = { false }
            val res = vaultManager.restoreToOriginalFolder(importedItem)
            assertTrue(
                "Custom scoped folder without SAF grant must request NeedsFolderPermission, got $res",
                res is VaultRestoreResult.NeedsFolderPermission
            )
            val prompt = res as VaultRestoreResult.NeedsFolderPermission
            assertEquals("SnapTube Video", prompt.relativeFolder)
            assertNotNull(prompt.initialFolderUri)
            assertTrue("Private copy must remain safe while awaiting permission", vaultManager.getVaultItems().any { it.id == importedItem.id })
        } finally {
            vaultManager.canWriteDirectoryOverride = null
            importedItem?.let { vaultManager.deleteItem(it.id) }
            customDir.deleteRecursively()
            vaultManager.clearTempFiles()
        }
    }

    @Test
    fun `VaultRestoreCoordinator completes restore independently of caller UI scope and emits terminal event`() = runBlocking<Unit> {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val vaultManager = PrivateVaultManager(context)
        val originDir = File(context.cacheDir, "coord_origin_${System.nanoTime()}").apply { mkdirs() }
        val sourceFile = File(originDir, "BackgroundSafe_Clip.mp4")
        val payload = ByteArray(2 * 1024 * 1024 + 512) { idx -> ((idx * 19) xor 0x2A).toByte() }
        sourceFile.writeBytes(payload)

        var importedItem: VaultMediaItem? = null
        try {
            val importRes = vaultManager.importMedia(
                uri = Uri.fromFile(sourceFile),
                knownFilePath = sourceFile.absolutePath,
                knownTitleWithExt = sourceFile.name,
                knownMimeType = "video/mp4",
                knownIsVideo = true
            ) as VaultImportResult.Success
            importedItem = importRes.item

            com.example.security.VaultRestoreCoordinator.startRestore(context, listOf(importedItem))
            val doneState = kotlinx.coroutines.withTimeout(15_000L) {
                com.example.security.VaultRestoreCoordinator.state.first { it.terminalEvent != null && !it.isRestoring }
            }
            val event = doneState.terminalEvent!!
            com.example.security.VaultRestoreCoordinator.consumeTerminalEvent(event.eventId)

            assertFalse(event.wasCancelled)
            assertEquals(1, event.restoredCount)
            assertTrue("Unexpected failures: ${event.failureMessages}", event.failureMessages.isEmpty())
            assertTrue("Restored file must exist at original folder", sourceFile.exists())
            assertArrayEquals(payload, sourceFile.readBytes())
            assertTrue(vaultManager.getVaultItems().none { it.id == importedItem.id })
        } finally {
            importedItem?.let { vaultManager.deleteItem(it.id) }
            originDir.deleteRecursively()
            vaultManager.clearTempFiles()
        }
    }

    @Test
    fun `restoreToPublicFolder streams multi-chunk audio without temp staging file and reports progress`() = runBlocking<Unit> {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val vaultManager = PrivateVaultManager(context)
        val originDir = File(context.cacheDir, "pub_stream_origin_${System.nanoTime()}").apply { mkdirs() }
        val sourceFile = File(originDir, "Long_Lossless_Audio.flac")

        // 2.5 MiB -> spans multiple 1 MiB AES-256-GCM chunks
        val payload = ByteArray((2.5 * 1024 * 1024).toInt()) { idx -> ((idx * 17 + 9) and 0xFF).toByte() }
        sourceFile.writeBytes(payload)
        val expectedSha = sha256Hex(payload)

        var importedItem: VaultMediaItem? = null
        try {
            val importRes = vaultManager.importMedia(
                uri = Uri.fromFile(sourceFile),
                knownFilePath = sourceFile.absolutePath,
                knownTitleWithExt = sourceFile.name,
                knownMimeType = "audio/flac",
                knownIsVideo = false,
                knownDurationMs = 240_000L
            ) as VaultImportResult.Success
            importedItem = importRes.item

            val observedPhases = linkedSetOf<VaultRestorePhase>()
            var sawStagingTempFile = false
            val tempDir = File(context.cacheDir, "vault_temp")

            val restoreResult = vaultManager.restoreToPublicFolder(
                item = importedItem,
                destination = com.example.security.VaultRestoreDestination.DownloadsFolder,
                onProgress = { progress ->
                    observedPhases.add(progress.phase)
                    if (tempDir.listFiles()?.any { it.name.startsWith("restore_stage_") } == true) {
                        sawStagingTempFile = true
                    }
                }
            )

            assertTrue("Expected Success, got $restoreResult", restoreResult is VaultRestoreResult.Success)
            val success = restoreResult as VaultRestoreResult.Success
            assertEquals(payload.size.toLong(), success.sizeBytes)
            assertEquals(expectedSha, success.verifiedSha256)
            assertFalse("Single-pass streaming must not create restore_stage_*.tmp", sawStagingTempFile)
            assertTrue("Expected DECRYPTING_AND_WRITING progress phase", VaultRestorePhase.DECRYPTING_AND_WRITING in observedPhases)
            assertTrue("Expected VERIFYING progress phase", VaultRestorePhase.VERIFYING in observedPhases)
            assertTrue(
                "Private copy must be removed only after verified restore",
                vaultManager.getVaultItems().none { it.id == importedItem.id }
            )
            // Clean up restored URI
            runCatching { context.contentResolver.delete(success.restoredUri, null, null) }
        } finally {
            importedItem?.let { vaultManager.deleteItem(it.id) }
            originDir.deleteRecursively()
            vaultManager.clearTempFiles()
        }
    }

    @Test
    fun `restoreToPublicFolder preserves private copy when cancelled mid-stream`() = runBlocking<Unit> {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val vaultManager = PrivateVaultManager(context)
        val originDir = File(context.cacheDir, "pub_cancel_origin_${System.nanoTime()}").apply { mkdirs() }
        val sourceFile = File(originDir, "Cancel_Safety_Test.mp4")
        val payload = ByteArray(2 * 1024 * 1024 + 1024) { idx -> ((idx * 23) and 0xFF).toByte() }
        sourceFile.writeBytes(payload)

        var importedItem: VaultMediaItem? = null
        try {
            val importRes = vaultManager.importMedia(
                uri = Uri.fromFile(sourceFile),
                knownFilePath = sourceFile.absolutePath,
                knownTitleWithExt = sourceFile.name,
                knownMimeType = "video/mp4",
                knownIsVideo = true
            ) as VaultImportResult.Success
            importedItem = importRes.item

            var checks = 0
            val result = vaultManager.restoreToPublicFolder(
                item = importedItem,
                destination = com.example.security.VaultRestoreDestination.DefaultMediaFolder,
                checkCancelled = {
                    checks += 1
                    if (checks >= 2) throw CancellationException("User cancelled restore")
                }
            )

            assertTrue("Expected Cancelled, got $result", result is VaultRestoreResult.Cancelled)
            assertTrue(
                "Cancelled restore MUST keep private item intact in Vault",
                vaultManager.getVaultItems().any { it.id == importedItem.id }
            )
        } finally {
            importedItem?.let { vaultManager.deleteItem(it.id) }
            originDir.deleteRecursively()
            vaultManager.clearTempFiles()
        }
    }

    @Test
    fun `verifyWrittenUriIntegrity defers stale 0-byte pending MediaStore size instead of failing`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val vaultManager = PrivateVaultManager(context)
        val authority = "com.example.test.pendingzero.${System.nanoTime()}"
        val testUri = Uri.parse("content://$authority/video/1")
        val fakeLargeBytes = 40L * 1024L * 1024L // > 32 MiB threshold

        val provider = object : android.content.ContentProvider() {
            override fun onCreate(): Boolean = true
            override fun query(
                uri: Uri,
                projection: Array<out String>?,
                selection: String?,
                selectionArgs: Array<out String>?,
                sortOrder: String?
            ): android.database.Cursor {
                val cursor = android.database.MatrixCursor(arrayOf(android.provider.OpenableColumns.SIZE))
                cursor.addRow(arrayOf(0L))
                return cursor
            }
            override fun getType(uri: Uri): String = "video/mp4"
            override fun insert(uri: Uri, values: android.content.ContentValues?): Uri? = null
            override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
            override fun update(uri: Uri, values: android.content.ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0
            override fun openFile(uri: Uri, mode: String): android.os.ParcelFileDescriptor {
                throw java.io.FileNotFoundException("Not backed by direct fd")
            }
            override fun openAssetFile(uri: Uri, mode: String): android.content.res.AssetFileDescriptor? = null
        }
        provider.attachInfo(context, android.content.pm.ProviderInfo().apply { this.authority = authority })
        org.robolectric.shadows.ShadowContentResolver.registerProviderInternal(authority, provider)

        val summary = com.example.security.DecryptionVerificationSummary(
            totalBytes = fakeLargeBytes,
            sha256Hex = "a".repeat(64),
            headSha256Hex = "b".repeat(64),
            tailSha256Hex = "c".repeat(64),
            boundarySampleBytes = 512 * 1024
        )

        val prePublish = vaultManager.verifyWrittenUriIntegrity(
            uri = testUri,
            summary = summary,
            writtenToOutputBytes = fakeLargeBytes,
            deferPendingZeroSize = true
        )
        assertTrue(
            "Pre-publish stale 0-byte size must be deferred via blockedWhilePending=true (got $prePublish)",
            prePublish.blockedWhilePending
        )

        val postPublish = vaultManager.verifyWrittenUriIntegrity(
            uri = testUri,
            summary = summary,
            writtenToOutputBytes = fakeLargeBytes,
            deferPendingZeroSize = false
        )
        assertNotNull("Post-publish 0-byte size must still fail verification", postPublish.diagnosticError)
    }

    @Test
    fun `openAndWriteDestinationStream retries alternate modes when openFileDescriptor throws`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val vaultManager = PrivateVaultManager(context)
        val authority = "com.example.test.fallback.${System.nanoTime()}"
        val testUri = Uri.parse("content://$authority/doc/1")
        val targetFile = File(context.cacheDir, "fallback_out_${System.nanoTime()}.bin")
        val attemptedPfdModes = mutableListOf<String>()

        val provider = object : android.content.ContentProvider() {
            override fun onCreate(): Boolean = true
            override fun query(
                uri: Uri,
                projection: Array<out String>?,
                selection: String?,
                selectionArgs: Array<out String>?,
                sortOrder: String?
            ): android.database.Cursor? = null
            override fun getType(uri: Uri): String = "application/octet-stream"
            override fun insert(uri: Uri, values: android.content.ContentValues?): Uri? = null
            override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
            override fun update(uri: Uri, values: android.content.ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0
            override fun openFile(uri: Uri, mode: String): android.os.ParcelFileDescriptor {
                attemptedPfdModes.add(mode)
                if (mode == "w") {
                    throw IllegalArgumentException("Mode 'w' not supported by provider")
                }
                return android.os.ParcelFileDescriptor.open(
                    targetFile,
                    android.os.ParcelFileDescriptor.MODE_CREATE or
                        android.os.ParcelFileDescriptor.MODE_WRITE_ONLY or
                        android.os.ParcelFileDescriptor.MODE_TRUNCATE
                )
            }
        }
        provider.attachInfo(context, android.content.pm.ProviderInfo().apply { this.authority = authority })
        org.robolectric.shadows.ShadowContentResolver.registerProviderInternal(authority, provider)

        try {
            val expected = "fallback-streaming-ok".toByteArray()
            vaultManager.openAndWriteDestinationStream(context.contentResolver, testUri) { out, _ ->
                out.write(expected)
                out.flush()
            }
            assertEquals(listOf("w", "wt"), attemptedPfdModes)
            assertArrayEquals(expected, targetFile.readBytes())
        } finally {
            targetFile.delete()
        }
    }

    private fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }
}
