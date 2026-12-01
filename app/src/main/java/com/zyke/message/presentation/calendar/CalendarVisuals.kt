package com.zyke.message.presentation.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import com.zyke.message.presentation.common.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zyke.message.domain.calendar.DeviceEvent
import com.zyke.message.domain.calendar.EventFormat
import com.zyke.message.domain.calendar.OverlayItem
import com.zyke.message.presentation.theme.AppShapes
import com.zyke.message.presentation.theme.Spacing
import com.zyke.message.presentation.theme.Tonal
import com.zyke.message.presentation.theme.tonalFill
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
internal fun eventCaption(event: DeviceEvent, zone: ZoneId): String =
    listOfNotNull(EventFormat.timeRange(event, zone), event.location?.takeIf { it.isNotBlank() }).joinToString(", ")

/** One event as a row: its colour as a stripe, the title, the time and place; the whole row opens the event. */
@Composable
internal fun EventRow(event: DeviceEvent, color: Color, zone: ZoneId, onClick: () -> Unit, modifier: Modifier = Modifier,
    dateLine: String? = null) {
    val caption = listOfNotNull(dateLine, eventCaption(event, zone)).joinToString(", ")
    Row(
        modifier.fillMaxWidth().clip(AppShapes.control).background(tonalFill(Tonal.Quiet))
            .clickable(role = Role.Button, onClickLabel = "Open ${event.title.ifBlank { "event" }}", onClick = onClick)
            .heightIn(min = 56.dp).padding(horizontal = Spacing.md, vertical = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.width(4.dp).height(36.dp).clip(RoundedCornerShape(2.dp)).background(color))
        Spacer(Modifier.width(Spacing.md))
        Box(Modifier.weight(1f)) {
            androidx.compose.foundation.layout.Column {
                Text(
                    event.title.ifBlank { "(No title)" }, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold,
                    maxLines = 2, overflow = TextOverflow.Ellipsis
                )
                Text(
                    caption, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary,
                    maxLines = 2, overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/** One line of Zyke Message's plan ahead: read only, in the money colour, with a small "Bills" tag so it is never taken for an event. */
@Composable
internal fun OverlayRow(item: OverlayItem, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val color = MaterialTheme.colorScheme.tertiary
    Row(
        modifier.fillMaxWidth().clip(AppShapes.control).background(color.copy(alpha = 0.10f))
            .clickable(role = Role.Button, onClickLabel = "Open ${item.title}", onClick = onClick)
            .heightIn(min = 56.dp).padding(horizontal = Spacing.md, vertical = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(Spacing.md))
        androidx.compose.foundation.layout.Column(Modifier.weight(1f)) {
            Text(
                item.title + if (item.done) ", paid" else "", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold,
                maxLines = 2, overflow = TextOverflow.Ellipsis
            )
            Text(
                "Bills and payments, " + item.subtitle, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.secondary,
                maxLines = 2, overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/** The header of a day in a list: "Wed 9 Dec", with "Today" beside it. */
@Composable
internal fun DayHeading(date: LocalDate, today: LocalDate, count: Int, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().padding(top = Spacing.md, bottom = Spacing.xs), verticalAlignment = Alignment.CenterVertically) {
        Text(
            EventFormat.dayLabel(date, today), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
                color = if (date == today) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
        )
        if (date == today) {
            Spacer(Modifier.width(Spacing.sm))
            Text("Today", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        }
        Spacer(Modifier.weight(1f))
        if (count > 0) Text(if (count == 1) "1 event" else "$count events", style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.secondary)
    }
}
