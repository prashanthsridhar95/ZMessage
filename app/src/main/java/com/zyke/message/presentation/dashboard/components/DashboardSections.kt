package com.zyke.message.presentation.dashboard.components

import com.zyke.message.presentation.common.AdaptiveSheet
import com.zyke.message.presentation.common.FintechCard
import com.zyke.message.presentation.theme.Spacing
import com.zyke.message.presentation.format.FormatCache
import com.zyke.message.domain.dashboard.DateRange
import com.zyke.message.presentation.common.fullWidthClickable
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.animation.AnimatedVisibility
import com.zyke.message.presentation.common.heading
import com.zyke.message.presentation.common.AppButton
import com.zyke.message.presentation.common.ButtonSize
import com.zyke.message.presentation.common.ButtonStyle
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import com.zyke.message.presentation.common.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.zyke.message.domain.dashboard.CategoryLimits
import com.zyke.message.presentation.common.LimitStatus
import com.zyke.message.domain.dashboard.Dashboard
import com.zyke.message.domain.dashboard.DashboardPeriod
import com.zyke.message.domain.dashboard.FlowDirection
import com.zyke.message.domain.model.MessageCategory
import com.zyke.message.presentation.format.DisplayFormatters
import com.zyke.message.presentation.messages.components.Caption
import com.zyke.message.presentation.common.FilterSheet
import com.zyke.message.presentation.common.TileGrid
import com.zyke.message.presentation.common.TileOption
import com.zyke.message.presentation.common.SheetSection
import com.zyke.message.presentation.messages.components.RowTitle
import com.zyke.message.presentation.messages.components.mutedColor
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.util.Locale
import kotlin.math.abs

internal fun BigDecimal.fractionOf(total: BigDecimal): Float =
    if (total.signum() <= 0) 0f else (toDouble() / total.toDouble()).toFloat().coerceIn(0f, 1f)

@Composable
internal fun MoneyText(amount: BigDecimal, style: TextStyle, color: Color) {
    Text(DisplayFormatters.rupees(amount), style = style, color = color, maxLines = 1)
}

internal fun plural(count: Int, one: String, many: String) = if (count == 1) "$count $one" else "$count $many"

/** "3 payments" when looking at money out, "3 credits" when looking at money in. */
internal fun FlowDirection.countLabel(count: Int) =
    if (this == FlowDirection.SPENT) plural(count, "payment", "payments") else plural(count, "credit", "credits")

/** When true, [SectionCard] is a row that opens a bottom sheet instead of unfolding in place. */
internal val LocalSectionsAsSheets = androidx.compose.runtime.compositionLocalOf { false }

/** When true, [SectionCard] is a card with its content always showing, for a page that is already about that one thing. */
internal val LocalSectionsInline = androidx.compose.runtime.compositionLocalOf { false }

/**
 * A titled section on the plain page: a title, a short [summary] and a chevron on one line. It unfolds in place,
 * or, where [LocalSectionsAsSheets] is set, opens its detail in a bottom sheet.
 */
