package com.kyronix.swadhyaa.presentation.shell

import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.util.TypedValue
import android.view.Gravity
import android.widget.EditText
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.kyronix.swadhyaa.data.local.CoreDatabase
import com.kyronix.swadhyaa.data.local.RamayanaCoreDatabase
import com.kyronix.swadhyaa.data.prefs.SettingsRepository
import com.kyronix.swadhyaa.data.prefs.UserPrefs
import com.kyronix.swadhyaa.data.repository.SearchRepository
import com.kyronix.swadhyaa.data.repository.VedaRepository
import com.kyronix.swadhyaa.data.repository.LibraryRepository
import com.kyronix.swadhyaa.data.repository.LibraryBookInfo
import com.kyronix.swadhyaa.data.repository.LibraryBookStatus
import com.kyronix.swadhyaa.data.repository.LibraryBookWithStatus
import com.kyronix.swadhyaa.presentation.library.LibraryDbBookReaderActivity
import com.kyronix.swadhyaa.presentation.library.LibraryHtmlBookReaderActivity
import com.kyronix.swadhyaa.domain.model.VedaSummary
import com.kyronix.swadhyaa.presentation.mahabharata.MahabharataActivity
import com.kyronix.swadhyaa.presentation.agent.AgentActivity
import com.kyronix.swadhyaa.presentation.gita.GitaActivity
import com.kyronix.swadhyaa.presentation.ramayana.RamayanaActivity
import com.kyronix.swadhyaa.presentation.reader.ReaderActivity
import com.kyronix.swadhyaa.presentation.artefact.ArtefactDeskActivity
import com.kyronix.swadhyaa.presentation.artefact.ArtefactPdfToolsActivity
import com.kyronix.swadhyaa.presentation.artefact.DockyardActivity
import com.kyronix.swadhyaa.ui.theme.AppColors
import com.kyronix.swadhyaa.ui.theme.FontManager
import com.kyronix.swadhyaa.ui.glass.LiquidGlass
import com.kyronix.swadhyaa.ui.theme.GlowBox
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import android.os.Build
import android.widget.FrameLayout
import android.widget.ProgressBar
import androidx.core.content.FileProvider
import com.kyronix.swadhyaa.data.update.UpdateChecker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
/**
 * App shell: Home · Library · Bookmarks · Search · Settings
 * Implements M8 A–D foundation on one activity (phone-friendly).
 */
class ShellActivity : AppCompatActivity() {

    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { /* either way, continue */ }

    companion object {
        const val EXTRA_SHOW_UPDATE = "show_update"
    }

    private enum class Tab { HOME, LIBRARY, BOOKMARKS, SEARCH, SETTINGS }

    private lateinit var content: LinearLayout
    private lateinit var tabBar: LinearLayout
    private lateinit var prefs: UserPrefs
    private lateinit var settingsRepo: SettingsRepository
    private lateinit var vedaRepo: VedaRepository
    private lateinit var searchRepo: SearchRepository

    private var current = Tab.HOME
    private var searchJob: Job? = null
    private var renderJob: Job? = null
    private var settingsScreen: String? = null
    // ── Collapsible side drawer ───────────────────────────────────────────
    private var drawerScrim: View? = null
    private var drawerPanel: LinearLayout? = null
    private var drawerOpen = false
    // ── In-app update ─────────────────────────────────────────────────────
    private var updateCardContainer: android.widget.FrameLayout? = null

