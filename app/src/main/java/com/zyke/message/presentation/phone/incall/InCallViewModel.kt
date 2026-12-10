package com.zyke.message.presentation.phone.incall

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.CreationExtras
import com.zyke.message.domain.contacts.ContactsReader
import com.zyke.message.domain.phone.incall.CallContext
import com.zyke.message.domain.phone.incall.CallContextSources
import com.zyke.message.domain.phone.incall.CallContextRules
import com.zyke.message.domain.phone.incall.NoCallContextSources
import com.zyke.message.domain.phone.incall.RelatedMessage
import com.zyke.message.domain.phone.recording.AutoRecordMode
import com.zyke.message.domain.phone.recording.RecordDecision
import com.zyke.message.domain.phone.recording.RecordFailure
import com.zyke.message.domain.phone.recording.RecorderStatus
import com.zyke.message.domain.phone.recording.RecordingCopy
import com.zyke.message.domain.phone.recording.RecordingSource
import com.zyke.message.domain.phone.recording.RecordingRules
import com.zyke.message.domain.phone.screening.CallTranscriber
import com.zyke.message.domain.phone.screening.NoCallTranscriber
import com.zyke.message.domain.phone.screening.TranscribeStatus
import com.zyke.message.domain.phone.screening.TranscriptRules
import com.zyke.message.domain.suite.SuiteLink
import com.zyke.message.domain.suite.SuiteLinks
import com.zyke.message.domain.phone.incall.AudioRoutes
import com.zyke.message.domain.phone.incall.CallController
import com.zyke.message.domain.phone.incall.CallAudioRoute
import com.zyke.message.domain.phone.incall.CallInfo
import com.zyke.message.domain.phone.incall.CallState
import com.zyke.message.domain.phone.incall.Dtmf
import com.zyke.message.domain.phone.incall.InCallLinger
import com.zyke.message.domain.phone.incall.InCallOverlays
import com.zyke.message.domain.phone.incall.PendingDial
import com.zyke.message.domain.phone.incall.InCallRepository
import com.zyke.message.domain.phone.incall.InCallRules
import com.zyke.message.domain.phone.incall.InCallSnapshot
import com.zyke.message.domain.phone.incall.QuickReplies
import com.zyke.message.domain.suite.SuiteApps
import com.zyke.message.domain.suite.SuiteNavigator
import com.zyke.message.presentation.mvi.MviViewModel
import com.zyke.message.presentation.phone.incall.InCallContract.Effect
import com.zyke.message.presentation.phone.incall.InCallContract.Intent
import com.zyke.message.presentation.phone.incall.InCallContract.Panel
import com.zyke.message.presentation.phone.incall.InCallContract.Person
import com.zyke.message.presentation.phone.incall.InCallContract.State
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The in-call screen's model: shows what the phone says ([repository]), turns a tap into one request to the [controller] and nothing else.
 * It answers a call only on an Answer tap or on the notification's Answer button for a call that is still ringing, never by itself. A call that
 * has ended stays for [InCallRules.ENDED_LINGER_MS] ([InCallLinger]) and then the screen closes. In the demo ([demo]) the repository and the
 * controller are the made-up [com.zyke.message.domain.phone.incall.DemoInCall] and the contacts are not asked.
 */
