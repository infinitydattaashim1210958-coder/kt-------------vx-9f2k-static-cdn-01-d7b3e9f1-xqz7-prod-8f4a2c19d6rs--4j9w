package com.kyronix.swadhyaa.ui.glass

import android.app.AlertDialog
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.util.TypedValue
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

/**
 * Functional port of ArtefactApp/Artefact (MIT / Apache-2.0) design & motion system:
 *  - `Candy` hues from `ui/theme/ClearTheme.kt`
 *  - Dark jewel `CardTone`s from `ui/theme/ClearTheme.kt`
 *  - `GlassStyle` presets (`Default`, `Frosted`, `Crystal`, `Lite`, `MenuFrostDark`) from `ui/glass/Style.kt`
 *  - `MotionStyle` presets (`Calm`, `Normal`, `Bouncy`, `Jelly`) & `EaseCurve` from `ui/glass/Motion.kt`
 *  - Persistent `GlassSettings` + `MotionSettings` backed by `SharedPreferences("artefact_glass")`
 */
object Candy {
    val Tomato: Int = Color.parseColor("#FF5B4F")
    val Tangerine: Int = Color.parseColor("#FF9F0A")
    val Lemon: Int = Color.parseColor("#FFC21A")
    val Lime: Int = Color.parseColor("#34C759")
    val Mint: Int = Color.parseColor("#00BFB3")
    val Sky: Int = Color.parseColor("#0A84FF")
    val Grape: Int = Color.parseColor("#5E5CE6")
    val Bubblegum: Int = Color.parseColor("#FF4F8B")
    val Chip: Int = Color.parseColor("#EEF27E")
    val InkBlue: Int = Color.parseColor("#2C6DB5")

    val All = listOf(Tomato, Tangerine, Lemon, Lime, Mint, Sky, Grape, Bubblegum)
}

/** Saturated dark-jewel card palette ported from Artefact's `DarkTones`. */
enum class Tone(val topHex: String, val bottomHex: String, val inkHex: String, val accentHex: String) {
    Paper("#CBD5FF", "#9DAEF0", "#EEF1FF", "#9DB8FF"),
    Sage("#22877A", "#15605A", "#EAFBF6", "#7CE3CF"),
    Lavender("#5B4FD6", "#3F34A6", "#FFFFFF", "#D9D4FF"),
    Butter("#B38A1F", "#7C5C12", "#FFF6DA", "#FFD66B"),
    Orchid("#9A3FB5", "#66257F", "#FBE9FF", "#F0A6FF"),
    Blush("#C7415F", "#8F2644", "#FFE9EE", "#FF9DB5"),
    Sky("#2D79D6", "#1A4FA0", "#E8F3FF", "#9CCBFF"),
    Peach("#C4653A", "#8B3E1E", "#FFF1EB", "#FFC2A6");

    val topColor: Int get() = if (this == Paper) Color.argb(42, 203, 213, 255) else Color.argb(176, Color.red(Color.parseColor(topHex)), Color.green(Color.parseColor(topHex)), Color.blue(Color.parseColor(topHex)))
    val bottomColor: Int get() = if (this == Paper) Color.argb(24, 203, 213, 255) else Color.argb(156, Color.red(Color.parseColor(bottomHex)), Color.green(Color.parseColor(bottomHex)), Color.blue(Color.parseColor(bottomHex)))
    val inkColor: Int get() = Color.parseColor(inkHex)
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
    DEFAULT("Default", "স্বচ্ছ ব্যালেন্সড লিকুইড গ্লাস", 1.0f, 1.0f, 1.0f, 78, true),
    FROSTED("Frosted", "বেশি ফ্রস্ট, ব্যস্ত পাতায় স্পষ্ট লেখা", 2.4f, 1.65f, 0.9f, 92, true),
    CRYSTAL("Crystal", "পাতলা স্বচ্ছ গ্লাস ও প্রিজম রিম", 0.3f, 0.65f, 1.45f, 112, true),
    LITE("Lite", "হালকা গ্লাস, পুরনো ফোনে দ্রুত", 0.0f, 1.3f, 0.55f, 64, false)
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

/** Persistent global Liquid Glass & Motion preferences (ported from Artefact `GlassSettings` / `MotionSettings`). */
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

    /** Clean Artefact Settings ▸ Liquid glass & motion picker dialog. */
    fun showSettingsDialog(context: Context, onChanged: () -> Unit = {}) {
        init(context)
        val density = context.resources.displayMetrics.density
        fun dp(v: Int) = (v * density).toInt()

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(14), dp(18), dp(10))
        }

        root.addView(TextView(context).apply {
            text = "গ্লাস প্রিসেট"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#64B5F6"))
            setPadding(0, 0, 0, dp(8))
        })

        var dialog: AlertDialog? = null
        GlassPreset.values().forEach { preset ->
            val selected = preset == glassPreset
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(12), dp(10), dp(12), dp(10))
                background = LiquidGlass.pill(context, Candy.Sky, filled = selected, cornerRadiusDp = 14f)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(6) }
                addView(TextView(context).apply {
                    text = "${if (selected) "✓ " else ""}${preset.displayName}"
                    setTextColor(if (selected) Color.WHITE else Color.parseColor("#EEF1FF"))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
                    typeface = Typeface.DEFAULT_BOLD
                })
                addView(TextView(context).apply {
                    text = preset.subtitle
                    setTextColor(if (selected) Color.parseColor("#E8F3FF") else Color.parseColor("#9DA4B4"))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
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
            text = "মোশন ও স্প্রিং"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#00BFB3"))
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
                setTextColor(if (selected) Color.parseColor("#0B0D14") else Color.parseColor("#EEF1FF"))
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

        dialog = AlertDialog.Builder(context)
            .setTitle("Artefact Liquid Glass & Motion")
            .setView(root)
            .setPositiveButton("বন্ধ", null)
            .create()
        dialog.show()
    }
}
