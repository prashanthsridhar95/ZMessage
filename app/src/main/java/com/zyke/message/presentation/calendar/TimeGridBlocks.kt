package com.zyke.message.presentation.calendar

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zyke.message.domain.calendar.BlockDetail
import com.zyke.message.domain.calendar.DeviceEvent
import com.zyke.message.domain.calendar.EventFormat
import com.zyke.message.domain.calendar.MinuteSpan
import com.zyke.message.domain.calendar.PlacedEvent
import com.zyke.message.domain.calendar.TimeGridMath
import com.zyke.message.presentation.calendar.CalendarContract.Intent
import com.zyke.message.presentation.calendar.CalendarContract.State
import com.zyke.message.presentation.common.Text
import com.zyke.message.presentation.motion.rememberMotion
import com.zyke.message.presentation.suite.SuiteTheme
import com.zyke.message.presentation.suite.SuiteType
import com.zyke.message.presentation.suite.suitePress
import java.time.LocalDate
import kotlin.math.roundToInt

private const val WASH_ALPHA = 0.24f
private const val GHOST_ALPHA = 0.5f
private const val DIMMED_ALPHA = 0.3f
private const val LINE_DP = 14f
private const val MINUTES_PER_HOUR = 60f
private val TickWidth = 3.dp
private val HandleZone = 18.dp
private val MinResizeHeight = 40.dp
private val NarrowBlock = 64.dp
private const val NARROW_SP = 11f

/** What a block of the grid needs from the grid around it to be dragged. */
internal class BlockDragging(
    val dayIndex: Int,
    val dayCount: Int,
    val dayWidthPx: Float,
    val hourPx: Float,
    val current: GridDrag?,
    val onDrag: (GridDrag?) -> Unit,
    val onCommit: (GridDrag) -> Unit,
    val onTick: () -> Unit
)

/** One event of a day: a wash of its colour with a tick down its side, saying as much as its height allows; long press to move, bottom edge to stretch. */
@Composable
internal fun EventBlock(
    state: State, placed: PlacedEvent, day: LocalDate, dayWidth: Dp, hourDp: Float, drag: BlockDragging, onIntent: (Intent) -> Unit
) {
    val event = placed.event
    val color = calendarColor(state.colorOf(event))
    val h24 = LocalH24.current
    val real = spanInDay(event, day, state.zone)
    val editable = real.takeIf { !event.repeats && state.calendarOf(event)?.writable == true }
    val span = TimeGridMath.drawn(MinuteSpan(placed.startMinute, placed.endMinute))
    val height = (hourDp * span.duration / MINUTES_PER_HOUR).dp
    val width = dayWidth / placed.columns
    val source = remember { MutableInteractionSource() }
    val spoken = event.title.ifBlank { "No title" } + ", " + EventFormat.timeRange(event, state.zone, h24 = h24)
    val dimmed = drag.current?.event?.id == event.id
    Box(
        Modifier.absoluteOffset(x = width * placed.column, y = (hourDp * span.start / MINUTES_PER_HOUR).dp)
            .width(width).height(height).padding(horizontal = 1.dp, vertical = 0.5.dp)
            .alpha(if (dimmed) DIMMED_ALPHA else 1f).suitePress(source)
            .clip(RoundedCornerShape(6.dp)).background(color.copy(alpha = WASH_ALPHA))
            .clickable(interactionSource = source, indication = null, role = Role.Button) { onIntent(Intent.EventTapped(event)) }
            .semantics { contentDescription = spoken }
            .then(if (editable != null) Modifier.moveByLongPress(event, editable, drag) else Modifier)
    ) {
        Box(Modifier.width(TickWidth).fillMaxSize().background(color))
        BlockText(event, height, width < NarrowBlock, state.zone, Modifier.padding(start = TickWidth + 3.dp, end = 2.dp, top = 2.dp))
        if (editable != null && height >= MinResizeHeight) {
            ResizeHandle(event, editable, drag, Modifier.align(Alignment.BottomCenter), shown = dimmed)
        }
    }
}

/**
 * What a block says. A wide block gives the title, then the time and place as height allows; a narrow one (a week's column) wraps the title
 * over every line it has instead of cutting it to a few letters, the way a paper diary would.
 */
