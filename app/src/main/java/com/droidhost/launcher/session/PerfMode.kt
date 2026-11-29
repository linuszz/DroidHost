package com.droidhost.launcher.session

import android.app.Activity
import android.app.GameManager
import android.app.GameState
import android.content.Context
import android.os.Build
import android.provider.Settings
import android.util.Log
import android.view.Display

object PerfMode {
    private const val TAG = "PerfMode"

    /**
     * Applies the rate [RefreshRatePolicy] decided on.
     *
     * The window-level mode lock is only used when the user picked a fixed rate or
     * the content asked for one: locking a mode has no fallback, so auto mode has to
     * leave it alone and let the producer vote carry the rate instead.
     */
    fun apply(a: Activity, fpsLimit: Int = 0, refreshLimit: Int = 0, contentHz: Float = 0f): String {
        val parts = ArrayList<String>(2)

        parts += try {
            val display = if (Build.VERSION.SDK_INT >= 30) a.display else @Suppress("DEPRECATION") a.windowManager.defaultDisplay
            if (display == null || Build.VERSION.SDK_INT < 23) "display mode unchanged" else {
                val cur = display.mode
                val sameSize = display.supportedModes.filter {
                    it.physicalWidth == cur.physicalWidth && it.physicalHeight == cur.physicalHeight
                }
                val intent = RefreshRatePolicy.decide(
                    RefreshRatePolicy.Request(
                        modes = sameSize.map { RefreshRatePolicy.Mode(it.modeId, it.refreshRate) },
                        systemPeakHz = peakRefreshCap(a),
                        manualHz = SessionPrefs.refreshRateChoice(a),
                        mirrorCapHz = refreshLimit,
                        contentHz = contentHz,
                        touching = false,
                        idleHz = RefreshRatePolicy.IDLE_HZ,
                        fpsLimit = fpsLimit,
                    )
                )
                val locked = windowLock(sameSize, intent)
                if (locked != null) {
                    if (needsChange(display.supportedModes, a.window.attributes.preferredDisplayModeId, locked)) {
                        a.window.attributes = a.window.attributes.apply { preferredDisplayModeId = locked.modeId }
                        "display ${cur.refreshRate.toInt()} → ${locked.refreshRate.toInt()} Hz (mode ${locked.modeId})"
                    } else {
                        "display ${cur.refreshRate.toInt()} Hz · ${intent.reason}"
                    }
                } else {
                    // A stale lock would keep the panel pinned, so release it when the session
                    // no longer wants one.
                    if (a.window.attributes.preferredDisplayModeId != 0) {
                        a.window.attributes = a.window.attributes.apply { preferredDisplayModeId = 0 }
                    }
                    "display ${cur.refreshRate.toInt()} Hz · ${intent.reason}"
                }
            }
        } catch (t: Throwable) { Log.w(TAG, "display mode", t); "display mode failed" }

        parts += if (Build.VERSION.SDK_INT >= 31) {
            val gm = a.getSystemService(GameManager::class.java)
            if (gm == null) "no GameManager" else {
                val mode = when (gm.gameMode) {
                    GameManager.GAME_MODE_PERFORMANCE -> "performance"
                    GameManager.GAME_MODE_BATTERY -> "battery"
                    GameManager.GAME_MODE_STANDARD -> "standard"
                    else -> "unsupported"
                }
                if (Build.VERSION.SDK_INT >= 33) {
                    try { gm.setGameState(GameState(false, GameState.MODE_GAMEPLAY_INTERRUPTIBLE)) } catch (t: Throwable) { Log.w(TAG, "game state", t) }
                }
                "game mode $mode"
            }
        } else "game mode needs Android 12"

        return parts.joinToString(" · ")
    }

    fun peakRefreshCap(context: Context): Float {
        val peak = try {
            Settings.System.getFloat(context.contentResolver, "peak_refresh_rate")
        } catch (_: Throwable) { 0f }
        return if (peak >= 1f) peak else Float.POSITIVE_INFINITY
    }

    internal fun selectMode(modes: Array<Display.Mode>, current: Display.Mode, fpsLimit: Int, cap: Float): Display.Mode? {
        val sameSize = modes.filter {
            it.physicalWidth == current.physicalWidth && it.physicalHeight == current.physicalHeight
        }
        if (sameSize.isEmpty()) return null
        val picked = RefreshRatePolicy.selectRate(
            sameSize.map { RefreshRatePolicy.Mode(it.modeId, it.refreshRate) }, fpsLimit, cap
        )
        val pickedId = picked?.id ?: sameSize.minByOrNull { it.refreshRate }?.modeId
        return pickedId?.let { id -> sameSize.firstOrNull { it.modeId == id } }
    }

    /**
     * The mode a window should be locked to, or null when it should not lock one.
     *
     * A fixed choice locks in both directions: picking 60 has to pull the panel down as
     * well, otherwise the choice is silently ignored. Auto mode never locks — a locked
     * mode has no fallback, so the panel could never idle low again.
     */
    internal fun windowLock(modes: List<Display.Mode>, intent: RefreshRatePolicy.Intent): Display.Mode? =
        if (intent.lockModeId == 0) null else modes.firstOrNull { it.modeId == intent.lockModeId }

    internal fun needsChange(modes: Array<Display.Mode>, preferredId: Int, best: Display.Mode): Boolean {
        val preferred = modes.firstOrNull { preferredId != 0 && it.modeId == preferredId } ?: return true
        return Math.abs(preferred.refreshRate - best.refreshRate) > 0.5f
    }

    fun cadenceFits(hz: Float, fpsLimit: Int): Boolean =
        RefreshRatePolicy.cadenceFits(hz, fpsLimit)
}
