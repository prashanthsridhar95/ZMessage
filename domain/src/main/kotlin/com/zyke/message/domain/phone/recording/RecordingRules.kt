package com.zyke.message.domain.phone.recording

import com.zyke.message.domain.phone.incall.CallInfo
import com.zyke.message.domain.phone.incall.CallState
import com.zyke.message.domain.phone.incall.EmergencyNumbers
import com.zyke.message.domain.phone.incall.InCallSnapshot

/** Whether a recording may start now, and if not what is missing. Only [ALLOWED] starts one. */
enum class RecordDecision { ALLOWED, NEEDS_CONSENT, NEEDS_PERMISSION, EMERGENCY, NOT_TALKING }

/**
 * The pure rules of call recording. The hard ones: nothing starts without the person's one-time yes ([RecordingSettings.consented] for the
 * current [RecordingCopy.CONSENT_VERSION]), nothing starts without the microphone permission, and an emergency call is never recorded, by a tap or
 * by the automatic mode.
 */
object RecordingRules {
    private const val MILLIS_PER_DAY = 86_400_000L
    private const val KEY_DIGITS = 9
    private const val BYTES_PER_KB = 1024L
    private const val ONE_DECIMAL = 10L

    /** The form a number is kept in for the selected list: its digits, the last [KEY_DIGITS] of them, so "+91 98765 43210" and "098765 43210" match. */
    fun key(number: String): String = number.filter { it.isDigit() }.takeLast(KEY_DIGITS)

    fun consentGiven(settings: RecordingSettings): Boolean =
        settings.consented && settings.consentVersion >= RecordingCopy.CONSENT_VERSION

    /** Whether the person may start recording [call] by hand. The microphone permission is [micGranted]. */
    fun manualDecision(settings: RecordingSettings, call: CallInfo, micGranted: Boolean): RecordDecision = when {
        call.isEmergency || EmergencyNumbers.isEmergency(call.number) -> RecordDecision.EMERGENCY
        call.state != CallState.Active -> RecordDecision.NOT_TALKING
        !consentGiven(settings) -> RecordDecision.NEEDS_CONSENT
        !micGranted -> RecordDecision.NEEDS_PERMISSION
        else -> RecordDecision.ALLOWED
    }

    /**
     * Whether the automatic mode records [call] (already talking). Never without consent or the permission, never an emergency call, never
     * a call with no number unless the mode is "everyone" or "unknown numbers". [isContact] says the number belongs to a saved contact.
     */
    fun autoStarts(settings: RecordingSettings, call: CallInfo, isContact: Boolean, micGranted: Boolean): Boolean {
        if (manualDecision(settings, call, micGranted) != RecordDecision.ALLOWED) return false
        return when (settings.autoMode) {
            AutoRecordMode.OFF -> false
            AutoRecordMode.EVERYONE -> true
            AutoRecordMode.UNKNOWN_NUMBERS -> !isContact
            AutoRecordMode.SELECTED -> key(call.number).isNotEmpty() && key(call.number) in settings.selected
        }
    }

    /** The recording of [callId] should end: its call is gone or over. A held call keeps its recording (the microphone only hears silence). */
    fun shouldStop(callId: String, snapshot: InCallSnapshot): Boolean {
        val call = snapshot.calls.firstOrNull { it.id == callId } ?: return true
        return !call.isLive || call.state == CallState.Disconnecting
    }

    /** True for a recording older than the retention allows. */
    fun expired(recording: CallRecording, retention: RecordingRetention, now: Long): Boolean {
        val days = retention.days ?: return false
        return now - recording.startedAt > days * MILLIS_PER_DAY
    }

    /** The recordings whose [CallRecording.displayTitle], number or note contain [query] (case ignored; the number's digits too). */
    fun search(all: List<CallRecording>, query: String): List<CallRecording> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return all
        val digits = q.filter { it.isDigit() }
        return all.filter { r ->
            r.displayTitle.lowercase().contains(q) || r.note.lowercase().contains(q) || r.number.lowercase().contains(q) ||
                (digits.length >= 2 && r.number.filter { it.isDigit() }.contains(digits))
        }
    }

    /** Total size of [all]. */
    fun totalBytes(all: List<CallRecording>): Long = all.sumOf { it.sizeBytes }

    /** `2:05`, `1:02:05`: a recording's length. */
    fun length(durationMs: Long): String {
        val total = (durationMs / MILLIS).coerceAtLeast(0L)
        val h = total / HOUR
        val m = total % HOUR / MINUTE
        val s = total % MINUTE
        return if (h > 0) "$h:${two(m)}:${two(s)}" else "$m:${two(s)}"
    }

    /** `340 KB`, `1.2 MB`. */
    fun size(bytes: Long): String {
        val kb = bytes / BYTES_PER_KB
        if (kb < BYTES_PER_KB) return "${kb.coerceAtLeast(if (bytes > 0) 1 else 0)} KB"
        val tenths = bytes * ONE_DECIMAL / (BYTES_PER_KB * BYTES_PER_KB)
        return "${tenths / ONE_DECIMAL}.${tenths % ONE_DECIMAL} MB"
    }

    private fun two(n: Long): String = n.toString().padStart(2, '0')

    private const val MILLIS = 1000L
    private const val MINUTE = 60L
    private const val HOUR = 3600L
}
