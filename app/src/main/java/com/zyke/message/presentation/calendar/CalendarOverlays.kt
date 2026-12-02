package com.zyke.message.presentation.calendar

import androidx.compose.runtime.Composable
import com.zyke.message.presentation.calendar.CalendarContract.Intent
import com.zyke.message.presentation.calendar.CalendarContract.Sheet
import com.zyke.message.presentation.calendar.CalendarContract.State
import com.zyke.message.presentation.common.ConfirmDialog

/** Everything drawn over the calendar: the event page, the form, the sheets and the delete questions. */
@Composable
internal fun CalendarOverlays(state: State, onIntent: (Intent) -> Unit) {
    state.detail?.let { detail ->
        EventDetailPage(state, detail, onIntent)
        if (detail.askDelete) {
            ConfirmDialog(
                title = "Delete this event?",
                    body = "\"${detail.event.title.ifBlank { "This event" }}\" is removed from your calendar. You can undo it right after.",
                confirmLabel = "Delete", onConfirm = { onIntent(Intent.DeleteConfirmed) }, onDismiss = { onIntent(Intent.DeleteDismissed) }
            )
        }
        if (detail.askScope) DeleteScopeSheet(detail.event.title.ifBlank { "This event" }, onIntent)
    }
    state.editor?.let { EventEditorPage(state, it, onIntent) }
    when (val sheet = state.sheet) {
        Sheet.Calendars -> CalendarsSheet(state, onIntent)
        Sheet.Settings -> CalendarSettingsPage(state, onIntent)
        Sheet.Search -> CalendarSearchPage(state, onIntent)
        Sheet.WriteExplain -> WriteExplainSheet(onIntent)
        is Sheet.Plan -> PlanItemSheet(sheet.item, state.today, onIntent)
        is Sheet.Trip -> TripItemSheet(sheet.item, state.today, onIntent)
        null -> Unit
    }
}
