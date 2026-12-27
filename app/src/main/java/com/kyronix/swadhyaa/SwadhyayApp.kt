package com.kyronix.swadhyaa

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import android.util.Log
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
 * PDFBoxResourceLoader and OCR tessdata initialization have been removed;
 * PDF reading is owned by the Rust Dockyard Reader Engine (`libdockyard_reader_core.so`).
 */
class SwadhyayApp : Application() {

    override fun onCreate() {
        super.onCreate()

        // Hind Siliguri / Noto Serif Devanagari everywhere — never the system font.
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

    companion object {
        private const val TAG = "SwadhyayApp"
    }
}
