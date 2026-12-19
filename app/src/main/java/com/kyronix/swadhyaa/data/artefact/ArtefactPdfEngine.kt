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
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.util.zip.ZipInputStream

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
}
