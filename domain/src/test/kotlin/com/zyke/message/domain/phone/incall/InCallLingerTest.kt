package com.zyke.message.domain.phone.incall

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InCallLingerTest {
    private fun call(id: String, state: CallState, ended: Long = 0L, direction: CallDirection = CallDirection.OUTGOING) =
        CallInfo(id, "5550100", state, direction, endedAt = ended)

    private fun snap(vararg calls: CallInfo) = InCallSnapshot(calls.toList())

    @Test fun aCallThatVanishedStaysAsEndedForTheLingerTime() {
        val shown = snap(call("a", CallState.Active))
        val merged = InCallLinger.merge(shown, InCallSnapshot(), now = 10_000L)
        val ghost = merged.primary!!
        assertEquals("a", ghost.id)
        assertEquals(CallState.Disconnected(DisconnectReason.OTHER), ghost.state)
        assertEquals(10_000L, ghost.endedAt)
        assertFalse(merged.hasLive)
    }

    @Test fun theGhostIsDroppedOnceTheLingerHasPassed() {
        val ghost = InCallLinger.merge(snap(call("a", CallState.Active)), InCallSnapshot(), now = 10_000L)
        val later = InCallLinger.merge(ghost, InCallSnapshot(), now = 10_000L + InCallRules.ENDED_LINGER_MS)
        assertTrue(later.calls.isEmpty())
        val sooner = InCallLinger.merge(ghost, InCallSnapshot(), now = 10_000L + InCallRules.ENDED_LINGER_MS - 1)
        assertEquals(1, sooner.calls.size)
    }

    @Test fun aRingingCallThatVanishedWasMissed() {
        val shown = snap(call("a", CallState.Ringing, direction = CallDirection.INCOMING))
        val ghost = InCallLinger.merge(shown, InCallSnapshot(), 1_000L).primary!!
        assertEquals(CallState.Disconnected(DisconnectReason.MISSED), ghost.state)
    }

    @Test fun anEndedCallThatVanishedKeepsItsOwnReasonAndTime() {
        val over = call("a", CallState.Disconnected(DisconnectReason.REMOTE), ended = 5_000L)
        val ghost = InCallLinger.merge(snap(over), InCallSnapshot(), 6_000L).primary!!
        assertEquals(CallState.Disconnected(DisconnectReason.REMOTE), ghost.state)
        assertEquals(5_000L, ghost.endedAt)
    }

    @Test fun callsThePhoneStillHasAreNeverTouched() {
        val live = snap(call("a", CallState.Active))
        assertEquals(live, InCallLinger.merge(live, live, 1_000L))
    }

    @Test fun aLiveCallStaysInFrontOfAGhost() {
        val shown = snap(call("a", CallState.Active), call("b", CallState.Holding))
        val live = snap(call("b", CallState.Holding))
        val merged = InCallLinger.merge(shown, live, 2_000L)
        assertEquals("b", merged.primary?.id)
        assertEquals(2, merged.calls.size)
    }

    @Test fun conferenceMembersLeaveWithoutAGhostOfTheirOwn() {
        val member = call("m", CallState.Active).copy(parentId = "c")
        val conference = call("c", CallState.Active).copy(isConference = true)
        val merged = InCallLinger.merge(snap(member, conference), InCallSnapshot(), 1_000L)
        assertEquals(listOf("c"), merged.calls.map { it.id })
    }
}
