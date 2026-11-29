package com.droidhost.launcher.session

import android.view.Display
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDisplayManager

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31, 34], manifest = Config.NONE)
class PerfModeTest {
    private fun mode(id: Int, hz: Float, width: Int = 1080): Display.Mode =
        ShadowDisplayManager.ModeBuilder.modeBuilder(id)
            .setWidth(width).setHeight(2520).setRefreshRate(hz).build()

    @Test fun sixtyHzMirrorChoosesSixtyEvenThoughOneTwentyHasMatchingCadence() {
        val low = mode(1, 60f)
        val high = mode(2, 120f)
        assertEquals(low, PerfMode.selectMode(arrayOf(low, high), high, 60, 60f))
        assertEquals(high, PerfMode.selectMode(arrayOf(low, high), low, 0, Float.POSITIVE_INFINITY))
    }

    @Test fun aLowerGameLimitDoesNotOverrideTheGlassesRefreshCeiling() {
        val modes = arrayOf(mode(1, 60f), mode(2, 90f), mode(3, 120f))
        assertEquals(modes[0], PerfMode.selectMode(modes, modes[2], 30, 60f))
        assertEquals(modes[1], PerfMode.selectMode(modes, modes[2], 45, 90f))
    }

    @Test fun selectionPreservesResolutionAndUsesTheLowestModeIfTheCapIsUnsupported() {
        val low = mode(1, 90f)
        val high = mode(2, 120f)
        val otherResolution = mode(3, 60f, 720)
        assertEquals(low, PerfMode.selectMode(arrayOf(low, high, otherResolution), high, 60, 60f))
    }

    @Test fun anotherModeWithTheRequestedRefreshRateKeepsTheRequestInsteadOfSwitchingBackAndForth() {
        val sixty = mode(2, 60f)
        val requested = mode(1, 120f)
        val reported = mode(255, 120f, 1440)
        val modes = arrayOf(sixty, requested, reported)
        assertEquals(reported, PerfMode.selectMode(modes, reported, 0, Float.POSITIVE_INFINITY))
        assertFalse(PerfMode.needsChange(modes, requested.modeId, reported))
        assertFalse(PerfMode.needsChange(modes, reported.modeId, requested))
    }

    @Test fun aDifferentRefreshRateNoRequestOrAMissingModeStillChangesTheMode() {
        val sixty = mode(2, 60f)
        val oneTwenty = mode(1, 120f)
        val modes = arrayOf(sixty, oneTwenty)
        assertTrue(PerfMode.needsChange(modes, sixty.modeId, oneTwenty))
        assertTrue(PerfMode.needsChange(modes, oneTwenty.modeId, sixty))
        assertTrue(PerfMode.needsChange(modes, 0, oneTwenty))
        assertTrue(PerfMode.needsChange(modes, 99, oneTwenty))
    }

    @Test fun aFixedChoiceLocksTheModeEvenWhenItIsLowerThanTheCurrentRate() {
        val sixty = mode(2, 60f)
        val oneTwenty = mode(1, 120f)
        val modes = listOf(sixty, oneTwenty)
        fun intent(manualHz: Int) = RefreshRatePolicy.decide(
            RefreshRatePolicy.Request(
                modes = modes.map { RefreshRatePolicy.Mode(it.modeId, it.refreshRate) },
                systemPeakHz = 120f,
                manualHz = manualHz,
                mirrorCapHz = 0,
                contentHz = 0f,
                touching = false,
                idleHz = RefreshRatePolicy.IDLE_HZ,
            )
        )
        // A choice that only ever raised the rate would be silently ignored on a panel
        // that already runs at 120, so the lock has to pull it down as well.
        assertEquals(sixty.modeId, PerfMode.windowLock(modes, intent(60))?.modeId)
        assertNull(PerfMode.windowLock(modes, intent(0)))
    }
}
