package com.zyke.message.data.phone

import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.database.Cursor
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.CallLog
import com.zyke.message.domain.phone.CallApps
import com.zyke.message.domain.phone.CallLogEntry
import com.zyke.message.domain.phone.CallLogRepository
import com.zyke.message.domain.phone.CallType
import com.zyke.message.domain.suite.SuiteLinks
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/**
 * [CallLogRepository] over `CallLog.Calls`. Reading needs READ_CALL_LOG and deleting needs WRITE_CALL_LOG: without them every read is an
 * empty list and every write is false, never a crash. It makes no network call and logs nothing (not a number, not a name). "Seen" is
 * the app's own record of when the person last opened Recents ([PhonePrefs]), so the badge clears without any write permission; the
 * provider's own `new` flag is cleared as well when WRITE_CALL_LOG happens to be granted. Calls that other apps log (WhatsApp,
 * Meet) are read like any other and carry the app's name, as Google's Phone app shows them.
 */
class CallLogAdapter(context: Context, private val prefs: PhonePrefs,
    private val clock: () -> Long = System::currentTimeMillis,
    private val networkNames: com.zyke.message.domain.phone.NetworkCallerNames = com.zyke.message.domain.phone.AppNetworkCallerNames
) : CallLogRepository {
    private val resolver: ContentResolver = (context.applicationContext ?: context).contentResolver
    private val packages: PackageManager = (context.applicationContext ?: context).packageManager
    private val labels = java.util.concurrent.ConcurrentHashMap<String, String>()

    override fun observeRecents(limit: Int): Flow<List<CallLogEntry>> = rows(limit)

    override fun observeHistory(number: String): Flow<List<CallLogEntry>> =
        rows(HISTORY_SCAN).map { all -> all.filter { it.number == number || SuiteLinks.sameNumber(it.number, number) } }

    override suspend fun clear(): Boolean = withContext(Dispatchers.IO) {
        try {
            resolver.delete(CallLog.Calls.CONTENT_URI, null, null)
            true
        } catch (_: SecurityException) {
            false
        }
    }

    override suspend fun delete(ids: List<Long>): Boolean = withContext(Dispatchers.IO) {
        try {
            ids.distinct().chunked(DELETE_CHUNK).forEach { chunk ->
                val marks = chunk.joinToString(",") { "?" }
                resolver.delete(CallLog.Calls.CONTENT_URI, "${CallLog.Calls._ID} IN ($marks)", chunk.map { it.toString() }.toTypedArray())
            }
            true
        } catch (_: SecurityException) {
            false
        }
    }

    override suspend fun markSeen() {
        withContext(Dispatchers.IO) {
            prefs.setSeenUpTo(clock())
            val values = ContentValues().apply { put(CallLog.Calls.NEW, 0) }
            try {
                resolver.update(
                    CallLog.Calls.CONTENT_URI, values, "${CallLog.Calls.NEW} = 1 AND ${CallLog.Calls.TYPE} = ?",
                    arrayOf(CallLog.Calls.MISSED_TYPE.toString())
                )
            } catch (_: SecurityException) {
                // Only the app's own record of "seen" is possible without WRITE_CALL_LOG, and that is already saved.
            }
            // Seen in History: the missed-call notification goes too.
            com.zyke.message.domain.phone.AppMissedCallAlerts.clear()
        }
    }

    override suspend fun unseenMissed(limit: Int): List<CallLogEntry> = withContext(Dispatchers.IO) {
        read(UNSEEN_SCAN).filter { it.type == CallType.MISSED && !it.seen }.take(limit)
    }

    /** The newest [limit] rows, read again each time the call log changes. */
    private fun rows(limit: Int): Flow<List<CallLogEntry>> = changes().conflate().map { read(limit) }.flowOn(Dispatchers.IO)

    private fun changes(): Flow<Unit> = callbackFlow {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                trySend(Unit)
            }
        }
        try {
            resolver.registerContentObserver(CallLog.Calls.CONTENT_URI, true, observer)
        } catch (_: SecurityException) {
            // No READ_CALL_LOG yet: one (empty) answer now, and the screen asks again once the permission is granted.
        }
        trySend(Unit)
        awaitClose { resolver.unregisterContentObserver(observer) }
    }

    private fun read(limit: Int): List<CallLogEntry> {
        val args = Bundle().apply {
            putInt(ContentResolver.QUERY_ARG_LIMIT, limit)
            putStringArray(ContentResolver.QUERY_ARG_SORT_COLUMNS, arrayOf(CallLog.Calls.DATE))
            putInt(ContentResolver.QUERY_ARG_SORT_DIRECTION, ContentResolver.QUERY_SORT_DIRECTION_DESCENDING)
        }
        return try {
            resolver.query(CallLog.Calls.CONTENT_URI, PROJECTION, args, null)?.use { cursor -> entries(cursor, limit) }.orEmpty()
        } catch (_: SecurityException) {
            emptyList()
        } catch (_: IllegalArgumentException) {
            emptyList()
        }
    }

    private fun entries(cursor: Cursor, limit: Int): List<CallLogEntry> {
        val seenUpTo = prefs.seenUpTo()
        val out = ArrayList<CallLogEntry>()
        while (cursor.moveToNext() && out.size < limit) {
            val type = typeOf(cursor.getInt(COL_TYPE))
            val date = cursor.getLong(COL_DATE).coerceAtLeast(0L)
            val unseen = cursor.getInt(COL_NEW) == 1 && date > seenUpTo
            val via = CallApps.packageOf(cursor.getString(COL_ACCOUNT)).takeIf { CallApps.isOtherApp(it) }
            val number = cursor.getString(COL_NUMBER).orEmpty()
            val cached = cursor.getString(COL_NAME)?.takeIf { it.isNotBlank() }
            out += CallLogEntry(
                id = cursor.getLong(COL_ID),
                number = number,
                name = cached,
                networkName = if (cached == null && number.isNotBlank()) networkNames.nameFor(number) else null,
                type = type,
                dateMillis = date,
                durationSeconds = cursor.getLong(COL_DURATION).coerceAtLeast(0L),
                seen = type != CallType.MISSED || !unseen,
                numberLabel = cursor.getString(COL_LABEL)?.takeIf { it.isNotBlank() },
                viaPackage = via,
                viaApp = via?.let(::appLabel)
            )
        }
        return out
    }

    /** The app's name as the phone shows it, read once per app; an app the system does not let Zyke see gets a known or plain name. */
    private fun appLabel(packageName: String): String = labels.getOrPut(packageName) {
        try {
            val label = packages.getApplicationLabel(packages.getApplicationInfo(packageName, 0)).toString()
            label.ifBlank { CallApps.fallbackLabel(packageName) }
        } catch (_: PackageManager.NameNotFoundException) {
            CallApps.fallbackLabel(packageName)
        }
    }

    private fun typeOf(type: Int): CallType = when (type) {
        CallLog.Calls.INCOMING_TYPE -> CallType.INCOMING
        CallLog.Calls.OUTGOING_TYPE -> CallType.OUTGOING
        CallLog.Calls.MISSED_TYPE -> CallType.MISSED
        CallLog.Calls.VOICEMAIL_TYPE -> CallType.VOICEMAIL
        CallLog.Calls.REJECTED_TYPE -> CallType.REJECTED
        CallLog.Calls.BLOCKED_TYPE -> CallType.BLOCKED
        else -> CallType.OTHER
    }

    private companion object {
        const val UNSEEN_SCAN = 100
        /** A number's whole history is found by comparing numbers in code (spellings differ), so this many recent rows are scanned. */
        const val HISTORY_SCAN = 2000
        const val DELETE_CHUNK = 400

        val PROJECTION = arrayOf(
            CallLog.Calls._ID, CallLog.Calls.NUMBER, CallLog.Calls.CACHED_NAME, CallLog.Calls.TYPE, CallLog.Calls.DATE,
            CallLog.Calls.DURATION, CallLog.Calls.NEW, CallLog.Calls.CACHED_NUMBER_LABEL, CallLog.Calls.PHONE_ACCOUNT_COMPONENT_NAME
        )
        const val COL_ID = 0
        const val COL_NUMBER = 1
        const val COL_NAME = 2
        const val COL_TYPE = 3
        const val COL_DATE = 4
        const val COL_DURATION = 5
        const val COL_NEW = 6
        const val COL_LABEL = 7
        const val COL_ACCOUNT = 8
    }
}
