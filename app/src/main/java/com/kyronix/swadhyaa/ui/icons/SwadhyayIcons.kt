package com.kyronix.swadhyaa.ui.icons

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.ImageView
import com.kyronix.swadhyaa.ui.theme.AppColors

/**
 * Pure-Canvas Professional Vector Icon System for Swadhyay & Dockyard.
 *
 * Zero emojis, zero extra icon-font bloat, razor-sharp at every DPI, dark-mode reactive.
 * Provides CamScanner-style soft tinted circular icon badges via [badgeView].
 */
object SwadhyayIcons {

    // Cohesive premium icon tint accents (preserved identically in Light & Dark mode)
    object Hue {
        val Teal = Color.parseColor("#1FA68B")
        val Emerald = Color.parseColor("#22A06B")
        val Blue = Color.parseColor("#3B82F6")
        val Indigo = Color.parseColor("#5B6CF9")
        val Terracotta = Color.parseColor("#D96B3A")
        val Amber = Color.parseColor("#D99B26")
        val Cyan = Color.parseColor("#259FB8")
        val Rose = Color.parseColor("#D94F62")
        val Slate = Color.parseColor("#7C8492")
        val Violet = Color.parseColor("#8B5CF6")
    }

    enum class IconKind {
        // Navigation & Chrome
        MENU, CLOSE, BACK, CHEVRON_RIGHT, SEARCH, HOME, LIBRARY, BOOKMARK, BOOKMARK_FILLED,
        SETTINGS, ANCHOR, DOCKYARD, CHECK, PLUS, TRASH, REFRESH, DOWNLOAD, UPLOAD,
        // Scriptures & Knowledge
        OM, BOW, SWORD, MALA, SPARK, BOOK, FLAME, LAMP, TREE, TYPE_A, MUSIC, CAP,
        SCROLL, BALANCE, DESK, HEADPHONES,
        // Play / Audio
        PLAY, PAUSE, STOP, SKIP_NEXT, SKIP_PREV, MIC,
        // Document & PDF Tools
        IMAGE, IMAGES, SCAN, FILE_TEXT, TABLE, DOC_WORD, HTML, CODE_JSON, ZIP,
        MERGE, MIX, SPLIT, INSERT_PAGE, CROP, RESIZE, NUP, BOOKLET,
        WATERMARK, HASH, BATES, DROPLET, ERASER,
        FORM, INSPECT_FORM, CHECK_SQUARE, FLATTEN,
        LOCK, UNLOCK, REDACT, SHIELD, SANITIZE, PEN_SIGN, KEY_CERT,
        QR_CODE, BARCODE,
        OCR, OCR_DEVANAGARI, WRENCH, BLANK_PAGE, INVERT_COLOR,
        TAG, OUTLINE, PAPERCLIP, EXTRACT_CLIP, COMPARE,
        // Settings & Info
        MOON, SUN, GLASS, PALETTE, LAYOUT, BOLT, STORAGE, GLOBE, BELL,
        INFO, MAIL, BULB, BUG, HELP, USER, PHONE, CLOCK
    }

    /** Crisp pure-vector Drawable for any [IconKind]. */
    fun drawable(kind: IconKind, tintColor: Int): Drawable = VectorIconDrawable(kind, tintColor)

    /** Plain vector ImageView with given dp size and tint. */
    fun iconView(
        context: Context,
        kind: IconKind,
        tintColor: Int = AppColors.ivory,
        sizeDp: Float = 22f
    ): ImageView {
        val px = (sizeDp * context.resources.displayMetrics.density).toInt().coerceAtLeast(1)
        return ImageView(context).apply {
            setImageDrawable(drawable(kind, tintColor))
            scaleType = ImageView.ScaleType.FIT_CENTER
            layoutParams = FrameLayout.LayoutParams(px, px, Gravity.CENTER)
        }
    }

