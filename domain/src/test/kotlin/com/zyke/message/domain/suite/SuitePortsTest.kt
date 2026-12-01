package com.zyke.message.domain.suite

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SuitePortsTest {
    @Test fun theNullNavigatorOpensNothing() {
        assertEquals(SuiteOpenResult.UNAVAILABLE, NoSuiteNavigator.open(SuiteLink.Dial("+919876543210")))
        assertEquals(SuiteOpenResult.UNAVAILABLE, NoSuiteNavigator.openApp(SuiteApps.PHONE))
        assertFalse(NoSuiteNavigator.openAccountSettings())
    }

    @Test fun theHolderForwardsToWhatIsInstalledAndRestoresTheNullObject() {
        val opened = ArrayList<SuiteLink>()
        val fake = object : SuiteNavigator {
            override fun open(link: SuiteLink): SuiteOpenResult { opened += link; return SuiteOpenResult.OPENED_IN_SUITE }
            override fun openApp(app: SuiteApps): SuiteOpenResult = SuiteOpenResult.OPENED_ON_PHONE
            override fun openAccountSettings(): Boolean = true
        }
        try {
            AppSuiteNavigator.install(fake)
            assertEquals(SuiteOpenResult.OPENED_IN_SUITE, AppSuiteNavigator.open(SuiteLink.Event(3)))
            assertEquals(SuiteOpenResult.OPENED_ON_PHONE, AppSuiteNavigator.openApp(SuiteApps.CALENDAR))
            assertTrue(AppSuiteNavigator.openAccountSettings())
            assertEquals(listOf<SuiteLink>(SuiteLink.Event(3)), opened)
        } finally {
            AppSuiteNavigator.install(NoSuiteNavigator)
        }
        assertEquals(SuiteOpenResult.UNAVAILABLE, AppSuiteNavigator.openApp(SuiteApps.PHONE))
    }

    @Test fun theNullIconsChangeNothing() {
        assertEquals(SuiteIconState.SHOWN, NoSuiteIcons.state(SuiteApps.MESSAGES))
        assertEquals(SuiteIconState.NOT_AVAILABLE, NoSuiteIcons.state(SuiteApps.PHONE))
        assertFalse(NoSuiteIcons.setShown(SuiteApps.PHONE, true))
        NoSuiteIcons.reconcile()
    }

    @Test fun theIconHolderForwards() {
        val log = ArrayList<String>()
        val fake = object : SuiteIcons {
            override fun state(app: SuiteApps): SuiteIconState = SuiteIconState.HIDDEN
            override fun setShown(app: SuiteApps, shown: Boolean): Boolean { log += "${app.id}:$shown"; return true }
            override fun reconcile() { log += "reconcile" }
        }
        try {
            AppSuiteIcons.install(fake)
            assertEquals(SuiteIconState.HIDDEN, AppSuiteIcons.state(SuiteApps.CONTACTS))
            assertTrue(AppSuiteIcons.setShown(SuiteApps.CONTACTS, true))
            AppSuiteIcons.reconcile()
        } finally {
            AppSuiteIcons.install(NoSuiteIcons)
        }
        assertEquals(listOf("contacts:true", "reconcile"), log)
    }

    @Test fun messagesIsAlwaysShownAndNeverTouched() {
        for (state in IconComponentState.entries) {
            assertTrue(SuiteIconRules.shown(SuiteApps.MESSAGES, state))
            assertNull(SuiteIconRules.reconciled(SuiteApps.MESSAGES, state))
            assertEquals(SuiteIconState.SHOWN, SuiteIconRules.iconState(SuiteApps.MESSAGES, state))
        }
    }

    @Test fun onlyAnEnabledAliasIsShown() {
        assertTrue(SuiteIconRules.shown(SuiteApps.PHONE, IconComponentState.ENABLED))
        assertFalse(SuiteIconRules.shown(SuiteApps.PHONE, IconComponentState.DISABLED))
        assertFalse(SuiteIconRules.shown(SuiteApps.PHONE, IconComponentState.MANIFEST_DEFAULT))
        assertEquals(IconComponentState.ENABLED, SuiteIconRules.forChoice(true))
        assertEquals(IconComponentState.DISABLED, SuiteIconRules.forChoice(false))
    }

    @Test fun anAppThatIsNotReadyIsNotAvailableAndIsSwitchedOffIfItWasOn() {
        // Every app of the suite is finished by now, so "not ready" is stated, not looked up.
        val app = SuiteApps.PHONE
        assertEquals(SuiteIconState.NOT_AVAILABLE, SuiteIconRules.iconState(app, IconComponentState.ENABLED, ready = false))
        assertEquals(IconComponentState.DISABLED, SuiteIconRules.reconciled(app, IconComponentState.ENABLED, ready = false))
        assertNull(SuiteIconRules.reconciled(app, IconComponentState.MANIFEST_DEFAULT, ready = false))
        assertNull(SuiteIconRules.reconciled(app, IconComponentState.DISABLED, ready = false))
    }

    @Test fun aNeverTouchedAppIsShownOnceReadyAndAHiddenOneStaysHidden() {
        val app = SuiteApps.PHONE
        assertEquals(IconComponentState.ENABLED, SuiteIconRules.reconciled(app, IconComponentState.MANIFEST_DEFAULT, ready = true))
        assertNull(SuiteIconRules.reconciled(app, IconComponentState.DISABLED, ready = true))
        assertNull(SuiteIconRules.reconciled(app, IconComponentState.ENABLED, ready = true))
        assertEquals(SuiteIconState.HIDDEN, SuiteIconRules.iconState(app, IconComponentState.DISABLED, ready = true))
        assertEquals(SuiteIconState.SHOWN, SuiteIconRules.iconState(app, IconComponentState.ENABLED, ready = true))
    }

    @Test fun accountPreferencesRememberOnlyInMemory() {
        val prefs = InMemorySuiteAccountPreferences()
        assertNull(prefs.contactAccount())
        assertNull(prefs.calendarId())
        prefs.setContactAccount("a@gmail.com" to "com.google")
        prefs.setCalendarId(4)
        assertEquals("a@gmail.com" to "com.google", prefs.contactAccount())
        assertEquals(4L, prefs.calendarId())
        NoSuiteAccountPreferences.setCalendarId(9)
        assertNull(NoSuiteAccountPreferences.calendarId())
        assertNull(NoSuiteAccountPreferences.contactAccount())
        NoSuiteAccountPreferences.setContactAccount("x" to "y")
        assertNull(NoSuiteAccountPreferences.contactAccount())
    }
}
