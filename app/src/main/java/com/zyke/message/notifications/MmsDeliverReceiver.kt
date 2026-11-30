package com.zyke.message.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import com.zyke.message.ZykeMessagesApplication
import com.zyke.message.data.demo.DemoMode
import com.zyke.message.domain.messaging.PlaceholderTexts
import com.zyke.message.domain.messaging.RecentKeys
import kotlin.concurrent.thread

/**
 * The system's WAP_PUSH_DELIVER broadcast: the announcement of a picture or group message (MMS), sent to the default messaging app only.
 * Phase 1 of the default-app support cannot open these: this receiver does not read the message, does not download it and keeps nothing of
 * it. It only records a plain-text placeholder row ("Picture or group message received. Zyke cannot open these yet.") in the phone's inbox,
 * counts it for the warning on the Default messaging app page, and posts a notification, so a picture is never lost silently. The sender is
 * not known without reading the push message, so the placeholder is filed under "Picture message". Exported because the phone's
 * telephony service must reach it; BROADCAST_WAP_PUSH lets nothing else send to it.
 */
class MmsDeliverReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.WAP_PUSH_DELIVER_ACTION || DemoMode.active) return
        if (intent.type != MMS_TYPE) return
        val push = intent.getByteArrayExtra("data")
        if (push != null && !seen.firstTime("mms|" + push.contentHashCode())) return
        val container = (context.applicationContext as ZykeMessagesApplication).container
        val pending = goAsync()
        thread(name = "mms-placeholder") {
            try {
                if (container.smsWriter.isDefault()) {
                    container.smsWriter.insertPlaceholder(PLACEHOLDER_ADDRESS, PlaceholderTexts.PICTURE_RECEIVED, System.currentTimeMillis())
                    container.messagingSettings.notePictureReceived()
                    MessageNotifier.postPicturePlaceholder(context)
                }
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val MMS_TYPE = "application/vnd.wap.mms-message"
        const val PLACEHOLDER_ADDRESS = "Picture message"
        private val seen = RecentKeys()
    }
}
