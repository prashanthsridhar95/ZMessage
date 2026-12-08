package com.zyke.message.domain.phone.incall

/** The words of the in-call screen and of the call notifications, in one place so the screen, the notifier, the tests and the docs agree. */
object CallText {
    const val UNKNOWN = "Unknown"
    const val INCOMING = "Incoming call"
    const val DIALING = "Calling"
    const val HOLDING = "On hold"
    const val ENDING = "Ending call"
    const val WAITING = "Call waiting"
    const val CONFERENCE = "Conference call"
    const val ENDED = "Call ended"
    const val ONGOING = "Ongoing call"

    /** The name to show: the saved or network-supplied name, else the number, else [UNKNOWN] (a withheld number). */
    fun title(call: CallInfo): String =
        if (call.isConference) CONFERENCE else call.displayName?.trim()?.takeIf { it.isNotEmpty() }
            ?: call.number.trim().takeIf { it.isNotEmpty() }
            ?: if (call.isConference) CONFERENCE else UNKNOWN

    /** The quiet line under the name: the number when the name is not the number, else nothing. */
    fun subtitle(call: CallInfo): String? {
        if (call.isConference) return call.childIds.size.takeIf { it >= 2 }?.let { "$it people" }
        val name = call.displayName?.trim().orEmpty()
        val number = call.number.trim()
        return if (name.isNotEmpty() && number.isNotEmpty() && name != number) number else null
    }

    const val NETWORK_NAME = "Name from network"
    const val NETWORK_PREFIX = "Network name"

    /**
     * The line about the name the network sent (CNAP). A caller who is not saved is titled by it, and the line says where it came from so it is
     * not taken for a contact. A saved contact keeps the contact's name as the title, and the network's name shows under it when it says
     * something else ("Network name: RAHUL KUMAR"), the number always shown as well.
     */
    fun networkNote(call: CallInfo, saved: Boolean): String? {
        val network = call.networkName?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val name = call.displayName?.trim().orEmpty()
        return when {
            !saved -> if (name == network) NETWORK_NAME else null
            name.equals(network, ignoreCase = true) -> null
            else -> "$NETWORK_PREFIX: $network"
        }
    }

    /** The small label above the name: the plain words for an emergency number, else nothing. Informational. */
    fun label(call: CallInfo): String? = if (call.isEmergency) EmergencyNumbers.LABEL else null

    /** The status line: what is going on, with the timer once the call is answered. */
    fun status(call: CallInfo, now: Long): String = when (val state = call.state) {
        CallState.Ringing -> INCOMING
        CallState.Dialing -> DIALING
        CallState.Active -> CallTimer.format(CallTimer.elapsedSeconds(call, now))
        CallState.Holding -> HOLDING
        CallState.Disconnecting -> ENDING
        is CallState.Disconnected -> ended(call, state.reason)
    }

    /** "Call ended 03:12" for a call that was answered, else the reason alone ("Missed call", "Call declined"). */
    fun ended(call: CallInfo, reason: DisconnectReason): String {
        val words = reasonText(reason)
        val answered = call.connectedAt > 0L && call.endedAt >= call.connectedAt
        return if (answered && reason != DisconnectReason.MISSED) {
            "$words ${CallTimer.format((call.endedAt - call.connectedAt) / CallTimer.MILLIS)}"
        } else {
            words
        }
    }

    fun reasonText(reason: DisconnectReason): String = when (reason) {
        DisconnectReason.LOCAL, DisconnectReason.REMOTE, DisconnectReason.OTHER -> ENDED
        DisconnectReason.MISSED -> "Missed call"
        DisconnectReason.REJECTED -> "Call declined"
        DisconnectReason.BUSY -> "Line busy"
        DisconnectReason.CANCELED -> "Call canceled"
        DisconnectReason.RESTRICTED -> "Call not allowed"
        DisconnectReason.ERROR -> "Call failed"
    }

    /** One sentence for a screen reader when the state of the front call changes: "Incoming call from Asha", "Call with Asha, 03:12". */
    fun spoken(call: CallInfo, now: Long): String {
        val who = title(call)
        val emergency = if (call.isEmergency) "${EmergencyNumbers.LABEL}. " else ""
        return emergency + when (call.state) {
            CallState.Ringing -> "$INCOMING from $who"
            CallState.Dialing -> "$DIALING $who"
            CallState.Active ->
                if (call.remotelyHeld) "Call with $who. ${CallLine.HELD_BY_THEM}"
                else "Call with $who, ${CallTimer.spoken(CallTimer.elapsedSeconds(call, now))}"
            CallState.Holding -> "$HOLDING, $who"
            CallState.Disconnecting -> ENDING
            is CallState.Disconnected -> status(call, now)
        }
    }
}

/** The call timer: `03:12`, and `1:03:12` from one hour. */
object CallTimer {
    const val MILLIS = 1000L
    private const val MINUTE = 60L
    private const val HOUR = 3600L
    private const val TWO_DIGITS = 2

    /** Whole seconds since the call was answered; 0 before that, and never negative if the clock moved back. */
    fun elapsedSeconds(call: CallInfo, now: Long): Long =
        if (call.connectedAt <= 0L) 0L else ((now - call.connectedAt) / MILLIS).coerceAtLeast(0L)

    fun format(seconds: Long): String {
        val total = seconds.coerceAtLeast(0L)
        val hours = total / HOUR
        val minutes = total % HOUR / MINUTE
        val secs = total % MINUTE
        val mm = minutes.toString().padStart(TWO_DIGITS, '0')
        val ss = secs.toString().padStart(TWO_DIGITS, '0')
        return if (hours > 0) "$hours:$mm:$ss" else "$mm:$ss"
    }

    /** `3 minutes 12 seconds`, for a screen reader (which would read 03:12 as a clock time). */
    fun spoken(seconds: Long): String {
        val total = seconds.coerceAtLeast(0L)
        val hours = total / HOUR
        val minutes = total % HOUR / MINUTE
        val secs = total % MINUTE
        val parts = buildList {
            if (hours > 0) add(unit(hours, "hour"))
            if (minutes > 0) add(unit(minutes, "minute"))
            if (secs > 0 || isEmpty()) add(unit(secs, "second"))
        }
        return parts.joinToString(" ")
    }

    private fun unit(count: Long, word: String): String = if (count == 1L) "$count $word" else "$count ${word}s"
}
