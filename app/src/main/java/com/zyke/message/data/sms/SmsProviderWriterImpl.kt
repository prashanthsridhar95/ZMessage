package com.zyke.message.data.sms

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.provider.Telephony
import com.zyke.message.data.diag.DevLog
import com.zyke.message.domain.messaging.IncomingSms
import com.zyke.message.domain.messaging.SendState
import com.zyke.message.domain.messaging.SmsProviderWriter

/**
 * The only class that writes to the phone's SMS store. The system allows this to the default SMS app alone, and every function here checks
 * that first ([isDefault]) and does nothing otherwise, so a phone where Zyke is not the default never has a provider write attempted
 * (SmsDefaultPolicyTest pins both facts). Nothing here logs an address or a text: a failure is noted by its class name only.
 */
class SmsProviderWriterImpl(context: Context) : SmsProviderWriter {
    private val appContext: Context = context.applicationContext ?: context
    private val resolver get() = appContext.contentResolver

    /**
     * The platform's own answer, asked both ways: some phones (dual apps, a second user, a vendor's messaging layer) answer the package
     * question wrongly for the SMS role's holder, and a wrong "no" here would drop every text the system hands to Zyke.
     */
    override fun isDefault(): Boolean =
        runCatching { Telephony.Sms.getDefaultSmsPackage(appContext) == appContext.packageName }.getOrDefault(false) || holdsRole()

    private fun holdsRole(): Boolean = android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q && runCatching {
        appContext.getSystemService(android.app.role.RoleManager::class.java)?.isRoleHeld(android.app.role.RoleManager.ROLE_SMS) == true
    }.getOrDefault(false)

    override fun insertIncoming(sms: IncomingSms): Long {
        if (!isDefault()) return -1L
        return runCatching {
            if (alreadyStored(sms)) return -1L
            val values = ContentValues().apply {
                put(Telephony.Sms.ADDRESS, sms.address)
                put(Telephony.Sms.BODY, sms.body)
                put(Telephony.Sms.DATE, sms.dateMillis)
                put(Telephony.Sms.DATE_SENT, sms.dateSentMillis)
                put(Telephony.Sms.READ, 0)
                put(Telephony.Sms.SEEN, 0)
                put(Telephony.Sms.THREAD_ID, Telephony.Threads.getOrCreateThreadId(appContext, sms.address))
                if (sms.subscriptionId >= 0) put(Telephony.Sms.SUBSCRIPTION_ID, sms.subscriptionId)
            }
            resolver.insert(Telephony.Sms.Inbox.CONTENT_URI, values)?.let { ContentUris.parseId(it) } ?: -1L
        }.getOrElse { failed("insert incoming", it) }
    }

    /** The same sender, sending time and text are already in the inbox: a replayed delivery. Needs the SMS role or READ_SMS. */
    private fun alreadyStored(sms: IncomingSms): Boolean {
        if (sms.dateSentMillis <= 0L) return false
        resolver.query(
            Telephony.Sms.Inbox.CONTENT_URI, arrayOf(Telephony.Sms._ID),
            "${Telephony.Sms.ADDRESS} = ? AND ${Telephony.Sms.DATE_SENT} = ? AND ${Telephony.Sms.BODY} = ?",
            arrayOf(sms.address, sms.dateSentMillis.toString(), sms.body), null
        )?.use { return it.moveToFirst() }
        return false
    }

    override fun insertOutgoing(address: String, body: String, dateMillis: Long, subscriptionId: Int): Long {
        if (!isDefault()) return -1L
        return runCatching {
            val values = ContentValues().apply {
                put(Telephony.Sms.ADDRESS, address)
                put(Telephony.Sms.BODY, body)
                put(Telephony.Sms.DATE, dateMillis)
                put(Telephony.Sms.READ, 1)
                put(Telephony.Sms.SEEN, 1)
                put(Telephony.Sms.TYPE, Telephony.TextBasedSmsColumns.MESSAGE_TYPE_QUEUED)
                put(Telephony.Sms.THREAD_ID, Telephony.Threads.getOrCreateThreadId(appContext, address))
                if (subscriptionId >= 0) put(Telephony.Sms.SUBSCRIPTION_ID, subscriptionId)
            }
            resolver.insert(Telephony.Sms.CONTENT_URI, values)?.let { ContentUris.parseId(it) } ?: -1L
        }.getOrElse { failed("insert outgoing", it) }
    }

