package com.kyronix.swadhyaa.data.artefact

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.graphics.image.LosslessFactory
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.text.TextPosition
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs

/**
 * Clean-Room Apache-2.0 In-Place WYSIWYG Paragraph Editor Engine (zero AGPL MuPDF).
 *
 * Stage 1: Uses PDFBox-Android `PDFTextStripper` + `TextPosition` coordinates to cluster
 *          glyphs into editable lines and paragraph `TextBlock`s.
 * Stage 2: Interactive tap-to-edit overlay in `ArtefactPdfReaderActivity`.
 * Stage 3: Covers original `TextBlock` with a solid background rect, then renders the
 *          updated paragraph onto a **transparent 300-DPI Android Bitmap** using
 *          `StaticLayout` + `TextPaint` (HarfBuzz complex-script shaping with bundled
 *          `hind_siliguri_regular.ttf` / `noto_serif_devanagari.ttf`) and embeds it as
 *          a lossless `PDImageXObject` — so Bengali conjuncts (যুক্তবর্ণ), vowel signs
 *          (কার-চিহ্ন), and Devanagari ligatures render with 100% print fidelity.
 */
object DockyardPdfTextEditorEngine {

    /** 300 DPI bitmap density relative to 72 pt/in PDF user space. */
    private const val RENDER_DPI = 300f
    private const val DPI_SCALE = RENDER_DPI / 72f
    private const val MAX_BITMAP_DIM_PX = 4096

    @Volatile private var cachedBengaliTypeface: Typeface? = null
    @Volatile private var cachedDevaTypeface: Typeface? = null

