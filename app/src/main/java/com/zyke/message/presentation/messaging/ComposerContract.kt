package com.zyke.message.presentation.messaging

import com.zyke.message.domain.messaging.ComposeDraft
import com.zyke.message.domain.messaging.SendProblem
import com.zyke.message.domain.messaging.SmsComposer

/** The composer: the box under a conversation and the "New message" page. One draft at a time. */
object ComposerContract {
    enum class Mode { CLOSED, THREAD, NEW }

    data class State(
        val mode: Mode = Mode.CLOSED,
        /** The number or sender id of the open conversation (Mode.THREAD). */
        val address: String = "",
        /** What was typed as the recipient (Mode.NEW). */
        val recipient: String = "",
        val body: String = "",
        /** Zyke is the default messaging app, so it may send. */
        val isDefault: Boolean = false,
        val demo: Boolean = false,
        val sending: Boolean = false,
        val problem: SendProblem? = null,
        val notice: String? = null,
        /** The words last dictated into the draft, while they are still in it: the AI can offer them tidied. */
        val spoken: String? = null
    ) {
        /** Who the draft goes to. */
        val target: String get() = if (mode == Mode.THREAD) address else recipient
        val counter: String get() = SmsComposer.counterLabel(body)
        val canSend: Boolean get() = isDefault && !demo && !sending && body.isNotBlank() && target.isNotBlank()
        val newMessageOpen: Boolean get() = mode == Mode.NEW
        /** Zyke may write here: it is the default messaging app and not in Demo mode. */
        val canSendHere: Boolean get() = isDefault && !demo
    }

    sealed interface Intent {
        data class OpenThread(val address: String) : Intent
        data object CloseThread : Intent
        data class OpenNew(val draft: ComposeDraft = ComposeDraft.EMPTY) : Intent
        data object CloseNew : Intent
        data class RecipientChanged(val text: String) : Intent
        data class BodyChanged(val text: String) : Intent
        /** What the phone's speech-to-text heard, added to the draft; null when the phone has no speech-to-text. */
        data class Dictated(val text: String?) : Intent
        /** A reply idea was tapped: it becomes the draft, to edit and send. */
        data class UseReply(val text: String) : Intent
        /** A tidied version of the dictated words was tapped: it takes their place in the draft. */
        data class UseTidy(val spoken: String, val text: String) : Intent
        data object Send : Intent
        /** The SEND_SMS permission answer, after [Effect.AskSendPermission]. */
        data class PermissionResult(val granted: Boolean) : Intent
        /** "Not sent. Tap to retry": sends the same words again and removes the failed row when the new one is queued. */
        data class Retry(val rowId: Long, val address: String, val body: String) : Intent
        data class DeleteSent(val rowId: Long) : Intent
        data object PickContact : Intent
        data class ContactPicked(val number: String) : Intent
        /** The screen came back to the front: Zyke may have become (or stopped being) the default app. */
        data object Refresh : Intent
        data object MakeDefault : Intent
        data class Copy(val text: String) : Intent
        data class Share(val text: String) : Intent
        /** Opens the New message page with this text as the draft. */
        data class Forward(val text: String) : Intent
    }

    sealed interface Effect {
        data object LaunchContactPicker : Effect
        data object AskSendPermission : Effect
        /** Open Settings on the Default messaging app page. */
        data object OpenDefaultPage : Effect
        data class CopyToClipboard(val text: String) : Effect
        data class ShareText(val text: String) : Effect
        data class Message(val text: String) : Effect
    }
}

/** The pure steps of the draft, so they are tested without a screen. */
internal fun ComposerContract.State.withBody(text: String): ComposerContract.State =
    copy(body = text.take(SmsComposer.MAX_CHARS), problem = null, notice = null)

/** Dictated words go after what is already typed, with one space between. */
internal fun ComposerContract.State.withDictation(text: String): ComposerContract.State =
    withBody(if (body.isBlank()) text else body.trimEnd() + " " + text)

internal fun ComposerContract.State.withRecipient(text: String): ComposerContract.State =
    copy(recipient = text.take(MAX_RECIPIENT_FIELD), problem = null, notice = null)

internal fun ComposerContract.State.opened(mode: ComposerContract.Mode, address: String, draft: ComposeDraft, isDefault: Boolean): ComposerContract.State =
    copy(mode = mode, address = address, recipient = draft.recipient, body = draft.body, isDefault = isDefault, sending = false, problem = null, notice = null)

internal fun ComposerContract.State.closed(): ComposerContract.State = copy(mode = ComposerContract.Mode.CLOSED, address = "", recipient = "", body = "", sending = false, problem = null, notice = null)

private const val MAX_RECIPIENT_FIELD = 200

/** What the AI can offer to tidy: the dictated words, only while the draft still holds them as spoken. */
internal val ComposerContract.State.tidyable: String? get() = spoken?.takeIf { it.isNotBlank() && it in body }
