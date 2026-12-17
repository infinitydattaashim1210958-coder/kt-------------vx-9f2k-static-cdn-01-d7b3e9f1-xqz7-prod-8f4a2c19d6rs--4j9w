package com.kyronix.swadhyaa.data.nativebridge

import android.content.Context
import android.util.Log
import uniffi.swadhyay_core.BackupValidationRecord
import uniffi.swadhyay_core.DatabaseReport
import uniffi.swadhyay_core.FootnoteInsertResult
import uniffi.swadhyay_core.FootnoteRefInput
import uniffi.swadhyay_core.LegacyBookmarkRecord
import uniffi.swadhyay_core.LegacyPositionRecord
import uniffi.swadhyay_core.ResolvedIdentity
import uniffi.swadhyay_core.SearchHitRecord
import uniffi.swadhyay_core.SwadhyayCore
import java.io.File

/**
 * Controlled bridge to the Rust `swadhyay_core` UniFFI library.
 *
 * Strategy:
 * - Loads `libswadhyay_core.so` once via `System.loadLibrary("swadhyay_core")`.
 * - Resolves existing Room-extracted DB paths first (`context.getDatabasePath(...)`)
 *   to avoid duplicating ~40 MB on disk; extracts from APK assets into
 *   `noBackupFilesDir/native_dbs/` only when Room hasn't unpacked them yet.
 * - If the native library is unavailable (e.g. pure-JVM unit test without `.so`),
 *   returns `null` so callers safely fall back to the original Kotlin path.
 * - Never suppresses genuine DB corruption/verification failures.
 */
object NativeEngineProvider {

    private const val TAG = "NativeEngineProvider"

    @Volatile
    private var loadAttempted = false

    @Volatile
    private var nativeLibLoaded = false

    @Volatile
    private var coreInstance: SwadhyayCore? = null

    fun isLibraryLoaded(): Boolean {
        if (!loadAttempted) {
            synchronized(this) {
                if (!loadAttempted) {
                    nativeLibLoaded = try {
                        System.loadLibrary("swadhyay_core")
                        uniffi.swadhyay_core.engineVersion().isNotBlank()
                    } catch (t: Throwable) {
                        Log.w(TAG, "swadhyay_core native library unavailable; using Kotlin fallback", t)
                        false
                    } finally {
                        loadAttempted = true
                    }
                }
            }
        }
        return nativeLibLoaded
    }

    fun getCore(context: Context): SwadhyayCore? {
        if (!isLibraryLoaded()) return null
        coreInstance?.let { return it }
        return synchronized(this) {
            coreInstance ?: runCatching {
                val appCtx = context.applicationContext
                val coreDb = resolveDbPath(
                    appCtx,
                    roomDbName = "core",
                    assetPath = "databases/core.db",
                    minBytes = 1_000_000L
                )
                val ramDb = resolveDbPath(
                    appCtx,
                    roomDbName = "ramayana_core",
                    assetPath = "databases/ramayana_core.db",
                    minBytes = 500_000L
                )
                val masterDb = appCtx.getDatabasePath("swadhyay_master")
                    .takeIf { it.exists() }
                    ?.absolutePath
                val packsDir = File(appCtx.filesDir, "packs").apply { mkdirs() }.absolutePath
                SwadhyayCore(
                    coreDbPath = coreDb.absolutePath,
                    ramayanaDbPath = ramDb.absolutePath,
                    masterDbPath = masterDb,
                    packsDir = packsDir
                ).also { coreInstance = it }
            }.onFailure { err ->
                Log.e(TAG, "Failed to initialize SwadhyayCore", err)
            }.getOrNull()
        }
    }

    private fun resolveDbPath(
        context: Context,
        roomDbName: String,
        assetPath: String,
        minBytes: Long
    ): File {
        val roomFile = context.getDatabasePath(roomDbName)
        if (roomFile.exists() && roomFile.length() >= minBytes) {
            return roomFile
        }
        val nativeDir = File(context.noBackupFilesDir, "native_dbs").apply { mkdirs() }
        val target = File(nativeDir, roomDbName)
        if (target.exists() && target.length() >= minBytes) {
            return target
        }
        val tmp = File(nativeDir, "$roomDbName.part")
        context.assets.open(assetPath).use { input ->
            tmp.outputStream().use { output -> input.copyTo(output) }
        }
        if (target.exists()) target.delete()
        if (!tmp.renameTo(target)) {
            tmp.copyTo(target, overwrite = true)
            tmp.delete()
        }
        return target
    }

