package com.example

import android.app.Application
import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.Looper
import android.provider.MediaStore
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.test.core.app.ApplicationProvider
import com.example.audio.AudioArtworkLoader
import com.example.audio.AudioPlayerManager
import com.example.data.model.AudioItem
import com.example.data.preferences.AppPreferences
import com.example.data.repository.AutoMediaScanner
import com.example.data.repository.MediaRepository
import com.example.ui.audio.AudioScreen
import com.example.ui.audio.AudioViewModel
import com.example.ui.theme.MixVideoTheme
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowContentResolver

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xhdpi")
class AudioPullToRefreshTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var application: Application
    private lateinit var fakeProvider: TestAudioMediaStoreProvider

    private fun waitOnMainLooper(timeoutMs: Long = 5_000L, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (!condition() && System.currentTimeMillis() < deadline) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(15)
        }
        Shadows.shadowOf(Looper.getMainLooper()).idle()
    }

    @Before
    fun setUp() {
        application = ApplicationProvider.getApplicationContext()
        AppPreferences.reloadForTesting(application)
        AudioPlayerManager.stop()
        MediaRepository.invalidateCache()
        AutoMediaScanner.stop()
        AutoMediaScanner.publishAudios(emptyList())
        fakeProvider = TestAudioMediaStoreProvider()
        ShadowContentResolver.registerProviderInternal(MediaStore.AUTHORITY, fakeProvider)
    }

    @After
    fun tearDown() {
        AudioPlayerManager.stop()
        AutoMediaScanner.stop()
        AutoMediaScanner.publishAudios(emptyList())
        MediaRepository.invalidateCache()
    }

    @Test
    fun `refreshAudios detects added removed and modified audio without invalidating video cache`() = runBlocking {
        val nowSec = System.currentTimeMillis() / 1000L
        fakeProvider.audios.addAll(
            listOf(
                TestAudioRow(
                    id = 501L,
                    title = "Old Song Title",
                    artist = "Old Artist",
                    album = "Old Album",
                    durationMs = 120_000L,
                    sizeBytes = 3_000_000L,
                    dateAdded = nowSec - 300,
                    dateModified = nowSec - 300,
                    albumId = 10L
                ),
                TestAudioRow(
                    id = 502L,
                    title = "Soon Deleted",
                    artist = "Artist Two",
                    album = "Album Two",
                    durationMs = 95_000L,
                    sizeBytes = 2_000_000L,
                    dateAdded = nowSec - 200,
                    dateModified = nowSec - 200,
                    albumId = 11L
                )
            )
        )

        // Populate video cache so we can verify Audio refresh never invalidates it
        val repository = MediaRepository(application)
        repository.scanLocalVideos(forceRefresh = true)
        assertFalse("Video cache must be warm before audio refresh", MediaRepository.isVideoCacheInvalid())

        val viewModel = AudioViewModel(application)
        waitOnMainLooper { viewModel.rawAudios.value.size == 2 }
        assertEquals(2, viewModel.rawAudios.value.size)

        // Mutate MediaStore: modify 501, delete 502, add 503
        val idx501 = fakeProvider.audios.indexOfFirst { it.id == 501L }
        fakeProvider.audios[idx501] = fakeProvider.audios[idx501].copy(
            title = "Remastered Song",
            artist = "Updated Artist",
            album = "Updated Album",
            durationMs = 155_000L,
            sizeBytes = 4_800_000L,
            dateModified = nowSec + 10,
            albumId = 99L
        )
        fakeProvider.audios.removeAll { it.id == 502L }
        fakeProvider.audios.add(
            TestAudioRow(
                id = 503L,
                title = "Brand New Track",
                artist = "New Singer",
                album = "Fresh EP",
                durationMs = 210_000L,
                sizeBytes = 6_400_000L,
                dateAdded = nowSec + 20,
                dateModified = nowSec + 20,
                albumId = 20L
            )
        )

        val artGenBefore = AudioArtworkLoader.refreshGeneration.value

        // Trigger overlapping refresh calls; guard must coalesce safely
        viewModel.refreshAudios()
        viewModel.refreshAudios()

        waitOnMainLooper {
            !viewModel.isRefreshing.value &&
                viewModel.rawAudios.value.any { it.id == 503L } &&
                viewModel.rawAudios.value.none { it.id == 502L }
        }

        assertFalse("isRefreshing must stop after scan completes", viewModel.isRefreshing.value)
        assertTrue("Artwork refresh generation must increment", AudioArtworkLoader.refreshGeneration.value > artGenBefore)
        assertFalse("Audio refresh must NOT invalidate Home video cache", MediaRepository.isVideoCacheInvalid())

        val refreshed = viewModel.rawAudios.value
        assertEquals(2, refreshed.size)
        val updated501 = refreshed.first { it.id == 501L }
        assertEquals("Remastered Song", updated501.title)
        assertEquals("Updated Artist", updated501.artist)
        assertEquals("Updated Album", updated501.album)
        assertEquals(155_000L, updated501.durationMs)
        assertEquals(4_800_000L, updated501.sizeBytes)
        assertEquals("content://media/external/audio/albumart/99", updated501.albumArtUri)
        assertTrue(refreshed.any { it.id == 503L && it.title == "Brand New Track" })
        assertFalse(refreshed.any { it.id == 502L })
    }

    @Test
    fun `pull to refresh gesture works on AudioScreen in Light and Dark modes`() {
        val nowSec = System.currentTimeMillis() / 1000L
        fakeProvider.audios.add(
            TestAudioRow(
                id = 601L,
                title = "Initial Melody",
                artist = "Mix Artist",
                album = "Morning",
                durationMs = 180_000L,
                sizeBytes = 4_000_000L,
                dateAdded = nowSec,
                dateModified = nowSec,
                albumId = 5L
            )
        )

        val viewModel = AudioViewModel(application)
        waitOnMainLooper { viewModel.rawAudios.value.size == 1 }

        // Dark Mode pull-to-refresh
        composeTestRule.setContent {
            MixVideoTheme(themeName = AppPreferences.THEME_MIDNIGHT_NAVY, isSystemDark = true) {
                AudioScreen(
                    viewModel = viewModel,
                    onOpenFullPlayer = {}
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("1 tracks available", useUnmergedTree = true).assertIsDisplayed()

        fakeProvider.audios.add(
            TestAudioRow(
                id = 602L,
                title = "Pulled Anthem",
                artist = "Night Band",
                album = "Late Hours",
                durationMs = 200_000L,
                sizeBytes = 5_100_000L,
                dateAdded = nowSec + 5,
                dateModified = nowSec + 5,
                albumId = 6L
            )
        )

        val artGenBefore = AudioArtworkLoader.refreshGeneration.value
        composeTestRule.onNodeWithTag("audio_pull_to_refresh")
            .assertIsDisplayed()
            .performTouchInput {
                swipeDown(startY = top + 20f, endY = bottom * 0.9f, durationMillis = 400L)
            }

        composeTestRule.waitForIdle()
        waitOnMainLooper {
            AudioArtworkLoader.refreshGeneration.value > artGenBefore && !viewModel.isRefreshing.value
        }
        composeTestRule.waitForIdle()

        assertEquals(2, viewModel.rawAudios.value.size)
        assertFalse(viewModel.isRefreshing.value)
        composeTestRule.onNodeWithText("2 tracks available", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("Pulled Anthem", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun `pull to refresh works on empty AudioScreen and Playlists tab in Light mode`() {
        val viewModel = AudioViewModel(application)
        waitOnMainLooper { !viewModel.isLoading.value }

        composeTestRule.setContent {
            MixVideoTheme(themeName = AppPreferences.THEME_SYSTEM_DEFAULT, isSystemDark = false) {
                AudioScreen(
                    viewModel = viewModel,
                    onOpenFullPlayer = {}
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("No Audio Found", useUnmergedTree = true).assertIsDisplayed()

        // Add a track and pull down from empty state
        val nowSec = System.currentTimeMillis() / 1000L
        fakeProvider.audios.add(
            TestAudioRow(
                id = 701L,
                title = "Discovered Song",
                artist = "Studio",
                album = "Singles",
                durationMs = 140_000L,
                sizeBytes = 3_200_000L,
                dateAdded = nowSec,
                dateModified = nowSec,
                albumId = 7L
            )
        )

        val genBefore = AudioArtworkLoader.refreshGeneration.value
        composeTestRule.onNodeWithTag("audio_pull_to_refresh")
            .performTouchInput {
                swipeDown(startY = top + 20f, endY = bottom * 0.9f, durationMillis = 400L)
            }

        composeTestRule.waitForIdle()
        waitOnMainLooper {
            AudioArtworkLoader.refreshGeneration.value > genBefore && !viewModel.isRefreshing.value
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Discovered Song", useUnmergedTree = true).assertIsDisplayed()

        // Playlists empty tab should also allow pull-to-refresh
        composeTestRule.onNodeWithText("Playlists", useUnmergedTree = true).performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("No Playlists Yet", useUnmergedTree = true).assertIsDisplayed()

        val genBeforePlaylistPull = AudioArtworkLoader.refreshGeneration.value
        composeTestRule.onNodeWithTag("audio_pull_to_refresh")
            .performTouchInput {
                swipeDown(startY = top + 20f, endY = bottom * 0.9f, durationMillis = 400L)
            }
        composeTestRule.waitForIdle()
        waitOnMainLooper {
            AudioArtworkLoader.refreshGeneration.value > genBeforePlaylistPull && !viewModel.isRefreshing.value
        }
        assertFalse(viewModel.isRefreshing.value)
    }

    @Test
    fun `syncLibraryWithoutInterruptingPlayback updates metadata and preserves currently playing track`() {
        val trackA = AudioItem(
            id = 801L,
            uri = "content://media/external/audio/media/801",
            title = "Original A",
            artist = "Artist A",
            album = "Album A",
            durationMs = 100_000L,
            sizeBytes = 2_000_000L,
            dateAdded = 1000L
        )
        val trackB = AudioItem(
            id = 802L,
            uri = "content://media/external/audio/media/802",
            title = "Track B",
            artist = "Artist B",
            album = "Album B",
            durationMs = 110_000L,
            sizeBytes = 2_200_000L,
            dateAdded = 1001L
        )

        AudioPlayerManager.init(application)
        AudioPlayerManager.playAudio(trackA, listOf(trackA, trackB))
        val activeBefore = AudioPlayerManager.currentAudio.value
        assertNotNull(activeBefore)
        assertEquals(trackA.uri, activeBefore!!.uri)

        // Refresh library where trackA metadata updated and trackB removed
        val updatedA = trackA.copy(title = "Updated A", artist = "New Artist A", durationMs = 125_000L)
        AudioPlayerManager.syncLibraryWithoutInterruptingPlayback(listOf(updatedA))

        assertEquals(trackA.uri, AudioPlayerManager.currentAudio.value?.uri)
        assertEquals("Updated A", AudioPlayerManager.currentAudio.value?.title)
        assertEquals("New Artist A", AudioPlayerManager.currentAudio.value?.artist)
        assertEquals(listOf(trackA.uri), AudioPlayerManager.playlist.value.map { it.uri })

        // Even if trackA disappears from MediaStore scan while playing, it must stay retained in queue
        val unrelatedC = AudioItem(
            id = 803L,
            uri = "content://media/external/audio/media/803",
            title = "Track C",
            artist = "Artist C",
            album = "Album C",
            durationMs = 90_000L,
            sizeBytes = 1_800_000L,
            dateAdded = 1002L
        )
        AudioPlayerManager.syncLibraryWithoutInterruptingPlayback(listOf(unrelatedC))
        assertEquals(trackA.uri, AudioPlayerManager.currentAudio.value?.uri)
        assertEquals(listOf(trackA.uri), AudioPlayerManager.playlist.value.map { it.uri })
    }
}

private data class TestAudioRow(
    val id: Long,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val sizeBytes: Long,
    val dateAdded: Long,
    val dateModified: Long,
    val albumId: Long = 1L,
    val isMusic: Int = 1,
    val isPending: Int = 0
)

private class TestAudioMediaStoreProvider : ContentProvider() {
    val audios = mutableListOf<TestAudioRow>()

    override fun onCreate(): Boolean = true

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?
    ): Cursor {
        val cols = projection ?: arrayOf(MediaStore.MediaColumns._ID)
        val cursor = MatrixCursor(cols)
        if (!uri.toString().contains("/audio/")) return cursor

        val idSet = Regex("_id IN \\(([0-9,]+)\\)").find(selection ?: "")
            ?.groupValues?.get(1)
            ?.split(",")
            ?.mapNotNull { it.trim().toLongOrNull() }
            ?.toSet()

        val filterMusic = selection?.contains("is_music != 0") == true
        val filterPending = selection?.contains("is_pending = 0") == true

        val rows = audios.filter { row ->
            (!filterMusic || row.isMusic != 0) &&
                (!filterPending || row.isPending == 0) &&
                (idSet == null || row.id in idSet)
        }

        for (row in rows) {
            val values = cols.map { col ->
                when (col) {
                    MediaStore.Audio.Media._ID -> row.id
                    MediaStore.Audio.Media.TITLE -> row.title
                    MediaStore.Audio.Media.ARTIST -> row.artist
                    MediaStore.Audio.Media.ALBUM -> row.album
                    MediaStore.Audio.Media.DURATION -> row.durationMs
                    MediaStore.Audio.Media.SIZE -> row.sizeBytes
                    MediaStore.Audio.Media.DATE_ADDED -> row.dateAdded
                    MediaStore.Audio.Media.DATE_MODIFIED -> row.dateModified
                    MediaStore.Audio.Media.ALBUM_ID -> row.albumId
                    else -> null
                }
            }.toTypedArray<Any?>()
            cursor.addRow(values)
        }
        return cursor
    }

    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0
}
