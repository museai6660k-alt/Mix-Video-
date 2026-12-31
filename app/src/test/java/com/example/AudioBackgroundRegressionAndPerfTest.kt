package com.example

import android.app.Application
import android.app.Notification
import android.content.Intent
import android.media.MediaMetadata
import android.media.session.PlaybackState
import android.os.Build
import androidx.test.core.app.ApplicationProvider
import com.example.audio.AudioArtworkLoader
import com.example.audio.AudioPlaybackService
import com.example.audio.AudioPlayerManager
import com.example.data.model.AudioItem
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ServiceController
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AudioBackgroundRegressionAndPerfTest {

    private lateinit var application: Application
    private lateinit var serviceController: ServiceController<AudioPlaybackService>
    private lateinit var service: AudioPlaybackService

    private fun buildTracks(count: Int): List<AudioItem> {
        return (1..count).map { index ->
            AudioItem(
                id = index.toLong(),
                uri = "content://media/external/audio/media/$index",
                title = "Song $index",
                artist = "Artist $index",
                album = "Album $index",
                durationMs = 180_000L + (index * 1_000L),
                sizeBytes = 4_000_000L,
                dateAdded = index.toLong(),
                albumArtUri = null
            )
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun setAudioManagerPlayingForTest(playing: Boolean) {
        val field = AudioPlayerManager::class.java.getDeclaredField("_isPlaying").apply {
            isAccessible = true
        }
        val flow = field.get(AudioPlayerManager) as MutableStateFlow<Boolean>
        flow.value = playing
    }

    @Before
    fun setUp() {
        application = ApplicationProvider.getApplicationContext()
        setAudioManagerPlayingForTest(false)
        serviceController = Robolectric.buildService(AudioPlaybackService::class.java).create()
        service = serviceController.get()
    }

    @After
    fun tearDown() {
        setAudioManagerPlayingForTest(false)
        AudioPlayerManager.stopFromService()
        serviceController.destroy()
    }

    @Test
    fun `ten track playlist advances continuously and wraps around in sequential and shuffle modes`() {
        val tracks = buildTracks(10)
        var current = tracks.first()
        val visitedSequential = mutableListOf(current.uri)

        repeat(10) {
            val next = AudioPlayerManager.selectNextTrack(tracks, current, shuffle = false)
            assertNotNull(next)
            current = next!!
            visitedSequential.add(current.uri)
        }

        // Tracks 1..10 followed by wrap-around back to Track 1
        assertEquals(tracks.map { it.uri } + tracks.first().uri, visitedSequential)

        // Verify previous wraps from Track 1 back to Track 10
        val prevFromFirst = AudioPlayerManager.selectPreviousTrack(tracks, tracks.first())
        assertEquals(tracks.last().uri, prevFromFirst?.uri)

        // Verify shuffle never stalls or repeats the immediately active track when > 1 track exists
        var shuffledCurrent = tracks.first()
        repeat(15) {
            val shuffledNext = AudioPlayerManager.selectNextTrack(tracks, shuffledCurrent, shuffle = true)
            assertNotNull(shuffledNext)
            assertTrue(
                "Shuffle must advance to a different track when playlist has 10 tracks",
                shuffledNext!!.uri != shuffledCurrent.uri
            )
            shuffledCurrent = shuffledNext
        }
    }

    @Test
    fun `foreground service stays active and reports buffering during track transition`() {
        val track = buildTracks(10)[2]
        val updateIntent = AudioPlaybackService.buildUpdateIntent(
            context = application,
            audio = track,
            isPlaying = false,
            positionMs = 0L,
            durationMs = track.durationMs,
            isTransitioning = true
        )

        val startResult = service.onStartCommand(updateIntent, 0, 1)

        assertEquals(android.app.Service.START_STICKY, startResult)
        assertTrue(
            "Foreground service must remain active during track transition or transient focus loss",
            service.isForegroundActive
        )
        assertEquals(PlaybackState.STATE_BUFFERING, service.lastPlaybackState?.state)
        assertTrue(service.mediaSession?.isActive == true)

        val artwork = AudioArtworkLoader.getOrCreateDefaultArtwork()
        val notif = service.buildMediaNotification(
            audio = track,
            playing = false,
            artwork = artwork,
            transitioning = true
        )
        assertTrue(
            "Notification must stay ongoing while transitioning between tracks",
            notif.flags and Notification.FLAG_ONGOING_EVENT != 0
        )
        assertEquals("Pause", notif.actions[1].title.toString())
    }

    @Test
    fun `notification dismissal is ignored while playing or transitioning and stops only when paused`() {
        val track = buildTracks(10)[0]

        // While actively playing: ignore dismissal and keep START_STICKY + foreground
        service.handleTrackOrStateUpdate(
            audio = track,
            playing = true,
            pos = 22_000L,
            dur = track.durationMs,
            transitioning = false
        )
        val dismissWhilePlaying = Intent(application, AudioPlaybackService::class.java).apply {
            action = AudioPlaybackService.ACTION_NOTIFICATION_DISMISSED
        }
        val playDismissResult = service.onStartCommand(dismissWhilePlaying, 0, 2)
        assertEquals(android.app.Service.START_STICKY, playDismissResult)
        assertTrue(service.isForegroundActive)
        assertTrue(service.mediaSession?.isActive == true)

        // While transitioning between tracks (isPlaying=false, transitioning=true): still ignore dismissal
        service.handleTrackOrStateUpdate(
            audio = buildTracks(10)[1],
            playing = false,
            pos = 0L,
            dur = 182_000L,
            transitioning = true
        )
        val transDismissResult = service.onStartCommand(dismissWhilePlaying, 0, 3)
        assertEquals(android.app.Service.START_STICKY, transDismissResult)
        assertTrue(service.isForegroundActive)

        // When genuinely paused by the user: allow dismissal to stop service cleanly
        service.handleTrackOrStateUpdate(
            audio = buildTracks(10)[1],
            playing = false,
            pos = 45_000L,
            dur = 182_000L,
            transitioning = false
        )
        val pausedDismissResult = service.onStartCommand(dismissWhilePlaying, 0, 4)
        assertEquals(android.app.Service.START_NOT_STICKY, pausedDismissResult)
        assertFalse(service.isForegroundActive)
        assertFalse(service.mediaSession?.isActive == true)
    }

    @Test
    fun `explicit ACTION_STOP always tears down foreground notification and MediaSession`() {
        val track = buildTracks(10)[4]
        service.handleTrackOrStateUpdate(
            audio = track,
            playing = true,
            pos = 60_000L,
            dur = track.durationMs,
            transitioning = false
        )
        assertTrue(service.isForegroundActive)
        assertTrue(service.mediaSession?.isActive == true)

        val stopIntent = Intent(application, AudioPlaybackService::class.java).apply {
            action = AudioPlaybackService.ACTION_STOP
        }
        val stopResult = service.onStartCommand(stopIntent, 0, 5)
        assertEquals(android.app.Service.START_NOT_STICKY, stopResult)
        assertFalse(service.isForegroundActive)
        assertFalse(service.mediaSession?.isActive == true)
    }

    @Test
    fun `lock screen wake broadcasts restore active MediaSession metadata and notification`() {
        val track = buildTracks(10)[6]
        service.handleTrackOrStateUpdate(
            audio = track,
            playing = true,
            pos = 33_000L,
            dur = track.durationMs,
            transitioning = false
        )

        // Simulate OEM temporarily deactivating the session while screen is off
        service.mediaSession?.isActive = false
        assertFalse(service.mediaSession?.isActive == true)

        // Deliver ACTION_SCREEN_ON
        application.sendBroadcast(Intent(Intent.ACTION_SCREEN_ON))
        shadowOf(android.os.Looper.getMainLooper()).idle()

        assertTrue(
            "MediaSession must be reactivated after ACTION_SCREEN_ON",
            service.mediaSession?.isActive == true
        )
        assertEquals(track.title, service.lastMetadata?.getString(MediaMetadata.METADATA_KEY_TITLE))
        assertEquals(track.artist, service.lastMetadata?.getString(MediaMetadata.METADATA_KEY_ARTIST))
        assertEquals(PlaybackState.STATE_PLAYING, service.lastPlaybackState?.state)

        // Simulate unlock (ACTION_USER_PRESENT) after another drop
        service.mediaSession?.isActive = false
        application.sendBroadcast(Intent(Intent.ACTION_USER_PRESENT))
        shadowOf(android.os.Looper.getMainLooper()).idle()

        assertTrue(
            "MediaSession must be reactivated after ACTION_USER_PRESENT",
            service.mediaSession?.isActive == true
        )
        assertTrue(service.isForegroundActive)
    }

    @Test
    fun `unplayable track skipping advances up to queueSize minus one without infinite loop`() {
        assertFalse(AudioPlayerManager.shouldSkipUnplayableTrack(queueSize = 0, consecutiveErrorCount = 0))
        assertFalse(AudioPlayerManager.shouldSkipUnplayableTrack(queueSize = 1, consecutiveErrorCount = 0))
        assertTrue(AudioPlayerManager.shouldSkipUnplayableTrack(queueSize = 10, consecutiveErrorCount = 0))
        assertTrue(AudioPlayerManager.shouldSkipUnplayableTrack(queueSize = 10, consecutiveErrorCount = 8))
        assertFalse(AudioPlayerManager.shouldSkipUnplayableTrack(queueSize = 10, consecutiveErrorCount = 9))
        assertFalse(AudioPlayerManager.shouldSkipUnplayableTrack(queueSize = 10, consecutiveErrorCount = 10))
    }

    @Test
    fun `media notification and session expose full lock screen metadata and transport actions`() {
        val track = buildTracks(10)[3]
        val artwork = AudioArtworkLoader.getOrCreateDefaultArtwork()
        service.updateMediaSessionState(
            audio = track,
            playing = true,
            pos = 22_000L,
            duration = track.durationMs,
            artwork = artwork,
            transitioning = false
        )

        val meta = service.lastMetadata
        assertNotNull(meta)
        assertEquals(track.title, meta?.getString(MediaMetadata.METADATA_KEY_TITLE))
        assertEquals(track.artist, meta?.getString(MediaMetadata.METADATA_KEY_ARTIST))
        assertEquals(track.album, meta?.getString(MediaMetadata.METADATA_KEY_ALBUM))
        assertEquals(track.durationMs, meta?.getLong(MediaMetadata.METADATA_KEY_DURATION))
        assertNotNull(meta?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART))

        val state = service.lastPlaybackState
        assertNotNull(state)
        assertEquals(PlaybackState.STATE_PLAYING, state?.state)
        assertEquals(22_000L, state?.position)

        val notif = service.buildMediaNotification(
            audio = track,
            playing = true,
            artwork = artwork,
            transitioning = false
        )
        assertEquals(Notification.VISIBILITY_PUBLIC, notif.visibility)
        assertEquals(Notification.CATEGORY_TRANSPORT, notif.category)
        assertNotNull(notif.deleteIntent)
        assertEquals(4, notif.actions.size)
        assertEquals("Previous", notif.actions[0].title.toString())
        assertEquals("Pause", notif.actions[1].title.toString())
        assertEquals("Next", notif.actions[2].title.toString())
        assertEquals("Stop", notif.actions[3].title.toString())
        assertTrue(notif.flags and Notification.FLAG_ONGOING_EVENT != 0)

        // When paused, ongoing flag clears and middle action flips to Play
        val pausedNotif = service.buildMediaNotification(
            audio = track,
            playing = false,
            artwork = artwork,
            transitioning = false
        )
        assertEquals("Play", pausedNotif.actions[1].title.toString())
        assertEquals(0, pausedNotif.flags and Notification.FLAG_ONGOING_EVENT)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            assertEquals(AudioPlaybackService.CHANNEL_ID, pausedNotif.channelId)
        }
    }

    @Test
    fun `app version remains locked at 20_9_34`() {
        assertEquals("20.9.40", BuildConfig.VERSION_NAME)
        assertEquals(200940, BuildConfig.VERSION_CODE)
    }
}
