package com.zyke.message.presentation.dashboard.components

import com.zyke.message.presentation.common.ScrubReadout
import com.zyke.message.presentation.common.drawScrubDot
import com.zyke.message.presentation.common.drawScrubLine
import com.zyke.message.presentation.common.scrubLineColor
import com.zyke.message.presentation.common.ScrubTooltip
import com.zyke.message.presentation.common.chartScrub
import com.zyke.message.presentation.common.rememberScrubState
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import com.zyke.message.domain.chart.ChartMath
import com.zyke.message.domain.chart.ChartSpeech
import com.zyke.message.presentation.motion.rememberProgressReveal
import com.zyke.message.presentation.theme.Spacing
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.zyke.message.domain.dashboard.TrendPoint
import com.zyke.message.domain.dashboard.TrendUnit
import com.zyke.message.domain.model.MessageCategory
import com.zyke.message.presentation.common.rememberGrowingState
import com.zyke.message.presentation.format.DisplayFormatters
import com.zyke.message.presentation.messages.components.Caption
import java.math.BigDecimal
import java.time.format.DateTimeFormatter
import java.util.Locale

private class TrendBar(val fraction: Float, val segments: List<Pair<Float, Color>>)

/**
 * One stacked bar per day (or month), split by category; tallest = 100%. The bars grow once when first shown (the growth
 * is read while drawing, so a frame repaints and nothing recomposes); touch or drag to read a bar, with a light tick for
 * each new bar. The whole chart is one drawing, sized from the width it is given, with a spoken summary.
 */
