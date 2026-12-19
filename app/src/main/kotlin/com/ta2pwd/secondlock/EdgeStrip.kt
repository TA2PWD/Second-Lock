package com.ta2pwd.secondlock

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.view.Gravity
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.view.WindowManager.LayoutParams
import kotlin.math.roundToInt

/**
 * The touch area on the right edge that opens the page. Touches outside it reach the lock screen
 * (FLAG_NOT_TOUCH_MODAL). It never takes focus, so it cannot receive key or PIN input.
 */
class EdgeStrip(
    private val context: Context,
    private val windowManager: WindowManager,
    private val callbacks: Callbacks,
) {
    interface Callbacks {
        /** A leftward drag began. Return false to ignore the rest of this gesture. */
        fun onDragStart(): Boolean

        /** [distance] is how far the finger has moved left, in px. */
        fun onDrag(distance: Float)

        /** [velocity] is in px/s, positive when moving left. */
        fun onRelease(distance: Float, velocity: Float, cancelled: Boolean)
    }

    private var view: StripView? = null

    val isShowing: Boolean get() = view != null

    fun show() {
        if (view != null) return
        val strip = StripView(context)
        val params = layoutParams()
        try {
            windowManager.addView(strip, params)
            view = strip
            EventLog.i(context, "Strip added (${params.width}x${params.height}px)")
        } catch (t: Throwable) {
            EventLog.e(context, "Could not add strip", t)
        }
    }

    /** Call after rotation or any other change of the screen size. */
    fun updateSize() {
        val strip = view ?: return
        val params = layoutParams()
        try {
            // Updated in place: adding it again would put it above an open page.
            windowManager.updateViewLayout(strip, params)
            EventLog.i(context, "Strip resized (${params.width}x${params.height}px)")
        } catch (t: Throwable) {
            EventLog.e(context, "Could not resize strip", t)
        }
    }

    fun hide(reason: String) {
        val strip = view ?: return
        view = null
        try {
            windowManager.removeViewImmediate(strip)
            EventLog.i(context, "Strip removed ($reason)")
        } catch (t: Throwable) {
            EventLog.e(context, "Could not remove strip", t)
        }
    }

    @SuppressLint("RtlHardcoded") // The page always comes from the physical right edge.
    private fun layoutParams(): LayoutParams {
        val density = context.resources.displayMetrics.density
        val screenHeight = windowManager.currentWindowMetrics.bounds.height()
        return LayoutParams(
            (WIDTH_DP * density).roundToInt(),
            (screenHeight * HEIGHT_FRACTION).roundToInt(),
            LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            LayoutParams.FLAG_NOT_FOCUSABLE or
                LayoutParams.FLAG_NOT_TOUCH_MODAL or
                LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.RIGHT or Gravity.CENTER_VERTICAL
            layoutInDisplayCutoutMode = LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            title = "SecondLockStrip"
        }
    }

    @SuppressLint("ViewConstructor", "ClickableViewAccessibility")
    private inner class StripView(context: Context) : View(context) {
        private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
        private val density = resources.displayMetrics.density
        private val handlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = HANDLE_COLOR }
        private val exclusionRect = Rect()
        private val exclusionRects = listOf(exclusionRect)

        private var velocityTracker: VelocityTracker? = null
        private var downX = 0f
        private var dragging = false
        private var ignoring = false

        override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
            super.onLayout(changed, left, top, right, bottom)
            // Keeps the system back gesture off the strip. Android honors up to 200dp per edge.
            exclusionRect.set(0, 0, width, height)
            systemGestureExclusionRects = exclusionRects
        }

        override fun onDraw(canvas: Canvas) {
            val handleWidth = HANDLE_WIDTH_DP * density
            val handleHeight = (HANDLE_HEIGHT_DP * density).coerceAtMost(height.toFloat())
            val right = width - HANDLE_MARGIN_DP * density
            val top = (height - handleHeight) / 2
            canvas.drawRoundRect(
                right - handleWidth, top, right, top + handleHeight,
                handleWidth / 2, handleWidth / 2, handlePaint,
            )
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            val distance = downX - event.rawX
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    reset()
                    downX = event.rawX
                    velocityTracker = VelocityTracker.obtain().also { it.addMovement(event) }
                }

                MotionEvent.ACTION_MOVE -> {
                    velocityTracker?.addMovement(event)
                    if (!dragging && !ignoring && distance > touchSlop) {
                        dragging = callbacks.onDragStart()
                        ignoring = !dragging
                    }
                    if (dragging) callbacks.onDrag(distance)
                }

                MotionEvent.ACTION_UP -> {
                    if (dragging) {
                        val tracker = velocityTracker
                        tracker?.addMovement(event)
                        tracker?.computeCurrentVelocity(1000)
                        callbacks.onRelease(distance, -(tracker?.xVelocity ?: 0f), cancelled = false)
                    }
                    reset()
                }

                MotionEvent.ACTION_CANCEL -> {
                    EventLog.i(context, "Strip touch cancelled by the system")
                    if (dragging) callbacks.onRelease(0f, 0f, cancelled = true)
                    reset()
                }
            }
            return true
        }

        override fun onDetachedFromWindow() {
            super.onDetachedFromWindow()
            reset()
        }

        private fun reset() {
            dragging = false
            ignoring = false
            velocityTracker?.recycle()
            velocityTracker = null
        }
    }

    private companion object {
        /** Touch area. The visible handle inside it is smaller. */
        const val WIDTH_DP = 24f
        const val HEIGHT_FRACTION = 0.5f

        const val HANDLE_WIDTH_DP = 4f
        const val HANDLE_HEIGHT_DP = 96f
        const val HANDLE_MARGIN_DP = 3f
        const val HANDLE_COLOR = 0x99FFFFFF.toInt()
    }
}
