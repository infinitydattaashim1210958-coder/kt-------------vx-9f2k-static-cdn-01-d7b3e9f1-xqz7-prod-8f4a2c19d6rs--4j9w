package com.kyronix.swadhyaa.data.update

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import android.util.Log
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest

/**
 * Installs downloaded APK updates using Android's [PackageInstaller] session API
 * so Android 12+ (API 31+) devices can complete self-updates without requiring
 * a manual confirmation tap whenever UPDATE_PACKAGES_WITHOUT_USER_ACTION and
 * "Install unknown apps" are granted.
 *
 * Includes:
 *   • Canonical path confinement to cacheDir/updates/
 *   • Optional SHA-256 integrity verification against version.json
 *   • Update ownership request on Android 14+ (API 34+)
 *   • STATUS_PENDING_USER_ACTION handling via [UpdateInstallReceiver]
 *   • Safe FileProvider + ACTION_VIEW fallback if session creation fails
 */
object SelfUpdateInstaller {

    private const val TAG = "SwadhyayUpdate"
    const val UPDATES_DIR = "updates"
    const val APK_FILENAME = "app-dev-debug.apk"
    const val EXTRA_APK_PATH = "com.kyronix.swadhyaa.extra.APK_PATH"
    private const val ACTION_INSTALL_RESULT = "com.kyronix.swadhyaa.action.INSTALL_RESULT"

    fun getSafeApkFile(context: Context): File {
        val updatesDir = File(context.cacheDir, UPDATES_DIR).apply { mkdirs() }
        val target = File(updatesDir, APK_FILENAME)
        val baseCanonical = updatesDir.canonicalPath + File.separator
        if (!target.canonicalPath.startsWith(baseCanonical)) {
            throw SecurityException("Update APK path escaped updates directory")
        }
        return target
    }

    fun verifySha256(file: File, expectedSha256: String?): Boolean {
        if (expectedSha256.isNullOrBlank()) return true
        val expected = expectedSha256.trim().lowercase()
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { input ->
            val buf = ByteArray(8192)
            while (true) {
                val read = input.read(buf)
                if (read <= 0) break
                digest.update(buf, 0, read)
            }
        }
        val actual = digest.digest().joinToString("") { "%02x".format(it) }
        return actual == expected
    }

    fun installApk(context: Context, apkFile: File, expectedSha256: String? = null) {
        val appContext = context.applicationContext
        val updatesDir = File(appContext.cacheDir, UPDATES_DIR).canonicalPath + File.separator
        if (!apkFile.canonicalPath.startsWith(updatesDir)) {
            throw SecurityException("Refusing to install APK outside updates directory")
        }
        if (!apkFile.exists() || apkFile.length() == 0L) {
            throw IllegalStateException("ডাউনলোড করা APK ফাইলটি খালি বা অনুপস্থিত")
        }
        if (!verifySha256(apkFile, expectedSha256)) {
            apkFile.delete()
            throw SecurityException("APK যাচাইকরণ (SHA-256) ব্যর্থ হয়েছে — অনুগ্রহ করে পুনরায় চেষ্টা করুন")
        }

        try {
            commitPackageInstallerSession(appContext, apkFile)
        } catch (e: Exception) {
            Log.w(TAG, "PackageInstaller session failed; falling back to FileProvider ACTION_VIEW", e)
            fallbackActionViewInstall(context, apkFile)
        }
    }

    private fun commitPackageInstallerSession(context: Context, apkFile: File) {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
            setSize(apkFile.length())
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                // Allows tap-free silent self-update on Android 12+ when permitted by OS/OEM
                setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                setRequestUpdateOwnership(true)
            }
        }

        val sessionId = installer.createSession(params)
        var committed = false
        try {
            installer.openSession(sessionId).use { session ->
                session.openWrite(APK_FILENAME, 0, apkFile.length()).use { out ->
                    FileInputStream(apkFile).use { input ->
                        input.copyTo(out)
                    }
                    session.fsync(out)
                }

                // Explicit, non-exported receiver PendingIntent.
                // Android PackageInstaller requires FLAG_MUTABLE on API 31+ to populate status extras.
                val callbackIntent = Intent(context, UpdateInstallReceiver::class.java).apply {
                    action = ACTION_INSTALL_RESULT
                    putExtra(EXTRA_APK_PATH, apkFile.canonicalPath)
                }
                val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        PendingIntent.FLAG_MUTABLE
                    } else {
                        0
                    }
                val pendingIntent = PendingIntent.getBroadcast(context, sessionId, callbackIntent, flags)
                session.commit(pendingIntent.intentSender)
                committed = true
            }
        } finally {
            if (!committed) {
                runCatching { installer.abandonSession(sessionId) }
            }
        }
    }

    private fun fallbackActionViewInstall(context: Context, apkFile: File) {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(installIntent)
    }
}
