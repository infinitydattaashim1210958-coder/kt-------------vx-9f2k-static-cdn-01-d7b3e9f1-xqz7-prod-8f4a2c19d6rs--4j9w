package com.kyronix.swadhyaa.presentation.artefact

import android.Manifest
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Typeface
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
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
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.kyronix.swadhyaa.data.artefact.ArtefactDeskNote
import com.kyronix.swadhyaa.data.artefact.ArtefactDocFormat
import com.kyronix.swadhyaa.data.artefact.ArtefactLibraryStore
import com.kyronix.swadhyaa.data.artefact.ArtefactPdfEngine
import com.kyronix.swadhyaa.data.artefact.ArtefactPhotoNote
import com.kyronix.swadhyaa.data.artefact.ArtefactVoiceMemo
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
 * Artefact Study Desk & Productivity Workspace:
 * 1. Quick Notes (create, pin, edit, search, export to PDF)
 * 2. Reading To-Do & Study Checklists
 * 3. Voice Memos with live amplitude waveform & playback
 * 4. Photo Notes with caption, rotate 90°, grayscale filter, and export to PDF
 */
class ArtefactDeskActivity : AppCompatActivity() {

    private enum class DeskTab(val label: String) {
        NOTES("নোটস"),
        TODOS("তালিকা"),
        VOICE("ভয়েস মেমো"),
        PHOTOS("ফটো নোট")
    }

    private val store by lazy { ArtefactLibraryStore.getInstance(applicationContext) }
    private val density by lazy { resources.displayMetrics.density }
    private fun dp(v: Int) = (v * density).toInt()

    private var currentTab = DeskTab.NOTES
    private lateinit var tabRow: LinearLayout
    private lateinit var content: LinearLayout

    // Voice recording state
    private var recorder: MediaRecorder? = null
    private var activeVoiceFile: File? = null
    private var activeRecordStart = 0L
    private var liveWaveformView: ArtefactWaveformView? = null
    private var recordHandler = Handler(Looper.getMainLooper())
    private var player: MediaPlayer? = null

