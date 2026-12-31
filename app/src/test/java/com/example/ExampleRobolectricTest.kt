package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.VideoItem
import com.example.data.model.formatDuration
import com.example.data.model.formatFileSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ExampleRobolectricTest {

  @Test
  fun `read app name string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("Mix Video", appName)
  }

  @Test
  fun `verify duration and file size formatting`() {
    assertEquals("01:15", formatDuration(75000L))
    assertEquals("1:00:00", formatDuration(3600000L))
    assertEquals("100.0 MB", formatFileSize(104857600L))
  }

  @Test
  fun `verify video resolution detection`() {
    val video4k = VideoItem(
      id = 1L,
      uri = "content://media/test",
      title = "Test 4K",
      displayName = "test.mp4",
      durationMs = 60000L,
      sizeBytes = 1000000L,
      width = 3840,
      height = 2160,
      dateAdded = 1000L
    )
    assertEquals("4K UHD", video4k.resolution)
    assertTrue(video4k.isHdr)
  }

  @Test
  fun `verify vault PIN setup, verification, and lockout logic`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val vaultManager = com.example.security.PrivateVaultManager(context)

    // Setup PIN 1234
    vaultManager.setupPin("1234")
    assertTrue(vaultManager.isPinConfigured())

    // Incorrect PIN
    val incorrectResult = vaultManager.verifyPin("9999")
    assertTrue(incorrectResult is com.example.security.PinCheckResult.Incorrect)
    assertEquals(4, (incorrectResult as com.example.security.PinCheckResult.Incorrect).remainingAttempts)

    // Successful PIN
    val correctResult = vaultManager.verifyPin("1234")
    assertTrue(correctResult is com.example.security.PinCheckResult.Success)

    // Simulate 5 failed attempts to trigger lockout
    repeat(4) {
      vaultManager.verifyPin("0000")
    }
    val lockedResult = vaultManager.verifyPin("0000")
    assertTrue(lockedResult is com.example.security.PinCheckResult.LockedOut)
    assertTrue((lockedResult as com.example.security.PinCheckResult.LockedOut).remainingSeconds > 0)
    assertTrue(vaultManager.getRemainingLockoutSeconds() > 0)
  }

  @Test
  fun `verify home layout defaults to List View and persists user preference`() {
    val application = ApplicationProvider.getApplicationContext<android.app.Application>()
    // Clear any previous preference
    application.getSharedPreferences(com.example.ui.home.HomeViewModel.PREFS_NAME, Context.MODE_PRIVATE)
      .edit()
      .clear()
      .commit()

    val viewModel1 = com.example.ui.home.HomeViewModel(application)
    // Default must be false (List View)
    assertEquals(false, viewModel1.isGridLayout.value)

    // User toggles to Grid View
    viewModel1.toggleLayout()
    assertEquals(true, viewModel1.isGridLayout.value)

    // Simulate app restart by creating a new ViewModel instance
    val viewModel2 = com.example.ui.home.HomeViewModel(application)
    assertEquals(true, viewModel2.isGridLayout.value)

    // User toggles back to List View
    viewModel2.toggleLayout()
    assertEquals(false, viewModel2.isGridLayout.value)

    // Simulate restart again; List View must remain active
    val viewModel3 = com.example.ui.home.HomeViewModel(application)
    assertEquals(false, viewModel3.isGridLayout.value)
  }

  @Test
  fun `verify empty media library on clean device without demo or sample media`() = kotlinx.coroutines.runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val repository = com.example.data.repository.MediaRepository(context)

    // With no device media in Robolectric content resolver, scans must return empty list (never demo/fake media)
    val videos = repository.scanLocalVideos(forceRefresh = true)
    assertTrue("Videos list must be empty on clean device without demo data", videos.isEmpty())

    val audios = repository.scanLocalAudios(forceRefresh = true)
    assertTrue("Audios list must be empty on clean device without demo data", audios.isEmpty())
  }

  @Test
  fun `verify permanent media deletion cleans up Room database entries`() = kotlinx.coroutines.runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val repository = com.example.data.repository.MediaRepository(context)
    val testUri = "content://media/external/video/media/999"

    // Add to favorites and history
    repository.toggleFavorite(testUri, "video", "Test Video")
    val appDb = com.example.data.local.AppDatabase.getDatabase(context)
    val dao = appDb.mediaDao()
    assertTrue(dao.isFavorite(testUri))

    // Cleanup after deletion
    repository.cleanupDbAfterDelete(testUri)
    assertTrue(!dao.isFavorite(testUri))
  }

  @Test
  fun `verify equalizer presets selection and persistence`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    com.example.data.preferences.AppPreferences.init(context)

    val presets = listOf("Flat / Neutral", "Bass Boost", "Vocal Clarity", "Rock & Metal", "Electronic / Pop")
    presets.forEach { preset ->
      com.example.data.preferences.AppPreferences.setEqualizerPreset(context, preset)
      assertEquals(preset, com.example.data.preferences.AppPreferences.equalizerPreset.value)
      com.example.audio.EqualizerManager.applyPreset(preset)
    }
  }

  @Test
  fun `verify language settings persistence and localized strings`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    com.example.data.preferences.AppPreferences.init(context)

    val languages = listOf("English (US)", "Español", "Français", "Deutsch", "日本語", "Hindi")
    languages.forEach { lang ->
      com.example.data.preferences.AppPreferences.setLanguage(context, lang)
      assertEquals(lang, com.example.data.preferences.AppPreferences.language.value)
      val strings = com.example.ui.language.getAppStrings(lang)
      assertEquals("Mix Video", strings.appName)
      assertTrue(strings.home.isNotBlank())
      assertTrue(strings.videoPlayerSettings.isNotBlank())
    }
  }

  @Test
  fun `verify theme settings persistence and color schemes`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    com.example.data.preferences.AppPreferences.init(context)

    val themes = com.example.data.preferences.AppPreferences.THEME_OPTIONS
    assertEquals(2, themes.size)
    themes.forEach { themeName ->
      com.example.data.preferences.AppPreferences.setTheme(context, themeName)
      assertEquals(themeName, com.example.data.preferences.AppPreferences.theme.value)
      when (themeName) {
        com.example.data.preferences.AppPreferences.THEME_SYSTEM_DEFAULT -> {
          val lightColors = com.example.ui.theme.getThemeColors(themeName, isSystemDark = false)
          val darkColors = com.example.ui.theme.getThemeColors(themeName, isSystemDark = true)
          assertTrue("System Default in Light mode must use Light palette", !lightColors.isDark)
          assertEquals(androidx.compose.ui.graphics.Color(0xFFFFFFFF), lightColors.background)
          assertEquals(androidx.compose.ui.graphics.Color(0xFF00A2FF), lightColors.primary)
          assertTrue("System Default in Dark mode must use Dark palette", darkColors.isDark)
          assertEquals(androidx.compose.ui.graphics.Color(0xFF0B1220), darkColors.background)
        }
        com.example.data.preferences.AppPreferences.THEME_MIDNIGHT_NAVY -> {
          val darkColors = com.example.ui.theme.getThemeColors(themeName)
          assertTrue("Dark Mode must be dark theme", darkColors.isDark)
          assertEquals(androidx.compose.ui.graphics.Color(0xFF0B1220), darkColors.background)
        }
      }
    }
  }

  @Test
  fun `verify double tap seek interval options and parsing`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    com.example.data.preferences.AppPreferences.init(context)

    val intervals = mapOf(
      "5 seconds" to 5,
      "10 seconds" to 10,
      "15 seconds" to 15,
      "30 seconds" to 30
    )

    intervals.forEach { (text, expectedSecs) ->
      com.example.data.preferences.AppPreferences.setSeekDuration(context, text)
      assertEquals(text, com.example.data.preferences.AppPreferences.seekDuration.value)
      assertEquals(expectedSecs, com.example.data.preferences.AppPreferences.seekSeconds.value)
    }
  }

  @Test
  fun `verify vault constructor avoids eager disk IO`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val vaultDir = java.io.File(context.filesDir, "private_vault")
    val tempDir = java.io.File(context.cacheDir, "vault_temp")
    vaultDir.deleteRecursively()
    tempDir.deleteRecursively()

    com.example.security.PrivateVaultManager(context)
    assertTrue("vaultDir must not be created eagerly in constructor", !vaultDir.exists())
    assertTrue("tempDir must not be created eagerly in constructor", !tempDir.exists())
  }

  @Test
  fun `verify media repository cache invalidation helpers`() = kotlinx.coroutines.runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val repository = com.example.data.repository.MediaRepository(context)

    com.example.data.repository.MediaRepository.invalidateCache()
    assertTrue(com.example.data.repository.MediaRepository.isVideoCacheInvalid())
    assertTrue(com.example.data.repository.MediaRepository.isAudioCacheInvalid())

    repository.scanLocalVideos(forceRefresh = true)
    assertTrue(!com.example.data.repository.MediaRepository.isVideoCacheInvalid())

    repository.scanLocalAudios(forceRefresh = true)
    assertTrue(!com.example.data.repository.MediaRepository.isAudioCacheInvalid())

    com.example.data.repository.MediaRepository.invalidateCache()
    assertTrue(com.example.data.repository.MediaRepository.isVideoCacheInvalid())
    assertTrue(com.example.data.repository.MediaRepository.isAudioCacheInvalid())
  }

  @Test
  fun `verify audio player stop clears state for mini player close`() {
    com.example.audio.AudioPlayerManager.stop()
    assertEquals(null, com.example.audio.AudioPlayerManager.currentAudio.value)
    assertEquals(false, com.example.audio.AudioPlayerManager.isPlaying.value)
    assertEquals(0L, com.example.audio.AudioPlayerManager.currentPositionMs.value)
    assertEquals(0L, com.example.audio.AudioPlayerManager.durationMs.value)
  }

  @Test
  fun `verify incremental video scanning detects downloads, copied old files, deletes, and prevents duplicates`() = kotlinx.coroutines.runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val fakeProvider = FakeMediaStoreProvider()
    org.robolectric.shadows.ShadowContentResolver.registerProviderInternal(
      android.provider.MediaStore.AUTHORITY,
      fakeProvider
    )

    com.example.data.repository.MediaRepository.invalidateCache()
    val repository = com.example.data.repository.MediaRepository(context)
    val nowSec = System.currentTimeMillis() / 1000L

    // 1. Seed an existing video + an in-progress download (is_pending = 1)
    fakeProvider.videos.add(
      FakeVideoRow(1L, "existing.mp4", "Existing", 12000L, 5000000L, nowSec - 300, nowSec - 300, "b1", "Camera", 0)
    )
    fakeProvider.videos.add(
      FakeVideoRow(2L, "downloading.mp4", "Downloading", 0L, 0L, nowSec, nowSec, "b2", "Download", 1)
    )

    val initial = repository.syncVideosIncremental(forceRefresh = true)
    assertTrue(initial.changed)
    assertEquals(1, initial.items.size)
    assertEquals("Existing", initial.items.first().title)

    // 2. Repeat check with no changes -> changed = false
    val unchanged = repository.syncVideosIncremental(forceRefresh = false)
    assertEquals(false, unchanged.changed)
    assertEquals(1, unchanged.items.size)

    // 3. Download completes (is_pending flips 1 -> 0 with metadata populated)
    val dlIndex = fakeProvider.videos.indexOfFirst { it.id == 2L }
    fakeProvider.videos[dlIndex] = fakeProvider.videos[dlIndex].copy(
      durationMs = 45000L,
      sizeBytes = 12000000L,
      dateModified = System.currentTimeMillis() / 1000L,
      isPending = 0
    )
    val afterDownload = repository.syncVideosIncremental(forceRefresh = false)
    assertTrue(afterDownload.changed)
    assertEquals(2, afterDownload.items.size)
    assertEquals(setOf(1L, 2L), afterDownload.items.map { it.id }.toSet())

    // 4. Copied/transferred video arrives with an OLD timestamp (1 year ago)
    val oldTs = nowSec - 31_536_000L
    fakeProvider.videos.add(
      FakeVideoRow(3L, "copied_old.mp4", "Copied Old", 90000L, 25000000L, oldTs, oldTs, "b2", "Download", 0)
    )
    val afterCopy = repository.syncVideosIncremental(forceRefresh = false)
    assertTrue(afterCopy.changed)
    assertEquals(3, afterCopy.items.size)
    assertEquals(2, afterCopy.items.count { it.bucketName == "Download" })

    // 5. Duplicate row with same _ID is never duplicated
    fakeProvider.videos.add(fakeProvider.videos.first())
    val afterDupCheck = repository.syncVideosIncremental(forceRefresh = false)
    assertEquals(3, afterDupCheck.items.size)
    assertEquals(3, afterDupCheck.items.map { it.uri }.toSet().size)

    // 6. Deleting video 1 removes it incrementally
    fakeProvider.videos.removeAll { it.id == 1L }
    val afterDelete = repository.syncVideosIncremental(forceRefresh = false)
    assertTrue(afterDelete.changed)
    assertEquals(setOf(2L, 3L), afterDelete.items.map { it.id }.toSet())
  }

  @Test
  fun `verify incremental audio scanning detects transferred audio, updates metadata, and prevents duplicates`() = kotlinx.coroutines.runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val fakeProvider = FakeMediaStoreProvider()
    org.robolectric.shadows.ShadowContentResolver.registerProviderInternal(
      android.provider.MediaStore.AUTHORITY,
      fakeProvider
    )

    com.example.data.repository.MediaRepository.invalidateCache()
    val repository = com.example.data.repository.MediaRepository(context)
    val nowSec = System.currentTimeMillis() / 1000L

    // 1. Seed one track (non-music ringtone should be ignored)
    fakeProvider.audios.add(
      FakeAudioRow(10L, "Song One", "Unknown Artist", "Unknown Album", 180000L, 4000000L, nowSec - 100, nowSec - 100, 1, 0)
    )
    fakeProvider.audios.add(
      FakeAudioRow(11L, "Ringtone", "System", "Ringtones", 5000L, 100000L, nowSec - 50, nowSec - 50, 0, 0)
    )

    val initial = repository.syncAudiosIncremental(forceRefresh = true)
    assertTrue(initial.changed)
    assertEquals(1, initial.items.size)
    assertEquals("Song One", initial.items.first().title)

    // 2. Newly transferred audio added with older timestamp
    val oldTs = nowSec - 86400L * 30L
    fakeProvider.audios.add(
      FakeAudioRow(12L, "Transferred Track", "Artist B", "Album B", 210000L, 6500000L, oldTs, oldTs, 1, 0)
    )
    val afterTransfer = repository.syncAudiosIncremental(forceRefresh = false)
    assertTrue(afterTransfer.changed)
    assertEquals(2, afterTransfer.items.size)

    // 3. In-place metadata update on existing track (title, artist, duration)
    val idx = fakeProvider.audios.indexOfFirst { it.id == 10L }
    fakeProvider.audios[idx] = fakeProvider.audios[idx].copy(
      title = "Song One Remastered",
      artist = "Artist A",
      durationMs = 195000L,
      dateModified = System.currentTimeMillis() / 1000L
    )
    val afterMetadataUpdate = repository.syncAudiosIncremental(forceRefresh = false)
    assertTrue(afterMetadataUpdate.changed)
    val updated = afterMetadataUpdate.items.first { it.id == 10L }
    assertEquals("Song One Remastered", updated.title)
    assertEquals("Artist A", updated.artist)
    assertEquals(195000L, updated.durationMs)
    assertEquals(2, afterMetadataUpdate.items.size)
  }

  @Test
  fun `verify AutoMediaScanner publish and stop lifecycle`() {
    val sampleVideo = VideoItem(
      id = 77L,
      uri = "content://media/external/video/media/77",
      title = "Published Video",
      displayName = "published.mp4",
      durationMs = 10000L,
      sizeBytes = 2000000L,
      width = 1920,
      height = 1080,
      dateAdded = 1000L
    )
    com.example.data.repository.AutoMediaScanner.publishVideos(listOf(sampleVideo))
    assertEquals(listOf(sampleVideo), com.example.data.repository.AutoMediaScanner.videos.value)

    val sampleAudio = com.example.data.model.AudioItem(
      id = 88L,
      uri = "content://media/external/audio/media/88",
      title = "Published Audio",
      artist = "Artist",
      album = "Album",
      durationMs = 180000L,
      sizeBytes = 5000000L,
      dateAdded = 1000L
    )
    com.example.data.repository.AutoMediaScanner.publishAudios(listOf(sampleAudio))
    assertEquals(listOf(sampleAudio), com.example.data.repository.AutoMediaScanner.audios.value)

    com.example.data.repository.AutoMediaScanner.stop()
    assertEquals(false, com.example.data.repository.AutoMediaScanner.isObservingVideos())
    assertEquals(false, com.example.data.repository.AutoMediaScanner.isObservingAudios())
  }

  @Test
  fun `verify rapid theme switching between System Default and Dark Mode`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    com.example.data.preferences.AppPreferences.init(context)

    repeat(10) { i ->
      val nextTheme = if (i % 2 == 0) {
        com.example.data.preferences.AppPreferences.THEME_MIDNIGHT_NAVY
      } else {
        com.example.data.preferences.AppPreferences.THEME_SYSTEM_DEFAULT
      }
      com.example.data.preferences.AppPreferences.setTheme(context, nextTheme)
    }
    assertEquals(com.example.data.preferences.AppPreferences.THEME_SYSTEM_DEFAULT, com.example.data.preferences.AppPreferences.theme.value)

    // Check System Default resolves properly for both light and dark OS modes
    assertTrue(!com.example.ui.theme.getThemeColors(com.example.data.preferences.AppPreferences.THEME_SYSTEM_DEFAULT, isSystemDark = false).isDark)
    assertTrue(com.example.ui.theme.getThemeColors(com.example.data.preferences.AppPreferences.THEME_SYSTEM_DEFAULT, isSystemDark = true).isDark)
  }

  @Test
  fun `verify continuous focal-point pinch-to-zoom math in portrait and landscape`() {
    // 1. Portrait 9:16 (1080 x 1920): pinch 2x centered at top-left quadrant (270, 480)
    val portraitZoom = com.example.ui.player.calculatePinchTransform(
      currentScale = 1.0f,
      currentPanX = 0f,
      currentPanY = 0f,
      scaleDelta = 2.0f,
      prevCentroidX = 270f,
      prevCentroidY = 480f,
      currCentroidX = 270f,
      currCentroidY = 480f,
      viewportWidth = 1080f,
      viewportHeight = 1920f
    )
    assertEquals(2.0f, portraitZoom.scale, 0.001f)
    // Content point (-270, -480) relative to center stays anchored under (270, 480) -> pan = (+270, +480)
    assertEquals(270f, portraitZoom.panX, 0.01f)
    assertEquals(480f, portraitZoom.panY, 0.01f)

    // 2. Landscape 16:9 (1920 x 1080): invalid/negative scaleDelta must never jump or NaN
    val safeNoop = com.example.ui.player.calculatePinchTransform(
      currentScale = 2.0f,
      currentPanX = 120f,
      currentPanY = -80f,
      scaleDelta = Float.NaN,
      prevCentroidX = 960f,
      prevCentroidY = 540f,
      currCentroidX = 960f,
      currCentroidY = 540f,
      viewportWidth = 1920f,
      viewportHeight = 1080f
    )
    assertEquals(2.0f, safeNoop.scale, 0.001f)
    assertEquals(120f, safeNoop.panX, 0.01f)
    assertEquals(-80f, safeNoop.panY, 0.01f)

    // 3. Smooth zoom back out to 1.0x glides pan cleanly to (0, 0) without drifting off-screen
    val zoomedOut = com.example.ui.player.calculatePinchTransform(
      currentScale = 2.0f,
      currentPanX = 400f,
      currentPanY = 200f,
      scaleDelta = 0.25f,
      prevCentroidX = 960f,
      prevCentroidY = 540f,
      currCentroidX = 960f,
      currCentroidY = 540f,
      viewportWidth = 1920f,
      viewportHeight = 1080f
    )
    assertEquals(1.0f, zoomedOut.scale, 0.001f)
    assertEquals(0f, zoomedOut.panX, 0.001f)
    assertEquals(0f, zoomedOut.panY, 0.001f)

    // 4. Pan clamping stays within viewport bounds in landscape 16:9 at 2.0x
    val (clampedX, clampedY) = com.example.ui.player.clampZoomPan(
      scale = 2.0f,
      panX = 5000f,
      panY = -5000f,
      viewportWidth = 1920f,
      viewportHeight = 1080f
    )
    assertEquals(960f, clampedX, 0.01f)
    assertEquals(-540f, clampedY, 0.01f)
  }

  @Test
  fun `seek coordinator accurately computes 5s 10s 15s and 30s step seeks and clamps bounds`() {
    val duration = 120_000L
    for (stepSec in listOf(5L, 10L, 15L, 30L)) {
      val stepMs = stepSec * 1000L
      val forwardCoordinator = com.example.ui.player.SeekCoordinator()
      val fwdTarget = forwardCoordinator.computeStepSeekTarget(
        playerCurrentPosMs = 40_000L,
        durationMs = duration,
        fallbackDurationMs = duration,
        deltaMs = stepMs,
        nowMs = 1_000L
      )
      assertEquals(40_000L + stepMs, fwdTarget)

      val backwardCoordinator = com.example.ui.player.SeekCoordinator()
      val bwdTarget = backwardCoordinator.computeStepSeekTarget(
        playerCurrentPosMs = 40_000L,
        durationMs = duration,
        fallbackDurationMs = duration,
        deltaMs = -stepMs,
        nowMs = 1_000L
      )
      assertEquals(40_000L - stepMs, bwdTarget)

      // Forward clamp at durationMs
      val clampEndCoord = com.example.ui.player.SeekCoordinator()
      val clampedEnd = clampEndCoord.computeStepSeekTarget(
        playerCurrentPosMs = duration - 2_000L,
        durationMs = duration,
        fallbackDurationMs = duration,
        deltaMs = stepMs,
        nowMs = 1_000L
      )
      assertEquals(duration, clampedEnd)

      // Backward clamp at 0L
      val clampStartCoord = com.example.ui.player.SeekCoordinator()
      val clampedStart = clampStartCoord.computeStepSeekTarget(
        playerCurrentPosMs = 2_000L,
        durationMs = duration,
        fallbackDurationMs = duration,
        deltaMs = -stepMs,
        nowMs = 1_000L
      )
      assertEquals(0L, clampedStart)
    }
  }

  @Test
  fun `seek coordinator accumulates rapid forward and mixed seeks despite stale player position`() {
    val coordinator = com.example.ui.player.SeekCoordinator()
    val duration = 300_000L

    // Rapid +10s x3 while ExoPlayer still reports stale 50_000L
    val t1 = coordinator.computeStepSeekTarget(50_000L, duration, duration, 10_000L, nowMs = 1_000L)
    val t2 = coordinator.computeStepSeekTarget(50_000L, duration, duration, 10_000L, nowMs = 1_080L)
    val t3 = coordinator.computeStepSeekTarget(50_000L, duration, duration, 10_000L, nowMs = 1_160L)
    assertEquals(60_000L, t1)
    assertEquals(70_000L, t2)
    assertEquals(80_000L, t3)

    // Rapid mixed seeks (+30s, -15s, -5s -> net +10s from 80_000L = 90_000L)
    val t4 = coordinator.computeStepSeekTarget(50_000L, duration, duration, 30_000L, nowMs = 1_240L)
    val t5 = coordinator.computeStepSeekTarget(50_000L, duration, duration, -15_000L, nowMs = 1_320L)
    val t6 = coordinator.computeStepSeekTarget(50_000L, duration, duration, -5_000L, nowMs = 1_400L)
    assertEquals(110_000L, t4)
    assertEquals(95_000L, t5)
    assertEquals(90_000L, t6)
  }

  @Test
  fun `seek coordinator handles C TIME_UNSET duration using fallback duration`() {
    val coordinator = com.example.ui.player.SeekCoordinator()
    val unsetDuration = androidx.media3.common.C.TIME_UNSET
    val fallbackDuration = 90_000L

    val target = coordinator.computeStepSeekTarget(
      playerCurrentPosMs = 20_000L,
      durationMs = unsetDuration,
      fallbackDurationMs = fallbackDuration,
      deltaMs = 15_000L,
      nowMs = 2_000L
    )
    assertEquals(35_000L, target)

    val clampedCoordinator = com.example.ui.player.SeekCoordinator()
    val clampedFallback = clampedCoordinator.computeStepSeekTarget(
      playerCurrentPosMs = 85_000L,
      durationMs = unsetDuration,
      fallbackDurationMs = fallbackDuration,
      deltaMs = 30_000L,
      nowMs = 2_100L
    )
    assertEquals(90_000L, clampedFallback)
  }

  @Test
  fun `seek coordinator holds requested display position until exoplayer converges`() {
    val coordinator = com.example.ui.player.SeekCoordinator()
    val requested = coordinator.computeStepSeekTarget(
      playerCurrentPosMs = 10_000L,
      durationMs = 180_000L,
      fallbackDurationMs = 180_000L,
      deltaMs = 15_000L,
      nowMs = 5_000L
    )
    assertEquals(25_000L, requested)

    // Pre-seek stale player ticks within window must not bounce UI bar back to 10s
    assertEquals(25_000L, coordinator.resolveDisplayPosition(playerPosMs = 10_150L, nowMs = 5_200L))
    assertEquals(25_000L, coordinator.resolveDisplayPosition(playerPosMs = 18_000L, nowMs = 5_400L))

    // Discontinuity with far position keeps pending; convergence within 500ms clears it
    coordinator.onSeekDiscontinuity(actualPosMs = 19_000L)
    assertEquals(25_000L, coordinator.pendingSeekTargetMs)

    coordinator.onSeekDiscontinuity(actualPosMs = 24_800L)
    assertEquals(null, coordinator.pendingSeekTargetMs)
    assertEquals(25_100L, coordinator.resolveDisplayPosition(playerPosMs = 25_100L, nowMs = 5_600L))

    // Direct scrub target settles via resolveDisplayPosition convergence
    val direct = coordinator.markDirectSeek(targetMs = 100_000L, durationMs = 180_000L, fallbackDurationMs = 180_000L, nowMs = 8_000L)
    assertEquals(100_000L, direct)
    assertEquals(100_000L, coordinator.resolveDisplayPosition(playerPosMs = 50_000L, nowMs = 8_300L))
    assertEquals(99_700L, coordinator.resolveDisplayPosition(playerPosMs = 99_700L, nowMs = 8_500L))
    assertEquals(null, coordinator.pendingSeekTargetMs)
  }

  @Test
  fun `video info dialog colors adapt cleanly across light dark and system default themes`() {
    // 1. Light Mode: Pure White (#FFFFFF) background, Pure Black (#000000) primary text, dark readable gray secondary
    val light = com.example.ui.theme.getVideoInfoDialogColors(
      themeName = com.example.data.preferences.AppPreferences.THEME_WHITE_BLUE,
      isSystemDark = false
    )
    assertEquals(androidx.compose.ui.graphics.Color(0xFFFFFFFF), light.background)
    assertEquals(androidx.compose.ui.graphics.Color(0xFF000000), light.primaryText)
    assertEquals(androidx.compose.ui.graphics.Color(0xFF475569), light.secondaryText)
    assertEquals(com.example.ui.theme.WhiteBlueThemeColors.primary, light.accent)

    // 2. Dark Mode: Deep Midnight (#0B1220) background, Pure White (#FFFFFF) primary text, soft gray secondary
    val darkMidnight = com.example.ui.theme.getVideoInfoDialogColors(
      themeName = com.example.data.preferences.AppPreferences.THEME_MIDNIGHT_NAVY,
      isSystemDark = false
    )
    assertEquals(androidx.compose.ui.graphics.Color(0xFF0B1220), darkMidnight.background)
    assertEquals(androidx.compose.ui.graphics.Color(0xFFFFFFFF), darkMidnight.primaryText)
    assertEquals(com.example.ui.theme.DeepMidnightNavyThemeColors.textSecondary, darkMidnight.secondaryText)
    assertEquals(com.example.ui.theme.DeepMidnightNavyThemeColors.primaryLight, darkMidnight.accent)

    val darkAmoled = com.example.ui.theme.getVideoInfoDialogColors(
      themeName = com.example.data.preferences.AppPreferences.THEME_PURE_DARK,
      isSystemDark = false
    )
    assertEquals(androidx.compose.ui.graphics.Color(0xFF0B1220), darkAmoled.background)
    assertEquals(androidx.compose.ui.graphics.Color(0xFFFFFFFF), darkAmoled.primaryText)

    // 3. System Default adapts dynamically to system dark/light state
    val sysLight = com.example.ui.theme.getVideoInfoDialogColors(
      themeName = com.example.data.preferences.AppPreferences.THEME_SYSTEM_DEFAULT,
      isSystemDark = false
    )
    assertEquals(light, sysLight)

    val sysDark = com.example.ui.theme.getVideoInfoDialogColors(
      themeName = com.example.data.preferences.AppPreferences.THEME_SYSTEM_DEFAULT,
      isSystemDark = true
    )
    assertEquals(darkMidnight, sysDark)
  }


  @Test
  fun `horizontal swipe seek maps left and right movement smoothly with exact clamping`() {
    val movieDuration = 3_030_000L // 50:30
    val startPos = 747_000L        // 12:27

    // Zero delta at drag origin produces exact start position with zero jump
    val (originTarget, originDelta) = com.example.ui.player.calculateHorizontalSeekPosition(
      initialPositionMs = startPos,
      durationMs = movieDuration,
      dragOriginX = 500f,
      currentX = 500f,
      viewportWidth = 1080f
    )
    assertEquals(startPos, originTarget)
    assertEquals(0L, originDelta)

    // Swipe right (+25% viewport width in portrait -> +22.5s forward)
    val (fwdTarget, fwdDelta) = com.example.ui.player.calculateHorizontalSeekPosition(
      initialPositionMs = startPos,
      durationMs = movieDuration,
      dragOriginX = 400f,
      currentX = 670f,
      viewportWidth = 1080f
    )
    assertEquals(startPos + 22_500L, fwdTarget)
    assertEquals(22_500L, fwdDelta)
    assertEquals("+00:22", com.example.ui.player.formatSeekDelta(fwdDelta))

    // Swipe left (-20% viewport width in landscape 2400px -> -18s backward)
    val (bwdTarget, bwdDelta) = com.example.ui.player.calculateHorizontalSeekPosition(
      initialPositionMs = startPos,
      durationMs = movieDuration,
      dragOriginX = 1200f,
      currentX = 720f,
      viewportWidth = 2400f
    )
    assertEquals(startPos - 18_000L, bwdTarget)
    assertEquals(-18_000L, bwdDelta)
    assertEquals("-00:18", com.example.ui.player.formatSeekDelta(bwdDelta))

    // Clamps cleanly at 0L when swiping far left near beginning
    val (clampedStart, clampedStartDelta) = com.example.ui.player.calculateHorizontalSeekPosition(
      initialPositionMs = 5_000L,
      durationMs = movieDuration,
      dragOriginX = 800f,
      currentX = 0f,
      viewportWidth = 1080f
    )
    assertEquals(0L, clampedStart)
    assertEquals(-5_000L, clampedStartDelta)

    // Clamps cleanly at durationMs when swiping far right near end
    val (clampedEnd, clampedEndDelta) = com.example.ui.player.calculateHorizontalSeekPosition(
      initialPositionMs = movieDuration - 4_000L,
      durationMs = movieDuration,
      dragOriginX = 100f,
      currentX = 1000f,
      viewportWidth = 1080f
    )
    assertEquals(movieDuration, clampedEnd)
    assertEquals(4_000L, clampedEndDelta)

    // Short 20s video scales proportionally across full viewport width
    val (shortMid, shortDelta) = com.example.ui.player.calculateHorizontalSeekPosition(
      initialPositionMs = 5_000L,
      durationMs = 20_000L,
      dragOriginX = 250f,
      currentX = 750f,
      viewportWidth = 1000f
    )
    assertEquals(15_000L, shortMid)
    assertEquals(10_000L, shortDelta)
  }
}

private data class FakeVideoRow(
  val id: Long,
  val displayName: String,
  val title: String,
  val durationMs: Long,
  val sizeBytes: Long,
  val dateAdded: Long,
  val dateModified: Long,
  val bucketId: String,
  val bucketName: String,
  val isPending: Int
)

private data class FakeAudioRow(
  val id: Long,
  val title: String,
  val artist: String,
  val album: String,
  val durationMs: Long,
  val sizeBytes: Long,
  val dateAdded: Long,
  val dateModified: Long,
  val isMusic: Int,
  val isPending: Int
)

private class FakeMediaStoreProvider : android.content.ContentProvider() {
  val videos = mutableListOf<FakeVideoRow>()
  val audios = mutableListOf<FakeAudioRow>()

  override fun onCreate(): Boolean = true

  override fun query(
    uri: android.net.Uri,
    projection: Array<out String>?,
    selection: String?,
    selectionArgs: Array<out String>?,
    sortOrder: String?
  ): android.database.Cursor {
    val cols = projection ?: arrayOf(android.provider.MediaStore.MediaColumns._ID)
    val cursor = android.database.MatrixCursor(cols)

    val idSet = Regex("_id IN \\(([0-9,]+)\\)").find(selection ?: "")
      ?.groupValues?.get(1)
      ?.split(",")
      ?.mapNotNull { it.trim().toLongOrNull() }
      ?.toSet()

    val isDelta = selection?.contains("date_modified >=") == true && (selectionArgs?.isNotEmpty() == true)
    val deltaThreshold = if (isDelta) selectionArgs!![0].toLongOrNull() ?: 0L else 0L
    val filterPending = selection?.contains("is_pending = 0") == true
    val filterMusic = selection?.contains("is_music != 0") == true

    if (uri.toString().contains("/video/")) {
      val rows = videos.filter { row ->
        (!filterPending || row.isPending == 0) &&
          (idSet == null || row.id in idSet) &&
          (!isDelta || row.dateModified >= deltaThreshold || row.dateAdded >= deltaThreshold)
      }
      for (row in rows) {
        val values = cols.map { col ->
          when (col) {
            android.provider.MediaStore.Video.Media._ID -> row.id
            android.provider.MediaStore.Video.Media.DISPLAY_NAME -> row.displayName
            android.provider.MediaStore.Video.Media.TITLE -> row.title
            android.provider.MediaStore.Video.Media.DURATION -> row.durationMs
            android.provider.MediaStore.Video.Media.SIZE -> row.sizeBytes
            android.provider.MediaStore.Video.Media.WIDTH -> 1920
            android.provider.MediaStore.Video.Media.HEIGHT -> 1080
            android.provider.MediaStore.Video.Media.DATE_ADDED -> row.dateAdded
            android.provider.MediaStore.Video.Media.DATE_MODIFIED -> row.dateModified
            android.provider.MediaStore.Video.Media.DATA -> "/storage/emulated/0/${row.bucketName}/${row.displayName}"
            android.provider.MediaStore.Video.Media.BUCKET_ID -> row.bucketId
            android.provider.MediaStore.Video.Media.BUCKET_DISPLAY_NAME -> row.bucketName
            else -> null
          }
        }.toTypedArray<Any?>()
        cursor.addRow(values)
      }
    } else if (uri.toString().contains("/audio/")) {
      val rows = audios.filter { row ->
        (!filterMusic || row.isMusic != 0) &&
          (!filterPending || row.isPending == 0) &&
          (idSet == null || row.id in idSet) &&
          (!isDelta || row.dateModified >= deltaThreshold || row.dateAdded >= deltaThreshold)
      }
      for (row in rows) {
        val values = cols.map { col ->
          when (col) {
            android.provider.MediaStore.Audio.Media._ID -> row.id
            android.provider.MediaStore.Audio.Media.TITLE -> row.title
            android.provider.MediaStore.Audio.Media.ARTIST -> row.artist
            android.provider.MediaStore.Audio.Media.ALBUM -> row.album
            android.provider.MediaStore.Audio.Media.DURATION -> row.durationMs
            android.provider.MediaStore.Audio.Media.SIZE -> row.sizeBytes
            android.provider.MediaStore.Audio.Media.DATE_ADDED -> row.dateAdded
            android.provider.MediaStore.Audio.Media.DATE_MODIFIED -> row.dateModified
            android.provider.MediaStore.Audio.Media.ALBUM_ID -> 1L
            else -> null
          }
        }.toTypedArray<Any?>()
        cursor.addRow(values)
      }
    }

    return cursor
  }

  override fun getType(uri: android.net.Uri): String? = null
  override fun insert(uri: android.net.Uri, values: android.content.ContentValues?): android.net.Uri? = null
  override fun delete(uri: android.net.Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
  override fun update(uri: android.net.Uri, values: android.content.ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0
}
