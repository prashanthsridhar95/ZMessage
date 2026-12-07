package com.zyke.message.domain.suite

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SuitePackagesTest {
    @Test
    fun everyAppLivesInExactlyOneOfTheFourPackages() {
        SuiteApps.entries.forEach { app -> assertEquals(app.id, 1, SuitePackages.all.count { SuitePackages.of(app) == it }) }
        assertEquals(SuiteApps.entries.toSet(), SuitePackages.all.flatMap { SuitePackages.appsIn(it) }.toSet())
    }

    @Test
    fun eachAppHasAPackageOfItsOwn_soANotificationDotLandsOnOneIcon_andMessagesKeepsTheOriginalPackage() {
        SuiteApps.entries.forEach { assertEquals(setOf(it), SuitePackages.appsIn(SuitePackages.of(it))) }
        assertEquals(setOf(SuiteApps.PHONE), SuitePackages.appsIn(SuitePackages.PHONE))
        assertEquals("com.zyke.contacts", SuitePackages.of(SuiteApps.CONTACTS))
        assertEquals("com.zyke.message", SuitePackages.of(SuiteApps.MESSAGES))
        assertFalse(SuitePackages.isLocal(SuiteApps.CONTACTS, SuitePackages.PHONE))
        assertTrue(SuitePackages.isLocal(SuiteApps.CONTACTS, SuitePackages.CONTACTS))
        assertFalse(SuitePackages.isLocal(SuiteApps.CALENDAR, SuitePackages.PHONE))
        assertTrue(SuitePackages.appsIn("com.example").isEmpty())
    }
}
