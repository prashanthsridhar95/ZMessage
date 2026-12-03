package com.zyke.message.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.telephony.SmsManager
import android.telephony.SubscriptionManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.zyke.message.R
import com.zyke.message.data.demo.DemoMode
import com.zyke.message.data.diag.DevLog
import com.zyke.message.di.AppContainer
import com.zyke.message.domain.device.CodeSharingFacts
import com.zyke.message.domain.model.ClassifiedMessage
import com.zyke.message.domain.sharing.CodeSharing
import com.zyke.message.domain.sharing.CodeTextSender
import com.zyke.message.domain.sharing.ShareCodes
import com.zyke.message.domain.sharing.ShareLog
import com.zyke.message.domain.sharing.ShareLogEntry
import com.zyke.message.domain.sharing.ShareStatus
import com.zyke.message.domain.sharing.ShareTestResult
import com.zyke.message.domain.sharing.TrustedContact

/**
 * Passes a login code that has just arrived on to the people the user chose, by SMS (see [CodeSharing] for the rules and
 * what is never passed on). It is called from [SmsReceiver] only, for a live message: never when the inbox is read.
 *
 * Nothing here writes a code, a phone number or message text anywhere: the developer log gets counts and reasons, the saved
 * log gets the service, the person's name, the time and the status, and the notifications name the service and the person.
 * Demo mode never gets here (the receiver and every entry point stop first).
 */
internal object CodeSharer {
    const val ACTION_STATUS = "com.zyke.message.action.CODE_SHARE_STATUS"
    const val EXTRA_LOG_ID = "log_id"
    const val EXTRA_KIND = "kind"
    const val KIND_SENT = "sent"
    const val KIND_DELIVERED = "delivered"
    private const val CHANNEL = "code_sharing"
    private const val NOTIFICATION_TIMEOUT_MS = 6L * 60 * 60 * 1000

    fun canSend(context: Context): Boolean =
        !DemoMode.active && ContextCompat.checkSelfPermission(context, Manifest.permission.SEND_SMS) == PackageManager.PERMISSION_GRANTED

    private fun canHear(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECEIVE_SMS) == PackageManager.PERMISSION_GRANTED

    /** What the phone allows right now, for [com.zyke.message.domain.device.CodeSharingHealth]. */
    fun facts(context: Context, container: AppContainer, now: Long = System.currentTimeMillis()): CodeSharingFacts {
        val rules = container.codeSharing.rules.value
        val receiverOn = context.packageManager.getComponentEnabledSetting(android.content.ComponentName(context, SmsReceiver::class.java)) ==
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        return CodeSharingFacts(
            switchedOn = rules.enabled,
            people = rules.activePeople,
            paused = CodeSharing.isPaused(rules, now),
            readingPaused = container.settings.settings.value.readingPaused,
            canHearTexts = canHear(context),
            canSendTexts = canSend(context),
            receiverOn = receiverOn
        )
    }

    /** What [ShareCodes] asks of the phone: whether texts may go, and handing one to it (the SIM, the reports, the note after a failure). */
    private class Sender(
        private val context: Context,
        private val container: AppContainer,
        private val subscription: Int
    ) : CodeTextSender {
        override fun canSend(): Boolean = CodeSharer.canSend(context)

        override fun send(contact: TrustedContact, text: String, entry: ShareLogEntry): Boolean =
            CodeSharer.send(context, container, CodeSharer.smsManager(context, subscription), contact, text, entry)
    }

    private fun shareCodes(context: Context, container: AppContainer, subscription: Int = -1) =
        ShareCodes(container.codeSharing, Sender(context, container, subscription), container.messageClassifier)

    /**
     * Called by the receiver, off the main thread, after the message was classified. [ShareCodes] decides (the rules are domain, tested)
     * and sends through [Sender]. Never in Demo mode.
     */
    fun onLiveMessage(context: Context, container: AppContainer, message: ClassifiedMessage, subscription: Int = -1) {
        if (DemoMode.active) return
        shareCodes(context, container, subscription).onLiveMessage(message)
    }

    /** The harmless "Test from Zyke" text to one person, after the person confirmed it. */
    fun sendTest(context: Context, container: AppContainer, contact: TrustedContact): ShareTestResult {
        if (DemoMode.active || !canSend(context)) return ShareTestResult.NO_PERMISSION
        return shareCodes(context, container).sendTest(contact)
    }

    /** "Send a test code": a made-up message through the whole path to one person ([ShareCodes.sendTestCode]), as one plain sentence. */
    fun sendTestCode(context: Context, container: AppContainer, contact: TrustedContact, serviceId: String): String {
        if (DemoMode.active) return "Not available in Demo mode"
        return shareCodes(context, container).sendTestCode(contact, serviceId)
    }

    /**
     * Hands one short, plain text to the phone for [BalanceRequester] ("check balance by SMS"); the only other way a text leaves this app.
     * The person tapped Send on a screen that showed this number and this text. [report] gets the phone's "sent" report, which goes to
     * [CodeShareStatusReceiver]. False when it could not be queued. Nothing here is logged: not the number, not the words.
     */
    fun sendPlain(context: Context, number: String, text: String, report: PendingIntent): Boolean {
        if (DemoMode.active || !canSend(context)) return false
        val manager = smsManager(context, -1) ?: return false
        return try {
            manager.sendTextMessage(number, null, text, report, null)
            true
        } catch (e: Exception) {
            // The class only: an exception's message could quote the number.
            DevLog.d("balance") { "request refused: ${e.javaClass.simpleName}" }
            false
        }
    }

