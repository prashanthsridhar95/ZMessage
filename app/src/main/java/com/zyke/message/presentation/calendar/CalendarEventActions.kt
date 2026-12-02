package com.zyke.message.presentation.calendar

import com.zyke.message.domain.calendar.AttendeeStatus
import com.zyke.message.domain.calendar.CalendarRepository
import com.zyke.message.domain.calendar.DeviceEvent
import com.zyke.message.domain.calendar.EventDraftFactory
import com.zyke.message.domain.calendar.EventReminder
import com.zyke.message.domain.calendar.EventSaveResult
import com.zyke.message.domain.calendar.IcsExport
import com.zyke.message.presentation.calendar.CalendarContract.Effect
import com.zyke.message.presentation.calendar.CalendarContract.State
import java.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * What a person does to an event that is already there, apart from the form and the delete questions: drag it on the grid, answer its
 * invitation, change its reminders, open its meeting link, copy, share or duplicate it. Each write goes through [requireWrite] (the
 * permission explanation comes first the first time) and tells the person with a snackbar; moves, answers and deletes can be undone.
 */
internal class CalendarEventActions(
    private val calendar: CalendarRepository,
    private val scope: CoroutineScope,
    private val state: () -> State,
    private val reduce: ((State) -> State) -> Unit,
    private val emit: (Effect) -> Unit,
    private val requireWrite: (() -> Unit) -> Unit,
    private val clock: () -> Instant
) {
    private sealed interface Undo {
        data class Deleted(val event: DeviceEvent) : Undo
        data class Moved(val id: Long, val startMillis: Long, val endMillis: Long) : Undo
    }

    private var undo: Undo? = null

    /** Does what an event-page or grid [intent] asks; the view model passes these on as they are. */
    fun handle(intent: CalendarContract.Intent) {
        when (intent) {
            is CalendarContract.Intent.EventRescheduled -> reschedule(intent.event, intent.startMillis, intent.endMillis)
            is CalendarContract.Intent.RsvpChosen -> answer(intent.status)
            is CalendarContract.Intent.ReminderAddedToEvent -> reminder(intent.minutes, add = true)
            is CalendarContract.Intent.ReminderRemovedFromEvent -> reminder(intent.minutes, add = false)
            CalendarContract.Intent.JoinTapped -> join()
            CalendarContract.Intent.LocationCopied -> copyLocation()
            CalendarContract.Intent.ShareTapped -> share()
            else -> duplicate()
        }
    }

    fun deleted(event: DeviceEvent) {
        undo = Undo.Deleted(event)
    }

    fun undoLast() {
        val last = undo ?: return
        undo = null
        requireWrite {
            scope.launch {
                when (last) {
                    is Undo.Deleted -> {
                        val result = calendar.create(EventDraftFactory.fromEvent(last.event).copy(id = null))
                        emit(Effect.Say(if (result is EventSaveResult.Saved) "Event restored" else "Could not restore the event"))
                    }
                    is Undo.Moved -> {
                        val ok = calendar.move(last.id, last.startMillis, last.endMillis)
                        emit(Effect.Say(if (ok) "Move undone" else "Could not undo the move"))
                    }
                }
            }
        }
    }

    /** A block was dragged or stretched. A repeating event is not moved by a drag: that would change every one of them. */
    fun reschedule(event: DeviceEvent, startMillis: Long, endMillis: Long) {
        if (event.repeats) {
            emit(Effect.Say("Open a repeating event to change it"))
            return
        }
        if (startMillis == event.startMillis && endMillis == event.endMillis) return
        showTimes(event, startMillis, endMillis)
        requireWrite {
            scope.launch {
                val ok = calendar.move(event.id, startMillis, endMillis)
                if (ok) {
                    undo = Undo.Moved(event.id, event.startMillis, event.endMillis)
                    emit(Effect.ShowUndo("Moved ${event.title.ifBlank { "event" }}"))
                } else {
                    showTimes(event, event.startMillis, event.endMillis)
                    emit(Effect.Say("Could not move the event"))
                }
            }
        }
    }

    private fun showTimes(event: DeviceEvent, startMillis: Long, endMillis: Long) {
        reduce { shown ->
            val events = shown.rawEvents.map { moved(it, event, startMillis, endMillis) }
            CalendarContract.rebuilt(shown.copy(rawEvents = events))
        }
    }

    private fun moved(candidate: DeviceEvent, target: DeviceEvent, start: Long, end: Long): DeviceEvent =
        if (candidate.id == target.id && !candidate.allDay) candidate.copy(startMillis = start, endMillis = end) else candidate

    /** The person's answer to an invitation (Yes, Maybe, No). */
    fun answer(status: AttendeeStatus) {
        val open = state().detail ?: return
        val email = open.selfEmail ?: return
        reduce { shown -> shown.copy(detail = shown.detail?.let { withAnswer(it, email, status) }) }
        requireWrite {
            scope.launch {
                val ok = calendar.setSelfStatus(open.event.id, email, status)
                emit(Effect.Say(if (ok) "Your answer: ${answerWord(status)}" else "Could not send your answer"))
            }
        }
    }

    private fun withAnswer(open: CalendarContract.Detail, email: String, status: AttendeeStatus): CalendarContract.Detail {
        val guests = open.event.attendees.map { if (it.email.equals(email, ignoreCase = true)) it.copy(status = status) else it }
        return open.copy(event = open.event.copy(attendees = guests, selfStatus = status))
    }

    private fun answerWord(status: AttendeeStatus): String = when (status) {
        AttendeeStatus.ACCEPTED -> "Yes"
        AttendeeStatus.TENTATIVE -> "Maybe"
        AttendeeStatus.DECLINED -> "No"
        else -> "none"
    }

    /** Adds ([add] true) or removes a reminder of the open event, straight from its page. */
    fun reminder(minutes: Int, add: Boolean) {
        val open = state().detail ?: return
        val current = open.event.reminders
        val next = if (add) (current + EventReminder(minutes)).distinctBy { it.minutesBefore }.sortedBy { it.minutesBefore }
        else current.filter { it.minutesBefore != minutes }
        reduce { shown -> shown.copy(detail = shown.detail?.let { it.copy(event = it.event.copy(reminders = next)) }) }
        requireWrite {
            scope.launch {
                if (!calendar.setReminders(open.event.id, next)) emit(Effect.Say("Could not change the reminders"))
            }
        }
    }

    fun join() {
        state().detail?.conference?.let { emit(Effect.OpenUrl(it.url)) }
    }

    fun copyLocation() {
        state().detail?.event?.location?.let {
            emit(Effect.CopyText(it))
            emit(Effect.Say("Place copied"))
        }
    }

    fun share() {
        val event = state().detail?.let { it.series ?: it.event } ?: return
        emit(Effect.ShareIcs(IcsExport.fileName(event), IcsExport.event(event, clock())))
    }

    fun duplicate() {
        val open = state().detail ?: return
        val source = open.series ?: open.event
        val draft = EventDraftFactory.fromEvent(source).copy(id = null)
        reduce { shown ->
            shown.copy(detail = null, editor = EditorState.from(draft, shown.zone).copy(dirty = true))
        }
    }
}
