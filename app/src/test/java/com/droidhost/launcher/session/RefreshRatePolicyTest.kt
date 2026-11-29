package com.droidhost.launcher.session

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RefreshRatePolicyTest {
    private val modes = listOf(
        RefreshRatePolicy.Mode(1, 60f),
        RefreshRatePolicy.Mode(2, 90f),
        RefreshRatePolicy.Mode(3, 120f),
    )

    private fun request(
        manualHz: Int = 0,
        systemPeakHz: Float = 120f,
        mirrorCapHz: Int = 0,
        contentHz: Float = 0f,
        touching: Boolean = false,
        idleHz: Float = RefreshRatePolicy.IDLE_HZ,
        fpsLimit: Int = 0,
    ) = RefreshRatePolicy.Request(
        modes = modes,
        systemPeakHz = systemPeakHz,
        manualHz = manualHz,
        mirrorCapHz = mirrorCapHz,
        contentHz = contentHz,
        touching = touching,
        idleHz = idleHz,
        fpsLimit = fpsLimit,
    )

    @Test fun autoIdlesLowAndPeaksWhileTheUserWorks() {
        val idle = RefreshRatePolicy.decide(request(touching = false))
        val busy = RefreshRatePolicy.decide(request(touching = true))
        assertEquals(60f, idle.targetHz, 0.01f)
        assertEquals(120f, busy.targetHz, 0.01f)
        assertEquals(60f, idle.minHz, 0.01f)
        assertEquals(120f, busy.maxHz, 0.01f)
    }

    @Test fun autoNeverLocksAWindowMode() {
        val intent = RefreshRatePolicy.decide(request())
        assertEquals(0, intent.lockModeId)
        assertTrue(intent.dynamic)
    }

    @Test fun aFixedChoiceIsACeilingAndLocksTheMode() {
        val intent = RefreshRatePolicy.decide(request(manualHz = 60))
        assertEquals(60f, intent.targetHz, 0.01f)
        assertEquals(1, intent.lockModeId)
        assertFalse(intent.dynamic)
    }

    @Test fun theManualChoiceAndTheOtherCeilingsMeetInTheMiddle() {
        // System peak 120, manual 60, mirror ceiling 90: the lowest ceiling wins.
        val intent = RefreshRatePolicy.decide(request(manualHz = 60, systemPeakHz = 120f, mirrorCapHz = 90))
        assertEquals(60f, intent.targetHz, 0.01f)
    }

    @Test fun followThePeakFollowsTheSystemPeak() {
        val intent = RefreshRatePolicy.decide(
            request(manualHz = RefreshRatePolicy.FOLLOW_PEAK, systemPeakHz = 90f)
        )
        assertEquals(90f, intent.targetHz, 0.01f)
        assertEquals(2, intent.lockModeId)
    }

    @Test fun theSystemPeakCapsTheBusyRate() {
        val intent = RefreshRatePolicy.decide(request(systemPeakHz = 90f, touching = true))
        assertEquals(90f, intent.maxHz, 0.01f)
        assertEquals(90f, intent.targetHz, 0.01f)
    }

    @Test fun theMirrorCapCapsTheBusyRate() {
        val intent = RefreshRatePolicy.decide(request(mirrorCapHz = 60, touching = true))
        assertEquals(60f, intent.maxHz, 0.01f)
        assertEquals(60f, intent.targetHz, 0.01f)
    }

    @Test fun aMirrorLocksTheModeBecauseItIsAStaticConstraint() {
        val intent = RefreshRatePolicy.decide(request(mirrorCapHz = 60))
        assertEquals(60f, intent.targetHz, 0.01f)
        assertEquals(1, intent.lockModeId)
        assertFalse(intent.dynamic)
    }

    @Test fun theContentRateWinsOverTheManualChoice() {
        val intent = RefreshRatePolicy.decide(request(manualHz = 120, contentHz = 60f))
        assertEquals(60f, intent.targetHz, 0.01f)
        assertEquals(1, intent.lockModeId)
    }

    @Test fun anUnsupportedFixedRateFallsBackToTheNearestLowerRate() {
        val intent = RefreshRatePolicy.decide(request(manualHz = 100))
        assertEquals(90f, intent.targetHz, 0.01f)
        assertEquals(2, intent.lockModeId)
    }

    @Test fun thePanelRateHasToDivideEvenlyIntoTheContentRate() {
        // A 90 fps guest wants a 90 Hz panel: 120/90 judders against the guest's frames.
        val intent = RefreshRatePolicy.decide(request(fpsLimit = 90, touching = true))
        assertEquals(90f, intent.maxHz, 0.01f)
        assertEquals(90f, intent.targetHz, 0.01f)
    }

    @Test fun aThirtyFpsGuestStillGetsAPanelRateItDividesInto() {
        val intent = RefreshRatePolicy.decide(request(fpsLimit = 30, touching = true))
        assertEquals(120f, intent.maxHz, 0.01f)
    }

    @Test fun anIdleRateBelowThePanelFloorClampsToTheLowestMode() {
        val intent = RefreshRatePolicy.decide(request(idleHz = 24f))
        assertEquals(60f, intent.minHz, 0.01f)
    }

    @Test fun withoutPanelModesTheRateFallsBackToSixty() {
        val intent = RefreshRatePolicy.decide(
            RefreshRatePolicy.Request(
                modes = emptyList(),
                systemPeakHz = 120f,
                manualHz = 0,
                mirrorCapHz = 0,
                contentHz = 0f,
                touching = true,
                idleHz = RefreshRatePolicy.IDLE_HZ,
            )
        )
        assertEquals(60f, intent.targetHz, 0.01f)
        assertEquals(0, intent.lockModeId)
    }
}
