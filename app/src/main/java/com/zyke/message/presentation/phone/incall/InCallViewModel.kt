package com.zyke.message.presentation.phone.incall

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.CreationExtras
import com.zyke.message.domain.contacts.ContactsReader
import com.zyke.message.domain.phone.incall.AudioRoutes
import com.zyke.message.domain.phone.incall.CallController
import com.zyke.message.domain.phone.incall.CallInfo
import com.zyke.message.domain.phone.incall.CallState
import com.zyke.message.domain.phone.incall.Dtmf
import com.zyke.message.domain.phone.incall.InCallLinger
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
class InCallViewModel(
    private val repository: InCallRepository,
    private val controller: CallController,
    private val contacts: ContactsReader,
    private val navigator: SuiteNavigator,
    private val demo: Boolean,
    private val clock: () -> Long,
    private val lingerMs: Long = InCallRules.ENDED_LINGER_MS,
    private val toneMs: Long = DTMF_TONE_MS
) : MviViewModel<State, Intent, Effect>(State(demo = demo)) {
    private var live = InCallSnapshot()
    private var closing: Job? = null

    init {
        apply(repository.snapshot.value)
        viewModelScope.launch { repository.snapshot.collect { apply(it) } }
    }

    private fun apply(next: InCallSnapshot) {
        live = next
        val at = clock()
        val shown = InCallLinger.merge(currentState().snapshot, next, at)
        reduce { copy(snapshot = shown, now = at, loaded = true).settled() }
        resolvePeople(shown)
        when {
            shown.calls.isEmpty() -> emitEffect(Effect.Finish)
            shown.hasLive -> closing?.cancel()
            else -> scheduleClose()
        }
    }

    private fun scheduleClose() {
        closing?.cancel()
        closing = viewModelScope.launch {
            delay(lingerMs)
            if (!live.hasLive) emitEffect(Effect.Finish)
        }
    }

    private fun State.settled(): State = if (panelStillValid()) this else copy(panel = Panel.NONE, typed = "")

    private fun resolvePeople(shown: InCallSnapshot) {
        if (demo) return
        shown.topLevel.filter { it.isLive && it.number.isNotBlank() && it.id !in currentState().people }.forEach { call ->
            viewModelScope.launch {
                runCatching { contacts.findByNumber(call.number) }.getOrNull()?.let { found ->
                    reduce { copy(people = people + (call.id to Person(found.displayName, found.id, found.hasPhoto))) }
                }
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
            is Intent.End -> controller.hangUp(intent.callId)
            else -> handleControl(intent)
        }
    }

    private fun handleControl(intent: Intent) {
        val front = currentState().snapshot.primary
        when (intent) {
            Intent.ToggleMute -> controller.setMuted(!currentState().snapshot.audio.muted)
            is Intent.ToggleHold -> toggleHold(intent.callId)
            Intent.AddCall -> controller.addCall()
            Intent.OpenContacts -> navigator.openApp(SuiteApps.CONTACTS)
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
        private val clock: () -> Long
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T =
            InCallViewModel(repository, controller, contacts, navigator, demo, clock) as T
    }

    private companion object {
        const val DTMF_TONE_MS = 150L
    }
}
