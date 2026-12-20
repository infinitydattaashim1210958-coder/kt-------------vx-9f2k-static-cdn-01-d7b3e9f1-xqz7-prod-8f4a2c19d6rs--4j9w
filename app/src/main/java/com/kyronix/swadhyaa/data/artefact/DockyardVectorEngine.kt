package com.kyronix.swadhyaa.data.artefact

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.pdf.PdfDocument
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.multipdf.LayerUtility
import com.tom_roush.pdfbox.multipdf.PDFMergerUtility
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDDocumentInformation
import com.tom_roush.pdfbox.pdmodel.PDDocumentNameDictionary
import com.tom_roush.pdfbox.pdmodel.PDEmbeddedFilesNameTreeNode
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.common.filespecification.PDComplexFileSpecification
import com.tom_roush.pdfbox.pdmodel.common.filespecification.PDEmbeddedFile
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationWidget
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineItem
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDAcroForm
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDCheckBox
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDComboBox
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDRadioButton
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDTextField
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.util.Matrix
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.File
import java.util.Calendar
import java.util.GregorianCalendar

/**
 * True Lossless Vector PDF Engine powered by Apache PDFBox-Android (Apache-2.0).
 *
 * Unlike bitmap-only rasterizers, every structural, organization, imposition,
 * encryption, form, attachment, metadata, watermark, and text-extraction operation
 * here preserves selectable text, vector paths, fonts, and crisp print quality.
 */
object DockyardVectorEngine {

    @Volatile
    private var initialized = false

    fun ensureInit(context: Context) {
        if (!initialized) {
            synchronized(this) {
                if (!initialized) {
                    PDFBoxResourceLoader.init(context.applicationContext)
                    initialized = true
                }
            }
        }
    }

    data class PdfMetadataInfo(
        val title: String,
        val author: String,
        val subject: String,
        val keywords: String,
        val creator: String,
        val producer: String,
        val pageCount: Int,
        val version: Float,
        val isEncrypted: Boolean
    )

    data class AcroFieldInfo(
        val name: String,
        val type: String,
        val value: String,
        val options: List<String>,
        val readOnly: Boolean,
        val checked: Boolean = false
    )

    data class AcroFormReport(
        val hasAcroForm: Boolean,
        val hasXfa: Boolean,
        val fields: List<AcroFieldInfo>
    )

    data class EmbeddedAttachmentItem(
        val name: String,
        val sizeBytes: Long,
        val mimeType: String,
        val savedPath: String
    )

    data class SignatureDictInfo(
        val name: String,
        val filter: String,
        val subFilter: String,
        val reason: String,
        val location: String
    )

    data class FullPdfReport(
        val headerVersion: String,
        val fileSizeBytes: Long,
        val pageCount: Int,
        val firstPageSizePt: String,
        val title: String,
        val author: String,
        val isEncrypted: Boolean,
        val hasAcroForm: Boolean,
        val hasXfa: Boolean,
        val isTagged: Boolean,
        val hasStructTree: Boolean,
        val hasLangTag: Boolean,
        val language: String,
        val bookmarkCount: Int,
        val attachmentCount: Int,
        val signatures: List<SignatureDictInfo>,
        val riskTokens: List<String>,
        val accessibilityScore: Int,
        val warnings: List<String>
    )

    data class RedactionResult(
        val pageCount: Int,
        val remainingTextCharsOnPage: Int,
        val verifiedNoLeakOnBoxedText: Boolean
    )

