package com.example

import android.content.Context
import android.graphics.Rect
import androidx.test.core.app.ApplicationProvider
import com.example.ui.player.PipController
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PipControllerRobolectricTest {

    @Test
    fun `computeClampedAspectRatio clamps extreme landscape and portrait videos safely inside Android PiP limits`() {
        val defaultRatio = PipController.computeClampedAspectRatio(0, 0)
        assertEquals(16, defaultRatio.numerator)
        assertEquals(9, defaultRatio.denominator)

        val hdRatio = PipController.computeClampedAspectRatio(1920, 1080)
        assertTrue(hdRatio.toFloat() in 0.42f..2.39f)

        val ultraWide = PipController.computeClampedAspectRatio(3840, 1000)
        assertTrue(ultraWide.toFloat() in 0.42f..2.39f)

        val tallPortrait = PipController.computeClampedAspectRatio(500, 2500)
        assertTrue(tallPortrait.toFloat() in 0.42f..2.39f)
    }

    @Test
    fun `createPipRemoteActions provides strictly Previous, Play-Pause, and Next controls with accurate state`() {
        val context = ApplicationProvider.getApplicationContext<Context>()

        val playingMiddle = PipController.createPipRemoteActions(
            context = context,
            isPlaying = true,
            hasPrevious = true,
            hasNext = true
        )
        assertEquals(3, playingMiddle.size)
        assertEquals("Previous", playingMiddle[0].title.toString())
        assertTrue(playingMiddle[0].isEnabled)
        assertEquals("Pause", playingMiddle[1].title.toString())
        assertTrue(playingMiddle[1].isEnabled)
        assertEquals("Next", playingMiddle[2].title.toString())
        assertTrue(playingMiddle[2].isEnabled)

        val pausedFirst = PipController.createPipRemoteActions(
            context = context,
            isPlaying = false,
            hasPrevious = false,
            hasNext = true
        )
        assertEquals(3, pausedFirst.size)
        assertFalse(pausedFirst[0].isEnabled)
        assertEquals("Play", pausedFirst[1].title.toString())
        assertTrue(pausedFirst[1].isEnabled)
        assertTrue(pausedFirst[2].isEnabled)

        val lastVideo = PipController.createPipRemoteActions(
            context = context,
            isPlaying = true,
            hasPrevious = true,
            hasNext = false
        )
        assertEquals(3, lastVideo.size)
        assertTrue(lastVideo[0].isEnabled)
        assertEquals("Pause", lastVideo[1].title.toString())
        assertFalse(lastVideo[2].isEnabled)
    }

    @Test
    fun `buildPictureInPictureParams enforces manual-only PiP with isAutoEnterEnabled false and seamlessResize true`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val params = PipController.buildPictureInPictureParams(
            context = context,
            isPlaying = true,
            hasPrevious = true,
            hasNext = true,
            videoWidth = 1280,
            videoHeight = 720,
            sourceRectHint = Rect(0, 0, 1080, 608)
        )
        assertFalse(params.isAutoEnterEnabled)
        assertTrue(params.isSeamlessResizeEnabled)
        assertEquals(3, params.actions.size)
    }
}
