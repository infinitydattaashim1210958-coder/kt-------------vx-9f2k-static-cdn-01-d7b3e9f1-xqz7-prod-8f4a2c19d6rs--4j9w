package com.kyronix.swadhyaa.data.artefact

import android.content.Context
import android.graphics.Color
import android.graphics.RectF
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.font.PDType0Font
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.text.TextPosition
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs

/**
 * Clean-Room Apache-2.0 In-Place WYSIWYG Paragraph Editor Engine (zero AGPL MuPDF).
 *
 * Uses PDFBox-Android's `PDFTextStripper` + `TextPosition` coordinates to cluster glyphs
 * into editable lines and paragraph `TextBlock`s, then applies edits via matching-background
 * redaction rect + Unicode `PDType0Font` (Bengali / Devanagari / Latin) reflowed redraw.
 */
object DockyardPdfTextEditorEngine {

    /**
     * Paragraph coordinates in **top-down PDF point space** (origin = top-left of page),
     * matching Android PdfRenderer / ImageView normalized coordinates `[0..1]` effortlessly.
     */
    data class TextBlock(
        val id: Int,
        val pageIndex: Int,
        val pageWidthPt: Float,
        val pageHeightPt: Float,
        val rectTopDown: RectF,
        val fontSizePt: Float,
        val text: String,
        val lineCount: Int
    ) {
        val normLeft: Float get() = (rectTopDown.left / pageWidthPt).coerceIn(0f, 1f)
        val normTop: Float get() = (rectTopDown.top / pageHeightPt).coerceIn(0f, 1f)
        val normRight: Float get() = (rectTopDown.right / pageWidthPt).coerceIn(0f, 1f)
        val normBottom: Float get() = (rectTopDown.bottom / pageHeightPt).coerceIn(0f, 1f)
    }

    data class ParagraphEdit(
        val block: TextBlock,
        val newText: String,
        val bgColor: Int = Color.WHITE,
        val textColor: Int = Color.rgb(24, 24, 27)
    )

    private data class GlyphPos(
        val ch: String,
        val x: Float,
        val y: Float,
        val w: Float,
        val h: Float,
        val fontSize: Float
    )

    private data class TextLine(
        val glyphs: MutableList<GlyphPos>,
        var minX: Float,
        var maxX: Float,
        var baselineY: Float,
        var maxH: Float,
        var avgFontSize: Float
    ) {
        fun buildText(): String {
            val sorted = glyphs.sortedBy { it.x }
            val sb = StringBuilder()
            var prevEnd = -1f
            for (g in sorted) {
                if (prevEnd >= 0f && g.x - prevEnd > g.fontSize * 0.22f) {
                    if (sb.isNotEmpty() && sb.last() != ' ') sb.append(' ')
                }
                sb.append(g.ch)
                prevEnd = maxOf(prevEnd, g.x + g.w)
            }
            return sb.toString().replace(Regex("\\s+"), " ").trim()
        }
    }

