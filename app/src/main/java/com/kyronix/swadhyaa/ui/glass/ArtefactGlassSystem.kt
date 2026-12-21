package com.kyronix.swadhyaa.ui.glass

import android.app.AlertDialog
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.kyronix.swadhyaa.ui.icons.SwadhyayIcons
import com.kyronix.swadhyaa.ui.theme.AppColors

/**
 * Persistent Liquid Glass & Motion preferences (Light + Dark Mode aware, zero emojis).
 *
 * IMPORTANT: [ArtefactGlassSettings.liquidGlassEnabled] defaults to `false` so low-end
 * devices keep the exact lightweight classic UI with zero AGSL shader, RenderNode backdrop,
 * or gyroscope sensor overhead unless the user explicitly turns it on in Settings.
 */
object Candy {
    val Tomato: Int = Color.parseColor("#B42318")
    val Tangerine: Int = Color.parseColor("#943C16")
    val Lemon: Int = Color.parseColor("#9A6B1A")
    val Lime: Int = Color.parseColor("#1F6E4A")
    val Mint: Int = Color.parseColor("#1F6E4A")
    val Sky: Int = Color.parseColor("#B44C1E")
    val Grape: Int = Color.parseColor("#635D52")
    val Bubblegum: Int = Color.parseColor("#B42318")
    val Chip: Int = Color.parseColor("#F1ECE1")
    val InkBlue: Int = Color.parseColor("#B44C1E")

    val All = listOf(Tomato, Tangerine, Lemon, Lime, Mint, Sky, Grape, Bubblegum)
}

enum class Tone(val topHex: String, val bottomHex: String, val inkHex: String, val accentHex: String) {
    Paper("#FFFFFF", "#FAF8F3", "#1C1A16", "#635D52"),
    Sage("#F4F7F4", "#EAF1EC", "#1C1A16", "#1F6E4A"),
    Lavender("#FAF8F3", "#F1ECE1", "#1C1A16", "#635D52"),
    Butter("#FCF8EE", "#F5ECD8", "#1C1A16", "#9A6B1A"),
    Orchid("#F4F7F4", "#E9F1EB", "#1C1A16", "#1F6E4A"),
    Blush("#FCF3F2", "#F7E6E4", "#1C1A16", "#B42318"),
    Sky("#FDF6F1", "#F7EAE0", "#1C1A16", "#B44C1E"),
    Peach("#FDF5EE", "#F6E7D9", "#1C1A16", "#943C16");

    val topColor: Int
        get() = Color.argb(
            234,
            Color.red(Color.parseColor(topHex)),
            Color.green(Color.parseColor(topHex)),
            Color.blue(Color.parseColor(topHex))
        )
    val bottomColor: Int
        get() = Color.argb(
            214,
            Color.red(Color.parseColor(bottomHex)),
            Color.green(Color.parseColor(bottomHex)),
            Color.blue(Color.parseColor(bottomHex))
        )
    val inkColor: Int get() = if (AppColors.isDark) Color.parseColor("#F5F5F7") else Color.parseColor(inkHex)
    val accentColor: Int get() = Color.parseColor(accentHex)

    companion object {
        fun forIndex(index: Int): Tone {
            val cycle = listOf(Sky, Sage, Lavender, Butter, Orchid, Blush, Peach, Paper)
            return cycle[((index % cycle.size) + cycle.size) % cycle.size]
        }
    }
}

enum class GlassPreset(
    val displayName: String,
    val subtitle: String,
    val blurScale: Float,
    val tintScale: Float,
    val specularScale: Float,
    val rimAlpha: Int,
    val refraction: Boolean
) {
    DEFAULT("Standard", "Balanced optical refraction, blur & clear readability", 1.0f, 1.0f, 1.0f, 36, true),
    CRYSTAL("Crystal", "High clarity, stronger curved edge & sharp rim", 0.45f, 0.72f, 1.4f, 68, true),
    FROSTED("Frosted", "Deep GPU blur, softer transparency & high contrast", 2.0f, 1.12f, 0.9f, 48, true),
    LITE("Ultra Lite", "Lightweight translucent glass — no shader or blur cost", 0.0f, 1.12f, 0.45f, 28, false)
}

