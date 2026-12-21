package com.kyronix.swadhyaa.presentation.artefact

import android.app.AlertDialog
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Bundle
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.kyronix.swadhyaa.data.artefact.ArtefactDeskNote
import com.kyronix.swadhyaa.data.artefact.ArtefactDocFormat
import com.kyronix.swadhyaa.data.artefact.ArtefactDocument
import com.kyronix.swadhyaa.data.artefact.ArtefactLibraryStore
import com.kyronix.swadhyaa.data.artefact.ArtefactPdfEngine
import com.kyronix.swadhyaa.data.artefact.DockyardPdfTextEditorEngine
import com.kyronix.swadhyaa.data.artefact.ArtefactReadingTheme
import com.kyronix.swadhyaa.data.artefact.ArtefactSignature
import com.kyronix.swadhyaa.data.artefact.ArtefactEnvironment
import com.kyronix.swadhyaa.ui.glass.ArtefactGlassSettings
import com.kyronix.swadhyaa.ui.glass.Candy
import com.kyronix.swadhyaa.ui.glass.GlassRole
import com.kyronix.swadhyaa.ui.glass.LiquidGlass
import com.kyronix.swadhyaa.ui.icons.SwadhyayIcons
import com.kyronix.swadhyaa.ui.theme.AppColors
import com.kyronix.swadhyaa.ui.theme.GlowBox
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

/**
 * Full-featured offline PDF Reader inspired by Artefact:
 * - High-res page rendering via Android PdfRenderer
 * - Zoom controls + pinch-to-zoom
 * - Reading themes (Day / Sepia / Night invert)
 * - Page thumbnails strip & jump-to-page
 * - Persistent page bookmarks
 * - Normalized freehand pen & highlighter annotation overlay (undo/clear)
 * - Page sticky notes + Quick Desk note shortcut
 * - Signature stamping & burn-in export to a brand-new annotated PDF
 * - Share via FileProvider
 */
class ArtefactPdfReaderActivity : AppCompatActivity() {

    private val store by lazy { ArtefactLibraryStore.getInstance(applicationContext) }
    private val density by lazy { resources.displayMetrics.density }
    private fun dp(v: Int) = (v * density).toInt()

    private var doc: ArtefactDocument? = null
    private var pdfFile: File? = null
    private var pageCount = 1
    private var currentPage = 0
    private var zoomScale = 1.0f
    private var themeMode = ArtefactReadingTheme.DAY
    private var currentBitmap: Bitmap? = null
    private var bookmarkedPages: Set<Int> = emptySet()

    private lateinit var titleText: TextView
    private lateinit var pageCounterText: TextView
    private lateinit var bookmarkBtn: TextView
    private lateinit var themeBtn: TextView
    private lateinit var annotateBtn: TextView
    private lateinit var editTextBtn: TextView
    private lateinit var pageFrame: FrameLayout
    private lateinit var pageImage: ImageView
    private lateinit var annotationView: ArtefactAnnotationView
    private lateinit var textEditOverlay: EditableBlockOverlayView
    private lateinit var annotateToolbar: LinearLayout
    private lateinit var pageNotesStrip: LinearLayout
    private lateinit var rootBg: LinearLayout
    private lateinit var scaleDetector: ScaleGestureDetector
    private var editTextMode = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val docId = intent.getStringExtra(EXTRA_DOC_ID)
        if (docId.isNullOrBlank()) {
            finish()
            return
        }