    /** Stage 1: Extract structured paragraph bounding boxes for a given 0-based page index. */
    suspend fun extractTextBlocks(
        context: Context,
        sourcePdf: File,
        pageIndexZeroBased: Int
    ): Result<List<TextBlock>> = withContext(Dispatchers.IO) {
        runCatching {
            DockyardVectorEngine.ensureInit(context)
            PDDocument.load(sourcePdf).use { doc ->
                require(pageIndexZeroBased in 0 until doc.numberOfPages) { "Invalid page index" }
                val page = doc.getPage(pageIndexZeroBased)
                val pageW = page.mediaBox.width.coerceAtLeast(1f)
                val pageH = page.mediaBox.height.coerceAtLeast(1f)

                val glyphs = mutableListOf<GlyphPos>()
                val stripper = object : PDFTextStripper() {
                    override fun processTextPosition(text: TextPosition) {
                        val u = text.unicode ?: return
                        if (u.isEmpty()) return
                        val x = text.xDirAdj
                        val y = text.yDirAdj
                        val w = text.widthDirAdj.coerceAtLeast(0.5f)
                        val h = text.heightDir.coerceAtLeast(text.fontSizeInPt.coerceAtLeast(6f))
                        val fs = text.fontSizeInPt.coerceAtLeast(6f)
                        glyphs += GlyphPos(u, x, y, w, h, fs)
                    }
                }.apply {
                    sortByPosition = true
                    startPage = pageIndexZeroBased + 1
                    endPage = pageIndexZeroBased + 1
                }
                stripper.getText(doc)
                if (glyphs.isEmpty()) return@runCatching emptyList()

                // Group glyphs into lines by baseline Y proximity
                val lines = mutableListOf<TextLine>()
                val byY = glyphs.sortedWith(compareBy({ it.y }, { it.x }))
                for (g in byY) {
                    val match = lines.firstOrNull { abs(it.baselineY - g.y) <= maxOf(it.avgFontSize, g.fontSize) * 0.45f }
                    if (match != null) {
                        match.glyphs += g
                        match.minX = minOf(match.minX, g.x)
                        match.maxX = maxOf(match.maxX, g.x + g.w)
                        match.maxH = maxOf(match.maxH, g.h)
                        match.avgFontSize = (match.avgFontSize * (match.glyphs.size - 1) + g.fontSize) / match.glyphs.size
                    } else {
                        lines += TextLine(
                            glyphs = mutableListOf(g),
                            minX = g.x,
                            maxX = g.x + g.w,
                            baselineY = g.y,
                            maxH = g.h,
                            avgFontSize = g.fontSize
                        )
                    }
                }

                // Merge nearby lines with similar horizontal footprint into paragraph blocks
                val sortedLines = lines.sortedBy { it.baselineY }
                val blocks = mutableListOf<MutableList<TextLine>>()
                for (line in sortedLines) {
                    val txt = line.buildText()
                    if (txt.isBlank()) continue
                    val prev = blocks.lastOrNull()
                    val lastLine = prev?.lastOrNull()
                    val gapY = if (lastLine != null) line.baselineY - lastLine.baselineY else Float.MAX_VALUE
                    val sameFont = lastLine != null && abs(lastLine.avgFontSize - line.avgFontSize) <= 2.5f
                    val horizontalOverlap = lastLine != null &&
                        line.minX < lastLine.maxX + 24f && lastLine.minX < line.maxX + 24f

                    if (prev != null && lastLine != null && sameFont && horizontalOverlap &&
                        gapY in 0f..(lastLine.avgFontSize * 1.9f)
                    ) {
                        prev += line
                    } else {
                        blocks += mutableListOf(line)
                    }
                }

                blocks.mapIndexedNotNull { idx, bl ->
                    val text = bl.joinToString("\n") { it.buildText() }.trim()
                    if (text.isEmpty()) return@mapIndexedNotNull null
                    val minX = bl.minOf { it.minX }.coerceAtLeast(0f)
                    val maxX = bl.maxOf { it.maxX }.coerceAtMost(pageW)
                    val first = bl.first()
                    val last = bl.last()
                    val topY = (first.baselineY - first.maxH).coerceAtLeast(0f)
                    val botY = (last.baselineY + last.avgFontSize * 0.28f).coerceAtMost(pageH)
                    val avgFs = bl.map { it.avgFontSize }.average().toFloat().coerceIn(7f, 48f)
                    TextBlock(
                        id = idx + 1,
                        pageIndex = pageIndexZeroBased,
                        pageWidthPt = pageW,
                        pageHeightPt = pageH,
                        rectTopDown = RectF(minX, topY, maxX.coerceAtLeast(minX + 16f), botY.coerceAtLeast(topY + 10f)),
                        fontSizePt = avgFs,
                        text = text,
                        lineCount = bl.size
                    )
                }
            }
        }
    }

