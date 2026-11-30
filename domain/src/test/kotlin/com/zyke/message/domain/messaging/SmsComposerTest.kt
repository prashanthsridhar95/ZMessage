package com.zyke.message.domain.messaging

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SmsComposerTest {
    @Test fun plainTextIsGsm7() = assertEquals(SmsEncoding.GSM7, SmsComposer.encodingOf("Hello, your OTP is 123456 @ 5pm"))
    @Test fun rupeeSignAndEmojiNeedUcs2() {
        assertEquals(SmsEncoding.UCS2, SmsComposer.encodingOf("Paid ₹100"))
        assertEquals(SmsEncoding.UCS2, SmsComposer.encodingOf("ok 😀"))
    }
    @Test fun extensionCharactersCostTwo() {
        assertEquals(SmsEncoding.GSM7, SmsComposer.encodingOf("€{}"))
        assertEquals(6, SmsComposer.units("€{}"))
    }
    @Test fun emptyIsZeroParts() = assertEquals(0, SmsComposer.parts("").parts)
    @Test fun gsmBoundaries() {
        assertEquals(1, SmsComposer.parts("a".repeat(160)).parts)
        assertEquals(0, SmsComposer.parts("a".repeat(160)).remainingInPart)
        assertEquals(2, SmsComposer.parts("a".repeat(161)).parts)
        assertEquals(2, SmsComposer.parts("a".repeat(306)).parts)
        assertEquals(3, SmsComposer.parts("a".repeat(307)).parts)
    }
    @Test fun ucsBoundaries() {
        assertEquals(1, SmsComposer.parts("₹".repeat(70)).parts)
        assertEquals(2, SmsComposer.parts("₹".repeat(71)).parts)
        assertEquals(2, SmsComposer.parts("₹".repeat(134)).parts)
        assertEquals(3, SmsComposer.parts("₹".repeat(135)).parts)
    }
    @Test fun counterOnlyAfter140() {
        assertEquals("", SmsComposer.counterLabel("a".repeat(140)))
        assertEquals("141/160 · 1 part", SmsComposer.counterLabel("a".repeat(141)))
        assertEquals("8/153 · 2 parts", SmsComposer.counterLabel("a".repeat(161)))
    }
    @Test fun recipientsAreNormalised() {
        assertEquals("+919876543210", SmsComposer.normaliseRecipient(" +91 98765-43210 ")?.number)
        assertEquals("9876543210", SmsComposer.normaliseRecipient("(98765) 43210")?.number)
        assertEquals("56767", SmsComposer.normaliseRecipient("56767")?.number)
        assertEquals("VM-HDFCBK", SmsComposer.normaliseRecipient("VM-HDFCBK")?.number)
    }
    @Test fun badRecipientsAreRejected() {
        for (bad in listOf("", "  ", "12", "1234567890123456", "98+76543", "a b c", "<script>", "HDFCBANKLIMITEDX", "-", "\u0000123")) assertNull(bad, SmsComposer.normaliseRecipient(bad))
    }
    @Test fun listsSplitAndDedupe() {
        val split = SmsComposer.splitRecipients("98765 43210; +919876543210, 9876543210, nope!")
        assertEquals(listOf("9876543210", "+919876543210"), split.recipients.map { it.number })
        assertEquals(listOf("nope!"), split.rejected)
    }
    @Test fun checkOrder() {
        assertEquals(SendProblem.NO_RECIPIENT, SmsComposer.check("", "hi"))
        assertEquals(SendProblem.BAD_RECIPIENT, SmsComposer.check("12", "hi"))
        assertEquals(SendProblem.EMPTY_TEXT, SmsComposer.check("9876543210", "  "))
        assertEquals(SendProblem.TOO_LONG, SmsComposer.check("9876543210", "a".repeat(1600)))
        assertNull(SmsComposer.check("9876543210", "hi"))
        assertTrue(SmsComposer.problemText(SendProblem.EMPTY_TEXT).isNotEmpty())
    }
}

class SmsDedupeTest {
    @Test fun sameMessageSameKey() {
        assertEquals(SmsDedupe.key("VM-HDFCBK", "Hi", 1_700_000_000_100), SmsDedupe.key(" vm-hdfcbk", "Hi", 1_700_000_000_900))
    }
    @Test fun differentTextOrTimeDiffers() {
        assertFalse(SmsDedupe.key("a", "Hi", 1000) == SmsDedupe.key("a", "Ho", 1000))
        assertFalse(SmsDedupe.key("a", "Hi", 1000) == SmsDedupe.key("a", "Hi", 3000))
    }
    @Test fun recentKeysFireOnce() {
        val recent = RecentKeys(2)
        assertTrue(recent.firstTime("a")); assertFalse(recent.firstTime("a"))
        assertTrue(recent.firstTime("b")); assertTrue(recent.firstTime("c"))
        assertTrue("a was pushed out", recent.firstTime("a"))
    }
}