enum class MotionPreset(
    val displayName: String,
    val bounce: Float,
    val speed: Float,
    val pressScale: Float,
    val overshoot: Float
) {
    CALM("Calm", 0.2f, 1.35f, 0.98f, 0.4f),
    NORMAL("Normal", 0.5f, 1.0f, 0.96f, 1.0f),
    BOUNCY("Responsive", 0.68f, 0.96f, 0.95f, 1.35f),
    JELLY("Playful", 0.85f, 0.88f, 0.935f, 1.75f)
}

object ArtefactGlassSettings {
    private const val PREFS = "artefact_glass"
    private const val KEY_LIQUID_GLASS_ENABLED = "liquid_glass_enabled"
    private const val KEY_GYRO_ENABLED = "gyro_lighting_enabled"
    private const val KEY_GLASS = "glass_preset"
    private const val KEY_MOTION = "motion_preset"
    private const val KEY_AMBIENT = "ambient_motion"

    /**
     * Master opt-in switch for the premium iOS 26-inspired Liquid Glass UX.
     * Defaults to `false` so older/budget phones keep the classic lightweight UI unchanged.
     */
    @Volatile
    var liquidGlassEnabled: Boolean = false
        private set

    @Volatile
    var gyroEnabled: Boolean = true
        private set

    @Volatile
    var glassPreset: GlassPreset = GlassPreset.DEFAULT
        private set

    @Volatile
    var motionPreset: MotionPreset = MotionPreset.NORMAL
        private set

    @Volatile
    var ambientMotionEnabled: Boolean = true
        private set

    @Volatile
    private var initialized: Boolean = false

