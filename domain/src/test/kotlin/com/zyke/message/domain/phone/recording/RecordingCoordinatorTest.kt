package com.zyke.message.domain.phone.recording

import com.zyke.message.domain.phone.incall.CallDirection
import com.zyke.message.domain.phone.incall.CallInfo
import com.zyke.message.domain.phone.incall.CallState
import com.zyke.message.domain.phone.incall.InCallSnapshot
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RecordingCoordinatorTest {
    private val agreed = RecordingSettings(consented = true, consentVersion = RecordingCopy.CONSENT_VERSION)
    private val repo = InMemoryRecordings()
    private var clock = 1_000L

    private fun call(number: String = "9876543210", state: CallState = CallState.Active, id: String = "c1") =
        CallInfo(id, number, state, CallDirection.INCOMING, connectedAt = 1L)

    private fun coordinator(settings: RecordingSettings, mic: Boolean = true, contact: Boolean = false): Pair<RecordingCoordinator, DemoCallRecorder> {
        val recorder = DemoCallRecorder(repo) { clock }
        val c = RecordingCoordinator(recorder, InMemoryRecordingSettings(settings), { mic }, repo, { contact }, { clock })
        return c to recorder
    }

    @Test fun manualStartNeedsConsentAndPermission() {
        val (none, recNone) = coordinator(RecordingSettings())
        assertEquals(RecordDecision.NEEDS_CONSENT, none.start(call()))
        assertTrue(recNone.status.value is RecorderStatus.Idle)
        val (ok, rec) = coordinator(agreed)
        assertEquals(RecordDecision.ALLOWED, ok.start(call()))
        assertTrue(rec.status.value is RecorderStatus.Recording)
    }

    @Test fun anEmergencyCallNeverReachesTheRecorder() {
        val (c, rec) = coordinator(agreed.copy(autoMode = AutoRecordMode.EVERYONE))
        assertEquals(RecordDecision.EMERGENCY, c.start(call("112")))
        runBlocking { c.onSnapshot(InCallSnapshot(listOf(call("112")))) }
        assertTrue(rec.status.value is RecorderStatus.Idle)
        rec.start(RecordRequest("x", "911", null, 0L))
        assertEquals(RecordFailure.EMERGENCY, (rec.status.value as RecorderStatus.Failed).reason)
    }

    @Test fun autoRecordsOnceAndStopsWhenTheCallIsGone() = runBlocking {
        val (c, rec) = coordinator(agreed.copy(autoMode = AutoRecordMode.EVERYONE))
        c.onSnapshot(InCallSnapshot(listOf(call())))
        assertTrue(rec.status.value is RecorderStatus.Recording)
        clock = 61_000L
        c.onSnapshot(InCallSnapshot())
        assertTrue(rec.status.value is RecorderStatus.Idle)
        val saved = repo.observe().first().single()
        assertEquals(60_000L, saved.durationMs)
    }

    @Test fun autoNeverStartsWithoutThePermissionOrForContactsInUnknownMode() = runBlocking {
        val (noMic, recA) = coordinator(agreed.copy(autoMode = AutoRecordMode.EVERYONE), mic = false)
        noMic.onSnapshot(InCallSnapshot(listOf(call())))
        assertTrue(recA.status.value is RecorderStatus.Idle)
        val (known, recB) = coordinator(agreed.copy(autoMode = AutoRecordMode.UNKNOWN_NUMBERS), contact = true)
        known.onSnapshot(InCallSnapshot(listOf(call())))
        assertTrue(recB.status.value is RecorderStatus.Idle)
        assertNull(known.stop())
    }

    @Test fun sweepDeletesWhatTheRetentionAllows() = runBlocking {
        val old = CallRecording("o", "1", null, 0L, 1L, 1L, RecordingSource.YOUR_SIDE)
        repo.add(old)
        clock = 8 * 86_400_000L
        val (c, _) = coordinator(agreed.copy(retention = RecordingRetention.DAYS_7))
        assertEquals(1, c.sweep())
        assertTrue(repo.observe().first().none { it.id == "o" })
    }

    @Test fun theHolderStartsInertAndTakesWhatTheApplicationInstalls() {
        assertEquals(RecorderStatus.Idle, AppRecording.recorder.status.value)
        assertEquals(false, AppRecording.access.micGranted())
        val settings = InMemoryRecordingSettings()
        AppRecording.install(NoCallRecorder, repo, settings, RecordingAccess { true }) { 0L }
        assertTrue(AppRecording.access.micGranted())
        assertTrue(AppRecording.settings === settings)
        AppRecording.install(NoCallRecorder, NoRecordingsRepository, NoRecordingSettingsStore, NoRecordingAccess) { 0L }
    }
}
