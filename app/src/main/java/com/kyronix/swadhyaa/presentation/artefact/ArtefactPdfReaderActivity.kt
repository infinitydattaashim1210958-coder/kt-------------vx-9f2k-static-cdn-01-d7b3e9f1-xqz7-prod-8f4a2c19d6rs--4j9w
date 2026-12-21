package com.kyronix.swadhyaa.presentation.artefact

import android.app.AlertDialog
import android.app.Dialog
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.ScaleGestureDetector
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.kyronix.swadhyaa.data.artefact.ArtefactDeskNote
import com.kyronix.swadhyaa.data.artefact.ArtefactDocFormat
import com.kyronix.swadhyaa.data.artefact.ArtefactDocument
import com.kyronix.swadhyaa.data.artefact.ArtefactEnvironment
import com.kyronix.swadhyaa.data.artefact.ArtefactLibraryStore
import com.kyronix.swadhyaa.data.artefact.ArtefactPdfEngine
import com.kyronix.swadhyaa.data.artefact.ArtefactReadingTheme
import com.kyronix.swadhyaa.data.artefact.ArtefactSignature
import com.kyronix.swadhyaa.data.artefact.DockyardPdfTextEditorEngine
import com.kyronix.swadhyaa.ui.glass.ArtefactGlassSettings
import com.kyronix.swadhyaa.ui.glass.Candy
import com.kyronix.swadhyaa.ui.glass.LiquidGlass
import com.kyronix.swadhyaa.ui.theme.AppColors
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/**
 * Pure White Liquid Glass PDF Reader matching the Acrobat mobile UX:
 * - Top bar: Back, Read-Aloud pill toggle, Fit/Crop, Jump/Search, Share, More (⋮)
 * - Right-edge floating page number scrub pill (tap to jump)
 * - 6-tool bottom dock with drag handle: Edit PDF, Comment, Highlight, Draw, Fill & Sign, More tools
 * - 2-column Pages thumbnail grid with Edit PDF & Crop pages bottom bar
 * - Full More Options bottom sheet (View settings, Pages, Bookmarks, Comment List, Add bookmark,
 *   Edit PDF, Export, Add to Space, Create Study guide, Read aloud via TTS, Save a copy, Share)
 */
class ArtefactPdfReaderActivity : AppCompatActivity(), TextToSpeech.OnInitListener {

    private val store by lazy { ArtefactLibraryStore.getInstance(applicationContext) }
    private val density by lazy { resources.displayMetrics.density }
    private fun dp(v: Int) = (v * density).toInt()

    private var doc: ArtefactDocument? = null
    private var pdfFile: File? = null
    private var pageCount = 1
    private var currentPage = 0
    private var zoomScale = 1.0f
    private var cropMarginDp = 8
    private var themeMode = ArtefactReadingTheme.DAY
    private var currentBitmap: Bitmap? = null
    private var bookmarkedPages: Set<Int> = emptySet()
    private var keepScreenOn = false

    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var isSpeaking = false

    private lateinit var rootBg: LinearLayout
    private lateinit var readAloudBtn: TextView
    private lateinit var floatingPagePill: TextView
    private lateinit var pageFrame: FrameLayout
    private lateinit var centerBox: FrameLayout
    private lateinit var pageImage: ImageView
    private lateinit var annotationView: ArtefactAnnotationView
    private lateinit var annotateToolbar: LinearLayout
    private lateinit var pageNotesStrip: LinearLayout
    private lateinit var scaleDetector: ScaleGestureDetector

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val docId = intent.getStringExtra(EXTRA_DOC_ID)
        if (docId.isNullOrBlank()) {
            finish()
            return
        }

