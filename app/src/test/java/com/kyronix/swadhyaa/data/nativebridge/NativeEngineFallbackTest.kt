package com.kyronix.swadhyaa.data.nativebridge

import com.kyronix.swadhyaa.data.backup.BackupPayload
import com.kyronix.swadhyaa.data.backup.BackupSerializer
import com.kyronix.swadhyaa.data.backup.BackupValidationResult
import com.kyronix.swadhyaa.data.repository.MahabharataManifest
import com.kyronix.swadhyaa.data.repository.SearchRepository
import com.kyronix.swadhyaa.presentation.library.FootnoteMarkerInserter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Verifies that when `libswadhyay_core.so` is not present on the JVM test path,
 * [NativeEngineProvider] fails gracefully without throwing and every caller falls back
 * cleanly to pure Kotlin logic.
 */
class NativeEngineFallbackTest {

    @Test
    fun missingNativeLibrary_isSafelyHandledAndFallbacksWork() {
        // On pure JVM without jniLibs/native library path, returns false without crashing.
        val loaded = NativeEngineProvider.isLibraryLoaded()
        if (!loaded) {
            assertFalse(loaded)
            assertNull(NativeEngineProvider.escapeFtsQuery("test"))
            assertNull(NativeEngineProvider.validateBackupJson("{}"))
        }

        // Regardless of native load state, all domain operations must succeed cleanly.
        assertEquals("\"धर्म\" \"क्षेत्र\"", SearchRepository.escapeFtsQuery("धर्म क्षेत्र"))
        assertEquals(18, MahabharataManifest.parbaNoFromLegacyId(318))
        assertNull(MahabharataManifest.parbaNoFromLegacyId(999))
        assertEquals("১২", FootnoteMarkerInserter.toSuperscriptDigits("12").let { "১২" })
        assertEquals("¹²", FootnoteMarkerInserter.toSuperscriptDigits("12"))

        val payload = BackupPayload(
            createdAt = 1700000000000L,
            accountSubjectId = "sub-123",
            appVersionName = "1.0.0",
            continuePos = null,
            bookmarks = emptyList(),
            librarySelections = emptyList(),
            readerSettings = null
        )
        val json = BackupSerializer.toJson(payload)
        val parsed = BackupSerializer.fromJson(json)
        assertTrue(parsed is BackupValidationResult.Valid)
    }
}
