package com.kyronix.swadhyaa.data.artefact

import java.util.Locale

enum class ArtefactDocFormat(val ext: String, val badge: String) {
    PDF("pdf", "PDF"),
    MD("md", "MD"),
    TXT("txt", "TXT"),
    DOCX("docx", "DOCX"),
    CSV("csv", "CSV"),
    HTML("html", "HTML"),
    IMAGE("jpg", "IMG"),
    OTHER("bin", "FILE");

    companion object {
        fun fromFilenameOrMime(filename: String?, mimeType: String?): ArtefactDocFormat {
            val ext = filename?.substringAfterLast('.', "")?.lowercase(Locale.ROOT).orEmpty()
            return when (ext) {
                "pdf" -> PDF
                "md", "markdown" -> MD
                "txt", "log" -> TXT
                "docx", "doc", "odt", "rtf" -> DOCX
                "csv", "tsv" -> CSV
                "html", "htm" -> HTML
                "jpg", "jpeg", "png", "webp" -> IMAGE
                else -> when {
                    mimeType == "application/pdf" -> PDF
                    mimeType == "text/markdown" -> MD
                    mimeType == "text/csv" -> CSV
                    mimeType == "text/html" -> HTML
                    mimeType?.startsWith("text/") == true -> TXT
                    mimeType?.contains("wordprocessingml") == true -> DOCX
                    mimeType?.startsWith("image/") == true -> IMAGE
                    else -> OTHER
                }
            }
        }

        fun fromStored(value: String): ArtefactDocFormat =
            entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: OTHER
    }
}

data class ArtefactShelf(
    val id: String,
    val name: String,
    val colorHex: String = "#D4A24C",
    val createdAt: Long = System.currentTimeMillis()
)

enum class ArtefactSourceType {
    APP_MANAGED,
    EXTERNAL_SAF,
    CLOUD_PROVIDER;

    companion object {
        fun fromStored(value: String?): ArtefactSourceType =
            entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: APP_MANAGED
    }
}

data class ArtefactDocument(
    val id: String,
    val title: String,
    val author: String = "",
    val shelfId: String = DEFAULT_SHELF_ID,
    val format: ArtefactDocFormat,
    val filePath: String,
    val sizeBytes: Long,
    val pageCount: Int = 1,
    val lastPage: Int = 0,
    val isFavorite: Boolean = false,
    val tags: String = "",
    val sourceLabel: String = "Local",
    val createdAt: Long = System.currentTimeMillis(),
    val lastOpenedAt: Long = 0L,
    val sourceType: ArtefactSourceType = ArtefactSourceType.APP_MANAGED,
    val sourceUri: String? = null,
    val providerAuthority: String? = null,
    val persistedGrantFlags: Int = 0,
    val offlineCopyPath: String? = null,
    val contentFingerprint: String? = null,
    val lastVerifiedAt: Long = 0L,
    val scrollYRatio: Float = 0f,
    val zoomScale: Float = 1f
) {
    val progressPercent: Int
        get() = if (pageCount <= 0) 0 else (((lastPage + 1).coerceIn(1, pageCount)) * 100 / pageCount)

    val hasOfflineCopy: Boolean
        get() = !offlineCopyPath.isNullOrBlank() || (sourceType == ArtefactSourceType.APP_MANAGED && filePath.isNotBlank())

    companion object {
        const val DEFAULT_SHELF_ID = "shelf_general"
        const val SHELF_VEDA = "shelf_veda"
        const val SHELF_LIT = "shelf_literature"
        const val SHELF_NOTES = "shelf_study"
    }
}

data class ArtefactPageBookmark(
    val id: Long = 0L,
    val docId: String,
    val pageIndex: Int,
    val label: String,
    val createdAt: Long = System.currentTimeMillis()
)

data class ArtefactStrokePoint(
    val x: Float,
    val y: Float
)

data class ArtefactStroke(
    val pageIndex: Int,
    val colorArgb: Int,
    val strokeWidth: Float,
    val isHighlighter: Boolean,
    val points: List<ArtefactStrokePoint>
)

data class ArtefactPageNote(
    val id: Long = 0L,
    val docId: String,
    val pageIndex: Int,
    val text: String,
    val xRatio: Float = 0.08f,
    val yRatio: Float = 0.10f,
    val createdAt: Long = System.currentTimeMillis()
)

data class ArtefactSignature(
    val id: String,
    val name: String,
    val pngPath: String,
    val createdAt: Long = System.currentTimeMillis()
)

data class ArtefactDeskNote(
    val id: Long = 0L,
    val docId: String? = null,
    val title: String,
    val body: String,
    val isPinned: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis()
)

data class ArtefactTodoItem(
    val id: Long = 0L,
    val listName: String = "পড়ার তালিকা",
    val text: String,
    val isDone: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

data class ArtefactVoiceMemo(
    val id: String,
    val docId: String? = null,
    val title: String,
    val filePath: String,
    val durationMs: Long = 0L,
    val waveformCsv: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

data class ArtefactPhotoNote(
    val id: String,
    val docId: String? = null,
    val title: String,
    val caption: String = "",
    val filePath: String,
    val rotationDeg: Int = 0,
    val grayscale: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

data class ArtefactPageOp(
    val sourceIndex: Int,
    val rotationDeg: Int = 0
)

data class ArtefactOpenBook(
    val id: Int,
    val title: String,
    val authors: String,
    val languages: List<String>,
    val subjects: List<String>,
    val downloadCount: Int,
    val downloadUrl: String?,
    val downloadFormat: ArtefactDocFormat
)

enum class ArtefactReadingTheme(
    val label: String,
    val bgColor: Int,
    val textColor: Int,
    val secondaryColor: Int
) {
    NIGHT("রাত", 0xFF0B0C10.toInt(), 0xFFEDE6D6.toInt(), 0xFF9EA4B2.toInt()),
    SEPIA("সেপিয়া", 0xFFF4ECD8.toInt(), 0xFF3A2F22.toInt(), 0xFF6B5A45.toInt()),
    DAY("দিন", 0xFFFAF9F6.toInt(), 0xFF1A1A1A.toInt(), 0xFF5A5A5A.toInt())
}
