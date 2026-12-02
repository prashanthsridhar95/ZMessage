package com.zyke.message.presentation.calendar

import com.zyke.message.domain.calendar.EventDraft
import com.zyke.message.domain.calendar.EventDraftFactory
import com.zyke.message.domain.calendar.EventAvailability
import com.zyke.message.domain.calendar.EventDraftProblem
import com.zyke.message.domain.calendar.EventVisibility
import com.zyke.message.domain.calendar.EventFormat
import com.zyke.message.domain.calendar.EventReminder
import com.zyke.message.domain.calendar.QuickAdd
import com.zyke.message.domain.calendar.QuickAddResult
import com.zyke.message.domain.calendar.Recurrence
import com.zyke.message.domain.calendar.RepeatRule
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

/** What the event form holds while the person edits: plain values, turned into an [EventDraft] when saved. */
data class EditorState(
    val id: Long?,
    val calendarId: Long?,
    val zoneId: String,
    val startDate: LocalDate,
    val startTime: LocalTime,
    val endDate: LocalDate,
    val endTime: LocalTime,
    val title: String = "",
    val allDay: Boolean = false,
    val location: String = "",
    val notes: String = "",
    val reminders: List<Int> = emptyList(),
    val repeat: RepeatRule? = null,
    /** A repeat rule the form cannot show is kept as it was unless the person picks another. */
    val keptRule: String? = null,
    val availability: EventAvailability = EventAvailability.BUSY,
    val visibility: EventVisibility = EventVisibility.DEFAULT,
    /** People to invite (a new event only); the calendar's account sends the invitations. */
    val guests: List<String> = emptyList(),
    /** The event's own colour, or null for its calendar's. */
    val colorArgb: Int? = null,
    val quickText: String = "",
    val quickPreview: String? = null,
    /** The start of the occurrence that was opened, for a series. */
    val instanceStart: Long? = null,
    val inSeries: Boolean = false,
    val problem: EventDraftProblem? = null,
    val saving: Boolean = false,
    val failed: Boolean = false,
    val dirty: Boolean = false
) {
    val isNew: Boolean get() = id == null
    val zone: ZoneId get() = runCatching { ZoneId.of(zoneId) }.getOrDefault(ZoneId.systemDefault())

    private fun startAt(): LocalDateTime = startDate.atTime(startTime)
    private fun endAt(): LocalDateTime = endDate.atTime(endTime)

    /** The draft to validate and save. An all-day event is whole days in UTC, its end the start of the day after the last day. */
    fun toDraft(): EventDraft {
        val rule = keptRule ?: repeat?.let { Recurrence.build(it, allDay) }
        val common = EventDraft(
            id = id, calendarId = calendarId ?: NO_CALENDAR, title = title.trim(), startMillis = 0, endMillis = 0, allDay = allDay,
            location = location.trim().ifEmpty { null }, description = notes.trim().ifEmpty { null },
            reminders = reminders.distinct().sorted().map { EventReminder(it) }, repeatRule = rule,
            availability = availability, visibility = visibility, guests = guests, colorArgb = colorArgb
        )
        if (allDay) {
            val start = startDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
            val end = maxOf(endDate, startDate).plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
            return common.copy(zone = "UTC", startMillis = start, endMillis = end)
        }
        return common.copy(
            zone = zoneId, startMillis = startAt().atZone(zone).toInstant().toEpochMilli(),
                endMillis = endAt().atZone(zone).toInstant().toEpochMilli()
        )
    }

    companion object {
        const val NO_CALENDAR = -1L
        private const val DEFAULT_HOUR = 9

        /** The form for [draft]; [zone] is the zone the times are shown and edited in. */
        fun from(draft: EventDraft, zone: ZoneId, instanceStart: Long? = null, inSeries: Boolean = false): EditorState {
            val rule = draft.repeatRule?.takeIf { it.isNotBlank() }
            val parsed = Recurrence.parse(rule)
            val common = EditorState(
                id = draft.id, calendarId = draft.calendarId.takeIf { it != NO_CALENDAR },
                    zoneId = if (draft.allDay) zone.id else draft.zone,
                startDate = LocalDate.now(), startTime = LocalTime.of(DEFAULT_HOUR, 0), endDate = LocalDate.now(),
                    endTime = LocalTime.of(DEFAULT_HOUR + 1, 0),
                title = draft.title, allDay = draft.allDay, location = draft.location.orEmpty(), notes = draft.description.orEmpty(),
                reminders = draft.reminders.map { it.minutesBefore }, repeat = parsed,
                    keptRule = if (rule != null && parsed == null) rule else null,
                instanceStart = instanceStart, inSeries = inSeries,
                availability = draft.availability, visibility = draft.visibility, guests = draft.guests, colorArgb = draft.colorArgb
            )
            if (draft.allDay) {
                val (first, last) = EventDraftFactory.allDayDates(draft)
                return common.copy(startDate = first, endDate = last)
            }
            val own = runCatching { ZoneId.of(draft.zone) }.getOrDefault(zone)
            val start = Instant.ofEpochMilli(draft.startMillis).atZone(own)
            val end = Instant.ofEpochMilli(maxOf(draft.endMillis, draft.startMillis)).atZone(own)
            return common.copy(
                zoneId = own.id, startDate = start.toLocalDate(), startTime = start.toLocalTime(), endDate = end.toLocalDate(),
                    endTime = end.toLocalTime()
            )
        }
    }
}

