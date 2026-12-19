package com.ta2pwd.secondlock

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.LinearLayout
import android.widget.TextClock
import android.widget.TextView

/**
 * What the second page shows. **This is the file to change in your own version.**
 *
 * [SecondPage] provides everything around it: the window, the dark background, space for the
 * system bars, the Close button, the swipe gestures and the idle timeout.
 *
 * Everything here is visible to anyone holding the locked device.
 */
class PageContent {

    /**
     * Builds the page. Called on the main thread each time the page starts to open, while the
     * finger is already dragging, so keep it fast and load data in the background.
     */
    fun createView(context: Context): View {
        val clock = TextClock(context).apply {
            format24Hour = "HH:mm"
            format12Hour = "h:mm"
            typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 72f)
        }
        val date = TextClock(context).apply {
            format24Hour = "EEEE, d MMMM"
            format12Hour = "EEEE, MMMM d"
            setTextColor(0xB3FFFFFF.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
        }
        val placeholder = TextView(context).apply {
            setText(R.string.page_placeholder)
            setTextColor(0x80FFFFFF.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            setPadding(0, (32 * resources.displayMetrics.density).toInt(), 0, 0)
        }
        return LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            for (view in listOf(clock, date, placeholder)) addView(view, WRAP_CONTENT, WRAP_CONTENT)
        }
    }

    /** The page is gone. Cancel running requests and drop references to its views here. */
    fun onClosed() = Unit
}
