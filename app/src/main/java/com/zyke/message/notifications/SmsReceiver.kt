package com.zyke.message.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Hears about each new text while another app is the default messaging app (SMS_RECEIVED), only after the person turned on live alerts, code
 * sharing or "Remember where I spend" (the receiver is disabled until then). It stores nothing: it reads the text in memory, and if it is a
 * code or a card bill it posts a button notification. When the person set up "Share codes with trusted people", a login code from an allowed
 * service is also sent on by SMS to the chosen people ([CodeSharer]: the code and the service name only, never the message). With "Remember
 * where I spend" on, a purchase text also gets one quick location fix ([com.zyke.message.data.places.PlaceCapturer]), kept only on this phone.
 * The messaging app remains the default and keeps handling the message itself. All of it is [IncomingTexts], shared with [SmsDeliverReceiver].
 */
class SmsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        IncomingTexts.handle(context, intent, delivered = false, pending = goAsync())
    }
}