/** What the person does in the form. */
sealed interface EditorIntent {
    data class TitleChanged(val text: String) : EditorIntent
    data class AllDayChanged(val on: Boolean) : EditorIntent
    data class StartDateChanged(val date: LocalDate) : EditorIntent
    data class StartTimeChanged(val time: LocalTime) : EditorIntent
    data class EndDateChanged(val date: LocalDate) : EditorIntent
    data class EndTimeChanged(val time: LocalTime) : EditorIntent
    data class LocationChanged(val text: String) : EditorIntent
    data class NotesChanged(val text: String) : EditorIntent
    data class ReminderAdded(val minutes: Int) : EditorIntent
    data class ReminderRemoved(val minutes: Int) : EditorIntent
    data class RepeatChosen(val rule: RepeatRule?) : EditorIntent
    data class CalendarChosen(val id: Long) : EditorIntent
    data class AvailabilityChanged(val value: EventAvailability) : EditorIntent
    data class VisibilityChanged(val value: EventVisibility) : EditorIntent
    data class GuestAdded(val email: String) : EditorIntent
    data class GuestRemoved(val email: String) : EditorIntent
    data class ColorChosen(val argb: Int?) : EditorIntent
    data class QuickAddChanged(val text: String) : EditorIntent
    data object QuickAddApplied : EditorIntent
}

/** The pure step "form + what the person did = new form"; [today] and [now] come from the caller so it is tested without a clock. */
object EditorReducer {
    private const val MAX_REMINDERS = 5

    fun reduce(state: EditorState, intent: EditorIntent, today: LocalDate, now: LocalDateTime): EditorState {
        val next = when (intent) {
            is EditorIntent.TitleChanged -> state.copy(title = intent.text)
            is EditorIntent.AllDayChanged -> allDay(state, intent.on)
            is EditorIntent.StartDateChanged -> moveStart(state, intent.date.atTime(state.startTime))
            is EditorIntent.StartTimeChanged -> moveStart(state, state.startDate.atTime(intent.time))
            is EditorIntent.EndDateChanged -> moveEnd(state, intent.date.atTime(state.endTime))
            is EditorIntent.EndTimeChanged -> moveEnd(state, state.endDate.atTime(intent.time))
            is EditorIntent.LocationChanged -> state.copy(location = intent.text)
            is EditorIntent.NotesChanged -> state.copy(notes = intent.text)
            is EditorIntent.ReminderAdded -> reminderAdded(state, intent.minutes)
            is EditorIntent.ReminderRemoved -> state.copy(reminders = state.reminders - intent.minutes)
            is EditorIntent.RepeatChosen -> state.copy(repeat = intent.rule, keptRule = null)
            is EditorIntent.CalendarChosen -> state.copy(calendarId = intent.id)
            is EditorIntent.AvailabilityChanged -> state.copy(availability = intent.value)
            is EditorIntent.VisibilityChanged -> state.copy(visibility = intent.value)
            is EditorIntent.GuestAdded -> guestAdded(state, intent.email)
            is EditorIntent.GuestRemoved -> state.copy(guests = state.guests - intent.email)
            is EditorIntent.ColorChosen -> state.copy(colorArgb = intent.argb)
            is EditorIntent.QuickAddChanged -> quickText(state, intent.text, today)
            is EditorIntent.QuickAddApplied -> quickApplied(state, today, now)
        }
        val quick = intent is EditorIntent.QuickAddChanged
        return next.copy(problem = null, failed = false, dirty = state.dirty || !quick)
    }

