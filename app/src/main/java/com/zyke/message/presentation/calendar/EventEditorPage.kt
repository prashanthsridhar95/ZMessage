package com.zyke.message.presentation.calendar

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import com.zyke.message.presentation.common.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.zyke.message.R
import com.zyke.message.domain.calendar.EventDraftProblem
import com.zyke.message.domain.calendar.EventFormat
import com.zyke.message.domain.calendar.Recurrence
import com.zyke.message.presentation.calendar.CalendarContract.Intent
import com.zyke.message.presentation.calendar.CalendarContract.State
import com.zyke.message.presentation.common.AppPage
import com.zyke.message.presentation.common.ConfirmDialog
import com.zyke.message.presentation.common.DateField
import com.zyke.message.presentation.common.FormField
import com.zyke.message.presentation.common.PickField
import com.zyke.message.presentation.common.TimeField
import com.zyke.message.presentation.common.toggleRow
import com.zyke.message.presentation.messages.components.BarIcon
import com.zyke.message.presentation.suite.SuiteActionButton
import com.zyke.message.presentation.suite.SuiteTheme
import com.zyke.message.presentation.suite.SuiteActionStyle
import com.zyke.message.presentation.suite.SuiteChip
import com.zyke.message.presentation.suite.SuiteMetrics
import com.zyke.message.presentation.suite.SuiteTray
import com.zyke.message.presentation.suite.SuiteType
import com.zyke.message.presentation.theme.Spacing
import java.time.LocalDate
import com.zyke.message.presentation.motion.rememberHaptics

/** The form that adds or changes an event. Saving asks for the write permission the first time; a title and a calendar are all it needs. */
@Composable
internal fun EventEditorPage(state: State, form: EditorState, onIntent: (Intent) -> Unit) {
    val edit = { change: EditorIntent -> onIntent(Intent.Edit(change)) }
    var askDiscard by remember { mutableStateOf(false) }
    AppPage(
        title = if (form.isNew) "New event" else "Edit event",
        onBack = { if (form.dirty) askDiscard = true else onIntent(Intent.EditorClosed) },
        footer = {
            SuiteActionButton(
                if (form.saving) "Saving" else "Save", { onIntent(Intent.SaveTapped) },
                Modifier.fillMaxWidth().padding(Spacing.lg), enabled = !form.saving, description = "Save the event"
            )
        }
    ) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(SuiteMetrics.blockGap)) {
            if (form.isNew) QuickAddField(form, edit)
            FormField(
                "Title", form.title, { edit(EditorIntent.TitleChanged(it)) }, autoFocus = form.isNew, large = true,
                capitalization = KeyboardCapitalization.Sentences,
                error = if (form.problem == EventDraftProblem.NO_TITLE) "Add a title to save the event" else null
            )
            if (form.isNew) DayChips(form, state.today, edit)
            TrayFields("When") { WhenSection(form, edit) }
            TrayFields("Repeat and reminders") {
                RepeatSection(form, edit)
                RemindersSection(form, edit)
            }
            TrayFields("Calendar") { CalendarSection(state, form, edit, onIntent) }
            TrayFields("Details") {
                FormField(
                    "Location", form.location, { edit(EditorIntent.LocationChanged(it)) }, capitalization = KeyboardCapitalization.Words
                )
                FormField(
                    "Notes", form.notes, { edit(EditorIntent.NotesChanged(it)) }, singleLine = false,
                    capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Default
                )
            }
            val own = state.calendars.firstOrNull { it.id == form.calendarId }?.let { calendarColor(it.colorArgb) }
            MoreOptions(form, own ?: SuiteTheme.colors.accent, edit)
            if (form.inSeries) Note("This event repeats. Changes apply to all events in the series.")
            if (form.failed) Note("Could not save. Check that the calendar still exists, then try again.", error = true)
        }
    }
    if (askDiscard) {
        ConfirmDialog(
            title = "Discard this event?", body = "What you typed will be lost.", confirmLabel = "Discard",
            onConfirm = { askDiscard = false; onIntent(Intent.EditorClosed) }, onDismiss = { askDiscard = false }
        )
    }
}

/** A section of the form as a suite tray: its title in small capitals, its fields inside the side gutter. */
@Composable
private fun TrayFields(title: String, content: @Composable ColumnScope.() -> Unit) {
    SuiteTray(title = title) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = Spacing.xl, vertical = Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.md), content = content
        )
    }
}

/** Quick picks for the day of a new event: today, tomorrow, and whole day. */
@Composable
private fun DayChips(form: EditorState, today: LocalDate, edit: (EditorIntent) -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        SuiteChip("Today", form.startDate == today, { edit(EditorIntent.StartDateChanged(today)) })
        SuiteChip("Tomorrow", form.startDate == today.plusDays(1), { edit(EditorIntent.StartDateChanged(today.plusDays(1))) })
        SuiteChip("All day", form.allDay, { edit(EditorIntent.AllDayChanged(!form.allDay)) }, description = "All-day event")
    }
}

