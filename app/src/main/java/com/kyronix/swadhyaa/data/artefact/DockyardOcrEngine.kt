package com.kyronix.swadhyaa.data.artefact

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.devanagari.DevanagariTextRecognizerOptions
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.googlecode.tesseract.android.TessBaseAPI
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * 100% Offline On-Device Multi-Script OCR Engine (Apache-2.0):
 * - English / Latin: Google ML Kit bundled model
 * - Devanagari / Sanskrit / Hindi: Google ML Kit bundled model
 * - Bengali + English (ben+eng): Tesseract4Android 4.9.0 LSTM using bundled
 *   `assets/tessdata/ben.traineddata` + `eng.traineddata` (tessdata_best),
 *   with 300-DPI-equivalent upscaling & contrast enhancement for sharp যুক্তবর্ণ/মাত্রা.
 */
object DockyardOcrEngine {

    enum class OcrScript(val label: String) {
        LATIN("English / Latin (ML Kit)"),
        DEVANAGARI("संस्कृत / हिन्दी (ML Kit)"),
        BENGALI("বাংলা + English (Tesseract ben+eng)")
    }

    private val copyMutex = Mutex()
    private val BUNDLED_MODELS = listOf("ben.traineddata", "eng.traineddata")

    /**
     * Idempotently copies bundled `assets/tessdata/ben.traineddata` and `eng.traineddata` to `context.filesDir/tessdata/`.
     * Safe to call from `Application.onCreate()` on a background coroutine or before OCR runs.
     */
    suspend fun ensureTessDataCopied(context: Context): Result<File> =
        withContext(Dispatchers.IO) {
            copyMutex.withLock {
                runCatching {
                    val tessDir = File(context.filesDir, "tessdata")
                    if (!tessDir.exists()) tessDir.mkdirs()

                    val assetList = runCatching {
                        context.assets.list("tessdata")?.toSet().orEmpty()
                    }.getOrDefault(emptySet())

                    for (model in BUNDLED_MODELS) {
                        val dest = File(tessDir, model)
                        if (dest.exists() && dest.length() > 100_000L) continue
                        if (model in assetList) {
                            val tmp = File(tessDir, "$model.tmp")
                            context.assets.open("tessdata/$model").use { input ->
                                tmp.outputStream().use { out -> input.copyTo(out) }
                            }
                            if (dest.exists()) dest.delete()
                            tmp.renameTo(dest)
                        }
                    }

                    val ben = File(tessDir, "ben.traineddata")
                    val eng = File(tessDir, "eng.traineddata")
                    require(ben.exists() && ben.length() > 100_000L && eng.exists() && eng.length() > 100_000L) {
                        "Bundled tessdata models (ben/eng) not found in APK assets/tessdata/. Rebuild via GitHub Actions so tessdata_best is packaged."
                    }
                    tessDir
                }
            }
        }

    /** Returns true if offline Bengali + English Tesseract models are ready on disk or in assets. */
    fun isBengaliModelReady(context: Context): Boolean {
        val tessDir = File(context.filesDir, "tessdata")
        val onDisk = File(tessDir, "ben.traineddata").length() > 100_000L &&
            File(tessDir, "eng.traineddata").length() > 100_000L
        if (onDisk) return true
        val assets = runCatching { context.assets.list("tessdata")?.toSet().orEmpty() }.getOrDefault(emptySet())
        return "ben.traineddata" in assets && "eng.traineddata" in assets
    }

