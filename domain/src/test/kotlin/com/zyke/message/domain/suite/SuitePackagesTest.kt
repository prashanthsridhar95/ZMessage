package com.zyke.message.domain.suite

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SuitePackagesTest {
    @Test
    fun everyAppLivesInExactlyOneOfTheThreePackages() {
        SuiteApps.entries.forEach { app -> assertEquals(app.id, 1, SuitePackages.all.count { SuitePackages.of(app) == it }) }
        assertEquals(SuiteApps.entries.toSet(), SuitePackages.all.flatMap { SuitePackages.appsIn(it) }.toSet())
    }

    @Test
    fun phoneHoldsContacts_andMessagesKeepsTheOriginalPackage() {
        assertEquals(setOf(SuiteApps.PHONE, SuiteApps.CONTACTS), SuitePackages.appsIn(SuitePackages.PHONE))
        assertEquals("com.zyke.message", SuitePackages.of(SuiteApps.MESSAGES))
        assertTrue(SuitePackages.isLocal(SuiteApps.CONTACTS, SuitePackages.PHONE))
        assertFalse(SuitePackages.isLocal(SuiteApps.CALENDAR, SuitePackages.PHONE))
        assertTrue(SuitePackages.appsIn("com.example").isEmpty())
    }
}
