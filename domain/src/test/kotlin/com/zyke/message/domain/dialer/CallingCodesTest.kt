package com.zyke.message.domain.dialer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CallingCodesTest {

    @Test fun theTableHasUniqueIsoCodesAndWellFormedCodes() {
        val isos = CallingCodes.all.map { it.iso }
        assertEquals("an ISO code is listed twice", isos.size, isos.toSet().size)
        CallingCodes.all.forEach {
            assertEquals(it.iso, 2, it.iso.length)
            assertTrue(it.iso, it.iso.all { c -> c in 'A'..'Z' })
            assertTrue("${it.iso} code ${it.code}", it.code.isNotEmpty() && it.code.length <= 3 && it.code.all { c -> c in '0'..'9' } && it.code.first() != '0')
            assertTrue(it.name.isNotBlank())
        }
        assertTrue("the short list should be broad enough to be useful", CallingCodes.all.size > 100)
    }

    @Test fun noCallingCodeIsTheStartOfAnother() {
        val codes = CallingCodes.all.map { it.code }.toSet()
        for (a in codes) for (b in codes) if (a != b) assertFalse("$a starts $b", b.startsWith(a))
    }

    @Test fun aFewKnownCodes() {
        assertEquals("91", CallingCodes.byIso("IN")?.code)
        assertEquals("1", CallingCodes.byIso("us")?.code)
        assertEquals("44", CallingCodes.byIso(" gb ")?.code)
        assertEquals("971", CallingCodes.byIso("AE")?.code)
        assertEquals("+91", CallingCodes.byIso("IN")?.plusCode)
        assertNull(CallingCodes.byIso("ZZ"))
        assertNull(CallingCodes.byIso(null))
        assertNull(CallingCodes.byIso("IND"))
    }

    @Test fun theDefaultFollowsTheSimThenTheLanguageThenIndia() {
        assertEquals("GB", CallingCodes.defaultFor("gb", "US").iso)
        assertEquals("US", CallingCodes.defaultFor("", "US").iso)
        assertEquals("US", CallingCodes.defaultFor(null, "US").iso)
        assertEquals("US", CallingCodes.defaultFor("zz", "US").iso)
        assertEquals("IN", CallingCodes.defaultFor(null, null).iso)
        assertEquals("IN", CallingCodes.defaultFor("", "").iso)
    }

    @Test fun searchFindsByNameIsoOrCode() {
        assertEquals(CallingCodes.all, CallingCodes.search("  "))
        assertEquals(listOf("IN"), CallingCodes.search("india").map { it.iso })
        assertTrue(CallingCodes.search("ind").map { it.iso }.containsAll(listOf("IN", "ID")))
        assertEquals(listOf("US"), CallingCodes.search("US").map { it.iso })
        assertTrue(CallingCodes.search("united").map { it.iso }.containsAll(listOf("GB", "US", "AE")))
        assertTrue(CallingCodes.search("emirates").map { it.iso }.contains("AE"))
        assertEquals(listOf("IN"), CallingCodes.search("+91").map { it.iso })
        assertEquals(listOf("IN"), CallingCodes.search("91").map { it.iso })
        assertTrue(CallingCodes.search("+9").size > 5)
        assertTrue(CallingCodes.search("qqqq").isEmpty())
    }

    @Test fun theLongestCodeThatStartsTheDigitsWins() {
        assertEquals("IN", CallingCodes.matchPrefix("919876543210")?.iso)
        assertEquals("GB", CallingCodes.matchPrefix("447911123456")?.iso)
        assertEquals("AE", CallingCodes.matchPrefix("971501234567")?.iso)
        assertNotNull(CallingCodes.matchPrefix("14155552671"))
        assertNull(CallingCodes.matchPrefix(""))
        assertNull(CallingCodes.matchPrefix("0123"))
    }

    @Test fun theChosenAppIsOnlyUsedWhileItIsInstalled() {
        val both = listOf(WhatsAppApp.WHATSAPP, WhatsAppApp.BUSINESS)
        assertEquals(WhatsAppTarget.Browser, WhatsAppTarget.choose(emptyList(), null))
        assertEquals(WhatsAppTarget.Browser, WhatsAppTarget.choose(emptyList(), WhatsAppApp.BUSINESS))
        assertEquals(WhatsAppTarget.Open(WhatsAppApp.WHATSAPP), WhatsAppTarget.choose(listOf(WhatsAppApp.WHATSAPP), null))
        assertEquals(WhatsAppTarget.Open(WhatsAppApp.BUSINESS), WhatsAppTarget.choose(listOf(WhatsAppApp.BUSINESS), WhatsAppApp.WHATSAPP))
        assertEquals(WhatsAppTarget.Ask, WhatsAppTarget.choose(both, null))
        assertEquals(WhatsAppTarget.Open(WhatsAppApp.BUSINESS), WhatsAppTarget.choose(both, WhatsAppApp.BUSINESS))
        assertEquals(WhatsAppApp.BUSINESS, WhatsAppApp.fromPackage("com.whatsapp.w4b"))
        assertNull(WhatsAppApp.fromPackage("com.example"))
    }
}
