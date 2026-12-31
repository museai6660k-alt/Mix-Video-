package com.example.ui.player

import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Rect
import android.graphics.drawable.Icon
import android.os.Build
import android.util.Rational
import androidx.annotation.RequiresApi
import com.example.R

object PipController {
    const val ACTION_PIP_CONTROL = "com.example.mixvideo.ACTION_PIP_CONTROL"
    const val EXTRA_PIP_CONTROL_TYPE = "pip_control_type"

    const val PIP_CONTROL_PREVIOUS = 1
    const val PIP_CONTROL_PLAY_PAUSE = 2
    const val PIP_CONTROL_NEXT = 3

    fun supportsPictureInPicture(context: Context): Boolean {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            context.packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)
    }

    /**
     * Clamps video aspect ratio strictly within Android's allowed PiP bounds (~0.4184 to 2.39)
     * so entering PiP never throws IllegalArgumentException on ultra-wide or tall videos.
     */
    fun computeClampedAspectRatio(videoWidth: Int, videoHeight: Int): Rational {
        if (videoWidth <= 0 || videoHeight <= 0) {
            return Rational(16, 9)
        }
        val raw = videoWidth.toFloat() / videoHeight.toFloat()
        val clamped = raw.coerceIn(0.45f, 2.35f)
        val scaledWidth = (clamped * 1000f).toInt().coerceAtLeast(450)
        return Rational(scaledWidth, 1000)
    }

    /**
     * Creates strictly the 3 allowed floating PiP window actions:
     * 1. Previous Video
     * 2. Play / Pause
     * 3. Next Video
     */
    @RequiresApi(Build.VERSION_CODES.O)
    fun createPipRemoteActions(
        context: Context,
        isPlaying: Boolean,
        hasPrevious: Boolean,
        hasNext: Boolean
    ): List<RemoteAction> {
        com.example.data.preferences.AppPreferences.init(context)
        val strings = com.example.ui.language.getAppStrings(com.example.data.preferences.AppPreferences.language.value)
        val prevIntent = PendingIntent.getBroadcast(
            context,
            PIP_CONTROL_PREVIOUS,
            Intent(ACTION_PIP_CONTROL)
                .setPackage(context.packageName)
                .putExtra(EXTRA_PIP_CONTROL_TYPE, PIP_CONTROL_PREVIOUS),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val prevAction = RemoteAction(
            Icon.createWithResource(context, R.drawable.ic_pip_previous),
            strings.previous,
            strings.previousVideo,
            prevIntent
        ).apply {
            isEnabled = hasPrevious
        }

        val playPauseIntent = PendingIntent.getBroadcast(
            context,
            PIP_CONTROL_PLAY_PAUSE,
            Intent(ACTION_PIP_CONTROL)
                .setPackage(context.packageName)
                .putExtra(EXTRA_PIP_CONTROL_TYPE, PIP_CONTROL_PLAY_PAUSE),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val playPauseIconRes = if (isPlaying) R.drawable.ic_pip_pause else R.drawable.ic_pip_play
        val playPauseLabel = if (isPlaying) strings.pause else strings.play
        val playPauseAction = RemoteAction(
            Icon.createWithResource(context, playPauseIconRes),
            playPauseLabel,
            playPauseLabel,
            playPauseIntent
        ).apply {
            isEnabled = true
        }

        val nextIntent = PendingIntent.getBroadcast(
            context,
            PIP_CONTROL_NEXT,
            Intent(ACTION_PIP_CONTROL)
                .setPackage(context.packageName)
                .putExtra(EXTRA_PIP_CONTROL_TYPE, PIP_CONTROL_NEXT),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val nextAction = RemoteAction(
            Icon.createWithResource(context, R.drawable.ic_pip_next),
            strings.next,
            strings.nextVideo,
            nextIntent
        ).apply {
            isEnabled = hasNext
        }

        return listOf(prevAction, playPauseAction, nextAction)
    }

    @RequiresApi(Build.VERSION_CODES.O)
    fun buildPictureInPictureParams(
        context: Context,
        isPlaying: Boolean,
        hasPrevious: Boolean,
        hasNext: Boolean,
        videoWidth: Int,
        videoHeight: Int,
        sourceRectHint: Rect? = null
    ): PictureInPictureParams {
        val builder = PictureInPictureParams.Builder()
            .setAspectRatio(computeClampedAspectRatio(videoWidth, videoHeight))
            .setActions(createPipRemoteActions(context, isPlaying, hasPrevious, hasNext))

        if (sourceRectHint != null && !sourceRectHint.isEmpty) {
            builder.setSourceRectHint(sourceRectHint)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            // PiP must only activate when the user explicitly taps the floating player button.
            builder.setAutoEnterEnabled(false)
            builder.setSeamlessResizeEnabled(true)
        }

        return builder.build()
    }
}