    /**
     * Upscales smaller images to ~300 DPI equivalent (capped to avoid OOM) and applies a gentle
     * grayscale + contrast boost so Bengali conjuncts (যুক্তবর্ণ) and top matras (মাত্রা) separate cleanly.
     */
    private fun preprocessForBengaliOcr(src: Bitmap): Bitmap {
        val maxSide = maxOf(src.width, src.height).coerceAtLeast(1)
        val targetMin = 2200f
        val targetMax = 3400f
        val scale = when {
            maxSide < targetMin -> (targetMin / maxSide).coerceAtMost(2.5f)
            maxSide > targetMax -> targetMax / maxSide
            else -> 1.0f
        }
        val outW = (src.width * scale).toInt().coerceAtLeast(1)
        val outH = (src.height * scale).toInt().coerceAtLeast(1)

        val out = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val cm = ColorMatrix().apply { setSaturation(0f) }
        val contrast = 1.28f
        val offset = (-0.5f * contrast + 0.5f) * 255f
        cm.postConcat(
            ColorMatrix(
                floatArrayOf(
                    contrast, 0f, 0f, 0f, offset,
                    0f, contrast, 0f, 0f, offset,
                    0f, 0f, contrast, 0f, offset,
                    0f, 0f, 0f, 1f, 0f
                )
            )
        )
        val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(cm)
        }
        canvas.drawBitmap(src, null, android.graphics.Rect(0, 0, outW, outH), paint)
        return out
    }

    private suspend fun recognizeWithMlKit(bitmap: Bitmap, script: OcrScript): String {
        val recognizer = when (script) {
            OcrScript.LATIN -> TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
            OcrScript.DEVANAGARI -> TextRecognition.getClient(DevanagariTextRecognizerOptions.Builder().build())
            OcrScript.BENGALI -> error("Use Tesseract4Android for Bengali OCR")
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

    private fun recognizeWithTesseract(dataParentPath: String, bitmap: Bitmap, lang: String): String {
        val prepared = preprocessForBengaliOcr(bitmap)
        val tess = TessBaseAPI()
        return try {
            val ok = tess.init(dataParentPath, lang)
            check(ok) { "Tesseract initialization failed for language '$lang'." }
            tess.setPageSegMode(TessBaseAPI.PageSegMode.PSM_AUTO)
            tess.setVariable("preserve_interword_spaces", "1")
            tess.setImage(prepared)
            tess.getUTF8Text().orEmpty().trim()
        } finally {
            runCatching { tess.recycle() }
            if (prepared !== bitmap) prepared.recycle()
        }
    }

    suspend fun recognizeImageFile(
        file: File,
        script: OcrScript,
        context: Context? = null
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val bmp = BitmapFactory.decodeFile(file.absolutePath) ?: error("Could not decode image file")
            try {
                if (script == OcrScript.BENGALI) {
                    val ctx = requireNotNull(context) { "Context is required for offline Bengali Tesseract OCR" }
                    ensureTessDataCopied(ctx).getOrThrow()
                    recognizeWithTesseract(ctx.filesDir.absolutePath, bmp, "ben+eng")
                } else {
                    recognizeWithMlKit(bmp, script)
                }
            } finally {
                bmp.recycle()
            }
        }
    }

    suspend fun recognizePdfPages(
        pdfFile: File,
        script: OcrScript,
        maxPages: Int = 20,
        context: Context? = null
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val total = ArtefactPdfEngine.getPageCount(pdfFile)
            require(total > 0) { "Could not open PDF" }
            val limit = minOf(total, maxPages)

            if (script == OcrScript.BENGALI) {
                val ctx = requireNotNull(context) { "Context is required for offline Bengali Tesseract OCR" }
                ensureTessDataCopied(ctx).getOrThrow()
                val renderWidth = 2200
                val sb = StringBuilder()
                for (i in 0 until limit) {
                    val bmp = ArtefactPdfEngine.renderPage(pdfFile, i, renderWidth) ?: continue
                    try {
                        val txt = recognizeWithTesseract(ctx.filesDir.absolutePath, bmp, "ben+eng")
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
                return@runCatching sb.toString().trim()
            }

            val sb = StringBuilder()
            for (i in 0 until limit) {
                val bmp = ArtefactPdfEngine.renderPage(pdfFile, i, 1500) ?: continue
                try {
                    val txt = recognizeWithMlKit(bmp, script).trim()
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
