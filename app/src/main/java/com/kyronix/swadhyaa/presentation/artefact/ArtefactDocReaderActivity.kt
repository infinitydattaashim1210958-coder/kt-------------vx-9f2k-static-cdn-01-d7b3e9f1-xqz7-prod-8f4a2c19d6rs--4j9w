package com.kyronix.swadhyaa.presentation.artefact

import android.app.AlertDialog
import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.text.Html
import android.text.Spannable
import android.text.SpannableStringBuilder
import android.text.style.BackgroundColorSpan
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.kyronix.swadhyaa.data.artefact.ArtefactDocFormat
import com.kyronix.swadhyaa.data.artefact.ArtefactDocument
import com.kyronix.swadhyaa.data.artefact.ArtefactLibraryStore
import com.kyronix.swadhyaa.data.artefact.ArtefactPdfEngine
import com.kyronix.swadhyaa.data.artefact.ArtefactReadingTheme
import com.kyronix.swadhyaa.data.artefact.ArtefactEnvironment
import com.kyronix.swadhyaa.ui.glass.Candy
import com.kyronix.swadhyaa.ui.glass.LiquidGlass
import com.kyronix.swadhyaa.ui.icons.SwadhyayIcons
import com.kyronix.swadhyaa.ui.theme.AppColors
import com.kyronix.swadhyaa.ui.theme.GlowBox
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

/**
 * Offline reader & inline editor for Markdown (.md), TXT, CSV, HTML, and Word (.docx)
 * files inside Artefact Digital Library — supports Day/Sepia/Night themes, live search,
 * font sizing, Markdown preview, saving edits, and exporting straight to PDF.
 */
class ArtefactDocReaderActivity : AppCompatActivity() {

    private val store by lazy { ArtefactLibraryStore.getInstance(applicationContext) }
    private val density by lazy { resources.displayMetrics.density }
    private fun dp(v: Int) = (v * density).toInt()

    private var doc: ArtefactDocument? = null
    private var docFile: File? = null
    private var rawText: String = ""
    private var searchQuery: String = ""
    private var fontSizeSp = 15.5f
    private var themeMode = ArtefactReadingTheme.DAY
    private var editing = false

