package com.zyke.message.presentation.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import com.zyke.message.presentation.common.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.zyke.message.domain.calendar.CalendarInfo
import com.zyke.message.domain.calendar.OverlayItem
import com.zyke.message.domain.suite.SuitePermissionCopy
import com.zyke.message.domain.suite.SuiteApps
import com.zyke.message.presentation.calendar.CalendarContract.Intent
import com.zyke.message.presentation.calendar.CalendarContract.Sheet
import com.zyke.message.presentation.calendar.CalendarContract.State
import com.zyke.message.presentation.common.AdaptiveSheet
import com.zyke.message.presentation.common.AppButton
import com.zyke.message.presentation.common.ButtonStyle
import com.zyke.message.presentation.common.LinkButton
import com.zyke.message.presentation.common.ResponsiveRow
import com.zyke.message.presentation.common.toggleRow
import com.zyke.message.presentation.theme.Spacing
import com.zyke.message.domain.calendar.EventFormat
import com.zyke.message.domain.calendar.EventScope

/** Which calendars to show, by account, and the money layer. Hiding here only hides in Zyke Calendar; the phone's other calendar apps are left alone. */
@Composable
internal fun CalendarsSheet(state: State, onIntent: (Intent) -> Unit) {
    val close = { onIntent(Intent.SheetClosed) }
    val byAccount = state.calendars.groupBy { it.accountName to it.accountType }
    AdaptiveSheet(title = "Calendars", onDismiss = close) {
        Column(Modifier.fillMaxWidth().padding(horizontal = Spacing.xl), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            if (state.calendars.isEmpty()) {
                Text("No calendars on this phone yet.", style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.secondary)
            }
            byAccount.forEach { (account, calendars) ->
                AccountHeading(account.first, account.second)
                calendars.forEach { calendar -> CalendarRow(calendar, calendar.id !in state.settings.hiddenCalendarIds, onIntent) }
            }
            LayerRow(state.settings.showBills, onIntent)
            if (state.calendars.none { it.isGoogle }) {
                AppButton("Add a Google account", { onIntent(Intent.AddAccountTapped) }, Modifier.fillMaxWidth().padding(top = Spacing.md),
                    style = ButtonStyle.OUTLINE)
            }
            LinkButton("Calendar settings", { onIntent(Intent.SheetOpened(Sheet.Settings)) }, Modifier.padding(top = Spacing.sm))
        }
    }
}

@Composable
private fun AccountHeading(name: String, type: String) {
    val kind = when {
        type == CalendarInfo.GOOGLE_TYPE -> "Google"
        type.contains("sim", ignoreCase = true) -> "SIM"
        else -> "On this phone"
    }
    Row(Modifier.fillMaxWidth().padding(top = Spacing.md), verticalAlignment = Alignment.CenterVertically) {
        Text(name.ifBlank { "On this phone" }, Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold, maxLines = 1)
        Text(kind, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.secondary)
    }
}

@Composable
private fun CalendarRow(calendar: CalendarInfo, shown: Boolean, onIntent: (Intent) -> Unit) {
    val color = calendarColor(calendar.colorArgb)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleRow(shown, Role.Checkbox) { onIntent(Intent.CalendarToggled(calendar.id)) },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(checked = shown, onCheckedChange = null, colors = CheckboxDefaults.colors(checkedColor = color,
            checkmarkColor = inkOn(color)))
        Spacer(Modifier.width(Spacing.md))
        Text(calendar.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, maxLines = 2)
        if (!calendar.writable) Text("Read only", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
    }
}

