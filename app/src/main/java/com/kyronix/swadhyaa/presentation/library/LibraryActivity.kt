package com.kyronix.swadhyaa.presentation.library

import android.app.AlertDialog
import android.content.Intent
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import com.kyronix.swadhyaa.data.artefact.ArtefactDocFormat
import com.kyronix.swadhyaa.data.artefact.ArtefactDocument
import com.kyronix.swadhyaa.data.artefact.ArtefactLibraryStore
import com.kyronix.swadhyaa.data.artefact.ArtefactOpenBook
import com.kyronix.swadhyaa.data.artefact.ArtefactOpenBooksClient
import com.kyronix.swadhyaa.data.artefact.ArtefactPdfEngine
import com.kyronix.swadhyaa.data.artefact.ArtefactShelf
import com.kyronix.swadhyaa.data.repository.LibraryBookInfo
import com.kyronix.swadhyaa.data.repository.LibraryBookStatus
import com.kyronix.swadhyaa.data.repository.LibraryBookWithStatus
import com.kyronix.swadhyaa.presentation.artefact.ArtefactDeskActivity
import com.kyronix.swadhyaa.presentation.artefact.ArtefactDocReaderActivity
import com.kyronix.swadhyaa.presentation.artefact.ArtefactPdfReaderActivity
import com.kyronix.swadhyaa.presentation.artefact.ArtefactPdfToolsActivity
import com.kyronix.swadhyaa.data.artefact.ArtefactEnvironment
import com.kyronix.swadhyaa.ui.glass.ArtefactGlassSettings
import com.kyronix.swadhyaa.ui.glass.Candy
import com.kyronix.swadhyaa.ui.glass.LiquidGlass
import com.kyronix.swadhyaa.ui.glass.Tone
import com.kyronix.swadhyaa.ui.icons.SwadhyayIcons
import com.kyronix.swadhyaa.ui.theme.AppColors
import com.kyronix.swadhyaa.ui.theme.GlowBox
import android.widget.ImageView
import kotlinx.coroutines.launch
import java.io.File

/**
 * Unified Digital Library hub combining:
 * 1. Artefact Offline Library Shelf (import PDF/DOCX/MD/TXT/CSV/HTML/Images, folders, search, progress, favorites)
 * 2. Swadhyay Downloadable Catalog (existing html / db / rabindra books preserved 100%)
 * 3. World Open Books (70,000+ free public-domain books via Project Gutenberg / Gutendex, one-tap offline save)
 * 4. Artefact PDF Tools & Study Desk (merge, split, organize, rotate, scan->PDF, sign, notes, to-do, voice, photo notes)
 */
class LibraryActivity : AppCompatActivity() {

    private enum class MainTab(val label: String) {
        SHELF("আমার শেল্ফ"),
        CATALOG("ক্যাটালগ"),
        DISCOVER("বিশ্ব গ্রন্থাগার"),
        TOOLS("টুলস ও ডেস্ক")
    }

    private val density by lazy { resources.displayMetrics.density }
    private fun dp(v: Int) = (v * density).toInt()
    private val store by lazy { ArtefactLibraryStore.getInstance(applicationContext) }

    private val viewModel: LibraryViewModel by lazy {
        ViewModelProvider(this, LibraryViewModel.Factory(applicationContext))[LibraryViewModel::class.java]
    }

    private var activeTab = MainTab.SHELF
    private var selectedShelfId: String? = null
    private var favoritesOnly = false
    private var gridMode = false
    private var shelfQuery = ""
    private var shelves: List<ArtefactShelf> = emptyList()
    private var shelfDocs: List<ArtefactDocument> = emptyList()

    // Open books discovery state
    private var discoverQuery = ""
    private var discoverLang = ""
    private var discoverTopic = ""
    private var discoverResults: List<ArtefactOpenBook> = emptyList()
    private var discoverLoading = false
    private var discoverError: String? = null
    private var discoverDownloading: Map<Int, String> = emptyMap()

    // Catalog state
    private var catalogState: LibraryUiState = LibraryUiState.Loading
    private var catalogProgress: Map<String, String> = emptyMap()

    private lateinit var tabRow: LinearLayout
    private lateinit var body: LinearLayout

    private val importDocLauncher =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
            if (uri != null) {
                lifecycleScope.launch {
                    val shelf = selectedShelfId ?: ArtefactDocument.DEFAULT_SHELF_ID
                    store.importFromUri(uri, shelfId = shelf, sourceLabel = "Imported")
                        .onSuccess { d ->
                            Toast.makeText(this@LibraryActivity, "আমদানি সম্পন্ন: ${d.title}", Toast.LENGTH_SHORT).show()
                            refreshShelf()
                        }
                        .onFailure { e ->
                            Toast.makeText(this@LibraryActivity, "আমদানি ব্যর্থ: ${e.message}", Toast.LENGTH_LONG).show()
                        }
                }
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(android.graphics.Color.TRANSPARENT)
        }

