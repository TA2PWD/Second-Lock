package com.ta2pwd.secondlock

import android.accessibilityservice.AccessibilityService
import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent

/**
 * Shows the [EdgeStrip] while the device is locked and the screen is on, and removes every window
 * as soon as that is no longer true. It never tries to unlock or dismiss the lock screen.
 */
class SecondLockService : AccessibilityService() {

    private val handler = Handler(Looper.getMainLooper())
    private val recheckToken = Any()

    private lateinit var keyguard: KeyguardManager
    private lateinit var power: PowerManager
    private var strip: EdgeStrip? = null
    private var page: SecondPage? = null
    private var receiverRegistered = false

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_SCREEN_ON -> scheduleChecks("screen on")
                Intent.ACTION_SCREEN_OFF -> removeWindows("screen off")
                Intent.ACTION_USER_PRESENT -> removeWindows("unlocked")
            }
        }
    }

    /** Runs while a window is shown, in case a broadcast is late or missing. */
    private val watchdog = object : Runnable {
        override fun run() {
            if (isLockedAndOn()) {
                handler.postDelayed(this, WATCHDOG_INTERVAL_MS)
            } else {
                removeWindows("watchdog")
            }
        }
    }

    private val stripCallbacks = object : EdgeStrip.Callbacks {
        override fun onDragStart() = isLockedAndOn() && page?.beginDrag() == true

        override fun onDrag(distance: Float) {
            page?.dragTo(distance)
        }

        override fun onRelease(distance: Float, velocity: Float, cancelled: Boolean) {
            page?.release(distance, velocity, cancelled)
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        tearDown() // In case the system reconnects the same instance.
        keyguard = getSystemService(KeyguardManager::class.java)
        power = getSystemService(PowerManager::class.java)
        // Must come from the service's own context: it carries the token for overlay windows.
        val windowManager = getSystemService(WindowManager::class.java)
        strip = EdgeStrip(this, windowManager, stripCallbacks)
        page = SecondPage(this, windowManager, PageContent())
        registerScreenReceiver()
        isConnected = true
        EventLog.i(this, "Service connected")
        scheduleChecks("service connected")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit // Subscribed to none.

    override fun onInterrupt() = Unit

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        strip?.updateSize()
    }

    override fun onUnbind(intent: Intent?): Boolean {
        tearDown()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        tearDown()
        super.onDestroy()
    }

    // ---- Lock state --------------------------------------------------------------------------

    private fun isLockedAndOn() = keyguard.isKeyguardLocked && power.isInteractive

    /** The lock state can lag behind ACTION_SCREEN_ON, so it is checked several times. */
    private fun scheduleChecks(reason: String) {
        handler.removeCallbacksAndMessages(recheckToken)
        for (delay in RECHECK_DELAYS_MS) {
            handler.postDelayed({ check("$reason +${delay}ms") }, recheckToken, delay)
        }
    }

    private fun check(reason: String) {
        val strip = strip ?: return
        if (!isLockedAndOn()) {
            hideWindows(reason)
        } else if (!strip.isShowing) {
            EventLog.i(this, "Locked ($reason)")
            strip.show()
            handler.removeCallbacks(watchdog)
            handler.postDelayed(watchdog, WATCHDOG_INTERVAL_MS)
        }
    }

    private fun removeWindows(reason: String) {
        handler.removeCallbacksAndMessages(recheckToken)
        hideWindows(reason)
    }

    private fun hideWindows(reason: String) {
        handler.removeCallbacks(watchdog)
        page?.closeNow(reason)
        strip?.hide(reason)
    }

    // ---- Setup and teardown ------------------------------------------------------------------

    private fun registerScreenReceiver() {
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            // USER_PRESENT is sent by SystemUI, not by the system uid, so NOT_EXPORTED drops it.
            // EXPORTED is safe here: only the system may send these three protected actions.
            registerReceiver(screenReceiver, filter, Context.RECEIVER_EXPORTED)
        } else {
            registerReceiver(screenReceiver, filter)
        }
        receiverRegistered = true
    }

    private fun tearDown() {
        if (strip == null) return
        removeWindows("service stopped")
        handler.removeCallbacksAndMessages(null)
        if (receiverRegistered) {
            unregisterReceiver(screenReceiver)
            receiverRegistered = false
        }
        strip = null
        page = null
        isConnected = false
        EventLog.i(this, "Service stopped")
    }

    companion object {
        private val RECHECK_DELAYS_MS = longArrayOf(0, 150, 400, 800, 1500, 3000)
        private const val WATCHDOG_INTERVAL_MS = 1000L

        @Volatile
        var isConnected = false
            private set
    }
}
