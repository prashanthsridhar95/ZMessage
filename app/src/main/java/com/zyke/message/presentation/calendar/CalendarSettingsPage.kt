package com.zyke.message.presentation.calendar

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Switch
import com.zyke.message.presentation.common.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.zyke.message.domain.calendar.EventFormat
import com.zyke.message.domain.calendar.WeekStartChoice
import com.zyke.message.presentation.calendar.CalendarContract.Intent
import com.zyke.message.presentation.calendar.CalendarContract.State
import com.zyke.message.presentation.common.AppPage
import com.zyke.message.presentation.common.PickField
import com.zyke.message.presentation.common.toggleRow
import com.zyke.message.presentation.suite.SuiteActionButton
import com.zyke.message.presentation.suite.SuiteActionStyle
import com.zyke.message.presentation.suite.SuiteMetrics
import com.zyke.message.presentation.suite.SuiteTheme
import com.zyke.message.domain.calendar.CalendarDensity
import com.zyke.message.domain.calendar.CalendarSettings
import com.zyke.message.domain.calendar.ClockChoice
import com.zyke.message.domain.calendar.ViewMode
import com.zyke.message.presentation.suite.SuiteTray
import com.zyke.message.presentation.suite.SuiteType
import com.zyke.message.presentation.theme.Spacing
import java.time.format.TextStyle
import java.util.Locale
import com.zyke.message.presentation.motion.rememberHaptics

private const val NO_REMINDER = "No reminder"
private const val MINUTES_IN_HOUR = 60

private fun durationLabel(minutes: Int): String = when {
    minutes % MINUTES_IN_HOUR == 0 -> (minutes / MINUTES_IN_HOUR).toString() + if (minutes == MINUTES_IN_HOUR) " hour" else " hours"
    else -> "$minutes minutes"
}
private const val ACCOUNT_DEFAULT = "The Google account's main calendar"

/** Zyke Calendar's own choices. Times are always shown in this phone's time zone; an event made in another zone says so on its page. */
@Composable
internal fun CalendarSettingsPage(state: State, onIntent: (Intent) -> Unit) {
    val settings = state.settings
    val writable = state.writable
    AppPage(title = "Calendar settings", onBack = { onIntent(Intent.SheetClosed) }) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(SuiteMetrics.blockGap)) {
            val chosen = writable.firstOrNull { it.id == settings.defaultCalendarId }
            val reminderLabels = listOf(NO_REMINDER) + EventFormat.reminderChoices.map { EventFormat.reminder(it) }
            SettingsTray("New events") {
                PickField(
                    "New events go to", listOf(ACCOUNT_DEFAULT) + writable.map { it.name }, chosen?.name ?: ACCOUNT_DEFAULT,
                    { label -> onIntent(Intent.DefaultCalendarChosen(writable.firstOrNull { it.name == label }?.id)) }
                )
                PickField(
                    "Reminder for new events", reminderLabels,
                    settings.defaultReminderMinutes?.let { EventFormat.reminder(it) } ?: NO_REMINDER,
                    { label ->
                        val minutes = EventFormat.reminderChoices.firstOrNull { EventFormat.reminder(it) == label }
                        onIntent(Intent.DefaultReminderChosen(minutes))
                    }
                )
            }
            SettingsTray("New events, length and views") {
                PickField(
                    "New events last", CalendarSettings.durationChoices.map { durationLabel(it) },
                    durationLabel(settings.defaultDurationMinutes),
                    { label ->
                        CalendarSettings.durationChoices.firstOrNull { durationLabel(it) == label }
                            ?.let { onIntent(Intent.DefaultDurationChosen(it)) }
                    }
                )
                PickField(
                    "Opens on", ViewMode.entries.map { it.label }, settings.view.label,
                    { label -> ViewMode.entries.firstOrNull { it.label == label }?.let { onIntent(Intent.DefaultViewChosen(it)) } },
                    supporting = "Follows the view you used last"
                )
            }
            com.zyke.message.presentation.suite.SuiteColourTray()
            SettingsTray("Display") {
                PickField(
                    "Density", CalendarDensity.entries.map { it.label }, settings.density.label,
                    { label -> CalendarDensity.entries.firstOrNull { it.label == label }?.let { onIntent(Intent.DensityChosen(it)) } },
                    supporting = "Compact draws smaller chips so a month holds more"
                )
                PickField(
                    "Clock", ClockChoice.entries.map { it.label }, settings.clock.label,
                    { label -> ClockChoice.entries.firstOrNull { it.label == label }?.let { onIntent(Intent.ClockChosen(it)) } }
                )
                PickField(
                    "Week starts on", WeekStartChoice.entries.map { it.label }, settings.weekStart.label,
                    { label -> WeekStartChoice.entries.firstOrNull { it.label == label }?.let { onIntent(Intent.WeekStartChosen(it)) } },
                    supporting = "Phone's default is " +
                        WeekStartChoice.SYSTEM.resolve(Locale.getDefault()).getDisplayName(TextStyle.FULL, Locale.getDefault())
                )
                SwitchRow("Show week numbers", "Next to each week of the month", settings.showWeekNumbers) {
                    onIntent(Intent.WeekNumbersToggled(it))
                }
                SwitchRow("Show declined events", "Events you answered no to", settings.showDeclined) {
                    onIntent(Intent.DeclinedToggled(it))
                }
            }
            Text(
                "Times are shown in this phone's time zone (${EventFormat.offsetLabel(state.zone, System.currentTimeMillis())}). " +
                    "Google syncs on its own schedule. With sync off, changes stay on this phone.",
                style = SuiteType.caption, color = SuiteTheme.colors.muted
            )
            SuiteActionButton(
                "Account and sync settings", { onIntent(Intent.AddAccountTapped) }, Modifier.fillMaxWidth(),
                style = SuiteActionStyle.Secondary
            )
        }
    }
}

@Composable
private fun SettingsTray(title: String, content: @Composable ColumnScope.() -> Unit) {
    SuiteTray(title = title) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = Spacing.xl, vertical = Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.md), content = content
        )
    }
}

@Composable
private fun SwitchRow(title: String, caption: String, on: Boolean, onChange: (Boolean) -> Unit) {
    val haptics = rememberHaptics()
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).toggleRow(on, Role.Switch) { haptics.tick(); onChange(it) },
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = SuiteType.title)
            Text(caption, style = SuiteType.caption, color = SuiteTheme.colors.muted)
        }
        Spacer(Modifier.width(Spacing.md))
        Switch(checked = on, onCheckedChange = null)
    }
}
