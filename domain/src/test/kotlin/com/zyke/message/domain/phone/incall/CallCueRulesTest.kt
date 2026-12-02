package com.zyke.message.domain.phone.incall

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CallCueRulesTest {
    private fun call(state: CallState, direction: CallDirection = CallDirection.OUTGOING, connected: Long = 0L) =
        CallInfo("a", "5550100", state, direction, startedAt = 1L, connectedAt = connected, endedAt = if (state is CallState.Disconnected) 9_000L else 0L)

    private fun snap(c: CallInfo) = InCallSnapshot(listOf(c))

    @Test fun anOutgoingCallThatIsPickedUpBuzzesTwice() {
        assertEquals(CallCue.CONNECTED, CallCueRules.cue(snap(call(CallState.Dialing)), snap(call(CallState.Active, connected = 5L))))
    }

    @Test fun answeringAnIncomingCallYourselfIsSilent() {
        val ringing = call(CallState.Ringing, CallDirection.INCOMING)
        assertNull(CallCueRules.cue(snap(ringing), snap(call(CallState.Active, CallDirection.INCOMING, connected = 5L))))
    }

    @Test fun anAnsweredCallThatEndsGivesTheEndPulse() {
        val over = call(CallState.Disconnected(DisconnectReason.REMOTE), connected = 5L)
        assertEquals(CallCue.ENDED, CallCueRules.cue(snap(call(CallState.Active, connected = 5L)), snap(over)))
    }

    @Test fun busyAndFailedCallsGiveTheOtherPulse() {
        listOf(DisconnectReason.BUSY, DisconnectReason.ERROR, DisconnectReason.RESTRICTED).forEach {
            assertEquals(CallCue.FAILED, CallCueRules.cue(snap(call(CallState.Dialing)), snap(call(CallState.Disconnected(it)))))
        }
    }

    @Test fun aMissedOrCancelledCallAndAnUnchangedCallAreSilent() {
        assertNull(CallCueRules.cue(snap(call(CallState.Ringing, CallDirection.INCOMING)), snap(call(CallState.Disconnected(DisconnectReason.MISSED)))))
        assertNull(CallCueRules.cue(snap(call(CallState.Dialing)), snap(call(CallState.Disconnected(DisconnectReason.LOCAL)))))
        assertNull(CallCueRules.cue(snap(call(CallState.Active, connected = 5L)), snap(call(CallState.Active, connected = 5L))))
        assertNull(CallCueRules.cue(InCallSnapshot(), snap(call(CallState.Dialing))))
    }

    @Test fun everyCueHasABeatThatStartsWithAPause() {
        CallCue.entries.forEach {
            val beats = CallCuePattern.of(it)
            assertEquals(0L, beats[0])
            assertTrue(beats.size % 2 == 0 && beats.all { b -> b >= 0 })
        }
        assertArrayEquals(longArrayOf(0L, 35L, 70L, 35L), CallCuePattern.of(CallCue.CONNECTED))
    }
}
