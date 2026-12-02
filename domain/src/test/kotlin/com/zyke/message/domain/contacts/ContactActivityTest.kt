package com.zyke.message.domain.contacts

import com.zyke.message.domain.calendar.AttendeeStatus
import com.zyke.message.domain.calendar.DeviceEvent
import com.zyke.message.domain.calendar.EventAttendee
import com.zyke.message.domain.model.SmsMessage
import java.time.ZoneOffset
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ContactActivityTest {
    private fun sms(id: Long, sender: String, body: String, date: Long, read: Boolean = true) = SmsMessage(id, sender, body, date, read)

    @Test fun theNewestMessagesFromAnySpellingOfTheNumberAreKept() {
        val messages = listOf(
            sms(1, "+91 98765 43210", "old", 10), sms(2, "9876543210", "newer", 20), sms(3, "BANKXX", "not them", 30),
            sms(4, "+919876543210", "newest", 40, read = false), sms(5, "+91 98765 43210", "oldest", 5)
        )
        val found = MessagePreviews.recent(messages, listOf("+91 98765 43210"), 3)
        assertEquals(listOf(4L, 2L, 1L), found.map { it.id })
        assertTrue(found.first().unread)
    }

    @Test fun noNumbersOrNoLimitFindNothing() {
        assertTrue(MessagePreviews.recent(listOf(sms(1, "123456", "x", 1)), emptyList()).isEmpty())
        assertTrue(MessagePreviews.recent(listOf(sms(1, "123456", "x", 1)), listOf("123456"), 0).isEmpty())
    }

    @Test fun aPreviewIsOneLineAndLongTextEndsInAnEllipsis() {
        assertEquals("a b c", MessagePreviews.oneLine("  a\n b \t c "))
        val cut = MessagePreviews.oneLine("x".repeat(300))
        assertEquals(120, cut.length)
        assertTrue(cut.endsWith("…"))
    }

    @Test fun theNullSourceEmitsNothing() = runBlocking {
        assertTrue(NoMessagePreviews.observeRecent(listOf("1"), 3).first().isEmpty())
    }

    private fun event(id: Long, title: String, start: Long, end: Long = start + 1, attendees: List<EventAttendee> = emptyList()) =
        DeviceEvent(id, 1, title, start, end, attendees = attendees)

    @Test fun upcomingEventsThatNameThePersonAreFoundSoonestFirst() {
        val asha = Contact(1, "k", "Asha Rao", emails = listOf(ContactEmail("asha@example.com")))
        val events = listOf(
            event(1, "Lunch with Asha Rao", 300), event(2, "Dentist", 100), event(3, "Old chat with asha rao", 10, 20),
            event(4, "Project sync", 200, attendees = listOf(EventAttendee(null, "ASHA@example.com", AttendeeStatus.ACCEPTED))),
            event(5, "Call asha rao", 150)
        )
        val found = ContactEvents.related(events, asha, nowMillis = 50, zone = ZoneOffset.UTC)
        assertEquals(listOf(5L, 4L, 1L), found.map { it.id })
    }

    @Test fun aShortOrBlankNameMatchesNothingByText() {
        val nobody = Contact(1, "k", "Al")
        assertTrue(ContactEvents.related(listOf(event(1, "Al fresco", 100)), nobody, 0, zone = ZoneOffset.UTC).isEmpty())
    }
}
