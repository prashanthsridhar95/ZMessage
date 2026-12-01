package com.zyke.message.presentation.dashboard.components

import androidx.compose.runtime.ReadOnlyComposable
import com.zyke.message.presentation.format.FormatCache
import com.zyke.message.presentation.theme.AppColors
import com.zyke.message.presentation.motion.Motion
import com.zyke.message.presentation.motion.AnimatedAmount
import com.zyke.message.presentation.motion.CrossfadeContent
import com.zyke.message.presentation.motion.rememberMotion
import com.zyke.message.presentation.motion.rememberProgressReveal
import com.zyke.message.presentation.theme.Spacing
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import com.zyke.message.presentation.common.ButtonStyle
import com.zyke.message.presentation.common.ButtonSize
import com.zyke.message.presentation.common.AppButton
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import com.zyke.message.domain.chart.ChartMath
import com.zyke.message.presentation.common.ScrubReadout
import com.zyke.message.presentation.common.ScrubTooltip
import com.zyke.message.presentation.common.chartScrub
import com.zyke.message.presentation.common.drawScrubDot
import com.zyke.message.presentation.common.drawScrubLine
import com.zyke.message.presentation.common.ScrubState
import com.zyke.message.presentation.common.rememberScrubState
import java.time.LocalDate
import com.zyke.message.presentation.common.scrubLineColor
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.background
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.zyke.message.domain.dashboard.Dashboard
import com.zyke.message.domain.dashboard.DashboardPeriod
import com.zyke.message.domain.dashboard.TrendPoint
import com.zyke.message.presentation.format.DisplayFormatters
import com.zyke.message.presentation.messages.components.Caption
import java.math.BigDecimal
import java.util.Locale

private val IncomeColor: Color @Composable @ReadOnlyComposable get() = AppColors.success
private val ExpenseColor: Color @Composable @ReadOnlyComposable get() = AppColors.danger

/**
 * The top of the Spend tab: money out and money in over the period as two lines. The two totals underneath are
 * also the switch for the lists below (spent or received).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun IncomeExpenseCard(
    dashboard: Dashboard,
    expense: List<TrendPoint>,
    income: List<TrendPoint>,
    period: DashboardPeriod,
    /** Moves to the pay cycle before (-1) or after (1); null where the chart cannot be moved. */
    onShift: ((Int) -> Unit)? = null,
    canGoForward: Boolean = false,
    modifier: Modifier = Modifier,
    /** True on the screen's first showing, so the two totals count up from zero once. */
    countFromZero: Boolean = false
) {
    val amountsHidden = com.zyke.message.presentation.common.LocalPrivacyMode.current.hidden
    val dates = (expense.map { it.start } + income.map { it.start }).distinct().sorted()
    val spentByDate = expense.associate { it.start to it.amount }
    val receivedByDate = income.associate { it.start to it.amount }
    val spent = dates.map { spentByDate[it] ?: BigDecimal.ZERO }
    val received = dates.map { receivedByDate[it] ?: BigDecimal.ZERO }
    val caption = when (period) {
        DashboardPeriod.THIS_MONTH, DashboardPeriod.LAST_MONTH, DashboardPeriod.CUSTOM -> periodName(dashboard.range)
        DashboardPeriod.LAST_3_MONTHS -> "Last 3 months"
        DashboardPeriod.ALL_TIME -> "All time"
    }
    val gridColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
    val incomeColor = IncomeColor
    val expenseColor = ExpenseColor

    Column(modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (onShift != null) AppButton("‹", { onShift(-1) }, style = ButtonStyle.TEXT, size = ButtonSize.COMPACT)
            CrossfadeContent(caption, Modifier.weight(1f), label = "period-caption") { shown ->
                Caption(shown.uppercase(), Modifier.fillMaxWidth(), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            }
            if (onShift != null) AppButton("›", { onShift(1) }, style = ButtonStyle.TEXT, size = ButtonSize.COMPACT, enabled = canGoForward)
        }
        // Side by side while they fit; one above the other on a narrow screen or at a large text size.
        FlowRow(
            Modifier.padding(top = Spacing.md),
            horizontalArrangement = Arrangement.spacedBy(Spacing.xxl),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm)
        ) {
            Total("Spent", dashboard.spentTotal, ExpenseColor, countFromZero)
            Total("Received", dashboard.receivedTotal, IncomeColor, countFromZero)
        }

        if (dates.size >= 2) {
            IncomeExpenseLines(dashboard, dates, spent, received, gridColor, incomeColor, expenseColor, amountsHidden)
        } else {
            Caption("Not enough days yet", Modifier.padding(top = Spacing.lg))
        }
    }
}

