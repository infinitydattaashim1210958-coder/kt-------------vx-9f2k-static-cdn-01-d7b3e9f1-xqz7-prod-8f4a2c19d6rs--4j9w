package com.kyronix.swadhyaa.presentation.reader

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.kyronix.swadhyaa.data.local.CoreDatabase
import com.kyronix.swadhyaa.data.local.entity.ScholarEntity
import com.kyronix.swadhyaa.data.prefs.SettingsRepository
import com.kyronix.swadhyaa.data.prefs.UserPrefs
import com.kyronix.swadhyaa.data.remote.MantraAudioResolver
import com.kyronix.swadhyaa.data.repository.BhashyaRepository
import com.kyronix.swadhyaa.data.repository.VedaRepository
import com.kyronix.swadhyaa.presentation.audio.AudioPlayerViewModel
import com.kyronix.swadhyaa.presentation.audio.MantraAudioPlayerView
import com.kyronix.swadhyaa.presentation.audio.MantraPlaybackState
import com.kyronix.swadhyaa.presentation.audio.MantraTextAnimView
import com.kyronix.swadhyaa.presentation.audio.currentRef
import com.kyronix.swadhyaa.presentation.audio.isListeningMode
import com.kyronix.swadhyaa.ui.gesture.attachSwipeNavigation
import com.kyronix.swadhyaa.ui.glass.LiquidGlass
import com.kyronix.swadhyaa.ui.theme.AppColors
import com.kyronix.swadhyaa.ui.theme.FontManager
import com.kyronix.swadhyaa.ui.theme.GlowBox
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

class ReaderActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_VEDA_ID = "veda_id"
        private val BG      get() = AppColors.bg
        private val SURFACE get() = AppColors.surface
        private val IVORY   get() = AppColors.ivory
        private val GOLD    get() = AppColors.gold
        private val SAFFRON get() = AppColors.saffron
        private val MUTED   get() = AppColors.muted
        private val VERMILION get() = AppColors.vermilion

        fun langDisplayName(lang: String) = when (lang.lowercase()) {
            "bengali"   -> "Bengali"
            "english"   -> "English"
            "gujarati"  -> "Gujarati"
            "hindi"     -> "Hindi"
            "marathi"   -> "Marathi"
            "sanskrit"  -> "Sanskrit"
            "kannada"   -> "Kannada"
            "tamil"     -> "Tamil"
            "telugu"    -> "Telugu"
            "odia"      -> "Odia"
            "punjabi"   -> "Punjabi"
            else        -> lang.replaceFirstChar { it.uppercase() }
        }
    }

    private val vedaId by lazy { intent.getIntExtra(EXTRA_VEDA_ID, 1) }

    private lateinit var vm: ReaderViewModel
    private lateinit var audioVm: AudioPlayerViewModel
    private lateinit var prefs: UserPrefs
    private lateinit var devanagariTypeface: Typeface
    private lateinit var banglaTypeface: Typeface

    // Audio: the mantra-recitation player + the in-app "glowing mantra"
    // overlay shown while Listening Mode auto-advances (see observe()).
    private lateinit var audioPlayerView: MantraAudioPlayerView
    private lateinit var mantraAnimOverlay: MantraTextAnimView
    private var lastAnimatedMantraRef: String? = null

    // View references
    private lateinit var titleBar: TextView
    private lateinit var vedaChips: LinearLayout
    private lateinit var jumpRow: LinearLayout
    private lateinit var sanskritText: TextView
    private lateinit var metaText: TextView
    private lateinit var statusText: TextView
    private lateinit var langTabRow: LinearLayout
    // NOTE (fix, 2026-09-11): there used to be a separate `bhashyaPanel`
    // container placed AFTER this whole list, so tapping a scholar showed
    // their content below every row instead of under the one you tapped
    // (reported bug: "কোনো ভাষ্যতে ক্লিক করলে... দেখাচ্ছে একদম ভাষ্য লিস্টের
    // নিচে"). Fixed by folding both into one accordion-style list: see
    // [renderScholarList] — the selected scholar's content is now inserted
    // right after their own row, inside this same container.
    private lateinit var scholarList: LinearLayout
    private lateinit var btnPrev: Button
    private lateinit var btnNext: Button

    private val density by lazy { resources.displayMetrics.density }
    private fun dp(v: Int) = (v * density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = UserPrefs(this)

        // Resolve fonts from user settings before UI is built
        val settings = runBlocking { SettingsRepository(this@ReaderActivity).settingsFlow.first() }
        devanagariTypeface = FontManager.devanagariTypeface(this, settings.devanagariFont)
        banglaTypeface = FontManager.banglaTypeface(this, settings.banglaFont)

        // Build ViewModel
        val db = CoreDatabase.getInstance(applicationContext)
        val vedaRepo = VedaRepository(db, applicationContext)
        val bhashyaRepo = BhashyaRepository(db)
        vm = ViewModelProvider(
            this,
            ReaderViewModel.Factory(vedaRepo, bhashyaRepo, applicationContext, vedaId)
        )[ReaderViewModel::class.java]
        audioVm = ViewModelProvider(
            this,
            AudioPlayerViewModel.Factory(applicationContext)
        )[AudioPlayerViewModel::class.java]

        val root = buildUi()
        root.attachSwipeNavigation(onSwipeLeft = { vm.next() }, onSwipeRight = { vm.prev() })
        setContentView(LiquidGlass.wrapWithBackdrop(this, root))

        audioPlayerView.bind(this, audioVm)
        audioPlayerView.onRequestLoad = {
            vm.state.value.current?.let { m ->
                audioPlayerView.currentMantraId = m.id
                audioVm.loadMantra(
                    mantraId       = m.id,
                    vedaId         = m.vedaId,
                    vedaCode       = m.vedaCode,
                    mantraRefId    = m.mantraRefId,
                    devanagariText = m.sanskrit,
                    displayLabel   = m.refLabel
                )
            }
        }

        observe()
    }

    override fun onStart() {
        super.onStart()
        // Service is already foreground+alive independent of this bind (see
        // MantraPlayerService kdoc) — this just gets us a direct reference
        // to call play()/seekTo()/etc. and to collect its state Flow.
        audioVm.bindService(this)
    }

    override fun onStop() {
        super.onStop()
        audioVm.unbindService(this)
    }

    // ── UI construction ───────────────────────────────────────────────────
    // (2026-09-24: made every box in this screen more compact — smaller
    // padding/margins throughout, and moved the prev/next nav row from the
    // bottom of the page to right above the mantra-text card, per request.)

    private fun buildUi(): ScrollView {
        val root = ScrollView(this).apply {
            setBackgroundColor(BG)
            setFillViewport(true)
        }
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(6), dp(12), dp(10))
        }

        // Header
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        header.addView(TextView(this).apply {
            text = "←"
            setTextColor(IVORY)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
            setPadding(dp(4), dp(4), dp(16), dp(4))
            setOnClickListener { finish() }
        })
        // Centered "Rigveda 1/1/1"-style reference title (the system
        // action bar with the app name is hidden for this screen — see
        // Theme.Swadhyay.NoBar in themes.xml).
        titleBar = TextView(this).apply {
            setTextColor(IVORY)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            typeface = FontManager.banglaBold(this@ReaderActivity)
            gravity = Gravity.CENTER
            text = "…"
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        header.addView(titleBar)
        // Invisible spacer, same width as the back arrow, keeps the title
        // visually centered.
        header.addView(View(this), LinearLayout.LayoutParams(dp(44), 1))
        col.addView(header)

        // Veda chips
        val vedaScroll = HorizontalScrollView(this).apply {
            setPadding(0, dp(4), 0, dp(3))
            isHorizontalScrollBarEnabled = false
        }
        vedaChips = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        vedaScroll.addView(vedaChips)
        col.addView(vedaScroll)

        // Jump chips
        jumpRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(2), 0, dp(4))
        }
        col.addView(jumpRow)

        // Prev / Next — moved here (was at the very bottom of the page
        // before) so it's immediately usable without scrolling past the
        // mantra text + audio player + bhashya section every time.
        val nav = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 0, 0, dp(6))
        }
        btnPrev = Button(this).apply {
            text = "← আগের মন্ত্র"
            setTextColor(SAFFRON)
            textSize = 13f
            // Material's default elevation/shadow fights visually with a
            // custom glow border, so both are switched off here.
            stateListAnimator = null
            elevation = 0f
            minHeight = dp(30)
            setPadding(dp(6), dp(4), dp(6), dp(4))
            setOnClickListener { vm.prev() }
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                .apply { marginEnd = dp(6) }
        }
        GlowBox.applyTo(btnPrev, GlowBox.chip(this, color = SAFFRON, cornerRadiusDp = 10f, filled = false))
        btnNext = Button(this).apply {
            text = "পরের মন্ত্র →"
            setTextColor(SAFFRON)
            textSize = 13f
            stateListAnimator = null
            elevation = 0f
            minHeight = dp(30)
            setPadding(dp(6), dp(4), dp(6), dp(4))
            setOnClickListener { vm.next() }
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                .apply { marginStart = dp(6) }
        }
        GlowBox.applyTo(btnNext, GlowBox.chip(this, color = SAFFRON, cornerRadiusDp = 10f, filled = false))
        nav.addView(btnPrev)
        nav.addView(btnNext)
        col.addView(nav)

        // Sanskrit mantra card — glowing border, replacing the old flat panel
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(10), dp(12), dp(10))
        }
        GlowBox.applyTo(card, GlowBox.panel(this, color = SAFFRON, fillColor = SURFACE))
        sanskritText = TextView(this).apply {
            setTextColor(SAFFRON)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 21f)
            gravity = Gravity.CENTER
            setLineSpacing(0f, 1.15f)
            typeface = devanagariTypeface
            text = "…"
        }
        metaText = TextView(this).apply {
            setTextColor(MUTED)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            gravity = Gravity.CENTER
            setPadding(0, dp(4), 0, 0)
        }
        card.addView(sanskritText)
        card.addView(metaText)
        col.addView(card)

        // Mantra recitation player — play/pause, seek, Reading↔Listening
        // Mode toggle. Streams directly (no download); Listening Mode
        // auto-advances through mantras and keeps this screen following
        // along (see observe()).
        audioPlayerView = MantraAudioPlayerView(this)
        GlowBox.applyTo(audioPlayerView, GlowBox.panel(this, color = GOLD, fillColor = SURFACE))
        col.addView(audioPlayerView, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(6) })

        // Hidden until Listening Mode actually starts advancing — the
        // in-app equivalent of the lock-screen glowing-mantra transition
        // (the OS lock screen itself only accepts title/subtitle/album-art
        // for the system media widget; see MantraArtGenerator).
        mantraAnimOverlay = MantraTextAnimView(this).apply { visibility = View.GONE }
        col.addView(mantraAnimOverlay, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(3) })

        statusText = TextView(this).apply {
            setTextColor(GOLD)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setPadding(0, dp(2), 0, dp(2))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            visibility = android.view.View.GONE
        }
        col.addView(statusText)

        // ── Bhashya section ───────────────────────────────────────────
        col.addView(sectionDivider())

        // Language tabs (horizontal scroll)
        val langScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            setPadding(0, dp(2), 0, dp(2))
        }
        langTabRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        langScroll.addView(langTabRow)
        col.addView(langScroll)

        // Scholar list — bhashya content for the selected scholar is inserted
        // INLINE inside this same container by renderScholarList(), directly
        // under that scholar's row. There is deliberately no separate panel
        // container below this one anymore (see field doc comment above).
        scholarList = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 0, 0, dp(2))
        }
        col.addView(scholarList)

        root.addView(col)
        return root
    }

    private fun sectionDivider() = TextView(this).apply {
        background = GlowBox.glowLine(SAFFRON)
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(2)
        ).apply { topMargin = dp(4); bottomMargin = dp(4) }
    }

    /**
     * The mantra text to show. core.db keeps two columns: `sanskrit_text`
     * (plain, no accent marks) and `sanskrit_swara` (same mantra WITH the
     * Vedic svara marks — udatta/anudatta/svarita). The reader used to show
     * only the plain column, which is why ॒ ॑ never appeared no matter which
     * font was chosen. Prefer the svara column; fall back to plain text if
     * it is empty or isn't Devanagari.
     */
    private fun mantraDisplayText(m: com.kyronix.swadhyaa.domain.model.MantraContent): String {
        val sw = m.sanskritSwara
        if (!sw.isNullOrBlank() && sw.any { it in '\u0900'..'\u097F' }) return sw
        return m.sanskrit
    }

    // ── Observation ───────────────────────────────────────────────────────

    private fun observe() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                vm.state.collect { s ->
                    if (s.loading) { statusText.visibility = android.view.View.VISIBLE; statusText.text = "লোড হচ্ছে…"; return@collect }
                    if (s.error != null) { statusText.visibility = android.view.View.VISIBLE; statusText.text = "Error: ${s.error}"; return@collect }
                    val m = s.current ?: return@collect

                    titleBar.text = m.refLabel
                    sanskritText.text = mantraDisplayText(m).ifBlank { "(text unavailable)" }
                    metaText.text = listOfNotNull(
                        m.devata?.takeIf { it.isNotBlank() }?.let { "দেবতা: $it" },
                        m.rishi?.takeIf { it.isNotBlank() }?.let { "ঋষি: $it" },
                        m.chhanda?.takeIf { it.isNotBlank() }?.let { "ছন্দ: $it" }
                    ).joinToString("  ·  ")
                    statusText.visibility = android.view.View.GONE

                    audioPlayerView.currentMantraId = m.id
                    audioPlayerView.audioAvailableForCurrent =
                        MantraAudioResolver.resolveUrl(m.vedaCode, m.mantraRefId) != null

                    renderVedaChips(s)
                    renderJump(s)
                    renderLangTabs(s)
                    renderScholarList(s) // also renders the selected scholar's content inline now

                    // Save continue position
                    prefs.saveContinue(
                        UserPrefs.ContinuePos(
                            kind = "veda",
                            corpusId = m.vedaId,
                            itemId = m.id,
                            label = m.refLabel
                        )
                    )
                }
            }
        }

        // Follow Listening Mode: when MantraPlayerService auto-advances to
        // the next mantra, bring the reading screen (text/meta/bhashya)
        // along with it, and drive the glowing-mantra overlay — otherwise
        // only the audio would move while the screen stayed behind.
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                audioVm.state.collect { audioState ->
                    val ref = audioState.currentRef
                    val listening = audioState.isListeningMode

                    if (listening && ref != null && ref.vedaId == vm.state.value.current?.vedaId) {
                        vm.jumpToId(ref.mantraId)
                    }

                    if (listening && ref != null && audioState is MantraPlaybackState.Playing) {
                        if (ref.mantraRefId != lastAnimatedMantraRef) {
                            lastAnimatedMantraRef = ref.mantraRefId
                            mantraAnimOverlay.visibility = View.VISIBLE
                            mantraAnimOverlay.showMantra(ref.devanagariText, ref.displayLabel)
                        }
                    } else if (lastAnimatedMantraRef != null) {
                        lastAnimatedMantraRef = null
                        mantraAnimOverlay.hideMantra { mantraAnimOverlay.visibility = View.GONE }
                    }
                }
            }
        }
    }

    // ── Veda chips ────────────────────────────────────────────────────────

    private fun renderVedaChips(s: ReaderUiState) {
        vedaChips.removeAllViews()
        val currentId = s.current?.vedaId
        s.vedas.forEach { v ->
            val selected = v.id == currentId
            val chip = TextView(this).apply {
                text = v.name
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                setPadding(dp(12), dp(6), dp(12), dp(6))
                setTextColor(if (selected) Color.WHITE else IVORY)
                setOnClickListener { vm.openVeda(v.id) }
            }
            GlowBox.applyTo(
                chip,
                GlowBox.chip(this, color = if (selected) SAFFRON else MUTED, filled = selected)
            )
            vedaChips.addView(chip, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = dp(6) })
        }
    }

    // ── Jump row ──────────────────────────────────────────────────────────

    private fun renderJump(s: ReaderUiState) {
        jumpRow.removeAllViews()
        val m = s.current ?: return
        addJump("MANDAL", "${m.level1 ?: "—"}", s.level1Options) { vm.jumpLevel1(it) }
        addJump("SUKTA",  "${m.level2 ?: "—"}", s.level2Options) { vm.jumpLevel2(it) }
        addJump("MANTRA", "${m.mantraNo ?: "—"}", s.mantraNoOptions) { vm.jumpMantraNo(it) }
    }

    private fun addJump(label: String, value: String, options: List<Int>, onPick: (Int) -> Unit) {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(8), dp(6), dp(8), dp(6))
            setOnClickListener {
                if (options.isEmpty()) return@setOnClickListener
                AlertDialog.Builder(this@ReaderActivity)
                    .setTitle(label)
                    .setItems(options.map { it.toString() }.toTypedArray()) { _, i -> onPick(options[i]) }
                    .show()
            }
        }
        GlowBox.applyTo(box, GlowBox.chip(this, color = SAFFRON, cornerRadiusDp = 10f, filled = false))
        box.addView(TextView(this).apply {
            text = label; setTextColor(MUTED)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 9f); gravity = Gravity.CENTER
        })
        box.addView(TextView(this).apply {
            text = value; setTextColor(IVORY)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            gravity = Gravity.CENTER; typeface = Typeface.DEFAULT_BOLD
        })
        jumpRow.addView(box, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            .apply { marginEnd = dp(4) })
    }

    // ── Language tabs ─────────────────────────────────────────────────────

    private fun renderLangTabs(s: ReaderUiState) {
        langTabRow.removeAllViews()
        if (s.availableLanguages.isEmpty()) {
            langTabRow.addView(TextView(this).apply {
                text = "এই মন্ত্রের কোনো ভাষ্য নেই"
                setTextColor(MUTED)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            })
            return
        }
        s.availableLanguages.forEach { lang ->
            val selected = lang == s.selectedLanguage
            val tab = TextView(this).apply {
                text = langDisplayName(lang)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                setPadding(dp(12), dp(6), dp(12), dp(6))
                setTextColor(if (selected) Color.WHITE else IVORY)
                typeface = if (selected) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                setOnClickListener { vm.selectLanguage(lang) }
            }
            GlowBox.applyTo(
                tab,
                GlowBox.chip(this, color = if (selected) SAFFRON else MUTED, filled = selected)
            )
            langTabRow.addView(tab, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = dp(6) })
        }
    }

    // ── Scholar list (accordion: content expands inline under its own row) ─

    private fun renderScholarList(s: ReaderUiState) {
        scholarList.removeAllViews()
        val scholars = s.scholarsByLang[s.selectedLanguage] ?: return
        scholars.forEach { scholar ->
            val isDownloaded = s.scholarDownloadStatus[scholar.id] == true
            val isSelected = scholar.id == s.selectedScholar?.id
            val suffix = if (isDownloaded) "" else " ↓"

            val row = TextView(this).apply {
                text = "${scholar.name}$suffix"
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                setPadding(dp(12), dp(8), dp(12), dp(8))
                setTextColor(if (isSelected) Color.WHITE else IVORY)
                setOnClickListener { vm.selectScholar(scholar) }
            }
            GlowBox.applyTo(
                row,
                GlowBox.chip(this, color = if (isSelected) GOLD else MUTED, cornerRadiusDp = 10f, filled = isSelected)
            )
            scholarList.addView(row, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(3) })

            // The fix: insert this scholar's content right here, between
            // their row and the next scholar's row — not after the loop.
            if (isSelected) {
                scholarList.addView(buildBhashyaContent(s, scholar))
            }
        }
    }

    // ── Bhashya content (built per-scholar, inserted inline above) ─────────

    private fun buildBhashyaContent(s: ReaderUiState, scholar: ScholarEntity): LinearLayout {
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(8), dp(4), dp(8), dp(6))
        }.also {
            GlowBox.applyTo(it, GlowBox.panel(this, color = GOLD, fillColor = SURFACE))
            it.layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(4) }
        }

        val isDownloaded = s.scholarDownloadStatus[scholar.id] == true

        if (!isDownloaded) {
            val sizeKb = scholar.packSizeBytes?.let { " (${it / 1024} KB" } ?: ""
            val entries = scholar.entryCount?.let { ", $it এন্ট্রি)" } ?: if (sizeKb.isNotEmpty()) ")" else ""
            container.addView(TextView(this).apply {
                text = "এই ভাষ্য ডাউনলোড করা হয়নি$sizeKb$entries"
                setTextColor(MUTED)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                setPadding(0, 0, 0, dp(8))
            })

            val progress = s.downloadProgress
            if (progress != null) {
                container.addView(TextView(this).apply {
                    text = "ডাউনলোড হচ্ছে… $progress"
                    setTextColor(GOLD)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                })
            } else {
                val btn = TextView(this).apply {
                    text = "ডাউনলোড করুন"
                    setTextColor(Color.WHITE)
                    setPadding(dp(16), dp(8), dp(16), dp(8))
                    gravity = Gravity.CENTER
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                    typeface = Typeface.DEFAULT_BOLD
                    setOnClickListener { vm.downloadScholar(scholar) }
                }
                GlowBox.applyTo(btn, GlowBox.chip(this, color = GOLD, cornerRadiusDp = 12f, filled = true))
                container.addView(btn, LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ))
            }
            return container
        }

        if (s.bhashyaLoading) {
            container.addView(TextView(this).apply {
                text = "ভাষ্য লোড হচ্ছে…"; setTextColor(MUTED)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                setPadding(0, dp(6), 0, 0)
            })
            return container
        }

        if (s.bhashyaError != null) {
            container.addView(TextView(this).apply {
                text = s.bhashyaError; setTextColor(VERMILION)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                setPadding(0, dp(6), 0, 0)
            })
            return container
        }

        if (s.bhashyaContent.isEmpty()) return container

        // Scholar name header + delete button
        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(4))
        }
        headerRow.addView(TextView(this).apply {
            text = scholar.name
            setTextColor(GOLD)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        headerRow.addView(TextView(this).apply {
            text = "এই ভাষ্য মুছুন"
            setTextColor(VERMILION)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setPadding(dp(8), dp(4), dp(8), dp(4))
            setOnClickListener {
                AlertDialog.Builder(this@ReaderActivity)
                    .setTitle("ভাষ্য মুছবেন?")
                    .setMessage("\"${scholar.name}\" এর ডাউনলোড করা ভাষ্য মুছে যাবে।")
                    .setPositiveButton("মুছুন") { _, _ -> vm.deleteScholar(scholar) }
                    .setNegativeButton("বাতিল", null)
                    .show()
            }
        })
        container.addView(headerRow)

        // Field-by-field content
        s.bhashyaContent.forEach { field ->
            container.addView(TextView(this).apply {
                text = field.label
                setTextColor(SAFFRON)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                typeface = Typeface.DEFAULT_BOLD
                setPadding(0, dp(4), 0, dp(2))
            })
            container.addView(TextView(this).apply {
                text = field.value
                setTextColor(IVORY)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                setLineSpacing(0f, 1.3f)
                typeface = banglaTypeface
            })
        }
        return container
    }
}
