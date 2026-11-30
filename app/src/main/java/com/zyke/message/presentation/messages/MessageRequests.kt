package com.zyke.message.presentation.messages

import android.content.Intent
import androidx.compose.runtime.mutableStateOf
import com.zyke.message.domain.conversation.SenderKey
import com.zyke.message.domain.messaging.MessageLinks
import com.zyke.message.domain.messaging.SmsComposer

/**
 * How a notification's tap opens a conversation: MainActivity puts the conversation's key here from the incoming intent and the Messages
 * screen takes it once. The address is checked before it is used (it comes from an intent), and it only chooses which conversation to show.
 */
object MessageRequests {
    val pendingThreadKey = mutableStateOf<String?>(null)

    fun fromIntent(intent: Intent?) {
        val address = intent?.getStringExtra(MessageLinks.EXTRA_THREAD_ADDRESS)?.take(MAX_ADDRESS) ?: return
        if (SmsComposer.normaliseRecipient(address) == null) return
        pendingThreadKey.value = SenderKey.of(address)
    }

    private const val MAX_ADDRESS = 64
}