@Composable
private fun IncomeExpenseLines(
    dashboard: Dashboard,
    dates: List<LocalDate>,
    spent: List<BigDecimal>,
    received: List<BigDecimal>,
    gridColor: Color,
    incomeColor: Color,
    expenseColor: Color,
    amountsHidden: Boolean
) {
        val last = dates.size - 1
        val maxZoom = (dates.size / MIN_VISIBLE_POINTS.toFloat()).coerceAtLeast(1f)
        var zoom by rememberSaveable(dates.first(), dates.size) { mutableFloatStateOf(1f) }
        var view by rememberSaveable(dates.first(), dates.size) { mutableFloatStateOf(0f) }
        val span = last / zoom
        val viewAt = view.coerceIn(0f, (last - span).coerceAtLeast(0f))

        // The lines draw themselves in from the left once, when first shown; the progress is read while drawing.
        val reveal = rememberProgressReveal(1f)
        val motion = rememberMotion()
        val shownSpan by animateFloatAsState(span, motion.tween(Motion.STANDARD_MS), label = "zoom-span")
        val shownView by animateFloatAsState(viewAt, motion.tween(Motion.STANDARD_MS), label = "zoom-view")

        val scrub = rememberScrubState(dates)
        val padPx = with(LocalDensity.current) { 6.dp.toPx() }
        val ring = MaterialTheme.colorScheme.surface
        val crosshair = scrubLineColor()
        val dayFmt = FormatCache.pattern("d MMM", Locale.getDefault())
        // The scale follows what is on screen, so zooming into a quiet stretch shows its detail.
        fun visiblePeak(from: Int, to: Int): Float =
            (spent.subList(from, to + 1) + received.subList(from, to + 1)).maxOrNull()?.takeIf { it.signum() > 0 }?.toFloat() ?: 1f
        fun pointY(value: BigDecimal, height: Float): Float {
            val from = kotlin.math.floor(shownView).toInt().coerceIn(0, last)
            val to = kotlin.math.ceil(shownView + shownSpan).toInt().coerceIn(0, last)
            return height - padPx - (height - 2 * padPx) * (value.toFloat() / visiblePeak(from, to))
        }
        fun pointX(index: Int, width: Float) = padPx + (index - shownView) / shownSpan.coerceAtLeast(MIN_SPAN) * (width - 2 * padPx)

        // The readout the finger drives (a hint while nothing is touched).
        ScrubReadout(scrub) { at ->
            val text = if (at in dates.indices) {
                "${dayFmt.format(dates[at])} \u00B7 Spent ${DisplayFormatters.rupees(spent[at])} \u00B7 Received ${DisplayFormatters.rupees(received[at])}"
            } else "Touch and slide to read each day"
            Caption(
                text, Modifier.padding(top = Spacing.lg).semantics { liveRegion = LiveRegionMode.Polite },
                color = MaterialTheme.colorScheme.secondary, maxLines = 2
            )
        }
        ChartBox(aspect = 0.5f, minHeight = 120.dp, maxHeight = 200.dp, modifier = Modifier.padding(top = Spacing.sm)) {
        Canvas(
            Modifier
                .fillMaxSize()
                .pointerInput(dates.size) {
                    detectTransformGestures { _, pan, gestureZoom, _ ->
                        val newZoom = (zoom * gestureZoom).coerceIn(1f, maxZoom)
                        // Pan in points: how many points the finger moved across the visible stretch.
                        val visibleSpan = last / newZoom
                        val moved = -pan.x / size.width * visibleSpan
                        zoom = newZoom
                        view = (view.coerceIn(0f, (last - span).coerceAtLeast(0f)) + moved).coerceIn(0f, (last - visibleSpan).coerceAtLeast(0f))
                    }
                }
                // After the pinch above, so it sees a single finger first; a second finger leaves the gesture to the zoom.
                .chartScrub(
                    scrub, dates.size,
                    indexAt = { x, w -> ChartMath.windowIndexAt(x, padPx, w - padPx, shownView, shownSpan.coerceAtLeast(MIN_SPAN), dates.size) },
                    speak = { i ->
                        val at = i.coerceIn(0, last)
                        "${dayFmt.format(dates[at])}, spent ${DisplayFormatters.rupees(spent[at])}, received ${DisplayFormatters.rupees(received[at])}"
                    },
                    pointName = "day"
                )
                .semantics {
                    val spoken = "Line chart of money spent and received. Spent ${DisplayFormatters.rupees(dashboard.spentTotal)}, " +
                        "received ${DisplayFormatters.rupees(dashboard.receivedTotal)}. Slide a finger to read each day. Pinch to zoom."
                    contentDescription = if (amountsHidden) com.zyke.message.domain.privacy.AmountMasker.maskSpoken(spoken) else spoken
                }
        ) {
            val pad = 6.dp.toPx()
            val usableWidth = size.width - 2 * pad
            val usable = size.height - 2 * pad
            fun x(index: Int) = pad + (index - shownView) / shownSpan.coerceAtLeast(MIN_SPAN) * usableWidth

            // The scale follows what is on screen, so zooming into a quiet stretch shows its detail.
            val from = kotlin.math.floor(shownView).toInt().coerceIn(0, last)
            val to = kotlin.math.ceil(shownView + shownSpan).toInt().coerceIn(0, last)
            val peak = visiblePeak(from, to)

            drawLine(gridColor, Offset(0f, size.height - pad), Offset(size.width, size.height - pad), strokeWidth = 1.dp.toPx())
            repeat(GRID_LINES) { i ->
                val y = pad + usable * (i + 1) / (GRID_LINES + 1)
                drawLine(gridColor.copy(alpha = 0.06f), Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
            }

            fun draw(values: List<BigDecimal>, color: Color) {
                val points = (from..to).map { i -> Offset(x(i), size.height - pad - usable * (values[i].toFloat() / peak)) }
                val whole = Path().apply { points.forEachIndexed { i, p -> if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) } }
                val measure = PathMeasure().apply { setPath(whole, false) }
                val drawn = Path()
                measure.getSegment(0f, measure.length * reveal.value, drawn, true)
                drawPath(drawn, color, style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                val tip = if (reveal.value >= 1f) points.last() else measure.getPosition(measure.length * reveal.value)
                drawCircle(color, radius = 4.dp.toPx(), center = tip)
                // Zoomed in far enough, each day or month gets its own dot.
                if (shownSpan <= DOT_SPAN) points.forEach { drawCircle(color, radius = 2.5.dp.toPx(), center = it) }
            }
            draw(received, incomeColor)
            draw(spent, expenseColor)

            val at = scrub.index
            if (at in from..to) {
                val cx = x(at)
                drawScrubLine(cx, 0f, size.height - pad, crosshair, scrub.strength)
                drawScrubDot(Offset(cx, size.height - pad - usable * (received[at].toFloat() / peak)), incomeColor, ring, scrub.strength)
                drawScrubDot(Offset(cx, size.height - pad - usable * (spent[at].toFloat() / peak)), expenseColor, ring, scrub.strength)
            }
        }
        IncomeExpenseTooltip(
            scrub, dates, spent, received, dayFmt,
            anchorX = { i, w -> pointX(i, w) },
            anchorY = { i, h ->
                val at = i.coerceIn(0, last)
                pointY(maxOf(spent[at], received[at]), h)
            }
        )
        }
        ZoomBar(
            from = dayFmt.format(dates[kotlin.math.round(viewAt).toInt().coerceIn(0, last)]),
            to = dayFmt.format(dates[kotlin.math.round(viewAt + span).toInt().coerceIn(0, last)]),
            canZoomOut = zoom > 1f,
            canZoomIn = zoom < maxZoom,
            onZoomOut = { zoom = (zoom / ZOOM_STEP).coerceIn(1f, maxZoom) },
            onZoomIn = { zoom = (zoom * ZOOM_STEP).coerceIn(1f, maxZoom) }
        )
}

private const val MIN_VISIBLE_POINTS = 4
private const val MIN_SPAN = 0.5f
private const val ZOOM_STEP = 1.6f
private const val DOT_SPAN = 14f
private const val GRID_LINES = 3

/** One of the two lines of the chart, named, coloured as it is drawn, with what it adds up to. */
@Composable
private fun Total(label: String, amount: BigDecimal, color: Color, countFromZero: Boolean) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(8.dp).background(color, CircleShape))
            Spacer(Modifier.width(6.dp))
            Caption(label)
        }
        AnimatedAmount(
            amount,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
            fit = true,
            fromZero = countFromZero
        )
    }
}

