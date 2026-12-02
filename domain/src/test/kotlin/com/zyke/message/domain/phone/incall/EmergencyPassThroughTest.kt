package com.zyke.message.domain.phone.incall

import com.zyke.message.domain.phone.CallPlacerRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** What is typed on the keypad is what is dialled: an emergency number is never refused, rewritten or given a prefix on its way to the phone. */
class EmergencyPassThroughTest {
    @Test fun everyEmergencyNumberReachesThePhoneAsTyped() {
        EmergencyNumbers.all.forEach { assertEquals(it, CallPlacerRules.numberFor(it)) }
    }

    @Test fun spacesAreOnlyDroppedNeverDigitsOrPrefixes() {
        assertEquals("112", CallPlacerRules.numberFor("1 1 2"))
        assertEquals("911", CallPlacerRules.numberFor(" 911 "))
    }

    @Test fun shortNumbersAreDialledAsTypedToo() {
        assertEquals("15", CallPlacerRules.numberFor("15"))
        assertEquals("8", CallPlacerRules.numberFor("8"))
        assertNull(CallPlacerRules.numberFor(""))
        assertNull(CallPlacerRules.numberFor("1a"))
    }
}
