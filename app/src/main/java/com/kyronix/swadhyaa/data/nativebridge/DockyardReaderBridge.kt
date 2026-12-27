package com.kyronix.swadhyaa.data.nativebridge

import android.graphics.Bitmap
import android.util.Log
import uniffi.dockyard_reader_core.AnnotationRecord
import uniffi.dockyard_reader_core.BackendInfo
import uniffi.dockyard_reader_core.DockyardReaderEngine
import uniffi.dockyard_reader_core.DocumentInfo
import uniffi.dockyard_reader_core.FormFieldRecord
import uniffi.dockyard_reader_core.LiquidDocument
import uniffi.dockyard_reader_core.OutlineNode
import uniffi.dockyard_reader_core.PageInfo
import uniffi.dockyard_reader_core.PageLink
import uniffi.dockyard_reader_core.ReaderCapability
import uniffi.dockyard_reader_core.RenderedBitmap
import uniffi.dockyard_reader_core.SaveDecision
import uniffi.dockyard_reader_core.SaveResult
import uniffi.dockyard_reader_core.SearchHit
import uniffi.dockyard_reader_core.SearchOptions
import uniffi.dockyard_reader_core.SignaturePlacement
import java.nio.ByteBuffer

/**
 * Thin Android bridge over the Rust `dockyard_reader_core` UniFFI library.
 *
 * Architectural contract:
 * - Kotlin performs NO PDF parsing, rendering, text extraction, search,
 *   annotation serialization, form processing, or compression.
 * - There is NO Kotlin/PDFBox fallback if `libdockyard_reader_core.so` or the
 *   underlying native PDFium library is unavailable. Missing native binaries
 *   are surfaced honestly to the user as a build/installation error.
 */
object DockyardReaderBridge {

    private const val TAG = "DockyardReaderBridge"

    @Volatile
    private var loadAttempted = false

    @Volatile
    private var nativeLibLoaded = false

    @Volatile
    private var engineInstance: DockyardReaderEngine? = null

    fun isLibraryLoaded(): Boolean {
        if (!loadAttempted) {
            synchronized(this) {
                if (!loadAttempted) {
                    nativeLibLoaded = try {
                        System.loadLibrary("dockyard_reader_core")
                        uniffi.dockyard_reader_core.readerEngineVersion().isNotBlank()
                    } catch (t: Throwable) {
                        runCatching {
                            Log.e(TAG, "libdockyard_reader_core.so unavailable; no Kotlin PDF fallback is used", t)
                        }
                        false
                    } finally {
                        loadAttempted = true
                    }
                }
            }
        }
        return nativeLibLoaded
    }

    fun requireEngine(): DockyardReaderEngine {
        if (!isLibraryLoaded()) {
            throw IllegalStateException(
                "Dockyard Reader native engine (libdockyard_reader_core.so) is not packaged in this build. " +
                    "Rebuild with ./rust/build_android.sh."
            )
        }
        engineInstance?.let { return it }
        return synchronized(this) {
            engineInstance ?: DockyardReaderEngine(null).also { engineInstance = it }
        }
    }

    fun getBackendInfoOrNull(): BackendInfo? = runCatching { requireEngine().backendInfo() }.getOrNull()

    fun getCapabilitiesOrEmpty(): List<ReaderCapability> =
        runCatching { requireEngine().capabilities() }.getOrDefault(emptyList())

    fun openDocument(path: String, password: String? = null): Result<DocumentInfo> =
        runCatching { requireEngine().openDocumentFromPath(path, password) }

    fun closeDocument(handle: ULong) {
        runCatching { requireEngine().closeDocument(handle) }
    }

    fun cancelPending(handle: ULong) {
        runCatching { requireEngine().cancelPending(handle) }
    }

    fun getPageInfo(handle: ULong, pageIndex: UInt): Result<PageInfo> =
        runCatching { requireEngine().getPageInfo(handle, pageIndex) }

    fun renderPageBitmap(
        handle: ULong,
        pageIndex: UInt,
        targetWidthPx: UInt,
        targetHeightPx: UInt,
        rotationDegrees: Int = 0
    ): Result<Bitmap> = runCatching {
        val rendered = requireEngine().renderPage(
            handle,
            pageIndex,
            targetWidthPx,
            targetHeightPx,
            rotationDegrees
        )
        rgbaToBitmap(rendered)
    }

    fun renderThumbnailBitmap(
        handle: ULong,
        pageIndex: UInt,
        maxEdgePx: UInt,
        rotationDegrees: Int = 0
    ): Result<Bitmap> = runCatching {
        val rendered = requireEngine().renderThumbnail(handle, pageIndex, maxEdgePx, rotationDegrees)
        rgbaToBitmap(rendered)
    }

    fun getOutline(handle: ULong): Result<List<OutlineNode>> =
        runCatching { requireEngine().getOutline(handle) }

    fun getLinks(handle: ULong, pageIndex: UInt): Result<List<PageLink>> =
        runCatching { requireEngine().getLinks(handle, pageIndex) }

