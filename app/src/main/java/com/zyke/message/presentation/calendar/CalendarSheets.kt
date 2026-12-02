package com.zyke.message.presentation.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import com.zyke.message.presentation.common.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import com.zyke.message.domain.calendar.CalendarInfo
import com.zyke.message.domain.calendar.OverlayItem
import com.zyke.message.domain.calendar.TripItem
import com.zyke.message.domain.suite.SuitePermissionCopy
import com.zyke.message.domain.suite.SuiteApps
import com.zyke.message.presentation.calendar.CalendarContract.Intent
import com.zyke.message.presentation.calendar.CalendarContract.Sheet
import com.zyke.message.presentation.calendar.CalendarContract.State
import com.zyke.message.presentation.common.AdaptiveSheet
import com.zyke.message.presentation.common.toggleRow
import com.zyke.message.presentation.suite.SuiteAction
import com.zyke.message.presentation.suite.SuiteActionButton
import com.zyke.message.presentation.suite.SuiteActionPair
import com.zyke.message.presentation.suite.SuiteActionStyle
import com.zyke.message.presentation.suite.SuiteArt
import com.zyke.message.presentation.suite.SuiteEmptyState
import com.zyke.message.presentation.suite.SuiteIcons
import com.zyke.message.presentation.suite.SuiteLedger
import com.zyke.message.presentation.suite.SuiteMetrics
import com.zyke.message.presentation.suite.SuiteTheme
import com.zyke.message.presentation.suite.SuiteTray
import com.zyke.message.presentation.suite.SuiteType
import com.zyke.message.presentation.theme.Spacing
import com.zyke.message.domain.calendar.EventFormat
import com.zyke.message.domain.calendar.EventScope
import com.zyke.message.presentation.motion.rememberHaptics

/** Which calendars to show, by account, and the money layer. Hiding here only hides in Zyke Calendar; the phone's other calendar apps are left alone. */
@Composable
internal fun CalendarsSheet(state: State, onIntent: (Intent) -> Unit) {
    val close = { onIntent(Intent.SheetClosed) }
    val byAccount = remember(state.calendars) { state.calendars.groupBy { it.accountName to it.accountType } }
    AdaptiveSheet(title = "Calendars", onDismiss = close) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = Spacing.xl), verticalArrangement = Arrangement.spacedBy(SuiteMetrics.blockGap)
        ) {
            if (state.calendars.isEmpty()) {
                SuiteEmptyState("No calendars", "There are no calendars on this phone yet.", SuiteArt.Calendar)
            }
            byAccount.forEach { (account, calendars) ->
                SuiteTray(title = accountTitle(account.first, account.second)) {
                    calendars.forEachIndexed { index, calendar ->
                        if (index > 0) SuiteLedger(Modifier.padding(horizontal = Spacing.xl))
                        CalendarRow(calendar, calendar.id !in state.settings.hiddenCalendarIds, onIntent)
                    }
                }
            }
            SuiteTray(title = "Layers from Zyke Message") {
                val settings = state.settings
                LayerRow(
                    "Bills and payments", "Card bills and auto-debits, read only. Amounts follow Hide amounts.", settings.showBills,
                    Intent.BillsToggled, onIntent
                )
                SuiteLedger(Modifier.padding(horizontal = Spacing.xl))
                LayerRow(
                    "Subscriptions and EMIs", "Renewals, EMIs and rent from your plan, on their usual day.", settings.showRenewals,
                    Intent.RenewalsToggled, onIntent
                )
                SuiteLedger(Modifier.padding(horizontal = Spacing.xl))
                LayerRow(
                    "Trips", "Flights and trains found in your messages or added by hand. Tap one to open Zyke Message.",
                    settings.showTrips, Intent.TripsToggled, onIntent
                )
            }
            if (state.calendars.none { it.isGoogle }) {
                SuiteActionButton(
                    "Add a Google account", { onIntent(Intent.AddAccountTapped) }, Modifier.fillMaxWidth(),
                    style = SuiteActionStyle.Secondary
                )
            }
            SuiteActionButton(
                "Calendar settings", { onIntent(Intent.SheetOpened(Sheet.Settings)) }, Modifier.fillMaxWidth(), icon = SuiteIcons.Tune,
                style = SuiteActionStyle.Quiet
            )
        }
    }
}

private fun accountTitle(name: String, type: String): String {
    val kind = when {
        type == CalendarInfo.GOOGLE_TYPE -> "Google"
        type.contains("sim", ignoreCase = true) -> "SIM"
        else -> "On this phone"
    }
    val owner = name.ifBlank { "On this phone" }
    return if (owner == kind) owner else "$owner, $kind"
}

