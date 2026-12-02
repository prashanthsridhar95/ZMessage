package com.zyke.message.presentation.phone.incall

import com.zyke.message.domain.phone.incall.CallActions
import com.zyke.message.domain.phone.incall.CallAudioRoute
import com.zyke.message.domain.phone.incall.CallInfo
import com.zyke.message.domain.phone.incall.CallPhase
import com.zyke.message.domain.phone.incall.InCallRules
import com.zyke.message.domain.phone.incall.InCallSnapshot

/** The in-call screen (docs/SUITE.md, phase 2): incoming, dialling, ongoing and ended calls, the controls and the panels over them. */
object InCallContract {
    /** What is open over the call: nothing, the keypad, the list of sound outputs, the quick replies, or the members of a conference. */
    enum class Panel { NONE, KEYPAD, AUDIO, REPLIES, CONFERENCE }

    /** The person behind a call's number, found in the contacts (never kept anywhere but in this screen's state). */
    data class Person(val name: String, val contactId: Long, val hasPhoto: Boolean)

    data class State(
        val snapshot: InCallSnapshot = InCallSnapshot(),
        val now: Long = 0L,
        /** The made-up call of "Test the call screen": nothing is dialled and no call is touched. */
        val demo: Boolean = false,
        val panel: Panel = Panel.NONE,
        /** The keys typed on the in-call keypad so far. */
        val typed: String = "",
        /** The people found for the calls, by call id. */
        val people: Map<String, Person> = emptyMap(),
        /** The first answer from the phone has arrived (before it the screen shows nothing). */
        val loaded: Boolean = false
    ) {
        /** The call in front, with the name from the contacts when there is one. */
        val primary: CallInfo? get() = snapshot.primary?.let { named(it) }

        /** The next call (held or waiting), named. */
        val secondary: CallInfo? get() = snapshot.secondary?.let { named(it) }

        /** A ringing call behind the one in front. */
        val waiting: CallInfo? get() = InCallRules.waiting(snapshot.calls)?.let { named(it) }

        val phase: CallPhase? get() = snapshot.primary?.let(InCallRules::phase)

        val actions: CallActions get() = snapshot.primary?.let { InCallRules.actions(it, snapshot) } ?: CallActions()

        /** [call] with the contact's name in place of the network's (or none). */
        fun named(call: CallInfo): CallInfo = people[call.id]?.let { call.copy(displayName = it.name) } ?: call

        fun personOf(call: CallInfo): Person? = people[call.id]
    }

    sealed interface Intent {
        /** One tick of the screen's clock: the timer moves. */
        data class Tick(val now: Long) : Intent
        data class Answer(val callId: String) : Intent

        /** The notification's Answer button: answers only a call that is still ringing. */
        data class AnswerFromNotification(val callId: String) : Intent
        data class Decline(val callId: String) : Intent
        data class Reply(val callId: String, val text: String) : Intent
        data object Silence : Intent
        data class OpenPanel(val panel: Panel) : Intent
        data object ClosePanel : Intent
        data class End(val callId: String) : Intent
        data object ToggleMute : Intent
        data class ToggleHold(val callId: String) : Intent
        data object AddCall : Intent
        data object OpenContacts : Intent
        data object Merge : Intent
        data object Swap : Intent
        data class Split(val callId: String) : Intent
        data class Key(val key: Char) : Intent
        data class PickRoute(val route: CallAudioRoute) : Intent
        data object ToggleSpeaker : Intent
        data class ChooseAccount(val callId: String, val accountId: String) : Intent
        data object Close : Intent
    }

    sealed interface Effect {
        /** Close the screen: the last call is over and its ending has been shown. */
        data object Finish : Effect
    }
}

/** Whether the panel that is open still makes sense for the call in front (the keypad needs a talking call, the replies a ringing one, ...). */
internal fun InCallContract.State.panelStillValid(): Boolean = when (panel) {
    InCallContract.Panel.NONE -> true
    InCallContract.Panel.KEYPAD -> actions.keypad
    InCallContract.Panel.AUDIO -> actions.audio
    InCallContract.Panel.REPLIES -> actions.declineWithMessage
    InCallContract.Panel.CONFERENCE -> actions.manage
}