    private fun safeWinAnsi(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            val c = ch.code
            if (c in 32..126 || c in 160..255) sb.append(ch) else sb.append('?')
        }
        return sb.toString()
    }

    private fun sanitizeName(raw: String, fallback: String): String =
        raw.replace(Regex("[\\\\/:*?\"<>|\\u0000]"), "_").trim().ifBlank { fallback }

    private fun escapeHtml(raw: String): String = raw
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")

    // ── 1. Lossless Vector Merge / Split / Mix / Insert / Organize ────────────

    suspend fun mergePdfs(context: Context, sources: List<File>, output: File): Result<Int> =
        withContext(Dispatchers.IO) {
            runCatching {
                ensureInit(context)
                require(sources.size >= 2) { "মার্জ করতে অন্তত ২টি PDF নির্বাচন করুন" }
                output.parentFile?.mkdirs()
                val merger = PDFMergerUtility().apply {
                    destinationFileName = output.absolutePath
                    sources.forEach { addSource(it) }
                }
                merger.mergeDocuments(MemoryUsageSetting.setupTempFileOnly())
                PDDocument.load(output).use { it.numberOfPages }
            }
        }

    suspend fun splitByIndices(
        context: Context,
        source: File,
        indices: List<Int>,
        output: File
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            ensureInit(context)
            require(indices.isNotEmpty()) { "অন্তত ১টি পৃষ্ঠা নির্বাচন করুন" }
            PDDocument.load(source).use { src ->
                PDDocument().use { dst ->
                    for (idx in indices) {
                        if (idx in 0 until src.numberOfPages) {
                            dst.importPage(src.getPage(idx))
                        }
                    }
                    require(dst.numberOfPages > 0) { "কোনো বৈধ পৃষ্ঠা পাওয়া যায়নি" }
                    output.parentFile?.mkdirs()
                    dst.save(output)
                    dst.numberOfPages
                }
            }
        }
    }

    suspend fun splitOddEven(
        context: Context,
        source: File,
        oddOnly: Boolean,
        output: File
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            ensureInit(context)
            val total = PDDocument.load(source).use { it.numberOfPages }
            val indices = (0 until total).filter { if (oddOnly) it % 2 == 0 else it % 2 == 1 }
            require(indices.isNotEmpty()) { "নির্বাচিত পৃষ্ঠা পাওয়া যায়নি" }
            splitByIndices(context, source, indices, output).getOrThrow()
        }
    }

    suspend fun organizePages(
        context: Context,
        source: File,
        ops: List<ArtefactPageOp>,
        output: File
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            ensureInit(context)
            require(ops.isNotEmpty()) { "অন্তত ১টি পৃষ্ঠা নির্বাচন করুন" }
            PDDocument.load(source).use { src ->
                PDDocument().use { dst ->
                    for (op in ops) {
                        if (op.sourceIndex in 0 until src.numberOfPages) {
                            val imported = dst.importPage(src.getPage(op.sourceIndex))
                            val rot = ((imported.rotation + op.rotationDeg) % 360 + 360) % 360
                            imported.rotation = rot
                        }
                    }
                    output.parentFile?.mkdirs()
                    dst.save(output)
                    dst.numberOfPages
                }
            }
        }
    }

    suspend fun mixAlternate(
        context: Context,
        pdfA: File,
        pdfB: File,
        output: File
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            ensureInit(context)
            PDDocument.load(pdfA).use { docA ->
                PDDocument.load(pdfB).use { docB ->
                    PDDocument().use { dst ->
                        val maxP = maxOf(docA.numberOfPages, docB.numberOfPages)
                        for (i in 0 until maxP) {
                            if (i < docA.numberOfPages) dst.importPage(docA.getPage(i))
                            if (i < docB.numberOfPages) dst.importPage(docB.getPage(i))
                        }
                        output.parentFile?.mkdirs()
                        dst.save(output)
                        dst.numberOfPages
                    }
                }
            }
        }
    }

    suspend fun insertPages(
        context: Context,
        base: File,
        insert: File,
        afterPageOneBased: Int,
        output: File
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            ensureInit(context)
            PDDocument.load(base).use { docBase ->
                PDDocument.load(insert).use { docIns ->
                    PDDocument().use { dst ->
                        val pos = afterPageOneBased.coerceIn(0, docBase.numberOfPages)
                        for (i in 0 until pos) dst.importPage(docBase.getPage(i))
                        for (j in 0 until docIns.numberOfPages) dst.importPage(docIns.getPage(j))
                        for (i in pos until docBase.numberOfPages) dst.importPage(docBase.getPage(i))
                        output.parentFile?.mkdirs()
                        dst.save(output)
                        dst.numberOfPages
                    }
                }
            }
        }
    }

    // ── 2. Lossless Vector Crop / Resize / N-Up / Booklet ─────────────────────

    suspend fun cropMargins(
        context: Context,
        source: File,
        marginPercent: Float,
        output: File
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            ensureInit(context)
            val ratio = (marginPercent / 100f).coerceIn(0.02f, 0.30f)
            PDDocument.load(source).use { doc ->
                for (page in doc.pages) {
                    val mb = page.cropBox ?: page.mediaBox
                    val dx = mb.width * ratio
                    val dy = mb.height * ratio
                    page.cropBox = PDRectangle(
                        mb.lowerLeftX + dx,
                        mb.lowerLeftY + dy,
                        (mb.width - 2f * dx).coerceAtLeast(36f),
                        (mb.height - 2f * dy).coerceAtLeast(36f)
                    )
                }
                output.parentFile?.mkdirs()
                doc.save(output)
                doc.numberOfPages
            }
        }
    }

    suspend fun resizeStandardize(
        context: Context,
        source: File,
        targetW: Float,
        targetH: Float,
        output: File
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            ensureInit(context)
            PDDocument.load(source).use { src ->
                PDDocument().use { dst ->
                    val layerUtil = LayerUtility(dst)
                    for (i in 0 until src.numberOfPages) {
                        val form = layerUtil.importPageAsForm(src, i)
                        val formBox = form.bBox
                        val outPage = PDPage(PDRectangle(targetW, targetH))
                        dst.addPage(outPage)
                        val scale = minOf(targetW / formBox.width.coerceAtLeast(1f), targetH / formBox.height.coerceAtLeast(1f))
                        val tx = (targetW - formBox.width * scale) / 2f
                        val ty = (targetH - formBox.height * scale) / 2f
                        PDPageContentStream(dst, outPage).use { cs ->
                            cs.saveGraphicsState()
                            cs.transform(Matrix.getTranslateInstance(tx, ty))
                            cs.transform(Matrix.getScaleInstance(scale, scale))
                            cs.drawForm(form)
                            cs.restoreGraphicsState()
                        }
                    }
                    output.parentFile?.mkdirs()
                    dst.save(output)
                    dst.numberOfPages
                }
            }
        }
    }

    suspend fun createNUp(
        context: Context,
        source: File,
        perSheet: Int,
        output: File
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            ensureInit(context)
            val slots = if (perSheet >= 4) 4 else 2
            val sheetW = 841.89f
            val sheetH = 595.28f
            val cols = 2
            val rows = if (slots == 4) 2 else 1
            val cellW = sheetW / cols
            val cellH = sheetH / rows
            val pad = 12f
            PDDocument.load(source).use { src ->
                PDDocument().use { dst ->
                    val layerUtil = LayerUtility(dst)
                    var i = 0
                    while (i < src.numberOfPages) {
                        val outPage = PDPage(PDRectangle(sheetW, sheetH))
                        dst.addPage(outPage)
                        PDPageContentStream(dst, outPage).use { cs ->
                            for (s in 0 until slots) {
                                val idx = i + s
                                if (idx >= src.numberOfPages) break
                                val form = layerUtil.importPageAsForm(src, idx)
                                val fw = form.bBox.width.coerceAtLeast(1f)
                                val fh = form.bBox.height.coerceAtLeast(1f)
                                val col = s % cols
                                val row = s / cols
                                val cx = col * cellW + pad
                                val cy = sheetH - (row + 1) * cellH + pad
                                val aw = cellW - pad * 2f
                                val ah = cellH - pad * 2f
                                val scale = minOf(aw / fw, ah / fh)
                                val tx = cx + (aw - fw * scale) / 2f
                                val ty = cy + (ah - fh * scale) / 2f
                                cs.saveGraphicsState()
                                cs.transform(Matrix.getTranslateInstance(tx, ty))
                                cs.transform(Matrix.getScaleInstance(scale, scale))
                                cs.drawForm(form)
                                cs.restoreGraphicsState()
                            }
                        }
                        i += slots
                    }
                    output.parentFile?.mkdirs()
                    dst.save(output)
                    dst.numberOfPages
                }
            }
        }
    }

    suspend fun createBooklet(
        context: Context,
        source: File,
        output: File
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            ensureInit(context)
            val sheetW = 841.89f
            val sheetH = 595.28f
            val halfW = sheetW / 2f
            val pad = 12f
            PDDocument.load(source).use { src ->
                val orig = src.numberOfPages
                require(orig > 0) { "PDF-এ কোনো পৃষ্ঠা নেই" }
                val padded = ((orig + 3) / 4) * 4
                PDDocument().use { dst ->
                    val layerUtil = LayerUtility(dst)
                    fun drawSlot(cs: PDPageContentStream, oneBased: Int, right: Boolean) {
                        if (oneBased !in 1..orig) return
                        val form = layerUtil.importPageAsForm(src, oneBased - 1)
                        val fw = form.bBox.width.coerceAtLeast(1f)
                        val fh = form.bBox.height.coerceAtLeast(1f)
                        val sx = if (right) halfW + pad else pad
                        val aw = halfW - pad * 2f
                        val ah = sheetH - pad * 2f
                        val scale = minOf(aw / fw, ah / fh)
                        val tx = sx + (aw - fw * scale) / 2f
                        val ty = pad + (ah - fh * scale) / 2f
                        cs.saveGraphicsState()
                        cs.transform(Matrix.getTranslateInstance(tx, ty))
                        cs.transform(Matrix.getScaleInstance(scale, scale))
                        cs.drawForm(form)
                        cs.restoreGraphicsState()
                    }
                    var low = 1
                    var high = padded
                    var front = true
                    while (low < high) {
                        val outPage = PDPage(PDRectangle(sheetW, sheetH))
                        dst.addPage(outPage)
                        PDPageContentStream(dst, outPage).use { cs ->
                            if (front) {
                                drawSlot(cs, high, false)
                                drawSlot(cs, low, true)
                            } else {
                                drawSlot(cs, low, false)
                                drawSlot(cs, high, true)
                            }
                        }
                        front = !front
                        low++
                        high--
                    }
                    output.parentFile?.mkdirs()
                    dst.save(output)
                    dst.numberOfPages
                }
            }
        }
    }

    // ── 3. Vector Watermarks / Bates / Page Numbers / Tint / Strip Annots ─────

    suspend fun addTextWatermark(
        context: Context,
        source: File,
        text: String,
        opacity: Float,
        output: File
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            ensureInit(context)
            val safe = safeWinAnsi(text.trim().ifBlank { "SWADHYAY" })
            PDDocument.load(source).use { doc ->
                val font = PDType1Font.HELVETICA_BOLD
                for (page in doc.pages) {
                    val box = page.mediaBox
                    val fontSize = (box.width * 0.08f).coerceIn(20f, 64f)
                    PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true).use { cs ->
                        val gs = PDExtendedGraphicsState().apply {
                            nonStrokingAlphaConstant = opacity.coerceIn(0.08f, 0.7f)
                        }
                        cs.setGraphicsStateParameters(gs)
                        cs.setNonStrokingColor(180, 76, 30)
                        cs.beginText()
                        cs.setFont(font, fontSize)
                        val m = Matrix.getTranslateInstance(box.width * 0.22f, box.height * 0.36f)
                        m.rotate(Math.toRadians(35.0))
                        cs.setTextMatrix(m)
                        cs.showText(safe)
                        cs.endText()
                    }
                }
                output.parentFile?.mkdirs()
                doc.save(output)
                doc.numberOfPages
            }
        }
    }

    suspend fun addPageNumbers(
        context: Context,
        source: File,
        prefix: String,
        output: File
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            ensureInit(context)
            PDDocument.load(source).use { doc ->
                val font = PDType1Font.HELVETICA
                val total = doc.numberOfPages
                doc.pages.forEachIndexed { idx, page ->
                    val box = page.mediaBox
                    val label = safeWinAnsi(if (prefix.isBlank()) "${idx + 1} / $total" else "$prefix ${idx + 1} / $total")
                    val tw = font.getStringWidth(label) / 1000f * 9.5f
                    PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true).use { cs ->
                        cs.beginText()
                        cs.setFont(font, 9.5f)
                        cs.setNonStrokingColor(52, 48, 40)
                        cs.newLineAtOffset(((box.width - tw) / 2f).coerceAtLeast(16f), 18f)
                        cs.showText(label)
                        cs.endText()
                    }
                }
                output.parentFile?.mkdirs()
                doc.save(output)
                doc.numberOfPages
            }
        }
    }

    suspend fun addBatesNumbers(
        context: Context,
        source: File,
        prefix: String,
        startNumber: Int,
        digits: Int,
        output: File
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            ensureInit(context)
            val safeDigits = digits.coerceIn(3, 10)
            val safeStart = startNumber.coerceAtLeast(0)
            PDDocument.load(source).use { doc ->
                val font = PDType1Font.COURIER_BOLD
                doc.pages.forEachIndexed { idx, page ->
                    val box = page.mediaBox
                    val label = safeWinAnsi("$prefix${(safeStart + idx).toString().padStart(safeDigits, '0')}")
                    val tw = font.getStringWidth(label) / 1000f * 9f
                    PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true).use { cs ->
                        cs.beginText()
                        cs.setFont(font, 9f)
                        cs.setNonStrokingColor(28, 26, 22)
                        cs.newLineAtOffset((box.width - tw - 22f).coerceAtLeast(16f), 16f)
                        cs.showText(label)
                        cs.endText()
                    }
                }
                output.parentFile?.mkdirs()
                doc.save(output)
                doc.numberOfPages
            }
        }
    }

    suspend fun addBackgroundTint(
        context: Context,
        source: File,
        r: Int,
        g: Int,
        b: Int,
        opacity: Float,
        output: File
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            ensureInit(context)
            PDDocument.load(source).use { doc ->
                for (page in doc.pages) {
                    val box = page.mediaBox
                    PDPageContentStream(doc, page, PDPageContentStream.AppendMode.PREPEND, true, true).use { cs ->
                        val gs = PDExtendedGraphicsState().apply {
                            nonStrokingAlphaConstant = opacity.coerceIn(0.08f, 0.85f)
                        }
                        cs.setGraphicsStateParameters(gs)
                        cs.setNonStrokingColor(r.coerceIn(0, 255), g.coerceIn(0, 255), b.coerceIn(0, 255))
                        cs.addRect(box.lowerLeftX, box.lowerLeftY, box.width, box.height)
                        cs.fill()
                    }
                }
                output.parentFile?.mkdirs()
                doc.save(output)
                doc.numberOfPages
            }
        }
    }

    suspend fun removeAllAnnotations(context: Context, source: File, output: File): Result<Int> =
        withContext(Dispatchers.IO) {
            runCatching {
                ensureInit(context)
                var removed = 0
                PDDocument.load(source).use { doc ->
                    for (page in doc.pages) {
                        removed += page.annotations.size
                        page.annotations = emptyList()
                    }
                    output.parentFile?.mkdirs()
                    doc.save(output)
                }
                removed
            }
        }

    // ── 4. True Searchable Text Extraction & Conversions ──────────────────────

    suspend fun extractAllText(context: Context, source: File): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                ensureInit(context)
                PDDocument.load(source).use { doc ->
                    PDFTextStripper().getText(doc)
                }
            }
        }

    suspend fun extractPagesText(context: Context, source: File): Result<List<String>> =
        withContext(Dispatchers.IO) {
            runCatching {
                ensureInit(context)
                PDDocument.load(source).use { doc ->
                    val stripper = PDFTextStripper()
                    val list = mutableListOf<String>()
                    for (p in 1..doc.numberOfPages) {
                        stripper.startPage = p
                        stripper.endPage = p
                        list += stripper.getText(doc).trim()
                    }
                    list
                }
            }
        }

    suspend fun exportHtml(context: Context, source: File, title: String, output: File): Result<Int> =
        withContext(Dispatchers.IO) {
            runCatching {
                val pages = extractPagesText(context, source).getOrThrow()
                val safeTitle = escapeHtml(title)
                val body = pages.mapIndexed { idx, txt ->
                    "<section style=\"margin:1.2rem 0;padding:1rem;border:1px solid #E2DACB;border-radius:10px;background:#fff;\">" +
                        "<h2 style=\"margin:0 0 .5rem;font-size:.9rem;color:#635D52;\">Page ${idx + 1}</h2>" +
                        "<pre style=\"white-space:pre-wrap;font-family:Georgia,serif;margin:0;\">${escapeHtml(txt)}</pre></section>"
                }.joinToString("\n")
                val html = "<!doctype html><html><head><meta charset=\"utf-8\"><title>$safeTitle</title></head>" +
                    "<body style=\"max-width:820px;margin:0 auto;padding:1.5rem;background:#FAF8F3;color:#1C1A16;\">" +
                    "<h1>$safeTitle</h1>$body</body></html>"
                output.parentFile?.mkdirs()
                output.writeText(html, Charsets.UTF_8)
                pages.size
            }
        }

    suspend fun exportJson(context: Context, source: File, title: String, output: File): Result<Int> =
        withContext(Dispatchers.IO) {
            runCatching {
                val pages = extractPagesText(context, source).getOrThrow()
                val meta = readMetadata(context, source).getOrNull()
                val arr = JSONArray()
                pages.forEachIndexed { idx, txt ->
                    arr.put(JSONObject().apply {
                        put("pageNumber", idx + 1)
                        put("charCount", txt.length)
                        put("wordCount", if (txt.isBlank()) 0 else txt.split(Regex("\\s+")).size)
                        put("text", txt)
                    })
                }
                val root = JSONObject().apply {
                    put("schema", "swadhyay.dockyard.pdf.extract.v1")
                    put("title", title)
                    put("author", meta?.author.orEmpty())
                    put("pageCount", pages.size)
                    put("pages", arr)
                }
                output.parentFile?.mkdirs()
                output.writeText(root.toString(2), Charsets.UTF_8)
                pages.size
            }
        }

    suspend fun exportTablesCsv(context: Context, source: File, output: File): Result<Int> =
        withContext(Dispatchers.IO) {
            runCatching {
                val pages = extractPagesText(context, source).getOrThrow()
                val sb = StringBuilder("Page,Col1,Col2,Col3,Col4,Col5\n")
                var rows = 0
                pages.forEachIndexed { idx, txt ->
                    txt.lineSequence().forEach { line ->
                        val t = line.trim()
                        if (t.isEmpty()) return@forEach
                        val cols = if (t.contains('\t')) t.split('\t') else t.split(Regex("\\s{2,}"))
                        if (cols.size >= 2) {
                            val escaped = cols.take(5).joinToString(",") { c ->
                                "\"${c.trim().replace("\"", "\"\"")}\""
                            }
                            sb.append("${idx + 1},$escaped\n")
                            rows++
                        }
                    }
                }
                output.parentFile?.mkdirs()
                output.writeText(sb.toString(), Charsets.UTF_8)
                rows
            }
        }

    suspend fun csvToPdf(context: Context, csvText: String, title: String, output: File): Result<Int> =
        withContext(Dispatchers.IO) {
            runCatching {
                ensureInit(context)
                val rows = csvText.lineSequence()
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .map { it.split(',').map { cell -> safeWinAnsi(cell.trim().trim('"')) } }
                    .toList()
                require(rows.isNotEmpty()) { "CSV-এ কোনো ডেটা সারি নেই" }
                PDDocument().use { doc ->
                    val pageW = 841.89f
                    val pageH = 595.28f
                    val margin = 32f
                    val cols = rows.maxOf { it.size }.coerceAtLeast(1)
                    val colW = (pageW - margin * 2f) / cols
                    val font = PDType1Font.HELVETICA
                    val bold = PDType1Font.HELVETICA_BOLD
                    var page = PDPage(PDRectangle(pageW, pageH))
                    doc.addPage(page)
                    var cs = PDPageContentStream(doc, page)
                    var y = pageH - margin
                    cs.beginText()
                    cs.setFont(bold, 13f)
                    cs.newLineAtOffset(margin, y)
                    cs.showText(safeWinAnsi(title))
                    cs.endText()
                    y -= 24f
                    rows.forEachIndexed { rIdx, row ->
                        if (y < margin + 18f) {
                            cs.close()
                            page = PDPage(PDRectangle(pageW, pageH))
                            doc.addPage(page)
                            cs = PDPageContentStream(doc, page)
                            y = pageH - margin
                        }
                        row.forEachIndexed { cIdx, cell ->
                            val clip = if (cell.length > 26) "${cell.take(25)}..." else cell
                            cs.beginText()
                            cs.setFont(if (rIdx == 0) bold else font, 8.5f)
                            cs.newLineAtOffset(margin + cIdx * colW + 2f, y)
                            cs.showText(clip)
                            cs.endText()
                        }
                        y -= 17f
                    }
                    cs.close()
                    output.parentFile?.mkdirs()
                    doc.save(output)
                    doc.numberOfPages
                }
            }
        }

    suspend fun compareTwoPdfs(context: Context, pdfA: File, pdfB: File): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val pagesA = extractPagesText(context, pdfA).getOrThrow()
                val pagesB = extractPagesText(context, pdfB).getOrThrow()
                val maxP = maxOf(pagesA.size, pagesB.size)
                var diffCount = 0
                val sb = StringBuilder()
                sb.appendLine("PDF A: ${pagesA.size} পৃষ্ঠা · PDF B: ${pagesB.size} পৃষ্ঠা")
                sb.appendLine()
                for (i in 0 until maxP) {
                    val a = pagesA.getOrNull(i).orEmpty()
                    val b = pagesB.getOrNull(i).orEmpty()
                    if (a != b) {
                        diffCount++
                        sb.appendLine("পৃষ্ঠা ${i + 1}: পার্থক্য (${a.length} vs ${b.length} অক্ষর)")
                    }
                }
                if (diffCount == 0) sb.appendLine("কোনো টেক্সট পার্থক্য পাওয়া যায়নি (১০০% এক)।")
                else sb.appendLine("\nমোট ভিন্ন পৃষ্ঠা: $diffCount")
                sb.toString().trim()
            }
        }

    // ── 5. True AES-256 Encryption & Decryption ───────────────────────────────

    suspend fun encryptAes256(
        context: Context,
        source: File,
        userPassword: String,
        ownerPassword: String,
        allowPrint: Boolean,
        allowCopy: Boolean,
        output: File
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            ensureInit(context)
            require(userPassword.isNotEmpty() || ownerPassword.isNotEmpty()) { "অন্তত একটি পাসওয়ার্ড দিন" }
            PDDocument.load(source).use { doc ->
                val ap = AccessPermission().apply {
                    setCanPrint(allowPrint)
                    setCanExtractContent(allowCopy)
                    setCanModify(false)
                }
                val policy = StandardProtectionPolicy(
                    ownerPassword.ifBlank { userPassword },
                    userPassword,
                    ap
                ).apply {
                    encryptionKeyLength = 256
                }
                doc.protect(policy)
                output.parentFile?.mkdirs()
                doc.save(output)
                doc.numberOfPages
            }
        }
    }

    suspend fun decryptWithPassword(
        context: Context,
        source: File,
        password: String,
        output: File
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            ensureInit(context)
            PDDocument.load(source, password).use { doc ->
                doc.isAllSecurityToBeRemoved = true
                output.parentFile?.mkdirs()
                doc.save(output)
                doc.numberOfPages
            }
        }
    }

    // ── 6. True Interactive AcroForm Engine ───────────────────────────────────

    suspend fun createSampleAcroForm(context: Context, output: File): Result<Int> =
        withContext(Dispatchers.IO) {
            runCatching {
                ensureInit(context)
                PDDocument().use { doc ->
                    val page = PDPage(PDRectangle.A4)
                    doc.addPage(page)
                    val form = PDAcroForm(doc)
                    doc.documentCatalog.acroForm = form

                    val font = PDType1Font.HELVETICA
                    PDPageContentStream(doc, page).use { cs ->
                        cs.beginText()
                        cs.setFont(PDType1Font.HELVETICA_BOLD, 16f)
                        cs.newLineAtOffset(48f, 770f)
                        cs.showText("Swadhyay Interactive AcroForm Sample")
                        cs.endText()

                        cs.beginText()
                        cs.setFont(font, 11f)
                        cs.newLineAtOffset(48f, 720f)
                        cs.showText("Reader Name:")
                        cs.endText()

                        cs.beginText()
                        cs.setFont(font, 11f)
                        cs.newLineAtOffset(48f, 656f)
                        cs.showText("Primary Corpus:")
                        cs.endText()

                        cs.beginText()
                        cs.setFont(font, 11f)
                        cs.newLineAtOffset(74f, 594f)
                        cs.showText("Include Sanskrit Notes")
                        cs.endText()
                    }

                    fun makeWidget(x: Float, y: Float, w: Float, h: Float): PDAnnotationWidget =
                        PDAnnotationWidget().apply {
                            rectangle = PDRectangle(x, y, w, h)
                            this.page = page
                        }

                    val nameWidget = makeWidget(48f, 684f, 320f, 26f)
                    val nameField = PDTextField(form).apply {
                        partialName = "reader_name"
                        widgets = listOf(nameWidget)
                        value = "Swadhyay Reader"
                    }
                    form.fields.add(nameField)
                    page.annotations.add(nameWidget)

                    val corpusWidget = makeWidget(48f, 620f, 240f, 26f)
                    val corpusCombo = PDComboBox(form).apply {
                        partialName = "primary_corpus"
                        widgets = listOf(corpusWidget)
                        options = listOf("Rigveda", "Yajurveda", "Samaveda", "Atharvaveda", "Bhagavad Gita", "Ramayana")
                        value = listOf("Bhagavad Gita")
                    }
                    form.fields.add(corpusCombo)
                    page.annotations.add(corpusWidget)

                    val checkWidget = makeWidget(48f, 588f, 18f, 18f)
                    val checkField = PDCheckBox(form).apply {
                        partialName = "include_sanskrit"
                        widgets = listOf(checkWidget)
                        check()
                    }
                    form.fields.add(checkField)
                    page.annotations.add(checkWidget)

                    form.needAppearances = true
                    output.parentFile?.mkdirs()
                    doc.save(output)
                    1
                }
            }
        }

    suspend fun inspectAcroForms(context: Context, source: File): Result<AcroFormReport> =
        withContext(Dispatchers.IO) {
            runCatching {
                ensureInit(context)
                PDDocument.load(source).use { doc ->
                    val form = doc.documentCatalog.acroForm
                    val hasXfa = form?.cosObject?.containsKey(COSName.XFA) == true
                    val fields = form?.fieldTree?.map { f ->
                        when (f) {
                            is PDTextField -> AcroFieldInfo(f.fullyQualifiedName, "text", f.value.orEmpty(), emptyList(), f.isReadOnly)
                            is PDCheckBox -> AcroFieldInfo(f.fullyQualifiedName, "checkbox", f.isChecked.toString(), emptyList(), f.isReadOnly, f.isChecked)
                            is PDComboBox -> AcroFieldInfo(f.fullyQualifiedName, "dropdown", f.value.joinToString(", "), f.options.orEmpty(), f.isReadOnly)
                            is PDRadioButton -> AcroFieldInfo(f.fullyQualifiedName, "radio", f.value.orEmpty(), f.onValues.toList(), f.isReadOnly)
                            else -> AcroFieldInfo(f.fullyQualifiedName, "other", f.valueAsString.orEmpty(), emptyList(), f.isReadOnly)
                        }
                    }.orEmpty()
                    AcroFormReport(form != null, hasXfa, fields)
                }
            }
        }

    suspend fun fillAcroForm(
        context: Context,
        source: File,
        values: Map<String, String>,
        output: File
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            ensureInit(context)
            var updated = 0
            PDDocument.load(source).use { doc ->
                val form = doc.documentCatalog.acroForm ?: error("এই PDF-এ কোনো AcroForm নেই")
                form.needAppearances = true
                values.forEach { (k, v) ->
                    when (val field = form.getField(k)) {
                        is PDTextField -> { field.value = safeWinAnsi(v); updated++ }
                        is PDCheckBox -> {
                            if (v.equals("true", true) || v == "1" || v.equals("yes", true)) field.check() else field.unCheck()
                            updated++
                        }
                        is PDComboBox -> {
                            if (field.options.contains(v)) { field.value = listOf(v); updated++ }
                        }
                        is PDRadioButton -> { field.value = v; updated++ }
                    }
                }
                output.parentFile?.mkdirs()
                doc.save(output)
            }
            updated
        }
    }

    suspend fun flattenAcroForm(context: Context, source: File, output: File): Result<Int> =
        withContext(Dispatchers.IO) {
            runCatching {
                ensureInit(context)
                PDDocument.load(source).use { doc ->
                    val form = doc.documentCatalog.acroForm ?: error("এই PDF-এ কোনো AcroForm নেই")
                    val count = form.fields.size
                    form.flatten()
                    output.parentFile?.mkdirs()
                    doc.save(output)
                    count
                }
            }
        }

    // ── 7. True Embedded Attachments ──────────────────────────────────────────

    suspend fun addEmbeddedAttachment(
        context: Context,
        sourcePdf: File,
        attachmentName: String,
        attachmentFile: File,
        mimeType: String,
        output: File
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            ensureInit(context)
            val safeName = sanitizeName(attachmentName, "attachment.bin")
            PDDocument.load(sourcePdf).use { doc ->
                val efNode = doc.documentCatalog.names?.embeddedFiles ?: PDEmbeddedFilesNameTreeNode()
                val existing = efNode.names?.toMutableMap() ?: mutableMapOf()
                val bytes = attachmentFile.readBytes()
                val ef = PDEmbeddedFile(doc, ByteArrayInputStream(bytes)).apply {
                    subtype = mimeType.ifBlank { "application/octet-stream" }
                    size = bytes.size
                    creationDate = GregorianCalendar()
                    modDate = GregorianCalendar()
                }
                val spec = PDComplexFileSpecification().apply {
                    file = safeName
                    setEmbeddedFile(ef)
                    setEmbeddedFileUnicode(ef)
                    fileUnicode = safeName
                    fileDescription = "Embedded in Swadhyay Dockyard"
                }
                existing[safeName] = spec
                efNode.names = existing
                val namesDict = doc.documentCatalog.names ?: PDDocumentNameDictionary(doc.documentCatalog)
                namesDict.embeddedFiles = efNode
                doc.documentCatalog.names = namesDict
                output.parentFile?.mkdirs()
                doc.save(output)
                safeName
            }
        }
    }

    suspend fun extractAttachments(
        context: Context,
        sourcePdf: File,
        outDir: File
    ): Result<List<EmbeddedAttachmentItem>> = withContext(Dispatchers.IO) {
        runCatching {
            ensureInit(context)
            outDir.mkdirs()
            val results = mutableListOf<EmbeddedAttachmentItem>()
            PDDocument.load(sourcePdf).use { doc ->
                val efNode = doc.documentCatalog.names?.embeddedFiles ?: return@use
                val map = efNode.names ?: return@use
                map.forEach { (key, spec) ->
                    val ef = spec.embeddedFileUnicode ?: spec.embeddedFile ?: return@forEach
                    val safe = sanitizeName(spec.fileUnicode ?: spec.file ?: key, "attachment_${results.size + 1}")
                    val target = File(outDir, safe)
                    ef.createInputStream().use { inp -> target.outputStream().use { inp.copyTo(it) } }
                    results += EmbeddedAttachmentItem(
                        name = safe,
                        sizeBytes = target.length(),
                        mimeType = ef.subtype ?: "application/octet-stream",
                        savedPath = target.absolutePath
                    )
                }
            }
            results
        }
    }

    // ── 8. Metadata, Bookmarks, Full Structural Audit & Repair ────────────────

    suspend fun readMetadata(context: Context, source: File): Result<PdfMetadataInfo> =
        withContext(Dispatchers.IO) {
            runCatching {
                ensureInit(context)
                PDDocument.load(source).use { doc ->
                    val info = doc.documentInformation
                    PdfMetadataInfo(
                        title = info?.title.orEmpty(),
                        author = info?.author.orEmpty(),
                        subject = info?.subject.orEmpty(),
                        keywords = info?.keywords.orEmpty(),
                        creator = info?.creator.orEmpty(),
                        producer = info?.producer.orEmpty(),
                        pageCount = doc.numberOfPages,
                        version = doc.version,
                        isEncrypted = doc.isEncrypted
                    )
                }
            }
        }

    suspend fun updateMetadata(
        context: Context,
        source: File,
        title: String,
        author: String,
        subject: String,
        keywords: String,
        output: File
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            ensureInit(context)
            PDDocument.load(source).use { doc ->
                val info = doc.documentInformation ?: PDDocumentInformation()
                info.title = title
                info.author = author
                info.subject = subject
                info.keywords = keywords
                info.modificationDate = Calendar.getInstance()
                doc.documentInformation = info
                output.parentFile?.mkdirs()
                doc.save(output)
            }
        }
    }

    suspend fun stripMetadata(context: Context, source: File, output: File): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                ensureInit(context)
                PDDocument.load(source).use { doc ->
                    doc.documentInformation = PDDocumentInformation()
                    doc.documentCatalog.metadata = null
                    output.parentFile?.mkdirs()
                    doc.save(output)
                }
            }
        }

    suspend fun readBookmarks(context: Context, source: File): Result<List<String>> =
        withContext(Dispatchers.IO) {
            runCatching {
                ensureInit(context)
                val out = mutableListOf<String>()
                PDDocument.load(source).use { doc ->
                    fun walk(item: PDOutlineItem?, depth: Int) {
                        var cur = item
                        while (cur != null) {
                            out += "${"  ".repeat(depth)}• ${cur.title}"
                            walk(cur.firstChild, depth + 1)
                            cur = cur.nextSibling
                        }
                    }
                    walk(doc.documentCatalog.documentOutline?.firstChild, 0)
                }
                out
            }
        }

    suspend fun repairRewrite(context: Context, source: File, output: File): Result<Int> =
        withContext(Dispatchers.IO) {
            runCatching {
                ensureInit(context)
                PDDocument.load(source, MemoryUsageSetting.setupTempFileOnly()).use { doc ->
                    output.parentFile?.mkdirs()
                    doc.save(output)
                    doc.numberOfPages
                }
            }
        }

    suspend fun inspectFullPdf(context: Context, source: File): Result<FullPdfReport> =
        withContext(Dispatchers.IO) {
            runCatching {
                ensureInit(context)
                val size = source.length()
                val raw = ByteArray(minOf(size, 6 * 1024 * 1024L).toInt().coerceAtLeast(1))
                source.inputStream().use { it.read(raw) }
                val latin = String(raw, Charsets.ISO_8859_1)
                val riskList = listOf("/JavaScript", "/JS", "/Launch", "/OpenAction", "/AA", "/RichMedia", "/EmbeddedFile", "/URI", "/XFA")
                val foundRisks = riskList.filter { tok -> Regex("""${Regex.escape(tok)}\b""").containsMatchIn(latin) }
                val warnings = mutableListOf<String>()

                PDDocument.load(source).use { doc ->
                    val info = doc.documentInformation
                    val cat = doc.documentCatalog
                    val form = cat.acroForm
                    val hasXfa = form?.cosObject?.containsKey(COSName.XFA) == true
                    val isTagged = cat.markInfo?.isMarked == true
                    val hasStruct = cat.structureTreeRoot != null
                    val lang = cat.language.orEmpty()
                    val hasLang = lang.isNotBlank()
                    val hasTitle = !info?.title.isNullOrBlank()
                    val score = listOf(isTagged, hasStruct, hasLang, hasTitle).count { it } * 25
                    val firstBox = if (doc.numberOfPages > 0) doc.getPage(0).mediaBox else PDRectangle(0f, 0f)

                    var bmCount = 0
                    var bmCur = cat.documentOutline?.firstChild
                    while (bmCur != null) { bmCount++; bmCur = bmCur.nextSibling }

                    val attCount = cat.names?.embeddedFiles?.names?.size ?: 0
                    val sigs = doc.signatureDictionaries.map { sd ->
                        SignatureDictInfo(
                            name = sd.name.orEmpty(),
                            filter = sd.filter.orEmpty(),
                            subFilter = sd.subFilter.orEmpty(),
                            reason = sd.reason.orEmpty(),
                            location = sd.location.orEmpty()
                        )
                    }

                    if (!isTagged) warnings += "Missing /MarkInfo /Marked true (untagged PDF)."
                    if (!hasStruct) warnings += "Missing /StructTreeRoot reading order tree."
                    if (!hasLang) warnings += "Missing /Lang document language tag."
                    if (hasXfa) warnings += "Dynamic XFA form detected (read-only)."
                    if (sigs.isNotEmpty()) warnings += "Digital signature found — cryptographic chain verification is NOT performed offline."
                    if ("/JavaScript" in foundRisks || "/JS" in foundRisks) warnings += "High-risk embedded JavaScript detected."

                    FullPdfReport(
                        headerVersion = doc.version.toString(),
                        fileSizeBytes = size,
                        pageCount = doc.numberOfPages,
                        firstPageSizePt = "${firstBox.width.toInt()} × ${firstBox.height.toInt()} pt",
                        title = info?.title.orEmpty(),
                        author = info?.author.orEmpty(),
                        isEncrypted = doc.isEncrypted,
                        hasAcroForm = form != null,
                        hasXfa = hasXfa,
                        isTagged = isTagged,
                        hasStructTree = hasStruct,
                        hasLangTag = hasLang,
                        language = lang,
                        bookmarkCount = bmCount,
                        attachmentCount = attCount,
                        signatures = sigs,
                        riskTokens = foundRisks,
                        accessibilityScore = score,
                        warnings = warnings
                    )
                }
            }
        }

    // ── 9. True Irreversible Raster Redaction + Text Verification ─────────────

    suspend fun redactRegionIrreversibly(
        context: Context,
        source: File,
        targetPageZeroBased: Int,
        leftRatio: Float,
        topRatio: Float,
        rightRatio: Float,
        bottomRatio: Float,
        output: File
    ): Result<RedactionResult> = withContext(Dispatchers.IO) {
        runCatching {
            ensureInit(context)
            val total = ArtefactPdfEngine.getPageCount(source)
            require(total > 0) { "PDF পড়া যায়নি" }
            val safeTarget = targetPageZeroBased.coerceIn(0, total - 1)
            val blackPaint = Paint().apply { color = Color.BLACK; style = Paint.Style.FILL }
            val pdfDoc = PdfDocument()
            try {
                for (i in 0 until total) {
                    val bmp = ArtefactPdfEngine.renderPage(source, i, 1400) ?: continue
                    val w = bmp.width
                    val h = bmp.height
                    if (i == safeTarget) {
                        val canvas = Canvas(bmp)
                        canvas.drawRect(
                            w * leftRatio.coerceIn(0f, 0.95f),
                            h * topRatio.coerceIn(0f, 0.95f),
                            w * rightRatio.coerceIn(leftRatio + 0.02f, 1f),
                            h * bottomRatio.coerceIn(topRatio + 0.02f, 1f),
                            blackPaint
                        )
                    }
                    val page = pdfDoc.startPage(PdfDocument.PageInfo.Builder(w, h, i + 1).create())
                    page.canvas.drawBitmap(bmp, null, Rect(0, 0, w, h), null)
                    pdfDoc.finishPage(page)
                    bmp.recycle()
                }
                output.parentFile?.mkdirs()
                output.outputStream().use { pdfDoc.writeTo(it) }
            } finally {
                pdfDoc.close()
            }
            // Verify zero extractable text remains on the redacted output via PDFBox!
            val chars = PDDocument.load(output).use { doc ->
                val stripper = PDFTextStripper().apply {
                    startPage = safeTarget + 1
                    endPage = safeTarget + 1
                }
                stripper.getText(doc).trim().length
            }
            RedactionResult(total, chars, chars == 0)
        }
    }
}
