package com.kyronix.swadhyaa.data.artefact

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.devanagari.DevanagariTextRecognizerOptions
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Bundled Offline On-Device OCR Engine using Google ML Kit (Apache-2.0 models bundled in APK).
 *
 * Supported offline scripts:
 * - Latin / English (TextRecognizerOptions.DEFAULT_OPTIONS)
 * - Devanagari / Sanskrit / Hindi (DevanagariTextRecognizerOptions)
 *
 * Note: Google ML Kit does not publish a bundled Bengali script OCR artifact; Bengali OCR
 * requires Tesseract4Android + ben.traineddata (or the Web Dockyard Tesseract WASM engine).
 */
object DockyardOcrEngine {

    enum class OcrScript(val label: String) {
        LATIN("English / Latin"),
        DEVANAGARI("संस्कृत / हिन्दी (Devanagari)")
    }

    private suspend fun recognizeBitmap(bitmap: Bitmap, script: OcrScript): String {
        val recognizer = when (script) {
            OcrScript.LATIN -> TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
            OcrScript.DEVANAGARI -> TextRecognition.getClient(DevanagariTextRecognizerOptions.Builder().build())
        }
        val image = InputImage.fromBitmap(bitmap, 0)
        return try {
            suspendCancellableCoroutine { cont ->
                recognizer.process(image)
                    .addOnSuccessListener { result ->
                        if (cont.isActive) cont.resume(result.text.orEmpty())
                    }
                    .addOnFailureListener { err ->
                        if (cont.isActive) cont.resumeWithException(err)
                    }
            }
        } finally {
            runCatching { recognizer.close() }
        }
    }

    suspend fun recognizeImageFile(file: File, script: OcrScript): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val bmp = BitmapFactory.decodeFile(file.absolutePath) ?: error("ছবি পড়া যায়নি")
                try {
                    recognizeBitmap(bmp, script)
                } finally {
                    bmp.recycle()
                }
            }
        }

    suspend fun recognizePdfPages(
        pdfFile: File,
        script: OcrScript,
        maxPages: Int = 20
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val total = ArtefactPdfEngine.getPageCount(pdfFile)
            require(total > 0) { "PDF পড়া যায়নি" }
            val limit = minOf(total, maxPages)
            val sb = StringBuilder()
            for (i in 0 until limit) {
                val bmp = ArtefactPdfEngine.renderPage(pdfFile, i, 1500) ?: continue
                try {
                    val txt = recognizeBitmap(bmp, script).trim()
                    sb.appendLine("=== Page ${i + 1} ===")
                    sb.appendLine(txt.ifBlank { "[No text recognized]" })
                    sb.appendLine()
                } finally {
                    bmp.recycle()
                }
            }
            if (total > limit) {
                sb.appendLine("(Scanned first $limit of $total pages to protect memory.)")
            }
            sb.toString().trim()
        }
    }
}
