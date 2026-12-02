package com.zyke.message.domain.phone.incall

import com.zyke.message.domain.contacts.Contact
import com.zyke.message.domain.contacts.ContactAddress
import com.zyke.message.domain.contacts.ContactPhone
import com.zyke.message.domain.contacts.PhoneKind
import com.zyke.message.domain.model.SmsMessage
import com.zyke.message.domain.phone.CallLogEntry
import com.zyke.message.domain.phone.CallType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CallContextTest {
    private val day = 86_400_000L

    private fun entry(date: Long, type: CallType = CallType.INCOMING, seconds: Long = 30L) =
        CallLogEntry(date, "9876543210", null, type, date, seconds)

    @Test fun agoReadsLikeAPerson() {
        assertEquals("just now", CallContextRules.ago(5_000L))
        assertEquals("5 minutes ago", CallContextRules.ago(5 * 60_000L))
        assertEquals("1 hour ago", CallContextRules.ago(3_600_000L))
        assertEquals("yesterday", CallContextRules.ago(day + 1))
        assertEquals("3 days ago", CallContextRules.ago(3 * day))
        assertEquals("2 weeks ago", CallContextRules.ago(14 * day))
        assertEquals("4 months ago", CallContextRules.ago(125 * day))
        assertEquals("2 years ago", CallContextRules.ago(800 * day))
    }

    @Test fun lastSpokeSkipsMissedCallsAndTheCallInProgress() {
        val now = 100 * day
        val history = listOf(entry(now - 2 * day), entry(now - day, CallType.MISSED, 0L), entry(now - 10L))
        assertEquals("Last spoke 2 days ago", CallContextRules.lastSpoke(history, now - 1000L, now))
        assertNull(CallContextRules.lastSpoke(listOf(entry(now - day, CallType.MISSED, 0L)), now, now))
    }

    @Test fun relatedMessageMatchesNumbersNotNames() {
        val inbox = listOf(
            SmsMessage(1, "+91 98765 43210", "older", 10L, true),
            SmsMessage(2, "+919876543210", "Your parcel   is on the way " + "x".repeat(80), 20L, true),
            SmsMessage(3, "AX-HDFCBK", "debit", 30L, true)
        )
        val found = CallContextRules.relatedMessage(inbox, "09876543210")
        assertEquals(20L, found?.date)
        assertTrue(found!!.preview.endsWith("…"))
        assertNull(CallContextRules.relatedMessage(inbox, ""))
        assertNull(CallContextRules.relatedMessage(inbox, "5550100"))
    }

    @Test fun contextFromAContact() {
        val contact = Contact(
            1, "k", "Asha", organization = " Acme ", phones = listOf(ContactPhone("98765 43210", PhoneKind.WORK)),
            addresses = listOf(ContactAddress("12 Hill Road\nPune"))
        )
        val ctx = CallContextRules.of(contact, "9876543210", emptyList(), emptyList(), 0L, 0L)
        assertEquals("Acme", ctx.organisation)
        assertEquals("Work", ctx.label)
        assertEquals("12 Hill Road", ctx.location)
        assertTrue(CallContextRules.of(null, "1", emptyList(), emptyList(), 0L, 0L).isEmpty)
    }

    @Test fun statusLineWords() {
        val base = CallInfo("a", "1", CallState.Active, CallDirection.OUTGOING, connectedAt = 1_000L)
        assertEquals("On call 01:05", CallLine.status(base, 66_000L))
        assertEquals(CallLine.CALLING, CallLine.status(base.copy(state = CallState.Dialing), 0L))
        assertEquals(CallLine.INCOMING, CallLine.status(base.copy(state = CallState.Ringing), 0L))
        assertEquals("1 minute 5 seconds", CallLine.duration(base.copy(endedAt = 66_000L)))
        assertNull(CallLine.duration(base.copy(connectedAt = 0L)))
    }
}
