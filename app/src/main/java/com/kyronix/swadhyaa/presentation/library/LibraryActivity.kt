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
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.kyronix.swadhyaa.data.artefact.ArtefactDocFormat
import com.kyronix.swadhyaa.data.artefact.ArtefactDocument
import com.kyronix.swadhyaa.data.artefact.ArtefactEnvironment
import com.kyronix.swadhyaa.data.artefact.ArtefactLibraryStore
import com.kyronix.swadhyaa.data.artefact.ArtefactOpenBook
import com.kyronix.swadhyaa.data.artefact.ArtefactOpenBooksClient
import com.kyronix.swadhyaa.data.artefact.ArtefactSourceType
import com.kyronix.swadhyaa.presentation.artefact.ArtefactDeskActivity
import com.kyronix.swadhyaa.presentation.artefact.ArtefactDocReaderActivity
import com.kyronix.swadhyaa.presentation.artefact.ArtefactPdfReaderActivity
import com.kyronix.swadhyaa.ui.glass.Candy
import com.kyronix.swadhyaa.ui.glass.LiquidGlass
import com.kyronix.swadhyaa.ui.theme.AppColors
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Focused Reader-only Library screen (no PDF Tools, Create PDF, Edit PDF,
 * Combine, Compress, OCR, or PDF Studio hubs).
 *
 * Uses Android Storage Access Framework (`ACTION_OPEN_DOCUMENT`) with
 * persistable URI grants so external files are never silently duplicated.
 * Users can explicitly request an app-managed offline copy, remove an item
 * from the library without deleting the source, or delete an offline copy
 * with confirmation.
 */
class LibraryActivity : AppCompatActivity() {

    private enum class SourceFilter(val label: String) {
        RECENT("Recent"),
        STARRED("Starred"),
        DEVICE("On device"),
        CLOUD("Cloud / Providers"),
        OPEN_BOOKS("Open Books")
    }

    private val store by lazy { ArtefactLibraryStore.getInstance(applicationContext) }
    private val density by lazy { resources.displayMetrics.density }
    private fun dp(v: Int) = (v * density).toInt()

    private var activeFilter = SourceFilter.RECENT
    private var allDocs: List<ArtefactDocument> = emptyList()
    private var searchQuery = ""
    private var discoverResults: List<ArtefactOpenBook> = emptyList()
    private var discoverLoading = false
    private var reconnectDocId: String? = null

    private lateinit var root: LinearLayout
    private lateinit var searchBox: EditText
    private lateinit var filterRow: LinearLayout
    private lateinit var listContainer: LinearLayout