    private lateinit var rootBg: LinearLayout
    private lateinit var titleText: TextView
    private lateinit var themeBtn: TextView
    private lateinit var editBtn: TextView
    private lateinit var readView: TextView
    private lateinit var editView: EditText
    private lateinit var scrollContainer: ScrollView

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
                Toast.makeText(this@ArtefactDocReaderActivity, "ডকুমেন্ট পাওয়া যায়নি", Toast.LENGTH_LONG).show()
                finish()
                return@launch
            }
            doc = loaded
            docFile = File(loaded.filePath)
            titleText.text = loaded.title
            rawText = ArtefactPdfEngine.readTextFile(docFile!!, loaded.format)
            store.updateReadingProgress(loaded.id, 0, 1)
            renderContent()
        }
    }

    private fun buildUi() {
        LiquidGlass.applySystemChrome(this)
        rootBg = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(themeMode.bgColor)
        }

        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = LiquidGlass.dock(this@ArtefactDocReaderActivity, cornerRadiusDp = 24f)
            setPadding(dp(8), dp(7), dp(8), dp(7))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(dp(10), dp(10), dp(10), dp(6)) }
        }
        topBar.addView(chipBtn("‹") { finish() })
        titleText = TextView(this).apply {
            text = "ডকুমেন্ট"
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
        topBar.addView(
            LiquidGlass.vectorIconButton(
                this, SwadhyayIcons.IconKind.SEARCH, tintColor = AppColors.ivory, accentColor = Candy.Sky, filled = false, sizeDp = 34, iconSizeDp = 17f
            ) { showSearchDialog() }.apply {
                (layoutParams as? LinearLayout.LayoutParams)?.marginEnd = dp(5)
            }
        )
        themeBtn = chipBtn(themeMode.label) { cycleTheme() }
        topBar.addView(themeBtn)
        editBtn = chipBtn("এডিট") { toggleEditMode() }
        topBar.addView(editBtn)
        rootBg.addView(topBar)

        scrollContainer = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
            )
            setPadding(dp(18), dp(16), dp(18), dp(24))
        }
        readView = TextView(this).apply {
            setTextIsSelectable(true)
            setLineSpacing(dp(5).toFloat(), 1.18f)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, fontSizeSp)
            setTextColor(themeMode.textColor)
        }
        editView = EditText(this).apply {
            visibility = View.GONE
            setTextColor(themeMode.textColor)
            setBackgroundColor(themeMode.bgColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, fontSizeSp)
            gravity = Gravity.TOP
            minLines = 16
        }
        val bodyStack = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        bodyStack.addView(readView)
        bodyStack.addView(editView)
        scrollContainer.addView(bodyStack)
        rootBg.addView(scrollContainer)

        val bottomBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(7), dp(8), dp(7))
        }
        bottomBar.addView(chipBtn("A−") {
            fontSizeSp = (fontSizeSp - 1.5f).coerceIn(11f, 28f)
            ArtefactEnvironment.setDocFontSp(this, fontSizeSp)
            readView.setTextSize(TypedValue.COMPLEX_UNIT_SP, fontSizeSp)
            editView.setTextSize(TypedValue.COMPLEX_UNIT_SP, fontSizeSp)
        })
        bottomBar.addView(chipBtn("A+") {
            fontSizeSp = (fontSizeSp + 1.5f).coerceIn(11f, 28f)
            ArtefactEnvironment.setDocFontSp(this, fontSizeSp)
            readView.setTextSize(TypedValue.COMPLEX_UNIT_SP, fontSizeSp)
            editView.setTextSize(TypedValue.COMPLEX_UNIT_SP, fontSizeSp)
        })
        bottomBar.addView(chipBtn("PDF বানান") { exportAsPdf() })
        bottomBar.addView(chipBtn("শেয়ার") { shareDoc() })
        val bottomScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            background = LiquidGlass.dock(this@ArtefactDocReaderActivity, cornerRadiusDp = 26f)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(dp(10), dp(4), dp(10), dp(10)) }
            addView(bottomBar)
        }
        rootBg.addView(bottomScroll)

        setContentView(rootBg)
    }

    private fun chipBtn(label: String, onClick: () -> Unit): TextView = TextView(this).apply {
        text = label
        setTextColor(AppColors.ivory)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        typeface = Typeface.DEFAULT_BOLD
        setPadding(dp(11), dp(7), dp(11), dp(7))
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { marginEnd = dp(5) }
        background = LiquidGlass.pill(this@ArtefactDocReaderActivity, Candy.Sky, filled = false, cornerRadiusDp = 16f)
        LiquidGlass.attachPressFeedback(this)
        setOnClickListener { onClick() }
    }

    private fun cycleTheme() {
        themeMode = when (themeMode) {
            ArtefactReadingTheme.NIGHT -> ArtefactReadingTheme.SEPIA
            ArtefactReadingTheme.SEPIA -> ArtefactReadingTheme.DAY
            ArtefactReadingTheme.DAY -> ArtefactReadingTheme.NIGHT
        }
        rootBg.setBackgroundColor(themeMode.bgColor)
        readView.setTextColor(themeMode.textColor)
        editView.setTextColor(themeMode.textColor)
        editView.setBackgroundColor(themeMode.bgColor)
        themeBtn.text = themeMode.label
    }

    private fun toggleEditMode() {
        val d = doc ?: return
        if (d.format == ArtefactDocFormat.DOCX || d.format == ArtefactDocFormat.HTML) {
            Toast.makeText(this, "DOCX/HTML এখানে read-only — PDF হিসেবে এক্সপোর্ট করতে পারবেন", Toast.LENGTH_SHORT).show()
            return
        }
        if (!editing) {
            editing = true
            editView.setText(rawText)
            readView.visibility = View.GONE
            editView.visibility = View.VISIBLE
            editBtn.text = "সংরক্ষণ"
        } else {
            val updated = editView.text.toString()
            editing = false
            rawText = updated
            editView.visibility = View.GONE
            readView.visibility = View.VISIBLE
            editBtn.text = "এডিট"
            lifecycleScope.launch {
                withContext(Dispatchers.IO) { docFile?.writeText(updated, Charsets.UTF_8) }
                renderContent()
                Toast.makeText(this@ArtefactDocReaderActivity, "পরিবর্তন সংরক্ষিত হয়েছে", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun renderContent() {
        val d = doc ?: return
        val rendered: CharSequence = if (d.format == ArtefactDocFormat.MD) {
            Html.fromHtml(markdownToHtml(rawText), Html.FROM_HTML_MODE_LEGACY)
        } else {
            rawText
        }
        val q = searchQuery.trim()
        if (q.isEmpty()) {
            readView.text = rendered
            return
        }
        val ssb = SpannableStringBuilder(rendered)
        val lower = ssb.toString().lowercase()
        val target = q.lowercase()
        var idx = 0
        var hits = 0
        while (idx >= 0) {
            idx = lower.indexOf(target, idx)
            if (idx >= 0) {
                ssb.setSpan(
                    BackgroundColorSpan(0x99F0C26A.toInt()),
                    idx,
                    idx + target.length,
                    Spannable.SPAN_EXCLUSIVE_EXCLUSIVE
                )
                hits++
                idx += target.length
            }
        }
        readView.text = ssb
        Toast.makeText(this, "$hits টি মিল পাওয়া গেছে", Toast.LENGTH_SHORT).show()
    }

    private fun markdownToHtml(md: String): String = buildString {
        md.lines().forEach { line ->
            val esc = line
                .replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace(Regex("\\*\\*(.+?)\\*\\*"), "<b>$1</b>")
                .replace(Regex("\\*(.+?)\\*"), "<i>$1</i>")
            when {
                esc.startsWith("### ") -> append("<h3>${esc.drop(4)}</h3>")
                esc.startsWith("## ") -> append("<h2>${esc.drop(3)}</h2>")
                esc.startsWith("# ") -> append("<h1>${esc.drop(2)}</h1>")
                esc.startsWith("- ") || esc.startsWith("* ") -> append("• ${esc.drop(2)}<br/>")
                esc.startsWith("> ") -> append("<blockquote><i>${esc.drop(2)}</i></blockquote>")
                esc.isBlank() -> append("<br/>")
                else -> append("$esc<br/>")
            }
        }
    }

    private fun showSearchDialog() {
        val input = EditText(this).apply {
            hint = "শব্দ খুঁজুন…"
            setText(searchQuery)
        }
        AlertDialog.Builder(this)
            .setTitle("ডকুমেন্টে অনুসন্ধান")
            .setView(input)
            .setPositiveButton("খুঁজুন") { _, _ ->
                searchQuery = input.text.toString()
                renderContent()
            }
            .setNeutralButton("মুছুন") { _, _ ->
                searchQuery = ""
                renderContent()
            }
            .setNegativeButton("বাতিল", null)
            .show()
    }

    private fun exportAsPdf() {
        val d = doc ?: return
        lifecycleScope.launch {
            Toast.makeText(this@ArtefactDocReaderActivity, "PDF তৈরি হচ্ছে…", Toast.LENGTH_SHORT).show()
            val outFile = File(store.docsDir, "docpdf_${UUID.randomUUID().toString().take(8)}.pdf")
            val body = if (editing) editView.text.toString() else rawText
            ArtefactPdfEngine.textToPdf(d.title, body, outFile)
                .onSuccess {
                    store.registerGeneratedFile(
                        file = outFile,
                        title = "${d.title} (PDF)",
                        author = d.author,
                        shelfId = d.shelfId,
                        format = ArtefactDocFormat.PDF,
                        sourceLabel = "Artefact Export"
                    )
                    Toast.makeText(this@ArtefactDocReaderActivity, "PDF শেল্ফে সংরক্ষিত!", Toast.LENGTH_LONG).show()
                }
                .onFailure {
                    Toast.makeText(this@ArtefactDocReaderActivity, "ব্যর্থ: ${it.message}", Toast.LENGTH_LONG).show()
                }
        }
    }

    private fun shareDoc() {
        val file = docFile ?: return
        runCatching {
            val uri = store.getShareableUri(file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "*/*"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(Intent.createChooser(intent, "শেয়ার করুন"))
        }.onFailure {
            Toast.makeText(this, "শেয়ার করা যায়নি", Toast.LENGTH_SHORT).show()
        }
    }

    companion object {
        const val EXTRA_DOC_ID = "extra_artefact_doc_id"
    }
}
