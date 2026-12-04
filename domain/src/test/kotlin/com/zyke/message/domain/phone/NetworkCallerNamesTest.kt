package com.zyke.message.domain.phone

import com.zyke.message.domain.phone.incall.CallDirection
import com.zyke.message.domain.phone.incall.CallInfo
import com.zyke.message.domain.phone.incall.CallState
import com.zyke.message.domain.phone.incall.CallText
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** CNAP: the network's caller name on the call screen and in Recents, never mistaken for a saved contact. */
class NetworkCallerNamesTest {
    private val number = "+919876543210"

    @Test fun aRealNameIsKeptTidied() {
        assertEquals("RAHUL KUMAR SHARMA", NetworkNames.clean(number, "  RAHUL   KUMAR SHARMA "))
    }

    @Test fun placeholdersNumbersAndBlanksAreNotNames() {
        for (raw in listOf(null, "", "  ", "Unknown", "PRIVATE", "Withheld", "9876543210", "+91 98765 43210", "12345")) {
            assertNull(raw, NetworkNames.clean(number, raw))
        }
    }

    private fun call(display: String?, network: String?) =
        CallInfo("c1", number, CallState.Ringing, CallDirection.INCOMING, displayName = display, networkName = network)

    @Test fun theCallScreenSaysANetworkNameIsFromTheNetwork() {
        assertEquals(CallText.NETWORK_NAME, CallText.networkNote(call("RAHUL K", "RAHUL K"), saved = false))
        assertEquals("RAHUL K", CallText.title(call("RAHUL K", "RAHUL K")))
        assertEquals(number, CallText.subtitle(call("RAHUL K", "RAHUL K")))
    }

    @Test fun aSavedContactsNameNeedsNoNote() {
        assertNull(CallText.networkNote(call("Rahul (work)", "RAHUL K"), saved = false))
        assertNull(CallText.networkNote(call("RAHUL K", "RAHUL K"), saved = true))
        assertNull(CallText.networkNote(call(null, null), saved = false))
    }

    @Test fun aSavedContactKeepsItsNameAndShowsTheNetworksNameAndNumberUnderIt() {
        val saved = call("Rahul (work)", "RAHUL KUMAR")
        assertEquals("Rahul (work)", CallText.title(saved))
        assertEquals("${CallText.NETWORK_PREFIX}: RAHUL KUMAR", CallText.networkNote(saved, saved = true))
        assertEquals(number, CallText.subtitle(saved))
        assertNull("the same name twice says nothing new", CallText.networkNote(call("Rahul Kumar", "RAHUL KUMAR"), saved = true))
    }

    private fun entry(id: Long, name: String? = null, network: String? = null) =
        CallLogEntry(id, number, name, CallType.INCOMING, 1_800_000_000_000L - id, 30, networkName = network)

    @Test fun recentsNameAnUnsavedCallerByTheNetworkName() {
        val days = RecentCalls.group(listOf(entry(1, network = "RAHUL K")), 1_800_000_000_000L, ZoneId.of("Asia/Kolkata"))
        val group = days.single().groups.single()
        assertEquals("RAHUL K", RecentCalls.title(group))
        assertTrue(RecentCalls.namedByNetwork(group))
    }

    @Test fun aContactOrALoggedNameWinsOverTheNetworkName() {
        val zone = ZoneId.of("Asia/Kolkata")
        val logged = RecentCalls.group(listOf(entry(1, name = "Rahul", network = "RAHUL K")), 1_800_000_000_000L, zone)
            .single().groups.single()
        assertEquals("Rahul", RecentCalls.title(logged))
        assertFalse(RecentCalls.namedByNetwork(logged))
        val saved = RecentCalls.group(
            listOf(entry(1, network = "RAHUL K")), 1_800_000_000_000L, zone, contactNames = mapOf("9876543210" to "Rahul Sharma")
        ).single().groups.single()
        assertEquals("Rahul Sharma", RecentCalls.title(saved))
        assertFalse(RecentCalls.namedByNetwork(saved))
    }
}
