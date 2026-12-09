package com.zyke.message.presentation.messaging

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.CreationExtras
import com.zyke.message.domain.messaging.ComposeDraft
import com.zyke.message.domain.messaging.DeleteMessagesUseCase
import com.zyke.message.domain.messaging.SendResult
import com.zyke.message.domain.messaging.SendSmsUseCase
import com.zyke.message.domain.messaging.SmsComposer
import com.zyke.message.domain.messaging.SmsRole
import com.zyke.message.presentation.messaging.ComposerContract.Effect
import com.zyke.message.presentation.messaging.ComposerContract.Intent
import com.zyke.message.presentation.messaging.ComposerContract.Mode
import com.zyke.message.presentation.messaging.ComposerContract.State
import com.zyke.message.presentation.mvi.MviViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Writes and sends texts. It sends only when the person presses Send (or Retry) and only while Zyke is the default messaging app; the use
 * case checks the draft, the role and Demo mode again. It keeps no message text anywhere but in its state and never logs it.
 */
class ComposerViewModel(
    private val send: SendSmsUseCase,
    private val delete: DeleteMessagesUseCase,
    private val role: SmsRole,
    demo: Boolean,
    private val io: CoroutineDispatcher = Dispatchers.IO
) : MviViewModel<State, Intent, Effect>(State(demo = demo, isDefault = role.isDefault())) {

    override fun handleIntent(intent: Intent) {
        when (intent) {
            is Intent.OpenThread -> reduce { opened(Mode.THREAD, intent.address, ComposeDraft.EMPTY, role.isDefault()) }
            Intent.CloseThread -> if (currentState().mode == Mode.THREAD) reduce { closed() }
            is Intent.OpenNew -> reduce { opened(Mode.NEW, "", intent.draft, role.isDefault()) }
            Intent.CloseNew -> if (currentState().mode == Mode.NEW) reduce { closed() }
            is Intent.RecipientChanged -> reduce { withRecipient(intent.text) }
            is Intent.BodyChanged -> reduce { withBody(intent.text) }
            is Intent.Dictated -> reduce {
                val said = intent.text
                if (said == null) copy(notice = "This phone has no speech-to-text") else withDictation(said).copy(spoken = said.trim())
            }
            is Intent.UseReply -> reduce { withBody(intent.text).copy(spoken = null) }
            is Intent.UseTidy -> reduce { withBody(body.replace(intent.spoken, intent.text)).copy(spoken = null) }
            Intent.Send -> sendDraft()
            is Intent.PermissionResult ->
                if (intent.granted) sendDraft() else reduce { copy(sending = false, notice = "Zyke needs permission to send texts") }
            is Intent.Retry -> retry(intent)
            is Intent.DeleteSent -> viewModelScope.launch { withContext(io) { delete.messages(listOf(intent.rowId)) } }
            Intent.PickContact -> emitEffect(Effect.LaunchContactPicker)
            is Intent.ContactPicked -> reduce { withRecipient(SmsComposer.normaliseRecipient(intent.number)?.number ?: intent.number) }
            Intent.Refresh -> reduce { copy(isDefault = role.isDefault()) }
            Intent.MakeDefault -> emitEffect(Effect.OpenDefaultPage)
            is Intent.Copy -> emitEffect(Effect.CopyToClipboard(intent.text))
            is Intent.Share -> emitEffect(Effect.ShareText(intent.text))
            is Intent.Forward -> reduce { opened(Mode.NEW, "", ComposeDraft("", intent.text), role.isDefault()) }
        }
    }

    private fun sendDraft() {
        val draft = currentState()
        if (draft.sending) return
        if (!draft.isDefault && !role.isDefault()) {
            emitEffect(Effect.OpenDefaultPage)
            return
        }
        reduce { copy(sending = true, isDefault = role.isDefault(), problem = null, notice = null) }
        viewModelScope.launch {
            val result = withContext(io) { send(draft.target, draft.body) }
            when (result) {
                is SendResult.Queued -> {
                    reduce { copy(sending = false, body = "", recipient = if (mode == Mode.NEW) "" else recipient) }
                    if (draft.mode == Mode.NEW) {
                        reduce { closed() }
                        emitEffect(Effect.Message("Sending your message"))
                    }
                }
                is SendResult.Refused -> reduce { copy(sending = false, problem = result.problem) }
                SendResult.NotDefault -> {
                    reduce { copy(sending = false, isDefault = false) }
                    emitEffect(Effect.OpenDefaultPage)
                }
                SendResult.NoPermission -> {
                    reduce { copy(sending = false) }
                    emitEffect(Effect.AskSendPermission)
                }
                SendResult.DemoMode -> reduce { copy(sending = false, notice = "Demo mode: nothing is sent") }
                SendResult.Failed -> reduce { copy(sending = false, notice = "Could not send. Try again") }
            }
        }
    }

    private fun retry(intent: Intent.Retry) {
        viewModelScope.launch {
            val result = withContext(io) { send(intent.address, intent.body) }
            if (result is SendResult.Queued) withContext(io) { delete.messages(listOf(intent.rowId)) }
            else emitEffect(Effect.Message("Could not send. Try again"))
        }
    }

    class Factory(
        private val send: SendSmsUseCase,
        private val delete: DeleteMessagesUseCase,
        private val role: SmsRole,
        private val demo: Boolean
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T = ComposerViewModel(send, delete, role, demo) as T
    }
}
