package com.kyronix.swadhyaa.presentation.library

import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.text.Editable
import android.text.TextUtils
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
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
import com.kyronix.swadhyaa.data.artefact.ArtefactEnvironment
import com.kyronix.swadhyaa.data.artefact.ArtefactLibraryStore
import com.kyronix.swadhyaa.data.artefact.ArtefactOpenBook
import com.kyronix.swadhyaa.data.artefact.ArtefactOpenBooksClient
import com.kyronix.swadhyaa.data.artefact.ArtefactPdfEngine
import com.kyronix.swadhyaa.data.artefact.ArtefactShelf
import com.kyronix.swadhyaa.data.repository.LibraryBookInfo
import com.kyronix.swadhyaa.data.repository.LibraryBookStatus
import com.kyronix.swadhyaa.presentation.artefact.ArtefactDeskActivity
import com.kyronix.swadhyaa.presentation.artefact.ArtefactDocReaderActivity
import com.kyronix.swadhyaa.presentation.artefact.ArtefactPdfReaderActivity
import com.kyronix.swadhyaa.presentation.artefact.ArtefactPdfToolsActivity
import com.kyronix.swadhyaa.ui.glass.ArtefactGlassSettings
import com.kyronix.swadhyaa.ui.glass.Candy
import com.kyronix.swadhyaa.ui.glass.LiquidGlass
import com.kyronix.swadhyaa.ui.glass.Tone
import com.kyronix.swadhyaa.ui.theme.AppColors
import com.kyronix.swadhyaa.ui.theme.GlowBox
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Pure White Liquid Glass Digital Library Hub modeled on the modern 5-tab
 * Acrobat Reader mobile UX:
 *  - Home (Quick Action tiles + Recent / Starred / On device underline tabs)
 *  - Create (Import, Text/Scan -> PDF, Merge, Quick Note)
 *  - PDF Spaces (Shelves / collections with drill-down)
 *  - Files (All local files, Swadhyay Catalog, 70,000+ World Open Books)
 *  - Tools (Artefact PDF Tools, Study Desk, Liquid Glass & Backup Environment)
 */
class LibraryActivity : AppCompatActivity() {

    private enum class NavTab(val icon: String, val label: String) {
        HOME("⌂", "Home"),
        CREATE("✚", "Create"),
        SPACES("◫", "Spaces"),
        FILES("📄", "Files"),
        TOOLS("⊞", "Tools")
    }

    private enum class HomeFilter(val label: String) {
        RECENT("Recent"),
        STARRED("Starred"),
        ON_DEVICE("On device")
    }

    private enum class FilesSubTab(val label: String) {
        MY_FILES("আমার ফাইল"),
        CATALOG("ক্যাটালগ"),
        DISCOVER("বিশ্ব গ্রন্থাগার")
    }

    private val density by lazy { resources.displayMetrics.density }
    private fun dp(v: Int) = (v * density).toInt()
    private val store by lazy { ArtefactLibraryStore.getInstance(applicationContext) }
    private val dateFmt by lazy { SimpleDateFormat("MMM d, yyyy", Locale.ENGLISH) }

    private val viewModel: LibraryViewModel by lazy {
        ViewModelProvider(this, LibraryViewModel.Factory(applicationContext))[LibraryViewModel::class.java]
    }

    private var activeNav = NavTab.HOME
    private var homeFilter = HomeFilter.RECENT
    private var filesSubTab = FilesSubTab.MY_FILES
    private var selectedShelfId: String? = null
    private var sortByTitle = false
    private var gridMode = false
    private var showSearchBar = false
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

    private lateinit var searchHost: LinearLayout
    private lateinit var body: LinearLayout
    private lateinit var bottomNavRow: LinearLayout
    private lateinit var mainScroll: ScrollView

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

        val frame = FrameLayout(this).apply {
            setBackgroundColor(Color.TRANSPARENT)
        }

