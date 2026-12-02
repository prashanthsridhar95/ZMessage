package com.zyke.message.presentation.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import com.zyke.message.presentation.common.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zyke.message.domain.calendar.DeviceEvent
import com.zyke.message.domain.calendar.EventFormat
import com.zyke.message.presentation.common.tappable
import com.zyke.message.presentation.suite.SuiteMetrics
import com.zyke.message.presentation.suite.SuiteTheme
import com.zyke.message.presentation.suite.SuiteType
import com.zyke.message.presentation.theme.AppShapes
import com.zyke.message.presentation.theme.Spacing
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

/** The colour of a calendar or an event as the provider stores it (0xAARRGGBB). */
internal fun calendarColor(argb: Int): Color = Color(argb)

/** Text that reads on [background]: black on a light colour, white on a dark one. */
internal fun inkOn(background: Color): Color = if (background.luminance() > 0.5f) Color.Black else Color.White

/** The line a screen reader hears for a day of the month grid: "Wednesday 9 December, today, 3 events". */
internal fun daySpoken(date: LocalDate, today: LocalDate, events: Int, bills: Int, locale: Locale = Locale.getDefault()): String {
    val parts = ArrayList<String>()
    parts += java.time.format.DateTimeFormatter.ofPattern("EEEE d MMMM", locale).format(date)
    if (date == today) parts += "today"
    parts += when (events) {
        0 -> "no events"
        1 -> "1 event"
        else -> "$events events"
    }
    if (bills > 0) parts += if (bills == 1) "1 bill or payment" else "$bills bills and payments"
    return parts.joinToString(", ")
}

/** What the row of an event says under its title: the time, then the place. */
internal fun eventCaption(event: DeviceEvent, zone: ZoneId, h24: Boolean = false): String =
    listOfNotNull(EventFormat.timeRange(event, zone, h24 = h24), event.location?.takeIf { it.isNotBlank() }).joinToString(", ")

/** One event as a row: its colour as a tick, the title, the time and place; the whole row opens the event. Used where rows stand alone (search). */
@Composable
internal fun EventRow(event: DeviceEvent, color: Color, zone: ZoneId, onClick: () -> Unit, modifier: Modifier = Modifier,
    dateLine: String? = null) {
    val colors = SuiteTheme.colors
    val caption = listOfNotNull(dateLine, eventCaption(event, zone, LocalH24.current)).joinToString(", ")
    Row(
        modifier.fillMaxWidth().clip(AppShapes.card).background(colors.tray)
            .tappable(onClick, onClickLabel = "Open ${event.title.ifBlank { "event" }}")
            .heightIn(min = SuiteMetrics.target + Spacing.md).padding(horizontal = Spacing.lg, vertical = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.width(Spacing.xs).height(SuiteMetrics.target - Spacing.sm).clip(RoundedCornerShape(2.dp)).background(color))
        Column(Modifier.weight(1f).padding(start = Spacing.md)) {
            Text(event.title.ifBlank { "(No title)" }, style = SuiteType.title, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(caption, style = SuiteType.caption, color = colors.muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}
