package com.example

import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import android.view.View
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import com.example.data.model.VideoItem
import com.example.data.preferences.AppPreferences
import com.example.ui.splash.InstantSplashOverlay
import com.example.ui.splash.StartupSplashSpec
import kotlinx.coroutines.flow.MutableStateFlow

class MainActivity : ComponentActivity() {

    var isInPipMode: Boolean = false
        private set

    private val isSystemDarkModeFlow = MutableStateFlow(false)
    private val latestIncomingVideoFlow = MutableStateFlow<VideoItem?>(null)
    private val isInPipModeFlow = MutableStateFlow(false)
    private val isNativeSplashVisibleFlow = MutableStateFlow(false)

    @Volatile
    private var isFirstFrameReady: Boolean = false

    @Volatile
    private var hasStartedMainContent: Boolean = false

    internal val isFirstFrameReadyForTest: Boolean
        get() = isFirstFrameReady

    internal val isComposeMountedForTest: Boolean
        get() = isComposeMounted

    private var rootFrame: FrameLayout? = null
    private var splashOverlay: InstantSplashOverlay? = null
    private var isComposeMounted: Boolean = false
    private var isSplashFinished: Boolean = false
    private var pendingComposeMountRunnable: Runnable? = null

    private val splashBackCallback = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() {
            // Keep the initial splash animation uninterrupted
        }
    }

    internal var onBeforeEnterPipCallback: (() -> Unit)? = null
    internal var onPipClosedInBackgroundCallback: (() -> Unit)? = null
    internal var onPipExpandedToFullscreenCallback: (() -> Unit)? = null

    private fun readSystemDarkMode(config: Configuration = resources.configuration): Boolean {
        return (config.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val coreSplashScreen = installSplashScreen()
        coreSplashScreen.setKeepOnScreenCondition { !isFirstFrameReady }
        super.onCreate(savedInstanceState)
        isSplashFinished = savedInstanceState?.getBoolean(KEY_SPLASH_FINISHED) == true
        onBackPressedDispatcher.addCallback(this, splashBackCallback)

        AppPreferences.init(this)
        volumeControlStream = AudioManager.STREAM_MUSIC

        val initialSystemDark = readSystemDarkMode()
        isSystemDarkModeFlow.value = initialSystemDark
        val splashSpec = StartupSplashSpec.resolve(
            context = this,
            themeName = AppPreferences.theme.value,
            isSystemDark = initialSystemDark,
            language = AppPreferences.language.value
        )

        val barStyle = if (splashSpec.isDark) {
            SystemBarStyle.dark(Color.TRANSPARENT)
        } else {
            SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        }
        window.setBackgroundDrawable(ColorDrawable(splashSpec.backgroundArgb))
        enableEdgeToEdge(statusBarStyle = barStyle, navigationBarStyle = barStyle)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = !splashSpec.isDark
            isAppearanceLightNavigationBars = !splashSpec.isDark
        }

        val incoming = handleIncomingIntent(intent)
        latestIncomingVideoFlow.value = incoming
        if (incoming == null) {
            if (resources.configuration.orientation != Configuration.ORIENTATION_PORTRAIT) {
                requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            }
        } else {
            isSplashFinished = true
        }

        val root = FrameLayout(this)
        rootFrame = root

        val shouldShowNativeSplash = incoming == null && !isSplashFinished
        if (shouldShowNativeSplash) {
            isNativeSplashVisibleFlow.value = true
            splashBackCallback.isEnabled = true
            val overlay = InstantSplashOverlay(
                context = this,
                spec = splashSpec,
                onFinished = {
                    isNativeSplashVisibleFlow.value = false
                    splashBackCallback.isEnabled = false
                    isSplashFinished = true
                    rootFrame?.let { rf ->
                        splashOverlay?.let { rf.removeView(it) }
                    }
                    splashOverlay = null
                }
            )
            splashOverlay = overlay
            root.addView(
                overlay,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            )
            val layoutListener = object : View.OnLayoutChangeListener {
                override fun onLayoutChange(
                    v: View,
                    left: Int,
                    top: Int,
                    right: Int,
                    bottom: Int,
                    oldLeft: Int,
                    oldTop: Int,
                    oldRight: Int,
                    oldBottom: Int
                ) {
                    v.removeOnLayoutChangeListener(this)
                    isFirstFrameReady = true
                    overlay.startSplashTimeline()
                    val mountRunnable = Runnable {
                        pendingComposeMountRunnable = null
                        ensureComposeMounted()
                    }
                    pendingComposeMountRunnable = mountRunnable
                    root.postDelayed(mountRunnable, 170L)
                }
            }
            overlay.addOnLayoutChangeListener(layoutListener)
            setContentView(root)
        } else {
            setContentView(root)
            ensureComposeMounted()
        }
    }

    private fun ensureComposeMounted() {
        if (isComposeMounted || isDestroyed) return
        val root = rootFrame ?: return
        isComposeMounted = true
        val externalSplashActive = splashOverlay != null
        ComposeAppHost.mount(
            activity = this,
            rootFrame = root,
            useExternalSplash = externalSplashActive,
            incomingVideoFlow = latestIncomingVideoFlow,
            isInPipModeFlow = isInPipModeFlow,
            isSystemDarkModeFlow = isSystemDarkModeFlow,
            externalSplashVisibleFlow = isNativeSplashVisibleFlow,
            onFirstFrameReady = { isFirstFrameReady = true },
            onMainContentMounted = {
                hasStartedMainContent = true
                splashOverlay?.markHomeContentReady()
            }
        )
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(KEY_SPLASH_FINISHED, isSplashFinished)
    }

    override fun onDestroy() {
        pendingComposeMountRunnable?.let { rootFrame?.removeCallbacks(it) }
        pendingComposeMountRunnable = null
        splashOverlay?.cancelWithoutCallback()
        if (!isChangingConfigurations) {
            com.example.data.repository.AutoMediaScanner.stop()
        }
        super.onDestroy()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)?.let { video ->
            latestIncomingVideoFlow.value = video
            pendingComposeMountRunnable?.let { rootFrame?.removeCallbacks(it) }
            pendingComposeMountRunnable = null
            ensureComposeMounted()
            splashOverlay?.cancelAndDismissImmediately()
        }
    }

    override fun onStart() {
        super.onStart()
        if (hasStartedMainContent) {
            com.example.data.repository.AutoMediaScanner.start(this)
        }
    }

    override fun onStop() {
        com.example.data.repository.AutoMediaScanner.stop()
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        isSystemDarkModeFlow.value = readSystemDarkMode()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && isInPipMode && !isInPictureInPictureMode) {
            isInPipMode = false
            isInPipModeFlow.value = false
        }
        ViewCompat.requestApplyInsets(window.decorView)
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        val wasInPip = isInPipMode
        isInPipMode = isInPictureInPictureMode
        isInPipModeFlow.value = isInPictureInPictureMode
        if (isInPictureInPictureMode) {
            onBeforeEnterPipCallback?.invoke()
        } else if (wasInPip) {
            if (lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)) {
                onPipExpandedToFullscreenCallback?.invoke()
            } else {
                onPipClosedInBackgroundCallback?.invoke()
            }
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        isSystemDarkModeFlow.value = readSystemDarkMode(newConfig)
        window.decorView.post {
            ViewCompat.requestApplyInsets(window.decorView)
        }
    }

    private fun handleIncomingIntent(intent: Intent?): VideoItem? {
        if (intent?.action == Intent.ACTION_VIEW) {
            val uri = intent.data ?: return null
            if (!com.example.security.AppIntegrityGuard.isAllowedExternalMediaUri(this, uri.toString())) {
                com.example.security.SafeLog.w("MainActivity", "Blocked disallowed external ACTION_VIEW URI")
                return null
            }
            var name = "External Video"
            try {
                contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                    val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (nameIndex >= 0 && cursor.moveToFirst()) {
                        name = cursor.getString(nameIndex) ?: name
                    }
                }
            } catch (e: Exception) {
                com.example.security.SafeLog.w("MainActivity", "Unable to query incoming media display name", e)
            }

            return VideoItem(
                id = uri.hashCode().toLong(),
                uri = uri.toString(),
                title = name,
                displayName = name,
                durationMs = 0L,
                sizeBytes = 0L,
                width = 1920,
                height = 1080,
                dateAdded = System.currentTimeMillis() / 1000
            )
        }
        return null
    }

    companion object {
        private const val KEY_SPLASH_FINISHED = "key_splash_finished"
    }
}
