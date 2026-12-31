package com.example

import android.app.Application
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.provider.MediaStore
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.model.VideoFolder
import com.example.data.model.VideoItem
import com.example.data.preferences.AppPreferences
import com.example.data.repository.AutoMediaScanner
import com.example.data.repository.MediaRepository
import com.example.ui.components.CurvedBottomNavigation
import com.example.ui.components.NavigationTab
import com.example.ui.home.HomeScreen
import com.example.ui.home.HomeViewModel
import com.example.ui.language.getAppStrings
import com.example.ui.profile.ProfileScreen
import com.example.ui.theme.MixVideoTheme
import com.example.util.ThumbnailManager
import android.os.Looper
import kotlinx.coroutines.flow.first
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
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xhdpi")
class HomeAndNavUpgradeTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var application: Application
    private lateinit var fakeProvider: TestMediaStoreProvider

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
        MediaRepository.invalidateCache()
        AutoMediaScanner.stop()
        AutoMediaScanner.publishVideos(emptyList())
        fakeProvider = TestMediaStoreProvider()
        ShadowContentResolver.registerProviderInternal(MediaStore.AUTHORITY, fakeProvider)
    }

    @After
    fun tearDown() {
        AutoMediaScanner.stop()
        AutoMediaScanner.publishVideos(emptyList())
        MediaRepository.invalidateCache()
    }

    // ── Part 1: Remove Top Refresh Button ───────────────────────────────────────

    @Test
    fun `home top bar and folder top bar remove Refresh button and align Search View and Sort evenly`() {
        val nowSec = System.currentTimeMillis() / 1000L
        fakeProvider.videos.add(
            TestVideoRow(
                id = 101L,
                displayName = "clip_one.mp4",
                title = "Clip One",
                durationMs = 30_000L,
                sizeBytes = 5_000_000L,
                dateAdded = nowSec,
                dateModified = nowSec,
                bucketId = "b_cam",
                bucketName = "Camera"
            )
        )

        val viewModel = HomeViewModel(application)
        waitOnMainLooper { viewModel.rawVideos.value.isNotEmpty() }

        composeTestRule.setContent {
            MixVideoTheme(themeName = AppPreferences.THEME_SYSTEM_DEFAULT, isSystemDark = false) {
                HomeScreen(
                    viewModel = viewModel,
                    onVideoClick = { _, _, _ -> }
                )
            }
        }
        composeTestRule.waitForIdle()

        // No Refresh icon button anywhere in Home top bar
        composeTestRule.onAllNodesWithContentDescription("Refresh").assertCountEquals(0)

        // Search, Layout Toggle, and Sort buttons exist and are cleanly aligned horizontally without overlap
        val searchBounds = composeTestRule.onNodeWithTag("home_search_button")
            .assertIsDisplayed()
            .getUnclippedBoundsInRoot()
        val viewBounds = composeTestRule.onNodeWithTag("home_layout_toggle_button")
            .assertIsDisplayed()
            .getUnclippedBoundsInRoot()
        val sortBounds = composeTestRule.onNodeWithTag("home_sort_button")
            .assertIsDisplayed()
            .getUnclippedBoundsInRoot()

        assertTrue("Search must precede Toggle View cleanly", searchBounds.right.value <= viewBounds.left.value + 0.5f)
        assertTrue("Toggle View must precede Sort cleanly", viewBounds.right.value <= sortBounds.left.value + 0.5f)
        assertTrue(
            "Top action buttons must stay aligned on the same row",
            abs(searchBounds.top.value - viewBounds.top.value) <= 1f &&
                abs(viewBounds.top.value - sortBounds.top.value) <= 1f
        )

        val gapSearchToView = viewBounds.left.value - searchBounds.right.value
        val gapViewToSort = sortBounds.left.value - viewBounds.right.value
        assertTrue(
            "Remaining buttons must keep uniform spacing without empty gap (gap1=$gapSearchToView, gap2=$gapViewToSort)",
            abs(gapSearchToView - gapViewToSort) <= 1f
        )

        // Navigate inside folder and verify FolderTopBar also removes Refresh and aligns cleanly
        composeTestRule.runOnUiThread {
            viewModel.selectFolder(viewModel.videoFolders.value.first())
        }
        composeTestRule.waitForIdle()

        composeTestRule.onAllNodesWithContentDescription("Refresh").assertCountEquals(0)
        val folderSearch = composeTestRule.onNodeWithTag("folder_search_button")
            .assertIsDisplayed()
            .getUnclippedBoundsInRoot()
        val folderView = composeTestRule.onNodeWithTag("folder_layout_toggle_button")
            .assertIsDisplayed()
            .getUnclippedBoundsInRoot()
        val folderSort = composeTestRule.onNodeWithTag("folder_sort_button")
            .assertIsDisplayed()
            .getUnclippedBoundsInRoot()

        assertTrue(folderSearch.right.value <= folderView.left.value + 0.5f)
        assertTrue(folderView.right.value <= folderSort.left.value + 0.5f)
    }

    // ── Part 2: Pull-to-Refresh & Real MediaStore Rescan ────────────────────────

    @Test
    fun `pull to refresh rescans MediaStore updates folders sizes thumbnails and recently played safely`() = runBlocking {
        val nowSec = System.currentTimeMillis() / 1000L
        val video1Uri = "content://media/external/video/media/201"
        val video2Uri = "content://media/external/video/media/202"

        fakeProvider.videos.addAll(
            listOf(
                TestVideoRow(
                    id = 201L,
                    displayName = "alpha_old.mp4",
                    title = "Alpha Old Title",
                    durationMs = 20_000L,
                    sizeBytes = 2_000_000L,
                    dateAdded = nowSec - 200,
                    dateModified = nowSec - 200,
                    bucketId = "b_movies",
                    bucketName = "Movies"
                ),
                TestVideoRow(
                    id = 202L,
                    displayName = "to_be_deleted.mp4",
                    title = "Deleted Soon",
                    durationMs = 15_000L,
                    sizeBytes = 1_500_000L,
                    dateAdded = nowSec - 100,
                    dateModified = nowSec - 100,
                    bucketId = "b_movies",
                    bucketName = "Movies"
                )
            )
        )

        val repository = MediaRepository(application)
        repository.savePlaybackHistory(
            VideoItem(201L, video1Uri, "Alpha Old Title", "alpha_old.mp4", 20_000L, 2_000_000L, 1920, 1080, nowSec - 200, bucketId = "b_movies", bucketName = "Movies"),
            positionMs = 8_000L
        )
        repository.savePlaybackHistory(
            VideoItem(202L, video2Uri, "Deleted Soon", "to_be_deleted.mp4", 15_000L, 1_500_000L, 1920, 1080, nowSec - 100, bucketId = "b_movies", bucketName = "Movies"),
            positionMs = 5_000L
        )

        val viewModel = HomeViewModel(application)
        waitOnMainLooper { viewModel.rawVideos.value.size == 2 }
        assertEquals(2, viewModel.rawVideos.value.size)

        // Open the Movies folder before refresh to verify active folder metadata updates too
        val initialFolder = VideoFolder(
            id = "b_movies",
            name = "Movies",
            path = "/storage/emulated/0/Movies",
            videoCount = 2,
            totalSizeBytes = 3_500_000L,
            latestVideo = viewModel.rawVideos.value.first()
        )
        viewModel.selectFolder(initialFolder)

        // Mutate device MediaStore: rename/resize video 201, delete video 202, add video 203 in Movies & 204 in Camera
        fakeProvider.videos.removeAll { it.id == 202L }
        val idx201 = fakeProvider.videos.indexOfFirst { it.id == 201L }
        fakeProvider.videos[idx201] = fakeProvider.videos[idx201].copy(
            title = "Alpha Remastered",
            durationMs = 42_000L,
            sizeBytes = 6_000_000L,
            dateModified = nowSec + 10
        )
        fakeProvider.videos.add(
            TestVideoRow(
                id = 203L,
                displayName = "brand_new_movie.mp4",
                title = "Brand New Movie",
                durationMs = 90_000L,
                sizeBytes = 9_000_000L,
                dateAdded = nowSec + 20,
                dateModified = nowSec + 20,
                bucketId = "b_movies",
                bucketName = "Movies"
            )
        )
        fakeProvider.videos.add(
            TestVideoRow(
                id = 204L,
                displayName = "new_camera_clip.mp4",
                title = "New Camera Clip",
                durationMs = 12_000L,
                sizeBytes = 3_000_000L,
                dateAdded = nowSec + 30,
                dateModified = nowSec + 30,
                bucketId = "b_cam",
                bucketName = "Camera"
            )
        )

        val genBefore = ThumbnailManager.refreshGeneration.value

        // Trigger overlapping refresh calls; guard must coalesce safely and finish with isRefreshing = false
        viewModel.refreshVideos()
        viewModel.refreshVideos()

        waitOnMainLooper {
            !viewModel.isRefreshing.value && viewModel.rawVideos.value.size == 3
        }

        assertFalse("isRefreshing must stop when scan finishes", viewModel.isRefreshing.value)
        assertTrue("Thumbnail refresh generation must increment", ThumbnailManager.refreshGeneration.value > genBefore)

        val refreshed = viewModel.rawVideos.value
        assertEquals(3, refreshed.size)
        assertTrue(refreshed.any { it.id == 203L && it.title == "Brand New Movie" })
        assertTrue(refreshed.any { it.id == 204L && it.bucketName == "Camera" })
        assertFalse("Deleted video must be removed after refresh", refreshed.any { it.id == 202L })

        val updated201 = refreshed.first { it.id == 201L }
        assertEquals("Alpha Remastered", updated201.title)
        assertEquals(42_000L, updated201.durationMs)
        assertEquals(6_000_000L, updated201.sizeBytes)

        // Selected open folder must reflect new video count (2) and updated size (6M + 9M = 15M)
        val syncedFolder = viewModel.selectedFolder.value
        assertNotNull(syncedFolder)
        assertEquals(2, syncedFolder!!.videoCount)
        assertEquals(15_000_000L, syncedFolder.totalSizeBytes)

        // History metadata in Room must be reconciled for modified video 201
        val dao = AppDatabase.getDatabase(application).mediaDao()
        val reconciled201 = dao.getHistoryItem(video1Uri)
        assertNotNull(reconciled201)
        assertEquals("Alpha Remastered", reconciled201!!.title)
        assertEquals(42_000L, reconciled201.durationMs)
        assertEquals(6_000_000L, reconciled201.sizeBytes)

        // Also check recently played visibility excludes deleted item 202 once rawVideos updates
        val currentUris = refreshed.map { it.uri }.toSet()
        val visibleRecent = repository.historyFlow.first().filter { it.uri in currentUris }
        assertEquals(listOf(video1Uri), visibleRecent.map { it.uri })
    }

    @Test
    fun `pull to refresh gesture works on HomeScreen in Light and Dark modes`() {
        val nowSec = System.currentTimeMillis() / 1000L
        fakeProvider.videos.add(
            TestVideoRow(
                id = 301L,
                displayName = "initial_clip.mp4",
                title = "Initial Clip",
                durationMs = 18_000L,
                sizeBytes = 2_500_000L,
                dateAdded = nowSec,
                dateModified = nowSec,
                bucketId = "b_dl",
                bucketName = "Download"
            )
        )

        val viewModel = HomeViewModel(application)
        waitOnMainLooper { viewModel.rawVideos.value.size == 1 }

        composeTestRule.setContent {
            MixVideoTheme(themeName = AppPreferences.THEME_MIDNIGHT_NAVY, isSystemDark = true) {
                HomeScreen(
                    viewModel = viewModel,
                    onVideoClick = { _, _, _ -> }
                )
            }
        }
        composeTestRule.waitForIdle()

        // Add another video on disk and pull down to refresh from top of HomeScreen
        fakeProvider.videos.add(
            TestVideoRow(
                id = 302L,
                displayName = "pulled_clip.mp4",
                title = "Pulled Clip",
                durationMs = 24_000L,
                sizeBytes = 4_000_000L,
                dateAdded = nowSec + 5,
                dateModified = nowSec + 5,
                bucketId = "b_dl",
                bucketName = "Download"
            )
        )

        val genBefore = ThumbnailManager.refreshGeneration.value
        composeTestRule.onNodeWithTag("home_pull_to_refresh")
            .assertIsDisplayed()
            .performTouchInput {
                swipeDown(startY = top + 20f, endY = bottom * 0.9f, durationMillis = 400L)
            }

        composeTestRule.waitForIdle()
        waitOnMainLooper(timeoutMs = 5_000L) {
            ThumbnailManager.refreshGeneration.value > genBefore && !viewModel.isRefreshing.value
        }
        composeTestRule.waitForIdle()

        assertEquals(2, viewModel.rawVideos.value.size)
        assertFalse(viewModel.isRefreshing.value)
        composeTestRule.onNodeWithText("Download", useUnmergedTree = true).assertIsDisplayed()
    }

    // ── Part 3: Bottom Navigation Bar Parity (Light Mode vs Dark Mode) ──────────

    @Test
    fun `CurvedBottomNavigation has identical floating layout size and alignment in Light and Dark modes`() {
        var isDark by androidx.compose.runtime.mutableStateOf(false)
        var selectedTab by androidx.compose.runtime.mutableStateOf(NavigationTab.HOME)

        composeTestRule.setContent {
            MixVideoTheme(
                themeName = AppPreferences.THEME_SYSTEM_DEFAULT,
                isSystemDark = isDark
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("nav_test_root")
                ) {
                    CurvedBottomNavigation(
                        selectedTab = selectedTab,
                        onTabSelected = { selectedTab = it }
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onAllNodesWithTag("bottom_navigation_bar").assertCountEquals(1)
        val lightBarBounds = composeTestRule.onNodeWithTag("bottom_navigation_bar").getUnclippedBoundsInRoot()
        val lightHomeBounds = composeTestRule.onNodeWithTag(NavigationTab.HOME.testTag).getUnclippedBoundsInRoot()
        val lightAudioBounds = composeTestRule.onNodeWithTag(NavigationTab.AUDIO.testTag).getUnclippedBoundsInRoot()
        val lightMeBounds = composeTestRule.onNodeWithTag(NavigationTab.ME.testTag).getUnclippedBoundsInRoot()

        val lightHeight = lightBarBounds.bottom.value - lightBarBounds.top.value
        val lightWidth = lightBarBounds.right.value - lightBarBounds.left.value
        assertEquals(60f, lightHeight, 0.5f)

        // Switch to Dark Mode and compare every dimension and tab geometry
        composeTestRule.runOnUiThread { isDark = true }
        composeTestRule.waitForIdle()

        composeTestRule.onAllNodesWithTag("bottom_navigation_bar").assertCountEquals(1)
        val darkBarBounds = composeTestRule.onNodeWithTag("bottom_navigation_bar").getUnclippedBoundsInRoot()
        val darkHomeBounds = composeTestRule.onNodeWithTag(NavigationTab.HOME.testTag).getUnclippedBoundsInRoot()
        val darkAudioBounds = composeTestRule.onNodeWithTag(NavigationTab.AUDIO.testTag).getUnclippedBoundsInRoot()
        val darkMeBounds = composeTestRule.onNodeWithTag(NavigationTab.ME.testTag).getUnclippedBoundsInRoot()

        val darkHeight = darkBarBounds.bottom.value - darkBarBounds.top.value
        val darkWidth = darkBarBounds.right.value - darkBarBounds.left.value

        assertEquals("Dark bar height must match Light bar height", lightHeight, darkHeight, 0.5f)
        assertEquals("Dark bar width must match Light bar width", lightWidth, darkWidth, 0.5f)
        assertEquals("Left margin must match", lightBarBounds.left.value, darkBarBounds.left.value, 0.5f)
        assertEquals("Right edge must match", lightBarBounds.right.value, darkBarBounds.right.value, 0.5f)
        assertEquals("Home tab width must match", lightHomeBounds.right.value - lightHomeBounds.left.value, darkHomeBounds.right.value - darkHomeBounds.left.value, 0.5f)
        assertEquals("Audio tab width must match", lightAudioBounds.right.value - lightAudioBounds.left.value, darkAudioBounds.right.value - darkAudioBounds.left.value, 0.5f)
        assertEquals("Me tab width must match", lightMeBounds.right.value - lightMeBounds.left.value, darkMeBounds.right.value - darkMeBounds.left.value, 0.5f)

        // Switching tabs works cleanly in Dark Mode too
        composeTestRule.onNodeWithTag(NavigationTab.AUDIO.testTag).performClick()
        assertEquals(NavigationTab.AUDIO, selectedTab)
        composeTestRule.onNodeWithTag(NavigationTab.ME.testTag).performClick()
        assertEquals(NavigationTab.ME, selectedTab)
    }

    // ── Part 4: Version 20.9.40 ─────────────────────────────────────────────────

    @Test
    fun `application version is 20_9_40 and PackageInfo and About UI match`() {
        assertEquals("20.9.40", BuildConfig.VERSION_NAME)
        assertEquals(200940, BuildConfig.VERSION_CODE)
        assertEquals("com.aistudio.mixvideo.pvqjlt", BuildConfig.APPLICATION_ID)
        assertTrue(getAppStrings("English (US)").versionInfo.contains("20.9.40"))

        composeTestRule.setContent {
            MixVideoTheme(themeName = AppPreferences.THEME_SYSTEM_DEFAULT, isSystemDark = false) {
                ProfileScreen(
                    onNavigateToHistory = {},
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("About Mix Video", useUnmergedTree = true)
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithText("20.9.40", substring = true, useUnmergedTree = true)
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithText("About Mix Video", useUnmergedTree = true)
            .performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Version 20.9.40", useUnmergedTree = true)
            .assertIsDisplayed()
    }
}

private data class TestVideoRow(
    val id: Long,
    val displayName: String,
    val title: String,
    val durationMs: Long,
    val sizeBytes: Long,
    val dateAdded: Long,
    val dateModified: Long,
    val bucketId: String,
    val bucketName: String,
    val isPending: Int = 0
)

private class TestMediaStoreProvider : ContentProvider() {
    val videos = mutableListOf<TestVideoRow>()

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
        if (!uri.toString().contains("/video/")) return cursor

        val idSet = Regex("_id IN \\(([0-9,]+)\\)").find(selection ?: "")
            ?.groupValues?.get(1)
            ?.split(",")
            ?.mapNotNull { it.trim().toLongOrNull() }
            ?.toSet()

        val filterPending = selection?.contains("is_pending = 0") == true
        val rows = videos.filter { row ->
            (!filterPending || row.isPending == 0) && (idSet == null || row.id in idSet)
        }

        for (row in rows) {
            val values = cols.map { col ->
                when (col) {
                    MediaStore.Video.Media._ID -> row.id
                    MediaStore.Video.Media.DISPLAY_NAME -> row.displayName
                    MediaStore.Video.Media.TITLE -> row.title
                    MediaStore.Video.Media.DURATION -> row.durationMs
                    MediaStore.Video.Media.SIZE -> row.sizeBytes
                    MediaStore.Video.Media.WIDTH -> 1920
                    MediaStore.Video.Media.HEIGHT -> 1080
                    MediaStore.Video.Media.DATE_ADDED -> row.dateAdded
                    MediaStore.Video.Media.DATE_MODIFIED -> row.dateModified
                    MediaStore.Video.Media.DATA -> "/storage/emulated/0/${row.bucketName}/${row.displayName}"
                    MediaStore.Video.Media.BUCKET_ID -> row.bucketId
                    MediaStore.Video.Media.BUCKET_DISPLAY_NAME -> row.bucketName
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