@Composable
internal fun TrendChart(
    points: List<TrendPoint>,
    unit: TrendUnit,
    ranking: List<MessageCategory>,
    modifier: Modifier = Modifier,
    title: String = "Trend"
) {
    if (points.isEmpty()) return
    val peak = points.maxBy { it.amount }
    val max = peak.amount
    val fmt = DateTimeFormatter.ofPattern(if (unit == TrendUnit.DAY) "d MMM" else "MMM yy", Locale.getDefault())
    val summary = if (max.signum() > 0) "Peak ${DisplayFormatters.rupees(max)} on ${fmt.format(peak.start)}" else "No activity"
    val total = points.fold(BigDecimal.ZERO) { sum, point -> sum + point.amount }
    val bars = remember(points, ranking) {
        points.map { point ->
            val weights = point.byCategory.filter { it.second.signum() > 0 }
            val sum = weights.fold(0f) { acc, entry -> acc + entry.second.toFloat() }
            val segments = if (sum > 0f) weights.map { (it.second.toFloat() / sum) to ChartColors.forCategory(it.first, ranking) }
            else listOf(1f to ChartColors.other)
            TrendBar(ChartMath.barFraction(point.amount, max, minVisible = 0.04f), segments)
        }
    }
    val grow = rememberProgressReveal(1f)
    val scrub = rememberScrubState(points)
    val zeroColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
    val markColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f)
    val unitName = if (unit == TrendUnit.DAY) "day" else "month"
    val chartSpoken = com.zyke.message.presentation.common.privateSpeech(
        ChartSpeech.trend(
            title, points.size, unitName, DisplayFormatters.rupees(total),
            max.takeIf { it.signum() > 0 }?.let { DisplayFormatters.rupees(it) },
            fmt.format(peak.start).takeIf { max.signum() > 0 }
        )
    )

    Column(modifier.fillMaxWidth()) {
        // The readout the finger drives: the date, the amount, and the change from the bar before.
        ScrubReadout(scrub) { at ->
            val picked = points.getOrNull(at)
            val readout = if (picked != null) {
                listOfNotNull(
                    fmt.format(picked.start), DisplayFormatters.rupees(picked.amount),
                    changeLabel(picked.amount, points.getOrNull(at - 1)?.amount)
                ).joinToString(" \u00B7 ")
            } else summary
            Caption(
                readout,
                Modifier.padding(bottom = Spacing.sm).semantics { liveRegion = LiveRegionMode.Polite },
                color = MaterialTheme.colorScheme.secondary
            )
        }
        ChartBox(aspect = 0.4f, minHeight = 88.dp, maxHeight = 140.dp) {
            Canvas(
                Modifier
                    .fillMaxSize()
                    .chartScrub(
                        scrub, bars.size,
                        indexAt = { x, w -> ChartMath.barIndexAt(x, w, bars.size) },
                        speak = { i ->
                            val p = points[i.coerceIn(0, points.lastIndex)]
                            "${fmt.format(p.start)}, ${DisplayFormatters.rupees(p.amount)}"
                        },
                        pointName = unitName
                    )
                    .semantics { contentDescription = chartSpoken }
            ) {
                val count = bars.size
                val gap = (if (count > 20) 2.dp else 4.dp).toPx()
                val barWidth = ((size.width - gap * (count - 1)) / count).coerceAtLeast(1f)
                val corner = 3.dp.toPx()
                val grown = grow.value
                val chosen = scrub.index
                bars.forEachIndexed { i, bar ->
                    val x = i * (barWidth + gap)
                    if (i == chosen) drawRect(markColor.copy(alpha = markColor.alpha * scrub.strength), Offset(x - gap / 2f, 0f), androidx.compose.ui.geometry.Size(barWidth + gap, size.height))
                    if (bar.fraction <= 0f) {
                        drawRect(zeroColor, Offset(x, size.height - 2.dp.toPx()), androidx.compose.ui.geometry.Size(barWidth, 2.dp.toPx()))
                    } else {
                        val height = size.height * bar.fraction * grown
                        var y = size.height - height
                        bar.segments.forEachIndexed { s, (share, color) ->
                            val part = height * share
                            if (s == 0) {
                                drawRoundRect(color, Offset(x, y), androidx.compose.ui.geometry.Size(barWidth, part), CornerRadius(corner))
                                if (part > corner) drawRect(color, Offset(x, y + corner), androidx.compose.ui.geometry.Size(barWidth, part - corner))
                            } else {
                                drawRect(color, Offset(x, y), androidx.compose.ui.geometry.Size(barWidth, part))
                            }
                            y += part
                        }
                    }
                }
            }
            ScrubTooltip(
                scrub,
                anchorX = { i, w -> (i + 0.5f) / bars.size * w },
                anchorY = { i, h -> h - h * bars[i.coerceIn(0, bars.lastIndex)].fraction }
            ) { i ->
                val p = points[i.coerceIn(0, points.lastIndex)]
                ScrubChipText(DisplayFormatters.rupees(p.amount), listOf(fmt.format(p.start)))
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = Spacing.xs), horizontalArrangement = Arrangement.SpaceBetween) {
            Caption(fmt.format(points.first().start))
            Caption(fmt.format(points.last().start), textAlign = TextAlign.End)
        }
    }
}

/** Colour key for the chart: the biggest categories, plus "Other" if there are more. */
@Composable
internal fun ChartLegend(ranking: List<MessageCategory>, modifier: Modifier = Modifier) {
    if (ranking.isEmpty()) return
    val entries = remember(ranking) {
        buildList {
            ranking.take(ChartColors.NAMED).distinctBy { it.name }.forEach { add(LegendEntry(ChartColors.forCategory(it, ranking), it.displayString)) }
            if (ranking.size > ChartColors.NAMED) add(LegendEntry(ChartColors.other, "Other"))
        }
    }
    LegendChips(entries, modifier)
}

/**
 * A line over [amounts] (oldest first) that rises from the baseline when it appears, with its first and last labels beneath.
 * Touch and slide to read each point ([labels] names them, one per amount): the readout above and a tooltip show the
 * date, the amount and the change from the point before.
 */
