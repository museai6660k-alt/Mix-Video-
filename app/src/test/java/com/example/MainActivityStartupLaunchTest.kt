package com.example

import android.app.Application
import android.content.Context
import android.os.Looper
import android.view.View
import android.view.ViewTreeObserver
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.example.data.preferences.AppPreferences
import com.example.data.repository.AutoMediaScanner
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowChoreographer
import java.time.Duration

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xxhdpi")
class MainActivityStartupLaunchTest {

    @Before
    fun setUp() {
        ShadowChoreographer.setPaused(true)
        val application = ApplicationProvider.getApplicationContext<Application>()
        application.getSharedPreferences("mix_video_prefs", Context.MODE_PRIVATE)
            .edit().clear().commit()
        AppPreferences.reloadForTesting(application)
    }

    @After
    fun tearDown() {
        AutoMediaScanner.stop()
        ShadowChoreographer.reset()
        Shadows.shadowOf(Looper.getMainLooper()).idle()
    }

    @Test
    fun `MainActivity renders native splash on Frame 0 before Compose mounts and dismisses after 1800ms`() {
        Robolectric.buildActivity(MainActivity::class.java).use { controller ->
            val activity = controller.create().start().resume().get()
            val decorView = activity.window.decorView

            // Immediately after onCreate/onStart/onResume, native splash is attached and Compose hasn't blocked startup
            val overlay = decorView.findViewWithTag<View>("instant_splash_overlay")
            assertNotNull("InstantSplashOverlay must be attached synchronously in onCreate", overlay)
            assertEquals(View.VISIBLE, overlay.visibility)
            assertEquals(1f, overlay.alpha, 0.01f)
            assertFalse("Compose must not inflate synchronously during cold launch", activity.isComposeMountedForTest)

            val title = overlay.findViewWithTag<TextView>("instant_splash_title")
            val canvas = overlay.findViewWithTag<View>("instant_splash_energy_canvas")
            val badge = overlay.findViewWithTag<View>("instant_splash_logo_icon")
            assertEquals("MIX VIDEO", title.text.toString())
            assertNotNull(canvas)
            assertNotNull(badge)

            // Capture exact Frame 0 state at the first PreDraw pass (when SplashScreen checks keepOnScreenCondition)
            var preDrawCaptured = false
            var firstFrameReadyAtPreDraw = false
            var composeMountedAtPreDraw = true
            decorView.viewTreeObserver.addOnPreDrawListener(object : ViewTreeObserver.OnPreDrawListener {
                override fun onPreDraw(): Boolean {
                    decorView.viewTreeObserver.removeOnPreDrawListener(this)
                    preDrawCaptured = true
                    firstFrameReadyAtPreDraw = activity.isFirstFrameReadyForTest
                    composeMountedAtPreDraw = activity.isComposeMountedForTest
                    return true
                }
            })

            // Trigger first window layout + Frame 0 draw
            controller.visible()
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(35))
            assertTrue("Frame 0 PreDraw listener must fire", preDrawCaptured)
            assertTrue("First frame must signal ready at Frame 0 PreDraw", firstFrameReadyAtPreDraw)
            assertFalse("Compose must not block Frame 0 splash draw", composeMountedAtPreDraw)

            // Advance past 170ms post-frame-0 delay: Compose mounts silently underneath splash
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(250))
            assertTrue("Compose should mount quietly behind native splash after Frame 0", activity.isComposeMountedForTest)
            assertNotNull("Native splash must remain visible while 1.8s animation runs", decorView.findViewWithTag<View>("instant_splash_overlay"))

            // Still visible before 1800ms completes (250 + 1300 = 1550ms)
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(1300))
            assertNotNull("Native splash must remain active until 1800ms completes", decorView.findViewWithTag<View>("instant_splash_overlay"))

            // Advance past 1800ms + 240ms smooth fade-out
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(700))
            assertNull("Native splash must be dismissed cleanly after 1800ms + fade-out", decorView.findViewWithTag<View>("instant_splash_overlay"))

            controller.pause().stop()
        }
        Shadows.shadowOf(Looper.getMainLooper()).idle()
    }
}
