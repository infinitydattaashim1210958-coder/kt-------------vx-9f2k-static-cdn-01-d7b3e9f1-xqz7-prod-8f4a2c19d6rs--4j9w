package com.kyronix.swadhyaa.data.artefact

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.util.Xml
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Pure-Android offline document & PDF engine implementing Artefact's core
 * PDF rendering, merge, split, page organize/rotate, image-to-PDF, text/MD-to-PDF,
 * annotation burn-in, signature stamping, and DOCX text extraction — with zero
 * extra third-party Maven dependencies and full minSdk 24 compatibility.
 */
object ArtefactPdfEngine {

    data class SignatureStamp(
        val pngFile: File,
        val pageIndex: Int,
        val xRatio: Float = 0.60f,
        val yRatio: Float = 0.78f,
        val widthRatio: Float = 0.30f
    )

    fun getPageCount(file: File): Int {
        if (!file.exists() || file.length() == 0L) return 0
        return runCatching {
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer -> renderer.pageCount }
            }
        }.getOrDefault(0)
    }

    suspend fun renderPage(
        file: File,
        pageIndex: Int,
        targetWidthPx: Int
    ): Bitmap? = withContext(Dispatchers.IO) {
        if (!file.exists()) return@withContext null
        runCatching {
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    if (renderer.pageCount <= 0) return@withContext null
                    val safeIndex = pageIndex.coerceIn(0, renderer.pageCount - 1)
                    renderer.openPage(safeIndex).use { page ->
                        val width = targetWidthPx.coerceIn(240, 2200)
                        val scale = width.toFloat() / page.width.coerceAtLeast(1).toFloat()
                        val height = (page.height * scale).toInt().coerceAtLeast(1)
                        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                        bmp.eraseColor(Color.WHITE)
                        page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        bmp
                    }
                }
            }
        }.getOrNull()
    }

    suspend fun renderThumbnail(
        file: File,
        pageIndex: Int,
        thumbWidthPx: Int = 220
    ): Bitmap? = renderPage(file, pageIndex, thumbWidthPx)

    /** Pure range parser e.g. "1-3, 5, 8-10" -> sorted 0-based indices. */
    fun parsePageRanges(spec: String, pageCount: Int): List<Int> {
        if (pageCount <= 0) return emptyList()
        val result = linkedSetOf<Int>()
        spec.split(',', ';', ' ').forEach { rawToken ->
            val token = rawToken.trim()
            if (token.isEmpty()) return@forEach
            if (token.contains('-')) {
                val parts = token.split('-', limit = 2)
                val start = parts[0].trim().toIntOrNull()
                val end = parts.getOrNull(1)?.trim()?.toIntOrNull()
                if (start != null && end != null) {
                    val lo = minOf(start, end).coerceIn(1, pageCount)
                    val hi = maxOf(start, end).coerceIn(1, pageCount)
                    for (p in lo..hi) result += (p - 1)
                }
            } else {
                val p = token.toIntOrNull()
                if (p != null && p in 1..pageCount) result += (p - 1)
            }
        }
        return result.toList()
    }

    suspend fun mergePdfs(sources: List<File>, output: File): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            require(sources.size >= 2) { "মার্জ করতে অন্তত ২টি PDF নির্বাচন করুন" }
            val pdfDoc = PdfDocument()
            var written = 0
            try {
                sources.forEach { src ->
                    ParcelFileDescriptor.open(src, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                        PdfRenderer(pfd).use { renderer ->
                            for (i in 0 until renderer.pageCount) {
                                renderer.openPage(i).use { page ->
                                    val w = page.width.coerceAtLeast(1)
                                    val h = page.height.coerceAtLeast(1)
                                    val renderScale = (1400f / w).coerceIn(1f, 2.2f)
                                    val bw = (w * renderScale).toInt().coerceAtLeast(1)
                                    val bh = (h * renderScale).toInt().coerceAtLeast(1)
                                    val bmp = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888)
                                    bmp.eraseColor(Color.WHITE)
                                    page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
                                    val outPage = pdfDoc.startPage(PdfDocument.PageInfo.Builder(w, h, written + 1).create())
                                    outPage.canvas.drawBitmap(bmp, null, Rect(0, 0, w, h), null)
                                    pdfDoc.finishPage(outPage)
                                    bmp.recycle()
                                    written++
                                }
                            }
                        }
                    }
                }
                output.parentFile?.mkdirs()
                output.outputStream().use { pdfDoc.writeTo(it) }
            } finally {
                pdfDoc.close()
            }
            written
        }
    }

    suspend fun splitPdf(source: File, pageIndices: List<Int>, output: File): Result<Int> =
        organizePdf(source, pageIndices.map { ArtefactPageOp(it, 0) }, output)

    suspend fun organizePdf(
        source: File,
        pageOps: List<ArtefactPageOp>,
        output: File
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            require(pageOps.isNotEmpty()) { "অন্তত ১টি পৃষ্ঠা নির্বাচন করুন" }
            val pdfDoc = PdfDocument()
            var written = 0
            try {
                ParcelFileDescriptor.open(source, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                    PdfRenderer(pfd).use { renderer ->
                        pageOps.forEach { op ->
                            if (op.sourceIndex !in 0 until renderer.pageCount) return@forEach
                            renderer.openPage(op.sourceIndex).use { page ->
                                val rot = ((op.rotationDeg % 360) + 360) % 360
                                val swap = rot == 90 || rot == 270
                                val srcW = page.width.coerceAtLeast(1)
                                val srcH = page.height.coerceAtLeast(1)
                                val outW = if (swap) srcH else srcW
                                val outH = if (swap) srcW else srcH

                                val renderScale = (1400f / srcW).coerceIn(1f, 2.2f)
                                val bw = (srcW * renderScale).toInt().coerceAtLeast(1)
                                val bh = (srcH * renderScale).toInt().coerceAtLeast(1)
                                val bmp = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888)
                                bmp.eraseColor(Color.WHITE)
                                page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)

                                val rotated = if (rot != 0) {
                                    val m = Matrix().apply { postRotate(rot.toFloat()) }
                                    Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true).also {
                                        if (it != bmp) bmp.recycle()
                                    }
                                } else {
                                    bmp
                                }

                                val outPage = pdfDoc.startPage(
                                    PdfDocument.PageInfo.Builder(outW, outH, written + 1).create()
                                )
                                outPage.canvas.drawBitmap(rotated, null, Rect(0, 0, outW, outH), null)
                                pdfDoc.finishPage(outPage)
                                rotated.recycle()
                                written++
                            }
                        }
                    }
                }
                output.parentFile?.mkdirs()
                output.outputStream().use { pdfDoc.writeTo(it) }
            } finally {
                pdfDoc.close()
            }
            written
        }
    }

    suspend fun exportAnnotatedPdf(
        source: File,
        output: File,
        strokesByPage: Map<Int, List<ArtefactStroke>>,
        pageNotesByPage: Map<Int, List<ArtefactPageNote>>,
        signatureStamp: SignatureStamp? = null
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val sigBitmap = signatureStamp?.pngFile?.takeIf { it.exists() }?.let {
                BitmapFactory.decodeFile(it.absolutePath)
            }
            val pdfDoc = PdfDocument()
            var written = 0
            try {
                ParcelFileDescriptor.open(source, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                    PdfRenderer(pfd).use { renderer ->
                        for (i in 0 until renderer.pageCount) {
                            renderer.openPage(i).use { page ->
                                val w = page.width.coerceAtLeast(1)
                                val h = page.height.coerceAtLeast(1)
                                val renderScale = (1400f / w).coerceIn(1f, 2.2f)
                                val bw = (w * renderScale).toInt().coerceAtLeast(1)
                                val bh = (h * renderScale).toInt().coerceAtLeast(1)
                                val bmp = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888)
                                bmp.eraseColor(Color.WHITE)
                                page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)

                                val outPage = pdfDoc.startPage(PdfDocument.PageInfo.Builder(w, h, i + 1).create())
                                val canvas = outPage.canvas
                                canvas.drawBitmap(bmp, null, Rect(0, 0, w, h), null)
                                bmp.recycle()

                                // Draw normalized strokes (pen + highlighter)
                                strokesByPage[i].orEmpty().forEach { stroke ->
                                    if (stroke.points.isEmpty()) return@forEach
                                    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                                        style = Paint.Style.STROKE
                                        strokeCap = Paint.Cap.ROUND
                                        strokeJoin = Paint.Join.ROUND
                                        color = if (stroke.isHighlighter) {
                                            Color.argb(95, Color.red(stroke.colorArgb), Color.green(stroke.colorArgb), Color.blue(stroke.colorArgb))
                                        } else {
                                            stroke.colorArgb
                                        }
                                        strokeWidth = stroke.strokeWidth * (w / 400f).coerceAtLeast(1f)
                                    }
                                    val path = Path()
                                    stroke.points.forEachIndexed { idx, pt ->
                                        val px = pt.x * w
                                        val py = pt.y * h
                                        if (idx == 0) path.moveTo(px, py) else path.lineTo(px, py)
                                    }
                                    canvas.drawPath(path, paint)
                                }

                                // Draw page sticky-note callouts at bottom margin
                                val notes = pageNotesByPage[i].orEmpty()
                                if (notes.isNotEmpty()) {
                                    val notePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                                        color = Color.argb(230, 255, 245, 200)
                                        style = Paint.Style.FILL
                                    }
                                    val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                                        color = Color.parseColor("#D4A24C")
                                        style = Paint.Style.STROKE
                                        strokeWidth = 1.5f
                                    }
                                    val txtPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                                        color = Color.parseColor("#2A2218")
                                        textSize = (w * 0.022f).coerceIn(8f, 16f)
                                    }
                                    var y = (h * 0.05f)
                                    notes.forEach { n ->
                                        val label = "Note: ${n.text}"
                                        val boxH = txtPaint.textSize * 2.0f
                                        val rect = RectF(w * 0.04f, y, w * 0.62f, y + boxH)
                                        canvas.drawRoundRect(rect, 6f, 6f, notePaint)
                                        canvas.drawRoundRect(rect, 6f, 6f, borderPaint)
                                        canvas.drawText(label.take(64), rect.left + 8f, rect.centerY() + txtPaint.textSize * 0.35f, txtPaint)
                                        y += boxH + 6f
                                    }
                                }

                                // Draw signature stamp on the requested page
                                if (signatureStamp != null && signatureStamp.pageIndex == i && sigBitmap != null) {
                                    val drawW = w * signatureStamp.widthRatio
                                    val ratio = sigBitmap.height.toFloat() / sigBitmap.width.coerceAtLeast(1)
                                    val drawH = drawW * ratio
                                    val left = (w * signatureStamp.xRatio).coerceIn(0f, (w - drawW).coerceAtLeast(0f))
                                    val top = (h * signatureStamp.yRatio).coerceIn(0f, (h - drawH).coerceAtLeast(0f))
                                    canvas.drawBitmap(sigBitmap, null, RectF(left, top, left + drawW, top + drawH), null)
                                }

                                pdfDoc.finishPage(outPage)
                                written++
                            }
                        }
                    }
                }
                output.parentFile?.mkdirs()
                output.outputStream().use { pdfDoc.writeTo(it) }
            } finally {
                pdfDoc.close()
                sigBitmap?.recycle()
            }
            written
        }
    }

    suspend fun imagesToPdf(
        images: List<File>,
        output: File,
        grayscale: Boolean = false
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            require(images.isNotEmpty()) { "অন্তত ১টি ছবি নির্বাচন করুন" }
            val pdfDoc = PdfDocument()
            val pageW = 595 // A4 pt
            val pageH = 842
            val margin = 24f
            var written = 0
            val paint = Paint(Paint.FILTER_BITMAP_FLAG).apply {
                if (grayscale) {
                    colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) })
                }
            }
            try {
                images.forEachIndexed { idx, imgFile ->
                    val bmp = BitmapFactory.decodeFile(imgFile.absolutePath) ?: return@forEachIndexed
                    val outPage = pdfDoc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, idx + 1).create())
                    val canvas = outPage.canvas
                    canvas.drawColor(Color.WHITE)
                    val availW = pageW - margin * 2
                    val availH = pageH - margin * 2
                    val scale = minOf(availW / bmp.width.coerceAtLeast(1), availH / bmp.height.coerceAtLeast(1))
                    val drawW = bmp.width * scale
                    val drawH = bmp.height * scale
                    val left = (pageW - drawW) / 2f
                    val top = (pageH - drawH) / 2f
                    canvas.drawBitmap(bmp, null, RectF(left, top, left + drawW, top + drawH), paint)
                    pdfDoc.finishPage(outPage)
                    bmp.recycle()
                    written++
                }
                require(written > 0) { "কোনো ছবি পড়া যায়নি" }
                output.parentFile?.mkdirs()
                output.outputStream().use { pdfDoc.writeTo(it) }
            } finally {
                pdfDoc.close()
            }
            written
        }
    }

    suspend fun textToPdf(title: String, body: String, output: File): Result<Int> =
        withContext(Dispatchers.IO) {
            runCatching {
                val pdfDoc = PdfDocument()
                val pageW = 595
                val pageH = 842
                val marginX = 48
                val marginTop = 54
                val marginBottom = 52
                val contentW = pageW - marginX * 2
                val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#181512")
                    textSize = 18f
                    isFakeBoldText = true
                }
                val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#2A2622")
                    textSize = 11.5f
                }
                val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#7A746C")
                    textSize = 9f
                }

                val fullText = if (title.isBlank()) body else "$title\n\n$body"
                val layout = StaticLayout.Builder.obtain(fullText, 0, fullText.length, bodyPaint, contentW)
                    .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                    .setLineSpacing(4f, 1.15f)
                    .setIncludePad(false)
                    .build()

                val pageContentH = pageH - marginTop - marginBottom
                var lineIndex = 0
                var pageNum = 0
                try {
                    if (layout.lineCount == 0) {
                        val page = pdfDoc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, 1).create())
                        page.canvas.drawColor(Color.WHITE)
                        page.canvas.drawText(title.ifBlank { "Document" }, marginX.toFloat(), marginTop.toFloat(), titlePaint)
                        pdfDoc.finishPage(page)
                        pageNum = 1
                    } else {
                        while (lineIndex < layout.lineCount) {
                            pageNum++
                            val page = pdfDoc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNum).create())
                            val canvas = page.canvas
                            canvas.drawColor(Color.WHITE)

                            val startTop = layout.getLineTop(lineIndex)
                            var endLine = lineIndex
                            while (endLine < layout.lineCount &&
                                layout.getLineBottom(endLine) - startTop <= pageContentH
                            ) {
                                endLine++
                            }
                            if (endLine == lineIndex) endLine = lineIndex + 1

                            canvas.save()
                            canvas.translate(marginX.toFloat(), (marginTop - startTop).toFloat())
                            canvas.clipRect(0, startTop, contentW, layout.getLineBottom(endLine - 1))
                            layout.draw(canvas)
                            canvas.restore()

                            canvas.drawText(
                                "Swadhyay · Artefact Library — পৃষ্ঠা $pageNum",
                                marginX.toFloat(),
                                (pageH - 22).toFloat(),
                                footerPaint
                            )
                            pdfDoc.finishPage(page)
                            lineIndex = endLine
                        }
                    }
                    output.parentFile?.mkdirs()
                    output.outputStream().use { pdfDoc.writeTo(it) }
                } finally {
                    pdfDoc.close()
                }
                pageNum
            }
        }

    suspend fun extractDocxText(file: File): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val sb = StringBuilder()
            var foundDocXml = false
            ZipInputStream(file.inputStream().buffered()).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    if (entry.name == "word/document.xml") {
                        foundDocXml = true
                        val parser = Xml.newPullParser()
                        parser.setInput(zip, "UTF-8")
                        var event = parser.eventType
                        while (event != XmlPullParser.END_DOCUMENT) {
                            when (event) {
                                XmlPullParser.START_TAG -> when (parser.name) {
                                    "tab" -> sb.append('\t')
                                    "br" -> sb.append('\n')
                                }
                                XmlPullParser.TEXT -> sb.append(parser.text)
                                XmlPullParser.END_TAG -> when (parser.name) {
                                    "p" -> sb.append("\n\n")
                                    "tr" -> sb.append('\n')
                                }
                            }
                            event = parser.next()
                        }
                        zip.closeEntry()
                        break
                    }
                    zip.closeEntry()
                }
            }
            if (!foundDocXml) file.readText(Charsets.UTF_8) else sb.toString().trim()
        }
    }

    suspend fun readTextFile(file: File, format: ArtefactDocFormat): String = withContext(Dispatchers.IO) {
        when (format) {
            ArtefactDocFormat.DOCX -> extractDocxText(file).getOrElse { "DOCX পড়া যায়নি: ${it.message}" }
            ArtefactDocFormat.HTML -> runCatching {
                android.text.Html.fromHtml(file.readText(Charsets.UTF_8), android.text.Html.FROM_HTML_MODE_LEGACY)
                    .toString()
                    .trim()
            }.getOrElse { "HTML পড়া যায়নি" }
            else -> runCatching { file.readText(Charsets.UTF_8) }.getOrElse { "ফাইল পড়া যায়নি: ${it.message}" }
        }
    }

    fun formatBytes(bytes: Long): String = when {
        bytes < 1024 -> "$bytes B"
        bytes < 1024 * 1024 -> "${bytes / 1024} KB"
        else -> String.format("%.1f MB", bytes / (1024.0 * 1024.0))
    }

    // ── Extended Dockyard Native Android PDF & Archive Engine ──────────────────

    data class PdfInspectionReport(
        val validHeader: Boolean,
        val headerVersion: String,
        val fileSizeBytes: Long,
        val pageCount: Int,
        val firstPageSizePt: String,
        val detectedTokens: List<String>,
        val warnings: List<String>,
        val hasAcroForm: Boolean,
        val hasXfa: Boolean,
        val hasSignatureDict: Boolean,
        val hasEmbeddedFiles: Boolean,
        val isTagged: Boolean,
        val hasLangTag: Boolean,
        val isEncrypted: Boolean
    )

    data class ZipEntryReport(
        val name: String,
        val sizeBytes: Long,
        val isUnsafePath: Boolean
    )

    private fun renderPageBitmap(renderer: PdfRenderer, index: Int, targetMaxWidth: Int = 1200): Triple<Bitmap, Int, Int> {
        renderer.openPage(index).use { page ->
            val w = page.width.coerceAtLeast(1)
            val h = page.height.coerceAtLeast(1)
            val scale = (targetMaxWidth.toFloat() / w).coerceIn(1f, 2.2f)
            val bw = (w * scale).toInt().coerceAtLeast(1)
            val bh = (h * scale).toInt().coerceAtLeast(1)
            val bmp = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888)
            bmp.eraseColor(Color.WHITE)
            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
            return Triple(bmp, w, h)
        }
    }

    suspend fun splitOddEvenPdf(source: File, oddOnly: Boolean, output: File): Result<Int> =
        withContext(Dispatchers.IO) {
            runCatching {
                val count = getPageCount(source)
                val indices = (0 until count).filter { if (oddOnly) it % 2 == 0 else it % 2 == 1 }
                require(indices.isNotEmpty()) { "নির্বাচিত পৃষ্ঠা পাওয়া যায়নি ($count পৃষ্ঠা)" }
                splitPdf(source, indices, output).getOrThrow()
            }
        }

    suspend fun mixAlternatePdfs(pdfA: File, pdfB: File, output: File): Result<Int> =
        withContext(Dispatchers.IO) {
            runCatching {
                val pdfDoc = PdfDocument()
                var written = 0
                try {
                    ParcelFileDescriptor.open(pdfA, ParcelFileDescriptor.MODE_READ_ONLY).use { pfdA ->
                        ParcelFileDescriptor.open(pdfB, ParcelFileDescriptor.MODE_READ_ONLY).use { pfdB ->
                            PdfRenderer(pfdA).use { rA ->
                                PdfRenderer(pfdB).use { rB ->
                                    val maxP = maxOf(rA.pageCount, rB.pageCount)
                                    for (i in 0 until maxP) {
                                        if (i < rA.pageCount) {
                                            val (bmp, w, h) = renderPageBitmap(rA, i)
                                            val pg = pdfDoc.startPage(PdfDocument.PageInfo.Builder(w, h, written + 1).create())
                                            pg.canvas.drawBitmap(bmp, null, Rect(0, 0, w, h), null)
                                            pdfDoc.finishPage(pg)
                                            bmp.recycle()
                                            written++
                                        }
                                        if (i < rB.pageCount) {
                                            val (bmp, w, h) = renderPageBitmap(rB, i)
                                            val pg = pdfDoc.startPage(PdfDocument.PageInfo.Builder(w, h, written + 1).create())
                                            pg.canvas.drawBitmap(bmp, null, Rect(0, 0, w, h), null)
                                            pdfDoc.finishPage(pg)
                                            bmp.recycle()
                                            written++
                                        }
                                    }
                                }
                            }
                        }
                    }
                    output.parentFile?.mkdirs()
                    output.outputStream().use { pdfDoc.writeTo(it) }
                } finally {
                    pdfDoc.close()
                }
                written
            }
        }

    suspend fun insertPdfPages(
        base: File,
        insert: File,
        afterPageOneBased: Int,
        output: File
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val pdfDoc = PdfDocument()
            var written = 0
            try {
                ParcelFileDescriptor.open(base, ParcelFileDescriptor.MODE_READ_ONLY).use { pfdBase ->
                    ParcelFileDescriptor.open(insert, ParcelFileDescriptor.MODE_READ_ONLY).use { pfdIns ->
                        PdfRenderer(pfdBase).use { rBase ->
                            PdfRenderer(pfdIns).use { rIns ->
                                val pos = afterPageOneBased.coerceIn(0, rBase.pageCount)
                                fun appendFrom(r: PdfRenderer, idx: Int) {
                                    val (bmp, w, h) = renderPageBitmap(r, idx)
                                    val pg = pdfDoc.startPage(PdfDocument.PageInfo.Builder(w, h, written + 1).create())
                                    pg.canvas.drawBitmap(bmp, null, Rect(0, 0, w, h), null)
                                    pdfDoc.finishPage(pg)
                                    bmp.recycle()
                                    written++
                                }
                                for (i in 0 until pos) appendFrom(rBase, i)
                                for (j in 0 until rIns.pageCount) appendFrom(rIns, j)
                                for (i in pos until rBase.pageCount) appendFrom(rBase, i)
                            }
                        }
                    }
                }
                output.parentFile?.mkdirs()
                output.outputStream().use { pdfDoc.writeTo(it) }
            } finally {
                pdfDoc.close()
            }
            written
        }
    }

    suspend fun resizeStandardizePdf(
        source: File,
        targetW: Int,
        targetH: Int,
        output: File
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val pdfDoc = PdfDocument()
            var written = 0
            try {
                ParcelFileDescriptor.open(source, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                    PdfRenderer(pfd).use { r ->
                        for (i in 0 until r.pageCount) {
                            val (bmp, w, h) = renderPageBitmap(r, i)
                            val pg = pdfDoc.startPage(PdfDocument.PageInfo.Builder(targetW, targetH, i + 1).create())
                            pg.canvas.drawColor(Color.WHITE)
                            val scale = minOf(targetW.toFloat() / w, targetH.toFloat() / h)
                            val dw = w * scale
                            val dh = h * scale
                            val left = (targetW - dw) / 2f
                            val top = (targetH - dh) / 2f
                            pg.canvas.drawBitmap(bmp, null, RectF(left, top, left + dw, top + dh), null)
                            pdfDoc.finishPage(pg)
                            bmp.recycle()
                            written++
                        }
                    }
                }
                output.parentFile?.mkdirs()
                output.outputStream().use { pdfDoc.writeTo(it) }
            } finally {
                pdfDoc.close()
            }
            written
        }
    }

    suspend fun cropMarginsPdf(
        source: File,
        marginPercent: Float,
        output: File
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val ratio = (marginPercent / 100f).coerceIn(0.02f, 0.30f)
            val pdfDoc = PdfDocument()
            var written = 0
            try {
                ParcelFileDescriptor.open(source, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                    PdfRenderer(pfd).use { r ->
                        for (i in 0 until r.pageCount) {
                            val (bmp, w, h) = renderPageBitmap(r, i)
                            val sx = (bmp.width * ratio).toInt()
                            val sy = (bmp.height * ratio).toInt()
                            val srcRect = Rect(sx, sy, (bmp.width - sx).coerceAtLeast(sx + 10), (bmp.height - sy).coerceAtLeast(sy + 10))
                            val outW = (w * (1f - ratio * 2f)).toInt().coerceAtLeast(100)
                            val outH = (h * (1f - ratio * 2f)).toInt().coerceAtLeast(100)
                            val pg = pdfDoc.startPage(PdfDocument.PageInfo.Builder(outW, outH, i + 1).create())
                            pg.canvas.drawColor(Color.WHITE)
                            pg.canvas.drawBitmap(bmp, srcRect, Rect(0, 0, outW, outH), null)
                            pdfDoc.finishPage(pg)
                            bmp.recycle()
                            written++
                        }
                    }
                }
                output.parentFile?.mkdirs()
                output.outputStream().use { pdfDoc.writeTo(it) }
            } finally {
                pdfDoc.close()
            }
            written
        }
    }

    suspend fun createNUpPdf(source: File, perSheet: Int, output: File): Result<Int> =
        withContext(Dispatchers.IO) {
            runCatching {
                val slots = if (perSheet >= 4) 4 else 2
                val sheetW = 842
                val sheetH = 595
                val cols = 2
                val rows = if (slots == 4) 2 else 1
                val cellW = sheetW / cols.toFloat()
                val cellH = sheetH / rows.toFloat()
                val pad = 12f
                val pdfDoc = PdfDocument()
                var sheetCount = 0
                try {
                    ParcelFileDescriptor.open(source, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                        PdfRenderer(pfd).use { r ->
                            var i = 0
                            while (i < r.pageCount) {
                                sheetCount++
                                val pg = pdfDoc.startPage(PdfDocument.PageInfo.Builder(sheetW, sheetH, sheetCount).create())
                                val canvas = pg.canvas
                                canvas.drawColor(Color.WHITE)
                                for (s in 0 until slots) {
                                    val idx = i + s
                                    if (idx >= r.pageCount) break
                                    val (bmp, w, h) = renderPageBitmap(r, idx, 900)
                                    val cx = (s % cols) * cellW + pad
                                    val cy = (s / cols) * cellH + pad
                                    val aw = cellW - pad * 2
                                    val ah = cellH - pad * 2
                                    val scale = minOf(aw / w, ah / h)
                                    val dw = w * scale
                                    val dh = h * scale
                                    val left = cx + (aw - dw) / 2f
                                    val top = cy + (ah - dh) / 2f
                                    canvas.drawBitmap(bmp, null, RectF(left, top, left + dw, top + dh), null)
                                    bmp.recycle()
                                }
                                pdfDoc.finishPage(pg)
                                i += slots
                            }
                        }
                    }
                    output.parentFile?.mkdirs()
                    output.outputStream().use { pdfDoc.writeTo(it) }
                } finally {
                    pdfDoc.close()
                }
                sheetCount
            }
        }

    /** True saddle-stitch 2-up booklet imposition (padded to multiple of 4). */
    suspend fun createBookletPdf(source: File, output: File): Result<Int> =
        withContext(Dispatchers.IO) {
            runCatching {
                val sheetW = 842
                val sheetH = 595
                val halfW = sheetW / 2f
                val pad = 12f
                val pdfDoc = PdfDocument()
                var sheetSides = 0
                try {
                    ParcelFileDescriptor.open(source, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                        PdfRenderer(pfd).use { r ->
                            val orig = r.pageCount
                            require(orig > 0) { "PDF-এ কোনো পৃষ্ঠা নেই" }
                            val padded = ((orig + 3) / 4) * 4
                            fun drawSlot(canvas: Canvas, pageOneBased: Int, isRight: Boolean) {
                                if (pageOneBased !in 1..orig) return
                                val (bmp, w, h) = renderPageBitmap(r, pageOneBased - 1, 900)
                                val sx = if (isRight) halfW + pad else pad
                                val aw = halfW - pad * 2
                                val ah = sheetH - pad * 2
                                val scale = minOf(aw / w, ah / h)
                                val dw = w * scale
                                val dh = h * scale
                                val left = sx + (aw - dw) / 2f
                                val top = pad + (ah - dh) / 2f
                                canvas.drawBitmap(bmp, null, RectF(left, top, left + dw, top + dh), null)
                                bmp.recycle()
                            }
                            var low = 1
                            var high = padded
                            var front = true
                            while (low < high) {
                                sheetSides++
                                val pg = pdfDoc.startPage(PdfDocument.PageInfo.Builder(sheetW, sheetH, sheetSides).create())
                                pg.canvas.drawColor(Color.WHITE)
                                if (front) {
                                    drawSlot(pg.canvas, high, false)
                                    drawSlot(pg.canvas, low, true)
                                } else {
                                    drawSlot(pg.canvas, low, false)
                                    drawSlot(pg.canvas, high, true)
                                }
                                pdfDoc.finishPage(pg)
                                front = !front
                                low++
                                high--
                            }
                        }
                    }
                    output.parentFile?.mkdirs()
                    output.outputStream().use { pdfDoc.writeTo(it) }
                } finally {
                    pdfDoc.close()
                }
                sheetSides
            }
        }

    suspend fun addTextWatermarkPdf(
        source: File,
        text: String,
        opacityAlpha: Int,
        output: File
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val clean = text.trim().ifBlank { "SWADHYAY" }
            val pdfDoc = PdfDocument()
            var written = 0
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(opacityAlpha.coerceIn(18, 180), 180, 76, 30)
                isFakeBoldText = true
                textAlign = Paint.Align.CENTER
            }
            try {
                ParcelFileDescriptor.open(source, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                    PdfRenderer(pfd).use { r ->
                        for (i in 0 until r.pageCount) {
                            val (bmp, w, h) = renderPageBitmap(r, i)
                            val pg = pdfDoc.startPage(PdfDocument.PageInfo.Builder(w, h, i + 1).create())
                            val c = pg.canvas
                            c.drawBitmap(bmp, null, Rect(0, 0, w, h), null)
                            paint.textSize = (w * 0.085f).coerceIn(18f, 64f)
                            c.save()
                            c.rotate(-35f, w / 2f, h / 2f)
                            c.drawText(clean, w / 2f, h / 2f, paint)
                            c.restore()
                            pdfDoc.finishPage(pg)
                            bmp.recycle()
                            written++
                        }
                    }
                }
                output.parentFile?.mkdirs()
                output.outputStream().use { pdfDoc.writeTo(it) }
            } finally {
                pdfDoc.close()
            }
            written
        }
    }

    suspend fun addPageNumbersPdf(
        source: File,
        prefix: String,
        output: File
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val pdfDoc = PdfDocument()
            var written = 0
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#343028")
                textAlign = Paint.Align.CENTER
            }
            try {
                ParcelFileDescriptor.open(source, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                    PdfRenderer(pfd).use { r ->
                        val total = r.pageCount
                        for (i in 0 until total) {
                            val (bmp, w, h) = renderPageBitmap(r, i)
                            val pg = pdfDoc.startPage(PdfDocument.PageInfo.Builder(w, h, i + 1).create())
                            val c = pg.canvas
                            c.drawBitmap(bmp, null, Rect(0, 0, w, h), null)
                            paint.textSize = (w * 0.02f).coerceIn(8f, 14f)
                            val label = if (prefix.isBlank()) "${i + 1} / $total" else "$prefix ${i + 1} / $total"
                            c.drawText(label, w / 2f, h - 14f, paint)
                            pdfDoc.finishPage(pg)
                            bmp.recycle()
                            written++
                        }
                    }
                }
                output.parentFile?.mkdirs()
                output.outputStream().use { pdfDoc.writeTo(it) }
            } finally {
                pdfDoc.close()
            }
            written
        }
    }

    suspend fun addBatesNumbersPdf(
        source: File,
        prefix: String,
        startNumber: Int,
        digits: Int,
        output: File
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val safeDigits = digits.coerceIn(3, 10)
            val safeStart = startNumber.coerceAtLeast(0)
            val pdfDoc = PdfDocument()
            var written = 0
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#1C1A16")
                isFakeBoldText = true
                textAlign = Paint.Align.RIGHT
                typeface = android.graphics.Typeface.MONOSPACE
            }
            try {
                ParcelFileDescriptor.open(source, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                    PdfRenderer(pfd).use { r ->
                        for (i in 0 until r.pageCount) {
                            val (bmp, w, h) = renderPageBitmap(r, i)
                            val pg = pdfDoc.startPage(PdfDocument.PageInfo.Builder(w, h, i + 1).create())
                            val c = pg.canvas
                            c.drawBitmap(bmp, null, Rect(0, 0, w, h), null)
                            paint.textSize = (w * 0.018f).coerceIn(8f, 13f)
                            val numStr = (safeStart + i).toString().padStart(safeDigits, '0')
                            c.drawText("$prefix$numStr", w - 18f, h - 14f, paint)
                            pdfDoc.finishPage(pg)
                            bmp.recycle()
                            written++
                        }
                    }
                }
                output.parentFile?.mkdirs()
                output.outputStream().use { pdfDoc.writeTo(it) }
            } finally {
                pdfDoc.close()
            }
            written
        }
    }

    suspend fun addBackgroundTintPdf(
        source: File,
        tintColorArgb: Int,
        opacityAlpha: Int,
        output: File
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val pdfDoc = PdfDocument()
            var written = 0
            val overlay = Paint().apply {
                color = Color.argb(opacityAlpha.coerceIn(10, 120), Color.red(tintColorArgb), Color.green(tintColorArgb), Color.blue(tintColorArgb))
            }
            try {
                ParcelFileDescriptor.open(source, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                    PdfRenderer(pfd).use { r ->
                        for (i in 0 until r.pageCount) {
                            val (bmp, w, h) = renderPageBitmap(r, i)
                            val pg = pdfDoc.startPage(PdfDocument.PageInfo.Builder(w, h, i + 1).create())
                            val c = pg.canvas
                            c.drawBitmap(bmp, null, Rect(0, 0, w, h), null)
                            c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), overlay)
                            pdfDoc.finishPage(pg)
                            bmp.recycle()
                            written++
                        }
                    }
                }
                output.parentFile?.mkdirs()
                output.outputStream().use { pdfDoc.writeTo(it) }
            } finally {
                pdfDoc.close()
            }
            written
        }
    }

    suspend fun invertColorsPdf(source: File, output: File): Result<Int> =
        withContext(Dispatchers.IO) {
            runCatching {
                val invertMatrix = ColorMatrix(
                    floatArrayOf(
                        -1f, 0f, 0f, 0f, 255f,
                        0f, -1f, 0f, 0f, 255f,
                        0f, 0f, -1f, 0f, 255f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
                val paint = Paint().apply { colorFilter = ColorMatrixColorFilter(invertMatrix) }
                val pdfDoc = PdfDocument()
                var written = 0
                try {
                    ParcelFileDescriptor.open(source, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                        PdfRenderer(pfd).use { r ->
                            for (i in 0 until r.pageCount) {
                                val (bmp, w, h) = renderPageBitmap(r, i)
                                val pg = pdfDoc.startPage(PdfDocument.PageInfo.Builder(w, h, i + 1).create())
                                pg.canvas.drawBitmap(bmp, null, Rect(0, 0, w, h), paint)
                                pdfDoc.finishPage(pg)
                                bmp.recycle()
                                written++
                            }
                        }
                    }
                    output.parentFile?.mkdirs()
                    output.outputStream().use { pdfDoc.writeTo(it) }
                } finally {
                    pdfDoc.close()
                }
                written
            }
        }

    /** Detects nearly blank white pages and writes a cleaned PDF. Returns Pair(kept, removed). */
    suspend fun removeBlankPagesPdf(source: File, output: File): Result<Pair<Int, Int>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val pdfDoc = PdfDocument()
                var kept = 0
                var removed = 0
                try {
                    ParcelFileDescriptor.open(source, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                        PdfRenderer(pfd).use { r ->
                            for (i in 0 until r.pageCount) {
                                val (thumb, _, _) = renderPageBitmap(r, i, 240)
                                var darkPixels = 0
                                val total = thumb.width * thumb.height
                                val pixels = IntArray(total)
                                thumb.getPixels(pixels, 0, thumb.width, 0, 0, thumb.width, thumb.height)
                                for (px in pixels) {
                                    val lum = (Color.red(px) * 299 + Color.green(px) * 587 + Color.blue(px) * 114) / 1000
                                    if (lum < 245) darkPixels++
                                }
                                thumb.recycle()
                                val inkRatio = darkPixels.toFloat() / total.coerceAtLeast(1)
                                if (inkRatio < 0.004f) {
                                    removed++
                                    continue
                                }
                                val (bmp, w, h) = renderPageBitmap(r, i)
                                val pg = pdfDoc.startPage(PdfDocument.PageInfo.Builder(w, h, kept + 1).create())
                                pg.canvas.drawBitmap(bmp, null, Rect(0, 0, w, h), null)
                                pdfDoc.finishPage(pg)
                                bmp.recycle()
                                kept++
                            }
                        }
                    }
                    require(kept > 0) { "সব পৃষ্ঠাই ফাঁকা মনে হয়েছে — কিছু মুছে ফেলা হয়নি" }
                    output.parentFile?.mkdirs()
                    output.outputStream().use { pdfDoc.writeTo(it) }
                } finally {
                    pdfDoc.close()
                }
                kept to removed
            }
        }

    /** Rebuilds a flattened clean PDF stripping embedded JS, annotations, actions, and metadata. */
    suspend fun sanitizeRebuildPdf(source: File, output: File): Result<Int> =
        withContext(Dispatchers.IO) {
            runCatching {
                val count = getPageCount(source)
                require(count > 0) { "PDF পড়া যায়নি" }
                splitPdf(source, (0 until count).toList(), output).getOrThrow()
            }
        }

    suspend fun exportPdfToImagesZip(
        source: File,
        outputZip: File,
        grayscale: Boolean = false
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val grayPaint = Paint().apply {
                colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) })
            }
            var count = 0
            outputZip.parentFile?.mkdirs()
            ZipOutputStream(outputZip.outputStream().buffered()).use { zos ->
                ParcelFileDescriptor.open(source, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                    PdfRenderer(pfd).use { r ->
                        for (i in 0 until r.pageCount) {
                            val (raw, _, _) = renderPageBitmap(r, i, 1240)
                            val bmp = if (grayscale) {
                                Bitmap.createBitmap(raw.width, raw.height, Bitmap.Config.ARGB_8888).also { g ->
                                    Canvas(g).drawBitmap(raw, 0f, 0f, grayPaint)
                                    raw.recycle()
                                }
                            } else raw
                            val entryName = "page_${(i + 1).toString().padStart(3, '0')}.png"
                            zos.putNextEntry(ZipEntry(entryName))
                            bmp.compress(Bitmap.CompressFormat.PNG, 95, zos)
                            zos.closeEntry()
                            bmp.recycle()
                            count++
                        }
                    }
                }
            }
            count
        }
    }

    suspend fun inspectPdfBasic(file: File): PdfInspectionReport = withContext(Dispatchers.IO) {
        val size = file.length()
        val headBytes = ByteArray(minOf(size, 6 * 1024 * 1024L).toInt().coerceAtLeast(1))
        runCatching {
            file.inputStream().use { it.read(headBytes) }
        }
        val text = String(headBytes, Charsets.ISO_8859_1)
        val validHeader = text.startsWith("%PDF-")
        val version = Regex("""%PDF-(\d+\.\d+)""").find(text.take(24))?.groupValues?.get(1) ?: "unknown"
        val warnings = mutableListOf<String>()
        if (!validHeader) warnings += "Missing %PDF- header signature."

        var pageCount = 0
        var firstSize = "0 × 0 pt"
        runCatching {
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { r ->
                    pageCount = r.pageCount
                    if (pageCount > 0) {
                        r.openPage(0).use { p -> firstSize = "${p.width} × ${p.height} pt" }
                    }
                }
            }
        }.onFailure {
            warnings += "PdfRenderer could not open file (${it.message ?: "encrypted or malformed"})."
        }

        val tokenList = listOf("/JavaScript", "/JS", "/Launch", "/OpenAction", "/AA", "/EmbeddedFile", "/RichMedia", "/URI", "/Encrypt", "/XFA", "/AcroForm", "/Sig", "/ByteRange", "/StructTreeRoot", "/Lang")
        val found = tokenList.filter { tok -> Regex("""${Regex.escape(tok)}\b""").containsMatchIn(text) }

        val hasAcroForm = "/AcroForm" in found
        val hasXfa = "/XFA" in found
        val hasSig = "/Sig" in found || "/ByteRange" in found
        val hasEmbedded = "/EmbeddedFile" in found
        val isTagged = "/StructTreeRoot" in found
        val hasLang = "/Lang" in found
        val isEnc = "/Encrypt" in found

        if (isEnc) warnings += "PDF contains /Encrypt dictionary; AES-256 decrypt requires qpdf/external library."
        if (hasXfa) warnings += "PDF contains /XFA dynamic form data (not editable natively on Android)."
        if (hasSig) warnings += "Signature dictionary found — cryptographic chain verification is NOT performed offline."
        if ("/JavaScript" in found || "/JS" in found) warnings += "High-risk token: Embedded PDF JavaScript detected."
        if (!isTagged) warnings += "Accessibility: Missing /StructTreeRoot reading-order tree."
        if (!hasLang) warnings += "Accessibility: Missing /Lang document language tag."

        PdfInspectionReport(
            validHeader = validHeader,
            headerVersion = version,
            fileSizeBytes = size,
            pageCount = pageCount,
            firstPageSizePt = firstSize,
            detectedTokens = found,
            warnings = warnings,
            hasAcroForm = hasAcroForm,
            hasXfa = hasXfa,
            hasSignatureDict = hasSig,
            hasEmbeddedFiles = hasEmbedded,
            isTagged = isTagged,
            hasLangTag = hasLang,
            isEncrypted = isEnc
        )
    }

    suspend fun exportPdfInfoJson(source: File, title: String, outputJson: File): Result<PdfInspectionReport> =
        withContext(Dispatchers.IO) {
            runCatching {
                val report = inspectPdfBasic(source)
                val obj = JSONObject().apply {
                    put("schema", "swadhyay.android.pdf.inspect.v1")
                    put("title", title)
                    put("validHeader", report.validHeader)
                    put("headerVersion", report.headerVersion)
                    put("fileSizeBytes", report.fileSizeBytes)
                    put("pageCount", report.pageCount)
                    put("firstPageSizePt", report.firstPageSizePt)
                    put("hasAcroForm", report.hasAcroForm)
                    put("hasXfa", report.hasXfa)
                    put("hasSignatureDict", report.hasSignatureDict)
                    put("hasEmbeddedFiles", report.hasEmbeddedFiles)
                    put("isTagged", report.isTagged)
                    put("hasLangTag", report.hasLangTag)
                    put("isEncrypted", report.isEncrypted)
                    put("detectedTokens", JSONArray(report.detectedTokens))
                    put("warnings", JSONArray(report.warnings))
                }
                outputJson.parentFile?.mkdirs()
                outputJson.writeText(obj.toString(2), Charsets.UTF_8)
                report
            }
        }

    fun isSafeZipPath(entryName: String): Boolean {
        val norm = entryName.replace('\\', '/')
        if (norm.startsWith("/") || norm.contains('\u0000')) return false
        if (Regex("^[A-Za-z]:").containsMatchIn(norm)) return false
        return norm.split('/').none { it == ".." }
    }

    suspend fun inspectZipSafe(zipFile: File): Result<List<ZipEntryReport>> = withContext(Dispatchers.IO) {
        runCatching {
            val out = mutableListOf<ZipEntryReport>()
            ZipInputStream(zipFile.inputStream().buffered()).use { zis ->
                while (true) {
                    val e = zis.nextEntry ?: break
                    if (!e.isDirectory) {
                        out += ZipEntryReport(
                            name = e.name,
                            sizeBytes = e.size.coerceAtLeast(0L),
                            isUnsafePath = !isSafeZipPath(e.name)
                        )
                    }
                    zis.closeEntry()
                }
            }
            out
        }
    }

    suspend fun createZipFromFiles(files: List<Pair<String, File>>, outputZip: File): Result<Int> =
        withContext(Dispatchers.IO) {
            runCatching {
                require(files.isNotEmpty()) { "প্যাকেজ করতে অন্তত ১টি ফাইল নির্বাচন করুন" }
                outputZip.parentFile?.mkdirs()
                var count = 0
                val usedNames = mutableSetOf<String>()
                ZipOutputStream(outputZip.outputStream().buffered()).use { zos ->
                    files.forEach { (rawName, file) ->
                        if (!file.exists()) return@forEach
                        var safe = rawName.replace(Regex("[\\\\/:*?\"<>|\\u0000]"), "_").ifBlank { "file_${count + 1}" }
                        while (!usedNames.add(safe)) safe = "${count + 1}_$safe"
                        zos.putNextEntry(ZipEntry(safe))
                        file.inputStream().buffered().use { it.copyTo(zos) }
                        zos.closeEntry()
                        count++
                    }
                }
                count
            }
        }
}