@Composable
private fun LayerRow(on: Boolean, onIntent: (Intent) -> Unit) {
    Column(Modifier.padding(top = Spacing.md), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        Text("Layers", Modifier.semantics { heading() }, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        Row(
            Modifier.fillMaxWidth().heightIn(min = 56.dp).toggleRow(on, Role.Switch) { onIntent(Intent.BillsToggled) },
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.size(12.dp).clip(CircleShape).background(MaterialTheme.colorScheme.tertiary))
            Spacer(Modifier.width(Spacing.md))
            Column(Modifier.weight(1f)) {
                Text("Bills and payments", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                Text(
                    "Bills due, subscriptions and EMIs from Zyke Message, shown read only. Amounts follow Hide amounts.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary
                )
            }
            Spacer(Modifier.width(Spacing.md))
            Switch(checked = on, onCheckedChange = null)
        }
    }
}

/** Before the first save: why Zyke Calendar wants to write, in the app's words, then the system's own dialog. */
@Composable
internal fun WriteExplainSheet(onIntent: (Intent) -> Unit) {
    val copy = SuitePermissionCopy.forApp(SuiteApps.CALENDAR)
    AdaptiveSheet(title = "Allow changes to your calendar", onDismiss = { onIntent(Intent.ClosedWriteExplain) }, autoPage = false) {
        Column(Modifier.fillMaxWidth().padding(horizontal = Spacing.xl).padding(bottom = Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
            Text(
                "To add, change or delete an event, Zyke Calendar needs permission to write to the calendars on this phone. " +
                    "Google syncs what is written, in its own time.",
                style = MaterialTheme.typography.bodyLarge
            )
            copy?.let { Text(it.privacy, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary) }
            ResponsiveRow(spacing = Spacing.sm) {
                AppButton(SuitePermissionCopy.NOT_NOW_LABEL, { onIntent(Intent.ClosedWriteExplain) }, Modifier.cell(),
                    style = ButtonStyle.OUTLINE)
                AppButton(SuitePermissionCopy.GRANT_LABEL, { onIntent(Intent.WriteAllowed) }, Modifier.cell())
            }
        }
    }
}

/** A line of the money layer: what it is, that it is read only, and the way to put it on the real calendar. */
@Composable
internal fun PlanItemSheet(item: OverlayItem, today: java.time.LocalDate, onIntent: (Intent) -> Unit) {
    AdaptiveSheet(title = item.title, onDismiss = { onIntent(Intent.SheetClosed) }, autoPage = false) {
        Column(Modifier.fillMaxWidth().padding(horizontal = Spacing.xl).padding(bottom = Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
            Text(EventFormat.dayLabel(item.date, today) + ", " + item.subtitle, style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold)
            Text(
                "This comes from the plan ahead in Zyke Message and cannot be changed here. " +
                    "Add it to your calendar to get a reminder on your other devices; " +
                    "no amount is put in the event.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary
            )
            ResponsiveRow(spacing = Spacing.sm) {
                AppButton("Open Zyke Message", { onIntent(Intent.MessageAppOpened) }, Modifier.cell(), style = ButtonStyle.OUTLINE)
                AppButton("Add to calendar", { onIntent(Intent.PlanItemAdded(item)) }, Modifier.cell())
            }
        }
    }
}

/** For a repeating event: this one, this and the ones after it, or all of them. */
@Composable
internal fun DeleteScopeSheet(title: String, onIntent: (Intent) -> Unit) {
    AdaptiveSheet(title = "Delete repeating event", onDismiss = { onIntent(Intent.DeleteDismissed) }, autoPage = false, subtitle = title) {
        Column(Modifier.fillMaxWidth().padding(horizontal = Spacing.xl).padding(bottom = Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            AppButton("This event", { onIntent(Intent.DeleteScopeChosen(EventScope.THIS)) }, Modifier.fillMaxWidth(),
                style = ButtonStyle.OUTLINE)
            AppButton("This and following events", { onIntent(Intent.DeleteScopeChosen(EventScope.FOLLOWING)) }, Modifier.fillMaxWidth(),
                style = ButtonStyle.OUTLINE)
            AppButton("All events", { onIntent(Intent.DeleteScopeChosen(EventScope.ALL)) }, Modifier.fillMaxWidth(),
                style = ButtonStyle.DANGER)
            AppButton("Cancel", { onIntent(Intent.DeleteDismissed) }, Modifier.fillMaxWidth(), style = ButtonStyle.TEXT)
        }
    }
}