@Composable
private fun BlockText(event: DeviceEvent, height: Dp, narrow: Boolean, zone: java.time.ZoneId, modifier: Modifier) {
    val state = SuiteTheme.colors
    val detail = if (narrow) BlockDetail.TITLE else TimeGridMath.detailFor(height.value, LINE_DP)
    val h24 = LocalH24.current
    val lines = maxOf(1, (height.value / LINE_DP).toInt())
    val titleLines = when (detail) {
        BlockDetail.TITLE -> lines
        BlockDetail.TITLE_TIME -> maxOf(1, lines - 1)
        BlockDetail.TITLE_TIME_PLACE -> maxOf(1, lines - 2)
    }
    val style = if (narrow) SuiteType.caption.copy(fontSize = NARROW_SP.sp, lineHeight = (NARROW_SP + 2).sp) else SuiteType.caption
    Column(modifier.clearAndSetSemantics { }) {
        Text(
            event.title.ifBlank { "(No title)" }, style = style, fontWeight = FontWeight.SemiBold, color = state.ink,
            maxLines = titleLines, softWrap = !(narrow && titleLines == 1),
            overflow = if (narrow) TextOverflow.Clip else TextOverflow.Ellipsis
        )
        if (detail != BlockDetail.TITLE) {
            Text(
                EventFormat.timeRange(event, zone, h24 = h24), style = SuiteType.caption, color = state.muted, maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        val place = event.location
        if (detail == BlockDetail.TITLE_TIME_PLACE && place != null) {
            Text(place, style = SuiteType.caption, color = state.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

private fun Modifier.moveByLongPress(event: DeviceEvent, base: MinuteSpan, drag: BlockDragging): Modifier =
    pointerInput(event.id, event.startMillis, drag.dayIndex, drag.hourPx, drag.dayWidthPx) {
        var dx = 0f
        var dy = 0f
        var latest: GridDrag? = null
        detectDragGesturesAfterLongPress(
            onDragStart = {
                dx = 0f
                dy = 0f
                drag.onTick()
                latest = GridDrag(event, drag.dayIndex, base, DragKind.MOVE).also(drag.onDrag)
            },
            onDrag = { change, amount ->
                change.consume()
                dx += amount.x
                dy += amount.y
                val minutes = (dy / drag.hourPx * MINUTES_PER_HOUR).roundToInt()
                val index = (drag.dayIndex + TimeGridMath.daysShifted(dx, drag.dayWidthPx)).coerceIn(0, drag.dayCount - 1)
                val next = GridDrag(event, index, TimeGridMath.moved(base, minutes), DragKind.MOVE)
                if (next.span != latest?.span || next.dayIndex != latest?.dayIndex) drag.onTick()
                latest = next.also(drag.onDrag)
            },
            onDragEnd = { latest?.let(drag.onCommit) },
            onDragCancel = { drag.onDrag(null) }
        )
    }

/** The strip at the bottom of a block that stretches its end; a small pill shows it while the block is being changed. */
@Composable
private fun ResizeHandle(event: DeviceEvent, base: MinuteSpan, drag: BlockDragging, modifier: Modifier, shown: Boolean) {
    Box(
        modifier.fillMaxWidth().height(HandleZone).pointerInput(event.id, event.endMillis, drag.dayIndex, drag.hourPx) {
            var dy = 0f
            var latest: GridDrag? = null
            detectVerticalDragGestures(
                onDragStart = {
                    dy = 0f
                    drag.onTick()
                    latest = GridDrag(event, drag.dayIndex, base, DragKind.RESIZE).also(drag.onDrag)
                },
                onVerticalDrag = { change, amount ->
                    change.consume()
                    dy += amount
                    val minutes = (dy / drag.hourPx * MINUTES_PER_HOUR).roundToInt()
                    val next = GridDrag(event, drag.dayIndex, TimeGridMath.endResized(base, minutes), DragKind.RESIZE)
                    if (next.span != latest?.span) drag.onTick()
                    latest = next.also(drag.onDrag)
                },
                onDragEnd = { latest?.let(drag.onCommit) },
                onDragCancel = { drag.onDrag(null) }
            )
        },
        contentAlignment = Alignment.BottomCenter
    ) {
        if (shown) Box(Modifier.padding(bottom = 3.dp).width(20.dp).height(3.dp).clip(CircleShape).background(SuiteTheme.colors.muted))
    }
}

/** The block the finger is making or carrying: a stronger tone and an outline (no shadow), with its time written live. */
@Composable
internal fun GhostBlock(drag: GridDrag, color: Color, dayWidth: Dp, hourDp: Float) {
    val h24 = LocalH24.current
    val span = drag.span
    val height = (hourDp * span.duration / MINUTES_PER_HOUR).dp
    val label = drag.event?.title?.ifBlank { "(No title)" } ?: "New event"
    val range = spanLabel(span, h24)
    Column(
        Modifier.absoluteOffset(y = (hourDp * span.start / MINUTES_PER_HOUR).dp).width(dayWidth).height(height)
            .padding(horizontal = 1.dp).clip(RoundedCornerShape(6.dp)).background(color.copy(alpha = GHOST_ALPHA))
            .border(1.5.dp, color, RoundedCornerShape(6.dp)).padding(horizontal = 6.dp, vertical = 2.dp).clearAndSetSemantics { }
    ) {
        Text(label, style = SuiteType.caption, fontWeight = FontWeight.Bold, color = SuiteTheme.colors.ink, maxLines = 1)
        if (height >= (LINE_DP * 2).dp) Text(range, style = SuiteType.caption, color = SuiteTheme.colors.ink, maxLines = 1)
    }
}

/** "9:15 - 10:00 AM" for minutes after midnight. */
internal fun spanLabel(span: MinuteSpan, h24: Boolean): String {
    fun clock(minute: Int): String {
        val time = java.time.LocalTime.of((minute / 60).coerceAtMost(23), minute % 60)
        return time.format(java.time.format.DateTimeFormatter.ofPattern(if (h24) "HH:mm" else "h:mm a"))
    }
    return clock(span.start) + " - " + clock(span.end.coerceAtMost(TimeGridMath.MINUTES_PER_DAY - 1))
}

/** The line at the current time: it grows into place the first time it is drawn (once, never looping). */
@Composable
internal fun NowLine(minutes: Int, hourDp: Float, color: Color) {
    val motion = rememberMotion()
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    val grow by animateFloatAsState(if (shown) 1f else 0.2f, motion.gentle(), label = "now-line")
    val y = (hourDp * minutes / MINUTES_PER_HOUR).dp
    Box(
        Modifier.absoluteOffset(y = y - 1.dp).fillMaxWidth().height(2.dp)
            .graphicsLayer {
                scaleX = grow
                transformOrigin = TransformOrigin(0f, 0.5f)
            }.background(color).clearAndSetSemantics { }
    )
    Box(
        Modifier.absoluteOffset(x = (-4).dp, y = y - 4.dp).size(8.dp)
            .graphicsLayer {
                scaleX = grow
                scaleY = grow
            }.clip(CircleShape).background(color).clearAndSetSemantics { }
    )
}
