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
 *  - `Candy` hues adapted for bright white Liquid Glass
 *  - Luminous light-pastel `CardTone`s (zero dark/purple cards)
 *  - `GlassStyle` presets (`Default`, `Frosted`, `Crystal`, `Lite`)
 *  - `MotionStyle` presets (`Calm`, `Normal`, `Bouncy`, `Jelly`)
 *  - Persistent `GlassSettings` + `MotionSettings` backed by `SharedPreferences("artefact_glass")`
 */
object Candy {
    val Tomato: Int = Color.parseColor("#E5484D")
    val Tangerine: Int = Color.parseColor("#EA8215")
    val Lemon: Int = Color.parseColor("#F5B749")
    val Lime: Int = Color.parseColor("#16A34A")
    val Mint: Int = Color.parseColor("#0D9488")
    val Sky: Int = Color.parseColor("#0A84FF")
    val Grape: Int = Color.parseColor("#475569")      // mapped to cool slate (no purple)
    val Bubblegum: Int = Color.parseColor("#D93E58")
    val Chip: Int = Color.parseColor("#FDE68A")
    val InkBlue: Int = Color.parseColor("#0070E0")

    val All = listOf(Tomato, Tangerine, Lemon, Lime, Mint, Sky, Grape, Bubblegum)
}

/** Airy pastel white-glass card palette matching Artefact's light Liquid Glass aesthetic. */
enum class Tone(val topHex: String, val bottomHex: String, val inkHex: String, val accentHex: String) {
    Paper("#FFFFFF", "#F4F6FA", "#0F172A", "#475569"),
    Sage("#EAFAF6", "#D6F3EC", "#0E3B33", "#0F766E"),
    Lavender("#F1F5F9", "#E6ECF4", "#0F172A", "#475569"),   // crisp silver-slate (no purple)
    Butter("#FFF8E6", "#FDEFC9", "#4A3408", "#9A6008"),
    Orchid("#ECFDF5", "#D8F6E8", "#0D3B2A", "#15803D"),   // fresh mist-mint (no purple)
    Blush("#FFF1F3", "#FCE2E7", "#4F1824", "#C82849"),
    Sky("#EEF6FF", "#DCECFF", "#0B2E59", "#0070E0"),
    Peach("#FFF3EA", "#FDE5D4", "#4E2311", "#B44B1A");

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
    DEFAULT("Default", "স্বচ্ছ সাদা ব্যালেন্সড লিকুইড গ্লাস", 1.0f, 1.0f, 1.0f, 32, true),
    FROSTED("Frosted", "বেশি ফ্রস্ট, স্পষ্ট লেখা ও উজ্জ্বল ভাব", 2.2f, 1.15f, 0.85f, 44, true),
    CRYSTAL("Crystal", "পাতলা স্বচ্ছ গ্লাস ও প্রিজম রিম", 0.35f, 0.72f, 1.35f, 64, true),
    LITE("Lite", "হালকা সাদা গ্লাস, পুরনো ফোনে দ্রুত", 0.0f, 1.12f, 0.5f, 30, false)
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

/** Persistent global Liquid Glass & Motion preferences. */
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

    /** Clean light Artefact Settings ▸ Liquid glass & motion picker dialog. */
    fun showSettingsDialog(context: Context, onChanged: () -> Unit = {}) {
        init(context)
        val density = context.resources.displayMetrics.density
        fun dp(v: Int) = (v * density).toInt()

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(14), dp(18), dp(10))
            setBackgroundColor(Color.parseColor("#F8FAFD"))
        }

        root.addView(TextView(context).apply {
            text = "গ্লাস প্রিসেট"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Candy.InkBlue)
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
                    setTextColor(if (selected) Color.WHITE else Color.parseColor("#0F172A"))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
                    typeface = Typeface.DEFAULT_BOLD
                })
                addView(TextView(context).apply {
                    text = preset.subtitle
                    setTextColor(if (selected) Color.parseColor("#E6F2FF") else Color.parseColor("#526071"))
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
            setTextColor(Candy.Mint)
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
                setTextColor(if (selected) Color.WHITE else Color.parseColor("#0F172A"))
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
