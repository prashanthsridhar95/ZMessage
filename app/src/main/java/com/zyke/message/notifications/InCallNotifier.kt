package com.zyke.message.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.Person
import androidx.core.graphics.drawable.IconCompat
import com.zyke.message.R
import com.zyke.message.domain.phone.incall.CallAudioRoute
import com.zyke.message.domain.phone.incall.CallAudioState
import com.zyke.message.domain.phone.incall.CallInfo
import com.zyke.message.domain.phone.incall.CallState
import com.zyke.message.domain.phone.incall.CallText
import com.zyke.message.domain.phone.incall.InCallIntents
import com.zyke.message.domain.phone.incall.InCallNotificationPlan
import com.zyke.message.domain.phone.incall.InCallNotificationText
import com.zyke.message.domain.phone.screening.AppTranscriber
import com.zyke.message.domain.phone.screening.CallRiskRules
import com.zyke.message.domain.phone.screening.TranscriptRules

/**
 * The two call notifications, thin: the words come from [InCallNotificationText] and which ones exist from the domain's plan. An incoming call
 * is a high-importance notification with Answer and Decline and a full-screen intent that opens the in-call screen when the phone is locked
 * (Android shows it as a heads-up while the phone is in use); an ongoing call has Mute, Speaker, Hang up and a running timer, and is the call service's
 * foreground notification ([foreground]), the way Google's Phone app shows it: Android 12 and later posts a call-style notification only for a
 * foreground service or with a full-screen intent, and refuses it otherwise (the reason the ongoing call once never showed). Whenever Android
 * refuses the call style, the plain notification is posted instead. A notification is posted only for a call the phone reports, and never
 * carries more than the name and the state. The ringing one is not marked ongoing, so it is bridged to a paired watch (Wear OS) like Google's.
 *
 * [foreground] makes the service a foreground service with this notification (null: no longer) and says whether Android allowed it.
 */
