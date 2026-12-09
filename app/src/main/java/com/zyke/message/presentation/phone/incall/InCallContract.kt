package com.zyke.message.presentation.phone.incall

import com.zyke.message.domain.phone.incall.CallActions
import com.zyke.message.domain.phone.incall.CallAudioRoute
import com.zyke.message.domain.phone.incall.CallContext
import com.zyke.message.domain.phone.incall.CallInfo
import com.zyke.message.domain.phone.incall.CallPhase
import com.zyke.message.domain.phone.incall.InCallRules
import com.zyke.message.domain.phone.incall.InCallSnapshot
import com.zyke.message.domain.phone.incall.PendingDial
import com.zyke.message.domain.phone.recording.RecorderStatus
import com.zyke.message.domain.phone.recording.RecordingSettings
import com.zyke.message.domain.phone.screening.CallRisk
import com.zyke.message.domain.phone.screening.CallRiskRules
import com.zyke.message.domain.phone.screening.CallTranscript
import com.zyke.message.domain.phone.screening.TranscriptRules

/** The in-call screen (docs/SUITE.md, phase 2): incoming, dialling, ongoing and ended calls, the controls and the panels over them. */
object InCallContract {
    /** What is open over the call: nothing, the keypad, the list of sound outputs, the quick replies, or the members of a conference. */
    enum class Panel { NONE, KEYPAD, AUDIO, REPLIES, CONFERENCE, RECORD_SETUP }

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
        val loaded: Boolean = false,
        /** What is known about each call's other person beyond the name, by call id (kept in this screen's state only). */
        val contexts: Map<String, CallContext> = emptyMap(),
        val recorder: RecorderStatus = RecorderStatus.Idle,
        val recordSettings: RecordingSettings = RecordingSettings(),
        /** A recording was made during the call now shown (for the line "Recording saved" once it has ended). */
        val recordedThisCall: Boolean = false,
        /** Why a recording could not start, in words, until the next tap. */
        val recordNotice: String? = null,
        /** The phone has an on-device recogniser, so a ringing call offers "Transcribe". */
        val canTranscribe: Boolean = false,
        /** What has been heard on the call answered with "Transcribe" (in memory, for this call only). */
        val transcript: CallTranscript = CallTranscript(),
        /** Why "Transcribe" could not start, in words, until the next tap. */
        val transcribeNotice: String? = null
    ) {
        /** A call going on (placed or answered) offers "Transcribe" while nothing is being written down for it. */
        fun offersTranscribe(call: CallInfo): Boolean =
            canTranscribe && call.isLive && !call.isRinging && !call.isConference && call.id != PendingDial.ID &&
                TranscriptRules.offered(call.number) && transcriptOf(call) == null

        /** Spam and scam signs for [call]: the network's label or failed verification, and (while transcribed) what the caller says. */
        fun riskOf(call: CallInfo): CallRisk {
            val heard = transcriptOf(call)
            val words = if (heard == null) emptyList() else heard.lines + heard.partial
            return CallRiskRules.of(call, saved(call), words)
        }

        /** The words to show for [call]: it was answered with "Transcribe" and something is being heard or was said. */
        fun transcriptOf(call: CallInfo): CallTranscript? =
            transcript.takeIf { it.callId == call.id && (it.active || !it.isEmpty || it.status.message != null) }

        fun contextOf(call: CallInfo): CallContext = contexts[call.id] ?: CallContext()

        /** True while the microphone is open or about to be. */
        val recording: Boolean get() = recorder is RecorderStatus.Recording || recorder is RecorderStatus.Starting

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

        /** The caller is a saved contact: Zyke found them, or the phone matched the number to one of its contacts itself. */
        fun saved(call: CallInfo): Boolean = people[call.id] != null || call.contactName != null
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

        /** A call was just placed to [number] (the dial pad opened this screen before the phone reported it): show "Calling..." at once. */
        data class Dialing(val number: String) : Intent

        /** The Record control: starts, or stops, a recording of the call in front. Opens the explanation first when consent or the microphone is missing. */
        data object ToggleRecord : Intent

        /** "I understand, allow recording": the one-time yes. The microphone permission follows when it is missing. */
        data object AcceptRecording : Intent
        data class MicrophoneAnswered(val granted: Boolean) : Intent
        data class AlwaysRecord(val number: String) : Intent
        data class CallBack(val number: String) : Intent
        data class MessageNumber(val number: String) : Intent
        data class SaveContact(val number: String) : Intent
        data class OpenThread(val address: String) : Intent

        /** "Transcribe" on a ringing call: answer on the speaker and write down what the caller says, to decide whether to talk. */
        data class AnswerAndTranscribe(val callId: String) : Intent

        /** Stop writing down; the call goes on. */
        data object StopTranscribing : Intent

        /** "Transcribe" on a call already going (one you placed, or answered): write down what the other person says. */
        data class StartTranscribing(val callId: String) : Intent
    }

    sealed interface Effect {
        /** Close the screen: the last call is over and its ending has been shown. */
        data object Finish : Effect

        /** Ask Android for the microphone (the system dialog), after the explanation sheet. */
        data object RequestMicrophone : Effect
        data class OpenThread(val address: String) : Effect

        /** The screen is about to hand over to another app: ask the lock screen to open now (nothing happens when the phone is not locked). */
        data object Unlock : Effect
    }
}

/** Whether the panel that is open still makes sense for the call in front (the keypad needs a talking call, the replies a ringing one, ...). */
internal fun InCallContract.State.panelStillValid(): Boolean = when (panel) {
    InCallContract.Panel.NONE -> true
    InCallContract.Panel.KEYPAD -> actions.keypad
    InCallContract.Panel.AUDIO -> actions.audio
    InCallContract.Panel.REPLIES -> actions.declineWithMessage
    InCallContract.Panel.CONFERENCE -> actions.manage
    InCallContract.Panel.RECORD_SETUP -> actions.keypad
}
