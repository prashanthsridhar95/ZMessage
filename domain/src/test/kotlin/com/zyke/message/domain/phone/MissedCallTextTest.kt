package com.zyke.message.domain.phone

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MissedCallTextTest {
    private fun missed(number: String, at: Long, name: String? = null) =
        CallLogEntry(id = at, number = number, name = name, type = CallType.MISSED, dateMillis = at, durationSeconds = 0, seen = false)

    private val saved = mapOf("+919876500001" to "Asha Rao")
    private val names: (String) -> String? = { saved[it] }

    @Test fun nothingMissedSaysNothing() {
        assertNull(MissedCallText.of(emptyList(), names))
    }

    @Test fun oneCallerIsNamedWithTheContactsNameAndCanBeCalledBack() {
        val copy = MissedCallText.of(listOf(missed("+919876500001", 2)), names)!!
        assertEquals(MissedCallCopy("Asha Rao", "Missed call", "+919876500001"), copy)
    }

    @Test fun twoCallsFromOneNumberWrittenTwoWaysAreOneCaller() {
        val copy = MissedCallText.of(listOf(missed("+919876500001", 3), missed("098765 00001", 2)), names)!!
        assertEquals("Asha Rao", copy.title)
        assertEquals("2 missed calls", copy.text)
    }

    @Test fun severalCallersAreCountedAndTheFirstFewNamed() {
        val calls = listOf(
            missed("+919876500001", 9), missed("+919876500002", 8, name = "Bilal"), missed("", 7),
            missed("+919876500004", 6), missed("+919876500005", 5)
        )
        val copy = MissedCallText.of(calls, names)!!
        assertEquals("5 missed calls", copy.title)
        assertEquals("Asha Rao, Bilal, ${MissedCallText.UNKNOWN} and 2 more", copy.text)
        assertNull("no single number to call back", copy.number)
    }

    @Test fun seeingHistoryClearsTheInstalledAlerts() {
        var cleared = 0
        AppMissedCallAlerts.install { cleared += 1 }
        AppMissedCallAlerts.clear()
        assertEquals(1, cleared)
        AppMissedCallAlerts.install { }
    }

    @Test fun aHiddenNumberIsAnUnknownCallerWithNoCallBack() {
        val copy = MissedCallText.of(listOf(missed("", 1)), names)!!
        assertEquals(MissedCallCopy(MissedCallText.UNKNOWN, "Missed call", null), copy)
    }
}
