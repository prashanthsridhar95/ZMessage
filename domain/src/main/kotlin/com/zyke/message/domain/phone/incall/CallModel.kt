package com.zyke.message.domain.phone.incall

/** Which way a call started. Decided once, when the call is first seen. */
enum class CallDirection { INCOMING, OUTGOING }

/** Why a call ended, as far as the phone says. Only the wording differs ([CallText.ended]); no rule depends on it. */
enum class DisconnectReason { LOCAL, REMOTE, MISSED, REJECTED, BUSY, CANCELED, RESTRICTED, ERROR, OTHER }

/** Where a call is in its life. The Android call states are mapped onto these in `data/phone/incall`; nothing in `:domain` knows `android.telecom`. */
sealed interface CallState {
    /** We are calling and the other end has not answered yet (also "connecting"). */
    data object Dialing : CallState

    /** Somebody is calling us and nothing has answered yet. */
    data object Ringing : CallState

    /** Talking. */
    data object Active : CallState

    /** Held: nobody hears anybody. */
    data object Holding : CallState

    /** Hanging up, not yet gone. */
    data object Disconnecting : CallState

    /** Over, for [reason]. The phone removes the call shortly after. */
    data class Disconnected(val reason: DisconnectReason) : CallState
}

/** A SIM (phone account) a call can be placed on when the phone asks which one. [id] is only valid for the call it came with. */
data class CallAccount(val id: String, val label: String)

/**
 * One call, as the in-call screen needs it and with no `android.telecom` type. [id] is only valid inside this process and only while the call
 * lives. Times are epoch milliseconds, 0 when it has not happened ([connectedAt]: the call was never answered).
 *
 * The can-flags mirror what the phone's telecom layer allows right now (they change during a call); the screen never decides them itself.
 * A conference has [isConference] and the ids of its calls in [childIds]; a call that is part of one has its [parentId].
 */
data class CallInfo(
    val id: String,
    val number: String,
    val state: CallState,
    val direction: CallDirection,
    val displayName: String? = null,
    /** The name the mobile network sent with the call (CNAP), when it may be shown; [displayName] uses it when no contact matched. */
    val networkName: String? = null,
    /** The name of the phone's own contact match for the number (Android 10 and later), or null: the caller is a saved contact. */
    val contactName: String? = null,
    /** An opaque handle for the person's picture (a contact lookup key or a content address), or null. */
    val photoHandle: String? = null,
    val startedAt: Long = 0L,
    val connectedAt: Long = 0L,
    val endedAt: Long = 0L,
    val parentId: String? = null,
    val isConference: Boolean = false,
    val childIds: List<String> = emptyList(),
    val canHold: Boolean = false,
    val canMerge: Boolean = false,
    val canSwap: Boolean = false,
    val canMute: Boolean = true,
    val canSeparate: Boolean = false,
    /** The call is waiting for the person to confirm the next digits of a dialled sequence (a pause or wait in a number). */
    val waitingForPostDial: Boolean = false,
    /** The phone is waiting for the person to choose which SIM places this call (a phone set to ask every time). */
    val selectingAccount: Boolean = false,
    /** The SIMs to choose from while [selectingAccount]; empty when the phone does not tell them. */
    val accountChoices: List<CallAccount> = emptyList()
) {
    /** The call has not ended. */
    val isLive: Boolean get() = state !is CallState.Disconnected

    /** Somebody is calling and the phone is ringing. */
    val isRinging: Boolean get() = state == CallState.Ringing

    /** The call is in a state in which the other end can hear us (answered and not held or ended). */
    val isTalking: Boolean get() = state == CallState.Active

    /** Informational only: the number is one of [EmergencyNumbers]. Nothing is ever blocked, changed or hidden because of it. */
    val isEmergency: Boolean get() = EmergencyNumbers.isEmergency(number)
}

/** Where the sound goes. */
sealed interface CallAudioRoute {
    data object Earpiece : CallAudioRoute
    data object Speaker : CallAudioRoute
    data object Wired : CallAudioRoute

    /** [deviceName] is null when the phone does not tell it (reading it needs a permission Zyke does not ask for). */
    data class Bluetooth(val deviceName: String? = null) : CallAudioRoute
}

/** The sound of the calls: where it goes now, where it could go, and the microphone. */
data class CallAudioState(
    val route: CallAudioRoute = CallAudioRoute.Earpiece,
    val available: List<CallAudioRoute> = listOf(CallAudioRoute.Earpiece, CallAudioRoute.Speaker),
    val muted: Boolean = false
)

/** Every call there is and the sound, in one value: what the in-call screen draws. */
data class InCallSnapshot(
    val calls: List<CallInfo> = emptyList(),
    val audio: CallAudioState = CallAudioState()
) {
    /** The calls that are not part of a conference (a conference is one call with children). */
    val topLevel: List<CallInfo> get() = calls.filter { it.parentId == null }

    /** The call the screen is about, see [InCallRules.primary]. Null with no call. */
    val primary: CallInfo? get() = InCallRules.primary(calls)

    /** The next call, held or waiting, see [InCallRules.secondary]. */
    val secondary: CallInfo? get() = InCallRules.secondary(calls)

    /** At least one call has not ended. */
    val hasLive: Boolean get() = calls.any { it.isLive }

    /** The calls inside [conference], in the order the conference lists them. */
    fun membersOf(conference: CallInfo): List<CallInfo> =
        conference.childIds.mapNotNull { id -> calls.firstOrNull { it.id == id } }
}
