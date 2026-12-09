package com.zyke.message.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import com.zyke.message.ZykeMessagesApplication
import com.zyke.message.data.demo.DemoMode
import com.zyke.message.data.diag.DevLog
import com.zyke.message.domain.conversation.SenderKey
import com.zyke.message.domain.device.LiveReceiverPolicy
import com.zyke.message.domain.diag.DiagLog
import com.zyke.message.domain.messaging.IncomingSms
import com.zyke.message.domain.messaging.RecentKeys
import com.zyke.message.domain.messaging.SmsDedupe
import com.zyke.message.domain.model.SmsMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * The one pipeline a live text goes through, for both broadcasts: SMS_RECEIVED (Zyke is not the default app; the phone's own messaging app
 * stores the text, Zyke only watches) and SMS_DELIVER (Zyke is the default app and must store and announce the text itself). The system sends
 * a text as one or the other, never both; [handled] stops a replay all the same, so classification, alerts, code sharing, heads-ups and place
 * capture run once per text.
 *
 * As the default app, and only then, it also writes the text into the phone's inbox ([com.zyke.message.domain.messaging.StoreIncomingSmsUseCase])
 * and posts the message notification ([MessageNotifier]), unless the sender is muted (then the text is stored silently). Nothing here logs
 * a sender or a text: the log gets a hash and a length.
 */
internal object IncomingTexts {
    private val handled = RecentKeys()
    private val scope = CoroutineScope(Dispatchers.Default)

    /** Called from a receiver's onReceive with its [BroadcastReceiver.PendingResult]; finishes it when the work is done. */
    fun handle(context: Context, intent: Intent, delivered: Boolean, pending: BroadcastReceiver.PendingResult) {
        val expected = if (delivered) Telephony.Sms.Intents.SMS_DELIVER_ACTION else Telephony.Sms.Intents.SMS_RECEIVED_ACTION
        if (intent.action != expected || DemoMode.active) {
            pending.finish()
            return
        }
        val parts = Telephony.Sms.Intents.getMessagesFromIntent(intent)
        val sender = parts?.firstOrNull()?.originatingAddress
        if (parts == null || sender == null) {
            pending.finish()
            return
        }
        // A long text arrives in pieces from one sender; join them.
        val body = parts.joinToString("") { it.messageBody.orEmpty() }
        val sentAt = parts.first().timestampMillis
        val subscription = intent.getIntExtra("subscription", intent.getIntExtra("android.telephony.extra.SUBSCRIPTION_INDEX", -1))
        val app = context.applicationContext
        scope.launch {
            try {
                process(app, sender, body, sentAt, subscription, delivered)
            } catch (e: Exception) {
                DevLog.d("receiver") { "text not handled: ${e.javaClass.simpleName}" }
            } finally {
                pending.finish()
            }
        }
    }

    private suspend fun process(context: Context, sender: String, body: String, sentAt: Long, subscription: Int, delivered: Boolean) {
        if (!handled.firstTime(SmsDedupe.key(sender, body, sentAt))) return
        val container = (context as ZykeMessagesApplication).container
        val now = System.currentTimeMillis()
        DevLog.d("receiver") { "SMS ${if (delivered) "delivered" else "received"} from ${DiagLog.key(sender)} (${body.length} characters)" }

        if (delivered) {
            // The system gave this text to Zyke alone (SMS_DELIVER goes to the default app only), so storing it comes first, before any
            // setting is read or the text classified: nothing that fails or takes time later may lose it. A failure is logged, never thrown.
            val sms = IncomingSms(sender, body, now, sentAt.takeIf { it > 0L } ?: now, subscription)
            val row = runCatching { container.storeIncomingSms(sms) }
                .onFailure { DevLog.d("receiver") { "text not stored: ${it.javaClass.simpleName}" } }.getOrDefault(-1L)
            DevLog.d("receiver") { if (row > 0L) "text stored" else "text not stored (role ${container.smsWriter.isDefault()})" }
        }

        val settings = container.settings.settings.value
        val alerts = settings.liveAlerts
        val sharing = container.codeSharing.rules.value.enabled
        // A time only, before anything else can return: it lets the sharing page show whether texts reach the receiver at all.
        if (sharing) runCatching { container.codeSharing.noteReceiverFired(now) }
        val places = container.spendPlaces.state.value.settings.enabled
        val features = LiveReceiverPolicy.wanted(liveAlerts = alerts, codeSharing = sharing, spendPlaces = places) && !settings.readingPaused

        // A live text has not been through the inbox pipeline: give it the person's nicknames, so every alert names its sender as the app
        // does. A failure leaves it unclassified: the message notification below still goes out with the plain sender.
        val classified = if (features || delivered && !settings.readingPaused) {
            runCatching {
                com.zyke.message.domain.nickname.NicknameStage.apply(
                    container.messageClassifier.classify(SmsMessage(0L, sender, body, now, isRead = false)),
                    container.nicknames.nicknames.value
                )
            }.onFailure { DevLog.d("receiver") { "text not classified: ${it.javaClass.simpleName}" } }.getOrNull()
        } else null

        // A muted sender is stored silently, without a notification.
        if (delivered && SenderKey.of(sender) !in container.mutedSenders.muted.value) {
            val photo = runCatching { NotificationPhotos.load(sender) }.getOrNull()
            runCatching { MessageNotifier.postIncoming(context, container, sender, body, now, classified, photo) }
                .onFailure { DevLog.d("receiver") { "notification not posted: ${it.javaClass.simpleName}" } }
        }
        if (!features || classified == null) return
        // First: a code is time-critical, and nothing after it (alerts, the widget, heads-up, place capture) may delay or stop it.
        if (sharing) runCatching { CodeSharer.onLiveMessage(context, container, classified, subscription) }

        if (alerts) {
            // One failure to post (or to refresh the widget) must never stop the rest. As the default app the message notification above already
            // has the Copy code button, so only a card bill's own Pay button is added here.
            runCatching { LiveAlerts.post(context, classified, includeCodes = !delivered) }.onFailure { DevLog.d("receiver") { "alert not posted: ${it.javaClass.simpleName}" } }
            runCatching { DaysAheadWidget.refresh(context) }
        }
        if (alerts && settings.headsUp) HeadsUpNotifier.check(context, classified)
        // A purchase text gets one quick location fix (live message only, never a re-read of the inbox); the rule is domain, tested.
        if (places && com.zyke.message.domain.places.PlaceCapture.decide(classified, container.spendPlaces.state.value.settings) is com.zyke.message.domain.places.CaptureDecision.Capture) {
            com.zyke.message.data.places.PlaceCapturer.onPurchaseText(context, container.spendPlaces, container.settings, classified)
        }
    }
}