@Composable
internal fun SectionCard(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    summary: String? = null,
    startOpen: Boolean = false,
    /** What the open/closed choice is remembered under; keep it fixed when the title changes with the data. */
    stateKey: String = title,
    content: @Composable ColumnScope.() -> Unit
) {
    if (LocalSectionsInline.current) {
        FintechCard(modifier) {
            Text(title, Modifier.heading(), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
            if (subtitle != null) Caption(subtitle, Modifier.padding(top = 2.dp), maxLines = 3)
            Column(Modifier.fillMaxWidth().padding(top = 10.dp)) { content() }
        }
        return
    }
    val asSheet = LocalSectionsAsSheets.current && !startOpen
    var open by rememberSaveable(stateKey) { mutableStateOf(startOpen) }
    if (asSheet) {
        // A tile on the page; its detail is in a sheet.
        FintechCard(modifier, onClick = { open = true }) {
            val tileSpoken = com.zyke.message.presentation.common.privateSpeech("$title, ${summary.orEmpty()}. Opens details")
            Row(Modifier.semantics { contentDescription = tileSpoken }, verticalAlignment = Alignment.CenterVertically) {
                Text(title, Modifier.weight(1f).heading(), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                if (summary != null) {
                    Caption(summary)
                    Spacer(Modifier.width(8.dp))
                }
                Text("\u203A", color = mutedColor())
            }
        }
        if (open) {
            AdaptiveSheet(title, { open = false }, subtitle = subtitle) {
                Column(Modifier.fillMaxWidth()) {
                    content()
                }
            }
        }
        return
    }
    Column(modifier.fillMaxWidth()) {
        HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
        Row(
            Modifier
                .fillMaxWidth()
                .semantics { if (!asSheet) stateDescription = if (open) "Expanded" else "Collapsed" }
                .fullWidthClickable(role = Role.Button, onClickLabel = if (asSheet) "Open $title" else if (open) "Fold $title" else "Open $title") {
                    open = !open
                }
                .padding(vertical = 18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                title,
                Modifier.weight(1f).heading(),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary
            )
            if (summary != null) {
                Caption(summary)
                Spacer(Modifier.width(8.dp))
            }
            Text(if (asSheet) "\u203A" else if (open) "\u2303" else "\u2304", color = mutedColor())
        }
        if (asSheet) {
            if (open) {
                AdaptiveSheet(title, { open = false }, subtitle = subtitle) {
                    Column(Modifier.fillMaxWidth()) {
                        content()
                    }
                }
            }
        } else {
            AnimatedVisibility(open) {
                Column(Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
                    if (subtitle != null) Caption(subtitle, Modifier.padding(bottom = 10.dp), maxLines = 3)
                    content()
                }
            }
        }
    }
}

@Composable
internal fun DashboardFilterSheet(
    period: DashboardPeriod,
    customRange: DateRange?,
    category: MessageCategory?,
    source: com.zyke.message.domain.dashboard.SourceFilter,
    sourceOptions: List<com.zyke.message.domain.dashboard.SourceOption>,
    sourceLabel: (com.zyke.message.domain.dashboard.SourceFilter) -> String,
    dashboard: Dashboard,
    canReset: Boolean,
    onPeriod: (DashboardPeriod) -> Unit,
    onCustomRange: (java.time.LocalDate, java.time.LocalDate) -> Unit,
    onCategory: (MessageCategory?) -> Unit,
    onSource: (com.zyke.message.domain.dashboard.SourceFilter) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit
) {
    FilterSheet(
        title = "Filter dashboard",
        doneLabel = "Show ${dashboard.direction.countLabel(dashboard.count)}",
        canReset = canReset,
        onReset = onReset,
        onDismiss = onDismiss
    ) {
        var pickingRange by rememberSaveable { mutableStateOf(false) }
        SheetSection("Period")
        TileGrid(
            DashboardPeriod.entries.map { option ->
                if (option == DashboardPeriod.CUSTOM) {
                    val chosen = customRange?.takeIf { period == DashboardPeriod.CUSTOM }
                    TileOption(
                        option.label, option == period, { pickingRange = true },
                        chosen?.let { rangeLabel(it) } ?: "Pick the days"
                    )
                } else {
                    TileOption(option.label, option == period, { onPeriod(option) })
                }
            }
        )
        if (pickingRange) {
            CustomRangeDialog(
                initial = customRange,
                onPick = { start, end -> onCustomRange(start, end); pickingRange = false },
                onDismiss = { pickingRange = false }
            )
        }

        // Where the money moved through: UPI, one bank account or one card.
        if (sourceOptions.isNotEmpty()) {
            SheetSection("Paid through")
            TileGrid(
                buildList {
                    add(TileOption("Everything", !source.isActive, { onSource(com.zyke.message.domain.dashboard.SourceFilter()) }))
                    sourceOptions.forEach { option ->
                        add(
                            TileOption(
                                sourceLabel(option.filter), option.filter == source, { onSource(option.filter) },
                                DisplayFormatters.count(option.count, "payment", "payments")
                            )
                        )
                    }
                }
            )
        }

        SheetSection("Category")
        TileGrid(
            buildList {
                add(TileOption("All categories", category == null, { onCategory(null) }))
                dashboard.categories.forEach {
                    add(
                        TileOption(
                            it.category.displayString, it.category == category, { onCategory(it.category) },
                            DisplayFormatters.rupees(it.total)
                        )
                    )
                }
            }
        )
    }
}

/**
 * How the spending limits are going, in green and red. Limits are set in Settings, so this only shows them and
 * points the way there.
 */
@Composable
internal fun LimitsCard(limits: List<CategoryLimits>, onManage: () -> Unit, modifier: Modifier = Modifier, unassigned: java.math.BigDecimal? = null) {
    InsightCard(title = "Budgets", modifier = modifier) {
        if (limits.isEmpty()) {
            Caption("No budgets set")
        } else {
            if (unassigned != null) {
                Caption(
                    if (unassigned.signum() < 0) "${DisplayFormatters.rupees(unassigned.abs())} over-assigned against what your plan leaves to spend"
                    else "${DisplayFormatters.rupees(unassigned)} not yet assigned",
                    Modifier.padding(bottom = Spacing.sm)
                )
            }
            limits.take(MAX_LIMITS_SHOWN).forEachIndexed { index, entry ->
                if (index > 0) HorizontalDivider(Modifier.padding(vertical = Spacing.sm))
                RowTitle(entry.category.displayString)
                entry.daily?.let { LimitStatus(it, Modifier.padding(top = 4.dp)) }
                entry.monthly?.let { LimitStatus(it, Modifier.padding(top = 8.dp)) }
                carryNote(entry)?.let { Caption(it, Modifier.padding(top = 4.dp), maxLines = 2) }
            }
            if (limits.size > MAX_LIMITS_SHOWN) {
                Caption("${limits.size - MAX_LIMITS_SHOWN} more in Settings", Modifier.padding(top = Spacing.sm))
            }
        }
        AppButton(
            text = if (limits.isEmpty()) "Set budgets in Settings" else "Manage budgets in Settings",
            onClick = onManage,
            style = ButtonStyle.TONAL,
            size = ButtonSize.COMPACT,
            modifier = Modifier.padding(top = Spacing.md)
        )
    }
}

private const val MAX_LIMITS_SHOWN = 4

/** "Includes ₹600 carried over" / "₹200 moved in", or null when the budget is the plain amount. */
internal fun carryNote(entry: CategoryLimits): String? {
    val parts = buildList {
        if (entry.carriedIn.signum() > 0) add("includes ${DisplayFormatters.rupees(entry.carriedIn)} carried over")
        if (entry.moved.signum() != 0) add("${DisplayFormatters.rupees(entry.moved.abs())} moved ${if (entry.moved.signum() > 0) "in" else "out"}")
    }
    return parts.takeIf { it.isNotEmpty() }?.joinToString(" \u00B7 ")?.replaceFirstChar { it.uppercase() }
}

private val RangeFormat = FormatCache.pattern("d MMM", Locale.getDefault())

/** "28 Sep – 5 Oct", or just the month's name when the days are a whole calendar month. */
internal fun rangeLabel(range: DateRange): String = "${RangeFormat.format(range.start)} – ${RangeFormat.format(range.endInclusive)}"

/** What to call a period on screen: the month's name for a calendar month so far, else the days it covers. */
internal fun periodName(range: DateRange): String {
    val calendarMonth = range.start.dayOfMonth == 1 && java.time.YearMonth.from(range.start) == java.time.YearMonth.from(range.endInclusive)
    return if (calendarMonth) FormatCache.pattern("MMMM", Locale.getDefault()).format(range.start) else rangeLabel(range)
}

/** Pick any two days from a calendar. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
internal fun CustomRangeDialog(initial: DateRange?, onPick: (java.time.LocalDate, java.time.LocalDate) -> Unit, onDismiss: () -> Unit) {
    fun millis(date: java.time.LocalDate?) = date?.atStartOfDay(java.time.ZoneOffset.UTC)?.toInstant()?.toEpochMilli()
    fun day(millis: Long) = java.time.Instant.ofEpochMilli(millis).atZone(java.time.ZoneOffset.UTC).toLocalDate()
    val state = androidx.compose.material3.rememberDateRangePickerState(
        initialSelectedStartDateMillis = millis(initial?.start),
        initialSelectedEndDateMillis = millis(initial?.endInclusive)
    )
    val start = state.selectedStartDateMillis
    val end = state.selectedEndDateMillis
    androidx.compose.material3.DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            AppButton(
                "Use these days",
                { if (start != null && end != null) onPick(day(start), day(end)) },
                style = ButtonStyle.TEXT, size = ButtonSize.COMPACT, enabled = start != null && end != null
            )
        },
        dismissButton = { AppButton("Cancel", onDismiss, style = ButtonStyle.TEXT, size = ButtonSize.COMPACT) }
    ) {
        androidx.compose.material3.DateRangePicker(state, Modifier.height(480.dp))
    }
}
