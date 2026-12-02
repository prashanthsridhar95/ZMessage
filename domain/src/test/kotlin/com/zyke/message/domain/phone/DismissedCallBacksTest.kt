package com.zyke.message.domain.phone

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DismissedCallBacksTest {
    private val now = 10_000_000_000L
    private val hour = 3_600_000L
    private val day = 24 * hour

    private fun miss(id: Long, number: String, ago: Long) = CallLogEntry(id, number, null, CallType.MISSED, now - ago, 0, seen = false)

    private fun call(id: Long, number: String, type: CallType, ago: Long) = CallLogEntry(id, number, null, type, now - ago, 0, seen = true)

    @Test fun aDismissedNumberStaysAwayAcrossRestarts() {
        val log = listOf(miss(1, "9876543210", hour))
        assertEquals(1, CallBacks.pending(log, DismissedCallBacks(), now).size)
        val dismissed = DismissedCallBacks().dismiss("9876543210", now - hour, now)
        assertTrue(CallBacks.pending(log, dismissed, now).isEmpty())
        // What a restart reads back is the same value: the rule is a pure function of it.
        assertTrue(CallBacks.pending(log, DismissedCallBacks(dismissed.newest), now + hour).isEmpty())
    }

    @Test fun aNewerMissComesBackAnOlderOneStaysHidden() {
        val dismissed = DismissedCallBacks().dismiss("9876543210", now - 2 * hour, now)
        assertTrue(CallBacks.pending(listOf(miss(1, "9876543210", 3 * hour)), dismissed, now).isEmpty())
        assertTrue(CallBacks.pending(listOf(miss(1, "9876543210", 2 * hour)), dismissed, now).isEmpty())
        assertEquals(1, CallBacks.pending(listOf(miss(2, "9876543210", hour), miss(1, "9876543210", 2 * hour)), dismissed, now).size)
    }

    @Test fun ringingBackHidesTheCardWhetherOrNotItWasDismissed() {
        val log = listOf(call(2, "9876543210", CallType.OUTGOING, hour), miss(1, "9876543210", 2 * hour))
        assertTrue(CallBacks.pending(log, DismissedCallBacks(), now).isEmpty())
        // And a miss after that rung-back call is a fresh card.
        assertEquals(1, CallBacks.pending(listOf(miss(3, "9876543210", hour / 2)) + log, DismissedCallBacks(), now).size)
    }

    @Test fun everySpellingOfANumberIsOneKey() {
        val dismissed = DismissedCallBacks().dismiss("+91 98765 43210", now - hour, now)
        listOf("9876543210", "+919876543210", "098765-43210").forEach { spelling ->
            assertTrue(spelling, dismissed.hides(spelling, now - hour))
        }
        assertEquals(1, dismissed.newest.size)
        assertFalse(dismissed.hides("9876543211", now - hour))
    }

    @Test fun aNumberThatIsNoNumberIsNeverStored() {
        assertEquals(DismissedCallBacks(), DismissedCallBacks().dismiss("", now, now))
        assertEquals(DismissedCallBacks(), DismissedCallBacks().dismiss("abc", now, now))
        assertFalse(DismissedCallBacks().hides("", now))
        assertNull(DismissedCallBacks().timeFor(""))
    }

    @Test fun dismissingKeepsTheNewestTimeAndUndoRestoresTheOldOne() {
        val first = DismissedCallBacks().dismiss("9876543210", now - 3 * hour, now)
        val second = first.dismiss("9876543210", now - hour, now)
        assertEquals(now - hour, second.timeFor("9876543210"))
        assertEquals(now - 3 * hour, second.restore("9876543210", first.timeFor("9876543210")).timeFor("9876543210"))
        assertTrue(first.restore("9876543210", null).newest.isEmpty())
        assertEquals(first.timeFor("9876543210"), first.dismiss("9876543210", now - 5 * hour, now).timeFor("9876543210"))
    }

    @Test fun entriesOlderThanSixtyDaysAreForgotten() {
        val old = DismissedCallBacks(mapOf("1111111111" to now - 61 * day, "2222222222" to now - 59 * day))
        val pruned = old.pruned(now)
        assertEquals(setOf("2222222222"), pruned.newest.keys)
        assertEquals(setOf("2222222222", "3333333333"), old.dismiss("3333333333", now - hour, now).newest.keys)
        assertTrue(pruned === pruned.pruned(now))
    }

    @Test fun theStoreStaysSmall() {
        val many = DismissedCallBacks((1..500).associate { "%010d".format(it) to now - it * hour })
        val capped = many.pruned(now)
        assertEquals(DismissedCallBacks.MAX_ENTRIES, capped.newest.size)
        assertTrue("0000000001" in capped.newest)
        assertFalse("0000000500" in capped.newest)
    }

    @Test fun thePortsHoldAndForget() {
        val memory = InMemoryCallBackDismissals()
        memory.update { it.dismiss("9876543210", now, now) }
        assertEquals(now, memory.dismissed.value.timeFor("9876543210"))
        NoCallBackDismissals.update { it.dismiss("9876543210", now, now) }
        assertTrue(NoCallBackDismissals.dismissed.value.newest.isEmpty())
    }
}
