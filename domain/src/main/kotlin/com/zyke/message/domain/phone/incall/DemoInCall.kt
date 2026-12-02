package com.zyke.message.domain.phone.incall

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

/** The made-up call a demo starts with. */
enum class DemoScenario { INCOMING, ONGOING }

/**
 * A pretend phone for the "Test the call screen" button and for Demo mode: a labelled fake call that the buttons of the in-call screen drive.
 * It is a [InCallRepository] and a [CallController] in one, held in memory, and touches no telecom API, no number and no contact: the person,
 * the number and the picture are invented. Time is read from [now], so tests are exact.
 */
@Suppress("TooManyFunctions")
class DemoInCall(private val now: () -> Long) : InCallRepository, CallController {
    private val state = MutableStateFlow(InCallSnapshot())
    private var counter = 0

    override val snapshot: StateFlow<InCallSnapshot> get() = state

    /** Replaces whatever is there with a fresh made-up call. */
    fun start(scenario: DemoScenario) {
        val call = when (scenario) {
            DemoScenario.INCOMING -> demoCall(CallState.Ringing, CallDirection.INCOMING)
            DemoScenario.ONGOING -> demoCall(CallState.Active, CallDirection.OUTGOING, connected = true)
        }
        state.value = InCallSnapshot(listOf(call))
    }

    private fun demoCall(callState: CallState, direction: CallDirection, name: String = DEMO_NAME, connected: Boolean = false): CallInfo {
        counter += 1
        val time = now()
        return CallInfo(
            id = "demo-$counter", number = DEMO_NUMBER, state = callState, direction = direction, displayName = name,
            startedAt = time, connectedAt = if (connected) time else 0L, canHold = true, canMute = true
        )
    }

    private fun change(callId: String, transform: (CallInfo) -> CallInfo) = state.update { snap ->
        snap.copy(calls = snap.calls.map { if (it.id == callId) transform(it) else it })
    }

    private fun end(callId: String, reason: DisconnectReason) = change(callId) {
        if (it.isLive) it.copy(state = CallState.Disconnected(reason), endedAt = now()) else it
    }

    override fun answer(callId: String) = state.update { snap ->
        val time = now()
        snap.copy(
            calls = snap.calls.map { call ->
                when {
                    call.id == callId && call.isRinging -> call.copy(state = CallState.Active, connectedAt = time, canHold = true)
                    call.state == CallState.Active && call.parentId == null -> call.copy(state = CallState.Holding)
                    else -> call
                }
            }
        )
    }

    override fun reject(callId: String) = end(callId, DisconnectReason.REJECTED)
    override fun rejectWithMessage(callId: String, text: String) = end(callId, DisconnectReason.REJECTED)
    override fun hangUp(callId: String) = end(callId, DisconnectReason.LOCAL)
    override fun hold(callId: String) = change(callId) { if (it.state == CallState.Active) it.copy(state = CallState.Holding) else it }
    override fun unhold(callId: String) = swap(callId)

    override fun setMuted(muted: Boolean) = state.update { it.copy(audio = it.audio.copy(muted = muted)) }

    override fun setAudioRoute(route: CallAudioRoute) = state.update { snap ->
        if (route in snap.audio.available) snap.copy(audio = snap.audio.copy(route = route)) else snap
    }

    override fun playDtmf(callId: String, key: Char) = Unit
    override fun stopDtmf(callId: String) = Unit
    override fun postDialContinue(callId: String, proceed: Boolean) = Unit

    /** In the demo, "Add call" brings a second, made-up caller in (call waiting), so the waiting banner can be tried. */
    override fun addCall() {
        val snap = state.value
        if (snap.calls.count { it.isLive } >= 2) return
        val waiting = demoCall(CallState.Ringing, CallDirection.INCOMING, name = DEMO_WAITING_NAME)
        state.value = snap.copy(calls = snap.calls + waiting)
    }

    /** Brings [callId] forward and holds the talking call. */
    override fun swap(callId: String) = state.update { snap ->
        snap.copy(
            calls = snap.calls.map { call ->
                when {
                    call.id == callId && call.state == CallState.Holding -> call.copy(state = CallState.Active)
                    call.id != callId && call.state == CallState.Active && call.parentId == null -> call.copy(state = CallState.Holding)
                    else -> call
                }
            }
        )
    }

    /** Joins the two live calls into one made-up conference. */
    override fun merge(callId: String) {
        val snap = state.value
        val members = snap.calls.filter { it.isLive && it.parentId == null && !it.isConference && it.state != CallState.Ringing }
        if (members.size < 2) return
        counter += 1
        val id = "demo-$counter"
        val time = now()
        val conference = CallInfo(
            id = id, number = "", state = CallState.Active, direction = CallDirection.OUTGOING, displayName = DEMO_CONFERENCE,
            startedAt = time, connectedAt = time, isConference = true, childIds = members.map { it.id }, canHold = true, canSeparate = true
        )
        val joined = snap.calls.map { if (it in members) it.copy(state = CallState.Active, parentId = id, canSeparate = true) else it }
        state.value = snap.copy(calls = joined + conference)
    }

    /** Takes [callId] out of the conference; it is held. A conference with one member left is dissolved. */
    override fun split(callId: String) {
        val snap = state.value
        val leaving = snap.calls.firstOrNull { it.id == callId } ?: return
        val conferenceId = leaving.parentId ?: return
        val rest = snap.calls.filter { it.parentId == conferenceId && it.id != callId }
        val calls = snap.calls.mapNotNull { call ->
            when {
                call.id == callId -> call.copy(parentId = null, state = CallState.Holding)
                call.id == conferenceId && rest.size < 2 -> null
                call.id == conferenceId -> call.copy(childIds = rest.map { it.id })
                call.parentId == conferenceId && rest.size < 2 -> call.copy(parentId = null)
                else -> call
            }
        }
        state.value = snap.copy(calls = calls)
    }

    override fun silenceRinger() = Unit
    override fun chooseAccount(callId: String, accountId: String) = Unit

    companion object {
        const val DEMO_NAME = "Alex Demo"
        const val DEMO_WAITING_NAME = "Sam Demo"
        const val DEMO_CONFERENCE = "Conference call"
        const val DEMO_NUMBER = "+1 555 0100"
    }
}
