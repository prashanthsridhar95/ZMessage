package com.zyke.message.notifications

import android.Manifest
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.pm.PackageManager
import android.view.View
import android.widget.RemoteViews
import androidx.core.content.ContextCompat
import com.zyke.message.R
import com.zyke.message.data.calendar.CalendarContractRepository
import com.zyke.message.data.calendar.CalendarPreferencesAdapter
import com.zyke.message.domain.calendar.CalendarFilter
import com.zyke.message.domain.calendar.WidgetAgenda
import com.zyke.message.domain.calendar.WidgetRow
import com.zyke.message.domain.suite.SuiteApps
import com.zyke.message.domain.suite.SuiteLink
import com.zyke.message.presentation.suite.SuiteIntents
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * A home-screen widget with the next events of the phone's calendars (the ones Zyke Calendar shows): when, and what. Tapping it opens
 * today in Zyke Calendar. It reads the calendar provider only while it is redrawn, keeps nothing and shows nothing in Demo mode. The
 * titles are on the home screen once the person adds the widget: that is what a calendar widget is for.
 */
class CalendarAgendaWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                val views = runCatching { views(context) }.getOrElse { RemoteViews(context.packageName, R.layout.widget_calendar_agenda) }
                appWidgetIds.forEach { manager.updateAppWidget(it, views) }
            } finally {
                pending.finish()
            }
        }
    }

    private suspend fun views(context: Context): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_calendar_agenda)
        val zone = ZoneId.systemDefault()
        val now = Instant.now()
        views.setTextViewText(R.id.cal_heading, WidgetAgenda.heading(now, zone))
        val demo = com.zyke.message.data.demo.DemoMode.active
        val canRead = !demo && ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED
        val rows = if (canRead) upcoming(context, now, zone) else emptyList()
        CAL_ROWS.forEachIndexed { index, ids ->
            val row = rows.getOrNull(index)
            views.setViewVisibility(ids.container, if (row == null) View.GONE else View.VISIBLE)
            if (row != null) {
                views.setTextViewText(ids.time, row.time)
                views.setTextViewText(ids.title, row.title)
            }
        }
        views.setViewVisibility(R.id.cal_empty, if (rows.isEmpty()) View.VISIBLE else View.GONE)
        val words = when {
            demo -> R.string.calendar_widget_demo
            !canRead -> R.string.calendar_widget_needs_access
            else -> R.string.calendar_widget_nothing
        }
        views.setTextViewText(R.id.cal_empty, context.getString(words))
        val open = SuiteIntents.intentFor(context, SuiteApps.CALENDAR, SuiteLink.Day(java.time.LocalDate.now(zone)))
        if (open != null) {
            views.setOnClickPendingIntent(
                R.id.cal_root,
                PendingIntent.getActivity(context, 0, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            )
        }
        return views
    }

    private suspend fun upcoming(context: Context, now: Instant, zone: ZoneId): List<WidgetRow> {
        val settings = CalendarPreferencesAdapter(context).settings.value
        val from = now.toEpochMilli()
        val events = CalendarContractRepository(context).events(from, from + WEEK_MS)
        val visible = CalendarFilter.visible(events, settings.hiddenCalendarIds, settings.showDeclined)
        val h24 = settings.clock.is24(android.text.format.DateFormat.is24HourFormat(context))
        return WidgetAgenda.rows(visible, now, zone, h24 = h24)
    }

    private class Ids(val container: Int, val time: Int, val title: Int)

    private companion object {
        const val WEEK_MS = 7 * 86_400_000L
        val CAL_ROWS = listOf(
            Ids(R.id.cal_row_0, R.id.cal_time_0, R.id.cal_title_0), Ids(R.id.cal_row_1, R.id.cal_time_1, R.id.cal_title_1),
            Ids(R.id.cal_row_2, R.id.cal_time_2, R.id.cal_title_2), Ids(R.id.cal_row_3, R.id.cal_time_3, R.id.cal_title_3)
        )
    }
}
