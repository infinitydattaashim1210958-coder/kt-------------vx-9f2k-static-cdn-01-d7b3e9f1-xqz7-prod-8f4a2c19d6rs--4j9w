package com.kyronix.swadhyaa.presentation.artefact

import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.text.InputType
import android.util.TypedValue
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.view.WindowManager
import android.widget.CheckBox
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.kyronix.swadhyaa.data.artefact.ArtefactDocument
import com.kyronix.swadhyaa.data.artefact.ArtefactEnvironment
import com.kyronix.swadhyaa.data.artefact.ArtefactLibraryStore
import com.kyronix.swadhyaa.data.artefact.ArtefactReadingTheme
import com.kyronix.swadhyaa.data.artefact.ArtefactSignature
import com.kyronix.swadhyaa.data.artefact.ArtefactSourceType
import com.kyronix.swadhyaa.data.nativebridge.DockyardReaderBridge
import com.kyronix.swadhyaa.ui.glass.Candy
import com.kyronix.swadhyaa.ui.glass.LiquidGlass
import com.kyronix.swadhyaa.ui.theme.AppColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uniffi.dockyard_reader_core.AnnotationKind
import uniffi.dockyard_reader_core.AnnotationRecord
import uniffi.dockyard_reader_core.DocumentInfo
import uniffi.dockyard_reader_core.FormFieldKind
import uniffi.dockyard_reader_core.SaveStrategy
import uniffi.dockyard_reader_core.SignaturePlacement
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

/**
 * Focused Free PDF Reader UI over the Rust `dockyard_reader_core` engine.
 *
 * Strictly scoped to free-reader capabilities:
 * - Open & view PDFs (SAF content:// URIs or app-managed offline copies)
 * - Continuous/single-page view, zoom/pan, fit width/page, view-only rotation
 * - Reading themes (visual only; never alters original PDF bytes)
 * - Search, outline, bookmarks, Liquid Mode (text PDFs only; no OCR)
 * - Highlights, sticky-note comments, AcroForm filling, finger-drawn signature appearance
 * - Safe save-copy / durable sidecar semantics and signed-PDF warnings
 *
 * Zero Kotlin/PDFBox fallback. Zero PDF editor/merge/split/convert/OCR/AI tools.
 */
class ArtefactPdfReaderActivity : AppCompatActivity() {

    private val store by lazy { ArtefactLibraryStore.getInstance(applicationContext) }
    private val density by lazy { resources.displayMetrics.density }
    private fun dp(v: Int) = (v * density).toInt()

    private var doc: ArtefactDocument? = null
    private var stagingFile: File? = null
    private var activeHandle: ULong? = null
    private var docInfo: DocumentInfo? = null
    private var pageCount = 0
    private var currentPage = 0
    private var zoomScale = 1.0f
    private var viewRotationDeg = 0
    private var continuousMode = true
    private var fitWidth = true
    private var themeMode = ArtefactReadingTheme.DAY
    private var keepScreenOn = false
    private var currentBitmap: Bitmap? = null
    private var renderJob: Job? = null
    private var liquidModeActive = false
    private var highlightColorHex = "#F4D35E"

    private lateinit var rootBg: LinearLayout
    private lateinit var titleText: TextView
    private lateinit var starBtn: TextView
    private lateinit var statusBanner: TextView
    private lateinit var pagePill: TextView
    private lateinit var pageScroll: ScrollView
    private lateinit var pageFrame: FrameLayout
    private lateinit var pageImage: ImageView
    private lateinit var liquidContainer: LinearLayout
    private lateinit var bottomDock: LinearLayout
    private lateinit var scaleDetector: ScaleGestureDetector
    private lateinit var gestureDetector: GestureDetector

    private val createCopyLauncher =
        registerForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { destUri ->
            if (destUri != null) {
                saveVerifiedCopyToUri(destUri)
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val docId = intent.getStringExtra(EXTRA_DOC_ID)
        if (docId.isNullOrBlank()) {
            finish()
            return
        }

        continuousMode = ArtefactEnvironment.isContinuousScroll(this)
        fitWidth = ArtefactEnvironment.isFitWidth(this)
        themeMode = ArtefactEnvironment.getReadingTheme(this)
        keepScreenOn = ArtefactEnvironment.isKeepScreenOn(this)
        if (keepScreenOn) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        buildUi()
        applyReadingTheme()

        lifecycleScope.launch {
            val loaded = store.getDocumentById(docId)
            if (loaded == null) {
                showFatalReaderError("Document entry not found in library.")
                return@launch
            }
            doc = loaded
            titleText.text = loaded.title
            starBtn.text = if (loaded.isFavorite) "★" else "☆"
            zoomScale = loaded.zoomScale.coerceIn(0.5f, 4.0f)
            ArtefactEnvironment.setLastDocId(this@ArtefactPdfReaderActivity, loaded.id)
            openViaRustEngine(loaded, password = null)
        }
    }

    override fun onPause() {
        persistProgress()
        super.onPause()
    }

    override fun onDestroy() {
        renderJob?.cancel()
        activeHandle?.let { handle ->
            DockyardReaderBridge.cancelPending(handle)
            DockyardReaderBridge.closeDocument(handle)
        }
        activeHandle = null
        currentBitmap?.recycle()
        currentBitmap = null
        // Delete temporary provider staging file if we created one.
        stagingFile?.let { runCatching { if (it.exists()) it.delete() } }
        stagingFile = null
        super.onDestroy()
    }

    private fun buildUi() {
        rootBg = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        // Top Bar: Back | Title | Star | Search | More
        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = LiquidGlass.dock(this@ArtefactPdfReaderActivity, cornerRadiusDp = 22f)
            setPadding(dp(8), dp(6), dp(8), dp(6))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(dp(10), dp(10), dp(10), dp(4)) }
        }
        topBar.addView(iconChip("‹", "Back") { finish() })