internal class InCallNotifier(context: Context, private val foreground: (Int, android.app.Notification?) -> Boolean = { _, _ -> false }) {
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
        val ringing = plan.incoming
        if (ringing == null) {
            manager.cancel(ID_INCOMING)
        } else {
            post(ID_INCOMING) { styled -> incoming(ringing, plan.incomingWaiting, styled) }
        }
        val live = plan.ongoing
        if (live == null) {
            foreground(ID_ONGOING, null)
            manager.cancel(ID_ONGOING)
        } else if (!foreground(ID_ONGOING, ongoing(live, plan.audio, styled = true))) {
            // Android did not let the service run in the foreground: the plain notification, which needs no foreground service.
            post(ID_ONGOING) { styled -> ongoing(live, plan.audio, styled) }
        }
    }

    fun cancelAll() {
        foreground(ID_ONGOING, null)
        manager.cancel(ID_INCOMING)
        manager.cancel(ID_ONGOING)
    }

    /** Posts the call-style notification, or the plain one when Android refuses the call style (it throws from notify, not from build). */
    private fun post(id: Int, build: (styled: Boolean) -> android.app.Notification) {
        try {
            try {
                manager.notify(id, build(true))
            } catch (refused: IllegalArgumentException) {
                manager.notify(id, build(false))
            }
        } catch (ignored: SecurityException) {
            // Notifications are off for the app: the call is still on the phone's own ringer and the person can open the screen from the launcher.
        }
    }

    private fun incoming(call: CallInfo, waiting: Boolean, styled: Boolean): android.app.Notification {
        val text = InCallNotificationText.forCall(call, waiting)
        val open = screen(REQ_OPEN_INCOMING, call, answer = false)
        val answer = screen(REQ_ANSWER, call, answer = true)
        val decline = action(REQ_DECLINE, InCallIntents.ACTION_DECLINE, call)
        // Not "ongoing": a paired watch does not get ongoing notifications from the phone, and the ringing call must reach it (Answer and
        // Decline included). It still cannot be lost: it is replaced on every change and removed only when the call stops ringing.
        // The network's spam or scam label leads the line ("Likely spam · Incoming call"), so a watch or the lock screen says it too.
        val risk = CallRiskRules.ofNetwork(call, saved = call.contactName != null).title
        val line = if (risk == null) text.text else "$risk · ${text.text}"
        val builder = base(CHANNEL_INCOMING, text.title, line, open, ongoing = false)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setOnlyAlertOnce(true)
            .setLocalOnly(false)
        NotificationPhotos.cached(call.number)?.let { builder.setLargeIcon(it) }
        if (canUseFullScreen()) builder.setFullScreenIntent(open, true)
        // Transcribe also when the call arrives as a banner (the phone in use): it opens the call screen, which answers on the speaker
        // and shows the words. Never for an emergency number, and only on a phone with an on-device recogniser.
        if (AppTranscriber.transcriber.supported() && TranscriptRules.offered(call.number)) {
            val transcribe = screen(REQ_TRANSCRIBE, call, answer = false, transcribe = true)
            builder.addAction(R.drawable.ic_incall_transcribe_24, TRANSCRIBE, transcribe)
        }
        val style = if (styled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            NotificationCompat.CallStyle.forIncomingCall(person(call), decline, answer)
        } else {
            builder.addAction(R.drawable.ic_incall_end_24, text.declineLabel, decline)
            builder.addAction(R.drawable.ic_phone_call_24, text.answerLabel, answer)
            null
        }
        return finish(builder, style)
    }

    private fun ongoing(call: CallInfo, audio: CallAudioState?, styled: Boolean): android.app.Notification {
        val text = InCallNotificationText.forCall(call, waiting = false)
        val open = screen(REQ_OPEN_ONGOING, call, answer = false)
        val hangUp = action(REQ_HANG_UP, InCallIntents.ACTION_HANG_UP, call)
        val builder = base(CHANNEL_ONGOING, text.title, text.text, open).setPriority(NotificationCompat.PRIORITY_LOW)
        NotificationPhotos.cached(call.number)?.let { builder.setLargeIcon(it) }
        // The timer runs only once the call is answered. Before that the notification's time is 0: the status bar's call chip times from
        // that time, and with none (the default is the moment it is posted, the tap on Call) it shows the call without a timer.
        if (call.state == CallState.Active && call.connectedAt > 0L) {
            builder.setUsesChronometer(true).setWhen(call.connectedAt).setShowWhen(true)
        } else {
            builder.setUsesChronometer(false).setWhen(0L).setShowWhen(false)
        }
        // Speaker first, then Mute, as on Google's Phone app. Some Android versions show only one button beside Hang up in the call style:
        // that one is Speaker; where there is room, Mute follows. The plain notification lists all three.
        val sound = audio ?: CallAudioState()
        builder.addAction(
            R.drawable.ic_incall_speaker_24, InCallNotificationText.speakerLabel(sound.route == CallAudioRoute.Speaker),
            action(REQ_SPEAKER, InCallIntents.ACTION_SPEAKER, call)
        )
        if (call.canMute) {
            builder.addAction(
                if (sound.muted) R.drawable.ic_incall_mic_off_24 else R.drawable.ic_incall_mic_24,
                InCallNotificationText.muteLabel(sound.muted), action(REQ_MUTE, InCallIntents.ACTION_MUTE, call)
            )
        }
        val style = if (styled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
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

    /** Builds with the call style when there is one; should the build itself refuse it, the plain one is what the person gets. */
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

    /** The caller, with their contact photo when it has been read ([NotificationPhotos]); the call style shows it beside the name. */
    private fun person(call: CallInfo): Person {
        val builder = Person.Builder().setName(CallText.title(call)).setImportant(true)
        NotificationPhotos.cached(call.number)?.let { builder.setIcon(IconCompat.createWithBitmap(it)) }
        return builder.build()
    }

    private fun canUseFullScreen(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE || manager.canUseFullScreenIntent()

    /** The in-call screen, by name (an entry point here does not import a screen); [answer] answers the call once it is up. */
    private fun screen(request: Int, call: CallInfo, answer: Boolean, transcribe: Boolean = false): PendingIntent {
        val intent = Intent().setClassName(app, IN_CALL_ACTIVITY)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .putExtra(InCallIntents.EXTRA_CALL_ID, call.id)
            .putExtra(InCallIntents.EXTRA_ANSWER, answer)
            .putExtra(InCallIntents.EXTRA_TRANSCRIBE, transcribe)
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
        const val REQ_MUTE = 6
        const val REQ_SPEAKER = 7
        const val REQ_TRANSCRIBE = 8
        const val TRANSCRIBE = "Transcribe"
        const val PENDING_FLAGS = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        const val IN_CALL_ACTIVITY = "com.zyke.message.presentation.phone.incall.InCallActivity"
    }
}
