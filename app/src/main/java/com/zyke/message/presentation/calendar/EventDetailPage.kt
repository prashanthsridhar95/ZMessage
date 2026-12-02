package com.zyke.message.presentation.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.selection.SelectionContainer
import com.zyke.message.presentation.common.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import com.zyke.message.domain.calendar.AttendeeStatus
import com.zyke.message.domain.calendar.DeviceEvent
import com.zyke.message.domain.calendar.EventFormat
import com.zyke.message.domain.calendar.Recurrence
import com.zyke.message.presentation.calendar.CalendarContract.Detail
import com.zyke.message.presentation.calendar.CalendarContract.Intent
import com.zyke.message.presentation.calendar.CalendarContract.State
import com.zyke.message.presentation.common.AppPage
import com.zyke.message.presentation.suite.SuiteAction
import com.zyke.message.presentation.suite.SuiteActionButton
import com.zyke.message.presentation.suite.SuiteActionChip
import com.zyke.message.presentation.suite.SuiteChip
import com.zyke.message.presentation.suite.SuiteActionPair
import com.zyke.message.presentation.suite.SuiteIcons
import com.zyke.message.presentation.suite.SuiteMetrics
import com.zyke.message.presentation.suite.SuiteTheme
import com.zyke.message.presentation.suite.SuiteTray
import com.zyke.message.presentation.suite.SuiteType
import com.zyke.message.presentation.theme.AppShapes
import com.zyke.message.presentation.theme.Spacing

private const val MAX_GUESTS_SHOWN = 5

/**
 * One event: a header on the accent wash (title, when, repeat), then trays: the numbers in it (call or WhatsApp), where (with "Open in maps"),
 * which calendar and account, its reminders and guests, its notes and, for a birthday, the contact. Edit and Delete are pinned under it as the
 * suite's bold pair; a read-only calendar has neither.
 */
@Composable
internal fun EventDetailPage(state: State, detail: Detail, onIntent: (Intent) -> Unit) {
    val event = detail.event
    val canChange = detail.calendar?.writable != false
    AppPage(
        title = "Event", onBack = { onIntent(Intent.DetailClosed) },
        footer = {
            if (canChange) {
                SuiteActionPair(
                    SuiteAction(
                        "Edit", { onIntent(Intent.EditTapped) }, SuiteIcons.Edit,
                        enabled = detail.loaded || detail.series != null || !event.repeats
                    ),
                    SuiteAction("Delete", { onIntent(Intent.DeleteTapped) }, description = "Delete this event"),
                    Modifier.padding(Spacing.lg)
                )
            }
        }
    ) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(SuiteMetrics.blockGap)) {
            DetailHeader(state, detail)
            if (!canChange) Muted("This calendar is read only, so the event cannot be changed here.")
            detail.conference?.let { link ->
                SuiteActionButton(
                    "Join ${link.provider}", { onIntent(Intent.JoinTapped) }, Modifier.fillMaxWidth(),
                    description = "Join the ${link.provider} meeting"
                )
            }
            if (detail.selfEmail != null && event.attendees.any { it.email.equals(detail.selfEmail, ignoreCase = true) }) {
                ReplyTray(event.selfStatus, onIntent)
            }
            detail.numbers.forEach { NumberTray(it, onIntent) }
            if (detail.birthday) {
                Box(Modifier.fillMaxWidth()) {
                    SuiteActionChip("Open contact", SuiteIcons.People, { onIntent(Intent.ContactOpened) }, description = "Open the contact")
                }
            }
            event.location?.let { place ->
                InfoCard("Location") {
                    Text(place, style = SuiteType.title)
                    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                        SuiteActionChip(
                            "Open in maps", SuiteIcons.Place, { onIntent(Intent.MapOpened) }, description = "Open $place in maps"
                        )
                        SuiteActionChip("Copy", SuiteIcons.Copy, { onIntent(Intent.LocationCopied) }, description = "Copy the place")
                    }
                }
            }
            InfoCard("Calendar") { CalendarLines(detail, onIntent) }
            if (detail.loaded) {
                InfoCard("Reminders") { ReminderLines(event, canChange, onIntent) }
                InfoCard("Guests") { GuestLines(detail) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                SuiteActionChip(
                    "Share", SuiteIcons.Share, { onIntent(Intent.ShareTapped) }, description = "Share the event as a calendar file"
                )
                if (canChange) {
                    SuiteActionChip(
                        "Duplicate", SuiteIcons.Add, { onIntent(Intent.DuplicateTapped) }, description = "Duplicate the event"
                    )
                }
            }
            event.description?.let { notes ->
                InfoCard("Notes") { SelectionContainer { Text(notes, style = SuiteType.body) } }
            }
        }
    }
}

