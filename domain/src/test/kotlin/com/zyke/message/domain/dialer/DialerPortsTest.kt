package com.zyke.message.domain.dialer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class DialerPortsTest {

    @Test fun theNullPreferencesRememberNothing() {
        NoDialerPreferences.setCountryIso("IN")
        NoDialerPreferences.setApp(WhatsAppApp.BUSINESS)
        assertNull(NoDialerPreferences.countryIso())
        assertNull(NoDialerPreferences.app())
    }

    @Test fun theInMemoryPreferencesKeepOnlyTheCountryAndTheApp() {
        val prefs = InMemoryDialerPreferences()
        assertNull(prefs.countryIso())
        prefs.setCountryIso("GB")
        prefs.setApp(WhatsAppApp.WHATSAPP)
        assertEquals("GB", prefs.countryIso())
        assertEquals(WhatsAppApp.WHATSAPP, prefs.app())
        prefs.setApp(null)
        assertNull(prefs.app())
        assertEquals("GB", InMemoryDialerPreferences(iso = "GB", chosen = null).countryIso())
    }

    @Test fun theNullPinnerCannotPinAnything() {
        assertFalse(NoDialerWidgetPinner.canPin())
        assertFalse(NoDialerWidgetPinner.requestPin())
    }

    @Test fun aCountryShowsItsCodeWithAPlus() {
        assertEquals("+971", CallingCountry("AE", "United Arab Emirates", "971").plusCode)
    }
}
