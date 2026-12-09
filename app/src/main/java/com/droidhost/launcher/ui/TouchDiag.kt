package com.droidhost.launcher.ui

import android.content.Context
import android.os.SystemClock
import android.util.Log
import com.droidhost.launcher.core.GlobalSettings

/**
 * Diagnostics for "no touch response after coming back from the background".
 *
 * Everything here is off by default, so a normal build changes nothing. Turn it on
 * without a rebuild:
 *
 *     adb shell settings put global droidhost_touch_diag 1
 *
 * The setting is read on every resume, so the next trip to the foreground already logs.
 * The second setting switches the candidate fix on, so one build can be A/B tested:
 *
 *     adb shell settings put global droidhost_resume_input_fix 1
 *
 * The tag is [TAG], so `adb logcat -s TouchDiag` shows everything written here.
 */
object TouchDiag {
    const val TAG = "TouchDiag"
    private const val DIAG_SETTING = "droidhost_touch_diag"
    private const val FIX_SETTING = "droidhost_resume_input_fix"

    @Volatile
    private var diagOn = false

    @Volatile
    private var fixOn = false

    /** Reads both switches; called whenever the front end comes back to the foreground. */
    fun refresh(context: Context) {
        val diag = read(context, DIAG_SETTING)
        val fix = read(context, FIX_SETTING)
        if (diag != diagOn || fix != fixOn) {
            diagOn = diag
            fixOn = fix
            if (diag) Log.i(TAG, "diagnostics enabled fix=$fixOn")
        }
    }

    /** The candidate fix: off unless it was switched on deliberately. */
    fun resumeFixOn(context: Context): Boolean {
        if (!diagOn) refresh(context)
        return fixOn
    }

    fun on(): Boolean = diagOn

    fun log(message: String) {
        if (!diagOn) return
        Log.i(TAG, message)
    }

    /** A lifecycle or focus marker, stamped with the uptime clock so events can be ordered. */
    fun mark(event: String, extra: String = "") {
        if (!diagOn) return
        val tail = if (extra.isEmpty()) "" else " $extra"
        Log.i(TAG, "$event uptime=${SystemClock.uptimeMillis()}$tail")
    }

    /**
     * Samples the window focus after the resume settles. A window that is resumed and visible
     * but holds no input focus has lost the touch stream to another window, which on some ROMs
     * is the notification shade.
     */
    fun probe(activity: androidx.activity.ComponentActivity, label: String, delaysMs: List<Long> = listOf(300L, 900L, 2000L)) {
        if (!diagOn) return
        for (delay in delaysMs) {
            activity.window.decorView.postDelayed({
                if (activity.isFinishing || activity.isDestroyed) return@postDelayed
                mark(
                    "focusProbe[$label]",
                    "after=${delay}ms hasFocus=${activity.hasWindowFocus()} " +
                        "shown=${activity.window.decorView.isShown} " +
                        "attached=${activity.window.decorView.isAttachedToWindow} " +
                        "resumed=${activity.lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)}",
                )
            }, delay)
        }
    }

    private fun read(context: Context, name: String): Boolean =
        runCatching { GlobalSettings.isOn(context, name) }.getOrDefault(false)
}
