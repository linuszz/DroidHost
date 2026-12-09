package com.droidhost.launcher.ui

import android.app.Activity
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.PorterDuff
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import android.view.MotionEvent
import android.view.Surface
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.ViewGroup
import android.widget.FrameLayout

/**
 * The SurfaceFlinger-level half of DroidHost's refresh rate handling.
 *
 * AOSP models refresh rate as a vote, not a choice: an app asks for a rate range and
 * `DisplayModeDirector` picks a base mode the panel may switch inside. This overlay is
 * that vote — a tiny transparent surface that keeps producing frames and asks the panel
 * for the rate the session wants. It is the only channel that can express a *dynamic*
 * rate, because a window-level `preferredDisplayModeId` locks a mode and has no fallback.
 *
 * It was written for one OEM: nubia's display policy drops window-level refresh votes
 * (AppRequestObserver `mIgnorePreferredRefreshRate=true` in dumpsys display), so a plain
 * Compose window stays downclocked at 60 Hz even with preferredDisplayModeId set. That
 * case still holds — [needed] reports it — but the overlay is no longer limited to it:
 * in auto mode every device uses it, so the panel can idle low and run high while the
 * user works.
 *
 * A vote only reaches the display while the layer actually keeps producing frames: a
 * layer that posted a single buffer is treated as static and its vote never lands. That
 * is why the overlay posts transparent frames itself, at the rate it is voting for.
 *
 * The global setting `droidhost_peak_vote_mode` overrides the behaviour without a
 * rebuild:
 *   off    - no frames, no vote
 *   auto   - vote the session's rate; follow the interaction (default)
 *   on     - vote only while the user touches the screen
 *   boot   - vote for the first few seconds after launch, then follow the interaction
 *   always - vote the session's rate all the time
 */
class PeakSurfaceVote(activity: Activity) : SurfaceView(activity), SurfaceHolder.Callback {
    private var busyHz = 0f
    private var idleHz = 0f
    private var dynamic = false
    private var ready = false
    private var touching = false
    private var booting = false
    private var lastTouchAt = 0L
    private val mode = readMode(activity)
    private val handler = Handler(Looper.getMainLooper())

    private val frameTick = object : Runnable {
        override fun run() {
            if (!ready) return
            val hz = currentHz()
            if (hz <= 0f) return
            val period = (1000.0 / hz).toLong().coerceAtLeast(4L)
            postFrame()
            handler.postDelayed(this, period)
        }
    }

    init {
        holder.setFormat(PixelFormat.TRANSLUCENT)
        setZOrderOnTop(true)
        holder.addCallback(this)
        val size = (64 * resources.displayMetrics.density).toInt().coerceAtLeast(16)
        activity.findViewById<ViewGroup>(android.R.id.content).addView(
            this, 0, FrameLayout.LayoutParams(size, size),
        )
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (com.droidhost.launcher.ui.TouchDiag.on() && event.actionMasked == MotionEvent.ACTION_DOWN) {
            com.droidhost.launcher.ui.TouchDiag.mark("voteSurfaceTouch", "x=" + event.x + " y=" + event.y)
        }
        setTouching(event.actionMasked == MotionEvent.ACTION_DOWN || event.actionMasked == MotionEvent.ACTION_MOVE)
        return false
    }

    /** The activity forwards touches here: a Compose page consumes them before our view sees them. */
    fun setTouching(active: Boolean) {
        if (touching == active) return
        touching = active
        lastTouchAt = SystemClock.uptimeMillis()
        syncFrames()
    }

    /**
     * Sets the rates the overlay asks for.
     *
     * @param busyHz  the rate to ask for while the user is interacting
     * @param idleHz  the rate to fall back to; 0 means "no idle rate, keep [busyHz]"
     * @param dynamic true when the rate should follow the interaction
     */
    fun setRates(busyHz: Float, idleHz: Float, dynamic: Boolean) {
        if (this.busyHz == busyHz && this.idleHz == idleHz && this.dynamic == dynamic) return
        this.busyHz = busyHz
        this.idleHz = idleHz
        this.dynamic = dynamic
        if (ready) vote()
        syncFrames()
    }

    /** Stops the vote: no frames, no request. */
    fun stop() {
        busyHz = 0f
        idleHz = 0f
        dynamic = false
        handler.removeCallbacks(frameTick)
    }

    /** The rate the overlay is asking for right now. */
    private fun currentHz(): Float = when {
        mode == "off" -> 0f
        mode == "on" -> if (touching || booting) busyHz else 0f
        touching || booting -> busyHz
        // The panel keeps the high rate for a moment after the last touch, so a short
        // interaction does not drop the rate mid-gesture.
        lastTouchAt > 0L && SystemClock.uptimeMillis() - lastTouchAt < IDLE_DELAY_MS -> busyHz
        dynamic -> idleHz
        else -> busyHz
    }

    private fun syncFrames() {
        val hz = currentHz()
        if (hz <= 0f) {
            handler.removeCallbacks(frameTick)
            return
        }
        if (!handler.hasCallbacks(frameTick)) handler.post(frameTick)
    }

    private fun postFrame() {
        if (!holder.surface.isValid) return
        runCatching {
            holder.surface.lockCanvas(null)?.let {
                it.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
                holder.surface.unlockCanvasAndPost(it)
            }
        }.onFailure { Log.w(TAG, "frame post", it) }
        vote()
    }

    private fun vote() {
        if (Build.VERSION.SDK_INT < 31) return
        val hz = currentHz()
        if (hz <= 0f) return
        runCatching {
            if (holder.surface.isValid) holder.surface.setFrameRate(
                hz, Surface.FRAME_RATE_COMPATIBILITY_DEFAULT, Surface.CHANGE_FRAME_RATE_ALWAYS)
        }.onFailure { Log.w(TAG, "surface vote $hz Hz", it) }
        Log.i(TAG, "surface vote ${hz}Hz mode=$mode dynamic=$dynamic touching=$touching")
    }

    override fun surfaceCreated(holder: SurfaceHolder) {
        com.droidhost.launcher.ui.TouchDiag.mark("voteSurfaceCreated")
        ready = true
        runCatching {
            holder.surface.lockCanvas(null)?.let {
                it.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
                holder.surface.unlockCanvasAndPost(it)
            }
        }
        vote()
        if (mode == "boot") {
            booting = true
            syncFrames()
            handler.postDelayed({ booting = false; syncFrames() }, 4000L)
        } else {
            syncFrames()
        }
    }

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
        com.droidhost.launcher.ui.TouchDiag.mark("voteSurfaceChanged", "format=$format size=${width}x$height")
        vote()
        syncFrames()
    }

    override fun surfaceDestroyed(holder: SurfaceHolder) {
        com.droidhost.launcher.ui.TouchDiag.mark("voteSurfaceDestroyed")
        ready = false
        handler.removeCallbacks(frameTick)
    }

    companion object {
        private const val TAG = "PeakRefresh"
        private const val MODE_SETTING = "droidhost_peak_vote_mode"

        /** How long the panel keeps the high rate after the last touch. */
        private const val IDLE_DELAY_MS = 3000L

        /** Only nubia/RedMagic is known to ignore app-side mode votes. */
        fun needed(): Boolean =
            Build.BRAND.lowercase().contains("nubia") || Build.MANUFACTURER.lowercase().contains("nubia")

        private fun readMode(activity: Activity): String = try {
            Settings.Global.getString(activity.contentResolver, MODE_SETTING) ?: "auto"
        } catch (_: Throwable) {
            "auto"
        }
    }
}
