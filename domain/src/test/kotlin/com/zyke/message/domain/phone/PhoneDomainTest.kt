package com.zyke.message.domain.phone

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class PhoneDomainTest {
    private fun entry(type: CallType, seconds: Long = 30, seen: Boolean = true) = CallLogEntry(1, "+919876543210", null, type, 1_000, seconds, seen)

    @Test fun missedRejectedAndBlockedAreUnanswered() {
        assertEquals(setOf(CallType.MISSED, CallType.REJECTED, CallType.BLOCKED), CallType.entries.filter { it.unanswered }.toSet())
    }

    @Test fun anUnseenMissedCallIsNewAndOnlyThat() {
        assertTrue(entry(CallType.MISSED, 0, seen = false).newMissed)
        assertFalse(entry(CallType.MISSED, 0, seen = true).newMissed)
        assertFalse(entry(CallType.INCOMING, 10, seen = false).newMissed)
    }

    @Test fun aCallConnectedWhenItWasNotUnansweredAndLasted() {
        assertTrue(entry(CallType.INCOMING).connected)
        assertTrue(entry(CallType.OUTGOING, 5).connected)
        assertFalse(entry(CallType.OUTGOING, 0).connected)
        assertFalse(entry(CallType.MISSED, 12).connected)
    }

    @Test fun anEntryRefusesANegativeDateOrDuration() {
        for (build in listOf({ CallLogEntry(1, "1", null, CallType.OTHER, -1, 0) }, { CallLogEntry(1, "1", null, CallType.OTHER, 0, -1) })) {
            try {
                build()
                fail("expected a refusal")
            } catch (expected: IllegalArgumentException) {
                assertTrue(expected.message!!.isNotEmpty())
            }
        }
    }

    @Test fun theNullLogIsEmptyAndChangesNothing() = runBlocking {
        assertTrue(NoCallLogRepository.observeRecents().first().isEmpty())
        assertTrue(NoCallLogRepository.observeHistory("+919876543210").first().isEmpty())
        assertFalse(NoCallLogRepository.clear())
        assertFalse(NoCallLogRepository.delete(listOf(1, 2)))
        NoCallLogRepository.markSeen()
        assertEquals(200, CallLogRepository.DEFAULT_LIMIT)
    }

    @Test fun theCapabilityFollowsThePermissionAndTheDialer() {
        assertEquals(CallCapability.DIRECT, CallPlacerRules.capability(canCallDirectly = true, hasDialer = false))
        assertEquals(CallCapability.DIAL_PAD, CallPlacerRules.capability(canCallDirectly = false, hasDialer = true))
        assertEquals(CallCapability.NONE, CallPlacerRules.capability(canCallDirectly = false, hasDialer = false))
    }

    @Test fun eachCapabilityHasItsResult() {
        assertEquals(PlaceCallResult.PLACED, CallPlacerRules.resultFor(CallCapability.DIRECT))
        assertEquals(PlaceCallResult.OPENED_DIAL_PAD, CallPlacerRules.resultFor(CallCapability.DIAL_PAD))
        assertEquals(PlaceCallResult.NOT_AVAILABLE, CallPlacerRules.resultFor(CallCapability.NONE))
    }

    @Test fun onlyARealNumberIsCalled() {
        assertEquals("+919876543210", CallPlacerRules.numberFor("+91 98765 43210"))
        assertNull(CallPlacerRules.numberFor("AX-HDFCBK"))
    }

    @Test fun theNullPlacerCannotCall() {
        assertEquals(CallCapability.NONE, NoCallPlacer.capability())
        assertEquals(PlaceCallResult.NOT_AVAILABLE, NoCallPlacer.place("+919876543210"))
    }
}
