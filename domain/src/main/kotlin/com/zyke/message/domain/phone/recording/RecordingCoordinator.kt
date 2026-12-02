package com.zyke.message.domain.phone.recording

import com.zyke.message.domain.phone.incall.CallInfo
import com.zyke.message.domain.phone.incall.CallState
import com.zyke.message.domain.phone.incall.EmergencyNumbers
import com.zyke.message.domain.phone.incall.InCallSnapshot

/**
 * Carries out the rules of [RecordingRules] against the ports: starts a recording when the person taps Record or the automatic mode says so,
 * and stops it when the call is over. It is the one place that starts a recording, so the hard rules (consent, permission, never an emergency
 * call) cannot be skipped by a screen. [isContact] answers whether a number belongs to a saved contact (false when it cannot be told).
 */
class RecordingCoordinator(
    private val recorder: CallRecorder,
    private val settings: RecordingSettingsStore,
    private val access: RecordingAccess,
    private val recordings: RecordingsRepository,
    private val isContact: suspend (String) -> Boolean,
    private val now: () -> Long
) {
    private val tried = HashSet<String>()

    /** The person tapped Record on [call]. Returns what stopped it, or [RecordDecision.ALLOWED] when a recording was started. */
    fun start(call: CallInfo): RecordDecision {
        val decision = RecordingRules.manualDecision(settings.settings.value, call, access.micGranted())
        if (decision == RecordDecision.ALLOWED) begin(call)
        return decision
    }

    /** The person tapped Stop (or the call ended). Returns the saved recording. */
    suspend fun stop(): CallRecording? = recorder.stop()

    /** Deletes the recordings older than the person's retention allows. Called when a call ends and when the recordings are opened. */
    suspend fun sweep(): Int = recordings.applyRetention(settings.settings.value.retention, now())

    /** Called with every new snapshot of the calls: stops the recording of a finished call, and starts one the automatic mode asks for. */
    suspend fun onSnapshot(snapshot: InCallSnapshot) {
        val running = running()
        if (running != null && RecordingRules.shouldStop(running, snapshot)) {
            recorder.stop()
            return
        }
        if (running != null) return
        val live = snapshot.calls.filter { it.isLive }.map { it.id }.toSet()
        tried.retainAll(live)
        val call = snapshot.primary?.takeIf { it.state == CallState.Active && it.id !in tried } ?: return
        tried.add(call.id)
        val current = settings.settings.value
        if (current.autoMode == AutoRecordMode.OFF || call.isEmergency || EmergencyNumbers.isEmergency(call.number)) return
        val contact = current.autoMode == AutoRecordMode.UNKNOWN_NUMBERS && call.number.isNotBlank() && isContact(call.number)
        if (RecordingRules.autoStarts(current, call, contact, access.micGranted())) begin(call)
    }

    private fun running(): String? = when (val s = recorder.status.value) {
        is RecorderStatus.Starting -> s.callId
        is RecorderStatus.Recording -> s.callId
        else -> null
    }

    private fun begin(call: CallInfo) {
        if (call.isEmergency || EmergencyNumbers.isEmergency(call.number)) return
        recorder.start(RecordRequest(call.id, call.number, call.displayName, now()))
    }
}
