package com.zyke.message.domain.phone

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneHomeTest {
    private val now = 10_000_000_000L
    private val hour = 3_600_000L

    private fun call(id: Long, number: String, type: CallType, ago: Long, name: String? = null) =
        CallLogEntry(id, number, name, type, now - ago, 0, seen = false)

    @Test fun eachFilterKeepsItsOwnKindOfCall() {
        val log = listOf(call(1, "111", CallType.MISSED, 1), call(2, "222", CallType.OUTGOING, 2), call(3, "333", CallType.INCOMING, 3))
        assertEquals(3, CallFilter.ALL.apply(log).size)
        assertEquals(listOf(1L), CallFilter.MISSED.apply(log).map { it.id })
        assertEquals(listOf(2L), CallFilter.OUTGOING.apply(log).map { it.id })
        assertEquals(listOf(3L), CallFilter.INCOMING.apply(log).map { it.id })
        assertTrue(CallFilter.ALL.admits(CallType.VOICEMAIL))
    }

    @Test fun aMissedCallIsPendingUntilALaterCallSettlesIt() {
        val log = listOf(
            call(1, "+919876543210", CallType.MISSED, hour, "Asha"),
            call(2, "+919876543210", CallType.MISSED, 2 * hour),
            call(3, "9988776655", CallType.MISSED, 3 * hour),
            call(4, "9988776655", CallType.OUTGOING, hour / 2)
        )
        val pending = CallBacks.pending(log, DismissedCallBacks(), now)
        assertEquals(1, pending.size)
        assertEquals("Asha", pending.single().name)
        assertEquals(2, pending.single().missed)
        assertEquals(1L, pending.single().newestId)
    }

    @Test fun aDismissedOldOrPrivateMissIsNotPending() {
        val log = listOf(
            call(1, "111222333", CallType.MISSED, hour),
            call(2, "444555666", CallType.MISSED, 5 * 24 * hour),
            call(3, "", CallType.MISSED, hour)
        )
        assertEquals(listOf(1L), CallBacks.pending(log, DismissedCallBacks(), now).map { it.newestId })
        assertTrue(CallBacks.pending(log, DismissedCallBacks().dismiss("111222333", now - hour, now), now).isEmpty())
        assertEquals(2, CallBacks.pending(log + call(9, "777888999", CallType.MISSED, hour), DismissedCallBacks(), now, limit = 2).size)
    }

    @Test fun theTypedDigitsMarkTheNameTheySpell() {
        assertEquals(0..3, PhoneT9.matchRange("Asha Rao", "2742"))
        assertEquals(5..6, PhoneT9.matchRange("Asha Rao", "72"))
        assertNull(PhoneT9.matchRange("Asha Rao", "99"))
        assertEquals(0..7, PhoneT9.matchRange("Asha Rao", "2742726"))
    }
}
