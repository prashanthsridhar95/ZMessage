package com.zyke.message.domain.phone.incall

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProximityRulesTest {
    private val ear = CallAudioRoute.Earpiece

    @Test fun theScreenGoesDarkWhileDiallingOrTalkingOnTheEarpiece() {
        assertTrue(ProximityRules.shouldTurnScreenOff(CallState.Dialing, ear, overlaysOpen = false))
        assertTrue(ProximityRules.shouldTurnScreenOff(CallState.Active, ear, overlaysOpen = false))
    }

    @Test fun aRingingHeldEndingOrEndedCallNeverTurnsTheScreenOff() {
        listOf(
            CallState.Ringing, CallState.Holding, CallState.Disconnecting, CallState.Disconnected(DisconnectReason.LOCAL), null
        ).forEach { assertFalse("$it", ProximityRules.shouldTurnScreenOff(it, ear, overlaysOpen = false)) }
    }

    @Test fun speakerBluetoothAndWiredLetTheScreenStayOn() {
        listOf(CallAudioRoute.Speaker, CallAudioRoute.Bluetooth("Buds"), CallAudioRoute.Bluetooth(), CallAudioRoute.Wired).forEach {
            assertFalse("$it", ProximityRules.shouldTurnScreenOff(CallState.Active, it, overlaysOpen = false))
        }
    }

    @Test fun anOpenKeypadOrPanelLetsGo() {
        assertFalse(ProximityRules.shouldTurnScreenOff(CallState.Active, ear, overlaysOpen = true))
    }

    @Test fun theSnapshotFormFollowsTheFrontCall() {
        val call = CallInfo("a", "5550100", CallState.Active, CallDirection.OUTGOING)
        assertTrue(ProximityRules.shouldTurnScreenOff(InCallSnapshot(listOf(call)), overlaysOpen = false))
        val speaker = InCallSnapshot(listOf(call), CallAudioState(route = CallAudioRoute.Speaker))
        assertFalse(ProximityRules.shouldTurnScreenOff(speaker, overlaysOpen = false))
        assertFalse(ProximityRules.shouldTurnScreenOff(InCallSnapshot(), overlaysOpen = false))
    }

    @Test fun theOverlayFlagIsSharedAndResets() {
        InCallOverlays.set(true)
        assertTrue(InCallOverlays.isOpen.value)
        InCallOverlays.set(false)
        assertFalse(InCallOverlays.isOpen.value)
        NoNearEarScreen.set(true)
        NoNearEarScreen.release()
    }
}
