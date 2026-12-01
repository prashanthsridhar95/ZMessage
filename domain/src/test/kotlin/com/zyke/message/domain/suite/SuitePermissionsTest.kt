package com.zyke.message.domain.suite

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SuitePermissionsTest {
    private fun source(vararg granted: SuitePermission) = SuitePermissionStates { if (it in granted) PermissionState.GRANTED else PermissionState.DENIED }

    @Test fun messagesNeedsNothingAndEveryOtherAppNeedsItsOwnPermissions() {
        assertTrue(SuitePermissions.needed(SuiteApps.MESSAGES).isEmpty())
        assertEquals(listOf(SuitePermission.READ_CONTACTS, SuitePermission.WRITE_CONTACTS), SuitePermissions.needed(SuiteApps.CONTACTS))
        assertEquals(listOf(SuitePermission.READ_CALENDAR, SuitePermission.WRITE_CALENDAR), SuitePermissions.needed(SuiteApps.CALENDAR))
        assertTrue(SuitePermission.CALL_PHONE in SuitePermissions.needed(SuiteApps.PHONE))
        assertTrue(SuitePermissions.essential(SuiteApps.PHONE).all { it in SuitePermissions.needed(SuiteApps.PHONE) })
        for (app in SuiteApps.entries) assertTrue(SuitePermissions.essential(app).all { it in SuitePermissions.needed(app) })
    }

    @Test fun everyPermissionIsUsedByOneAppAndNamedLikeAnAndroidPermission() {
        val used = SuiteApps.entries.flatMap { SuitePermissions.needed(it) }
        assertEquals(SuitePermission.entries.toSet(), used.toSet())
        assertEquals(used.size, used.distinct().size)
        for (p in SuitePermission.entries) {
            assertEquals("android.permission.${p.name}", p.androidName)
            assertTrue(p.reason.isNotBlank())
        }
    }

    @Test fun whatIsNotRequestedIsListedWithAReason() {
        assertTrue("android.permission.GET_ACCOUNTS" in SuitePermission.deliberatelyNotRequested)
        assertTrue("android.permission.READ_PHONE_STATE" in SuitePermission.deliberatelyNotRequested)
        assertTrue(SuitePermission.deliberatelyNotRequested.values.all { it.isNotBlank() })
        assertTrue(SuitePermission.deliberatelyNotRequested.keys.none { key -> SuitePermission.entries.any { it.androidName == key } })
    }

    @Test fun theSystemsAnswersBecomeAState() {
        assertEquals(PermissionState.GRANTED, SuitePermissions.resolve(granted = true, asked = true, showRationale = false))
        assertEquals(PermissionState.DENIED, SuitePermissions.resolve(granted = false, asked = false, showRationale = false))
        assertEquals(PermissionState.DENIED, SuitePermissions.resolve(granted = false, asked = true, showRationale = true))
        assertEquals(PermissionState.PERMANENTLY_DENIED, SuitePermissions.resolve(granted = false, asked = true, showRationale = false))
    }

    @Test fun anAppIsJudgedByItsEssentialPermissions() {
        val none = SuitePermissions.statesOf(SuiteApps.CONTACTS, source())
        assertEquals(PermissionState.DENIED, SuitePermissions.overall(SuiteApps.CONTACTS, none))
        val read = SuitePermissions.statesOf(SuiteApps.CONTACTS, source(SuitePermission.READ_CONTACTS))
        assertEquals(PermissionState.GRANTED, SuitePermissions.overall(SuiteApps.CONTACTS, read))
        assertEquals(listOf(SuitePermission.WRITE_CONTACTS), SuitePermissions.missing(SuiteApps.CONTACTS, read))
        val blocked = mapOf(SuitePermission.READ_CALENDAR to PermissionState.PERMANENTLY_DENIED)
        assertEquals(PermissionState.PERMANENTLY_DENIED, SuitePermissions.overall(SuiteApps.CALENDAR, blocked))
        assertEquals(PermissionState.NOT_NEEDED, SuitePermissions.overall(SuiteApps.MESSAGES, emptyMap()))
        assertTrue(SuitePermissions.statesOf(SuiteApps.MESSAGES, source()).isEmpty())
        assertEquals(PermissionState.DENIED, SuitePermissions.overall(SuiteApps.CALENDAR, emptyMap()))
    }

    @Test fun oneDialogPerGroup() {
        val groups = SuitePermissions.groups(SuitePermissions.needed(SuiteApps.PHONE))
        assertEquals(listOf(PermissionGroup.PHONE, PermissionGroup.CALL_LOG), groups)
        assertEquals(listOf(PermissionGroup.CONTACTS), SuitePermissions.groups(SuitePermissions.needed(SuiteApps.CONTACTS)))
    }

    @Test fun theNullSourceGrantsNothing() {
        SuitePermission.entries.forEach { assertEquals(PermissionState.DENIED, NoSuitePermissionStates.state(it)) }
    }

    @Test fun theExplanationScreensSayWhatAndPromiseItStaysOnThePhone() {
        assertNull(SuitePermissionCopy.forApp(SuiteApps.MESSAGES))
        for (app in SuiteApps.entries.filter { it != SuiteApps.MESSAGES }) {
            val copy = SuitePermissionCopy.forApp(app)
            assertNotNull(app.id, copy)
            assertTrue(copy!!.title.isNotBlank() && copy.body.isNotBlank() && copy.bullets.isNotEmpty())
            assertTrue("stays on this phone" in copy.privacy)
        }
    }
}