        tts = TextToSpeech(this, this)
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
            ArtefactEnvironment.setLastDocId(this@ArtefactPdfReaderActivity, loaded.id)
            refreshBookmarks()
            loadPage(currentPage)
            if (intent.getBooleanExtra(EXTRA_EDIT_TEXT_MODE, false)) {
                showInPlaceTextEditor()
            }
        }
    }

    override fun onInit(status: Int) {
        ttsReady = (status == TextToSpeech.SUCCESS)
    }

    override fun onDestroy() {
        tts?.stop()
        tts?.shutdown()
        tts = null
        currentBitmap?.recycle()
        currentBitmap = null
        super.onDestroy()
    }

    private fun buildUi() {
        rootBg = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.TRANSPARENT)
        }
        keepScreenOn = ArtefactEnvironment.isKeepScreenOn(this)
        if (keepScreenOn) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        // ── TOP BAR (Back | Read-Aloud pill | Fit/Reflow | Jump | Share | More) ──
        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = LiquidGlass.dock(this@ArtefactPdfReaderActivity, cornerRadiusDp = 24f)
            setPadding(dp(8), dp(6), dp(8), dp(6))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(dp(10), dp(10), dp(10), dp(4)) }
        }
        topBar.addView(iconChip("‹") { finish() }.apply { setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f) })

        // Vertical hairline divider
        topBar.addView(View(this).apply {
            setBackgroundColor(Color.argb(32, 15, 23, 42))
            layoutParams = LinearLayout.LayoutParams(dp(1), dp(22)).apply {
                marginStart = dp(6)
                marginEnd = dp(8)
            }
        })

        // Read-aloud toggle pill (matching Acrobat top-left mute/audio toggle)
        readAloudBtn = TextView(this).apply {
            text = "🔇"
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setPadding(dp(12), dp(6), dp(12), dp(6))
            background = LiquidGlass.pill(this@ArtefactPdfReaderActivity, Candy.Sky, filled = false, cornerRadiusDp = 18f)
            LiquidGlass.attachPressFeedback(this)
            setOnClickListener { toggleReadAloud() }
        }
        topBar.addView(readAloudBtn)

        // Spacer
        topBar.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))

        topBar.addView(iconChip("💧") { showViewSettingsSheet() })
        topBar.addView(iconChip("🔍") { showJumpDialog() })
        topBar.addView(iconChip("↗") { shareCurrentPdf() })
        topBar.addView(iconChip("⋮") { showMoreSheet() })
        rootBg.addView(topBar)

        // ── Annotation Sub-Toolbar (shown when Highlight or Draw is active) ──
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
        annotateToolbar.addView(smallChip("হাইলাইট") {
            annotationView.isHighlighter = true
            annotationView.strokeWidthDp = 18f
            annotationView.strokeColor = Color.parseColor("#F5B749")
        })
        annotateToolbar.addView(smallChip("লাল") {
            annotationView.isHighlighter = false
            annotationView.strokeWidthDp = 4f
            annotationView.strokeColor = Color.parseColor("#E5484D")
        })
        annotateToolbar.addView(smallChip("নীল") {
            annotationView.isHighlighter = false
            annotationView.strokeWidthDp = 4f
            annotationView.strokeColor = Color.parseColor("#0A84FF")
        })
        annotateToolbar.addView(smallChip("↩") { annotationView.undoLastStroke() })
        annotateToolbar.addView(smallChip("মুছুন") { annotationView.clearStrokes() })
        annotateToolbar.addView(smallChip("বন্ধ ✓") { stopAnnotateMode() })
        rootBg.addView(annotateToolbar)

        // ── Page Notes Strip ──
        pageNotesStrip = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10), dp(2), dp(10), dp(2))
            visibility = View.GONE
        }
        rootBg.addView(pageNotesStrip)

        // ── Canvas Container + Floating Right-Edge Page Number Pill ──
        val canvasHost = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
            )
        }

        val vScroll = ScrollView(this).apply { isFillViewport = true }
        val hScroll = HorizontalScrollView(this).apply { isFillViewport = true }
        centerBox = FrameLayout(this).apply {
            setPadding(dp(cropMarginDp), dp(8), dp(cropMarginDp), dp(16))
        }

        pageFrame = FrameLayout(this).apply {
            background = GradientDrawable().apply {
                setColor(Color.WHITE)
                cornerRadius = dp(10).toFloat()
                setStroke(1, Color.argb(24, 15, 23, 42))
            }
            elevation = dp(3).toFloat()
        }
        pageImage = ImageView(this).apply {
            adjustViewBounds = true
            scaleType = ImageView.ScaleType.FIT_CENTER
        }
        annotationView = ArtefactAnnotationView(this).apply {
            onStrokesChanged = { updated ->
                val d = doc
                if (d != null) {
                    lifecycleScope.launch { store.saveStrokesForPage(d.id, currentPage, updated) }
                }
            }
        }
        pageFrame.addView(
            pageImage,
            FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT)
        )
        pageFrame.addView(
            annotationView,
            FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
        )
        centerBox.addView(
            pageFrame,
            FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT)
        )
        hScroll.addView(centerBox)
        vScroll.addView(hScroll)
        canvasHost.addView(
            vScroll,
            FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
        )

        // Floating right-edge page pill (matches Acrobat Screenshots 1 & 2)
        floatingPagePill = TextView(this).apply {
            text = "1"
            setTextColor(AppColors.ivory)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(dp(12), dp(8), dp(14), dp(8))
            background = GradientDrawable().apply {
                setColor(Color.argb(232, 255, 255, 255))
                cornerRadii = floatArrayOf(
                    dp(20).toFloat(), dp(20).toFloat(),
                    0f, 0f,
                    0f, 0f,
                    dp(20).toFloat(), dp(20).toFloat()
                )
                setStroke(1, Color.argb(30, 15, 23, 42))
            }
            elevation = dp(4).toFloat()
            LiquidGlass.attachPressFeedback(this)
            setOnClickListener { showJumpDialog() }
        }
        canvasHost.addView(
            floatingPagePill,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.END or Gravity.CENTER_VERTICAL
            )
        )
        rootBg.addView(canvasHost)

        // Pinch-to-zoom detector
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

        // ── 6-TOOL BOTTOM DOCK WITH DRAG HANDLE (Screenshots 1 & 2) ──
        val bottomDock = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = LiquidGlass.dock(this@ArtefactPdfReaderActivity, cornerRadiusDp = 26f)
            setPadding(dp(6), dp(8), dp(6), dp(10))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(dp(8), dp(4), dp(8), dp(8)) }
        }

        // Grab handle (tapping opens More Sheet!)
        val handle = View(this).apply {
            background = GradientDrawable().apply {
                setColor(Color.argb(48, 15, 23, 42))
                cornerRadius = dp(2).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(dp(40), dp(4)).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                bottomMargin = dp(8)
            }
            setOnClickListener { showMoreSheet() }
        }
        bottomDock.addView(handle)

        val toolsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        toolsRow.addView(dockToolBtn("✎", "Edit PDF") {
            startActivity(
                Intent(this, ArtefactPdfToolsActivity::class.java)
                    .putExtra(ArtefactPdfToolsActivity.EXTRA_DOC_ID, doc?.id)
            )
        })
        toolsRow.addView(dockToolBtn("💬", "Comment") { showAddPageNoteDialog() })
        toolsRow.addView(dockToolBtn("🖍", "Highlight") { startAnnotateMode(isHighlighter = true) })
        toolsRow.addView(dockToolBtn("〰", "Draw") { startAnnotateMode(isHighlighter = false) })
        toolsRow.addView(dockToolBtn("✒", "Fill & Sign") { pickSignatureAndExport() })
        toolsRow.addView(dockToolBtn("⊞", "More tools") { showMoreSheet() })
        bottomDock.addView(toolsRow)

        rootBg.addView(bottomDock)
        setContentView(LiquidGlass.wrapWithBackdrop(this, rootBg))
    }

    private fun iconChip(label: String, onClick: () -> Unit): TextView = TextView(this).apply {
        text = label
        setTextColor(AppColors.ivory)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
        gravity = Gravity.CENTER
        setPadding(dp(9), dp(6), dp(9), dp(6))
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { marginStart = dp(2) }
        LiquidGlass.attachPressFeedback(this)
        setOnClickListener { onClick() }
    }

    private fun smallChip(label: String, onClick: () -> Unit): TextView = TextView(this).apply {
        text = label
        setTextColor(AppColors.ivory)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
        typeface = Typeface.DEFAULT_BOLD
        setPadding(dp(10), dp(6), dp(10), dp(6))
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { marginEnd = dp(5) }
        background = LiquidGlass.pill(this@ArtefactPdfReaderActivity, Candy.Sky, filled = false, cornerRadiusDp = 14f)
        LiquidGlass.attachPressFeedback(this)
        setOnClickListener { onClick() }
    }

    private fun dockToolBtn(icon: String, label: String, onClick: () -> Unit): LinearLayout =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(2), dp(4), dp(2), dp(4))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            LiquidGlass.attachPressFeedback(this)
            addView(TextView(this@ArtefactPdfReaderActivity).apply {
                text = icon
                setTextColor(AppColors.ivory)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
                gravity = Gravity.CENTER
            })
            addView(TextView(this@ArtefactPdfReaderActivity).apply {
                text = label
                setTextColor(AppColors.muted)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
                maxLines = 1
                gravity = Gravity.CENTER
                setPadding(0, dp(2), 0, 0)
            })
            setOnClickListener { onClick() }
        }

    private fun applyZoomWidth() {
        val screenW = (resources.displayMetrics.widthPixels - dp(cropMarginDp * 2)).coerceAtLeast(300)
        val lp = pageFrame.layoutParams
        lp.width = (screenW * zoomScale).toInt()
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
    }

    private fun startAnnotateMode(isHighlighter: Boolean) {
        annotationView.drawEnabled = true
        annotationView.isHighlighter = isHighlighter
        annotationView.strokeWidthDp = if (isHighlighter) 18f else 4f
        annotationView.strokeColor = if (isHighlighter) Color.parseColor("#F5B749") else Color.parseColor("#E5484D")
        annotateToolbar.visibility = View.VISIBLE
        Toast.makeText(this, if (isHighlighter) "হাইলাইটার চালু" else "ড্র মোড চালু", Toast.LENGTH_SHORT).show()
    }

    private fun stopAnnotateMode() {
        annotationView.drawEnabled = false
        annotateToolbar.visibility = View.GONE
    }

    private fun toggleReadAloud() {
        if (isSpeaking) {
            tts?.stop()
            isSpeaking = false
            readAloudBtn.text = "🔇"
            Toast.makeText(this, "Read aloud বন্ধ", Toast.LENGTH_SHORT).show()
            return
        }
        val d = doc ?: return
        if (!ttsReady || tts == null) {
            Toast.makeText(this, "Text-to-Speech প্রস্তুত নয়", Toast.LENGTH_SHORT).show()
            return
        }
        val prompt = "${d.title}. Page ${currentPage + 1} of $pageCount."
        tts?.speak(prompt, TextToSpeech.QUEUE_FLUSH, null, "swadhyay_pdf_tts")
        isSpeaking = true
        readAloudBtn.text = "🔊"
        Toast.makeText(this, "Read aloud চালু…", Toast.LENGTH_SHORT).show()
    }

    private fun loadPage(index: Int) {
        val file = pdfFile ?: return
        val d = doc ?: return
        currentPage = index.coerceIn(0, (pageCount - 1).coerceAtLeast(0))
        floatingPagePill.text = "${currentPage + 1}"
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
        }
    }

    private suspend fun refreshBookmarks() {
        val d = doc ?: return
        bookmarkedPages = store.getBookmarks(d.id).map { it.pageIndex }.toSet()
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
            pageNotesStrip.addView(TextView(this).apply {
                text = "📝 ${n.text}"
                setTextColor(Color.parseColor("#4A3408"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setPadding(dp(10), dp(6), dp(10), dp(6))
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#FFF8E6"))
                    cornerRadius = dp(12).toFloat()
                    setStroke(1, Color.argb(60, 184, 118, 10))
                }
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(4) }
                setOnLongClickListener {
                    lifecycleScope.launch {
                        store.deletePageNote(n.id)
                        renderPageNotes()
                    }
                    true
                }
            })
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
                if (p != null && p in 1..pageCount) loadPage(p - 1)
            }
            .setNegativeButton("বাতিল", null)
            .show()
    }

    private fun showAddPageNoteDialog() {
        val d = doc ?: return
        val input = EditText(this).apply {
            hint = "এই পৃষ্ঠার কমেন্ট/নোট লিখুন…"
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

    // ── 2-COLUMN PAGES THUMBNAIL GRID (Matches Screenshot 3!) ──
    private fun showPagesGridDialog() {
        val file = pdfFile ?: return
        val dialog = Dialog(this, android.R.style.Theme_Light_NoTitleBar_Fullscreen)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#F5F7FB"))
        }

        root.addView(LiquidGlass.headerBar(this, "Pages", "$pageCount টি পৃষ্ঠা", onBack = { dialog.dismiss() }))

        val scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        val grid = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(8), dp(12), dp(18))
        }
        scroll.addView(grid)
        root.addView(scroll)

        // Bottom dock: Edit PDF + Crop pages (matches Screenshot 3!)
        val bottom = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = LiquidGlass.dock(this@ArtefactPdfReaderActivity, cornerRadiusDp = 24f)
            setPadding(dp(16), dp(10), dp(16), dp(10))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(dp(12), dp(4), dp(12), dp(12)) }
        }
        bottom.addView(dockToolBtn("✎", "Edit PDF") {
            dialog.dismiss()
            startActivity(
                Intent(this, ArtefactPdfToolsActivity::class.java)
                    .putExtra(ArtefactPdfToolsActivity.EXTRA_DOC_ID, doc?.id)
            )
        })
        bottom.addView(dockToolBtn("⬚", "Crop pages") {
            dialog.dismiss()
            showCropDialog()
        })
        root.addView(bottom)

        dialog.setContentView(root)
        dialog.show()

        val maxPreview = minOf(pageCount, 40)
        lifecycleScope.launch {
            var row: LinearLayout? = null
            for (i in 0 until maxPreview) {
                if (i % 2 == 0) {
                    row = LinearLayout(this@ArtefactPdfReaderActivity).apply {
                        orientation = LinearLayout.HORIZONTAL
                        setPadding(0, 0, 0, dp(12))
                    }
                    grid.addView(row)
                }
                val isCurrent = (i == currentPage)
                val cell = LinearLayout(this@ArtefactPdfReaderActivity).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER
                    setPadding(dp(6), dp(6), dp(6), dp(6))
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                        marginStart = dp(4)
                        marginEnd = dp(4)
                    }
                }
                val card = FrameLayout(this@ArtefactPdfReaderActivity).apply {
                    setPadding(dp(8), dp(8), dp(8), dp(8))
                    background = GradientDrawable().apply {
                        setColor(Color.WHITE)
                        cornerRadius = dp(16).toFloat()
                        setStroke(
                            if (isCurrent) dp(2) else 1,
                            if (isCurrent) Candy.Sky else Color.argb(28, 15, 23, 42)
                        )
                    }
                    elevation = dp(2).toFloat()
                }
                val img = ImageView(this@ArtefactPdfReaderActivity).apply {
                    scaleType = ImageView.ScaleType.FIT_CENTER
                    layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, dp(190))
                }
                card.addView(img)
                cell.addView(card, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
                cell.addView(TextView(this@ArtefactPdfReaderActivity).apply {
                    text = "${i + 1}"
                    setTextColor(if (isCurrent) Candy.InkBlue else AppColors.muted)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                    typeface = if (isCurrent) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                    setPadding(0, dp(6), 0, 0)
                })
                cell.setOnClickListener {
                    dialog.dismiss()
                    loadPage(i)
                }
                row?.addView(cell)

                val thumb = ArtefactPdfEngine.renderThumbnail(file, i, 260)
                if (thumb != null) img.setImageBitmap(thumb)
            }
            if (maxPreview % 2 == 1) {
                row?.addView(View(this@ArtefactPdfReaderActivity).apply {
                    layoutParams = LinearLayout.LayoutParams(0, 1, 1f)
                })
            }
        }
    }

    private fun showCropDialog() {
        val bar = SeekBar(this).apply {
            max = 36
            progress = cropMarginDp
        }
        AlertDialog.Builder(this)
            .setTitle("Crop pages margin")
            .setView(bar)
            .setPositiveButton("Apply") { _, _ ->
                cropMarginDp = bar.progress
                centerBox.setPadding(dp(cropMarginDp), dp(8), dp(cropMarginDp), dp(16))
                applyZoomWidth()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    // ── FULL MORE OPTIONS BOTTOM SHEET (Matches Screenshots 4 & 5!) ──
    private fun showMoreSheet() {
        val d = doc ?: return
        val dialog = Dialog(this)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dialog.window?.apply {
            setBackgroundDrawableResource(android.R.color.transparent)
            setGravity(Gravity.BOTTOM)
            setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }

        val sheet = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#F8FAFD"))
                cornerRadii = floatArrayOf(
                    dp(28).toFloat(), dp(28).toFloat(),
                    dp(28).toFloat(), dp(28).toFloat(),
                    0f, 0f, 0f, 0f
                )
            }
            setPadding(dp(16), dp(10), dp(16), dp(18))
        }

        // Grab handle
        sheet.addView(View(this).apply {
            background = GradientDrawable().apply {
                setColor(Color.argb(48, 15, 23, 42))
                cornerRadius = dp(2).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(dp(40), dp(4)).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                bottomMargin = dp(12)
            }
        })

        // Header: Title + Metadata + Print/Share + Star
        val dateStr = SimpleDateFormat("MMM d, yyyy", Locale.US).format(Date(d.createdAt))
        val hdr = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4), 0, dp(4), dp(12))
        }
        hdr.addView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            addView(TextView(this@ArtefactPdfReaderActivity).apply {
                text = d.title
                setTextColor(AppColors.ivory)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
                typeface = Typeface.DEFAULT_BOLD
                maxLines = 1
            })
            addView(TextView(this@ArtefactPdfReaderActivity).apply {
                text = "${d.format.badge} · $dateStr · ${ArtefactPdfEngine.formatBytes(d.sizeBytes)}"
                setTextColor(AppColors.muted)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            })
        })
        hdr.addView(iconChip("↗") { dialog.dismiss(); shareCurrentPdf() })
        hdr.addView(iconChip(if (d.isFavorite) "★" else "☆") {
            val nextFav = !d.isFavorite
            doc = d.copy(isFavorite = nextFav)
            lifecycleScope.launch { store.toggleFavorite(d.id, nextFav) }
            dialog.dismiss()
            Toast.makeText(this, if (nextFav) "Starred" else "Removed star", Toast.LENGTH_SHORT).show()
        })
        sheet.addView(hdr)
        sheet.addView(
            View(this).apply { background = LiquidGlass.divider() },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1)).apply { bottomMargin = dp(6) }
        )

        val menuScroll = ScrollView(this)
        val menuList = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        menuScroll.addView(menuList)

        fun addRow(icon: String, label: String, onClick: () -> Unit) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(10), dp(12), dp(10), dp(12))
                LiquidGlass.attachPressFeedback(this)
                addView(TextView(this@ArtefactPdfReaderActivity).apply {
                    text = icon
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
                    layoutParams = LinearLayout.LayoutParams(dp(30), LinearLayout.LayoutParams.WRAP_CONTENT)
                })
                addView(TextView(this@ArtefactPdfReaderActivity).apply {
                    text = label
                    setTextColor(AppColors.ivory)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f)
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                })
                setOnClickListener {
                    dialog.dismiss()
                    onClick()
                }
            }
            menuList.addView(row)
        }

        addRow("👓", "View settings") { showViewSettingsSheet() }
        addRow("⊞", "Pages") { showPagesGridDialog() }
        addRow("🔖", "Bookmarks (${bookmarkedPages.size})") { showBookmarksList() }
        addRow("💬", "Comment List") { showCommentsList() }
        addRow("⊕", if (currentPage in bookmarkedPages) "Remove bookmark" else "Add bookmark") { toggleBookmarkCurrent() }
        addRow("✎", "Edit PDF (Merge/Split/Rotate)") {
            startActivity(Intent(this, ArtefactPdfToolsActivity::class.java).putExtra(ArtefactPdfToolsActivity.EXTRA_DOC_ID, d.id))
        }
        addRow("✒", "Export annotated / signed PDF") { pickSignatureAndExport() }
        addRow("📖", "Create a Study guide") { createStudyGuideFromDoc() }
        addRow(if (isSpeaking) "⏹" else "🔊", if (isSpeaking) "Stop Read aloud" else "Read aloud") { toggleReadAloud() }
        addRow("📄", "Save a copy") { saveCopyToShelf() }
        addRow("✦", "Liquid Glass & Motion") { ArtefactGlassSettings.showSettingsDialog(this) { recreate() } }

        sheet.addView(menuScroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, (resources.displayMetrics.heightPixels * 0.56f).toInt()))
        dialog.setContentView(sheet)
        dialog.show()
    }

    private fun showViewSettingsSheet() {
        val options = arrayOf("দিন (Pure White Day)", "সেপিয়া (Warm Paper)", "রাত (Inverted Night)")
        AlertDialog.Builder(this)
            .setTitle("View settings")
            .setItems(options) { _, which ->
                themeMode = when (which) {
                    1 -> ArtefactReadingTheme.SEPIA
                    2 -> ArtefactReadingTheme.NIGHT
                    else -> ArtefactReadingTheme.DAY
                }
                ArtefactEnvironment.setReadingTheme(this, themeMode)
                applyThemeFilter()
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
            AlertDialog.Builder(this@ArtefactPdfReaderActivity)
                .setTitle("Bookmarks")
                .setItems(list.map { "পৃষ্ঠা ${it.pageIndex + 1} — ${it.label}" }.toTypedArray()) { _, i ->
                    loadPage(list[i].pageIndex)
                }
                .show()
        }
    }

    private fun showCommentsList() {
        val d = doc ?: return
        lifecycleScope.launch {
            val list = store.getPageNotes(d.id)
            if (list.isEmpty()) {
                Toast.makeText(this@ArtefactPdfReaderActivity, "কোনো কমেন্ট নেই", Toast.LENGTH_SHORT).show()
                return@launch
            }
            AlertDialog.Builder(this@ArtefactPdfReaderActivity)
                .setTitle("Comment List")
                .setItems(list.map { "পৃ. ${it.pageIndex + 1}: ${it.text}" }.toTypedArray()) { _, i ->
                    loadPage(list[i].pageIndex)
                }
                .show()
        }
    }

    private fun createStudyGuideFromDoc() {
        val d = doc ?: return
        lifecycleScope.launch {
            val bms = store.getBookmarks(d.id)
            val notes = store.getPageNotes(d.id)
            val body = buildString {
                appendLine("Bookmarked Pages: ${if (bms.isEmpty()) "None" else bms.joinToString { "p.${it.pageIndex + 1}" }}")
                appendLine()
                appendLine("Comments:")
                if (notes.isEmpty()) appendLine("None")
                else notes.forEach { appendLine("• p.${it.pageIndex + 1}: ${it.text}") }
            }
            store.saveDeskNote(ArtefactDeskNote(docId = d.id, title = "Study Guide: ${d.title}", body = body))
            Toast.makeText(this@ArtefactPdfReaderActivity, "Study guide saved to Desk!", Toast.LENGTH_SHORT).show()
        }
    }

    private fun saveCopyToShelf() {
        val d = doc ?: return
        val src = pdfFile ?: return
        lifecycleScope.launch {
            val copyFile = File(store.docsDir, "copy_${UUID.randomUUID().toString().take(8)}.pdf")
            runCatching { src.copyTo(copyFile, overwrite = true) }.onSuccess {
                store.registerGeneratedFile(
                    file = copyFile,
                    title = "${d.title} (Copy)",
                    author = d.author,
                    shelfId = d.shelfId,
                    format = ArtefactDocFormat.PDF,
                    sourceLabel = "Copy"
                )
                Toast.makeText(this@ArtefactPdfReaderActivity, "কপি লাইব্রেরিতে সংরক্ষিত!", Toast.LENGTH_SHORT).show()
            }.onFailure {
                Toast.makeText(this@ArtefactPdfReaderActivity, "কপি করা যায়নি", Toast.LENGTH_SHORT).show()
            }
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

    private fun showInPlaceTextEditor() {
        val d = doc ?: return
        val file = pdfFile ?: return
        lifecycleScope.launch {
            Toast.makeText(this@ArtefactPdfReaderActivity, "পৃষ্ঠার অনুচ্ছেদ লোড হচ্ছে…", Toast.LENGTH_SHORT).show()
            val extracted = DockyardPdfTextEditorEngine.extractTextBlocks(this@ArtefactPdfReaderActivity, file, currentPage)
            extracted.onFailure { e ->
                Toast.makeText(this@ArtefactPdfReaderActivity, "টেক্সট পড়া যায়নি: ${e.message}", Toast.LENGTH_LONG).show()
                return@launch
            }
            val blocks = extracted.getOrNull().orEmpty()
            if (blocks.isEmpty()) {
                Toast.makeText(this@ArtefactPdfReaderActivity, "এই পৃষ্ঠায় এডিটযোগ্য টেক্সট পাওয়া যায়নি", Toast.LENGTH_LONG).show()
                return@launch
            }
            val labels = blocks.mapIndexed { idx, b ->
                val preview = b.text.replace('\n', ' ').take(60)
                "${idx + 1}. $preview"
            }.toTypedArray()
            AlertDialog.Builder(this@ArtefactPdfReaderActivity)
                .setTitle("এডিট করার অনুচ্ছেদ বেছে নিন (পৃ. ${currentPage + 1})")
                .setItems(labels) { _, which ->
                    val target = blocks[which]
                    val input = EditText(this@ArtefactPdfReaderActivity).apply {
                        setText(target.text)
                        minLines = 3
                        setSelection(text.length)
                    }
                    AlertDialog.Builder(this@ArtefactPdfReaderActivity)
                        .setTitle("অনুচ্ছেদ সম্পাদনা")
                        .setView(input)
                        .setNegativeButton("বাতিল", null)
                        .setPositiveButton("সংরক্ষণ") { _, _ ->
                            val newText = input.text.toString()
                            if (newText.isBlank() || newText == target.text) return@setPositiveButton
                            lifecycleScope.launch {
                                val outFile = File(store.docsDir, "edited_${UUID.randomUUID().toString().take(8)}.pdf")
                                val res = DockyardPdfTextEditorEngine.applyParagraphEdits(
                                    context = this@ArtefactPdfReaderActivity,
                                    sourcePdf = file,
                                    edits = listOf(DockyardPdfTextEditorEngine.ParagraphEdit(block = target, newText = newText)),
                                    outputPdf = outFile
                                )
                                res.onSuccess {
                                    store.registerGeneratedFile(
                                        file = outFile,
                                        title = "${d.title} (Edited)",
                                        author = d.author,
                                        shelfId = d.shelfId,
                                        format = ArtefactDocFormat.PDF,
                                        sourceLabel = "In-Place Edit"
                                    )
                                    pdfFile = outFile
                                    loadPage(currentPage)
                                    Toast.makeText(this@ArtefactPdfReaderActivity, "সম্পাদিত PDF শেল্ফে সংরক্ষিত!", Toast.LENGTH_LONG).show()
                                }.onFailure { err ->
                                    Toast.makeText(this@ArtefactPdfReaderActivity, "সংরক্ষণ ব্যর্থ: ${err.message}", Toast.LENGTH_LONG).show()
                                }
                            }
                        }
                        .show()
                }
                .setNegativeButton("বন্ধ", null)
                .show()
        }
    }

    companion object {
        const val EXTRA_DOC_ID = "extra_artefact_doc_id"
        const val EXTRA_EDIT_TEXT_MODE = "extra_edit_text_mode"
    }
}
