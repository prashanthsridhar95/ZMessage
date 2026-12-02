package com.zyke.message.domain.phone.incall

/** The few moments of a call the phone answers with a buzz of its own. The ringing is never one: the phone's ringer vibrates for that. */
enum class CallCue {
    /** The other end picked up our call: a short double pulse. */
    CONNECTED,

    /** A call that was answered ended: one firm pulse. */
    ENDED,

    /** A call that never connected: busy, refused or failed: a longer, different pulse. */
    FAILED
}

/** Which [CallCue] a change of calls calls for, from what was and what is. Pure; the Android vibrator is in `data/phone/incall`. */
object CallCueRules {
    /** The cue for [after] given [before], or null. Only the front call counts; a second call changing does not buzz. */
    fun cue(before: InCallSnapshot, after: InCallSnapshot): CallCue? {
        val was = before.primary ?: return null
        val now = after.calls.firstOrNull { it.id == was.id } ?: return null
        val state = now.state
        val connected = was.state == CallState.Dialing && state == CallState.Active && now.direction == CallDirection.OUTGOING
        return when {
            connected -> CallCue.CONNECTED
            was.isLive && state is CallState.Disconnected -> ended(now, state.reason)
            else -> null
        }
    }

    private fun ended(call: CallInfo, reason: DisconnectReason): CallCue? = when {
        reason in FAILURES -> CallCue.FAILED
        reason != DisconnectReason.MISSED && call.connectedAt > 0L -> CallCue.ENDED
        else -> null
    }

    private val FAILURES = setOf(DisconnectReason.BUSY, DisconnectReason.ERROR, DisconnectReason.RESTRICTED)
}

/** The beats of each cue in milliseconds: pause, buzz, pause, buzz ... starting with a pause. Kept here so the tests and the vibrator agree. */
object CallCuePattern {
    private const val PULSE_MS = 35L
    private const val GAP_MS = 70L
    private const val LONG_MS = 90L
    private const val FIRM_MS = 55L

    fun of(cue: CallCue): LongArray = when (cue) {
        CallCue.CONNECTED -> longArrayOf(0L, PULSE_MS, GAP_MS, PULSE_MS)
        CallCue.ENDED -> longArrayOf(0L, FIRM_MS)
        CallCue.FAILED -> longArrayOf(0L, LONG_MS, GAP_MS, LONG_MS, GAP_MS, PULSE_MS)
    }
}
