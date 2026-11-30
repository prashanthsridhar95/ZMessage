package com.zyke.message.presentation.messages

import android.content.Intent
import androidx.compose.runtime.mutableStateOf
import com.zyke.message.domain.conversation.SenderKey
import com.zyke.message.domain.messaging.ComposeDraft
import com.zyke.message.domain.messaging.MessageLinks
import com.zyke.message.domain.messaging.SmsIntents
import com.zyke.message.domain.messaging.SmsComposer

/**
 * How a notification's tap opens a conversation: MainActivity puts the conversation's key here from the incoming intent and the Messages
 * screen takes it once. The address is checked before it is used (it comes from an intent), and it only chooses which conversation to show.
 */
object MessageRequests {
    val pendingThreadKey = mutableStateOf<String?>(null)

    /** The number and text an sms:/smsto: link asked to start a message with; opens the composer, never sends. */
    val pendingDraft = mutableStateOf<ComposeDraft?>(null)

    fun fromIntent(intent: Intent?) {
        if (intent != null && intent.action == MessageLinks.ACTION_COMPOSE) {
            val to = SmsComposer.splitRecipients(intent.getStringExtra(MessageLinks.EXTRA_COMPOSE_TO).orEmpty().take(MAX_TO)).recipients.joinToString(", ") { it.number }
            val body = SmsIntents.clean(intent.getStringExtra(MessageLinks.EXTRA_COMPOSE_BODY).orEmpty())
            pendingDraft.value = ComposeDraft(to, body)
            return
        }
        val address = intent?.getStringExtra(MessageLinks.EXTRA_THREAD_ADDRESS)?.take(MAX_ADDRESS) ?: return
        if (SmsComposer.normaliseRecipient(address) == null) return
        pendingThreadKey.value = SenderKey.of(address)
    }

    private const val MAX_ADDRESS = 64
    private const val MAX_TO = 400
}
