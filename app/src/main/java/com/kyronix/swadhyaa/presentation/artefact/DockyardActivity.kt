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
import com.kyronix.swadhyaa.data.artefact.DockyardOcrEngine
import com.kyronix.swadhyaa.data.artefact.DockyardVectorEngine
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
 * Native Android Dockyard Hub — Swadhyay Hybrid PDF & Document Engine.
 *
 * Engine Architecture (100% offline & license-safe, zero AGPL/GPL code copied):
 *  • Apache PDFBox-Android (Apache-2.0): True lossless vector PDF merge, split, impose,
 *    AES-256 encrypt/decrypt, AcroForms, embedded files, bookmarks, metadata, watermarks,
 *    Bates numbering, background tint, text extraction, compare, repair, & structural audit.
 *  • Google ML Kit Bundled OCR (Apache-2.0): Offline Latin/English + Devanagari/Sanskrit/Hindi OCR.
 *  • Android System PDFium (PdfRenderer / Canvas): Fast rendering, blank-page detection,
 *    color inversion, scan-to-PDF, PNG ZIP export, & true irreversible raster redaction.
 *  • Existing Rust swadhyay_core (UniFFI): Scripture SQLite/FTS5/claim verification core.
 *  • java.util.zip: Safe ZIP packaging & ZIP-Slip security inspection.
 */
class DockyardActivity : AppCompatActivity() {

    private enum class HubTab(val label: String) {
        TOOLS("টুলস"),
        JOBS("হিস্ট্রি"),
        STATUS("ইঞ্জিন ও লাইসেন্স")
    }

    private enum class CapStatus(val badge: String, val bgHex: String, val fgHex: String) {
        VECTOR("Vector Engine", "#E6F4EC", "#1F6E4A"),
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
        CategoryMeta("ocr", "অফলাইন OCR"),
        CategoryMeta("optimization", "অপ্টিমাইজ"),
        CategoryMeta("structure", "স্ট্রাকচার"),
        CategoryMeta("viewer", "রিডার ও ডেস্ক"),
        CategoryMeta("automation", "অটোমেশন ও ZIP")
    )

