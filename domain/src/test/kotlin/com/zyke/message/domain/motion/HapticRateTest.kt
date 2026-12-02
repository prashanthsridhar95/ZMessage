package com.zyke.message.domain.motion

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HapticRateTest {
    @Test
    fun theFirstTickPlaysAndATooQuickSecondDoesNot() {
        val rate = HapticRate(minGapMs = 50)
        assertTrue(rate.allow(1_000))
        assertFalse(rate.allow(1_020))
        assertFalse(rate.allow(1_049))
        assertTrue(rate.allow(1_050))
    }

    @Test
    fun aSkippedTickDoesNotExtendTheGap() {
        val rate = HapticRate(minGapMs = 50)
        assertTrue(rate.allow(0))
        assertFalse(rate.allow(40))
        assertTrue(rate.allow(50))
    }

    @Test
    fun aClockThatWentBackwardStillAllowsTheTick() {
        val rate = HapticRate(minGapMs = 50)
        assertTrue(rate.allow(5_000))
        assertTrue(rate.allow(100))
    }
}
