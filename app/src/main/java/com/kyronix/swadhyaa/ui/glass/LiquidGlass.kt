package com.kyronix.swadhyaa.ui.glass

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.graphics.RenderEffect
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.os.Build
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.kyronix.swadhyaa.ui.theme.AppColors

/**
 * Pure White Artefact-style Liquid Glass UI Kit for Android View API 24+.
 *
 * Dynamically reads [ArtefactGlassSettings] (`Default`, `Frosted`, `Crystal`, `Lite`)
 * and `MotionPreset` (`Calm`, `Normal`, `Bouncy`, `Jelly`) so Settings updates glass
 * clarity, specular sheen, rim light, and spring physics across every screen.
 */
object LiquidGlass {

    private const val GLASS_PADDED_TAG = "liquid_glass_padded"

    private fun dp(context: Context, value: Float): Int =
        (value * context.resources.displayMetrics.density).toInt()

    private fun withAlpha(color: Int, alpha: Int): Int =
        Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))

    /** Multi-layer luminous white frosted glass surface driven by [GlassPreset]. */
    fun surface(
        context: Context,
        tintColor: Int = AppColors.glassFill,
        rimColor: Int = AppColors.glassRimSoft,
        cornerRadiusDp: Float = 20f,
        strokeWidthDp: Float = 1f,
        specularAlpha: Int = 110,
        withAmbientHalo: Boolean = false
    ): LayerDrawable {
        val preset = ArtefactGlassSettings.glassPreset
        val radiusPx = cornerRadiusDp.coerceAtLeast(2f) * context.resources.displayMetrics.density
        val strokePx = (strokeWidthDp * context.resources.displayMetrics.density).toInt().coerceAtLeast(1)

        val scaledTintAlpha = (Color.alpha(tintColor) * preset.tintScale).toInt().coerceIn(115, 248)
        val scaledSpecular = (specularAlpha * preset.specularScale).toInt().coerceIn(0, 220)
        val rawRimAlpha = if (Color.alpha(rimColor) > 180) preset.rimAlpha else Color.alpha(rimColor)
        val scaledRimAlpha = (rawRimAlpha * (preset.rimAlpha / 32f)).toInt().coerceIn(16, 86)

        val layers = mutableListOf<Drawable>()

        // Subtle soft shadow halo under floating docks/cards on white canvas
        if (withAmbientHalo) {
            layers.add(GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = radiusPx + dp(context, 1.5f)
                setColor(Color.TRANSPARENT)
                setStroke(dp(context, 2.5f).coerceAtLeast(2), Color.argb(14, 15, 23, 42))
            })
        }

        // Frosted white translucent body gradient (brighter top lip)
        val topTint = withAlpha(
            Color.rgb(
                (Color.red(tintColor) + 12).coerceAtMost(255),
                (Color.green(tintColor) + 12).coerceAtMost(255),
                (Color.blue(tintColor) + 14).coerceAtMost(255)
            ),
            (scaledTintAlpha + 14).coerceAtMost(252)
        )
        val bottomTint = withAlpha(tintColor, scaledTintAlpha)
        layers.add(GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(topTint, bottomTint)).apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radiusPx
        })

        // Diagonal glossy white specular highlight across upper glass face
        if (scaledSpecular > 0) {
            layers.add(
                GradientDrawable(
                    GradientDrawable.Orientation.TL_BR,
                    intArrayOf(
                        Color.argb(scaledSpecular, 255, 255, 255),
                        Color.argb(scaledSpecular / 3, 255, 255, 255),
                        Color.TRANSPARENT
                    )
                ).apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = radiusPx
                }
            )
        }

        // Crisp hairline edge border (subtle cool slate against white, or tinted rim)
        val edgeColor = if (rimColor == Color.WHITE || rimColor == AppColors.glassRim) {
            Color.argb(scaledRimAlpha, 15, 23, 42)
        } else {
            withAlpha(rimColor, scaledRimAlpha)
        }
        layers.add(GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radiusPx
            setColor(Color.TRANSPARENT)
            setStroke(strokePx, edgeColor)
        })

        return LayerDrawable(layers.toTypedArray()).apply {
            if (withAmbientHalo) {
                val inset = dp(context, 1.5f)
                for (i in 1 until numberOfLayers) {
                    setLayerInset(i, inset, inset, inset, inset)
                }
            }
        }
    }

    /** Airy pastel light-glass card matching Artefact's bright [Tone] cards. */
    fun toneCard(
        context: Context,
        tone: Tone,
        cornerRadiusDp: Float = 22f
    ): LayerDrawable {
        val radiusPx = cornerRadiusDp * context.resources.displayMetrics.density
        val strokePx = dp(context, 1f).coerceAtLeast(1)
        val body = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(tone.topColor, tone.bottomColor)
        ).apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radiusPx
        }
        val spec = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(
                Color.argb(175, 255, 255, 255),
                Color.argb(40, 255, 255, 255),
                Color.TRANSPARENT
            )
        ).apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radiusPx
        }
        val rim = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radiusPx
            setColor(Color.TRANSPARENT)
            setStroke(strokePx, withAlpha(tone.accentColor, 46))
        }
        return LayerDrawable(arrayOf(body, spec, rim))
    }

    /** Floating frosted WHITE dock / toolbar capsule with soft depth. */
    fun dock(context: Context, cornerRadiusDp: Float = 26f, accentColor: Int = AppColors.gold): LayerDrawable =
        surface(
            context = context,
            tintColor = Color.argb(232, 255, 255, 255),
            rimColor = Color.argb(26, 15, 23, 42),
            cornerRadiusDp = cornerRadiusDp,
            strokeWidthDp = 1f,
            specularAlpha = 140,
            withAmbientHalo = true
        )

    /** Pill/chip button drawable (filled Candy/accent glass or clear white frosted glass). */
    fun pill(
        context: Context,
        accentColor: Int = Candy.Sky,
        filled: Boolean = false,
        cornerRadiusDp: Float = 18f
    ): LayerDrawable = if (filled) {
        surface(
            context = context,
            tintColor = withAlpha(accentColor, 238),
            rimColor = withAlpha(accentColor, 64),
            cornerRadiusDp = cornerRadiusDp,
            strokeWidthDp = 1f,
            specularAlpha = 64,
            withAmbientHalo = false
        )
    } else {
        surface(
            context = context,
            tintColor = Color.argb(215, 255, 255, 255),
            rimColor = Color.argb(28, 15, 23, 42),
            cornerRadiusDp = cornerRadiusDp,
            strokeWidthDp = 1f,
            specularAlpha = 110,
            withAmbientHalo = false
        )
    }

    /** Frosted white search / text input capsule. */
    fun input(context: Context, cornerRadiusDp: Float = 18f): LayerDrawable =
        surface(
            context = context,
            tintColor = Color.argb(226, 255, 255, 255),
            rimColor = Color.argb(30, 15, 23, 42),
            cornerRadiusDp = cornerRadiusDp,
            strokeWidthDp = 1f,
            specularAlpha = 90,
            withAmbientHalo = false
        )

    /** Subtle cool hairline glass divider. */
    fun divider(): GradientDrawable = GradientDrawable(
        GradientDrawable.Orientation.LEFT_RIGHT,
        intArrayOf(Color.TRANSPARENT, AppColors.glassDivider, Color.TRANSPARENT)
    ).apply { shape = GradientDrawable.RECTANGLE }

    /**
     * Applies a real GPU RenderEffect blur on Android 12+ (API 31+) to a dedicated
     * backdrop layer View (never to text foregrounds, so glyphs stay crisp).
     */
    fun applyBlurIfSupported(target: View, radiusDp: Float = 20f) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val scale = ArtefactGlassSettings.glassPreset.blurScale
            if (scale <= 0f) {
                runCatching { target.setRenderEffect(null) }
                return
            }
            val px = (radiusDp * scale * target.resources.displayMetrics.density).coerceAtLeast(1f)
            runCatching {
                target.setRenderEffect(RenderEffect.createBlurEffect(px, px, Shader.TileMode.CLAMP))
            }
        }
    }

    /** Configure bright light status & navigation bars matching white Liquid Glass chrome. */
    fun applySystemChrome(activity: Activity) {
        ArtefactGlassSettings.init(activity)
        runCatching {
            val w = activity.window
            w.clearFlags(WindowManager.LayoutParams.FLAG_TRANSLUCENT_STATUS)
            w.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
            w.statusBarColor = Color.parseColor("#F5F7FB")
            w.navigationBarColor = Color.parseColor("#F5F7FB")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                @Suppress("DEPRECATION")
                var flags = w.decorView.systemUiVisibility or View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    flags = flags or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
                }
                @Suppress("DEPRECATION")
                w.decorView.systemUiVisibility = flags
            }
        }
    }

    /** Wraps any screen's root View inside a [FrameLayout] with [GlassAmbientBackdrop]. */
    fun wrapWithBackdrop(activity: Activity, content: View): FrameLayout {
        applySystemChrome(activity)
        content.setBackgroundColor(Color.TRANSPARENT)
        return FrameLayout(activity).apply {
            addView(
                GlassAmbientBackdrop(activity),
                FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
            )
            addView(
                content,
                FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
            )
        }
    }

    /** Attach Artefact-style spring scale + gentle haptic tick driven by [MotionPreset]. */
    @SuppressLint("ClickableViewAccessibility")
    fun attachPressFeedback(view: View) {
        view.setOnTouchListener { v, event ->
            val mp = ArtefactGlassSettings.motionPreset
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    v.animate()
                        .scaleX(mp.pressScale)
                        .scaleY(mp.pressScale)
                        .alpha(0.92f)
                        .setDuration((85f / mp.speed).toLong().coerceAtLeast(45L))
                        .start()
                    v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    v.animate()
                        .scaleX(1f)
                        .scaleY(1f)
                        .alpha(1f)
                        .setDuration((210f / mp.speed).toLong().coerceAtLeast(110L))
                        .setInterpolator(OvershootInterpolator(mp.overshoot))
                        .start()
                }
            }
            false
        }
    }

    /** Applies a glass drawable and adds subtle halo padding once (idempotent). */
    fun applyTo(view: View, drawable: LayerDrawable, extraPadDp: Int = 0) {
        view.background = drawable
        if (extraPadDp <= 0 || view.tag == GLASS_PADDED_TAG) return
        val extra = dp(view.context, extraPadDp.toFloat())
        view.setPadding(
            view.paddingLeft + extra,
            view.paddingTop + extra,
            view.paddingRight + extra,
            view.paddingBottom + extra
        )
        view.tag = GLASS_PADDED_TAG
    }

    /** Ready-to-use frosted white glass card with optional click + spring feedback. */
    fun card(
        context: Context,
        cornerRadiusDp: Float = 20f,
        tintColor: Int = AppColors.glassFill,
        rimColor: Int = AppColors.glassRimSoft,
        onClick: (() -> Unit)? = null,
        block: LinearLayout.() -> Unit
    ): LinearLayout {
        val pad = dp(context, 14f)
        return LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
            background = surface(context, tintColor, rimColor, cornerRadiusDp, withAmbientHalo = false)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(context, 10f)
            }
            if (onClick != null) {
                isClickable = true
                isFocusable = true
                attachPressFeedback(this)
                setOnClickListener { onClick() }
            }
            block()
        }
    }

    /** Ready-to-use glass pill button with spring haptic feedback. */
    fun pillButton(
        context: Context,
        label: String,
        filled: Boolean = false,
        accentColor: Int = AppColors.gold,
        textSizeSp: Float = 12f,
        onClick: () -> Unit
    ): TextView = TextView(context).apply {
        text = label
        setTextSize(TypedValue.COMPLEX_UNIT_SP, textSizeSp)
        typeface = Typeface.DEFAULT_BOLD
        gravity = Gravity.CENTER
        val darkInk = accentColor == Candy.Lemon || accentColor == Candy.Chip
        setTextColor(if (filled && darkInk) Color.parseColor("#111827") else if (filled) Color.WHITE else AppColors.ivory)
        setPadding(dp(context, 14f), dp(context, 9f), dp(context, 14f), dp(context, 9f))
        background = pill(context, accentColor, filled, cornerRadiusDp = 18f)
        isClickable = true
        isFocusable = true
        attachPressFeedback(this)
        setOnClickListener { onClick() }
    }

    /** Ready-to-use circular white glass icon button. */
    fun iconButton(
        context: Context,
        symbol: String,
        accentColor: Int = AppColors.gold,
        filled: Boolean = false,
        sizeDp: Int = 40,
        onClick: () -> Unit
    ): TextView = TextView(context).apply {
        text = symbol
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
        gravity = Gravity.CENTER
        val darkInk = accentColor == Candy.Lemon || accentColor == Candy.Chip
        setTextColor(if (filled && darkInk) Color.parseColor("#111827") else if (filled) Color.WHITE else AppColors.ivory)
        background = pill(context, accentColor, filled, cornerRadiusDp = (sizeDp / 2f))
        layoutParams = LinearLayout.LayoutParams(dp(context, sizeDp.toFloat()), dp(context, sizeDp.toFloat()))
        isClickable = true
        isFocusable = true
        attachPressFeedback(this)
        setOnClickListener { onClick() }
    }

    /** Floating frosted white glass top header bar. */
    fun headerBar(
        context: Context,
        title: String,
        subtitle: String? = null,
        onBack: (() -> Unit)? = null,
        trailing: View? = null
    ): LinearLayout = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(context, 12f), dp(context, 10f), dp(context, 12f), dp(context, 10f))
        background = dock(context, cornerRadiusDp = 24f)
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            setMargins(dp(context, 12f), dp(context, 10f), dp(context, 12f), dp(context, 8f))
        }

        if (onBack != null) {
            addView(iconButton(context, "‹", AppColors.gold, filled = false, sizeDp = 38) { onBack() }.apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
                (layoutParams as LinearLayout.LayoutParams).marginEnd = dp(context, 10f)
            })
        }

        addView(LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            addView(TextView(context).apply {
                text = title
                setTextColor(AppColors.ivory)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
                typeface = Typeface.DEFAULT_BOLD
                maxLines = 1
            })
            if (!subtitle.isNullOrBlank()) {
                addView(TextView(context).apply {
                    text = subtitle
                    setTextColor(AppColors.muted)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                    maxLines = 1
                })
            }
        })

        if (trailing != null) {
            addView(trailing)
        }
    }
}