    private fun pickUnicodeFont(context: Context, doc: PDDocument, text: String): Pair<com.tom_roush.pdfbox.pdmodel.font.PDFont, Boolean> {
        val hasBengali = text.any { it in '\u0980'..'\u09FF' }
        val hasDeva = text.any { it in '\u0900'..'\u097F' }
        val hasNonAscii = text.any { it.code > 127 }
        if (!hasNonAscii) return PDType1Font.HELVETICA to false

        val assetFont = when {
            hasBengali -> "fonts/hind_siliguri_regular.ttf"
            hasDeva -> "fonts/noto_serif_devanagari.ttf"
            else -> "fonts/hind_siliguri_regular.ttf"
        }
        return runCatching {
            context.assets.open(assetFont).use { input ->
                PDType0Font.load(doc, input, true) to true
            }
        }.getOrElse { PDType1Font.HELVETICA to false }
    }

    private fun wrapTextToWidth(
        text: String,
        font: com.tom_roush.pdfbox.pdmodel.font.PDFont,
        fontSize: Float,
        maxWidthPt: Float
    ): List<String> {
        val out = mutableListOf<String>()
        for (rawPara in text.replace("\r", "").split('\n')) {
            val words = rawPara.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
            if (words.isEmpty()) {
                out += ""
                continue
            }
            var current = words.first()
            for (word in words.drop(1)) {
                val candidate = "$current $word"
                val w = runCatching { font.getStringWidth(candidate) / 1000f * fontSize }
                    .getOrDefault(candidate.length * fontSize * 0.52f)
                if (w <= maxWidthPt) {
                    current = candidate
                } else {
                    out += current
                    current = word
                }
            }
            out += current
        }
        return out
    }

    /** Stage 3: Redact original TextBlock area & reflow updated Unicode text cleanly into the PDF. */
    suspend fun applyParagraphEdits(
        context: Context,
        sourcePdf: File,
        edits: List<ParagraphEdit>,
        outputPdf: File
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            require(edits.isNotEmpty()) { "No paragraph edits to save" }
            DockyardVectorEngine.ensureInit(context)
            PDDocument.load(sourcePdf).use { doc ->
                val byPage = edits.groupBy { it.block.pageIndex }
                var applied = 0
                for ((pageIdx, pageEdits) in byPage) {
                    if (pageIdx !in 0 until doc.numberOfPages) continue
                    val page = doc.getPage(pageIdx)
                    val box = page.mediaBox
                    val pageH = box.height
                    for (edit in pageEdits) {
                        val b = edit.block
                        val r = b.rectTopDown
                        val pad = 2.5f
                        val pdfLeft = (r.left - pad).coerceAtLeast(0f)
                        val pdfBottom = (pageH - r.bottom - pad).coerceAtLeast(0f)
                        val pdfWidth = (r.width() + pad * 2f).coerceAtLeast(16f)
                        val pdfHeight = (r.height() + pad * 2f).coerceAtLeast(12f)

                        val (font, isUnicode) = pickUnicodeFont(context, doc, edit.newText)
                        val drawText = if (isUnicode) edit.newText else DockyardVectorEngine.safeWinAnsi(edit.newText)
                        val fs = b.fontSizePt.coerceIn(7f, 36f)
                        val lineH = fs * 1.25f
                        val wrapped = wrapTextToWidth(drawText, font, fs, pdfWidth - 2f)

                        PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true).use { cs ->
                            // Cover old text cleanly with matching background rect
                            cs.setNonStrokingColor(
                                Color.red(edit.bgColor),
                                Color.green(edit.bgColor),
                                Color.blue(edit.bgColor)
                            )
                            cs.addRect(pdfLeft, pdfBottom, pdfWidth, pdfHeight)
                            cs.fill()

                            // Reflow new text inside the paragraph box
                            cs.setNonStrokingColor(
                                Color.red(edit.textColor),
                                Color.green(edit.textColor),
                                Color.blue(edit.textColor)
                            )
                            var curY = pageH - r.top - fs * 0.9f
                            for (line in wrapped) {
                                if (curY < pdfBottom - 1f) break
                                cs.beginText()
                                cs.setFont(font, fs)
                                cs.newLineAtOffset(r.left, curY)
                                runCatching { cs.showText(line) }
                                cs.endText()
                                curY -= lineH
                            }
                        }
                        applied++
                    }
                }
                outputPdf.parentFile?.mkdirs()
                doc.save(outputPdf)
                applied
            }
        }
    }
}
