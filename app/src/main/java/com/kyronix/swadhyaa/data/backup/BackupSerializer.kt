package com.kyronix.swadhyaa.data.backup

import com.kyronix.swadhyaa.data.nativebridge.NativeEngineProvider
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest

/**
 * JSON serialization + integrity hash for [BackupPayload].
 * Pure JVM-friendly so unit tests do not need Android runtime; delegates
 * validation to Rust [NativeEngineProvider.validateBackupJson] when the
 * native library is loaded.
 */
object BackupSerializer {

    fun toJson(payload: BackupPayload, includeHash: Boolean = true): String {
        val root = JSONObject()
        root.put("schemaVersion", payload.schemaVersion)
        root.put("createdAt", payload.createdAt)
        root.put("accountSubjectId", payload.accountSubjectId)
        root.put("appVersionName", payload.appVersionName ?: JSONObject.NULL)

        if (payload.continuePos != null) {
            root.put("continuePos", continueToJson(payload.continuePos))
        } else {
            root.put("continuePos", JSONObject.NULL)
        }

        val bookmarksArr = JSONArray()
        payload.bookmarks.forEach { bookmarksArr.put(bookmarkToJson(it)) }
        root.put("bookmarks", bookmarksArr)

        val selArr = JSONArray()
        payload.librarySelections.forEach { selArr.put(selectionToJson(it)) }
        root.put("librarySelections", selArr)

        if (payload.readerSettings != null) {
            root.put("readerSettings", settingsToJson(payload.readerSettings))
        } else {
            root.put("readerSettings", JSONObject.NULL)
        }

        // Hash is computed over the document without contentSha256, then inserted.
        if (includeHash) {
            val withoutHash = root.toString()
            val hash = sha256Hex(withoutHash)
            root.put("contentSha256", hash)
        } else if (payload.contentSha256.isNotEmpty()) {
            root.put("contentSha256", payload.contentSha256)
        }

        return root.toString()
    }

    fun fromJson(json: String): BackupValidationResult {
        NativeEngineProvider.validateBackupJson(json)?.let { rustCheck ->
            if (!rustCheck.valid) {
                return BackupValidationResult.Invalid(rustCheck.reason)
            }
        }
        return try {
            val root = JSONObject(json)
            val version = root.getInt("schemaVersion")
            if (version < BackupPayload.MIN_SUPPORTED_SCHEMA_VERSION ||
                version > BackupPayload.CURRENT_SCHEMA_VERSION
            ) {
                return BackupValidationResult.Invalid(
                    "Unsupported schema version $version (supported ${BackupPayload.MIN_SUPPORTED_SCHEMA_VERSION}..${BackupPayload.CURRENT_SCHEMA_VERSION})"
                )
            }

            val storedHash = root.optString("contentSha256", "")
            if (storedHash.isNotBlank()) {
                val copy = JSONObject(json)
                copy.remove("contentSha256")
                val expected = sha256Hex(copy.toString())
                if (!expected.equals(storedHash, ignoreCase = true)) {
                    return BackupValidationResult.Invalid("Integrity check failed (contentSha256 mismatch)")
                }
            }

            val accountId = root.getString("accountSubjectId")
            if (accountId.isBlank()) {
                return BackupValidationResult.Invalid("Missing accountSubjectId")
            }

            val continuePos = if (root.isNull("continuePos")) null
            else parseContinue(root.getJSONObject("continuePos"))

            val bookmarks = mutableListOf<BookmarkBackup>()
            val bArr = root.optJSONArray("bookmarks") ?: JSONArray()
            for (i in 0 until bArr.length()) {
                bookmarks.add(parseBookmark(bArr.getJSONObject(i)))
            }

            val selections = mutableListOf<LibrarySelectionBackup>()
            val sArr = root.optJSONArray("librarySelections") ?: JSONArray()
            for (i in 0 until sArr.length()) {
                selections.add(parseSelection(sArr.getJSONObject(i)))
            }

            val settings = if (root.isNull("readerSettings")) null
            else parseSettings(root.getJSONObject("readerSettings"))

            val payload = BackupPayload(
                schemaVersion = version,
                createdAt = root.getLong("createdAt"),
                accountSubjectId = accountId,
                appVersionName = if (root.isNull("appVersionName")) null else root.optString("appVersionName"),
                continuePos = continuePos,
                bookmarks = bookmarks,
                librarySelections = selections,
                readerSettings = settings,
                contentSha256 = storedHash
            )
            BackupValidationResult.Valid(payload)
        } catch (e: Exception) {
            BackupValidationResult.Invalid(e.message ?: "Failed to parse backup JSON")
        }
    }

