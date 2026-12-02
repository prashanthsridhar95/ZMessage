package com.zyke.message.domain.calendar

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/** What saving an event did. */
sealed interface EventSaveResult {
    data class Saved(val id: Long) : EventSaveResult
    data class Invalid(val problem: EventDraftProblem) : EventSaveResult

    /** The write permission is missing, or the provider refused. */
    data object Failed : EventSaveResult
}

/**
 * The phone's calendars and events (`CalendarContract`), including the Google calendars already synced to the phone. Needs
 * READ_CALENDAR and (for the writes) WRITE_CALENDAR; without them the implementation gives empty results and failures. Writes go to the
 * provider and the account's sync adapter takes them from there; Zyke has no network code. Implemented in `data/calendar`.
 */
interface CalendarRepository : EventEdits {
    /** Every calendar of every account on the phone, with its colour and whether it can be written. */
    suspend fun calendars(): List<CalendarInfo>

    /** The occurrences (repeats expanded) that touch [fromMillis, toMillis), by start time; emits again when the provider changes. */
    fun observeEvents(fromMillis: Long, toMillis: Long): Flow<List<DeviceEvent>>

    suspend fun events(fromMillis: Long, toMillis: Long): List<DeviceEvent>

    suspend fun get(id: Long): DeviceEvent?

    suspend fun create(draft: EventDraft): EventSaveResult

    /** Updates the event [EventDraft.id] names; a draft without an id is [EventSaveResult.Invalid]. */
    suspend fun update(draft: EventDraft): EventSaveResult

    suspend fun delete(id: Long): Boolean

    /** Shows or hides a whole calendar in the phone's calendar apps. */
    suspend fun setVisible(calendarId: Long, visible: Boolean): Boolean

    /** The occurrences in [fromMillis, toMillis) whose title, place, notes or guests contain [query]. */
    suspend fun search(query: String, fromMillis: Long, toMillis: Long): List<DeviceEvent> = emptyList()

    /**
     * Deletes [scope] of the series [id]: just the occurrence that starts at [instanceStartMillis], it and the ones after it, or all of it.
     * A single event ignores the scope. False when the provider refused or the permission is missing.
     */
    suspend fun delete(id: Long, scope: EventScope, instanceStartMillis: Long): Boolean = scope == EventScope.ALL && delete(id)
}

/** The small changes made to an event that is already there: a drag on the grid, an answer to an invitation, the reminders. */
interface EventEdits {
    /** Changes only the start and end of the single event [id] (a drag on the grid). False when refused or not allowed. */
    suspend fun move(id: Long, startMillis: Long, endMillis: Long): Boolean = false

    /** Writes the person's own answer ([selfEmail] is their address on the event) to the guest list. */
    suspend fun setSelfStatus(id: Long, selfEmail: String, status: AttendeeStatus): Boolean = false

    /** Replaces the reminders of the event [id]. */
    suspend fun setReminders(id: Long, reminders: List<EventReminder>): Boolean = false
}

/** How much of a repeating event a change or a delete touches. */
enum class EventScope { THIS, FOLLOWING, ALL }

/** No calendars, no events, nothing saved: previews, tests, Demo mode and a phone where the permission is missing. */
object NoCalendarRepository : CalendarRepository {
    override suspend fun calendars(): List<CalendarInfo> = emptyList()
    override fun observeEvents(fromMillis: Long, toMillis: Long): Flow<List<DeviceEvent>> = flowOf(emptyList())
    override suspend fun events(fromMillis: Long, toMillis: Long): List<DeviceEvent> = emptyList()
    override suspend fun get(id: Long): DeviceEvent? = null
    override suspend fun create(draft: EventDraft): EventSaveResult = EventSaveResult.Failed
    override suspend fun update(draft: EventDraft): EventSaveResult = EventSaveResult.Failed
    override suspend fun delete(id: Long): Boolean = false
    override suspend fun setVisible(calendarId: Long, visible: Boolean): Boolean = false
}