    /**
     * Paragraph coordinates in **top-down PDF point space** (origin = top-left of page),
     * matching Android PdfRenderer / ImageView normalized coordinates `[0..1]`.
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

    private fun resolveTypeface(context: Context, text: String): Typeface {
        val hasBengali = text.any { it in '\u0980'..'\u09FF' }
        val hasDeva = text.any { it in '\u0900'..'\u097F' }
        return if (hasDeva && !hasBengali) {
            cachedDevaTypeface ?: runCatching {
                Typeface.createFromAsset(context.assets, "fonts/noto_serif_devanagari.ttf")
            }.getOrElse {
                runCatching { Typeface.createFromAsset(context.assets, "fonts/hind_siliguri_regular.ttf") }
                    .getOrDefault(Typeface.SERIF)
            }.also { cachedDevaTypeface = it }
        } else {
            cachedBengaliTypeface ?: runCatching {
                Typeface.createFromAsset(context.assets, "fonts/hind_siliguri_regular.ttf")
            }.getOrDefault(Typeface.SANS_SERIF).also { cachedBengaliTypeface = it }
        }
    }

    /**
     * Renders [text] using Android's HarfBuzz-powered [StaticLayout] + [TextPaint] onto a
     * transparent ARGB_8888 bitmap at 300 DPI (clamped safely to avoid OOM).
     *
     * Returns `(bitmap, renderedWidthPt, renderedHeightPt)`.
     */
    private fun renderParagraphToBitmap(
        context: Context,
        text: String,
        targetWidthPt: Float,
        minHeightPt: Float,
        fontSizePt: Float,
        textColor: Int
    ): Triple<Bitmap, Float, Float> {
        val safeWidthPt = targetWidthPt.coerceAtLeast(24f)
        // Compute safe DPI scale so neither dimension exceeds MAX_BITMAP_DIM_PX
        val rawWidthPx = safeWidthPt * DPI_SCALE
        val scale = if (rawWidthPx > MAX_BITMAP_DIM_PX) MAX_BITMAP_DIM_PX / safeWidthPt else DPI_SCALE
        val widthPx = (safeWidthPt * scale).toInt().coerceIn(24, MAX_BITMAP_DIM_PX)

        val paint = TextPaint(TextPaint.ANTI_ALIAS_FLAG or TextPaint.SUBPIXEL_TEXT_FLAG).apply {
            color = textColor
            textSize = fontSizePt * scale
            typeface = resolveTypeface(context, text)
            isLinearText = true
        }

        val cleanText = text.replace("\r\n", "\n").replace("\r", "\n")
        val layout = StaticLayout.Builder
            .obtain(cleanText, 0, cleanText.length, paint, widthPx)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(0f, 1.18f)
            .setIncludePad(true)
            .build()

        val desiredHeightPx = maxOf(layout.height + (2f * scale).toInt(), (minHeightPt * scale).toInt())
        val heightPx = desiredHeightPx.coerceIn(16, MAX_BITMAP_DIM_PX)

        val bitmap = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        // ARGB_8888 starts fully transparent; explicitly clear to ensure alpha=0 everywhere
        bitmap.eraseColor(Color.TRANSPARENT)
        val canvas = Canvas(bitmap)
        layout.draw(canvas)

        val outWidthPt = widthPx.toFloat() / scale
        val outHeightPt = heightPx.toFloat() / scale
        return Triple(bitmap, outWidthPt, outHeightPt)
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
                    val match = lines.firstOrNull {
                        abs(it.baselineY - g.y) <= maxOf(it.avgFontSize, g.fontSize) * 0.45f
                    }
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
                        rectTopDown = RectF(
                            minX,
                            topY,
                            maxX.coerceAtLeast(minX + 16f),
                            botY.coerceAtLeast(topY + 10f)
                        ),
                        fontSizePt = avgFs,
                        text = text,
                        lineCount = bl.size
                    )
                }
            }
        }
    }

    /**
     * Stage 3: Redact original `TextBlock` area with a solid background cover rect, then
     * render the edited paragraph through Android HarfBuzz (`StaticLayout` + `TextPaint`
     * with bundled `hind_siliguri_regular.ttf` / `noto_serif_devanagari.ttf`) onto a
     * transparent 300-DPI bitmap and embed it as a lossless `PDImageXObject`.
     */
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
                    val pageH = page.mediaBox.height
                    for (edit in pageEdits) {
                        val b = edit.block
                        val r = b.rectTopDown
                        val pad = 2.5f
                        val pdfLeft = (r.left - pad).coerceAtLeast(0f)
                        val pdfBottom = (pageH - r.bottom - pad).coerceAtLeast(0f)
                        val pdfWidth = (r.width() + pad * 2f).coerceAtLeast(16f)
                        val pdfHeight = (r.height() + pad * 2f).coerceAtLeast(12f)
                        val fs = b.fontSizePt.coerceIn(7f, 36f)

                        val (bmp, imgW, imgH) = renderParagraphToBitmap(
                            context = context,
                            text = edit.newText,
                            targetWidthPt = (r.width() + 2f).coerceAtLeast(24f),
                            minHeightPt = r.height().coerceAtLeast(fs * 1.2f),
                            fontSizePt = fs,
                            textColor = edit.textColor
                        )
                        try {
                            val pdImage = LosslessFactory.createFromImage(doc, bmp)
                            // Expand cover rect downward if edited paragraph grew taller than original
                            val coverBottom = minOf(pdfBottom, (pageH - r.top - imgH - pad)).coerceAtLeast(0f)
                            val coverTop = (pageH - r.top + pad).coerceAtMost(pageH)
                            val coverHeight = (coverTop - coverBottom).coerceAtLeast(pdfHeight)

                            // Anchor top-left of rendered HarfBuzz bitmap to original paragraph top-left
                            val drawBottom = (pageH - r.top - imgH).coerceAtLeast(0f)

                            PDPageContentStream(
                                doc,
                                page,
                                PDPageContentStream.AppendMode.APPEND,
                                true,
                                true
                            ).use { cs ->
                                // 1. Solid background cover rect over old paragraph glyphs
                                cs.setNonStrokingColor(
                                    Color.red(edit.bgColor),
                                    Color.green(edit.bgColor),
                                    Color.blue(edit.bgColor)
                                )
                                cs.addRect(pdfLeft, coverBottom, pdfWidth, coverHeight)
                                cs.fill()

                                // 2. Composite 300-DPI transparent HarfBuzz-shaped paragraph bitmap
                                cs.drawImage(pdImage, r.left, drawBottom, imgW, imgH)
                            }
                            applied++
                        } finally {
                            bmp.recycle()
                        }
                    }
                }
                outputPdf.parentFile?.mkdirs()
                doc.save(outputPdf)
                applied
            }
        }
    }
}
