package com.ta2pwd.secondlock

import android.content.Context
import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import android.util.Log
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Writes to logcat (tag "SecondLock") and keeps the last [MAX_ENTRIES] events on the device,
 * so you can see in MainActivity what happened while the device was locked.
 *
 * Never log tokens or page content here.
 */
object EventLog {
    private const val TAG = "SecondLock"
    private const val MAX_ENTRIES = 50
    private const val PREFS_NAME = "event_log"
    private const val KEY_ENTRIES = "entries"

    private val mainHandler = Handler(Looper.getMainLooper())
    private val timeFormat = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)
    private val entries = ArrayDeque<String>()
    private var prefs: SharedPreferences? = null

    /** Called on the main thread whenever the log changes. */
    @Volatile
    var listener: (() -> Unit)? = null

    fun i(context: Context, message: String) {
        Log.i(TAG, message)
        add(context, message)
    }

    fun e(context: Context, message: String, error: Throwable) {
        Log.e(TAG, message, error)
        add(context, "ERROR: $message (${error.javaClass.simpleName}: ${error.message})")
    }

    @Synchronized
    fun newestFirst(context: Context): List<String> {
        load(context)
        return entries.reversed()
    }

    fun clear(context: Context) {
        synchronized(this) {
            load(context).edit().remove(KEY_ENTRIES).apply()
            entries.clear()
        }
        notifyListener()
    }

    private fun add(context: Context, message: String) {
        synchronized(this) {
            val p = load(context)
            entries.addLast("${timeFormat.format(Date())}  ${message.replace('\n', ' ')}")
            while (entries.size > MAX_ENTRIES) entries.removeFirst()
            p.edit().putString(KEY_ENTRIES, entries.joinToString("\n")).apply()
        }
        notifyListener()
    }

    private fun load(context: Context): SharedPreferences {
        prefs?.let { return it }
        // Device-protected storage is readable even before the first unlock after a reboot.
        val p = context.applicationContext
            .createDeviceProtectedStorageContext()
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        p.getString(KEY_ENTRIES, null)?.split('\n')?.forEach { entries.addLast(it) }
        prefs = p
        return p
    }

    private fun notifyListener() {
        mainHandler.post { listener?.invoke() }
    }
}
