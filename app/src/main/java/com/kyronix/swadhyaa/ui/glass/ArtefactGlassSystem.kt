package com.kyronix.swadhyaa.ui.glass

import android.app.AlertDialog
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.util.TypedValue
import android.view.Gravity
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.kyronix.swadhyaa.ui.icons.SwadhyayIcons
import com.kyronix.swadhyaa.ui.theme.AppColors

/**
 * Persistent Liquid Glass & Motion preferences (Light + Dark Mode aware, English UI, zero emojis).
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
    DEFAULT("Default", "Balanced Apple-style frosted Liquid Glass", 1.0f, 1.0f, 1.0f, 36, true),
    FROSTED("Frosted", "Deep GPU blur with crisp readable foreground", 2.0f, 1.12f, 0.9f, 48, true),
    CRYSTAL("Crystal", "Ultra-clear thin glass with high specular rim", 0.45f, 0.72f, 1.4f, 68, true),
    LITE("Lite", "Zero blur overhead for older hardware", 0.0f, 1.12f, 0.45f, 28, false)
}

enum class MotionPreset(
    val displayName: String,
    val bounce: Float,
    val speed: Float,
    val pressScale: Float,
    val overshoot: Float
) {
    CALM("Calm", 0.2f, 1.45f, 0.98f, 0.4f),
    NORMAL("Normal", 0.5f, 1.0f, 0.96f, 1.2f),
    BOUNCY("Bouncy", 0.75f, 0.92f, 0.945f, 1.75f),
    JELLY("Jelly", 0.95f, 0.82f, 0.93f, 2.3f)
}

object ArtefactGlassSettings {
    private const val PREFS = "artefact_glass"
    private const val KEY_GLASS = "glass_preset"
    private const val KEY_MOTION = "motion_preset"
    private const val KEY_AMBIENT = "ambient_motion"

    @Volatile
    var glassPreset: GlassPreset = GlassPreset.DEFAULT
        private set

    @Volatile
    var motionPreset: MotionPreset = MotionPreset.BOUNCY
        private set

    @Volatile
    var ambientMotionEnabled: Boolean = true
        private set

    fun init(context: Context) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        glassPreset = runCatching {
            GlassPreset.valueOf(prefs.getString(KEY_GLASS, GlassPreset.DEFAULT.name) ?: GlassPreset.DEFAULT.name)
        }.getOrDefault(GlassPreset.DEFAULT)
        motionPreset = runCatching {
            MotionPreset.valueOf(prefs.getString(KEY_MOTION, MotionPreset.BOUNCY.name) ?: MotionPreset.BOUNCY.name)
        }.getOrDefault(MotionPreset.BOUNCY)
        ambientMotionEnabled = prefs.getBoolean(KEY_AMBIENT, true)
    }

    fun setGlassPreset(context: Context, preset: GlassPreset) {
        glassPreset = preset
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_GLASS, preset.name).apply()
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

    /** English, Dark-Mode aware Liquid Glass & Motion picker dialog (zero emojis). */
    fun showSettingsDialog(context: Context, onChanged: () -> Unit = {}) {
        init(context)
        val density = context.resources.displayMetrics.density
        fun dp(v: Int) = (v * density).toInt()

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(14), dp(18), dp(10))
            setBackgroundColor(AppColors.bg)
        }

        root.addView(TextView(context).apply {
            text = "GLASS PRESET"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(AppColors.goldBright)
            setPadding(0, 0, 0, dp(8))
        })

        var dialog: AlertDialog? = null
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
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                    })
                })
                setOnClickListener {
                    setGlassPreset(context, preset)
                    Toast.makeText(context, "Glass: ${preset.displayName}", Toast.LENGTH_SHORT).show()
                    dialog?.dismiss()
                    onChanged()
                }
            }
            root.addView(row)
        }

        root.addView(TextView(context).apply {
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
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(if (selected) Color.WHITE else AppColors.ivory)
                setPadding(dp(8), dp(8), dp(8), dp(8))
                background = LiquidGlass.pill(context, Candy.Mint, filled = selected, cornerRadiusDp = 12f)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = dp(4)
                }
                setOnClickListener {
                    setMotionPreset(context, mp)
                    Toast.makeText(context, "Motion: ${mp.displayName}", Toast.LENGTH_SHORT).show()
                    dialog?.dismiss()
                    onChanged()
                }
            }
            motionRow.addView(chip)
        }
        root.addView(motionRow)

        val ambientRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(12), dp(12), dp(12))
            background = LiquidGlass.pill(context, AppColors.gold, filled = false, cornerRadiusDp = 12f)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(10) }
            addView(TextView(context).apply {
                text = "Ambient Backdrop Drift"
                setTextColor(AppColors.ivory)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
            addView(TextView(context).apply {
                text = if (ambientMotionEnabled) "ON" else "OFF"
                setTextColor(if (ambientMotionEnabled) AppColors.goldBright else AppColors.muted)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                typeface = Typeface.DEFAULT_BOLD
            })
            setOnClickListener {
                setAmbientMotion(context, !ambientMotionEnabled)
                dialog?.dismiss()
                onChanged()
            }
        }
        root.addView(ambientRow)

        dialog = AlertDialog.Builder(context)
            .setTitle("Liquid Glass & Motion")
            .setView(root)
            .setPositiveButton("Close", null)
            .create()
        dialog.show()
    }
}