    private val density by lazy { resources.displayMetrics.density }
    private fun dp(v: Int) = (v * density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        prefs = UserPrefs(this)
        settingsRepo = SettingsRepository(this)
        val core = CoreDatabase.getInstance(this)
        val ram = RamayanaCoreDatabase.getInstance(this)
        vedaRepo = VedaRepository(core, applicationContext)
        searchRepo = SearchRepository(core, ram, applicationContext)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(android.graphics.Color.TRANSPARENT)
        }
        // Editorial top bar with upper-left collapsible hamburger toggle button
        val topHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = LiquidGlass.dock(this@ShellActivity, cornerRadiusDp = 18f)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(dp(12), dp(8), dp(12), dp(4)) }
        }
        val menuBtn = TextView(this).apply {
            text = "☰"
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
            setTextColor(AppColors.ivory)
            background = LiquidGlass.pill(this@ShellActivity, AppColors.gold, filled = false, cornerRadiusDp = 10f)
            layoutParams = LinearLayout.LayoutParams(dp(42), dp(42)).apply { marginEnd = dp(12) }
            contentDescription = "Open navigation menu"
            LiquidGlass.attachPressFeedback(this)
            setOnClickListener { toggleDrawer() }
        }
        topHeader.addView(menuBtn)
        topHeader.addView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            addView(TextView(this@ShellActivity).apply {
                text = "স্বাধ্যায়"
                setTextColor(AppColors.ivory)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 19f)
                typeface = Typeface.DEFAULT_BOLD
            })
            addView(TextView(this@ShellActivity).apply {
                text = "Swadhyay · Dockyard"
                setTextColor(AppColors.muted)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            })
        })
        topHeader.addView(
            LiquidGlass.pillButton(
                context = this,
                label = "⚓ Dockyard",
                filled = true,
                accentColor = AppColors.primaryTerracotta,
                textSizeSp = 11.5f
            ) {
                startActivity(Intent(this@ShellActivity, DockyardActivity::class.java))
            }
        )
        val scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
            )
            clipToPadding = false
        }
        content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(12))
        }
        scroll.addView(content)
        tabBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = LiquidGlass.dock(this@ShellActivity, cornerRadiusDp = 26f)
            setPadding(dp(6), dp(6), dp(6), dp(6))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                setMargins(dp(12), dp(6), dp(12), dp(12))
            }
        }
        root.addView(topHeader)
        root.addView(scroll)
        root.addView(tabBar)

        val backdropRoot = LiquidGlass.wrapWithBackdrop(this, root)
        attachCollapsibleDrawer(backdropRoot)
        setContentView(backdropRoot)

        buildTabs()
        show(Tab.HOME)
        justCreated = true
    }

    private fun attachCollapsibleDrawer(host: FrameLayout) {
        val scrim = View(this).apply {
            setBackgroundColor(Color.argb(120, 28, 26, 22))
            visibility = View.GONE
            alpha = 0f
            setOnClickListener { closeDrawer() }
        }
        val panelWidth = (resources.displayMetrics.widthPixels * 0.78f).toInt().coerceIn(dp(248), dp(312))
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#FAF8F3"))
            elevation = dp(16).toFloat()
            visibility = View.GONE
            translationX = -panelWidth.toFloat()
            isClickable = true
        }
        // Drawer header
        panel.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(18), dp(22), dp(14), dp(16))
            setBackgroundColor(Color.parseColor("#F1ECE1"))
            addView(LinearLayout(this@ShellActivity).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                addView(TextView(this@ShellActivity).apply {
                    text = "Swadhyay"
                    setTextColor(AppColors.ivory)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
                    typeface = Typeface.DEFAULT_BOLD
                })
                addView(TextView(this@ShellActivity).apply {
                    text = "স্বাধ্যায় · অফলাইন ওয়ার্কস্পেস"
                    setTextColor(AppColors.muted)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                })
            })
            addView(TextView(this@ShellActivity).apply {
                text = "✕"
                gravity = Gravity.CENTER
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
                setTextColor(AppColors.muted)
                layoutParams = LinearLayout.LayoutParams(dp(40), dp(40))
                setOnClickListener { closeDrawer() }
            })
        })

        val drawerScroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        val list = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(12), dp(12), dp(20))
        }
        drawerScroll.addView(list)
        panel.addView(drawerScroll)

        fun addGroupLabel(label: String) {
            list.addView(TextView(this).apply {
                text = label
                setTextColor(AppColors.muted)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                typeface = Typeface.DEFAULT_BOLD
                setPadding(dp(10), dp(12), dp(10), dp(4))
            })
        }

        fun addItem(icon: String, label: String, highlight: Boolean = false, onClick: () -> Unit) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(12), dp(12), dp(12), dp(12))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(4) }
                if (highlight) {
                    background = android.graphics.drawable.GradientDrawable().apply {
                        cornerRadius = dp(10).toFloat()
                        setColor(Color.parseColor("#F5E8DF"))
                        setStroke(dp(1), Color.parseColor("#E3C2AD"))
                    }
                }
                addView(TextView(this@ShellActivity).apply {
                    text = icon
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
                    setPadding(0, 0, dp(12), 0)
                })
                addView(TextView(this@ShellActivity).apply {
                    text = label
                    setTextColor(if (highlight) AppColors.primaryTerracotta else AppColors.ivory)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f)
                    typeface = if (highlight) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                })
                setOnClickListener {
                    closeDrawer()
                    onClick()
                }
            }
            list.addView(row)
        }

        addGroupLabel("ডকুমেন্ট ও পিডিএফ প্ল্যাটফর্ম")
        addItem("⚓", "ডকইয়ার্ড (Dockyard)", highlight = true) {
            startActivity(Intent(this, DockyardActivity::class.java))
        }
        addItem("🛠", "Artefact PDF টুলস") {
            startActivity(Intent(this, ArtefactPdfToolsActivity::class.java))
        }
        addItem("📝", "Artefact স্টাডি ডেস্ক") {
            startActivity(Intent(this, ArtefactDeskActivity::class.java))
        }

        addGroupLabel("স্বাধ্যায় নেভিগেশন")
        addItem("🏠", "হোম") { show(Tab.HOME) }
        addItem("📚", "লাইব্রেরি") { show(Tab.LIBRARY) }
        addItem("🔖", "বুকমার্ক") { show(Tab.BOOKMARKS) }
        addItem("🔍", "খুঁজুন") { show(Tab.SEARCH) }
        addItem("⚙️", "সেটিংস") { show(Tab.SETTINGS) }

        addGroupLabel("শাস্ত্র")
        addItem("✦", "শাস্ত্র-সহায়ক") { startActivity(Intent(this, AgentActivity::class.java)) }
        addItem("🕉", "বেদ") {
            val vedaId = homeVedaSummaries.firstOrNull()?.id ?: 1
            startActivity(Intent(this, ReaderActivity::class.java).putExtra(ReaderActivity.EXTRA_VEDA_ID, vedaId))
        }
        addItem("🏹", "রামায়ণ") { startActivity(Intent(this, RamayanaActivity::class.java)) }
        addItem("⚔️", "মহাভারত") { startActivity(Intent(this, MahabharataActivity::class.java)) }
        addItem("📿", "শ্রীমদ্ভগবদ্গীতা") { startActivity(Intent(this, GitaActivity::class.java)) }

        drawerScrim = scrim
        drawerPanel = panel
        host.addView(scrim, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        host.addView(panel, FrameLayout.LayoutParams(panelWidth, FrameLayout.LayoutParams.MATCH_PARENT, Gravity.START))
    }

    private fun toggleDrawer() {
        if (drawerOpen) closeDrawer() else openDrawer()
    }

    private fun openDrawer() {
        val scrim = drawerScrim ?: return
        val panel = drawerPanel ?: return
        drawerOpen = true
        scrim.visibility = View.VISIBLE
        panel.visibility = View.VISIBLE
        scrim.animate().alpha(1f).setDuration(180).start()
        panel.animate().translationX(0f).setDuration(220).start()
    }

    private fun closeDrawer() {
        val scrim = drawerScrim ?: return
        val panel = drawerPanel ?: return
        drawerOpen = false
        scrim.animate().alpha(0f).setDuration(160).withEndAction { scrim.visibility = View.GONE }.start()
        panel.animate().translationX(-panel.width.toFloat().coerceAtLeast(300f)).setDuration(190)
            .withEndAction { panel.visibility = View.GONE }.start()
    }

    private var justCreated = false

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(EXTRA_SHOW_UPDATE, false)) {
            show(Tab.SETTINGS)
            refreshUpdateCard()
        }
    }

    override fun onResume() {
        super.onResume()
        if (intent.getBooleanExtra(EXTRA_SHOW_UPDATE, false)) {
            intent.removeExtra(EXTRA_SHOW_UPDATE)
            show(Tab.SETTINGS)
            refreshUpdateCard()
        }
        if (justCreated) {
            // onCreate already rendered the current tab; skip the
            // redundant re-render Android triggers on first resume.
            justCreated = false
            return
        }
        if (current == Tab.HOME || current == Tab.BOOKMARKS) show(current)
    }

    private fun buildTabs() {
        tabBar.removeAllViews()
        listOf(
            Tab.HOME to "হোম",
            Tab.LIBRARY to "লাইব্রেরি",
            Tab.BOOKMARKS to "বুকমার্ক",
            Tab.SEARCH to "খুঁজুন",
            Tab.SETTINGS to "সেটিংস"
        ).forEach { (tab, label) ->
            val isSelected = tab == current
            val t = TextView(this).apply {
                text = label
                gravity = Gravity.CENTER
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                typeface = if (isSelected) android.graphics.Typeface.DEFAULT_BOLD else android.graphics.Typeface.DEFAULT
                setPadding(dp(4), dp(10), dp(4), dp(10))
                setTextColor(if (isSelected) android.graphics.Color.WHITE else AppColors.ivory)
                if (isSelected) {
                    background = LiquidGlass.pill(this@ShellActivity, com.kyronix.swadhyaa.ui.glass.Candy.Sky, filled = true, cornerRadiusDp = 20f)
                }
                LiquidGlass.attachPressFeedback(this)
                setOnClickListener { show(tab) }
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginStart = dp(2)
                    marginEnd = dp(2)
                }
            }
            tabBar.addView(t)
        }
    }

    private fun show(tab: Tab) {
        current = tab
        buildTabs()
        renderJob?.cancel()
        content.removeAllViews()
        when (tab) {
            Tab.HOME -> renderJob = lifecycleScope.launch { renderHome() }
            Tab.LIBRARY -> renderLibrary()
            Tab.BOOKMARKS -> renderBookmarks()
            Tab.SEARCH -> renderSearch()
            Tab.SETTINGS -> { settingsScreen = null; lifecycleScope.launch { renderSettings() } }
        }
    }

    private fun title(text: String) = TextView(this).apply {
        this.text = text
        setTextColor(AppColors.ivory)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
        typeface = Typeface.DEFAULT_BOLD
        setPadding(0, 0, 0, dp(8))
    }

    private fun subtitle(text: String) = TextView(this).apply {
        this.text = text
        setTextColor(AppColors.gold)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        setPadding(0, 0, 0, dp(16))
    }

    private inline fun card(block: LinearLayout.() -> Unit): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(14), dp(14), dp(14))
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(12) }
            layoutParams = lp
            GlowBox.applyTo(this, GlowBox.panel(this@ShellActivity, color = AppColors.gold, fillColor = AppColors.surface))
            block()
        }
    }

    private data class HomeSection(
        val icon: String,
        val label: String,
        val action: HomeAction
    )

    private sealed class HomeAction {
        data object Vedas : HomeAction()
        data object Ramayana : HomeAction()
        data object Mahabharata : HomeAction()
        data object Gita : HomeAction()
        data object Library : HomeAction()
        data object Agent : HomeAction()
        data object Soon : HomeAction()
    }

    // 1:1 port of HOME_SECTIONS from the old app's www/js/app.js
    private val homeSections = listOf(
        HomeSection("🕉", "বেদ", HomeAction.Vedas),
        HomeSection("🏹", "রামায়ণ", HomeAction.Ramayana),
        HomeSection("⚔️", "মহাভারত", HomeAction.Mahabharata),
        HomeSection("📿", "শ্রীমদ্ভগবদ্গীতা", HomeAction.Gita),
        HomeSection("✦", "শাস্ত্র-সহায়ক", HomeAction.Agent),
        HomeSection("📖", "পুরাণ", HomeAction.Soon),
        HomeSection("🔥", "ব্রাহ্মণ", HomeAction.Soon),
        HomeSection("🪔", "উপনিষদ", HomeAction.Soon),
        HomeSection("🌳", "আরণ্যক", HomeAction.Soon),
        HomeSection("🔤", "নিরুক্তশাস্ত্র", HomeAction.Soon),
        HomeSection("🎵", "ছন্দশাস্ত্র", HomeAction.Soon),
        HomeSection("🎓", "শিক্ষাশাস্ত্র", HomeAction.Soon),
        HomeSection("🕯", "তন্ত্র", HomeAction.Soon),
        HomeSection("📜", "স্মৃতি", HomeAction.Soon),
        HomeSection("🏠", "গৃহ্যসূত্র", HomeAction.Soon),
        HomeSection("⚖️", "ধর্মসূত্র", HomeAction.Soon),
        HomeSection("📚", "ডিজিটাল লাইব্রেরি", HomeAction.Library)
    )

    private var homeVedaSummaries: List<VedaSummary> = emptyList()

    private suspend fun renderHome() {
        content.addView(subtitle("ও৩ম্ কৃণ্বন্তো বিশ্বমার্যম্"))

        // Quick-access Dockyard banner (also inside upper-left ☰ collapsible menu)
        content.addView(card {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(LinearLayout(this@ShellActivity).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                addView(TextView(this@ShellActivity).apply {
                    text = "⚓  ডকইয়ার্ড (Dockyard)"
                    setTextColor(AppColors.primaryTerracotta)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f)
                    typeface = Typeface.DEFAULT_BOLD
                })
                addView(TextView(this@ShellActivity).apply {
                    text = "অফলাইন PDF মার্জ, স্প্লিট, বুকলেট, ওয়াটারমার্ক, ZIP ও স্টাডি ডেস্ক"
                    setTextColor(AppColors.muted)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                    setPadding(0, dp(2), dp(8), 0)
                })
            })
            addView(TextView(this@ShellActivity).apply {
                text = "খুলুন →"
                setTextColor(AppColors.primaryTerracotta)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                typeface = Typeface.DEFAULT_BOLD
            })
            setOnClickListener {
                startActivity(Intent(this@ShellActivity, DockyardActivity::class.java))
            }
        })

        // Continue reading — kept from the shell's existing behavior
        val cont = prefs.continueFlow.first()
        if (cont != null) {
            content.addView(card {
                addView(TextView(this@ShellActivity).apply {
                    text = "আপনার পড়া চালিয়ে যান"
                    setTextColor(AppColors.muted)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                })
                addView(TextView(this@ShellActivity).apply {
                    text = cont.label
                    setTextColor(AppColors.ivory)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                    setPadding(0, dp(4), 0, 0)
                })
                setOnClickListener {
                    if (cont.kind == "veda") {
                        startActivity(
                            Intent(this@ShellActivity, ReaderActivity::class.java)
                                .putExtra(ReaderActivity.EXTRA_VEDA_ID, cont.corpusId)
                        )
                    }
                }
            })
        }

        try {
            homeVedaSummaries = vedaRepo.getVedaSummaries()
        } catch (e: Exception) {
            homeVedaSummaries = emptyList()
        }

        val grid = GridLayout(this).apply {
            columnCount = 3
            useDefaultMargins = false
        }
        homeSections.forEachIndexed { index, section ->
            val enabled = section.action != HomeAction.Soon
            val tile = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(dp(8), dp(16), dp(8), dp(16))
                alpha = if (enabled) 1f else 0.4f
                setOnClickListener { onHomeSectionTap(section) }
            }
            GlowBox.applyTo(
                tile,
                GlowBox.panel(this, color = if (enabled) AppColors.gold else AppColors.muted, fillColor = AppColors.surface, cornerRadiusDp = 12f),
                haloDp = 6
            )
            tile.addView(TextView(this).apply {
                text = section.icon
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 26f)
                gravity = Gravity.CENTER
            })
            tile.addView(TextView(this).apply {
                text = section.label
                setTextColor(if (enabled) AppColors.ivory else AppColors.muted)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                gravity = Gravity.CENTER
                setPadding(0, dp(6), 0, 0)
            })
            if (!enabled) {
                tile.addView(TextView(this).apply {
                    text = "শীঘ্রই"
                    setTextColor(AppColors.muted)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 9f)
                    gravity = Gravity.CENTER
                })
            }
            val params = GridLayout.LayoutParams().apply {
                width = 0
                height = GridLayout.LayoutParams.WRAP_CONTENT
                columnSpec = GridLayout.spec(index % 3, 1f)
                rowSpec = GridLayout.spec(index / 3)
                setMargins(dp(4), dp(4), dp(4), dp(4))
            }
            grid.addView(tile, params)
        }
        content.addView(grid)
    }

    private fun onHomeSectionTap(section: HomeSection) {
        when (section.action) {
            HomeAction.Vedas -> {
                // Go directly to the reader — Rigveda by default, or last
                // loaded summary if available. The reader's own veda chips
                // (Rigveda / Yajurveda / Samaveda / Atharvaveda) let the
                // user switch vedas once inside, so no home-screen picker needed.
                val vedaId = homeVedaSummaries.firstOrNull()?.id ?: 1
                startActivity(
                    Intent(this, ReaderActivity::class.java)
                        .putExtra(ReaderActivity.EXTRA_VEDA_ID, vedaId)
                )
            }
            HomeAction.Ramayana -> startActivity(Intent(this, RamayanaActivity::class.java))
            HomeAction.Mahabharata -> startActivity(Intent(this, MahabharataActivity::class.java))
            HomeAction.Gita -> startActivity(Intent(this, GitaActivity::class.java))
            HomeAction.Library -> show(Tab.LIBRARY)
            HomeAction.Agent -> startActivity(Intent(this, AgentActivity::class.java))
            HomeAction.Soon ->
                Toast.makeText(this, "${section.label} শীঘ্রই আসছে", Toast.LENGTH_SHORT).show()
        }
    }


    // Tracks the in-flight library catalog load so it can be cancelled
    // if the user switches tabs before the network response arrives.
    private var libraryJob: Job? = null

    private fun renderLibrary() {
        libraryJob?.cancel()

        content.addView(title("লাইব্রেরি"))
        content.addView(subtitle("ডাউনলোডযোগ্য বই ও গ্রন্থ"))

        val loadingText = TextView(this).apply {
            text = "লোড হচ্ছে…"
            setTextColor(AppColors.muted)
            setPadding(0, dp(12), 0, 0)
        }
        content.addView(loadingText)

        libraryJob = lifecycleScope.launch {
            val result = LibraryRepository.getCatalog(this@ShellActivity)

            content.removeView(loadingText)

            result.onFailure { err ->
                content.addView(TextView(this@ShellActivity).apply {
                    text = err.message ?: "বইয়ের তালিকা পাওয়া যায়নি"
                    setTextColor(AppColors.vermilion)
                    setPadding(0, dp(12), 0, 0)
                })
                return@launch
            }

            val books = result.getOrThrow()
                .sortedWith(compareBy { it.info.title })

            content.addView(TextView(this@ShellActivity).apply {
                text = "${books.size}টা বই"
                setTextColor(AppColors.muted)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                setPadding(0, 0, 0, dp(8))
            })

            books.forEach { bws -> renderLibraryBookCard(bws) }
        }
    }

    private fun renderLibraryBookCard(bws: LibraryBookWithStatus) {
        val book = bws.info
        val downloaded = bws.status == LibraryBookStatus.DOWNLOADED

        content.addView(card {
            addView(TextView(this@ShellActivity).apply {
                text = book.title
                setTextColor(AppColors.ivory)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                setPadding(0, 0, 0, dp(10))
            })

            val btnRow = LinearLayout(this@ShellActivity).apply {
                orientation = LinearLayout.HORIZONTAL
            }

            val progressText = TextView(this@ShellActivity).apply {
                text = ""
                setTextColor(AppColors.muted)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setPadding(dp(12), dp(8), 0, 0)
            }

            val actionBtn = TextView(this@ShellActivity).apply {
                text = if (downloaded) "পড়ুন" else "ডাউনলোড"
                setTextColor(AppColors.bg)
                setPadding(dp(18), dp(8), dp(18), dp(8))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            }
            GlowBox.applyTo(actionBtn, GlowBox.chip(this@ShellActivity, color = AppColors.gold, cornerRadiusDp = 10f, filled = true))

            actionBtn.setOnClickListener {
                if (downloaded) {
                    openLibraryBook(book)
                } else {
                    actionBtn.isEnabled = false
                    actionBtn.text = "শুরু হচ্ছে…"
                    lifecycleScope.launch {
                        LibraryRepository.download(this@ShellActivity, book) { msg ->
                            runOnUiThread { progressText.text = msg }
                        }.onSuccess {
                            show(Tab.LIBRARY)
                        }.onFailure { err ->
                            runOnUiThread {
                                actionBtn.isEnabled = true
                                actionBtn.text = "ডাউনলোড"
                                progressText.text = "ব্যর্থ: ${err.message}"
                            }
                        }
                    }
                }
            }

            btnRow.addView(actionBtn)
            btnRow.addView(progressText)
            addView(btnRow)
        })
    }

    private fun openLibraryBook(book: LibraryBookInfo) {
        when (book.type) {
            "db" -> startActivity(
                Intent(this, LibraryDbBookReaderActivity::class.java)
                    .putExtra(LibraryDbBookReaderActivity.EXTRA_BOOK_ID, book.id)
                    .putExtra(LibraryDbBookReaderActivity.EXTRA_BOOK_TITLE, book.title)
            )
            else -> startActivity(
                Intent(this, LibraryHtmlBookReaderActivity::class.java)
                    .putExtra(LibraryHtmlBookReaderActivity.EXTRA_BOOK_ID, book.id)
                    .putExtra(LibraryHtmlBookReaderActivity.EXTRA_BOOK_TITLE, book.title)
            )
        }
    }

    private fun renderBookmarks() {
        content.addView(title("বুকমার্ক"))
        content.addView(subtitle("Saved wisdom"))
        lifecycleScope.launch {
            val list = prefs.bookmarksFlow.first()
            if (list.isEmpty()) {
                content.addView(TextView(this@ShellActivity).apply {
                    text = "এখনো কিছু নেই।\nরিডারে বুকমার্ক চাপুন।"
                    setTextColor(AppColors.muted)
                    setPadding(0, dp(24), 0, 0)
                })
            } else {
                list.forEach { b ->
                    content.addView(card {
                        addView(TextView(this@ShellActivity).apply {
                            text = b.label
                            setTextColor(AppColors.saffron)
                        })
                        addView(TextView(this@ShellActivity).apply {
                            text = b.snippet
                            setTextColor(AppColors.ivory)
                            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                        })
                        setOnClickListener {
                            if (b.kind == "veda") {
                                startActivity(
                                    Intent(this@ShellActivity, ReaderActivity::class.java)
                                        .putExtra(ReaderActivity.EXTRA_VEDA_ID, b.corpusId)
                                )
                            }
                        }
                        setOnLongClickListener {
                            lifecycleScope.launch {
                                prefs.removeBookmark(b.kind, b.itemId)
                                show(Tab.BOOKMARKS)
                            }
                            true
                        }
                    })
                }
            }
        }
    }

    private fun renderSearch() {
        content.addView(title("খুঁজুন"))
        content.addView(subtitle("Offline · Veda + Rāmāyaṇa"))
        val input = EditText(this).apply {
            hint = "সন্ধান… (অগ্নি / तपः …)"
            setHintTextColor(AppColors.muted)
            setTextColor(AppColors.ivory)
            setPadding(dp(12), dp(12), dp(12), dp(12))
        }
        GlowBox.applyTo(input, GlowBox.panel(this, color = AppColors.border, fillColor = AppColors.elevated, cornerRadiusDp = 12f))
        content.addView(input)
        val results = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(12), 0, 0)
        }
        content.addView(results)

        fun runSearch(q: String) {
            searchJob?.cancel()
            searchJob = lifecycleScope.launch {
                results.removeAllViews()
                if (q.trim().length < 2) return@launch
                results.addView(TextView(this@ShellActivity).apply {
                    text = "Searching…"
                    setTextColor(AppColors.muted)
                })
                try {
                    val hits = searchRepo.search(q.trim())
                    results.removeAllViews()
                    if (hits.isEmpty()) {
                        results.addView(TextView(this@ShellActivity).apply {
                            text = "কিছু পাওয়া যায়নি"
                            setTextColor(AppColors.muted)
                        })
                    } else {
                        hits.forEach { h ->
                            results.addView(card {
                                addView(TextView(this@ShellActivity).apply {
                                    text = h.label
                                    setTextColor(AppColors.saffron)
                                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                                })
                                addView(TextView(this@ShellActivity).apply {
                                    text = h.snippet
                                    setTextColor(AppColors.ivory)
                                })
                                setOnClickListener {
                                    if (h.kind == "veda") {
                                        startActivity(
                                            Intent(this@ShellActivity, ReaderActivity::class.java)
                                                .putExtra(ReaderActivity.EXTRA_VEDA_ID, h.corpusId)
                                        )
                                    }
                                }
                            })
                        }
                    }
                } catch (e: Exception) {
                    results.removeAllViews()
                    results.addView(TextView(this@ShellActivity).apply {
                        text = "Error: ${e.message}"
                        setTextColor(AppColors.vermilion)
                    })
                }
            }
        }

        input.setOnEditorActionListener { _, _, _ ->
            runSearch(input.text.toString())
            true
        }
    }


    // ── Settings navigation ────────────────────────────────────────────────

    private fun settingsSection(label: String) = TextView(this).apply {
        text = label
        setTextColor(AppColors.gold)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
        typeface = Typeface.DEFAULT_BOLD
        setPadding(dp(4), dp(16), 0, dp(4))
    }

    private fun settingsRow(icon: String, label: String, onClick: () -> Unit): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(14), dp(14), dp(14))
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(6) }
            layoutParams = lp
            GlowBox.applyTo(this, GlowBox.panel(this@ShellActivity, color = AppColors.muted, fillColor = AppColors.surface, cornerRadiusDp = 10f))
            addView(TextView(this@ShellActivity).apply {
                text = "$icon  $label"
                setTextColor(AppColors.ivory)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
            addView(TextView(this@ShellActivity).apply {
                text = "›"
                setTextColor(AppColors.muted)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
            })
            setOnClickListener { onClick() }
        }
    }

    private fun settingsSubHeader(label: String) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(16))
        }
        row.addView(TextView(this).apply {
            text = "← "
            setTextColor(AppColors.ivory)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
            setOnClickListener {
                settingsScreen = null
                content.removeAllViews()
                lifecycleScope.launch { renderSettings() }
            }
        })
        row.addView(TextView(this).apply {
            text = label
            setTextColor(AppColors.ivory)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            typeface = Typeface.DEFAULT_BOLD
        })
        content.addView(row)
    }

    private fun showSettingsScreen(screen: String) {
        settingsScreen = screen
        content.removeAllViews()
        lifecycleScope.launch {
            when (screen) {
                "reader_prefs"      -> renderReaderPrefs()
                "library_storage"   -> renderLibraryStorage()
                "language"          -> renderLanguageSettings()
                "notifications"     -> renderNotificationSettings()
                "search_settings"   -> renderSearchSettings()
                "privacy"           -> renderStaticPage("গোপনীয়তা নীতি", "স্বাধ্যায় আপনার কোনো ব্যক্তিগত ডেটা সংগ্রহ বা সংরক্ষণ করে না। সমস্ত পড়ার ইতিহাস এবং সেটিংস শুধুমাত্র আপনার ডিভাইসে সংরক্ষিত হয়।\n\nএই অ্যাপটি সম্পূর্ণ অফলাইনে কাজ করে।")
                "terms"             -> renderStaticPage("শর্তাবলি", "এই অ্যাপটি শুধুমাত্র শিক্ষামূলক, আধ্যাত্মিক এবং গবেষণার উদ্দেশ্যে ব্যবহারের জন্য। বিষয়বস্তু Kyronix Innovation Group (KIG) দ্বারা সংকলিত এবং সংরক্ষিত।")
                "disclaimer"        -> renderStaticPage("দায়মুক্তি", "এই অ্যাপের বৈদিক ভাষ্য ও অনুবাদ বিভিন্ন পণ্ডিতদের কাজ থেকে নেওয়া। মূল গ্রন্থের নির্ভুলতার জন্য সর্বদা মূল সংস্কৃত পাঠ যাচাই করুন।")
                "licenses"          -> renderStaticPage("ওপেন সোর্স লাইসেন্স", "এই অ্যাপ নিম্নলিখিত ওপেন সোর্স লাইব্রেরি ব্যবহার করে:\n\n• Room Database (Apache 2.0)\n• OkHttp (Apache 2.0)\n• Noto Fonts (SIL Open Font License)\n• Tiro Devanagari (SIL Open Font License)\n• Rozha One (SIL Open Font License)\n• Eczar (SIL Open Font License)")
                "contact"           -> renderStaticPage("যোগাযোগ করুন", "ওয়েবসাইট: arsa-siddanto.blogspot.com\n\nডেভেলপার: Ashim Datta\nFounder & CEO, Kyronix Innovation Group (KIG)\n\nবাগ রিপোর্ট ও ফিডব্যাকের জন্য নিচের বিকল্পগুলো ব্যবহার করুন।")
                "feedback"          -> renderFeedbackForm()
                "bug_report"        -> renderBugReportForm()
                "faq"               -> renderStaticPage("সাহায্য ও প্রশ্নোত্তর", "প্র: ভাষ্য কোথায় পাবো?\nউ: রিডারে মন্ত্র দেখার সময় নিচে ভাষা ট্যাব থেকে ভাষ্য ডাউনলোড করুন।\n\nপ্র: অ্যাপ কি অফলাইনে কাজ করে?\nউ: হ্যাঁ। মূল ডেটাবেজ অ্যাপের সাথেই থাকে। শুধু ভাষ্য ও লাইব্রেরি ডাউনলোডের জন্য ইন্টারনেট দরকার।\n\nপ্র: বুকমার্ক কীভাবে করবো?\nউ: রিডারে \"বুকমার্ক\" বাটন চাপুন।")
                "about"             -> renderAbout()
            }
        }
    }

    private suspend fun renderSettings() {
        val settings = settingsRepo.settingsFlow.first()
        content.addView(title("সেটিংস"))

        // ── APPEARANCE (ARTEFACT LIQUID GLASS) ───────────────────────────
        content.addView(settingsSection("✨  LIQUID GLASS & MOTION"))
        content.addView(settingsRow("✨", "Liquid Glass & Motion (${com.kyronix.swadhyaa.ui.glass.ArtefactGlassSettings.glassPreset.displayName})") {
            com.kyronix.swadhyaa.ui.glass.ArtefactGlassSettings.showSettingsDialog(this) { recreate() }
        })

        // ── READER ────────────────────────────────────────────────────────
        content.addView(settingsSection("📖  READER"))
        content.addView(settingsRow("📖", "Reader Preferences") { showSettingsScreen("reader_prefs") })

        // ── LIBRARY ───────────────────────────────────────────────────────
        content.addView(settingsSection("📚  LIBRARY"))
        content.addView(settingsRow("📚", "Library & Storage") { showSettingsScreen("library_storage") })

        // ── LANGUAGE ──────────────────────────────────────────────────────
        content.addView(settingsSection("🌐  LANGUAGE"))
        content.addView(settingsRow("🌐", "Language Settings") { showSettingsScreen("language") })

        // ── NOTIFICATIONS ─────────────────────────────────────────────────
        content.addView(settingsSection("🔔  NOTIFICATIONS"))
        content.addView(settingsRow("🔔", "Notification Settings") { showSettingsScreen("notifications") })

        // ── SEARCH ────────────────────────────────────────────────────────
        content.addView(settingsSection("🔍  SEARCH"))
        content.addView(settingsRow("🔍", "Search Settings") { showSettingsScreen("search_settings") })

        // ── PRIVACY & LEGAL ───────────────────────────────────────────────
        content.addView(settingsSection("🛡  PRIVACY & LEGAL"))
        content.addView(settingsRow("📜", "Privacy Policy")       { showSettingsScreen("privacy") })
        content.addView(settingsRow("📋", "Terms & Conditions")   { showSettingsScreen("terms") })
        content.addView(settingsRow("⚖️", "Disclaimer")            { showSettingsScreen("disclaimer") })
        content.addView(settingsRow("🔓", "Open Source Licenses") { showSettingsScreen("licenses") })

        // ── SUPPORT ───────────────────────────────────────────────────────
        content.addView(settingsSection("🆘  SUPPORT"))
        content.addView(settingsRow("📧", "Contact Us")     { showSettingsScreen("contact") })
        content.addView(settingsRow("💡", "Send Feedback")  { showSettingsScreen("feedback") })
        content.addView(settingsRow("🐛", "Report a Bug")   { showSettingsScreen("bug_report") })
        content.addView(settingsRow("❓", "Help & FAQ")     { showSettingsScreen("faq") })

        // ── ABOUT ─────────────────────────────────────────────────────────
        content.addView(settingsSection("⭐  ABOUT"))
        content.addView(settingsRow("🕉", "About স্বাধ্যায়") { showSettingsScreen("about") })

        // ── UPDATE ───────────────────────────────────────────────────────
        content.addView(settingsSection("🔄  আপডেট"))
        val frame = FrameLayout(this)
        updateCardContainer = frame
        content.addView(frame, android.widget.LinearLayout.LayoutParams(
            android.widget.LinearLayout.LayoutParams.MATCH_PARENT,
            android.widget.LinearLayout.LayoutParams.WRAP_CONTENT
        ))
        refreshUpdateCard()

        // Footer
        content.addView(TextView(this).apply {
            text = "স্বাধ্যায় v1.0.0 · Build 1\nDeveloped by Ashim Datta\n© Copyright & Preservation\nAll rights reserved. This digital work is protected\nand preserved for educational, spiritual and\nresearch purposes.\n\nKyronix Innovation Group (KIG)\nAshim Datta\nFounder & CEO"
            setTextColor(AppColors.mutedDim)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            gravity = Gravity.CENTER
            setPadding(0, dp(24), 0, dp(8))
        })
    }

    // ── In-app update card ───────────────────────────────────────────────

    private fun refreshUpdateCard() {
        val container = updateCardContainer ?: return
        container.removeAllViews()
        val card = android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            setPadding(dp(14), dp(10), dp(14), dp(12))
        }
        com.kyronix.swadhyaa.ui.theme.GlowBox.applyTo(
            card,
            com.kyronix.swadhyaa.ui.theme.GlowBox.panel(this,
                color = AppColors.gold,
                fillColor = AppColors.surface)
        )

        val saved = UpdateChecker.getSaved(this)

        val statusTv = TextView(this).apply {
            setTextColor(AppColors.ivory)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = android.graphics.Typeface.DEFAULT_BOLD
        }
        val subTv = TextView(this).apply {
            setTextColor(AppColors.muted)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setPadding(0, dp(2), 0, dp(8))
        }

        if (saved != null) {
            statusTv.text = "নতুন আপডেট পাওয়া গেছে 🎉"
            subTv.text = "বিল্ড #${saved.availableBuild} (বর্তমান: #${saved.currentBuild})"
        } else {
            statusTv.text = "অ্যাপ আপ-টু-ডেট"
            subTv.text = "বর্তমান বিল্ড: #${com.kyronix.swadhyaa.BuildConfig.VERSION_CODE}"
        }
        card.addView(statusTv)
        card.addView(subTv)

        // Progress bar (hidden until download starts)
        val progressBar = ProgressBar(this, null,
            android.R.attr.progressBarStyleHorizontal).apply {
            isIndeterminate = false; max = 100; progress = 0
            visibility = View.GONE
        }
        val progressTv = TextView(this).apply {
            setTextColor(AppColors.gold)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            visibility = View.GONE
        }
        card.addView(progressBar, android.widget.LinearLayout.LayoutParams(
            android.widget.LinearLayout.LayoutParams.MATCH_PARENT,
            android.widget.LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(4) })
        card.addView(progressTv)

        // Action button
        val btn = TextView(this).apply {
            text = if (saved != null) "ডাউনলোড ও ইন্সটল করুন" else "এখনই চেক করুন"
            setTextColor(android.graphics.Color.WHITE)
            gravity = android.view.Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            setPadding(dp(16), dp(10), dp(16), dp(10))
            setOnClickListener {
                if (saved != null) {
                    startDownloadAndInstall(saved, progressBar, progressTv, this)
                } else {
                    text = "চেক করছে…"
                    isEnabled = false
                    lifecycleScope.launch {
                        UpdateChecker.check(this@ShellActivity, force = true)
                        refreshUpdateCard()
                    }
                }
            }
        }
        com.kyronix.swadhyaa.ui.theme.GlowBox.applyTo(
            btn, com.kyronix.swadhyaa.ui.theme.GlowBox.chip(
                this, color = AppColors.gold,
                cornerRadiusDp = 12f, filled = true)
        )
        card.addView(btn, android.widget.LinearLayout.LayoutParams(
            android.widget.LinearLayout.LayoutParams.MATCH_PARENT,
            android.widget.LinearLayout.LayoutParams.WRAP_CONTENT
        ))

        container.addView(card, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(4) })
    }

    private fun startDownloadAndInstall(
        info: UpdateChecker.UpdateInfo,
        bar: ProgressBar, label: TextView, btn: TextView
    ) {
        bar.visibility = View.VISIBLE
        label.visibility = View.VISIBLE
        btn.text = "ডাউনলোড হচ্ছে…"
        btn.isEnabled = false

        lifecycleScope.launch {
            try {
                if (!UpdateChecker.isTrustedHttpsUrl(info.apkUrl)) {
                    throw SecurityException("অবিশ্বস্ত আপডেট লিংক প্রত্যাখ্যাত হয়েছে")
                }

                val apkFile = com.kyronix.swadhyaa.data.update.SelfUpdateInstaller.getSafeApkFile(this@ShellActivity)

                withContext(Dispatchers.IO) {
                    val client = okhttp3.OkHttpClient.Builder()
                        .connectTimeout(15, java.util.concurrent.TimeUnit.SECONDS)
                        .readTimeout(60, java.util.concurrent.TimeUnit.SECONDS)
                        .followRedirects(true)
                        .build()
                    val req = okhttp3.Request.Builder().url(info.apkUrl).build()
                    client.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) {
                            throw Exception("HTTP ${resp.code} — APK পাওয়া যায়নি")
                        }
                        val body = resp.body
                            ?: throw Exception("Empty response")
                        val total = body.contentLength()
                        var downloaded = 0L
                        val buf = ByteArray(8192)
                        FileOutputStream(apkFile).use { out ->
                            val src = body.source()
                            while (true) {
                                val read = src.read(buf)
                                if (read == -1) break
                                out.write(buf, 0, read)
                                downloaded += read
                                val pct = if (total > 0) (downloaded * 100 / total).toInt() else 0
                                withContext(Dispatchers.Main) {
                                    bar.progress = pct
                                    label.text = "${pct}% (${downloaded / 1024} KB)"
                                }
                            }
                        }
                    }
                }

                // Android 8+: the user must allow "install unknown apps" for
                // this app first; otherwise the installer refuses the update.
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O &&
                    !packageManager.canRequestPackageInstalls()
                ) {
                    startActivity(
                        android.content.Intent(
                            android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                            android.net.Uri.parse("package:$packageName")
                        )
                    )
                    bar.visibility = View.GONE
                    label.visibility = View.GONE
                    btn.text = "অনুমতি দিয়ে আবার চেষ্টা করুন"
                    btn.isEnabled = true
                    return@launch
                }

                // Verify SHA-256 (when provided by version.json) and commit a
                // PackageInstaller self-update session (silent on Android 12+
                // when permitted, with STATUS_PENDING_USER_ACTION fallback).
                label.text = "যাচাই ও ইনস্টল হচ্ছে…"
                withContext(Dispatchers.IO) {
                    com.kyronix.swadhyaa.data.update.SelfUpdateInstaller.installApk(
                        this@ShellActivity,
                        apkFile,
                        info.sha256
                    )
                }
                bar.visibility = View.GONE
                label.text = "ইনস্টলেশন শুরু হয়েছে…"
                btn.text = "আপডেট প্রসেস হচ্ছে…"

            } catch (e: Exception) {
                bar.visibility = View.GONE
                label.visibility = View.GONE
                btn.text = "ত্রুটি হয়েছে — আবার চেষ্টা করুন"
                btn.isEnabled = true
                // Surface the real cause instead of swallowing it
                android.util.Log.e("SwadhyayUpdate", "Update failed", e)
                android.widget.Toast.makeText(
                    this@ShellActivity,
                    e.message ?: e.javaClass.simpleName,
                    android.widget.Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    // ── Settings sub-screens ───────────────────────────────────────────────

    private suspend fun renderReaderPrefs() {
        val settings = settingsRepo.settingsFlow.first()
        settingsSubHeader("Reader Preferences")

        // APPEARANCE
        content.addView(settingsSection("🎨  APPEARANCE"))
        content.addView(card {
            addView(TextView(this@ShellActivity).apply {
                text = "Theme"
                setTextColor(AppColors.ivory)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                setPadding(0, 0, 0, dp(8))
            })
            val themeRow = LinearLayout(this@ShellActivity).apply { orientation = LinearLayout.HORIZONTAL }
            listOf("auto" to "System Default", "dark" to "Dark", "light" to "Light").forEach { (k, v) ->
                themeRow.addView(TextView(this@ShellActivity).apply {
                    text = if (k == settings.theme) "● $v" else "○ $v"
                    setTextColor(if (k == settings.theme) AppColors.goldBright else AppColors.muted)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                    setPadding(0, 0, dp(12), 0)
                    setOnClickListener { lifecycleScope.launch { settingsRepo.setTheme(k); showSettingsScreen("reader_prefs") } }
                })
            }
            addView(themeRow)
        })
        content.addView(card {
            addView(TextView(this@ShellActivity).apply {
                text = "Accent Color"
                setTextColor(AppColors.ivory)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                setPadding(0, 0, 0, dp(8))
            })
            val row = LinearLayout(this@ShellActivity).apply { orientation = LinearLayout.HORIZONTAL }
            listOf("gold" to "🌕 স্বর্ণালী (Gold)", "emerald" to "💚 এমারেল্ড", "indigo" to "💙 নীল", "violet" to "💜 বেগুনি").forEach { (k, v) ->
                row.addView(TextView(this@ShellActivity).apply {
                    text = if (k == settings.accentTheme) "● $v" else "○ $v"
                    setTextColor(if (k == settings.accentTheme) AppColors.goldBright else AppColors.muted)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                    setPadding(0, dp(4), dp(8), dp(4))
                    setOnClickListener {
                        lifecycleScope.launch {
                            settingsRepo.setAccentTheme(k)
                            AppColors.applyAccent(k)
                            recreate()
                        }
                    }
                })
            }
            addView(row)
        })

        // FONT SIZE — horizontal drag slider (SeekBar)
        content.addView(settingsSection("🔤  FONT SIZE"))
        content.addView(card {
            // Header row: label left, current size value right
            val curSize = settingsRepo.settingsFlow.first().fontSize  // 14..30
            val headerRow = LinearLayout(this@ShellActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity     = Gravity.CENTER_VERTICAL
                setPadding(0, 0, 0, dp(6))
            }
            headerRow.addView(TextView(this@ShellActivity).apply {
                text = "Font Size"
                setTextColor(AppColors.ivory)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
            val sizeLabel = TextView(this@ShellActivity).apply {
                text = "${curSize}px"
                setTextColor(AppColors.gold)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                typeface = Typeface.DEFAULT_BOLD
            }
            headerRow.addView(sizeLabel)
            addView(headerRow)

            // Min / Max labels above the slider
            val rangeRow = LinearLayout(this@ShellActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity     = Gravity.CENTER_VERTICAL
                setPadding(0, 0, 0, dp(2))
            }
            rangeRow.addView(TextView(this@ShellActivity).apply {
                text = "A"   // small indicator
                setTextColor(AppColors.muted)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            })
            rangeRow.addView(TextView(this@ShellActivity).apply {
                // spacer
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
            rangeRow.addView(TextView(this@ShellActivity).apply {
                text = "A"   // large indicator
                setTextColor(AppColors.muted)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            })
            addView(rangeRow)

            // SeekBar — range 0..16 maps to fontSize 14..30
            val FONT_MIN = 14; val FONT_MAX = 30
            val seekBar = SeekBar(this@ShellActivity).apply {
                max      = FONT_MAX - FONT_MIN       // 16 steps
                progress = curSize - FONT_MIN
                setPadding(0, dp(4), 0, dp(4))
                // Amber/gold thumb tint
                progressDrawable?.setTint(AppColors.gold)
                thumb?.setTint(AppColors.saffron)
            }

            val preview = TextView(this@ShellActivity).apply {
                text = "ও৩ম্ · ॐ अग्निमीळे पुरोहितं यज्ञस्य देवमृत्विजम्।"
                setTextColor(AppColors.ivory)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, curSize.toFloat())
                setPadding(0, dp(10), 0, 0)
                setLineSpacing(0f, 1.3f)
            }

            seekBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar, progress: Int, fromUser: Boolean) {
                    val newSize = (FONT_MIN + progress).coerceIn(FONT_MIN, FONT_MAX)
                    sizeLabel.text = "${newSize}px"
                    preview.setTextSize(TypedValue.COMPLEX_UNIT_SP, newSize.toFloat())
                }
                override fun onStartTrackingTouch(sb: SeekBar) {}
                override fun onStopTrackingTouch(sb: SeekBar) {
                    // Persist only when finger lifts — avoids rapid DB writes
                    val newSize = (FONT_MIN + sb.progress).coerceIn(FONT_MIN, FONT_MAX)
                    lifecycleScope.launch { settingsRepo.setFontSize(newSize) }
                }
            })

            addView(seekBar, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            addView(preview)
        })

        // FONT FAMILY — fixed (no picker): Bengali = Hind Siliguri,
        // Sanskrit/Vedic = Noto Serif Devanagari (full svara-mark support).
        content.addView(settingsSection("✏️  FONT FAMILY"))
        content.addView(card {
            addView(TextView(this@ShellActivity).apply {
                text = "বাংলা ফন্ট: Hind Siliguri"
                setTextColor(AppColors.ivory); setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                typeface = FontManager.banglaBold(this@ShellActivity); setPadding(0, 0, 0, dp(6))
            })
            addView(TextView(this@ShellActivity).apply {
                text = "সংস্কৃত ফন্ট: Noto Serif Devanagari (উদাত্ত-অনুদাত্ত চিহ্নসহ)"
                setTextColor(AppColors.ivory); setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                typeface = FontManager.banglaTypeface(this@ShellActivity, FontManager.BANGLA_ID)
                setPadding(0, 0, 0, dp(6))
            })
            addView(TextView(this@ShellActivity).apply {
                text = "অ॒ग्निमी॑ळे पु॒रोहि॑तं"
                setTextColor(AppColors.saffron); setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
                typeface = FontManager.devanagariTypeface(this@ShellActivity, FontManager.DEVANAGARI_ID)
            })
        })

        // LAYOUT
        content.addView(settingsSection("📐  LAYOUT"))
        content.addView(card {
            addView(toggleRow("Justify Text", settings.justifyText) { checked ->
                lifecycleScope.launch { settingsRepo.setJustifyText(checked) }
            })
        })

        // PERFORMANCE
        content.addView(settingsSection("⚡  PERFORMANCE"))
        content.addView(card {
            addView(toggleRow("Keep Screen Awake", settings.keepAwake) { checked ->
                lifecycleScope.launch { settingsRepo.setKeepAwake(checked) }
            })
            addView(TextView(this@ShellActivity).apply {
                text = "Prevents screen from dimming while reading"
                setTextColor(AppColors.mutedDim); setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                setPadding(0, dp(2), 0, 0)
            })
        })
    }

    private suspend fun renderLibraryStorage() {
        settingsSubHeader("Library & Storage")

        // Storage usage
        content.addView(settingsSection("💾  STORAGE USAGE"))
        content.addView(card {
            val tv = TextView(this@ShellActivity).apply {
                text = "মোট ব্যবহৃত স্টোরেজ"
                setTextColor(AppColors.ivory); setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            }
            val val2 = TextView(this@ShellActivity).apply {
                text = "গণনা হচ্ছে…"; setTextColor(AppColors.muted); setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            }
            val row = LinearLayout(this@ShellActivity).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            row.addView(tv, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            row.addView(val2)
            addView(row)
            lifecycleScope.launch {
                val libDir = filesDir.resolve("library_books")
                val packDir = filesDir.resolve("bhashya_packs")
                val bytes = (libDir.walkTopDown().sumOf { if (it.isFile) it.length() else 0L }) +
                            (packDir.walkTopDown().sumOf { if (it.isFile) it.length() else 0L })
                val kb = bytes / 1024
                val2.text = if (kb > 1024) "${"%.1f".format(kb / 1024.0)} MB" else "$kb KB"
            }
        })

        // Veda Bhashya packs — list scholars with delete option
        content.addView(settingsSection("📜  বেদ ভাষ্য (VEDA BHĀṢYA PACKS)"))
        content.addView(card {
            val loadTV = TextView(this@ShellActivity).apply {
                text = "লোড হচ্ছে…"; setTextColor(AppColors.muted)
            }
            addView(loadTV)
            lifecycleScope.launch {
                val packDir = filesDir.resolve("bhashya_packs")
                val files = packDir.listFiles()?.filter { it.isFile } ?: emptyList()
                loadTV.visibility = View.GONE
                if (files.isEmpty()) {
                    addView(TextView(this@ShellActivity).apply {
                        text = "কোনো ভাষ্য ডাউনলোড করা হয়নি"
                        setTextColor(AppColors.muted); setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                    })
                } else {
                    files.sortedBy { it.name }.forEach { file ->
                        val row = LinearLayout(this@ShellActivity).apply {
                            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                            setPadding(0, dp(4), 0, dp(4))
                        }
                        row.addView(TextView(this@ShellActivity).apply {
                            text = file.nameWithoutExtension
                            setTextColor(AppColors.ivory); setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                        })
                        row.addView(TextView(this@ShellActivity).apply {
                            text = "${"%.0f".format(file.length() / 1024.0)} KB"
                            setTextColor(AppColors.muted); setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f); setPadding(dp(8), 0, dp(8), 0)
                        })
                        row.addView(TextView(this@ShellActivity).apply {
                            text = "মুছুন"; setTextColor(AppColors.vermilion); setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                            setOnClickListener { file.delete(); showSettingsScreen("library_storage") }
                        })
                        addView(row)
                    }
                }
            }
        })

        // Digital library books
        content.addView(settingsSection("📗  ডিজিটাল লাইব্রেরির বই"))
        content.addView(card {
            val loadTV2 = TextView(this@ShellActivity).apply {
                text = "লোড হচ্ছে…"; setTextColor(AppColors.muted)
            }
            addView(loadTV2)
            lifecycleScope.launch {
                val libDir = filesDir.resolve("library_books")
                val files = libDir.listFiles()?.filter { it.isFile } ?: emptyList()
                loadTV2.visibility = View.GONE
                if (files.isEmpty()) {
                    addView(TextView(this@ShellActivity).apply {
                        text = "কোনো বই ডাউনলোড করা হয়নি"; setTextColor(AppColors.muted); setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                    })
                } else {
                    files.sortedBy { it.name }.forEach { file ->
                        val row = LinearLayout(this@ShellActivity).apply {
                            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, dp(4), 0, dp(4))
                        }
                        row.addView(TextView(this@ShellActivity).apply {
                            text = file.nameWithoutExtension; setTextColor(AppColors.ivory); setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                        })
                        row.addView(TextView(this@ShellActivity).apply {
                            text = "মুছুন"; setTextColor(AppColors.vermilion); setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                            setOnClickListener { file.delete(); showSettingsScreen("library_storage") }
                        })
                        addView(row)
                    }
                }
            }
        })

        // Cache management
        content.addView(settingsSection("🗑  CACHE MANAGEMENT"))
        content.addView(card {
            addView(TextView(this@ShellActivity).apply {
                text = "শুধু ডিজিটাল লাইব্রেরির বই এখানে একসঙ্গে মোছা যায়। ভাষ্য/পর্ব প্যাক ওপরের তালিকা থেকে আলাদাভাবে মুছুন।"
                setTextColor(AppColors.muted); setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f); setPadding(0, 0, 0, dp(12))
            })
            val clearAllBtn = TextView(this@ShellActivity).apply {
                text = "🗑  Clear All Downloaded Books"
                setTextColor(AppColors.bg)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f); typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER; setPadding(0, dp(12), 0, dp(12))
                setOnClickListener {
                    val dir = filesDir.resolve("library_books")
                    dir.listFiles()?.forEach { it.delete() }
                    showSettingsScreen("library_storage")
                }
            }
            GlowBox.applyTo(clearAllBtn, GlowBox.chip(this@ShellActivity, color = AppColors.vermilion, cornerRadiusDp = 10f, filled = true))
            addView(clearAllBtn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        })
    }

    private suspend fun renderLanguageSettings() {
        val settings = settingsRepo.settingsFlow.first()
        settingsSubHeader("Language Settings")

        content.addView(settingsSection("🌐  APP LANGUAGE"))
        content.addView(card {
            addView(TextView(this@ShellActivity).apply { text = "Language"; setTextColor(AppColors.ivory); setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f); setPadding(0, 0, 0, dp(8)) })
            val langRow = LinearLayout(this@ShellActivity).apply { orientation = LinearLayout.HORIZONTAL }
            listOf("বাংলা", "English").forEach { lang ->
                langRow.addView(TextView(this@ShellActivity).apply {
                    text = if (lang == settings.language) "● $lang" else "○ $lang"
                    setTextColor(if (lang == settings.language) AppColors.goldBright else AppColors.muted)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f); setPadding(0, 0, dp(16), 0)
                    setOnClickListener { lifecycleScope.launch { settingsRepo.setLanguage(lang); showSettingsScreen("language") } }
                })
            }
            addView(langRow)
        })

        content.addView(settingsSection("📝  SCRIPT PREFERENCE"))
        content.addView(card {
            addView(TextView(this@ShellActivity).apply { text = "Script"; setTextColor(AppColors.ivory); setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f); setPadding(0, 0, 0, dp(8)) })
            val scriptRow = LinearLayout(this@ShellActivity).apply { orientation = LinearLayout.HORIZONTAL }
            listOf("বাংলা লিপি", "Devanagari", "Roman").forEach { script ->
                scriptRow.addView(TextView(this@ShellActivity).apply {
                    text = if (script == settings.script) "● $script" else "○ $script"
                    setTextColor(if (script == settings.script) AppColors.goldBright else AppColors.muted)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f); setPadding(0, 0, dp(12), 0)
                    setOnClickListener { lifecycleScope.launch { settingsRepo.setScript(script); showSettingsScreen("language") } }
                })
            }
            addView(scriptRow)
        })

        content.addView(settingsSection("🔤  TRANSLITERATION"))
        content.addView(card {
            addView(toggleRow("Sanskrit Transliteration", settings.transliteration) { checked ->
                lifecycleScope.launch { settingsRepo.setTransliteration(checked) }
            })
            addView(TextView(this@ShellActivity).apply {
                text = "Show romanized Sanskrit alongside Devanagari"
                setTextColor(AppColors.mutedDim); setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f); setPadding(0, dp(2), 0, 0)
            })
        })

        content.addView(settingsSection("👁  PREVIEW"))
        content.addView(card {
            addView(TextView(this@ShellActivity).apply {
                text = "ॐ अग्निमीले पुरोहितं यज्ञस्य देवमृत्विजम्।"
                setTextColor(AppColors.ivory); setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f); setLineSpacing(0f, 1.4f)
            })
        })
    }

    private suspend fun renderNotificationSettings() {
        val settings = settingsRepo.settingsFlow.first()
        settingsSubHeader("Notification Settings")

        content.addView(settingsSection("🔔  NOTIFICATIONS"))
        content.addView(card {
            addView(toggleRow("📱 App Updates", false) { })
            addView(TextView(this@ShellActivity).apply { text = "New version available alerts"; setTextColor(AppColors.mutedDim); setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f); setPadding(dp(24), 0, 0, dp(6)) })
            addView(toggleRow("📚 New Books", false) { })
            addView(TextView(this@ShellActivity).apply { text = "When new books are added to library"; setTextColor(AppColors.mutedDim); setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f); setPadding(dp(24), 0, 0, dp(6)) })
            addView(toggleRow("📖 Daily Reading Reminder", false) { })
            addView(TextView(this@ShellActivity).apply { text = "Reminder to read a mantra each day"; setTextColor(AppColors.mutedDim); setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f); setPadding(dp(24), 0, 0, dp(6)) })
        })

        content.addView(settingsSection("⏰  REMINDER TIME"))
        content.addView(card {
            addView(TextView(this@ShellActivity).apply { text = "06:00"; setTextColor(AppColors.ivory); setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f) })
            addView(TextView(this@ShellActivity).apply {
                text = "🕉 Daily Vedic Study Reminder — Read a mantra, sukta, or Ramayana shloka every day."
                setTextColor(AppColors.muted); setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f); setPadding(0, dp(8), 0, 0)
            })
        })

        val savePrefsBtn = TextView(this).apply {
            text = "💾 Save Preferences"; setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f); typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER; setPadding(0, dp(14), 0, dp(14))
        }
        GlowBox.applyTo(savePrefsBtn, GlowBox.chip(this, color = AppColors.gold, cornerRadiusDp = 12f, filled = true))
        content.addView(savePrefsBtn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(12) })
    }

    private suspend fun renderSearchSettings() {
        settingsSubHeader("Search Settings")
        content.addView(settingsSection("🔍  DEFAULT SEARCH SCOPE"))
        content.addView(card {
            val sv = settingsRepo.settingsFlow.first()
            addView(TextView(this@ShellActivity).apply { text = "Default Scope"; setTextColor(AppColors.ivory); setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f); setPadding(0, 0, 0, dp(8)) })
            val scopeRow = LinearLayout(this@ShellActivity).apply { orientation = LinearLayout.HORIZONTAL }
            listOf("All Texts", "Vedas Only", "Ramayana Only").forEach { scope ->
                scopeRow.addView(TextView(this@ShellActivity).apply {
                    text = "● $scope"; setTextColor(AppColors.goldBright)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f); setPadding(0, 0, dp(10), 0)
                })
            }
            addView(scopeRow)
        })
        content.addView(settingsSection("⚙️  SEARCH OPTIONS"))
        content.addView(card {
            addView(toggleRow("🔤 Transliteration Search", false) { })
            addView(TextView(this@ShellActivity).apply { text = "Match Roman transliterations"; setTextColor(AppColors.mutedDim); setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f); setPadding(dp(24), 0, 0, dp(6)) })
            addView(toggleRow("📜 Search Mantras", true) { })
            addView(toggleRow("📖 Search Suktas", true) { })
            addView(toggleRow("🕉 Search Mandalas", true) { })
            addView(toggleRow("🏹 Search Ramayana", true) { })
        })
        content.addView(settingsSection("🕒  RECENT SEARCHES"))
        content.addView(card {
            addView(TextView(this@ShellActivity).apply { text = "No recent searches"; setTextColor(AppColors.muted); setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f); setPadding(0, 0, 0, dp(10)) })
            val clearHistoryBtn = TextView(this@ShellActivity).apply {
                text = "Clear History"; setTextColor(AppColors.bg)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f); typeface = Typeface.DEFAULT_BOLD
                setPadding(dp(14), dp(8), dp(14), dp(8))
            }
            GlowBox.applyTo(clearHistoryBtn, GlowBox.chip(this@ShellActivity, color = AppColors.vermilion, cornerRadiusDp = 10f, filled = true))
            addView(clearHistoryBtn)
        })
        val saveSettingsBtn = TextView(this).apply {
            text = "💾 Save Settings"; setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f); typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER; setPadding(0, dp(14), 0, dp(14))
        }
        GlowBox.applyTo(saveSettingsBtn, GlowBox.chip(this, color = AppColors.gold, cornerRadiusDp = 12f, filled = true))
        content.addView(saveSettingsBtn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(12) })
    }

    private fun renderStaticPage(heading: String, body: String) {
        settingsSubHeader(heading)
        content.addView(card {
            addView(TextView(this@ShellActivity).apply {
                text = body.replace("\\n", "\n")
                setTextColor(AppColors.ivory); setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f); setLineSpacing(0f, 1.5f)
            })
        })
    }

    private fun renderFeedbackForm() {
        settingsSubHeader("Send Feedback")
        content.addView(card {
            addView(TextView(this@ShellActivity).apply { text = "💡 Send Feedback"; setTextColor(AppColors.gold); setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f); typeface = Typeface.DEFAULT_BOLD; setPadding(0, 0, 0, dp(8)) })
            addView(TextView(this@ShellActivity).apply { text = "Share your thoughts to help improve স্বাধ্যায়."; setTextColor(AppColors.muted); setPadding(0, 0, 0, dp(16)) })
            val titleField = EditText(this@ShellActivity).apply { hint = "Your name or topic"; setHintTextColor(AppColors.muted); setTextColor(AppColors.ivory); setPadding(dp(10), dp(10), dp(10), dp(10)) }
            GlowBox.applyTo(titleField, GlowBox.panel(this@ShellActivity, color = AppColors.border, fillColor = AppColors.elevated, cornerRadiusDp = 10f))
            val bodyField = EditText(this@ShellActivity).apply { hint = "Your feedback…"; setHintTextColor(AppColors.muted); setTextColor(AppColors.ivory); setPadding(dp(10), dp(10), dp(10), dp(10)); minLines = 4; gravity = Gravity.TOP }
            GlowBox.applyTo(bodyField, GlowBox.panel(this@ShellActivity, color = AppColors.border, fillColor = AppColors.elevated, cornerRadiusDp = 10f))
            addView(TextView(this@ShellActivity).apply { text = "NAME / TOPIC"; setTextColor(AppColors.gold); setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f); setPadding(0, 0, 0, dp(4)) })
            addView(titleField, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(12) })
            addView(TextView(this@ShellActivity).apply { text = "FEEDBACK"; setTextColor(AppColors.gold); setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f); setPadding(0, 0, 0, dp(4)) })
            addView(bodyField, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(12) })
            val sendFeedbackBtn = TextView(this@ShellActivity).apply {
                text = "Send Feedback"; setTextColor(AppColors.bg)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f); typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER; setPadding(0, dp(12), 0, dp(12))
                setOnClickListener { Toast.makeText(this@ShellActivity, "ধন্যবাদ!", Toast.LENGTH_SHORT).show(); settingsScreen = null; lifecycleScope.launch { renderSettings() } }
            }
            GlowBox.applyTo(sendFeedbackBtn, GlowBox.chip(this@ShellActivity, color = AppColors.gold, cornerRadiusDp = 12f, filled = true))
            addView(sendFeedbackBtn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        })
    }

    private fun renderBugReportForm() {
        settingsSubHeader("Report a Bug")
        content.addView(card {
            addView(TextView(this@ShellActivity).apply { text = "🐛 Report a Bug"; setTextColor(AppColors.gold); setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f); typeface = Typeface.DEFAULT_BOLD; setPadding(0, 0, 0, dp(4)) })
            addView(TextView(this@ShellActivity).apply { text = "Describe the issue so we can fix it quickly."; setTextColor(AppColors.muted); setPadding(0, 0, 0, dp(16)) })
            val titleField = EditText(this@ShellActivity).apply { hint = "Example: Book not opening"; setHintTextColor(AppColors.muted); setTextColor(AppColors.ivory); setPadding(dp(10), dp(10), dp(10), dp(10)) }
            GlowBox.applyTo(titleField, GlowBox.panel(this@ShellActivity, color = AppColors.border, fillColor = AppColors.elevated, cornerRadiusDp = 10f))
            val descField = EditText(this@ShellActivity).apply { hint = "Steps to reproduce the issue..."; setHintTextColor(AppColors.muted); setTextColor(AppColors.ivory); setPadding(dp(10), dp(10), dp(10), dp(10)); minLines = 4; gravity = Gravity.TOP }
            GlowBox.applyTo(descField, GlowBox.panel(this@ShellActivity, color = AppColors.border, fillColor = AppColors.elevated, cornerRadiusDp = 10f))
            val deviceField = EditText(this@ShellActivity).apply { hint = "Android version / Device model"; setHintTextColor(AppColors.muted); setTextColor(AppColors.ivory); setPadding(dp(10), dp(10), dp(10), dp(10))
                setText("Android ${android.os.Build.VERSION.RELEASE} / ${android.os.Build.MODEL}") }
            GlowBox.applyTo(deviceField, GlowBox.panel(this@ShellActivity, color = AppColors.border, fillColor = AppColors.elevated, cornerRadiusDp = 10f))
            listOf("PROBLEM TITLE" to titleField, "DESCRIPTION" to descField, "DEVICE INFO" to deviceField).forEach { (label, field) ->
                addView(TextView(this@ShellActivity).apply { text = label; setTextColor(AppColors.gold); setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f); setPadding(0, 0, 0, dp(4)) })
                addView(field, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(12) })
            }
            val sendReportBtn = TextView(this@ShellActivity).apply {
                text = "Send Report"; setTextColor(AppColors.bg)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f); typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER; setPadding(0, dp(12), 0, dp(12))
                setOnClickListener { Toast.makeText(this@ShellActivity, "রিপোর্ট পাঠানো হয়েছে। ধন্যবাদ!", Toast.LENGTH_SHORT).show(); settingsScreen = null; lifecycleScope.launch { renderSettings() } }
            }
            GlowBox.applyTo(sendReportBtn, GlowBox.chip(this@ShellActivity, color = AppColors.vermilion, cornerRadiusDp = 12f, filled = true))
            addView(sendReportBtn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        })
    }

    private fun renderAbout() {
        settingsSubHeader("About স্বাধ্যায়")
        content.addView(card {
            addView(TextView(this@ShellActivity).apply { text = "🕉"; setTextSize(TypedValue.COMPLEX_UNIT_SP, 48f); gravity = Gravity.CENTER })
            addView(TextView(this@ShellActivity).apply { text = "স্বাধ্যায়"; setTextColor(AppColors.gold); setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f); typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER; setPadding(0, dp(4), 0, dp(2)) })
            addView(TextView(this@ShellActivity).apply { text = "Version 1.0.0 (Build 1)"; setTextColor(AppColors.muted); setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f); gravity = Gravity.CENTER })
        })
        content.addView(card {
            addView(TextView(this@ShellActivity).apply { text = "About"; setTextColor(AppColors.gold); setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f); typeface = Typeface.DEFAULT_BOLD; setPadding(0, 0, 0, dp(8)) })
            addView(TextView(this@ShellActivity).apply {
                text = "স্বাধ্যায় is a digital platform dedicated to preserving and presenting the timeless knowledge of Vedic literature, Sanskrit scriptures, and the Valmiki Ramayana.\n\nThe application combines ancient wisdom with modern technology to create a simple, accessible, and immersive reading experience for students, researchers, and knowledge seekers."
                setTextColor(AppColors.ivory); setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f); setLineSpacing(0f, 1.5f); setPadding(0, 0, 0, dp(12))
            })
            val quote = TextView(this@ShellActivity).apply {
                text = "\"Knowledge preserved through time becomes wisdom for future generations.\""
                setTextColor(AppColors.gold); setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                setPadding(dp(12), dp(10), dp(12), dp(10))
            }
            GlowBox.applyTo(quote, GlowBox.panel(this@ShellActivity, color = AppColors.gold, fillColor = AppColors.elevated, cornerRadiusDp = 10f))
            addView(quote)
        })
        content.addView(card {
            addView(TextView(this@ShellActivity).apply { text = "Core Features"; setTextColor(AppColors.gold); setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f); typeface = Typeface.DEFAULT_BOLD; setPadding(0, 0, 0, dp(8)) })
            listOf(
                "🖥 Complete four Vedas with Bhāṣya packs",
                "🏹 Valmiki Ramayana — all 6 Kandas, 534 Sargas, 17,902 Shlokas",
                "🔤 Sanskrit · Word-by-word · English translation",
                "🔍 Unified search across Vedas and Ramayana",
                "📚 Digital Library with downloadable books",
                "🌙 Dark/Light/System theme support",
                "🔡 Adjustable font size and family"
            ).forEach { feature ->
                addView(TextView(this@ShellActivity).apply {
                    text = "• $feature"; setTextColor(AppColors.ivory); setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                    setPadding(0, dp(3), 0, dp(3)); setLineSpacing(0f, 1.3f)
                })
            }
        })
        content.addView(card {
            addView(TextView(this@ShellActivity).apply { text = "👨‍💻 Developer"; setTextColor(AppColors.gold); setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f); typeface = Typeface.DEFAULT_BOLD; setPadding(0, 0, 0, dp(8)) })
            addView(TextView(this@ShellActivity).apply { text = "Ashim Datta"; setTextColor(AppColors.ivory); setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f); typeface = Typeface.DEFAULT_BOLD })
            addView(TextView(this@ShellActivity).apply { text = "Founder & Developer of স্বাধ্যায়"; setTextColor(AppColors.muted); setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f) })
            addView(TextView(this@ShellActivity).apply {
                text = "Website: arsa-siddanto.blogspot.com"; setTextColor(AppColors.gold); setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f); setPadding(0, dp(4), 0, 0)
                setOnClickListener { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://arsa-siddanto.blogspot.com"))) }
            })
        })
        content.addView(TextView(this).apply {
            text = "স্বাধ্যায় v1.0.0 · Build 1\n© Copyright & Preservation\nAll rights reserved. This digital work is protected\nand preserved for educational, spiritual and\nresearch purposes.\n\nKyronix Innovation Group (KIG)\nAshim Datta\nFounder & CEO"
            setTextColor(AppColors.mutedDim); setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f); gravity = Gravity.CENTER; setPadding(0, dp(16), 0, dp(8))
        })
    }


    /** Simple two-state row (label + ⚪/⚫ indicator) — no Switch widget dependency, matches this screen's plain-text-row style. */
    private fun toggleRow(label: String, initial: Boolean, onChange: (Boolean) -> Unit): LinearLayout {
        var state = initial
        lateinit var indicator: TextView
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(6), 0, dp(6))
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        }
        row.addView(TextView(this).apply {
            text = label
            setTextColor(AppColors.ivory)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        indicator = TextView(this).apply {
            text = if (state) "চালু ●" else "○ বন্ধ"
            setTextColor(if (state) AppColors.goldBright else AppColors.muted)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        }
        row.addView(indicator)
        row.setOnClickListener {
            state = !state
            indicator.text = if (state) "চালু ●" else "○ বন্ধ"
            indicator.setTextColor(if (state) AppColors.goldBright else AppColors.muted)
            onChange(state)
        }
        return row
    }
    override fun onBackPressed() {
        if (drawerOpen) {
            closeDrawer()
        } else if (current == Tab.SETTINGS && settingsScreen != null) {
            settingsScreen = null
            content.removeAllViews()
            lifecycleScope.launch { renderSettings() }
        } else {
            @Suppress("DEPRECATION")
            super.onBackPressed()
        }
    }

}