@Composable
internal fun LineTrend(
    amounts: List<BigDecimal>,
    labels: List<String>,
    firstLabel: String,
    lastLabel: String,
    description: String,
    modifier: Modifier = Modifier
) {
    val max = amounts.maxOf { it }.coerceAtLeast(BigDecimal.ONE)
    val values = amounts.map { it.fractionOf(max) }
    val spokenDescription = com.zyke.message.presentation.common.privateSpeech(description)
    val rise = rememberGrowingState(1f)
    val lineColor = MaterialTheme.colorScheme.primary
    val gridColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)

    val scrub = rememberScrubState(amounts)
    val padPx = with(androidx.compose.ui.platform.LocalDensity.current) { 6.dp.toPx() }
    val ring = MaterialTheme.colorScheme.surface
    val crosshair = scrubLineColor()
    fun label(i: Int) = labels.getOrNull(i).orEmpty()
    fun pointX(i: Int, width: Float, pad: Float) =
        if (amounts.size > 1) pad + (width - 2 * pad) * i / (amounts.size - 1) else width / 2f

    Column(modifier) {
        ScrubReadout(scrub) { at ->
            val shown = if (at >= 0) at else amounts.lastIndex
            val text = listOfNotNull(
                label(shown).takeIf { it.isNotEmpty() }, DisplayFormatters.rupees(amounts[shown]),
                changeLabel(amounts[shown], amounts.getOrNull(shown - 1))
            ).joinToString(" \u00B7 ")
            Caption(text, Modifier.padding(bottom = Spacing.sm).semantics { liveRegion = LiveRegionMode.Polite }, color = MaterialTheme.colorScheme.secondary)
        }
        ChartBox(aspect = 0.36f, minHeight = 96.dp, maxHeight = 150.dp) {
        Canvas(
            Modifier
                .fillMaxSize()
                .chartScrub(
                    scrub, amounts.size,
                    indexAt = { x, w -> ChartMath.nearestIndex(x, padPx, w - padPx, amounts.size) },
                    speak = { i -> "${label(i)}, ${DisplayFormatters.rupees(amounts[i.coerceIn(0, amounts.lastIndex)])}" }
                )
                .semantics { contentDescription = spokenDescription }
        ) {
            val grown = rise.value
            val pad = 6.dp.toPx()
            val usableHeight = size.height - 2 * pad
            val step = if (values.size > 1) (size.width - 2 * pad) / (values.size - 1) else 0f
            val points = values.mapIndexed { i, v ->
                Offset(pad + step * i, size.height - pad - usableHeight * v.coerceIn(0f, 1f) * grown)
            }

            drawLine(gridColor, Offset(0f, size.height - pad), Offset(size.width, size.height - pad), strokeWidth = 1.dp.toPx())

            val line = Path().apply {
                points.forEachIndexed { i, p -> if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) }
            }
            val area = Path().apply {
                addPath(line)
                lineTo(points.last().x, size.height - pad)
                lineTo(points.first().x, size.height - pad)
                close()
            }
            drawPath(area, Brush.verticalGradient(listOf(lineColor.copy(alpha = 0.25f), Color.Transparent)))
            drawPath(line, lineColor, style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            points.forEachIndexed { i, p ->
                drawCircle(lineColor, radius = if (i == points.lastIndex) 5.dp.toPx() else 3.dp.toPx(), center = p)
            }
            val at = scrub.index
            if (at in points.indices) {
                drawScrubLine(points[at].x, 0f, size.height - pad, crosshair, scrub.strength)
                drawScrubDot(points[at], lineColor, ring, scrub.strength, 5.dp)
            }
        }
        ScrubTooltip(
            scrub,
            anchorX = { i, w -> pointX(i, w, padPx) },
            anchorY = { i, h -> h - padPx - (h - 2 * padPx) * values[i.coerceIn(0, values.lastIndex)].coerceIn(0f, 1f) }
        ) { i ->
            val at = i.coerceIn(0, amounts.lastIndex)
            ScrubChipText(DisplayFormatters.rupees(amounts[at]), listOf(label(at)).filter { it.isNotEmpty() })
        }
        }
        Row(Modifier.fillMaxWidth().padding(top = Spacing.xs), horizontalArrangement = Arrangement.SpaceBetween) {
            Caption(firstLabel)
            Caption(lastLabel, textAlign = TextAlign.End)
        }
    }
}