    private val requestMicPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) startRecordingVoice() else Toast.makeText(this, "মাইক্রোফোন অনুমতি প্রয়োজন", Toast.LENGTH_SHORT).show()
        }

    private val pickPhotoForNote =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
            if (uri != null) savePhotoNoteFromUri(uri)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        intent.getStringExtra(EXTRA_INITIAL_TAB)?.let { key ->
            DeskTab.entries.firstOrNull { it.name.equals(key, ignoreCase = true) }?.let { currentTab = it }
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(android.graphics.Color.TRANSPARENT)
        }
        val header = LiquidGlass.headerBar(
            context = this,
            title = "Artefact স্টাডি ডেস্ক",
            subtitle = "নোট · টু-ডু · ভয়েস মেমো · ফটো নোট",
            onBack = { finish() }
        )

        tabRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(8), dp(6), dp(8), dp(6))
        }
        val tabStrip = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            background = LiquidGlass.dock(this@ArtefactDeskActivity, cornerRadiusDp = 24f)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(dp(12), dp(2), dp(12), dp(8)) }
            addView(tabRow)
        }

        val scroll = ScrollView(this).apply { clipToPadding = false }
        content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(8), dp(14), dp(24))
        }
        scroll.addView(content)

        if (LiquidGlass.isOpticalModeActive(this)) {
            val chromeCol = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                addView(header.apply { background = null })
                addView(tabStrip.apply { background = null })
            }
            setContentView(LiquidGlass.wrapWithFloatingHeader(this, chromeCol, scroll, content, topExtraOffsetDp = 136f))
        } else {
            root.addView(header)
            root.addView(tabStrip)
            root.addView(scroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
            setContentView(LiquidGlass.wrapWithBackdrop(this, root))
        }

        renderTabs()
        renderCurrentTab()
    }

    override fun onDestroy() {
        stopRecordingInternal()
        player?.release()
        player = null
        super.onDestroy()
    }

    private fun renderTabs() {
        tabRow.removeAllViews()
        DeskTab.entries.forEach { tab ->
            tabRow.addView(chipBtn(tab.label, tab == currentTab) {
                currentTab = tab
                renderTabs()
                renderCurrentTab()
            })
        }
    }

    private fun renderCurrentTab() {
        content.removeAllViews()
        when (currentTab) {
            DeskTab.NOTES -> renderNotes()
            DeskTab.TODOS -> renderTodos()
            DeskTab.VOICE -> renderVoiceMemos()
            DeskTab.PHOTOS -> renderPhotoNotes()
        }
    }

    private fun chipBtn(label: String, filled: Boolean, onClick: () -> Unit): TextView = TextView(this).apply {
        text = label
        setTextColor(if (filled) android.graphics.Color.WHITE else AppColors.ivory)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
        typeface = if (filled) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        setPadding(dp(13), dp(8), dp(13), dp(8))
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { marginEnd = dp(6) }
        background = LiquidGlass.pill(this@ArtefactDeskActivity, Candy.Sky, filled, cornerRadiusDp = 18f)
        LiquidGlass.attachPressFeedback(this)
        setOnClickListener { onClick() }
    }

    private fun card(block: LinearLayout.() -> Unit): LinearLayout =
        LiquidGlass.card(
            context = this,
            cornerRadiusDp = 20f,
            tintColor = AppColors.glassFill,
            rimColor = AppColors.glassRim,
            block = block
        )

    // ── Notes ──────────────────────────────────────────────────────────────────

    private fun renderNotes() {
        content.addView(chipBtn("+ নতুন নোট লিখুন", true) { showNoteEditor(null) })
        lifecycleScope.launch {
            val notes = store.getDeskNotes()
            if (notes.isEmpty()) {
                content.addView(emptyHint("কোনো নোট নেই। পড়ার সময় দ্রুত নোট লিখে রাখুন।"))
                return@launch
            }
            notes.forEach { n ->
                content.addView(card {
                    addView(TextView(this@ArtefactDeskActivity).apply {
                        text = (if (n.isPinned) "[পিন] " else "") + n.title.ifBlank { "শিরোনামহীন নোট" }
                        setTextColor(AppColors.goldBright)
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                        typeface = Typeface.DEFAULT_BOLD
                    })
                    addView(TextView(this@ArtefactDeskActivity).apply {
                        text = n.body.take(220)
                        setTextColor(AppColors.ivory)
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                        setPadding(0, dp(4), 0, dp(8))
                    })
                    val row = LinearLayout(this@ArtefactDeskActivity).apply { orientation = LinearLayout.HORIZONTAL }
                    row.addView(chipBtn("এডিট", false) { showNoteEditor(n) })
                    row.addView(chipBtn(if (n.isPinned) "আনপিন" else "পিন", false) {
                        lifecycleScope.launch {
                            store.saveDeskNote(n.copy(isPinned = !n.isPinned))
                            renderCurrentTab()
                        }
                    })
                    row.addView(chipBtn("PDF", false) {
                        lifecycleScope.launch {
                            val out = File(store.docsDir, "dnote_${UUID.randomUUID().toString().take(8)}.pdf")
                            ArtefactPdfEngine.textToPdf(n.title, n.body, out).onSuccess {
                                store.registerGeneratedFile(out, n.title, format = ArtefactDocFormat.PDF, sourceLabel = "Desk Note")
                                Toast.makeText(this@ArtefactDeskActivity, "PDF শেল্ফে সেভ হয়েছে!", Toast.LENGTH_SHORT).show()
                            }
                        }
                    })
                    row.addView(chipBtn("মুছুন", false) {
                        lifecycleScope.launch {
                            store.deleteDeskNote(n.id)
                            renderCurrentTab()
                        }
                    })
                    addView(row)
                })
            }
        }
    }

    private fun showNoteEditor(existing: ArtefactDeskNote?) {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(8), dp(12), dp(8))
        }
        val titleInput = EditText(this).apply {
            hint = "শিরোনাম"
            setText(existing?.title.orEmpty())
        }
        val bodyInput = EditText(this).apply {
            hint = "নোট লিখুন…"
            minLines = 6
            gravity = Gravity.TOP
            setText(existing?.body.orEmpty())
        }
        box.addView(titleInput)
        box.addView(bodyInput)

        AlertDialog.Builder(this)
            .setTitle(if (existing == null) "নতুন নোট" else "নোট সম্পাদনা")
            .setView(box)
            .setPositiveButton("সংরক্ষণ") { _, _ ->
                lifecycleScope.launch {
                    store.saveDeskNote(
                        ArtefactDeskNote(
                            id = existing?.id ?: 0L,
                            docId = existing?.docId,
                            title = titleInput.text.toString().ifBlank { "নোট" },
                            body = bodyInput.text.toString(),
                            isPinned = existing?.isPinned ?: false
                        )
                    )
                    renderCurrentTab()
                }
            }
            .setNegativeButton("বাতিল", null)
            .show()
    }

    // ── Todos ──────────────────────────────────────────────────────────────────

    private fun renderTodos() {
        val addRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(10))
        }
        val input = EditText(this).apply {
            hint = "পড়ার কাজ বা তালিকা লিখুন…"
            setTextColor(AppColors.ivory)
            setHintTextColor(AppColors.muted)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        addRow.addView(input)
        addRow.addView(chipBtn("+ যোগ", true) {
            val txt = input.text.toString().trim()
            if (txt.isEmpty()) return@chipBtn
            lifecycleScope.launch {
                store.addTodo("পড়ার তালিকা", txt)
                renderCurrentTab()
            }
        })
        content.addView(addRow)

        lifecycleScope.launch {
            val items = store.getTodos()
            if (items.isEmpty()) {
                content.addView(emptyHint("কোনো পড়ার তালিকা নেই।"))
                return@launch
            }
            items.forEach { item ->
                content.addView(card {
                    val row = LinearLayout(this@ArtefactDeskActivity).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                    }
                    val cb = CheckBox(this@ArtefactDeskActivity).apply {
                        isChecked = item.isDone
                        text = item.text
                        setTextColor(if (item.isDone) AppColors.muted else AppColors.ivory)
                        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                        setOnCheckedChangeListener { _, checked ->
                            lifecycleScope.launch {
                                store.toggleTodo(item.id, checked)
                                renderCurrentTab()
                            }
                        }
                    }
                    row.addView(cb)
                    row.addView(
                        LiquidGlass.vectorIconButton(
                            this@ArtefactDeskActivity, SwadhyayIcons.IconKind.CLOSE, tintColor = SwadhyayIcons.Hue.Rose, accentColor = SwadhyayIcons.Hue.Rose, filled = false, sizeDp = 32, iconSizeDp = 15f
                        ) {
                            lifecycleScope.launch {
                                store.deleteTodo(item.id)
                                renderCurrentTab()
                            }
                        }
                    )
                    addView(row)
                })
            }
        }
    }

    // ── Voice Memos ────────────────────────────────────────────────────────────

    private fun renderVoiceMemos() {
        val controls = card {
            val status = TextView(this@ArtefactDeskActivity).apply {
                text = if (recorder != null) "রেকর্ডিং চলছে…" else "ভয়েস নোট রেকর্ড করুন (ওয়েভফর্মসহ)"
                setTextColor(AppColors.goldBright)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            }
            val wave = ArtefactWaveformView(this@ArtefactDeskActivity).apply {
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(64)).apply {
                    topMargin = dp(8)
                    bottomMargin = dp(8)
                }
            }
            liveWaveformView = wave
            val row = LinearLayout(this@ArtefactDeskActivity).apply { orientation = LinearLayout.HORIZONTAL }
            row.addView(chipBtn(if (recorder == null) "রেকর্ড শুরু" else "থামুন ও সেভ", true) {
                if (recorder == null) {
                    if (ContextCompat.checkSelfPermission(this@ArtefactDeskActivity, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                        startRecordingVoice()
                    } else {
                        requestMicPermission.launch(Manifest.permission.RECORD_AUDIO)
                    }
                } else {
                    stopAndSaveVoiceMemo()
                }
            })
            addView(status)
            addView(wave)
            addView(row)
        }
        content.addView(controls)

        lifecycleScope.launch {
            val memos = store.getVoiceMemos()
            if (memos.isEmpty()) {
                content.addView(emptyHint("এখনো কোনো ভয়েস মেমো নেই।"))
                return@launch
            }
            memos.forEach { memo ->
                content.addView(card {
                    addView(TextView(this@ArtefactDeskActivity).apply {
                        text = "${memo.title} (${memo.durationMs / 1000}s)"
                        setTextColor(AppColors.ivory)
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                        typeface = Typeface.DEFAULT_BOLD
                    })
                    val wave = ArtefactWaveformView(this@ArtefactDeskActivity).apply {
                        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(40)).apply {
                            topMargin = dp(6)
                            bottomMargin = dp(6)
                        }
                        val amps = memo.waveformCsv.split(',').mapNotNull { it.toFloatOrNull() }
                        setSamples(if (amps.isEmpty()) listOf(0.2f, 0.5f, 0.3f, 0.7f, 0.4f) else amps)
                    }
                    addView(wave)
                    val row = LinearLayout(this@ArtefactDeskActivity).apply { orientation = LinearLayout.HORIZONTAL }
                    row.addView(chipBtn("শুনুন", false) { playVoiceMemo(memo) })
                    row.addView(chipBtn("মুছুন", false) {
                        lifecycleScope.launch {
                            store.deleteVoiceMemo(memo)
                            renderCurrentTab()
                        }
                    })
                    addView(row)
                })
            }
        }
    }

    private fun startRecordingVoice() {
        runCatching {
            val id = "voice_${UUID.randomUUID().toString().take(8)}"
            val out = File(store.voicesDir, "$id.m4a")
            val r = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(this)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            r.setAudioSource(MediaRecorder.AudioSource.MIC)
            r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            r.setOutputFile(out.absolutePath)
            r.prepare()
            r.start()
            recorder = r
            activeVoiceFile = out
            activeRecordStart = System.currentTimeMillis()
            liveWaveformView?.clear()
            pollAmplitude()
            renderCurrentTab()
        }.onFailure {
            Toast.makeText(this, "রেকর্ডিং শুরু হয়নি: ${it.message}", Toast.LENGTH_LONG).show()
            stopRecordingInternal()
        }
    }

    private fun pollAmplitude() {
        val r = recorder ?: return
        val amp = runCatching { r.maxAmplitude }.getOrDefault(0)
        liveWaveformView?.pushSample(amp / 32767f)
        recordHandler.postDelayed({ pollAmplitude() }, 120L)
    }

    private fun stopAndSaveVoiceMemo() {
        val file = activeVoiceFile
        val duration = (System.currentTimeMillis() - activeRecordStart).coerceAtLeast(1000L)
        val waveCsv = liveWaveformView?.exportCsv().orEmpty()
        stopRecordingInternal()
        if (file != null && file.exists()) {
            lifecycleScope.launch {
                store.saveVoiceMemo(
                    ArtefactVoiceMemo(
                        id = file.nameWithoutExtension,
                        title = "ভয়েস মেমো #${System.currentTimeMillis() % 1000}",
                        filePath = file.absolutePath,
                        durationMs = duration,
                        waveformCsv = waveCsv
                    )
                )
                Toast.makeText(this@ArtefactDeskActivity, "ভয়েস মেমো সংরক্ষিত!", Toast.LENGTH_SHORT).show()
                renderCurrentTab()
            }
        } else {
            renderCurrentTab()
        }
    }

    private fun stopRecordingInternal() {
        recordHandler.removeCallbacksAndMessages(null)
        recorder?.let { r ->
            runCatching { r.stop() }
            runCatching { r.release() }
        }
        recorder = null
    }

    private fun playVoiceMemo(memo: ArtefactVoiceMemo) {
        runCatching {
            player?.release()
            player = MediaPlayer().apply {
                setDataSource(memo.filePath)
                prepare()
                start()
            }
            Toast.makeText(this, "চলছে: ${memo.title}", Toast.LENGTH_SHORT).show()
        }.onFailure {
            Toast.makeText(this, "প্লেব্যাক ব্যর্থ", Toast.LENGTH_SHORT).show()
        }
    }

    // ── Photo Notes ────────────────────────────────────────────────────────────

    private fun renderPhotoNotes() {
        content.addView(chipBtn("+ ফটো নোট যোগ করুন", true) {
            pickPhotoForNote.launch(arrayOf("image/*"))
        })
        lifecycleScope.launch {
            val photos = store.getPhotoNotes()
            if (photos.isEmpty()) {
                content.addView(emptyHint("কোনো ফটো নোট নেই। বইয়ের পাতার ছবি বা স্ক্যান রেখে দিন।"))
                return@launch
            }
            photos.forEach { p ->
                content.addView(card {
                    val img = ImageView(this@ArtefactDeskActivity).apply {
                        adjustViewBounds = true
                        maxHeight = dp(220)
                        setImageBitmap(BitmapFactory.decodeFile(p.filePath))
                        rotation = p.rotationDeg.toFloat()
                        if (p.grayscale) {
                            colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) })
                        }
                    }
                    addView(img)
                    addView(TextView(this@ArtefactDeskActivity).apply {
                        text = p.title + if (p.caption.isNotBlank()) " — ${p.caption}" else ""
                        setTextColor(AppColors.ivory)
                        setPadding(0, dp(6), 0, dp(6))
                    })
                    val row = LinearLayout(this@ArtefactDeskActivity).apply { orientation = LinearLayout.HORIZONTAL }
                    row.addView(chipBtn("⟳ ঘোরান", false) {
                        lifecycleScope.launch {
                            store.savePhotoNote(p.copy(rotationDeg = (p.rotationDeg + 90) % 360))
                            renderCurrentTab()
                        }
                    })
                    row.addView(chipBtn(if (p.grayscale) "রঙিন" else "B&W", false) {
                        lifecycleScope.launch {
                            store.savePhotoNote(p.copy(grayscale = !p.grayscale))
                            renderCurrentTab()
                        }
                    })
                    row.addView(chipBtn("PDF", false) {
                        lifecycleScope.launch {
                            val out = File(store.docsDir, "photo_${UUID.randomUUID().toString().take(8)}.pdf")
                            ArtefactPdfEngine.imagesToPdf(listOf(File(p.filePath)), out, p.grayscale).onSuccess {
                                store.registerGeneratedFile(out, p.title, format = ArtefactDocFormat.PDF, sourceLabel = "Photo Note")
                                Toast.makeText(this@ArtefactDeskActivity, "PDF শেল্ফে সেভ হয়েছে!", Toast.LENGTH_SHORT).show()
                            }
                        }
                    })
                    row.addView(chipBtn("মুছুন", false) {
                        lifecycleScope.launch {
                            store.deletePhotoNote(p)
                            renderCurrentTab()
                        }
                    })
                    addView(row)
                })
            }
        }
    }

    private fun savePhotoNoteFromUri(uri: Uri) {
        lifecycleScope.launch {
            val id = "photo_${UUID.randomUUID().toString().take(8)}"
            val dest = File(store.photosDir, "$id.jpg")
            withContext(Dispatchers.IO) {
                contentResolver.openInputStream(uri)?.use { input ->
                    dest.outputStream().use { output -> input.copyTo(output) }
                }
            }
            if (!dest.exists()) return@launch
            val captionInput = EditText(this@ArtefactDeskActivity).apply { hint = "ক্যাপশন লিখুন (ঐচ্ছিক)" }
            AlertDialog.Builder(this@ArtefactDeskActivity)
                .setTitle("ফটো নোটের বিবরণ")
                .setView(captionInput)
                .setPositiveButton("সংরক্ষণ") { _, _ ->
                    lifecycleScope.launch {
                        store.savePhotoNote(
                            ArtefactPhotoNote(
                                id = id,
                                title = "ফটো নোট",
                                caption = captionInput.text.toString().trim(),
                                filePath = dest.absolutePath
                            )
                        )
                        renderCurrentTab()
                    }
                }
                .setNegativeButton("বাদ", null)
                .show()
        }
    }

    private fun emptyHint(msg: String): TextView = TextView(this).apply {
        text = msg
        setTextColor(AppColors.muted)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        setPadding(0, dp(16), 0, dp(16))
    }

    companion object {
        const val EXTRA_INITIAL_TAB = "extra_desk_initial_tab"
    }
}
