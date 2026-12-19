package com.ta2pwd.secondlock

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowInsets
import android.view.WindowManager
import android.view.WindowManager.LayoutParams
import android.view.animation.DecelerateInterpolator
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * The full-screen window above the lock screen: follows the finger in, closes on a swipe to the
 * right, on Close, after [IDLE_TIMEOUT_MS] without a touch, or when the service says so.
 * What it shows comes from [PageContent]. It never takes focus, so it cannot receive PIN input.
 */
class SecondPage(
    private val context: Context,
    private val windowManager: WindowManager,
    private val content: PageContent,
) {
    private enum class State { HIDDEN, DRAGGING, OPENING, OPEN, CLOSING }

    private val handler = Handler(Looper.getMainLooper())
    private val idleTimeout = Runnable { close("idle timeout") }

    private var state = State.HIDDEN
    private var root: RootLayout? = null

    /** The part that slides. [root] itself stays in place and is transparent. */
    private var sheet: View? = null

    // ---- Opening, driven by the edge strip ---------------------------------------------------

    /** Adds the page just off the right edge. Returns false if it cannot be opened now. */
    fun beginDrag(): Boolean {
        if (state != State.HIDDEN || !addWindow()) return false
        state = State.DRAGGING
        restartIdleTimer()
        return true
    }

    fun dragTo(distance: Float) {
        if (state != State.DRAGGING) return
        val width = width().toFloat()
        sheet?.translationX = (width - distance).coerceIn(0f, width)
        restartIdleTimer()
    }

    fun release(distance: Float, velocity: Float, cancelled: Boolean) {
        if (state != State.DRAGGING) return
        if (!cancelled && passesThreshold(distance, velocity)) {
            state = State.OPENING
            slideTo(0f) {
                state = State.OPEN
                EventLog.i(context, "Page opened")
            }
        } else {
            close(if (cancelled) "drag cancelled" else "not dragged far enough")
        }
    }

    // ---- Closing -----------------------------------------------------------------------------

    /** Slides the page out, then removes it. */
    fun close(reason: String) {
        if (state == State.HIDDEN || state == State.CLOSING) return
        state = State.CLOSING
        slideTo(width().toFloat()) { closeNow(reason) }
    }

    /** Removes the page at once. Used on screen off, on unlock and when the service stops. */
    fun closeNow(reason: String) {
        val window = root ?: return
        handler.removeCallbacks(idleTimeout)
        sheet?.animate()?.cancel()
        state = State.HIDDEN
        root = null
        sheet = null
        try {
            windowManager.removeViewImmediate(window)
        } catch (t: Throwable) {
            EventLog.e(context, "Could not remove page", t)
        }
        notifyClosed()
        EventLog.i(context, "Page closed ($reason)")
    }

    // ---- Window ------------------------------------------------------------------------------

    private fun addWindow(): Boolean {
        val params = LayoutParams(
            LayoutParams.MATCH_PARENT,
            LayoutParams.MATCH_PARENT,
            LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            LayoutParams.FLAG_NOT_FOCUSABLE or
                LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                LayoutParams.FLAG_HARDWARE_ACCELERATED or
                // The lock screen turns the display off after a few seconds. Stay on while the
                // page is present; the idle timeout removes the page and this flag with it.
                LayoutParams.FLAG_KEEP_SCREEN_ON,
            PixelFormat.TRANSLUCENT,
        ).apply {
            layoutInDisplayCutoutMode = LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            fitInsetsTypes = 0 // Extend under the system bars.
            title = "SecondLockPage"
        }
        return try {
            val newSheet = buildSheet()
            newSheet.translationX = width().toFloat()
            val window = RootLayout(context).apply { addView(newSheet, MATCH_PARENT, MATCH_PARENT) }
            windowManager.addView(window, params)
            root = window
            sheet = newSheet
            true
        } catch (t: Throwable) {
            EventLog.e(context, "Could not add page", t)
            notifyClosed()
            false
        }
    }

    private fun buildSheet(): View {
        val themed = ContextThemeWrapper(context, android.R.style.Theme_DeviceDefault)
        val margin = (16 * density()).roundToInt()
        val closeButton = Button(themed).apply {
            setText(R.string.page_close)
            isAllCaps = false
            setOnClickListener { close("Close button") }
        }
        return LinearLayout(themed).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(context.getColor(R.color.page_background))
            isClickable = true // Empty areas must not let touches through.
            addView(content.createView(themed), LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
            addView(
                closeButton,
                LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply {
                    gravity = Gravity.CENTER_HORIZONTAL
                    setMargins(margin, margin, margin, margin)
                },
            )
            setOnApplyWindowInsetsListener { view, insets ->
                val bars = insets.getInsets(
                    WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout(),
                )
                view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
                WindowInsets.CONSUMED
            }
        }
    }

    private fun notifyClosed() {
        try {
            content.onClosed()
        } catch (t: Throwable) {
            EventLog.e(context, "PageContent.onClosed failed", t)
        }
    }

    // ---- Movement ----------------------------------------------------------------------------

    private fun passesThreshold(distance: Float, velocity: Float): Boolean {
        val fling = FLING_DP_PER_S * density()
        // The dp limit keeps the swipe short on tablets.
        val threshold = minOf(width() * DISTANCE_FRACTION, MAX_DISTANCE_DP * density())
        return velocity > fling || (distance > threshold && velocity > -fling)
    }

    private fun slideTo(target: Float, onEnd: () -> Unit) {
        val view = sheet ?: return
        val fraction = abs(target - view.translationX) / width().coerceAtLeast(1)
        view.animate().cancel()
        view.animate()
            .translationX(target)
            .setDuration((MAX_SLIDE_MS * fraction).toLong().coerceIn(80, MAX_SLIDE_MS))
            .setInterpolator(DecelerateInterpolator())
            .withEndAction(onEnd) // Not called when the animation is cancelled.
            .start()
    }

    private fun restartIdleTimer() {
        handler.removeCallbacks(idleTimeout)
        handler.postDelayed(idleTimeout, IDLE_TIMEOUT_MS)
    }

    private fun width() = windowManager.currentWindowMetrics.bounds.width()

    private fun density() = context.resources.displayMetrics.density

    /** Takes over horizontal swipes to the right, and leaves every other touch to the content. */
    @SuppressLint("ViewConstructor", "ClickableViewAccessibility")
    private inner class RootLayout(context: Context) : FrameLayout(context) {
        private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
        private var velocityTracker: VelocityTracker? = null
        private var downX = 0f
        private var downY = 0f
        private var swiping = false

        override fun dispatchTouchEvent(event: MotionEvent): Boolean {
            if (state == State.OPEN) restartIdleTimer()
            if (event.actionMasked == MotionEvent.ACTION_DOWN) {
                velocityTracker?.recycle()
                velocityTracker = VelocityTracker.obtain()
                downX = event.rawX
                downY = event.rawY
                swiping = false
            }
            velocityTracker?.addMovement(event)
            return super.dispatchTouchEvent(event)
        }

        override fun onInterceptTouchEvent(event: MotionEvent): Boolean {
            val dx = event.rawX - downX
            if (event.actionMasked == MotionEvent.ACTION_MOVE && state == State.OPEN &&
                dx > touchSlop && dx > abs(event.rawY - downY)
            ) {
                swiping = true
            }
            return swiping
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            if (!swiping || state != State.OPEN) return true
            val dx = event.rawX - downX
            when (event.actionMasked) {
                MotionEvent.ACTION_MOVE -> {
                    sheet?.animate()?.cancel()
                    sheet?.translationX = dx.coerceAtLeast(0f)
                }

                MotionEvent.ACTION_UP -> {
                    val tracker = velocityTracker
                    tracker?.computeCurrentVelocity(1000)
                    if (passesThreshold(dx, tracker?.xVelocity ?: 0f)) {
                        close("swipe")
                    } else {
                        slideTo(0f) {}
                    }
                }

                MotionEvent.ACTION_CANCEL -> slideTo(0f) {}
            }
            return true
        }

        override fun onDetachedFromWindow() {
            super.onDetachedFromWindow()
            velocityTracker?.recycle()
            velocityTracker = null
        }
    }

    private companion object {
        const val IDLE_TIMEOUT_MS = 30_000L
        const val DISTANCE_FRACTION = 0.35f
        const val MAX_DISTANCE_DP = 160f
        const val FLING_DP_PER_S = 600f
        const val MAX_SLIDE_MS = 280L
    }
}
