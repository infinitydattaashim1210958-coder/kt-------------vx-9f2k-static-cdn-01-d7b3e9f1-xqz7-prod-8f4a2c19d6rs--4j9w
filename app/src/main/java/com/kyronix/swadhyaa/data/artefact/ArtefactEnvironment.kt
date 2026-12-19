package com.kyronix.swadhyaa.data.artefact

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Artefact Workspace Environment — single source of truth for the Digital PDF
 * Library filesystem layout, thumbnail disk + memory LRU cache, reader
 * preferences, reading history, storage metrics, and ZIP workspace backup.
 */
object ArtefactEnvironment {

    private const val PREFS = "artefact_env"
    private const val KEY_LAST_DOC_ID = "last_doc_id"
    private const val KEY_GRID_MODE = "grid_mode"
    private const val KEY_KEEP_SCREEN_ON = "keep_screen_on"
    private const val KEY_THEME = "reading_theme"
    private const val KEY_DOC_FONT_SP = "doc_font_sp"

    // In-memory LRU cache (~16 MB max) for crisp, zero-jank PDF cover thumbs & pages
    private val thumbMemCache: LruCache<String, Bitmap> = object : LruCache<String, Bitmap>(16 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = (value.byteCount / 1024).coerceAtLeast(1)
    }

    data class StorageStats(
        val docCount: Int,
        val pdfCount: Int,
        val totalBytes: Long,
        val cacheBytes: Long,
        val backupCount: Int
    ) {
        val totalMb: Double get() = totalBytes / (1024.0 * 1024.0)
        val cacheMb: Double get() = cacheBytes / (1024.0 * 1024.0)
    }

    fun rootDir(context: Context): File = File(context.filesDir, "artefact_library").apply { mkdirs() }
    fun thumbsCacheDir(context: Context): File = File(context.cacheDir, "artefact_thumbs").apply { mkdirs() }
    fun exportsDir(context: Context): File = File(rootDir(context), "exports").apply { mkdirs() }
    fun backupsDir(context: Context): File = File(rootDir(context), "backups").apply { mkdirs() }

    // ── Reader & Desk Preferences ────────────────────────────────────────────
    fun getLastDocId(context: Context): String? =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_LAST_DOC_ID, null)

    fun setLastDocId(context: Context, docId: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_LAST_DOC_ID, docId).apply()
    }

    fun isGridMode(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_GRID_MODE, true)

    fun setGridMode(context: Context, grid: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_GRID_MODE, grid).apply()
    }

    fun isKeepScreenOn(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_KEEP_SCREEN_ON, false)

    fun setKeepScreenOn(context: Context, keepOn: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_KEEP_SCREEN_ON, keepOn).apply()
    }

    fun getReadingTheme(context: Context): ArtefactReadingTheme {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_THEME, ArtefactReadingTheme.DAY.name)
        return runCatching { ArtefactReadingTheme.valueOf(raw ?: ArtefactReadingTheme.DAY.name) }
            .getOrDefault(ArtefactReadingTheme.DAY)
    }

    fun setReadingTheme(context: Context, theme: ArtefactReadingTheme) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_THEME, theme.name).apply()
    }

    fun getDocFontSp(context: Context): Float =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getFloat(KEY_DOC_FONT_SP, 15.5f)

    fun setDocFontSp(context: Context, sizeSp: Float) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putFloat(KEY_DOC_FONT_SP, sizeSp.coerceIn(11f, 30f)).apply()
    }

    // ── PDF Cover Thumbnail Cache (Memory LRU + Disk JPEG) ───────────────────
    suspend fun getOrRenderCoverThumb(
        context: Context,
        doc: ArtefactDocument,
        targetWidthPx: Int = 280
    ): Bitmap? = withContext(Dispatchers.IO) {
        if (doc.format != ArtefactDocFormat.PDF) return@withContext null
        val key = "${doc.id}_p0_$targetWidthPx"
        thumbMemCache.get(key)?.takeIf { !it.isRecycled }?.let { return@withContext it }

        val cacheFile = File(thumbsCacheDir(context), "$key.jpg")
        if (cacheFile.exists() && cacheFile.length() > 0L) {
            val decoded = runCatching { BitmapFactory.decodeFile(cacheFile.absolutePath) }.getOrNull()
            if (decoded != null) {
                thumbMemCache.put(key, decoded)
                return@withContext decoded
            }
        }

        val src = File(doc.filePath)
        if (!src.exists()) return@withContext null
        val rendered = ArtefactPdfEngine.renderPage(src, 0, targetWidthPx) ?: return@withContext null
        runCatching {
            FileOutputStream(cacheFile).use { out ->
                rendered.compress(Bitmap.CompressFormat.JPEG, 82, out)
            }
        }
        thumbMemCache.put(key, rendered)
        rendered
    }

    fun clearThumbCache(context: Context): Long {
        thumbMemCache.evictAll()
        var freed = 0L
        thumbsCacheDir(context).listFiles()?.forEach { f ->
            freed += f.length()
            f.delete()
        }
        return freed
    }

    // ── Storage Analytics ────────────────────────────────────────────────────
    suspend fun computeStats(context: Context, docs: List<ArtefactDocument>): StorageStats = withContext(Dispatchers.IO) {
        fun dirSize(dir: File): Long {
            if (!dir.exists()) return 0L
            return dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
        }
        StorageStats(
            docCount = docs.size,
            pdfCount = docs.count { it.format == ArtefactDocFormat.PDF },
            totalBytes = dirSize(rootDir(context)),
            cacheBytes = dirSize(thumbsCacheDir(context)),
            backupCount = backupsDir(context).listFiles()?.count { it.extension.equals("zip", true) } ?: 0
        )
    }

    // ── Workspace Backup (.zip of SQLite DB + signatures + metadata) ─────────
    suspend fun exportWorkspaceBackup(context: Context): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val outZip = File(backupsDir(context), "artefact_backup_${System.currentTimeMillis()}.zip")
            val dbFile = context.getDatabasePath("artefact_library.db")
            ZipOutputStream(FileOutputStream(outZip)).use { zos ->
                if (dbFile.exists()) {
                    addFileToZip(zos, dbFile, "db/artefact_library.db")
                }
                val sigDir = File(rootDir(context), "signatures")
                sigDir.listFiles()?.forEach { f ->
                    if (f.isFile) addFileToZip(zos, f, "signatures/${f.name}")
                }
            }
            outZip
        }
    }

    private fun addFileToZip(zos: ZipOutputStream, file: File, entryName: String) {
        zos.putNextEntry(ZipEntry(entryName))
        FileInputStream(file).use { it.copyTo(zos) }
        zos.closeEntry()
    }

    /** Return a FileProvider content:// [Uri] for a backup ZIP inside `artefact_library/backups/`. */
    fun shareableBackupUri(context: Context, zipFile: File): Uri =
        ArtefactLibraryStore.getInstance(context).getShareableUri(zipFile)
}