class SmsIntentsTest {
    @Test fun smsToWithBody() {
        val draft = SmsIntents.parse("smsto:+91%2098765%2043210", "Hello")
        assertEquals("+919876543210", draft.recipient); assertEquals("Hello", draft.body)
    }
    @Test fun queryBodyAndMultipleNumbers() {
        val draft = SmsIntents.parse("sms:98765 43210,56767?body=Hi%20there", null)
        assertEquals("9876543210, 56767", draft.recipient); assertEquals("Hi there", draft.body)
    }
    @Test fun otherSchemesAndGarbageGiveNoRecipient() {
        assertEquals("", SmsIntents.parse("tel:9876543210", "x").recipient)
        assertEquals("", SmsIntents.parse("sms:%zz!!", null).recipient)
        assertEquals(ComposeDraft.EMPTY, SmsIntents.parse(null, null))
    }
    @Test fun bodyIsCleanedAndCut() {
        val draft = SmsIntents.parse("smsto:56767", "a\u0007b\nc" + "x".repeat(5000))
        assertTrue(draft.body.startsWith("ab\nc")); assertEquals(SmsComposer.MAX_CHARS, draft.body.length)
    }
}

class SmsUseCasesTest {
    private class FakeWriter(var default: Boolean = true) : SmsProviderWriter {
        val states = ArrayList<SendState>(); var inserted = 0
        override fun isDefault() = default
        override fun insertIncoming(sms: IncomingSms): Long { inserted++; return 7 }
        override fun insertOutgoing(address: String, body: String, dateMillis: Long, subscriptionId: Int) = 5L
        override fun updateOutgoing(rowId: Long, state: SendState): Boolean { states += state; return true }
        override fun markAddressRead(address: String) = 3
        override fun markRead(rowId: Long) = true
        override fun delete(rowIds: List<Long>) = rowIds.size
        override fun deleteAddress(address: String) = 4
        override fun insertPlaceholder(address: String, text: String, dateMillis: Long) = 9L
    }
    private class FakeOutbox(val ok: Boolean = true, val allowed: Boolean = true) : SmsOutbox {
        var sent = 0
        override fun canSend() = allowed
        override fun sims() = emptyList<SimChoice>()
        override fun send(number: String, body: String, rowId: Long, subscriptionId: Int): Boolean { sent++; return ok }
    }

    @Test fun sendsOnlyAValidDraftAsTheDefaultApp() {
        val w = FakeWriter(); val o = FakeOutbox()
        assertEquals(SendResult.Queued(5, 1), SendSmsUseCase(w, o)("98765 43210", "hi"))
        assertEquals(1, o.sent)
        assertEquals(SendResult.Refused(SendProblem.EMPTY_TEXT), SendSmsUseCase(w, o)("9876543210", ""))
        assertEquals(1, o.sent)
    }
    @Test fun notDefaultNeverSends() {
        val o = FakeOutbox()
        assertEquals(SendResult.NotDefault, SendSmsUseCase(FakeWriter(default = false), o)("9876543210", "hi"))
        assertEquals(0, o.sent)
    }
    @Test fun demoNeverSends() {
        val o = FakeOutbox()
        assertEquals(SendResult.DemoMode, SendSmsUseCase(FakeWriter(), o, demo = true)("9876543210", "hi"))
        assertEquals(0, o.sent)
    }
    @Test fun noPermissionDoesNotWriteARow() {
        val w = FakeWriter()
        assertEquals(SendResult.NoPermission, SendSmsUseCase(w, FakeOutbox(allowed = false))("9876543210", "hi"))
        assertTrue(w.states.isEmpty())
    }
    @Test fun refusedHandOverMarksTheRowFailed() {
        val w = FakeWriter()
        assertEquals(SendResult.Failed, SendSmsUseCase(w, FakeOutbox(ok = false))("9876543210", "hi"))
        assertEquals(listOf(SendState.FAILED), w.states)
    }
    @Test fun writesOnlyWhenDefault() {
        val off = FakeWriter(default = false)
        assertEquals(0, MarkThreadReadUseCase(off)("a")); assertEquals(0, DeleteMessagesUseCase(off).thread("a")); assertEquals(0, DeleteMessagesUseCase(off).messages(listOf(1)))
        assertEquals(-1L, StoreIncomingSmsUseCase(off)(IncomingSms("a", "b", 1, 1)))
        assertEquals(0, off.inserted)
        val on = FakeWriter()
        assertEquals(3, MarkThreadReadUseCase(on)("a")); assertEquals(4, DeleteMessagesUseCase(on).thread("a")); assertEquals(7L, StoreIncomingSmsUseCase(on)(IncomingSms("a", "b", 1, 1)))
    }
}