        buildUi()
        lifecycleScope.launch {
            val loaded = store.getDocumentById(docId)
            if (loaded == null || !File(loaded.filePath).exists()) {
                Toast.makeText(this@ArtefactPdfReaderActivity, "PDF ফাইল পাওয়া যায়নি", Toast.LENGTH_LONG).show()
                finish()
                return@launch
            }
            doc = loaded
            pdfFile = File(loaded.filePath)
            pageCount = ArtefactPdfEngine.getPageCount(pdfFile!!).coerceAtLeast(1)
            currentPage = loaded.lastPage.coerceIn(0, pageCount - 1)
            titleText.text = loaded.title
            refreshBookmarks()
            loadPage(currentPage)
            if (intent.getBooleanExtra(EXTRA_EDIT_TEXT_MODE, false)) {
                editTextMode = true
                editTextBtn.text = "Exit Edit"
                textEditOverlay.visibility = View.VISIBLE
                refreshEditableBlocksForCurrentPage()
            }
        }
    }

    override fun onDestroy() {
        currentBitmap?.recycle()
        currentBitmap = null
        super.onDestroy()
    }

    private fun buildUi() {
        rootBg = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(android.graphics.Color.TRANSPARENT)
        }
        keepScreenOn = ArtefactEnvironment.isKeepScreenOn(this)
        window.let {
            if (keepScreenOn) it.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }

        // Floating Liquid Glass Top Capsule Bar
        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = LiquidGlass.dock(this@ArtefactPdfReaderActivity, cornerRadiusDp = 24f)
            setPadding(dp(8), dp(7), dp(8), dp(7))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(dp(10), dp(10), dp(10), dp(4)) }
        }
        topBar.addView(chipBtn("‹") { finish() })
        titleText = TextView(this).apply {
            text = "PDF"
            setTextColor(AppColors.ivory)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = Typeface.DEFAULT_BOLD
            maxLines = 1
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(8)
                marginEnd = dp(6)
            }
        }
        topBar.addView(titleText)

        pageCounterText = chipBtn("1/1") { showJumpDialog() }
        topBar.addView(pageCounterText)

        bookmarkBtn = chipBtn("বুক") { toggleBookmarkCurrent() }
        topBar.addView(bookmarkBtn)

        themeBtn = chipBtn("দিন") { cycleTheme() }
        topBar.addView(themeBtn)

        topBar.addView(chipBtn("⋮") { showMoreMenu() })
        val useDeferredAttach = LiquidGlass.isOpticalModeActive(this)
        if (!useDeferredAttach) {
            rootBg.addView(topBar)
        }

        // Floating Annotation glass bar (shown when Annotate mode is active)
        annotateToolbar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = LiquidGlass.dock(this@ArtefactPdfReaderActivity, cornerRadiusDp = 20f, accentColor = Candy.Sky)
            setPadding(dp(8), dp(6), dp(8), dp(6))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(dp(10), dp(2), dp(10), dp(4)) }
            visibility = View.GONE
        }
        annotateToolbar.addView(chipBtn("হাইলাইট") {
            annotationView.isHighlighter = true
            annotationView.strokeWidthDp = 18f
            annotationView.strokeColor = Color.parseColor("#F0C26A")
            Toast.makeText(this, "হাইলাইটার চালু", Toast.LENGTH_SHORT).show()
        })
        annotateToolbar.addView(chipBtn("কলম") {
            annotationView.isHighlighter = false
            annotationView.strokeWidthDp = 4f
            annotationView.strokeColor = Color.parseColor("#E84A43")
            Toast.makeText(this, "লাল কলম চালু", Toast.LENGTH_SHORT).show()
        })
        annotateToolbar.addView(chipBtn("নীল") {
            annotationView.isHighlighter = false
            annotationView.strokeWidthDp = 4f
            annotationView.strokeColor = Color.parseColor("#3B82F6")
        })
        annotateToolbar.addView(chipBtn("আন্ডু") { annotationView.undoLastStroke() })
        annotateToolbar.addView(chipBtn("মুছুন") { annotationView.clearStrokes() })
        if (!useDeferredAttach) {
            rootBg.addView(annotateToolbar)
        }

        // Page notes strip
        pageNotesStrip = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10), dp(4), dp(10), dp(4))
            visibility = View.GONE
        }
        if (!useDeferredAttach) {
            rootBg.addView(pageNotesStrip)
        }

        // Scrollable PDF page container with pinch zoom
        val vScroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
            )
            isFillViewport = true
        }
        val hScroll = HorizontalScrollView(this).apply { isFillViewport = true }
        val centerBox = FrameLayout(this).apply {
            setPadding(dp(8), dp(8), dp(8), dp(8))
        }

        pageFrame = FrameLayout(this)
        pageImage = ImageView(this).apply {
            adjustViewBounds = true
            scaleType = ImageView.ScaleType.FIT_CENTER
        }
        annotationView = ArtefactAnnotationView(this).apply {
            onStrokesChanged = { updated ->
                val d = doc
                if (d != null) {
                    lifecycleScope.launch {
                        store.saveStrokesForPage(d.id, currentPage, updated)
                    }
                }
            }
        }
        textEditOverlay = EditableBlockOverlayView(this).apply {
            visibility = View.GONE
            onBlockTapped = { block -> openInPlaceBlockEditor(block) }
        }
        pageFrame.addView(
            pageImage,
            FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT)
        )
        pageFrame.addView(
            annotationView,
            FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
        )
        pageFrame.addView(
            textEditOverlay,
            FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
        )
        centerBox.addView(pageFrame, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT))
        hScroll.addView(centerBox)
        vScroll.addView(hScroll)
        if (!useDeferredAttach) {
            rootBg.addView(vScroll)
        }

        scaleDetector = ScaleGestureDetector(this, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(detector: ScaleGestureDetector): Boolean {
                if (annotationView.drawEnabled) return false
                zoomScale = (zoomScale * detector.scaleFactor).coerceIn(1.0f, 3.0f)
                applyZoomWidth()
                return true
            }
        })
        vScroll.setOnTouchListener { _, ev ->
            if (!annotationView.drawEnabled) scaleDetector.onTouchEvent(ev)
            false
        }

        // Floating Liquid Glass Bottom Action Dock
        val bottomBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(7), dp(8), dp(7))
        }
        bottomBar.addView(
            LiquidGlass.vectorIconButton(
                this, SwadhyayIcons.IconKind.BACK, tintColor = AppColors.ivory, accentColor = Candy.Sky, filled = false, sizeDp = 34, iconSizeDp = 16f
            ) { if (currentPage > 0) loadPage(currentPage - 1) }.apply {
                (layoutParams as? LinearLayout.LayoutParams)?.marginEnd = dp(5)
            }
        )
        bottomBar.addView(chipBtn("থাম্ব") { showThumbnailsDialog() })
        annotateBtn = chipBtn("দাগান") { toggleAnnotateMode() }
        bottomBar.addView(annotateBtn)
        editTextBtn = chipBtn("Edit") { toggleEditTextMode() }
        bottomBar.addView(editTextBtn)
        bottomBar.addView(chipBtn("নোট") { showAddPageNoteDialog() })
        bottomBar.addView(chipBtn("গ্লাস") { ArtefactGlassSettings.showSettingsDialog(this) { recreate() } })
        bottomBar.addView(chipBtn("−") {
            zoomScale = (zoomScale - 0.25f).coerceIn(1.0f, 3.0f)
            applyZoomWidth()
        })
        bottomBar.addView(chipBtn("+") {
            zoomScale = (zoomScale + 0.25f).coerceIn(1.0f, 3.0f)
            applyZoomWidth()
        })
        bottomBar.addView(
            LiquidGlass.vectorIconButton(
                this, SwadhyayIcons.IconKind.CHEVRON_RIGHT, tintColor = AppColors.ivory, accentColor = Candy.Sky, filled = false, sizeDp = 34, iconSizeDp = 16f
            ) { if (currentPage + 1 < pageCount) loadPage(currentPage + 1) }
        )

        val bottomScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            background = LiquidGlass.dock(this@ArtefactPdfReaderActivity, cornerRadiusDp = 26f)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(dp(10), dp(4), dp(10), dp(10)) }
            addView(bottomBar)
        }
        val opticalMode = LiquidGlass.isOpticalModeActive(this)
        if (!opticalMode) {
            rootBg.addView(bottomScroll)
            setContentView(LiquidGlass.wrapWithBackdrop(this, rootBg))
        } else {
            // Optical Liquid Glass mode: PDF pages stay 100% crisp & unblurred inside the backdrop host,
            // while CLEAR_MEDIA glass capsules float cleanly above the reading viewport.
            centerBox.setPadding(dp(8), dp(74), dp(8), dp(86))
            vScroll.layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT
            )
            val host = LiquidGlass.createOpticalHost(this, vScroll)

            val topOverlayStack = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundColor(Color.TRANSPARENT)
            }
            val topGlass = LiquidGlass.opticalContainer(
                context = this,
                host = host,
                role = GlassRole.CLEAR_MEDIA,
                cornerRadiusDp = 24f
            ).apply {
                elevation = dp(8).toFloat()
                topBar.background = null
                (topBar.layoutParams as? LinearLayout.LayoutParams)?.setMargins(0, 0, 0, 0)
                addView(
                    topBar,
                    FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        FrameLayout.LayoutParams.WRAP_CONTENT
                    )
                )
            }
            topOverlayStack.addView(
                topGlass,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { setMargins(dp(10), dp(10), dp(10), dp(4)) }
            )
            topOverlayStack.addView(annotateToolbar)
            topOverlayStack.addView(pageNotesStrip)
            host.addOverlayView(
                topOverlayStack,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    Gravity.TOP
                )
            )

            bottomScroll.background = null
            val bottomGlass = LiquidGlass.opticalContainer(
                context = this,
                host = host,
                role = GlassRole.CLEAR_MEDIA,
                cornerRadiusDp = 26f
            ).apply {
                elevation = dp(10).toFloat()
                addView(
                    bottomScroll,
                    FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        FrameLayout.LayoutParams.WRAP_CONTENT
                    )
                )
            }
            bottomScroll.layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT
            )
            host.addOverlayView(
                bottomGlass,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    Gravity.BOTTOM
                ).apply { setMargins(dp(10), dp(4), dp(10), dp(10)) }
            )
            vScroll.viewTreeObserver.addOnScrollChangedListener {
                host.markBackdropDirty()
            }
            setContentView(host)
        }
    }

    private var keepScreenOn: Boolean = false

    private fun chipBtn(label: String, onClick: () -> Unit): TextView = TextView(this).apply {
        text = label
        setTextColor(AppColors.ivory)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        typeface = Typeface.DEFAULT_BOLD
        setPadding(dp(11), dp(7), dp(11), dp(7))
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { marginEnd = dp(5) }
        background = LiquidGlass.pill(this@ArtefactPdfReaderActivity, Candy.Sky, filled = false, cornerRadiusDp = 16f)
        LiquidGlass.attachPressFeedback(this)
        setOnClickListener { onClick() }
    }

    private fun applyZoomWidth() {
        val screenW = (resources.displayMetrics.widthPixels - dp(20)).coerceAtLeast(300)
        val targetW = (screenW * zoomScale).toInt()
        val lp = pageFrame.layoutParams
        lp.width = targetW
        pageFrame.layoutParams = lp
    }

    private fun applyThemeFilter() {
        pageImage.colorFilter = when (themeMode) {
            ArtefactReadingTheme.DAY -> null
            ArtefactReadingTheme.SEPIA -> ColorMatrixColorFilter(
                ColorMatrix(
                    floatArrayOf(
                        0.96f, 0f, 0f, 0f, 10f,
                        0f, 0.90f, 0f, 0f, 4f,
                        0f, 0f, 0.78f, 0f, -6f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            )
            ArtefactReadingTheme.NIGHT -> ColorMatrixColorFilter(
                ColorMatrix(
                    floatArrayOf(
                        -1f, 0f, 0f, 0f, 255f,
                        0f, -1f, 0f, 0f, 255f,
                        0f, 0f, -1f, 0f, 255f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            )
        }
        themeBtn.text = themeMode.label
    }

    private fun cycleTheme() {
        themeMode = when (themeMode) {
            ArtefactReadingTheme.DAY -> ArtefactReadingTheme.SEPIA
            ArtefactReadingTheme.SEPIA -> ArtefactReadingTheme.NIGHT
            ArtefactReadingTheme.NIGHT -> ArtefactReadingTheme.DAY
        }
        applyThemeFilter()
    }

    private fun toggleAnnotateMode() {
        val next = !annotationView.drawEnabled
        annotationView.drawEnabled = next
        annotateToolbar.visibility = if (next) View.VISIBLE else View.GONE
        annotateBtn.text = if (next) "বন্ধ" else "দাগান"
    }

    private fun loadPage(index: Int) {
        val file = pdfFile ?: return
        val d = doc ?: return
        currentPage = index.coerceIn(0, (pageCount - 1).coerceAtLeast(0))
        pageCounterText.text = "${currentPage + 1}/$pageCount"
        updateBookmarkIcon()
        applyZoomWidth()

        val renderWidth = (resources.displayMetrics.widthPixels * 1.35f).toInt().coerceIn(720, 1800)
        lifecycleScope.launch {
            val bmp = ArtefactPdfEngine.renderPage(file, currentPage, renderWidth)
            if (bmp != null) {
                currentBitmap?.recycle()
                currentBitmap = bmp
                pageImage.setImageBitmap(bmp)
                applyThemeFilter()
            } else {
                Toast.makeText(this@ArtefactPdfReaderActivity, "পৃষ্ঠা রেন্ডার করা যায়নি", Toast.LENGTH_SHORT).show()
            }
            val strokes = store.getStrokesForPage(d.id, currentPage)
            annotationView.setPageStrokes(currentPage, strokes)
            store.updateReadingProgress(d.id, currentPage, pageCount)
            renderPageNotes()
            if (editTextMode) refreshEditableBlocksForCurrentPage()
        }
    }

    private fun toggleEditTextMode() {
        editTextMode = !editTextMode
        if (editTextMode) {
            if (annotationView.drawEnabled) toggleAnnotateMode()
            textEditOverlay.visibility = View.VISIBLE
            editTextBtn.text = "Exit Edit"
            refreshEditableBlocksForCurrentPage()
        } else {
            textEditOverlay.visibility = View.GONE
            textEditOverlay.setBlocks(emptyList())
            editTextBtn.text = "Edit"
        }
    }

    private fun refreshEditableBlocksForCurrentPage() {
        val file = pdfFile ?: return
        Toast.makeText(this, "Detecting editable paragraphs…", Toast.LENGTH_SHORT).show()
        lifecycleScope.launch {
            DockyardPdfTextEditorEngine.extractTextBlocks(this@ArtefactPdfReaderActivity, file, currentPage)
                .onSuccess { blocks ->
                    textEditOverlay.setBlocks(blocks)
                    if (blocks.isEmpty()) {
                        Toast.makeText(this@ArtefactPdfReaderActivity, "No selectable text blocks found on this page (try OCR first).", Toast.LENGTH_LONG).show()
                    } else {
                        Toast.makeText(this@ArtefactPdfReaderActivity, "Tap any highlighted box to edit (${blocks.size} blocks).", Toast.LENGTH_SHORT).show()
                    }
                }.onFailure { err ->
                    Toast.makeText(this@ArtefactPdfReaderActivity, "Failed: ${err.message}", Toast.LENGTH_LONG).show()
                }
        }
    }

    private fun openInPlaceBlockEditor(block: DockyardPdfTextEditorEngine.TextBlock) {
        val d = doc ?: return
        val file = pdfFile ?: return
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(10), dp(14), dp(8))
        }
        container.addView(TextView(this).apply {
            text = "Page ${block.pageIndex + 1} • ~${block.fontSizePt.toInt()}pt • Reflows Unicode text (Bengali / Devanagari / Latin)"
            setTextColor(AppColors.muted)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            setPadding(0, 0, 0, dp(8))
        })
        val editor = EditText(this).apply {
            setText(block.text)
            minLines = block.lineCount.coerceIn(2, 8)
            gravity = Gravity.TOP or Gravity.START
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setSelection(text.length)
        }
        container.addView(editor)

        AlertDialog.Builder(this)
            .setTitle("Edit Paragraph In-Place")
            .setView(container)
            .setPositiveButton("Apply & Save") { _, _ ->
                val updated = editor.text.toString()
                if (updated == block.text) return@setPositiveButton
                lifecycleScope.launch {
                    val out = File(store.docsDir, "edited_${UUID.randomUUID().toString().take(8)}.pdf")
                    val edit = DockyardPdfTextEditorEngine.ParagraphEdit(
                        block = block,
                        newText = updated
                    )
                    DockyardPdfTextEditorEngine.applyParagraphEdits(
                        this@ArtefactPdfReaderActivity, file, listOf(edit), out
                    ).onSuccess {
                        val saved = store.registerGeneratedFile(
                            file = out,
                            title = "${d.title} (Edited)",
                            author = d.author,
                            shelfId = d.shelfId,
                            format = ArtefactDocFormat.PDF,
                            sourceLabel = "In-Place Edit"
                        )
                        doc = saved
                        pdfFile = File(saved.filePath)
                        titleText.text = saved.title
                        Toast.makeText(this@ArtefactPdfReaderActivity, "Saved edited copy to shelf!", Toast.LENGTH_SHORT).show()
                        loadPage(currentPage)
                    }.onFailure { err ->
                        Toast.makeText(this@ArtefactPdfReaderActivity, "Edit save failed: ${err.message}", Toast.LENGTH_LONG).show()
                    }
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private class EditableBlockOverlayView(context: android.content.Context) : View(context) {
        private var blocks: List<DockyardPdfTextEditorEngine.TextBlock> = emptyList()
        var onBlockTapped: ((DockyardPdfTextEditorEngine.TextBlock) -> Unit)? = null

        private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.argb(34, 37, 99, 235)
        }
        private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.5f
            color = Color.argb(185, 37, 99, 235)
        }

        fun setBlocks(list: List<DockyardPdfTextEditorEngine.TextBlock>) {
            blocks = list
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat()
            val h = height.toFloat()
            if (w <= 0f || h <= 0f) return
            for (b in blocks) {
                val r = RectF(b.normLeft * w - 4f, b.normTop * h - 3f, b.normRight * w + 4f, b.normBottom * h + 3f)
                canvas.drawRoundRect(r, 6f, 6f, fillPaint)
                canvas.drawRoundRect(r, 6f, 6f, strokePaint)
            }
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            if (event.action == MotionEvent.ACTION_UP && blocks.isNotEmpty()) {
                val w = width.toFloat().coerceAtLeast(1f)
                val h = height.toFloat().coerceAtLeast(1f)
                val nx = event.x / w
                val ny = event.y / h
                val hit = blocks.firstOrNull {
                    nx in (it.normLeft - 0.015f)..(it.normRight + 0.015f) &&
                        ny in (it.normTop - 0.015f)..(it.normBottom + 0.015f)
                }
                if (hit != null) {
                    onBlockTapped?.invoke(hit)
                    return true
                }
            }
            return true
        }
    }

    private suspend fun refreshBookmarks() {
        val d = doc ?: return
        bookmarkedPages = store.getBookmarks(d.id).map { it.pageIndex }.toSet()
        updateBookmarkIcon()
    }

    private fun updateBookmarkIcon() {
        val saved = currentPage in bookmarkedPages
        bookmarkBtn.text = if (saved) "বুকমার্ক" else "বুক"
        bookmarkBtn.setTextColor(if (saved) SwadhyayIcons.Hue.Amber else AppColors.ivory)
    }

    private fun toggleBookmarkCurrent() {
        val d = doc ?: return
        lifecycleScope.launch {
            val added = store.toggleBookmark(d.id, currentPage, "পৃষ্ঠা ${currentPage + 1}")
            refreshBookmarks()
            Toast.makeText(
                this@ArtefactPdfReaderActivity,
                if (added) "বুকমার্ক যোগ হয়েছে" else "বুকমার্ক সরানো হয়েছে",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    private suspend fun renderPageNotes() {
        val d = doc ?: return
        val notes = store.getPageNotes(d.id).filter { it.pageIndex == currentPage }
        pageNotesStrip.removeAllViews()
        if (notes.isEmpty()) {
            pageNotesStrip.visibility = View.GONE
            return
        }
        pageNotesStrip.visibility = View.VISIBLE
        notes.forEach { n ->
            val tv = TextView(this).apply {
                text = "নোট: ${n.text}"
                setTextColor(AppColors.ivory)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setPadding(dp(8), dp(6), dp(8), dp(6))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(4) }
                setBackgroundColor(AppColors.elevated)
                setOnLongClickListener {
                    lifecycleScope.launch {
                        store.deletePageNote(n.id)
                        renderPageNotes()
                    }
                    true
                }
            }
            pageNotesStrip.addView(tv)
        }
    }

    private fun showJumpDialog() {
        val input = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            hint = "1 থেকে $pageCount"
            setText((currentPage + 1).toString())
        }
        AlertDialog.Builder(this)
            .setTitle("পৃষ্ঠায় যান")
            .setView(input)
            .setPositiveButton("যান") { _, _ ->
                val p = input.text.toString().trim().toIntOrNull()
                if (p != null && p in 1..pageCount) {
                    loadPage(p - 1)
                }
            }
            .setNegativeButton("বাতিল", null)
            .show()
    }

    private fun showAddPageNoteDialog() {
        val d = doc ?: return
        val input = EditText(this).apply {
            hint = "এই পৃষ্ঠার নোট লিখুন…"
            minLines = 3
        }
        AlertDialog.Builder(this)
            .setTitle("পৃষ্ঠা ${currentPage + 1}-এ নোট")
            .setView(input)
            .setPositiveButton("সংরক্ষণ") { _, _ ->
                val txt = input.text.toString().trim()
                if (txt.isNotEmpty()) {
                    lifecycleScope.launch {
                        store.addPageNote(d.id, currentPage, txt)
                        store.saveDeskNote(
                            ArtefactDeskNote(
                                docId = d.id,
                                title = "${d.title} (পৃ. ${currentPage + 1})",
                                body = txt
                            )
                        )
                        renderPageNotes()
                        Toast.makeText(this@ArtefactPdfReaderActivity, "নোট সংরক্ষিত", Toast.LENGTH_SHORT).show()
                    }
                }
            }
            .setNegativeButton("বাতিল", null)
            .show()
    }

    private fun showThumbnailsDialog() {
        val file = pdfFile ?: return
        val scroll = ScrollView(this)
        val grid = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(12), dp(12), dp(12))
        }
        scroll.addView(grid)
        val maxPreview = minOf(pageCount, 30)
        val dialog = AlertDialog.Builder(this)
            .setTitle("পৃষ্ঠা থাম্বনেইল (প্রথম $maxPreview)")
            .setView(scroll)
            .setNegativeButton("বন্ধ", null)
            .create()
        dialog.show()

        lifecycleScope.launch {
            var row: LinearLayout? = null
            for (i in 0 until maxPreview) {
                if (i % 3 == 0) {
                    row = LinearLayout(this@ArtefactPdfReaderActivity).apply {
                        orientation = LinearLayout.HORIZONTAL
                        setPadding(0, 0, 0, dp(8))
                    }
                    grid.addView(row)
                }
                val cell = LinearLayout(this@ArtefactPdfReaderActivity).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER
                    setPadding(dp(4), dp(4), dp(4), dp(4))
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                }
                val img = ImageView(this@ArtefactPdfReaderActivity).apply {
                    adjustViewBounds = true
                    layoutParams = LinearLayout.LayoutParams(dp(90), dp(120))
                    setBackgroundColor(Color.WHITE)
                }
                val lbl = TextView(this@ArtefactPdfReaderActivity).apply {
                    text = "${i + 1}"
                    setTextColor(if (i == currentPage) AppColors.goldBright else AppColors.ivory)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                }
                cell.addView(img)
                cell.addView(lbl)
                cell.setOnClickListener {
                    dialog.dismiss()
                    loadPage(i)
                }
                row?.addView(cell)

                val thumb = ArtefactPdfEngine.renderThumbnail(file, i, 200)
                if (thumb != null) img.setImageBitmap(thumb)
            }
        }
    }

    private fun showMoreMenu() {
        val items = arrayOf(
            "বুকমার্ক তালিকা",
            "সিগনেচার যোগ করে PDF এক্সপোর্ট",
            "দাগানো ও নোটসহ PDF এক্সপোর্ট",
            "বইটি শেয়ার করুন",
            "PDF টুলস খুলুন (মার্জ/স্প্লিট/ঘোরান)"
        )
        AlertDialog.Builder(this)
            .setTitle("Artefact PDF অপশন")
            .setItems(items) { _, which ->
                when (which) {
                    0 -> showBookmarksList()
                    1 -> pickSignatureAndExport()
                    2 -> exportAnnotated(null)
                    3 -> shareCurrentPdf()
                    4 -> startActivity(
                        Intent(this, ArtefactPdfToolsActivity::class.java)
                            .putExtra(ArtefactPdfToolsActivity.EXTRA_DOC_ID, doc?.id)
                    )
                }
            }
            .show()
    }

    private fun showBookmarksList() {
        val d = doc ?: return
        lifecycleScope.launch {
            val list = store.getBookmarks(d.id)
            if (list.isEmpty()) {
                Toast.makeText(this@ArtefactPdfReaderActivity, "কোনো বুকমার্ক নেই", Toast.LENGTH_SHORT).show()
                return@launch
            }
            val labels = list.map { "পৃষ্ঠা ${it.pageIndex + 1} — ${it.label}" }.toTypedArray()
            AlertDialog.Builder(this@ArtefactPdfReaderActivity)
                .setTitle("বুকমার্কসমূহ")
                .setItems(labels) { _, i -> loadPage(list[i].pageIndex) }
                .show()
        }
    }

    private fun pickSignatureAndExport() {
        lifecycleScope.launch {
            val sigs = store.getSignatures()
            if (sigs.isEmpty()) {
                Toast.makeText(
                    this@ArtefactPdfReaderActivity,
                    "প্রথমে PDF টুলস থেকে একটি সিগনেচার তৈরি করুন",
                    Toast.LENGTH_LONG
                ).show()
                startActivity(Intent(this@ArtefactPdfReaderActivity, ArtefactPdfToolsActivity::class.java))
                return@launch
            }
            AlertDialog.Builder(this@ArtefactPdfReaderActivity)
                .setTitle("পৃষ্ঠা ${currentPage + 1}-এ সিগনেচার বাছাই করুন")
                .setItems(sigs.map { it.name }.toTypedArray()) { _, i -> exportAnnotated(sigs[i]) }
                .show()
        }
    }

    private fun exportAnnotated(signature: ArtefactSignature?) {
        val d = doc ?: return
        val file = pdfFile ?: return
        lifecycleScope.launch {
            Toast.makeText(this@ArtefactPdfReaderActivity, "PDF এক্সপোর্ট হচ্ছে…", Toast.LENGTH_SHORT).show()
            val strokes = store.getAllStrokes(d.id)
            val notes = store.getPageNotes(d.id).groupBy { it.pageIndex }
            val outFile = File(store.docsDir, "annotated_${UUID.randomUUID().toString().take(8)}.pdf")
            val stamp = signature?.let {
                ArtefactPdfEngine.SignatureStamp(File(it.pngPath), currentPage)
            }
            val res = ArtefactPdfEngine.exportAnnotatedPdf(file, outFile, strokes, notes, stamp)
            res.onSuccess {
                store.registerGeneratedFile(
                    file = outFile,
                    title = "${d.title} (Signed/Annotated)",
                    author = d.author,
                    shelfId = d.shelfId,
                    format = ArtefactDocFormat.PDF,
                    sourceLabel = "Artefact Export"
                )
                Toast.makeText(this@ArtefactPdfReaderActivity, "নতুন PDF শেল্ফে সংরক্ষিত!", Toast.LENGTH_LONG).show()
            }.onFailure { e ->
                Toast.makeText(this@ArtefactPdfReaderActivity, "এক্সপোর্ট ব্যর্থ: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun shareCurrentPdf() {
        val file = pdfFile ?: return
        runCatching {
            val uri = store.getShareableUri(file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "application/pdf"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(Intent.createChooser(intent, "PDF শেয়ার করুন"))
        }.onFailure {
            Toast.makeText(this, "শেয়ার করা যায়নি: ${it.message}", Toast.LENGTH_LONG).show()
        }
    }

    companion object {
        const val EXTRA_DOC_ID = "extra_artefact_doc_id"
        const val EXTRA_EDIT_TEXT_MODE = "extra_edit_text_mode"
    }
}
