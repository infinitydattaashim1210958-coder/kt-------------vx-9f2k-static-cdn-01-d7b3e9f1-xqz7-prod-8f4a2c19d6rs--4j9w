package com.kyronix.swadhyaa.presentation.artefact

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.view.MotionEvent
import android.view.View
import kotlin.math.max

/**
 * Normalized (0..1) freehand & highlighter overlay drawn on top of a PDF page.
 * Because coordinates are stored relative to view width/height, strokes stay
 * aligned when zooming, rotating, or burning directly into an exported PDF.
 */
class ArtefactAnnotationView(context: Context) : View(context) {

    var drawEnabled: Boolean = false
    var isHighlighter: Boolean = true
    var strokeColor: Int = Color.parseColor("#F0C26A")
    var strokeWidthDp: Float = 16f

    private val strokes = mutableListOf<ArtefactStrokeHolder>()
    private var currentPoints: MutableList<Pair<Float, Float>>? = null

    var onStrokesChanged: ((List<com.kyronix.swadhyaa.data.artefact.ArtefactStroke>) -> Unit)? = null
    private var currentPageIndex: Int = 0

    private data class ArtefactStrokeHolder(
        val colorArgb: Int,
        val strokeWidth: Float,
        val isHighlighter: Boolean,
        val points: List<Pair<Float, Float>>
    )

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val path = Path()

    fun setPageStrokes(pageIndex: Int, list: List<com.kyronix.swadhyaa.data.artefact.ArtefactStroke>) {
        currentPageIndex = pageIndex
        strokes.clear()
        list.forEach { s ->
            strokes += ArtefactStrokeHolder(
                colorArgb = s.colorArgb,
                strokeWidth = s.strokeWidth,
                isHighlighter = s.isHighlighter,
                points = s.points.map { it.x to it.y }
            )
        }
        invalidate()
    }

    fun getPageStrokes(): List<com.kyronix.swadhyaa.data.artefact.ArtefactStroke> =
        strokes.map { h ->
            com.kyronix.swadhyaa.data.artefact.ArtefactStroke(
                pageIndex = currentPageIndex,
                colorArgb = h.colorArgb,
                strokeWidth = h.strokeWidth,
                isHighlighter = h.isHighlighter,
                points = h.points.map { (x, y) ->
                    com.kyronix.swadhyaa.data.artefact.ArtefactStrokePoint(x, y)
                }
            )
        }

    fun undoLastStroke(): Boolean {
        if (strokes.isEmpty()) return false
        strokes.removeAt(strokes.lastIndex)
        invalidate()
        onStrokesChanged?.invoke(getPageStrokes())
        return true
    }

    fun clearStrokes() {
        strokes.clear()
        currentPoints = null
        invalidate()
        onStrokesChanged?.invoke(getPageStrokes())
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!drawEnabled) return false
        val w = max(1, width).toFloat()
        val h = max(1, height).toFloat()
        val nx = (event.x / w).coerceIn(0f, 1f)
        val ny = (event.y / h).coerceIn(0f, 1f)

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                currentPoints = mutableListOf(nx to ny)
                invalidate()
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                currentPoints?.add(nx to ny)
                invalidate()
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                parent?.requestDisallowInterceptTouchEvent(false)
                currentPoints?.let { pts ->
                    if (pts.isNotEmpty()) {
                        strokes += ArtefactStrokeHolder(
                            colorArgb = strokeColor,
                            strokeWidth = strokeWidthDp,
                            isHighlighter = isHighlighter,
                            points = pts.toList()
                        )
                    }
                }
                currentPoints = null
                invalidate()
                onStrokesChanged?.invoke(getPageStrokes())
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        val density = resources.displayMetrics.density

        fun drawHolder(holder: ArtefactStrokeHolder) {
            if (holder.points.isEmpty()) return
            paint.color = if (holder.isHighlighter) {
                Color.argb(95, Color.red(holder.colorArgb), Color.green(holder.colorArgb), Color.blue(holder.colorArgb))
            } else {
                holder.colorArgb
            }
            paint.strokeWidth = holder.strokeWidth * density
            path.reset()
            holder.points.forEachIndexed { idx, (px, py) ->
                val x = px * w
                val y = py * h
                if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            canvas.drawPath(path, paint)
        }

        strokes.forEach(::drawHolder)
        currentPoints?.let {
            drawHolder(ArtefactStrokeHolder(strokeColor, strokeWidthDp, isHighlighter, it))
        }
    }
}

/**
 * Smooth canvas pad for drawing reusable digital signatures exported as transparent PNGs.
 */
class ArtefactSignaturePadView(context: Context) : View(context) {

    var inkColor: Int = Color.parseColor("#111111")
    private val paths = mutableListOf<Path>()
    private var activePath: Path? = null

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        strokeWidth = 6f * resources.displayMetrics.density / 2f
    }

    fun clear() {
        paths.clear()
        activePath = null
        invalidate()
    }

    fun isEmpty(): Boolean = paths.isEmpty() && activePath == null

    fun renderTransparentBitmap(): Bitmap {
        val w = max(1, width)
        val h = max(1, height)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        paint.color = inkColor
        paths.forEach { c.drawPath(it, paint) }
        return bmp
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                activePath = Path().apply { moveTo(event.x, event.y) }
                invalidate()
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                activePath?.lineTo(event.x, event.y)
                invalidate()
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                parent?.requestDisallowInterceptTouchEvent(false)
                activePath?.let { paths += it }
                activePath = null
                invalidate()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawColor(Color.WHITE)
        // Baseline signature guide
        val guide = Paint().apply {
            color = Color.parseColor("#D8D2C5")
            strokeWidth = 2f
        }
        val baseY = height * 0.78f
        canvas.drawLine(width * 0.08f, baseY, width * 0.92f, baseY, guide)

        paint.color = inkColor
        paths.forEach { canvas.drawPath(it, paint) }
        activePath?.let { canvas.drawPath(it, paint) }
    }
}

/**
 * Lightweight audio amplitude bar waveform renderer for Artefact Voice Memos.
 */
class ArtefactWaveformView(context: Context) : View(context) {

    var barColor: Int = Color.parseColor("#F0C26A")
    private val samples = mutableListOf<Float>()

    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeCap = Paint.Cap.ROUND
    }

    fun pushSample(normalized: Float) {
        samples += normalized.coerceIn(0.06f, 1f)
        if (samples.size > 64) samples.removeAt(0)
        invalidate()
    }

    fun setSamples(values: List<Float>) {
        samples.clear()
        samples.addAll(values.map { it.coerceIn(0.06f, 1f) })
        invalidate()
    }

    fun exportCsv(): String = samples.joinToString(",") { String.format("%.2f", it) }

    fun clear() {
        samples.clear()
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (samples.isEmpty()) return
        val w = width.toFloat()
        val h = height.toFloat()
        val count = samples.size
        val step = w / max(1, count)
        barPaint.color = barColor
        barPaint.strokeWidth = max(2f, step * 0.58f)
        val midY = h / 2f
        samples.forEachIndexed { i, amp ->
            val x = step * i + step / 2f
            val halfH = (h * 0.44f) * amp
            canvas.drawLine(x, midY - halfH, x, midY + halfH, barPaint)
        }
    }
}
