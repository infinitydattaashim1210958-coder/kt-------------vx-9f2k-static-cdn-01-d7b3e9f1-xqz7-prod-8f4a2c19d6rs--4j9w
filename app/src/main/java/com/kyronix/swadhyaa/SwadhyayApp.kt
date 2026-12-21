package com.kyronix.swadhyaa

import android.app.Application
import android.util.Log
import com.kyronix.swadhyaa.data.prefs.SettingsRepository
import com.kyronix.swadhyaa.ui.theme.AppColors
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import com.kyronix.swadhyaa.data.update.AppUpdateWorker
import com.kyronix.swadhyaa.ui.theme.FontEnforcer
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

/**
 * Application entry point.
 *
 * core.db / ramayana_core.db are bundled APK assets (Room createFromAsset)
 * — no network dependency on first launch, matching legacy's offline
 * guarantee. See RISK_REGISTER.md R9 for why this used to be a runtime
 * download and why that was reverted.
 *
 * Startup sequence:
 * 0. Apply the stored accent color (RISK_REGISTER.md R6) — synchronously,
 *    via runBlocking, because it must be ready before the first Activity's
 *    onCreate() reads AppColors to draw its first frame. This is a single
 *    fast local DataStore read at process start (before any Activity
 *    exists yet) — a different, defensible situation from blocking the
 *    main thread during an Activity's own lifecycle, which this is not.
 *    Falls back to the default (gold) accent on any read failure rather
 *    than crashing app startup over a cosmetic setting.
 *
 * BUGFIX/CHANGE: integrity verification (DatabaseVerifier) and the
 * legacy-data migration engine (LegacyMigrationEngine, RISK_REGISTER.md
 * R3) used to run right here, fire-and-forget in a background
 * CoroutineScope with no UI tied to them at all — meaning a fast device
 * could reach a Veda-reading screen before verification/migration had
 * actually finished, and neither ever surfaced to the user in any way
 * (Logcat only). Both moved to SplashActivity (the new LAUNCHER activity
 * — see AndroidManifest.xml), which now genuinely waits on them before
 * proceeding to ShellActivity, and shows "নমস্কার, ডাটাবেস লোড হচ্ছে…"
 * while they run. See SplashActivity's doc comment for the detail.
 *
 * Hard database gate remains the unit test in CI (DatabaseVerificationTest),
 * which checks the exact same file this runtime check does — both read
 * from the same source (app/src/main/assets/databases/), not disconnected
 * copies.
 */
class SwadhyayApp : Application() {

    override fun onCreate() {
        super.onCreate()

        // Hind Siliguri / Noto Serif Devanagari everywhere — never the system font.
        FontEnforcer.install(this)

        // Initialize Apache PDFBox-Android font/cmap resources for Dockyard vector engine.
        runCatching { PDFBoxResourceLoader.init(applicationContext) }
            .onFailure { Log.e(TAG, "PDFBoxResourceLoader init failed", it) }

        // Pre-copy bundled Bengali/English Tesseract LSTM models in background (idempotent, non-blocking).
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
            com.kyronix.swadhyaa.data.artefact.DockyardOcrEngine.ensureTessDataCopied(applicationContext)
                .onFailure { Log.i(TAG, "tessdata preload skipped: ${it.message}") }
        }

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