/** The title block on the accent wash, with the event's own colour as a tick down its side. */
@Composable
private fun DetailHeader(state: State, detail: Detail) {
    val event = detail.event
    val colors = SuiteTheme.colors
    Row(Modifier.fillMaxWidth().clip(AppShapes.card).background(colors.wash).height(IntrinsicSize.Min)) {
        Box(Modifier.width(Spacing.sm).fillMaxHeight().background(calendarColor(state.colorOf(event))))
        Column(Modifier.weight(1f).padding(Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            Text(event.title.ifBlank { "(No title)" }, Modifier.semantics { heading() }, style = SuiteType.headline)
            val whenText = EventFormat.whenLine(event, state.zone, state.today, h24 = LocalH24.current)
            Text(whenText, style = SuiteType.body, color = colors.accentInk)
            if (event.repeats) Muted(repeatText(event.repeatRule))
            EventFormat.zoneNote(event, state.zone)?.let { Muted(it) }
        }
    }
}

/** Yes, Maybe, No: the person's answer to the invitation, written to the calendar's guest list. */
@Composable
private fun ReplyTray(current: AttendeeStatus, onIntent: (Intent) -> Unit) {
    InfoCard("Going?") {
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            REPLIES.forEach { (label, status) ->
                SuiteChip(label, current == status, { onIntent(Intent.RsvpChosen(status)) }, description = "Reply $label")
            }
        }
    }
}

/** The reminders of the event: each one tapped removes it, and the quick ones add. */
@Composable
private fun ReminderLines(event: DeviceEvent, canChange: Boolean, onIntent: (Intent) -> Unit) {
    if (event.reminders.isEmpty()) Muted("No reminders")
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        event.reminders.forEach { reminder ->
            val label = EventFormat.reminder(reminder.minutesBefore)
            if (canChange) {
                SuiteChip(
                    label, true, { onIntent(Intent.ReminderRemovedFromEvent(reminder.minutesBefore)) },
                    description = "Remove reminder: $label"
                )
            } else {
                Text(label, style = SuiteType.body)
            }
        }
    }
    if (canChange) {
        val offered = QUICK_REMINDERS.filter { minutes -> event.reminders.none { it.minutesBefore == minutes } }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            offered.forEach { minutes ->
                SuiteChip(
                    "+ " + EventFormat.reminder(minutes).removeSuffix(" before"), false, { onIntent(Intent.ReminderAddedToEvent(minutes)) },
                    description = "Add reminder: ${EventFormat.reminder(minutes)}"
                )
            }
        }
    }
}

private val REPLIES = listOf("Yes" to AttendeeStatus.ACCEPTED, "Maybe" to AttendeeStatus.TENTATIVE, "No" to AttendeeStatus.DECLINED)
private val QUICK_REMINDERS = listOf(10, 30, 60, 1440)

private fun repeatText(rule: String?): String {
    val parsed = Recurrence.parse(rule)
    return if (parsed == null) "Repeats (a custom pattern)" else Recurrence.summary(parsed)
}

@Composable
private fun Muted(text: String) {
    Text(text, style = SuiteType.caption, color = SuiteTheme.colors.muted)
}

/** A tray with a small spaced title and its lines padded to the suite's side gutter. */
@Composable
private fun InfoCard(label: String, content: @Composable ColumnScope.() -> Unit) {
    SuiteTray(title = label) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = Spacing.xl, vertical = Spacing.sm),
            verticalArrangement = Arrangement.spacedBy(Spacing.xs), content = content
        )
    }
}

@Composable
private fun NumberTray(action: CalendarContract.NumberAction, onIntent: (Intent) -> Unit) {
    InfoCard("Number in this event") {
        Text(action.number, style = SuiteType.title)
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            if (action.canCall) {
                SuiteActionChip(
                    "Call", SuiteIcons.Call, { onIntent(Intent.NumberCalled(action.number)) }, description = "Call ${action.number}"
                )
            }
            if (action.canWhatsApp) {
                SuiteActionChip(
                    "WhatsApp", SuiteIcons.Chat, { onIntent(Intent.NumberWhatsApped(action.number)) },
                    description = "WhatsApp ${action.number}"
                )
            }
        }
    }
}

@Composable
private fun CalendarLines(detail: Detail, onIntent: (Intent) -> Unit) {
    val calendar = detail.calendar
    if (calendar == null) {
        Muted("A calendar that is not on this phone any more")
        return
    }
    Text(calendar.name, style = SuiteType.title)
    val account = calendar.accountName
    Muted(if (calendar.isGoogle) "Google account, $account" else "On this phone, ${account.ifBlank { "device" }}")
    if (calendar.isGoogle) Muted("Google syncs changes in its own time; Zyke only writes to the phone's calendar.")
    if (!calendar.writable) Muted("Read only")
    SuiteActionChip(
        "Account settings", SuiteIcons.Tune, { onIntent(Intent.AddAccountTapped) }, description = "Open account settings"
    )
}

@Composable
private fun GuestLines(detail: Detail) {
    val event = detail.event
    Text(EventFormat.guests(event.attendees), style = SuiteType.title)
    event.organizer?.takeIf { it.isNotBlank() }?.let { Muted("Organiser: $it") }
    event.attendees.take(MAX_GUESTS_SHOWN).forEach { guest ->
        Muted((guest.name ?: guest.email) + if (guest.organizer) ", organiser" else "")
    }
    val more = event.attendees.size - MAX_GUESTS_SHOWN
    if (more > 0) Muted("and $more more")
}
