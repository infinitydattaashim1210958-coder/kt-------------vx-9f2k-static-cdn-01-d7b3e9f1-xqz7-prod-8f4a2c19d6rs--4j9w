package com.kyronix.swadhyaa.presentation.artefact

import android.content.Intent
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.kyronix.swadhyaa.data.artefact.ArtefactDocFormat
import com.kyronix.swadhyaa.data.artefact.ArtefactDocument
import com.kyronix.swadhyaa.data.artefact.ArtefactEnvironment
import com.kyronix.swadhyaa.data.artefact.ArtefactLibraryStore
import com.kyronix.swadhyaa.ui.glass.Candy
import com.kyronix.swadhyaa.ui.glass.LiquidGlass
import com.kyronix.swadhyaa.ui.theme.AppColors
import kotlinx.coroutines.launch

/**
 * Inbound ACTION_VIEW / ACTION_SEND Quick Preview for PDFs and plain-text documents.
 * Validates MIME type and PDF header via SAF without duplicating PDFs unnecessarily
 * and without any Kotlin/PDFBox parsing fallback.
 */
class ArtefactQuickPreviewActivity : AppCompatActivity() {

    private val store by lazy { ArtefactLibraryStore.getInstance(applicationContext) }
    private val density by lazy { resources.displayMetrics.density }
    private fun dp(v: Int) = (v * density).toInt()

    private var registeredDoc: ArtefactDocument? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val incomingUri: Uri? = intent?.data ?: intent?.getParcelableExtra(Intent.EXTRA_STREAM)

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
            text = "Dockyard Reader · Quick Open"
            setTextColor(AppColors.goldBright)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        }
        val title = TextView(this).apply {
            text = "Opening…"
            setTextColor(AppColors.ivory)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, dp(4), 0, dp(8))
        }
        val previewText = TextView(this).apply {
            setTextColor(AppColors.ivory)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            maxLines = 10
            setPadding(0, dp(6), 0, dp(10))
        }
        val btnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
            setPadding(0, dp(10), 0, 0)
        }
        btnRow.addView(actionBtn("Close", false) { finish() })
        btnRow.addView(actionBtn("Open in Reader", true) {
            val d = registeredDoc ?: return@actionBtn
            val target = if (d.format == ArtefactDocFormat.PDF) {
                ArtefactPdfReaderActivity::class.java
            } else {
                ArtefactDocReaderActivity::class.java
            }
            startActivity(Intent(this, target).putExtra(ArtefactPdfReaderActivity.EXTRA_DOC_ID, d.id))
            finish()
        })

        card.addView(header)
        card.addView(title)
        card.addView(previewText)
        card.addView(btnRow)
        backdrop.addView(card)
        setContentView(backdrop)

        if (incomingUri == null) {
            title.text = "No document URI received"
            return
        }

        lifecycleScope.launch {
            val result = store.registerSafUriReference(
                uri = incomingUri,
                intentFlags = intent.flags,
                sourceLabel = "Shared / External"
            )
            result.onSuccess { d ->
                registeredDoc = d
                title.text = "${d.title} (${d.format.badge})"
                previewText.text = if (d.format == ArtefactDocFormat.PDF) {
                    val sizeLabel = if (d.sizeBytes > 0L) ArtefactEnvironment.formatBytes(d.sizeBytes) else "External URI"
                    "Valid PDF header verified · $sizeLabel\nLinked by URI (no unnecessary duplicate copy created)."
                } else {
                    val snippet = runCatching {
                        contentResolver.openInputStream(incomingUri)?.bufferedReader()?.use { it.readText().take(600) }
                    }.getOrNull().orEmpty()
                    snippet.ifBlank { "Document linked in your library." }
                }
            }.onFailure { e ->
                title.text = "Cannot open file"
                previewText.text = e.message ?: "Unsupported or invalid document."
                Toast.makeText(this@ArtefactQuickPreviewActivity, "Invalid or unreadable file", Toast.LENGTH_SHORT).show()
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
