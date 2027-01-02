package com.example

import android.app.Application
import com.example.util.ThumbnailManager

class MixVideoApplication : Application() {

    override fun onCreate() {
        super.onCreate()
        com.example.data.preferences.AppPreferences.init(applicationContext)
        // Scrub leftover vault temp files, warm SQLite, and run lightweight integrity metadata check after launch settles
        Thread {
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND)
            runCatching { Thread.sleep(12_000L) }
            runCatching {
                com.example.security.PrivateVaultManager(applicationContext).clearTempFiles()
            }
            runCatching {
                com.example.data.local.AppDatabase.getDatabase(applicationContext)
            }
            runCatching {
                com.example.security.AppIntegrityGuard.inspect(
                    context = applicationContext,
                    computeApkDigest = false
                )
            }
        }.start()
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        ThumbnailManager.trimMemory(level)
        com.example.audio.AudioArtworkLoader.trimMemory(level)
    }

    override fun onLowMemory() {
        super.onLowMemory()
        ThumbnailManager.clearCache()
        com.example.audio.AudioArtworkLoader.clearCache()
    }
}
