package com.zyke.message.notifications

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.Person
import androidx.core.app.RemoteInput
import androidx.core.content.ContextCompat
import com.zyke.message.R
import com.zyke.message.di.AppContainer
import com.zyke.message.domain.conversation.DisplayNames
import com.zyke.message.domain.conversation.SenderDisplay
import com.zyke.message.domain.conversation.SenderKey
import com.zyke.message.domain.messaging.MessageLinks
import com.zyke.message.domain.messaging.PlaceholderTexts
import com.zyke.message.domain.model.ClassifiedMessage
import com.zyke.message.domain.model.MessageContent

/**
 * The notification for a new text, posted only while Zyke is the default messaging app (the phone's old messaging app no longer posts one
 * then). One notification per conversation, drawn as a messaging notification and grouped under a quiet summary. It has the buttons Reply
 * (an inline reply, sent only to the number the notification is about and only when the person sends it), Mark as read and, for a
 * one-time code, a "Copy <code>" chip (the clipboard only: a code is never passed on from here). The lock screen shows no text unless "Show message
 * text on lock screen" is on, and amounts are masked when Hide amounts is on. Nothing here logs an address or a text.
 */
internal object MessageNotifier {
    const val CHANNEL = "messages"
    const val ACTION_REPLY = "com.zyke.message.action.MESSAGE_REPLY"
    const val ACTION_MARK_READ = "com.zyke.message.action.MESSAGE_MARK_READ"
    const val EXTRA_ADDRESS = "address"
    const val EXTRA_NOTIFICATION_ID = "notification_id"
    const val KEY_REPLY = "reply_text"

    private const val GROUP = "com.zyke.message.MESSAGES"
    private const val SUMMARY_ID = 0x5A59
    private const val PICTURE_ID = 0x5A5A
    private const val KEPT_LINES = 5

    fun idFor(address: String): Int = SenderKey.of(address).hashCode() and 0x3FFFFFFF

    /** Posts (or adds to) the notification for [address]. [classified] is null when reading is paused: the name then comes from the sender alone. */
    fun postIncoming(
        context: Context, container: AppContainer, address: String, body: String, whenMillis: Long, classified: ClassifiedMessage?,
        photo: android.graphics.Bitmap? = null
    ) {
        if (!LiveAlerts.canNotify(context)) return
        runCatching {
            ensureChannel(context)
            val id = idFor(address)
            val name = if (classified != null) DisplayNames.sender(classified) else SenderDisplay.of(address, null, null, body).name
            val shown = NotificationPrivacy.text(context, body)
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            // The sender's contact photo beside their text, as Android shows it in a conversation notification.
            val sender = Person.Builder().setName(name).setKey(SenderKey.of(address))
                .apply { photo?.let { setIcon(androidx.core.graphics.drawable.IconCompat.createWithBitmap(it)) } }
                .build()
            val me = Person.Builder().setName("You").build()
            val kept = existingStyle(context, manager, id)?.messages.orEmpty().takeLast(KEPT_LINES)
            val style = NotificationCompat.MessagingStyle(me)
            kept.forEach { style.addMessage(it) }
            style.addMessage(shown, whenMillis, sender)
            val code = (classified?.content as? MessageContent.Otp)?.code?.takeIf { it.isNotEmpty() }
            val accent = ContextCompat.getColor(context, R.color.zyke_accent)
            manager.notify(id, build(context, container, id, address, name, shown, whenMillis, style, code, quiet = false))
            postSummary(context, manager, accent)
        }.onFailure { com.zyke.message.data.diag.DevLog.d("messages") { "notification not posted: ${it.javaClass.simpleName}" } }
    }