    private val capabilities = listOf(
        // 1. Conversion
        Capability("PDF-CONV-001", "conversion", "Images → PDF (Color)", "একাধিক ছবি একত্রে মাল্টি-পেজ PDF বানান।", "Android PdfDocument", CapStatus.RASTER, "সম্পূর্ণ অফলাইন।", "img2pdf"),
        Capability("PDF-CONV-002", "conversion", "Scan → PDF (B&W Grayscale)", "ডকুমেন্ট ছবিকে সাদা-কালো স্ক্যান PDF করুন।", "Android PdfDocument", CapStatus.RASTER, "সম্পূর্ণ অফলাইন।", "scan2pdf"),
        Capability("PDF-CONV-003", "conversion", "Text / Markdown → PDF", "লেখা বা Markdown থেকে পৃষ্ঠাভিত্তিক PDF তৈরি করুন।", "StaticLayout + PdfDocument", CapStatus.RASTER, "বাংলা ও সংস্কৃত ফন্ট সমর্থিত।", "txt2pdf"),
        Capability("PDF-CONV-004", "conversion", "CSV Table → Vector PDF", "CSV ডেটা থেকে ভেক্টর টেবিল PDF বানান।", "PDFBox-Android", CapStatus.VECTOR, "সিলেক্টেবল টেক্সট অক্ষুণ্ণ।", "csv2pdf"),
        Capability("PDF-CONV-005", "conversion", "DOCX → Text / PDF", "DOCX ফাইল থেকে টেক্সট বের করে PDF-এ সেভ করুন।", "ZipInputStream + XmlPullParser", CapStatus.RASTER, "প্যারাগ্রাফ ও টেবিল টেক্সট।", "docx2pdf"),
        Capability("PDF-CONV-006", "conversion", "PDF → Selectable Text / Markdown", "PDF-এর আসল ইউনিকোড টেক্সট বের করুন।", "PDFBox PDFTextStripper", CapStatus.VECTOR, "অরিজিনাল টেক্সট লেয়ার।", "pdf2txt"),
        Capability("PDF-CONV-007", "conversion", "PDF → Sanitized HTML", "পৃষ্ঠাভিত্তিক পরিষ্কার HTML ডকুমেন্ট তৈরি করুন।", "PDFBox PDFTextStripper", CapStatus.VECTOR, "স্ক্রিপ্ট-মুক্ত HTML।", "pdf2html"),
        Capability("PDF-CONV-008", "conversion", "PDF → Structured JSON", "মেটাডেটা, শব্দসংখ্যা ও প্রতি পৃষ্ঠার টেক্সট JSON-এ।", "PDFBox + JSONObject", CapStatus.VECTOR, "সম্পূর্ণ অফলাইন।", "pdf2json"),
        Capability("PDF-CONV-009", "conversion", "PDF → Tables CSV", "ট্যাব বা কলামভিত্তিক সারি CSV হিসেবে বের করুন।", "PDFBox PDFTextStripper", CapStatus.VECTOR, "টেবিল এক্সট্রাকশন।", "pdf2csv"),
        Capability("PDF-CONV-010", "conversion", "PDF → Images ZIP (Color PNG)", "প্রতিটি পৃষ্ঠা PNG হিসেবে ZIP প্যাকেজে এক্সপোর্ট।", "PdfRenderer + ZipOutputStream", CapStatus.RASTER, "সম্পূর্ণ অফলাইন।", "pdf2imgZip"),
        Capability("PDF-CONV-011", "conversion", "PDF → Grayscale Images ZIP", "সব পৃষ্ঠা সাদা-কালো PNG ZIP হিসেবে এক্সপোর্ট।", "PdfRenderer + ColorMatrix", CapStatus.RASTER, "সম্পূর্ণ অফলাইন।", "pdf2grayZip"),
        Capability("PDF-CONV-012", "conversion", "Office / EPUB / CAD / PDF/A", "পূর্ণ ফরম্যাট কনভার্সনের জন্য LibreOffice / সার্ভার প্রয়োজন।", "External Optional", CapStatus.EXTERNAL, "APK-তে LibreOffice বান্ডল নেই।", "info"),

        // 2. Organization (Lossless Vector PDFBox-Android!)
        Capability("PDF-ORG-001", "organization", "Merge Multiple PDFs (Vector)", "সিলেক্টেবল টেক্সট ও ভেক্টর অক্ষুণ্ণ রেখে মার্জ করুন।", "PDFBox PDFMergerUtility", CapStatus.VECTOR, "লসলেস মার্জ।", "merge"),
        Capability("PDF-ORG-002", "organization", "Alternate Mix (Interleave) PDFs", "A1, B1, A2, B2 ক্রমে লসলেসভাবে মেশান।", "PDFBox-Android", CapStatus.VECTOR, "ভেক্টর অক্ষুণ্ণ।", "mix"),
        Capability("PDF-ORG-003", "organization", "Split Odd / Even Pages (Vector)", "বিজোড় বা জোড় পৃষ্ঠা ভেক্টর মান রেখে বের করুন।", "PDFBox-Android", CapStatus.VECTOR, "লসলেস স্প্লিট।", "splitOddEven"),
        Capability("PDF-ORG-004", "organization", "Insert Pages from Another PDF", "নির্দিষ্ট পৃষ্ঠার পর অন্য PDF লসলেসভাবে যোগ করুন।", "PDFBox-Android", CapStatus.VECTOR, "ভেক্টর অক্ষুণ্ণ।", "insertPages"),
        Capability("PDF-ORG-005", "organization", "Split / Organize / Rotate / Delete", "পৃষ্ঠা ক্রম বদল, ৯০° ঘোরানো ও রেঞ্জ স্প্লিট।", "ArtefactPdfToolsActivity", CapStatus.DELEGATED, "ইন্টারেক্টিভ তালিকা ভিউ।", "openTools"),
        Capability("PDF-ORG-006", "organization", "Crop Page Margins (Vector CropBox)", "র‍্যাস্টারাইজ ছাড়াই চারপাশের মার্জিন ক্রপ করুন।", "PDFBox CropBox", CapStatus.VECTOR, "লসলেস ক্রপ।", "crop"),
        Capability("PDF-ORG-007", "organization", "Resize / Standardize (A4/Letter/Legal)", "ভেক্টর ফর্ম XObject হিসেবে সব পৃষ্ঠা একই মাপে।", "PDFBox LayerUtility", CapStatus.VECTOR, "টেক্সট ও ভেক্টর শার্প থাকে।", "resize"),
        Capability("PDF-ORG-008", "organization", "N-Up Sheet Layout (2-Up / 4-Up)", "এক পাতায় ২ বা ৪ পৃষ্ঠা লসলেস ভেক্টর লেআউট।", "PDFBox LayerUtility", CapStatus.VECTOR, "প্রিন্ট-রেডি।", "nup"),
        Capability("PDF-ORG-009", "organization", "Saddle-Stitch Booklet Imposition", "৪-এর গুণিতকে প্যাড করে ভেক্টর বুকলেট ক্রমে সাজান।", "PDFBox LayerUtility", CapStatus.VECTOR, "লসলেস ইম্পোজিশন।", "booklet"),
        Capability("PDF-ORG-010", "organization", "Bates Numbering (Vector)", "আইনি/আর্কাইভাল ক্রমিক Bates নম্বর বসান।", "PDFBox PDPageContentStream", CapStatus.VECTOR, "কাস্টম প্রিফিক্স ও শুরু।", "bates"),
        Capability("PDF-ORG-011", "organization", "Page Numbers / Footer (Vector)", "প্রতি পৃষ্ঠার নিচে পরিষ্কার ভেক্টর পৃষ্ঠা নম্বর।", "PDFBox PDPageContentStream", CapStatus.VECTOR, "লসলেস ফুটার।", "pageNumbers"),

        // 3. Editing
        Capability("PDF-EDIT-001", "editing", "Diagonal Text Watermark (Vector)", "আসল লেখার ওপর তেরছা স্বচ্ছ ভেক্টর ওয়াটারমার্ক।", "PDFBox ExtendedGraphicsState", CapStatus.VECTOR, "Latin টেক্সট সমর্থিত।", "watermark"),
        Capability("PDF-EDIT-002", "editing", "Background Tint Layer (Behind Text)", "পৃষ্ঠার লেখার পেছনে হালকা ক্রিম/সেপিয়া টিন্ট দিন।", "PDFBox AppendMode.PREPEND", CapStatus.VECTOR, "টেক্সট সিলেক্টেবল থাকে।", "bgTint"),
        Capability("PDF-EDIT-003", "editing", "Direct In-Place Vector Text Editing", "বিদ্যমান PDF-এর ভেতরের প্যারাগ্রাফ সরাসরি এডিট।", "Unavailable Natively", CapStatus.UNAVAILABLE, "PDFBox/Pdfium সরাসরি WYSIWYG টেক্সট এডিট দেয় না।", "info"),

        // 4. Annotations
        Capability("PDF-ANNO-001", "annotations", "Pen, Highlighter & Sticky Notes", "পৃষ্ঠায় আঁকুন, হাইলাইট ও স্টিকি নোট রাখুন।", "ArtefactPdfReaderActivity", CapStatus.DELEGATED, "PDF এক্সপোর্ট সহ।", "openReader"),
        Capability("PDF-ANNO-002", "annotations", "Remove All Annotations (Vector)", "টেক্সট অক্ষুণ্ণ রেখে সব অ্যানোটেশন ও লিঙ্ক মুছুন।", "PDFBox-Android", CapStatus.VECTOR, "লসলেস স্ট্রিপ।", "stripAnnots"),

        // 5. Interactive AcroForms (TRUE Vector Engine!)
        Capability("PDF-FORM-001", "forms", "Generate Sample Interactive AcroForm", "টেস্টের জন্য টেক্সট, ড্রপডাউন ও চেকবক্স ফর্ম বানান।", "PDFBox PDAcroForm", CapStatus.VECTOR, "আসল PDF ফর্ম।", "sampleForm"),
        Capability("PDF-FORM-002", "forms", "Inspect AcroForm Fields & XFA", "ফর্মের সব ফিল্ড নাম, ধরন ও মান দেখুন।", "PDFBox PDAcroForm", CapStatus.VECTOR, "XFA শুধু ডিটেক্ট হয়।", "inspectForms"),
        Capability("PDF-FORM-003", "forms", "Fill & Save Interactive Form", "ফর্ম ফিল্ডে নতুন মান লিখে সেভ করুন।", "PDFBox PDAcroForm", CapStatus.VECTOR, "সম্পূর্ণ অফলাইন।", "fillForms"),
        Capability("PDF-FORM-004", "forms", "Flatten Form Fields", "ইন্টারঅ্যাক্টিভ ফর্ম স্থির (non-editable) করুন।", "PDFBox acroForm.flatten()", CapStatus.VECTOR, "লসলেস ফ্ল্যাটেন।", "flattenForms"),

        // 6. Security (TRUE AES-256 + Irreversible Redaction!)
        Capability("PDF-SEC-001", "security", "Encrypt PDF (True AES-256)", "আসল ২৫৬-বিট AES পাসওয়ার্ড ও প্রিন্ট/কপি পারমিশন দিন।", "PDFBox StandardProtectionPolicy", CapStatus.VECTOR, "আসল এনক্রিপশন।", "encrypt"),
        Capability("PDF-SEC-002", "security", "Decrypt Password-Protected PDF", "সঠিক পাসওয়ার্ড দিয়ে এনক্রিপশন স্থায়ীভাবে খুলুন।", "PDFBox-Android", CapStatus.VECTOR, "সম্পূর্ণ অফলাইন।", "decrypt"),
        Capability("PDF-SEC-003", "security", "True Irreversible Redaction (Verified)", "নির্বাচিত অংশের পিক্সেল স্থায়ীভাবে কালো করে PDFBox দিয়ে যাচাই।", "PdfRenderer + PDFBox Verify", CapStatus.RASTER, "জিরো টেক্সট-লিক চেক সহ।", "redact"),
        Capability("PDF-SEC-004", "security", "Security & Risk Token Scanner", "/JavaScript, /Launch, /OpenAction, /AA ইত্যাদি স্ক্যান।", "PDFBox + Token Scanner", CapStatus.VECTOR, "সম্পূর্ণ অফলাইন।", "inspect"),
        Capability("PDF-SEC-005", "security", "Sanitize & Rebuild Clean Copy", "সব স্ক্রিপ্ট, অ্যাকশন ও মেটাডেটা বাদ দিয়ে পরিষ্কার কপি।", "PdfRenderer + PdfDocument", CapStatus.RASTER, "নিরাপদ র‍্যাস্টার কপি।", "sanitize"),

        // 7. Signatures
        Capability("PDF-SIGN-001", "signatures", "Visual Signature Pad & Stamp", "স্বাক্ষর এঁকে সেভ করুন এবং যেকোনো PDF-এ বসান।", "ArtefactPdfToolsActivity", CapStatus.DELEGATED, "স্বচ্ছ PNG স্বাক্ষর।", "openTools"),
        Capability("PDF-SIGN-002", "signatures", "Inspect Digital Signature Dictionaries", "/Sig নাম, ফিল্টার, কারণ ও লোকেশন দেখুন।", "PDFBox signatureDictionaries", CapStatus.VECTOR, "ক্রিপ্টো চেইন যাচাই নয়।", "inspect"),
        Capability("PDF-SIGN-003", "signatures", "PKCS#12 / PAdES Cryptographic Signing", "আইনি ডিজিটাল সাইন করার জন্য কীস্টোর ও ক্রিপ্টো প্রোভাইডার।", "External Optional", CapStatus.EXTERNAL, "অফলাইন ডেমো সাইন দেওয়া হয়নি।", "info"),

        // 8. On-Device Offline OCR (Google ML Kit Bundled!)
        Capability("PDF-OCR-001", "ocr", "Offline OCR — Image (English/Latin)", "ছবি থেকে সম্পূর্ণ অফলাইনে ইংরেজি টেক্সট পড়ুন।", "ML Kit Bundled OCR", CapStatus.OCR, "ইন্টারনেট লাগে না।", "ocrImgLatin"),
        Capability("PDF-OCR-002", "ocr", "Offline OCR — Image (संस्कृत / हिन्दी)", "ছবি থেকে অফলাইনে দেবনাগরী/সংস্কৃত টেক্সট পড়ুন।", "ML Kit Devanagari OCR", CapStatus.OCR, "ইন্টারনেট লাগে না।", "ocrImgDeva"),
        Capability("PDF-OCR-003", "ocr", "Offline OCR — Scanned PDF (Latin / Deva)", "স্ক্যান করা PDF-এর সব পৃষ্ঠা অফলাইন OCR করুন।", "PdfRenderer + ML Kit OCR", CapStatus.OCR, "TXT হিসেবে সেভ/শেয়ার।", "ocrPdf"),
        Capability("PDF-OCR-004", "ocr", "Offline Bengali (বাংলা) OCR Model", "ML Kit-এ বান্ডল্ড বাংলা মডেল নেই; Tesseract4Android লাগবে।", "External Optional", CapStatus.EXTERNAL, "ওয়েব ডকইয়ার্ডে Tesseract আছে।", "info"),

        // 9. Optimization
        Capability("PDF-OPT-001", "optimization", "Repair & Rewrite PDF Structure", "PDFBox দিয়ে নতুন করে ক্রস-রেফারেন্সসহ সেভ করুন।", "PDFBox-Android", CapStatus.VECTOR, "লসলেস রিবিল্ড।", "repair"),
        Capability("PDF-OPT-002", "optimization", "Detect & Remove Blank Pages", "ফাঁকা সাদা পৃষ্ঠা শনাক্ত করে বাদ দিন।", "PdfRenderer + Luminance", CapStatus.RASTER, "কত পৃষ্ঠা রাখা/বাদ জানায়।", "removeBlank"),
        Capability("PDF-OPT-003", "optimization", "Invert Colors (Night Copy)", "সাদা পৃষ্ঠা কালো ও লেখা সাদা করে নাইট রিডিং কপি।", "PdfRenderer + ColorMatrix", CapStatus.RASTER, "সম্পূর্ণ অফলাইন।", "invertColors"),

        // 10. Structure & Metadata
        Capability("PDF-META-001", "structure", "Full Audit (Structure/Security/A11y)", "ট্যাগড PDF, ভাষা, ফর্ম, সিগনেচার, বুকমার্ক ও ঝুঁকি।", "PDFBox-Android", CapStatus.VECTOR, "সঠিক A11y স্কোর সহ।", "inspect"),
        Capability("PDF-META-002", "structure", "Metadata Editor & Stripper", "Title, Author, Subject, Keywords এডিট বা মুছুন।", "PDFBox PDDocumentInformation", CapStatus.VECTOR, "লসলেস আপডেট।", "metadata"),
        Capability("PDF-META-003", "structure", "Read Bookmarks / Outline Tree", "PDF-এর চ্যাপ্টার ও বুকমার্ক সূচিপত্র দেখুন।", "PDFBox PDDocumentOutline", CapStatus.VECTOR, "সম্পূর্ণ অফলাইন।", "bookmarks"),
        Capability("PDF-META-004", "structure", "Embed Attachment into PDF", "যেকোনো ফাইল PDF-এর ভেতর যুক্ত করুন।", "PDFBox EmbeddedFiles", CapStatus.VECTOR, "লসলেস সংযুক্তি।", "addAttachment"),
        Capability("PDF-META-005", "structure", "Extract Embedded Attachments", "PDF-এর ভেতরের অ্যাটাচমেন্ট ফাইল বের করুন।", "PDFBox EmbeddedFiles", CapStatus.VECTOR, "শেয়ার/সেভ সহ।", "extractAttachments"),
        Capability("PDF-META-006", "structure", "Compare Two PDFs (Text Diff)", "২টি PDF-এর পৃষ্ঠাভিত্তিক টেক্সট পার্থক্য দেখুন।", "PDFBox PDFTextStripper", CapStatus.VECTOR, "সম্পূর্ণ অফলাইন।", "compare"),

        // 11. Viewer & Desk
        Capability("PDF-VIEW-001", "viewer", "Artefact PDF & Doc Reader", "শেল্ফের PDF, DOCX, MD, TXT ও CSV পড়ুন ও অ্যানোটেট।", "ArtefactPdfReaderActivity", CapStatus.DELEGATED, "বুকমার্ক ও প্রোগ্রেস সেভ।", "openReader"),
        Capability("PDF-VIEW-002", "viewer", "Study Desk (Notes, Todo, Voice, Photos)", "নোট, তালিকা, ভয়েস মেমো ও ফটো নোট ডেস্ক।", "ArtefactDeskActivity", CapStatus.DELEGATED, "নোট PDF-এ এক্সপোর্ট।", "openDesk"),

        // 12. Automation & Archive
        Capability("PDF-AUTO-001", "automation", "Safe ZIP Packager (Shelf Files)", "শেল্ফের একাধিক ফাইল নিরাপদ ZIP-এ প্যাকেজ করুন।", "ZipOutputStream", CapStatus.RASTER, "পাথ ট্রাভার্সাল স্যানিটাইজড।", "packZip"),
        Capability("PDF-AUTO-002", "automation", "ZIP Safety Inspector (ZIP-Slip Check)", "ZIP ফাইলের ভেতরের তালিকা ও বিপজ্জনক ../ পাথ পরীক্ষা।", "ZipInputStream", CapStatus.RASTER, "সম্পূর্ণ অফলাইন।", "inspectZip"),
        Capability("PDF-AUTO-003", "automation", "CLI / REST API / MCP Automation", "ডেস্কটপ বা সার্ভার অটোমেশন ইন্টারফেস।", "Planned", CapStatus.PLANNED, "অ্যান্ড্রয়েড ক্লায়েন্টে প্রযোজ্য নয়।", "info")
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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        DockyardVectorEngine.ensureInit(applicationContext)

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
                title = "ডকইয়ার্ড (Hybrid Engine)",
                subtitle = "PDFBox Vector · ML Kit OCR · PDFium · Rust Core",
                onBack = { finish() },
                trailing = importBtn
            )
        )

        statsText = TextView(this).apply {
            setTextColor(AppColors.muted)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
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
            val active = capabilities.count {
                it.status == CapStatus.VECTOR || it.status == CapStatus.OCR ||
                    it.status == CapStatus.RASTER || it.status == CapStatus.DELEGATED
            }
            statsText.text = "$active টি সক্রিয় অফলাইন টুল (${capabilities.size} মোট) · শেল্ফে $pdfCount টি PDF"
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
            hint = "টুল খুঁজুন (merge, aes, ocr, form, booklet, zip)…"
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
                text = "কোনো টুল পাওয়া যায়নি।"
                setTextColor(AppColors.muted)
                gravity = Gravity.CENTER
                setPadding(dp(4), dp(24), dp(4), dp(24))
            })
            return
        }
        filtered.forEach { cap ->
            box.addView(LiquidGlass.card(this, cornerRadiusDp = 14f, onClick = { handleCapabilityClick(cap) }) {
                val topRow = LinearLayout(this@DockyardActivity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
                topRow.addView(TextView(this@DockyardActivity).apply {
                    text = cap.title
                    setTextColor(AppColors.ivory)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f)
                    typeface = Typeface.DEFAULT_BOLD
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                })
                topRow.addView(TextView(this@DockyardActivity).apply {
                    text = cap.status.badge
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
                    typeface = Typeface.DEFAULT_BOLD
                    setTextColor(Color.parseColor(cap.status.fgHex))
                    setPadding(dp(8), dp(3), dp(8), dp(3))
                    background = android.graphics.drawable.GradientDrawable().apply {
                        cornerRadius = dp(6).toFloat()
                        setColor(Color.parseColor(cap.status.bgHex))
                    }
                })
                addView(topRow)
                addView(TextView(this@DockyardActivity).apply {
                    text = cap.subtitle
                    setTextColor(AppColors.body)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                    setPadding(0, dp(4), 0, dp(5))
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
        val ocr = capabilities.count { it.status == CapStatus.OCR }
        val ras = capabilities.count { it.status == CapStatus.RASTER }
        val del = capabilities.count { it.status == CapStatus.DELEGATED }
        val ext = capabilities.count { it.status == CapStatus.EXTERNAL }
        val una = capabilities.count { it.status == CapStatus.UNAVAILABLE || it.status == CapStatus.PLANNED }

        bodyContainer.addView(LiquidGlass.card(this, cornerRadiusDp = 14f) {
            addView(TextView(this@DockyardActivity).apply {
                text = "Swadhyay Hybrid Native Engine"
                setTextColor(AppColors.ivory)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
                typeface = Typeface.DEFAULT_BOLD
            })
            addView(TextView(this@DockyardActivity).apply {
                text = "• Lossless Vector Engine (PDFBox-Android): $vec টি টুল\n" +
                    "• Bundled Offline OCR (ML Kit Latin + Devanagari): $ocr টি টুল\n" +
                    "• System PDFium / Raster / ZIP: $ras টি টুল\n" +
                    "• Swadhyay Built-in Views: $del টি টুল\n" +
                    "• বাহ্যিক ইঞ্জিন প্রয়োজন: $ext টি\n" +
                    "• অসমর্থিত / পরিকল্পিত: $una টি\n\n" +
                    "শাস্ত্র SQLite/FTS5/ভেরিফিকেশন ইঞ্জিন বিদ্যমান Rust libswadhyay_core.so (UniFFI) দিয়েই চলছে।"
                setTextColor(AppColors.body)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                setLineSpacing(4f, 1.25f)
                setPadding(0, dp(8), 0, 0)
            })
        })
        bodyContainer.addView(LiquidGlass.card(this, cornerRadiusDp = 14f) {
            addView(TextView(this@DockyardActivity).apply {
                text = "Clean-Room লাইসেন্স ম্যাট্রিক্স"
                setTextColor(AppColors.ivory)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                typeface = Typeface.DEFAULT_BOLD
            })
            addView(TextView(this@DockyardActivity).apply {
                text = "• Apache PDFBox-Android (2.0.27.0) — Apache-2.0 (Safe)\n" +
                    "• Google ML Kit Bundled OCR (16.0.1) — Apache-2.0 (Safe)\n" +
                    "• Android PdfRenderer / PdfDocument — Apache-2.0 (Safe)\n" +
                    "• Rust swadhyay_core — First-party Swadhyay (Safe)\n" +
                    "• BentoPDF / PDFCraft-Browser / PDFsam — AGPL-3.0 (Zero Code Copied)\n" +
                    "• Okular — GPL-2.0 (Zero Code Copied)"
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
            "ocrPdf" -> pickPdf("অফলাইন OCR (Latin / Sanskrit)") { runOcrOnPdf(it) }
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
            else -> AlertDialog.Builder(this)
                .setTitle(cap.title)
                .setMessage("স্ট্যাটাস: ${cap.status.badge}\nইঞ্জিন: ${cap.engine}\n\n${cap.subtitle}\n\nনোট: ${cap.note}")
                .setPositiveButton("ঠিক আছে", null)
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
            DockyardOcrEngine.recognizeImageFile(tmp, script)
                .onSuccess { text ->
                    val out = File(store.docsDir, "ocr_${UUID.randomUUID().toString().take(8)}.txt")
                    out.writeText(text.ifBlank { "[কোনো লেখা শনাক্ত হয়নি]" }, Charsets.UTF_8)
                    recordJob("Offline OCR (${script.name})", "${text.length} chars", "completed", out.length())
                    AlertDialog.Builder(this@DockyardActivity)
                        .setTitle("OCR ফলাফল (${text.length} অক্ষর)")
                        .setMessage(text.take(1500).ifBlank { "[কোনো লেখা শনাক্ত হয়নি]" })
                        .setPositiveButton("শেয়ার / সেভ") { _, _ -> shareFileDialog("OCR টেক্সট", out, "text/plain") }
                        .setNegativeButton("বন্ধ", null)
                        .show()
                }.onFailure { toastFail(it.message) }
            tmp.delete()
        }
    }

    private fun runOcrOnPdf(doc: ArtefactDocument) {
        val opts = DockyardOcrEngine.OcrScript.entries.toTypedArray()
        AlertDialog.Builder(this).setTitle("OCR ভাষা বাছুন (Offline)")
            .setItems(opts.map { it.label }.toTypedArray()) { _, i ->
                val script = opts[i]
                lifecycleScope.launch {
                    Toast.makeText(this@DockyardActivity, "PDF OCR চলছে (${script.label})…", Toast.LENGTH_LONG).show()
                    DockyardOcrEngine.recognizePdfPages(File(doc.filePath), script)
                        .onSuccess { txt ->
                            val out = File(store.docsDir, "pdf_ocr_${UUID.randomUUID().toString().take(8)}.txt")
                            out.writeText(txt, Charsets.UTF_8)
                            recordJob("PDF OCR (${script.name})", "${doc.title} · ${txt.length} chars", "completed", out.length())
                            shareFileDialog("PDF OCR সম্পন্ন (${txt.length} অক্ষর)", out, "text/plain")
                        }.onFailure { toastFail(it.message) }
                }
            }.show()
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
                            appendLine("${if (e.isUnsafePath) "⚠️ " else "✓ "}${e.name} (${ArtefactPdfEngine.formatBytes(e.sizeBytes)})")
                        }
                    }
                    AlertDialog.Builder(this@DockyardActivity).setTitle("ZIP সেফটি রিপোর্ট").setMessage(text.trim()).setPositiveButton("বন্ধ", null).show()
                }.onFailure { toastFail(it.message) }
            tmp.delete()
        }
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