    private fun continueToJson(c: ContinuePosBackup): JSONObject = JSONObject().apply {
        put("kind", c.kind)
        put("corpusId", c.corpusId)
        put("itemId", c.itemId)
        put("label", c.label)
        put("scrollPercent", c.scrollPercent ?: JSONObject.NULL)
        put("legacyHash", c.legacyHash ?: JSONObject.NULL)
    }

    private fun parseContinue(o: JSONObject): ContinuePosBackup = ContinuePosBackup(
        kind = o.getString("kind"),
        corpusId = o.getInt("corpusId"),
        itemId = o.getInt("itemId"),
        label = o.optString("label", ""),
        scrollPercent = if (o.isNull("scrollPercent")) null else o.optInt("scrollPercent"),
        legacyHash = if (o.isNull("legacyHash")) null else o.optString("legacyHash")
    )

    private fun bookmarkToJson(b: BookmarkBackup): JSONObject = JSONObject().apply {
        put("kind", b.kind)
        put("corpusId", b.corpusId)
        put("itemId", b.itemId)
        put("label", b.label)
        put("snippet", b.snippet)
        put("savedAt", b.savedAt)
        put("note", b.note ?: JSONObject.NULL)
        put("scrollPercent", b.scrollPercent ?: JSONObject.NULL)
        put("legacyId", b.legacyId ?: JSONObject.NULL)
        put("legacyHash", b.legacyHash ?: JSONObject.NULL)
    }

    private fun parseBookmark(o: JSONObject): BookmarkBackup = BookmarkBackup(
        kind = o.getString("kind"),
        corpusId = o.getInt("corpusId"),
        itemId = o.getInt("itemId"),
        label = o.optString("label", ""),
        snippet = o.optString("snippet", ""),
        savedAt = o.optLong("savedAt", 0L),
        note = if (o.isNull("note")) null else o.optString("note"),
        scrollPercent = if (o.isNull("scrollPercent")) null else o.optInt("scrollPercent"),
        legacyId = if (o.isNull("legacyId")) null else o.optString("legacyId"),
        legacyHash = if (o.isNull("legacyHash")) null else o.optString("legacyHash")
    )

    private fun selectionToJson(s: LibrarySelectionBackup): JSONObject = JSONObject().apply {
        put("bookId", s.bookId)
        put("chapterId", s.chapterId)
        put("paraSeq", s.paraSeq)
        put("selStart", s.selStart)
        put("selEnd", s.selEnd)
        put("selectedText", s.selectedText)
        put("kind", s.kind)
        put("createdAt", s.createdAt)
    }

    private fun parseSelection(o: JSONObject): LibrarySelectionBackup = LibrarySelectionBackup(
        bookId = o.getString("bookId"),
        chapterId = o.getString("chapterId"),
        paraSeq = o.getInt("paraSeq"),
        selStart = o.getInt("selStart"),
        selEnd = o.getInt("selEnd"),
        selectedText = o.optString("selectedText", ""),
        kind = o.optString("kind", "highlight"),
        createdAt = o.optLong("createdAt", 0L)
    )

    private fun settingsToJson(r: ReaderSettingsBackup): JSONObject = JSONObject().apply {
        put("fontSize", r.fontSize)
        put("fontFamily", r.fontFamily)
        put("banglaFont", r.banglaFont)
        put("devanagariFont", r.devanagariFont)
        put("theme", r.theme)
        put("accentTheme", r.accentTheme)
        put("lineHeight", r.lineHeight)
        put("pageMargin", r.pageMargin)
        put("justifyText", r.justifyText)
        put("keepAwake", r.keepAwake)
        put("language", r.language)
        put("script", r.script)
        put("transliteration", r.transliteration)
    }

    private fun parseSettings(o: JSONObject): ReaderSettingsBackup = ReaderSettingsBackup(
        fontSize = o.optInt("fontSize", 18),
        fontFamily = o.optString("fontFamily", "default"),
        banglaFont = o.optString("banglaFont", "hind_siliguri"),
        devanagariFont = o.optString("devanagariFont", "noto_serif_devanagari"),
        theme = o.optString("theme", "dark"),
        accentTheme = o.optString("accentTheme", "gold"),
        lineHeight = o.optString("lineHeight", "normal"),
        pageMargin = o.optString("pageMargin", "normal"),
        justifyText = o.optBoolean("justifyText", true),
        keepAwake = o.optBoolean("keepAwake", false),
        language = o.optString("language", "বাংলা"),
        script = o.optString("script", "বাংলা"),
        transliteration = o.optBoolean("transliteration", false)
    )

    fun sha256Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }
}
