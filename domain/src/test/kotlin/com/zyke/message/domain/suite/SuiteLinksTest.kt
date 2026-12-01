package com.zyke.message.domain.suite

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SuiteLinksTest {
    @Test fun aNumberIsNormalisedToPlusAndDigits() {
        assertEquals("+919876543210", SuiteLinks.normalizeNumber(" +91 98765-43210 "))
        assertEquals("9876543210", SuiteLinks.normalizeNumber("(98765) 43210"))
        assertEquals("9876543210", SuiteLinks.normalizeNumber("98765 43210 ext. 12"))
    }

    @Test fun somethingThatIsNotANumberGivesNothing() {
        assertNull(SuiteLinks.normalizeNumber("AX-HDFCBK"))
        assertNull(SuiteLinks.normalizeNumber(""))
        assertNull(SuiteLinks.normalizeNumber("12"))
        assertNull(SuiteLinks.dial("VM-SBIUPI"))
        assertNull(SuiteLinks.message("   "))
    }

    @Test fun twoSpellingsOfOneNumberGiveEqualKeysAndEqualLinks() {
        assertTrue(SuiteLinks.sameNumber("+91 98765 43210", "098765 43210"))
        assertTrue(SuiteLinks.sameNumber("9876543210", "+919876543210"))
        assertFalse(SuiteLinks.sameNumber("9876543210", "9876543211"))
        assertFalse(SuiteLinks.sameNumber("AX-BANK", "AX-BANK"))
        assertEquals(SuiteLinks.dial("+91 98765 43210"), SuiteLinks.dial("+919876543210"))
        assertEquals(SuiteLinks.dial("+91 98765 43210").hashCode(), SuiteLinks.dial("+919876543210").hashCode())
    }

    @Test fun aShortNumberKeepsAllItsDigits() {
        assertEquals("1909", SuiteLinks.numberKey("1909"))
        assertEquals("1234567890", SuiteLinks.numberKey("+91 1234567890"))
    }

    @Test fun whatsAppNeedsACountryFromThePlusOrTheChosenOne() {
        assertEquals(SuiteLink.WhatsApp("919876543210"), SuiteLinks.whatsApp("+91 98765 43210"))
        assertEquals(SuiteLink.WhatsApp("919876543210"), SuiteLinks.whatsApp("98765 43210", "91"))
        assertNull(SuiteLinks.whatsApp("98765 43210"))
        assertNull(SuiteLinks.whatsApp("98765 43210", ""))
        assertNull(SuiteLinks.whatsApp("98765 43210", "9x"))
        assertNull(SuiteLinks.whatsApp("AX-BANK", "91"))
        assertNull(SuiteLinks.whatsApp("+91 123", "91"))
    }

    @Test fun contactAndEventIdsMustBePositive() {
        assertNull(SuiteLinks.contactById(0))
        assertNull(SuiteLinks.contactByLookupKey("  "))
        assertNull(SuiteLinks.event(-3))
        assertEquals(SuiteLink.Contact(ContactRef.Id(7)), SuiteLinks.contactById(7))
        assertEquals(SuiteLink.Contact(ContactRef.LookupKey("0r1-abc")), SuiteLinks.contactByLookupKey(" 0r1-abc "))
        assertEquals(SuiteLink.Event(9), SuiteLinks.event(9))
    }

    @Test fun newContactAndNewEventTrimCapAndDropWhatIsEmpty() {
        assertEquals(SuiteLink.NewContact("+919876543210", "Asha"), SuiteLinks.newContact("+91 98765 43210", " Asha "))
        assertEquals(SuiteLink.NewContact(null, null), SuiteLinks.newContact("AX-BANK", "  "))
        assertEquals(SuiteLinks.MAX_NAME, SuiteLinks.newContact(name = "x".repeat(500)).name?.length)
        val event = SuiteLinks.newEvent(-1, " Pay rent ", "")
        assertEquals(SuiteLink.NewEvent(null, "Pay rent", null), event)
        assertEquals(SuiteLinks.MAX_TITLE, SuiteLinks.newEvent(title = "t".repeat(900)).title?.length)
        assertEquals(SuiteLinks.MAX_NOTE, SuiteLinks.newEvent(note = "n".repeat(9000)).note?.length)
    }

    @Test fun aSenderOffersCallMessageWhatsAppAndSave() {
        val actions = SuiteLinks.senderActions("+91 98765 43210", "91")
        assertTrue(actions.any)
        assertEquals(SuiteLink.Dial("+919876543210"), actions.dial)
        assertEquals(SuiteLink.Message("+919876543210"), actions.message)
        assertEquals(SuiteLink.WhatsApp("919876543210"), actions.whatsApp)
        assertEquals(SuiteLink.NewContact("+919876543210", null), actions.saveContact)
    }

    @Test fun aNamedSenderOffersNothing() {
        val actions = SuiteLinks.senderActions("AX-HDFCBK", "91")
        assertFalse(actions.any)
        assertNull(actions.dial)
        assertNull(actions.saveContact)
    }

    @Test fun everyKindOfLinkSurvivesTheWire() {
        val links = listOf(
            SuiteLinks.dial("+91 98765 43210"), SuiteLinks.message("9876543210"), SuiteLinks.whatsApp("+919876543210"),
            SuiteLinks.contactById(5), SuiteLinks.contactByLookupKey("k1"), SuiteLinks.newContact("98765 43210", "A"), SuiteLinks.newContact(),
            SuiteLinks.event(11), SuiteLinks.newEvent(1_700_000_000_000, "T", "N"), SuiteLinks.newEvent(), SuiteLinks.day(LocalDate.of(2026, 3, 9))
        )
        for (link in links) {
            assertNotNull(link)
            val wire = SuiteLinks.encode(link!!)
            assertEquals(link, SuiteLinks.decode(wire.kind, wire.extras))
        }
    }

    @Test fun decodingRefusesBadInput() {
        assertNull(SuiteLinks.decode(null, emptyMap()))
        assertNull(SuiteLinks.decode("launch_missiles", emptyMap()))
        assertNull(SuiteLinks.decode(SuiteLinks.KIND_DIAL, mapOf(SuiteLinks.EXTRA_NUMBER to "AX-BANK")))
        assertNull(SuiteLinks.decode(SuiteLinks.KIND_DIAL, emptyMap()))
        assertNull(SuiteLinks.decode(SuiteLinks.KIND_EVENT, mapOf(SuiteLinks.EXTRA_ID to "abc")))
        assertNull(SuiteLinks.decode(SuiteLinks.KIND_DAY, mapOf(SuiteLinks.EXTRA_DATE to "yesterday")))
        assertNull(SuiteLinks.decode(SuiteLinks.KIND_DAY, emptyMap()))
        assertNull(SuiteLinks.decode(SuiteLinks.KIND_WHATSAPP, mapOf(SuiteLinks.EXTRA_DIGITS to "12")))
        assertNull(SuiteLinks.decode(SuiteLinks.KIND_CONTACT, mapOf(SuiteLinks.EXTRA_ID to "0")))
    }

    @Test fun aContactCanBeNamedByItsLookupKey() {
        val link = SuiteLinks.decode(SuiteLinks.KIND_CONTACT, mapOf(SuiteLinks.EXTRA_LOOKUP_KEY to "abc"))
        assertEquals(SuiteLink.Contact(ContactRef.LookupKey("abc")), link)
    }

    @Test fun anEmptyWireOmitsAbsentExtras() {
        assertEquals(emptyMap<String, String>(), SuiteLinks.encode(SuiteLink.NewContact()).extras)
        assertEquals(mapOf(SuiteLinks.EXTRA_TITLE to "T"), SuiteLinks.encode(SuiteLink.NewEvent(title = "T")).extras)
    }

    @Test fun everyExtraAWireCanCarryIsListed() {
        assertEquals(SuiteLinks.EXTRA_KEYS.size, SuiteLinks.EXTRA_KEYS.toSet().size)
        val links = listOf(
            SuiteLink.Dial("+919876543210"), SuiteLink.WhatsApp("919876543210"), SuiteLinks.contactByLookupKey("k")!!,
            SuiteLinks.newContact("98765 43210", "A"), SuiteLink.Event(1), SuiteLinks.newEvent(1, "t", "n"), SuiteLink.Day(LocalDate.of(2026, 1, 2))
        )
        for (link in links) assertTrue(SuiteLinks.EXTRA_KEYS.containsAll(SuiteLinks.encode(link).extras.keys))
    }
}