/** The two ends of what is on screen, with the zoom buttons between them. */
@Composable
private fun ZoomBar(from: String, to: String, canZoomOut: Boolean, canZoomIn: Boolean, onZoomOut: () -> Unit, onZoomIn: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = Spacing.xs), verticalAlignment = Alignment.CenterVertically) {
        Caption(from, Modifier.weight(1f))
        AppButton("−", onZoomOut, style = ButtonStyle.TEXT, size = ButtonSize.COMPACT, enabled = canZoomOut)
        AppButton("+", onZoomIn, style = ButtonStyle.TEXT, size = ButtonSize.COMPACT, enabled = canZoomIn)
        Caption(to, Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.End)
    }
}

/** The chip over the touched day: what was spent, what was received and which day it was. */
@Composable
private fun IncomeExpenseTooltip(
    scrub: ScrubState,
    dates: List<LocalDate>,
    spent: List<BigDecimal>,
    received: List<BigDecimal>,
    dayFmt: java.time.format.DateTimeFormatter,
    anchorX: (index: Int, width: Float) -> Float,
    anchorY: (index: Int, height: Float) -> Float
) {
    ScrubTooltip(scrub, anchorX = anchorX, anchorY = anchorY) { i ->
        val at = i.coerceIn(0, dates.size - 1)
        ScrubChipText(
            "Spent " + DisplayFormatters.rupees(spent[at]),
            listOf("Received " + DisplayFormatters.rupees(received[at]), dayFmt.format(dates[at]))
        )
    }
}
