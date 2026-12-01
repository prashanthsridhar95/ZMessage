package com.zyke.message.domain.calendar

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

/**
 * Demo mode's calendar: made-up calendars and events around today, held in memory (writes work and vanish with the process). It never
 * touches the phone's provider, and every name says Demo so nothing passes for the person's own calendar.
 */
class DemoCalendarRepository(
    private val today: () -> LocalDate = { LocalDate.now() },
    private val zone: () -> ZoneId = { ZoneId.systemDefault() }
) : CalendarRepository {
    private val infos = listOf(
        CalendarInfo(
            DEMO_PERSONAL, "Demo personal", "demo@example.com", CalendarInfo.GOOGLE_TYPE, BLUE, writable = true, primary = true
        ),
        CalendarInfo(DEMO_WORK, "Demo work", "demo@example.com", CalendarInfo.GOOGLE_TYPE, GREEN, writable = true),
        CalendarInfo(DEMO_HOLIDAYS, "Demo holidays", "Subscribed", "subscribed", RED, writable = false)
    )
    private val added = CopyOnWriteArrayList<DeviceEvent>()
    private val removed = CopyOnWriteArrayList<Long>()
    private val changes = MutableStateFlow(0)
    private var nextId = FIRST_ADDED_ID

    override suspend fun calendars(): List<CalendarInfo> = infos

    override suspend fun events(fromMillis: Long, toMillis: Long): List<DeviceEvent> =
        (seeded(fromMillis, toMillis) + added).filter { it.id !in removed && it.endMillis >= fromMillis && it.startMillis < toMillis }
            .sortedBy { it.startMillis }

    override fun observeEvents(fromMillis: Long, toMillis: Long): Flow<List<DeviceEvent>> =
        changes.map { events(fromMillis, toMillis) }

    override suspend fun get(id: Long): DeviceEvent? {
        val day = today()
        val from = day.minusDays(SPAN).atStartOfDay(zone()).toInstant().toEpochMilli()
        val to = day.plusDays(SPAN).atStartOfDay(zone()).toInstant().toEpochMilli()
        return events(from, to)
            .firstOrNull { it.id == id }
    }

    override suspend fun search(query: String, fromMillis: Long, toMillis: Long): List<DeviceEvent> =
        events(fromMillis, toMillis).filter { event ->
            event.title.contains(query, ignoreCase = true) || event.location?.contains(query, ignoreCase = true) == true
        }

    override suspend fun create(draft: EventDraft): EventSaveResult {
        EventDrafts.problem(draft, infos.filter { it.writable })?.let { return EventSaveResult.Invalid(it) }
        val id = nextId++
        added += draft.toEvent(id)
        changes.value++
        return EventSaveResult.Saved(id)
    }

    override suspend fun update(draft: EventDraft): EventSaveResult {
        val id = draft.id ?: return EventSaveResult.Invalid(EventDraftProblem.NO_TITLE)
        added.removeAll { it.id == id }
        added += draft.toEvent(id)
        changes.value++
        return EventSaveResult.Saved(id)
    }

    override suspend fun delete(id: Long): Boolean {
        removed += id
        changes.value++
        return true
    }

    override suspend fun delete(id: Long, scope: EventScope, instanceStartMillis: Long): Boolean = delete(id)

    override suspend fun setVisible(calendarId: Long, visible: Boolean): Boolean = true

    private fun EventDraft.toEvent(id: Long) = DeviceEvent(
        id, calendarId, title, startMillis, endMillis, allDay, this.zone, location, description, repeatRule, reminders = reminders
    )

    /** One made-up event: where it falls and how long it is. */
    private class Slot(val id: Long, val calendar: Long, val title: String, val hour: Int, val minutes: Int, val place: String? = null)

    private fun seeded(fromMillis: Long, toMillis: Long): List<DeviceEvent> {
        val z = zone()
        val first = Instant.ofEpochMilli(fromMillis).atZone(z).toLocalDate().minusDays(1)
        val last = Instant.ofEpochMilli(toMillis).atZone(z).toLocalDate()
        val out = ArrayList<DeviceEvent>()
        var day = first
        while (!day.isAfter(last)) {
            val epoch = day.toEpochDay()
            if (day.dayOfWeek.value <= DayOfWeek.FRIDAY.value) {
                val standup = Slot(STANDUP_BASE + epoch, DEMO_WORK, "Demo team standup", STANDUP_HOUR, STANDUP_MINUTES, "Demo room")
                out += timed(standup, day, WEEKDAYS)
            }
            if (day.dayOfMonth == LUNCH_DAY) {
                val lunch = Slot(LUNCH_BASE + epoch, DEMO_PERSONAL, "Demo lunch with a friend", LUNCH_HOUR, HOUR_MINUTES, "Demo cafe")
                out += timed(lunch, day)
            }
            if (day.dayOfMonth == HOLIDAY_DAY) out += allDay(HOLIDAY_BASE + epoch, DEMO_HOLIDAYS, "Demo holiday", day)
            if (day.dayOfWeek == DayOfWeek.SATURDAY) {
                out += timed(Slot(GYM_BASE + epoch, DEMO_PERSONAL, "Demo run", RUN_HOUR, RUN_MINUTES), day)
            }
            day = day.plusDays(1)
        }
        out += timed(Slot(TODAY_ID, DEMO_PERSONAL, "Demo dentist", DENTIST_HOUR, DENTIST_MINUTES, "Demo clinic"), today())
        return out
    }

    private fun timed(slot: Slot, day: LocalDate, rule: String? = null): DeviceEvent {
        val z = zone()
        val start = day.atTime(slot.hour, 0).atZone(z).toInstant().toEpochMilli()
        return DeviceEvent(
            slot.id, slot.calendar, slot.title, start, start + slot.minutes * MS_PER_MINUTE, zone = z.id, location = slot.place,
            repeatRule = rule, reminders = listOf(EventReminder(REMINDER_MINUTES))
        )
    }

    private fun allDay(id: Long, calendar: Long, title: String, day: LocalDate): DeviceEvent {
        val start = day.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        return DeviceEvent(id, calendar, title, start, start + MS_PER_DAY, allDay = true, zone = "UTC")
    }

    companion object {
        const val DEMO_PERSONAL = 9_001L
        const val DEMO_WORK = 9_002L
        const val DEMO_HOLIDAYS = 9_003L
        private val BLUE = 0xFF4285F4.toInt()
        private val GREEN = 0xFF0F9D58.toInt()
        private val RED = 0xFFDB4437.toInt()
        private const val FIRST_ADDED_ID = 1_000_000L
        private const val STANDUP_BASE = 100_000L
        private const val LUNCH_BASE = 200_000L
        private const val HOLIDAY_BASE = 300_000L
        private const val GYM_BASE = 400_000L
        private const val TODAY_ID = 500_000L
        private const val STANDUP_HOUR = 10
        private const val STANDUP_MINUTES = 30
        private const val LUNCH_HOUR = 13
        private const val RUN_HOUR = 7
        private const val RUN_MINUTES = 45
        private const val DENTIST_HOUR = 16
        private const val DENTIST_MINUTES = 45
        private const val REMINDER_MINUTES = 10
        private const val HOUR_MINUTES = 60
        private const val LUNCH_DAY = 9
        private const val HOLIDAY_DAY = 25
        private const val SPAN = 60L
        private const val MS_PER_MINUTE = 60_000L
        private const val MS_PER_DAY = 86_400_000L
        private const val WEEKDAYS = "FREQ=WEEKLY;BYDAY=MO,TU,WE,TH,FR"
    }
}