    override fun updateOutgoing(rowId: Long, state: SendState): Boolean {
        if (!isDefault() || rowId <= 0L) return false
        return runCatching {
            val values = ContentValues().apply {
                when (state) {
                    SendState.QUEUED -> put(Telephony.Sms.TYPE, Telephony.TextBasedSmsColumns.MESSAGE_TYPE_QUEUED)
                    SendState.SENT -> put(Telephony.Sms.TYPE, Telephony.TextBasedSmsColumns.MESSAGE_TYPE_SENT)
                    SendState.DELIVERED -> {
                        put(Telephony.Sms.TYPE, Telephony.TextBasedSmsColumns.MESSAGE_TYPE_SENT)
                        put(Telephony.Sms.STATUS, Telephony.TextBasedSmsColumns.STATUS_COMPLETE)
                    }
                    SendState.FAILED -> put(Telephony.Sms.TYPE, Telephony.TextBasedSmsColumns.MESSAGE_TYPE_FAILED)
                }
            }
            resolver.update(ContentUris.withAppendedId(Telephony.Sms.CONTENT_URI, rowId), values, null, null) > 0
        }.getOrElse { failed("update outgoing", it) > 0 }
    }

    override fun markAddressRead(address: String): Int {
        if (!isDefault() || address.isBlank()) return 0
        return runCatching {
            val values = ContentValues().apply { put(Telephony.Sms.READ, 1); put(Telephony.Sms.SEEN, 1) }
            resolver.update(Telephony.Sms.Inbox.CONTENT_URI, values, "${Telephony.Sms.ADDRESS} = ? AND ${Telephony.Sms.READ} = 0", arrayOf(address))
        }.getOrElse { failed("mark read", it).toInt() }
    }

    override fun markRead(rowId: Long): Boolean {
        if (!isDefault() || rowId <= 0L) return false
        return runCatching {
            val values = ContentValues().apply { put(Telephony.Sms.READ, 1); put(Telephony.Sms.SEEN, 1) }
            resolver.update(ContentUris.withAppendedId(Telephony.Sms.CONTENT_URI, rowId), values, null, null) > 0
        }.getOrElse { failed("mark one read", it) > 0 }
    }

    override fun delete(rowIds: List<Long>): Int {
        if (!isDefault() || rowIds.isEmpty()) return 0
        var removed = 0
        for (chunk in rowIds.filter { it > 0L }.chunked(DELETE_CHUNK)) {
            removed += runCatching {
                resolver.delete(Telephony.Sms.CONTENT_URI, "${Telephony.Sms._ID} IN (${chunk.joinToString(",") { "?" }})", chunk.map { it.toString() }.toTypedArray())
            }.getOrElse { failed("delete", it).toInt() }
        }
        return removed
    }

    override fun deleteAddress(address: String): Int {
        if (!isDefault() || address.isBlank()) return 0
        return runCatching {
            resolver.delete(Telephony.Sms.CONTENT_URI, "${Telephony.Sms.ADDRESS} = ?", arrayOf(address))
        }.getOrElse { failed("delete conversation", it).toInt() }
    }

    override fun insertPlaceholder(address: String, text: String, dateMillis: Long): Long {
        if (!isDefault()) return -1L
        return runCatching {
            val values = ContentValues().apply {
                put(Telephony.Sms.ADDRESS, address)
                put(Telephony.Sms.BODY, text)
                put(Telephony.Sms.DATE, dateMillis)
                put(Telephony.Sms.READ, 0)
                put(Telephony.Sms.SEEN, 0)
                put(Telephony.Sms.THREAD_ID, Telephony.Threads.getOrCreateThreadId(appContext, address))
            }
            resolver.insert(Telephony.Sms.Inbox.CONTENT_URI, values)?.let { ContentUris.parseId(it) } ?: -1L
        }.getOrElse { failed("insert placeholder", it) }
    }

    /** The exception's class only: its message could quote an address or a text. */
    private fun failed(what: String, error: Throwable): Long {
        DevLog.d("provider") { "$what refused: ${error.javaClass.simpleName}" }
        return -1L
    }

    private companion object {
        const val DELETE_CHUNK = 400
    }
}
