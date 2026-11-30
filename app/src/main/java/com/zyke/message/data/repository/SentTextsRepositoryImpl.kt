package com.zyke.message.data.repository

import android.content.Context
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Telephony
import com.zyke.message.domain.messaging.SendState
import com.zyke.message.domain.messaging.SentText
import com.zyke.message.domain.messaging.SentTextsRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

/**
 * The texts this phone sent, read from the phone's SMS store (sent, outbox, queued and failed rows). Read only: nothing is written here. They
 * are kept apart from the inbox on purpose, so a text the person typed is never classified, counted as money or shown on Home.
 */
class SentTextsRepositoryImpl(
    context: Context,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO
) : SentTextsRepository {
    private val resolver = context.applicationContext.contentResolver

    @OptIn(FlowPreview::class)
    override fun observe(): Flow<List<SentText>> = callbackFlow {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                trySend(Unit)
            }
        }
        resolver.registerContentObserver(Telephony.Sms.CONTENT_URI, true, observer)
        trySend(Unit)
        awaitClose { resolver.unregisterContentObserver(observer) }
    }.debounce(DEBOUNCE_MILLIS).conflate().map { read() }.flowOn(dispatcher)

    /** Empty without the SMS permission (the provider refuses the query), never a crash. */
    private fun read(): List<SentText> = try {
        val out = ArrayList<SentText>()
        resolver.query(
            Telephony.Sms.CONTENT_URI,
            arrayOf(Telephony.Sms._ID, Telephony.Sms.ADDRESS, Telephony.Sms.BODY, Telephony.Sms.DATE, Telephony.Sms.TYPE, Telephony.Sms.STATUS),
            "${Telephony.Sms.TYPE} IN (?,?,?,?)",
            arrayOf(
                Telephony.TextBasedSmsColumns.MESSAGE_TYPE_SENT, Telephony.TextBasedSmsColumns.MESSAGE_TYPE_OUTBOX,
                Telephony.TextBasedSmsColumns.MESSAGE_TYPE_FAILED, Telephony.TextBasedSmsColumns.MESSAGE_TYPE_QUEUED
            ).map { it.toString() }.toTypedArray(),
            "${Telephony.Sms.DATE} DESC"
        )?.use { cursor ->
            while (cursor.moveToNext() && out.size < LIMIT) {
                val address = cursor.getString(1) ?: continue
                val state = when (cursor.getInt(4)) {
                    Telephony.TextBasedSmsColumns.MESSAGE_TYPE_FAILED -> SendState.FAILED
                    Telephony.TextBasedSmsColumns.MESSAGE_TYPE_QUEUED, Telephony.TextBasedSmsColumns.MESSAGE_TYPE_OUTBOX -> SendState.QUEUED
                    else -> if (cursor.getInt(5) == Telephony.TextBasedSmsColumns.STATUS_COMPLETE) SendState.DELIVERED else SendState.SENT
                }
                out += SentText(cursor.getLong(0), address, cursor.getString(2).orEmpty(), cursor.getLong(3), state)
            }
        }
        out
    } catch (denied: SecurityException) {
        emptyList()
    }

    private companion object {
        const val DEBOUNCE_MILLIS = 300L
        const val LIMIT = 3_000
    }
}
