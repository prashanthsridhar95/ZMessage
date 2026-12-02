package com.zyke.message.domain.phone.incall

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EmergencyNumbersTest {
    @Test fun theCommonEmergencyNumbersAreRecognised() {
        listOf("112", "911", "100", "101", "102", "108", "999", "000").forEach { assertTrue(it, EmergencyNumbers.isEmergency(it)) }
    }

    @Test fun spacesAndDashesDoNotHideOne() {
        assertTrue(EmergencyNumbers.isEmergency(" 1 1 2 "))
        assertTrue(EmergencyNumbers.isEmergency("9-1-1"))
    }

    @Test fun ordinaryNumbersAndServiceCodesAreNot() {
        listOf("", "1", "1122", "+112", "*112#", "0112", "5550112", "abc", "11 2a").forEach { assertFalse(it, EmergencyNumbers.isEmergency(it)) }
    }

    @Test fun theLabelIsPlain() {
        assertEquals("Emergency call", EmergencyNumbers.LABEL)
        assertTrue("112" in EmergencyNumbers.all)
    }

    @Test fun aCallKnowsItIsOneButNothingElseChanges() {
        val call = CallInfo("1", "112", CallState.Dialing, CallDirection.OUTGOING)
        assertTrue(call.isEmergency)
        assertFalse(call.copy(number = "5550100").isEmergency)
    }
}