    /** Hands the text to the phone. The sent and delivered reports come back to [CodeShareStatusReceiver]. */
    private fun send(context: Context, container: AppContainer, manager: SmsManager?, contact: TrustedContact, text: String, entry: ShareLogEntry): Boolean {
        if (manager == null) {
            failed(context, container, entry)
            return false
        }
        return try {
            val sent = statusIntent(context, entry.id, KIND_SENT)
            val delivered = statusIntent(context, entry.id, KIND_DELIVERED)
            val parts = manager.divideMessage(text)
            if (parts.size > 1) {
                manager.sendMultipartTextMessage(
                    contact.number, null, parts,
                    ArrayList<PendingIntent>(parts.map { sent }), ArrayList<PendingIntent>(parts.map { delivered })
                )
            } else {
                manager.sendTextMessage(contact.number, null, text, sent, delivered)
            }
            true
        } catch (e: Exception) {
            // The class only: an exception's message could quote the number.
            DevLog.d("sharing") { "send refused: ${e.javaClass.simpleName}" }
            failed(context, container, entry)
            false
        }
    }

    private fun failed(context: Context, container: AppContainer, entry: ShareLogEntry) {
        container.codeSharing.updateStatus(entry.id, ShareStatus.FAILED)
        post(context, entry.copy(status = ShareStatus.FAILED))
    }

    private fun statusIntent(context: Context, logId: String, kind: String): PendingIntent =
        PendingIntent.getBroadcast(
            context, (logId + kind).hashCode(),
            Intent(context, CodeShareStatusReceiver::class.java).setAction(ACTION_STATUS).putExtra(EXTRA_LOG_ID, logId).putExtra(EXTRA_KIND, kind),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

    /**
     * The SIM a forward goes out on: the one the code arrived on ([incoming], -1 when unknown), else the one chosen for texts in
     * the phone's settings. On a dual-SIM phone set to "ask every time" there is no default, and a text handed to the plain
     * manager from the background is dropped, so a SIM is always named when one is known.
     */
    @Suppress("DEPRECATION")
    private fun smsManager(context: Context, incoming: Int): SmsManager? = runCatching {
        val chosen = SubscriptionManager.getDefaultSmsSubscriptionId()
        val id = when {
            incoming >= 0 -> incoming
            chosen != SubscriptionManager.INVALID_SUBSCRIPTION_ID -> chosen
            else -> SubscriptionManager.INVALID_SUBSCRIPTION_ID
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val base = context.getSystemService(SmsManager::class.java)
            if (id != SubscriptionManager.INVALID_SUBSCRIPTION_ID) base.createForSubscriptionId(id) else base
        } else {
            if (id != SubscriptionManager.INVALID_SUBSCRIPTION_ID) SmsManager.getSmsManagerForSubscriptionId(id) else SmsManager.getDefault()
        }
    }.getOrNull()

    /**
     * The quiet note after a forward: "Sent Netflix code to Sister", or "Couldn't send to Sister". It names the service and
     * the person and never the code; the lock screen shows only that something was shared.
     */
    fun post(context: Context, entry: ShareLogEntry) {
        if (!LiveAlerts.canNotify(context)) return
        runCatching {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            ensureChannel(context)
            val accent = ContextCompat.getColor(context, R.color.zyke_accent)
            val failed = entry.status == ShareStatus.FAILED
            val open = PendingIntent.getActivity(
                context, 0, AppLaunch.main(context).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            manager.notify(
                ("share:" + entry.id).hashCode(),
                NotificationCompat.Builder(context, CHANNEL)
                    .setSmallIcon(R.drawable.zyke_icon)
                    .setColor(accent)
                    .setContentTitle(ShareLog.headline(entry))
                    .setContentText(if (failed) "Check that this phone can send texts" else "Shared by Zyke Message")
                    .setContentIntent(open)
                    .setAutoCancel(true)
                    .setOnlyAlertOnce(true)
                    .setCategory(NotificationCompat.CATEGORY_STATUS)
                    .setPriority(NotificationCompat.PRIORITY_LOW)
                    .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                    .setPublicVersion(
                        NotificationCompat.Builder(context, CHANNEL).setSmallIcon(R.drawable.zyke_icon).setColor(accent)
                            .setContentTitle("Code sharing").setContentText("Unlock to see").build()
                    )
                    .setTimeoutAfter(NOTIFICATION_TIMEOUT_MS)
                    .build()
            )
        }
    }

    /** The port the code-sharing screen uses: the same checks and test sends, in domain words. */
    class Adapter(private val context: Context) : com.zyke.message.domain.sharing.CodeSharingSystem {
        private val container get() = (context.applicationContext as com.zyke.message.ZykeMessagesApplication).container

        override fun facts(now: Long): CodeSharingFacts = CodeSharer.facts(context, container, now)

        override fun prepareToShare() {
            LiveAlerts.refreshReceiver(context)
            CodeSharer.ensureChannel(context)
        }

        override fun sendTest(contact: TrustedContact): ShareTestResult = CodeSharer.sendTest(context, container, contact)

        override fun sendTestCode(contact: TrustedContact, serviceId: String): String = CodeSharer.sendTestCode(context, container, contact, serviceId)
    }

    fun ensureChannel(context: Context) {
        if (DemoMode.active || Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, "Shared codes", NotificationManager.IMPORTANCE_LOW).apply {
                description = "A quiet note each time a login code is sent to someone you trust"
            }
        )
    }
}
