package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.media.MediaMetadata
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.example.audio.AudioPlaybackService
import com.example.audio.EqualizerManager
import com.example.data.model.AudioItem
import com.example.playback.AudioEqualizerState
import com.example.security.PrivateVaultManager
import com.example.security.VaultImportResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PerformanceAuditRegressionTest {

    private fun sampleAudio(id: Long = 101L) = AudioItem(
        id = id,
        uri = "content://media/external/audio/media/$id",
        title = "Audit Track $id",
        artist = "Test Artist",
        album = "Test Album",
        durationMs = 180_000L,
        sizeBytes = 4_000_000L,
        dateAdded = 1_700_000_000L,
        albumArtUri = null
    )

    @Test
    fun `AudioPlaybackService skips redundant metadata IPC on position updates and downscales DISPLAY_ICON`() {
        val controller = Robolectric.buildService(AudioPlaybackService::class.java).create()
        val service = controller.get()
        try {
            val track = sampleAudio()
            val art = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888).apply {
                eraseColor(Color.rgb(7, 156, 245))
            }

            service.updateMediaSessionState(track, playing = true, pos = 1_000L, duration = 180_000L, artwork = art)
            assertEquals("Initial update must push MediaMetadata once", 1, service.metadataPushCount)

            val meta = service.lastMetadata
            assertNotNull(meta)
            val displayIcon = meta!!.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)!!
            assertNotNull(displayIcon)
            assertTrue("DISPLAY_ICON must be downscaled to <= 128px", displayIcon.width <= 128 && displayIcon.height <= 128)
            assertEquals(512, meta.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)!!.width)

            // 10 consecutive position ticks / play-pause flips on the same track must NOT re-push MediaMetadata
            repeat(10) { idx ->
                service.updateMediaSessionState(
                    track,
                    playing = idx % 2 == 0,
                    pos = 1_000L + (idx + 1) * 5_000L,
                    duration = 180_000L,
                    artwork = art
                )
            }
            assertEquals("Position and play/pause updates must skip redundant setMetadata", 1, service.metadataPushCount)

            // Changing track must immediately push fresh MediaMetadata
            service.updateMediaSessionState(sampleAudio(102L), playing = true, pos = 0L, duration = 200_000L, artwork = art)
            assertEquals(2, service.metadataPushCount)

            // Verify cached play/pause PendingIntents are distinct and intact
            val playingNotif = service.buildMediaNotification(track, playing = true, artwork = art)
            val pausedNotif = service.buildMediaNotification(track, playing = false, artwork = art)
            assertNotSame(playingNotif.actions[1].actionIntent, pausedNotif.actions[1].actionIntent)
        } finally {
            controller.destroy()
        }
    }

    @Test
    fun `AudioPlaybackService posts notification once on initial foreground start`() {
        val controller = Robolectric.buildService(AudioPlaybackService::class.java).create()
        val service = controller.get()
        try {
            service.handleTrackOrStateUpdate(
                audio = sampleAudio(202L),
                playing = true,
                pos = 0L,
                dur = 180_000L,
                transitioning = false
            )
            assertEquals("Initial startForeground must not immediately double-post notification", 1, service.notificationPostCount)
        } finally {
            controller.destroy()
        }
    }

    @Test
    fun `EqualizerManager skips native audiofx allocation and redundant IPC when Flat or unchanged`() {
        EqualizerManager.release()
        val beforeQuery = EqualizerManager.hardwareQueryCount
        val beforeApply = EqualizerManager.hardwareApplyCount

        EqualizerManager.attachAudioSession(42, "Flat / Neutral")
        EqualizerManager.attachAudioSession(42, "Flat / Neutral")
        EqualizerManager.attachAudioSessionWithState(
            42,
            AudioEqualizerState(bandLevelsDb = List(10) { 0f }, bassBoost = 0, treble = 0f, presetName = "Flat / Neutral")
        )
        EqualizerManager.applyPreset("Flat / Neutral")

        assertEquals("Flat preset must not query hardware band parameters", beforeQuery, EqualizerManager.hardwareQueryCount)
        assertEquals("Flat preset must not issue redundant hardware apply IPC", beforeApply, EqualizerManager.hardwareApplyCount)
        EqualizerManager.release()
    }

    @Test
    fun `PrivateVaultManager caches decrypted metadata keyed by ciphertext and measures JVM speedup`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val vault = PrivateVaultManager(context)
        PrivateVaultManager.clearMetadataCache()

        // Create a temporary real file and import into vault so real AES-256-GCM ciphertext exists
        val tempFile = File.createTempFile("audit_perf_", ".mp4", context.cacheDir)
        tempFile.writeBytes(ByteArray(2048) { it.toByte() })

        try {
            val imported = kotlinx.coroutines.runBlocking {
                vault.importMedia(
                    uri = Uri.fromFile(tempFile),
                    knownFilePath = tempFile.absolutePath,
                    knownTitleWithExt = "audit_perf.mp4",
                    knownMimeType = "video/mp4",
                    knownIsVideo = true
                )
            }
            assertTrue("Vault import must succeed for cache benchmark, got $imported", imported is VaultImportResult.Success)
            val item = (imported as VaultImportResult.Success).item

            try {
                // Force cold decrypt path
                PrivateVaultManager.clearMetadataCache()
                val runtime = Runtime.getRuntime()
                System.gc()
                val heapBeforeCold = runtime.totalMemory() - runtime.freeMemory()
                val decryptsBeforeCold = PrivateVaultManager.metadataDecryptCount
                val coldStartNs = System.nanoTime()
                val coldItems = vault.getVaultItems()
                val coldElapsedUs = (System.nanoTime() - coldStartNs) / 1_000.0
                val decryptsAfterCold = PrivateVaultManager.metadataDecryptCount
                val heapAfterCold = runtime.totalMemory() - runtime.freeMemory()

                assertEquals("Cold read must perform 1 GCM decrypt", decryptsBeforeCold + 1, decryptsAfterCold)
                assertTrue(coldItems.any { it.id == item.id })

                // Measure 50 cached reads (simulating repeated MediaStore scans)
                val iterations = 50
                val warmStartNs = System.nanoTime()
                repeat(iterations) {
                    val cachedItems = vault.getVaultItems()
                    assertTrue(cachedItems.any { it.id == item.id })
                }
                val warmTotalUs = (System.nanoTime() - warmStartNs) / 1_000.0
                val warmAvgUs = warmTotalUs / iterations
                val decryptsAfterWarm = PrivateVaultManager.metadataDecryptCount

                assertEquals(
                    "Repeated reads with unchanged ciphertext must skip GCM decrypt",
                    decryptsAfterCold,
                    decryptsAfterWarm
                )

                println(
                    "PERF_VAULT_META cold_decrypt_us=%.2f warm_avg_us=%.2f iterations=%d cold_decrypts=%d warm_decrypts=%d heap_delta_bytes=%d"
                        .format(
                            coldElapsedUs,
                            warmAvgUs,
                            iterations,
                            decryptsAfterCold - decryptsBeforeCold,
                            decryptsAfterWarm - decryptsAfterCold,
                            heapAfterCold - heapBeforeCold
                        )
                )

                // Invalidating cache forces fresh decrypt again
                PrivateVaultManager.clearMetadataCache()
                val reloaded = vault.getVaultItems()
                assertTrue(reloaded.any { it.id == item.id })
                assertEquals(decryptsAfterCold + 1, PrivateVaultManager.metadataDecryptCount)
            } finally {
                vault.deleteItem(item.id)
                vault.clearTempFiles()
            }
        } finally {
            tempFile.delete()
        }
    }
}
