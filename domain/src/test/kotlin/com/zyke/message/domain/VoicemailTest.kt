package com.zyke.message.domain

import com.zyke.message.domain.phone.VoicemailForwarding
import com.zyke.message.domain.phone.VoicemailText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VoicemailTest {
    @Test fun theForwardingCodeCarriesACleanNumber() {
        assertEquals("**004*+919876543210#", VoicemailForwarding.turnOn(" +91 98765-43210 "))
        assertEquals("**004*121#", VoicemailForwarding.turnOn("121"))
        assertEquals("##004#", VoicemailForwarding.TURN_OFF)
    }

    @Test fun somethingThatIsNotANumberGivesNoCode() {
        assertNull(VoicemailForwarding.turnOn(null))
        assertNull(VoicemailForwarding.turnOn("12"))
        assertNull(VoicemailForwarding.turnOn("91+98765"))
        assertNull(VoicemailForwarding.turnOn("1".repeat(25)))
    }

    @Test fun theNotificationSaysHowManyWhenItKnows() {
        assertEquals("New voicemail", VoicemailText.title(1))
        assertEquals("New voicemail", VoicemailText.title(-1))
        assertEquals("3 new voicemails", VoicemailText.title(3))
    }
}
