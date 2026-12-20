package com.kyronix.swadhyaa.presentation.artefact

import android.app.AlertDialog
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.widget.CheckBox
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
import com.kyronix.swadhyaa.data.artefact.ArtefactLibraryStore
import com.kyronix.swadhyaa.data.artefact.ArtefactPageOp
import com.kyronix.swadhyaa.data.artefact.ArtefactPdfEngine
import com.kyronix.swadhyaa.data.artefact.ArtefactSignature
import com.kyronix.swadhyaa.ui.glass.Candy
import com.kyronix.swadhyaa.ui.glass.LiquidGlass
import com.kyronix.swadhyaa.ui.glass.Tone
import com.kyronix.swadhyaa.ui.icons.SwadhyayIcons
import com.kyronix.swadhyaa.ui.theme.AppColors
import com.kyronix.swadhyaa.ui.theme.GlowBox
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

/**
 * Offline Artefact PDF & Document Toolkit:
 * Merge PDFs, Split by page range, Organize/Rotate/Delete pages,
 * Images/Scan -> PDF, Digital Signature Pad, and Write/MD -> PDF.
 */
class ArtefactPdfToolsActivity : AppCompatActivity() {

    private val store by lazy { ArtefactLibraryStore.getInstance(applicationContext) }
    private val density by lazy { resources.displayMetrics.density }
    private fun dp(v: Int) = (v * density).toInt()

    private lateinit var content: LinearLayout
    private var preselectedDocId: String? = null
    private var pendingScanGrayscale = false

    private val pickImagesForPdf =
        registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris: List<Uri> ->
            if (uris.isNotEmpty()) {
                convertImageUrisToPdf(uris, pendingScanGrayscale)
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        preselectedDocId = intent.getStringExtra(EXTRA_DOC_ID)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(android.graphics.Color.TRANSPARENT)
        }
        root.addView(
            LiquidGlass.headerBar(
                context = this,
                title = "Artefact PDF টুলস",
                subtitle = "মার্জ · স্প্লিট · অর্গানাইজ · স্ক্যান · সিগনেচার",
                onBack = { finish() }
            )
        )

