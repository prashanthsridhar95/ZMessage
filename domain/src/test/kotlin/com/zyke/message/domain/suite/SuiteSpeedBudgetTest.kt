package com.zyke.message.domain.suite

import com.zyke.message.domain.calendar.DayIndex
import com.zyke.message.domain.calendar.DayRange
import com.zyke.message.domain.calendar.DeviceEvent
import com.zyke.message.domain.calendar.EventLayout
import com.zyke.message.domain.contacts.ContactPresentation
import com.zyke.message.domain.contacts.ContactSummary
import com.zyke.message.domain.phone.CallLogEntry
import com.zyke.message.domain.phone.CallType
import com.zyke.message.domain.phone.RecentCalls
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The work the three apps do before a screen can show a large account stays inside a budget (best of five runs after a warm-up, so a
 * busy CI machine does not fail it): 5,000 contacts sectioned, 20,000 calls grouped, 3,000 events placed on a month and a day.
 */
class SuiteSpeedBudgetTest {
    private fun bestOfFiveMs(block: () -> Unit): Long {
        repeat(WARM_UP) { block() }
        return (1..RUNS).minOf {
            val start = System.nanoTime()
            block()
            (System.nanoTime() - start) / NANOS_PER_MS
        }
    }

    @Test
    fun fiveThousandContactsAreSectionedInTime() {
        val people = (1..CONTACTS).map { ContactSummary(it.toLong(), "k$it", "${('A' + it % LETTERS)}person $it", starred = it % 50 == 0) }
        var sections = 0
        val ms = bestOfFiveMs { sections = ContactPresentation.sections(people).size }
        assertEquals(LETTERS, sections)
        assertTrue("sectioning $CONTACTS contacts took $ms ms", ms < BUDGET_MS)
    }

    @Test
    fun twentyThousandCallsAreGroupedInTime() {
        val now = NOW
        val calls = (1..CALLS).map {
            CallLogEntry(
                it.toLong(), "+9198${it % PEOPLE}".padEnd(NUMBER_WIDTH, '0'), null, if (it % 7 == 0) CallType.MISSED else CallType.INCOMING,
                now - it * CALL_GAP_MS, SECONDS
            )
        }
        var days = 0
        val ms = bestOfFiveMs { days = RecentCalls.group(calls, now, ZoneId.of("UTC")).size }
        assertTrue("grouped into days", days > 1)
        assertTrue("grouping $CALLS calls took $ms ms", ms < BUDGET_MS)
    }

    @Test
    fun threeThousandEventsAreIndexedAndPlacedInTime() {
        val zone = ZoneId.of("UTC")
        val first = LocalDate.of(2026, 12, 1)
        val events = (1..EVENTS).map {
            val start = first.plusDays((it % MONTH_DAYS).toLong()).atStartOfDay(zone).toInstant().toEpochMilli() + (it % HOURS_IN_DAY) * HOUR_MS
            DeviceEvent(it.toLong(), 1L, "Event $it", start, start + HOUR_MS)
        }
        var indexed = 0
        val indexMs = bestOfFiveMs { indexed = DayIndex.build(events, DayRange(first, first.plusDays(MONTH_DAYS.toLong())), zone).size }
        assertEquals(MONTH_DAYS, indexed)
        val busiest = events.filter { it.startMillis < first.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() + DAY_MS }
        val placeMs = bestOfFiveMs { EventLayout.place(busiest, first, zone) }
        assertTrue("indexing $EVENTS events took $indexMs ms", indexMs < BUDGET_MS)
        assertTrue("placing a day took $placeMs ms", placeMs < BUDGET_MS)
    }

    private companion object {
        const val BUDGET_MS = 100L
        const val WARM_UP = 3
        const val RUNS = 5
        const val NANOS_PER_MS = 1_000_000L
        const val CONTACTS = 5_000
        const val LETTERS = 26
        const val CALLS = 20_000
        const val PEOPLE = 400
        const val NUMBER_WIDTH = 13
        const val NOW = 1_800_000_000_000L
        const val CALL_GAP_MS = 45L * 60 * 1000
        const val SECONDS = 60L
        const val EVENTS = 3_000
        const val MONTH_DAYS = 42
        const val HOURS_IN_DAY = 24
        const val HOUR_MS = 3_600_000L
        const val DAY_MS = 24 * HOUR_MS
    }
}