/** A calendar of an account: its colour as a dot, its name, "Read only" when it is, and the switch that shows or hides it. */
@Composable
private fun CalendarRow(calendar: CalendarInfo, shown: Boolean, onIntent: (Intent) -> Unit) {
    val color = calendarColor(calendar.colorArgb)
    val haptics = rememberHaptics()
    Row(
        Modifier.fillMaxWidth().heightIn(min = SuiteMetrics.target + Spacing.sm).toggleRow(shown, Role.Switch) {
            haptics.tick()
            onIntent(Intent.CalendarToggled(calendar.id))
        }.padding(horizontal = Spacing.xl),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(Spacing.md).clip(CircleShape).background(color))
        Column(Modifier.weight(1f).padding(horizontal = Spacing.md)) {
            Text(calendar.name, style = SuiteType.title, maxLines = 2)
            if (!calendar.writable) Text("Read only", style = SuiteType.caption, color = SuiteTheme.colors.muted)
        }
        Switch(checked = shown, onCheckedChange = null)
    }
}

/** One layer of Zyke Message on the calendar: what it is and the switch that shows it. */
@Composable
private fun LayerRow(title: String, caption: String, on: Boolean, toggle: Intent, onIntent: (Intent) -> Unit) {
    val haptics = rememberHaptics()
    Row(
        Modifier.fillMaxWidth().heightIn(min = SuiteMetrics.tallRow).toggleRow(on, Role.Switch) { haptics.tick(); onIntent(toggle) }
            .padding(horizontal = Spacing.xl, vertical = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(Spacing.md).clip(CircleShape).background(SuiteTheme.colors.accent))
        Column(Modifier.weight(1f).padding(horizontal = Spacing.md)) {
            Text(title, style = SuiteType.title)
            Text(caption, style = SuiteType.caption, color = SuiteTheme.colors.muted)
        }
        Switch(checked = on, onCheckedChange = null)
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
            SuiteActionPair(
                SuiteAction(SuitePermissionCopy.GRANT_LABEL, { onIntent(Intent.WriteAllowed) }),
                SuiteAction(SuitePermissionCopy.NOT_NOW_LABEL, { onIntent(Intent.ClosedWriteExplain) })
            )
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
            SuiteActionPair(
                SuiteAction("Add to calendar", { onIntent(Intent.PlanItemAdded(item)) }, SuiteIcons.Add),
                SuiteAction("Open Zyke Message", { onIntent(Intent.MessageAppOpened) })
            )
        }
    }
}

/** A flight or train of Zyke Message: read only here, and the way into the app that tracks it. */
@Composable
internal fun TripItemSheet(item: TripItem, today: java.time.LocalDate, onIntent: (Intent) -> Unit) {
    AdaptiveSheet(title = item.title, onDismiss = { onIntent(Intent.SheetClosed) }, autoPage = false, subtitle = item.mode.label) {
        Column(Modifier.fillMaxWidth().padding(horizontal = Spacing.xl).padding(bottom = Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
            val time = item.time?.let { ", " + it.format(java.time.format.DateTimeFormatter.ofPattern("h:mm a")) }.orEmpty()
            Text(
                EventFormat.dayLabel(item.date, today) + time, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold
            )
            Text(item.subtitle, style = MaterialTheme.typography.bodyMedium)
            Text(
                "This trip comes from Zyke Message and cannot be changed here. Open Zyke Message for the live status and the alarm.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary
            )
            SuiteActionPair(
                SuiteAction("Open Zyke Message", { onIntent(Intent.MessageAppOpened) }, SuiteIcons.Chat),
                SuiteAction("Close", { onIntent(Intent.SheetClosed) })
            )
        }
    }
}

/** For a repeating event: this one, this and the ones after it, or all of them. */
@Composable
internal fun DeleteScopeSheet(title: String, onIntent: (Intent) -> Unit) {
    AdaptiveSheet(title = "Delete repeating event", onDismiss = { onIntent(Intent.DeleteDismissed) }, autoPage = false, subtitle = title) {
        Column(Modifier.fillMaxWidth().padding(horizontal = Spacing.xl).padding(bottom = Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            val full = Modifier.fillMaxWidth()
            SuiteActionButton(
                "This event", { onIntent(Intent.DeleteScopeChosen(EventScope.THIS)) }, full, style = SuiteActionStyle.Secondary
            )
            SuiteActionButton(
                "This and following events", { onIntent(Intent.DeleteScopeChosen(EventScope.FOLLOWING)) }, full,
                style = SuiteActionStyle.Secondary
            )
            SuiteActionButton("All events", { onIntent(Intent.DeleteScopeChosen(EventScope.ALL)) }, full)
            SuiteActionButton("Cancel", { onIntent(Intent.DeleteDismissed) }, full, style = SuiteActionStyle.Quiet)
        }
    }
}
