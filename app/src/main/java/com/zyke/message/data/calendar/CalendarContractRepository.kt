package com.zyke.message.data.calendar

import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.CalendarContract
import com.zyke.message.domain.calendar.AttendeeStatus
import com.zyke.message.domain.calendar.CalendarInfo
import com.zyke.message.domain.calendar.CalendarRepository
import com.zyke.message.domain.calendar.DeviceEvent
import com.zyke.message.domain.calendar.EventDraft
import com.zyke.message.domain.calendar.EventDrafts
import com.zyke.message.domain.calendar.EventDuration
import com.zyke.message.domain.calendar.EventReminder
import com.zyke.message.domain.calendar.EventSaveResult
import com.zyke.message.domain.calendar.EventScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.withContext

/**
 * [CalendarRepository] over `CalendarContract`: the phone's own provider, which holds the Google calendars Google's sync adapter put there.
 * Every call runs off the main thread and answers empty or "failed" when the permission is missing (a SecurityException) rather than
 * throwing. Writes are made as the app, not as a sync adapter, so Google's adapter sees them as the person's changes and sends them.
 * Nothing here touches the network or logs a title.
 */
class CalendarContractRepository(context: Context) : CalendarRepository {
    private val resolver: ContentResolver = (context.applicationContext ?: context).contentResolver
    private val sql = CalendarEventSql(resolver)

    override suspend fun calendars(): List<CalendarInfo> = withContext(Dispatchers.IO) {
        runCatching {
            resolver.query(
                CalendarContract.Calendars.CONTENT_URI, CalendarRows.calendarColumns, null, null,
                "${CalendarContract.Calendars.ACCOUNT_NAME}, ${CalendarContract.Calendars.CALENDAR_DISPLAY_NAME}"
            )?.use { c -> c.mapRows(CalendarRows::calendar) }.orEmpty()
        }.getOrDefault(emptyList())
    }

    override suspend fun events(fromMillis: Long, toMillis: Long): List<DeviceEvent> = withContext(Dispatchers.IO) {
        runCatching { readInstances(CalendarContract.Instances.CONTENT_URI.buildUpon(), fromMillis, toMillis,
            null) }.getOrDefault(emptyList())
    }

    override suspend fun search(query: String, fromMillis: Long, toMillis: Long): List<DeviceEvent> = withContext(Dispatchers.IO) {
        if (query.isBlank()) return@withContext emptyList()
        runCatching { readInstances(CalendarContract.Instances.CONTENT_SEARCH_URI.buildUpon(), fromMillis, toMillis, query.trim()) }
            .getOrDefault(emptyList())
    }

    private fun readInstances(builder: Uri.Builder, from: Long, to: Long, query: String?): List<DeviceEvent> {
        ContentUris.appendId(builder, from)
        ContentUris.appendId(builder, to)
        if (query != null) builder.appendPath(query)
        return resolver.query(
            builder.build(), CalendarRows.instanceColumns, null, null, "${CalendarContract.Instances.BEGIN} ASC"
        )?.use { c -> c.mapRows(CalendarRows::instance) }.orEmpty()
    }

    /** The provider announces a change anywhere in the calendar data; the list is read again (changes arriving together are folded into one read). */
    override fun observeEvents(fromMillis: Long, toMillis: Long): Flow<List<DeviceEvent>> =
        changes().onStart { emit(Unit) }.conflate().map { events(fromMillis, toMillis) }.flowOn(Dispatchers.IO)

