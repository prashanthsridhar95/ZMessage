package com.zyke.message.domain.phone

import java.time.Instant
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CallAppsTest {
    private val now = Instant.parse("2026-03-10T12:00:00Z").toEpochMilli()

    @Test fun theAppIsTheComponentsPackageAndTheNetworkIsNotAnApp() {
        assertEquals("com.whatsapp", CallApps.packageOf("com.whatsapp/com.whatsapp.voipcalling.SelfManagedConnectionService"))
        assertNull(CallApps.packageOf(null))
        assertNull(CallApps.packageOf(""))
        assertFalse(CallApps.isOtherApp("com.android.phone"))
        assertFalse(CallApps.isOtherApp(null))
        assertTrue(CallApps.isOtherApp("com.whatsapp"))
    }

    @Test fun knownAppsAreNamedAndOthersAreAnAppCall() {
        assertEquals("WhatsApp", CallApps.fallbackLabel("com.whatsapp"))
        assertEquals("Google Meet", CallApps.fallbackLabel("com.google.android.apps.tachyon"))
        assertEquals(CallApps.APP_CALL, CallApps.fallbackLabel("com.example.voip"))
    }

    @Test fun aWhatsAppCallIsItsOwnRunAndSaysWhereItCameFrom() {
        val network = CallLogEntry(1, "+919876543210", "Asha", CallType.MISSED, now - 1_000, 0)
        val whatsApp = CallLogEntry(
            2, "+919876543210", "Asha", CallType.MISSED, now - 2_000, 0, viaPackage = "com.whatsapp", viaApp = "WhatsApp"
        )
        assertTrue(whatsApp.viaWhatsApp)
        assertFalse(network.viaWhatsApp)
        val groups = RecentCalls.group(listOf(network, whatsApp), now, ZoneOffset.UTC).single().groups
        assertEquals(2, groups.size)
        assertEquals("WhatsApp missed call with Asha, 9:41", CallFormat.spoken(groups[1], "9:41"))
    }
}
