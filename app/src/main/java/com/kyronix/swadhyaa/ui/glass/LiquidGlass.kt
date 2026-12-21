package com.kyronix.swadhyaa.ui.glass

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RadialGradient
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
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.kyronix.swadhyaa.ui.icons.SwadhyayIcons
import com.kyronix.swadhyaa.ui.theme.AppColors

/**
 * Apple-style Liquid Glass UI Engine for Android (API 24+, GPU RenderEffect on API 31+).
 *
 * Features:
 *  - True GPU [RenderEffect.createBlurEffect] on backdrop layers (API 31+)
 *  - Live touch-tracking specular glare overlay that glides under your finger
 *  - Multi-layer frosted body, specular top-edge sheen, and prismatic rim highlight
 *  - Interactive damped spring scale rebound driven by [MotionPreset]
 *  - Automatic pure-black Dark Mode and warm-ivory Light Mode adaptation
 */
object LiquidGlass {

    private const val GLASS_PADDED_TAG = "liquid_glass_padded"

    private fun dp(context: Context, value: Float): Int =
        (value * context.resources.displayMetrics.density).toInt()

    private fun withAlpha(color: Int, alpha: Int): Int =
        Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))

    /** Multi-layer luminous frosted glass surface driven by [GlassPreset] and [AppColors.isDark]. */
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
        val dark = AppColors.isDark
        val radiusPx = cornerRadiusDp.coerceAtLeast(2f) * context.resources.displayMetrics.density
        val strokePx = (strokeWidthDp * context.resources.displayMetrics.density).toInt().coerceAtLeast(1)

        val baseAlpha = (Color.alpha(tintColor) * preset.tintScale).toInt().coerceIn(
            if (dark) 128 else 115,
            if (dark) 232 else 248
        )
        val specAlpha = (specularAlpha * preset.specularScale * if (dark) 0.36f else 1f).toInt().coerceIn(0, 210)
        val rawRimAlpha = if (Color.alpha(rimColor) > 180) preset.rimAlpha else Color.alpha(rimColor)
        val scaledRimAlpha = (rawRimAlpha * (preset.rimAlpha / 32f)).toInt().coerceIn(24, 110)

        val layers = mutableListOf<Drawable>()

        // Soft ambient drop halo under floating docks
        if (withAmbientHalo) {
            layers.add(GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = radiusPx + dp(context, 1.5f)
                setColor(Color.TRANSPARENT)
                setStroke(
                    dp(context, 2.5f).coerceAtLeast(2),
                    if (dark) Color.argb(90, 0, 0, 0) else Color.argb(18, 15, 23, 42)
                )
            })
        }

        // Translucent glass body with luminous upper lip
        val lift = if (dark) 14 else 12
        val topTint = withAlpha(
            Color.rgb(
                (Color.red(tintColor) + lift).coerceAtMost(255),
                (Color.green(tintColor) + lift).coerceAtMost(255),
                (Color.blue(tintColor) + lift + 2).coerceAtMost(255)
            ),
            (baseAlpha + 12).coerceAtMost(252)
        )
        val bottomTint = withAlpha(tintColor, baseAlpha)
        layers.add(GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(topTint, bottomTint)).apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radiusPx
        })

        // Diagonal glossy specular sheen across the upper glass face
        if (specAlpha > 0) {
            layers.add(
                GradientDrawable(
                    GradientDrawable.Orientation.TL_BR,
                    intArrayOf(
                        Color.argb(specAlpha, 255, 255, 255),
                        Color.argb(specAlpha / 3, 255, 255, 255),
                        Color.TRANSPARENT
                    )
                ).apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = radiusPx
                }
            )
        }

        // Top-edge refractive hairline (iOS Liquid Glass lip)
        if (preset.refraction) {
            layers.add(
                GradientDrawable(
                    GradientDrawable.Orientation.TOP_BOTTOM,
                    intArrayOf(
                        Color.argb(if (dark) 54 else 145, 255, 255, 255),
                        Color.TRANSPARENT
                    )
                ).apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = radiusPx
                }
            )
        }

        // Crisp rim border
        val edgeColor = if (dark) {
            Color.argb(scaledRimAlpha.coerceIn(38, 92), 255, 255, 255)
        } else if (rimColor == Color.WHITE || rimColor == AppColors.glassRim) {
            Color.argb(scaledRimAlpha.coerceAtLeast(165), 226, 218, 203)
        } else {
            withAlpha(rimColor, scaledRimAlpha.coerceAtLeast(110))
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

    /** Pastel light-glass card (adapts automatically in pure-black Dark Mode). */
    fun toneCard(
        context: Context,
        tone: Tone,
        cornerRadiusDp: Float = 22f
    ): LayerDrawable {
        if (AppColors.isDark) {
            return surface(
                context = context,
                tintColor = AppColors.glassFill,
                rimColor = withAlpha(tone.accentColor, 72),
                cornerRadiusDp = cornerRadiusDp,
                strokeWidthDp = 1f,
                specularAlpha = 64
            )
        }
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

    /** Floating frosted Liquid Glass dock / toolbar bar (Light OR Dark). */
    fun dock(context: Context, cornerRadiusDp: Float = 22f, accentColor: Int = AppColors.gold): LayerDrawable =
        surface(
            context = context,
            tintColor = AppColors.glassFillStrong,
            rimColor = if (AppColors.isDark) Color.argb(72, 255, 255, 255) else AppColors.glassRimSoft,
            cornerRadiusDp = cornerRadiusDp,
            strokeWidthDp = 1f,
            specularAlpha = if (AppColors.isDark) 78 else 92,
            withAmbientHalo = true
        )

    /** Action capsule button drawable. */
    fun pill(
        context: Context,
        accentColor: Int = Candy.Sky,
        filled: Boolean = false,
        cornerRadiusDp: Float = 14f
    ): LayerDrawable = if (filled) {
        surface(
            context = context,
            tintColor = withAlpha(accentColor, 245),
            rimColor = withAlpha(Color.WHITE, 90),
            cornerRadiusDp = cornerRadiusDp,
            strokeWidthDp = 1f,
            specularAlpha = 68,
            withAmbientHalo = false
        )
    } else {
        surface(
            context = context,
            tintColor = AppColors.glassFill,
            rimColor = AppColors.glassRimSoft,
            cornerRadiusDp = cornerRadiusDp,
            strokeWidthDp = 1f,
            specularAlpha = 52,
            withAmbientHalo = false
        )
    }

    /** Glass search / text input field. */
    fun input(context: Context, cornerRadiusDp: Float = 14f): LayerDrawable =
        surface(
            context = context,
            tintColor = if (AppColors.isDark) Color.argb(228, 20, 20, 24) else Color.argb(252, 255, 255, 255),
            rimColor = AppColors.glassRimSoft,
            cornerRadiusDp = cornerRadiusDp,
            strokeWidthDp = 1f,
            specularAlpha = 0,
            withAmbientHalo = false
        )

    /** Subtle hairline divider. */
    fun divider(): GradientDrawable = GradientDrawable(
        GradientDrawable.Orientation.LEFT_RIGHT,
        intArrayOf(Color.TRANSPARENT, AppColors.glassDivider, Color.TRANSPARENT)
    ).apply { shape = GradientDrawable.RECTANGLE }

    /** Returns true when the user opted into premium iOS 26-style Liquid Glass UI. */
    fun isOpticalModeActive(context: Context): Boolean =
        ArtefactGlassSettings.isPremiumGlassActive(context)

    /** Real GPU RenderEffect blur on Android 12+ (API 31+), safe against Power Saver / Lite mode. */
    fun applyBlurIfSupported(target: View, radiusDp: Float = 24f) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val scale = ArtefactGlassSettings.glassPreset.blurScale
            if (scale <= 0f || GlassPerformanceController.isPowerSaveMode(target.context)) {
                runCatching { target.setRenderEffect(null) }
                return
            }
            val px = (radiusDp * scale * target.resources.displayMetrics.density).coerceAtLeast(1f)
            runCatching {
                target.setRenderEffect(RenderEffect.createBlurEffect(px, px, Shader.TileMode.CLAMP))
            }
        }
    }

    /** Configure system status & navigation bar colors matching current Light/Dark mode. */
    fun applySystemChrome(activity: Activity) {
        ArtefactGlassSettings.init(activity)
        runCatching {
            val w = activity.window
            w.clearFlags(WindowManager.LayoutParams.FLAG_TRANSLUCENT_STATUS)
            w.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
            val barColor = if (AppColors.isDark) Color.parseColor("#000000") else Color.parseColor("#FAF8F3")
            w.statusBarColor = barColor
            w.navigationBarColor = barColor
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                @Suppress("DEPRECATION")
                var flags = w.decorView.systemUiVisibility
                if (AppColors.isDark) {
                    flags = flags and View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR.inv()
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        flags = flags and View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR.inv()
                    }
                } else {
                    flags = flags or View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        flags = flags or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
                    }
                }
                @Suppress("DEPRECATION")
                w.decorView.systemUiVisibility = flags
            }
        }
    }

    /**
     * Wraps any screen's root View with [GlassAmbientBackdrop].
     * - When opt-in Liquid Glass UI is OFF (default): exact classic FrameLayout wrapper.
     * - When opt-in Liquid Glass UI is ON: returns a [GlassBackdropHost] so overlaid
     *   [GlassSurfaceLayout] chrome samples real underlying content via RenderNode.
     */
    fun wrapWithBackdrop(activity: Activity, content: View): FrameLayout {
        applySystemChrome(activity)
        content.setBackgroundColor(Color.TRANSPARENT)
        if (isOpticalModeActive(activity)) {
            return createOpticalHost(activity, content)
        }
        val backdrop = GlassAmbientBackdrop(activity)
        applyBlurIfSupported(backdrop, radiusDp = 26f)
        return FrameLayout(activity).apply {
            setBackgroundColor(AppColors.bg)
            addView(
                backdrop,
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

    /**
     * Creates an isolated [GlassBackdropHost] whose backdrop layer contains the ambient
     * mesh + scrollable screen content (separate from overlay chrome to prevent loops).
     */
    fun createOpticalHost(activity: Activity, content: View): GlassBackdropHost {
        applySystemChrome(activity)
        content.setBackgroundColor(Color.TRANSPARENT)
        val host = GlassBackdropHost(activity).apply {
            setBackgroundColor(AppColors.bg)
        }
        val backdropLayer = FrameLayout(activity).apply {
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
        host.setBackdropContent(backdropLayer)
        return host
    }

    /** Builds a reusable optical [GlassSurfaceLayout] registered against [host]. */
    fun opticalContainer(
        context: Context,
        host: GlassBackdropHost? = null,
        role: GlassRole = GlassRole.CHROME_BAR,
        cornerRadiusDp: Float = GlassMaterialConfig.defaultCornerRadius(role),
        accentTintOverride: Int? = null
    ): GlassSurfaceLayout = GlassSurfaceLayout(
        context = context,
        role = role,
        cornerRadiusDp = cornerRadiusDp,
        accentTintOverride = accentTintOverride
    ).also { it.attachToHost(host) }

    /**
     * Wraps a screen with a floating optical top header (and optional extra top dock)
     * when opt-in Liquid Glass UI is ON, keeping the scrollable body cleanly padded underneath
     * so real content refracts behind the bar during scrolling.
     * When OFF, falls back to the exact classic stacked vertical [LinearLayout] via [wrapWithBackdrop].
     */
    fun wrapWithFloatingHeader(
        activity: Activity,
        headerView: View,
        scrollView: View,
        scrollableContent: View,
        topExtraOffsetDp: Float = 84f
    ): FrameLayout {
        if (!isOpticalModeActive(activity)) {
            val root = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundColor(Color.TRANSPARENT)
                addView(headerView)
                addView(
                    scrollView,
                    LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
                    )
                )
            }
            return wrapWithBackdrop(activity, root)
        }

        val density = activity.resources.displayMetrics.density
        val topOffsetPx = (topExtraOffsetDp * density).toInt()
        scrollableContent.setPadding(
            scrollableContent.paddingLeft,
            scrollableContent.paddingTop + topOffsetPx,
            scrollableContent.paddingRight,
            scrollableContent.paddingBottom
        )
        if (scrollView is ViewGroup) {
            scrollView.clipToPadding = false
        }

        val host = createOpticalHost(activity, scrollView)
        val marginH = (12f * density).toInt()
        val marginTop = (10f * density).toInt()
        val headerGlass = opticalContainer(
            context = activity,
            host = host,
            role = GlassRole.CHROME_BAR,
            cornerRadiusDp = 22f
        ).apply {
            elevation = 6f * density
            headerView.background = null
            addView(
                headerView,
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
            ).apply { setMargins(marginH, marginTop, marginH, 0) }
        )
        scrollView.viewTreeObserver.addOnScrollChangedListener {
            host.markBackdropDirty()
        }
        return host
    }

    /**
     * Interactive touch-tracking specular glare + damped spring physics.
     * Uses [GlassMotionController] when opt-in Liquid Glass UI is enabled;
     * preserves original overshoot rebound when disabled.
     */
    @SuppressLint("ClickableViewAccessibility")
    fun attachPressFeedback(view: View) {
        val glare = TouchGlareDrawable()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            view.foreground = glare
        }
        view.setOnTouchListener { v, event ->
            val mp = ArtefactGlassSettings.motionPreset
            val optical = ArtefactGlassSettings.liquidGlassEnabled
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    glare.showAt(event.x, event.y, v.width.toFloat(), v.height.toFloat())
                    val scale = if (optical) GlassMotionController.pressScale(v.context, mp) else mp.pressScale
                    val dur = if (optical) {
                        GlassMotionController.effectiveDuration(v.context, GlassMotionController.pressSpec.durationMs, mp)
                    } else {
                        (90f / mp.speed).toLong().coerceAtLeast(45L)
                    }
                    v.animate()
                        .scaleX(scale)
                        .scaleY(scale)
                        .alpha(0.95f)
                        .setDuration(dur)
                        .start()
                    v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                }
                MotionEvent.ACTION_MOVE -> {
                    glare.moveTo(event.x, event.y)
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    glare.hide()
                    val dur = if (optical) {
                        GlassMotionController.effectiveDuration(v.context, GlassMotionController.releaseSpec.durationMs, mp)
                    } else {
                        (240f / mp.speed).toLong().coerceAtLeast(120L)
                    }
                    val interp = if (optical) {
                        GlassMotionController.springInterpolator(GlassMotionController.releaseSpec, mp)
                    } else {
                        OvershootInterpolator(mp.overshoot)
                    }
                    v.animate()
                        .scaleX(1f)
                        .scaleY(1f)
                        .alpha(1f)
                        .setDuration(dur)
                        .setInterpolator(interp)
                        .start()
                }
            }
            false
        }
    }

    /** Radial specular glare Drawable that tracks finger contact across glass controls. */
    private class TouchGlareDrawable : Drawable() {
        private var cx = 0f
        private var cy = 0f
        private var radius = 120f
        private var visible = false
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        fun showAt(x: Float, y: Float, w: Float, h: Float) {
            cx = x
            cy = y
            radius = maxOf(w, h, 80f) * 0.72f
            visible = true
            invalidateSelf()
        }

        fun moveTo(x: Float, y: Float) {
            if (!visible) return
            cx = x
            cy = y
            invalidateSelf()
        }

        fun hide() {
            visible = false
            invalidateSelf()
        }

        override fun draw(canvas: Canvas) {
            if (!visible) return
            val peak = if (AppColors.isDark) 58 else 96
            paint.shader = RadialGradient(
                cx, cy, radius,
                intArrayOf(
                    Color.argb(peak, 255, 255, 255),
                    Color.argb(peak / 3, 255, 255, 255),
                    Color.TRANSPARENT
                ),
                floatArrayOf(0f, 0.5f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawRect(bounds, paint)
        }

        override fun setAlpha(alpha: Int) { paint.alpha = alpha }
        override fun setColorFilter(cf: ColorFilter?) { paint.colorFilter = cf }
        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
    }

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
        val darkInk = accentColor == Candy.Chip && !AppColors.isDark
        setTextColor(if (filled && darkInk) Color.parseColor("#1C1A16") else if (filled) Color.WHITE else AppColors.ivory)
        setPadding(dp(context, 14f), dp(context, 9f), dp(context, 14f), dp(context, 9f))
        background = pill(context, accentColor, filled, cornerRadiusDp = 14f)
        isClickable = true
        isFocusable = true
        attachPressFeedback(this)
        setOnClickListener { onClick() }
    }

    /** Vector icon button (preferred over emoji/symbol buttons). */
    fun vectorIconButton(
        context: Context,
        icon: SwadhyayIcons.IconKind,
        tintColor: Int = AppColors.ivory,
        accentColor: Int = AppColors.gold,
        filled: Boolean = false,
        sizeDp: Int = 40,
        iconSizeDp: Float = 20f,
        onClick: () -> Unit
    ): FrameLayout {
        val px = dp(context, sizeDp.toFloat())
        val iconPx = dp(context, iconSizeDp)
        return FrameLayout(context).apply {
            background = pill(context, accentColor, filled, cornerRadiusDp = 12f)
            layoutParams = LinearLayout.LayoutParams(px, px)
            isClickable = true
            isFocusable = true
            attachPressFeedback(this)
            addView(
                ImageView(context).apply {
                    setImageDrawable(SwadhyayIcons.drawable(icon, if (filled) Color.WHITE else tintColor))
                    scaleType = ImageView.ScaleType.FIT_CENTER
                },
                FrameLayout.LayoutParams(iconPx, iconPx, Gravity.CENTER)
            )
            setOnClickListener { onClick() }
        }
    }

    /** Backwards-compatible symbol iconButton for existing call sites. */
    fun iconButton(
        context: Context,
        symbol: String,
        accentColor: Int = AppColors.gold,
        filled: Boolean = false,
        sizeDp: Int = 44,
        onClick: () -> Unit
    ): TextView = TextView(context).apply {
        text = symbol
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
        gravity = Gravity.CENTER
        val darkInk = accentColor == Candy.Chip && !AppColors.isDark
        setTextColor(if (filled && darkInk) Color.parseColor("#1C1A16") else if (filled) Color.WHITE else AppColors.ivory)
        background = pill(context, accentColor, filled, cornerRadiusDp = 12f)
        layoutParams = LinearLayout.LayoutParams(dp(context, sizeDp.toFloat()), dp(context, sizeDp.toFloat()))
        isClickable = true
        isFocusable = true
        attachPressFeedback(this)
        setOnClickListener { onClick() }
    }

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
        background = dock(context, cornerRadiusDp = 22f)
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            setMargins(dp(context, 12f), dp(context, 10f), dp(context, 12f), dp(context, 8f))
        }

        if (onBack != null) {
            addView(
                vectorIconButton(
                    context = context,
                    icon = SwadhyayIcons.IconKind.BACK,
                    tintColor = AppColors.ivory,
                    sizeDp = 38,
                    iconSizeDp = 20f
                ) { onBack() }.apply {
                    (layoutParams as LinearLayout.LayoutParams).marginEnd = dp(context, 10f)
                }
            )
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