    private val openPdfLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
            val data = res.data ?: return@registerForActivityResult
            val uri = data.data ?: return@registerForActivityResult
            val flags = data.flags
            val targetReconnectId = reconnectDocId
            reconnectDocId = null
            lifecycleScope.launch {
                if (targetReconnectId != null) {
                    val existing = store.getDocumentById(targetReconnectId)
                    if (existing != null) {
                        runCatching {
                            contentResolver.takePersistableUriPermission(
                                uri,
                                flags and (Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
                            )
                        }
                        store.insertDocument(
                            existing.copy(
                                sourceUri = uri.toString(),
                                providerAuthority = uri.authority,
                                lastVerifiedAt = System.currentTimeMillis()
                            )
                        )
                        Toast.makeText(this@LibraryActivity, "Document access reconnected.", Toast.LENGTH_SHORT).show()
                        refreshDocs()
                        return@launch
                    }
                }
                store.registerSafUriReference(uri, flags, sourceLabel = "On device")
                    .onSuccess { doc ->
                        refreshDocs()
                        openDocument(doc)
                    }
                    .onFailure { err ->
                        Toast.makeText(this@LibraryActivity, err.message ?: "Unable to open file", Toast.LENGTH_LONG).show()
                    }
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildUi()
        refreshDocs()
    }

    override fun onResume() {
        super.onResume()
        refreshDocs()
    }

    private fun buildUi() {
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(AppColors.bg)
        }

        // Top Bar
        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = LiquidGlass.dock(this@LibraryActivity, cornerRadiusDp = 22f)
            setPadding(dp(10), dp(8), dp(10), dp(8))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(dp(12), dp(12), dp(12), dp(6)) }
        }
        topBar.addView(chipBtn("‹", false) { finish() })
        topBar.addView(TextView(this).apply {
            text = "PDF Reader Library"
            setTextColor(AppColors.ivory)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
            typeface = Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(8)
            }
        })
        topBar.addView(chipBtn("Study Desk", false) {
            startActivity(Intent(this, ArtefactDeskActivity::class.java))
        })
        topBar.addView(chipBtn("Open PDF", true) { launchSafPicker() })
        root.addView(topBar)

        // Search Bar
        searchBox = EditText(this).apply {
            hint = "Search by filename or metadata…"
            setTextColor(AppColors.ivory)
            setHintTextColor(AppColors.muted)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setPadding(dp(14), dp(10), dp(14), dp(10))
            background = LiquidGlass.dock(this@LibraryActivity, cornerRadiusDp = 18f)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(dp(12), dp(2), dp(12), dp(8)) }
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                    searchQuery = s?.toString().orEmpty()
                    renderList()
                }
                override fun afterTextChanged(s: Editable?) {}
            })
        }
        root.addView(searchBox)

        // Source Filter Strip
        filterRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(12), 0, dp(12), dp(8))
        }
        root.addView(HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            addView(filterRow)
        })

        // Document List Scroll
        val scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
            )
        }
        listContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(4), dp(12), dp(24))
        }
        scroll.addView(listContainer)
        root.addView(scroll)

        setContentView(root)
        renderFilters()
    }

    private fun renderFilters() {
        filterRow.removeAllViews()
        SourceFilter.entries.forEach { filter ->
            val selected = filter == activeFilter
            filterRow.addView(chipBtn(filter.label, selected) {
                activeFilter = filter
                renderFilters()
                if (filter == SourceFilter.OPEN_BOOKS && discoverResults.isEmpty() && !discoverLoading) {
                    loadOpenBooks()
                } else {
                    renderList()
                }
            }.apply {
                (layoutParams as? LinearLayout.LayoutParams)?.marginEnd = dp(6)
            })
        }
    }

    private fun refreshDocs() {
        lifecycleScope.launch {
            allDocs = store.getDocuments(query = "")
            renderList()
        }
    }

    private fun launchSafPicker(forReconnectDocId: String? = null) {
        reconnectDocId = forReconnectDocId
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "application/pdf"
            putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("application/pdf", "text/plain", "text/markdown"))
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
        }
        openPdfLauncher.launch(intent)
    }

    private fun renderList() {
        listContainer.removeAllViews()
        if (activeFilter == SourceFilter.OPEN_BOOKS) {
            renderOpenBooks()
            return
        }

        val q = searchQuery.trim().lowercase(Locale.ROOT)
        val filtered = allDocs.filter { doc ->
            val matchesFilter = when (activeFilter) {
                SourceFilter.RECENT -> true
                SourceFilter.STARRED -> doc.isFavorite
                SourceFilter.DEVICE -> doc.sourceType != ArtefactSourceType.CLOUD_PROVIDER
                SourceFilter.CLOUD -> doc.sourceType == ArtefactSourceType.CLOUD_PROVIDER
                SourceFilter.OPEN_BOOKS -> false
            }
            val matchesQuery = q.isEmpty() ||
                doc.title.lowercase(Locale.ROOT).contains(q) ||
                doc.author.lowercase(Locale.ROOT).contains(q) ||
                doc.sourceLabel.lowercase(Locale.ROOT).contains(q)
            matchesFilter && matchesQuery
        }

        if (filtered.isEmpty()) {
            listContainer.addView(TextView(this).apply {
                text = "No documents here yet.\nTap \"Open PDF\" to select a PDF from your device or an installed cloud provider (Google Drive, OneDrive, Dropbox)."
                setTextColor(AppColors.muted)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                gravity = Gravity.CENTER
                setPadding(dp(20), dp(48), dp(20), dp(20))
            })
            return
        }

        val sdf = SimpleDateFormat("MMM d", Locale.getDefault())
        filtered.forEach { doc ->
            val accessible = isDocumentAccessible(doc)
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                background = LiquidGlass.dock(this@LibraryActivity, cornerRadiusDp = 18f)
                setPadding(dp(12), dp(12), dp(10), dp(12))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(8) }
                setOnClickListener {
                    if (!accessible) {
                        Toast.makeText(this@LibraryActivity, "Access lost. Reconnect this document.", Toast.LENGTH_SHORT).show()
                        launchSafPicker(doc.id)
                    } else {
                        openDocument(doc)
                    }
                }
            }

            // Cover Thumbnail (cached only — no Kotlin PDF rendering!)
            val thumb = ImageView(this).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
                setBackgroundColor(0x180A84FF)
                layoutParams = LinearLayout.LayoutParams(dp(44), dp(58)).apply { marginEnd = dp(12) }
            }
            lifecycleScope.launch {
                val bmp = ArtefactEnvironment.getCachedCoverThumb(this@LibraryActivity, doc, 180)
                if (bmp != null) thumb.setImageBitmap(bmp)
            }
            card.addView(thumb)

            // Meta column
            val metaCol = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            metaCol.addView(TextView(this).apply {
                text = doc.title
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
                setTextColor(AppColors.ivory)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f)
                typeface = Typeface.DEFAULT_BOLD
            })
            val dateStr = if (doc.lastOpenedAt > 0L) sdf.format(Date(doc.lastOpenedAt)) else "New"
            val sizeStr = if (doc.sizeBytes > 0L) ArtefactEnvironment.formatBytes(doc.sizeBytes) else "Provider URI"
            val progressStr = if (doc.pageCount > 0) " · ${doc.progressPercent}%" else ""
            val offlineBadge = if (doc.hasOfflineCopy) " · Offline" else ""
            val accessBadge = if (!accessible) " · Reconnect required" else ""
            metaCol.addView(TextView(this).apply {
                text = "${doc.format.badge} · $dateStr · $sizeStr$progressStr$offlineBadge$accessBadge"
                setTextColor(if (accessible) AppColors.muted else 0xFFD97706.toInt())
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                setPadding(0, dp(3), 0, 0)
            })
            card.addView(metaCol)

            // Star toggle
            card.addView(TextView(this).apply {
                text = if (doc.isFavorite) "★" else "☆"
                setTextColor(if (doc.isFavorite) AppColors.goldBright else AppColors.muted)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
                setPadding(dp(8), dp(6), dp(8), dp(6))
                setOnClickListener {
                    lifecycleScope.launch {
                        store.toggleFavorite(doc.id, !doc.isFavorite)
                        refreshDocs()
                    }
                }
            })

            // More menu
            card.addView(TextView(this).apply {
                text = "⋮"
                setTextColor(AppColors.ivory)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
                setPadding(dp(8), dp(6), dp(6), dp(6))
                setOnClickListener { showDocMenu(doc, accessible) }
            })

            listContainer.addView(card)
        }
    }

    private fun isDocumentAccessible(doc: ArtefactDocument): Boolean {
        if (doc.offlineCopyPath != null && File(doc.offlineCopyPath).exists()) return true
        if (doc.filePath.isNotBlank() && File(doc.filePath).exists()) return true
        val uriStr = doc.sourceUri ?: return false
        return runCatching {
            contentResolver.openInputStream(Uri.parse(uriStr))?.use { true } ?: false
        }.getOrDefault(false)
    }

    private fun showDocMenu(doc: ArtefactDocument, accessible: Boolean) {
        val actions = mutableListOf<String>()
        if (accessible) actions += "Open"
        else actions += "Reconnect / Reselect"
        if (!doc.sourceUri.isNullOrBlank() && doc.offlineCopyPath.isNullOrBlank()) {
            actions += "Make available offline"
        }
        if (accessible) actions += "Share"
        actions += "Remove from library (keep source file)"
        if (doc.hasOfflineCopy) actions += "Delete offline copy"

        AlertDialog.Builder(this)
            .setTitle(doc.title)
            .setItems(actions.toTypedArray()) { _, i ->
                when (actions[i]) {
                    "Open" -> openDocument(doc)
                    "Reconnect / Reselect" -> launchSafPicker(doc.id)
                    "Make available offline" -> {
                        lifecycleScope.launch {
                            store.makeOfflineCopy(doc.id)
                                .onSuccess {
                                    Toast.makeText(
                                        this@LibraryActivity,
                                        "Saved private offline copy. Uninstalling the app removes this copy.",
                                        Toast.LENGTH_LONG
                                    ).show()
                                    refreshDocs()
                                }
                                .onFailure { err ->
                                    Toast.makeText(this@LibraryActivity, err.message ?: "Offline copy failed", Toast.LENGTH_LONG).show()
                                }
                        }
                    }
                    "Share" -> shareDocument(doc)
                    "Remove from library (keep source file)" -> {
                        lifecycleScope.launch {
                            store.removeFromLibraryOnly(doc.id)
                            refreshDocs()
                        }
                    }
                    "Delete offline copy" -> {
                        AlertDialog.Builder(this)
                            .setTitle("Delete Offline Copy?")
                            .setMessage("This removes Swadhyay's private offline copy. Any external source file remains untouched.")
                            .setPositiveButton("Delete") { _, _ ->
                                lifecycleScope.launch {
                                    store.deleteOfflineCopy(doc.id)
                                    refreshDocs()
                                }
                            }
                            .setNegativeButton("Cancel", null)
                            .show()
                    }
                }
            }
            .show()
    }

    private fun openDocument(doc: ArtefactDocument) {
        val target = if (doc.format == ArtefactDocFormat.PDF) {
            ArtefactPdfReaderActivity::class.java
        } else {
            ArtefactDocReaderActivity::class.java
        }
        startActivity(Intent(this, target).putExtra(ArtefactPdfReaderActivity.EXTRA_DOC_ID, doc.id))
    }

    private fun shareDocument(doc: ArtefactDocument) {
        val uri = when {
            !doc.sourceUri.isNullOrBlank() && doc.sourceType != ArtefactSourceType.APP_MANAGED -> Uri.parse(doc.sourceUri)
            doc.offlineCopyPath != null && File(doc.offlineCopyPath).exists() -> store.getShareableUri(File(doc.offlineCopyPath))
            doc.filePath.isNotBlank() && File(doc.filePath).exists() -> store.getShareableUri(File(doc.filePath))
            else -> null
        } ?: return
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = if (doc.format == ArtefactDocFormat.PDF) "application/pdf" else "*/*"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivity(Intent.createChooser(intent, "Share"))
    }

    private fun loadOpenBooks() {
        discoverLoading = true
        renderList()
        lifecycleScope.launch {
            discoverResults = runCatching {
                ArtefactOpenBooksClient.searchBooks("", "", "")
            }.getOrDefault(emptyList())
            discoverLoading = false
            renderList()
        }
    }

    private fun renderOpenBooks() {
        if (discoverLoading) {
            listContainer.addView(TextView(this).apply {
                text = "Loading public-domain books…"
                setTextColor(AppColors.muted)
                setPadding(dp(16), dp(32), dp(16), dp(16))
                gravity = Gravity.CENTER
            })
            return
        }
        discoverResults.forEach { book ->
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = LiquidGlass.dock(this@LibraryActivity, cornerRadiusDp = 16f)
                setPadding(dp(14), dp(12), dp(14), dp(12))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(8) }
                addView(TextView(this@LibraryActivity).apply {
                    text = book.title
                    setTextColor(AppColors.ivory)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f)
                    typeface = Typeface.DEFAULT_BOLD
                })
                addView(TextView(this@LibraryActivity).apply {
                    text = book.authors
                    setTextColor(AppColors.muted)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                })
            }
            listContainer.addView(card)
        }
    }

    private fun chipBtn(label: String, primary: Boolean, onClick: () -> Unit): TextView = TextView(this).apply {
        text = label
        setTextColor(if (primary) android.graphics.Color.WHITE else AppColors.ivory)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        typeface = if (primary) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        setPadding(dp(12), dp(8), dp(12), dp(8))
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
        )
        background = LiquidGlass.pill(this@LibraryActivity, Candy.Sky, filled = primary, cornerRadiusDp = 16f)
        LiquidGlass.attachPressFeedback(this)
        setOnClickListener { onClick() }
    }
}
