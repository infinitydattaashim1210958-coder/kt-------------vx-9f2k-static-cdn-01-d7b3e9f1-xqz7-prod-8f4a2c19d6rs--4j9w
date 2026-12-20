package com.kyronix.swadhyaa.presentation.artefact

import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.kyronix.swadhyaa.data.artefact.ArtefactDocFormat
import com.kyronix.swadhyaa.data.artefact.ArtefactDocument
import com.kyronix.swadhyaa.data.artefact.ArtefactLibraryStore
import com.kyronix.swadhyaa.data.artefact.ArtefactPdfEngine
import com.kyronix.swadhyaa.ui.glass.LiquidGlass
import com.kyronix.swadhyaa.ui.theme.AppColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/**
 * Native Android Dockyard Hub — Unified PDF & Document Platform.
 *
 * Accessible directly from the upper-left collapsible hamburger menu in ShellActivity.
 * Every runnable tool here executes natively offline via Android PdfRenderer / PdfDocument /
 * Bitmap / Canvas / java.util.zip (zero external server uploads, zero fake buttons).
 * Capabilities requiring external binaries (LibreOffice, qpdf AES-256, PKCS#12/PAdES,
 * direct vector text editing, XFA, CLI/REST/MCP) are explicitly marked with honest status badges.
 */
class DockyardActivity : AppCompatActivity() {

    private enum class HubTab(val label: String) {
        TOOLS("টুলস"),
        JOBS("হিস্ট্রি"),
        STATUS("স্ট্যাটাস ও লাইসেন্স")
    }

    private enum class CapStatus(val badge: String, val bgHex: String, val fgHex: String) {
        IMPLEMENTED("Native", "#E6F4EC", "#1F6E4A"),
        DELEGATED("Swadhyay", "#F5ECE6", "#B44C1E"),
        EXTERNAL("External Req.", "#FDF3E3", "#9A5B0C"),
        UNAVAILABLE("Unavailable", "#F1ECE1", "#635D52"),
        PLANNED("Planned", "#F1ECE1", "#635D52")
    }

    private data class CategoryMeta(val id: String, val label: String)

    private data class Capability(
        val id: String,
        val category: String,
        val title: String,
        val subtitle: String,
        val engine: String,
        val status: CapStatus,
        val note: String,
        val action: String
    )

    private val categories = listOf(
        CategoryMeta("all", "সব (All)"),
        CategoryMeta("conversion", "কনভার্সন"),
        CategoryMeta("organization", "অর্গানাইজ"),
        CategoryMeta("editing", "এডিটিং"),
        CategoryMeta("annotations", "অ্যানোটেশন"),
        CategoryMeta("forms", "ফর্মস"),
        CategoryMeta("security", "সিকিউরিটি"),
        CategoryMeta("signatures", "সিগনেচার"),
        CategoryMeta("ocr", "স্ক্যান ও OCR"),
        CategoryMeta("optimization", "অপ্টিমাইজ"),
        CategoryMeta("structure", "স্ট্রাকচার"),
        CategoryMeta("viewer", "রিডার ও ডেস্ক"),
        CategoryMeta("automation", "অটোমেশন ও ZIP")
    )

