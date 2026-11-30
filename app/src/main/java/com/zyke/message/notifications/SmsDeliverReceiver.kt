package com.zyke.message.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * The system's SMS_DELIVER broadcast: sent to the default messaging app only, so it reaches Zyke only after the person made Zyke the default
 * (Settings, Messages, Default messaging app). Exported because the phone's telephony service must reach it, and guarded by BROADCAST_SMS so
 * no other app can. It is thin: [IncomingTexts] stores the text in the phone's inbox, announces it and runs the same live pipeline as
 * [SmsReceiver].
 */
class SmsDeliverReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        IncomingTexts.handle(context, intent, delivered = true, pending = goAsync())
    }
}
