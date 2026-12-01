package com.zyke.message.presentation.calendar

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import com.zyke.message.presentation.common.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.zyke.message.domain.calendar.EventFormat
import com.zyke.message.domain.calendar.WeekStartChoice
import com.zyke.message.presentation.calendar.CalendarContract.Intent
import com.zyke.message.presentation.calendar.CalendarContract.State
import com.zyke.message.presentation.common.AppButton
import com.zyke.message.presentation.common.AppPage
import com.zyke.message.presentation.common.ButtonStyle
import com.zyke.message.presentation.common.PickField
import com.zyke.message.presentation.common.toggleRow
import com.zyke.message.presentation.theme.Spacing
import java.time.format.TextStyle
import java.util.Locale

private const val NO_REMINDER = "No reminder"
private const val ACCOUNT_DEFAULT = "The Google account's main calendar"

/** Zyke Calendar's own choices. Times are always shown in this phone's time zone; an event made in another zone says so on its page. */
@Composable
internal fun CalendarSettingsPage(state: State, onIntent: (Intent) -> Unit) {
    val settings = state.settings
    val writable = state.writable
    AppPage(title = "Calendar settings", onBack = { onIntent(Intent.SheetClosed) }) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.lg)) {
            val chosen = writable.firstOrNull { it.id == settings.defaultCalendarId }
            PickField(
                "New events go to", listOf(ACCOUNT_DEFAULT) + writable.map { it.name }, chosen?.name ?: ACCOUNT_DEFAULT,
                { label -> onIntent(Intent.DefaultCalendarChosen(writable.firstOrNull { it.name == label }?.id)) }
            )
            PickField(
                "Week starts on", WeekStartChoice.entries.map { it.label }, settings.weekStart.label,
                { label -> WeekStartChoice.entries.firstOrNull { it.label == label }?.let { onIntent(Intent.WeekStartChosen(it)) } },
                supporting = "Phone's default is " + WeekStartChoice.SYSTEM.resolve(Locale.getDefault()).getDisplayName(TextStyle.FULL,
                    Locale.getDefault())
            )
            val reminderLabels = listOf(NO_REMINDER) + EventFormat.reminderChoices.map { EventFormat.reminder(it) }
            PickField(
                "Reminder for new events", reminderLabels, settings.defaultReminderMinutes?.let { EventFormat.reminder(it) } ?: NO_REMINDER,
                { label ->
                    val minutes = EventFormat.reminderChoices.firstOrNull { EventFormat.reminder(it) == label }
                    onIntent(Intent.DefaultReminderChosen(minutes))
                }
            )
            SwitchRow("Show week numbers", "Next to each week of the month",
                settings.showWeekNumbers) { onIntent(Intent.WeekNumbersToggled(it)) }
            SwitchRow("Show declined events", "Events you answered no to", settings.showDeclined) { onIntent(Intent.DeclinedToggled(it)) }
            Text(
                "Times are shown in this phone's time zone (${EventFormat.offsetLabel(state.zone, System.currentTimeMillis())}). " +
                    "Google syncs your events in its own time; if sync is off in the phone's account settings, changes stay on this phone.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary
            )
            AppButton("Account and sync settings", { onIntent(Intent.AddAccountTapped) }, Modifier.fillMaxWidth(),
                style = ButtonStyle.OUTLINE)
        }
    }
}

@Composable
private fun SwitchRow(title: String, caption: String, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).toggleRow(on, Role.Switch, onChange),
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
            Text(caption, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
        }
        Spacer(Modifier.width(Spacing.md))
        Switch(checked = on, onCheckedChange = null)
    }
}
