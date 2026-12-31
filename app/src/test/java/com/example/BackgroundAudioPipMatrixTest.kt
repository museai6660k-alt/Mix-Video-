package com.example

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.media.MediaMetadata
import android.media.session.PlaybackState
import androidx.media3.common.C
import androidx.test.core.app.ApplicationProvider
import com.example.playback.BackgroundVideoCallbacks
import com.example.playback.MixVideoPlayerEngine
import com.example.playback.VideoBackgroundPlaybackService
import com.example.ui.player.StopTransitionAction
import com.example.ui.player.resolvePipClosedAction
import com.example.ui.player.resolveStopTransitionAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BackgroundAudioPipMatrixTest {

    @Test
    fun `headphone OFF and square OFF pauses playback on minimize and screen lock`() {
        assertEquals(
            StopTransitionAction.PAUSE_PLAYBACK,
            resolveStopTransitionAction(
                isInPip = false,
                wasInPipSession = false,
                backgroundAudioActive = false,
                isScreenInteractive = true
            )
        )
        assertEquals(
            StopTransitionAction.PAUSE_PLAYBACK,
            resolveStopTransitionAction(
                isInPip = false,
                wasInPipSession = false,
                backgroundAudioActive = false,
                isScreenInteractive = false
            )
        )
    }

    @Test
    fun `headphone ON and square OFF keeps seamless background audio across minimize and screen lock`() {
        assertEquals(
            StopTransitionAction.ENTER_BACKGROUND_AUDIO,
            resolveStopTransitionAction(
                isInPip = false,
                wasInPipSession = false,
                backgroundAudioActive = true,
                isScreenInteractive = true
            )
        )
        assertEquals(
            StopTransitionAction.ENTER_BACKGROUND_AUDIO,
            resolveStopTransitionAction(
                isInPip = false,
                wasInPipSession = false,
                backgroundAudioActive = true,
                isScreenInteractive = false
            )
        )
    }

    @Test
    fun `headphone OFF and square ON keeps PiP on interactive minimize and pauses when PiP closes`() {
        assertEquals(
            StopTransitionAction.KEEP_IN_PIP,
            resolveStopTransitionAction(
                isInPip = true,
                wasInPipSession = true,
                backgroundAudioActive = false,
                isScreenInteractive = true
            )
        )
        assertEquals(
            StopTransitionAction.PAUSE_PLAYBACK,
            resolvePipClosedAction(
                backgroundAudioActive = false,
                isScreenInteractive = true
            )
        )
        assertEquals(
            StopTransitionAction.PAUSE_PLAYBACK,
            resolvePipClosedAction(
                backgroundAudioActive = false,
                isScreenInteractive = false
            )
        )
    }

    @Test
    fun `headphone ON and square ON keeps PiP interactively and transitions to background audio on screen off`() {
        assertEquals(
            StopTransitionAction.KEEP_IN_PIP,
            resolveStopTransitionAction(
                isInPip = true,
                wasInPipSession = true,
                backgroundAudioActive = true,
                isScreenInteractive = true
            )
        )
        assertEquals(
            StopTransitionAction.ENTER_BACKGROUND_AUDIO,
            resolvePipClosedAction(
                backgroundAudioActive = true,
                isScreenInteractive = false
            )
        )
        assertEquals(
            StopTransitionAction.PAUSE_PLAYBACK,
            resolvePipClosedAction(
                backgroundAudioActive = true,
                isScreenInteractive = true
            )
        )
    }

    @Test
    fun `player buffer config supports jitter-free playback and toggles video track without recreating player`() {
        val videoBuffers = MixVideoPlayerEngine.computeBufferConfig(isLowRamDevice = false, audioOnly = false)
        assertTrue(videoBuffers.minBufferMs >= 4_000)
        assertTrue(videoBuffers.maxBufferMs >= 12_000)
        assertTrue(videoBuffers.backBufferMs >= 6_000)

        val context = ApplicationProvider.getApplicationContext<Context>()
        val player = MixVideoPlayerEngine.buildVideoPlayer(context)
        try {
            assertFalse(player.trackSelectionParameters.disabledTrackTypes.contains(C.TRACK_TYPE_VIDEO))
            assertFalse(player.trackSelectionParameters.disabledTrackTypes.contains(C.TRACK_TYPE_AUDIO))

            MixVideoPlayerEngine.setVideoTrackDisabledForBackground(player, true)
            assertTrue(player.trackSelectionParameters.disabledTrackTypes.contains(C.TRACK_TYPE_VIDEO))
            assertFalse(
                "Audio track must remain enabled during background audio mode",
                player.trackSelectionParameters.disabledTrackTypes.contains(C.TRACK_TYPE_AUDIO)
            )

            MixVideoPlayerEngine.setVideoTrackDisabledForBackground(player, false)
            assertFalse(player.trackSelectionParameters.disabledTrackTypes.contains(C.TRACK_TYPE_VIDEO))
        } finally {
            player.release()
        }
    }

    @Test
    fun `VideoBackgroundPlaybackService manages MediaSession, notification actions, and playback callbacks`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        var playCalls = 0
        var pauseCalls = 0
        var nextCalls = 0
        var prevCalls = 0
        var stopCalls = 0

        val cb = object : BackgroundVideoCallbacks {
            override fun onPlay() { playCalls++ }
            override fun onPause() { pauseCalls++ }
            override fun onNext() { nextCalls++ }
            override fun onPrevious() { prevCalls++ }
            override fun onStop() { stopCalls++ }
        }
        VideoBackgroundPlaybackService.registerCallbacks(cb)

        val controller = Robolectric.buildService(VideoBackgroundPlaybackService::class.java).create()
        val service = controller.get()
        try {
            val nm = service.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channel = nm.getNotificationChannel(VideoBackgroundPlaybackService.CHANNEL_ID)
            assertNotNull("Video background channel must be registered", channel)

            service.handleSessionUpdate(
                title = "Documentary 4K",
                subtitle = "Mix Video • 1080p",
                playing = true,
                pos = 42_000L,
                dur = 120_000L
            )

            assertNotNull(service.mediaSession)
            assertEquals("Documentary 4K", service.lastMetadata?.getString(MediaMetadata.METADATA_KEY_TITLE))
            assertEquals(PlaybackState.STATE_PLAYING, service.lastPlaybackState?.state)
            assertEquals(42_000L, service.lastPlaybackState?.position)

            val notification = service.buildNotification("Documentary 4K", "Mix Video", playing = true)
            assertEquals("Documentary 4K", notification.extras.getString(Notification.EXTRA_TITLE))
            assertEquals(4, notification.actions.size)

            service.onStartCommand(Intent(context, VideoBackgroundPlaybackService::class.java).setAction(VideoBackgroundPlaybackService.ACTION_PAUSE), 0, 1)
            service.onStartCommand(Intent(context, VideoBackgroundPlaybackService::class.java).setAction(VideoBackgroundPlaybackService.ACTION_PLAY), 0, 2)
            service.onStartCommand(Intent(context, VideoBackgroundPlaybackService::class.java).setAction(VideoBackgroundPlaybackService.ACTION_NEXT), 0, 3)
            service.onStartCommand(Intent(context, VideoBackgroundPlaybackService::class.java).setAction(VideoBackgroundPlaybackService.ACTION_PREVIOUS), 0, 4)
            service.onStartCommand(Intent(context, VideoBackgroundPlaybackService::class.java).setAction(VideoBackgroundPlaybackService.ACTION_STOP), 0, 5)

            assertEquals(1, pauseCalls)
            assertEquals(1, playCalls)
            assertEquals(1, nextCalls)
            assertEquals(1, prevCalls)
            assertEquals(1, stopCalls)
        } finally {
            VideoBackgroundPlaybackService.unregisterCallbacks(cb)
            controller.destroy()
            assertFalse(VideoBackgroundPlaybackService.isServiceRunning)
            assertNull(service.mediaSession)
        }
    }
}
