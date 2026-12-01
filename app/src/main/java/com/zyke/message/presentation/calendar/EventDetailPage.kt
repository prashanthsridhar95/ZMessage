package com.zyke.message.presentation.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import com.zyke.message.presentation.common.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.zyke.message.domain.calendar.EventFormat
import com.zyke.message.domain.calendar.Recurrence
import com.zyke.message.presentation.calendar.CalendarContract.Detail
import com.zyke.message.presentation.calendar.CalendarContract.Intent
import com.zyke.message.presentation.calendar.CalendarContract.State
import com.zyke.message.presentation.common.AppButton
import com.zyke.message.presentation.common.AppPage
import com.zyke.message.presentation.common.ButtonStyle
import com.zyke.message.presentation.common.FintechCard
import com.zyke.message.presentation.common.LinkButton
import com.zyke.message.presentation.common.ResponsiveRow
import com.zyke.message.presentation.theme.Spacing

private const val MAX_GUESTS_SHOWN = 5

/**
 * One event: when, where (with "Open in maps"), which calendar and account, its reminders and guests, its notes, and what its words offer
 * (call or WhatsApp a number in it, open the contact of a birthday). Edit and Delete are pinned under it; a read-only calendar has neither.
 */
@Composable
internal fun EventDetailPage(state: State, detail: Detail, onIntent: (Intent) -> Unit) {
    val event = detail.event
    val color = calendarColor(state.colorOf(event))
    val canChange = detail.calendar?.writable != false
    AppPage(
        title = "Event", onBack = { onIntent(Intent.DetailClosed) },
        footer = {
            if (canChange) {
                ResponsiveRow(Modifier.padding(Spacing.lg), spacing = Spacing.sm) {
                    AppButton("Edit", { onIntent(Intent.EditTapped) }, Modifier.cell(),
                        enabled = detail.loaded || detail.series != null || !event.repeats)
                    AppButton("Delete", { onIntent(Intent.DeleteTapped) }, Modifier.cell(), style = ButtonStyle.DANGER)
                }
            }
        }
    ) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
            Row(Modifier.height(IntrinsicSize.Min)) {
                Box(Modifier.width(6.dp).fillMaxHeight().clip(RoundedCornerShape(3.dp)).background(color))
                Spacer(Modifier.width(Spacing.md))
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    Text(
                        event.title.ifBlank { "(No title)" }, Modifier.semantics { heading() },
                            style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        EventFormat.whenLine(event, state.zone, state.today), style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.secondary
                    )
                    if (event.repeats) Muted(repeatText(event.repeatRule))
                    EventFormat.zoneNote(event, state.zone)?.let { Muted(it) }
                }
            }
            if (!canChange) Muted("This calendar is read only, so the event cannot be changed here.")
            detail.numbers.forEach { NumberCard(it, onIntent) }
            if (detail.birthday) {
                AppButton("Open contact", { onIntent(Intent.ContactOpened) }, Modifier.fillMaxWidth(), style = ButtonStyle.OUTLINE)
            }
            event.location?.let { place ->
                InfoCard("Location") {
                    Text(place, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                    LinkButton("Open in maps", { onIntent(Intent.MapOpened) })
                }
            }
            InfoCard("Calendar") { CalendarLines(detail, onIntent) }
            if (detail.loaded) {
                InfoCard("Reminders") {
                    if (event.reminders.isEmpty()) Muted("No reminders")
                    event.reminders.forEach { Text(EventFormat.reminder(it.minutesBefore), style = MaterialTheme.typography.bodyLarge) }
                }
                InfoCard("Guests") { GuestLines(detail) }
            }
            event.description?.let { notes ->
                InfoCard("Notes") { SelectionContainer { Text(notes, style = MaterialTheme.typography.bodyLarge) } }
            }
        }
    }
}

private fun repeatText(rule: String?): String {
    val parsed = Recurrence.parse(rule)
    return if (parsed == null) "Repeats (a custom pattern)" else Recurrence.summary(parsed)
}

@Composable
private fun Muted(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
}

@Composable
private fun InfoCard(label: String, content: @Composable ColumnScope.() -> Unit) {
    FintechCard {
        Text(label.uppercase(), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.secondary)
        Column(Modifier.padding(top = Spacing.xs), verticalArrangement = Arrangement.spacedBy(Spacing.xs), content = content)
    }
}

@Composable
private fun NumberCard(action: CalendarContract.NumberAction, onIntent: (Intent) -> Unit) {
    InfoCard("Number in this event") {
        Text(action.number, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
        ResponsiveRow(Modifier.padding(top = Spacing.sm), spacing = Spacing.sm) {
            if (action.canCall) AppButton("Call", { onIntent(Intent.NumberCalled(action.number)) }, Modifier.cell(),
                style = ButtonStyle.OUTLINE)
            if (action.canWhatsApp) AppButton("WhatsApp", { onIntent(Intent.NumberWhatsApped(action.number)) }, Modifier.cell(),
                style = ButtonStyle.OUTLINE)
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
    Text(calendar.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
    val account = calendar.accountName
    Muted(if (calendar.isGoogle) "Google account, $account" else "On this phone, ${account.ifBlank { "device" }}")
    if (calendar.isGoogle) Muted("Google syncs changes in its own time; Zyke only writes to the phone's calendar.")
    if (!calendar.writable) Muted("Read only")
    LinkButton("Account settings", { onIntent(Intent.AddAccountTapped) })
}

@Composable
private fun GuestLines(detail: Detail) {
    val event = detail.event
    Text(EventFormat.guests(event.attendees), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
    event.organizer?.takeIf { it.isNotBlank() }?.let { Muted("Organiser: $it") }
    event.attendees.take(MAX_GUESTS_SHOWN).forEach { guest ->
        Muted((guest.name ?: guest.email) + if (guest.organizer) ", organiser" else "")
    }
    val more = event.attendees.size - MAX_GUESTS_SHOWN
    if (more > 0) Muted("and $more more")
}