    private val capabilities = listOf(
        // 1. Conversion
        Capability("PDF-CONV-001", "conversion", "Images → PDF (Color)", "একাধিক ছবি একত্রে মাল্টি-পেজ PDF বানান।", "Android PdfDocument", CapStatus.IMPLEMENTED, "সম্পূর্ণ অফলাইন।", "img2pdf"),
        Capability("PDF-CONV-002", "conversion", "Scan → PDF (B&W Grayscale)", "ডকুমেন্ট ছবিকে সাদা-কালো স্ক্যান PDF করুন।", "Android PdfDocument", CapStatus.IMPLEMENTED, "সম্পূর্ণ অফলাইন।", "scan2pdf"),
        Capability("PDF-CONV-003", "conversion", "Text / Markdown → PDF", "লেখা বা Markdown থেকে পৃষ্ঠাভিত্তিক PDF তৈরি করুন।", "StaticLayout + PdfDocument", CapStatus.IMPLEMENTED, "Unicode / বাংলা সমর্থিত।", "txt2pdf"),
        Capability("PDF-CONV-004", "conversion", "DOCX → Text / PDF", "DOCX ফাইল থেকে টেক্সট বের করে PDF-এ সেভ করুন।", "ZipInputStream + XmlPullParser", CapStatus.IMPLEMENTED, "টেক্সট ও প্যারাগ্রাফ এক্সট্রাক্ট করে।", "docx2pdf"),
        Capability("PDF-CONV-005", "conversion", "PDF → Images ZIP (Color PNG)", "প্রতিটি পৃষ্ঠা PNG হিসেবে ZIP প্যাকেজে এক্সপোর্ট করুন।", "PdfRenderer + ZipOutputStream", CapStatus.IMPLEMENTED, "সম্পূর্ণ অফলাইন।", "pdf2imgZip"),
        Capability("PDF-CONV-006", "conversion", "PDF → Grayscale Images ZIP", "সব পৃষ্ঠা সাদা-কালো PNG ZIP হিসেবে এক্সপোর্ট করুন।", "PdfRenderer + ColorMatrix", CapStatus.IMPLEMENTED, "সম্পূর্ণ অফলাইন।", "pdf2grayZip"),
        Capability("PDF-CONV-007", "conversion", "PDF → Inspection JSON Report", "পৃষ্ঠা, মাপ, নিরাপত্তা টোকেন ও সতর্কতা JSON-এ সেভ করুন।", "Native Inspector + JSONObject", CapStatus.IMPLEMENTED, "সম্পূর্ণ অফলাইন।", "pdf2json"),
        Capability("PDF-CONV-008", "conversion", "Office / EPUB / CAD / PDF/A", "উন্নত ফরম্যাট কনভার্সনের জন্য LibreOffice / সার্ভার প্রয়োজন।", "External Optional", CapStatus.EXTERNAL, "অ্যান্ড্রয়েডে বিল্ট-ইন LibreOffice নেই।", "info"),

        // 2. Organization
        Capability("PDF-ORG-001", "organization", "Merge Multiple PDFs", "২ বা ততোধিক PDF একত্রে একটি ফাইলে মার্জ করুন।", "PdfRenderer + PdfDocument", CapStatus.IMPLEMENTED, "সম্পূর্ণ অফলাইন।", "merge"),
        Capability("PDF-ORG-002", "organization", "Alternate Mix (Interleave) PDFs", "২টি PDF-এর পৃষ্ঠা একান্তরভাবে (A1, B1, A2…) সাজান।", "PdfRenderer + PdfDocument", CapStatus.IMPLEMENTED, "স্ক্যানার উভয় পৃষ্ঠা মেশাতে উপযোগী।", "mix"),
        Capability("PDF-ORG-003", "organization", "Split / Extract Page Range", "যেমন 1-3, 5, 8-10 দিয়ে আলাদা PDF বানান।", "PdfRenderer + PdfDocument", CapStatus.IMPLEMENTED, "Artefact টুলস দিয়ে চলে।", "openTools"),
        Capability("PDF-ORG-004", "organization", "Split Odd / Even Pages", "শুধু বিজোড় (1,3,5…) বা জোড় (2,4,6…) পৃষ্ঠা বের করুন।", "PdfRenderer + PdfDocument", CapStatus.IMPLEMENTED, "সম্পূর্ণ অফলাইন।", "splitOddEven"),
        Capability("PDF-ORG-005", "organization", "Insert Pages from Another PDF", "একটি PDF-এর নির্দিষ্ট পৃষ্ঠার পর অন্য PDF যোগ করুন।", "PdfRenderer + PdfDocument", CapStatus.IMPLEMENTED, "সম্পূর্ণ অফলাইন।", "insertPages"),
        Capability("PDF-ORG-006", "organization", "Organize / Rotate / Delete Pages", "ক্রম বদলান, ৯০° ঘোরান বা পৃষ্ঠা বাদ দিন।", "ArtefactPdfToolsActivity", CapStatus.DELEGATED, "ইন্টারেক্টিভ তালিকা ভিউ সহ।", "openTools"),
        Capability("PDF-ORG-007", "organization", "Crop Page Margins", "সব পৃষ্ঠার চারপাশের ফাঁকা মার্জিন কেটে ছোট করুন।", "PdfRenderer + PdfDocument", CapStatus.IMPLEMENTED, "শতাংশ অনুযায়ী ক্রপ করে।", "crop"),
        Capability("PDF-ORG-008", "organization", "Resize / Standardize (A4 / Letter / Legal)", "সব পৃষ্ঠা একই স্ট্যান্ডার্ড মাপে সাজান।", "PdfRenderer + PdfDocument", CapStatus.IMPLEMENTED, "পোর্ট্রেট ও ল্যান্ডস্কেপ উভয়।", "resize"),
        Capability("PDF-ORG-009", "organization", "N-Up Sheet Layout (2-Up / 4-Up)", "একটি পৃষ্ঠায় ২ বা ৪টি পৃষ্ঠা প্রিন্টের জন্য বসান।", "PdfRenderer + PdfDocument", CapStatus.IMPLEMENTED, "হ্যান্ডআউট ও নোটের জন্য উপযোগী।", "nup"),
        Capability("PDF-ORG-010", "organization", "Saddle-Stitch Booklet Imposition", "৪-এর গুণিতকে প্যাড করে বুকলেট প্রিন্ট ক্রমে সাজান।", "PdfRenderer + PdfDocument", CapStatus.IMPLEMENTED, "সম্পূর্ণ অফলাইন।", "booklet"),
        Capability("PDF-ORG-011", "organization", "Bates Numbering (Legal/Archival)", "প্রতিটি পৃষ্ঠায় SWAD-00001 ইত্যাদি ক্রমিক নম্বর বসান।", "PdfRenderer + Canvas", CapStatus.IMPLEMENTED, "প্রিফিক্স ও শুরুর সংখ্যা কাস্টমাইজযোগ্য।", "bates"),
        Capability("PDF-ORG-012", "organization", "Page Numbers / Footer Stamp", "প্রতিটি পৃষ্ঠার নিচে পৃষ্ঠা নম্বর ও লেবেল যোগ করুন।", "PdfRenderer + Canvas", CapStatus.IMPLEMENTED, "সম্পূর্ণ অফলাইন।", "pageNumbers"),

        // 3. Editing
        Capability("PDF-EDIT-001", "editing", "Diagonal Text Watermark", "প্রতিটি পৃষ্ঠায় হালকা তেরছা ওয়াটারমার্ক বসান।", "PdfRenderer + Canvas", CapStatus.IMPLEMENTED, "বাংলা ও ইংরেজি উভয় টেক্সট।", "watermark"),
        Capability("PDF-EDIT-002", "editing", "Page Background Tint Layer", "চোখের আরামের জন্য পৃষ্ঠায় সেপিয়া/হালকা রঙের টিন্ট দিন।", "PdfRenderer + Canvas", CapStatus.IMPLEMENTED, "অফলাইন রিডিংয়ের জন্য উপযোগী।", "bgTint"),
        Capability("PDF-EDIT-003", "editing", "Direct In-Place Vector / Text Editing", "বিদ্যমান PDF ভেক্টর টেক্সট সরাসরি এডিট করা।", "Unavailable Natively", CapStatus.UNAVAILABLE, "Android PdfRenderer কেবল রিড-অনলি রেন্ডারিং দেয়।", "info"),

        // 4. Annotations
        Capability("PDF-ANNO-001", "annotations", "Pen, Highlighter & Sticky Notes", "পৃষ্ঠায় আঁকুন, হাইলাইট করুন ও স্টিকি নোট রাখুন।", "ArtefactPdfReaderActivity", CapStatus.DELEGATED, "বার্ন-ইন PDF এক্সপোর্ট সহ।", "openReader"),

        // 5. Forms
        Capability("PDF-FORM-001", "forms", "Detect AcroForm & XFA Flags", "PDF-এ ইন্টারঅ্যাক্টিভ ফর্ম বা XFA আছে কি না যাচাই করুন।", "Native Token Inspector", CapStatus.IMPLEMENTED, "কেবল স্ট্রাকচার ডিটেকশন; এডিটিং নয়।", "inspect"),
        Capability("PDF-FORM-002", "forms", "Interactive Form Filling / XFA", "ফর্ম ফিল্ড এডিট ও ফ্ল্যাটেন করার জন্য বাহ্যিক ইঞ্জিন বা ওয়েব ডকইয়ার্ড ব্যবহার করুন।", "External / Web Dockyard", CapStatus.EXTERNAL, "Android PdfRenderer ফর্ম এডিট সাপোর্ট করে না।", "info"),

        // 6. Security
        Capability("PDF-SEC-001", "security", "Security & Risk Token Scanner", "/JavaScript, /Launch, /OpenAction, /AA ইত্যাদি স্ক্যান করুন।", "Native Token Inspector", CapStatus.IMPLEMENTED, "সম্পূর্ণ অফলাইন।", "inspect"),
        Capability("PDF-SEC-002", "security", "Sanitize & Flatten Clean Copy", "স্ক্রিপ্ট, মেটাডেটা ও অ্যাকশন বাদ দিয়ে পরিষ্কার কপি তৈরি করুন।", "PdfRenderer + PdfDocument", CapStatus.IMPLEMENTED, "নতুন র‍্যাস্টারাইজড নিরাপদ PDF।", "sanitize"),
        Capability("PDF-SEC-003", "security", "AES-256 Password Encrypt / Decrypt", "কঠোর এনক্রিপশন ও ডিক্রিপশনের জন্য qpdf / OpenSSL প্রয়োজন।", "External Optional", CapStatus.EXTERNAL, "ভুয়া পাসওয়ার্ড প্রোটেকশন যোগ করা হয়নি।", "info"),

        // 7. Signatures
        Capability("PDF-SIGN-001", "signatures", "Visual Signature Pad & Stamp", "স্বাক্ষর এঁকে সেভ করুন এবং যেকোনো PDF-এ বসান।", "ArtefactPdfToolsActivity", CapStatus.DELEGATED, "স্বচ্ছ PNG স্বাক্ষর।", "openTools"),
        Capability("PDF-SIGN-002", "signatures", "Detect /Sig & /ByteRange Dictionaries", "PDF-এ ডিজিটাল সিগনেচার ডিকশনারি আছে কি না দেখুন।", "Native Token Inspector", CapStatus.IMPLEMENTED, "সার্টিফিকেট চেইন যাচাই হয় না।", "inspect"),
        Capability("PDF-SIGN-003", "signatures", "PKCS#12 / PAdES Cryptographic Signing", "আইনি ডিজিটাল সাইন করার জন্য কীস্টোর ও ক্রিপ্টো লাইব্রেরি প্রয়োজন।", "External Optional", CapStatus.EXTERNAL, "অফলাইন ডেমো সাইন যুক্ত করা হয়নি।", "info"),

        // 8. OCR & Scan
        Capability("PDF-OCR-001", "ocr", "Scan Prep (Photo Notes & Grayscale)", "ছবি ঘোরান, সাদা-কালো ফিল্টার দিন ও PDF-এ সেভ করুন।", "ArtefactDeskActivity", CapStatus.DELEGATED, "ভয়েস মেমো ও ফটো নোট সহ।", "openDesk"),
        Capability("PDF-OCR-002", "ocr", "On-Device ML OCR (BN / SA / EN)", "Android APK-তে Tesseract/ML Kit প্যাক এখনো বান্ডল হয়নি।", "External Optional", CapStatus.EXTERNAL, "ওয়েব ডকইয়ার্ডে Tesseract WASM উপলব্ধ।", "info"),

        // 9. Optimization
        Capability("PDF-OPT-001", "optimization", "Validate PDF Structure & Header", "%PDF- হেডার, ভার্সন, পৃষ্ঠা সংখ্যা ও সাইজ যাচাই করুন।", "Native Inspector", CapStatus.IMPLEMENTED, "সম্পূর্ণ অফলাইন।", "inspect"),
        Capability("PDF-OPT-002", "optimization", "Detect & Remove Blank Pages", "প্রায় ফাঁকা সাদা পৃষ্ঠা শনাক্ত করে বাদ দিন।", "PdfRenderer + Luminance", CapStatus.IMPLEMENTED, "কত পৃষ্ঠা রাখা/বাদ হয়েছে তা জানায়।", "removeBlank"),
        Capability("PDF-OPT-003", "optimization", "Invert Colors (Night Copy)", "সাদা পৃষ্ঠা কালো ও লেখা সাদা করে নাইট রিডিং কপি বানান।", "PdfRenderer + ColorMatrix", CapStatus.IMPLEMENTED, "সম্পূর্ণ অফলাইন।", "invertColors"),

        // 10. Structure & Metadata
        Capability("PDF-META-001", "structure", "Full Token & Accessibility Check", "Tagged PDF (/StructTreeRoot), /Lang ও EmbeddedFile দেখুন।", "Native Inspector", CapStatus.IMPLEMENTED, "সম্পূর্ণ অফলাইন।", "inspect"),

        // 11. Viewer & Desk
        Capability("PDF-VIEW-001", "viewer", "Artefact PDF & Doc Reader", "শেল্ফের PDF, DOCX, MD, TXT ও CSV পড়ুন ও অ্যানোটেট করুন।", "ArtefactPdfReaderActivity", CapStatus.DELEGATED, "বুকমার্ক ও প্রোগ্রেস সেভ সহ।", "openReader"),
        Capability("PDF-VIEW-002", "viewer", "Study Desk (Notes, Todo, Voice, Photos)", "নোট, তালিকা, ভয়েস মেমো ও ফটো নোট ডেস্ক।", "ArtefactDeskActivity", CapStatus.DELEGATED, "নোট সরাসরি PDF-এ এক্সপোর্ট করা যায়।", "openDesk"),

        // 12. Automation & Archive
        Capability("PDF-AUTO-001", "automation", "Safe ZIP Packager (Shelf Files)", "শেল্ফের একাধিক ফাইল নিরাপদ ZIP-এ প্যাকেজ করুন।", "ZipOutputStream", CapStatus.IMPLEMENTED, "পাথ ট্রাভার্সাল স্যানিটাইজড।", "packZip"),
        Capability("PDF-AUTO-002", "automation", "ZIP Safety Inspector (ZIP-Slip Check)", "ZIP ফাইলের ভেতরের তালিকা ও বিপজ্জনক ../ পাথ পরীক্ষা করুন।", "ZipInputStream", CapStatus.IMPLEMENTED, "সম্পূর্ণ অফলাইন।", "inspectZip"),
        Capability("PDF-AUTO-003", "automation", "CLI / REST API / MCP Automation", "ডেস্কটপ বা সার্ভার অটোমেশন ইন্টারফেস।", "Planned", CapStatus.PLANNED, "অ্যান্ড্রয়েড ক্লায়েন্টে প্রযোজ্য নয়।", "info")
    )

