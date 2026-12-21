package com.kyronix.swadhyaa.presentation.artefact

import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.widget.CheckBox
import android.widget.EditText
import android.widget.GridLayout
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
import com.kyronix.swadhyaa.data.artefact.DockyardCryptoAndQrEngine
import com.kyronix.swadhyaa.data.artefact.DockyardOcrEngine
import com.kyronix.swadhyaa.data.artefact.DockyardOfficeCadPdfAEngine
import com.kyronix.swadhyaa.data.artefact.DockyardVectorEngine
import com.kyronix.swadhyaa.ui.glass.LiquidGlass
import com.kyronix.swadhyaa.ui.icons.SwadhyayIcons
import com.kyronix.swadhyaa.ui.icons.SwadhyayIcons.Hue
import com.kyronix.swadhyaa.ui.icons.SwadhyayIcons.IconKind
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
 * Native Android Dockyard Hub — Swadhyay Hybrid PDF & Document Engine.
 *
 * Designed as a crisp 4-column circular tinted-badge icon grid (zero emojis, zero long cards).
 * 100% offline & license-safe native engines:
 *  - Apache PDFBox-Android (Apache-2.0): lossless vector PDF engine
 *  - BouncyCastle 1.72 (MIT-style): X.509/PKCS#12 cert gen, CMS/PKCS#7 signing & crypto verify
 *  - Apache ZXing 3.5.4 (Apache-2.0): vector QR & Code 128 barcode stamping & decoding
 *  - Google ML Kit Bundled OCR (Apache-2.0): offline Latin + Devanagari/Sanskrit OCR
 *  - Android System PDFium / PdfDocument & java.util.zip: fast render, blank trim, safe ZIP
 *  - Existing Rust swadhyay_core (UniFFI): scripture SQLite/FTS5/claim verification core
 */
class DockyardActivity : AppCompatActivity() {

    private enum class HubTab(val label: String) {
        TOOLS("Tools"),
        JOBS("History"),
        STATUS("Engines")
    }

    private enum class CapStatus(val badge: String, val bgHex: String, val fgHex: String) {
        VECTOR("PDFBox Vector", "#E6F4EC", "#1F6E4A"),
        CRYPTO("BouncyCastle", "#ECE9FD", "#5B46C9"),
        QR("ZXing Vector", "#E4F4F7", "#147589"),
        OCR("ML Kit OCR", "#E7F0FA", "#1B5299"),
        RASTER("System PDFium", "#F5ECE6", "#B44C1E"),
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
        val action: String,
        val icon: IconKind,
        val hue: Int
    )

    private val categories = listOf(
        CategoryMeta("all", "All"),
        CategoryMeta("conversion", "Convert"),
        CategoryMeta("organization", "Organize"),
        CategoryMeta("editing", "Edit"),
        CategoryMeta("annotations", "Annotate"),
        CategoryMeta("forms", "Forms"),
        CategoryMeta("security", "Security"),
        CategoryMeta("signatures", "Sign & Crypto"),
        CategoryMeta("qr", "QR & Barcode"),
        CategoryMeta("ocr", "OCR"),
        CategoryMeta("optimization", "Optimize"),
        CategoryMeta("structure", "Structure"),
        CategoryMeta("viewer", "Reader"),
        CategoryMeta("automation", "Archive")
    )

    private val capabilities = listOf(
        // 1. Scan & Convert
        Capability("PDF-CONV-001", "conversion", "Images to PDF", "Combine multiple images into a PDF.", "Android PdfDocument", CapStatus.RASTER, "Offline.", "img2pdf", IconKind.IMAGES, Hue.Teal),
        Capability("PDF-CONV-002", "conversion", "Scan B&W", "Create a crisp grayscale scan PDF.", "Android PdfDocument", CapStatus.RASTER, "Offline.", "scan2pdf", IconKind.SCAN, Hue.Teal),
        Capability("PDF-CONV-003", "conversion", "Text to PDF", "Convert text or Markdown into PDF.", "StaticLayout + PdfDocument", CapStatus.RASTER, "Unicode fonts.", "txt2pdf", IconKind.FILE_TEXT, Hue.Blue),
        Capability("PDF-CONV-004", "conversion", "CSV to PDF", "Render CSV data as vector table PDF.", "PDFBox-Android", CapStatus.VECTOR, "Selectable text.", "csv2pdf", IconKind.TABLE, Hue.Emerald),
        Capability("PDF-CONV-005", "conversion", "Office to PDF", "DOCX, XLSX, PPTX to vector PDF.", "OOXML + WebView Fonts", CapStatus.VECTOR, "Offline.", "office2pdf", IconKind.DOC_WORD, Hue.Blue),
        Capability("PDF-CONV-006", "conversion", "PDF to Text", "Extract original Unicode text layer.", "PDFBox TextStripper", CapStatus.VECTOR, "Lossless extract.", "pdf2txt", IconKind.FILE_TEXT, Hue.Cyan),
        Capability("PDF-CONV-007", "conversion", "PDF to HTML", "Export clean, sanitized page HTML.", "PDFBox TextStripper", CapStatus.VECTOR, "Script-free.", "pdf2html", IconKind.HTML, Hue.Terracotta),
        Capability("PDF-CONV-008", "conversion", "PDF to JSON", "Structured metadata and page text.", "PDFBox + JSONObject", CapStatus.VECTOR, "Offline.", "pdf2json", IconKind.CODE_JSON, Hue.Indigo),
        Capability("PDF-CONV-009", "conversion", "To CSV", "Extract tabular lines into CSV.", "PDFBox TextStripper", CapStatus.VECTOR, "Offline.", "pdf2csv", IconKind.TABLE, Hue.Emerald),
        Capability("PDF-CONV-010", "conversion", "To Images", "Export color PNG pages as a ZIP.", "PdfRenderer + ZIP", CapStatus.RASTER, "Offline.", "pdf2imgZip", IconKind.IMAGE, Hue.Teal),
        Capability("PDF-CONV-011", "conversion", "Gray ZIP", "Export grayscale PNG pages as ZIP.", "PdfRenderer + ColorMatrix", CapStatus.RASTER, "Offline.", "pdf2grayZip", IconKind.INVERT_COLOR, Hue.Slate),
        Capability("PDF-CONV-012", "conversion", "CAD DXF/DWG", "DXF vector & DWG R13-R2018 fallback.", "Clean-room CAD Engine", CapStatus.VECTOR, "Offline.", "dxf2pdf", IconKind.LAYOUT, Hue.Amber),
        Capability("PDF-CONV-013", "conversion", "PDF/A-1b", "Archival XMP + sRGB OutputIntent.", "PDFBox-Android", CapStatus.VECTOR, "ISO 19005-1.", "pdf2pdfa", IconKind.SHIELD, Hue.Emerald),

        // 2. Organize
        Capability("PDF-ORG-001", "organization", "Merge PDF", "Lossless vector merge preserving text.", "PDFBox MergerUtility", CapStatus.VECTOR, "Lossless.", "merge", IconKind.MERGE, Hue.Blue),
        Capability("PDF-ORG-002", "organization", "Alternate Mix", "Interleave A1, B1, A2, B2 losslessly.", "PDFBox-Android", CapStatus.VECTOR, "Lossless.", "mix", IconKind.MIX, Hue.Indigo),
        Capability("PDF-ORG-003", "organization", "Odd / Even", "Split odd or even pages as vector PDF.", "PDFBox-Android", CapStatus.VECTOR, "Lossless.", "splitOddEven", IconKind.SPLIT, Hue.Blue),
        Capability("PDF-ORG-004", "organization", "Insert Pages", "Insert pages from another PDF.", "PDFBox-Android", CapStatus.VECTOR, "Lossless.", "insertPages", IconKind.INSERT_PAGE, Hue.Teal),
        Capability("PDF-ORG-005", "organization", "Reorder", "Organize, rotate 90°, delete & split.", "ArtefactPdfTools", CapStatus.DELEGATED, "Interactive UI.", "openTools", IconKind.LAYOUT, Hue.Terracotta),
        Capability("PDF-ORG-006", "organization", "Crop Margins", "Trim margins losslessly via CropBox.", "PDFBox CropBox", CapStatus.VECTOR, "Lossless.", "crop", IconKind.CROP, Hue.Cyan),
        Capability("PDF-ORG-007", "organization", "Resize Page", "Standardize to A4, Letter, or Legal.", "PDFBox LayerUtility", CapStatus.VECTOR, "Vector XObject.", "resize", IconKind.RESIZE, Hue.Emerald),
        Capability("PDF-ORG-008", "organization", "N-Up Layout", "Place 2 or 4 pages per sheet.", "PDFBox LayerUtility", CapStatus.VECTOR, "Print-ready.", "nup", IconKind.NUP, Hue.Indigo),
        Capability("PDF-ORG-009", "organization", "Booklet", "Saddle-stitch booklet imposition.", "PDFBox LayerUtility", CapStatus.VECTOR, "Vector layout.", "booklet", IconKind.BOOKLET, Hue.Terracotta),
        Capability("PDF-ORG-010", "organization", "Bates Number", "Stamp sequential archival Bates IDs.", "PDFBox ContentStream", CapStatus.VECTOR, "Custom prefix.", "bates", IconKind.BATES, Hue.Slate),
        Capability("PDF-ORG-011", "organization", "Page Numbers", "Add crisp vector footer numbering.", "PDFBox ContentStream", CapStatus.VECTOR, "Lossless.", "pageNumbers", IconKind.HASH, Hue.Blue),

        // 3. Edit
        Capability("PDF-EDIT-001", "editing", "Watermark", "Diagonal transparent vector stamp.", "PDFBox GraphicsState", CapStatus.VECTOR, "Latin text.", "watermark", IconKind.WATERMARK, Hue.Cyan),
        Capability("PDF-EDIT-002", "editing", "Paper Tint", "Soft cream/sepia tint behind text.", "PDFBox PREPEND", CapStatus.VECTOR, "Selectable text.", "bgTint", IconKind.DROPLET, Hue.Amber),
        Capability("PDF-EDIT-003", "editing", "In-Place Edit", "Tap any paragraph to edit & reflow.", "PDFBox TextEditor", CapStatus.VECTOR, "Unicode TTF.", "inPlaceEdit", IconKind.FILE_TEXT, Hue.Blue),

        // 4. Annotations
        Capability("PDF-ANNO-001", "annotations", "Annotate", "Pen, highlighter, and sticky notes.", "ArtefactPdfReader", CapStatus.DELEGATED, "Exportable.", "openReader", IconKind.PEN_SIGN, Hue.Teal),
        Capability("PDF-ANNO-002", "annotations", "Strip Marks", "Remove annotations without rasterizing.", "PDFBox-Android", CapStatus.VECTOR, "Lossless.", "stripAnnots", IconKind.ERASER, Hue.Rose),

        // 5. Forms
        Capability("PDF-FORM-001", "forms", "Sample Form", "Create interactive AcroForm sample.", "PDFBox PDAcroForm", CapStatus.VECTOR, "Text/combo/check.", "sampleForm", IconKind.FORM, Hue.Blue),
        Capability("PDF-FORM-002", "forms", "Inspect Form", "List AcroForm fields and XFA flags.", "PDFBox PDAcroForm", CapStatus.VECTOR, "XFA read-only.", "inspectForms", IconKind.INSPECT_FORM, Hue.Indigo),
        Capability("PDF-FORM-003", "forms", "Fill Form", "Edit field values and save PDF.", "PDFBox PDAcroForm", CapStatus.VECTOR, "Offline.", "fillForms", IconKind.CHECK_SQUARE, Hue.Emerald),
        Capability("PDF-FORM-004", "forms", "Flatten Form", "Lock form fields into static content.", "PDFBox flatten()", CapStatus.VECTOR, "Lossless.", "flattenForms", IconKind.FLATTEN, Hue.Terracotta),

        // 6. Security
        Capability("PDF-SEC-001", "security", "AES Encrypt", "True AES-256 password & permissions.", "PDFBox ProtectionPolicy", CapStatus.VECTOR, "Strong AES-256.", "encrypt", IconKind.LOCK, Hue.Rose),
        Capability("PDF-SEC-002", "security", "Decrypt PDF", "Unlock password-protected PDF.", "PDFBox-Android", CapStatus.VECTOR, "Offline.", "decrypt", IconKind.UNLOCK, Hue.Emerald),
        Capability("PDF-SEC-003", "security", "Redact Area", "Irreversible wipe + zero-leak verify.", "PdfRenderer + PDFBox", CapStatus.RASTER, "Verified.", "redact", IconKind.REDACT, Hue.Rose),
        Capability("PDF-SEC-004", "security", "Risk Scanner", "Scan JS, Launch, OpenAction & AA.", "PDFBox + Scanner", CapStatus.VECTOR, "Offline.", "inspect", IconKind.SHIELD, Hue.Amber),
        Capability("PDF-SEC-005", "security", "Sanitize PDF", "Rebuild clean script-free PDF copy.", "PdfRenderer + PdfDoc", CapStatus.RASTER, "Safe copy.", "sanitize", IconKind.SANITIZE, Hue.Teal),

        // 7. Signatures & Crypto (BouncyCastle 1.72!)
        Capability("PDF-SIGN-001", "signatures", "Sign Pad", "Draw and stamp visual PNG signature.", "ArtefactPdfTools", CapStatus.DELEGATED, "Visual stamp.", "openTools", IconKind.PEN_SIGN, Hue.Terracotta),
        Capability("PDF-SIGN-002", "signatures", "New Cert", "Generate X.509 / PKCS#12 keystore.", "BouncyCastle 1.72", CapStatus.CRYPTO, "RSA-2048 self-signed.", "genCert", IconKind.KEY_CERT, Hue.Violet),
        Capability("PDF-SIGN-003", "signatures", "Sign PKCS#7", "Real CMS detached digital signature.", "BouncyCastle + PDFBox", CapStatus.CRYPTO, "Incremental save.", "signPdf", IconKind.SHIELD, Hue.Violet),
        Capability("PDF-SIGN-004", "signatures", "Verify Sig", "Cryptographically verify CMS digest.", "BouncyCastle CMS", CapStatus.CRYPTO, "Offline check.", "verifySig", IconKind.CHECK_SQUARE, Hue.Emerald),

        // 8. QR & Barcode (Apache ZXing 3.5.4!)
        Capability("PDF-QR-001", "qr", "Stamp QR", "Embed sharp vector QR on PDF page.", "ZXing + PDFBox", CapStatus.QR, "Infinite zoom.", "stampQr", IconKind.QR_CODE, Hue.Cyan),
        Capability("PDF-QR-002", "qr", "Barcode 128", "Stamp vector Code 128 barcode.", "ZXing + PDFBox", CapStatus.QR, "Print-sharp.", "stampBarcode", IconKind.BARCODE, Hue.Blue),
        Capability("PDF-QR-003", "qr", "Scan PDF QR", "Decode QR & barcodes across pages.", "ZXing Reader", CapStatus.QR, "Offline.", "decodeQrPdf", IconKind.SCAN, Hue.Teal),
        Capability("PDF-QR-004", "qr", "Scan Img QR", "Decode QR or barcode from photo.", "ZXing Reader", CapStatus.QR, "Offline.", "decodeQrImg", IconKind.IMAGE, Hue.Cyan),
        Capability("PDF-QR-005", "qr", "QR PNG", "Generate and share a standalone QR.", "ZXing Writer", CapStatus.QR, "640px PNG.", "qrPng", IconKind.QR_CODE, Hue.Indigo),

        // 9. On-Device Offline OCR (ML Kit Bundled!)
        Capability("PDF-OCR-001", "ocr", "OCR Latin", "Offline English / Latin image OCR.", "ML Kit OCR", CapStatus.OCR, "Bundled.", "ocrImgLatin", IconKind.OCR, Hue.Blue),
        Capability("PDF-OCR-002", "ocr", "OCR Sanskrit", "Offline Devanagari / Hindi OCR.", "ML Kit Devanagari", CapStatus.OCR, "Bundled.", "ocrImgDeva", IconKind.OCR_DEVANAGARI, Hue.Terracotta),
        Capability("PDF-OCR-003", "ocr", "PDF OCR", "Batch OCR scanned PDF to TXT.", "Tesseract + ML Kit", CapStatus.OCR, "Bn / En / Sa.", "ocrPdf", IconKind.FILE_TEXT, Hue.Indigo),
        Capability("PDF-OCR-004", "ocr", "Bengali OCR", "Offline ben+eng LSTM (300 DPI).", "Tesseract4Android", CapStatus.OCR, "tessdata_best.", "ocrImgBengali", IconKind.GLOBE, Hue.Emerald),

        // 10. Optimize
        Capability("PDF-OPT-001", "optimization", "Repair PDF", "Rewrite xref table & object tree.", "PDFBox-Android", CapStatus.VECTOR, "Lossless.", "repair", IconKind.WRENCH, Hue.Emerald),
        Capability("PDF-OPT-002", "optimization", "Trim Blanks", "Detect and remove blank white pages.", "PdfRenderer + Luma", CapStatus.RASTER, "Offline.", "removeBlank", IconKind.BLANK_PAGE, Hue.Slate),
        Capability("PDF-OPT-003", "optimization", "Night Copy", "Invert PDF colors for night reading.", "PdfRenderer + Matrix", CapStatus.RASTER, "Offline.", "invertColors", IconKind.MOON, Hue.Indigo),

        // 11. Structure & Metadata
        Capability("PDF-META-001", "structure", "Full Audit", "Structure, A11y, forms & risk report.", "PDFBox-Android", CapStatus.VECTOR, "Offline.", "inspect", IconKind.INFO, Hue.Blue),
        Capability("PDF-META-002", "structure", "Metadata", "Edit or strip Title/Author/Keywords.", "PDFBox DocInfo", CapStatus.VECTOR, "Lossless.", "metadata", IconKind.TAG, Hue.Cyan),
        Capability("PDF-META-003", "structure", "Bookmarks", "Read PDF outline / chapter tree.", "PDFBox Outline", CapStatus.VECTOR, "Offline.", "bookmarks", IconKind.OUTLINE, Hue.Teal),
        Capability("PDF-META-004", "structure", "Attach File", "Embed any file inside the PDF.", "PDFBox EmbeddedFiles", CapStatus.VECTOR, "Lossless.", "addAttachment", IconKind.PAPERCLIP, Hue.Indigo),
        Capability("PDF-META-005", "structure", "Get Attach", "Extract embedded files from PDF.", "PDFBox EmbeddedFiles", CapStatus.VECTOR, "Share/save.", "extractAttachments", IconKind.EXTRACT_CLIP, Hue.Emerald),
        Capability("PDF-META-006", "structure", "Compare PDF", "Page-by-page text diff of two PDFs.", "PDFBox TextStripper", CapStatus.VECTOR, "Offline.", "compare", IconKind.COMPARE, Hue.Terracotta),

        // 12. Viewer & Desk
        Capability("PDF-VIEW-001", "viewer", "Doc Reader", "Read & annotate PDF, DOCX, MD, TXT.", "ArtefactPdfReader", CapStatus.DELEGATED, "Bookmarks.", "openReader", IconKind.BOOK, Hue.Teal),
        Capability("PDF-VIEW-002", "viewer", "Study Desk", "Notes, todos, voice memos & photos.", "ArtefactDesk", CapStatus.DELEGATED, "PDF export.", "openDesk", IconKind.DESK, Hue.Terracotta),

        // 13. Automation & Archive
        Capability("PDF-AUTO-001", "automation", "Pack ZIP", "Bundle shelf files into a safe ZIP.", "ZipOutputStream", CapStatus.RASTER, "Sanitized.", "packZip", IconKind.ZIP, Hue.Amber),
        Capability("PDF-AUTO-002", "automation", "Inspect ZIP", "Check ZIP contents & ../ path risks.", "ZipInputStream", CapStatus.RASTER, "ZIP-Slip safe.", "inspectZip", IconKind.SHIELD, Hue.Emerald),
        Capability("PDF-AUTO-003", "automation", "CLI / API", "Desktop/server automation endpoints.", "Planned", CapStatus.PLANNED, "Server only.", "info", IconKind.CODE_JSON, Hue.Slate)
    )

