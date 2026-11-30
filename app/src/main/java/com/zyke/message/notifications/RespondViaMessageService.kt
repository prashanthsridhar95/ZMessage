package com.zyke.message.notifications

import android.app.Service
import android.content.Intent
import android.os.IBinder
import android.telephony.TelephonyManager
import com.zyke.message.ZykeMessagesApplication
import com.zyke.message.domain.messaging.SmsIntents
import kotlin.concurrent.thread

/**
 * "Reply by message": the phone app's decline-with-a-message sends a short text through the default messaging app. Only the system may start
 * this service (SEND_RESPOND_VIA_MESSAGE), and it is useful only while Zyke is the default. It sends the text of the request to the one number
 * in the request's address and nowhere else; with no number or no text it does nothing. The number and the text are checked like any text
 * ([SmsIntents], then the send use case). Nothing here is logged.
 */
class RespondViaMessageService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action != TelephonyManager.ACTION_RESPOND_VIA_MESSAGE) {
            stopSelf(startId)
            return START_NOT_STICKY
        }
        val number = SmsIntents.parse(intent.data?.toString(), null).recipient.substringBefore(',').trim()
        val text = SmsIntents.clean(intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty()).trim()
        if (number.isEmpty() || text.isEmpty()) {
            stopSelf(startId)
            return START_NOT_STICKY
        }
        val container = (applicationContext as ZykeMessagesApplication).container
        thread(name = "respond-via-message") {
            try {
                container.sendSms(number, text)
            } finally {
                stopSelf(startId)
            }
        }
        return START_NOT_STICKY
    }
}
