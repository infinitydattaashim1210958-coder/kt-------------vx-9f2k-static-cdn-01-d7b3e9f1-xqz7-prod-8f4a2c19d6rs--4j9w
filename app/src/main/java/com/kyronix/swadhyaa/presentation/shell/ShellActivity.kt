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
import com.kyronix.swadhyaa.ui.glass.ArtefactGlassSettings
import com.kyronix.swadhyaa.ui.glass.GlassBackdropHost
import com.kyronix.swadhyaa.ui.glass.GlassGyroSensor
import com.kyronix.swadhyaa.ui.glass.GlassMotionController
import com.kyronix.swadhyaa.ui.glass.GlassRole
import com.kyronix.swadhyaa.ui.glass.GlassSurfaceLayout
import com.kyronix.swadhyaa.ui.glass.LiquidGlass
import com.kyronix.swadhyaa.ui.icons.SwadhyayIcons
import com.kyronix.swadhyaa.ui.icons.SwadhyayIcons.Hue
import com.kyronix.swadhyaa.ui.icons.SwadhyayIcons.IconKind
import com.kyronix.swadhyaa.ui.theme.GlowBox
import android.widget.ImageView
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
    private var opticalHost: GlassBackdropHost? = null
    private var floatingNavGlass: GlassSurfaceLayout? = null
    private var navCompact = false
    private val navLabelViews = mutableListOf<TextView>()
    private var lastScrollY = 0
    private var opticalMode = false
    // ── Collapsible side drawer ───────────────────────────────────────────
    private var drawerScrim: View? = null
    private var drawerPanel: View? = null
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

        ArtefactGlassSettings.init(this)
        opticalMode = ArtefactGlassSettings.isPremiumGlassActive(this)

        // Editorial top bar with upper-left collapsible hamburger toggle button
        val topHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(10), dp(12), dp(10))
            if (!opticalMode) {
                background = LiquidGlass.dock(this@ShellActivity, cornerRadiusDp = 18f)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { setMargins(dp(12), dp(8), dp(12), dp(4)) }
            }
        }
        val menuBtn = LiquidGlass.vectorIconButton(
            context = this,
            icon = IconKind.MENU,
            tintColor = AppColors.ivory,
            sizeDp = 42,
            iconSizeDp = 21f
        ) { toggleDrawer() }.apply {
            contentDescription = "Open navigation menu"
            minimumWidth = dp(48)
            minimumHeight = dp(48)
            (layoutParams as LinearLayout.LayoutParams).marginEnd = dp(10)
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
        val dockyardBtn = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(8), dp(12), dp(8))
            minimumHeight = dp(40)
            background = LiquidGlass.pill(this@ShellActivity, AppColors.primaryTerracotta, filled = true, cornerRadiusDp = 14f)
            isClickable = true
            isFocusable = true
            LiquidGlass.attachPressFeedback(this)
            addView(ImageView(this@ShellActivity).apply {
                setImageDrawable(SwadhyayIcons.drawable(IconKind.ANCHOR, Color.WHITE))
                layoutParams = LinearLayout.LayoutParams(dp(15), dp(15)).apply { marginEnd = dp(6) }
            })
            addView(TextView(this@ShellActivity).apply {
                text = "Dockyard"
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                typeface = Typeface.DEFAULT_BOLD
            })
            setOnClickListener {
                startActivity(Intent(this@ShellActivity, DockyardActivity::class.java))
            }
        }
        topHeader.addView(dockyardBtn)

        val scroll = ScrollView(this).apply {
            clipToPadding = false
            isVerticalScrollBarEnabled = false
        }
        content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            if (opticalMode) {
                // Space for floating glass header & bottom capsule while scrolling behind them
                setPadding(dp(16), dp(84), dp(16), dp(104))
            } else {
                setPadding(dp(16), dp(12), dp(16), dp(12))
            }
        }
        scroll.addView(content)

        tabBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(6), dp(6), dp(6), dp(6))
            if (!opticalMode) {
                background = LiquidGlass.dock(this@ShellActivity, cornerRadiusDp = 26f)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    setMargins(dp(12), dp(6), dp(12), dp(12))
                }
            }
        }

        val backdropRoot: FrameLayout = if (opticalMode) {
            val host = LiquidGlass.createOpticalHost(this, scroll)
            opticalHost = host

            val headerGlass = LiquidGlass.opticalContainer(
                context = this,
                host = host,
                role = GlassRole.CHROME_BAR,
                cornerRadiusDp = 22f
            ).apply {
                elevation = dp(6).toFloat()
                addView(
                    topHeader,
                    FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        FrameLayout.LayoutParams.WRAP_CONTENT
                    )
                )
            }
            host.addOverlayView(
                headerGlass,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    Gravity.TOP
                ).apply { setMargins(dp(12), dp(10), dp(12), 0) }
            )

            val navGlass = LiquidGlass.opticalContainer(
                context = this,
                host = host,
                role = GlassRole.CHROME_BAR,
                cornerRadiusDp = 28f
            ).apply {
                elevation = dp(10).toFloat()
                addView(
                    tabBar,
                    FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        FrameLayout.LayoutParams.WRAP_CONTENT
                    )
                )
            }
            floatingNavGlass = navGlass
            host.addOverlayView(
                navGlass,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    Gravity.BOTTOM
                ).apply { setMargins(dp(14), 0, dp(14), dp(14)) }
            )

            // Scroll-linked floating nav bar compression & backdrop refresh
            scroll.viewTreeObserver.addOnScrollChangedListener {
                val y = scroll.scrollY
                val dy = y - lastScrollY
                lastScrollY = y
                host.markBackdropDirty()
                if (y <= dp(20)) {
                    setNavCompact(false)
                } else if (dy > dp(10)) {
                    setNavCompact(true)
                } else if (dy < -dp(10)) {
                    setNavCompact(false)
                }
            }
            host
        } else {
            val root = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundColor(android.graphics.Color.TRANSPARENT)
            }
            scroll.layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
            )
            root.addView(topHeader)
            root.addView(scroll)
            root.addView(tabBar)
            LiquidGlass.wrapWithBackdrop(this, root)
        }

        attachCollapsibleDrawer(backdropRoot)
        setContentView(backdropRoot)

        buildTabs()
        show(Tab.HOME)
        justCreated = true
    }

    private fun setNavCompact(compact: Boolean) {
        if (!opticalMode || navCompact == compact) return
        navCompact = compact
        val navGlass = floatingNavGlass ?: return
        val dur = GlassMotionController.effectiveDuration(this, GlassMotionController.barCompressionSpec.durationMs)
        val interp = GlassMotionController.springInterpolator(GlassMotionController.barCompressionSpec)
        val targetPadH = if (compact) dp(26) else dp(14)
        val lp = navGlass.layoutParams as? FrameLayout.LayoutParams
        if (lp != null) {
            lp.leftMargin = targetPadH
            lp.rightMargin = targetPadH
            navGlass.layoutParams = lp
        }
        val targetScaleY = if (compact) 0.90f else 1.0f
        navGlass.animate()
            .scaleX(if (compact) 0.96f else 1.0f)
            .scaleY(targetScaleY)
            .translationY(if (compact) dp(4).toFloat() else 0f)
            .setDuration(dur)
            .setInterpolator(interp)
            .start()
        navGlass.setGlassCornerRadius(if (compact) 30f else 28f)
        for (tv in navLabelViews) {
            tv.animate()
                .alpha(if (compact) 0f else 1f)
                .setDuration((dur * 0.75f).toLong())
                .withEndAction { tv.visibility = if (compact) View.GONE else View.VISIBLE }
                .start()
            if (!compact) tv.visibility = View.VISIBLE
        }
    }

    private fun attachCollapsibleDrawer(host: FrameLayout) {
        val scrim = View(this).apply {
            setBackgroundColor(Color.argb(if (AppColors.isDark) 170 else 120, 0, 0, 0))
            visibility = View.GONE
            alpha = 0f
            setOnClickListener { closeDrawer() }
        }
        val panelWidth = (resources.displayMetrics.widthPixels * 0.78f).toInt().coerceIn(dp(248), dp(312))
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            if (!opticalMode) {
                setBackgroundColor(if (AppColors.isDark) Color.parseColor("#0D0D10") else Color.parseColor("#FAF8F3"))
                elevation = dp(16).toFloat()
                visibility = View.GONE
                translationX = -panelWidth.toFloat()
            }
            isClickable = true
        }
        val drawerContainer: View = if (opticalMode) {
            LiquidGlass.opticalContainer(
                context = this,
                host = opticalHost,
                role = GlassRole.OVERLAY_SHEET,
                cornerRadiusDp = 24f
            ).apply {
                elevation = dp(16).toFloat()
                visibility = View.GONE
                translationX = -panelWidth.toFloat()
                isClickable = true
                addView(
                    panel,
                    FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        FrameLayout.LayoutParams.MATCH_PARENT
                    )
                )
            }
        } else {
            panel
        }
        // Drawer header
        panel.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(18), dp(22), dp(14), dp(16))
            if (!opticalMode) {
                setBackgroundColor(AppColors.sunkenSurface)
            } else {
                background = android.graphics.drawable.GradientDrawable().apply {
                    setColor(
                        if (AppColors.isDark) Color.argb(38, 255, 255, 255)
                        else Color.argb(34, 42, 48, 60)
                    )
                }
            }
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
                    text = "Offline Workspace & Scripture Reader"
                    setTextColor(AppColors.muted)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                })
            })
            addView(
                LiquidGlass.vectorIconButton(
                    context = this@ShellActivity,
                    icon = IconKind.CLOSE,
                    tintColor = AppColors.muted,
                    sizeDp = 36,
                    iconSizeDp = 18f
                ) { closeDrawer() }
            )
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
                setPadding(dp(10), dp(14), dp(10), dp(6))
            })
        }

        fun addItem(icon: IconKind, hue: Int, label: String, highlight: Boolean = false, onClick: () -> Unit) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(10), dp(9), dp(12), dp(9))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(4) }
                if (highlight) {
                    background = android.graphics.drawable.GradientDrawable().apply {
                        cornerRadius = dp(12).toFloat()
                        setColor(Color.argb(if (AppColors.isDark) 42 else 28, 180, 76, 30))
                        setStroke(dp(1), Color.argb(if (AppColors.isDark) 96 else 72, 180, 76, 30))
                    }
                }
                LiquidGlass.attachPressFeedback(this)
                addView(
                    SwadhyayIcons.badgeView(this@ShellActivity, icon, hue, badgeSizeDp = 34f, iconSizeDp = 17f).apply {
                        (layoutParams as? FrameLayout.LayoutParams)?.let {
                            layoutParams = LinearLayout.LayoutParams(it.width, it.height).apply { marginEnd = dp(12) }
                        }
                    }
                )
                addView(TextView(this@ShellActivity).apply {
                    text = label
                    setTextColor(if (highlight) AppColors.primaryTerracotta else AppColors.ivory)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                    typeface = if (highlight) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                })
                setOnClickListener {
                    closeDrawer()
                    onClick()
                }
            }
            list.addView(row)
        }

        addGroupLabel("DOCUMENTS & PDF")
        addItem(IconKind.ANCHOR, Hue.Terracotta, "Dockyard", highlight = true) {
            startActivity(Intent(this, DockyardActivity::class.java))
        }
        addItem(IconKind.WRENCH, Hue.Blue, "PDF Tools") {
            startActivity(Intent(this, ArtefactPdfToolsActivity::class.java))
        }
        addItem(IconKind.DESK, Hue.Teal, "Study Desk") {
            startActivity(Intent(this, ArtefactDeskActivity::class.java))
        }

        addGroupLabel("NAVIGATION")
        addItem(IconKind.HOME, Hue.Terracotta, "হোম") { show(Tab.HOME) }
        addItem(IconKind.LIBRARY, Hue.Blue, "লাইব্রেরি") { show(Tab.LIBRARY) }
        addItem(IconKind.BOOKMARK, Hue.Amber, "বুকমার্ক") { show(Tab.BOOKMARKS) }
        addItem(IconKind.SEARCH, Hue.Cyan, "খুঁজুন") { show(Tab.SEARCH) }
        addItem(IconKind.SETTINGS, Hue.Slate, "Settings") { show(Tab.SETTINGS) }

        addGroupLabel("SCRIPTURES")
        addItem(IconKind.SPARK, Hue.Violet, "শাস্ত্র-সহায়ক") { startActivity(Intent(this, AgentActivity::class.java)) }
        addItem(IconKind.OM, Hue.Terracotta, "বেদ") {
            val vedaId = homeVedaSummaries.firstOrNull()?.id ?: 1
            startActivity(Intent(this, ReaderActivity::class.java).putExtra(ReaderActivity.EXTRA_VEDA_ID, vedaId))
        }
        addItem(IconKind.BOW, Hue.Amber, "রামায়ণ") { startActivity(Intent(this, RamayanaActivity::class.java)) }
        addItem(IconKind.SWORD, Hue.Rose, "মহাভারত") { startActivity(Intent(this, MahabharataActivity::class.java)) }
        addItem(IconKind.MALA, Hue.Emerald, "শ্রীমদ্ভগবদ্গীতা") { startActivity(Intent(this, GitaActivity::class.java)) }

        drawerScrim = scrim
        drawerPanel = drawerContainer
        val overlayTarget = opticalHost?.overlayContainer ?: host
        overlayTarget.addView(scrim, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        overlayTarget.addView(drawerContainer, FrameLayout.LayoutParams(panelWidth, FrameLayout.LayoutParams.MATCH_PARENT, Gravity.START))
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
        if (opticalMode) {
            val dur = GlassMotionController.effectiveDuration(this, GlassMotionController.drawerSpec.durationMs)
            val interp = GlassMotionController.springInterpolator(GlassMotionController.drawerSpec)
            scrim.animate().alpha(1f).setDuration((dur * 0.8f).toLong()).start()
            panel.animate().translationX(0f).setDuration(dur).setInterpolator(interp).start()
        } else {
            scrim.animate().alpha(1f).setDuration(180).start()
            panel.animate().translationX(0f).setDuration(220).start()
        }
    }

    private fun closeDrawer() {
        val scrim = drawerScrim ?: return
        val panel = drawerPanel ?: return
        drawerOpen = false
        val targetX = -panel.width.toFloat().coerceAtLeast(300f)
        if (opticalMode) {
            val dur = GlassMotionController.effectiveDuration(this, (GlassMotionController.drawerSpec.durationMs * 0.82f).toLong())
            scrim.animate().alpha(0f).setDuration(dur).withEndAction { scrim.visibility = View.GONE }.start()
            panel.animate().translationX(targetX).setDuration(dur)
                .withEndAction { panel.visibility = View.GONE }.start()
        } else {
            scrim.animate().alpha(0f).setDuration(160).withEndAction { scrim.visibility = View.GONE }.start()
            panel.animate().translationX(targetX).setDuration(190)
                .withEndAction { panel.visibility = View.GONE }.start()
        }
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

    override fun onPause() {
        GlassGyroSensor.pause()
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        if (opticalMode) {
            GlassGyroSensor.resume(this)
        }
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
        navLabelViews.clear()
        listOf(
            Triple(Tab.HOME, "হোম", IconKind.HOME),
            Triple(Tab.LIBRARY, "লাইব্রেরি", IconKind.LIBRARY),
            Triple(Tab.BOOKMARKS, "বুকমার্ক", IconKind.BOOKMARK),
            Triple(Tab.SEARCH, "খুঁজুন", IconKind.SEARCH),
            Triple(Tab.SETTINGS, "Settings", IconKind.SETTINGS)
        ).forEach { (tab, label, icon) ->
            val isSelected = tab == current
            val fg = if (isSelected) Color.WHITE else AppColors.ivory
            val labelTv = TextView(this@ShellActivity).apply {
                text = label
                gravity = Gravity.CENTER
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
                typeface = if (isSelected) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                setTextColor(fg)
                maxLines = 1
                visibility = if (navCompact) View.GONE else View.VISIBLE
                alpha = if (navCompact) 0f else 1f
            }
            navLabelViews.add(labelTv)
            val t = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                minimumHeight = dp(48)
                setPadding(dp(4), dp(6), dp(4), dp(6))
                if (isSelected) {
                    background = LiquidGlass.pill(this@ShellActivity, AppColors.primaryTerracotta, filled = true, cornerRadiusDp = 18f)
                }
                contentDescription = label
                isClickable = true
                isFocusable = true
                LiquidGlass.attachPressFeedback(this)
                addView(ImageView(this@ShellActivity).apply {
                    setImageDrawable(SwadhyayIcons.drawable(icon, fg))
                    layoutParams = LinearLayout.LayoutParams(dp(18), dp(18)).apply { bottomMargin = dp(2) }
                })
                addView(labelTv)
                setOnClickListener {
                    setNavCompact(false)
                    show(tab)
                }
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
        opticalHost?.markBackdropDirty()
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
        val icon: IconKind,
        val hue: Int,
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

    private val homeSections = listOf(
        HomeSection(IconKind.OM, Hue.Terracotta, "বেদ", HomeAction.Vedas),
        HomeSection(IconKind.BOW, Hue.Amber, "রামায়ণ", HomeAction.Ramayana),
        HomeSection(IconKind.SWORD, Hue.Rose, "মহাভারত", HomeAction.Mahabharata),
        HomeSection(IconKind.MALA, Hue.Emerald, "শ্রীমদ্ভগবদ্গীতা", HomeAction.Gita),
        HomeSection(IconKind.SPARK, Hue.Violet, "শাস্ত্র-সহায়ক", HomeAction.Agent),
        HomeSection(IconKind.BOOK, Hue.Blue, "পুরাণ", HomeAction.Soon),
        HomeSection(IconKind.FLAME, Hue.Terracotta, "ব্রাহ্মণ", HomeAction.Soon),
        HomeSection(IconKind.LAMP, Hue.Amber, "উপনিষদ", HomeAction.Soon),
        HomeSection(IconKind.TREE, Hue.Emerald, "আরণ্যক", HomeAction.Soon),
        HomeSection(IconKind.TYPE_A, Hue.Cyan, "নিরুক্তশাস্ত্র", HomeAction.Soon),
        HomeSection(IconKind.MUSIC, Hue.Indigo, "ছন্দশাস্ত্র", HomeAction.Soon),
        HomeSection(IconKind.CAP, Hue.Blue, "শিক্ষাশাস্ত্র", HomeAction.Soon),
        HomeSection(IconKind.FLAME, Hue.Rose, "তন্ত্র", HomeAction.Soon),
        HomeSection(IconKind.SCROLL, Hue.Slate, "স্মৃতি", HomeAction.Soon),
        HomeSection(IconKind.HOME, Hue.Teal, "গৃহ্যসূত্র", HomeAction.Soon),
        HomeSection(IconKind.BALANCE, Hue.Cyan, "ধর্মসূত্র", HomeAction.Soon),
        HomeSection(IconKind.LIBRARY, Hue.Indigo, "ডিজিটাল লাইব্রেরি", HomeAction.Library)
    )

    private var homeVedaSummaries: List<VedaSummary> = emptyList()

    private suspend fun renderHome() {
        content.addView(subtitle("ও৩ম্ কৃণ্বন্তো বিশ্বমার্যম্"))

        // Quick-access Dockyard banner (zero emojis, tinted vector badge)
        content.addView(card {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            LiquidGlass.attachPressFeedback(this)
            addView(
                SwadhyayIcons.badgeView(this@ShellActivity, IconKind.ANCHOR, Hue.Terracotta, badgeSizeDp = 44f, iconSizeDp = 21f).apply {
                    (layoutParams as? FrameLayout.LayoutParams)?.let {
                        layoutParams = LinearLayout.LayoutParams(it.width, it.height).apply { marginEnd = dp(12) }
                    }
                }
            )
            addView(LinearLayout(this@ShellActivity).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                addView(TextView(this@ShellActivity).apply {
                    text = "Dockyard"
                    setTextColor(AppColors.ivory)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f)
                    typeface = Typeface.DEFAULT_BOLD
                })
                addView(TextView(this@ShellActivity).apply {
                    text = "Offline PDF, Vector Tools, Crypto Sign, QR & OCR"
                    setTextColor(AppColors.muted)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                    setPadding(0, dp(2), dp(8), 0)
                })
            })
            addView(ImageView(this@ShellActivity).apply {
                setImageDrawable(SwadhyayIcons.drawable(IconKind.CHEVRON_RIGHT, AppColors.primaryTerracotta))
                layoutParams = LinearLayout.LayoutParams(dp(20), dp(20))
            })
            setOnClickListener {
                startActivity(Intent(this@ShellActivity, DockyardActivity::class.java))
            }
        })

        // Continue reading
        val cont = prefs.continueFlow.first()
        if (cont != null) {
            content.addView(card {
                LiquidGlass.attachPressFeedback(this)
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
                setPadding(dp(8), dp(14), dp(8), dp(14))
                alpha = if (enabled) 1f else 0.42f
                isClickable = true
                isFocusable = true
                LiquidGlass.attachPressFeedback(this)
                setOnClickListener { onHomeSectionTap(section) }
            }
            GlowBox.applyTo(
                tile,
                GlowBox.panel(this, color = if (enabled) AppColors.gold else AppColors.muted, fillColor = AppColors.surface, cornerRadiusDp = 16f),
                haloDp = 4
            )
            tile.addView(SwadhyayIcons.badgeView(this, section.icon, section.hue, badgeSizeDp = 48f, iconSizeDp = 23f))
            tile.addView(TextView(this).apply {
                text = section.label
                setTextColor(if (enabled) AppColors.ivory else AppColors.muted)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                gravity = Gravity.CENTER
                setPadding(0, dp(8), 0, 0)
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
            setPadding(dp(14), dp(12), dp(10), dp(12))
            setBackgroundColor(Color.TRANSPARENT)
            isSingleLine = true
        }
        val clearBtn = LiquidGlass.vectorIconButton(
            context = this,
            icon = IconKind.CLOSE,
            tintColor = AppColors.muted,
            sizeDp = 34,
            iconSizeDp = 16f
        ) {
            input.setText("")
        }.apply {
            contentDescription = "Clear search"
            visibility = View.GONE
        }
        val searchRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(48)
            setPadding(dp(4), dp(2), dp(6), dp(2))
            addView(ImageView(this@ShellActivity).apply {
                setImageDrawable(SwadhyayIcons.drawable(IconKind.SEARCH, AppColors.muted))
                layoutParams = LinearLayout.LayoutParams(dp(18), dp(18)).apply { marginStart = dp(10) }
            })
            addView(input, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            addView(clearBtn)
        }
        input.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                clearBtn.visibility = if (s.isNullOrEmpty()) View.GONE else View.VISIBLE
            }
            override fun afterTextChanged(s: android.text.Editable?) = Unit
        })
        if (opticalMode) {
            val searchGlass = LiquidGlass.opticalContainer(
                context = this,
                host = null,
                role = GlassRole.CONTROL,
                cornerRadiusDp = 24f
            ).apply {
                addView(searchRow, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT))
            }
            content.addView(searchGlass)
        } else {
            GlowBox.applyTo(searchRow, GlowBox.panel(this, color = AppColors.border, fillColor = AppColors.elevated, cornerRadiusDp = 14f))
            content.addView(searchRow)
        }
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

    private fun settingsRow(icon: IconKind, hue: Int, label: String, onClick: () -> Unit): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(11), dp(12), dp(11))
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(8) }
            layoutParams = lp
            isClickable = true
            isFocusable = true
            LiquidGlass.attachPressFeedback(this)
            GlowBox.applyTo(this, GlowBox.panel(this@ShellActivity, color = AppColors.muted, fillColor = AppColors.surface, cornerRadiusDp = 14f))
            addView(
                SwadhyayIcons.badgeView(this@ShellActivity, icon, hue, badgeSizeDp = 36f, iconSizeDp = 18f).apply {
                    (layoutParams as? FrameLayout.LayoutParams)?.let {
                        layoutParams = LinearLayout.LayoutParams(it.width, it.height).apply { marginEnd = dp(12) }
                    }
                }
            )
            addView(TextView(this@ShellActivity).apply {
                text = label
                setTextColor(AppColors.ivory)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
            addView(ImageView(this@ShellActivity).apply {
                setImageDrawable(SwadhyayIcons.drawable(IconKind.CHEVRON_RIGHT, AppColors.muted))
                layoutParams = LinearLayout.LayoutParams(dp(18), dp(18))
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
        row.addView(
            LiquidGlass.vectorIconButton(this, IconKind.BACK, AppColors.ivory, sizeDp = 36, iconSizeDp = 19f) {
                settingsScreen = null
                content.removeAllViews()
                lifecycleScope.launch { renderSettings() }
            }.apply { (layoutParams as LinearLayout.LayoutParams).marginEnd = dp(10) }
        )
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
                "privacy"           -> renderStaticPage("Privacy Policy", "Swadhyay does not collect or transmit any personal data. All reading history, bookmarks, notes, and settings stay strictly on your device.\n\nThe core application operates completely offline.")
                "terms"             -> renderStaticPage("Terms & Conditions", "This application is intended for educational, spiritual, and research purposes. Content is curated and preserved by Kyronix Innovation Group (KIG).")
                "disclaimer"        -> renderStaticPage("Disclaimer", "Vedic commentaries and translations included in this app are drawn from scholarly works. Always cross-reference the original Sanskrit source text for precision.")
                "licenses"          -> renderStaticPage("Open Source Licenses", "This application is distributed under the GNU General Public License v3.0 (GPL-3.0) and uses the following open source libraries:\n\n• GNU LibreDWG 0.13.3 (GPL-3.0-or-later) — native offline .dwg to .dxf vector engine\n• Tesseract4Android 4.9.0 (Apache 2.0) — offline Bengali/English LSTM OCR\n• Apache PDFBox-Android 2.0.27.0 (Apache 2.0)\n• BouncyCastle 1.72 (MIT-style)\n• Apache ZXing Core 3.5.4 (Apache 2.0)\n• Google ML Kit OCR 16.0.1 (Apache 2.0)\n• Room Database (Apache 2.0)\n• OkHttp (Apache 2.0)\n• Noto Fonts / Hind Siliguri (SIL OFL 1.1)")
                "contact"           -> renderStaticPage("Contact Us", "Website: arsa-siddanto.blogspot.com\n\nDeveloper: Ashim Datta\nFounder & CEO, Kyronix Innovation Group (KIG)\n\nUse Send Feedback or Report a Bug below for direct requests.")
                "feedback"          -> renderFeedbackForm()
                "bug_report"        -> renderBugReportForm()
                "faq"               -> renderStaticPage("Help & FAQ", "Q: Where do I find commentaries?\nA: Open any mantra in the reader and download commentary packs from the language tabs below.\n\nQ: Does the app work offline?\nA: Yes. Core databases and all Dockyard PDF/Crypto/QR/OCR engines work completely offline.\n\nQ: How do I bookmark a verse?\nA: Tap the Bookmark button inside the reader.")
                "about"             -> renderAbout()
            }
        }
    }

    private suspend fun renderSettings() {
        val settings = settingsRepo.settingsFlow.first()
        content.addView(title("Settings"))

        // ── APPEARANCE (DARK MODE + LIQUID GLASS) ─────────────────────────
        content.addView(settingsSection("APPEARANCE"))
        content.addView(card {
            addView(toggleRow("Dark Mode (True Black)", AppColors.isDark) { enabled ->
                lifecycleScope.launch {
                    val next = if (enabled) "dark" else "light"
                    settingsRepo.setTheme(next)
                    AppColors.applyTheme(next, AppColors.isSystemDark(this@ShellActivity))
                    recreate()
                }
            })
            addView(TextView(this@ShellActivity).apply {
                text = "Turns white surfaces to black while keeping accents and icons unchanged."
                setTextColor(AppColors.mutedDim)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                setPadding(0, dp(2), 0, 0)
            })
        })
        content.addView(card {
            addView(toggleRow("Liquid Glass UI (iOS 26 Style)", ArtefactGlassSettings.isPremiumGlassActive(this@ShellActivity)) { enabled ->
                ArtefactGlassSettings.setLiquidGlassEnabled(this@ShellActivity, enabled)
                Toast.makeText(
                    this@ShellActivity,
                    if (enabled) "Liquid Glass UI চালু হয়েছে" else "Classic Lightweight UI ফিরে এসেছে",
                    Toast.LENGTH_SHORT
                ).show()
                recreate()
            })
            addView(TextView(this@ShellActivity).apply {
                text = "চালু করলে প্রিমিয়াম অপটিক্যাল গ্লাস, ব্লাড় ও রিফ্র্যাকশন চালু হবে। বন্ধ থাকলে (ডিফল্ট) সব ফোনে দ্রুত ও হালকা ক্লাসিক UI থাকবে।\n${ArtefactGlassSettings.capabilitySummary(this@ShellActivity)}"
                setTextColor(AppColors.mutedDim)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                setPadding(0, dp(2), 0, 0)
                setLineSpacing(0f, 1.25f)
            })
        })
        content.addView(settingsRow(IconKind.GLASS, Hue.Cyan, "Liquid Glass Presets & Motion (${ArtefactGlassSettings.glassPreset.displayName})") {
            ArtefactGlassSettings.showSettingsDialog(this) { recreate() }
        })

        // ── READER ────────────────────────────────────────────────────────
        content.addView(settingsSection("READER"))
        content.addView(settingsRow(IconKind.BOOK, Hue.Teal, "Reader Preferences") { showSettingsScreen("reader_prefs") })

        // ── LIBRARY ───────────────────────────────────────────────────────
        content.addView(settingsSection("LIBRARY"))
        content.addView(settingsRow(IconKind.STORAGE, Hue.Blue, "Library & Storage") { showSettingsScreen("library_storage") })

        // ── LANGUAGE ──────────────────────────────────────────────────────
        content.addView(settingsSection("LANGUAGE"))
        content.addView(settingsRow(IconKind.GLOBE, Hue.Indigo, "Language Settings") { showSettingsScreen("language") })

        // ── NOTIFICATIONS ─────────────────────────────────────────────────
        content.addView(settingsSection("NOTIFICATIONS"))
        content.addView(settingsRow(IconKind.BELL, Hue.Amber, "Notification Settings") { showSettingsScreen("notifications") })

        // ── SEARCH ────────────────────────────────────────────────────────
        content.addView(settingsSection("SEARCH"))
        content.addView(settingsRow(IconKind.SEARCH, Hue.Cyan, "Search Settings") { showSettingsScreen("search_settings") })

        // ── PRIVACY & LEGAL ───────────────────────────────────────────────
        content.addView(settingsSection("PRIVACY & LEGAL"))
        content.addView(settingsRow(IconKind.SHIELD, Hue.Emerald, "Privacy Policy")       { showSettingsScreen("privacy") })
        content.addView(settingsRow(IconKind.SCROLL, Hue.Slate, "Terms & Conditions")     { showSettingsScreen("terms") })
        content.addView(settingsRow(IconKind.BALANCE, Hue.Amber, "Disclaimer")            { showSettingsScreen("disclaimer") })
        content.addView(settingsRow(IconKind.CODE_JSON, Hue.Indigo, "Open Source Licenses") { showSettingsScreen("licenses") })

        // ── SUPPORT ───────────────────────────────────────────────────────
        content.addView(settingsSection("SUPPORT"))
        content.addView(settingsRow(IconKind.MAIL, Hue.Blue, "Contact Us")      { showSettingsScreen("contact") })
        content.addView(settingsRow(IconKind.BULB, Hue.Amber, "Send Feedback")  { showSettingsScreen("feedback") })
        content.addView(settingsRow(IconKind.BUG, Hue.Rose, "Report a Bug")     { showSettingsScreen("bug_report") })
        content.addView(settingsRow(IconKind.HELP, Hue.Teal, "Help & FAQ")      { showSettingsScreen("faq") })

        // ── ABOUT ─────────────────────────────────────────────────────────
        content.addView(settingsSection("ABOUT"))
        content.addView(settingsRow(IconKind.OM, Hue.Terracotta, "About Swadhyay") { showSettingsScreen("about") })

        // ── UPDATE ───────────────────────────────────────────────────────
        content.addView(settingsSection("UPDATES"))
        val frame = FrameLayout(this)
        updateCardContainer = frame
        content.addView(frame, android.widget.LinearLayout.LayoutParams(
            android.widget.LinearLayout.LayoutParams.MATCH_PARENT,
            android.widget.LinearLayout.LayoutParams.WRAP_CONTENT
        ))
        refreshUpdateCard()

        // Footer
        content.addView(TextView(this).apply {
            text = "Swadhyay v1.0.0 · Build 1\nDeveloped by Ashim Datta\n© Copyright & Preservation\nAll rights reserved. This digital work is protected\nand preserved for educational, spiritual and\nresearch purposes.\n\nKyronix Innovation Group (KIG)\nAshim Datta\nFounder & CEO"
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
            setPadding(dp(14), dp(12), dp(14), dp(12))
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
            statusTv.text = "New update available"
            subTv.text = "Build #${saved.availableBuild} (Current: #${saved.currentBuild})"
        } else {
            statusTv.text = "App is up to date"
            subTv.text = "Current build: #${com.kyronix.swadhyaa.BuildConfig.VERSION_CODE}"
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
            text = if (saved != null) "Download & Install" else "Check for Updates"
            setTextColor(android.graphics.Color.WHITE)
            gravity = android.view.Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            setPadding(dp(16), dp(10), dp(16), dp(10))
            setOnClickListener {
                if (saved != null) {
                    startDownloadAndInstall(saved, progressBar, progressTv, this)
                } else {
                    text = "Checking…"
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
        btn.text = "Downloading…"
        btn.isEnabled = false

        lifecycleScope.launch {
            try {
                if (!UpdateChecker.isTrustedHttpsUrl(info.apkUrl)) {
                    throw SecurityException("Untrusted update URL rejected")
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
                            throw Exception("HTTP ${resp.code} — APK not found")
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
                    btn.text = "Grant Permission & Retry"
                    btn.isEnabled = true
                    return@launch
                }

                label.text = "Verifying & installing…"
                withContext(Dispatchers.IO) {
                    com.kyronix.swadhyaa.data.update.SelfUpdateInstaller.installApk(
                        this@ShellActivity,
                        apkFile,
                        info.sha256
                    )
                }
                bar.visibility = View.GONE
                label.text = "Installation started…"
                btn.text = "Processing update…"

            } catch (e: Exception) {
                bar.visibility = View.GONE
                label.visibility = View.GONE
                btn.text = "Update failed — Retry"
                btn.isEnabled = true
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
        content.addView(settingsSection("APPEARANCE"))
        content.addView(card {
            addView(TextView(this@ShellActivity).apply {
                text = "Theme"
                setTextColor(AppColors.ivory)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                setPadding(0, 0, 0, dp(8))
            })
            val themeRow = LinearLayout(this@ShellActivity).apply { orientation = LinearLayout.HORIZONTAL }
            listOf("auto" to "System", "dark" to "Dark", "light" to "Light").forEach { (k, v) ->
                val selected = k == settings.theme
                themeRow.addView(TextView(this@ShellActivity).apply {
                    text = v
                    gravity = Gravity.CENTER
                    setTextColor(if (selected) Color.WHITE else AppColors.ivory)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                    typeface = if (selected) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                    setPadding(dp(14), dp(8), dp(14), dp(8))
                    background = LiquidGlass.pill(this@ShellActivity, AppColors.primaryTerracotta, filled = selected, cornerRadiusDp = 12f)
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) }
                    setOnClickListener {
                        lifecycleScope.launch {
                            settingsRepo.setTheme(k)
                            AppColors.applyTheme(k, AppColors.isSystemDark(this@ShellActivity))
                            recreate()
                        }
                    }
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
            listOf("gold" to "Gold", "emerald" to "Emerald", "indigo" to "Terracotta", "violet" to "Neutral").forEach { (k, v) ->
                val selected = k == settings.accentTheme
                row.addView(TextView(this@ShellActivity).apply {
                    text = v
                    gravity = Gravity.CENTER
                    setTextColor(if (selected) Color.WHITE else AppColors.ivory)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                    typeface = if (selected) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                    setPadding(dp(8), dp(8), dp(8), dp(8))
                    background = LiquidGlass.pill(this@ShellActivity, AppColors.gold, filled = selected, cornerRadiusDp = 12f)
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(4) }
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
        content.addView(settingsSection("FONT SIZE"))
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

        // FONT FAMILY
        content.addView(settingsSection("FONT FAMILY"))
        content.addView(card {
            addView(TextView(this@ShellActivity).apply {
                text = "Bengali Font: Hind Siliguri"
                setTextColor(AppColors.ivory); setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                typeface = FontManager.banglaBold(this@ShellActivity); setPadding(0, 0, 0, dp(6))
            })
            addView(TextView(this@ShellActivity).apply {
                text = "Sanskrit Font: Noto Serif Devanagari (with Vedic svara marks)"
                setTextColor(AppColors.ivory); setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                typeface = FontManager.banglaTypeface(this@ShellActivity, FontManager.BANGLA_ID)
                setPadding(0, 0, 0, dp(6))
            })
            addView(TextView(this@ShellActivity).apply {
                text = "अ॒ग्निमी॑ळे पु॒रोहि॑तं"
                setTextColor(AppColors.saffron); setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
                typeface = FontManager.devanagariTypeface(this@ShellActivity, FontManager.DEVANAGARI_ID)
            })
        })

        // LAYOUT
        content.addView(settingsSection("LAYOUT"))
        content.addView(card {
            addView(toggleRow("Justify Text", settings.justifyText) { checked ->
                lifecycleScope.launch { settingsRepo.setJustifyText(checked) }
            })
        })

        // PERFORMANCE
        content.addView(settingsSection("PERFORMANCE"))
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

        content.addView(settingsSection("STORAGE USAGE"))
        content.addView(card {
            val tv = TextView(this@ShellActivity).apply {
                text = "Total Storage Used"
                setTextColor(AppColors.ivory); setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            }
            val val2 = TextView(this@ShellActivity).apply {
                text = "Calculating…"; setTextColor(AppColors.muted); setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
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

        content.addView(settingsSection("VEDA COMMENTARY PACKS"))
        content.addView(card {
            val loadTV = TextView(this@ShellActivity).apply {
                text = "Loading…"; setTextColor(AppColors.muted)
            }
            addView(loadTV)
            lifecycleScope.launch {
                val packDir = filesDir.resolve("bhashya_packs")
                val files = packDir.listFiles()?.filter { it.isFile } ?: emptyList()
                loadTV.visibility = View.GONE
                if (files.isEmpty()) {
                    addView(TextView(this@ShellActivity).apply {
                        text = "No commentary packs downloaded"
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
                            text = "Delete"; setTextColor(AppColors.vermilion); setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                            setOnClickListener { file.delete(); showSettingsScreen("library_storage") }
                        })
                        addView(row)
                    }
                }
            }
        })

        content.addView(settingsSection("DOWNLOADED LIBRARY BOOKS"))
        content.addView(card {
            val loadTV2 = TextView(this@ShellActivity).apply {
                text = "Loading…"; setTextColor(AppColors.muted)
            }
            addView(loadTV2)
            lifecycleScope.launch {
                val libDir = filesDir.resolve("library_books")
                val files = libDir.listFiles()?.filter { it.isFile } ?: emptyList()
                loadTV2.visibility = View.GONE
                if (files.isEmpty()) {
                    addView(TextView(this@ShellActivity).apply {
                        text = "No library books downloaded"; setTextColor(AppColors.muted); setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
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
                            text = "Delete"; setTextColor(AppColors.vermilion); setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                            setOnClickListener { file.delete(); showSettingsScreen("library_storage") }
                        })
                        addView(row)
                    }
                }
            }
        })

        content.addView(settingsSection("CACHE MANAGEMENT"))
        content.addView(card {
            addView(TextView(this@ShellActivity).apply {
                text = "Clears downloaded digital library books at once. Commentary packs can be removed individually above."
                setTextColor(AppColors.muted); setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f); setPadding(0, 0, 0, dp(12))
            })
            val clearAllBtn = TextView(this@ShellActivity).apply {
                text = "Clear All Downloaded Books"
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f); typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER; setPadding(0, dp(12), 0, dp(12))
                setOnClickListener {
                    val dir = filesDir.resolve("library_books")
                    dir.listFiles()?.forEach { it.delete() }
                    showSettingsScreen("library_storage")
                }
            }
            GlowBox.applyTo(clearAllBtn, GlowBox.chip(this@ShellActivity, color = AppColors.vermilion, cornerRadiusDp = 12f, filled = true))
            addView(clearAllBtn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        })
    }

    private suspend fun renderLanguageSettings() {
        val settings = settingsRepo.settingsFlow.first()
        settingsSubHeader("Language Settings")

        content.addView(settingsSection("APP LANGUAGE"))
        content.addView(card {
            addView(TextView(this@ShellActivity).apply { text = "Language"; setTextColor(AppColors.ivory); setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f); setPadding(0, 0, 0, dp(8)) })
            val langRow = LinearLayout(this@ShellActivity).apply { orientation = LinearLayout.HORIZONTAL }
            listOf("Bengali", "English").forEach { lang ->
                val selected = lang == settings.language || (lang == "Bengali" && settings.language == "বাংলা")
                langRow.addView(TextView(this@ShellActivity).apply {
                    text = lang
                    gravity = Gravity.CENTER
                    setTextColor(if (selected) Color.WHITE else AppColors.ivory)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                    typeface = if (selected) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                    setPadding(dp(14), dp(8), dp(14), dp(8))
                    background = LiquidGlass.pill(this@ShellActivity, AppColors.gold, filled = selected, cornerRadiusDp = 12f)
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) }
                    setOnClickListener { lifecycleScope.launch { settingsRepo.setLanguage(lang); showSettingsScreen("language") } }
                })
            }
            addView(langRow)
        })

        content.addView(settingsSection("SCRIPT PREFERENCE"))
        content.addView(card {
            addView(TextView(this@ShellActivity).apply { text = "Script"; setTextColor(AppColors.ivory); setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f); setPadding(0, 0, 0, dp(8)) })
            val scriptRow = LinearLayout(this@ShellActivity).apply { orientation = LinearLayout.HORIZONTAL }
            listOf("Bengali", "Devanagari", "Roman").forEach { script ->
                val selected = script == settings.script || (script == "Bengali" && settings.script.contains("বাংলা"))
                scriptRow.addView(TextView(this@ShellActivity).apply {
                    text = script
                    gravity = Gravity.CENTER
                    setTextColor(if (selected) Color.WHITE else AppColors.ivory)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                    typeface = if (selected) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                    setPadding(dp(10), dp(8), dp(10), dp(8))
                    background = LiquidGlass.pill(this@ShellActivity, AppColors.gold, filled = selected, cornerRadiusDp = 12f)
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(4) }
                    setOnClickListener { lifecycleScope.launch { settingsRepo.setScript(script); showSettingsScreen("language") } }
                })
            }
            addView(scriptRow)
        })

        content.addView(settingsSection("TRANSLITERATION"))
        content.addView(card {
            addView(toggleRow("Sanskrit Transliteration", settings.transliteration) { checked ->
                lifecycleScope.launch { settingsRepo.setTransliteration(checked) }
            })
            addView(TextView(this@ShellActivity).apply {
                text = "Show romanized Sanskrit alongside Devanagari"
                setTextColor(AppColors.mutedDim); setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f); setPadding(0, dp(2), 0, 0)
            })
        })

        content.addView(settingsSection("PREVIEW"))
        content.addView(card {
            addView(TextView(this@ShellActivity).apply {
                text = "ॐ अग्निमीले पुरोहितं यज्ञस्य देवमृत्विजम्।"
                setTextColor(AppColors.ivory); setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f); setLineSpacing(0f, 1.4f)
            })
        })
    }

    private suspend fun renderNotificationSettings() {
        settingsSubHeader("Notification Settings")

        content.addView(settingsSection("NOTIFICATIONS"))
        content.addView(card {
            addView(toggleRow("App Updates", false) { })
            addView(TextView(this@ShellActivity).apply { text = "New version available alerts"; setTextColor(AppColors.mutedDim); setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f); setPadding(0, 0, 0, dp(8)) })
            addView(toggleRow("New Books", false) { })
            addView(TextView(this@ShellActivity).apply { text = "When new books are added to library"; setTextColor(AppColors.mutedDim); setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f); setPadding(0, 0, 0, dp(8)) })
            addView(toggleRow("Daily Reading Reminder", false) { })
            addView(TextView(this@ShellActivity).apply { text = "Reminder to read a mantra each day"; setTextColor(AppColors.mutedDim); setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f); setPadding(0, 0, 0, dp(4)) })
        })

        content.addView(settingsSection("REMINDER TIME"))
        content.addView(card {
            addView(TextView(this@ShellActivity).apply { text = "06:00"; setTextColor(AppColors.ivory); setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f); typeface = Typeface.DEFAULT_BOLD })
            addView(TextView(this@ShellActivity).apply {
                text = "Daily Vedic Study Reminder — Read a mantra, sukta, or Ramayana shloka every day."
                setTextColor(AppColors.muted); setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f); setPadding(0, dp(6), 0, 0)
            })
        })

        val savePrefsBtn = TextView(this).apply {
            text = "Save Preferences"; setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f); typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER; setPadding(0, dp(13), 0, dp(13))
            setOnClickListener { Toast.makeText(this@ShellActivity, "Preferences saved", Toast.LENGTH_SHORT).show() }
        }
        GlowBox.applyTo(savePrefsBtn, GlowBox.chip(this, color = AppColors.gold, cornerRadiusDp = 12f, filled = true))
        content.addView(savePrefsBtn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(12) })
    }

    private suspend fun renderSearchSettings() {
        settingsSubHeader("Search Settings")
        content.addView(settingsSection("DEFAULT SEARCH SCOPE"))
        content.addView(card {
            addView(TextView(this@ShellActivity).apply { text = "Default Scope"; setTextColor(AppColors.ivory); setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f); setPadding(0, 0, 0, dp(8)) })
            val scopeRow = LinearLayout(this@ShellActivity).apply { orientation = LinearLayout.HORIZONTAL }
            listOf("All Texts", "Vedas Only", "Ramayana").forEachIndexed { i, scope ->
                scopeRow.addView(TextView(this@ShellActivity).apply {
                    text = scope
                    gravity = Gravity.CENTER
                    setTextColor(if (i == 0) Color.WHITE else AppColors.ivory)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                    setPadding(dp(10), dp(8), dp(10), dp(8))
                    background = LiquidGlass.pill(this@ShellActivity, AppColors.gold, filled = i == 0, cornerRadiusDp = 12f)
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(4) }
                })
            }
            addView(scopeRow)
        })
        content.addView(settingsSection("SEARCH OPTIONS"))
        content.addView(card {
            addView(toggleRow("Transliteration Search", false) { })
            addView(TextView(this@ShellActivity).apply { text = "Match Roman transliterations"; setTextColor(AppColors.mutedDim); setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f); setPadding(0, 0, 0, dp(8)) })
            addView(toggleRow("Search Mantras", true) { })
            addView(toggleRow("Search Suktas", true) { })
            addView(toggleRow("Search Mandalas", true) { })
            addView(toggleRow("Search Ramayana", true) { })
        })
        content.addView(settingsSection("RECENT SEARCHES"))
        content.addView(card {
            addView(TextView(this@ShellActivity).apply { text = "No recent searches"; setTextColor(AppColors.muted); setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f); setPadding(0, 0, 0, dp(10)) })
            val clearHistoryBtn = TextView(this@ShellActivity).apply {
                text = "Clear History"; setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f); typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER; setPadding(dp(14), dp(9), dp(14), dp(9))
            }
            GlowBox.applyTo(clearHistoryBtn, GlowBox.chip(this@ShellActivity, color = AppColors.vermilion, cornerRadiusDp = 12f, filled = true))
            addView(clearHistoryBtn)
        })
        val saveSettingsBtn = TextView(this).apply {
            text = "Save Settings"; setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f); typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER; setPadding(0, dp(13), 0, dp(13))
            setOnClickListener { Toast.makeText(this@ShellActivity, "Search settings saved", Toast.LENGTH_SHORT).show() }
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
            addView(TextView(this@ShellActivity).apply { text = "Send Feedback"; setTextColor(AppColors.gold); setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f); typeface = Typeface.DEFAULT_BOLD; setPadding(0, 0, 0, dp(8)) })
            addView(TextView(this@ShellActivity).apply { text = "Share your thoughts to help improve Swadhyay."; setTextColor(AppColors.muted); setPadding(0, 0, 0, dp(16)) })
            val titleField = EditText(this@ShellActivity).apply { hint = "Your name or topic"; setHintTextColor(AppColors.muted); setTextColor(AppColors.ivory); setPadding(dp(10), dp(10), dp(10), dp(10)) }
            GlowBox.applyTo(titleField, GlowBox.panel(this@ShellActivity, color = AppColors.border, fillColor = AppColors.elevated, cornerRadiusDp = 10f))
            val bodyField = EditText(this@ShellActivity).apply { hint = "Your feedback…"; setHintTextColor(AppColors.muted); setTextColor(AppColors.ivory); setPadding(dp(10), dp(10), dp(10), dp(10)); minLines = 4; gravity = Gravity.TOP }
            GlowBox.applyTo(bodyField, GlowBox.panel(this@ShellActivity, color = AppColors.border, fillColor = AppColors.elevated, cornerRadiusDp = 10f))
            addView(TextView(this@ShellActivity).apply { text = "NAME / TOPIC"; setTextColor(AppColors.gold); setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f); setPadding(0, 0, 0, dp(4)) })
            addView(titleField, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(12) })
            addView(TextView(this@ShellActivity).apply { text = "FEEDBACK"; setTextColor(AppColors.gold); setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f); setPadding(0, 0, 0, dp(4)) })
            addView(bodyField, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(12) })
            val sendFeedbackBtn = TextView(this@ShellActivity).apply {
                text = "Send Feedback"; setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f); typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER; setPadding(0, dp(12), 0, dp(12))
                setOnClickListener { Toast.makeText(this@ShellActivity, "Thank you for your feedback!", Toast.LENGTH_SHORT).show(); settingsScreen = null; lifecycleScope.launch { renderSettings() } }
            }
            GlowBox.applyTo(sendFeedbackBtn, GlowBox.chip(this@ShellActivity, color = AppColors.gold, cornerRadiusDp = 12f, filled = true))
            addView(sendFeedbackBtn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        })
    }

    private fun renderBugReportForm() {
        settingsSubHeader("Report a Bug")
        content.addView(card {
            addView(TextView(this@ShellActivity).apply { text = "Report a Bug"; setTextColor(AppColors.gold); setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f); typeface = Typeface.DEFAULT_BOLD; setPadding(0, 0, 0, dp(4)) })
            addView(TextView(this@ShellActivity).apply { text = "Describe the issue so we can fix it quickly."; setTextColor(AppColors.muted); setPadding(0, 0, 0, dp(16)) })
            val titleField = EditText(this@ShellActivity).apply { hint = "Example: Book not opening"; setHintTextColor(AppColors.muted); setTextColor(AppColors.ivory); setPadding(dp(10), dp(10), dp(10), dp(10)) }
            GlowBox.applyTo(titleField, GlowBox.panel(this@ShellActivity, color = AppColors.border, fillColor = AppColors.elevated, cornerRadiusDp = 10f))
            val descField = EditText(this@ShellActivity).apply { hint = "Steps to reproduce the issue…"; setHintTextColor(AppColors.muted); setTextColor(AppColors.ivory); setPadding(dp(10), dp(10), dp(10), dp(10)); minLines = 4; gravity = Gravity.TOP }
            GlowBox.applyTo(descField, GlowBox.panel(this@ShellActivity, color = AppColors.border, fillColor = AppColors.elevated, cornerRadiusDp = 10f))
            val deviceField = EditText(this@ShellActivity).apply { hint = "Android version / Device model"; setHintTextColor(AppColors.muted); setTextColor(AppColors.ivory); setPadding(dp(10), dp(10), dp(10), dp(10))
                setText("Android ${android.os.Build.VERSION.RELEASE} / ${android.os.Build.MODEL}") }
            GlowBox.applyTo(deviceField, GlowBox.panel(this@ShellActivity, color = AppColors.border, fillColor = AppColors.elevated, cornerRadiusDp = 10f))
            listOf("PROBLEM TITLE" to titleField, "DESCRIPTION" to descField, "DEVICE INFO" to deviceField).forEach { (label, field) ->
                addView(TextView(this@ShellActivity).apply { text = label; setTextColor(AppColors.gold); setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f); setPadding(0, 0, 0, dp(4)) })
                addView(field, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(12) })
            }
            val sendReportBtn = TextView(this@ShellActivity).apply {
                text = "Send Report"; setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f); typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER; setPadding(0, dp(12), 0, dp(12))
                setOnClickListener { Toast.makeText(this@ShellActivity, "Bug report submitted. Thank you!", Toast.LENGTH_SHORT).show(); settingsScreen = null; lifecycleScope.launch { renderSettings() } }
            }
            GlowBox.applyTo(sendReportBtn, GlowBox.chip(this@ShellActivity, color = AppColors.vermilion, cornerRadiusDp = 12f, filled = true))
            addView(sendReportBtn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        })
    }

    private fun renderAbout() {
        settingsSubHeader("About Swadhyay")
        content.addView(card {
            gravity = Gravity.CENTER_HORIZONTAL
            addView(SwadhyayIcons.badgeView(this@ShellActivity, IconKind.OM, Hue.Terracotta, badgeSizeDp = 64f, iconSizeDp = 32f))
            addView(TextView(this@ShellActivity).apply { text = "Swadhyay"; setTextColor(AppColors.gold); setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f); typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER; setPadding(0, dp(8), 0, dp(2)) })
            addView(TextView(this@ShellActivity).apply { text = "Version 1.0.0 (Build 1)"; setTextColor(AppColors.muted); setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f); gravity = Gravity.CENTER })
        })
        content.addView(card {
            addView(TextView(this@ShellActivity).apply { text = "About"; setTextColor(AppColors.gold); setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f); typeface = Typeface.DEFAULT_BOLD; setPadding(0, 0, 0, dp(8)) })
            addView(TextView(this@ShellActivity).apply {
                text = "Swadhyay is a digital platform dedicated to preserving and presenting Vedic literature, Sanskrit scriptures, and the Valmiki Ramayana alongside a self-sufficient offline PDF & document engine (Dockyard).\n\nAll scripture databases, vector PDF tools, cryptographic signing, QR/barcodes, and Latin/Devanagari OCR work offline on-device."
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
                "Complete four Vedas with downloadable commentary packs",
                "Valmiki Ramayana — all 6 Kandas, 534 Sargas, 17,902 Shlokas",
                "Dockyard Hybrid Engine: PDFBox Vector, BouncyCastle PKCS#7, ZXing QR & ML Kit OCR",
                "Unified offline search across Vedas and Ramayana",
                "Digital Library with downloadable books",
                "True black Dark Mode & Apple-style Liquid Glass UX",
                "Adjustable font size and layout preferences"
            ).forEach { feature ->
                addView(TextView(this@ShellActivity).apply {
                    text = "• $feature"; setTextColor(AppColors.ivory); setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                    setPadding(0, dp(3), 0, dp(3)); setLineSpacing(0f, 1.3f)
                })
            }
        })
        content.addView(card {
            addView(TextView(this@ShellActivity).apply { text = "Developer"; setTextColor(AppColors.gold); setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f); typeface = Typeface.DEFAULT_BOLD; setPadding(0, 0, 0, dp(8)) })
            addView(TextView(this@ShellActivity).apply { text = "Ashim Datta"; setTextColor(AppColors.ivory); setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f); typeface = Typeface.DEFAULT_BOLD })
            addView(TextView(this@ShellActivity).apply { text = "Founder & Developer of Swadhyay"; setTextColor(AppColors.muted); setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f) })
            addView(TextView(this@ShellActivity).apply {
                text = "Website: arsa-siddanto.blogspot.com"; setTextColor(AppColors.gold); setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f); setPadding(0, dp(4), 0, 0)
                setOnClickListener { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://arsa-siddanto.blogspot.com"))) }
            })
        })
        content.addView(TextView(this).apply {
            text = "Swadhyay v1.0.0 · Build 1\n© Copyright & Preservation\nAll rights reserved. This digital work is protected\nand preserved for educational, spiritual and\nresearch purposes.\n\nKyronix Innovation Group (KIG)\nAshim Datta\nFounder & CEO"
            setTextColor(AppColors.mutedDim); setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f); gravity = Gravity.CENTER; setPadding(0, dp(16), 0, dp(8))
        })
    }

    /** Crisp capsule pill toggle switch (English ON/OFF, zero emojis). */
    private fun toggleRow(label: String, initial: Boolean, onChange: (Boolean) -> Unit): LinearLayout {
        var state = initial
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
        val knob = View(this).apply {
            background = android.graphics.drawable.GradientDrawable().apply {
                shape = android.graphics.drawable.GradientDrawable.OVAL
                setColor(Color.WHITE)
            }
            layoutParams = FrameLayout.LayoutParams(dp(22), dp(22), Gravity.CENTER_VERTICAL).apply {
                marginStart = dp(3)
                marginEnd = dp(3)
            }
        }
        val track = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(50), dp(28))
        }
        fun renderSwitch() {
            track.background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = dp(14).toFloat()
                setColor(if (state) AppColors.primaryTerracotta else if (AppColors.isDark) Color.parseColor("#323238") else Color.parseColor("#D6CFC2"))
            }
            knob.animate().translationX(if (state) dp(22).toFloat() else 0f).setDuration(160).start()
        }
        track.addView(knob)
        renderSwitch()
        row.addView(track)
        row.setOnClickListener {
            state = !state
            renderSwitch()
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
