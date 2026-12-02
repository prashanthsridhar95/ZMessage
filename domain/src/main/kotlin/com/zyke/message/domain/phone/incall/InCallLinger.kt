package com.zyke.message.domain.phone.incall

/**
 * Keeps an ended call on the screen for a moment. The phone removes a call almost as soon as it ends, often before the screen has drawn the
 * ended state once; this puts a call that vanished back as an ended call for [InCallRules.ENDED_LINGER_MS], so "Call ended 03:12" is seen.
 * Pure: the screen passes what it showed last, what the phone says now and the time.
 */
object InCallLinger {
    fun merge(shown: InCallSnapshot, live: InCallSnapshot, now: Long): InCallSnapshot {
        val liveIds = live.calls.map { it.id }.toSet()
        val ghosts = shown.calls
            .filter { it.id !in liveIds && it.parentId == null }
            .map { ended(it, now) }
            .filter { now - it.endedAt < InCallRules.ENDED_LINGER_MS }
        return live.copy(calls = live.calls + ghosts)
    }

    /** [call] as it ends: kept as it is when it is already over, else ended now. A call that rang and vanished was missed. */
    private fun ended(call: CallInfo, now: Long): CallInfo {
        if (!call.isLive) return if (call.endedAt > 0L) call else call.copy(endedAt = now)
        val reason = if (call.isRinging) DisconnectReason.MISSED else DisconnectReason.OTHER
        return call.copy(state = CallState.Disconnected(reason), endedAt = now, canHold = false, canMerge = false, canSwap = false)
    }
}
