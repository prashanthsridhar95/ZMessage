package com.zyke.message.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.RemoteInput
import com.zyke.message.ZykeMessagesApplication
import com.zyke.message.domain.messaging.SendResult
import com.zyke.message.domain.messaging.SmsComposer
import com.zyke.message.domain.messaging.SmsIntents
import kotlin.concurrent.thread

/**
 * The Reply and Mark as read buttons of a message notification. Not exported: only the notification's own PendingIntents reach it. A reply
 * goes only to the number the notification was posted for (checked again here) and only with the words the person typed into the
 * notification's reply box; with nothing typed nothing is sent.
 */
class MessageActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val address = intent.getStringExtra(MessageNotifier.EXTRA_ADDRESS)?.take(MAX_ADDRESS) ?: return
        if (SmsComposer.normaliseRecipient(address) == null) return
        val id = intent.getIntExtra(MessageNotifier.EXTRA_NOTIFICATION_ID, 0)
        val container = (context.applicationContext as ZykeMessagesApplication).container
        when (intent.action) {
            MessageNotifier.ACTION_MARK_READ -> {
                val pending = goAsync()
                thread(name = "mark-read") {
                    try {
                        container.markThreadRead(address)
                        MessageNotifier.cancel(context, id)
                    } finally {
                        pending.finish()
                    }
                }
            }
            MessageNotifier.ACTION_REPLY -> {
                val typed = RemoteInput.getResultsFromIntent(intent)?.getCharSequence(MessageNotifier.KEY_REPLY)?.toString()
                val text = SmsIntents.clean(typed.orEmpty()).trim()
                if (text.isEmpty()) return
                val pending = goAsync()
                thread(name = "notification-reply") {
                    try {
                        val result = container.sendSms(address, text)
                        MessageNotifier.noteReply(context, container, id, address, text, result is SendResult.Queued)
                    } finally {
                        pending.finish()
                    }
                }
            }
        }
    }

    private companion object {
        const val MAX_ADDRESS = 64
    }
}
