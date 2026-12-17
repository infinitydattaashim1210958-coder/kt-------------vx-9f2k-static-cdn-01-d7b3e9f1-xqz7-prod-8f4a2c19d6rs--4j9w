package com.kyronix.swadhyaa.data.backup

import android.content.Context
import com.kyronix.swadhyaa.BuildConfig
import com.kyronix.swadhyaa.data.auth.AuthSessionStore
import com.kyronix.swadhyaa.data.auth.DriveAuthState
import com.kyronix.swadhyaa.data.auth.SyncState
import com.kyronix.swadhyaa.data.local.MasterDatabase
import com.kyronix.swadhyaa.data.local.entity.LibraryBookSelectionEntity
import com.kyronix.swadhyaa.data.prefs.ReaderSettings
import com.kyronix.swadhyaa.data.prefs.SettingsRepository
import com.kyronix.swadhyaa.data.prefs.UserPrefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/**
 * Collects local personal data, uploads/downloads versioned backups via Drive appDataFolder.
 * Never touches core.db / ramayana_core.db.
 *
 * Account isolation: refuses to upload if the active session subject does not match
 * the last backup account (or the cloud payload's accountSubjectId on restore).
 */
class PersonalBackupRepository(
    private val context: Context,
    private val userPrefs: UserPrefs = UserPrefs(context),
    private val settingsRepo: SettingsRepository = SettingsRepository(context),
    private val sessionStore: AuthSessionStore = AuthSessionStore(context),
    private val driveClient: DriveAppDataClient = DriveAppDataClient()
) {
    sealed class OpResult {
        data object Success : OpResult()
        data class BackupMissing(val message: String) : OpResult()
        data class ValidationFailed(val message: String) : OpResult()
        data class AccountMismatch(val message: String) : OpResult()
        data class AuthRequired(val message: String) : OpResult()
        data class QuotaError(val message: String) : OpResult()
        data class Failed(val message: String) : OpResult()
        data class NeedsConsent(val message: String = "Drive permission required") : OpResult()
    }

    suspend fun collectLocalPayload(accountSubjectId: String): BackupPayload = withContext(Dispatchers.IO) {
        val continuePos = userPrefs.continueFlow.first()?.let {
            ContinuePosBackup(
                kind = it.kind,
                corpusId = it.corpusId,
                itemId = it.itemId,
                label = it.label,
                scrollPercent = it.scrollPercent,
                legacyHash = it.legacyHash
            )
        }
        val bookmarks = userPrefs.bookmarksFlow.first().map {
            BookmarkBackup(
                kind = it.kind,
                corpusId = it.corpusId,
                itemId = it.itemId,
                label = it.label,
                snippet = it.snippet,
                savedAt = it.savedAt,
                note = it.note,
                scrollPercent = it.scrollPercent,
                legacyId = it.legacyId,
                legacyHash = it.legacyHash
            )
        }
        val dao = MasterDatabase.getInstance(context).masterDao()
        val selections = dao.getAllLibrarySelections().map {
            LibrarySelectionBackup(
                bookId = it.bookId,
                chapterId = it.chapterId,
                paraSeq = it.paraSeq,
                selStart = it.selStart,
                selEnd = it.selEnd,
                selectedText = it.selectedText,
                kind = it.kind,
                createdAt = it.createdAt
            )
        }
        val settings = settingsRepo.settingsFlow.first().let {
            ReaderSettingsBackup(
                fontSize = it.fontSize,
                fontFamily = it.fontFamily,
                banglaFont = it.banglaFont,
                devanagariFont = it.devanagariFont,
                theme = it.theme,
                accentTheme = it.accentTheme,
                lineHeight = it.lineHeight,
                pageMargin = it.pageMargin,
                justifyText = it.justifyText,
                keepAwake = it.keepAwake,
                language = it.language,
                script = it.script,
                transliteration = it.transliteration
            )
        }
        BackupPayload(
            createdAt = System.currentTimeMillis(),
            accountSubjectId = accountSubjectId,
            appVersionName = BuildConfig.VERSION_NAME,
            continuePos = continuePos,
            bookmarks = bookmarks,
            librarySelections = selections,
            readerSettings = settings
        )
    }

    suspend fun uploadBackup(accountSubjectId: String, accessToken: String): OpResult =
        withContext(Dispatchers.IO) {
            val lastAcct = sessionStore.getLastBackupAccountId()
            if (!lastAcct.isNullOrBlank() && lastAcct != accountSubjectId) {
                return@withContext OpResult.AccountMismatch(
                    "Active Google account does not match previous backup account"
                )
            }
            sessionStore.setSyncState(SyncState.SYNCING)
            val payload = collectLocalPayload(accountSubjectId)
            val json = BackupSerializer.toJson(payload, includeHash = true)
            when (val res = driveClient.uploadBackupSafely(accessToken, json)) {
                is DriveAppDataClient.DriveOpResult.Ok -> {
                    sessionStore.setLastBackupAccountId(accountSubjectId)
                    sessionStore.setDriveAuthState(DriveAuthState.GRANTED)
                    sessionStore.markSynced()
                    OpResult.Success
                }
                is DriveAppDataClient.DriveOpResult.AuthError -> {
                    sessionStore.setDriveAuthState(DriveAuthState.EXPIRED)
                    sessionStore.setSyncState(SyncState.NEEDS_ATTENTION)
                    OpResult.AuthRequired(res.message)
                }
                is DriveAppDataClient.DriveOpResult.QuotaExceeded -> {
                    sessionStore.setSyncState(SyncState.NEEDS_ATTENTION)
                    OpResult.QuotaError(res.message)
                }
                else -> {
                    sessionStore.setSyncState(SyncState.NEEDS_ATTENTION)
                    OpResult.Failed((res as? DriveAppDataClient.DriveOpResult.Error)?.message ?: "Upload failed")
                }
            }
        }

    suspend fun restoreBackup(
        accountSubjectId: String,
        accessToken: String,
        decision: RestoreDecision
    ): OpResult = withContext(Dispatchers.IO) {
        if (decision is RestoreDecision.KeepLocal) return@withContext OpResult.Success
        val found = driveClient.findBackupFile(accessToken)
        if (found is DriveAppDataClient.DriveOpResult.NotFound) {
            return@withContext OpResult.BackupMissing("No cloud backup found")
        }
        if (found is DriveAppDataClient.DriveOpResult.AuthError) {
            sessionStore.setDriveAuthState(DriveAuthState.EXPIRED)
            return@withContext OpResult.AuthRequired(found.message)
        }
        if (found !is DriveAppDataClient.DriveOpResult.Ok || found.fileId == null) {
            return@withContext OpResult.Failed((found as? DriveAppDataClient.DriveOpResult.Error)?.message ?: "Lookup failed")
        }

        val downloaded = driveClient.downloadFile(accessToken, found.fileId)
        if (downloaded is DriveAppDataClient.DriveOpResult.AuthError) {
            return@withContext OpResult.AuthRequired(downloaded.message)
        }
        if (downloaded !is DriveAppDataClient.DriveOpResult.Ok || downloaded.content == null) {
            return@withContext OpResult.Failed("Failed to download backup")
        }

        val validation = BackupSerializer.fromJson(downloaded.content)
        if (validation !is BackupValidationResult.Valid) {
            return@withContext OpResult.ValidationFailed(
                (validation as BackupValidationResult.Invalid).reason
            )
        }
        val payload = validation.payload
        if (payload.accountSubjectId != accountSubjectId) {
            return@withContext OpResult.AccountMismatch("Backup belongs to another Google account")
        }

        applyRestoredPayload(payload, decision)
        sessionStore.setLastBackupAccountId(accountSubjectId)
        sessionStore.markSynced()
        OpResult.Success
    }

    private suspend fun applyRestoredPayload(payload: BackupPayload, decision: RestoreDecision) {
        payload.continuePos?.let { cp ->
            userPrefs.saveContinue(
                UserPrefs.ContinuePos(
                    kind = cp.kind,
                    corpusId = cp.corpusId,
                    itemId = cp.itemId,
                    label = cp.label,
                    scrollPercent = cp.scrollPercent,
                    legacyHash = cp.legacyHash
                )
            )
        }

        val restoredBookmarks = payload.bookmarks.map {
            UserPrefs.Bookmark(
                kind = it.kind,
                corpusId = it.corpusId,
                itemId = it.itemId,
                label = it.label,
                snippet = it.snippet,
                savedAt = it.savedAt,
                note = it.note,
                scrollPercent = it.scrollPercent,
                legacyId = it.legacyId,
                legacyHash = it.legacyHash
            )
        }
        if (decision is RestoreDecision.MergeByTimestamp) {
            userPrefs.addMigratedBookmarks(restoredBookmarks)
        } else {
            restoredBookmarks.forEach { userPrefs.addBookmark(it) }
        }

        val dao = MasterDatabase.getInstance(context).masterDao()
        payload.librarySelections.forEach { s ->
            dao.insertSelection(
                LibraryBookSelectionEntity(
                    bookId = s.bookId,
                    chapterId = s.chapterId,
                    paraSeq = s.paraSeq,
                    selStart = s.selStart,
                    selEnd = s.selEnd,
                    selectedText = s.selectedText,
                    kind = s.kind,
                    createdAt = s.createdAt
                )
            )
        }

        payload.readerSettings?.let { rs ->
            settingsRepo.applyMigrated(
                ReaderSettings(
                    fontSize = rs.fontSize,
                    fontFamily = rs.fontFamily,
                    banglaFont = rs.banglaFont,
                    devanagariFont = rs.devanagariFont,
                    theme = rs.theme,
                    accentTheme = rs.accentTheme,
                    lineHeight = rs.lineHeight,
                    pageMargin = rs.pageMargin,
                    justifyText = rs.justifyText,
                    keepAwake = rs.keepAwake,
                    language = rs.language,
                    script = rs.script,
                    transliteration = rs.transliteration
                )
            )
        }
    }
}
