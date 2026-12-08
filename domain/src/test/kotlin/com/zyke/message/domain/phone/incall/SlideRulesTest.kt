package com.zyke.message.domain.phone.incall

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SlideRulesTest {
    @Test fun progressIsAShareOfTheTrackAndNeverOutsideIt() {
        assertEquals(0.5f, SlideRules.progress(50f, 100f), 0.001f)
        assertEquals(0f, SlideRules.progress(-5f, 100f), 0f)
        assertEquals(1f, SlideRules.progress(500f, 100f), 0f)
        assertEquals(0f, SlideRules.progress(10f, 0f), 0f)
    }

    @Test fun answeringNeedsThreeQuartersOfTheTrack() {
        assertFalse(SlideRules.answers(0.74f))
        assertTrue(SlideRules.answers(0.75f))
        assertTrue(SlideRules.answers(1f))
    }

    @Test fun theZoneGoesUpAtEachQuarterAndAtTheAnswerPoint() {
        assertEquals(0, SlideRules.zone(0.1f))
        assertEquals(1, SlideRules.zone(0.25f))
        assertEquals(2, SlideRules.zone(0.5f))
        assertEquals(3, SlideRules.zone(0.75f))
    }

    @Test fun theTwoWaySlideAnswersRightAndDeclinesLeftOnlyNearTheEnds() {
        assertEquals(0.5f, SlideRules.twoWay(50f, 100f), 0.001f)
        assertEquals(-1f, SlideRules.twoWay(-500f, 100f), 0f)
        assertEquals(0f, SlideRules.twoWay(10f, 0f), 0f)
        assertEquals(SlideOutcome.ANSWER, SlideRules.outcome(0.8f))
        assertEquals(SlideOutcome.DECLINE, SlideRules.outcome(-0.8f))
        assertEquals(SlideOutcome.NONE, SlideRules.outcome(0.7f))
        assertEquals(SlideOutcome.NONE, SlideRules.outcome(-0.7f))
        assertEquals("a tick each way", 2, SlideRules.zone(kotlin.math.abs(SlideRules.twoWay(-55f, 100f))))
    }

    @Test fun theLabelFadesOutByTheMiddle() {
        assertEquals(1f, SlideRules.labelAlpha(0f), 0f)
        assertEquals(0f, SlideRules.labelAlpha(0.5f), 0f)
        assertEquals(0f, SlideRules.labelAlpha(0.9f), 0f)
    }

    @Test fun aPlacedCallWaitsSixSecondsForThePhone() {
        assertTrue(PendingDial.waiting(1_000L, 1_000L + PendingDial.WAIT_MS - 1))
        assertFalse(PendingDial.waiting(1_000L, 1_000L + PendingDial.WAIT_MS))
        assertFalse(PendingDial.waiting(0L, 1_000L))
        val stand = PendingDial.standIn(" 5550100 ", 1_000L)
        assertEquals(PendingDial.ID, stand.id)
        assertEquals("5550100", stand.number)
        assertEquals(CallState.Dialing, stand.state)
        assertEquals(CallDirection.OUTGOING, stand.direction)
    }
}