@Suppress("TooManyFunctions")
class InCallViewModel(
    private val repository: InCallRepository,
    private val controller: CallController,
    private val contacts: ContactsReader,
    private val navigator: SuiteNavigator,
    private val demo: Boolean,
    private val clock: () -> Long,
    private val lingerMs: Long = InCallRules.ENDED_LINGER_MS,
    private val toneMs: Long = DTMF_TONE_MS,
    private val recording: RecordingParts = RecordingParts.none(),
    private val sources: CallContextSources = NoCallContextSources,
    private val summaryMs: Long = lingerMs,
    dialing: String? = null,
    private val transcriber: CallTranscriber = NoCallTranscriber
) : MviViewModel<State, Intent, Effect>(State(demo = demo)) {
    private var live = InCallSnapshot()
    private var closing: Job? = null
    private val asked = HashSet<String>()
    private var pendingNumber: String? = dialing?.takeIf { it.isNotBlank() }
    private var pendingAt = if (pendingNumber != null) clock() else 0L

    /** The call answered with "Transcribe": the recogniser starts once it is talking and stops when it ends. */
    private var screening: String? = null

    /** The call whose recording already moved it to the speaker for "Record both sides". */
    private var speakerFor: String? = null

    /** The ringing call that waits for the microphone permission before "Transcribe" answers it. */
    private var screenAfterMic: String? = null

    init {
        if (!demo) viewModelScope.launch { state.collect { InCallOverlays.set(it.panel != Panel.NONE) } }
        if (pendingNumber != null) expirePending()
        apply(repository.snapshot.value)
        viewModelScope.launch { repository.snapshot.collect { apply(it) } }
        viewModelScope.launch { recording.recorder.status.collect { onRecorder(it) } }
        viewModelScope.launch { recording.settings.settings.collect { value -> reduce { copy(recordSettings = value) } } }
        reduce { copy(canTranscribe = transcriber.supported()) }
        viewModelScope.launch { transcriber.transcript.collect { value -> reduce { copy(transcript = value) } } }
    }

    override fun onCleared() {
        if (!demo) InCallOverlays.set(false)
        // The words heard are for this call only: gone with the screen.
        transcriber.clear()
        super.onCleared()
    }

    /** Takes the stand-in call away again when the phone has not reported the call after [PendingDial.WAIT_MS]. */
    private fun expirePending() {
        viewModelScope.launch {
            delay(PendingDial.WAIT_MS)
            apply(live)
        }
    }

    private fun dialingNow(number: String) {
        pendingNumber = number.takeIf { it.isNotBlank() } ?: return
        pendingAt = clock()
        expirePending()
        apply(live)
    }

    /** [merged] with the "Calling..." stand-in while a placed call has not shown up yet; the stand-in goes as soon as a real call is there. */
    private fun withStandIn(merged: InCallSnapshot, at: Long): InCallSnapshot {
        val number = pendingNumber ?: return merged
        if (merged.calls.isNotEmpty() || !PendingDial.waiting(pendingAt, at)) {
            pendingNumber = null
            return merged
        }
        return merged.copy(calls = listOf(PendingDial.standIn(number, pendingAt)))
    }

    private fun onRecorder(status: RecorderStatus) {
        bothSides(status)
        val failed = (status as? RecorderStatus.Failed)?.reason?.message
        reduce {
            copy(recorder = status,
                recordedThisCall = recordedThisCall || status is RecorderStatus.Recording, recordNotice = failed ?: recordNotice)
        }
    }

    /**
     * "Record both sides": a recording that only has the microphone moves the call from the earpiece to the speaker, once per call, so the
     * other person is recorded too. Headphones, Bluetooth and a person who goes back to the earpiece afterwards are left alone.
     */
    private fun bothSides(status: RecorderStatus) {
        if (status !is RecorderStatus.Recording || status.source != RecordingSource.YOUR_SIDE || speakerFor == status.callId) return
        if (!recording.settings.settings.value.bothSides) return
        speakerFor = status.callId
        if (live.audio.route == CallAudioRoute.Earpiece) controller.setAudioRoute(CallAudioRoute.Speaker)
    }

    private fun apply(next: InCallSnapshot) {
        live = next
        val at = clock()
        val before = currentState().snapshot
        val real = before.copy(calls = before.calls.filter { it.id != PendingDial.ID })
        val shown = withStandIn(InCallLinger.merge(real, next, at), at)
        reduce { copy(snapshot = shown, now = at, loaded = true).settled() }
        resolvePeople(shown)
        followScreening(shown)
        // The call service follows the calls for a real recording; the demo has no service, so the screen does it.
        if (demo) viewModelScope.launch { recording.coordinator.onSnapshot(shown) }
        when {
            shown.calls.isEmpty() -> emitEffect(Effect.Finish)
            shown.hasLive -> closing?.cancel()
            else -> scheduleClose()
        }
    }

    private fun scheduleClose() {
        closing?.cancel()
        closing = viewModelScope.launch {
            delay(if (currentState().snapshot.primary?.connectedAt?.let { it > 0L } == true) summaryMs else lingerMs)
            if (!live.hasLive) emitEffect(Effect.Finish)
        }
    }

    private fun State.settled(): State = if (panelStillValid()) this else copy(panel = Panel.NONE, typed = "")

    private fun resolvePeople(shown: InCallSnapshot) {
        shown.topLevel.filter { it.isLive && it.number.isNotBlank() && asked.add(it.id) }.forEach { call ->
            if (demo) {
                reduce { copy(contexts = contexts + (call.id to DEMO_CONTEXT)) }
                return@forEach
            }
            viewModelScope.launch {
                val found = runCatching { contacts.findByNumber(call.number) }.getOrNull()
                if (found != null) reduce { copy(people = people + (call.id to Person(found.displayName, found.id, found.hasPhoto))) }
                val full = found?.let { runCatching { contacts.get(it.id) }.getOrNull() }
                val history = runCatching { sources.history(call.number) }.getOrDefault(emptyList())
                val texts = runCatching { sources.latestText(call.number) }.getOrDefault(emptyList())
                val context = CallContextRules.of(full, call.number, history, texts, call.startedAt, clock())
                if (!context.isEmpty) reduce { copy(contexts = contexts + (call.id to context)) }
            }
        }
    }

    override fun handleIntent(intent: Intent) {
        when (intent) {
            is Intent.Tick -> reduce { copy(now = intent.now) }
            is Intent.Answer -> controller.answer(intent.callId)
            is Intent.AnswerFromNotification -> answerIfRinging(intent.callId)
            is Intent.Decline -> controller.reject(intent.callId)
            is Intent.Reply -> reply(intent)
            Intent.Silence -> controller.silenceRinger()
            is Intent.OpenPanel -> reduce { if (copy(panel = intent.panel).panelStillValid()) copy(panel = intent.panel) else this }
            Intent.ClosePanel -> reduce { copy(panel = Panel.NONE, typed = "") }
            is Intent.End -> end(intent.callId)
            is Intent.Dialing -> dialingNow(intent.number)
            else -> handleMore(intent)
        }
    }

    private fun handleMore(intent: Intent) {
        when (intent) {
            Intent.ToggleRecord -> toggleRecord()
            Intent.AcceptRecording -> acceptRecording()
            is Intent.MicrophoneAnswered -> microphoneAnswered(intent.granted)
            is Intent.AnswerAndTranscribe -> answerAndTranscribe(intent.callId)
            is Intent.StartTranscribing -> startTranscribing(intent.callId)
            Intent.StopTranscribing -> {
                screening = null
                transcriber.stop()
            }
            is Intent.AlwaysRecord -> alwaysRecord(intent.number)
            is Intent.CallBack -> SuiteLinks.dial(intent.number)?.let { leaving { navigator.open(it) } }
            is Intent.MessageNumber -> SuiteLinks.message(intent.number)?.let { leaving { navigator.open(it) } }
            is Intent.SaveContact -> leaving { navigator.open(SuiteLink.NewContact(number = intent.number)) }
            is Intent.OpenThread -> leaving { emitEffect(Effect.OpenThread(intent.address)) }
            else -> handleControl(intent)
        }
    }

    private fun toggleRecord() {
        val front = currentState().snapshot.primary ?: return
        if (currentState().recording) {
            viewModelScope.launch { recording.coordinator.stop() }
            return
        }
        reduce { copy(recordNotice = null) }
        when (recording.coordinator.start(front)) {
            RecordDecision.ALLOWED -> Unit
            RecordDecision.NEEDS_CONSENT, RecordDecision.NEEDS_PERMISSION -> reduce { copy(panel = Panel.RECORD_SETUP) }
            RecordDecision.EMERGENCY -> reduce { copy(recordNotice = RecordingCopy.EMERGENCY_NOTE) }
            RecordDecision.NOT_TALKING -> Unit
        }
    }

    private fun acceptRecording() {
        recording.settings.update { it.copy(consented = true, consentVersion = RecordingCopy.CONSENT_VERSION) }
        if (recording.access.micGranted()) startRecording() else emitEffect(Effect.RequestMicrophone)
    }

    private fun startRecording() {
        reduce { copy(panel = Panel.NONE) }
        currentState().snapshot.primary?.let { recording.coordinator.start(it) }
    }

    private fun microphoneAnswered(granted: Boolean) {
        val waiting = screenAfterMic
        screenAfterMic = null
        when {
            waiting != null && granted -> resumeTranscribing(waiting)
            waiting != null -> reduce { copy(transcribeNotice = TranscribeStatus.NO_PERMISSION.message) }
            granted -> startRecording()
            else -> reduce { copy(panel = Panel.NONE, recordNotice = RecordFailure.NO_PERMISSION.message) }
        }
    }

    /**
     * "Transcribe": answers a call that is still ringing on the speaker (the microphone hears the caller from it, as a recording does). Asks
     * for the microphone first when it is missing, and leaves the call ringing meanwhile. Never for an emergency number.
     */
    private fun answerAndTranscribe(callId: String) {
        val call = live.calls.firstOrNull { it.id == callId && it.isRinging } ?: return
        if (!readyToTranscribe(call)) return
        screening = callId
        transcriber.clear()
        answerIfRinging(callId)
        controller.setAudioRoute(CallAudioRoute.Speaker)
    }

    /** The microphone was allowed: carry on with the Transcribe that asked for it, answering first if the call still rings. */
    private fun resumeTranscribing(callId: String) {
        if (live.calls.any { it.id == callId && it.isRinging }) answerAndTranscribe(callId) else startTranscribing(callId)
    }

    /** "Transcribe" on a call already going (placed or answered): the sound moves to the speaker and the words are written down. */
    private fun startTranscribing(callId: String) {
        val call = live.calls.firstOrNull { it.id == callId && it.isLive && !it.isRinging } ?: return
        if (!readyToTranscribe(call)) return
        screening = callId
        transcriber.clear()
        if (live.audio.route != CallAudioRoute.Speaker) controller.setAudioRoute(CallAudioRoute.Speaker)
        followScreening(live)
    }

    /**
     * Whether [call] can be transcribed now; when not, says why (an emergency number, no recogniser on the phone) or asks for the
     * microphone and remembers the call, so the answer continues where it left off.
     */
    private fun readyToTranscribe(call: CallInfo): Boolean {
        reduce { copy(transcribeNotice = null) }
        val refusal = when {
            !TranscriptRules.offered(call.number) -> TranscribeStatus.EMERGENCY
            !demo && !transcriber.available() -> TranscribeStatus.UNSUPPORTED
            else -> null
        }
        if (refusal != null) {
            reduce { copy(transcribeNotice = refusal.message) }
            return false
        }
        if (!demo && !recording.access.micGranted()) {
            screenAfterMic = call.id
            emitEffect(Effect.RequestMicrophone)
            return false
        }
        return true
    }

    /** Starts the recogniser once the screened call talks (on the speaker again: answering can move the sound back), stops it when it ends. */
    private fun followScreening(shown: InCallSnapshot) {
        val id = screening ?: return
        val call = shown.calls.firstOrNull { it.id == id }
        val heard = transcriber.transcript.value
        when {
            call == null || !call.isLive -> {
                screening = null
                transcriber.stop()
            }
            call.isTalking && heard.callId != id -> {
                if (shown.audio.route != CallAudioRoute.Speaker) controller.setAudioRoute(CallAudioRoute.Speaker)
                transcriber.start(id, call.number)
            }
        }
    }

    private fun alwaysRecord(number: String) {
        val key = RecordingRules.key(number)
        if (key.isNotEmpty()) recording.settings.update { it.copy(autoMode = AutoRecordMode.SELECTED, selected = it.selected + key) }
    }

    private fun handleControl(intent: Intent) {
        val front = currentState().snapshot.primary
        when (intent) {
            Intent.ToggleMute -> controller.setMuted(!currentState().snapshot.audio.muted)
            is Intent.ToggleHold -> toggleHold(intent.callId)
            Intent.AddCall -> leaving { controller.addCall() }
            Intent.OpenContacts -> leaving { navigator.openApp(SuiteApps.CONTACTS) }
            Intent.Merge -> InCallRules.mergeTarget(currentState().snapshot)?.let { controller.merge(it.id) }
            Intent.Swap -> InCallRules.swapTarget(currentState().snapshot)?.let { controller.swap(it.id) }
            is Intent.Split -> controller.split(intent.callId)
            is Intent.Key -> pressKey(front, intent.key)
            is Intent.PickRoute -> pickRoute(intent)
            Intent.ToggleSpeaker -> controller.setAudioRoute(AudioRoutes.toggleSpeaker(currentState().snapshot.audio))
            is Intent.ChooseAccount -> controller.chooseAccount(intent.callId, intent.accountId)
            Intent.Close -> emitEffect(Effect.Finish)
            else -> Unit
        }
    }

    /** Hands over to another app: the lock screen is asked to open first (a call answered on the lock screen stays behind it until now). */
    private inline fun leaving(block: () -> Unit) {
        emitEffect(Effect.Unlock)
        block()
    }

    /** Ends [callId]; the "Calling..." stand-in has no phone call yet, so ending it only closes the screen. */
    private fun end(callId: String) {
        if (callId == PendingDial.ID) {
            pendingNumber = null
            emitEffect(Effect.Finish)
        } else {
            controller.hangUp(callId)
        }
    }

    private fun answerIfRinging(callId: String) {
        if (live.calls.any { it.id == callId && it.isRinging }) controller.answer(callId)
    }

    private fun reply(intent: Intent.Reply) {
        val text = QuickReplies.clean(intent.text)
        reduce { copy(panel = Panel.NONE) }
        if (text == null) controller.reject(intent.callId) else controller.rejectWithMessage(intent.callId, text)
    }

    private fun toggleHold(callId: String) {
        val call = live.calls.firstOrNull { it.id == callId } ?: return
        if (call.state == CallState.Holding) controller.unhold(callId) else controller.hold(callId)
    }

    private fun pressKey(front: CallInfo?, key: Char) {
        if (front == null || !Dtmf.isValid(key)) return
        reduce { copy(typed = Dtmf.append(typed, key)) }
        controller.playDtmf(front.id, key)
        viewModelScope.launch {
            delay(toneMs)
            controller.stopDtmf(front.id)
        }
    }

    private fun pickRoute(intent: Intent.PickRoute) {
        controller.setAudioRoute(intent.route)
        reduce { copy(panel = Panel.NONE) }
    }

    class Factory(
        private val repository: InCallRepository,
        private val controller: CallController,
        private val contacts: ContactsReader,
        private val navigator: SuiteNavigator,
        private val demo: Boolean,
        private val clock: () -> Long,
        private val recording: RecordingParts = RecordingParts.none(),
        private val sources: CallContextSources = NoCallContextSources,
        private val dialing: String? = null,
        private val transcriber: CallTranscriber = NoCallTranscriber
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T = InCallViewModel(
            repository, controller, contacts, navigator, demo, clock, recording = recording, sources = sources,
            summaryMs = SUMMARY_MS, dialing = dialing, transcriber = transcriber
        ) as T
    }

    private companion object {
        const val DTMF_TONE_MS = 150L

        /** An answered call keeps its summary (duration, Call back, Message) this long, unless the person closes it. */
        const val SUMMARY_MS = 4_000L
        val DEMO_CONTEXT = CallContext(
            organisation = "Demo Studio", label = "Mobile", lastSpoke = "Last spoke 2 days ago",
            related = RelatedMessage("demo", "Running late, see you at 6?", 0L)
        )
    }
}