@Composable
private fun Note(text: String, error: Boolean = false) {
    Text(text, style = MaterialTheme.typography.bodySmall,
        color = if (error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary)
}

/** "Lunch tomorrow 1pm": typed words, shown as what they mean, and put in the form with one tap. */
@Composable
private fun QuickAddField(form: EditorState, edit: (EditorIntent) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        FormField(
            "Quick add", form.quickText, { edit(EditorIntent.QuickAddChanged(it)) }, placeholder = "Lunch tomorrow 1pm",
            supporting = form.quickPreview?.let { "Understood: $it" } ?: "Say what and when, then fill the form",
            imeAction = ImeAction.Done
        )
        QuickChips(form.quickPreview)
        if (form.quickText.isNotBlank()) {
            SuiteActionButton(
                "Fill the form", { edit(EditorIntent.QuickAddApplied) }, Modifier.fillMaxWidth(), style = SuiteActionStyle.Secondary
            )
        }
    }
}

@Composable
private fun WhenSection(form: EditorState, edit: (EditorIntent) -> Unit) {
    val haptics = rememberHaptics()
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 56.dp).toggleRow(form.allDay, Role.Switch) {
                haptics.tick()
                edit(EditorIntent.AllDayChanged(it))
            },
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("All-day", Modifier.weight(1f), style = SuiteType.title)
            Switch(checked = form.allDay, onCheckedChange = null)
        }
        DateField("Starts", form.startDate, { date -> date?.let { edit(EditorIntent.StartDateChanged(it)) } })
        if (!form.allDay) TimeField("Start time", form.startTime, { time -> time?.let { edit(EditorIntent.StartTimeChanged(it)) } })
        DateField("Ends", form.endDate, { date -> date?.let { edit(EditorIntent.EndDateChanged(it)) } })
        if (!form.allDay) TimeField("End time", form.endTime, { time -> time?.let { edit(EditorIntent.EndTimeChanged(it)) } })
        val draft = form.toDraft()
        Note(EventFormat.editorZoneNote(form.allDay, form.zone, draft.startMillis))
        if (form.problem == EventDraftProblem.END_BEFORE_START) Note("The event cannot end before it starts", error = true)
    }
}

@Composable
private fun RepeatSection(form: EditorState, edit: (EditorIntent) -> Unit) {
    var custom by remember { mutableStateOf(false) }
    val presets = remember(form.startDate) { Recurrence.presets(form.startDate) }
    val labels = presets.map { Recurrence.summary(it) } + "Custom"
    val selected = when {
        form.keptRule != null -> "Custom pattern"
        Recurrence.isPreset(form.repeat, form.startDate) -> Recurrence.summary(form.repeat)
        else -> "Custom: " + Recurrence.summary(form.repeat)
    }
    PickField(
        "Repeat", labels, selected, { label ->
            val index = labels.indexOf(label)
            if (index == presets.size) custom = true else edit(EditorIntent.RepeatChosen(presets[index]))
        }
    )
    if (custom) {
        CustomRepeatSheet(form.repeat, form.startDate, { edit(EditorIntent.RepeatChosen(it)); custom = false }, { custom = false })
    }
}

@Composable
private fun RemindersSection(form: EditorState, edit: (EditorIntent) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        form.reminders.forEach { minutes ->
            val label = EventFormat.reminder(minutes)
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                BarIcon(R.drawable.baseline_close_24, "Remove reminder $label", false, 0) { edit(EditorIntent.ReminderRemoved(minutes)) }
            }
        }
        val choices = EventFormat.reminderChoices.filter { it !in form.reminders }
        if (choices.isNotEmpty() && form.reminders.size < MAX_REMINDERS) {
            PickField(
                "Reminders", choices.map { EventFormat.reminder(it) }, null,
                    { label -> choices.firstOrNull { EventFormat.reminder(it) == label }?.let { edit(EditorIntent.ReminderAdded(it)) } },
                placeholder = "Add a reminder"
            )
        }
    }
}

private const val MAX_REMINDERS = 5

@Composable
private fun CalendarSection(state: State, form: EditorState, edit: (EditorIntent) -> Unit, onIntent: (Intent) -> Unit) {
    val writable = state.writable
    if (writable.isEmpty()) {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            Note("No calendar on this phone can take new events. Add a Google account to get one.", error = true)
            SuiteActionButton(
                "Add a Google account", { onIntent(Intent.AddAccountTapped) }, Modifier.fillMaxWidth(), style = SuiteActionStyle.Secondary
            )
        }
        return
    }
    val labels = writable.map { calendarLabel(it) }
    val current = writable.firstOrNull { it.id == form.calendarId }
    PickField(
        "Calendar", labels, current?.let { calendarLabel(it) },
            { label -> writable.firstOrNull { calendarLabel(it) == label }?.let { edit(EditorIntent.CalendarChosen(it.id)) } },
        placeholder = "Choose a calendar",
        supporting = if (form.problem == EventDraftProblem.NO_CALENDAR) "Choose a calendar to save into" else null
    )
}

private fun calendarLabel(calendar: com.zyke.message.domain.calendar.CalendarInfo): String =
    if (calendar.accountName.isBlank() || calendar.accountName == calendar.name) calendar.name
    else "${calendar.name} (${calendar.accountName})"