    fun init(context: Context) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        liquidGlassEnabled = prefs.getBoolean(KEY_LIQUID_GLASS_ENABLED, false)
        gyroEnabled = prefs.getBoolean(KEY_GYRO_ENABLED, true)
        glassPreset = runCatching {
            GlassPreset.valueOf(prefs.getString(KEY_GLASS, GlassPreset.DEFAULT.name) ?: GlassPreset.DEFAULT.name)
        }.getOrDefault(GlassPreset.DEFAULT)
        motionPreset = runCatching {
            MotionPreset.valueOf(prefs.getString(KEY_MOTION, MotionPreset.NORMAL.name) ?: MotionPreset.NORMAL.name)
        }.getOrDefault(MotionPreset.NORMAL)
        ambientMotionEnabled = prefs.getBoolean(KEY_AMBIENT, true)
        initialized = true
    }

    fun isInitialized(): Boolean = initialized

    fun isPremiumGlassActive(context: Context): Boolean {
        if (!initialized) init(context)
        return liquidGlassEnabled
    }

    fun setLiquidGlassEnabled(context: Context, enabled: Boolean) {
        liquidGlassEnabled = enabled
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_LIQUID_GLASS_ENABLED, enabled).apply()
        GlassGyroSensor.refreshState(context)
    }

    fun setGyroEnabled(context: Context, enabled: Boolean) {
        gyroEnabled = enabled
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_GYRO_ENABLED, enabled).apply()
        GlassGyroSensor.refreshState(context)
    }

    fun setGlassPreset(context: Context, preset: GlassPreset) {
        glassPreset = preset
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_GLASS, preset.name).apply()
        GlassGyroSensor.refreshState(context)
    }

    fun setMotionPreset(context: Context, preset: MotionPreset) {
        motionPreset = preset
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_MOTION, preset.name).apply()
    }

    fun setAmbientMotion(context: Context, enabled: Boolean) {
        ambientMotionEnabled = enabled
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_AMBIENT, enabled).apply()
    }

    fun capabilitySummary(context: Context): String {
        val activeTier = GlassPerformanceController.resolveTier(context)
        return if (!liquidGlassEnabled) {
            "Off · Device supports: ${GlassPerformanceController.deviceCapabilityTier().shortLabel}"
        } else {
            "${activeTier.shortLabel} · ${glassPreset.displayName}"
        }
    }

    /** Dark-Mode aware Liquid Glass & Motion configuration dialog (zero emojis). */
    fun showSettingsDialog(context: Context, onChanged: () -> Unit = {}) {
        init(context)
        val density = context.resources.displayMetrics.density
        fun dp(v: Int) = (v * density).toInt()

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(14), dp(18), dp(10))
            setBackgroundColor(AppColors.bg)
        }

        var dialog: AlertDialog? = null

        fun addToggleCard(title: String, subtitle: String, checked: Boolean, onToggle: (Boolean) -> Unit) {
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(12), dp(12), dp(12), dp(12))
                background = LiquidGlass.pill(context, AppColors.primaryTerracotta, filled = false, cornerRadiusDp = 14f)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(8) }
                addView(LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                    addView(TextView(context).apply {
                        text = title
                        setTextColor(AppColors.ivory)
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
                        typeface = Typeface.DEFAULT_BOLD
                    })
                    addView(TextView(context).apply {
                        text = subtitle
                        setTextColor(AppColors.muted)
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                        setPadding(0, dp(2), dp(8), 0)
                    })
                })
                val track = FrameLayout(context).apply {
                    layoutParams = LinearLayout.LayoutParams(dp(46), dp(26))
                    background = android.graphics.drawable.GradientDrawable().apply {
                        cornerRadius = dp(13).toFloat()
                        setColor(if (checked) AppColors.primaryTerracotta else if (AppColors.isDark) Color.parseColor("#323238") else Color.parseColor("#D6CFC2"))
                    }
                    addView(View(context).apply {
                        background = android.graphics.drawable.GradientDrawable().apply {
                            shape = android.graphics.drawable.GradientDrawable.OVAL
                            setColor(Color.WHITE)
                        }
                        layoutParams = FrameLayout.LayoutParams(dp(20), dp(20), Gravity.CENTER_VERTICAL).apply {
                            marginStart = dp(if (checked) 23 else 3)
                        }
                    })
                }
                addView(track)
                setOnClickListener {
                    onToggle(!checked)
                    dialog?.dismiss()
                    onChanged()
                }
            }
            root.addView(row)
        }

        // Master Opt-In Switch
        addToggleCard(
            title = "Liquid Glass UI (iOS 26 Style)",
            subtitle = if (liquidGlassEnabled) {
                "ON · Active tier: ${GlassPerformanceController.resolveTier(context).shortLabel}"
            } else {
                "OFF (Default) · Classic lightweight UI for all phones. Turn ON to enable optical refraction."
            },
            checked = liquidGlassEnabled
        ) { next ->
            setLiquidGlassEnabled(context, next)
            Toast.makeText(
                context,
                if (next) "Liquid Glass UI enabled" else "Classic lightweight UI restored",
                Toast.LENGTH_SHORT
            ).show()
        }

        // Device tier info banner
        val deviceTier = GlassPerformanceController.deviceCapabilityTier()
        root.addView(TextView(context).apply {
            text = "Device capability: ${deviceTier.shortLabel}\n${deviceTier.detailLabel}"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            setTextColor(AppColors.muted)
            setPadding(dp(10), dp(8), dp(10), dp(10))
            background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = dp(10).toFloat()
                setColor(AppColors.sunkenSurface)
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(12) }
        })

        // Presets (enabled when Liquid Glass is ON)
        val optionsAlpha = if (liquidGlassEnabled) 1f else 0.45f
        val optionsContainer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            alpha = optionsAlpha
        }

        optionsContainer.addView(TextView(context).apply {
            text = "MATERIAL PRESET"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(AppColors.goldBright)
            setPadding(0, 0, 0, dp(8))
        })

        GlassPreset.values().forEach { preset ->
            val selected = preset == glassPreset
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(12), dp(10), dp(12), dp(10))
                background = LiquidGlass.pill(context, Candy.Sky, filled = selected, cornerRadiusDp = 12f)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(6) }
                if (selected) {
                    addView(ImageView(context).apply {
                        setImageDrawable(SwadhyayIcons.drawable(SwadhyayIcons.IconKind.CHECK, Color.WHITE))
                        layoutParams = LinearLayout.LayoutParams(dp(16), dp(16)).apply { marginEnd = dp(8) }
                    })
                }
                addView(LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                    addView(TextView(context).apply {
                        text = preset.displayName
                        setTextColor(if (selected) Color.WHITE else AppColors.ivory)
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
                        typeface = Typeface.DEFAULT_BOLD
                    })
                    addView(TextView(context).apply {
                        text = preset.subtitle
                        setTextColor(if (selected) Color.parseColor("#FBEAE1") else AppColors.muted)
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                    })
                })
                isEnabled = liquidGlassEnabled
                setOnClickListener {
                    if (!liquidGlassEnabled) return@setOnClickListener
                    setGlassPreset(context, preset)
                    Toast.makeText(context, "Glass: ${preset.displayName}", Toast.LENGTH_SHORT).show()
                    dialog?.dismiss()
                    onChanged()
                }
            }
            optionsContainer.addView(row)
        }

        optionsContainer.addView(TextView(context).apply {
            text = "MOTION & SPRING"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(AppColors.groundedGreen)
            setPadding(0, dp(10), 0, dp(8))
        })

        val motionRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        MotionPreset.values().forEach { mp ->
            val selected = mp == motionPreset
            val chip = TextView(context).apply {
                text = mp.displayName
                gravity = Gravity.CENTER
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(if (selected) Color.WHITE else AppColors.ivory)
                setPadding(dp(6), dp(9), dp(6), dp(9))
                background = LiquidGlass.pill(context, Candy.Mint, filled = selected, cornerRadiusDp = 12f)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = dp(4)
                }
                isEnabled = liquidGlassEnabled
                setOnClickListener {
                    if (!liquidGlassEnabled) return@setOnClickListener
                    setMotionPreset(context, mp)
                    Toast.makeText(context, "Motion: ${mp.displayName}", Toast.LENGTH_SHORT).show()
                    dialog?.dismiss()
                    onChanged()
                }
            }
            motionRow.addView(chip)
        }
        optionsContainer.addView(motionRow)

        val extraRowSpacer = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(10) }

        fun addMiniToggle(label: String, enabled: Boolean, onFlip: (Boolean) -> Unit) {
            optionsContainer.addView(LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(12), dp(11), dp(12), dp(11))
                background = LiquidGlass.pill(context, AppColors.gold, filled = false, cornerRadiusDp = 12f)
                layoutParams = extraRowSpacer
                addView(TextView(context).apply {
                    text = label
                    setTextColor(AppColors.ivory)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                })
                addView(TextView(context).apply {
                    text = if (enabled) "ON" else "OFF"
                    setTextColor(if (enabled) AppColors.goldBright else AppColors.muted)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                    typeface = Typeface.DEFAULT_BOLD
                })
                isEnabled = liquidGlassEnabled
                setOnClickListener {
                    if (!liquidGlassEnabled) return@setOnClickListener
                    onFlip(!enabled)
                    dialog?.dismiss()
                    onChanged()
                }
            })
        }

        addMiniToggle("Tilt Specular Lighting (Gyro)", gyroEnabled) { setGyroEnabled(context, it) }
        addMiniToggle("Ambient Backdrop Drift", ambientMotionEnabled) { setAmbientMotion(context, it) }

        root.addView(optionsContainer)

        val scroll = ScrollView(context).apply { addView(root) }
        dialog = AlertDialog.Builder(context)
            .setTitle("Liquid Glass UI")
            .setView(scroll)
            .setPositiveButton("Close", null)
            .create()
        dialog.show()
    }
}
