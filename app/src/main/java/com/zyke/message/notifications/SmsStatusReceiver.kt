package com.zyke.message.notifications

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.telephony.SmsMessage
import com.zyke.message.ZykeMessagesApplication
import com.zyke.message.data.sms.SmsStatusKeys
import com.zyke.message.domain.messaging.SendState
import kotlin.concurrent.thread

/**
 * The phone's "sent" and "delivered" reports for a text written in Zyke. Not exported: only Zyke's own PendingIntents reach it. It moves the
 * provider row of that text to sent, delivered or failed (the writer does nothing unless Zyke is the default app) and the thread shows the
 * new state. A long text is several parts; the last part's report decides, a failed part fails the whole text.
 */
class SmsStatusReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        if (action != SmsStatusKeys.ACTION_SENT && action != SmsStatusKeys.ACTION_DELIVERED) return
        val row = intent.getLongExtra(SmsStatusKeys.EXTRA_ROW, 0L)
        if (row <= 0L) return
        val last = intent.getBooleanExtra(SmsStatusKeys.EXTRA_LAST_PART, true)
        val ok = resultCode == Activity.RESULT_OK
        val state = when {
            action == SmsStatusKeys.ACTION_SENT && !ok -> SendState.FAILED
            action == SmsStatusKeys.ACTION_SENT && last -> SendState.SENT
            action == SmsStatusKeys.ACTION_DELIVERED && last && delivered(intent) -> SendState.DELIVERED
            else -> return
        }
        val writer = (context.applicationContext as ZykeMessagesApplication).container.smsWriter
        val pending = goAsync()
        thread(name = "sms-status") {
            try { writer.updateOutgoing(row, state) } finally { pending.finish() }
        }
    }

    /** A delivery report whose own status says the text reached the phone (status 0); an unreadable one counts as delivered. */
    private fun delivered(intent: Intent): Boolean {
        val pdu = intent.getByteArrayExtra("pdu") ?: return true
        val format = intent.getStringExtra("format")
        return runCatching { SmsMessage.createFromPdu(pdu, format)?.status == 0 }.getOrDefault(true)
    }
}