    private fun changes(): Flow<Unit> = callbackFlow {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                trySend(Unit)
            }
        }
        val registered = runCatching { resolver.registerContentObserver(CalendarContract.CONTENT_URI, true, observer) }.isSuccess
        awaitClose { if (registered) resolver.unregisterContentObserver(observer) }
    }

    override suspend fun get(id: Long): DeviceEvent? = withContext(Dispatchers.IO) {
        runCatching {
            val row = resolver.query(sql.eventUri(id), CalendarRows.eventColumns, null, null, null)?.use { c ->
                if (c.moveToFirst()) CalendarRows.event(c) else null
            } ?: return@runCatching null
            row.copy(reminders = sql.reminders(id), attendees = sql.attendees(id))
        }.getOrNull()
    }

    override suspend fun create(draft: EventDraft): EventSaveResult = withContext(Dispatchers.IO) {
        EventDrafts.problem(draft, writableCalendars())?.let { return@withContext EventSaveResult.Invalid(it) }
        runCatching {
            val uri = resolver.insert(CalendarContract.Events.CONTENT_URI, sql.values(draft)) ?: return@runCatching EventSaveResult.Failed
            val id = ContentUris.parseId(uri)
            sql.writeReminders(id, draft)
            sql.writeGuests(id, draft.guests)
            EventSaveResult.Saved(id)
        }.getOrDefault(EventSaveResult.Failed)
    }

    override suspend fun move(id: Long, startMillis: Long, endMillis: Long): Boolean = withContext(Dispatchers.IO) {
        runCatching { endMillis > startMillis && sql.writeTimes(id, startMillis, endMillis) }.getOrDefault(false)
    }

    override suspend fun setSelfStatus(id: Long, selfEmail: String, status: AttendeeStatus): Boolean = withContext(Dispatchers.IO) {
        runCatching { sql.writeSelfStatus(id, selfEmail, CalendarRows.statusValue(status)) }.getOrDefault(false)
    }

    override suspend fun setReminders(id: Long, reminders: List<EventReminder>): Boolean = withContext(Dispatchers.IO) {
        runCatching { sql.replaceReminders(id, reminders); true }.getOrDefault(false)
    }

    override suspend fun update(draft: EventDraft): EventSaveResult = withContext(Dispatchers.IO) {
        val id = draft.id ?: return@withContext EventSaveResult.Invalid(com.zyke.message.domain.calendar.EventDraftProblem.NO_CALENDAR)
        EventDrafts.problem(draft, writableCalendars())?.let { return@withContext EventSaveResult.Invalid(it) }
        runCatching {
            if (resolver.update(sql.eventUri(id), sql.values(draft), null, null) < 1) return@runCatching EventSaveResult.Failed
            resolver.delete(CalendarContract.Reminders.CONTENT_URI, "${CalendarContract.Reminders.EVENT_ID} = ?", arrayOf(id.toString()))
            sql.writeReminders(id, draft)
            EventSaveResult.Saved(id)
        }.getOrDefault(EventSaveResult.Failed)
    }

    override suspend fun delete(id: Long): Boolean = withContext(Dispatchers.IO) {
        runCatching { resolver.delete(sql.eventUri(id), null, null) > 0 }.getOrDefault(false)
    }

    /**
     * "This event": the provider's own way, an exception row for that start time marked cancelled. "This and the following": the series
     * ends just before it (and goes altogether when it is the first). "All": the series is deleted. A single event is simply deleted.
     */
    override suspend fun delete(id: Long, scope: EventScope, instanceStartMillis: Long): Boolean = withContext(Dispatchers.IO) {
        val event = runCatching {
            resolver.query(sql.eventUri(id), CalendarRows.eventColumns, null, null,
                null)?.use { c -> if (c.moveToFirst()) CalendarRows.event(c) else null }
        }.getOrNull()
        val rule = event?.repeatRule
        when {
            event == null -> false
            scope == EventScope.ALL || rule == null -> delete(id)
            scope == EventScope.THIS -> cancelOne(id, instanceStartMillis)
            instanceStartMillis <= event.startMillis -> delete(id)
            else -> endSeries(id, EventDuration.endedBefore(rule, instanceStartMillis, event.allDay))
        }
    }

    private fun cancelOne(id: Long, instanceStartMillis: Long): Boolean = runCatching {
        val values = ContentValues().apply {
            put(CalendarContract.Events.ORIGINAL_INSTANCE_TIME, instanceStartMillis)
            put(CalendarContract.Events.STATUS, CalendarContract.Events.STATUS_CANCELED)
        }
        resolver.insert(ContentUris.withAppendedId(CalendarContract.Events.CONTENT_EXCEPTION_URI, id), values) != null
    }.getOrDefault(false)

    private fun endSeries(id: Long, rule: String): Boolean = runCatching {
        resolver.update(sql.eventUri(id), ContentValues().apply { put(CalendarContract.Events.RRULE, rule) }, null, null) > 0
    }.getOrDefault(false)

    override suspend fun setVisible(calendarId: Long, visible: Boolean): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val values = ContentValues().apply { put(CalendarContract.Calendars.VISIBLE, if (visible) 1 else 0) }
            resolver.update(ContentUris.withAppendedId(CalendarContract.Calendars.CONTENT_URI, calendarId), values, null, null) > 0
        }.getOrDefault(false)
    }

    private suspend fun writableCalendars(): List<CalendarInfo> = calendars().filter { it.writable }
}