    /**
     * CamScanner-style soft translucent tinted circular badge containing a crisp vector icon.
     * Looks clean and premium in both pure-black Dark Mode and warm-ivory Light Mode.
     */
    fun badgeView(
        context: Context,
        kind: IconKind,
        hueColor: Int,
        badgeSizeDp: Float = 52f,
        iconSizeDp: Float = 24f
    ): FrameLayout {
        val d = context.resources.displayMetrics.density
        val bPx = (badgeSizeDp * d).toInt().coerceAtLeast(1)
        val iPx = (iconSizeDp * d).toInt().coerceAtLeast(1)
        val bgAlpha = if (AppColors.isDark) 44 else 30
        val rimAlpha = if (AppColors.isDark) 62 else 36

        val bgDrawable = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.argb(bgAlpha, Color.red(hueColor), Color.green(hueColor), Color.blue(hueColor)))
            setStroke((1f * d).toInt().coerceAtLeast(1), Color.argb(rimAlpha, Color.red(hueColor), Color.green(hueColor), Color.blue(hueColor)))
        }
        return FrameLayout(context).apply {
            background = bgDrawable
            layoutParams = FrameLayout.LayoutParams(bPx, bPx)
            addView(
                ImageView(context).apply {
                    setImageDrawable(drawable(kind, hueColor))
                    scaleType = ImageView.ScaleType.FIT_CENTER
                },
                FrameLayout.LayoutParams(iPx, iPx, Gravity.CENTER)
            )
        }
    }

    private class VectorIconDrawable(
        private val kind: IconKind,
        private val color: Int
    ) : Drawable() {

        private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = this@VectorIconDrawable.color
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = this@VectorIconDrawable.color
            style = Paint.Style.FILL
        }

        override fun draw(canvas: Canvas) {
            val b = bounds
            val w = b.width().toFloat()
            val h = b.height().toFloat()
            if (w <= 0f || h <= 0f) return
            val s = minOf(w, h) / 24f
            stroke.strokeWidth = (1.9f * s).coerceAtLeast(1.2f)

            canvas.save()
            canvas.translate(b.left + (w - 24f * s) / 2f, b.top + (h - 24f * s) / 2f)
            canvas.scale(s, s)

            when (kind) {
                IconKind.MENU -> {
                    canvas.drawLine(4f, 6.5f, 20f, 6.5f, stroke)
                    canvas.drawLine(4f, 12f, 20f, 12f, stroke)
                    canvas.drawLine(4f, 17.5f, 20f, 17.5f, stroke)
                }
                IconKind.CLOSE -> {
                    canvas.drawLine(6f, 6f, 18f, 18f, stroke)
                    canvas.drawLine(18f, 6f, 6f, 18f, stroke)
                }
                IconKind.BACK -> {
                    val p = Path().apply { moveTo(15f, 5f); lineTo(8f, 12f); lineTo(15f, 19f) }
                    canvas.drawPath(p, stroke)
                }
                IconKind.CHEVRON_RIGHT -> {
                    val p = Path().apply { moveTo(9f, 5f); lineTo(16f, 12f); lineTo(9f, 19f) }
                    canvas.drawPath(p, stroke)
                }
                IconKind.SEARCH -> {
                    canvas.drawCircle(10.5f, 10.5f, 6f, stroke)
                    canvas.drawLine(15f, 15f, 20f, 20f, stroke)
                }
                IconKind.HOME -> {
                    val roof = Path().apply { moveTo(3f, 11f); lineTo(12f, 3.5f); lineTo(21f, 11f) }
                    canvas.drawPath(roof, stroke)
                    val body = Path().apply { moveTo(6f, 10.5f); lineTo(6f, 20f); lineTo(18f, 20f); lineTo(18f, 10.5f) }
                    canvas.drawPath(body, stroke)
                    canvas.drawRect(10f, 14f, 14f, 20f, stroke)
                }
                IconKind.LIBRARY, IconKind.BOOK -> {
                    val p = Path().apply {
                        moveTo(4f, 6f); lineTo(11f, 6f); quadTo(12f, 6f, 12f, 7.5f); lineTo(12f, 19f)
                        quadTo(11f, 18f, 4f, 18f); close()
                    }
                    val p2 = Path().apply {
                        moveTo(20f, 6f); lineTo(13f, 6f); quadTo(12f, 6f, 12f, 7.5f); lineTo(12f, 19f)
                        quadTo(13f, 18f, 20f, 18f); close()
                    }
                    canvas.drawPath(p, stroke)
                    canvas.drawPath(p2, stroke)
                }
                IconKind.BOOKMARK, IconKind.BOOKMARK_FILLED -> {
                    val p = Path().apply {
                        moveTo(6.5f, 4f); lineTo(17.5f, 4f); lineTo(17.5f, 20.5f)
                        lineTo(12f, 16.5f); lineTo(6.5f, 20.5f); close()
                    }
                    canvas.drawPath(p, if (kind == IconKind.BOOKMARK_FILLED) fill else stroke)
                }
                IconKind.SETTINGS -> {
                    canvas.drawCircle(12f, 12f, 3.2f, stroke)
                    canvas.drawCircle(12f, 12f, 7.2f, stroke)
                    for (i in 0 until 8) {
                        val a = Math.toRadians(i * 45.0)
                        val x1 = 12f + (7.2f * Math.cos(a)).toFloat()
                        val y1 = 12f + (7.2f * Math.sin(a)).toFloat()
                        val x2 = 12f + (9.6f * Math.cos(a)).toFloat()
                        val y2 = 12f + (9.6f * Math.sin(a)).toFloat()
                        canvas.drawLine(x1, y1, x2, y2, stroke)
                    }
                }
                IconKind.ANCHOR, IconKind.DOCKYARD -> {
                    canvas.drawCircle(12f, 5.5f, 2f, stroke)
                    canvas.drawLine(12f, 7.5f, 12f, 19.5f, stroke)
                    canvas.drawLine(7.5f, 11f, 16.5f, 11f, stroke)
                    val arc = RectF(5f, 10f, 19f, 19.5f)
                    canvas.drawArc(arc, 0f, 180f, false, stroke)
                }
                IconKind.CHECK -> {
                    val p = Path().apply { moveTo(5f, 12.5f); lineTo(9.8f, 17.5f); lineTo(19f, 7f) }
                    canvas.drawPath(p, stroke)
                }
                IconKind.PLUS -> {
                    canvas.drawLine(12f, 5f, 12f, 19f, stroke)
                    canvas.drawLine(5f, 12f, 19f, 12f, stroke)
                }
                IconKind.TRASH -> {
                    canvas.drawLine(4.5f, 7f, 19.5f, 7f, stroke)
                    canvas.drawRoundRect(RectF(6.5f, 7f, 17.5f, 20f), 1.5f, 1.5f, stroke)
                    canvas.drawLine(9.5f, 4.5f, 14.5f, 4.5f, stroke)
                    canvas.drawLine(10f, 11f, 10f, 16.5f, stroke)
                    canvas.drawLine(14f, 11f, 14f, 16.5f, stroke)
                }
                IconKind.REFRESH -> {
                    canvas.drawArc(RectF(5f, 5f, 19f, 19f), -40f, 290f, false, stroke)
                    val p = Path().apply { moveTo(15f, 3.5f); lineTo(18.5f, 6.8f); lineTo(14.5f, 9f) }
                    canvas.drawPath(p, stroke)
                }
                IconKind.DOWNLOAD -> {
                    canvas.drawLine(12f, 4f, 12f, 15f, stroke)
                    val p = Path().apply { moveTo(7.5f, 11f); lineTo(12f, 15.5f); lineTo(16.5f, 11f) }
                    canvas.drawPath(p, stroke)
                    canvas.drawLine(5f, 19.5f, 19f, 19.5f, stroke)
                }
                IconKind.UPLOAD -> {
                    canvas.drawLine(12f, 15.5f, 12f, 4.5f, stroke)
                    val p = Path().apply { moveTo(7.5f, 8.5f); lineTo(12f, 4f); lineTo(16.5f, 8.5f) }
                    canvas.drawPath(p, stroke)
                    canvas.drawLine(5f, 19.5f, 19f, 19.5f, stroke)
                }
                IconKind.OM -> {
                    val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        this.color = this@VectorIconDrawable.color
                        textSize = 19f
                        textAlign = Paint.Align.CENTER
                        isFakeBoldText = true
                    }
                    canvas.drawText("ॐ", 12f, 18.2f, tp)
                }
                IconKind.BOW -> {
                    canvas.drawArc(RectF(5f, 4f, 18f, 20f), -90f, 180f, false, stroke)
                    canvas.drawLine(11.5f, 4f, 11.5f, 20f, stroke)
                    canvas.drawLine(4f, 12f, 20f, 12f, stroke)
                    val tip = Path().apply { moveTo(17.5f, 9.5f); lineTo(20.5f, 12f); lineTo(17.5f, 14.5f) }
                    canvas.drawPath(tip, stroke)
                }
                IconKind.SWORD -> {
                    canvas.drawLine(5f, 19f, 18.5f, 5.5f, stroke)
                    canvas.drawLine(18.5f, 5.5f, 15.5f, 5f, stroke)
                    canvas.drawLine(18.5f, 5.5f, 19f, 8.5f, stroke)
                    canvas.drawLine(7f, 12.5f, 11.5f, 17f, stroke)
                }
                IconKind.MALA -> {
                    for (i in 0 until 10) {
                        val a = Math.toRadians(i * 36.0)
                        val cx = 12f + (6.8f * Math.cos(a)).toFloat()
                        val cy = 11.2f + (6.8f * Math.sin(a)).toFloat()
                        canvas.drawCircle(cx, cy, 1.45f, fill)
                    }
                    canvas.drawLine(12f, 18.2f, 12f, 21f, stroke)
                }
                IconKind.SPARK, IconKind.GLASS -> {
                    val p = Path().apply {
                        moveTo(12f, 3f); quadTo(13.2f, 10.8f, 21f, 12f)
                        quadTo(13.2f, 13.2f, 12f, 21f); quadTo(10.8f, 13.2f, 3f, 12f)
                        quadTo(10.8f, 10.8f, 12f, 3f); close()
                    }
                    canvas.drawPath(p, fill)
                }
                IconKind.FLAME -> {
                    val p = Path().apply {
                        moveTo(12f, 3.5f)
                        cubicTo(17f, 8.5f, 19f, 12f, 18f, 16f)
                        cubicTo(17f, 19.5f, 14.5f, 20.5f, 12f, 20.5f)
                        cubicTo(9.5f, 20.5f, 7f, 19.5f, 6f, 16f)
                        cubicTo(5f, 12.5f, 8.5f, 8.5f, 12f, 3.5f)
                        close()
                    }
                    canvas.drawPath(p, stroke)
                    canvas.drawCircle(12f, 15.8f, 2f, fill)
                }
                IconKind.LAMP -> {
                    canvas.drawArc(RectF(5f, 12.5f, 19f, 19.5f), 0f, 180f, true, stroke)
                    canvas.drawLine(4.5f, 12.5f, 19.5f, 12.5f, stroke)
                    val f = Path().apply {
                        moveTo(12f, 5f); quadTo(15f, 9f, 12f, 11.5f); quadTo(9f, 9f, 12f, 5f); close()
                    }
                    canvas.drawPath(f, fill)
                }
                IconKind.TREE -> {
                    canvas.drawLine(12f, 20f, 12f, 12.5f, stroke)
                    canvas.drawCircle(12f, 8.5f, 5f, stroke)
                    canvas.drawLine(8.5f, 20f, 15.5f, 20f, stroke)
                }
                IconKind.TYPE_A -> {
                    val p = Path().apply { moveTo(6.5f, 19f); lineTo(12f, 5f); lineTo(17.5f, 19f) }
                    canvas.drawPath(p, stroke)
                    canvas.drawLine(8.6f, 14.5f, 15.4f, 14.5f, stroke)
                }
                IconKind.MUSIC -> {
                    canvas.drawCircle(7.5f, 17.5f, 2.5f, stroke)
                    canvas.drawCircle(16.5f, 15.5f, 2.5f, stroke)
                    val p = Path().apply {
                        moveTo(10f, 17.5f); lineTo(10f, 6f); lineTo(19f, 4f); lineTo(19f, 15.5f)
                    }
                    canvas.drawPath(p, stroke)
                }
                IconKind.CAP -> {
                    val top = Path().apply { moveTo(2.5f, 10f); lineTo(12f, 5f); lineTo(21.5f, 10f); lineTo(12f, 15f); close() }
                    canvas.drawPath(top, stroke)
                    val base = Path().apply { moveTo(6.5f, 12.5f); lineTo(6.5f, 17.5f); quadTo(12f, 20f, 17.5f, 17.5f); lineTo(17.5f, 12.5f) }
                    canvas.drawPath(base, stroke)
                }
                IconKind.SCROLL -> {
                    canvas.drawRoundRect(RectF(6f, 4f, 18f, 20f), 2.5f, 2.5f, stroke)
                    canvas.drawLine(9f, 8.5f, 15f, 8.5f, stroke)
                    canvas.drawLine(9f, 12f, 15f, 12f, stroke)
                    canvas.drawLine(9f, 15.5f, 13f, 15.5f, stroke)
                }
                IconKind.BALANCE -> {
                    canvas.drawLine(12f, 4f, 12f, 19.5f, stroke)
                    canvas.drawLine(5f, 7.5f, 19f, 7.5f, stroke)
                    canvas.drawLine(8f, 19.5f, 16f, 19.5f, stroke)
                    val l = Path().apply { moveTo(5f, 7.5f); lineTo(3f, 13.5f); lineTo(7.5f, 13.5f); close() }
                    val r = Path().apply { moveTo(19f, 7.5f); lineTo(16.5f, 13.5f); lineTo(21f, 13.5f); close() }
                    canvas.drawPath(l, stroke)
                    canvas.drawPath(r, stroke)
                }
                IconKind.DESK -> {
                    canvas.drawRoundRect(RectF(3.5f, 5f, 20.5f, 15.5f), 2f, 2f, stroke)
                    canvas.drawLine(8f, 19.5f, 16f, 19.5f, stroke)
                    canvas.drawLine(12f, 15.5f, 12f, 19.5f, stroke)
                }
                IconKind.HEADPHONES -> {
                    canvas.drawArc(RectF(4.5f, 4.5f, 19.5f, 18f), 180f, 180f, false, stroke)
                    canvas.drawRoundRect(RectF(4f, 12.5f, 7.5f, 19f), 1.5f, 1.5f, fill)
                    canvas.drawRoundRect(RectF(16.5f, 12.5f, 20f, 19f), 1.5f, 1.5f, fill)
                }
                IconKind.PLAY -> {
                    val p = Path().apply { moveTo(7f, 5f); lineTo(19f, 12f); lineTo(7f, 19f); close() }
                    canvas.drawPath(p, fill)
                }
                IconKind.PAUSE -> {
                    canvas.drawRoundRect(RectF(6.5f, 5f, 10f, 19f), 1f, 1f, fill)
                    canvas.drawRoundRect(RectF(14f, 5f, 17.5f, 19f), 1f, 1f, fill)
                }
                IconKind.STOP -> {
                    canvas.drawRoundRect(RectF(6f, 6f, 18f, 18f), 2f, 2f, fill)
                }
                IconKind.SKIP_NEXT -> {
                    val p = Path().apply { moveTo(5.5f, 5.5f); lineTo(15f, 12f); lineTo(5.5f, 18.5f); close() }
                    canvas.drawPath(p, fill)
                    canvas.drawRect(16.5f, 5.5f, 19f, 18.5f, fill)
                }
                IconKind.SKIP_PREV -> {
                    val p = Path().apply { moveTo(18.5f, 5.5f); lineTo(9f, 12f); lineTo(18.5f, 18.5f); close() }
                    canvas.drawPath(p, fill)
                    canvas.drawRect(5f, 5.5f, 7.5f, 18.5f, fill)
                }
                IconKind.MIC -> {
                    canvas.drawRoundRect(RectF(9f, 3.5f, 15f, 13.5f), 3f, 3f, stroke)
                    canvas.drawArc(RectF(6f, 8f, 18f, 16.5f), 0f, 180f, false, stroke)
                    canvas.drawLine(12f, 16.5f, 12f, 20.5f, stroke)
                    canvas.drawLine(8.5f, 20.5f, 15.5f, 20.5f, stroke)
                }
                IconKind.IMAGE, IconKind.IMAGES -> {
                    canvas.drawRoundRect(RectF(4f, 5f, 20f, 19f), 2f, 2f, stroke)
                    canvas.drawCircle(9f, 9.5f, 1.4f, fill)
                    val m = Path().apply { moveTo(4.5f, 17.5f); lineTo(9.5f, 12.5f); lineTo(13.5f, 16f); lineTo(16.5f, 13f); lineTo(19.5f, 16.5f) }
                    canvas.drawPath(m, stroke)
                }
                IconKind.SCAN -> {
                    val p1 = Path().apply { moveTo(4f, 8f); lineTo(4f, 4f); lineTo(8f, 4f) }
                    val p2 = Path().apply { moveTo(16f, 4f); lineTo(20f, 4f); lineTo(20f, 8f) }
                    val p3 = Path().apply { moveTo(4f, 16f); lineTo(4f, 20f); lineTo(8f, 20f) }
                    val p4 = Path().apply { moveTo(16f, 20f); lineTo(20f, 20f); lineTo(20f, 16f) }
                    canvas.drawPath(p1, stroke); canvas.drawPath(p2, stroke)
                    canvas.drawPath(p3, stroke); canvas.drawPath(p4, stroke)
                    canvas.drawLine(5.5f, 12f, 18.5f, 12f, stroke)
                }
                IconKind.FILE_TEXT, IconKind.DOC_WORD -> {
                    canvas.drawRoundRect(RectF(5.5f, 3.5f, 18.5f, 20.5f), 2f, 2f, stroke)
                    canvas.drawLine(9f, 9f, 15f, 9f, stroke)
                    canvas.drawLine(9f, 12.5f, 15f, 12.5f, stroke)
                    canvas.drawLine(9f, 16f, 13f, 16f, stroke)
                }
                IconKind.TABLE -> {
                    canvas.drawRoundRect(RectF(4f, 5f, 20f, 19f), 2f, 2f, stroke)
                    canvas.drawLine(4f, 10f, 20f, 10f, stroke)
                    canvas.drawLine(4f, 14.5f, 20f, 14.5f, stroke)
                    canvas.drawLine(10f, 5f, 10f, 19f, stroke)
                }
                IconKind.HTML, IconKind.CODE_JSON -> {
                    val l = Path().apply { moveTo(8.5f, 7f); lineTo(4f, 12f); lineTo(8.5f, 17f) }
                    val r = Path().apply { moveTo(15.5f, 7f); lineTo(20f, 12f); lineTo(15.5f, 17f) }
                    canvas.drawPath(l, stroke); canvas.drawPath(r, stroke)
                    canvas.drawLine(13.2f, 6f, 10.8f, 18f, stroke)
                }
                IconKind.ZIP -> {
                    canvas.drawRoundRect(RectF(5f, 4f, 19f, 20f), 2f, 2f, stroke)
                    canvas.drawLine(12f, 4f, 12f, 13.5f, stroke)
                    canvas.drawRoundRect(RectF(10f, 12.5f, 14f, 17f), 1f, 1f, fill)
                }
                IconKind.MERGE -> {
                    canvas.drawRoundRect(RectF(4f, 4.5f, 12f, 14.5f), 1.5f, 1.5f, stroke)
                    canvas.drawRoundRect(RectF(10.5f, 9f, 20f, 19.5f), 1.5f, 1.5f, stroke)
                }
                IconKind.MIX -> {
                    canvas.drawLine(4f, 7f, 20f, 7f, stroke)
                    canvas.drawLine(4f, 12f, 20f, 12f, stroke)
                    canvas.drawLine(4f, 17f, 20f, 17f, stroke)
                    canvas.drawCircle(9f, 7f, 2f, fill)
                    canvas.drawCircle(15f, 12f, 2f, fill)
                    canvas.drawCircle(9f, 17f, 2f, fill)
                }
                IconKind.SPLIT -> {
                    canvas.drawRoundRect(RectF(3.5f, 5f, 10f, 19f), 1.5f, 1.5f, stroke)
                    canvas.drawRoundRect(RectF(14f, 5f, 20.5f, 19f), 1.5f, 1.5f, stroke)
                    canvas.drawLine(12f, 4f, 12f, 20f, stroke)
                }
                IconKind.INSERT_PAGE -> {
                    canvas.drawRoundRect(RectF(5.5f, 3.5f, 18.5f, 20.5f), 2f, 2f, stroke)
                    canvas.drawLine(12f, 9f, 12f, 15f, stroke)
                    canvas.drawLine(9f, 12f, 15f, 12f, stroke)
                }
                IconKind.CROP -> {
                    val a = Path().apply { moveTo(7.5f, 3.5f); lineTo(7.5f, 16.5f); lineTo(20.5f, 16.5f) }
                    val bPath = Path().apply { moveTo(3.5f, 7.5f); lineTo(16.5f, 7.5f); lineTo(16.5f, 20.5f) }
                    canvas.drawPath(a, stroke); canvas.drawPath(bPath, stroke)
                }
                IconKind.RESIZE -> {
                    canvas.drawRoundRect(RectF(4f, 4f, 20f, 20f), 2f, 2f, stroke)
                    canvas.drawLine(8f, 16f, 16f, 8f, stroke)
                    canvas.drawLine(12.5f, 8f, 16f, 8f, stroke)
                    canvas.drawLine(16f, 8f, 16f, 11.5f, stroke)
                }
                IconKind.NUP -> {
                    canvas.drawRoundRect(RectF(4f, 4f, 10.5f, 10.5f), 1.3f, 1.3f, stroke)
                    canvas.drawRoundRect(RectF(13.5f, 4f, 20f, 10.5f), 1.3f, 1.3f, stroke)
                    canvas.drawRoundRect(RectF(4f, 13.5f, 10.5f, 20f), 1.3f, 1.3f, stroke)
                    canvas.drawRoundRect(RectF(13.5f, 13.5f, 20f, 20f), 1.3f, 1.3f, stroke)
                }
                IconKind.BOOKLET -> {
                    canvas.drawRoundRect(RectF(3.5f, 5f, 20.5f, 19f), 1.8f, 1.8f, stroke)
                    canvas.drawLine(12f, 5f, 12f, 19f, stroke)
                }
                IconKind.WATERMARK, IconKind.DROPLET -> {
                    val p = Path().apply {
                        moveTo(12f, 4f)
                        cubicTo(17f, 10.5f, 18.5f, 13.5f, 18.5f, 15.5f)
                        cubicTo(18.5f, 18.8f, 15.6f, 20.5f, 12f, 20.5f)
                        cubicTo(8.4f, 20.5f, 5.5f, 18.8f, 5.5f, 15.5f)
                        cubicTo(5.5f, 13.5f, 7f, 10.5f, 12f, 4f)
                        close()
                    }
                    canvas.drawPath(p, stroke)
                }
                IconKind.HASH, IconKind.BATES -> {
                    canvas.drawLine(5f, 9.5f, 19f, 9.5f, stroke)
                    canvas.drawLine(5f, 14.5f, 19f, 14.5f, stroke)
                    canvas.drawLine(10f, 4.5f, 8.5f, 19.5f, stroke)
                    canvas.drawLine(15.5f, 4.5f, 14f, 19.5f, stroke)
                }
                IconKind.ERASER -> {
                    val p = Path().apply {
                        moveTo(7f, 18.5f); lineTo(15f, 10.5f); lineTo(19f, 14.5f); lineTo(13f, 20f); lineTo(5.5f, 20f); close()
                    }
                    canvas.drawPath(p, fill)
                    canvas.drawLine(5f, 20f, 19.5f, 20f, stroke)
                }
                IconKind.FORM, IconKind.INSPECT_FORM -> {
                    canvas.drawRoundRect(RectF(4.5f, 4f, 19.5f, 20f), 2f, 2f, stroke)
                    canvas.drawLine(8f, 9f, 16f, 9f, stroke)
                    canvas.drawRoundRect(RectF(8f, 12.5f, 16f, 16f), 1f, 1f, stroke)
                }
                IconKind.CHECK_SQUARE -> {
                    canvas.drawRoundRect(RectF(4.5f, 4.5f, 19.5f, 19.5f), 2.5f, 2.5f, stroke)
                    val p = Path().apply { moveTo(8.5f, 12f); lineTo(11f, 14.8f); lineTo(16f, 9.2f) }
                    canvas.drawPath(p, stroke)
                }
                IconKind.FLATTEN -> {
                    val p = Path().apply { moveTo(4f, 9.5f); lineTo(12f, 5f); lineTo(20f, 9.5f); lineTo(12f, 14f); close() }
                    canvas.drawPath(p, stroke)
                    val p2 = Path().apply { moveTo(4f, 14.5f); lineTo(12f, 19f); lineTo(20f, 14.5f) }
                    canvas.drawPath(p2, stroke)
                }
                IconKind.LOCK -> {
                    canvas.drawRoundRect(RectF(5.5f, 10.5f, 18.5f, 20f), 2f, 2f, stroke)
                    canvas.drawArc(RectF(8f, 4.5f, 16f, 13f), 180f, 180f, false, stroke)
                    canvas.drawCircle(12f, 15.2f, 1.3f, fill)
                }
                IconKind.UNLOCK -> {
                    canvas.drawRoundRect(RectF(5.5f, 10.5f, 18.5f, 20f), 2f, 2f, stroke)
                    canvas.drawArc(RectF(8f, 4.5f, 16f, 13f), 180f, 135f, false, stroke)
                    canvas.drawCircle(12f, 15.2f, 1.3f, fill)
                }
                IconKind.REDACT -> {
                    canvas.drawRoundRect(RectF(4f, 6f, 20f, 18f), 2f, 2f, stroke)
                    canvas.drawRect(6.5f, 10f, 17.5f, 14f, fill)
                }
                IconKind.SHIELD, IconKind.SANITIZE -> {
                    val p = Path().apply {
                        moveTo(12f, 3.5f); lineTo(19f, 6.5f); lineTo(19f, 12.2f)
                        quadTo(19f, 17.5f, 12f, 20.5f)
                        quadTo(5f, 17.5f, 5f, 12.2f); lineTo(5f, 6.5f); close()
                    }
                    canvas.drawPath(p, stroke)
                    if (kind == IconKind.SANITIZE) {
                        val c = Path().apply { moveTo(9f, 12f); lineTo(11.2f, 14.3f); lineTo(15.5f, 9.8f) }
                        canvas.drawPath(c, stroke)
                    }
                }
                IconKind.PEN_SIGN -> {
                    val p = Path().apply { moveTo(4.5f, 17f); quadTo(8.5f, 11f, 11f, 15.5f); quadTo(13f, 18f, 15.5f, 13.5f) }
                    canvas.drawPath(p, stroke)
                    canvas.drawLine(4f, 19.5f, 20f, 19.5f, stroke)
                    canvas.drawLine(14f, 6.5f, 19.5f, 4f, stroke)
                }
                IconKind.KEY_CERT -> {
                    canvas.drawCircle(8.5f, 12f, 4f, stroke)
                    canvas.drawLine(12.5f, 12f, 20f, 12f, stroke)
                    canvas.drawLine(17f, 12f, 17f, 15.5f, stroke)
                    canvas.drawLine(20f, 12f, 20f, 14.5f, stroke)
                }
                IconKind.QR_CODE -> {
                    canvas.drawRect(4.5f, 4.5f, 10.5f, 10.5f, stroke)
                    canvas.drawRect(13.5f, 4.5f, 19.5f, 10.5f, stroke)
                    canvas.drawRect(4.5f, 13.5f, 10.5f, 19.5f, stroke)
                    canvas.drawRect(6.8f, 6.8f, 8.2f, 8.2f, fill)
                    canvas.drawRect(15.8f, 6.8f, 17.2f, 8.2f, fill)
                    canvas.drawRect(6.8f, 15.8f, 8.2f, 17.2f, fill)
                    canvas.drawRect(13.5f, 13.5f, 16f, 16f, fill)
                    canvas.drawRect(17f, 17f, 19.5f, 19.5f, fill)
                }
                IconKind.BARCODE -> {
                    canvas.drawLine(5f, 6f, 5f, 18f, stroke)
                    canvas.drawLine(8.5f, 6f, 8.5f, 18f, stroke)
                    canvas.drawLine(12f, 6f, 12f, 18f, stroke)
                    canvas.drawLine(16f, 6f, 16f, 18f, stroke)
                    canvas.drawLine(19f, 6f, 19f, 18f, stroke)
                }
                IconKind.OCR -> {
                    canvas.drawLine(7f, 6.5f, 17f, 6.5f, stroke)
                    canvas.drawLine(12f, 6.5f, 12f, 18f, stroke)
                    canvas.drawArc(RectF(3.5f, 3.5f, 20.5f, 20.5f), -25f, 50f, false, stroke)
                }
                IconKind.OCR_DEVANAGARI -> {
                    val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        this.color = this@VectorIconDrawable.color
                        textSize = 15.5f
                        textAlign = Paint.Align.CENTER
                        isFakeBoldText = true
                    }
                    canvas.drawText("अ", 12f, 17.2f, tp)
                }
                IconKind.WRENCH -> {
                    val p = Path().apply { moveTo(7f, 17f); lineTo(15.5f, 8.5f) }
                    canvas.drawPath(p, stroke)
                    canvas.drawCircle(16.5f, 7.5f, 3.2f, stroke)
                    canvas.drawCircle(6.5f, 17.5f, 2.2f, fill)
                }
                IconKind.BLANK_PAGE -> {
                    canvas.drawRoundRect(RectF(5.5f, 3.5f, 18.5f, 20.5f), 2f, 2f, stroke)
                    canvas.drawLine(9f, 12f, 15f, 12f, stroke)
                }
                IconKind.INVERT_COLOR, IconKind.MOON -> {
                    canvas.drawArc(RectF(4.5f, 4.5f, 19.5f, 19.5f), 40f, 260f, false, stroke)
                    canvas.drawCircle(12f, 12f, 5f, fill)
                }
                IconKind.SUN -> {
                    canvas.drawCircle(12f, 12f, 4.2f, stroke)
                    for (i in 0 until 8) {
                        val a = Math.toRadians(i * 45.0)
                        canvas.drawLine(
                            12f + (6.6f * Math.cos(a)).toFloat(), 12f + (6.6f * Math.sin(a)).toFloat(),
                            12f + (9.2f * Math.cos(a)).toFloat(), 12f + (9.2f * Math.sin(a)).toFloat(), stroke
                        )
                    }
                }
                IconKind.TAG -> {
                    val p = Path().apply {
                        moveTo(4f, 12f); lineTo(11f, 5f); lineTo(19.5f, 5f); lineTo(19.5f, 13.5f); lineTo(12.5f, 20f); close()
                    }
                    canvas.drawPath(p, stroke)
                    canvas.drawCircle(15.5f, 9f, 1.3f, fill)
                }
                IconKind.OUTLINE -> {
                    canvas.drawLine(9f, 7f, 19f, 7f, stroke)
                    canvas.drawLine(9f, 12f, 19f, 12f, stroke)
                    canvas.drawLine(9f, 17f, 19f, 17f, stroke)
                    canvas.drawCircle(5.5f, 7f, 1.2f, fill)
                    canvas.drawCircle(5.5f, 12f, 1.2f, fill)
                    canvas.drawCircle(5.5f, 17f, 1.2f, fill)
                }
                IconKind.PAPERCLIP, IconKind.EXTRACT_CLIP -> {
                    canvas.drawArc(RectF(8f, 4f, 16f, 12f), 180f, 180f, false, stroke)
                    canvas.drawLine(8f, 8f, 8f, 16.5f, stroke)
                    canvas.drawLine(16f, 8f, 16f, 15.5f, stroke)
                    canvas.drawArc(RectF(8f, 13.5f, 16f, 20f), 0f, 180f, false, stroke)
                }
                IconKind.COMPARE -> {
                    canvas.drawRoundRect(RectF(3.5f, 5f, 10.5f, 19f), 1.5f, 1.5f, stroke)
                    canvas.drawRoundRect(RectF(13.5f, 5f, 20.5f, 19f), 1.5f, 1.5f, stroke)
                }
                IconKind.PALETTE -> {
                    canvas.drawCircle(12f, 12f, 8f, stroke)
                    canvas.drawCircle(9.2f, 10f, 1.2f, fill)
                    canvas.drawCircle(14.5f, 9.5f, 1.2f, fill)
                    canvas.drawCircle(15f, 14.2f, 1.2f, fill)
                }
                IconKind.LAYOUT -> {
                    canvas.drawRoundRect(RectF(4f, 4.5f, 20f, 19.5f), 2f, 2f, stroke)
                    canvas.drawLine(4f, 9.5f, 20f, 9.5f, stroke)
                    canvas.drawLine(10f, 9.5f, 10f, 19.5f, stroke)
                }
                IconKind.BOLT -> {
                    val p = Path().apply {
                        moveTo(13.5f, 3.5f); lineTo(6f, 13f); lineTo(12f, 13f)
                        lineTo(10.5f, 20.5f); lineTo(18f, 11f); lineTo(12f, 11f); close()
                    }
                    canvas.drawPath(p, fill)
                }
                IconKind.STORAGE -> {
                    canvas.drawOval(RectF(5f, 4f, 19f, 9f), stroke)
                    canvas.drawLine(5f, 6.5f, 5f, 17.5f, stroke)
                    canvas.drawLine(19f, 6.5f, 19f, 17.5f, stroke)
                    canvas.drawArc(RectF(5f, 14.5f, 19f, 20f), 0f, 180f, false, stroke)
                }
                IconKind.GLOBE -> {
                    canvas.drawCircle(12f, 12f, 8f, stroke)
                    canvas.drawOval(RectF(8.5f, 4f, 15.5f, 20f), stroke)
                    canvas.drawLine(4.5f, 12f, 19.5f, 12f, stroke)
                }
                IconKind.BELL -> {
                    val p = Path().apply {
                        moveTo(6.5f, 16f); lineTo(6.5f, 11f); quadTo(6.5f, 5.5f, 12f, 5.5f)
                        quadTo(17.5f, 5.5f, 17.5f, 11f); lineTo(17.5f, 16f); lineTo(19.5f, 17.5f)
                        lineTo(4.5f, 17.5f); close()
                    }
                    canvas.drawPath(p, stroke)
                    canvas.drawCircle(12f, 19.5f, 1.4f, fill)
                }
                IconKind.INFO -> {
                    canvas.drawCircle(12f, 12f, 8f, stroke)
                    canvas.drawCircle(12f, 8f, 1.1f, fill)
                    canvas.drawLine(12f, 11f, 12f, 16.5f, stroke)
                }
                IconKind.MAIL -> {
                    canvas.drawRoundRect(RectF(3.5f, 6f, 20.5f, 18f), 2f, 2f, stroke)
                    val p = Path().apply { moveTo(4.5f, 7f); lineTo(12f, 13f); lineTo(19.5f, 7f) }
                    canvas.drawPath(p, stroke)
                }
                IconKind.BULB -> {
                    canvas.drawCircle(12f, 10f, 5.2f, stroke)
                    canvas.drawLine(9.5f, 16.5f, 14.5f, 16.5f, stroke)
                    canvas.drawLine(10f, 19.5f, 14f, 19.5f, stroke)
                }
                IconKind.BUG -> {
                    canvas.drawOval(RectF(8f, 7.5f, 16f, 19f), stroke)
                    canvas.drawLine(12f, 7.5f, 12f, 19f, stroke)
                    canvas.drawLine(5f, 10f, 8f, 11f, stroke); canvas.drawLine(16f, 11f, 19f, 10f, stroke)
                    canvas.drawLine(5f, 15.5f, 8f, 15f, stroke); canvas.drawLine(16f, 15f, 19f, 15.5f, stroke)
                }
                IconKind.HELP -> {
                    canvas.drawCircle(12f, 12f, 8f, stroke)
                    canvas.drawArc(RectF(9.5f, 7.5f, 14.5f, 11.5f), 190f, 200f, false, stroke)
                    canvas.drawLine(12f, 11.5f, 12f, 13.8f, stroke)
                    canvas.drawCircle(12f, 16.5f, 1.1f, fill)
                }
                IconKind.USER -> {
                    canvas.drawCircle(12f, 8.5f, 3.5f, stroke)
                    canvas.drawArc(RectF(5.5f, 13.5f, 18.5f, 22f), 180f, 180f, false, stroke)
                }
                IconKind.PHONE -> {
                    canvas.drawRoundRect(RectF(7f, 3.5f, 17f, 20.5f), 2f, 2f, stroke)
                    canvas.drawCircle(12f, 17.5f, 1f, fill)
                }
                IconKind.CLOCK -> {
                    canvas.drawCircle(12f, 12f, 8f, stroke)
                    canvas.drawLine(12f, 7.5f, 12f, 12f, stroke)
                    canvas.drawLine(12f, 12f, 15.5f, 14f, stroke)
                }
            }
            canvas.restore()
        }

        override fun setAlpha(alpha: Int) { stroke.alpha = alpha; fill.alpha = alpha }
        override fun setColorFilter(cf: ColorFilter?) { stroke.colorFilter = cf; fill.colorFilter = cf }
        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
    }
}
