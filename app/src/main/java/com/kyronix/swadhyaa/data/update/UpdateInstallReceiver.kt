package com.kyronix.swadhyaa.data.update

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import android.util.Log
import android.widget.Toast
import java.io.File

/**
 * Receives commit results from [SelfUpdateInstaller].
 *
 * Always handles [PackageInstaller.STATUS_PENDING_USER_ACTION] so updates still
 * succeed on Android 11 and below, when the OS requires approval, or on OEM
 * skins (such as Huawei EMUI) that always show a confirmation dialog.
 */
class UpdateInstallReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val status = intent.getIntExtra(
            PackageInstaller.EXTRA_STATUS,
            PackageInstaller.STATUS_FAILURE
        )
        val message = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)
        val apkPath = intent.getStringExtra(SelfUpdateInstaller.EXTRA_APK_PATH)

        when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirmIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_INTENT)
                }
                if (confirmIntent != null) {
                    confirmIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    runCatching { context.startActivity(confirmIntent) }
                        .onFailure { err ->
                            Log.e(TAG, "Failed to launch user confirmation dialog", err)
                        }
                }
            }

            PackageInstaller.STATUS_SUCCESS -> {
                UpdateChecker.clearSaved(context)
                cleanupApk(context, apkPath)
                Toast.makeText(
                    context,
                    "স্বাধ্যায় সফলভাবে আপডেট হয়েছে।",
                    Toast.LENGTH_LONG
                ).show()
            }

            PackageInstaller.STATUS_FAILURE_CONFLICT -> {
                cleanupApk(context, apkPath)
                Log.e(TAG, "Update signature mismatch/conflict: $message")
                Toast.makeText(
                    context,
                    "সিগনেচার মেলেনি — GitHub Secret (DEBUG_KEYSTORE_BASE64) সেট করা থাকলে ভবিষ্যতে আনইনস্টল লাগবে না।",
                    Toast.LENGTH_LONG
                ).show()
            }

            PackageInstaller.STATUS_FAILURE_ABORTED -> {
                Toast.makeText(
                    context,
                    "আপডেট ইনস্টলেশন বাতিল করা হয়েছে।",
                    Toast.LENGTH_SHORT
                ).show()
            }

            else -> {
                Log.e(TAG, "Update failed (status=$status): $message")
                Toast.makeText(
                    context,
                    "আপডেট ব্যর্থ হয়েছে: ${message ?: "কোড $status"}",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    private fun cleanupApk(context: Context, apkPath: String?) {
        if (apkPath.isNullOrBlank()) return
        runCatching {
            val base = File(context.cacheDir, SelfUpdateInstaller.UPDATES_DIR).canonicalPath + File.separator
            val file = File(apkPath)
            if (file.canonicalPath.startsWith(base) && file.exists()) {
                file.delete()
            }
        }
    }

    companion object {
        private const val TAG = "SwadhyayUpdate"
    }
}
