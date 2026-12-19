package com.kyronix.swadhyaa.presentation.artefact

import android.content.Intent
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.kyronix.swadhyaa.data.artefact.ArtefactDocFormat
import com.kyronix.swadhyaa.data.artefact.ArtefactDocument
import com.kyronix.swadhyaa.data.artefact.ArtefactLibraryStore
import com.kyronix.swadhyaa.data.artefact.ArtefactPdfEngine
import com.kyronix.swadhyaa.ui.glass.Candy
import com.kyronix.swadhyaa.ui.glass.LiquidGlass
import com.kyronix.swadhyaa.ui.theme.AppColors
import com.kyronix.swadhyaa.ui.theme.GlowBox
import kotlinx.coroutines.launch
import java.io.File

/**
 * Floating glass-style Quick Preview card overlay inspired by Artefact:
 * Opens external ACTION_VIEW PDF/TXT/MD/CSV/DOCX files directly from other
 * apps (WhatsApp, Gmail, Files) without losing context, with one-tap import
 * into Swadhyay's offline Digital Library Shelf or full reader launch.
 */
class ArtefactQuickPreviewActivity : AppCompatActivity() {

    private val store by lazy { ArtefactLibraryStore.getInstance(applicationContext) }
    private val density by lazy { resources.displayMetrics.density }
    private fun dp(v: Int) = (v * density).toInt()

    private var importedDoc: ArtefactDocument? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val incomingUri: Uri? = intent?.data

        val backdrop = FrameLayout(this).apply {
            setBackgroundColor(0xAA000000.toInt())
            setPadding(dp(20), dp(36), dp(20), dp(36))
            setOnClickListener { finish() }
        }
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(20), dp(20), dp(18))
            isClickable = true
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER
            )
            background = LiquidGlass.dock(this@ArtefactQuickPreviewActivity, cornerRadiusDp = 28f, accentColor = Candy.Sky)
        }
        val header = TextView(this).apply {
            text = "Artefact কুইক প্রিভিউ"
            setTextColor(AppColors.goldBright)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        }
        val title = TextView(this).apply {
            text = "লোড হচ্ছে…"
            setTextColor(AppColors.ivory)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, dp(4), 0, dp(8))
        }
        val previewImage = ImageView(this).apply {
            adjustViewBounds = true
            maxHeight = dp(320)
            visibility = android.view.View.GONE
        }
        val previewText = TextView(this).apply {
            setTextColor(AppColors.ivory)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            maxLines = 12
            setPadding(0, dp(6), 0, dp(10))
        }
        val btnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
            setPadding(0, dp(10), 0, 0)
        }
        val closeBtn = actionBtn("বন্ধ", false) { finish() }
        val openBtn = actionBtn("পূর্ণ রিডারে খুলুন", true) {
            val d = importedDoc ?: return@actionBtn
            val target = if (d.format == ArtefactDocFormat.PDF) {
                ArtefactPdfReaderActivity::class.java
            } else {
                ArtefactDocReaderActivity::class.java
            }
            startActivity(
                Intent(this, target).putExtra(ArtefactPdfReaderActivity.EXTRA_DOC_ID, d.id)
            )
            finish()
        }
        btnRow.addView(closeBtn)
        btnRow.addView(openBtn)

        card.addView(header)
        card.addView(title)
        card.addView(previewImage)
        card.addView(previewText)
        card.addView(btnRow)
        backdrop.addView(card)
        setContentView(backdrop)

        if (incomingUri == null) {
            title.text = "কোনো ফাইল পাওয়া যায়নি"
            return
        }

        lifecycleScope.launch {
            store.importFromUri(incomingUri, sourceLabel = "Quick Preview")
                .onSuccess { d ->
                    importedDoc = d
                    title.text = "${d.title} (${d.format.badge})"
                    if (d.format == ArtefactDocFormat.PDF) {
                        val bmp = ArtefactPdfEngine.renderThumbnail(File(d.filePath), 0, 640)
                        if (bmp != null) {
                            previewImage.visibility = android.view.View.VISIBLE
                            previewImage.setImageBitmap(bmp)
                        }
                        previewText.text = "${d.pageCount} পৃষ্ঠা • ${ArtefactPdfEngine.formatBytes(d.sizeBytes)} • লাইব্রেরি শেল্ফে সংরক্ষিত"
                    } else {
                        val snippet = ArtefactPdfEngine.readTextFile(File(d.filePath), d.format).take(700)
                        previewText.text = snippet.ifBlank { "ফাইলটি শেল্ফে সংরক্ষিত হয়েছে।" }
                    }
                }
                .onFailure { e ->
                    title.text = "প্রিভিউ ব্যর্থ"
                    previewText.text = e.message ?: "ফাইল পড়া যায়নি"
                    Toast.makeText(this@ArtefactQuickPreviewActivity, "ফাইল পড়া যায়নি", Toast.LENGTH_SHORT).show()
                }
        }
    }

    private fun actionBtn(label: String, primary: Boolean, onClick: () -> Unit): TextView = TextView(this).apply {
        text = label
        setTextColor(if (primary) android.graphics.Color.WHITE else AppColors.ivory)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        typeface = if (primary) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        setPadding(dp(16), dp(10), dp(16), dp(10))
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { marginStart = dp(8) }
        background = LiquidGlass.pill(this@ArtefactQuickPreviewActivity, Candy.Sky, filled = primary, cornerRadiusDp = 20f)
        LiquidGlass.attachPressFeedback(this)
        setOnClickListener { onClick() }
    }
}