    private val store by lazy { ArtefactLibraryStore.getInstance(applicationContext) }
    private val prefs by lazy { getSharedPreferences("swadhyay_dockyard_jobs_v2", MODE_PRIVATE) }
    private val density by lazy { resources.displayMetrics.density }
    private fun dp(v: Int) = (v * density).toInt()

    private var activeTab = HubTab.TOOLS
    private var activeCategory = "all"
    private var searchQuery = ""
    private var pendingScanGray = false
    private var pendingOcrScript = DockyardOcrEngine.OcrScript.LATIN
    private var pendingAttachDoc: ArtefactDocument? = null
    private var pendingSignPdf: ArtefactDocument? = null
    private var pendingP12Password: String = ""

    private lateinit var tabRow: LinearLayout
    private lateinit var bodyContainer: LinearLayout
    private lateinit var statsText: TextView
    private var listContainer: LinearLayout? = null

    private val importDocLauncher =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
            if (uri != null) {
                lifecycleScope.launch {
                    store.importFromUri(uri, sourceLabel = "Dockyard Import")
                        .onSuccess { doc ->
                            recordJob("Import", doc.title, "completed", doc.sizeBytes)
                            Toast.makeText(this@DockyardActivity, "আমদানি সম্পন্ন: ${doc.title}", Toast.LENGTH_SHORT).show()
                            refreshStats()
                            if (doc.format == ArtefactDocFormat.PDF) openPdfReader(doc)
                            else startActivity(Intent(this@DockyardActivity, ArtefactDocReaderActivity::class.java).putExtra(ArtefactDocReaderActivity.EXTRA_DOC_ID, doc.id))
                        }.onFailure { toastFail(it.message) }
                }
            }
        }

    private val pickImagesLauncher =
        registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
            if (uris.isNotEmpty()) convertImagesToPdf(uris, pendingScanGray)
        }

    private val pickOcrImageLauncher =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) runOcrOnImageUri(uri, pendingOcrScript)
        }

    private val pickOfficeLauncher =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) runOfficeToPdfUri(uri)
        }

    private val pickDxfLauncher =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) runDxfToPdfUri(uri)
        }

    private val pickAttachmentLauncher =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            val target = pendingAttachDoc ?: return@registerForActivityResult
            pendingAttachDoc = null
            if (uri != null) embedFileIntoPdf(target, uri)
        }

    private val pickZipLauncher =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) inspectZipFromUri(uri)
        }

    private val pickQrImageLauncher =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) runDecodeQrFromImage(uri)
        }

    private val pickP12ForSignLauncher =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            val target = pendingSignPdf ?: return@registerForActivityResult
            val pwd = pendingP12Password
            pendingSignPdf = null
            pendingP12Password = ""
            if (uri != null) signPdfWithUriP12(target, uri, pwd)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        DockyardVectorEngine.ensureInit(applicationContext)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.TRANSPARENT)
        }

        val importBtn = LiquidGlass.pillButton(this, "+ Import", filled = true, accentColor = AppColors.primaryTerracotta, textSizeSp = 12f) {
            importDocLauncher.launch(arrayOf("*/*"))
        }
        val header = LiquidGlass.headerBar(
            context = this,
            title = "Dockyard",
            subtitle = "PDFBox · BouncyCastle · ZXing · ML Kit OCR",
            onBack = { finish() },
            trailing = importBtn
        )

        statsText = TextView(this).apply {
            setTextColor(AppColors.muted)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            setPadding(dp(16), dp(2), dp(16), dp(6))
        }

        tabRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(6), dp(5), dp(6), dp(5))
            background = LiquidGlass.dock(this@DockyardActivity, cornerRadiusDp = 16f)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(dp(12), 0, dp(12), dp(6)) }
        }

        val scroll = ScrollView(this).apply { clipToPadding = false }
        bodyContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(4), dp(14), dp(28))
        }
        scroll.addView(bodyContainer)

        if (LiquidGlass.isOpticalModeActive(this)) {
            val chromeCol = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                addView(header.apply { background = null })
                addView(statsText)
                addView(tabRow.apply { background = null })
            }
            setContentView(LiquidGlass.wrapWithFloatingHeader(this, chromeCol, scroll, bodyContainer, topExtraOffsetDp = 148f))
        } else {
            root.addView(header)
            root.addView(statsText)
            root.addView(tabRow)
            root.addView(scroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
            setContentView(LiquidGlass.wrapWithBackdrop(this, root))
        }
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
            val active = capabilities.count {
                it.status == CapStatus.VECTOR || it.status == CapStatus.CRYPTO ||
                    it.status == CapStatus.QR || it.status == CapStatus.OCR ||
                    it.status == CapStatus.RASTER || it.status == CapStatus.DELEGATED
            }
            statsText.text = "$active active offline tools (${capabilities.size} total) · $pdfCount PDFs on shelf"
        }
    }

    private fun renderTabs() {
        tabRow.removeAllViews()
        HubTab.entries.forEach { tab ->
            val selected = tab == activeTab
            tabRow.addView(TextView(this).apply {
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
                setOnClickListener { activeTab = tab; renderTabs(); renderBody() }
            })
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
        bodyContainer.addView(EditText(this).apply {
            hint = "Search tools (merge, aes, qr, sign, ocr, booklet)…"
            setText(searchQuery)
            setTextColor(AppColors.ivory)
            setHintTextColor(AppColors.mutedDim)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            setPadding(dp(14), dp(11), dp(14), dp(11))
            background = LiquidGlass.input(this@DockyardActivity, cornerRadiusDp = 14f)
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
        })

        val chipRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, 0, 0, dp(10)) }
        categories.forEach { cat ->
            chipRow.addView(
                LiquidGlass.pillButton(this, cat.label, filled = cat.id == activeCategory, accentColor = AppColors.primaryTerracotta, textSizeSp = 11.5f) {
                    activeCategory = cat.id
                    renderToolsTab()
                }.apply {
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { marginEnd = dp(6) }
                }
            )
        }
        bodyContainer.addView(HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(chipRow) })

        listContainer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        bodyContainer.addView(listContainer)
        rebuildCapabilityList()
    }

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
                text = "No matching tools found."
                setTextColor(AppColors.muted)
                gravity = Gravity.CENTER
                setPadding(dp(4), dp(28), dp(4), dp(28))
            })
            return
        }

        // Group by category and render as a crisp 4-column circular tinted-badge icon grid
        val grouped = filtered.groupBy { it.category }
        val catLabelMap = categories.associate { it.id to it.label }

        grouped.forEach { (catId, items) ->
            // Section Heading
            box.addView(TextView(this).apply {
                text = catLabelMap[catId] ?: catId.replaceFirstChar { it.uppercase() }
                setTextColor(AppColors.ivory)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
                typeface = Typeface.DEFAULT_BOLD
                setPadding(dp(4), dp(14), dp(4), dp(10))
            })

            val grid = GridLayout(this).apply {
                columnCount = 4
                useDefaultMargins = false
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(8) }
            }

            items.forEachIndexed { idx, cap ->
                val unavailable = cap.status == CapStatus.UNAVAILABLE ||
                    cap.status == CapStatus.EXTERNAL || cap.status == CapStatus.PLANNED
                val tile = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER_HORIZONTAL
                    setPadding(dp(4), dp(8), dp(4), dp(10))
                    alpha = if (unavailable) 0.55f else 1f
                    isClickable = true
                    isFocusable = true
                    LiquidGlass.attachPressFeedback(this)
                    setOnClickListener { handleCapabilityClick(cap) }
                    setOnLongClickListener {
                        AlertDialog.Builder(this@DockyardActivity)
                            .setTitle(cap.title)
                            .setMessage("Engine: ${cap.engine}\nStatus: ${cap.status.badge}\n\n${cap.subtitle}\n${cap.note}")
                            .setPositiveButton("Run") { _, _ -> handleCapabilityClick(cap) }
                            .setNegativeButton("Close", null)
                            .show()
                        true
                    }
                    addView(SwadhyayIcons.badgeView(this@DockyardActivity, cap.icon, cap.hue, badgeSizeDp = 52f, iconSizeDp = 24f))
                    addView(TextView(this@DockyardActivity).apply {
                        text = cap.title
                        setTextColor(AppColors.ivory)
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.2f)
                        gravity = Gravity.CENTER
                        maxLines = 2
                        setLineSpacing(0f, 1.12f)
                        setPadding(0, dp(7), 0, 0)
                    })
                }
                val lp = GridLayout.LayoutParams().apply {
                    width = 0
                    height = GridLayout.LayoutParams.WRAP_CONTENT
                    columnSpec = GridLayout.spec(idx % 4, 1f)
                    rowSpec = GridLayout.spec(idx / 4)
                }
                grid.addView(tile, lp)
            }
            box.addView(grid)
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
                    prefs.edit().remove("jobs").apply(); renderBody()
                })
            }
        })
        if (jobs.isEmpty()) {
            bodyContainer.addView(TextView(this).apply {
                text = "এখনো কোনো Dockyard কাজ চালানো হয়নি।"
                setTextColor(AppColors.muted)
                gravity = Gravity.CENTER
                setPadding(dp(8), dp(28), dp(8), dp(28))
            })
            return
        }
        val fmt = SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault())
        jobs.forEach { j ->
            bodyContainer.addView(LiquidGlass.card(this, cornerRadiusDp = 12f) {
                addView(TextView(this@DockyardActivity).apply {
                    text = "${j.optString("op")} — ${j.optString("status").uppercase(Locale.ROOT)}"
                    setTextColor(AppColors.ivory)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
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
        val vec = capabilities.count { it.status == CapStatus.VECTOR }
        val cry = capabilities.count { it.status == CapStatus.CRYPTO }
        val qr = capabilities.count { it.status == CapStatus.QR }
        val ocr = capabilities.count { it.status == CapStatus.OCR }
        val ras = capabilities.count { it.status == CapStatus.RASTER }
        val del = capabilities.count { it.status == CapStatus.DELEGATED }
        val ext = capabilities.count { it.status == CapStatus.EXTERNAL }
        val una = capabilities.count { it.status == CapStatus.UNAVAILABLE || it.status == CapStatus.PLANNED }

        bodyContainer.addView(LiquidGlass.card(this, cornerRadiusDp = 16f) {
            addView(TextView(this@DockyardActivity).apply {
                text = "Swadhyay Hybrid Native Engine"
                setTextColor(AppColors.ivory)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
                typeface = Typeface.DEFAULT_BOLD
            })
            addView(TextView(this@DockyardActivity).apply {
                text = "• PDFBox-Android Vector Engine: $vec tools\n" +
                    "• BouncyCastle 1.72 Crypto / PKCS#7: $cry tools\n" +
                    "• Apache ZXing Vector QR / Barcode: $qr tools\n" +
                    "• Google ML Kit Bundled OCR: $ocr tools\n" +
                    "• System PDFium / Raster / Safe ZIP: $ras tools\n" +
                    "• Swadhyay Built-in Views: $del tools\n" +
                    "• External Engine Required: $ext\n" +
                    "• Unavailable / Planned: $una\n\n" +
                    "Scripture SQLite/FTS5/verification runs on Rust libswadhyay_core.so (UniFFI)."
                setTextColor(AppColors.body)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                setLineSpacing(4f, 1.28f)
                setPadding(0, dp(8), 0, 0)
            })
        })
        bodyContainer.addView(LiquidGlass.card(this, cornerRadiusDp = 16f) {
            addView(TextView(this@DockyardActivity).apply {
                text = "Open Source License Matrix"
                setTextColor(AppColors.ivory)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                typeface = Typeface.DEFAULT_BOLD
            })
            addView(TextView(this@DockyardActivity).apply {
                text = "• GNU LibreDWG 0.13.3 (libdwg_bridge.so) — GPL-3.0-or-later\n" +
                    "• Tesseract4Android 4.9.0 — Apache-2.0\n" +
                    "• Apache PDFBox-Android 2.0.27.0 — Apache-2.0\n" +
                    "• BouncyCastle 1.72 (jdk15to18) — MIT-style\n" +
                    "• Apache ZXing Core 3.5.4 — Apache-2.0\n" +
                    "• Google ML Kit OCR 16.0.1 — Apache-2.0\n" +
                    "• Android PdfRenderer / PdfDocument — Apache-2.0\n" +
                    "• Rust swadhyay_core — First-party Swadhyay (GPL-3.0 compatible)"
                setTextColor(AppColors.body)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setLineSpacing(4f, 1.25f)
                setPadding(0, dp(6), 0, 0)
            })
        })
    }

    // ── Dispatchers ────────────────────────────────────────────────────────────

    private fun handleCapabilityClick(cap: Capability) {
        when (cap.action) {
            "openTools" -> startActivity(Intent(this, ArtefactPdfToolsActivity::class.java))
            "openDesk" -> startActivity(Intent(this, ArtefactDeskActivity::class.java))
            "openReader" -> pickAnyDoc("পড়তে ডকুমেন্ট বাছুন") { doc ->
                if (doc.format == ArtefactDocFormat.PDF) openPdfReader(doc)
                else startActivity(Intent(this, ArtefactDocReaderActivity::class.java).putExtra(ArtefactDocReaderActivity.EXTRA_DOC_ID, doc.id))
            }
            "img2pdf" -> { pendingScanGray = false; pickImagesLauncher.launch(arrayOf("image/*")) }
            "scan2pdf" -> { pendingScanGray = true; pickImagesLauncher.launch(arrayOf("image/*")) }
            "txt2pdf" -> runWriteToPdf()
            "csv2pdf" -> runCsvToPdf()
            "office2pdf" -> pickOfficeLauncher.launch(
                arrayOf(
                    "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                    "application/vnd.openxmlformats-officedocument.presentationml.presentation",
                    "*/*"
                )
            )
            "dxf2pdf" -> pickDxfLauncher.launch(arrayOf("*/*"))
            "pdf2pdfa" -> pickPdf("Select PDF to convert to PDF/A-1b") { runConvertToPdfA(it) }
            "docx2pdf" -> pickFormatDoc(ArtefactDocFormat.DOCX, "DOCX → PDF নির্বাচন") { runDocxToPdf(it) }
            "pdf2txt" -> pickPdf("টেক্সট এক্সট্রাক্ট করতে PDF বাছুন") { runExtractText(it) }
            "pdf2html" -> pickPdf("HTML এক্সপোর্ট করতে PDF বাছুন") { runExportHtml(it) }
            "pdf2json" -> pickPdf("JSON এক্সপোর্ট করতে PDF বাছুন") { runExportJson(it) }
            "pdf2csv" -> pickPdf("CSV টেবিল বের করতে PDF বাছুন") { runExportCsv(it) }
            "pdf2imgZip" -> pickPdf("PNG ZIP-এর জন্য PDF বাছুন") { runPdfToImagesZip(it, false) }
            "pdf2grayZip" -> pickPdf("Grayscale PNG ZIP-এর জন্য PDF বাছুন") { runPdfToImagesZip(it, true) }
            "merge" -> runMergePdfs()
            "mix" -> runMixPdfs()
            "splitOddEven" -> pickPdf("Odd / Even স্প্লিট") { runSplitOddEven(it) }
            "insertPages" -> runInsertPages()
            "crop" -> pickPdf("CropBox মার্জিন ক্রপ") { runCrop(it) }
            "resize" -> pickPdf("ভেক্টর Resize (A4/Letter/Legal)") { runResize(it) }
            "nup" -> pickPdf("ভেক্টর 2-Up / 4-Up") { runNUp(it) }
            "booklet" -> pickPdf("ভেক্টর Booklet Imposition") { runBooklet(it) }
            "bates" -> pickPdf("ভেক্টর Bates Numbering") { runBates(it) }
            "pageNumbers" -> pickPdf("ভেক্টর Page Numbers") { runPageNumbers(it) }
            "watermark" -> pickPdf("ভেক্টর Watermark") { runWatermark(it) }
            "bgTint" -> pickPdf("Background Tint (Behind Text)") { runBgTint(it) }
            "inPlaceEdit" -> pickPdf("Select PDF to edit paragraphs in-place") { doc ->
                startActivity(
                    Intent(this, ArtefactPdfReaderActivity::class.java)
                        .putExtra(ArtefactPdfReaderActivity.EXTRA_DOC_ID, doc.id)
                        .putExtra(ArtefactPdfReaderActivity.EXTRA_EDIT_TEXT_MODE, true)
                )
            }
            "stripAnnots" -> pickPdf("সব অ্যানোটেশন মুছুন") { runStripAnnots(it) }
            "sampleForm" -> runCreateSampleForm()
            "inspectForms" -> pickPdf("AcroForm পরিদর্শন") { runInspectForms(it) }
            "fillForms" -> pickPdf("AcroForm ফিল ও সেভ") { runFillForms(it) }
            "flattenForms" -> pickPdf("AcroForm Flatten") { runFlattenForms(it) }
            "encrypt" -> pickPdf("AES-256 পাসওয়ার্ড এনক্রিপ্ট") { runEncryptAes256(it) }
            "decrypt" -> pickPdf("পাসওয়ার্ড দিয়ে ডিক্রিপ্ট") { runDecrypt(it) }
            "redact" -> pickPdf("স্থায়ী Redaction + Verification") { runRedact(it) }
            "inspect" -> pickPdf("Full Structural / Security / A11y Audit") { runFullInspect(it) }
            "sanitize" -> pickPdf("Sanitize & Rebuild Clean Copy") { runSanitize(it) }
            "ocrImgLatin" -> { pendingOcrScript = DockyardOcrEngine.OcrScript.LATIN; pickOcrImageLauncher.launch(arrayOf("image/*")) }
            "ocrImgDeva" -> { pendingOcrScript = DockyardOcrEngine.OcrScript.DEVANAGARI; pickOcrImageLauncher.launch(arrayOf("image/*")) }
            "ocrImgBengali" -> { pendingOcrScript = DockyardOcrEngine.OcrScript.BENGALI; pickOcrImageLauncher.launch(arrayOf("image/*")) }
            "ocrPdf" -> pickPdf("Offline OCR (Bengali / Latin / Sanskrit)") { runOcrOnPdf(it) }
            "repair" -> pickPdf("Repair & Rewrite PDF") { runRepair(it) }
            "removeBlank" -> pickPdf("ফাঁকা পৃষ্ঠা বাদ") { runRemoveBlank(it) }
            "invertColors" -> pickPdf("নাইট কপি (Invert Colors)") { runInvertColors(it) }
            "metadata" -> pickPdf("Metadata এডিটর / স্ট্রিপার") { runMetadataEditor(it) }
            "bookmarks" -> pickPdf("বুকমার্ক / Outline দেখুন") { runReadBookmarks(it) }
            "addAttachment" -> pickPdf("PDF-এ ফাইল অ্যাটাচ করুন") { pendingAttachDoc = it; pickAttachmentLauncher.launch(arrayOf("*/*")) }
            "extractAttachments" -> pickPdf("PDF থেকে অ্যাটাচমেন্ট বের করুন") { runExtractAttachments(it) }
            "compare" -> runComparePdfs()
            "packZip" -> runPackZip()
            "inspectZip" -> pickZipLauncher.launch(arrayOf("application/zip", "application/x-zip-compressed", "*/*"))
            "genCert" -> runGenerateCert()
            "signPdf" -> pickPdf("Select PDF to sign digitally") { runSignPdfPrompt(it) }
            "verifySig" -> pickPdf("Verify digital signatures") { runVerifySignatures(it) }
            "stampQr" -> pickPdf("Select PDF for vector QR stamp") { runStampQrPrompt(it) }
            "stampBarcode" -> pickPdf("Select PDF for vector Code 128") { runStampBarcodePrompt(it) }
            "decodeQrPdf" -> pickPdf("Decode QR / Barcode in PDF") { runDecodeQrInPdf(it) }
            "decodeQrImg" -> pickQrImageLauncher.launch(arrayOf("image/*"))
            "qrPng" -> runGenerateQrPng()
            else -> AlertDialog.Builder(this)
                .setTitle(cap.title)
                .setMessage("Status: ${cap.status.badge}\nEngine: ${cap.engine}\n\n${cap.subtitle}\n\nNote: ${cap.note}")
                .setPositiveButton("OK", null)
                .show()
        }
    }

    // ── Pickers ────────────────────────────────────────────────────────────────

    private fun pickPdf(title: String, onPicked: (ArtefactDocument) -> Unit) =
        pickFormatDoc(ArtefactDocFormat.PDF, title, onPicked)

    private fun pickFormatDoc(format: ArtefactDocFormat, title: String, onPicked: (ArtefactDocument) -> Unit) {
        lifecycleScope.launch {
            val list = store.getDocuments().filter { it.format == format }
            if (list.isEmpty()) {
                AlertDialog.Builder(this@DockyardActivity)
                    .setTitle("${format.badge} ফাইল নেই")
                    .setMessage("শেল্ফে এখনো কোনো ${format.badge} ফাইল নেই। উপরের “+ ফাইল” বাটন থেকে আমদানি করুন।")
                    .setPositiveButton("আমদানি") { _, _ -> importDocLauncher.launch(arrayOf("*/*")) }
                    .setNegativeButton("বাতিল", null)
                    .show()
                return@launch
            }
            AlertDialog.Builder(this@DockyardActivity)
                .setTitle(title)
                .setItems(list.map { "${it.title} (${it.pageCount} পৃ.)" }.toTypedArray()) { _, i -> onPicked(list[i]) }
                .show()
        }
    }

    private fun pickAnyDoc(title: String, onPicked: (ArtefactDocument) -> Unit) {
        lifecycleScope.launch {
            val list = store.getDocuments()
            if (list.isEmpty()) { toastFail("প্রথমে “+ ফাইল” থেকে ডকুমেন্ট আমদানি করুন"); return@launch }
            AlertDialog.Builder(this@DockyardActivity)
                .setTitle(title)
                .setItems(list.map { "[${it.format.badge}] ${it.title}" }.toTypedArray()) { _, i -> onPicked(list[i]) }
                .show()
        }
    }

    // ── Vector PDFBox Runners ──────────────────────────────────────────────────

    private fun runMergePdfs() {
        lifecycleScope.launch {
            val pdfs = store.getDocuments().filter { it.format == ArtefactDocFormat.PDF }
            if (pdfs.size < 2) { toastFail("মার্জ করতে অন্তত ২টি PDF প্রয়োজন"); return@launch }
            val checked = BooleanArray(pdfs.size)
            AlertDialog.Builder(this@DockyardActivity)
                .setTitle("মার্জ (Vector PDFBox)")
                .setMultiChoiceItems(pdfs.map { it.title }.toTypedArray(), checked) { _, i, v -> checked[i] = v }
                .setPositiveButton("মার্জ") { _, _ ->
                    val chosen = pdfs.filterIndexed { i, _ -> checked[i] }
                    if (chosen.size < 2) { toastFail("অন্তত ২টি বাছাই করুন"); return@setPositiveButton }
                    lifecycleScope.launch {
                        val out = outPdf("vec_merge")
                        DockyardVectorEngine.mergePdfs(this@DockyardActivity, chosen.map { File(it.filePath) }, out)
                            .onSuccess { p -> saveAndOpen(out, "Merged (${chosen.size} PDFs)", "PDFBox Merge", "Vector Merge", "$p pages") }
                            .onFailure { toastFail(it.message) }
                    }
                }.setNegativeButton("বাতিল", null).show()
        }
    }

    private fun runMixPdfs() {
        pickTwoPdfs("প্রথম PDF (A)", "দ্বিতীয় PDF (B)") { a, b ->
            lifecycleScope.launch {
                val out = outPdf("vec_mix")
                DockyardVectorEngine.mixAlternate(this@DockyardActivity, File(a.filePath), File(b.filePath), out)
                    .onSuccess { p -> saveAndOpen(out, "Mixed PDF ($p পৃ.)", "PDFBox Mix", "Vector Mix", "$p pages") }
                    .onFailure { toastFail(it.message) }
            }
        }
    }

    private fun runSplitOddEven(doc: ArtefactDocument) {
        AlertDialog.Builder(this).setTitle("কোন পৃষ্ঠা?")
            .setItems(arrayOf("বিজোড় (1, 3, 5…)", "জোড় (2, 4, 6…)")) { _, idx ->
                val odd = idx == 0
                lifecycleScope.launch {
                    val out = outPdf("vec_oe")
                    DockyardVectorEngine.splitOddEven(this@DockyardActivity, File(doc.filePath), odd, out)
                        .onSuccess { p -> saveAndOpen(out, "${doc.title} (${if (odd) "Odd" else "Even"})", "PDFBox Split", "Odd/Even Split", "$p pages") }
                        .onFailure { toastFail(it.message) }
                }
            }.show()
    }

    private fun runInsertPages() {
        pickTwoPdfs("মূল PDF", "যে PDF যোগ হবে") { base, ins ->
            val posIn = EditText(this).apply {
                inputType = InputType.TYPE_CLASS_NUMBER
                hint = "কত নং পৃষ্ঠার পর (0..${base.pageCount})"
                setText(base.pageCount.toString())
            }
            AlertDialog.Builder(this).setTitle("ইনসার্ট পজিশন").setView(posIn)
                .setPositiveButton("যোগ করুন") { _, _ ->
                    val pos = posIn.text.toString().toIntOrNull() ?: base.pageCount
                    lifecycleScope.launch {
                        val out = outPdf("vec_ins")
                        DockyardVectorEngine.insertPages(this@DockyardActivity, File(base.filePath), File(ins.filePath), pos, out)
                            .onSuccess { p -> saveAndOpen(out, "${base.title} (+Inserted)", "PDFBox Insert", "Vector Insert", "$p pages") }
                            .onFailure { toastFail(it.message) }
                    }
                }.setNegativeButton("বাতিল", null).show()
        }
    }

    private fun runCrop(doc: ArtefactDocument) {
        val inp = EditText(this).apply { hint = "মার্জিন % (2..30)"; setText("8") }
        AlertDialog.Builder(this).setTitle("Vector CropBox (%)").setView(inp)
            .setPositiveButton("ক্রপ") { _, _ ->
                val pct = inp.text.toString().toFloatOrNull() ?: 8f
                lifecycleScope.launch {
                    val out = outPdf("vec_crop")
                    DockyardVectorEngine.cropMargins(this@DockyardActivity, File(doc.filePath), pct, out)
                        .onSuccess { p -> saveAndOpen(out, "${doc.title} (Cropped)", "PDFBox CropBox", "Vector Crop", "$pct% · $p p") }
                        .onFailure { toastFail(it.message) }
                }
            }.setNegativeButton("বাতিল", null).show()
    }

    private fun runResize(doc: ArtefactDocument) {
        val opts = arrayOf("A4 Portrait", "A4 Landscape", "Letter Portrait", "Legal Portrait")
        val dims = arrayOf(595.28f to 841.89f, 841.89f to 595.28f, 612f to 792f, 612f to 1008f)
        AlertDialog.Builder(this).setTitle("Vector Resize").setItems(opts) { _, i ->
            val (w, h) = dims[i]
            lifecycleScope.launch {
                val out = outPdf("vec_resize")
                DockyardVectorEngine.resizeStandardize(this@DockyardActivity, File(doc.filePath), w, h, out)
                    .onSuccess { p -> saveAndOpen(out, "${doc.title} (${opts[i]})", "PDFBox Resize", "Vector Resize", "$p pages") }
                    .onFailure { toastFail(it.message) }
            }
        }.show()
    }

    private fun runNUp(doc: ArtefactDocument) {
        AlertDialog.Builder(this).setTitle("Vector N-Up Layout")
            .setItems(arrayOf("2-Up (প্রতি পাতায় ২ পৃষ্ঠা)", "4-Up (প্রতি পাতায় ৪ পৃষ্ঠা)")) { _, i ->
                val n = if (i == 0) 2 else 4
                lifecycleScope.launch {
                    val out = outPdf("vec_nup")
                    DockyardVectorEngine.createNUp(this@DockyardActivity, File(doc.filePath), n, out)
                        .onSuccess { s -> saveAndOpen(out, "${doc.title} ($n-Up)", "PDFBox N-Up", "Vector $n-Up", "$s sheets") }
                        .onFailure { toastFail(it.message) }
                }
            }.show()
    }

    private fun runBooklet(doc: ArtefactDocument) {
        lifecycleScope.launch {
            Toast.makeText(this@DockyardActivity, "ভেক্টর বুকলেট তৈরি হচ্ছে…", Toast.LENGTH_SHORT).show()
            val out = outPdf("vec_booklet")
            DockyardVectorEngine.createBooklet(this@DockyardActivity, File(doc.filePath), out)
                .onSuccess { s -> saveAndOpen(out, "${doc.title} (Booklet)", "PDFBox Booklet", "Vector Booklet", "$s sides") }
                .onFailure { toastFail(it.message) }
        }
    }

    private fun runWatermark(doc: ArtefactDocument) {
        val inp = EditText(this).apply { hint = "ওয়াটারমার্ক লেখা (Latin)"; setText("SWADHYAY") }
        AlertDialog.Builder(this).setTitle("Vector Watermark").setView(inp)
            .setPositiveButton("প্রয়োগ") { _, _ ->
                lifecycleScope.launch {
                    val out = outPdf("vec_wm")
                    DockyardVectorEngine.addTextWatermark(this@DockyardActivity, File(doc.filePath), inp.text.toString(), 0.22f, out)
                        .onSuccess { p -> saveAndOpen(out, "${doc.title} (Watermarked)", "PDFBox Watermark", "Vector Watermark", "$p pages") }
                        .onFailure { toastFail(it.message) }
                }
            }.setNegativeButton("বাতিল", null).show()
    }

    private fun runPageNumbers(doc: ArtefactDocument) {
        val inp = EditText(this).apply { hint = "Prefix"; setText("Page") }
        AlertDialog.Builder(this).setTitle("Vector Page Numbers").setView(inp)
            .setPositiveButton("প্রয়োগ") { _, _ ->
                lifecycleScope.launch {
                    val out = outPdf("vec_pgn")
                    DockyardVectorEngine.addPageNumbers(this@DockyardActivity, File(doc.filePath), inp.text.toString().trim(), out)
                        .onSuccess { p -> saveAndOpen(out, "${doc.title} (Numbered)", "PDFBox PageNo", "Vector Page Numbers", "$p pages") }
                        .onFailure { toastFail(it.message) }
                }
            }.setNegativeButton("বাতিল", null).show()
    }

    private fun runBates(doc: ArtefactDocument) {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), dp(8), dp(12), dp(8)) }
        val pfx = EditText(this).apply { hint = "Prefix"; setText("SWAD-") }
        val start = EditText(this).apply { inputType = InputType.TYPE_CLASS_NUMBER; hint = "Start #"; setText("1") }
        box.addView(pfx); box.addView(start)
        AlertDialog.Builder(this).setTitle("Vector Bates Numbering").setView(box)
            .setPositiveButton("প্রয়োগ") { _, _ ->
                val s = start.text.toString().toIntOrNull() ?: 1
                lifecycleScope.launch {
                    val out = outPdf("vec_bates")
                    DockyardVectorEngine.addBatesNumbers(this@DockyardActivity, File(doc.filePath), pfx.text.toString(), s, 6, out)
                        .onSuccess { p -> saveAndOpen(out, "${doc.title} (Bates)", "PDFBox Bates", "Vector Bates", "$p pages") }
                        .onFailure { toastFail(it.message) }
                }
            }.setNegativeButton("বাতিল", null).show()
    }

    private fun runBgTint(doc: ArtefactDocument) {
        val labels = arrayOf("Warm Ivory", "Sepia Paper", "Soft Mint")
        val rgb = arrayOf(Triple(245, 230, 200), Triple(232, 207, 160), Triple(220, 236, 226))
        AlertDialog.Builder(this).setTitle("Background Tint (Behind Text)").setItems(labels) { _, i ->
            val (r, g, b) = rgb[i]
            lifecycleScope.launch {
                val out = outPdf("vec_tint")
                DockyardVectorEngine.addBackgroundTint(this@DockyardActivity, File(doc.filePath), r, g, b, 0.35f, out)
                    .onSuccess { p -> saveAndOpen(out, "${doc.title} (Tinted)", "PDFBox Tint", "Vector BG Tint", "$p pages") }
                    .onFailure { toastFail(it.message) }
            }
        }.show()
    }

    private fun runStripAnnots(doc: ArtefactDocument) {
        lifecycleScope.launch {
            val out = outPdf("vec_noannots")
            DockyardVectorEngine.removeAllAnnotations(this@DockyardActivity, File(doc.filePath), out)
                .onSuccess { n -> saveAndOpen(out, "${doc.title} (No Annots)", "PDFBox Clean", "Remove Annotations", "$n removed") }
                .onFailure { toastFail(it.message) }
        }
    }

    private fun runExtractText(doc: ArtefactDocument) {
        lifecycleScope.launch {
            DockyardVectorEngine.extractAllText(this@DockyardActivity, File(doc.filePath))
                .onSuccess { txt ->
                    val out = File(store.docsDir, "dy_txt_${UUID.randomUUID().toString().take(8)}.txt")
                    out.writeText(txt.ifBlank { "[কোনো সিলেক্টেবল টেক্সট নেই — অফলাইন OCR ব্যবহার করুন]" }, Charsets.UTF_8)
                    recordJob("PDF → Text", "${doc.title} (${txt.length} chars)", "completed", out.length())
                    shareFileDialog("টেক্সট এক্সট্রাকশন সম্পন্ন (${txt.length} অক্ষর)", out, "text/plain")
                }.onFailure { toastFail(it.message) }
        }
    }

    private fun runExportHtml(doc: ArtefactDocument) {
        lifecycleScope.launch {
            val out = File(store.docsDir, "dy_html_${UUID.randomUUID().toString().take(8)}.html")
            DockyardVectorEngine.exportHtml(this@DockyardActivity, File(doc.filePath), doc.title, out)
                .onSuccess { p -> recordJob("PDF → HTML", "$p pages", "completed", out.length()); shareFileDialog("HTML প্রস্তুত ($p পৃ.)", out, "text/html") }
                .onFailure { toastFail(it.message) }
        }
    }

    private fun runExportJson(doc: ArtefactDocument) {
        lifecycleScope.launch {
            val out = File(store.docsDir, "dy_json_${UUID.randomUUID().toString().take(8)}.json")
            DockyardVectorEngine.exportJson(this@DockyardActivity, File(doc.filePath), doc.title, out)
                .onSuccess { p -> recordJob("PDF → JSON", "$p pages", "completed", out.length()); shareFileDialog("JSON প্রস্তুত ($p পৃ.)", out, "application/json") }
                .onFailure { toastFail(it.message) }
        }
    }

    private fun runExportCsv(doc: ArtefactDocument) {
        lifecycleScope.launch {
            val out = File(store.docsDir, "dy_tbl_${UUID.randomUUID().toString().take(8)}.csv")
            DockyardVectorEngine.exportTablesCsv(this@DockyardActivity, File(doc.filePath), out)
                .onSuccess { r -> recordJob("PDF → Tables CSV", "$r rows", "completed", out.length()); shareFileDialog("CSV প্রস্তুত ($r সারি)", out, "text/csv") }
                .onFailure { toastFail(it.message) }
        }
    }

    private fun runCsvToPdf() {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), dp(8), dp(12), dp(8)) }
        val titleIn = EditText(this).apply { hint = "শিরোনাম"; setText("CSV Table Export") }
        val csvIn = EditText(this).apply {
            hint = "Verse,Topic,Count\nGita 2.47,Karma,1"
            minLines = 5
            gravity = Gravity.TOP
            setText("Verse,Topic,Count\nGita 2.47,Karma Yoga,1\nRigveda 1.1,Agni,9")
        }
        box.addView(titleIn); box.addView(csvIn)
        AlertDialog.Builder(this).setTitle("CSV → Vector PDF").setView(box)
            .setPositiveButton("তৈরি") { _, _ ->
                lifecycleScope.launch {
                    val out = outPdf("vec_csv")
                    DockyardVectorEngine.csvToPdf(this@DockyardActivity, csvIn.text.toString(), titleIn.text.toString(), out)
                        .onSuccess { p -> saveAndOpen(out, titleIn.text.toString().ifBlank { "CSV Table" }, "PDFBox CSV", "CSV → PDF", "$p pages") }
                        .onFailure { toastFail(it.message) }
                }
            }.setNegativeButton("বাতিল", null).show()
    }

    private fun runCreateSampleForm() {
        lifecycleScope.launch {
            val out = outPdf("vec_form_sample")
            DockyardVectorEngine.createSampleAcroForm(this@DockyardActivity, out)
                .onSuccess { saveAndOpen(out, "Swadhyay Sample AcroForm", "PDFBox AcroForm", "Sample Form", "3 fields") }
                .onFailure { toastFail(it.message) }
        }
    }

    private fun runInspectForms(doc: ArtefactDocument) {
        lifecycleScope.launch {
            DockyardVectorEngine.inspectAcroForms(this@DockyardActivity, File(doc.filePath))
                .onSuccess { rep ->
                    val body = buildString {
                        appendLine("AcroForm: ${if (rep.hasAcroForm) "হ্যাঁ" else "না"} · XFA: ${if (rep.hasXfa) "হ্যাঁ (Read-only)" else "না"}")
                        appendLine("ফিল্ড সংখ্যা: ${rep.fields.size}\n")
                        rep.fields.forEach { f -> appendLine("• [${f.type}] ${f.name} = \"${f.value}\"") }
                    }
                    AlertDialog.Builder(this@DockyardActivity).setTitle("AcroForm রিপোর্ট").setMessage(body.trim()).setPositiveButton("বন্ধ", null).show()
                }.onFailure { toastFail(it.message) }
        }
    }

    private fun runFillForms(doc: ArtefactDocument) {
        lifecycleScope.launch {
            val rep = DockyardVectorEngine.inspectAcroForms(this@DockyardActivity, File(doc.filePath)).getOrElse {
                toastFail(it.message); return@launch
            }
            if (rep.fields.isEmpty()) {
                toastFail("এই PDF-এ কোনো AcroForm ফিল্ড নেই")
                return@launch
            }
            val box = LinearLayout(this@DockyardActivity).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), dp(8), dp(12), dp(8)) }
            val inputs = mutableMapOf<String, () -> String>()
            rep.fields.forEach { f ->
                box.addView(TextView(this@DockyardActivity).apply {
                    text = "${f.name} (${f.type})"
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                    setTextColor(AppColors.muted)
                })
                if (f.type == "checkbox") {
                    val cb = CheckBox(this@DockyardActivity).apply { isChecked = f.checked; text = "Checked" }
                    box.addView(cb)
                    inputs[f.name] = { cb.isChecked.toString() }
                } else {
                    val et = EditText(this@DockyardActivity).apply { setText(f.value) }
                    box.addView(et)
                    inputs[f.name] = { et.text.toString() }
                }
            }
            val sv = ScrollView(this@DockyardActivity).apply { addView(box) }
            AlertDialog.Builder(this@DockyardActivity).setTitle("AcroForm ফিল করুন").setView(sv)
                .setPositiveButton("সেভ") { _, _ ->
                    lifecycleScope.launch {
                        val vals = inputs.mapValues { (_, getter) -> getter() }
                        val out = outPdf("vec_filled")
                        DockyardVectorEngine.fillAcroForm(this@DockyardActivity, File(doc.filePath), vals, out)
                            .onSuccess { n -> saveAndOpen(out, "${doc.title} (Filled)", "PDFBox Form", "Fill AcroForm", "$n fields") }
                            .onFailure { toastFail(it.message) }
                    }
                }.setNegativeButton("বাতিল", null).show()
        }
    }

    private fun runFlattenForms(doc: ArtefactDocument) {
        lifecycleScope.launch {
            val out = outPdf("vec_flat")
            DockyardVectorEngine.flattenAcroForm(this@DockyardActivity, File(doc.filePath), out)
                .onSuccess { n -> saveAndOpen(out, "${doc.title} (Flattened)", "PDFBox Flatten", "Flatten Form", "$n fields") }
                .onFailure { toastFail(it.message) }
        }
    }

    private fun runEncryptAes256(doc: ArtefactDocument) {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), dp(8), dp(12), dp(8)) }
        val userPw = EditText(this).apply { hint = "User Password (খোলার জন্য)"; inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD }
        val ownerPw = EditText(this).apply { hint = "Owner Password (ঐচ্ছিক)"; inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD }
        val printCb = CheckBox(this).apply { text = "প্রিন্ট অনুমতি"; isChecked = true }
        val copyCb = CheckBox(this).apply { text = "টেক্সট কপি অনুমতি"; isChecked = false }
        box.addView(userPw); box.addView(ownerPw); box.addView(printCb); box.addView(copyCb)
        AlertDialog.Builder(this).setTitle("AES-256 পাসওয়ার্ড এনক্রিপ্ট").setView(box)
            .setPositiveButton("লক করুন") { _, _ ->
                val out = outPdf("vec_aes256")
                lifecycleScope.launch {
                    DockyardVectorEngine.encryptAes256(
                        this@DockyardActivity,
                        File(doc.filePath),
                        userPw.text.toString(),
                        ownerPw.text.toString(),
                        printCb.isChecked,
                        copyCb.isChecked,
                        out
                    ).onSuccess { p ->
                        val saved = store.registerGeneratedFile(out, "${doc.title} (AES-256)", format = ArtefactDocFormat.PDF, sourceLabel = "PDFBox AES-256")
                        recordJob("AES-256 Encrypt", "${doc.title} · $p pages", "completed", saved.sizeBytes)
                        refreshStats()
                        shareFileDialog("AES-256 এনক্রিপ্টেড PDF প্রস্তুত!", out, "application/pdf")
                    }.onFailure { toastFail(it.message) }
                }
            }.setNegativeButton("বাতিল", null).show()
    }

    private fun runDecrypt(doc: ArtefactDocument) {
        val pw = EditText(this).apply { hint = "পাসওয়ার্ড লিখুন"; inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD }
        AlertDialog.Builder(this).setTitle("PDF ডিক্রিপ্ট করুন").setView(pw)
            .setPositiveButton("খুলুন ও আনলক") { _, _ ->
                lifecycleScope.launch {
                    val out = outPdf("vec_dec")
                    DockyardVectorEngine.decryptWithPassword(this@DockyardActivity, File(doc.filePath), pw.text.toString(), out)
                        .onSuccess { p -> saveAndOpen(out, "${doc.title} (Unlocked)", "PDFBox Decrypt", "Decrypt PDF", "$p pages") }
                        .onFailure { toastFail("ভুল পাসওয়ার্ড বা ত্রুটি: ${it.message}") }
                }
            }.setNegativeButton("বাতিল", null).show()
    }

    private fun runRedact(doc: ArtefactDocument) {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), dp(8), dp(12), dp(8)) }
        val pageIn = EditText(this).apply { inputType = InputType.TYPE_CLASS_NUMBER; hint = "পৃষ্ঠা নম্বর (1..${doc.pageCount})"; setText("1") }
        val areaLabel = TextView(this).apply { text = "বক্স অনুপাত (0.0 – 1.0): Left, Top, Right, Bottom"; setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f); setPadding(0, dp(8), 0, dp(4)) }
        val rectIn = EditText(this).apply { setText("0.10, 0.15, 0.90, 0.30") }
        val confirm = CheckBox(this).apply { text = "আমি বুঝি এটি স্থায়ী ও অপরিবর্তনীয় (Irreversible)" }
        box.addView(pageIn); box.addView(areaLabel); box.addView(rectIn); box.addView(confirm)
        AlertDialog.Builder(this).setTitle("True Irreversible Redaction").setView(box)
            .setPositiveButton("মুছে ফেলুন") { _, _ ->
                if (!confirm.isChecked) { toastFail("নিশ্চিতকরণ চেকবক্সে টিক দিন"); return@setPositiveButton }
                val pg = (pageIn.text.toString().toIntOrNull() ?: 1) - 1
                val parts = rectIn.text.toString().split(',').mapNotNull { it.trim().toFloatOrNull() }
                if (parts.size != 4) { toastFail("৪টি সংখ্যা দিন (যেমন 0.1, 0.2, 0.9, 0.3)"); return@setPositiveButton }
                lifecycleScope.launch {
                    val out = outPdf("redacted")
                    DockyardVectorEngine.redactRegionIrreversibly(this@DockyardActivity, File(doc.filePath), pg, parts[0], parts[1], parts[2], parts[3], out)
                        .onSuccess { res ->
                            saveAndOpen(out, "${doc.title} (Redacted)", "Verified Redact", "Irreversible Redaction", "leak_chars=${res.remainingTextCharsOnPage}")
                            Toast.makeText(this@DockyardActivity, if (res.verifiedNoLeakOnBoxedText) "যাচাইকৃত: কোনো টেক্সট অবশিষ্ট নেই!" else "সতর্কতা: পৃষ্ঠায় ${res.remainingTextCharsOnPage} অক্ষর পাওয়া গেছে", Toast.LENGTH_LONG).show()
                        }.onFailure { toastFail(it.message) }
                }
            }.setNegativeButton("বাতিল", null).show()
    }

    private fun runFullInspect(doc: ArtefactDocument) {
        lifecycleScope.launch {
            DockyardVectorEngine.inspectFullPdf(this@DockyardActivity, File(doc.filePath))
                .onSuccess { r ->
                    recordJob("Full Audit", "${doc.title} · A11y ${r.accessibilityScore}%", "completed", r.fileSizeBytes)
                    val msg = buildString {
                        appendLine("PDF ভার্সন: ${r.headerVersion} · পৃষ্ঠা: ${r.pageCount} (${r.firstPageSizePt})")
                        appendLine("সাইজ: ${ArtefactPdfEngine.formatBytes(r.fileSizeBytes)}")
                        appendLine("Title: ${r.title.ifBlank { "(none)" }} · Author: ${r.author.ifBlank { "(none)" }}")
                        appendLine("Encrypted: ${if (r.isEncrypted) "হ্যাঁ" else "না"} · AcroForm: ${if (r.hasAcroForm) "হ্যাঁ" else "না"} · XFA: ${if (r.hasXfa) "হ্যাঁ" else "না"}")
                        appendLine("Bookmarks: ${r.bookmarkCount} · Attachments: ${r.attachmentCount} · Signatures: ${r.signatures.size}")
                        appendLine("Accessibility Score: ${r.accessibilityScore}% (Tagged=${r.isTagged}, Struct=${r.hasStructTree}, Lang=${r.language.ifBlank { "none" }})")
                        if (r.signatures.isNotEmpty()) {
                            appendLine("\nDigital Signatures (Unverified offline):")
                            r.signatures.forEach { s -> appendLine("• ${s.name} [${s.subFilter}] ${s.reason}") }
                        }
                        if (r.riskTokens.isNotEmpty()) appendLine("\nRisk Tokens: ${r.riskTokens.joinToString(", ")}")
                        if (r.warnings.isNotEmpty()) {
                            appendLine("\nWarnings:")
                            r.warnings.forEach { appendLine("• $it") }
                        }
                    }
                    AlertDialog.Builder(this@DockyardActivity)
                        .setTitle("Full PDF Audit")
                        .setMessage(msg.trim())
                        .setPositiveButton("JSON রিপোর্ট") { _, _ -> runExportJson(doc) }
                        .setNegativeButton("বন্ধ", null)
                        .show()
                }.onFailure { toastFail(it.message) }
        }
    }

    private fun runMetadataEditor(doc: ArtefactDocument) {
        lifecycleScope.launch {
            val m = DockyardVectorEngine.readMetadata(this@DockyardActivity, File(doc.filePath)).getOrElse { toastFail(it.message); return@launch }
            val box = LinearLayout(this@DockyardActivity).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), dp(8), dp(12), dp(8)) }
            val tIn = EditText(this@DockyardActivity).apply { hint = "Title"; setText(m.title) }
            val aIn = EditText(this@DockyardActivity).apply { hint = "Author"; setText(m.author) }
            val sIn = EditText(this@DockyardActivity).apply { hint = "Subject"; setText(m.subject) }
            val kIn = EditText(this@DockyardActivity).apply { hint = "Keywords"; setText(m.keywords) }
            box.addView(tIn); box.addView(aIn); box.addView(sIn); box.addView(kIn)
            AlertDialog.Builder(this@DockyardActivity).setTitle("Metadata এডিটর").setView(box)
                .setPositiveButton("আপডেট") { _, _ ->
                    lifecycleScope.launch {
                        val out = outPdf("vec_meta")
                        DockyardVectorEngine.updateMetadata(this@DockyardActivity, File(doc.filePath), tIn.text.toString(), aIn.text.toString(), sIn.text.toString(), kIn.text.toString(), out)
                            .onSuccess { saveAndOpen(out, tIn.text.toString().ifBlank { doc.title }, "PDFBox Meta", "Update Metadata", "updated") }
                            .onFailure { toastFail(it.message) }
                    }
                }
                .setNeutralButton("সব মুছুন (Strip)") { _, _ ->
                    lifecycleScope.launch {
                        val out = outPdf("vec_nometa")
                        DockyardVectorEngine.stripMetadata(this@DockyardActivity, File(doc.filePath), out)
                            .onSuccess { saveAndOpen(out, "${doc.title} (Stripped)", "PDFBox Strip", "Strip Metadata", "cleared") }
                            .onFailure { toastFail(it.message) }
                    }
                }
                .setNegativeButton("বাতিল", null)
                .show()
        }
    }

    private fun runReadBookmarks(doc: ArtefactDocument) {
        lifecycleScope.launch {
            DockyardVectorEngine.readBookmarks(this@DockyardActivity, File(doc.filePath))
                .onSuccess { list ->
                    val text = if (list.isEmpty()) "এই PDF-এ কোনো বুকমার্ক / Outline নেই।" else list.joinToString("\n")
                    AlertDialog.Builder(this@DockyardActivity).setTitle("বুকমার্ক সূচিপত্র").setMessage(text).setPositiveButton("বন্ধ", null).show()
                }.onFailure { toastFail(it.message) }
        }
    }

    private fun embedFileIntoPdf(doc: ArtefactDocument, uri: Uri) {
        lifecycleScope.launch {
            val tmp = File(cacheDir, "att_${System.currentTimeMillis()}")
            val name = contentResolver.query(uri, null, null, null, null)?.use { c ->
                val i = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                if (c.moveToFirst() && i >= 0) c.getString(i) else null
            } ?: "attachment.bin"
            val mime = contentResolver.getType(uri) ?: "application/octet-stream"
            withContext(Dispatchers.IO) {
                contentResolver.openInputStream(uri)?.use { inp -> tmp.outputStream().use { inp.copyTo(it) } }
            }
            val out = outPdf("vec_attached")
            DockyardVectorEngine.addEmbeddedAttachment(this@DockyardActivity, File(doc.filePath), name, tmp, mime, out)
                .onSuccess { safe ->
                    saveAndOpen(out, "${doc.title} (+$safe)", "PDFBox Attach", "Embed Attachment", safe)
                }.onFailure { toastFail(it.message) }
            tmp.delete()
        }
    }

    private fun runExtractAttachments(doc: ArtefactDocument) {
        lifecycleScope.launch {
            val dir = File(cacheDir, "att_out_${UUID.randomUUID().toString().take(8)}")
            DockyardVectorEngine.extractAttachments(this@DockyardActivity, File(doc.filePath), dir)
                .onSuccess { items ->
                    if (items.isEmpty()) {
                        Toast.makeText(this@DockyardActivity, "কোনো এম্বেডেড অ্যাটাচমেন্ট পাওয়া যায়নি", Toast.LENGTH_SHORT).show()
                        return@onSuccess
                    }
                    AlertDialog.Builder(this@DockyardActivity)
                        .setTitle("অ্যাটাচমেন্ট (${items.size})")
                        .setItems(items.map { "${it.name} (${ArtefactPdfEngine.formatBytes(it.sizeBytes)})" }.toTypedArray()) { _, i ->
                            val f = File(items[i].savedPath)
                            shareFileDialog(items[i].name, f, items[i].mimeType)
                        }.show()
                }.onFailure { toastFail(it.message) }
        }
    }

    private fun runComparePdfs() {
        pickTwoPdfs("প্রথম PDF (A)", "দ্বিতীয় PDF (B)") { a, b ->
            lifecycleScope.launch {
                DockyardVectorEngine.compareTwoPdfs(this@DockyardActivity, File(a.filePath), File(b.filePath))
                    .onSuccess { diff ->
                        recordJob("Compare PDFs", "${a.title} vs ${b.title}", "completed", 0L)
                        AlertDialog.Builder(this@DockyardActivity).setTitle("PDF টেক্সট তুলনা").setMessage(diff).setPositiveButton("বন্ধ", null).show()
                    }.onFailure { toastFail(it.message) }
            }
        }
    }

    private fun runRepair(doc: ArtefactDocument) {
        lifecycleScope.launch {
            val out = outPdf("vec_repaired")
            DockyardVectorEngine.repairRewrite(this@DockyardActivity, File(doc.filePath), out)
                .onSuccess { p -> saveAndOpen(out, "${doc.title} (Repaired)", "PDFBox Repair", "Repair Rewrite", "$p pages") }
                .onFailure { toastFail(it.message) }
        }
    }

    // ── Offline ML Kit OCR Runners ─────────────────────────────────────────────

    private fun runOcrOnImageUri(uri: Uri, script: DockyardOcrEngine.OcrScript) {
        lifecycleScope.launch {
            Toast.makeText(this@DockyardActivity, "অফলাইন OCR চলছে (${script.label})…", Toast.LENGTH_SHORT).show()
            val tmp = File(cacheDir, "ocr_${System.currentTimeMillis()}.jpg")
            withContext(Dispatchers.IO) {
                contentResolver.openInputStream(uri)?.use { inp -> tmp.outputStream().use { inp.copyTo(it) } }
            }
            DockyardOcrEngine.recognizeImageFile(tmp, script, context = this@DockyardActivity)
                .onSuccess { text ->
                    val out = File(store.docsDir, "ocr_${UUID.randomUUID().toString().take(8)}.txt")
                    out.writeText(text.ifBlank { "[No text recognized]" }, Charsets.UTF_8)
                    recordJob("Offline OCR (${script.name})", "${text.length} chars", "completed", out.length())
                    AlertDialog.Builder(this@DockyardActivity)
                        .setTitle("OCR Result (${text.length} chars)")
                        .setMessage(text.take(1500).ifBlank { "[No text recognized]" })
                        .setPositiveButton("Share / Save") { _, _ -> shareFileDialog("OCR Text", out, "text/plain") }
                        .setNegativeButton("Close", null)
                        .show()
                }.onFailure { toastFail(it.message) }
            tmp.delete()
        }
    }

    private fun runOcrOnPdf(doc: ArtefactDocument) {
        val opts = DockyardOcrEngine.OcrScript.entries.toTypedArray()
        AlertDialog.Builder(this).setTitle("Select Offline OCR Language")
            .setItems(opts.map { it.label }.toTypedArray()) { _, i ->
                val script = opts[i]
                lifecycleScope.launch {
                    Toast.makeText(this@DockyardActivity, "Running PDF OCR (${script.label})…", Toast.LENGTH_LONG).show()
                    DockyardOcrEngine.recognizePdfPages(File(doc.filePath), script, context = this@DockyardActivity)
                        .onSuccess { txt ->
                            val out = File(store.docsDir, "pdf_ocr_${UUID.randomUUID().toString().take(8)}.txt")
                            out.writeText(txt, Charsets.UTF_8)
                            recordJob("PDF OCR (${script.name})", "${doc.title} · ${txt.length} chars", "completed", out.length())
                            shareFileDialog("PDF OCR Complete (${txt.length} chars)", out, "text/plain")
                        }.onFailure { toastFail(it.message) }
                }
            }.show()
    }

    // ── Offline Office (DOCX/XLSX/PPTX) / CAD (DXF) / PDF/A-1b Runners ────────

    private fun resolveDisplayName(uri: Uri, fallback: String): String {
        return runCatching {
            contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull()?.takeIf { it.isNotBlank() } ?: fallback
    }

    private fun runOfficeToPdfUri(uri: Uri) {
        lifecycleScope.launch {
            val displayName = resolveDisplayName(uri, "office_doc.docx")
            val ext = displayName.substringAfterLast('.', "docx").lowercase()
            val tmp = File(cacheDir, "office_${System.currentTimeMillis()}.$ext")
            withContext(Dispatchers.IO) {
                contentResolver.openInputStream(uri)?.use { inp -> tmp.outputStream().use { inp.copyTo(it) } }
            }
            Toast.makeText(this@DockyardActivity, "Converting $displayName to PDF…", Toast.LENGTH_SHORT).show()
            val out = File(store.docsDir, "office_${UUID.randomUUID().toString().take(8)}.pdf")
            DockyardOfficeCadPdfAEngine.officeToPdf(this@DockyardActivity, tmp, out)
                .onSuccess { pages ->
                    val saved = store.registerGeneratedFile(
                        file = out,
                        title = "${displayName.substringBeforeLast('.')} (PDF)",
                        format = ArtefactDocFormat.PDF,
                        sourceLabel = "Office→PDF"
                    )
                    recordJob("Office→PDF", "$displayName ($pages p)", "completed", out.length())
                    Toast.makeText(this@DockyardActivity, "Converted ($pages pages) & saved to shelf!", Toast.LENGTH_SHORT).show()
                    openPdfReader(saved)
                }.onFailure { toastFail(it.message) }
            tmp.delete()
        }
    }

    private fun runDxfToPdfUri(uri: Uri) {
        lifecycleScope.launch {
            val displayName = resolveDisplayName(uri, "drawing.dxf")
            val ext = displayName.substringAfterLast('.', "dxf").lowercase()
            val tmp = File(cacheDir, "cad_${System.currentTimeMillis()}.$ext")
            withContext(Dispatchers.IO) {
                contentResolver.openInputStream(uri)?.use { inp -> tmp.outputStream().use { inp.copyTo(it) } }
            }
            val out = File(store.docsDir, "dxf_${UUID.randomUUID().toString().take(8)}.pdf")
            DockyardOfficeCadPdfAEngine.dxfToPdf(tmp, out, cacheDir)
                .onSuccess { summary ->
                    val saved = store.registerGeneratedFile(
                        file = out,
                        title = "${displayName.substringBeforeLast('.')} (CAD PDF)",
                        format = ArtefactDocFormat.PDF,
                        sourceLabel = "DXF Vector"
                    )
                    recordJob("DXF→PDF", displayName, "completed", out.length())
                    AlertDialog.Builder(this@DockyardActivity)
                        .setTitle("CAD Vector PDF Created")
                        .setMessage(summary)
                        .setPositiveButton("Open") { _, _ -> openPdfReader(saved) }
                        .setNegativeButton("Close", null)
                        .show()
                }.onFailure { toastFail(it.message) }
            tmp.delete()
        }
    }

    private fun runConvertToPdfA(doc: ArtefactDocument) {
        lifecycleScope.launch {
            val out = File(store.docsDir, "pdfa_${UUID.randomUUID().toString().take(8)}.pdf")
            DockyardOfficeCadPdfAEngine.convertToPdfA1b(this@DockyardActivity, File(doc.filePath), out)
                .onSuccess { report ->
                    val saved = store.registerGeneratedFile(
                        file = out,
                        title = "${doc.title} (PDF/A-1b)",
                        format = ArtefactDocFormat.PDF,
                        sourceLabel = "PDF/A-1b"
                    )
                    recordJob("PDF/A-1b", doc.title, "completed", out.length())
                    AlertDialog.Builder(this@DockyardActivity)
                        .setTitle("PDF/A-1b Conversion Complete")
                        .setMessage(report)
                        .setPositiveButton("Open") { _, _ -> openPdfReader(saved) }
                        .setNegativeButton("Close", null)
                        .show()
                }.onFailure { toastFail(it.message) }
        }
    }

    // ── Raster / Scan / ZIP Runners ────────────────────────────────────────────

    private fun convertImagesToPdf(uris: List<Uri>, grayscale: Boolean) {
        lifecycleScope.launch {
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
            val out = outPdf("img")
            ArtefactPdfEngine.imagesToPdf(temps, out, grayscale)
                .onSuccess { pages ->
                    temps.forEach { it.delete() }
                    saveAndOpen(out, if (grayscale) "Scan PDF ($pages পৃ.)" else "Images PDF ($pages পৃ.)", "Dockyard Scan", if (grayscale) "Scan → PDF" else "Images → PDF", "$pages pages")
                }.onFailure { temps.forEach { it.delete() }; toastFail(it.message) }
        }
    }

    private fun runWriteToPdf() {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), dp(8), dp(12), dp(8)) }
        val tIn = EditText(this).apply { hint = "শিরোনাম" }
        val bIn = EditText(this).apply { hint = "বাংলা, সংস্কৃত বা ইংরেজি লেখা…"; minLines = 6; gravity = Gravity.TOP }
        box.addView(tIn); box.addView(bIn)
        AlertDialog.Builder(this).setTitle("Text / Markdown → PDF").setView(box)
            .setPositiveButton("তৈরি") { _, _ ->
                val t = tIn.text.toString().trim().ifBlank { "Dockyard Note" }
                lifecycleScope.launch {
                    val out = outPdf("txt")
                    ArtefactPdfEngine.textToPdf(t, bIn.text.toString(), out)
                        .onSuccess { saveAndOpen(out, t, "Dockyard Text", "Text → PDF", "created") }
                        .onFailure { toastFail(it.message) }
                }
            }.setNegativeButton("বাতিল", null).show()
    }

    private fun runDocxToPdf(doc: ArtefactDocument) {
        lifecycleScope.launch {
            ArtefactPdfEngine.extractDocxText(File(doc.filePath))
                .onSuccess { txt ->
                    val out = outPdf("docx")
                    ArtefactPdfEngine.textToPdf(doc.title, txt, out)
                        .onSuccess { saveAndOpen(out, "${doc.title} (PDF)", "DOCX→PDF", "DOCX → PDF", "converted") }
                        .onFailure { toastFail(it.message) }
                }.onFailure { toastFail(it.message) }
        }
    }

    private fun runPdfToImagesZip(doc: ArtefactDocument, grayscale: Boolean) {
        lifecycleScope.launch {
            val outZip = File(store.docsDir, "dy_imgs_${UUID.randomUUID().toString().take(8)}.zip")
            ArtefactPdfEngine.exportPdfToImagesZip(File(doc.filePath), outZip, grayscale)
                .onSuccess { n ->
                    recordJob(if (grayscale) "PDF → Gray PNG" else "PDF → PNG ZIP", "$n pages", "completed", outZip.length())
                    shareFileDialog("ZIP প্রস্তুত ($n PNG)", outZip, "application/zip")
                }.onFailure { toastFail(it.message) }
        }
    }

    private fun runRemoveBlank(doc: ArtefactDocument) {
        lifecycleScope.launch {
            val out = outPdf("noblank")
            ArtefactPdfEngine.removeBlankPagesPdf(File(doc.filePath), out)
                .onSuccess { (k, r) ->
                    saveAndOpen(out, "${doc.title} (Cleaned)", "BlankTrim", "Remove Blank Pages", "kept=$k removed=$r")
                    Toast.makeText(this@DockyardActivity, "$r টি ফাঁকা পৃষ্ঠা বাদ হয়েছে ($k রাখা হয়েছে)", Toast.LENGTH_LONG).show()
                }.onFailure { toastFail(it.message) }
        }
    }

    private fun runInvertColors(doc: ArtefactDocument) {
        lifecycleScope.launch {
            val out = outPdf("invert")
            ArtefactPdfEngine.invertColorsPdf(File(doc.filePath), out)
                .onSuccess { p -> saveAndOpen(out, "${doc.title} (Night Copy)", "Invert", "Invert Colors", "$p pages") }
                .onFailure { toastFail(it.message) }
        }
    }

    private fun runSanitize(doc: ArtefactDocument) {
        lifecycleScope.launch {
            val out = outPdf("sanitized")
            ArtefactPdfEngine.sanitizeRebuildPdf(File(doc.filePath), out)
                .onSuccess { p -> saveAndOpen(out, "${doc.title} (Sanitized)", "Sanitize", "Sanitize PDF", "$p pages") }
                .onFailure { toastFail(it.message) }
        }
    }

    private fun runPackZip() {
        lifecycleScope.launch {
            val docs = store.getDocuments()
            if (docs.isEmpty()) { toastFail("শেল্ফে কোনো ফাইল নেই"); return@launch }
            val checked = BooleanArray(docs.size)
            AlertDialog.Builder(this@DockyardActivity)
                .setTitle("Safe ZIP Packager")
                .setMultiChoiceItems(docs.map { "[${it.format.badge}] ${it.title}" }.toTypedArray(), checked) { _, i, v -> checked[i] = v }
                .setPositiveButton("ZIP তৈরি") { _, _ ->
                    val chosen = docs.filterIndexed { i, _ -> checked[i] }
                    if (chosen.isEmpty()) return@setPositiveButton
                    lifecycleScope.launch {
                        val out = File(store.docsDir, "dy_bundle_${UUID.randomUUID().toString().take(8)}.zip")
                        ArtefactPdfEngine.createZipFromFiles(chosen.map { "${it.title}.${it.format.ext}" to File(it.filePath) }, out)
                            .onSuccess { n ->
                                recordJob("Pack ZIP", "$n files", "completed", out.length())
                                shareFileDialog("ZIP প্রস্তুত ($n ফাইল)", out, "application/zip")
                            }.onFailure { toastFail(it.message) }
                    }
                }.setNegativeButton("বাতিল", null).show()
        }
    }

    private fun inspectZipFromUri(uri: Uri) {
        lifecycleScope.launch {
            val tmp = File(cacheDir, "dy_zip_${System.currentTimeMillis()}.zip")
            withContext(Dispatchers.IO) {
                contentResolver.openInputStream(uri)?.use { inp -> tmp.outputStream().use { inp.copyTo(it) } }
            }
            ArtefactPdfEngine.inspectZipSafe(tmp)
                .onSuccess { entries ->
                    val unsafe = entries.count { it.isUnsafePath }
                    recordJob("Inspect ZIP", "${entries.size} entries ($unsafe unsafe)", "completed", tmp.length())
                    val text = buildString {
                        appendLine("মোট ফাইল: ${entries.size} · বিপজ্জনক পাথ: $unsafe\n")
                        entries.take(40).forEach { e ->
                            appendLine("${if (e.isUnsafePath) "[UNSAFE] " else "[OK] "}${e.name} (${ArtefactPdfEngine.formatBytes(e.sizeBytes)})")
                        }
                    }
                    AlertDialog.Builder(this@DockyardActivity).setTitle("ZIP Safety Report").setMessage(text.trim()).setPositiveButton("Close", null).show()
                }.onFailure { toastFail(it.message) }
            tmp.delete()
        }
    }

    // ── BouncyCastle PKCS#12 / CMS & ZXing Vector QR/Barcode Runners ───────────

    private fun runGenerateCert() {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(14), dp(10), dp(14), dp(8)) }
        val cnIn = EditText(this).apply { hint = "Common Name (e.g. Ashim Datta)" }
        val orgIn = EditText(this).apply { hint = "Organization (optional)" }
        val pwdIn = EditText(this).apply { hint = "Keystore password (min 4 chars)"; inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD }
        box.addView(cnIn); box.addView(orgIn); box.addView(pwdIn)
        AlertDialog.Builder(this).setTitle("Generate X.509 / PKCS#12 Keystore").setView(box)
            .setPositiveButton("Generate") { _, _ ->
                val pwd = pwdIn.text.toString()
                if (pwd.length < 4) { toastFail("Password must be at least 4 characters"); return@setPositiveButton }
                lifecycleScope.launch {
                    val out = File(store.docsDir, "swadhyay_cert_${UUID.randomUUID().toString().take(6)}.p12")
                    DockyardCryptoAndQrEngine.generateSelfSignedPkcs12(cnIn.text.toString(), orgIn.text.toString(), pwd, out)
                        .onSuccess { file ->
                            recordJob("New PKCS#12 Cert", file.name, "completed", file.length())
                            shareFileDialog("PKCS#12 Certificate Ready", file, "application/x-pkcs12")
                        }.onFailure { toastFail(it.message) }
                }
            }.setNegativeButton("Cancel", null).show()
    }

    private fun runSignPdfPrompt(doc: ArtefactDocument) {
        val pwdIn = EditText(this).apply { hint = "PKCS#12 password"; inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD }
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(14), dp(10), dp(14), dp(8)); addView(pwdIn) }
        AlertDialog.Builder(this).setTitle("Sign PDF with PKCS#12")
            .setMessage("Enter your keystore password, then select your .p12 / .pfx file.")
            .setView(box)
            .setPositiveButton("Choose .p12") { _, _ ->
                pendingSignPdf = doc
                pendingP12Password = pwdIn.text.toString()
                pickP12ForSignLauncher.launch(arrayOf("*/*"))
            }.setNegativeButton("Cancel", null).show()
    }

    private fun signPdfWithUriP12(doc: ArtefactDocument, p12Uri: Uri, password: String) {
        lifecycleScope.launch {
            val tmp = File(cacheDir, "sign_${System.currentTimeMillis()}.p12")
            withContext(Dispatchers.IO) {
                contentResolver.openInputStream(p12Uri)?.use { inp -> tmp.outputStream().use { inp.copyTo(it) } }
            }
            val out = outPdf("signed")
            DockyardCryptoAndQrEngine.signPdfWithPkcs12(
                this@DockyardActivity, File(doc.filePath), tmp, password,
                "Signed offline in Swadhyay Dockyard", "Local Device", out
            ).onSuccess { signer ->
                saveAndOpen(out, "${doc.title} (Signed)", "BouncyCastle CMS", "Sign PKCS#7", signer)
            }.onFailure { toastFail(it.message) }
            tmp.delete()
        }
    }

    private fun runVerifySignatures(doc: ArtefactDocument) {
        lifecycleScope.launch {
            DockyardCryptoAndQrEngine.verifyPdfSignatures(this@DockyardActivity, File(doc.filePath))
                .onSuccess { list ->
                    val msg = if (list.isEmpty()) {
                        "This PDF contains no digital signatures."
                    } else {
                        buildString {
                            list.forEachIndexed { idx, r ->
                                appendLine("Signature #${idx + 1}: ${if (r.cryptoValid) "VALID" else "INVALID"}")
                                appendLine("Signer: ${r.signerSubject.ifBlank { r.name }}")
                                if (r.issuer.isNotBlank()) appendLine("Issuer: ${r.issuer}")
                                if (r.validUntil.isNotBlank()) appendLine("Valid until: ${r.validUntil}")
                                appendLine("Reason: ${r.reason}")
                                appendLine("Note: ${r.note}")
                                appendLine()
                            }
                        }.trim()
                    }
                    recordJob("Verify Signatures", "${list.size} found", "completed", 0L)
                    AlertDialog.Builder(this@DockyardActivity).setTitle("Signature Verification").setMessage(msg).setPositiveButton("Close", null).show()
                }.onFailure { toastFail(it.message) }
        }
    }

    private fun runStampQrPrompt(doc: ArtefactDocument) {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(14), dp(10), dp(14), dp(8)) }
        val dataIn = EditText(this).apply { hint = "URL or text for QR code" }
        val pageIn = EditText(this).apply { hint = "Page number (default 1)"; inputType = InputType.TYPE_CLASS_NUMBER }
        box.addView(dataIn); box.addView(pageIn)
        AlertDialog.Builder(this).setTitle("Stamp Vector QR Code").setView(box)
            .setPositiveButton("Stamp") { _, _ ->
                val idx = ((pageIn.text.toString().toIntOrNull() ?: 1) - 1).coerceAtLeast(0)
                lifecycleScope.launch {
                    val out = outPdf("qr_stamped")
                    DockyardCryptoAndQrEngine.stampQrCodeVector(this@DockyardActivity, File(doc.filePath), dataIn.text.toString().trim(), idx, 96f, out)
                        .onSuccess { saveAndOpen(out, "${doc.title} (QR)", "ZXing Vector", "Stamp QR", "Page ${idx + 1}") }
                        .onFailure { toastFail(it.message) }
                }
            }.setNegativeButton("Cancel", null).show()
    }

    private fun runStampBarcodePrompt(doc: ArtefactDocument) {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(14), dp(10), dp(14), dp(8)) }
        val dataIn = EditText(this).apply { hint = "Code 128 value (e.g. SW-2026-001)" }
        val pageIn = EditText(this).apply { hint = "Page number (default 1)"; inputType = InputType.TYPE_CLASS_NUMBER }
        box.addView(dataIn); box.addView(pageIn)
        AlertDialog.Builder(this).setTitle("Stamp Vector Code 128 Barcode").setView(box)
            .setPositiveButton("Stamp") { _, _ ->
                val idx = ((pageIn.text.toString().toIntOrNull() ?: 1) - 1).coerceAtLeast(0)
                lifecycleScope.launch {
                    val out = outPdf("barcode")
                    DockyardCryptoAndQrEngine.stampBarcodeVector(this@DockyardActivity, File(doc.filePath), dataIn.text.toString().trim(), idx, out)
                        .onSuccess { saveAndOpen(out, "${doc.title} (Barcode)", "ZXing Vector", "Stamp Barcode", "Page ${idx + 1}") }
                        .onFailure { toastFail(it.message) }
                }
            }.setNegativeButton("Cancel", null).show()
    }

    private fun runDecodeQrInPdf(doc: ArtefactDocument) {
        lifecycleScope.launch {
            DockyardCryptoAndQrEngine.decodeCodesInPdf(File(doc.filePath))
                .onSuccess { items ->
                    val msg = if (items.isEmpty()) "No QR codes or barcodes found." else items.joinToString("\n\n") { "Page ${it.page} [${it.format}]\n${it.text}" }
                    recordJob("Decode PDF Codes", "${items.size} decoded", "completed", 0L)
                    AlertDialog.Builder(this@DockyardActivity).setTitle("Decoded Codes (${items.size})").setMessage(msg).setPositiveButton("Close", null).show()
                }.onFailure { toastFail(it.message) }
        }
    }

    private fun runDecodeQrFromImage(uri: Uri) {
        lifecycleScope.launch {
            val tmp = File(cacheDir, "qr_${System.currentTimeMillis()}.jpg")
            withContext(Dispatchers.IO) {
                contentResolver.openInputStream(uri)?.use { inp -> tmp.outputStream().use { inp.copyTo(it) } }
            }
            DockyardCryptoAndQrEngine.decodeCodeInImage(tmp)
                .onSuccess { item ->
                    val msg = if (item == null) "No QR code or barcode detected in image." else "Format: ${item.format}\n\n${item.text}"
                    AlertDialog.Builder(this@DockyardActivity).setTitle("Image Code Scan").setMessage(msg).setPositiveButton("Close", null).show()
                }.onFailure { toastFail(it.message) }
            tmp.delete()
        }
    }

    private fun runGenerateQrPng() {
        val dataIn = EditText(this).apply { hint = "Text or URL to encode" }
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(14), dp(10), dp(14), dp(8)); addView(dataIn) }
        AlertDialog.Builder(this).setTitle("Generate Standalone QR PNG").setView(box)
            .setPositiveButton("Create") { _, _ ->
                lifecycleScope.launch {
                    val out = File(store.docsDir, "qr_${UUID.randomUUID().toString().take(6)}.png")
                    DockyardCryptoAndQrEngine.generateQrPng(dataIn.text.toString().trim(), 640, out)
                        .onSuccess { f ->
                            recordJob("QR PNG", f.name, "completed", f.length())
                            shareFileDialog("QR PNG Ready", f, "image/png")
                        }.onFailure { toastFail(it.message) }
                }
            }.setNegativeButton("Cancel", null).show()
    }

    // ── Helpers ────────────────────────────────────────────────────────────────

    private fun outPdf(tag: String): File =
        File(store.docsDir, "dy_${tag}_${UUID.randomUUID().toString().take(8)}.pdf")

    private suspend fun saveAndOpen(file: File, title: String, source: String, jobOp: String, detail: String) {
        val saved = store.registerGeneratedFile(file, title, format = ArtefactDocFormat.PDF, sourceLabel = source)
        recordJob(jobOp, detail, "completed", saved.sizeBytes)
        refreshStats()
        openPdfReader(saved)
    }

    private fun pickTwoPdfs(titleA: String, titleB: String, onPicked: (ArtefactDocument, ArtefactDocument) -> Unit) {
        lifecycleScope.launch {
            val pdfs = store.getDocuments().filter { it.format == ArtefactDocFormat.PDF }
            if (pdfs.size < 2) { toastFail("অন্তত ২টি PDF শেল্ফে থাকতে হবে"); return@launch }
            val labels = pdfs.map { "${it.title} (${it.pageCount} পৃ.)" }.toTypedArray()
            AlertDialog.Builder(this@DockyardActivity).setTitle(titleA).setItems(labels) { _, iA ->
                AlertDialog.Builder(this@DockyardActivity).setTitle(titleB).setItems(labels) { _, iB ->
                    onPicked(pdfs[iA], pdfs[iB])
                }.show()
            }.show()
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
            }.setNegativeButton("বন্ধ", null).show()
    }

    private fun openPdfReader(doc: ArtefactDocument) {
        startActivity(Intent(this, ArtefactPdfReaderActivity::class.java).putExtra(ArtefactPdfReaderActivity.EXTRA_DOC_ID, doc.id))
    }

    private fun toastFail(msg: String?) {
        Toast.makeText(this, "ব্যর্থ: ${msg ?: "অজানা ত্রুটি"}", Toast.LENGTH_LONG).show()
    }

    private fun recordJob(op: String, detail: String, status: String, bytes: Long) {
        val arr = runCatching { JSONArray(prefs.getString("jobs", "[]") ?: "[]") }.getOrDefault(JSONArray())
        val next = JSONArray()
        next.put(JSONObject().apply {
            put("op", op); put("detail", detail); put("status", status); put("bytes", bytes); put("at", System.currentTimeMillis())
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
