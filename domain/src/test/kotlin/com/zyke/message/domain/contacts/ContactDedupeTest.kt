package com.zyke.message.domain.contacts

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Numbers written two ways are one number, and accounts of other apps stay out of the way (the Contact detail page). */
class ContactDedupeTest {
    private fun phone(number: String, primary: Boolean = false, kind: PhoneKind = PhoneKind.MAIN) = ContactPhone(number, kind, null, primary)

    @Test
    fun theSameNumberInTwoSpellingsIsShownOnce_keepingThePrimarySpelling() {
        val phones = listOf(phone("+91 90036 13030", primary = true), phone("+919003613030"))
        val result = ContactPresentation.distinctPhones(phones)
        assertEquals(listOf("+91 90036 13030"), result.map { it.number })
        assertTrue(result.single().primary)
    }

    @Test
    fun thePrimarySpellingWinsEvenWhenItComesSecond_andStaysInTheFirstPlace() {
        val phones = listOf(phone("09003613030"), phone("080 4000 1111"), phone("+91 90036 13030", primary = true))
        val result = ContactPresentation.distinctPhones(phones)
        assertEquals(listOf("+91 90036 13030", "080 4000 1111"), result.map { it.number })
        assertTrue(result.first().primary)
        assertFalse(result.last().primary)
    }

    @Test
    fun differentNumbersAndOrderAreKept() {
        val phones = listOf(phone("+91 98765 00001"), phone("+91 98765 00002", kind = PhoneKind.WORK), phone("+91 98765 00003"))
        assertEquals(phones, ContactPresentation.distinctPhones(phones))
        assertEquals(emptyList<ContactPhone>(), ContactPresentation.distinctPhones(emptyList()))
    }

    @Test
    fun aShortCodeWithLettersIsComparedAsWritten() {
        val phones = listOf(phone("AX-HDFCBK"), phone("ax hdfcbk"), phone("AX-ICICIB"))
        assertEquals(listOf("AX-HDFCBK", "AX-ICICIB"), ContactPresentation.distinctPhones(phones).map { it.number })
    }

    @Test
    fun savedInShowsTheGoogleAccountAndPutsOtherAppsBehindTheDisclosure() {
        val accounts = listOf(
            ContactAccount("hello@example.com", ContactAccount.GOOGLE_TYPE), ContactAccount("WhatsApp", "com.whatsapp"),
            ContactAccount("3CX", "com.3cx"), ContactAccount("Meet", "com.google.android.apps.meetings"), ContactAccount("WhatsApp", "com.whatsapp")
        )
        val saved = ContactPresentation.savedIn(accounts)
        assertEquals(listOf("hello@example.com"), saved.shown)
        assertEquals(listOf("WhatsApp", "3CX", "Meet"), saved.others)
        assertTrue(saved.hasOthers)
    }

    @Test
    fun savedInIsNeverEmpty() {
        assertEquals(ContactPresentation.SavedIn(listOf("On this phone"), emptyList()), ContactPresentation.savedIn(emptyList()))
        val onlyApps = ContactPresentation.savedIn(listOf(ContactAccount("WhatsApp", "com.whatsapp")))
        assertEquals(listOf("WhatsApp"), onlyApps.shown)
        assertFalse(onlyApps.hasOthers)
        val phoneAndSim = ContactPresentation.savedIn(listOf(ContactAccount("", ""), ContactAccount("SIM1", "com.android.sim")))
        assertEquals(listOf("On this phone", "SIM1"), phoneAndSim.shown)
    }
}