    private fun build(
        context: Context, container: AppContainer, id: Int, address: String, name: String, shown: String, whenMillis: Long,
        style: NotificationCompat.MessagingStyle, code: String?, quiet: Boolean
    ): Notification {
        val showText = container.messagingSettings.settings.value.showTextOnLockScreen
        val accent = ContextCompat.getColor(context, R.color.zyke_accent)
        val builder = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.zyke_icon)
            .setColor(accent)
            .setContentTitle(name)
            .setContentText(shown)
            .setStyle(style)
            .setWhen(whenMillis)
            .setShowWhen(true)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setOnlyAlertOnce(quiet)
            .setGroup(GROUP)
            .setContentIntent(open(context, id, address))
            .addAction(replyAction(context, id, address))
            .addAction(0, "Mark as read", broadcast(context, id, Intent(context, MessageActionReceiver::class.java).setAction(ACTION_MARK_READ).putExtra(EXTRA_ADDRESS, address).putExtra(EXTRA_NOTIFICATION_ID, id)))
        if (code != null) {
            // One way to copy the code: Zyke's own chip with the code on it. Android would add a second, identical "copy" chip of its own
            // (smart actions), so the system's suggestions are turned off for a code.
            val copy = broadcast(
                context, id,
                Intent(context, CopyCodeReceiver::class.java).setAction(LiveAlerts.ACTION_COPY)
                    .putExtra(LiveAlerts.EXTRA_CODE, code).putExtra(LiveAlerts.EXTRA_NOTIFICATION_ID, id)
            )
            builder.addAction(
                NotificationCompat.Action.Builder(R.drawable.baseline_content_copy_24, "Copy $code", copy)
                    .setContextual(android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q)
                    .setShowsUserInterface(false)
                    .build()
            )
            builder.setAllowSystemGeneratedContextualActions(false)
        }
        if (showText) {
            builder.setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
        } else {
            builder.setVisibility(NotificationCompat.VISIBILITY_PRIVATE).setPublicVersion(publicVersion(context, accent, "New message", "Unlock to read it"))
        }
        return builder.build()
    }

    /** A picture or group message (MMS) arrived and Zyke cannot open it yet: say so once, quietly, and open the app on tap. */
    fun postPicturePlaceholder(context: Context) {
        if (!LiveAlerts.canNotify(context)) return
        runCatching {
            ensureChannel(context)
            val accent = ContextCompat.getColor(context, R.color.zyke_accent)
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.notify(
                PICTURE_ID,
                NotificationCompat.Builder(context, CHANNEL)
                    .setSmallIcon(R.drawable.zyke_icon).setColor(accent)
                    .setContentTitle("Picture or group message")
                    .setContentText(PlaceholderTexts.PICTURE_RECEIVED)
                    .setStyle(NotificationCompat.BigTextStyle().bigText(PlaceholderTexts.PICTURE_RECEIVED))
                    .setCategory(NotificationCompat.CATEGORY_MESSAGE).setPriority(NotificationCompat.PRIORITY_DEFAULT)
                    .setAutoCancel(true).setGroup(GROUP)
                    .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                    .setPublicVersion(publicVersion(context, accent, "New message", "Unlock to read it"))
                    .setContentIntent(open(context, PICTURE_ID, null))
                    .build()
            )
            postSummary(context, manager, accent)
        }
    }

    /** The inline reply was sent (or not): puts the person's own line in the notification so its spinner stops. */
    fun noteReply(context: Context, container: AppContainer, id: Int, address: String, text: String, sent: Boolean) {
        runCatching {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val active = manager.activeNotifications.firstOrNull { it.id == id && it.packageName == context.packageName }?.notification ?: return
            val old = NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(active) ?: return
            val style = NotificationCompat.MessagingStyle(old.user)
            old.messages.takeLast(KEPT_LINES).forEach { style.addMessage(it) }
            val now = System.currentTimeMillis()
            val line = if (sent) text else "Not sent. Open Zyke to try again."
            style.addMessage(line, now, old.user)
            val name = active.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: address
            manager.notify(id, build(context, container, id, address, name, line, now, style, code = null, quiet = true))
        }
    }

    /** Takes one conversation's notification away (it was read or answered), and the summary when nothing else is left. */
    fun cancel(context: Context, id: Int) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.cancel(id)
        val left = runCatching { manager.activeNotifications.count { it.packageName == context.packageName && it.id != SUMMARY_ID && it.notification.group == GROUP } }.getOrDefault(0)
        if (left == 0) manager.cancel(SUMMARY_ID)
    }

    /** Clears the notification of a conversation the person opened in the app. */
    fun cancelFor(context: Context, address: String) = cancel(context, idFor(address))

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, "Messages", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "New texts, while Zyke is your default messaging app"
            }
        )
    }

    private fun existingStyle(context: Context, manager: NotificationManager, id: Int): NotificationCompat.MessagingStyle? = runCatching {
        manager.activeNotifications.firstOrNull { it.id == id && it.packageName == context.packageName }
            ?.notification?.let { NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(it) }
    }.getOrNull()

    private fun postSummary(context: Context, manager: NotificationManager, accent: Int) {
        manager.notify(
            SUMMARY_ID,
            NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.zyke_icon).setColor(accent)
                .setContentTitle("Messages").setContentText("New messages")
                .setGroup(GROUP).setGroupSummary(true).setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_CHILDREN)
                .setAutoCancel(true).setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setPublicVersion(publicVersion(context, accent, "New message", "Unlock to read it"))
                .setContentIntent(open(context, SUMMARY_ID, null))
                .build()
        )
    }

    private fun publicVersion(context: Context, accent: Int, title: String, text: String): Notification =
        NotificationCompat.Builder(context, CHANNEL).setSmallIcon(R.drawable.zyke_icon).setColor(accent).setContentTitle(title).setContentText(text).build()

    /** Opens the app (its launcher intent names the component, so it is explicit) on the conversation; null when the phone has no launcher entry. */
    private fun open(context: Context, code: Int, address: String?): PendingIntent? {
        val intent = context.packageManager.getLaunchIntentForPackage(context.packageName) ?: return null
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        if (address != null) intent.putExtra(MessageLinks.EXTRA_THREAD_ADDRESS, address)
        return PendingIntent.getActivity(context, code, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun broadcast(context: Context, code: Int, intent: Intent): PendingIntent =
        PendingIntent.getBroadcast(context, code, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    /**
     * The one mutable PendingIntent in the app: the system must put the typed reply into the intent, which it cannot do into an immutable
     * one. The intent names [MessageActionReceiver] (explicit), which is not exported, so nothing else can use it.
     */
    private fun replyAction(context: Context, id: Int, address: String): NotificationCompat.Action {
        val intent = Intent(context, MessageActionReceiver::class.java).setAction(ACTION_REPLY).putExtra(EXTRA_ADDRESS, address).putExtra(EXTRA_NOTIFICATION_ID, id)
        val pending = PendingIntent.getBroadcast(context, id, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE)
        return NotificationCompat.Action.Builder(0, "Reply", pending)
            .addRemoteInput(RemoteInput.Builder(KEY_REPLY).setLabel("Message").build())
            .setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_REPLY)
            .setAllowGeneratedReplies(false)
            .build()
    }
}
