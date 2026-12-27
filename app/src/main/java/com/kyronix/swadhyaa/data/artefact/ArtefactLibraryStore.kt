package com.kyronix.swadhyaa.data.artefact

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import com.kyronix.swadhyaa.data.nativebridge.DockyardReaderBridge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/**
 * Self-contained SQLite + private-file storage engine for Artefact Digital Library.
 * Uses a dedicated SQLiteOpenHelper database (`artefact_library.db`) so it never
 * conflicts with Room's schema exports in MasterDatabase/CoreDatabase.
 */
class ArtefactLibraryStore private constructor(private val appContext: Context) :
    SQLiteOpenHelper(appContext, DB_NAME, null, DB_VERSION) {

    val rootDir: File by lazy {
        File(appContext.filesDir, "artefact_library").apply { mkdirs() }
    }
    val docsDir: File by lazy { File(rootDir, "docs").apply { mkdirs() } }
    val voicesDir: File by lazy { File(rootDir, "voices").apply { mkdirs() } }
    val photosDir: File by lazy { File(rootDir, "photos").apply { mkdirs() } }
    val signaturesDir: File by lazy { File(rootDir, "signatures").apply { mkdirs() } }

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.enableWriteAheadLogging()
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS shelves (
                id TEXT PRIMARY KEY,
                name TEXT NOT NULL,
                color_hex TEXT NOT NULL,
                created_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS documents (
                id TEXT PRIMARY KEY,
                title TEXT NOT NULL,
                author TEXT NOT NULL,
                shelf_id TEXT NOT NULL,
                format TEXT NOT NULL,
                file_path TEXT NOT NULL,
                size_bytes INTEGER NOT NULL,
                page_count INTEGER NOT NULL,
                last_page INTEGER NOT NULL,
                is_favorite INTEGER NOT NULL,
                tags TEXT NOT NULL,
                source_label TEXT NOT NULL,
                created_at INTEGER NOT NULL,
                last_opened_at INTEGER NOT NULL,
                source_type TEXT NOT NULL DEFAULT 'APP_MANAGED',
                source_uri TEXT,
                provider_authority TEXT,
                persisted_grant_flags INTEGER NOT NULL DEFAULT 0,
                offline_copy_path TEXT,
                content_fingerprint TEXT,
                last_verified_at INTEGER NOT NULL DEFAULT 0,
                scroll_y_ratio REAL NOT NULL DEFAULT 0,
                zoom_scale REAL NOT NULL DEFAULT 1
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS page_bookmarks (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                doc_id TEXT NOT NULL,
                page_index INTEGER NOT NULL,
                label TEXT NOT NULL,
                created_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS page_annotations (
                doc_id TEXT NOT NULL,
                page_index INTEGER NOT NULL,
                strokes_json TEXT NOT NULL,
                PRIMARY KEY (doc_id, page_index)
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS page_notes (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                doc_id TEXT NOT NULL,
                page_index INTEGER NOT NULL,
                text TEXT NOT NULL,
                x_ratio REAL NOT NULL,
                y_ratio REAL NOT NULL,
                created_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS signatures (
                id TEXT PRIMARY KEY,
                name TEXT NOT NULL,
                png_path TEXT NOT NULL,
                created_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS desk_notes (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                doc_id TEXT,
                title TEXT NOT NULL,
                body TEXT NOT NULL,
                is_pinned INTEGER NOT NULL,
                updated_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS todo_items (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                list_name TEXT NOT NULL,
                text TEXT NOT NULL,
                is_done INTEGER NOT NULL,
                created_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS voice_memos (
                id TEXT PRIMARY KEY,
                doc_id TEXT,
                title TEXT NOT NULL,
                file_path TEXT NOT NULL,
                duration_ms INTEGER NOT NULL,
                waveform_csv TEXT NOT NULL,
                created_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS photo_notes (
                id TEXT PRIMARY KEY,
                doc_id TEXT,
                title TEXT NOT NULL,
                caption TEXT NOT NULL,
                file_path TEXT NOT NULL,
                rotation_deg INTEGER NOT NULL,
                grayscale INTEGER NOT NULL,
                created_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS annotation_sidecars (
                doc_id TEXT PRIMARY KEY,
                payload_json TEXT NOT NULL,
                updated_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        seedDefaultShelves(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        db.beginTransaction()
        try {
            onCreate(db)
            if (oldVersion < 2) {
                ensureColumn(db, "documents", "source_type", "TEXT NOT NULL DEFAULT 'APP_MANAGED'")
                ensureColumn(db, "documents", "source_uri", "TEXT")
                ensureColumn(db, "documents", "provider_authority", "TEXT")
                ensureColumn(db, "documents", "persisted_grant_flags", "INTEGER NOT NULL DEFAULT 0")
                ensureColumn(db, "documents", "offline_copy_path", "TEXT")
                ensureColumn(db, "documents", "content_fingerprint", "TEXT")
                ensureColumn(db, "documents", "last_verified_at", "INTEGER NOT NULL DEFAULT 0")
                ensureColumn(db, "documents", "scroll_y_ratio", "REAL NOT NULL DEFAULT 0")
                ensureColumn(db, "documents", "zoom_scale", "REAL NOT NULL DEFAULT 1")
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    private fun ensureColumn(db: SQLiteDatabase, table: String, column: String, definition: String) {
        var exists = false
        db.rawQuery("PRAGMA table_info($table)", null).use { c ->
            val nameIdx = c.getColumnIndex("name")
            while (c.moveToNext()) {
                if (nameIdx >= 0 && c.getString(nameIdx) == column) {
                    exists = true
                    break
                }
            }
        }
        if (!exists) {
            db.execSQL("ALTER TABLE $table ADD COLUMN $column $definition")
        }
    }

    private fun seedDefaultShelves(db: SQLiteDatabase) {
        val now = System.currentTimeMillis()
        val defaults = listOf(
            ArtefactShelf(ArtefactDocument.DEFAULT_SHELF_ID, "সাধারণ শেল্ফ", "#D4A24C", now),
            ArtefactShelf(ArtefactDocument.SHELF_VEDA, "বেদ ও দর্শন", "#F0C26A", now + 1),
            ArtefactShelf(ArtefactDocument.SHELF_LIT, "সাহিত্য ও ইতিহাস", "#7AC99A", now + 2),
            ArtefactShelf(ArtefactDocument.SHELF_NOTES, "গবেষণা ও নোট", "#94B0F8", now + 3)
        )
        defaults.forEach { shelf ->
            val cv = ContentValues().apply {
                put("id", shelf.id)
                put("name", shelf.name)
                put("color_hex", shelf.colorHex)
                put("created_at", shelf.createdAt)
            }
            db.insertWithOnConflict("shelves", null, cv, SQLiteDatabase.CONFLICT_IGNORE)
        }
    }

    fun getShareableUri(file: File): Uri =
        FileProvider.getUriForFile(appContext, "${appContext.packageName}.fileprovider", file)

    // ── Shelves ────────────────────────────────────────────────────────────────

    suspend fun getShelves(): List<ArtefactShelf> = withContext(Dispatchers.IO) {
        val out = mutableListOf<ArtefactShelf>()
        readableDatabase.rawQuery("SELECT id, name, color_hex, created_at FROM shelves ORDER BY created_at ASC", null)
            .use { c ->
                while (c.moveToNext()) {
                    out += ArtefactShelf(
                        id = c.getString(0),
                        name = c.getString(1),
                        colorHex = c.getString(2),
                        createdAt = c.getLong(3)
                    )
                }
            }
        out
    }

    suspend fun createShelf(name: String, colorHex: String = "#D4A24C"): ArtefactShelf =
        withContext(Dispatchers.IO) {
            val shelf = ArtefactShelf("shelf_${UUID.randomUUID().toString().take(8)}", name.trim(), colorHex)
            val cv = ContentValues().apply {
                put("id", shelf.id)
                put("name", shelf.name)
                put("color_hex", shelf.colorHex)
                put("created_at", shelf.createdAt)
            }
            writableDatabase.insertWithOnConflict("shelves", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
            shelf
        }

    // ── Documents ──────────────────────────────────────────────────────────────

    suspend fun getDocuments(
        shelfId: String? = null,
        favoritesOnly: Boolean = false,
        query: String = ""
    ): List<ArtefactDocument> = withContext(Dispatchers.IO) {
        val where = mutableListOf<String>()
        val args = mutableListOf<String>()
        if (!shelfId.isNullOrBlank()) {
            where += "shelf_id = ?"
            args += shelfId
        }
        if (favoritesOnly) {
            where += "is_favorite = 1"
        }
        val trimmed = query.trim()
        if (trimmed.isNotEmpty()) {
            val like = "%$trimmed%"
            where += "(title LIKE ? OR author LIKE ? OR tags LIKE ? OR source_label LIKE ?)"
            args.addAll(listOf(like, like, like, like))
        }
        val clause = if (where.isEmpty()) "" else "WHERE ${where.joinToString(" AND ")}"
        val sql = """
            SELECT $DOC_COLUMNS
            FROM documents
            $clause
            ORDER BY last_opened_at DESC, created_at DESC
        """.trimIndent()
        val out = mutableListOf<ArtefactDocument>()
        readableDatabase.rawQuery(sql, args.toTypedArray()).use { c ->
            while (c.moveToNext()) {
                val doc = readDocumentRow(c)
                // Keep external SAF/provider entries visible even if grant was revoked
                // so the Library can offer a Reconnect/Reselect action instead of losing history.
                val available = doc.sourceType != ArtefactSourceType.APP_MANAGED || File(doc.filePath).exists()
                if (available) out += doc
            }
        }
        out
    }

    suspend fun getDocumentById(id: String): ArtefactDocument? = withContext(Dispatchers.IO) {
        val sql = "SELECT $DOC_COLUMNS FROM documents WHERE id = ? LIMIT 1"
        readableDatabase.rawQuery(sql, arrayOf(id)).use { c ->
            if (!c.moveToFirst()) return@withContext null
            readDocumentRow(c)
        }
    }

    private fun readDocumentRow(c: android.database.Cursor): ArtefactDocument = ArtefactDocument(
        id = c.getString(0),
        title = c.getString(1),
        author = c.getString(2),
        shelfId = c.getString(3),
        format = ArtefactDocFormat.fromStored(c.getString(4)),
        filePath = c.getString(5),
        sizeBytes = c.getLong(6),
        pageCount = c.getInt(7),
        lastPage = c.getInt(8),
        isFavorite = c.getInt(9) == 1,
        tags = c.getString(10),
        sourceLabel = c.getString(11),
        createdAt = c.getLong(12),
        lastOpenedAt = c.getLong(13),
        sourceType = ArtefactSourceType.fromStored(c.getString(14)),
        sourceUri = c.getString(15),
        providerAuthority = c.getString(16),
        persistedGrantFlags = c.getInt(17),
        offlineCopyPath = c.getString(18),
        contentFingerprint = c.getString(19),
        lastVerifiedAt = c.getLong(20),
        scrollYRatio = c.getFloat(21),
        zoomScale = c.getFloat(22)
    )

    suspend fun insertDocument(doc: ArtefactDocument): ArtefactDocument = withContext(Dispatchers.IO) {
        val cv = ContentValues().apply {
            put("id", doc.id)
            put("title", doc.title)
            put("author", doc.author)
            put("shelf_id", doc.shelfId)
            put("format", doc.format.name)
            put("file_path", doc.filePath)
            put("size_bytes", doc.sizeBytes)
            put("page_count", doc.pageCount)
            put("last_page", doc.lastPage)
            put("is_favorite", if (doc.isFavorite) 1 else 0)
            put("tags", doc.tags)
            put("source_label", doc.sourceLabel)
            put("created_at", doc.createdAt)
            put("last_opened_at", doc.lastOpenedAt)
            put("source_type", doc.sourceType.name)
            put("source_uri", doc.sourceUri)
            put("provider_authority", doc.providerAuthority)
            put("persisted_grant_flags", doc.persistedGrantFlags)
            put("offline_copy_path", doc.offlineCopyPath)
            put("content_fingerprint", doc.contentFingerprint)
            put("last_verified_at", doc.lastVerifiedAt)
            put("scroll_y_ratio", doc.scrollYRatio)
            put("zoom_scale", doc.zoomScale)
        }
        writableDatabase.insertWithOnConflict("documents", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
        doc
    }

    /**
     * Registers a SAF/provider PDF or document WITHOUT silently duplicating the
     * file into app-private storage. Attempts to persist the granted read/write flags.
     */
    suspend fun registerSafUriReference(
        uri: Uri,
        intentFlags: Int,
        shelfId: String = ArtefactDocument.DEFAULT_SHELF_ID,
        sourceLabel: String = "Device / Provider"
    ): Result<ArtefactDocument> = withContext(Dispatchers.IO) {
        runCatching {
            val displayName = resolveDisplayName(uri) ?: "Document_${System.currentTimeMillis()}"
            val mimeType = appContext.contentResolver.getType(uri)
            val format = ArtefactDocFormat.fromFilenameOrMime(displayName, mimeType)

            if (format == ArtefactDocFormat.PDF) {
                val prefix = ByteArray(1024)
                val readBytes = appContext.contentResolver.openInputStream(uri)?.use { it.read(prefix) } ?: 0
                if (readBytes <= 0 || !DockyardReaderBridge.validatePdfHeaderBytes(prefix.copyOf(readBytes))) {
                    error("Selected file is not a valid PDF document.")
                }
            }

            val grantMask = intentFlags and (Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            val persistedFlags = if (grantMask != 0) {
                runCatching {
                    appContext.contentResolver.takePersistableUriPermission(uri, grantMask)
                    grantMask
                }.getOrDefault(0)
            } else {
                0
            }

            val authority = uri.authority.orEmpty()
            val isCloud = authority.contains("docs.storage") ||
                authority.contains("onedrive") ||
                authority.contains("dropbox") ||
                authority.contains("drive")
            val sourceType = if (isCloud) ArtefactSourceType.CLOUD_PROVIDER else ArtefactSourceType.EXTERNAL_SAF

            val sizeBytes = resolveFileSize(uri)
            val title = displayName.substringBeforeLast('.').ifBlank { displayName }
            val doc = ArtefactDocument(
                id = "doc_${UUID.randomUUID().toString().take(12)}",
                title = title,
                shelfId = shelfId,
                format = format,
                filePath = "",
                sizeBytes = sizeBytes,
                pageCount = 0,
                sourceLabel = if (isCloud) "Cloud Provider" else sourceLabel,
                sourceType = sourceType,
                sourceUri = uri.toString(),
                providerAuthority = authority.ifBlank { null },
                persistedGrantFlags = persistedFlags,
                lastVerifiedAt = System.currentTimeMillis()
            )
            insertDocument(doc)
        }
    }

    /**
     * Explicit user-initiated offline copy into app-private storage.
     * Uninstalling the app removes this private copy.
     */
    suspend fun makeOfflineCopy(docId: String): Result<ArtefactDocument> = withContext(Dispatchers.IO) {
        runCatching {
            val doc = getDocumentById(docId) ?: error("Document not found")
            val uriStr = doc.sourceUri ?: error("Document has no external source URI")
            val uri = Uri.parse(uriStr)
            val dest = File(docsDir, "${doc.id}.${doc.format.ext}")
            appContext.contentResolver.openInputStream(uri)?.use { input ->
                dest.outputStream().use { output -> input.copyTo(output) }
            } ?: error("Unable to read source URI")
            val updated = doc.copy(
                offlineCopyPath = dest.absolutePath,
                sizeBytes = dest.length(),
                lastVerifiedAt = System.currentTimeMillis()
            )
            insertDocument(updated)
        }
    }

    /**
     * Copies a URI into app-private storage when the user explicitly chooses
     * offline import (e.g. non-PDF TXT/MD/DOCX or explicit offline save).
     * Does NOT invoke Kotlin PDF parsing.
     */
    suspend fun importFromUri(
        uri: Uri,
        shelfId: String = ArtefactDocument.DEFAULT_SHELF_ID,
        sourceLabel: String = "Offline Copy"
    ): Result<ArtefactDocument> = withContext(Dispatchers.IO) {
        runCatching {
            val displayName = resolveDisplayName(uri) ?: "Document_${System.currentTimeMillis()}"
            val mimeType = appContext.contentResolver.getType(uri)
            val format = ArtefactDocFormat.fromFilenameOrMime(displayName, mimeType)
            val safeExt = displayName.substringAfterLast('.', format.ext)
                .lowercase()
                .replace(Regex("[^a-z0-9]"), "")
                .ifBlank { format.ext }
            val id = "doc_${UUID.randomUUID().toString().take(12)}"
            val dest = File(docsDir, "$id.$safeExt")
            appContext.contentResolver.openInputStream(uri)?.use { input ->
                dest.outputStream().use { output -> input.copyTo(output) }
            } ?: error("ফাইল খোলা যায়নি")

            if (format == ArtefactDocFormat.PDF) {
                val prefix = ByteArray(1024)
                val readBytes = dest.inputStream().use { it.read(prefix) }.coerceAtLeast(0)
                if (!DockyardReaderBridge.validatePdfHeaderBytes(prefix.copyOf(readBytes))) {
                    dest.delete()
                    error("Selected file is not a valid PDF document.")
                }
            }

            val title = displayName.substringBeforeLast('.').ifBlank { displayName }
            val doc = ArtefactDocument(
                id = id,
                title = title,
                shelfId = shelfId,
                format = format,
                filePath = dest.absolutePath,
                sizeBytes = dest.length(),
                pageCount = if (format == ArtefactDocFormat.PDF) 0 else 1,
                sourceLabel = sourceLabel,
                sourceType = ArtefactSourceType.APP_MANAGED,
                offlineCopyPath = dest.absolutePath,
                lastVerifiedAt = System.currentTimeMillis()
            )
            insertDocument(doc)
        }
    }

    suspend fun registerGeneratedFile(
        file: File,
        title: String,
        author: String = "",
        shelfId: String = ArtefactDocument.DEFAULT_SHELF_ID,
        format: ArtefactDocFormat = ArtefactDocFormat.fromFilenameOrMime(file.name, null),
        sourceLabel: String = "Local",
        tags: String = "",
        knownPageCount: Int = 0
    ): ArtefactDocument = withContext(Dispatchers.IO) {
        val doc = ArtefactDocument(
            id = "doc_${UUID.randomUUID().toString().take(12)}",
            title = title.trim().ifBlank { file.nameWithoutExtension },
            author = author.trim(),
            shelfId = shelfId,
            format = format,
            filePath = file.absolutePath,
            sizeBytes = file.length(),
            pageCount = if (format == ArtefactDocFormat.PDF) knownPageCount.coerceAtLeast(0) else 1,
            sourceLabel = sourceLabel,
            tags = tags,
            sourceType = ArtefactSourceType.APP_MANAGED,
            offlineCopyPath = file.absolutePath,
            lastVerifiedAt = System.currentTimeMillis()
        )
        insertDocument(doc)
    }

    suspend fun updateReadingProgress(
        docId: String,
        lastPage: Int,
        pageCount: Int? = null,
        scrollYRatio: Float = 0f,
        zoomScale: Float = 1f
    ) = withContext(Dispatchers.IO) {
        val cv = ContentValues().apply {
            put("last_page", lastPage.coerceAtLeast(0))
            put("last_opened_at", System.currentTimeMillis())
            put("scroll_y_ratio", scrollYRatio.coerceIn(0f, 1f))
            put("zoom_scale", zoomScale.coerceIn(0.5f, 5f))
            if (pageCount != null && pageCount > 0) put("page_count", pageCount)
        }
        writableDatabase.update("documents", cv, "id = ?", arrayOf(docId))
    }

    suspend fun toggleFavorite(docId: String, favorite: Boolean) = withContext(Dispatchers.IO) {
        val cv = ContentValues().apply { put("is_favorite", if (favorite) 1 else 0) }
        writableDatabase.update("documents", cv, "id = ?", arrayOf(docId))
    }

    suspend fun updateDocumentMeta(docId: String, title: String, author: String, shelfId: String, tags: String) =
        withContext(Dispatchers.IO) {
            val cv = ContentValues().apply {
                put("title", title.trim())
                put("author", author.trim())
                put("shelf_id", shelfId)
                put("tags", tags.trim())
            }
            writableDatabase.update("documents", cv, "id = ?", arrayOf(docId))
        }

    /** Removes the library entry and metadata sidecars WITHOUT deleting any external source file. */
    suspend fun removeFromLibraryOnly(docId: String) = withContext(Dispatchers.IO) {
        writableDatabase.delete("documents", "id = ?", arrayOf(docId))
        writableDatabase.delete("page_bookmarks", "doc_id = ?", arrayOf(docId))
        writableDatabase.delete("page_annotations", "doc_id = ?", arrayOf(docId))
        writableDatabase.delete("page_notes", "doc_id = ?", arrayOf(docId))
        writableDatabase.delete("annotation_sidecars", "doc_id = ?", arrayOf(docId))
    }

    /** Explicitly deletes an app-managed offline copy (never touches external SAF provider files). */
    suspend fun deleteOfflineCopy(docId: String) = withContext(Dispatchers.IO) {
        val existing = getDocumentById(docId) ?: return@withContext
        existing.offlineCopyPath?.let { path -> runCatching { File(path).delete() } }
        if (existing.sourceType == ArtefactSourceType.APP_MANAGED) {
            if (existing.filePath.isNotBlank()) runCatching { File(existing.filePath).delete() }
            removeFromLibraryOnly(docId)
        } else {
            val cv = ContentValues().apply { putNull("offline_copy_path") }
            writableDatabase.update("documents", cv, "id = ?", arrayOf(docId))
        }
    }

    suspend fun deleteDocument(docId: String) = deleteOfflineCopy(docId)

    // ── Bookmarks ──────────────────────────────────────────────────────────────

    suspend fun getBookmarks(docId: String): List<ArtefactPageBookmark> = withContext(Dispatchers.IO) {
        val out = mutableListOf<ArtefactPageBookmark>()
        readableDatabase.rawQuery(
            "SELECT id, doc_id, page_index, label, created_at FROM page_bookmarks WHERE doc_id = ? ORDER BY page_index ASC",
            arrayOf(docId)
        ).use { c ->
            while (c.moveToNext()) {
                out += ArtefactPageBookmark(
                    id = c.getLong(0),
                    docId = c.getString(1),
                    pageIndex = c.getInt(2),
                    label = c.getString(3),
                    createdAt = c.getLong(4)
                )
            }
        }
        out
    }

    suspend fun toggleBookmark(docId: String, pageIndex: Int, label: String): Boolean =
        withContext(Dispatchers.IO) {
            val exists = readableDatabase.rawQuery(
                "SELECT id FROM page_bookmarks WHERE doc_id = ? AND page_index = ? LIMIT 1",
                arrayOf(docId, pageIndex.toString())
            ).use { it.moveToFirst() }
            if (exists) {
                writableDatabase.delete(
                    "page_bookmarks",
                    "doc_id = ? AND page_index = ?",
                    arrayOf(docId, pageIndex.toString())
                )
                false
            } else {
                val cv = ContentValues().apply {
                    put("doc_id", docId)
                    put("page_index", pageIndex)
                    put("label", label)
                    put("created_at", System.currentTimeMillis())
                }
                writableDatabase.insert("page_bookmarks", null, cv)
                true
            }
        }

    suspend fun renameBookmark(bookmarkId: Long, newLabel: String) = withContext(Dispatchers.IO) {
        val clean = newLabel.trim().take(120)
        if (clean.isEmpty()) return@withContext
        val cv = ContentValues().apply { put("label", clean) }
        writableDatabase.update("page_bookmarks", cv, "id = ?", arrayOf(bookmarkId.toString()))
    }

    suspend fun deleteBookmark(bookmarkId: Long) = withContext(Dispatchers.IO) {
        writableDatabase.delete("page_bookmarks", "id = ?", arrayOf(bookmarkId.toString()))
    }

    // ── Annotation Sidecars (durable fallback for read-only/signed PDFs) ──────

    suspend fun saveAnnotationSidecar(docId: String, payloadJson: String) = withContext(Dispatchers.IO) {
        val cv = ContentValues().apply {
            put("doc_id", docId)
            put("payload_json", payloadJson)
            put("updated_at", System.currentTimeMillis())
        }
        writableDatabase.insertWithOnConflict("annotation_sidecars", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    suspend fun getAnnotationSidecar(docId: String): String? = withContext(Dispatchers.IO) {
        readableDatabase.rawQuery(
            "SELECT payload_json FROM annotation_sidecars WHERE doc_id = ? LIMIT 1",
            arrayOf(docId)
        ).use { if (it.moveToFirst()) it.getString(0) else null }
    }

    // ── Annotations (Normalized Strokes per Page) ─────────────────────────────

    suspend fun getStrokesForPage(docId: String, pageIndex: Int): List<ArtefactStroke> =
        withContext(Dispatchers.IO) {
            val raw = readableDatabase.rawQuery(
                "SELECT strokes_json FROM page_annotations WHERE doc_id = ? AND page_index = ? LIMIT 1",
                arrayOf(docId, pageIndex.toString())
            ).use { if (it.moveToFirst()) it.getString(0) else null } ?: return@withContext emptyList()
            decodeStrokes(raw, pageIndex)
        }

    suspend fun getAllStrokes(docId: String): Map<Int, List<ArtefactStroke>> = withContext(Dispatchers.IO) {
        val out = mutableMapOf<Int, List<ArtefactStroke>>()
        readableDatabase.rawQuery(
            "SELECT page_index, strokes_json FROM page_annotations WHERE doc_id = ?",
            arrayOf(docId)
        ).use { c ->
            while (c.moveToNext()) {
                val p = c.getInt(0)
                val list = decodeStrokes(c.getString(1), p)
                if (list.isNotEmpty()) out[p] = list
            }
        }
        out
    }

    suspend fun saveStrokesForPage(docId: String, pageIndex: Int, strokes: List<ArtefactStroke>) =
        withContext(Dispatchers.IO) {
            if (strokes.isEmpty()) {
                writableDatabase.delete(
                    "page_annotations",
                    "doc_id = ? AND page_index = ?",
                    arrayOf(docId, pageIndex.toString())
                )
                return@withContext
            }
            val cv = ContentValues().apply {
                put("doc_id", docId)
                put("page_index", pageIndex)
                put("strokes_json", encodeStrokes(strokes))
            }
            writableDatabase.insertWithOnConflict("page_annotations", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
        }

    // ── Page Notes ─────────────────────────────────────────────────────────────

    suspend fun getPageNotes(docId: String): List<ArtefactPageNote> = withContext(Dispatchers.IO) {
        val out = mutableListOf<ArtefactPageNote>()
        readableDatabase.rawQuery(
            "SELECT id, doc_id, page_index, text, x_ratio, y_ratio, created_at FROM page_notes WHERE doc_id = ? ORDER BY page_index ASC, id ASC",
            arrayOf(docId)
        ).use { c ->
            while (c.moveToNext()) {
                out += ArtefactPageNote(
                    id = c.getLong(0),
                    docId = c.getString(1),
                    pageIndex = c.getInt(2),
                    text = c.getString(3),
                    xRatio = c.getFloat(4),
                    yRatio = c.getFloat(5),
                    createdAt = c.getLong(6)
                )
            }
        }
        out
    }

    suspend fun addPageNote(docId: String, pageIndex: Int, text: String): Long = withContext(Dispatchers.IO) {
        val cv = ContentValues().apply {
            put("doc_id", docId)
            put("page_index", pageIndex)
            put("text", text.trim())
            put("x_ratio", 0.08f)
            put("y_ratio", 0.12f)
            put("created_at", System.currentTimeMillis())
        }
        writableDatabase.insert("page_notes", null, cv)
    }

    suspend fun updatePageNote(id: Long, newText: String) = withContext(Dispatchers.IO) {
        val cv = ContentValues().apply { put("text", newText.trim()) }
        writableDatabase.update("page_notes", cv, "id = ?", arrayOf(id.toString()))
    }

    suspend fun deletePageNote(id: Long) = withContext(Dispatchers.IO) {
        writableDatabase.delete("page_notes", "id = ?", arrayOf(id.toString()))
    }

    // ── Signatures ─────────────────────────────────────────────────────────────

    suspend fun getSignatures(): List<ArtefactSignature> = withContext(Dispatchers.IO) {
        val out = mutableListOf<ArtefactSignature>()
        readableDatabase.rawQuery(
            "SELECT id, name, png_path, created_at FROM signatures ORDER BY created_at DESC",
            null
        ).use { c ->
            while (c.moveToNext()) {
                val sig = ArtefactSignature(c.getString(0), c.getString(1), c.getString(2), c.getLong(3))
                if (File(sig.pngPath).exists()) out += sig
            }
        }
        out
    }

    suspend fun saveSignature(sig: ArtefactSignature) = withContext(Dispatchers.IO) {
        val cv = ContentValues().apply {
            put("id", sig.id)
            put("name", sig.name)
            put("png_path", sig.pngPath)
            put("created_at", sig.createdAt)
        }
        writableDatabase.insertWithOnConflict("signatures", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    suspend fun deleteSignature(sig: ArtefactSignature) = withContext(Dispatchers.IO) {
        writableDatabase.delete("signatures", "id = ?", arrayOf(sig.id))
        runCatching { File(sig.pngPath).delete() }
    }

    // ── Desk Notes ─────────────────────────────────────────────────────────────

    suspend fun getDeskNotes(query: String = ""): List<ArtefactDeskNote> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        val sql = if (trimmed.isEmpty()) {
            "SELECT id, doc_id, title, body, is_pinned, updated_at FROM desk_notes ORDER BY is_pinned DESC, updated_at DESC"
        } else {
            "SELECT id, doc_id, title, body, is_pinned, updated_at FROM desk_notes WHERE title LIKE ? OR body LIKE ? ORDER BY is_pinned DESC, updated_at DESC"
        }
        val args = if (trimmed.isEmpty()) null else arrayOf("%$trimmed%", "%$trimmed%")
        val out = mutableListOf<ArtefactDeskNote>()
        readableDatabase.rawQuery(sql, args).use { c ->
            while (c.moveToNext()) {
                out += ArtefactDeskNote(
                    id = c.getLong(0),
                    docId = c.getString(1),
                    title = c.getString(2),
                    body = c.getString(3),
                    isPinned = c.getInt(4) == 1,
                    updatedAt = c.getLong(5)
                )
            }
        }
        out
    }

    suspend fun saveDeskNote(note: ArtefactDeskNote): Long = withContext(Dispatchers.IO) {
        val cv = ContentValues().apply {
            put("doc_id", note.docId)
            put("title", note.title.trim())
            put("body", note.body)
            put("is_pinned", if (note.isPinned) 1 else 0)
            put("updated_at", System.currentTimeMillis())
        }
        if (note.id > 0L) {
            writableDatabase.update("desk_notes", cv, "id = ?", arrayOf(note.id.toString()))
            note.id
        } else {
            writableDatabase.insert("desk_notes", null, cv)
        }
    }

    suspend fun deleteDeskNote(id: Long) = withContext(Dispatchers.IO) {
        writableDatabase.delete("desk_notes", "id = ?", arrayOf(id.toString()))
    }

    // ── Todos / Checklists ─────────────────────────────────────────────────────

    suspend fun getTodos(): List<ArtefactTodoItem> = withContext(Dispatchers.IO) {
        val out = mutableListOf<ArtefactTodoItem>()
        readableDatabase.rawQuery(
            "SELECT id, list_name, text, is_done, created_at FROM todo_items ORDER BY is_done ASC, created_at DESC",
            null
        ).use { c ->
            while (c.moveToNext()) {
                out += ArtefactTodoItem(
                    id = c.getLong(0),
                    listName = c.getString(1),
                    text = c.getString(2),
                    isDone = c.getInt(3) == 1,
                    createdAt = c.getLong(4)
                )
            }
        }
        out
    }

    suspend fun addTodo(listName: String, text: String): Long = withContext(Dispatchers.IO) {
        val cv = ContentValues().apply {
            put("list_name", listName.trim().ifBlank { "পড়ার তালিকা" })
            put("text", text.trim())
            put("is_done", 0)
            put("created_at", System.currentTimeMillis())
        }
        writableDatabase.insert("todo_items", null, cv)
    }

    suspend fun toggleTodo(id: Long, done: Boolean) = withContext(Dispatchers.IO) {
        val cv = ContentValues().apply { put("is_done", if (done) 1 else 0) }
        writableDatabase.update("todo_items", cv, "id = ?", arrayOf(id.toString()))
    }

    suspend fun deleteTodo(id: Long) = withContext(Dispatchers.IO) {
        writableDatabase.delete("todo_items", "id = ?", arrayOf(id.toString()))
    }

    // ── Voice Memos ────────────────────────────────────────────────────────────

    suspend fun getVoiceMemos(): List<ArtefactVoiceMemo> = withContext(Dispatchers.IO) {
        val out = mutableListOf<ArtefactVoiceMemo>()
        readableDatabase.rawQuery(
            "SELECT id, doc_id, title, file_path, duration_ms, waveform_csv, created_at FROM voice_memos ORDER BY created_at DESC",
            null
        ).use { c ->
            while (c.moveToNext()) {
                val memo = ArtefactVoiceMemo(
                    id = c.getString(0),
                    docId = c.getString(1),
                    title = c.getString(2),
                    filePath = c.getString(3),
                    durationMs = c.getLong(4),
                    waveformCsv = c.getString(5),
                    createdAt = c.getLong(6)
                )
                if (File(memo.filePath).exists()) out += memo
            }
        }
        out
    }

    suspend fun saveVoiceMemo(memo: ArtefactVoiceMemo) = withContext(Dispatchers.IO) {
        val cv = ContentValues().apply {
            put("id", memo.id)
            put("doc_id", memo.docId)
            put("title", memo.title)
            put("file_path", memo.filePath)
            put("duration_ms", memo.durationMs)
            put("waveform_csv", memo.waveformCsv)
            put("created_at", memo.createdAt)
        }
        writableDatabase.insertWithOnConflict("voice_memos", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    suspend fun deleteVoiceMemo(memo: ArtefactVoiceMemo) = withContext(Dispatchers.IO) {
        writableDatabase.delete("voice_memos", "id = ?", arrayOf(memo.id))
        runCatching { File(memo.filePath).delete() }
    }

    // ── Photo Notes ────────────────────────────────────────────────────────────

    suspend fun getPhotoNotes(): List<ArtefactPhotoNote> = withContext(Dispatchers.IO) {
        val out = mutableListOf<ArtefactPhotoNote>()
        readableDatabase.rawQuery(
            "SELECT id, doc_id, title, caption, file_path, rotation_deg, grayscale, created_at FROM photo_notes ORDER BY created_at DESC",
            null
        ).use { c ->
            while (c.moveToNext()) {
                val p = ArtefactPhotoNote(
                    id = c.getString(0),
                    docId = c.getString(1),
                    title = c.getString(2),
                    caption = c.getString(3),
                    filePath = c.getString(4),
                    rotationDeg = c.getInt(5),
                    grayscale = c.getInt(6) == 1,
                    createdAt = c.getLong(7)
                )
                if (File(p.filePath).exists()) out += p
            }
        }
        out
    }

    suspend fun savePhotoNote(note: ArtefactPhotoNote) = withContext(Dispatchers.IO) {
        val cv = ContentValues().apply {
            put("id", note.id)
            put("doc_id", note.docId)
            put("title", note.title)
            put("caption", note.caption)
            put("file_path", note.filePath)
            put("rotation_deg", note.rotationDeg)
            put("grayscale", if (note.grayscale) 1 else 0)
            put("created_at", note.createdAt)
        }
        writableDatabase.insertWithOnConflict("photo_notes", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    suspend fun deletePhotoNote(note: ArtefactPhotoNote) = withContext(Dispatchers.IO) {
        writableDatabase.delete("photo_notes", "id = ?", arrayOf(note.id))
        runCatching { File(note.filePath).delete() }
    }

    // ── Helpers ────────────────────────────────────────────────────────────────

    fun resolveDisplayName(uri: Uri): String? {
        runCatching {
            appContext.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { c ->
                    if (c.moveToFirst()) return c.getString(0)
                }
        }
        return uri.lastPathSegment?.substringAfterLast('/')
    }

    fun resolveFileSize(uri: Uri): Long {
        runCatching {
            appContext.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)
                ?.use { c ->
                    if (c.moveToFirst() && !c.isNull(0)) return c.getLong(0).coerceAtLeast(0L)
                }
        }
        return 0L
    }

    private fun encodeStrokes(strokes: List<ArtefactStroke>): String {
        val arr = JSONArray()
        strokes.forEach { s ->
            val pts = JSONArray()
            s.points.forEach { pt ->
                pts.put(JSONArray().put(pt.x.toDouble()).put(pt.y.toDouble()))
            }
            arr.put(
                JSONObject()
                    .put("c", s.colorArgb)
                    .put("w", s.strokeWidth.toDouble())
                    .put("h", s.isHighlighter)
                    .put("p", pts)
            )
        }
        return arr.toString()
    }

    private fun decodeStrokes(json: String, pageIndex: Int): List<ArtefactStroke> {
        return runCatching {
            val arr = JSONArray(json)
            (0 until arr.length()).mapNotNull { i ->
                val obj = arr.getJSONObject(i)
                val ptsArr = obj.optJSONArray("p") ?: return@mapNotNull null
                val pts = (0 until ptsArr.length()).map { j ->
                    val pair = ptsArr.getJSONArray(j)
                    ArtefactStrokePoint(pair.getDouble(0).toFloat(), pair.getDouble(1).toFloat())
                }
                if (pts.isEmpty()) return@mapNotNull null
                ArtefactStroke(
                    pageIndex = pageIndex,
                    colorArgb = obj.getInt("c"),
                    strokeWidth = obj.getDouble("w").toFloat(),
                    isHighlighter = obj.optBoolean("h", false),
                    points = pts
                )
            }
        }.getOrDefault(emptyList())
    }

    companion object {
        private const val DB_NAME = "artefact_library.db"
        private const val DB_VERSION = 2
        private const val DOC_COLUMNS =
            "id, title, author, shelf_id, format, file_path, size_bytes, " +
                "page_count, last_page, is_favorite, tags, source_label, " +
                "created_at, last_opened_at, source_type, source_uri, " +
                "provider_authority, persisted_grant_flags, offline_copy_path, " +
                "content_fingerprint, last_verified_at, scroll_y_ratio, zoom_scale"

        @Volatile
        private var INSTANCE: ArtefactLibraryStore? = null

        fun getInstance(context: Context): ArtefactLibraryStore =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: ArtefactLibraryStore(context.applicationContext).also { INSTANCE = it }
            }
    }
}
