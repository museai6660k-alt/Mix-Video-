package com.example

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.media.MediaMetadata
import android.media.session.PlaybackState
import android.view.KeyEvent
import androidx.test.core.app.ApplicationProvider
import com.example.audio.AudioArtworkLoader
import com.example.audio.AudioPlaybackService
import com.example.audio.AudioPlayerManager
import com.example.data.model.AudioItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class BackgroundAudioAndNotificationTest {

    private fun sampleAudio(
        id: Long = 42L,
        uri: String = "content://media/external/audio/media/42",
        title: String = "Midnight Echoes",
        artist: String = "Aurora Wave",
        album: String = "Electric Horizon",
        durationMs: Long = 215_000L,
        albumArtUri: String? = "content://media/external/audio/albumart/99"
    ) = AudioItem(
        id = id,
        uri = uri,
        title = title,
        artist = artist,
        album = album,
        durationMs = durationMs,
        sizeBytes = 5_242_880L,
        dateAdded = 1_700_000_000L,
        albumArtUri = albumArtUri
    )

    @Test
    fun `centerCropSquareBitmap produces crisp square artwork without stretching portrait or landscape covers`() {
        // Wide landscape cover: red center square flanked by green sidebars
        val landscape = Bitmap.createBitmap(1200, 600, Bitmap.Config.ARGB_8888)
        val lc = Canvas(landscape)
        lc.drawColor(Color.GREEN)
        val centerPaint = android.graphics.Paint().apply { color = Color.RED }
        lc.drawRect(300f, 0f, 900f, 600f, centerPaint)

        val cropped = AudioArtworkLoader.centerCropSquareBitmap(landscape, 512)
        assertEquals(512, cropped.width)
        assertEquals(512, cropped.height)
        assertEquals(Bitmap.Config.ARGB_8888, cropped.config)
        // Outer corners after center-cropping should be red, proving green wings were cropped instead of squished
        assertEquals(Color.RED, cropped.getPixel(10, 10))
        assertEquals(Color.RED, cropped.getPixel(500, 500))
        assertEquals(Color.RED, cropped.getPixel(256, 256))

        // Tall portrait cover: blue center square flanked by yellow top/bottom bars
        val portrait = Bitmap.createBitmap(400, 1000, Bitmap.Config.ARGB_8888)
        val pc = Canvas(portrait)
        pc.drawColor(Color.YELLOW)
        val bluePaint = android.graphics.Paint().apply { color = Color.BLUE }
        pc.drawRect(0f, 300f, 400f, 700f, bluePaint)

        val croppedPortrait = AudioArtworkLoader.centerCropSquareBitmap(portrait, 512)
        assertEquals(512, croppedPortrait.width)
        assertEquals(512, croppedPortrait.height)
        assertEquals(Color.BLUE, croppedPortrait.getPixel(256, 256))
        assertEquals(Color.BLUE, croppedPortrait.getPixel(20, 20))
    }

    @Test
    fun `calculateInSampleSize downsamples high-res artwork safely`() {
        assertEquals(8, AudioArtworkLoader.calculateInSampleSize(4096, 4096, 512))
        assertEquals(2, AudioArtworkLoader.calculateInSampleSize(2400, 1600, 512))
        assertEquals(1, AudioArtworkLoader.calculateInSampleSize(512, 512, 512))
        assertEquals(1, AudioArtworkLoader.calculateInSampleSize(300, 300, 512))
    }

    @Test
    fun `default Mix Video artwork is high-res square and cached cleanly`() {
        AudioArtworkLoader.clearCache()
        val first = AudioArtworkLoader.getOrCreateDefaultArtwork()
        val second = AudioArtworkLoader.getOrCreateDefaultArtwork()
        assertNotNull(first)
        assertEquals(AudioArtworkLoader.TARGET_ARTWORK_SIZE_PX, first.width)
        assertEquals(AudioArtworkLoader.TARGET_ARTWORK_SIZE_PX, first.height)
        assertFalse(first.isRecycled)
        assertSame("Default artwork should be reused from cache", first, second)
    }

    @Test
    fun `artist and album normalization strips MediaStore unknown placeholders`() {
        assertEquals("Unknown Artist", AudioArtworkLoader.normalizeArtist(null))
        assertEquals("Unknown Artist", AudioArtworkLoader.normalizeArtist("   "))
        assertEquals("Unknown Artist", AudioArtworkLoader.normalizeArtist("<unknown>"))
        assertEquals("Arijit Singh", AudioArtworkLoader.normalizeArtist("  Arijit Singh "))

        assertEquals("", AudioArtworkLoader.normalizeAlbum(null))
        assertEquals("", AudioArtworkLoader.normalizeAlbum("<unknown>"))
        assertEquals("", AudioArtworkLoader.normalizeAlbum("Unknown Album"))
        assertEquals("Night Drive", AudioArtworkLoader.normalizeAlbum(" Night Drive "))
    }

    @Test
    fun `update intent forwards real audio uri and metadata extras`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val track = sampleAudio()
        val intent = AudioPlaybackService.buildUpdateIntent(
            context = context,
            audio = track,
            isPlaying = true,
            positionMs = 45_000L,
            durationMs = 215_000L
        )
        assertEquals(AudioPlaybackService.ACTION_UPDATE, intent.action)
        assertEquals(42L, intent.getLongExtra(AudioPlaybackService.EXTRA_AUDIO_ID, -1L))
        assertEquals(track.uri, intent.getStringExtra(AudioPlaybackService.EXTRA_AUDIO_URI))
        assertEquals(track.title, intent.getStringExtra(AudioPlaybackService.EXTRA_TITLE))
        assertEquals(track.artist, intent.getStringExtra(AudioPlaybackService.EXTRA_ARTIST))
        assertEquals(track.album, intent.getStringExtra(AudioPlaybackService.EXTRA_ALBUM))
        assertEquals(track.albumArtUri, intent.getStringExtra(AudioPlaybackService.EXTRA_ART_URI))
        assertEquals(true, intent.getBooleanExtra(AudioPlaybackService.EXTRA_IS_PLAYING, false))
        assertEquals(45_000L, intent.getLongExtra(AudioPlaybackService.EXTRA_POSITION, -1L))
        assertEquals(215_000L, intent.getLongExtra(AudioPlaybackService.EXTRA_DURATION, -1L))
    }

    @Test
    fun `service configures MediaStyle notification, MediaSession lock screen metadata, and artwork`() {
        val controller = Robolectric.buildService(AudioPlaybackService::class.java).create()
        val service = controller.get()
        try {
            assertTrue(AudioPlaybackService.isServiceRunning)

            val nm = service.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channel = nm.getNotificationChannel(AudioPlaybackService.CHANNEL_ID)
            assertNotNull("Playback notification channel must exist", channel)
            assertEquals(NotificationManager.IMPORTANCE_LOW, channel.importance)
            assertEquals(Notification.VISIBILITY_PUBLIC, channel.lockscreenVisibility)
            assertFalse(channel.canShowBadge())

            val artwork = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888).apply {
                eraseColor(Color.rgb(7, 156, 245))
            }
            val track = sampleAudio()

            service.updateMediaSessionState(
                audio = track,
                playing = true,
                pos = 30_000L,
                duration = 215_000L,
                artwork = artwork
            )

            val session = service.mediaSession
            assertNotNull(session)
            val meta = service.lastMetadata
            assertNotNull(meta)
            assertEquals("Midnight Echoes", meta!!.getString(MediaMetadata.METADATA_KEY_TITLE))
            assertEquals("Aurora Wave", meta.getString(MediaMetadata.METADATA_KEY_ARTIST))
            assertEquals("Electric Horizon", meta.getString(MediaMetadata.METADATA_KEY_ALBUM))
            assertEquals(215_000L, meta.getLong(MediaMetadata.METADATA_KEY_DURATION))
            assertNotNull(meta.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART))
            assertNotNull(meta.getBitmap(MediaMetadata.METADATA_KEY_ART))
            assertNotNull(meta.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON))

            val state = service.lastPlaybackState
            assertNotNull(state)
            assertEquals(PlaybackState.STATE_PLAYING, state!!.state)
            assertEquals(30_000L, state.position)
            assertEquals(1.0f, state.playbackSpeed, 0.01f)
            assertTrue((state.actions and PlaybackState.ACTION_SKIP_TO_PREVIOUS) != 0L)
            assertTrue((state.actions and PlaybackState.ACTION_SKIP_TO_NEXT) != 0L)
            assertTrue((state.actions and PlaybackState.ACTION_SEEK_TO) != 0L)
            assertTrue((state.actions and PlaybackState.ACTION_STOP) != 0L)
            assertTrue(state.customActions.any { it.action == AudioPlaybackService.ACTION_STOP })

            val playingNotif = service.buildMediaNotification(track, playing = true, artwork = artwork)
            assertEquals("Midnight Echoes", playingNotif.extras.getString(Notification.EXTRA_TITLE))
            assertEquals("Aurora Wave", playingNotif.extras.getString(Notification.EXTRA_TEXT))
            assertEquals("Electric Horizon", playingNotif.extras.getString(Notification.EXTRA_SUB_TEXT))
            assertEquals(Notification.VISIBILITY_PUBLIC, playingNotif.visibility)
            assertEquals(Notification.CATEGORY_TRANSPORT, playingNotif.category)
            assertTrue((playingNotif.flags and Notification.FLAG_ONGOING_EVENT) != 0)
            assertNotNull(playingNotif.contentIntent)
            assertNotNull(playingNotif.deleteIntent)
            assertNotNull(playingNotif.getLargeIcon())
            assertEquals(4, playingNotif.actions.size)
            assertEquals("Previous", playingNotif.actions[0].title.toString())
            assertEquals("Pause", playingNotif.actions[1].title.toString())
            assertEquals("Next", playingNotif.actions[2].title.toString())
            assertEquals("Stop", playingNotif.actions[3].title.toString())

            val pausedNotif = service.buildMediaNotification(
                track.copy(album = "<unknown>"),
                playing = false,
                artwork = artwork
            )
            assertEquals("Play", pausedNotif.actions[1].title.toString())
            assertEquals(0, pausedNotif.flags and Notification.FLAG_ONGOING_EVENT)
            assertNull(pausedNotif.extras.getString(Notification.EXTRA_SUB_TEXT))
        } finally {
            controller.destroy()
            assertFalse(AudioPlaybackService.isServiceRunning)
            assertNull(service.mediaSession)
        }
    }

    @Test
    fun `service handles Bluetooth and headset media key codes cleanly`() {
        val controller = Robolectric.buildService(AudioPlaybackService::class.java).create()
        val service = controller.get()
        try {
            assertTrue(service.handleMediaKeyCode(KeyEvent.KEYCODE_MEDIA_PLAY))
            assertTrue(service.handleMediaKeyCode(KeyEvent.KEYCODE_MEDIA_PAUSE))
            assertTrue(service.handleMediaKeyCode(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE))
            assertTrue(service.handleMediaKeyCode(KeyEvent.KEYCODE_HEADSETHOOK))
            assertTrue(service.handleMediaKeyCode(KeyEvent.KEYCODE_MEDIA_NEXT))
            assertTrue(service.handleMediaKeyCode(KeyEvent.KEYCODE_MEDIA_PREVIOUS))
            assertTrue(service.handleMediaKeyCode(KeyEvent.KEYCODE_MEDIA_STOP))
            assertFalse(service.handleMediaKeyCode(KeyEvent.KEYCODE_VOLUME_UP))
        } finally {
            controller.destroy()
        }
    }

    @Test
    fun `playlist queue advances cleanly, wraps around, and shuffle avoids immediate repeat`() {
        val t1 = sampleAudio(id = 1L, uri = "content://audio/1", title = "One")
        val t2 = sampleAudio(id = 2L, uri = "content://audio/2", title = "Two")
        val t3 = sampleAudio(id = 3L, uri = "content://audio/3", title = "Three")
        val queue = listOf(t1, t2, t3)

        assertEquals(t2, AudioPlayerManager.selectNextTrack(queue, t1, shuffle = false))
        assertEquals(t3, AudioPlayerManager.selectNextTrack(queue, t2, shuffle = false))
        assertEquals(t1, AudioPlayerManager.selectNextTrack(queue, t3, shuffle = false))

        assertEquals(t3, AudioPlayerManager.selectPreviousTrack(queue, t1))
        assertEquals(t1, AudioPlayerManager.selectPreviousTrack(queue, t2))
        assertEquals(t2, AudioPlayerManager.selectPreviousTrack(queue, t3))

        repeat(20) {
            val shuffled = AudioPlayerManager.selectNextTrack(queue, t2, shuffle = true)
            assertNotNull(shuffled)
            assertTrue("Shuffle must pick a different track when playlist has >1 item", shuffled!!.uri != t2.uri)
        }
    }
}
