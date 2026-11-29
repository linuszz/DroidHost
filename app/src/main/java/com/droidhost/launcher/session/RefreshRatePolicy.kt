package com.droidhost.launcher.session

/**
 * The one place that decides "what refresh rate does this session want".
 *
 * AOSP models refresh rate as a vote, not a choice: an app asks for a range and
 * `DisplayModeDirector` picks a base mode the panel may switch inside. DroidHost
 * used to pick exact points in three unrelated places — `PerfMode`'s window mode,
 * `PeakSurfaceVote`'s producer vote, `CompositorHost`'s pacing — each doing its own
 * cap arithmetic, so one session could ask for three different rates at once.
 *
 * This object holds that arithmetic; the three executors only apply the result.
 * It stays pure (no `Display`, no side effects) so it can be unit-tested off-device
 * and so "what did we ask for" is answerable from a single log line.
 */
object RefreshRatePolicy {
    /** The rate the panel falls back to while nothing is happening. */
    const val IDLE_HZ = 60f

    /** Manual choice that follows the system peak instead of a fixed number. */
    const val FOLLOW_PEAK = -1

    /** A panel mode at the current resolution. */
    data class Mode(val id: Int, val hz: Float)

    /** What the caller knows when it asks. */
    data class Request(
        /** Panel modes at the current resolution. */
        val modes: List<Mode>,
        /** `Settings.System` peak_refresh_rate; <= 0 means unknown. */
        val systemPeakHz: Float,
        /** 0 = auto, > 0 = a fixed rate, [FOLLOW_PEAK] = follow the system peak. */
        val manualHz: Int,
        /** Ceiling imposed by the glasses mirror; 0 = none. */
        val mirrorCapHz: Int,
        /** Rate the content itself needs; <= 0 = none. */
        val contentHz: Float,
        /** True while the user is interacting. */
        val touching: Boolean,
        /** Rate to hold while idle in auto mode. */
        val idleHz: Float,
        /** Content frame rate the panel has to divide evenly; <= 0 means no constraint. */
        val fpsLimit: Int = 0,
    )

    /** The answer: what to ask for, and how to ask for it. */
    data class Intent(
        /** The point value to vote and to pace the guest at. */
        val targetHz: Float,
        /** Lower bound of the allowed range, AOSP-vote style. */
        val minHz: Float,
        /** Upper bound of the allowed range. */
        val maxHz: Float,
        /** > 0: set `preferredDisplayModeId` to this mode. 0: never lock a mode. */
        val lockModeId: Int,
        /** True when the rate should follow the interaction instead of staying put. */
        val dynamic: Boolean,
        /** One-line explanation, for the log line. */
        val reason: String,
    )

    fun decide(req: Request): Intent {
        val modes = req.modes.sortedBy { it.hz }
        if (modes.isEmpty()) {
            val fallback = req.idleHz.takeIf { it > 0f } ?: 60f
            return Intent(fallback, fallback, fallback, 0, false, "no panel modes")
        }
        val panelMax = modes.last().hz
        val systemCap = req.systemPeakHz.takeIf { it > 0f } ?: Float.POSITIVE_INFINITY
        val mirrorCap = req.mirrorCapHz.takeIf { it > 0 }?.toFloat() ?: Float.POSITIVE_INFINITY
        val userCap = when {
            req.manualHz == FOLLOW_PEAK -> Float.POSITIVE_INFINITY
            req.manualHz > 0 -> req.manualHz.toFloat()
            else -> Float.POSITIVE_INFINITY
        }
        val contentCap = req.contentHz.takeIf { it > 0f } ?: Float.POSITIVE_INFINITY
        // Every cap is a ceiling: the user's choice, the content's demand, the mirror's rate
        // and the system peak all narrow the same budget.
        val ceiling = minOf(panelMax, systemCap, mirrorCap, userCap, contentCap)
        val floor = modes.first().hz

        // A fixed rate — the user's choice, the content's demand or the mirror's ceiling — is a
        // hard target, so it locks a mode. Only the automatic case stays dynamic.
        val fixed = when {
            req.manualHz != 0 -> "user"
            req.contentHz > 0f -> "content"
            req.mirrorCapHz > 0 -> "mirror"
            else -> null
        }
        if (fixed != null) {
            val mode = pick(modes, ceiling, req.fpsLimit)
            return Intent(mode.hz, mode.hz, mode.hz, mode.id, false, "$fixed ${mode.hz.toInt()}Hz")
        }

        // Auto: idle low, busy high. Never lock a mode — locking has no fallback.
        val busy = pick(modes, ceiling, req.fpsLimit)
        val idleTarget = req.idleHz.takeIf { it > 0f }?.coerceAtMost(busy.hz) ?: floor
        val idle = pick(modes, idleTarget, req.fpsLimit)
        val target = if (req.touching) busy else idle
        return Intent(
            targetHz = target.hz,
            minHz = idle.hz,
            maxHz = busy.hz,
            lockModeId = 0,
            dynamic = true,
            reason = "auto ${if (req.touching) "busy" else "idle"} ${target.hz.toInt()}Hz" +
                " (${idle.hz.toInt()}-${busy.hz.toInt()}Hz)",
        )
    }

    /**
     * Highest rate at or below [cap] that [fpsLimit] divides evenly into.
     *
     * A content rate has to divide evenly into the panel rate, otherwise the guest's frames
     * judder against the panel: a 90 fps guest wants 90 Hz, not 120 Hz.
     */
    fun selectRate(modes: List<Mode>, fpsLimit: Int, cap: Float): Mode? {
        val allowed = modes.filter { it.hz <= cap + 0.5f }
        return allowed.filter { cadenceFits(it.hz, fpsLimit) }.maxByOrNull { it.hz }
            ?: allowed.maxByOrNull { it.hz }
    }

    private fun pick(modes: List<Mode>, target: Float, fpsLimit: Int): Mode =
        selectRate(modes, fpsLimit, target) ?: modes.first()

    fun cadenceFits(hz: Float, fpsLimit: Int): Boolean {
        if (fpsLimit <= 0) return true
        val ratio = hz / fpsLimit
        return ratio >= 0.98f && kotlin.math.abs(ratio - kotlin.math.round(ratio)) < 0.02f
    }
}
