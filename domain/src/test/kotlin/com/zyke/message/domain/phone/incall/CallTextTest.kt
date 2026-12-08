package com.zyke.message.domain.phone.incall

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CallTextTest {
    private fun call(
        state: CallState,
        name: String? = null,
        number: String = "+15550100",
        connected: Long = 0L,
        ended: Long = 0L
    ) = CallInfo("1", number, state, CallDirection.INCOMING, displayName = name, connectedAt = connected, endedAt = ended)

    @Test fun theTitleIsTheNameThenTheNumberThenUnknown() {
        assertEquals("Asha", CallText.title(call(CallState.Ringing, name = " Asha ")))
        assertEquals("+15550100", CallText.title(call(CallState.Ringing)))
        assertEquals("Unknown", CallText.title(call(CallState.Ringing, number = " ")))
        assertEquals("Conference call", CallText.title(call(CallState.Active, number = "").copy(isConference = true)))
    }

    @Test fun aConferenceIsNamedAsOneAndCountsItsPeople() {
        val conference = call(CallState.Active, name = "+15550100").copy(isConference = true, childIds = listOf("a", "b", "c"))
        assertEquals("Conference call", CallText.title(conference))
        assertEquals("3 people", CallText.subtitle(conference))
        assertNull(CallText.subtitle(conference.copy(childIds = emptyList())))
    }

    @Test fun whenTheOtherPersonHoldsTheCallTheLineSaysSoInsteadOfTheTimer() {
        val talking = call(CallState.Active, name = "Asha", connected = 1_000L)
        assertEquals("00:09", CallLine.status(talking, 10_000L))
        val held = talking.copy(remotelyHeld = true)
        assertEquals("They put you on hold", CallLine.status(held, 10_000L))
        assertTrue("They put you on hold" in CallText.spoken(held, 10_000L))
    }

    @Test fun theSubtitleIsTheNumberOnlyWhenTheNameIsNotTheNumber() {
        assertEquals("+15550100", CallText.subtitle(call(CallState.Ringing, name = "Asha")))
        assertNull(CallText.subtitle(call(CallState.Ringing)))
        assertNull(CallText.subtitle(call(CallState.Ringing, name = "+15550100")))
        assertNull(CallText.subtitle(call(CallState.Ringing, name = "Asha", number = "")))
    }

    @Test fun anEmergencyNumberGetsThePlainLabelAndNothingElseChanges() {
        val emergency = call(CallState.Dialing, number = "112")
        assertEquals("Emergency call", CallText.label(emergency))
        assertEquals("112", CallText.title(emergency))
        assertNull(CallText.label(call(CallState.Dialing)))
    }

    @Test fun statusLinesFollowTheState() {
        val now = 100_000L
        assertEquals("Incoming call", CallText.status(call(CallState.Ringing), now))
        assertEquals("Calling", CallText.status(call(CallState.Dialing), now))
        assertEquals("On hold", CallText.status(call(CallState.Holding), now))
        assertEquals("Ending call", CallText.status(call(CallState.Disconnecting), now))
        assertEquals("01:05", CallText.status(call(CallState.Active, connected = now - 65_000L), now))
    }

    @Test fun anEndedCallSaysHowLongItLastedWhenItWasAnswered() {
        val answered = call(CallState.Disconnected(DisconnectReason.REMOTE), connected = 1_000L, ended = 1_000L + 192_000L)
        assertEquals("Call ended 03:12", CallText.status(answered, 0L))
        val missed = call(CallState.Disconnected(DisconnectReason.MISSED))
        assertEquals("Missed call", CallText.status(missed, 0L))
    }

    @Test fun everyReasonHasItsOwnWords() {
        assertEquals("Call ended", CallText.reasonText(DisconnectReason.LOCAL))
        assertEquals("Call ended", CallText.reasonText(DisconnectReason.REMOTE))
        assertEquals("Call ended", CallText.reasonText(DisconnectReason.OTHER))
        assertEquals("Missed call", CallText.reasonText(DisconnectReason.MISSED))
        assertEquals("Call declined", CallText.reasonText(DisconnectReason.REJECTED))
        assertEquals("Line busy", CallText.reasonText(DisconnectReason.BUSY))
        assertEquals("Call canceled", CallText.reasonText(DisconnectReason.CANCELED))
        assertEquals("Call not allowed", CallText.reasonText(DisconnectReason.RESTRICTED))
        assertEquals("Call failed", CallText.reasonText(DisconnectReason.ERROR))
    }

    @Test fun theSpokenSentenceNamesWhoAndWhat() {
        val now = 70_000L
        assertEquals("Incoming call from Asha", CallText.spoken(call(CallState.Ringing, name = "Asha"), now))
        assertEquals("Calling Asha", CallText.spoken(call(CallState.Dialing, name = "Asha"), now))
        assertEquals("Call with Asha, 1 minute 5 seconds", CallText.spoken(call(CallState.Active, name = "Asha", connected = 5_000L), now))
        assertEquals("On hold, Asha", CallText.spoken(call(CallState.Holding, name = "Asha"), now))
        assertTrue(CallText.spoken(call(CallState.Dialing, number = "911"), now).startsWith("Emergency call. "))
    }

    @Test fun theTimerShowsMinutesAndFromAnHourHours() {
        assertEquals("00:00", CallTimer.format(0))
        assertEquals("00:09", CallTimer.format(9))
        assertEquals("03:12", CallTimer.format(192))
        assertEquals("59:59", CallTimer.format(3_599))
        assertEquals("1:00:00", CallTimer.format(3_600))
        assertEquals("1:03:12", CallTimer.format(3_792))
        assertEquals("00:00", CallTimer.format(-5))
    }

    @Test fun elapsedTimeIsZeroBeforeTheAnswerAndNeverNegative() {
        assertEquals(0L, CallTimer.elapsedSeconds(call(CallState.Dialing), 50_000L))
        assertEquals(40L, CallTimer.elapsedSeconds(call(CallState.Active, connected = 10_000L), 50_000L))
        assertEquals(0L, CallTimer.elapsedSeconds(call(CallState.Active, connected = 60_000L), 50_000L))
    }

    @Test fun theSpokenTimerUsesWordsNotAClock() {
        assertEquals("0 seconds", CallTimer.spoken(0))
        assertEquals("1 second", CallTimer.spoken(1))
        assertEquals("3 minutes 12 seconds", CallTimer.spoken(192))
        assertEquals("1 hour 1 minute 1 second", CallTimer.spoken(3_661))
        assertEquals("2 minutes", CallTimer.spoken(120))
        assertFalse(CallTimer.spoken(5).contains(":"))
    }
}
