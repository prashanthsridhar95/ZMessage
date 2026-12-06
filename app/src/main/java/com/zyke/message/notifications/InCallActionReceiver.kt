package com.zyke.message.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.zyke.message.domain.diag.AppLog
import com.zyke.message.domain.phone.incall.AppInCall
import com.zyke.message.domain.phone.incall.AudioRoutes
import com.zyke.message.domain.phone.incall.InCallIntents

/**
 * The Decline, Hang up, Mute and Speaker buttons of the call notifications. Not exported: only this app's own notification can send it. It acts on the one call
 * id in the intent, and only through the call controller, which does nothing for a call the phone no longer has.
 */
class InCallActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getStringExtra(InCallIntents.EXTRA_CALL_ID).orEmpty()
        if (id.isEmpty()) return
        try {
            when (intent.action) {
                InCallIntents.ACTION_DECLINE -> AppInCall.controller.reject(id)
                InCallIntents.ACTION_HANG_UP -> AppInCall.controller.hangUp(id)
                // The toggles read the sound as it is at the tap, so a change made on the call screen meanwhile is not undone.
                InCallIntents.ACTION_MUTE -> AppInCall.controller.setMuted(!sound().muted)
                InCallIntents.ACTION_SPEAKER -> AppInCall.controller.setAudioRoute(AudioRoutes.toggleSpeaker(sound()))
                else -> Unit
            }
        } catch (ignored: Exception) {
            AppLog.e("incall", "notification action failed: ${ignored.javaClass.simpleName}")
        }
    }

    private fun sound() = AppInCall.repository.snapshot.value.audio
}
