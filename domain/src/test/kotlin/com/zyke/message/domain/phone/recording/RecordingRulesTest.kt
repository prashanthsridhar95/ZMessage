package com.zyke.message.domain.phone.recording

import com.zyke.message.domain.phone.incall.CallDirection
import com.zyke.message.domain.phone.incall.CallInfo
import com.zyke.message.domain.phone.incall.CallState
import com.zyke.message.domain.phone.incall.DisconnectReason
import com.zyke.message.domain.phone.incall.InCallSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RecordingRulesTest {
    private val agreed = RecordingSettings(consented = true, consentVersion = RecordingCopy.CONSENT_VERSION)

    private fun call(number: String = "9876543210", state: CallState = CallState.Active, id: String = "c1") =
        CallInfo(id, number, state, CallDirection.OUTGOING, connectedAt = 1L)

    @Test fun nothingStartsWithoutConsent() {
        assertEquals(RecordDecision.NEEDS_CONSENT, RecordingRules.manualDecision(RecordingSettings(), call(), micGranted = true))
        val old = agreed.copy(consentVersion = RecordingCopy.CONSENT_VERSION - 1)
        assertEquals(RecordDecision.NEEDS_CONSENT, RecordingRules.manualDecision(old, call(), micGranted = true))
    }

    @Test fun nothingStartsWithoutThePermission() {
        assertEquals(RecordDecision.NEEDS_PERMISSION, RecordingRules.manualDecision(agreed, call(), micGranted = false))
        assertEquals(RecordDecision.ALLOWED, RecordingRules.manualDecision(agreed, call(), micGranted = true))
    }

    @Test fun anEmergencyCallIsNeverRecordedWhateverTheSettings() {
        val everyone = agreed.copy(autoMode = AutoRecordMode.EVERYONE)
        assertEquals(RecordDecision.EMERGENCY, RecordingRules.manualDecision(everyone, call("112"), micGranted = true))
        assertEquals(RecordDecision.EMERGENCY, RecordingRules.manualDecision(everyone, call("911"), micGranted = true))
        assertFalse(RecordingRules.autoStarts(everyone, call("112"), isContact = false, micGranted = true))
    }

    @Test fun aCallThatIsNotTalkingCannotBeRecorded() {
        assertEquals(RecordDecision.NOT_TALKING, RecordingRules.manualDecision(agreed, call(state = CallState.Dialing), true))
        assertEquals(RecordDecision.NOT_TALKING, RecordingRules.manualDecision(agreed, call(state = CallState.Holding), true))
    }

    @Test fun autoModesPickTheRightCalls() {
        val unknown = agreed.copy(autoMode = AutoRecordMode.UNKNOWN_NUMBERS)
        assertTrue(RecordingRules.autoStarts(unknown, call(), isContact = false, micGranted = true))
        assertFalse(RecordingRules.autoStarts(unknown, call(), isContact = true, micGranted = true))
        val off = agreed.copy(autoMode = AutoRecordMode.OFF)
        assertFalse(RecordingRules.autoStarts(off, call(), isContact = false, micGranted = true))
        val picked = agreed.copy(autoMode = AutoRecordMode.SELECTED, selected = setOf(RecordingRules.key("+91 98765 43210")))
        assertTrue(RecordingRules.autoStarts(picked, call("098765 43210"), isContact = true, micGranted = true))
        assertFalse(RecordingRules.autoStarts(picked, call("5550100"), isContact = true, micGranted = true))
        assertFalse(RecordingRules.autoStarts(picked.copy(consented = false), call("098765 43210"), true, true))
        assertFalse(RecordingRules.autoStarts(picked, call("098765 43210"), true, micGranted = false))
    }

    @Test fun aRecordingStopsWithItsCall() {
        val live = InCallSnapshot(listOf(call()))
        assertFalse(RecordingRules.shouldStop("c1", live))
        assertTrue(RecordingRules.shouldStop("c1", InCallSnapshot()))
        assertTrue(RecordingRules.shouldStop("c1", InCallSnapshot(listOf(call(state = CallState.Disconnected(DisconnectReason.REMOTE))))))
        assertTrue(RecordingRules.shouldStop("c1", InCallSnapshot(listOf(call(state = CallState.Disconnecting)))))
        assertFalse(RecordingRules.shouldStop("c1", InCallSnapshot(listOf(call(state = CallState.Holding)))))
    }

    @Test fun retentionDeletesOnlyOldRecordings() {
        val day = 86_400_000L
        val old = CallRecording("a", "1", null, 0L, 1L, 1L, RecordingSource.YOUR_SIDE)
        assertTrue(RecordingRules.expired(old, RecordingRetention.DAYS_7, 8 * day))
        assertFalse(RecordingRules.expired(old, RecordingRetention.DAYS_7, 6 * day))
        assertFalse(RecordingRules.expired(old, RecordingRetention.NEVER, 1000 * day))
    }

    @Test fun searchAndFormats() {
        val a = CallRecording("a", "+91 98765 43210", "Asha", 0L, 125_000L, 340_000L, RecordingSource.BOTH_SIDES, note = "rent")
        val b = CallRecording("b", "", null, 0L, 3_725_000L, 1_300_000L, RecordingSource.YOUR_SIDE, title = "Doctor")
        val all = listOf(a, b)
        assertEquals(listOf(a), RecordingRules.search(all, "asha"))
        assertEquals(listOf(a), RecordingRules.search(all, "98765"))
        assertEquals(listOf(a), RecordingRules.search(all, "RENT"))
        assertEquals(listOf(b), RecordingRules.search(all, "doc"))
        assertEquals(all, RecordingRules.search(all, "  "))
        assertEquals("2:05", RecordingRules.length(a.durationMs))
        assertEquals("1:02:05", RecordingRules.length(b.durationMs))
        assertEquals("332 KB", RecordingRules.size(340_000L))
        assertEquals("1.2 MB", RecordingRules.size(1_300_000L))
        assertEquals("Unknown", CallRecording("c", "", null, 0L, 0L, 0L, RecordingSource.YOUR_SIDE).displayTitle)
        assertEquals(1_640_000L, RecordingRules.totalBytes(listOf(a, b)))
    }
}