    fun extractPageText(handle: ULong, pageIndex: UInt): Result<String> =
        runCatching { requireEngine().extractPageText(handle, pageIndex) }

    fun searchDocument(
        handle: ULong,
        query: String,
        caseSensitive: Boolean = false,
        wholeWord: Boolean = false,
        maxHits: UInt = 200u
    ): Result<List<SearchHit>> = runCatching {
        requireEngine().searchDocument(
            handle,
            query,
            SearchOptions(caseSensitive = caseSensitive, wholeWord = wholeWord, maxHits = maxHits)
        )
    }

    fun buildLiquidMode(handle: ULong): Result<LiquidDocument> =
        runCatching { requireEngine().buildLiquidMode(handle) }

    fun getAnnotations(handle: ULong, pageIndex: UInt): Result<List<AnnotationRecord>> =
        runCatching { requireEngine().getExistingAnnotations(handle, pageIndex) }

    fun addAnnotation(handle: ULong, record: AnnotationRecord): Result<AnnotationRecord> =
        runCatching { requireEngine().addAnnotation(handle, record) }

    fun updateAnnotation(handle: ULong, record: AnnotationRecord): Result<AnnotationRecord> =
        runCatching { requireEngine().updateAnnotation(handle, record) }

    fun deleteAnnotation(handle: ULong, annotationId: String): Result<Unit> =
        runCatching { requireEngine().deleteAnnotation(handle, annotationId) }

    fun getFormFields(handle: ULong): Result<List<FormFieldRecord>> =
        runCatching { requireEngine().getFormFields(handle) }

    fun setFormFieldValue(
        handle: ULong,
        fieldName: String,
        value: String,
        checked: Boolean
    ): Result<FormFieldRecord> = runCatching {
        requireEngine().setFormFieldValue(handle, fieldName, value, checked)
    }

    fun placeSignatureAppearance(
        handle: ULong,
        placement: SignaturePlacement,
        pngBytes: ByteArray
    ): Result<Unit> = runCatching {
        requireEngine().placeSignatureAppearance(handle, placement, pngBytes)
    }

    fun decideSaveStrategy(
        handle: ULong,
        sourceWritable: Boolean,
        providerSupportsInPlaceWrite: Boolean,
        userConfirmedOverwrite: Boolean
    ): Result<SaveDecision> = runCatching {
        requireEngine().decideSaveStrategy(
            handle,
            sourceWritable,
            providerSupportsInPlaceWrite,
            userConfirmedOverwrite
        )
    }

    fun saveDocumentCopy(handle: ULong, destPath: String): Result<SaveResult> =
        runCatching { requireEngine().saveDocumentCopy(handle, destPath) }

    fun parsePageJumpInput(input: String, pageCount: Int): Result<Int> = runCatching {
        if (!isLibraryLoaded()) {
            val parsed = input.trim().toIntOrNull()
                ?: throw IllegalArgumentException("Enter a valid page number")
            if (parsed < 1 || parsed > pageCount) {
                throw IndexOutOfBoundsException("Page must be between 1 and $pageCount")
            }
            return@runCatching parsed - 1
        }
        uniffi.dockyard_reader_core.parsePageJumpInput(input, pageCount.coerceAtLeast(0).toUInt()).toInt()
    }

    fun accessibleAnnotationColors(): List<String> = runCatching {
        uniffi.dockyard_reader_core.accessibleAnnotationColors()
    }.getOrDefault(listOf("#F4D35E", "#7CC6FE", "#8ED081", "#F7A399"))

    fun electronicSignatureDisclaimer(): String = runCatching {
        uniffi.dockyard_reader_core.electronicSignatureDisclaimer()
    }.getOrDefault(
        "A finger-drawn signature is a visual electronic signature appearance only. " +
            "It does NOT provide cryptographic certificate identity validation or PAdES digital signing."
    )

    fun validatePdfHeaderBytes(prefix: ByteArray): Boolean {
        if (isLibraryLoaded()) {
            return runCatching {
                uniffi.dockyard_reader_core.validatePdfPrefix(prefix)
                true
            }.getOrDefault(false)
        }
        // Minimal pure byte-prefix check solely for rejecting non-PDF intents before engine launch.
        val limit = prefix.size.coerceAtMost(1024)
        val header = "%PDF-".toByteArray(Charsets.US_ASCII)
        outer@ for (i in 0..(limit - header.size)) {
            for (j in header.indices) {
                if (prefix[i + j] != header[j]) continue@outer
            }
            return true
        }
        return false
    }

    private fun rgbaToBitmap(rendered: RenderedBitmap): Bitmap {
        val w = rendered.widthPx.toInt().coerceAtLeast(1)
        val h = rendered.heightPx.toInt().coerceAtLeast(1)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        bmp.copyPixelsFromBuffer(ByteBuffer.wrap(rendered.rgbaBytes))
        return bmp
    }
}
