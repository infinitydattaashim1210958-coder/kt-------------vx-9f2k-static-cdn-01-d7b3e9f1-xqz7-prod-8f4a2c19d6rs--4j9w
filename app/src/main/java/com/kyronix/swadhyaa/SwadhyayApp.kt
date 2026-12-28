package com.kyronix.swadhyaa

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import android.util.Log
import com.chethan616.clearpdf.ArtefactHost
import com.kyronix.swadhyaa.data.prefs.SettingsRepository
import com.kyronix.swadhyaa.data.update.AppUpdateWorker
import com.kyronix.swadhyaa.ui.theme.AppColors
import com.kyronix.swadhyaa.ui.theme.FontEnforcer
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

/**
 * Application entry point.
 *
 * core.db / ramayana_core.db remain bundled read-only APK assets.
 * PDF, Office, and document reading is powered directly by the embedded
 * Artefact app module (`:artefact`) and its native Rust engine (`libartefact.so`).
 */
class SwadhyayApp : Application() {

    override fun onCreate() {
        super.onCreate()

        // Initialize Artefact's fonts, crash handler, and engine host.
        ArtefactHost.init(this)

        // Hind Siliguri / Noto Serif Devanagari everywhere on Swadhyay screens.
        FontEnforcer.install(this)

        // Notification channel for in-app update alerts (required API 26+)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                AppUpdateWorker.CHANNEL_ID,
                AppUpdateWorker.CHANNEL_NAME,
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply { description = "নতুন বিল্ড পাওয়া গেলে জানায়" }
            (getSystemService(NOTIFICATION_SERVICE) as NotificationManager)
                .createNotificationChannel(channel)
        }

        // Background periodic update checker (every 6 h, Wi-Fi or mobile data)
        AppUpdateWorker.schedule(this)

        // Load opt-in Liquid Glass preferences (defaults to OFF for broad device compatibility).
        com.kyronix.swadhyaa.ui.glass.ArtefactGlassSettings.init(this)

        try {
            val saved = runBlocking { SettingsRepository(this@SwadhyayApp).settingsFlow.first() }
            AppColors.applyTheme(saved.theme, AppColors.isSystemDark(this@SwadhyayApp))
            AppColors.applyAccent(saved.accentTheme)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to apply stored theme/accent, using defaults", e)
            AppColors.applyTheme("auto", AppColors.isSystemDark(this@SwadhyayApp))
            AppColors.applyAccent("gold")
        }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        ArtefactHost.onTrimMemory(level)
    }

    companion object {
        private const val TAG = "SwadhyayApp"
    }
}
