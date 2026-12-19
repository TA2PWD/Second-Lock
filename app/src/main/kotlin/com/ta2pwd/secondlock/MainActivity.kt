package com.ta2pwd.secondlock

import android.accessibilityservice.AccessibilityServiceInfo
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowInsets
import android.view.accessibility.AccessibilityManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import kotlin.math.roundToInt

/** Setup screen: service status, shortcuts to the system settings, and the event log. */
class MainActivity : Activity() {

    private lateinit var statusView: TextView
    private lateinit var logView: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        statusView = text(size = 20f, bold = true)
        logView = text(size = 12f).apply {
            typeface = Typeface.MONOSPACE
            setTextIsSelectable(true)
        }
        val logHeader = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(
                text(R.string.log_title, size = 16f, bold = true),
                LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f),
            )
            addView(button(R.string.log_clear) { EventLog.clear(this@MainActivity) })
        }
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(statusView)
            addView(text(R.string.how_to))
            addView(button(R.string.open_accessibility) { openAccessibilitySettings() })
            addView(button(R.string.open_app_info) { openAppInfo() })
            addView(logHeader)
            addView(logView)
        }
        val scroll = ScrollView(this).apply {
            clipToPadding = false
            addView(column)
            setOnApplyWindowInsetsListener { view, insets ->
                val bars = insets.getInsets(
                    WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout(),
                )
                val pad = dp(16)
                view.setPadding(pad + bars.left, pad + bars.top, pad + bars.right, pad + bars.bottom)
                WindowInsets.CONSUMED
            }
        }
        setContentView(scroll)
    }

    override fun onResume() {
        super.onResume()
        EventLog.listener = ::refresh
        refresh()
    }

    override fun onPause() {
        EventLog.listener = null
        super.onPause()
    }

    private fun refresh() {
        statusView.setText(
            when {
                !isServiceEnabled() -> R.string.status_off
                SecondLockService.isConnected -> R.string.status_connected
                else -> R.string.status_enabled
            },
        )
        logView.text = EventLog.newestFirst(this).joinToString("\n")
            .ifEmpty { getString(R.string.log_empty) }
    }

    private fun isServiceEnabled(): Boolean =
        getSystemService(AccessibilityManager::class.java)
            .getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
            .any { it.resolveInfo?.serviceInfo?.packageName == packageName }

    private fun openAccessibilitySettings() = open(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))

    private fun openAppInfo() = open(
        Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", packageName, null),
        ),
    )

    private fun open(intent: Intent) {
        try {
            startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            EventLog.e(this, "Could not open settings", e)
        }
    }

    private fun text(textId: Int? = null, size: Float = 14f, bold: Boolean = false) =
        TextView(this).apply {
            textId?.let { setText(it) }
            setTextSize(TypedValue.COMPLEX_UNIT_SP, size)
            if (bold) typeface = Typeface.DEFAULT_BOLD
            setPadding(0, dp(6), 0, dp(6))
        }

    private fun button(textId: Int, onClick: () -> Unit) = Button(this).apply {
        setText(textId)
        isAllCaps = false
        setOnClickListener { onClick() }
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).roundToInt()
}
