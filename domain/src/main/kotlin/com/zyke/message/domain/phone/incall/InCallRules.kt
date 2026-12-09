package com.zyke.message.domain.phone.incall

/** Which screen the primary call calls for. */
enum class CallPhase { INCOMING, DIALING, ONGOING, ENDED }

/** What the person may do with the primary call right now. Every field is "show this control". */
data class CallActions(
    val answer: Boolean = false,
    val decline: Boolean = false,
    val declineWithMessage: Boolean = false,
    val silence: Boolean = false,
    val end: Boolean = false,
    val hold: Boolean = false,
    val resume: Boolean = false,
    val mute: Boolean = false,
    val keypad: Boolean = false,
    val audio: Boolean = false,
    val addCall: Boolean = false,
    val merge: Boolean = false,
    val swap: Boolean = false,
    val manage: Boolean = false,
    val chooseAccount: Boolean = false
)

/**
 * The pure rules of the in-call screen: which call is in front, which controls each state offers, and when the screen is there at all.
 * The phone's telecom layer is the authority on what a call can do (the can-flags of [CallInfo]); these rules only decide what to show.
 */
object InCallRules {
    /** How long the "Call ended" screen stays before the screen closes. */
    const val ENDED_LINGER_MS = 2_500L

    private const val RANK_TALKING = 0
    private const val RANK_RINGING = 1
    private const val RANK_HOLDING = 2
    private const val RANK_ENDING = 3
    private const val RANK_ENDED = 4

    private fun rank(call: CallInfo): Int = when (call.state) {
        CallState.Dialing, CallState.Active -> RANK_TALKING
        CallState.Ringing -> RANK_RINGING
        CallState.Holding -> RANK_HOLDING
        CallState.Disconnecting -> RANK_ENDING
        is CallState.Disconnected -> RANK_ENDED
    }

    private fun ordered(calls: List<CallInfo>): List<CallInfo> {
        val top = calls.filter { it.parentId == null }
        val live = top.filter { it.isLive }
        // Nothing live: the call that ended last is shown as "Call ended".
        if (live.isEmpty()) return top.sortedByDescending { it.endedAt }
        return live.sortedWith(compareBy<CallInfo> { rank(it) }.thenByDescending { it.startedAt })
    }

    /**
     * The call in front. A talking or dialling call comes first (a ringing call while you talk is only a waiting call), then a ringing one,
     * then a held one; the newest of equals. A conference counts as one call; its members never lead. With nothing live, the call that ended last.
     */
    fun primary(calls: List<CallInfo>): CallInfo? = ordered(calls).firstOrNull()

    /** The next call behind [primary] (the held one, or the one waiting), or null. Ended calls are never second. */
    fun secondary(calls: List<CallInfo>): CallInfo? = ordered(calls).drop(1).firstOrNull { it.isLive }

    /** A ringing call that is not in front: call waiting. */
    fun waiting(calls: List<CallInfo>): CallInfo? = secondary(calls)?.takeIf { it.isRinging }

    /** The screen exists while a call lives; an ended call lingers [ENDED_LINGER_MS] and the screen decides that, not this. */
    fun showsScreen(snapshot: InCallSnapshot): Boolean = snapshot.hasLive

    fun phase(call: CallInfo): CallPhase = when (call.state) {
        CallState.Ringing -> CallPhase.INCOMING
        CallState.Dialing -> CallPhase.DIALING
        CallState.Active, CallState.Holding, CallState.Disconnecting -> CallPhase.ONGOING
        is CallState.Disconnected -> CallPhase.ENDED
    }

    /** The controls for [call] given the calls around it. Ended and ending calls offer none. */
    fun actions(call: CallInfo, snapshot: InCallSnapshot): CallActions = when (call.state) {
        CallState.Ringing -> CallActions(
            answer = true, decline = true, declineWithMessage = call.number.isNotBlank(),
            silence = call.direction == CallDirection.INCOMING && !snapshot.ringerSilenced
        )
        CallState.Dialing -> CallActions(
            end = true, mute = call.canMute && !call.selectingAccount, audio = !call.selectingAccount,
            chooseAccount = call.selectingAccount && call.accountChoices.isNotEmpty()
        )
        CallState.Active -> activeActions(call, snapshot.secondary)
        CallState.Holding -> CallActions(end = true, resume = true, audio = true)
        CallState.Disconnecting, is CallState.Disconnected -> CallActions()
    }

    private fun activeActions(call: CallInfo, other: CallInfo?): CallActions = CallActions(
        end = true,
        hold = call.canHold,
        mute = call.canMute,
        keypad = true,
        audio = true,
        addCall = other == null && !call.isConference,
        merge = call.canMerge || (other?.canMerge == true && other.isLive),
        swap = call.canSwap || other?.state == CallState.Holding,
        manage = call.isConference
    )

    /** The call to bring forward when "swap" is tapped: the held one behind [primary], or the conference itself when the phone swaps within it. */
    fun swapTarget(snapshot: InCallSnapshot): CallInfo? {
        val front = snapshot.primary ?: return null
        if (front.canSwap) return front
        return snapshot.secondary?.takeIf { it.state == CallState.Holding }
    }

    /** The call to merge: [primary] when it is a conference that can merge, else the one that can. */
    fun mergeTarget(snapshot: InCallSnapshot): CallInfo? {
        val front = snapshot.primary ?: return null
        if (front.canMerge) return front
        return snapshot.secondary?.takeIf { it.canMerge && it.isLive }
    }
}
