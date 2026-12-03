package com.zyke.message.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.Person
import com.zyke.message.R
import com.zyke.message.domain.phone.incall.CallInfo
import com.zyke.message.domain.phone.incall.CallState
import com.zyke.message.domain.phone.incall.CallText
import com.zyke.message.domain.phone.incall.InCallIntents
import com.zyke.message.domain.phone.incall.InCallNotificationPlan
import com.zyke.message.domain.phone.incall.InCallNotificationText

/**
 * The two call notifications, thin: the words come from [InCallNotificationText] and which ones exist from the domain's plan. An incoming call
 * is a high-importance notification with Answer and Decline and a full-screen intent that opens the in-call screen when the phone is locked
 * (Android shows it as a heads-up while the phone is in use); an ongoing call has Hang up and a running timer. Both use the call style from
 * Android 12 and a plain one before, or when Android refuses the call style for a notification that is neither a foreground service nor a
 * full-screen one. A notification is posted only for a call the phone reports, and never carries more than the name and the state. The
 * ringing one is not marked ongoing, so it is bridged to a paired watch (Wear OS) like Google's.
 */
internal class InCallNotifier(context: Context) {
    private val app: Context = context.applicationContext ?: context
    private val manager = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    init {
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_INCOMING, "Incoming calls", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "The call that is ringing, with Answer and Decline"
                // The phone's own ringer rings; the notification must not ring a second time.
                setSound(null, null)
                enableVibration(false)
                setShowBadge(false)
                lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
            }
        )
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ONGOING, "Ongoing calls", NotificationManager.IMPORTANCE_LOW).apply {
                description = "The call you are on, with Hang up"
                setShowBadge(false)
                lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
            }
        )
    }

    fun update(plan: InCallNotificationPlan) {
        show(ID_INCOMING, plan.incoming) { incoming(it, plan.incomingWaiting) }
        show(ID_ONGOING, plan.ongoing) { ongoing(it) }
    }

    fun cancelAll() {
        manager.cancel(ID_INCOMING)
        manager.cancel(ID_ONGOING)
    }

    private fun show(id: Int, call: CallInfo?, build: (CallInfo) -> android.app.Notification) {
        if (call == null) {
            manager.cancel(id)
            return
        }
        try {
            manager.notify(id, build(call))
        } catch (ignored: SecurityException) {
            // Notifications are off for the app: the call is still on the phone's own ringer and the person can open the screen from the launcher.
        }
    }

    private fun incoming(call: CallInfo, waiting: Boolean): android.app.Notification {
        val text = InCallNotificationText.forCall(call, waiting)
        val open = screen(REQ_OPEN_INCOMING, call, answer = false)
        val answer = screen(REQ_ANSWER, call, answer = true)
        val decline = action(REQ_DECLINE, InCallIntents.ACTION_DECLINE, call)
        // Not "ongoing": a paired watch does not get ongoing notifications from the phone, and the ringing call must reach it (Answer and
        // Decline included). It still cannot be lost: it is replaced on every change and removed only when the call stops ringing.
        val builder = base(CHANNEL_INCOMING, text.title, text.text, open, ongoing = false)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setOnlyAlertOnce(true)
            .setLocalOnly(false)
        if (canUseFullScreen()) builder.setFullScreenIntent(open, true)
        val style = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            NotificationCompat.CallStyle.forIncomingCall(person(call), decline, answer)
        } else {
            builder.addAction(R.drawable.ic_incall_end_24, text.declineLabel, decline)
            builder.addAction(R.drawable.ic_phone_call_24, text.answerLabel, answer)
            null
        }
        return finish(builder, style)
    }

    private fun ongoing(call: CallInfo): android.app.Notification {
        val text = InCallNotificationText.forCall(call, waiting = false)
        val open = screen(REQ_OPEN_ONGOING, call, answer = false)
        val hangUp = action(REQ_HANG_UP, InCallIntents.ACTION_HANG_UP, call)
        val builder = base(CHANNEL_ONGOING, text.title, text.text, open).setPriority(NotificationCompat.PRIORITY_LOW)
        if (call.state == CallState.Active && call.connectedAt > 0L) {
            builder.setUsesChronometer(true).setWhen(call.connectedAt).setShowWhen(true)
        } else {
            builder.setShowWhen(false)
        }
        val style = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            NotificationCompat.CallStyle.forOngoingCall(person(call), hangUp)
        } else {
            builder.addAction(R.drawable.ic_incall_end_24, text.hangUpLabel, hangUp)
            null
        }
        return finish(builder, style)
    }

    private fun base(channel: String, title: String, text: String, open: PendingIntent, ongoing: Boolean = true) =
        NotificationCompat.Builder(app, channel)
            .setSmallIcon(R.drawable.ic_phone_call_24)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(open)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setOngoing(ongoing)
            .setAutoCancel(false)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)

    /** Builds with the call style when there is one; Android 14 refuses it for some notifications, and then the plain one is what the person gets. */
    private fun finish(builder: NotificationCompat.Builder, style: NotificationCompat.Style?): android.app.Notification {
        if (style != null) {
            try {
                return builder.setStyle(style).build()
            } catch (ignored: IllegalArgumentException) {
                builder.setStyle(null)
            }
        }
        return builder.build()
    }

    private fun person(call: CallInfo): Person = Person.Builder().setName(CallText.title(call)).setImportant(true).build()

    private fun canUseFullScreen(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE || manager.canUseFullScreenIntent()

    /** The in-call screen, by name (an entry point here does not import a screen); [answer] answers the call once it is up. */
    private fun screen(request: Int, call: CallInfo, answer: Boolean): PendingIntent {
        val intent = Intent().setClassName(app, IN_CALL_ACTIVITY)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .putExtra(InCallIntents.EXTRA_CALL_ID, call.id)
            .putExtra(InCallIntents.EXTRA_ANSWER, answer)
        return PendingIntent.getActivity(app, request, intent, PENDING_FLAGS)
    }

    private fun action(request: Int, action: String, call: CallInfo): PendingIntent {
        val intent = Intent(app, InCallActionReceiver::class.java).setAction(action).putExtra(InCallIntents.EXTRA_CALL_ID, call.id)
        return PendingIntent.getBroadcast(app, request, intent, PENDING_FLAGS)
    }

    private companion object {
        const val CHANNEL_INCOMING = "incall_incoming"
        const val CHANNEL_ONGOING = "incall_ongoing"
        const val ID_INCOMING = 7101
        const val ID_ONGOING = 7102
        const val REQ_OPEN_INCOMING = 1
        const val REQ_ANSWER = 2
        const val REQ_DECLINE = 3
        const val REQ_OPEN_ONGOING = 4
        const val REQ_HANG_UP = 5
        const val PENDING_FLAGS = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        const val IN_CALL_ACTIVITY = "com.zyke.message.presentation.phone.incall.InCallActivity"
    }
}