    private val store by lazy { ArtefactLibraryStore.getInstance(applicationContext) }
    private val prefs by lazy { getSharedPreferences("swadhyay_dockyard_jobs_v1", MODE_PRIVATE) }
    private val density by lazy { resources.displayMetrics.density }
    private fun dp(v: Int) = (v * density).toInt()

    private var activeTab = HubTab.TOOLS
    private var activeCategory = "all"
    private var searchQuery = ""
    private var pendingScanGray = false

    private lateinit var tabRow: LinearLayout
    private lateinit var bodyContainer: LinearLayout
    private lateinit var statsText: TextView

    private val importDocLauncher =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
            if (uri != null) {
                lifecycleScope.launch {
                    store.importFromUri(uri, sourceLabel = "Dockyard Import")
                        .onSuccess { doc ->
                            recordJob("Import File", doc.title, "completed", doc.sizeBytes)
                            Toast.makeText(this@DockyardActivity, "আমদানি সম্পন্ন: ${doc.title}", Toast.LENGTH_SHORT).show()
                            refreshStats()
                            if (doc.format == ArtefactDocFormat.PDF) {
                                openPdfReader(doc)
                            } else {
                                startActivity(
                                    Intent(this@DockyardActivity, ArtefactDocReaderActivity::class.java)
                                        .putExtra(ArtefactDocReaderActivity.EXTRA_DOC_ID, doc.id)
                                )
                            }
                        }
                        .onFailure {
                            Toast.makeText(this@DockyardActivity, "আমদানি ব্যর্থ: ${it.message}", Toast.LENGTH_LONG).show()
                        }
                }
            }
        }

    private val pickImagesLauncher =
        registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris: List<Uri> ->
            if (uris.isNotEmpty()) convertImagesToPdf(uris, pendingScanGray)
        }

    private val pickZipLauncher =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
            if (uri != null) inspectZipFromUri(uri)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.TRANSPARENT)
        }

        val importBtn = LiquidGlass.pillButton(this, "+ ফাইল", filled = true, accentColor = AppColors.primaryTerracotta, textSizeSp = 12f) {
            importDocLauncher.launch(arrayOf("*/*"))
        }
        root.addView(
            LiquidGlass.headerBar(
                context = this,
                title = "ডকইয়ার্ড (Dockyard)",
                subtitle = "ইউনিফায়েড PDF ও ডকুমেন্ট প্ল্যাটফর্ম",
                onBack = { finish() },
                trailing = importBtn
            )
        )

        statsText = TextView(this).apply {
            setTextColor(AppColors.muted)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setPadding(dp(16), 0, dp(16), dp(8))
        }
        root.addView(statsText)

        tabRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(6), dp(5), dp(6), dp(5))
            background = LiquidGlass.dock(this@DockyardActivity, cornerRadiusDp = 16f)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(dp(12), 0, dp(12), dp(8)) }
        }
        root.addView(tabRow)

        val scroll = ScrollView(this)
        bodyContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(4), dp(14), dp(28))
        }
        scroll.addView(bodyContainer)
        root.addView(scroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))

        setContentView(LiquidGlass.wrapWithBackdrop(this, root))
        renderTabs()
        renderBody()
        refreshStats()
    }

    override fun onResume() {
        super.onResume()
        refreshStats()
    }

    private fun refreshStats() {
        lifecycleScope.launch {
            val docs = store.getDocuments()
            val pdfCount = docs.count { it.format == ArtefactDocFormat.PDF }
            val runnable = capabilities.count { it.status == CapStatus.IMPLEMENTED || it.status == CapStatus.DELEGATED }
            statsText.text = "$runnable টি সক্রিয় অফলাইন টুল · ${capabilities.size} মোট এন্ট্রি · শেল্ফে $pdfCount টি PDF (${docs.size} ফাইল)"
        }
    }

    private fun renderTabs() {
        tabRow.removeAllViews()
        HubTab.entries.forEach { tab ->
            val selected = tab == activeTab
            val btn = TextView(this).apply {
                text = tab.label
                gravity = Gravity.CENTER
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                typeface = if (selected) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                setTextColor(if (selected) Color.WHITE else AppColors.ivory)
                setPadding(dp(8), dp(9), dp(8), dp(9))
                if (selected) {
                    background = LiquidGlass.pill(this@DockyardActivity, AppColors.primaryTerracotta, filled = true, cornerRadiusDp = 12f)
                }
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                setOnClickListener {
                    activeTab = tab
                    renderTabs()
                    renderBody()
                }
            }
            tabRow.addView(btn)
        }
    }

    private fun renderBody() {
        bodyContainer.removeAllViews()
        when (activeTab) {
            HubTab.TOOLS -> renderToolsTab()
            HubTab.JOBS -> renderJobsTab()
            HubTab.STATUS -> renderStatusTab()
        }
    }

    private fun renderToolsTab() {
        // Search box
        val searchBox = EditText(this).apply {
            hint = "টুল খুঁজুন (যেমন: merge, booklet, watermark, zip)…"
            setText(searchQuery)
            setTextColor(AppColors.ivory)
            setHintTextColor(AppColors.mutedDim)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            setPadding(dp(14), dp(11), dp(14), dp(11))
            background = LiquidGlass.input(this@DockyardActivity, cornerRadiusDp = 12f)
            isSingleLine = true
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(10) }
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                    searchQuery = s?.toString().orEmpty()
                    rebuildCapabilityList()
                }
                override fun afterTextChanged(s: Editable?) {}
            })
        }
        bodyContainer.addView(searchBox)

        // Category chips
        val chipRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 0, 0, dp(10))
        }
        categories.forEach { cat ->
            val selected = cat.id == activeCategory
            chipRow.addView(
                LiquidGlass.pillButton(
                    this,
                    cat.label,
                    filled = selected,
                    accentColor = AppColors.primaryTerracotta,
                    textSizeSp = 11.5f
                ) {
                    activeCategory = cat.id
                    renderToolsTab()
                }.apply {
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { marginEnd = dp(6) }
                }
            )
        }
        bodyContainer.addView(HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            addView(chipRow)
        })

        // List container
        listContainer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        bodyContainer.addView(listContainer)
        rebuildCapabilityList()
    }

    private var listContainer: LinearLayout? = null

    private fun rebuildCapabilityList() {
        val box = listContainer ?: return
        box.removeAllViews()
        val q = searchQuery.trim().lowercase(Locale.ROOT)
        val filtered = capabilities.filter { cap ->
            (activeCategory == "all" || cap.category == activeCategory) &&
                (q.isEmpty() ||
                    cap.title.lowercase(Locale.ROOT).contains(q) ||
                    cap.subtitle.lowercase(Locale.ROOT).contains(q) ||
                    cap.id.lowercase(Locale.ROOT).contains(q) ||
                    cap.engine.lowercase(Locale.ROOT).contains(q))
        }

        if (filtered.isEmpty()) {
            box.addView(TextView(this).apply {
                text = "কোনো টুল পাওয়া যায়নি।"
                setTextColor(AppColors.muted)
                setPadding(dp(4), dp(24), dp(4), dp(24))
                gravity = Gravity.CENTER
            })
            return
        }

        filtered.forEach { cap ->
            box.addView(LiquidGlass.card(
                context = this,
                cornerRadiusDp = 14f,
                onClick = { handleCapabilityClick(cap) }
            ) {
                val topRow = LinearLayout(this@DockyardActivity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
                topRow.addView(TextView(this@DockyardActivity).apply {
                    text = cap.title
                    setTextColor(AppColors.ivory)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                    typeface = Typeface.DEFAULT_BOLD
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                })
                val badge = TextView(this@DockyardActivity).apply {
                    text = cap.status.badge
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
                    typeface = Typeface.DEFAULT_BOLD
                    setTextColor(Color.parseColor(cap.status.fgHex))
                    setPadding(dp(8), dp(3), dp(8), dp(3))
                    background = android.graphics.drawable.GradientDrawable().apply {
                        cornerRadius = dp(6).toFloat()
                        setColor(Color.parseColor(cap.status.bgHex))
                    }
                }
                topRow.addView(badge)
                addView(topRow)

                addView(TextView(this@DockyardActivity).apply {
                    text = cap.subtitle
                    setTextColor(AppColors.body)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                    setPadding(0, dp(4), 0, dp(6))
                })

                addView(TextView(this@DockyardActivity).apply {
                    text = "${cap.id} · ${cap.engine} · ${cap.note}"
                    setTextColor(AppColors.muted)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                })
            })
        }
    }

    private fun renderJobsTab() {
        val jobs = loadJobs()
        bodyContainer.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(4), 0, dp(10))
            addView(TextView(this@DockyardActivity).apply {
                text = "সম্পন্ন কাজ (${jobs.size})"
                setTextColor(AppColors.ivory)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                typeface = Typeface.DEFAULT_BOLD
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
            if (jobs.isNotEmpty()) {
                addView(LiquidGlass.pillButton(this@DockyardActivity, "মুছুন", filled = false, textSizeSp = 11.5f) {
                    prefs.edit().remove("jobs").apply()
                    renderBody()
                })
            }
        })

        if (jobs.isEmpty()) {
            bodyContainer.addView(TextView(this).apply {
                text = "এখনো কোনো Dockyard অপারেশন চালানো হয়নি।"
                setTextColor(AppColors.muted)
                setPadding(dp(8), dp(28), dp(8), dp(28))
                gravity = Gravity.CENTER
            })
            return
        }

        val fmt = SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault())
        jobs.forEach { j ->
            bodyContainer.addView(LiquidGlass.card(this, cornerRadiusDp = 12f) {
                addView(TextView(this@DockyardActivity).apply {
                    text = "${j.optString("op")} — ${j.optString("status").uppercase(Locale.ROOT)}"
                    setTextColor(AppColors.ivory)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                    typeface = Typeface.DEFAULT_BOLD
                })
                val bytes = j.optLong("bytes", 0L)
                val sizeStr = if (bytes > 0) " · ${ArtefactPdfEngine.formatBytes(bytes)}" else ""
                addView(TextView(this@DockyardActivity).apply {
                    text = "${j.optString("detail")}$sizeStr · ${fmt.format(Date(j.optLong("at")))}"
                    setTextColor(AppColors.muted)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                    setPadding(0, dp(3), 0, 0)
                })
            })
        }
    }

    private fun renderStatusTab() {
        val nativeCount = capabilities.count { it.status == CapStatus.IMPLEMENTED }
        val delegatedCount = capabilities.count { it.status == CapStatus.DELEGATED }
        val extCount = capabilities.count { it.status == CapStatus.EXTERNAL }
        val unavailCount = capabilities.count { it.status == CapStatus.UNAVAILABLE || it.status == CapStatus.PLANNED }

        bodyContainer.addView(LiquidGlass.card(this, cornerRadiusDp = 14f) {
            addView(TextView(this@DockyardActivity).apply {
                text = "সৎ স্ট্যাটাস সারাংশ (Android Native)"
                setTextColor(AppColors.ivory)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
                typeface = Typeface.DEFAULT_BOLD
            })
            addView(TextView(this@DockyardActivity).apply {
                text = "• Native Android টুলস (অফলাইন): $nativeCount\n" +
                    "• Swadhyay বিল্ট-ইন ভিউ (Reader / Tools / Desk): $delegatedCount\n" +
                    "• বাহ্যিক লাইব্রেরি/সার্ভার প্রয়োজন: $extCount\n" +
                    "• অসমর্থিত / পরিকল্পিত: $unavailCount\n\n" +
                    "কোনো AGPL/GPL (BentoPDF, PDFCraft-Browser, PDFsam, Okular) কোড কপি করা হয়নি। সব Native Android অপারেশন কেবল Android SDK (PdfRenderer, PdfDocument, Canvas, java.util.zip) ব্যবহার করে।"
                setTextColor(AppColors.body)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                setLineSpacing(4f, 1.25f)
                setPadding(0, dp(8), 0, 0)
            })
        })

        bodyContainer.addView(LiquidGlass.card(this, cornerRadiusDp = 14f) {
            addView(TextView(this@DockyardActivity).apply {
                text = "সোর্স লাইসেন্স ম্যাট্রিক্স (Clean-Room)"
                setTextColor(AppColors.ivory)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                typeface = Typeface.DEFAULT_BOLD
            })
            addView(TextView(this@DockyardActivity).apply {
                text = "• Android PdfRenderer / PdfDocument — Apache-2.0 (Safe)\n" +
                    "• java.util.zip / XmlPullParser — JDK / Android Core (Safe)\n" +
                    "• Stirling-PDF — MIT / Reference Only\n" +
                    "• BentoPDF / PDFCraft-Browser / PDFsam — AGPL-3.0 (Blocked, Zero Code Copied)\n" +
                    "• Okular — GPL-2.0 (Blocked, Zero Code Copied)\n" +
                    "• LibreOffice Core — MPL-2.0 (External Optional)"
                setTextColor(AppColors.body)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                setLineSpacing(4f, 1.25f)
                setPadding(0, dp(6), 0, 0)
            })
        })
    }

    // ── Real Native Action Runners ─────────────────────────────────────────────

    private fun handleCapabilityClick(cap: Capability) {
        when (cap.action) {
            "openTools" -> startActivity(Intent(this, ArtefactPdfToolsActivity::class.java))
            "openDesk" -> startActivity(Intent(this, ArtefactDeskActivity::class.java))
            "openReader" -> pickAnyDoc("পড়তে ডকুমেন্ট নির্বাচন করুন") { doc ->
                if (doc.format == ArtefactDocFormat.PDF) openPdfReader(doc)
                else startActivity(Intent(this, ArtefactDocReaderActivity::class.java).putExtra(ArtefactDocReaderActivity.EXTRA_DOC_ID, doc.id))
            }
            "img2pdf" -> { pendingScanGray = false; pickImagesLauncher.launch(arrayOf("image/*")) }
            "scan2pdf" -> { pendingScanGray = true; pickImagesLauncher.launch(arrayOf("image/*")) }
            "txt2pdf" -> runWriteToPdf()
            "docx2pdf" -> pickFormatDoc(ArtefactDocFormat.DOCX, "DOCX → PDF নির্বাচন করুন") { runDocxToPdf(it) }
            "pdf2imgZip" -> pickPdf("PNG ZIP-এ এক্সপোর্ট করতে PDF নির্বাচন করুন") { runPdfToImagesZip(it, false) }
            "pdf2grayZip" -> pickPdf("Grayscale PNG ZIP-এর জন্য PDF নির্বাচন করুন") { runPdfToImagesZip(it, true) }
            "pdf2json" -> pickPdf("JSON রিপোর্ট তৈরির জন্য PDF নির্বাচন করুন") { runPdfJsonExport(it) }
            "merge" -> runMergePdfs()
            "mix" -> runMixPdfs()
            "splitOddEven" -> pickPdf("বিজোড়/জোড় পৃষ্ঠা বের করতে PDF নির্বাচন করুন") { runSplitOddEven(it) }
            "insertPages" -> runInsertPages()
            "crop" -> pickPdf("মার্জিন ক্রপ করতে PDF নির্বাচন করুন") { runCrop(it) }
            "resize" -> pickPdf("পৃষ্ঠার মাপ ঠিক করতে PDF নির্বাচন করুন") { runResize(it) }
            "nup" -> pickPdf("2-Up / 4-Up করতে PDF নির্বাচন করুন") { runNUp(it) }
            "booklet" -> pickPdf("বুকলেট তৈরি করতে PDF নির্বাচন করুন") { runBooklet(it) }
            "bates" -> pickPdf("Bates নম্বর বসাতে PDF নির্বাচন করুন") { runBates(it) }
            "pageNumbers" -> pickPdf("পৃষ্ঠা নম্বর বসাতে PDF নির্বাচন করুন") { runPageNumbers(it) }
            "watermark" -> pickPdf("ওয়াটারমার্ক বসাতে PDF নির্বাচন করুন") { runWatermark(it) }
            "bgTint" -> pickPdf("ব্যাকগ্রাউন্ড টিন্ট দিতে PDF নির্বাচন করুন") { runBgTint(it) }
            "removeBlank" -> pickPdf("ফাঁকা পৃষ্ঠা বাদ দিতে PDF নির্বাচন করুন") { runRemoveBlank(it) }
            "invertColors" -> pickPdf("নাইট কপি (Invert) করতে PDF নির্বাচন করুন") { runInvertColors(it) }
            "sanitize" -> pickPdf("পরিষ্কার (Sanitize) কপি করতে PDF নির্বাচন করুন") { runSanitize(it) }
            "inspect" -> pickPdf("পরীক্ষা (Inspect) করতে PDF নির্বাচন করুন") { runInspect(it) }
            "packZip" -> runPackZip()
            "inspectZip" -> pickZipLauncher.launch(arrayOf("application/zip", "application/x-zip-compressed", "*/*"))
            else -> AlertDialog.Builder(this)
                .setTitle(cap.title)
                .setMessage("স্ট্যাটাস: ${cap.status.badge}\nইঞ্জিন: ${cap.engine}\n\n${cap.subtitle}\n\nনোট: ${cap.note}")
                .setPositiveButton("ঠিক আছে", null)
                .show()
        }
    }

    private fun pickPdf(title: String, onPicked: (ArtefactDocument) -> Unit) =
        pickFormatDoc(ArtefactDocFormat.PDF, title, onPicked)

    private fun pickFormatDoc(format: ArtefactDocFormat, title: String, onPicked: (ArtefactDocument) -> Unit) {
        lifecycleScope.launch {
            val list = store.getDocuments().filter { it.format == format }
            if (list.isEmpty()) {
                AlertDialog.Builder(this@DockyardActivity)
                    .setTitle("${format.badge} ফাইল নেই")
                    .setMessage("শেল্ফে এখনো কোনো ${format.badge} ফাইল নেই। উপরের “+ ফাইল” বাটন থেকে একটি ফাইল আমদানি করুন।")
                    .setPositiveButton("আমদানি করুন") { _, _ -> importDocLauncher.launch(arrayOf("*/*")) }
                    .setNegativeButton("বাতিল", null)
                    .show()
                return@launch
            }
            AlertDialog.Builder(this@DockyardActivity)
                .setTitle(title)
                .setItems(list.map { "${it.title} (${it.pageCount} পৃ.)" }.toTypedArray()) { _, idx ->
                    onPicked(list[idx])
                }
                .show()
        }
    }

    private fun pickAnyDoc(title: String, onPicked: (ArtefactDocument) -> Unit) {
        lifecycleScope.launch {
            val list = store.getDocuments()
            if (list.isEmpty()) {
                Toast.makeText(this@DockyardActivity, "প্রথমে “+ ফাইল” থেকে একটি ডকুমেন্ট আমদানি করুন", Toast.LENGTH_LONG).show()
                return@launch
            }
            AlertDialog.Builder(this@DockyardActivity)
                .setTitle(title)
                .setItems(list.map { "[${it.format.badge}] ${it.title}" }.toTypedArray()) { _, idx ->
                    onPicked(list[idx])
                }
                .show()
        }
    }

    private fun convertImagesToPdf(uris: List<Uri>, grayscale: Boolean) {
        lifecycleScope.launch {
            Toast.makeText(this@DockyardActivity, "${uris.size}টি ছবি PDF হচ্ছে…", Toast.LENGTH_SHORT).show()
            val temps = mutableListOf<File>()
            withContext(Dispatchers.IO) {
                uris.forEachIndexed { idx, uri ->
                    val f = File(cacheDir, "dy_img_${System.currentTimeMillis()}_$idx.jpg")
                    runCatching {
                        contentResolver.openInputStream(uri)?.use { inp -> f.outputStream().use { inp.copyTo(it) } }
                        if (f.exists() && f.length() > 0) temps += f
                    }
                }
            }
            val out = File(store.docsDir, "dy_img_${UUID.randomUUID().toString().take(8)}.pdf")
            ArtefactPdfEngine.imagesToPdf(temps, out, grayscale)
                .onSuccess { pages ->
                    temps.forEach { it.delete() }
                    val doc = store.registerGeneratedFile(out, if (grayscale) "Scan PDF ($pages পৃ.)" else "Images PDF ($pages পৃ.)", format = ArtefactDocFormat.PDF, sourceLabel = "Dockyard")
                    recordJob(if (grayscale) "Scan → PDF" else "Images → PDF", doc.title, "completed", doc.sizeBytes)
                    refreshStats()
                    openPdfReader(doc)
                }
                .onFailure {
                    temps.forEach { it.delete() }
                    toastFail(it.message)
                }
        }
    }

    private fun runWriteToPdf() {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(10), dp(14), dp(8))
        }
        val titleIn = EditText(this).apply { hint = "শিরোনাম" }
        val bodyIn = EditText(this).apply { hint = "লেখা বা Markdown লিখুন…"; minLines = 6; gravity = Gravity.TOP }
        box.addView(titleIn); box.addView(bodyIn)
        AlertDialog.Builder(this)
            .setTitle("Text / Markdown → PDF")
            .setView(box)
            .setPositiveButton("তৈরি করুন") { _, _ ->
                val t = titleIn.text.toString().trim().ifBlank { "Dockyard Note" }
                val b = bodyIn.text.toString()
                lifecycleScope.launch {
                    val out = File(store.docsDir, "dy_txt_${UUID.randomUUID().toString().take(8)}.pdf")
                    ArtefactPdfEngine.textToPdf(t, b, out)
                        .onSuccess {
                            val saved = store.registerGeneratedFile(out, t, format = ArtefactDocFormat.PDF, sourceLabel = "Dockyard")
                            recordJob("Text → PDF", t, "completed", saved.sizeBytes)
                            refreshStats()
                            openPdfReader(saved)
                        }.onFailure { toastFail(it.message) }
                }
            }.setNegativeButton("বাতিল", null).show()
    }

    private fun runDocxToPdf(doc: ArtefactDocument) {
        lifecycleScope.launch {
            ArtefactPdfEngine.extractDocxText(File(doc.filePath))
                .onSuccess { txt ->
                    val out = File(store.docsDir, "dy_docx_${UUID.randomUUID().toString().take(8)}.pdf")
                    ArtefactPdfEngine.textToPdf(doc.title, txt, out).onSuccess {
                        val saved = store.registerGeneratedFile(out, "${doc.title} (PDF)", format = ArtefactDocFormat.PDF, sourceLabel = "Dockyard DOCX→PDF")
                        recordJob("DOCX → PDF", saved.title, "completed", saved.sizeBytes)
                        refreshStats()
                        openPdfReader(saved)
                    }.onFailure { toastFail(it.message) }
                }.onFailure { toastFail(it.message) }
        }
    }

    private fun runPdfToImagesZip(doc: ArtefactDocument, grayscale: Boolean) {
        lifecycleScope.launch {
            Toast.makeText(this@DockyardActivity, "PNG ZIP তৈরি হচ্ছে…", Toast.LENGTH_SHORT).show()
            val outZip = File(store.docsDir, "dy_imgs_${UUID.randomUUID().toString().take(8)}.zip")
            ArtefactPdfEngine.exportPdfToImagesZip(File(doc.filePath), outZip, grayscale)
                .onSuccess { n ->
                    recordJob(if (grayscale) "PDF → Gray PNG ZIP" else "PDF → PNG ZIP", "${doc.title} ($n পৃ.)", "completed", outZip.length())
                    shareFileDialog("ZIP প্রস্তুত ($n টি PNG)", outZip, "application/zip")
                }.onFailure { toastFail(it.message) }
        }
    }

    private fun runPdfJsonExport(doc: ArtefactDocument) {
        lifecycleScope.launch {
            val out = File(store.docsDir, "dy_report_${UUID.randomUUID().toString().take(8)}.json")
            ArtefactPdfEngine.exportPdfInfoJson(File(doc.filePath), doc.title, out)
                .onSuccess {
                    recordJob("PDF → JSON Report", doc.title, "completed", out.length())
                    shareFileDialog("JSON রিপোর্ট প্রস্তুত", out, "application/json")
                }.onFailure { toastFail(it.message) }
        }
    }

    private fun runMergePdfs() {
        lifecycleScope.launch {
            val pdfs = store.getDocuments().filter { it.format == ArtefactDocFormat.PDF }
            if (pdfs.size < 2) {
                Toast.makeText(this@DockyardActivity, "মার্জ করতে অন্তত ২টি PDF শেল্ফে থাকতে হবে", Toast.LENGTH_LONG).show()
                return@launch
            }
            val checked = BooleanArray(pdfs.size)
            AlertDialog.Builder(this@DockyardActivity)
                .setTitle("মার্জ করতে PDF নির্বাচন করুন")
                .setMultiChoiceItems(pdfs.map { it.title }.toTypedArray(), checked) { _, i, v -> checked[i] = v }
                .setPositiveButton("মার্জ") { _, _ ->
                    val chosen = pdfs.filterIndexed { i, _ -> checked[i] }
                    if (chosen.size < 2) { toastFail("অন্তত ২টি PDF বাছাই করুন"); return@setPositiveButton }
                    lifecycleScope.launch {
                        val out = File(store.docsDir, "dy_merge_${UUID.randomUUID().toString().take(8)}.pdf")
                        ArtefactPdfEngine.mergePdfs(chosen.map { File(it.filePath) }, out)
                            .onSuccess { p ->
                                val saved = store.registerGeneratedFile(out, "Merged (${chosen.size} PDFs)", format = ArtefactDocFormat.PDF, sourceLabel = "Dockyard Merge")
                                recordJob("Merge PDFs", "${chosen.size} files → $p pages", "completed", saved.sizeBytes)
                                refreshStats()
                                openPdfReader(saved)
                            }.onFailure { toastFail(it.message) }
                    }
                }.setNegativeButton("বাতিল", null).show()
        }
    }

    private fun runMixPdfs() {
        lifecycleScope.launch {
            val pdfs = store.getDocuments().filter { it.format == ArtefactDocFormat.PDF }
            if (pdfs.size < 2) {
                toastFail("Alternate Mix-এর জন্য অন্তত ২টি PDF প্রয়োজন")
                return@launch
            }
            val labels = pdfs.map { "${it.title} (${it.pageCount} পৃ.)" }.toTypedArray()
            AlertDialog.Builder(this@DockyardActivity)
                .setTitle("প্রথম PDF (A) বাছাই করুন")
                .setItems(labels) { _, iA ->
                    AlertDialog.Builder(this@DockyardActivity)
                        .setTitle("দ্বিতীয় PDF (B) বাছাই করুন")
                        .setItems(labels) { _, iB ->
                            lifecycleScope.launch {
                                val out = File(store.docsDir, "dy_mix_${UUID.randomUUID().toString().take(8)}.pdf")
                                ArtefactPdfEngine.mixAlternatePdfs(File(pdfs[iA].filePath), File(pdfs[iB].filePath), out)
                                    .onSuccess { p ->
                                        val saved = store.registerGeneratedFile(out, "Mixed (${pdfs[iA].title.take(12)} + ${pdfs[iB].title.take(12)})", format = ArtefactDocFormat.PDF, sourceLabel = "Dockyard Mix")
                                        recordJob("Alternate Mix", "$p pages", "completed", saved.sizeBytes)
                                        refreshStats()
                                        openPdfReader(saved)
                                    }.onFailure { toastFail(it.message) }
                            }
                        }.show()
                }.show()
        }
    }

    private fun runSplitOddEven(doc: ArtefactDocument) {
        AlertDialog.Builder(this)
            .setTitle("${doc.title} — কোন পৃষ্ঠা?")
            .setItems(arrayOf("বিজোড় পৃষ্ঠা (1, 3, 5…)", "জোড় পৃষ্ঠা (2, 4, 6…)")) { _, idx ->
                val odd = idx == 0
                lifecycleScope.launch {
                    val out = File(store.docsDir, "dy_oe_${UUID.randomUUID().toString().take(8)}.pdf")
                    ArtefactPdfEngine.splitOddEvenPdf(File(doc.filePath), odd, out)
                        .onSuccess { p ->
                            val saved = store.registerGeneratedFile(out, "${doc.title} (${if (odd) "Odd" else "Even"})", format = ArtefactDocFormat.PDF, sourceLabel = "Dockyard")
                            recordJob(if (odd) "Split Odd" else "Split Even", "$p pages", "completed", saved.sizeBytes)
                            refreshStats()
                            openPdfReader(saved)
                        }.onFailure { toastFail(it.message) }
                }
            }.show()
    }

    private fun runInsertPages() {
        lifecycleScope.launch {
            val pdfs = store.getDocuments().filter { it.format == ArtefactDocFormat.PDF }
            if (pdfs.size < 2) { toastFail("অন্তত ২টি PDF শেল্ফে থাকতে হবে"); return@launch }
            val labels = pdfs.map { "${it.title} (${it.pageCount} পৃ.)" }.toTypedArray()
            AlertDialog.Builder(this@DockyardActivity).setTitle("মূল PDF বাছাই করুন").setItems(labels) { _, iBase ->
                val base = pdfs[iBase]
                AlertDialog.Builder(this@DockyardActivity).setTitle("যে PDF যোগ করবেন তা বাছাই করুন").setItems(labels) { _, iIns ->
                    val ins = pdfs[iIns]
                    val posInput = EditText(this@DockyardActivity).apply {
                        hint = "কত নং পৃষ্ঠার পর বসবে? (0 = শুরুতে, ${base.pageCount} = শেষে)"
                        setText(base.pageCount.toString())
                    }
                    AlertDialog.Builder(this@DockyardActivity)
                        .setTitle("ইনসার্ট পজিশন")
                        .setView(posInput)
                        .setPositiveButton("যোগ করুন") { _, _ ->
                            val pos = posInput.text.toString().toIntOrNull() ?: base.pageCount
                            lifecycleScope.launch {
                                val out = File(store.docsDir, "dy_ins_${UUID.randomUUID().toString().take(8)}.pdf")
                                ArtefactPdfEngine.insertPdfPages(File(base.filePath), File(ins.filePath), pos, out)
                                    .onSuccess { p ->
                                        val saved = store.registerGeneratedFile(out, "${base.title} (+Inserted)", format = ArtefactDocFormat.PDF, sourceLabel = "Dockyard Insert")
                                        recordJob("Insert Pages", "$p pages", "completed", saved.sizeBytes)
                                        refreshStats()
                                        openPdfReader(saved)
                                    }.onFailure { toastFail(it.message) }
                            }
                        }.setNegativeButton("বাতিল", null).show()
                }.show()
            }.show()
        }
    }

    private fun runCrop(doc: ArtefactDocument) {
        val inp = EditText(this).apply { hint = "মার্জিন % (যেমন 8)"; setText("8") }
        AlertDialog.Builder(this).setTitle("মার্জিন ক্রপ (%)").setView(inp)
            .setPositiveButton("ক্রপ করুন") { _, _ ->
                val pct = inp.text.toString().toFloatOrNull() ?: 8f
                lifecycleScope.launch {
                    val out = File(store.docsDir, "dy_crop_${UUID.randomUUID().toString().take(8)}.pdf")
                    ArtefactPdfEngine.cropMarginsPdf(File(doc.filePath), pct, out)
                        .onSuccess { p ->
                            val saved = store.registerGeneratedFile(out, "${doc.title} (Cropped)", format = ArtefactDocFormat.PDF, sourceLabel = "Dockyard Crop")
                            recordJob("Crop Margins", "${pct}% · $p pages", "completed", saved.sizeBytes)
                            refreshStats()
                            openPdfReader(saved)
                        }.onFailure { toastFail(it.message) }
                }
            }.setNegativeButton("বাতিল", null).show()
    }

    private fun runResize(doc: ArtefactDocument) {
        val opts = arrayOf("A4 Portrait (595×842)", "A4 Landscape (842×595)", "Letter Portrait (612×792)", "Legal Portrait (612×1008)")
        val dims = arrayOf(595 to 842, 842 to 595, 612 to 792, 612 to 1008)
        AlertDialog.Builder(this).setTitle("নতুন পৃষ্ঠার মাপ").setItems(opts) { _, idx ->
            val (w, h) = dims[idx]
            lifecycleScope.launch {
                val out = File(store.docsDir, "dy_res_${UUID.randomUUID().toString().take(8)}.pdf")
                ArtefactPdfEngine.resizeStandardizePdf(File(doc.filePath), w, h, out)
                    .onSuccess { p ->
                        val saved = store.registerGeneratedFile(out, "${doc.title} (Resized)", format = ArtefactDocFormat.PDF, sourceLabel = "Dockyard Resize")
                        recordJob("Resize PDF", "${opts[idx]} · $p pages", "completed", saved.sizeBytes)
                        refreshStats()
                        openPdfReader(saved)
                    }.onFailure { toastFail(it.message) }
            }
        }.show()
    }

    private fun runNUp(doc: ArtefactDocument) {
        AlertDialog.Builder(this).setTitle("N-Up লেআউট")
            .setItems(arrayOf("2-Up (প্রতি পাতায় ২টি পৃষ্ঠা)", "4-Up (প্রতি পাতায় ৪টি পৃষ্ঠা)")) { _, idx ->
                val n = if (idx == 0) 2 else 4
                lifecycleScope.launch {
                    val out = File(store.docsDir, "dy_nup_${UUID.randomUUID().toString().take(8)}.pdf")
                    ArtefactPdfEngine.createNUpPdf(File(doc.filePath), n, out)
                        .onSuccess { s ->
                            val saved = store.registerGeneratedFile(out, "${doc.title} ($n-Up)", format = ArtefactDocFormat.PDF, sourceLabel = "Dockyard $n-Up")
                            recordJob("$n-Up Layout", "$s sheets", "completed", saved.sizeBytes)
                            refreshStats()
                            openPdfReader(saved)
                        }.onFailure { toastFail(it.message) }
                }
            }.show()
    }

    private fun runBooklet(doc: ArtefactDocument) {
        lifecycleScope.launch {
            Toast.makeText(this@DockyardActivity, "বুকলেট ইম্পোজিশন চলছে…", Toast.LENGTH_SHORT).show()
            val out = File(store.docsDir, "dy_booklet_${UUID.randomUUID().toString().take(8)}.pdf")
            ArtefactPdfEngine.createBookletPdf(File(doc.filePath), out)
                .onSuccess { sides ->
                    val saved = store.registerGeneratedFile(out, "${doc.title} (Booklet)", format = ArtefactDocFormat.PDF, sourceLabel = "Dockyard Booklet")
                    recordJob("Booklet Imposition", "$sides sides", "completed", saved.sizeBytes)
                    refreshStats()
                    openPdfReader(saved)
                }.onFailure { toastFail(it.message) }
        }
    }

    private fun runWatermark(doc: ArtefactDocument) {
        val inp = EditText(this).apply { hint = "ওয়াটারমার্ক লেখা"; setText("SWADHYAY") }
        AlertDialog.Builder(this).setTitle("ডায়াগোনাল ওয়াটারমার্ক").setView(inp)
            .setPositiveButton("প্রয়োগ") { _, _ ->
                val txt = inp.text.toString().ifBlank { "SWADHYAY" }
                lifecycleScope.launch {
                    val out = File(store.docsDir, "dy_wm_${UUID.randomUUID().toString().take(8)}.pdf")
                    ArtefactPdfEngine.addTextWatermarkPdf(File(doc.filePath), txt, 52, out)
                        .onSuccess { p ->
                            val saved = store.registerGeneratedFile(out, "${doc.title} (Watermarked)", format = ArtefactDocFormat.PDF, sourceLabel = "Dockyard Watermark")
                            recordJob("Watermark", "$txt · $p pages", "completed", saved.sizeBytes)
                            refreshStats()
                            openPdfReader(saved)
                        }.onFailure { toastFail(it.message) }
                }
            }.setNegativeButton("বাতিল", null).show()
    }

    private fun runPageNumbers(doc: ArtefactDocument) {
        val inp = EditText(this).apply { hint = "প্রিফিক্স (ঐচ্ছিক, যেমন Page)"; setText("Page") }
        AlertDialog.Builder(this).setTitle("পৃষ্ঠা নম্বর যোগ করুন").setView(inp)
            .setPositiveButton("প্রয়োগ") { _, _ ->
                lifecycleScope.launch {
                    val out = File(store.docsDir, "dy_pgn_${UUID.randomUUID().toString().take(8)}.pdf")
                    ArtefactPdfEngine.addPageNumbersPdf(File(doc.filePath), inp.text.toString().trim(), out)
                        .onSuccess { p ->
                            val saved = store.registerGeneratedFile(out, "${doc.title} (Numbered)", format = ArtefactDocFormat.PDF, sourceLabel = "Dockyard PageNo")
                            recordJob("Page Numbers", "$p pages", "completed", saved.sizeBytes)
                            refreshStats()
                            openPdfReader(saved)
                        }.onFailure { toastFail(it.message) }
                }
            }.setNegativeButton("বাতিল", null).show()
    }

    private fun runBates(doc: ArtefactDocument) {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), dp(8), dp(12), dp(8)) }
        val pfx = EditText(this).apply { hint = "Prefix"; setText("SWAD-") }
        val start = EditText(this).apply { hint = "Start #"; setText("1") }
        box.addView(pfx); box.addView(start)
        AlertDialog.Builder(this).setTitle("Bates Numbering").setView(box)
            .setPositiveButton("প্রয়োগ") { _, _ ->
                val sNum = start.text.toString().toIntOrNull() ?: 1
                lifecycleScope.launch {
                    val out = File(store.docsDir, "dy_bates_${UUID.randomUUID().toString().take(8)}.pdf")
                    ArtefactPdfEngine.addBatesNumbersPdf(File(doc.filePath), pfx.text.toString(), sNum, 6, out)
                        .onSuccess { p ->
                            val saved = store.registerGeneratedFile(out, "${doc.title} (Bates)", format = ArtefactDocFormat.PDF, sourceLabel = "Dockyard Bates")
                            recordJob("Bates Numbers", "${pfx.text}$sNum · $p pages", "completed", saved.sizeBytes)
                            refreshStats()
                            openPdfReader(saved)
                        }.onFailure { toastFail(it.message) }
                }
            }.setNegativeButton("বাতিল", null).show()
    }

    private fun runBgTint(doc: ArtefactDocument) {
        val labels = arrayOf("Warm Ivory (হালকা ক্রিম)", "Sepia Paper (সেপিয়া)", "Soft Mint (হালকা সবুজ)")
        val colors = arrayOf(Color.parseColor("#F5E6C8"), Color.parseColor("#E8CFA0"), Color.parseColor("#DCECE2"))
        AlertDialog.Builder(this).setTitle("ব্যাকগ্রাউন্ড টিন্ট বাছাই").setItems(labels) { _, i ->
            lifecycleScope.launch {
                val out = File(store.docsDir, "dy_tint_${UUID.randomUUID().toString().take(8)}.pdf")
                ArtefactPdfEngine.addBackgroundTintPdf(File(doc.filePath), colors[i], 38, out)
                    .onSuccess { p ->
                        val saved = store.registerGeneratedFile(out, "${doc.title} (Tinted)", format = ArtefactDocFormat.PDF, sourceLabel = "Dockyard Tint")
                        recordJob("Background Tint", "${labels[i]} · $p pages", "completed", saved.sizeBytes)
                        refreshStats()
                        openPdfReader(saved)
                    }.onFailure { toastFail(it.message) }
            }
        }.show()
    }

    private fun runRemoveBlank(doc: ArtefactDocument) {
        lifecycleScope.launch {
            Toast.makeText(this@DockyardActivity, "ফাঁকা পৃষ্ঠা খোঁজা হচ্ছে…", Toast.LENGTH_SHORT).show()
            val out = File(store.docsDir, "dy_noblank_${UUID.randomUUID().toString().take(8)}.pdf")
            ArtefactPdfEngine.removeBlankPagesPdf(File(doc.filePath), out)
                .onSuccess { (kept, removed) ->
                    val saved = store.registerGeneratedFile(out, "${doc.title} (Cleaned)", format = ArtefactDocFormat.PDF, sourceLabel = "Dockyard BlankTrim")
                    recordJob("Remove Blank Pages", "kept=$kept, removed=$removed", "completed", saved.sizeBytes)
                    refreshStats()
                    Toast.makeText(this@DockyardActivity, "$removed টি ফাঁকা পৃষ্ঠা বাদ দেওয়া হয়েছে ($kept টি রাখা হয়েছে)", Toast.LENGTH_LONG).show()
                    openPdfReader(saved)
                }.onFailure { toastFail(it.message) }
        }
    }

    private fun runInvertColors(doc: ArtefactDocument) {
        lifecycleScope.launch {
            val out = File(store.docsDir, "dy_inv_${UUID.randomUUID().toString().take(8)}.pdf")
            ArtefactPdfEngine.invertColorsPdf(File(doc.filePath), out)
                .onSuccess { p ->
                    val saved = store.registerGeneratedFile(out, "${doc.title} (Night Copy)", format = ArtefactDocFormat.PDF, sourceLabel = "Dockyard Invert")
                    recordJob("Invert Colors", "$p pages", "completed", saved.sizeBytes)
                    refreshStats()
                    openPdfReader(saved)
                }.onFailure { toastFail(it.message) }
        }
    }

    private fun runSanitize(doc: ArtefactDocument) {
        lifecycleScope.launch {
            val out = File(store.docsDir, "dy_clean_${UUID.randomUUID().toString().take(8)}.pdf")
            ArtefactPdfEngine.sanitizeRebuildPdf(File(doc.filePath), out)
                .onSuccess { p ->
                    val saved = store.registerGeneratedFile(out, "${doc.title} (Sanitized)", format = ArtefactDocFormat.PDF, sourceLabel = "Dockyard Sanitize")
                    recordJob("Sanitize PDF", "$p pages rebuilt", "completed", saved.sizeBytes)
                    refreshStats()
                    openPdfReader(saved)
                }.onFailure { toastFail(it.message) }
        }
    }

    private fun runInspect(doc: ArtefactDocument) {
        lifecycleScope.launch {
            val r = ArtefactPdfEngine.inspectPdfBasic(File(doc.filePath))
            recordJob("Inspect PDF", "${doc.title} · ${r.pageCount}p · PDF ${r.headerVersion}", "completed", r.fileSizeBytes)
            val msg = buildString {
                appendLine("হেডার: ${if (r.validHeader) "Valid %PDF-${r.headerVersion}" else "INVALID"}")
                appendLine("পৃষ্ঠা: ${r.pageCount} (${r.firstPageSizePt})")
                appendLine("সাইজ: ${ArtefactPdfEngine.formatBytes(r.fileSizeBytes)}")
                appendLine("AcroForm: ${if (r.hasAcroForm) "হ্যাঁ" else "না"} · XFA: ${if (r.hasXfa) "হ্যাঁ" else "না"}")
                appendLine("Signature Dict: ${if (r.hasSignatureDict) "পাওয়া গেছে (অযাচাইকৃত)" else "না"}")
                appendLine("Encrypted: ${if (r.isEncrypted) "হ্যাঁ" else "না"} · Tagged: ${if (r.isTagged) "হ্যাঁ" else "না"} · Lang: ${if (r.hasLangTag) "হ্যাঁ" else "না"}")
                appendLine("EmbeddedFile: ${if (r.hasEmbeddedFiles) "হ্যাঁ" else "না"}")
                if (r.detectedTokens.isNotEmpty()) appendLine("\nপাওয়া টোকেন: ${r.detectedTokens.joinToString(", ")}")
                if (r.warnings.isNotEmpty()) {
                    appendLine("\nসতর্কতা:")
                    r.warnings.forEach { appendLine("• $it") }
                }
            }
            AlertDialog.Builder(this@DockyardActivity)
                .setTitle("PDF পরীক্ষা: ${doc.title}")
                .setMessage(msg.trim())
                .setPositiveButton("JSON এক্সপোর্ট") { _, _ -> runPdfJsonExport(doc) }
                .setNegativeButton("বন্ধ", null)
                .show()
        }
    }

    private fun runPackZip() {
        lifecycleScope.launch {
            val docs = store.getDocuments()
            if (docs.isEmpty()) { toastFail("শেল্ফে কোনো ফাইল নেই"); return@launch }
            val checked = BooleanArray(docs.size)
            AlertDialog.Builder(this@DockyardActivity)
                .setTitle("ZIP-এ যুক্ত করতে ফাইল বাছাই করুন")
                .setMultiChoiceItems(docs.map { "[${it.format.badge}] ${it.title}" }.toTypedArray(), checked) { _, i, v -> checked[i] = v }
                .setPositiveButton("ZIP তৈরি") { _, _ ->
                    val chosen = docs.filterIndexed { i, _ -> checked[i] }
                    if (chosen.isEmpty()) return@setPositiveButton
                    lifecycleScope.launch {
                        val out = File(store.docsDir, "dy_bundle_${UUID.randomUUID().toString().take(8)}.zip")
                        ArtefactPdfEngine.createZipFromFiles(
                            chosen.map { "${it.title}.${it.format.ext}" to File(it.filePath) },
                            out
                        ).onSuccess { n ->
                            recordJob("Pack ZIP", "$n files", "completed", out.length())
                            shareFileDialog("ZIP প্যাকেজ প্রস্তুত ($n টি ফাইল)", out, "application/zip")
                        }.onFailure { toastFail(it.message) }
                    }
                }.setNegativeButton("বাতিল", null).show()
        }
    }

    private fun inspectZipFromUri(uri: Uri) {
        lifecycleScope.launch {
            val tmp = File(cacheDir, "dy_check_${System.currentTimeMillis()}.zip")
            withContext(Dispatchers.IO) {
                contentResolver.openInputStream(uri)?.use { inp -> tmp.outputStream().use { inp.copyTo(it) } }
            }
            ArtefactPdfEngine.inspectZipSafe(tmp)
                .onSuccess { entries ->
                    val unsafe = entries.count { it.isUnsafePath }
                    recordJob("Inspect ZIP", "${entries.size} entries ($unsafe unsafe)", "completed", tmp.length())
                    val body = buildString {
                        appendLine("মোট ফাইল: ${entries.size}")
                        appendLine("বিপজ্জনক (ZIP-Slip) পাথ: $unsafe")
                        appendLine()
                        entries.take(40).forEach { e ->
                            appendLine("${if (e.isUnsafePath) "⚠️ " else "✓ "}${e.name} (${ArtefactPdfEngine.formatBytes(e.sizeBytes)})")
                        }
                        if (entries.size > 40) appendLine("… আরও ${entries.size - 40} টি ফাইল")
                    }
                    AlertDialog.Builder(this@DockyardActivity)
                        .setTitle("ZIP সেফটি রিপোর্ট")
                        .setMessage(body.trim())
                        .setPositiveButton("বন্ধ", null)
                        .show()
                }.onFailure { toastFail(it.message) }
            tmp.delete()
        }
    }

    private fun shareFileDialog(title: String, file: File, mime: String) {
        AlertDialog.Builder(this)
            .setTitle(title)
            .setMessage("ফাইল সাইজ: ${ArtefactPdfEngine.formatBytes(file.length())}")
            .setPositiveButton("শেয়ার / সেভ") { _, _ ->
                runCatching {
                    val uri = store.getShareableUri(file)
                    val send = Intent(Intent.ACTION_SEND).apply {
                        type = mime
                        putExtra(Intent.EXTRA_STREAM, uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    startActivity(Intent.createChooser(send, title))
                }.onFailure { toastFail(it.message) }
            }
            .setNegativeButton("বন্ধ", null)
            .show()
    }

    private fun openPdfReader(doc: ArtefactDocument) {
        startActivity(
            Intent(this, ArtefactPdfReaderActivity::class.java)
                .putExtra(ArtefactPdfReaderActivity.EXTRA_DOC_ID, doc.id)
        )
    }

    private fun toastFail(msg: String?) {
        Toast.makeText(this, "ব্যর্থ: ${msg ?: "অজানা ত্রুটি"}", Toast.LENGTH_LONG).show()
    }

    private fun recordJob(op: String, detail: String, status: String, bytes: Long) {
        val arr = JSONArray(prefs.getString("jobs", "[]") ?: "[]")
        val next = JSONArray()
        next.put(JSONObject().apply {
            put("op", op)
            put("detail", detail)
            put("status", status)
            put("bytes", bytes)
            put("at", System.currentTimeMillis())
        })
        for (i in 0 until minOf(arr.length(), 29)) next.put(arr.get(i))
        prefs.edit().putString("jobs", next.toString()).apply()
    }

    private fun loadJobs(): List<JSONObject> {
        val out = mutableListOf<JSONObject>()
        val arr = runCatching { JSONArray(prefs.getString("jobs", "[]") ?: "[]") }.getOrDefault(JSONArray())
        for (i in 0 until arr.length()) out += arr.getJSONObject(i)
        return out
    }
}