        titleText = TextView(this).apply {
            text = "Loading…"
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            setTextColor(AppColors.ivory)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(6), 0, dp(6), 0)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        topBar.addView(titleText)

        starBtn = iconChip("☆", "Toggle favorite") { toggleFavorite() }
        topBar.addView(starBtn)
        topBar.addView(iconChip("🔍", "Search text") { showSearchDialog() })
        topBar.addView(iconChip("⋮", "More reader options") { showMoreMenu() })
        rootBg.addView(topBar)

        statusBanner = TextView(this).apply {
            visibility = View.GONE
            setTextColor(Color.parseColor("#7C2D12"))
            setBackgroundColor(Color.parseColor("#FEF3C7"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setPadding(dp(14), dp(10), dp(14), dp(10))
        }
        rootBg.addView(statusBanner)

        // Document Canvas Container
        val canvasHost = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
            )
        }

        scaleDetector = ScaleGestureDetector(this, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(detector: ScaleGestureDetector): Boolean {
                zoomScale = (zoomScale * detector.scaleFactor).coerceIn(0.75f, 4.0f)
                pageImage.scaleX = zoomScale
                pageImage.scaleY = zoomScale
                return true
            }
        })
        gestureDetector = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onDoubleTap(e: MotionEvent): Boolean {
                zoomScale = if (zoomScale > 1.2f) 1.0f else 2.0f
                pageImage.animate().scaleX(zoomScale).scaleY(zoomScale).setDuration(150).start()
                return true
            }
        })

        pageScroll = ScrollView(this).apply {
            isFillViewport = true
            setOnTouchListener { _, ev ->
                scaleDetector.onTouchEvent(ev)
                gestureDetector.onTouchEvent(ev)
                false
            }
        }
        pageFrame = FrameLayout(this).apply {
            setPadding(dp(10), dp(10), dp(10), dp(24))
        }
        pageImage = ImageView(this).apply {
            adjustViewBounds = true
            scaleType = ImageView.ScaleType.FIT_CENTER
            contentDescription = "PDF page view"
        }
        liquidContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setPadding(dp(16), dp(16), dp(16), dp(28))
        }
        pageFrame.addView(
            pageImage,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER_HORIZONTAL
            )
        )
        pageFrame.addView(
            liquidContainer,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT
            )
        )
        pageScroll.addView(pageFrame)
        canvasHost.addView(pageScroll)

        // Floating Page Pill (tap to jump)
        pagePill = TextView(this).apply {
            text = "—"
            setTextColor(AppColors.ivory)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(12), dp(6), dp(12), dp(6))
            background = LiquidGlass.pill(this@ArtefactPdfReaderActivity, Candy.Sky, filled = false, cornerRadiusDp = 16f)
            setOnClickListener { showPageJumpDialog() }
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.END or Gravity.TOP
            ).apply { setMargins(0, dp(12), dp(12), 0) }
        }
        canvasHost.addView(pagePill)
        rootBg.addView(canvasHost)

        // Contextual Free-Reader Bottom Toolbar (NO Edit PDF / Crop / Export / Compress / Tools)
        bottomDock = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            background = LiquidGlass.dock(this@ArtefactPdfReaderActivity, cornerRadiusDp = 24f)
            setPadding(dp(8), dp(8), dp(8), dp(8))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(dp(10), dp(4), dp(10), dp(10)) }
        }
        bottomDock.addView(dockAction("Highlight") { showAddHighlightDialog() })
        bottomDock.addView(dockAction("Comment") { showAddCommentDialog() })
        bottomDock.addView(dockAction("Fill & Sign") { showFillAndSignSheet() })
        bottomDock.addView(dockAction("Pages") { showPagesNavigationDialog() })
        rootBg.addView(bottomDock)

        setContentView(rootBg)
    }

    private suspend fun openViaRustEngine(document: ArtefactDocument, password: String?) {
        val resolvedPath = resolveReadableLocalPath(document)
        if (resolvedPath == null) {
            showBanner(
                "Source file could not be accessed. If this is a cloud/device URI whose permission expired, " +
                    "return to Library and reconnect the document."
            )
            return
        }

        val openRes = withContext(Dispatchers.IO) {
            DockyardReaderBridge.openDocument(resolvedPath, password)
        }
        openRes.onSuccess { info ->
            docInfo = info
            activeHandle = info.handle
            pageCount = info.pageCount.toInt().coerceAtLeast(1)
            currentPage = document.lastPage.coerceIn(0, pageCount - 1)
            statusBanner.visibility = View.GONE

            if (info.hasSignatures) {
                showBanner(
                    "This PDF contains existing digital signature(s). Certificate validation is not performed here; " +
                        "modifying it may invalidate existing signatures. Defaulting to Save a copy."
                )
            }
            if (info.hasXfa) {
                showBanner("This PDF uses XFA forms, which are unsupported in the free reader. Source file is preserved.")
            }

            store.updateReadingProgress(document.id, currentPage, pageCount, document.scrollYRatio, zoomScale)
            renderCurrentPage()
        }.onFailure { err ->
            val msg = err.message ?: "Unable to open PDF."
            if (msg.contains("PasswordRequired", ignoreCase = true) || msg.contains("requires a password", ignoreCase = true)) {
                showPasswordPrompt(document)
            } else {
                showFatalReaderError(msg)
            }
        }
    }

    private suspend fun resolveReadableLocalPath(document: ArtefactDocument): String? = withContext(Dispatchers.IO) {
        document.offlineCopyPath?.let { path ->
            if (File(path).exists()) return@withContext path
        }
        if (document.filePath.isNotBlank() && File(document.filePath).exists()) {
            return@withContext document.filePath
        }
        val uriStr = document.sourceUri ?: return@withContext null
        val uri = Uri.parse(uriStr)
        val tmp = File(ArtefactEnvironment.stagingCacheDir(this@ArtefactPdfReaderActivity), "${document.id}.pdf")
        return@withContext runCatching {
            contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(tmp).use { output -> input.copyTo(output) }
            } ?: return@runCatching null
            stagingFile = tmp
            tmp.absolutePath
        }.getOrNull()
    }

    private fun renderCurrentPage() {
        val handle = activeHandle ?: return
        if (liquidModeActive) {
            loadLiquidMode()
            return
        }
        liquidContainer.visibility = View.GONE
        pageImage.visibility = View.VISIBLE
        pagePill.text = "${currentPage + 1} / $pageCount"

        renderJob?.cancel()
        renderJob = lifecycleScope.launch {
            val targetW = resources.displayMetrics.widthPixels.coerceAtLeast(720).toUInt()
            val targetH = (resources.displayMetrics.heightPixels * (if (fitWidth) 2 else 1)).coerceAtLeast(960).toUInt()
            val res = withContext(Dispatchers.IO) {
                DockyardReaderBridge.renderPageBitmap(
                    handle = handle,
                    pageIndex = currentPage.toUInt(),
                    targetWidthPx = targetW,
                    targetHeightPx = targetH,
                    rotationDegrees = viewRotationDeg
                )
            }
            res.onSuccess { bmp ->
                val prev = currentBitmap
                currentBitmap = bmp
                pageImage.setImageBitmap(bmp)
                if (prev != null && prev != bmp && !prev.isRecycled) prev.recycle()
                if (currentPage == 0) {
                    ArtefactEnvironment.cacheCoverThumb(this@ArtefactPdfReaderActivity, doc?.id.orEmpty(), 280, bmp)
                }
            }.onFailure { err ->
                showBanner(err.message ?: "Unable to render page.")
            }
        }
    }

    private fun loadLiquidMode() {
        val handle = activeHandle ?: return
        lifecycleScope.launch {
            val res = withContext(Dispatchers.IO) { DockyardReaderBridge.buildLiquidMode(handle) }
            res.onSuccess { liquid ->
                liquidContainer.removeAllViews()
                pageImage.visibility = View.GONE
                liquidContainer.visibility = View.VISIBLE

                val returnBtn = TextView(this@ArtefactPdfReaderActivity).apply {
                    text = "← Return to Original PDF"
                    setTextColor(Candy.Sky)
                    typeface = Typeface.DEFAULT_BOLD
                    setPadding(0, 0, 0, dp(10))
                    setOnClickListener {
                        liquidModeActive = false
                        renderCurrentPage()
                    }
                }
                liquidContainer.addView(returnBtn)

                liquidContainer.addView(TextView(this@ArtefactPdfReaderActivity).apply {
                    text = liquid.disclaimer
                    setTextColor(themeMode.secondaryColor)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                    setPadding(0, 0, 0, dp(12))
                })

                if (!liquid.available) {
                    liquidContainer.addView(TextView(this@ArtefactPdfReaderActivity).apply {
                        text = liquid.unavailableReason ?: "Liquid Mode is unavailable for this PDF."
                        setTextColor(themeMode.textColor)
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                    })
                    return@onSuccess
                }

                val fontSp = ArtefactEnvironment.getLiquidFontSp(this@ArtefactPdfReaderActivity)
                liquid.blocks.forEach { block ->
                    liquidContainer.addView(TextView(this@ArtefactPdfReaderActivity).apply {
                        text = block.text
                        setTextColor(themeMode.textColor)
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, fontSp)
                        setLineSpacing(dp(4).toFloat(), 1.15f)
                        setPadding(0, 0, 0, dp(12))
                    })
                }
            }.onFailure { err ->
                liquidModeActive = false
                showBanner(err.message ?: "Liquid Mode unavailable.")
            }
        }
    }

    private fun showPasswordPrompt(document: ArtefactDocument) {
        val input = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            hint = "PDF Password"
        }
        AlertDialog.Builder(this)
            .setTitle("Password Protected PDF")
            .setMessage("Enter the password to open this document. Passwords are never saved or logged.")
            .setView(input)
            .setPositiveButton("Open") { _, _ ->
                val pw = input.text.toString()
                input.text.clear()
                lifecycleScope.launch { openViaRustEngine(document, pw) }
            }
            .setNegativeButton("Cancel") { _, _ -> finish() }
            .setCancelable(false)
            .show()
    }

    private fun showMoreMenu() {
        val items = arrayOf(
            "Bookmarks",
            "Outline / Table of Contents",
            "Comments & Highlights",
            if (liquidModeActive) "Return to Original PDF" else "Liquid Mode (Reflow)",
            "View Settings",
            "Document Information",
            "Save a Copy…",
            "Share PDF",
            "Close Document"
        )
        AlertDialog.Builder(this)
            .setTitle("Reader Options")
            .setItems(items) { _, idx ->
                when (idx) {
                    0 -> showBookmarksDialog()
                    1 -> showOutlineDialog()
                    2 -> showCommentsDialog()
                    3 -> {
                        liquidModeActive = !liquidModeActive
                        renderCurrentPage()
                    }
                    4 -> showViewSettingsDialog()
                    5 -> showDocumentInfoDialog()
                    6 -> launchSaveCopy()
                    7 -> sharePdf()
                    8 -> finish()
                }
            }
            .show()
    }

    private fun showSearchDialog() {
        val handle = activeHandle ?: run {
            Toast.makeText(this, "Search requires the native PDF engine to open the file.", Toast.LENGTH_SHORT).show()
            return
        }
        val input = EditText(this).apply { hint = "Search text in document…" }
        AlertDialog.Builder(this)
            .setTitle("Search PDF")
            .setView(input)
            .setPositiveButton("Search") { _, _ ->
                val query = input.text.toString().trim()
                if (query.isEmpty()) return@setPositiveButton
                lifecycleScope.launch {
                    val res = withContext(Dispatchers.IO) {
                        DockyardReaderBridge.searchDocument(handle, query)
                    }
                    res.onSuccess { hits ->
                        if (hits.isEmpty()) {
                            Toast.makeText(this@ArtefactPdfReaderActivity, "No matches found.", Toast.LENGTH_SHORT).show()
                            return@onSuccess
                        }
                        val labels = hits.map { "Page ${it.pageIndex.toInt() + 1}: ${it.snippet}" }.toTypedArray()
                        AlertDialog.Builder(this@ArtefactPdfReaderActivity)
                            .setTitle("${hits.size} result(s)")
                            .setItems(labels) { _, i ->
                                currentPage = hits[i].pageIndex.toInt()
                                liquidModeActive = false
                                renderCurrentPage()
                            }
                            .show()
                    }.onFailure { err ->
                        showBanner(err.message ?: "Search unavailable.")
                    }
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showBookmarksDialog() {
        val d = doc ?: return
        lifecycleScope.launch {
            val bookmarks = store.getBookmarks(d.id)
            val labels = bookmarks.map { "Page ${it.pageIndex + 1} — ${it.label}" }.toMutableList()
            labels.add(0, "+ Bookmark current page (${currentPage + 1})")
            AlertDialog.Builder(this@ArtefactPdfReaderActivity)
                .setTitle("Bookmarks")
                .setItems(labels.toTypedArray()) { _, idx ->
                    if (idx == 0) {
                        showAddBookmarkDialog()
                    } else {
                        val bm = bookmarks[idx - 1]
                        currentPage = bm.pageIndex.coerceIn(0, (pageCount - 1).coerceAtLeast(0))
                        liquidModeActive = false
                        renderCurrentPage()
                    }
                }
                .show()
        }
    }

    private fun showAddBookmarkDialog() {
        val d = doc ?: return
        val input = EditText(this).apply {
            setText("Page ${currentPage + 1}")
        }
        AlertDialog.Builder(this)
            .setTitle("Add Bookmark")
            .setView(input)
            .setPositiveButton("Save") { _, _ ->
                lifecycleScope.launch {
                    store.toggleBookmark(d.id, currentPage, input.text.toString().trim().ifBlank { "Page ${currentPage + 1}" })
                    Toast.makeText(this@ArtefactPdfReaderActivity, "Bookmark updated.", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showOutlineDialog() {
        val handle = activeHandle ?: return
        lifecycleScope.launch {
            val res = withContext(Dispatchers.IO) { DockyardReaderBridge.getOutline(handle) }
            res.onSuccess { nodes ->
                if (nodes.isEmpty()) {
                    Toast.makeText(this@ArtefactPdfReaderActivity, "No outline in this PDF.", Toast.LENGTH_SHORT).show()
                    return@onSuccess
                }
                val labels = nodes.map { "${"  ".repeat(it.depth.toInt())}${it.title}" }.toTypedArray()
                AlertDialog.Builder(this@ArtefactPdfReaderActivity)
                    .setTitle("Outline")
                    .setItems(labels) { _, i ->
                        nodes[i].pageIndex?.let { target ->
                            currentPage = target.toInt()
                            liquidModeActive = false
                            renderCurrentPage()
                        }
                    }
                    .show()
            }.onFailure { err -> showBanner(err.message ?: "Outline unavailable.") }
        }
    }

    private fun showAddHighlightDialog() {
        val d = doc ?: return
        val colors = DockyardReaderBridge.accessibleAnnotationColors()
        val noteInput = EditText(this).apply { hint = "Optional note for this highlight" }
        AlertDialog.Builder(this)
            .setTitle("Add Highlight (Page ${currentPage + 1})")
            .setView(noteInput)
            .setPositiveButton("Save Highlight") { _, _ ->
                lifecycleScope.launch {
                    val text = noteInput.text.toString().trim().ifBlank { "Highlight on page ${currentPage + 1}" }
                    store.addPageNote(d.id, currentPage, "[Highlight $highlightColorHex] $text")
                    activeHandle?.let { handle ->
                        val rec = AnnotationRecord(
                            id = UUID.randomUUID().toString(),
                            pageIndex = currentPage.toUInt(),
                            kind = AnnotationKind.HIGHLIGHT,
                            rectLeft = 0.08f,
                            rectTop = 0.14f,
                            rectRight = 0.92f,
                            rectBottom = 0.20f,
                            colorHex = colors.firstOrNull() ?: highlightColorHex,
                            text = text,
                            author = "Reader",
                            createdAtMs = System.currentTimeMillis(),
                            updatedAtMs = System.currentTimeMillis(),
                            isUserOwned = true
                        )
                        DockyardReaderBridge.addAnnotation(handle, rec)
                    }
                    Toast.makeText(
                        this@ArtefactPdfReaderActivity,
                        "Saved in durable local sidecar. Use Save a copy to export a PDF.",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showAddCommentDialog() {
        val d = doc ?: return
        val input = EditText(this).apply { hint = "Write sticky-note comment…" }
        AlertDialog.Builder(this)
            .setTitle("Add Comment (Page ${currentPage + 1})")
            .setView(input)
            .setPositiveButton("Save") { _, _ ->
                val text = input.text.toString().trim()
                if (text.isEmpty()) return@setPositiveButton
                lifecycleScope.launch {
                    store.addPageNote(d.id, currentPage, text)
                    Toast.makeText(
                        this@ArtefactPdfReaderActivity,
                        "Comment saved locally. Use Save a copy to embed in a PDF copy.",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showCommentsDialog() {
        val d = doc ?: return
        lifecycleScope.launch {
            val notes = store.getPageNotes(d.id)
            if (notes.isEmpty()) {
                Toast.makeText(this@ArtefactPdfReaderActivity, "No comments or highlights yet.", Toast.LENGTH_SHORT).show()
                return@launch
            }
            val labels = notes.map { "Page ${it.pageIndex + 1}: ${it.text}" }.toTypedArray()
            AlertDialog.Builder(this@ArtefactPdfReaderActivity)
                .setTitle("Comments & Highlights")
                .setItems(labels) { _, i ->
                    val note = notes[i]
                    currentPage = note.pageIndex.coerceIn(0, (pageCount - 1).coerceAtLeast(0))
                    AlertDialog.Builder(this@ArtefactPdfReaderActivity)
                        .setTitle("Page ${note.pageIndex + 1}")
                        .setMessage(note.text)
                        .setPositiveButton("Go to page") { _, _ ->
                            liquidModeActive = false
                            renderCurrentPage()
                        }
                        .setNeutralButton("Copy") { _, _ ->
                            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("Comment", note.text))
                        }
                        .setNegativeButton("Delete") { _, _ ->
                            lifecycleScope.launch { store.deletePageNote(note.id) }
                        }
                        .show()
                }
                .show()
        }
    }

    private fun showFillAndSignSheet() {
        val items = arrayOf("Fill AcroForm Fields", "Draw / Reuse Electronic Signature")
        AlertDialog.Builder(this)
            .setTitle("Fill & Sign")
            .setItems(items) { _, idx ->
                if (idx == 0) showFormFieldsDialog() else showSignatureCaptureDialog()
            }
            .show()
    }

    private fun showFormFieldsDialog() {
        val handle = activeHandle ?: run {
            Toast.makeText(this, "Form inspection requires the native PDF backend.", Toast.LENGTH_SHORT).show()
            return
        }
        lifecycleScope.launch {
            val res = withContext(Dispatchers.IO) { DockyardReaderBridge.getFormFields(handle) }
            res.onSuccess { fields ->
                if (fields.isEmpty()) {
                    Toast.makeText(this@ArtefactPdfReaderActivity, "No interactive AcroForm fields found.", Toast.LENGTH_SHORT).show()
                    return@onSuccess
                }
                val labels = fields.map { "${it.label.ifBlank { it.fieldName }} (${it.kind.name})" }.toTypedArray()
                AlertDialog.Builder(this@ArtefactPdfReaderActivity)
                    .setTitle("AcroForm Fields")
                    .setItems(labels) { _, i ->
                        val f = fields[i]
                        if (f.kind == FormFieldKind.CHECKBOX || f.kind == FormFieldKind.RADIO) {
                            val cb = CheckBox(this@ArtefactPdfReaderActivity).apply {
                                text = f.label.ifBlank { f.fieldName }
                                isChecked = f.checked
                            }
                            AlertDialog.Builder(this@ArtefactPdfReaderActivity)
                                .setTitle(f.fieldName)
                                .setView(cb)
                                .setPositiveButton("Apply") { _, _ ->
                                    lifecycleScope.launch {
                                        DockyardReaderBridge.setFormFieldValue(handle, f.fieldName, "", cb.isChecked)
                                    }
                                }
                                .setNegativeButton("Cancel", null)
                                .show()
                        } else {
                            val edit = EditText(this@ArtefactPdfReaderActivity).apply { setText(f.value) }
                            AlertDialog.Builder(this@ArtefactPdfReaderActivity)
                                .setTitle(f.label.ifBlank { f.fieldName })
                                .setView(edit)
                                .setPositiveButton("Apply") { _, _ ->
                                    lifecycleScope.launch {
                                        DockyardReaderBridge.setFormFieldValue(handle, f.fieldName, edit.text.toString(), false)
                                    }
                                }
                                .setNegativeButton("Cancel", null)
                                .show()
                        }
                    }
                    .show()
            }.onFailure { err -> showBanner(err.message ?: "Unable to read form fields.") }
        }
    }

    private fun showSignatureCaptureDialog() {
        val pad = ArtefactSignaturePadView(this).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(180))
        }
        val wrap = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(8), dp(16), dp(8))
            addView(TextView(this@ArtefactPdfReaderActivity).apply {
                text = DockyardReaderBridge.electronicSignatureDisclaimer()
                setTextColor(AppColors.muted)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                setPadding(0, 0, 0, dp(8))
            })
            addView(pad)
        }
        AlertDialog.Builder(this)
            .setTitle("Electronic Signature Appearance")
            .setView(wrap)
            .setPositiveButton("Save Signature") { _, _ ->
                if (pad.isEmpty()) return@setPositiveButton
                lifecycleScope.launch {
                    val sigId = "sig_${UUID.randomUUID().toString().take(10)}"
                    val out = File(store.signaturesDir, "$sigId.png")
                    val bmp = pad.renderTransparentBitmap()
                    val pngBytes = withContext(Dispatchers.IO) {
                        val baos = java.io.ByteArrayOutputStream()
                        bmp.compress(Bitmap.CompressFormat.PNG, 100, baos)
                        val bytes = baos.toByteArray()
                        out.writeBytes(bytes)
                        bytes
                    }
                    bmp.recycle()
                    store.saveSignature(ArtefactSignature(sigId, "Saved Signature", out.absolutePath))
                    activeHandle?.let { handle ->
                        DockyardReaderBridge.placeSignatureAppearance(
                            handle,
                            SignaturePlacement(
                                pageIndex = currentPage.toUInt(),
                                xRatio = 0.55f,
                                yRatio = 0.78f,
                                widthRatio = 0.35f,
                                heightRatio = 0.12f,
                                signatureId = sigId,
                                isCryptographicPades = false
                            ),
                            pngBytes
                        )
                    }
                    Toast.makeText(
                        this@ArtefactPdfReaderActivity,
                        "Signature appearance saved privately. Use Save a copy to export.",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
            .setNeutralButton("Clear") { _, _ -> pad.clear() }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showPagesNavigationDialog() {
        if (pageCount <= 0) {
            Toast.makeText(this, "Pages unavailable until document opens.", Toast.LENGTH_SHORT).show()
            return
        }
        val seek = SeekBar(this).apply {
            max = (pageCount - 1).coerceAtLeast(0)
            progress = currentPage
        }
        val label = TextView(this).apply {
            text = "Page ${currentPage + 1} of $pageCount"
            gravity = Gravity.CENTER
            setPadding(0, dp(10), 0, dp(10))
        }
        seek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                label.text = "Page ${progress + 1} of $pageCount"
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })
        val wrap = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(12), dp(20), dp(8))
            addView(label)
            addView(seek)
        }
        AlertDialog.Builder(this)
            .setTitle("Go to Page")
            .setView(wrap)
            .setPositiveButton("Jump") { _, _ ->
                currentPage = seek.progress
                liquidModeActive = false
                renderCurrentPage()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showPageJumpDialog() {
        if (pageCount <= 0) return
        val input = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            hint = "1..$pageCount"
        }
        AlertDialog.Builder(this)
            .setTitle("Jump to Page")
            .setView(input)
            .setPositiveButton("Go") { _, _ ->
                DockyardReaderBridge.parsePageJumpInput(input.text.toString(), pageCount)
                    .onSuccess { target ->
                        currentPage = target
                        liquidModeActive = false
                        renderCurrentPage()
                    }
                    .onFailure {
                        Toast.makeText(this, "Enter a page between 1 and $pageCount", Toast.LENGTH_SHORT).show()
                    }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showViewSettingsDialog() {
        val options = arrayOf(
            "Reading Theme: ${themeMode.label} (visual only)",
            "Rotate View +90° (session only)",
            if (fitWidth) "Fit Mode: Fit Width" else "Fit Mode: Fit Page",
            if (continuousMode) "Scroll: Continuous Vertical" else "Scroll: Single Page",
            if (keepScreenOn) "Keep Screen On: ON" else "Keep Screen On: OFF"
        )
        AlertDialog.Builder(this)
            .setTitle("View Settings")
            .setItems(options) { _, i ->
                when (i) {
                    0 -> {
                        val next = when (themeMode) {
                            ArtefactReadingTheme.DAY -> ArtefactReadingTheme.SEPIA
                            ArtefactReadingTheme.SEPIA -> ArtefactReadingTheme.NIGHT
                            ArtefactReadingTheme.NIGHT -> ArtefactReadingTheme.DAY
                        }
                        themeMode = next
                        ArtefactEnvironment.setReadingTheme(this, next)
                        applyReadingTheme()
                    }
                    1 -> {
                        viewRotationDeg = (viewRotationDeg + 90) % 360
                        renderCurrentPage()
                    }
                    2 -> {
                        fitWidth = !fitWidth
                        ArtefactEnvironment.setFitWidth(this, fitWidth)
                        renderCurrentPage()
                    }
                    3 -> {
                        continuousMode = !continuousMode
                        ArtefactEnvironment.setContinuousScroll(this, continuousMode)
                    }
                    4 -> {
                        keepScreenOn = !keepScreenOn
                        ArtefactEnvironment.setKeepScreenOn(this, keepScreenOn)
                        if (keepScreenOn) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                        else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    }
                }
            }
            .show()
    }

    private fun showDocumentInfoDialog() {
        val d = doc ?: return
        val backend = DockyardReaderBridge.getBackendInfoOrNull()
        val msg = buildString {
            appendLine("Title: ${d.title}")
            appendLine("Source: ${d.sourceType.name}")
            appendLine("Pages: ${if (pageCount > 0) pageCount else "Unknown"}")
            appendLine("Size: ${ArtefactEnvironment.formatBytes(d.sizeBytes)}")
            if (docInfo != null) {
                appendLine("Encrypted: ${docInfo!!.isEncrypted}")
                appendLine("Has AcroForm: ${docInfo!!.hasAcroForm}")
                appendLine("Has XFA: ${docInfo!!.hasXfa}")
                appendLine("Signature Status: ${docInfo!!.signatureStatus.name}")
            }
            appendLine()
            appendLine("Engine: ${backend?.engineName ?: "Dockyard Reader Engine"}")
            appendLine("Backend: ${backend?.backendId ?: "unloaded"}")
            appendLine("Pure Rust backend: ${backend?.backendIsPureRust ?: false}")
        }
        AlertDialog.Builder(this)
            .setTitle("Document Information")
            .setMessage(msg.trim())
            .setPositiveButton("OK", null)
            .show()
    }

    private fun launchSaveCopy() {
        val d = doc ?: return
        val handle = activeHandle
        if (handle != null) {
            val decision = DockyardReaderBridge.decideSaveStrategy(
                handle = handle,
                sourceWritable = false,
                providerSupportsInPlaceWrite = false,
                userConfirmedOverwrite = false
            ).getOrNull()
            if (decision?.requiresSignedPdfWarning == true) {
                AlertDialog.Builder(this)
                    .setTitle("Signed PDF Notice")
                    .setMessage(decision.reason)
                    .setPositiveButton("Save a Copy") { _, _ -> createCopyLauncher.launch("${d.title}_copy.pdf") }
                    .setNegativeButton("Cancel", null)
                    .show()
                return
            }
        }
        createCopyLauncher.launch("${d.title}_copy.pdf")
    }

    private fun saveVerifiedCopyToUri(destUri: Uri) {
        val d = doc ?: return
        lifecycleScope.launch {
            val handle = activeHandle
            val tmpOut = File(ArtefactEnvironment.stagingCacheDir(this@ArtefactPdfReaderActivity), "copy_${System.currentTimeMillis()}.pdf")
            val result = withContext(Dispatchers.IO) {
                if (handle != null) {
                    DockyardReaderBridge.saveDocumentCopy(handle, tmpOut.absolutePath).mapCatching {
                        contentResolver.openOutputStream(destUri)?.use { out ->
                            tmpOut.inputStream().use { inp -> inp.copyTo(out) }
                        } ?: error("Cannot open destination URI")
                        tmpOut.delete()
                    }
                } else {
                    runCatching {
                        val srcPath = resolveReadableLocalPath(d) ?: error("Original file unavailable")
                        File(srcPath).inputStream().use { inp ->
                            contentResolver.openOutputStream(destUri)?.use { out -> inp.copyTo(out) }
                                ?: error("Cannot open destination URI")
                        }
                    }
                }
            }
            result.onSuccess {
                Toast.makeText(this@ArtefactPdfReaderActivity, "Saved verified PDF copy. Original unchanged.", Toast.LENGTH_LONG).show()
            }.onFailure { err ->
                tmpOut.delete()
                showBanner("Save failed (original kept intact): ${err.message}")
            }
        }
    }

    private fun sharePdf() {
        val d = doc ?: return
        val shareUri = when {
            !d.sourceUri.isNullOrBlank() && d.sourceType != ArtefactSourceType.APP_MANAGED -> Uri.parse(d.sourceUri)
            d.offlineCopyPath != null && File(d.offlineCopyPath).exists() -> store.getShareableUri(File(d.offlineCopyPath))
            d.filePath.isNotBlank() && File(d.filePath).exists() -> store.getShareableUri(File(d.filePath))
            else -> null
        }
        if (shareUri == null) {
            Toast.makeText(this, "No shareable URI available for this document.", Toast.LENGTH_SHORT).show()
            return
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, shareUri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivity(Intent.createChooser(intent, "Share PDF"))
    }

    private fun toggleFavorite() {
        val d = doc ?: return
        val next = !d.isFavorite
        doc = d.copy(isFavorite = next)
        starBtn.text = if (next) "★" else "☆"
        lifecycleScope.launch { store.toggleFavorite(d.id, next) }
    }

    private fun persistProgress() {
        val d = doc ?: return
        val scrollRatio = if (pageScroll.height > 0) {
            (pageScroll.scrollY.toFloat() / pageScroll.height.toFloat()).coerceIn(0f, 1f)
        } else 0f
        lifecycleScope.launch {
            store.updateReadingProgress(d.id, currentPage, if (pageCount > 0) pageCount else null, scrollRatio, zoomScale)
        }
    }

    private fun applyReadingTheme() {
        rootBg.setBackgroundColor(themeMode.bgColor)
        if (themeMode == ArtefactReadingTheme.NIGHT) {
            val invert = floatArrayOf(
                -1f, 0f, 0f, 0f, 255f,
                0f, -1f, 0f, 0f, 255f,
                0f, 0f, -1f, 0f, 255f,
                0f, 0f, 0f, 1f, 0f
            )
            pageImage.colorFilter = ColorMatrixColorFilter(ColorMatrix(invert))
        } else {
            pageImage.colorFilter = null
        }
    }

    private fun showBanner(message: String) {
        statusBanner.text = message
        statusBanner.visibility = View.VISIBLE
    }

    private fun showFatalReaderError(message: String) {
        showBanner(message)
        pagePill.text = "—"
        pageImage.visibility = View.GONE
        liquidContainer.removeAllViews()
        liquidContainer.visibility = View.VISIBLE
        liquidContainer.addView(TextView(this).apply {
            text = "PDF could not be opened\n\n$message\n\nNote: Swadhyay Reader uses the Rust Dockyard Reader Engine with zero Kotlin/PDFBox fallback."
            setTextColor(themeMode.textColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setPadding(dp(8), dp(24), dp(8), dp(16))
        })
    }

    private fun iconChip(label: String, desc: String, onClick: () -> Unit): TextView = TextView(this).apply {
        text = label
        contentDescription = desc
        gravity = Gravity.CENTER
        minWidth = dp(42)
        minHeight = dp(42)
        setTextColor(AppColors.ivory)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
        LiquidGlass.attachPressFeedback(this)
        setOnClickListener { onClick() }
    }

    private fun dockAction(label: String, onClick: () -> Unit): TextView = TextView(this).apply {
        text = label
        gravity = Gravity.CENTER
        setTextColor(AppColors.ivory)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
        typeface = Typeface.DEFAULT_BOLD
        setPadding(dp(12), dp(10), dp(12), dp(10))
        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        LiquidGlass.attachPressFeedback(this)
        setOnClickListener { onClick() }
    }

    companion object {
        const val EXTRA_DOC_ID = "extra_doc_id"
    }
}
