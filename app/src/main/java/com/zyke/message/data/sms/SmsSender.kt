package com.zyke.message.data.sms

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.telephony.SmsManager
import android.telephony.SubscriptionManager
import androidx.core.content.ContextCompat
import com.zyke.message.data.diag.DevLog
import com.zyke.message.domain.messaging.SimChoice
import com.zyke.message.domain.messaging.SmsOutbox

/**
 * Hands a text the person wrote to the phone's radio ([SmsManager]), split into parts when it is long. It sends nothing on its own and is
 * called only by [com.zyke.message.domain.messaging.SendSmsUseCase]. The sent and delivered reports return to [statusReceiver] (the app's own, not exported) through
 * explicit, immutable PendingIntents that carry only the provider row and the part number, never a number or a text.
 */
class SmsSender(context: Context, private val statusReceiver: Class<*>) : SmsOutbox {
    private val appContext: Context = context.applicationContext ?: context

    override fun canSend(): Boolean =
        ContextCompat.checkSelfPermission(appContext, Manifest.permission.SEND_SMS) == PackageManager.PERMISSION_GRANTED &&
            appContext.packageManager.hasSystemFeature(PackageManager.FEATURE_TELEPHONY)

    /** The active SIMs, when the phone lets this app list them (it needs READ_PHONE_STATE, which Zyke does not ask for; then the list is empty and the default SIM is used). */
    override fun sims(): List<SimChoice> = runCatching {
        val manager = appContext.getSystemService(SubscriptionManager::class.java) ?: return emptyList()
        @Suppress("MissingPermission")
        manager.activeSubscriptionInfoList.orEmpty().map { SimChoice(it.subscriptionId, "SIM ${it.simSlotIndex + 1}") }
    }.getOrDefault(emptyList())

    override fun send(number: String, body: String, rowId: Long, subscriptionId: Int): Boolean {
        if (!canSend()) return false
        val manager = smsManager(subscriptionId) ?: return false
        return try {
            val parts = manager.divideMessage(body)
            val sent = ArrayList<PendingIntent>(parts.size)
            val delivered = ArrayList<PendingIntent>(parts.size)
            for (index in parts.indices) {
                val last = index == parts.size - 1
                sent += report(SmsStatusKeys.ACTION_SENT, rowId, index, last)
                delivered += report(SmsStatusKeys.ACTION_DELIVERED, rowId, index, last)
            }
            if (parts.size > 1) manager.sendMultipartTextMessage(number, null, parts, sent, delivered)
            else manager.sendTextMessage(number, null, body, sent.first(), delivered.first())
            true
        } catch (e: Exception) {
            // The class only: an exception's message could quote the number.
            DevLog.d("send") { "text refused: ${e.javaClass.simpleName}" }
            false
        }
    }

    private fun report(action: String, rowId: Long, part: Int, last: Boolean): PendingIntent =
        PendingIntent.getBroadcast(
            appContext, (rowId * 64 + part * 2 + if (action == SmsStatusKeys.ACTION_SENT) 0 else 1).toInt(),
            Intent(appContext, statusReceiver).setAction(action)
                .putExtra(SmsStatusKeys.EXTRA_ROW, rowId).putExtra(SmsStatusKeys.EXTRA_LAST_PART, last),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

    /** The SIM chosen, else the one chosen for texts in the phone's settings, so a dual-SIM phone sends from the one the person expects. */
    @Suppress("DEPRECATION")
    private fun smsManager(subscriptionId: Int): SmsManager? = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val base = appContext.getSystemService(SmsManager::class.java)
            if (subscriptionId >= 0) base.createForSubscriptionId(subscriptionId) else base
        } else {
            val id = if (subscriptionId >= 0) subscriptionId else SubscriptionManager.getDefaultSmsSubscriptionId()
            if (id != SubscriptionManager.INVALID_SUBSCRIPTION_ID) SmsManager.getSmsManagerForSubscriptionId(id) else SmsManager.getDefault()
        }
    }.getOrNull()
}