        // Floating Liquid Glass Header with quick Glass & Motion switcher
        val glassBtn = LiquidGlass.vectorIconButton(
            this, SwadhyayIcons.IconKind.GLASS, tintColor = Candy.Sky, accentColor = Candy.Sky, filled = false, sizeDp = 38, iconSizeDp = 18f
        ) {
            ArtefactGlassSettings.showSettingsDialog(this) { recreate() }
        }
        val header = LiquidGlass.headerBar(
            context = this,
            title = "ডিজিটাল লাইব্রেরি",
            subtitle = "Artefact PDF রিডার · ৭০,০০০+ মুক্ত বই · ডেস্ক",
            onBack = { finish() },
            trailing = glassBtn
        )

        // Floating Liquid Glass 4-Tab Dock
        tabRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(8), dp(6), dp(8), dp(6))
        }
        val tabStrip = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            background = LiquidGlass.dock(this@LibraryActivity, cornerRadiusDp = 24f)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(dp(12), dp(2), dp(12), dp(8)) }
            addView(tabRow)
        }

        // Scrollable Body
        val scroll = ScrollView(this).apply {
            clipToPadding = false
        }
        body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(6), dp(16), dp(28))
        }
        scroll.addView(body)

        if (LiquidGlass.isOpticalModeActive(this)) {
            val chromeCol = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                addView(header.apply { background = null })
                addView(tabStrip.apply { background = null })
            }
            setContentView(LiquidGlass.wrapWithFloatingHeader(this, chromeCol, scroll, body, topExtraOffsetDp = 136f))
        } else {
            root.addView(header)
            root.addView(tabStrip)
            root.addView(scroll, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
            ))
            setContentView(LiquidGlass.wrapWithBackdrop(this, root))
        }
        renderTabs()
        observeCatalogState()
        refreshShelf()
    }

    override fun onResume() {
        super.onResume()
        if (activeTab == MainTab.SHELF) refreshShelf()
    }

    private fun observeCatalogState() {
        lifecycleScope.launch {
            viewModel.uiState.collect { st ->
                catalogState = st
                if (activeTab == MainTab.CATALOG) renderActiveTab()
            }
        }
        lifecycleScope.launch {
            viewModel.downloadProgress.collect { prog ->
                catalogProgress = prog
                if (activeTab == MainTab.CATALOG) renderActiveTab()
            }
        }
        lifecycleScope.launch {
            viewModel.actionError.collect { msg ->
                if (msg != null) {
                    Toast.makeText(this@LibraryActivity, msg, Toast.LENGTH_LONG).show()
                    viewModel.clearActionError()
                }
            }
        }
    }

    private fun refreshShelf() {
        lifecycleScope.launch {
            shelves = store.getShelves()
            shelfDocs = store.getDocuments(
                shelfId = selectedShelfId,
                favoritesOnly = favoritesOnly,
                query = shelfQuery
            )
            if (activeTab == MainTab.SHELF) renderActiveTab()
        }
    }

    private fun loadOpenBooks() {
        discoverLoading = true
        discoverError = null
        if (activeTab == MainTab.DISCOVER) renderActiveTab()
        lifecycleScope.launch {
            ArtefactOpenBooksClient.searchBooks(discoverQuery, discoverLang, discoverTopic)
                .onSuccess { list ->
                    discoverResults = list
                    discoverLoading = false
                }
                .onFailure { e ->
                    discoverError = e.message ?: "বইয়ের তালিকা আনা যায়নি"
                    discoverLoading = false
                }
            if (activeTab == MainTab.DISCOVER) renderActiveTab()
        }
    }

    private fun renderTabs() {
        tabRow.removeAllViews()
        MainTab.entries.forEach { tab ->
            tabRow.addView(chipBtn(tab.label, tab == activeTab) {
                activeTab = tab
                renderTabs()
                if (tab == MainTab.DISCOVER && discoverResults.isEmpty() && !discoverLoading) {
                    loadOpenBooks()
                } else if (tab == MainTab.SHELF) {
                    refreshShelf()
                } else {
                    renderActiveTab()
                }
            })
        }
    }

    private fun renderActiveTab() {
        body.removeAllViews()
        when (activeTab) {
            MainTab.SHELF -> renderShelfTab()
            MainTab.CATALOG -> renderCatalogTab()
            MainTab.DISCOVER -> renderDiscoverTab()
            MainTab.TOOLS -> renderToolsTab()
        }
    }

    // ── TAB 1: Artefact Offline Shelf ─────────────────────────────────────────

    private fun renderShelfTab() {
        // Quick action row
        val actions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 0, 0, dp(10))
        }
        actions.addView(chipBtn("+ আমদানি (PDF/DOCX/MD)", true) {
            importDocLauncher.launch(
                arrayOf(
                    "application/pdf",
                    "text/*",
                    "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                    "image/*"
                )
            )
        })
        actions.addView(chipBtn("+ শেল্ফ", false) { showCreateShelfDialog() })
        actions.addView(chipBtn(if (gridMode) "তালিকা" else "গ্রিড", false) {
            gridMode = !gridMode
            renderActiveTab()
        })
        body.addView(HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            addView(actions)
        })

        // Search box (kept outside shelfResultsContainer so typing keeps keyboard focus)
        val shelfResultsContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        val searchInput = EditText(this).apply {
            hint = "শেল্ফে বই, লেখক বা ট্যাগ খুঁজুন…"
            setText(shelfQuery)
            setTextColor(AppColors.ivory)
            setHintTextColor(AppColors.muted)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            setPadding(dp(12), dp(10), dp(12), dp(10))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(10) }
            GlowBox.applyTo(this, GlowBox.panel(this@LibraryActivity, AppColors.border, AppColors.surface, 10f), haloDp = 2)
            setSelection(text.length)
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
                override fun afterTextChanged(s: Editable?) {
                    shelfQuery = s?.toString().orEmpty()
                    lifecycleScope.launch {
                        shelfDocs = store.getDocuments(selectedShelfId, favoritesOnly, shelfQuery)
                        populateShelfResults(shelfResultsContainer)
                    }
                }
            })
        }
        body.addView(searchInput)

        // Shelf filter chips
        val filterRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 0, 0, dp(10))
        }
        filterRow.addView(chipBtn("সব (${shelfDocs.size})", selectedShelfId == null && !favoritesOnly) {
            selectedShelfId = null; favoritesOnly = false; refreshShelf()
        })
        filterRow.addView(chipBtn("প্রিয়", favoritesOnly) {
            favoritesOnly = !favoritesOnly; refreshShelf()
        })
        shelves.forEach { s ->
            filterRow.addView(chipBtn(s.name, selectedShelfId == s.id && !favoritesOnly) {
                selectedShelfId = s.id; favoritesOnly = false; refreshShelf()
            })
        }
        body.addView(HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            addView(filterRow)
        })

        populateShelfResults(shelfResultsContainer)
        body.addView(shelfResultsContainer)
    }

    private fun populateShelfResults(target: LinearLayout) {
        target.removeAllViews()
        // Continue reading card if any doc has been opened
        val recent = shelfDocs.maxByOrNull { it.lastOpenedAt }?.takeIf { it.lastOpenedAt > 0L }
        if (recent != null && shelfQuery.isBlank()) {
            target.addView(card {
                addView(TextView(this@LibraryActivity).apply {
                    text = "পড়া চালিয়ে যান • ${recent.format.badge}"
                    setTextColor(AppColors.goldBright)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                })
                addView(TextView(this@LibraryActivity).apply {
                    text = recent.title
                    setTextColor(AppColors.ivory)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
                    typeface = Typeface.DEFAULT_BOLD
                    setPadding(0, dp(2), 0, dp(4))
                })
                val bar = ProgressBar(this@LibraryActivity, null, android.R.attr.progressBarStyleHorizontal).apply {
                    max = 100
                    progress = recent.progressPercent
                }
                addView(bar)
                addView(TextView(this@LibraryActivity).apply {
                    text = "পৃষ্ঠা ${recent.lastPage + 1} / ${recent.pageCount} (${recent.progressPercent}%)"
                    setTextColor(AppColors.muted)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                    setPadding(0, dp(2), 0, 0)
                })
                setOnClickListener { openArtefactDoc(recent) }
            })
        }

        if (shelfDocs.isEmpty()) {
            target.addView(card {
                addView(TextView(this@LibraryActivity).apply {
                    text = "আপনার অফলাইন শেল্ফ এখন খালি"
                    setTextColor(AppColors.goldBright)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f)
                    typeface = Typeface.DEFAULT_BOLD
                })
                addView(TextView(this@LibraryActivity).apply {
                    text = "ফোন থেকে PDF, DOCX, Markdown, TXT বা ছবি আমদানি করুন — অথবা ‘বিশ্ব গ্রন্থাগার’ ট্যাব থেকে ৭০,০০০+ মুক্ত বই সরাসরি ডাউনলোড করে অফলাইনে পড়ুন!"
                    setTextColor(AppColors.ivory)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                    setPadding(0, dp(6), 0, dp(10))
                })
                val row = LinearLayout(this@LibraryActivity).apply { orientation = LinearLayout.HORIZONTAL }
                row.addView(chipBtn("ফাইল আমদানি", true) {
                    importDocLauncher.launch(arrayOf("application/pdf", "text/*", "image/*"))
                })
                row.addView(chipBtn("বিশ্ব গ্রন্থাগার দেখুন", false) {
                    activeTab = MainTab.DISCOVER
                    renderTabs()
                    loadOpenBooks()
                })
                addView(row)
            })
            return
        }

        if (gridMode) {
            var row: LinearLayout? = null
            shelfDocs.forEachIndexed { idx, d ->
                if (idx % 2 == 0) {
                    row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                    target.addView(row)
                }
                val cell = buildShelfDocCard(d).apply {
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                        bottomMargin = dp(10)
                        if (idx % 2 == 0) marginEnd = dp(8)
                    }
                }
                row?.addView(cell)
            }
            if (shelfDocs.size % 2 == 1) {
                row?.addView(View(this).apply {
                    layoutParams = LinearLayout.LayoutParams(0, 1, 1f)
                })
            }
        } else {
            shelfDocs.forEach { d -> target.addView(buildShelfDocCard(d)) }
        }
    }

    private fun buildShelfDocCard(d: ArtefactDocument): LinearLayout = card {
        if (d.format == ArtefactDocFormat.PDF) {
            val cover = ImageView(this@LibraryActivity).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
                setBackgroundColor(android.graphics.Color.parseColor("#E9EEF5"))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, dp(112)
                ).apply { bottomMargin = dp(8) }
            }
            addView(cover)
            lifecycleScope.launch {
                val thumb = ArtefactEnvironment.getOrRenderCoverThumb(this@LibraryActivity, d, 320)
                if (thumb != null) cover.setImageBitmap(thumb)
            }
        }
        val top = LinearLayout(this@LibraryActivity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        top.addView(TextView(this@LibraryActivity).apply {
            text = "${d.format.badge} · ${d.sourceLabel}"
            setTextColor(AppColors.gold)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        top.addView(ImageView(this@LibraryActivity).apply {
            setImageDrawable(
                SwadhyayIcons.drawable(
                    if (d.isFavorite) SwadhyayIcons.IconKind.BOOKMARK_FILLED else SwadhyayIcons.IconKind.BOOKMARK,
                    if (d.isFavorite) SwadhyayIcons.Hue.Amber else AppColors.muted
                )
            )
            scaleType = ImageView.ScaleType.FIT_CENTER
            setPadding(dp(8), dp(2), dp(2), dp(2))
            layoutParams = LinearLayout.LayoutParams(dp(28), dp(24))
            setOnClickListener {
                lifecycleScope.launch {
                    store.toggleFavorite(d.id, !d.isFavorite)
                    refreshShelf()
                }
            }
        })
        addView(top)

        addView(TextView(this@LibraryActivity).apply {
            text = d.title
            setTextColor(AppColors.ivory)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f)
            typeface = Typeface.DEFAULT_BOLD
            maxLines = 2
            setPadding(0, dp(2), 0, dp(2))
        })
        if (d.author.isNotBlank()) {
            addView(TextView(this@LibraryActivity).apply {
                text = d.author
                setTextColor(AppColors.muted)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                maxLines = 1
            })
        }
        addView(TextView(this@LibraryActivity).apply {
            text = "${d.pageCount} পৃষ্ঠা · ${ArtefactPdfEngine.formatBytes(d.sizeBytes)} · ${d.progressPercent}%"
            setTextColor(AppColors.muted)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            setPadding(0, dp(4), 0, 0)
        })
        setOnClickListener { openArtefactDoc(d) }
        setOnLongClickListener {
            showDocOptions(d)
            true
        }
    }

    private fun openArtefactDoc(d: ArtefactDocument) {
        ArtefactEnvironment.setLastDocId(this, d.id)
        if (d.format == ArtefactDocFormat.PDF) {
            startActivity(
                Intent(this, ArtefactPdfReaderActivity::class.java)
                    .putExtra(ArtefactPdfReaderActivity.EXTRA_DOC_ID, d.id)
            )
        } else {
            startActivity(
                Intent(this, ArtefactDocReaderActivity::class.java)
                    .putExtra(ArtefactDocReaderActivity.EXTRA_DOC_ID, d.id)
            )
        }
    }

    private fun showDocOptions(d: ArtefactDocument) {
        val opts = arrayOf(
            "পড়ুন",
            "তথ্য ও শেল্ফ পরিবর্তন",
            "PDF টুলসে খুলুন",
            "শেয়ার করুন",
            "মুছে ফেলুন"
        )
        AlertDialog.Builder(this)
            .setTitle(d.title)
            .setItems(opts) { _, which ->
                when (which) {
                    0 -> openArtefactDoc(d)
                    1 -> showEditDocMetaDialog(d)
                    2 -> startActivity(
                        Intent(this, ArtefactPdfToolsActivity::class.java)
                            .putExtra(ArtefactPdfToolsActivity.EXTRA_DOC_ID, d.id)
                    )
                    3 -> runCatching {
                        val uri = store.getShareableUri(File(d.filePath))
                        val i = Intent(Intent.ACTION_SEND).apply {
                            type = "*/*"
                            putExtra(Intent.EXTRA_STREAM, uri)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        startActivity(Intent.createChooser(i, "শেয়ার করুন"))
                    }
                    4 -> lifecycleScope.launch {
                        store.deleteDocument(d.id)
                        refreshShelf()
                    }
                }
            }
            .show()
    }

    private fun showCreateShelfDialog() {
        val input = EditText(this).apply { hint = "নতুন শেল্ফ/ফোল্ডারের নাম" }
        AlertDialog.Builder(this)
            .setTitle("নতুন লাইব্রেরি শেল্ফ")
            .setView(input)
            .setPositiveButton("তৈরি") { _, _ ->
                val name = input.text.toString().trim()
                if (name.isNotEmpty()) {
                    lifecycleScope.launch {
                        store.createShelf(name)
                        refreshShelf()
                    }
                }
            }
            .setNegativeButton("বাতিল", null)
            .show()
    }

    private fun showEditDocMetaDialog(d: ArtefactDocument) {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(8), dp(14), dp(8))
        }
        val titleEt = EditText(this).apply { hint = "শিরোনাম"; setText(d.title) }
        val authorEt = EditText(this).apply { hint = "লেখক"; setText(d.author) }
        val tagsEt = EditText(this).apply { hint = "ট্যাগ (কমা দিয়ে)"; setText(d.tags) }
        box.addView(titleEt)
        box.addView(authorEt)
        box.addView(tagsEt)
        AlertDialog.Builder(this)
            .setTitle("বইয়ের তথ্য সম্পাদনা")
            .setView(box)
            .setPositiveButton("সংরক্ষণ") { _, _ ->
                lifecycleScope.launch {
                    store.updateDocumentMeta(
                        d.id,
                        titleEt.text.toString().ifBlank { d.title },
                        authorEt.text.toString(),
                        d.shelfId,
                        tagsEt.text.toString()
                    )
                    refreshShelf()
                }
            }
            .setNeutralButton("শেল্ফ বদলান") { _, _ ->
                AlertDialog.Builder(this)
                    .setTitle("শেল্ফ নির্বাচন করুন")
                    .setItems(shelves.map { it.name }.toTypedArray()) { _, i ->
                        lifecycleScope.launch {
                            store.updateDocumentMeta(d.id, d.title, d.author, shelves[i].id, d.tags)
                            refreshShelf()
                        }
                    }
                    .show()
            }
            .setNegativeButton("বাতিল", null)
            .show()
    }

    // ── TAB 2: Existing Swadhyay Catalog (100% preserved) ─────────────────────

    private fun renderCatalogTab() {
        when (val state = catalogState) {
            is LibraryUiState.Loading -> body.addView(TextView(this).apply {
                text = "ক্যাটালগ লোড হচ্ছে…"
                setTextColor(AppColors.muted)
            })
            is LibraryUiState.Error -> body.addView(TextView(this).apply {
                text = state.message
                setTextColor(AppColors.vermilion)
            })
            is LibraryUiState.Success -> {
                if (state.books.isEmpty()) {
                    body.addView(TextView(this).apply {
                        text = "কোনো বই পাওয়া যায়নি।"
                        setTextColor(AppColors.muted)
                    })
                    return
                }
                state.books.forEach { entry ->
                    val inProgress = catalogProgress[entry.info.id]
                    body.addView(card {
                        addView(TextView(this@LibraryActivity).apply {
                            text = entry.info.title
                            setTextColor(AppColors.ivory)
                            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
                            typeface = Typeface.DEFAULT_BOLD
                        })
                        if (entry.info.date.isNotBlank()) {
                            addView(TextView(this@LibraryActivity).apply {
                                text = entry.info.date
                                setTextColor(AppColors.muted)
                                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                            })
                        }
                        addView(TextView(this@LibraryActivity).apply {
                            text = when {
                                inProgress != null -> inProgress
                                entry.status == LibraryBookStatus.DOWNLOADED -> "ডাউনলোড করা আছে — পড়তে চাপুন"
                                else -> "ডাউনলোড করতে চাপুন"
                            }
                            setTextColor(if (entry.status == LibraryBookStatus.DOWNLOADED) AppColors.gold else AppColors.saffron)
                            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                            setPadding(0, dp(6), 0, 0)
                        })
                        setOnClickListener {
                            if (inProgress != null) return@setOnClickListener
                            if (entry.status == LibraryBookStatus.DOWNLOADED) {
                                openCatalogBook(entry.info)
                            } else {
                                viewModel.download(entry.info)
                            }
                        }
                        if (entry.status == LibraryBookStatus.DOWNLOADED) {
                            setOnLongClickListener {
                                viewModel.delete(entry.info)
                                true
                            }
                        }
                    })
                }
            }
        }
    }

    private fun openCatalogBook(book: LibraryBookInfo) {
        if (book.type == "rabindra") {
            startActivity(
                Intent(this, RabindraPickerActivity::class.java)
                    .putExtra(RabindraPickerActivity.EXTRA_DB_FILE, book.filename)
                    .putExtra(RabindraPickerActivity.EXTRA_TITLE, book.title)
            )
        } else if (book.type == "db") {
            startActivity(
                Intent(this, LibraryDbBookReaderActivity::class.java)
                    .putExtra(LibraryDbBookReaderActivity.EXTRA_BOOK_ID, book.id)
                    .putExtra(LibraryDbBookReaderActivity.EXTRA_BOOK_TITLE, book.title)
            )
        } else {
            startActivity(
                Intent(this, LibraryHtmlBookReaderActivity::class.java)
                    .putExtra(LibraryHtmlBookReaderActivity.EXTRA_BOOK_ID, book.id)
                    .putExtra(LibraryHtmlBookReaderActivity.EXTRA_BOOK_TITLE, book.title)
            )
        }
    }

    // ── TAB 3: World Open Books (70,000+ via Gutendex) ────────────────────────

    private fun renderDiscoverTab() {
        val searchRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(8))
        }
        val input = EditText(this).apply {
            hint = "৭০,০০০+ বই খুঁজুন (Tagore, Gita, Plato…)"
            setText(discoverQuery)
            setTextColor(AppColors.ivory)
            setHintTextColor(AppColors.muted)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(8)
            }
        }
        searchRow.addView(input)
        searchRow.addView(chipBtn("খুঁজুন", true) {
            discoverQuery = input.text.toString().trim()
            loadOpenBooks()
        })
        body.addView(searchRow)

        val langRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 0, 0, dp(6))
        }
        listOf("" to "সকল", "en" to "English", "bn" to "বাংলা", "sa" to "সংস্কৃত", "hi" to "হিন্দি").forEach { (code, label) ->
            langRow.addView(chipBtn(label, discoverLang == code) {
                discoverLang = code
                loadOpenBooks()
            })
        }
        body.addView(HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(langRow) })

        val topicRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 0, 0, dp(10))
        }
        listOf("" to "জনপ্রিয়", "philosophy" to "দর্শন", "religion" to "ধর্ম", "history" to "ইতিহাস", "poetry" to "কবিতা", "literature" to "সাহিত্য").forEach { (t, label) ->
            topicRow.addView(chipBtn(label, discoverTopic == t) {
                discoverTopic = t
                loadOpenBooks()
            })
        }
        body.addView(HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(topicRow) })

        if (discoverLoading) {
            body.addView(TextView(this).apply {
                text = "বিশ্ব গ্রন্থাগার থেকে বই আনা হচ্ছে…"
                setTextColor(AppColors.gold)
                setPadding(0, dp(14), 0, dp(14))
            })
            return
        }
        discoverError?.let { err ->
            body.addView(TextView(this).apply {
                text = "ত্রুটি: $err"
                setTextColor(AppColors.vermilion)
                setPadding(0, dp(10), 0, dp(10))
            })
            return
        }
        if (discoverResults.isEmpty()) {
            body.addView(TextView(this).apply {
                text = "কোনো বই পাওয়া যায়নি — অন্য শব্দ বা ভাষা দিয়ে খুঁজুন।"
                setTextColor(AppColors.muted)
            })
            return
        }

        discoverResults.forEach { book ->
            val progressMsg = discoverDownloading[book.id]
            body.addView(card {
                addView(TextView(this@LibraryActivity).apply {
                    text = book.title
                    setTextColor(AppColors.ivory)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f)
                    typeface = Typeface.DEFAULT_BOLD
                })
                if (book.authors.isNotBlank()) {
                    addView(TextView(this@LibraryActivity).apply {
                        text = book.authors
                        setTextColor(AppColors.gold)
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                    })
                }
                addView(TextView(this@LibraryActivity).apply {
                    text = "ভাষা: ${book.languages.joinToString(", ")} • ডাউনলোড: ${book.downloadCount} • ফরম্যাট: ${book.downloadFormat.badge}"
                    setTextColor(AppColors.muted)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                    setPadding(0, dp(3), 0, dp(8))
                })
                addView(chipBtn(
                    progressMsg ?: if (book.downloadUrl != null) "অফলাইনে শেল্ফে সেভ ও পড়ুন" else "লিংক নেই",
                    book.downloadUrl != null && progressMsg == null
                ) {
                    if (book.downloadUrl == null || progressMsg != null) return@chipBtn
                    lifecycleScope.launch {
                        discoverDownloading = discoverDownloading + (book.id to "শুরু হচ্ছে…")
                        renderActiveTab()
                        ArtefactOpenBooksClient.downloadToShelf(store, book) { msg ->
                            runOnUiThread {
                                discoverDownloading = discoverDownloading + (book.id to msg)
                                if (activeTab == MainTab.DISCOVER) renderActiveTab()
                            }
                        }.onSuccess { savedDoc ->
                            discoverDownloading = discoverDownloading - book.id
                            Toast.makeText(this@LibraryActivity, "শেল্ফে সেভ হয়েছে!", Toast.LENGTH_SHORT).show()
                            refreshShelf()
                            openArtefactDoc(savedDoc)
                        }.onFailure { e ->
                            discoverDownloading = discoverDownloading - book.id
                            Toast.makeText(this@LibraryActivity, "ডাউনলোড ব্যর্থ: ${e.message}", Toast.LENGTH_LONG).show()
                            if (activeTab == MainTab.DISCOVER) renderActiveTab()
                        }
                    }
                })
            })
        }
    }

    // ── TAB 4: Artefact PDF Tools & Study Desk ────────────────────────────────

    private var envToneIdx = 0

    private fun renderToolsTab() {
        envToneIdx = 0
        body.addView(sectionHeader("Artefact PDF ও ডকুমেন্ট টুলস"))
        body.addView(toolRowCard(SwadhyayIcons.IconKind.MERGE, SwadhyayIcons.Hue.Teal, "PDF মার্জ / স্প্লিট / ঘোরান / সাজান", "একাধিক PDF জোড়া লাগান, নির্দিষ্ট পৃষ্ঠা আলাদা করুন, ৯০° ঘোরান বা পেজ মুছুন।") {
            startActivity(Intent(this, ArtefactPdfToolsActivity::class.java))
        })
        body.addView(toolRowCard(SwadhyayIcons.IconKind.SCAN, SwadhyayIcons.Hue.Emerald, "ছবি / স্ক্যান → PDF", "বইয়ের পাতার ছবি বা গ্যালারি ইমেজ থেকে Color বা B&W PDF তৈরি করুন।") {
            startActivity(Intent(this, ArtefactPdfToolsActivity::class.java))
        })
        body.addView(toolRowCard(SwadhyayIcons.IconKind.PEN_SIGN, SwadhyayIcons.Hue.Terracotta, "ডিজিটাল সিগনেচার ও নোট→PDF", "স্বাক্ষর আঁকুন, PDF-এ স্ট্যাম্প বসান, অথবা Markdown/লেখা থেকে PDF বানান।") {
            startActivity(Intent(this, ArtefactPdfToolsActivity::class.java))
        })

        body.addView(sectionHeader("Artefact স্টাডি ডেস্ক"))
        body.addView(toolRowCard(SwadhyayIcons.IconKind.FILE_TEXT, SwadhyayIcons.Hue.Amber, "দ্রুত নোটস (Quick Notes)", "পড়ার নোট লিখুন, পিন করুন ও এক ট্যাপে PDF বানান।") {
            startActivity(Intent(this, ArtefactDeskActivity::class.java).putExtra(ArtefactDeskActivity.EXTRA_INITIAL_TAB, "NOTES"))
        })
        body.addView(toolRowCard(SwadhyayIcons.IconKind.CHECK_SQUARE, SwadhyayIcons.Hue.Blue, "পড়ার তালিকা (To-Do Checklists)", "কোন বই বা অধ্যায় কখন পড়বেন তার তালিকা রাখুন।") {
            startActivity(Intent(this, ArtefactDeskActivity::class.java).putExtra(ArtefactDeskActivity.EXTRA_INITIAL_TAB, "TODOS"))
        })
        body.addView(toolRowCard(SwadhyayIcons.IconKind.MIC, SwadhyayIcons.Hue.Rose, "ভয়েস মেমো (Waveform)", "বই পড়ার সময় ভয়েস নোট রেকর্ড ও প্লে করুন।") {
            startActivity(Intent(this, ArtefactDeskActivity::class.java).putExtra(ArtefactDeskActivity.EXTRA_INITIAL_TAB, "VOICE"))
        })
        body.addView(toolRowCard(SwadhyayIcons.IconKind.IMAGE, SwadhyayIcons.Hue.Indigo, "ফটো নোট (Rotate & B&W)", "ছবির ক্যাপশন, রোটেশন ও সাদা-কালো ফিল্টারসহ নোট রাখুন।") {
            startActivity(Intent(this, ArtefactDeskActivity::class.java).putExtra(ArtefactDeskActivity.EXTRA_INITIAL_TAB, "PHOTOS"))
        })

        body.addView(sectionHeader("Artefact এনভায়রনমেন্ট ও গ্লাস UX"))
        val statsView = TextView(this).apply {
            text = "স্টোরেজ ও ক্যাশ লোড হচ্ছে…"
            setTextColor(AppColors.muted)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setPadding(0, 0, 0, dp(8))
        }
        body.addView(card {
            addView(statsView)
            val row = LinearLayout(this@LibraryActivity).apply { orientation = LinearLayout.HORIZONTAL }
            row.addView(chipBtn("গ্লাস ও মোশন", true) {
                ArtefactGlassSettings.showSettingsDialog(this@LibraryActivity) { recreate() }
            })
            row.addView(chipBtn("ZIP ব্যাকআপ", false) {
                lifecycleScope.launch {
                    ArtefactEnvironment.exportWorkspaceBackup(this@LibraryActivity)
                        .onSuccess { z ->
                            Toast.makeText(this@LibraryActivity, "ব্যাকআপ তৈরি: ${z.name}", Toast.LENGTH_LONG).show()
                        }
                        .onFailure { e ->
                            Toast.makeText(this@LibraryActivity, "ব্যাকআপ ব্যর্থ: ${e.message}", Toast.LENGTH_SHORT).show()
                        }
                }
            })
            row.addView(chipBtn("ক্যাশ মুছুন", false) {
                val freed = ArtefactEnvironment.clearThumbCache(this@LibraryActivity)
                Toast.makeText(this@LibraryActivity, "মুক্ত হয়েছে: ${ArtefactPdfEngine.formatBytes(freed)}", Toast.LENGTH_SHORT).show()
                renderActiveTab()
            })
            addView(row)
        })
        lifecycleScope.launch {
            val allDocs = store.getDocuments()
            val stats = ArtefactEnvironment.computeStats(this@LibraryActivity, allDocs)
            statsView.text = "${stats.docCount}টি ডকুমেন্ট (${stats.pdfCount} PDF) · ডেটা ${String.format("%.1f", stats.totalMb)} MB · থাম্ব ক্যাশ ${String.format("%.1f", stats.cacheMb)} MB · ব্যাকআপ ${stats.backupCount}টি"
        }
    }

    private fun sectionHeader(text: String) = TextView(this).apply {
        this.text = text
        setTextColor(AppColors.goldBright)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
        typeface = Typeface.DEFAULT_BOLD
        setPadding(dp(2), dp(12), 0, dp(8))
    }

    private fun toolRowCard(icon: SwadhyayIcons.IconKind, hue: Int, title: String, desc: String, onClick: () -> Unit): LinearLayout {
        val tone = Tone.forIndex(envToneIdx++)
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(10) }
            background = LiquidGlass.toneCard(this@LibraryActivity, tone, cornerRadiusDp = 22f)
            LiquidGlass.attachPressFeedback(this)
            addView(
                SwadhyayIcons.badgeView(this@LibraryActivity, icon, hue, badgeSizeDp = 44f, iconSizeDp = 21f).apply {
                    layoutParams = LinearLayout.LayoutParams(dp(44), dp(44)).apply { marginEnd = dp(12) }
                }
            )
            val col = LinearLayout(this@LibraryActivity).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            col.addView(TextView(this@LibraryActivity).apply {
                text = title
                setTextColor(tone.inkColor)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                typeface = Typeface.DEFAULT_BOLD
            })
            col.addView(TextView(this@LibraryActivity).apply {
                text = desc
                setTextColor(tone.accentColor)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setPadding(0, dp(3), 0, 0)
            })
            addView(col)
            setOnClickListener { onClick() }
        }
    }

    private fun card(block: LinearLayout.() -> Unit): LinearLayout =
        LiquidGlass.card(
            context = this,
            cornerRadiusDp = 20f,
            tintColor = AppColors.glassFill,
            rimColor = AppColors.glassRim,
            block = block
        )

    private fun chipBtn(label: String, filled: Boolean, onClick: () -> Unit): TextView = TextView(this).apply {
        text = label
        setTextColor(if (filled) android.graphics.Color.WHITE else AppColors.ivory)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        typeface = if (filled) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        setPadding(dp(13), dp(8), dp(13), dp(8))
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { marginEnd = dp(6) }
        background = LiquidGlass.pill(this@LibraryActivity, Candy.Sky, filled, cornerRadiusDp = 18f)
        LiquidGlass.attachPressFeedback(this)
        setOnClickListener { onClick() }
    }
}