    private fun allDay(state: EditorState, on: Boolean): EditorState =
        if (on == state.allDay) state
        else if (on) state.copy(allDay = true, endDate = maxOf(state.endDate, state.startDate))
        else state.copy(allDay = false, endDate = state.startDate, startTime = LocalTime.of(NINE, 0), endTime = LocalTime.of(NINE + 1, 0))

    private const val NINE = 9

    /** Moving the start moves the end with it, so the length stays what it was; for an all-day event the end day moves by the same days. */
    private fun moveStart(state: EditorState, start: LocalDateTime): EditorState {
        if (state.allDay) {
            val days = java.time.temporal.ChronoUnit.DAYS.between(state.startDate, start.toLocalDate())
            return state.copy(startDate = start.toLocalDate(), endDate = state.endDate.plusDays(days))
        }
        val length = java.time.Duration.between(state.startDate.atTime(state.startTime), state.endDate.atTime(state.endTime))
        val end = start.plus(length)
        return state.copy(startDate = start.toLocalDate(), startTime = start.toLocalTime(), endDate = end.toLocalDate(),
            endTime = end.toLocalTime())
    }

    /** An end before the start is pulled up to the start. */
    private fun moveEnd(state: EditorState, end: LocalDateTime): EditorState {
        if (state.allDay) return state.copy(endDate = maxOf(end.toLocalDate(), state.startDate))
        val start = state.startDate.atTime(state.startTime)
        val fixed = if (end.isBefore(start)) start else end
        return state.copy(endDate = fixed.toLocalDate(), endTime = fixed.toLocalTime())
    }

    /** An address with an @ and a dot after it, once; anything else is ignored. */
    private fun guestAdded(state: EditorState, email: String): EditorState {
        val clean = email.trim()
        val ok = clean.indexOf('@') in 1 until clean.lastIndexOf('.') && !clean.contains(' ')
        return if (!ok || state.guests.any { it.equals(clean, ignoreCase = true) }) state else state.copy(guests = state.guests + clean)
    }

    private fun reminderAdded(state: EditorState, minutes: Int): EditorState =
        if (minutes in state.reminders || state.reminders.size >= MAX_REMINDERS) state
        else state.copy(reminders = (state.reminders + minutes).sorted())

    private fun quickText(state: EditorState, text: String, today: LocalDate): EditorState {
        val result = QuickAdd.parse(text, today)
        return state.copy(quickText = text, quickPreview = if (text.isBlank() || !result.understood) null else preview(result, today))
    }

    private fun quickApplied(state: EditorState, today: LocalDate, now: LocalDateTime): EditorState {
        if (state.quickText.isBlank()) return state
        val result = QuickAdd.parse(state.quickText, today)
        val zone = state.zone
        val base = state.toDraft().copy(allDay = false, zone = zone.id,
            startMillis = state.startDate.atTime(state.startTime).atZone(zone).toInstant().toEpochMilli(),
            endMillis = state.endDate.atTime(state.endTime).atZone(zone).toInstant().toEpochMilli())
        val draft = EventDraftFactory.fromQuickAdd(result, base, today, now)
        val filled = EditorState.from(draft.copy(description = state.notes.ifBlank { null }, reminders = base.reminders), zone,
            state.instanceStart, state.inSeries)
        return filled.copy(
            calendarId = state.calendarId, reminders = state.reminders, notes = state.notes, quickText = "", quickPreview = null,
            location = result.location ?: state.location, dirty = true, repeat = result.repeat ?: state.repeat,
                keptRule = if (result.repeat == null) state.keptRule else null
        )
    }

    /** "Wed 2 Dec, 1:00 PM, repeats every month": what the words were understood as, shown under the field. */
    fun preview(result: QuickAddResult, today: LocalDate, locale: Locale = Locale.getDefault()): String {
        val parts = ArrayList<String>()
        result.date?.let { parts += EventFormat.dayLabel(it, today, locale) }
        if (result.allDay) parts += "all day"
        result.start?.let { start ->
            val clock = DateTimeFormatter.ofPattern("h:mm a", locale)
            parts += result.end?.let { "${clock.format(start)} - ${clock.format(it)}" } ?: clock.format(start)
        }
        result.durationMinutes?.let { parts += "$it min" }
        result.repeat?.let { parts += Recurrence.summary(it, locale).replaceFirstChar { c -> c.lowercase() } }
        result.location?.let { parts += "at $it" }
        return parts.joinToString(", ")
    }
}
