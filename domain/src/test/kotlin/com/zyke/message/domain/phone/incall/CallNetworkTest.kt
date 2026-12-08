package com.zyke.message.domain.phone.incall

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CallNetworkTest {
    @Test fun theNetworkACallIsCarriedOnIsSaidInWords() {
        assertEquals(CallNetwork.WIFI, CallNetworks.of(wifi = true, networkType = 13))
        assertEquals(CallNetwork.WIFI, CallNetworks.of(wifi = false, networkType = 18))
        assertEquals(CallNetwork.VONR, CallNetworks.of(false, 20))
        assertEquals(CallNetwork.VOLTE, CallNetworks.of(false, 13))
        assertEquals(CallNetwork.LEGACY_3G, CallNetworks.of(false, 15))
        assertEquals(CallNetwork.LEGACY_2G, CallNetworks.of(false, 16))
        assertNull(CallNetworks.of(false, null))
        assertNull(CallNetworks.of(false, 0))
    }

    @Test fun theLineShowsWhileTheCallLives_withHdVoice() {
        val active = CallInfo("a", "1", CallState.Active, CallDirection.OUTGOING, network = CallNetwork.VOLTE, hdVoice = true)
        assertEquals("VoLTE · 4G · HD voice", CallNetworks.line(active))
        assertEquals("Wi-Fi Calling", CallNetworks.line(active.copy(network = CallNetwork.WIFI, hdVoice = false)))
        assertEquals("2G", CallNetworks.line(active.copy(network = CallNetwork.LEGACY_2G)))
        assertEquals("VoLTE · 4G", CallNetworks.line(active.copy(state = CallState.Ringing, hdVoice = false)))
        assertEquals("Wi-Fi Calling", CallNetworks.line(active.copy(state = CallState.Dialing, network = CallNetwork.WIFI, hdVoice = false)))
        assertNull(CallNetworks.line(active.copy(state = CallState.Disconnected(DisconnectReason.LOCAL))))
        assertNull(CallNetworks.line(active.copy(network = null)))
    }
}