        val scroll = ScrollView(this)
        content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(8), dp(16), dp(28))
        }
        scroll.addView(content)
        root.addView(scroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        setContentView(LiquidGlass.wrapWithBackdrop(this, root))

        renderToolHub()
    }

    private fun renderToolHub() {
        content.removeAllViews()
        content.addView(TextView(this).apply {
            text = "সম্পূর্ণ অফলাইন PDF ও ডকুমেন্ট স্টুডিও — সব নতুন ফাইল সরাসরি আপনার লাইব্রেরি শেল্ফে জমা হবে।"
            setTextColor(AppColors.muted)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setPadding(0, 0, 0, dp(14))
        })

        content.addView(toolCard(SwadhyayIcons.IconKind.MERGE, SwadhyayIcons.Hue.Teal, "PDF মার্জ (Merge)", "২ বা তার বেশি PDF একত্রে একটি বই/ডকুমেন্ট বানান।") {
            openMergeDialog()
        })
        content.addView(toolCard(SwadhyayIcons.IconKind.SPLIT, SwadhyayIcons.Hue.Blue, "PDF স্প্লিট (Split Range)", "নির্দিষ্ট পৃষ্ঠা (যেমন 1-5, 8, 12-15) আলাদা PDF করুন।") {
            pickPdfDoc("স্প্লিট করতে PDF নির্বাচন করুন") { openSplitDialog(it) }
        })
        content.addView(toolCard(SwadhyayIcons.IconKind.REFRESH, SwadhyayIcons.Hue.Indigo, "পেজ সাজান / ঘোরান / মুছুন", "পৃষ্ঠা ৯০° ঘোরান, ক্রম বদলান বা অপ্রয়োজনীয় পৃষ্ঠা বাদ দিন।") {
            pickPdfDoc("সাজাতে PDF নির্বাচন করুন") { openOrganizeDialog(it) }
        })
        content.addView(toolCard(SwadhyayIcons.IconKind.IMAGE, SwadhyayIcons.Hue.Emerald, "ছবি → PDF (Color)", "একাধিক ছবি একত্রে মাল্টি-পেজ PDF হিসেবে শেল্ফে সেভ করুন।") {
            pendingScanGrayscale = false
            pickImagesForPdf.launch(arrayOf("image/*"))
        })
        content.addView(toolCard(SwadhyayIcons.IconKind.SCAN, SwadhyayIcons.Hue.Slate, "ডকুমেন্ট স্ক্যান → PDF (B&W)", "ছবিকে সাদা-কালো স্ক্যান PDF-এ রূপান্তর করুন।") {
            pendingScanGrayscale = true
            pickImagesForPdf.launch(arrayOf("image/*"))
        })
        content.addView(toolCard(SwadhyayIcons.IconKind.PEN_SIGN, SwadhyayIcons.Hue.Terracotta, "ডিজিটাল সিগনেচার প্যাড", "নিজের স্বাক্ষর এঁকে সেভ করুন এবং যেকোনো PDF-এ বসান।") {
            openSignatureManager()
        })
        content.addView(toolCard(SwadhyayIcons.IconKind.FILE_TEXT, SwadhyayIcons.Hue.Amber, "নোট / Markdown → PDF", "নতুন লেখা বা নোট লিখে সাথে সাথে PDF তৈরি করুন।") {
            openWriteToPdfDialog()
        })
    }

    private var toolToneIdx = 0

    private fun toolCard(icon: SwadhyayIcons.IconKind, hue: Int, title: String, desc: String, onClick: () -> Unit): LinearLayout {
        val tone = Tone.forIndex(toolToneIdx++)
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(13), dp(14), dp(13))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(12) }
            background = LiquidGlass.toneCard(this@ArtefactPdfToolsActivity, tone, cornerRadiusDp = 22f)
            LiquidGlass.attachPressFeedback(this)
            addView(
                SwadhyayIcons.badgeView(this@ArtefactPdfToolsActivity, icon, hue, badgeSizeDp = 46f, iconSizeDp = 22f).apply {
                    layoutParams = LinearLayout.LayoutParams(dp(46), dp(46)).apply { marginEnd = dp(12) }
                }
            )
            val textCol = LinearLayout(this@ArtefactPdfToolsActivity).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            textCol.addView(TextView(this@ArtefactPdfToolsActivity).apply {
                text = title
                setTextColor(tone.inkColor)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f)
                typeface = Typeface.DEFAULT_BOLD
            })
            textCol.addView(TextView(this@ArtefactPdfToolsActivity).apply {
                text = desc
                setTextColor(tone.accentColor)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                setPadding(0, dp(3), 0, 0)
            })
            addView(textCol)
            setOnClickListener { onClick() }
        }
    }

    private fun chipBtn(label: String, filled: Boolean, onClick: () -> Unit): TextView = TextView(this).apply {
        text = label
        setTextColor(if (filled) android.graphics.Color.WHITE else AppColors.ivory)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        typeface = Typeface.DEFAULT_BOLD
        setPadding(dp(12), dp(8), dp(12), dp(8))
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { marginEnd = dp(6) }
        background = LiquidGlass.pill(this@ArtefactPdfToolsActivity, Candy.Sky, filled, cornerRadiusDp = 16f)
        LiquidGlass.attachPressFeedback(this)
        setOnClickListener { onClick() }
    }

    private fun pickPdfDoc(title: String, onPicked: (ArtefactDocument) -> Unit) {
        lifecycleScope.launch {
            val pre = preselectedDocId?.let { store.getDocumentById(it) }
            if (pre != null && pre.format == ArtefactDocFormat.PDF) {
                preselectedDocId = null
                onPicked(pre)
                return@launch
            }
            val pdfs = store.getDocuments().filter { it.format == ArtefactDocFormat.PDF }
            if (pdfs.isEmpty()) {
                Toast.makeText(this@ArtefactPdfToolsActivity, "প্রথমে শেল্ফে অন্তত ১টি PDF আমদানি করুন", Toast.LENGTH_LONG).show()
                return@launch
            }
            AlertDialog.Builder(this@ArtefactPdfToolsActivity)
                .setTitle(title)
                .setItems(pdfs.map { "${it.title} (${it.pageCount} পৃ.)" }.toTypedArray()) { _, i ->
                    onPicked(pdfs[i])
                }
                .show()
        }
    }

    private fun openMergeDialog() {
        lifecycleScope.launch {
            val pdfs = store.getDocuments().filter { it.format == ArtefactDocFormat.PDF }
            if (pdfs.size < 2) {
                Toast.makeText(this@ArtefactPdfToolsActivity, "মার্জ করতে শেল্ফে অন্তত ২টি PDF থাকতে হবে", Toast.LENGTH_LONG).show()
                return@launch
            }
            val selected = BooleanArray(pdfs.size)
            AlertDialog.Builder(this@ArtefactPdfToolsActivity)
                .setTitle("মার্জ করতে PDF নির্বাচন করুন")
                .setMultiChoiceItems(pdfs.map { it.title }.toTypedArray(), selected) { _, which, isChecked ->
                    selected[which] = isChecked
                }
                .setPositiveButton("মার্জ করুন") { _, _ ->
                    val chosen = pdfs.filterIndexed { i, _ -> selected[i] }
                    if (chosen.size < 2) {
                        Toast.makeText(this@ArtefactPdfToolsActivity, "অন্তত ২টি PDF নির্বাচন করুন", Toast.LENGTH_SHORT).show()
                        return@setPositiveButton
                    }
                    lifecycleScope.launch {
                        val out = File(store.docsDir, "merged_${UUID.randomUUID().toString().take(8)}.pdf")
                        ArtefactPdfEngine.mergePdfs(chosen.map { File(it.filePath) }, out)
                            .onSuccess { pages ->
                                val d = store.registerGeneratedFile(
                                    file = out,
                                    title = "Merged (${chosen.size} PDFs)",
                                    format = ArtefactDocFormat.PDF,
                                    sourceLabel = "Artefact Merge"
                                )
                                Toast.makeText(this@ArtefactPdfToolsActivity, "মার্জ সম্পন্ন ($pages পৃষ্ঠা)!", Toast.LENGTH_LONG).show()
                                openReader(d)
                            }
                            .onFailure {
                                Toast.makeText(this@ArtefactPdfToolsActivity, "মার্জ ব্যর্থ: ${it.message}", Toast.LENGTH_LONG).show()
                            }
                    }
                }
                .setNegativeButton("বাতিল", null)
                .show()
        }
    }

    private fun openSplitDialog(doc: ArtefactDocument) {
        val input = EditText(this).apply {
            hint = "যেমন: 1-3, 5, 7-9 (মোট ${doc.pageCount})"
        }
        AlertDialog.Builder(this)
            .setTitle("${doc.title} — স্প্লিট")
            .setView(input)
            .setPositiveButton("তৈরি করুন") { _, _ ->
                val indices = ArtefactPdfEngine.parsePageRanges(input.text.toString(), doc.pageCount)
                if (indices.isEmpty()) {
                    Toast.makeText(this, "সঠিক পৃষ্ঠা রেঞ্জ লিখুন", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                lifecycleScope.launch {
                    val out = File(store.docsDir, "split_${UUID.randomUUID().toString().take(8)}.pdf")
                    ArtefactPdfEngine.splitPdf(File(doc.filePath), indices, out)
                        .onSuccess { pages ->
                            val saved = store.registerGeneratedFile(
                                file = out,
                                title = "${doc.title} (Split $pages পৃ.)",
                                shelfId = doc.shelfId,
                                format = ArtefactDocFormat.PDF,
                                sourceLabel = "Artefact Split"
                            )
                            Toast.makeText(this@ArtefactPdfToolsActivity, "স্প্লিট সম্পন্ন!", Toast.LENGTH_SHORT).show()
                            openReader(saved)
                        }
                        .onFailure {
                            Toast.makeText(this@ArtefactPdfToolsActivity, "ব্যর্থ: ${it.message}", Toast.LENGTH_LONG).show()
                        }
                }
            }
            .setNegativeButton("বাতিল", null)
            .show()
    }

    private fun openOrganizeDialog(doc: ArtefactDocument) {
        val ops = (0 until doc.pageCount).map { ArtefactPageOp(it, 0) }.toMutableList()
        val scroll = ScrollView(this)
        val listBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(12), dp(12), dp(12))
        }
        scroll.addView(listBox)

        fun rebuild() {
            listBox.removeAllViews()
            ops.forEachIndexed { idx, op ->
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(dp(8), dp(8), dp(8), dp(8))
                    setBackgroundColor(AppColors.elevated)
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { bottomMargin = dp(6) }
                }
                row.addView(TextView(this).apply {
                    text = "পৃষ্ঠা ${op.sourceIndex + 1} (${op.rotationDeg}°)"
                    setTextColor(AppColors.ivory)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                })
                row.addView(chipBtn("⟳", false) {
                    ops[idx] = op.copy(rotationDeg = (op.rotationDeg + 90) % 360)
                    rebuild()
                })
                row.addView(chipBtn("↑", false) {
                    if (idx > 0) {
                        val tmp = ops[idx - 1]; ops[idx - 1] = ops[idx]; ops[idx] = tmp
                        rebuild()
                    }
                })
                row.addView(chipBtn("↓", false) {
                    if (idx + 1 < ops.size) {
                        val tmp = ops[idx + 1]; ops[idx + 1] = ops[idx]; ops[idx] = tmp
                        rebuild()
                    }
                })
                row.addView(
                    LiquidGlass.vectorIconButton(
                        this, SwadhyayIcons.IconKind.CLOSE, tintColor = SwadhyayIcons.Hue.Rose, accentColor = SwadhyayIcons.Hue.Rose, filled = false, sizeDp = 32, iconSizeDp = 15f
                    ) {
                        if (ops.size > 1) {
                            ops.removeAt(idx)
                            rebuild()
                        }
                    }
                )
                listBox.addView(row)
            }
        }
        rebuild()

        AlertDialog.Builder(this)
            .setTitle("${doc.title} — পেজ অর্গানাইজ")
            .setView(scroll)
            .setPositiveButton("নতুন PDF সেভ") { _, _ ->
                lifecycleScope.launch {
                    val out = File(store.docsDir, "org_${UUID.randomUUID().toString().take(8)}.pdf")
                    ArtefactPdfEngine.organizePdf(File(doc.filePath), ops, out)
                        .onSuccess {
                            val saved = store.registerGeneratedFile(
                                file = out,
                                title = "${doc.title} (Organized)",
                                shelfId = doc.shelfId,
                                format = ArtefactDocFormat.PDF,
                                sourceLabel = "Artefact Organize"
                            )
                            Toast.makeText(this@ArtefactPdfToolsActivity, "নতুন PDF সংরক্ষিত!", Toast.LENGTH_SHORT).show()
                            openReader(saved)
                        }
                        .onFailure {
                            Toast.makeText(this@ArtefactPdfToolsActivity, "ব্যর্থ: ${it.message}", Toast.LENGTH_LONG).show()
                        }
                }
            }
            .setNegativeButton("বাতিল", null)
            .show()
    }

    private fun convertImageUrisToPdf(uris: List<Uri>, grayscale: Boolean) {
        lifecycleScope.launch {
            Toast.makeText(this@ArtefactPdfToolsActivity, "${uris.size}টি ছবি PDF হচ্ছে…", Toast.LENGTH_SHORT).show()
            val tempFiles = mutableListOf<File>()
            withContext(Dispatchers.IO) {
                uris.forEachIndexed { idx, uri ->
                    val tmp = File(cacheDir, "scan_${System.currentTimeMillis()}_$idx.jpg")
                    runCatching {
                        contentResolver.openInputStream(uri)?.use { input ->
                            tmp.outputStream().use { output -> input.copyTo(output) }
                        }
                        if (tmp.exists() && tmp.length() > 0) tempFiles += tmp
                    }
                }
            }
            val out = File(store.docsDir, "scan_${UUID.randomUUID().toString().take(8)}.pdf")
            ArtefactPdfEngine.imagesToPdf(tempFiles, out, grayscale = grayscale)
                .onSuccess { pages ->
                    tempFiles.forEach { it.delete() }
                    val saved = store.registerGeneratedFile(
                        file = out,
                        title = if (grayscale) "Scan PDF ($pages পৃ.)" else "Image PDF ($pages পৃ.)",
                        format = ArtefactDocFormat.PDF,
                        sourceLabel = "Artefact Scan"
                    )
                    Toast.makeText(this@ArtefactPdfToolsActivity, "PDF তৈরি হয়েছে!", Toast.LENGTH_SHORT).show()
                    openReader(saved)
                }
                .onFailure {
                    tempFiles.forEach { it.delete() }
                    Toast.makeText(this@ArtefactPdfToolsActivity, "ব্যর্থ: ${it.message}", Toast.LENGTH_LONG).show()
                }
        }
    }

    private fun openSignatureManager() {
        val scroll = ScrollView(this)
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(12), dp(12), dp(12))
        }
        scroll.addView(box)

        val nameInput = EditText(this).apply { hint = "স্বাক্ষরের নাম (যেমন: আমার স্বাক্ষর)" }
        val pad = ArtefactSignaturePadView(this).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(180)).apply {
                topMargin = dp(8)
                bottomMargin = dp(8)
            }
        }
        val dialog = AlertDialog.Builder(this)
            .setTitle("ডিজিটাল সিগনেচার প্যাড")
            .setView(scroll)
            .setNegativeButton("বন্ধ", null)
            .create()

        val padBtns = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        padBtns.addView(chipBtn("মুছে আবার লিখুন", false) { pad.clear() })
        padBtns.addView(chipBtn("স্বাক্ষর সেভ করুন", true) {
            if (pad.isEmpty()) {
                Toast.makeText(this, "প্রথমে স্বাক্ষর আঁকুন", Toast.LENGTH_SHORT).show()
                return@chipBtn
            }
            val sigName = nameInput.text.toString().trim().ifBlank { "Signature" }
            lifecycleScope.launch {
                val id = "sig_${UUID.randomUUID().toString().take(8)}"
                val file = File(store.signaturesDir, "$id.png")
                withContext(Dispatchers.IO) {
                    val bmp = pad.renderTransparentBitmap()
                    file.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
                    bmp.recycle()
                }
                store.saveSignature(ArtefactSignature(id, sigName, file.absolutePath))
                pad.clear()
                Toast.makeText(this@ArtefactPdfToolsActivity, "স্বাক্ষর সংরক্ষিত!", Toast.LENGTH_SHORT).show()
                dialog.dismiss()
                openSignatureManager()
            }
        })

        box.addView(nameInput)
        box.addView(pad)
        box.addView(padBtns)

        val savedLabel = TextView(this).apply {
            text = "সংরক্ষিত স্বাক্ষরসমূহ:"
            setTextColor(AppColors.goldBright)
            setPadding(0, dp(14), 0, dp(6))
        }
        box.addView(savedLabel)
        dialog.show()

        lifecycleScope.launch {
            val sigs = store.getSignatures()
            if (sigs.isEmpty()) {
                box.addView(TextView(this@ArtefactPdfToolsActivity).apply {
                    text = "এখনো কোনো স্বাক্ষর সংরক্ষিত নেই।"
                    setTextColor(AppColors.muted)
                })
                return@launch
            }
            sigs.forEach { sig ->
                val row = LinearLayout(this@ArtefactPdfToolsActivity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(dp(8), dp(6), dp(8), dp(6))
                }
                val thumb = ImageView(this@ArtefactPdfToolsActivity).apply {
                    setBackgroundColor(android.graphics.Color.WHITE)
                    layoutParams = LinearLayout.LayoutParams(dp(90), dp(42))
                    setImageBitmap(BitmapFactory.decodeFile(sig.pngPath))
                }
                row.addView(thumb)
                row.addView(TextView(this@ArtefactPdfToolsActivity).apply {
                    text = sig.name
                    setTextColor(AppColors.ivory)
                    setPadding(dp(10), 0, dp(6), 0)
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                })
                row.addView(chipBtn("মুছুন", false) {
                    lifecycleScope.launch {
                        store.deleteSignature(sig)
                        dialog.dismiss()
                        openSignatureManager()
                    }
                })
                box.addView(row)
            }
        }
    }

    private fun openWriteToPdfDialog() {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(10), dp(14), dp(8))
        }
        val titleInput = EditText(this).apply { hint = "ডকুমেন্টের শিরোনাম" }
        val bodyInput = EditText(this).apply {
            hint = "এখানে Markdown বা সাধারণ লেখা লিখুন…"
            minLines = 8
            gravity = Gravity.TOP
        }
        box.addView(titleInput)
        box.addView(bodyInput)

        AlertDialog.Builder(this)
            .setTitle("নোট / লেখা → PDF")
            .setView(box)
            .setPositiveButton("PDF তৈরি") { _, _ ->
                val t = titleInput.text.toString().trim().ifBlank { "Untitled Document" }
                val b = bodyInput.text.toString()
                lifecycleScope.launch {
                    val out = File(store.docsDir, "note_${UUID.randomUUID().toString().take(8)}.pdf")
                    ArtefactPdfEngine.textToPdf(t, b, out)
                        .onSuccess {
                            val saved = store.registerGeneratedFile(
                                file = out,
                                title = t,
                                format = ArtefactDocFormat.PDF,
                                sourceLabel = "Artefact Writer"
                            )
                            Toast.makeText(this@ArtefactPdfToolsActivity, "PDF শেল্ফে সংরক্ষিত!", Toast.LENGTH_SHORT).show()
                            openReader(saved)
                        }
                        .onFailure {
                            Toast.makeText(this@ArtefactPdfToolsActivity, "ব্যর্থ: ${it.message}", Toast.LENGTH_LONG).show()
                        }
                }
            }
            .setNegativeButton("বাতিল", null)
            .show()
    }

    private fun openReader(doc: ArtefactDocument) {
        startActivity(
            Intent(this, ArtefactPdfReaderActivity::class.java)
                .putExtra(ArtefactPdfReaderActivity.EXTRA_DOC_ID, doc.id)
        )
    }

    companion object {
        const val EXTRA_DOC_ID = "extra_artefact_tool_doc_id"
    }
}
