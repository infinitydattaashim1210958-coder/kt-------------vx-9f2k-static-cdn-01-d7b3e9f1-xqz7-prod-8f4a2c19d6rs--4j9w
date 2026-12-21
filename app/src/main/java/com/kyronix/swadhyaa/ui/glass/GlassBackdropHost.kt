package com.kyronix.swadhyaa.ui.glass

import android.content.Context
import android.graphics.Canvas
import android.graphics.RenderNode
import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.widget.FrameLayout
import androidx.annotation.RequiresApi
import java.lang.ref.WeakReference

/**
 * Isolated backdrop-capture container for native Android Views.
 *
 * Key guarantees:
 *  1. Separates [backdropContainer] (recorded into a GPU [RenderNode]) from glass overlays
 *     added directly to this host, completely preventing infinite capture/render loops.
 *  2. Exposes real underlying scrolled/animated content to descendant [GlassSurfaceLayout]s.
 *  3. Zero overhead when [ArtefactGlassSettings.liquidGlassEnabled] is `false`.
 *  4. Never uses synchronous bitmap readback inside animation loops.
 */
class GlassBackdropHost(context: Context) : FrameLayout(context) {

    /** Child container holding the real background & scrollable content sampled by glass surfaces. */
    val backdropContainer: FrameLayout = FrameLayout(context)

    /** Child container holding floating glass chrome (headers, nav bars, search pills, drawers). */
    val overlayContainer: FrameLayout = FrameLayout(context)

    private val surfaces = mutableListOf<WeakReference<GlassSurfaceLayout>>()
    private var backdropNode: Any? = null // android.graphics.RenderNode on API 29+
    private var isRecordingBackdrop = false
    private var backdropDirty = true
    private var scrollListenerAttached = false

    private val scrollChangedListener = ViewTreeObserver.OnScrollChangedListener {
        if (ArtefactGlassSettings.liquidGlassEnabled) {
            markBackdropDirty()
        }
    }

    init {
        clipChildren = false
        clipToPadding = false
        addView(
            backdropContainer,
            LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        )
        addView(
            overlayContainer,
            LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        )
    }

    fun setBackdropContent(view: View) {
        backdropContainer.removeAllViews()
        backdropContainer.addView(
            view,
            LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        )
        markBackdropDirty()
    }

    fun addOverlayView(view: View, params: LayoutParams) {
        overlayContainer.addView(view, params)
    }

    fun registerSurface(surface: GlassSurfaceLayout) {
        surfaces.removeAll { it.get() == null || it.get() === surface }
        surfaces.add(WeakReference(surface))
        invalidate()
    }

    fun unregisterSurface(surface: GlassSurfaceLayout) {
        surfaces.removeAll { it.get() == null || it.get() === surface }
    }

    /** Call when underlying scroll, tab, theme, or dynamic content changes. */
    fun markBackdropDirty() {
        backdropDirty = true
        if (!ArtefactGlassSettings.liquidGlassEnabled) return
        invalidate()
        notifySurfaces()
    }

    private fun notifySurfaces() {
        val iter = surfaces.iterator()
        while (iter.hasNext()) {
            val s = iter.next().get()
            if (s == null) {
                iter.remove()
            } else if (s.visibility == View.VISIBLE) {
                s.onBackdropUpdated()
            }
        }
    }

    fun isRecordingBackdropNow(): Boolean = isRecordingBackdrop

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        backdropDirty = true
        notifySurfaces()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (!scrollListenerAttached && viewTreeObserver.isAlive) {
            viewTreeObserver.addOnScrollChangedListener(scrollChangedListener)
            scrollListenerAttached = true
        }
    }

    override fun onDetachedFromWindow() {
        if (scrollListenerAttached && viewTreeObserver.isAlive) {
            viewTreeObserver.removeOnScrollChangedListener(scrollChangedListener)
            scrollListenerAttached = false
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            (backdropNode as? RenderNode)?.discardDisplayList()
        }
        backdropNode = null
        super.onDetachedFromWindow()
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    fun getRecordedBackdropNode(): RenderNode? {
        if (!ArtefactGlassSettings.liquidGlassEnabled) return null
        if (!isHardwareAccelerated || width <= 0 || height <= 0) return null
        val node = (backdropNode as? RenderNode) ?: RenderNode("SwadhyayBackdrop").also {
            backdropNode = it
        }
        if (backdropDirty || !node.hasDisplayList()) {
            recordBackdropInto(node)
        }
        return if (node.hasDisplayList()) node else null
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun recordBackdropInto(node: RenderNode) {
        if (isRecordingBackdrop || width <= 0 || height <= 0) return
        isRecordingBackdrop = true
        try {
            node.setPosition(0, 0, width, height)
            val recCanvas = node.beginRecording(width, height)
            try {
                backdropContainer.draw(recCanvas)
            } finally {
                node.endRecording()
            }
            backdropDirty = false
        } finally {
            isRecordingBackdrop = false
        }
    }

    override fun dispatchDraw(canvas: Canvas) {
        if (
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            canvas.isHardwareAccelerated &&
            GlassPerformanceController.shouldUseOpticalBackdrop(context, canvas.isHardwareAccelerated)
        ) {
            val node = (backdropNode as? RenderNode) ?: RenderNode("SwadhyayBackdrop").also {
                backdropNode = it
            }
            // Record backdropLayer once per frame before drawing overlays so every sibling
            // glass surface reads the exact same fresh, loop-free GPU display list.
            recordBackdropInto(node)
            if (node.hasDisplayList()) {
                canvas.drawRenderNode(node)
            } else {
                drawChild(canvas, backdropContainer, drawingTime)
            }
            drawChild(canvas, overlayContainer, drawingTime)
        } else {
            super.dispatchDraw(canvas)
        }
    }
}