        val mainCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT
            )
        }

        // Top pure-white Liquid Glass hub bar
        mainCol.addView(buildTopBar())

        // Collapsible inline search bar
        searchHost = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setPadding(dp(16), 0, dp(16), dp(8))
        }
        mainCol.addView(searchHost)

        // Scrollable content body
        mainScroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
            )
            clipToPadding = false
        }
        body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(6), dp(16), dp(104))
        }
        mainScroll.addView(body)
        mainCol.addView(mainScroll)
        frame.addView(mainCol)

        // Floating circular Sky-Blue '+' Action Button (above bottom bar)
        val fab = TextView(this).apply {
            text = "+"
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 28f)
            typeface = Typeface.DEFAULT_BOLD
            elevation = dp(10).toFloat()
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#0A84FF"))
                setStroke(dp(1), Color.parseColor("#80FFFFFF"))
            }
            layoutParams = FrameLayout.LayoutParams(dp(58), dp(58), Gravity.BOTTOM or Gravity.END).apply {
                marginEnd = dp(18)
                bottomMargin = dp(86)
            }
            LiquidGlass.attachPressFeedback(this)
            setOnClickListener { showQuickAddDialog() }
        }
        frame.addView(fab)

        // Floating 5-Tab Pure White Liquid Glass Bottom Navigation Bar
        bottomNavRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(6), dp(6), dp(6), dp(6))
            background = LiquidGlass.dock(this@LibraryActivity, cornerRadiusDp = 28f)
            elevation = dp(12).toFloat()
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, dp(64), Gravity.BOTTOM
            ).apply {
                setMargins(dp(12), 0, dp(12), dp(12))
            }
        }
        frame.addView(bottomNavRow)

        setContentView(LiquidGlass.wrapWithBackdrop(this, frame))
        renderBottomNav()
        observeCatalogState()
        refreshShelf()
    }

    override fun onResume() {
        super.onResume()
        refreshShelf()
    }

    private fun buildTopBar(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(12), dp(10), dp(12), dp(8))
        background = LiquidGlass.dock(this@LibraryActivity, cornerRadiusDp = 22f)
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { setMargins(dp(12), dp(8), dp(12), dp(6)) }

        // Back arrow
        addView(LiquidGlass.iconButton(this@LibraryActivity, "‹", Candy.Sky, filled = false, sizeDp = 36) {
            finish()
        })

        // Brand emblem + title
        val brandBadge = TextView(this@LibraryActivity).apply {
            text = "স্ব"
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = Typeface.DEFAULT_BOLD
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#0A84FF"))
            }
            layoutParams = LinearLayout.LayoutParams(dp(30), dp(30)).apply {
                marginStart = dp(8)
                marginEnd = dp(8)
            }
        }
        addView(brandBadge)

        addView(TextView(this@LibraryActivity).apply {
            text = "স্বাধ্যায় লাইব্রেরি"
            setTextColor(AppColors.ivory)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f)
            typeface = Typeface.DEFAULT_BOLD
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })

        // Search toggle
        addView(LiquidGlass.iconButton(this@LibraryActivity, "🔍", Candy.Sky, filled = false, sizeDp = 36) {
            toggleTopSearch()
        })

        // Spacer
        addView(View(this@LibraryActivity).apply {
            layoutParams = LinearLayout.LayoutParams(dp(4), 1)
        })

        // Activity / World Books quick bell
        addView(LiquidGlass.iconButton(this@LibraryActivity, "🌍", Candy.Mint, filled = false, sizeDp = 36) {
            activeNav = NavTab.FILES
            filesSubTab = FilesSubTab.DISCOVER
            renderBottomNav()
            if (discoverResults.isEmpty() && !discoverLoading) loadOpenBooks() else renderActiveNav()
        })

        addView(View(this@LibraryActivity).apply {
            layoutParams = LinearLayout.LayoutParams(dp(4), 1)
        })

        // Glass / Settings circle
        addView(LiquidGlass.iconButton(this@LibraryActivity, "✦", Candy.Sky, filled = false, sizeDp = 36) {
            ArtefactGlassSettings.showSettingsDialog(this@LibraryActivity) { recreate() }
        })
    }

    private fun toggleTopSearch() {
        showSearchBar = !showSearchBar
        if (!showSearchBar) {
            searchHost.visibility = View.GONE
            return
        }
        searchHost.visibility = View.VISIBLE
        if (searchHost.childCount == 0) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val et = EditText(this).apply {
                hint = "বই, লেখক বা ট্যাগ খুঁজুন…"
                setText(shelfQuery)
                setTextColor(AppColors.ivory)
                setHintTextColor(AppColors.muted)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
                setPadding(dp(12), dp(9), dp(12), dp(9))
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = dp(8)
                }
                GlowBox.applyTo(this, GlowBox.panel(this@LibraryActivity, AppColors.border, AppColors.surface, 14f), haloDp = 2)
                addTextChangedListener(object : TextWatcher {
                    override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                    override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
                    override fun afterTextChanged(s: Editable?) {
                        shelfQuery = s?.toString().orEmpty()
                        refreshShelf()
                    }
                })
            }
            row.addView(et)
            row.addView(chipBtn("বন্ধ", false) {
                shelfQuery = ""
                et.setText("")
                showSearchBar = false
                searchHost.visibility = View.GONE
                refreshShelf()
            })
            searchHost.addView(row)
        }
    }

    private fun observeCatalogState() {
        lifecycleScope.launch {
            viewModel.uiState.collect { st ->
                catalogState = st
                if (activeNav == NavTab.FILES && filesSubTab == FilesSubTab.CATALOG) renderActiveNav()
            }
        }
        lifecycleScope.launch {
            viewModel.downloadProgress.collect { prog ->
                catalogProgress = prog
                if (activeNav == NavTab.FILES && filesSubTab == FilesSubTab.CATALOG) renderActiveNav()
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
                favoritesOnly = false,
                query = shelfQuery
            )
            if (activeNav == NavTab.HOME || activeNav == NavTab.SPACES ||
                (activeNav == NavTab.FILES && filesSubTab == FilesSubTab.MY_FILES)
            ) {
                renderActiveNav()
            }
        }
    }

    private fun loadOpenBooks() {
        discoverLoading = true
        discoverError = null
        if (activeNav == NavTab.FILES && filesSubTab == FilesSubTab.DISCOVER) renderActiveNav()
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
            if (activeNav == NavTab.FILES && filesSubTab == FilesSubTab.DISCOVER) renderActiveNav()
        }
    }

    private fun renderBottomNav() {
        bottomNavRow.removeAllViews()
        NavTab.entries.forEach { tab ->
            val selected = tab == activeNav
            val item = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)
                if (selected) {
                    background = LiquidGlass.pill(this@LibraryActivity, Candy.Sky, filled = false, cornerRadiusDp = 22f)
                }
                addView(TextView(this@LibraryActivity).apply {
                    text = tab.icon
                    gravity = Gravity.CENTER
                    setTextColor(if (selected) Color.parseColor("#0A84FF") else AppColors.muted)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
                })
                addView(TextView(this@LibraryActivity).apply {
                    text = tab.label
                    gravity = Gravity.CENTER
                    maxLines = 1
                    setTextColor(if (selected) Color.parseColor("#0A84FF") else AppColors.muted)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
                    typeface = if (selected) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                })
                LiquidGlass.attachPressFeedback(this)
                setOnClickListener {
                    activeNav = tab
                    renderBottomNav()
                    mainScroll.scrollTo(0, 0)
                    if (tab == NavTab.FILES && filesSubTab == FilesSubTab.DISCOVER && discoverResults.isEmpty() && !discoverLoading) {
                        loadOpenBooks()
                    } else {
                        renderActiveNav()
                    }
                }
            }
            bottomNavRow.addView(item)
        }
    }

    private fun renderActiveNav() {
        body.removeAllViews()
        when (activeNav) {
            NavTab.HOME -> renderHomeHub()
            NavTab.CREATE -> renderCreateTab()
            NavTab.SPACES -> renderSpacesTab()
            NavTab.FILES -> renderFilesTab()
            NavTab.TOOLS -> renderToolsTab()
        }
    }

    // ── TAB 1: HOME HUB (Screenshot 6 style in Pure White Liquid Glass) ────────

    private fun renderHomeHub() {
        // Greeting block
        body.addView(TextView(this).apply {
            text = "Welcome back"
            setTextColor(AppColors.ivory)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 26f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(2), dp(8), 0, dp(2))
        })
        body.addView(TextView(this).apply {
            text = "What would you like to do?"
            setTextColor(AppColors.muted)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setPadding(dp(2), 0, 0, dp(14))
        })

        // Horizontal scrollable Quick Action Glass Tiles (Zero purple, Zero AI button)
        val qaRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 0, 0, dp(14))
        }
        val launchImport = {
            importDocLauncher.launch(
                arrayOf(
                    "application/pdf",
                    "text/*",
                    "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                    "image/*"
                )
            )
        }
        qaRow.addView(quickActionTile("📄+", "Create PDF", Candy.Sky, "#E8F3FF") {
            startActivity(Intent(this, ArtefactPdfToolsActivity::class.java))
        })
        qaRow.addView(quickActionTile("✎", "Edit PDF", Candy.Mint, "#E7F8F5") {
            startActivity(Intent(this, ArtefactPdfToolsActivity::class.java))
        })
        qaRow.addView(quickActionTile("📝", "Study Desk", Candy.Tangerine, "#FFF6E5") {
            startActivity(Intent(this, ArtefactDeskActivity::class.java).putExtra(ArtefactDeskActivity.EXTRA_INITIAL_TAB, "NOTES"))
        })
        qaRow.addView(quickActionTile("⧉", "Combine", Candy.Sky, "#EAF1FF") {
            startActivity(Intent(this, ArtefactPdfToolsActivity::class.java))
        })
        qaRow.addView(quickActionTile("🌍", "Open Books", Candy.Mint, "#E7F8F5") {
            activeNav = NavTab.FILES
            filesSubTab = FilesSubTab.DISCOVER
            renderBottomNav()
            if (discoverResults.isEmpty() && !discoverLoading) loadOpenBooks() else renderActiveNav()
        })
        qaRow.addView(quickActionTile("＋", "Import File", Candy.Tangerine, "#FFF6E5") { launchImport() })

        body.addView(HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            addView(qaRow)
        })

        // Active Space filter indicator if narrowed
        if (selectedShelfId != null) {
            val sName = shelves.firstOrNull { it.id == selectedShelfId }?.name ?: "Space"
            val pillRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, 0, 0, dp(8))
            }
            pillRow.addView(chipBtn("Space: $sName  ✕", true) {
                selectedShelfId = null
                refreshShelf()
            })
            body.addView(pillRow)
        }

        // Underline filter tabs: Recent | Starred | On device + sort ⋮
        val underlineRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(2), dp(2), dp(2), dp(10))
        }
        HomeFilter.entries.forEach { f ->
            val sel = f == homeFilter
            val tabCol = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                setPadding(0, 0, dp(22), 0)
                addView(TextView(this@LibraryActivity).apply {
                    text = f.label
                    setTextColor(if (sel) AppColors.ivory else AppColors.muted)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f)
                    typeface = if (sel) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                    setPadding(0, dp(4), 0, dp(5))
                })
                addView(View(this@LibraryActivity).apply {
                    setBackgroundColor(if (sel) Color.parseColor("#0A84FF") else Color.TRANSPARENT)
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, dp(2)
                    )
                })
                setOnClickListener {
                    homeFilter = f
                    renderActiveNav()
                }
            }
            underlineRow.addView(tabCol)
        }
        underlineRow.addView(View(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, 1, 1f)
        })
        underlineRow.addView(TextView(this).apply {
            text = "⋮"
            setTextColor(AppColors.ivory)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(10), dp(4), dp(6), dp(4))
            setOnClickListener { showHomeSortMenu() }
        })
        body.addView(underlineRow)

        // Filtered doc list
        val filtered = when (homeFilter) {
            HomeFilter.RECENT -> shelfDocs.sortedByDescending { maxOf(it.lastOpenedAt, it.createdAt) }
            HomeFilter.STARRED -> shelfDocs.filter { it.isFavorite }.sortedByDescending { maxOf(it.lastOpenedAt, it.createdAt) }
            HomeFilter.ON_DEVICE -> shelfDocs.sortedByDescending { it.createdAt }
        }.let { list ->
            if (sortByTitle) list.sortedBy { it.title.lowercase(Locale.getDefault()) } else list
        }

        if (filtered.isEmpty()) {
            body.addView(card {
                addView(TextView(this@LibraryActivity).apply {
                    text = if (homeFilter == HomeFilter.STARRED) "কোনো Starred বই নেই" else "আপনার লাইব্রেরি এখন খালি"
                    setTextColor(AppColors.ivory)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f)
                    typeface = Typeface.DEFAULT_BOLD
                })
                addView(TextView(this@LibraryActivity).apply {
                    text = "PDF, DOCX, Markdown বা TXT ফাইল আমদানি করুন অথবা ‘Open Books’ থেকে ৭০,০০০+ মুক্ত বই অফলাইনে সেভ করুন।"
                    setTextColor(AppColors.muted)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                    setPadding(0, dp(5), 0, dp(10))
                })
                val row = LinearLayout(this@LibraryActivity).apply { orientation = LinearLayout.HORIZONTAL }
                row.addView(chipBtn("+ ফাইল আমদানি", true) { launchImport() })
                row.addView(chipBtn("Open Books", false) {
                    activeNav = NavTab.FILES
                    filesSubTab = FilesSubTab.DISCOVER
                    renderBottomNav()
                    loadOpenBooks()
                })
                addView(row)
            })
            return
        }

        filtered.forEach { d ->
            body.addView(buildAcrobatDocRow(d))
        }
    }

    private fun quickActionTile(
        icon: String,
        label: String,
        color: Int,
        bgHex: String,
        onClick: () -> Unit
    ): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        layoutParams = LinearLayout.LayoutParams(dp(78), LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            marginEnd = dp(10)
        }
        addView(TextView(this@LibraryActivity).apply {
            text = icon
            gravity = Gravity.CENTER
            setTextColor(color)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
            typeface = Typeface.DEFAULT_BOLD
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(18).toFloat()
                setColor(Color.parseColor(bgHex))
                setStroke(dp(1), Color.parseColor("#E0FFFFFF"))
            }
            elevation = dp(2).toFloat()
            layoutParams = LinearLayout.LayoutParams(dp(64), dp(64)).apply {
                bottomMargin = dp(6)
            }
        })
        addView(TextView(this@LibraryActivity).apply {
            text = label
            gravity = Gravity.CENTER
            setTextColor(AppColors.ivory)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            maxLines = 2
        })
        LiquidGlass.attachPressFeedback(this)
        setOnClickListener { onClick() }
    }

    /**
     * Screenshot 6 document list row: mini portrait PDF cover thumbnail, bold title,
     * metadata line (📱 PDF · Date · Size), progress bar if opened, and ⋮ quick menu.
     */
    private fun buildAcrobatDocRow(d: ArtefactDocument): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(12), dp(10), dp(8), dp(10))
        background = LiquidGlass.surface(
            context = this@LibraryActivity,
            tintColor = AppColors.glassFill,
            rimColor = AppColors.glassRim,
            cornerRadiusDp = 18f
        )
        elevation = dp(1).toFloat()
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(9) }

        // Mini portrait thumbnail
        val thumbHost = FrameLayout(this@LibraryActivity).apply {
            layoutParams = LinearLayout.LayoutParams(dp(46), dp(60)).apply {
                marginEnd = dp(12)
            }
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(8).toFloat()
                setColor(Color.parseColor("#EFF3F8"))
                setStroke(dp(1), Color.parseColor("#DCE3EE"))
            }
            clipToOutline = true
        }
        val placeholder = TextView(this@LibraryActivity).apply {
            text = d.format.badge
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor("#0A84FF"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            typeface = Typeface.DEFAULT_BOLD
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        thumbHost.addView(placeholder)
        if (d.format == ArtefactDocFormat.PDF) {
            val cover = ImageView(this@LibraryActivity).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT
                )
            }
            thumbHost.addView(cover)
            lifecycleScope.launch {
                val bmp = ArtefactEnvironment.getOrRenderCoverThumb(this@LibraryActivity, d, 180)
                if (bmp != null) {
                    placeholder.visibility = View.GONE
                    cover.setImageBitmap(bmp)
                }
            }
        }
        addView(thumbHost)

        // Text column
        val textCol = LinearLayout(this@LibraryActivity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        textCol.addView(TextView(this@LibraryActivity).apply {
            text = (if (d.isFavorite) "★ " else "") + d.title
            setTextColor(AppColors.ivory)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f)
            typeface = Typeface.DEFAULT_BOLD
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
        })
        val ts = if (d.lastOpenedAt > 0L) d.lastOpenedAt else d.createdAt
        val dateStr = if (ts > 0L) dateFmt.format(Date(ts)) else d.sourceLabel
        textCol.addView(TextView(this@LibraryActivity).apply {
            text = "📱 ${d.format.badge} · $dateStr · ${ArtefactPdfEngine.formatBytes(d.sizeBytes)}"
            setTextColor(AppColors.muted)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            setPadding(0, dp(3), 0, 0)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        })
        if (d.progressPercent > 0) {
            textCol.addView(ProgressBar(this@LibraryActivity, null, android.R.attr.progressBarStyleHorizontal).apply {
                max = 100
                progress = d.progressPercent
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, dp(4)
                ).apply { topMargin = dp(5) }
            })
        }
        addView(textCol)

        // ⋮ Quick menu button
        addView(TextView(this@LibraryActivity).apply {
            text = "⋮"
            gravity = Gravity.CENTER
            setTextColor(AppColors.muted)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(12), dp(10), dp(10), dp(10))
            setOnClickListener { showDocOptions(d) }
        })

        LiquidGlass.attachPressFeedback(this)
        setOnClickListener { openArtefactDoc(d) }
        setOnLongClickListener {
            showDocOptions(d)
            true
        }
    }

    private fun showHomeSortMenu() {
        val opts = arrayOf(
            if (sortByTitle) "Sort by: Title (✓) → Switch to Recent" else "Sort by: Title (A–Z)",
            "Sort by: Recent",
            if (gridMode) "Switch to List view" else "Switch to Grid view",
            "Import PDF / Document"
        )
        AlertDialog.Builder(this)
            .setTitle("Library options")
            .setItems(opts) { _, which ->
                when (which) {
                    0 -> { sortByTitle = true; renderActiveNav() }
                    1 -> { sortByTitle = false; renderActiveNav() }
                    2 -> { gridMode = !gridMode; renderActiveNav() }
                    3 -> importDocLauncher.launch(arrayOf("application/pdf", "text/*", "image/*"))
                }
            }
            .show()
    }

    private fun showQuickAddDialog() {
        val opts = arrayOf(
            "ফাইল আমদানি (PDF / DOCX / MD / TXT / Image)",
            "নতুন PDF তৈরি ও মার্জ / স্ক্যান",
            "নতুন PDF Space (শেল্ফ)",
            "নোট লিখুন (Study Desk)",
            "বিশ্ব গ্রন্থাগার থেকে বই ডাউনলোড"
        )
        AlertDialog.Builder(this)
            .setTitle("Quick Create & Import")
            .setItems(opts) { _, which ->
                when (which) {
                    0 -> importDocLauncher.launch(
                        arrayOf(
                            "application/pdf",
                            "text/*",
                            "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                            "image/*"
                        )
                    )
                    1 -> startActivity(Intent(this, ArtefactPdfToolsActivity::class.java))
                    2 -> showCreateShelfDialog()
                    3 -> startActivity(Intent(this, ArtefactDeskActivity::class.java).putExtra(ArtefactDeskActivity.EXTRA_INITIAL_TAB, "NOTES"))
                    4 -> {
                        activeNav = NavTab.FILES
                        filesSubTab = FilesSubTab.DISCOVER
                        renderBottomNav()
                        loadOpenBooks()
                    }
                }
            }
            .show()
    }

    // ── TAB 2: CREATE ─────────────────────────────────────────────────────────

    private fun renderCreateTab() {
        envToneIdx = 0
        body.addView(TextView(this).apply {
            text = "Create & Import"
            setTextColor(AppColors.ivory)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(2), dp(8), 0, dp(4))
        })
        body.addView(TextView(this).apply {
            text = "যেকোনো ফাইল আমদানি করুন, নতুন PDF বানান বা স্টাডি নোট তৈরি করুন।"
            setTextColor(AppColors.muted)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setPadding(dp(2), 0, 0, dp(14))
        })

        body.addView(toolRowCard("📥  ডিভাইস থেকে ফাইল আমদানি", "PDF, DOCX, Markdown, TXT, CSV, HTML বা ছবি শেল্ফে যোগ করুন।") {
            importDocLauncher.launch(
                arrayOf(
                    "application/pdf",
                    "text/*",
                    "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                    "image/*"
                )
            )
        })
        body.addView(toolRowCard("📷  ছবি / স্ক্যান → PDF", "বইয়ের পাতার ছবি বা গ্যালারি ইমেজ থেকে Color বা B&W PDF তৈরি করুন।") {
            startActivity(Intent(this, ArtefactPdfToolsActivity::class.java))
        })
        body.addView(toolRowCard("✍️  লেখা / Markdown → PDF", "নোট বা অধ্যায় লিখে সরাসরি প্রিন্ট-রেডি PDF হিসেবে সেভ করুন।") {
            startActivity(Intent(this, ArtefactPdfToolsActivity::class.java))
        })
        body.addView(toolRowCard("⧉  PDF মার্জ / স্প্লিট / অর্গানাইজ", "একাধিক PDF জোড়া লাগান, নির্দিষ্ট পৃষ্ঠা আলাদা করুন বা ৯০° ঘোরান।") {
            startActivity(Intent(this, ArtefactPdfToolsActivity::class.java))
        })
        body.addView(toolRowCard("📝  দ্রুত স্টাডি নোটস", "পড়ার নোট লিখুন, পিন করুন ও PDF তৈরি করুন।") {
            startActivity(Intent(this, ArtefactDeskActivity::class.java).putExtra(ArtefactDeskActivity.EXTRA_INITIAL_TAB, "NOTES"))
        })
    }

    // ── TAB 3: PDF SPACES (Shelves / Collections) ─────────────────────────────

    private fun renderSpacesTab() {
        envToneIdx = 0
        val head = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(2), dp(8), 0, dp(12))
        }
        head.addView(TextView(this).apply {
            text = "PDF Spaces"
            setTextColor(AppColors.ivory)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f)
            typeface = Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        head.addView(chipBtn("+ New Space", true) { showCreateShelfDialog() })
        body.addView(head)

        body.addView(toolRowCard("📚  সব ডকুমেন্ট (${shelfDocs.size})", "সব Space ও ফোল্ডারের বই একসাথে দেখুন।") {
            selectedShelfId = null
            activeNav = NavTab.HOME
            homeFilter = HomeFilter.RECENT
            renderBottomNav()
            refreshShelf()
        })

        if (shelves.isEmpty()) {
            body.addView(card {
                addView(TextView(this@LibraryActivity).apply {
                    text = "এখনও কোনো অতিরিক্ত Space তৈরি করা হয়নি"
                    setTextColor(AppColors.ivory)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f)
                    typeface = Typeface.DEFAULT_BOLD
                })
                addView(TextView(this@LibraryActivity).apply {
                    text = "বিষয় বা কোর্স অনুযায়ী বই সাজাতে ‘+ New Space’ বাটনে চাপুন।"
                    setTextColor(AppColors.muted)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                    setPadding(0, dp(4), 0, 0)
                })
            })
        } else {
            shelves.forEach { s ->
                val count = shelfDocs.count { it.shelfId == s.id }
                body.addView(toolRowCard("◫  ${s.name}", "$count টি ডকুমেন্ট · ট্যাপ করে খুলুন") {
                    selectedShelfId = s.id
                    activeNav = NavTab.HOME
                    homeFilter = HomeFilter.RECENT
                    renderBottomNav()
                    refreshShelf()
                })
            }
        }
    }

    // ── TAB 4: FILES (Local Shelf + Swadhyay Catalog + World Open Books) ──────

    private fun renderFilesTab() {
        val seg = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(4), 0, dp(10))
        }
        FilesSubTab.entries.forEach { sub ->
            seg.addView(chipBtn(sub.label, sub == filesSubTab) {
                filesSubTab = sub
                if (sub == FilesSubTab.DISCOVER && discoverResults.isEmpty() && !discoverLoading) {
                    loadOpenBooks()
                } else {
                    renderActiveNav()
                }
            })
        }
        body.addView(HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            addView(seg)
        })

        when (filesSubTab) {
            FilesSubTab.MY_FILES -> renderMyFilesSubTab()
            FilesSubTab.CATALOG -> renderCatalogTab()
            FilesSubTab.DISCOVER -> renderDiscoverTab()
        }
    }

    private fun renderMyFilesSubTab() {
        val actions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 0, 0, dp(10))
        }
        actions.addView(chipBtn("+ আমদানি", true) {
            importDocLauncher.launch(
                arrayOf(
                    "application/pdf",
                    "text/*",
                    "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                    "image/*"
                )
            )
        })
        actions.addView(chipBtn(if (gridMode) "তালিকা" else "গ্রিড", false) {
            gridMode = !gridMode
            renderActiveNav()
        })
        actions.addView(chipBtn(if (selectedShelfId != null) "সব ফাইল" else "Space ফিল্টার", false) {
            if (selectedShelfId != null) {
                selectedShelfId = null
                refreshShelf()
            } else if (shelves.isNotEmpty()) {
                val names = shelves.map { it.name }.toTypedArray()
                AlertDialog.Builder(this)
                    .setTitle("Space নির্বাচন করুন")
                    .setItems(names) { _, i ->
                        selectedShelfId = shelves[i].id
                        refreshShelf()
                    }
                    .show()
            }
        })
        body.addView(HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            addView(actions)
        })

        if (shelfDocs.isEmpty()) {
            body.addView(card {
                addView(TextView(this@LibraryActivity).apply {
                    text = "কোনো ফাইল পাওয়া যায়নি"
                    setTextColor(AppColors.ivory)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                    typeface = Typeface.DEFAULT_BOLD
                })
                addView(TextView(this@LibraryActivity).apply {
                    text = "‘+ আমদানি’ দিয়ে PDF/DOCX/MD/TXT যোগ করুন বা ‘বিশ্ব গ্রন্থাগার’ থেকে ডাউনলোড করুন।"
                    setTextColor(AppColors.muted)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                    setPadding(0, dp(4), 0, 0)
                })
            })
            return
        }

        if (gridMode) {
            var row: LinearLayout? = null
            shelfDocs.forEachIndexed { idx, d ->
                if (idx % 2 == 0) {
                    row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                    body.addView(row)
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
            shelfDocs.forEach { d -> body.addView(buildAcrobatDocRow(d)) }
        }
    }

    private fun buildShelfDocCard(d: ArtefactDocument): LinearLayout = card {
        if (d.format == ArtefactDocFormat.PDF) {
            val cover = ImageView(this@LibraryActivity).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
                setBackgroundColor(Color.parseColor("#E9EEF5"))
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
        top.addView(TextView(this@LibraryActivity).apply {
            text = if (d.isFavorite) "★" else "☆"
            setTextColor(Color.parseColor("#D98A0B"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            setPadding(dp(8), 0, 0, 0)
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
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = Typeface.DEFAULT_BOLD
            maxLines = 2
            setPadding(0, dp(2), 0, dp(2))
        })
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
            if (d.isFavorite) "Star সরান" else "Star দিন",
            "তথ্য ও Space পরিবর্তন",
            "PDF টুলসে খুলুন",
            "শেয়ার করুন",
            "মুছে ফেলুন"
        )
        AlertDialog.Builder(this)
            .setTitle(d.title)
            .setItems(opts) { _, which ->
                when (which) {
                    0 -> openArtefactDoc(d)
                    1 -> lifecycleScope.launch {
                        store.toggleFavorite(d.id, !d.isFavorite)
                        refreshShelf()
                    }
                    2 -> showEditDocMetaDialog(d)
                    3 -> startActivity(
                        Intent(this, ArtefactPdfToolsActivity::class.java)
                            .putExtra(ArtefactPdfToolsActivity.EXTRA_DOC_ID, d.id)
                    )
                    4 -> runCatching {
                        val uri = store.getShareableUri(File(d.filePath))
                        val i = Intent(Intent.ACTION_SEND).apply {
                            type = "*/*"
                            putExtra(Intent.EXTRA_STREAM, uri)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        startActivity(Intent.createChooser(i, "শেয়ার করুন"))
                    }
                    5 -> lifecycleScope.launch {
                        store.deleteDocument(d.id)
                        refreshShelf()
                    }
                }
            }
            .show()
    }

    private fun showCreateShelfDialog() {
        val input = EditText(this).apply { hint = "নতুন Space / ফোল্ডারের নাম" }
        AlertDialog.Builder(this)
            .setTitle("নতুন PDF Space")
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
            .setNeutralButton("Space বদলান") { _, _ ->
                AlertDialog.Builder(this)
                    .setTitle("Space নির্বাচন করুন")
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

    // ── Swadhyay Downloadable Catalog (100% preserved) ────────────────────────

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
                            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f)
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
                                entry.status == LibraryBookStatus.DOWNLOADED -> "✅ ডাউনলোড করা আছে — পড়তে চাপুন"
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

    // ── World Open Books (70,000+ via Gutendex) ───────────────────────────────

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
            setPadding(dp(12), dp(9), dp(12), dp(9))
            GlowBox.applyTo(this, GlowBox.panel(this@LibraryActivity, AppColors.border, AppColors.surface, 12f), haloDp = 2)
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
                        renderActiveNav()
                        ArtefactOpenBooksClient.downloadToShelf(store, book) { msg ->
                            runOnUiThread {
                                discoverDownloading = discoverDownloading + (book.id to msg)
                                if (activeNav == NavTab.FILES && filesSubTab == FilesSubTab.DISCOVER) renderActiveNav()
                            }
                        }.onSuccess { savedDoc ->
                            discoverDownloading = discoverDownloading - book.id
                            Toast.makeText(this@LibraryActivity, "শেল্ফে সেভ হয়েছে!", Toast.LENGTH_SHORT).show()
                            refreshShelf()
                            openArtefactDoc(savedDoc)
                        }.onFailure { e ->
                            discoverDownloading = discoverDownloading - book.id
                            Toast.makeText(this@LibraryActivity, "ডাউনলোড ব্যর্থ: ${e.message}", Toast.LENGTH_LONG).show()
                            if (activeNav == NavTab.FILES && filesSubTab == FilesSubTab.DISCOVER) renderActiveNav()
                        }
                    }
                })
            })
        }
    }

    // ── TAB 5: TOOLS & STUDY DESK ─────────────────────────────────────────────

    private var envToneIdx = 0

    private fun renderToolsTab() {
        envToneIdx = 0
        body.addView(sectionHeader("Artefact PDF ও ডকুমেন্ট টুলস"))
        body.addView(toolRowCard("📑  PDF মার্জ / স্প্লিট / ঘোরান / সাজান", "একাধিক PDF জোড়া লাগান, নির্দিষ্ট পৃষ্ঠা আলাদা করুন, ৯০° ঘোরান বা পেজ মুছুন।") {
            startActivity(Intent(this, ArtefactPdfToolsActivity::class.java))
        })
        body.addView(toolRowCard("📷  ছবি / স্ক্যান → PDF", "বইয়ের পাতার ছবি বা গ্যালারি ইমেজ থেকে Color বা B&W PDF তৈরি করুন।") {
            startActivity(Intent(this, ArtefactPdfToolsActivity::class.java))
        })
        body.addView(toolRowCard("✍️  ডিজিটাল সিগনেচার ও নোট→PDF", "স্বাক্ষর আঁকুন, PDF-এ স্ট্যাম্প বসান, অথবা Markdown/লেখা থেকে PDF বানান।") {
            startActivity(Intent(this, ArtefactPdfToolsActivity::class.java))
        })

        body.addView(sectionHeader("Artefact স্টাডি ডেস্ক"))
        body.addView(toolRowCard("📝  দ্রুত নোটস (Quick Notes)", "পড়ার নোট লিখুন, পিন করুন ও এক ট্যাপে PDF বানান।") {
            startActivity(Intent(this, ArtefactDeskActivity::class.java).putExtra(ArtefactDeskActivity.EXTRA_INITIAL_TAB, "NOTES"))
        })
        body.addView(toolRowCard("☑  পড়ার তালিকা (To-Do Checklists)", "কোন বই বা অধ্যায় কখন পড়বেন তার তালিকা রাখুন।") {
            startActivity(Intent(this, ArtefactDeskActivity::class.java).putExtra(ArtefactDeskActivity.EXTRA_INITIAL_TAB, "TODOS"))
        })
        body.addView(toolRowCard("🎙  ভয়েস মেমো (Waveform)", "বই পড়ার সময় ভয়েস নোট রেকর্ড ও প্লে করুন।") {
            startActivity(Intent(this, ArtefactDeskActivity::class.java).putExtra(ArtefactDeskActivity.EXTRA_INITIAL_TAB, "VOICE"))
        })
        body.addView(toolRowCard("🖼  ফটো নোট (Rotate & B&W)", "ছবির ক্যাপশন, রোটেশন ও সাদা-কালো ফিল্টারসহ নোট রাখুন।") {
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
                renderActiveNav()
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

    private fun toolRowCard(title: String, desc: String, onClick: () -> Unit): LinearLayout {
        val tone = Tone.forIndex(envToneIdx++)
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(10) }
            background = LiquidGlass.toneCard(this@LibraryActivity, tone, cornerRadiusDp = 22f)
            LiquidGlass.attachPressFeedback(this)
            addView(TextView(this@LibraryActivity).apply {
                text = title
                setTextColor(tone.inkColor)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                typeface = Typeface.DEFAULT_BOLD
            })
            addView(TextView(this@LibraryActivity).apply {
                text = desc
                setTextColor(tone.accentColor)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setPadding(0, dp(3), 0, 0)
            })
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
        setTextColor(if (filled) Color.WHITE else AppColors.ivory)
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
