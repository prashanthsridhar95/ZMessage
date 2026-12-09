package com.zyke.message.domain.phone.screening

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TranscriptRulesTest {
    @Test fun aHeardSentenceIsTidiedAndThePartialWordsClear() {
        val t = TranscriptRules.append(CallTranscript("c", partial = "hello th"), "  hello   there ")
        assertEquals(listOf("Hello there"), t.lines)
        assertEquals("", t.partial)
    }

    @Test fun blanksAndRepeatsAreDropped() {
        val once = TranscriptRules.append(CallTranscript("c"), "it's about the parcel")
        val again = TranscriptRules.append(TranscriptRules.append(once, "It's about the parcel"), "   ")
        assertEquals(listOf("It's about the parcel"), again.lines)
    }

    @Test fun aLongCallKeepsOnlyTheLatestLines() {
        val t = (1..TranscriptRules.MAX_LINES + 5).fold(CallTranscript("c")) { acc, n -> TranscriptRules.append(acc, "line $n") }
        assertEquals(TranscriptRules.MAX_LINES, t.lines.size)
        assertEquals("Line ${TranscriptRules.MAX_LINES + 5}", t.lines.last())
    }

    @Test fun everyRefusalSaysWhyAndEmergencyCallsAreNeverTranscribed() {
        TranscribeStatus.entries.filter { it.ordinal > TranscribeStatus.LISTENING.ordinal }.forEach { assertTrue(it.message != null) }
        assertTrue("never transcribed" in TranscribeStatus.EMERGENCY.message!!)
    }
}
