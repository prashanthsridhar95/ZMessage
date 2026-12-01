package com.zyke.message.domain.suite

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SuiteCopyTest {
    @Test fun theStatusLineSaysWhereEachIconIs() {
        assertEquals("This is the app you are in", SuiteCopy.status(SuiteApps.MESSAGES, SuiteIconState.SHOWN))
        assertEquals("Coming soon", SuiteCopy.status(SuiteApps.PHONE, SuiteIconState.NOT_AVAILABLE))
        assertEquals("Icon is on your launcher", SuiteCopy.status(SuiteApps.PHONE, SuiteIconState.SHOWN))
        assertEquals("Icon is hidden", SuiteCopy.status(SuiteApps.CALENDAR, SuiteIconState.HIDDEN))
    }

    @Test fun theHubLineNamesWhatIsStillComing() {
        assertEquals("Coming soon: Phone, Contacts, Calendar", SuiteCopy.hubSummary(setOf(SuiteApps.MESSAGES)))
        assertEquals("Coming soon: Contacts", SuiteCopy.hubSummary(setOf(SuiteApps.MESSAGES, SuiteApps.PHONE, SuiteApps.CALENDAR)))
        assertEquals("Message, Phone, Contacts and Calendar", SuiteCopy.hubSummary(SuiteApps.entries.toSet()))
    }

    @Test fun labelsForAScreenReaderNameTheApp() {
        assertTrue("Zyke Phone" in SuiteCopy.switchLabel(SuiteApps.PHONE))
        assertEquals("Open Zyke Contacts", SuiteCopy.openLabel(SuiteApps.CONTACTS))
    }

    @Test fun thePageKeepsItsPromises() {
        assertTrue("Everything stays on this phone" in SuiteCopy.INTRO_BODY)
        assertTrue("no network code" in SuiteCopy.ACCOUNTS_BODY)
        assertFalse(listOf(SuiteCopy.ICON_FAILED, SuiteCopy.OPEN_FAILED, SuiteCopy.ACCOUNTS_FAILED).any { it.isBlank() })
    }
}