    fun getLoadedCore(context: Context? = null): SwadhyayCore? {
        coreInstance?.let { return it }
        return context?.let { getCore(it) }
    }

    fun verifyDatabases(context: Context): DatabaseReport? {
        val core = getCore(context) ?: return null
        return runCatching { core.verifyDatabases() }
            .onFailure { Log.e(TAG, "Rust verifyDatabases failed", it) }
            .getOrNull()
    }

    fun verifySqliteQuickCheck(context: Context, filePath: String): Boolean? {
        val core = getCore(context) ?: return null
        return runCatching { core.verifySqliteQuickCheck(filePath) }
            .onFailure { Log.w(TAG, "Rust verifySqliteQuickCheck failed for $filePath", it) }
            .getOrNull()
    }

    fun searchScriptures(context: Context, query: String, limit: Int): List<SearchHitRecord>? {
        val core = getCore(context) ?: return null
        return runCatching { core.searchScriptures(query, limit) }
            .onFailure { Log.w(TAG, "Rust searchScriptures failed; falling back to Kotlin", it) }
            .getOrNull()
    }

    fun groundedSearchJson(context: Context, requestJson: String): String? {
        val core = getCore(context) ?: return null
        return runCatching { core.groundedSearchJson(requestJson) }
            .onFailure { Log.w(TAG, "Rust groundedSearchJson failed; falling back to Kotlin", it) }
            .getOrNull()
    }

    fun groundedCoverageJson(context: Context): String? {
        val core = getCore(context) ?: return null
        return runCatching { core.groundedCoverageJson() }
            .onFailure { Log.w(TAG, "Rust groundedCoverageJson failed; falling back to Kotlin", it) }
            .getOrNull()
    }

    fun resolveLegacyHash(context: Context, rawHash: String): ResolvedIdentity? {
        val core = getCore(context) ?: return null
        return runCatching { core.resolveLegacyHash(rawHash) }
            .onFailure { Log.w(TAG, "Rust resolveLegacyHash failed; falling back to Kotlin", it) }
            .getOrNull()
    }

    fun verifyClaimsJson(claimsJson: String, passagesJson: String, question: String): String? {
        if (!isLibraryLoaded()) return null
        return runCatching { uniffi.swadhyay_core.verifyClaimsJson(claimsJson, passagesJson, question) }
            .onFailure { Log.w(TAG, "Rust verifyClaimsJson failed; falling back to JS", it) }
            .getOrNull()
    }

    fun escapeFtsQuery(query: String): String? {
        if (!isLibraryLoaded()) return null
        return runCatching { uniffi.swadhyay_core.escapeFtsQuery(query) }.getOrNull()
    }

    fun escapeLikeQuery(query: String): String? {
        if (!isLibraryLoaded()) return null
        return runCatching { uniffi.swadhyay_core.escapeLikeQuery(query) }.getOrNull()
    }

    fun validateBackupJson(json: String): BackupValidationRecord? {
        if (!isLibraryLoaded()) return null
        return runCatching { uniffi.swadhyay_core.validateBackupJson(json) }.getOrNull()
    }

    fun insertFootnotes(content: String, refs: List<FootnoteRefInput>): FootnoteInsertResult? {
        if (!isLibraryLoaded()) return null
        return runCatching { uniffi.swadhyay_core.insertFootnotes(content, refs) }.getOrNull()
    }

    fun toSuperscriptDigits(numStr: String): String? {
        if (!isLibraryLoaded()) return null
        return runCatching { uniffi.swadhyay_core.toSuperscriptDigits(numStr) }.getOrNull()
    }

    fun parbaNoFromLegacyId(legacyId: Int): Int? {
        if (!isLibraryLoaded()) return null
        return runCatching { uniffi.swadhyay_core.parbaNoFromLegacyId(legacyId) }.getOrNull()
    }

    fun parseLegacyBookmarks(json: String): List<LegacyBookmarkRecord>? {
        if (!isLibraryLoaded()) return null
        return runCatching { uniffi.swadhyay_core.parseLegacyBookmarks(json) }.getOrNull()
    }

    fun parseLegacyReadingPositions(json: String): List<LegacyPositionRecord>? {
        if (!isLibraryLoaded()) return null
        return runCatching { uniffi.swadhyay_core.parseLegacyReadingPositions(json) }.getOrNull()
    }

    fun pickLatestReadingPosition(json: String): LegacyPositionRecord? {
        if (!isLibraryLoaded()) return null
        return runCatching { uniffi.swadhyay_core.pickLatestReadingPosition(json) }.getOrNull()
    }
}
