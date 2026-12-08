package com.zyke.message.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.telephony.TelephonyManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.zyke.message.R
import com.zyke.message.domain.phone.VoicemailForwarding
import com.zyke.message.domain.phone.VoicemailText
import com.zyke.message.presentation.phone.VoicemailNumbers

/**
 * Android's hand-over of the voicemail notification to the default phone app (`ACTION_SHOW_VOICEMAIL_NOTIFICATION`, sent when the carrier
 * says a voicemail is waiting, and with a count of 0 when none is). Exported because the phone's telephony service must reach it, like the
 * AOSP dialer's receiver. Only the count is read from the broadcast; the number to call is the phone's own voicemail number (or the one
 * typed in Zyke Phone's settings), never one the broadcast names.
 */
class VoicemailReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != TelephonyManager.ACTION_SHOW_VOICEMAIL_NOTIFICATION) return
        val count = intent.getIntExtra(TelephonyManager.EXTRA_NOTIFICATION_COUNT, -1)
        val app = context.applicationContext ?: context
        if (count == 0) VoicemailNotifier.cancel(app) else VoicemailNotifier.show(app, count)
    }
}

internal object VoicemailNotifier {
    private const val CHANNEL = "voicemail"
    private const val ID = 7104
    private const val REQ_CALL = 31
    private const val FLAGS = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE

    fun show(app: Context, count: Int) {
        channel(app)
        val number = VoicemailForwarding.clean(VoicemailNumbers.current(app))
        val builder = NotificationCompat.Builder(app, CHANNEL)
            .setSmallIcon(R.drawable.ic_phone_call_24)
            .setContentTitle(VoicemailText.title(count))
            .setContentText(VoicemailText.TEXT)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setAutoCancel(true)
        if (count > 1) builder.setNumber(count)
        // Like Call back on a missed call: the dial pad opens with the voicemail number typed, one tap from the call (never placed from here).
        number?.let {
            val dial = PendingIntent.getActivity(app, REQ_CALL, dialPad(app, it), FLAGS)
            builder.setContentIntent(dial).addAction(R.drawable.ic_phone_call_24, "Call voicemail", dial)
        }
        try {
            NotificationManagerCompat.from(app).notify(ID, builder.build())
        } catch (ignored: SecurityException) {
            // Notifications are off for the app.
        }
    }

    fun cancel(app: Context) = NotificationManagerCompat.from(app).cancel(ID)

    private fun dialPad(app: Context, number: String): Intent =
        Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", number, null)).setPackage(app.packageName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    private fun channel(app: Context) {
        val manager = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, "Voicemail", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Your carrier has a voicemail for you, with Call voicemail"
                lockscreenVisibility = android.app.Notification.VISIBILITY_PRIVATE
            }
        )
    }
}
