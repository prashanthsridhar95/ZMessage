package com.zyke.message.domain.suite

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SuiteAppsAndRoutingTest {
    @Test fun theFourAppsHaveDistinctIdsLabelsAndAliases() {
        assertEquals(listOf("messages", "phone", "contacts", "calendar"), SuiteApps.entries.map { it.id })
        assertEquals(SuiteApps.entries.size, SuiteApps.entries.map { it.label }.distinct().size)
        val aliases = SuiteApps.entries.mapNotNull { it.aliasName }
        assertEquals(3, aliases.size)
        assertEquals(3, aliases.distinct().size)
        assertTrue(aliases.all { it.startsWith("com.zyke.message.") })
    }

    @Test fun messagesIsAlwaysReadyAndNeverHidden() {
        assertTrue(SuiteApps.MESSAGES.ready)
        assertFalse(SuiteApps.MESSAGES.iconCanBeHidden)
        assertNull(SuiteApps.MESSAGES.aliasName)
        assertTrue(SuiteApps.MESSAGES in SuiteApps.readyApps)
        assertTrue(SuiteApps.PHONE.iconCanBeHidden)
    }

    @Test fun anIdIsLookedUpOrNothing() {
        assertEquals(SuiteApps.CONTACTS, SuiteApps.fromId("contacts"))
        assertNull(SuiteApps.fromId("mail"))
        assertNull(SuiteApps.fromId(null))
    }

    @Test fun eachLinkHasOneOwner() {
        assertEquals(SuiteApps.PHONE, SuiteRouting.owner(SuiteLink.Dial("+919876543210")))
        assertEquals(SuiteApps.MESSAGES, SuiteRouting.owner(SuiteLink.Message("+919876543210")))
        assertNull(SuiteRouting.owner(SuiteLink.WhatsApp("919876543210")))
        assertEquals(SuiteApps.CONTACTS, SuiteRouting.owner(SuiteLink.NewContact()))
        assertEquals(SuiteApps.CALENDAR, SuiteRouting.owner(SuiteLink.Day(LocalDate.of(2026, 1, 1))))
        assertEquals(SuiteApps.CALENDAR, SuiteRouting.owner(SuiteLink.Event(1)))
        assertEquals(SuiteApps.CALENDAR, SuiteRouting.owner(SuiteLink.NewEvent()))
        assertEquals(SuiteApps.CONTACTS, SuiteRouting.owner(SuiteLinks.contactById(1)!!))
    }

    @Test fun aLinkGoesToItsOwnerWhenItIsReadyAndToThePhoneOtherwise() {
        val dial = SuiteLink.Dial("+919876543210")
        assertEquals(SuiteRoute.OnPhone(dial), SuiteRouting.route(dial, setOf(SuiteApps.MESSAGES)))
        assertEquals(SuiteRoute.InSuite(SuiteApps.PHONE, dial), SuiteRouting.route(dial, setOf(SuiteApps.MESSAGES, SuiteApps.PHONE)))
        val message = SuiteLink.Message("+919876543210")
        assertEquals(SuiteRoute.InSuite(SuiteApps.MESSAGES, message), SuiteRouting.route(message))
    }

    @Test fun whatsAppIsAlwaysAnotherApp() {
        val link = SuiteLink.WhatsApp("919876543210")
        assertEquals(SuiteRoute.WhatsAppChat("919876543210"), SuiteRouting.route(link, SuiteApps.entries.toSet()))
        assertEquals(SuiteRoute.WhatsAppChat("919876543210"), SuiteRouting.route(link, emptySet()))
    }
}
