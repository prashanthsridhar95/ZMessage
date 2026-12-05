package com.zyke.message.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.telecom.TelecomManager
import com.zyke.message.ZykeMessagesApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Android's hand-over of the missed-call notification to the default phone app (`ACTION_SHOW_MISSED_CALLS_NOTIFICATION`, sent by the phone
 * after it logs a missed call, and again at start-up). Declaring it is what makes Android stop posting its own plain notification and let
 * Zyke Phone post one with the contact's photo. Exported because the phone's call service must reach it, like the AOSP dialer's receiver;
 * the broadcast's extras are not trusted: [MissedCallNotifier] reads the call log itself. Only while Zyke Phone is the default phone app does
 * Android send it.
 */
class MissedCallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != TelecomManager.ACTION_SHOW_MISSED_CALLS_NOTIFICATION) return
        val app = context.applicationContext as? ZykeMessagesApplication ?: return
        val pending = goAsync()
        scope.launch {
            try {
                runCatching { MissedCallNotifier.refresh(app, app.container.callLog) }
            } finally {
                pending.finish()
            }
        }
    }

    private companion object {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }
}
