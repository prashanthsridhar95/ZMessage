package com.zyke.message.presentation.dashboard

import com.zyke.message.domain.tour.TourAnchor
import com.zyke.message.presentation.tour.tourAnchor
import com.zyke.message.presentation.dashboard.components.DirectionSwitch
import com.zyke.message.presentation.dashboard.components.DirectionHeader
import com.zyke.message.presentation.dashboard.components.scopeCaption
import com.zyke.message.presentation.dashboard.components.periodName
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import com.zyke.message.presentation.common.heading
import com.zyke.message.presentation.common.FintechCard
import com.zyke.message.presentation.dashboard.components.rangeLabel
import androidx.compose.runtime.setValue
import com.zyke.message.presentation.format.DisplayFormatters
import com.zyke.message.presentation.common.LinkButton
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import com.zyke.message.presentation.motion.EnterGate
import com.zyke.message.presentation.motion.itemMotion
import com.zyke.message.presentation.motion.rememberIsEntering
import com.zyke.message.presentation.theme.Spacing
import com.zyke.message.presentation.theme.Tonal
import com.zyke.message.presentation.common.CardHeader
import com.zyke.message.presentation.common.EmptyState
import com.zyke.message.domain.chart.ChartMath
import com.zyke.message.domain.chart.ChartSpeech
import com.zyke.message.presentation.dashboard.components.Chevron
import com.zyke.message.presentation.dashboard.components.InsightCard
import androidx.compose.runtime.remember
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.zyke.message.R
import com.zyke.message.presentation.common.LocalOpenSettings
import com.zyke.message.presentation.dashboard.DashboardContract.Intent
import com.zyke.message.presentation.dashboard.DashboardContract.State
import com.zyke.message.domain.dashboard.DashboardPeriod
import com.zyke.message.domain.dashboard.FlowDirection
import com.zyke.message.presentation.dashboard.components.LimitsCard
import com.zyke.message.presentation.dashboard.components.ForecastCard
import com.zyke.message.presentation.dashboard.components.PlanCard
import com.zyke.message.presentation.dashboard.components.CategoryRow
import com.zyke.message.presentation.dashboard.components.ChartColors
import com.zyke.message.presentation.dashboard.components.ChartLegend
import com.zyke.message.presentation.messages.components.ActiveFilterBar
import com.zyke.message.presentation.dashboard.components.IncomeExpenseCard
import com.zyke.message.presentation.dashboard.components.ReportCardSummary
import com.zyke.message.presentation.dashboard.components.TrendChart
import com.zyke.message.domain.dashboard.Dashboard
import com.zyke.message.presentation.dashboard.components.VendorRow
import com.zyke.message.presentation.messages.components.Caption
import java.math.BigDecimal
import androidx.compose.foundation.lazy.LazyListScope

/** The position of each card, so the first eight enter one after another (once) and the rest simply appear. */
internal class CardOrder {
    private var next = 0
    fun take(): Int = next++
}

/** The chips of the filters in force, when there are any. */
internal fun LazyListScope.activeFilterItem(state: State, dashboard: Dashboard, onIntent: (Intent) -> Unit) {
    if (state.activeFilterCount > 0) {
        item(key = "active-filters") {
            Box(itemMotion()) {
                ActiveFilterBar(
                    summary = listOfNotNull(
                        (if (state.period == DashboardPeriod.CUSTOM) state.customRange?.let(::rangeLabel) else state.period.label).takeIf { state.period != DashboardPeriod.THIS_MONTH },
                        state.category?.displayString,
                        state.source.takeIf { it.isActive }?.let { sourceLabel(it, state.cards) }
                    ).joinToString(" · "),
                    resultCount = dashboard.count,
                    onChange = { onIntent(Intent.OpenFilters) },
                    onClear = { onIntent(Intent.ResetFilters) },
                    horizontalInset = 0.dp
                )
            }
        }
    }
}

/** The page's one hero: this period's money out and in, or the empty state when there is nothing to show. */
internal fun LazyListScope.heroItem(state: State, dashboard: Dashboard, onIntent: (Intent) -> Unit, gate: EnterGate, order: CardOrder) {
    val received = state.direction == FlowDirection.RECEIVED
    if (dashboard.isEmpty) {
        val at = order.take()
        item(key = "empty") {
            Column(cardMotion(gate, at), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                EmptyState(
                    title = stringResource(if (received) R.string.dashboard_empty_received else R.string.dashboard_empty),
                    body = stringResource(R.string.dashboard_empty_hint)
                )
                DirectionSwitch(state.direction, { onIntent(Intent.SelectDirection(it)) })
            }
        }
    } else {
        // The one hero of the page: this period's money out and in.
        val at = order.take()
        item(key = "hero") {
            val entering = gate.rememberIsEntering(at)
            FintechCard(Modifier.tourAnchor(TourAnchor.INSIGHTS_MONTH).then(cardMotion(gate, at)), level = Tonal.Hero) {
                IncomeExpenseCard(
                    dashboard, state.expenseTrend, state.incomeTrend, state.period,
                    onShift = { onIntent(Intent.ShiftCycle(it)) },
                    canGoForward = state.cycleOffset < 0 || state.period != DashboardPeriod.THIS_MONTH,
                    countFromZero = entering
                )
            }
        }
    }
}

/** The year in review, the report card and the monthly summary (with its two AI sentences). */
internal fun LazyListScope.summaryItems(
    state: State, dashboard: Dashboard, onIntent: (Intent) -> Unit, gate: EnterGate, order: CardOrder,
    reviewYear: Int?, onOpenYear: () -> Unit, aiMonthVisible: Boolean, aiWhyVisible: Boolean
) {
    yearAndReportItems(state, dashboard, onIntent, gate, order, reviewYear, onOpenYear)
    monthlySummaryItems(state, onIntent, gate, order, aiMonthVisible, aiWhyVisible)
}

internal fun LazyListScope.yearAndReportItems(
    state: State, dashboard: Dashboard, onIntent: (Intent) -> Unit, gate: EnterGate, order: CardOrder,
    reviewYear: Int?, onOpenYear: () -> Unit
) {
    if (reviewYear != null) {
        val at = order.take()
        item(key = "year-in-review") {
            com.zyke.message.presentation.review.YearEntryCard(reviewYear, onOpen = onOpenYear, modifier = cardMotion(gate, at))
        }
    }

    val reportCard = state.reportCard
    if (!dashboard.isEmpty && reportCard != null && !reportCard.isEmpty) {
        val at = order.take()
        item(key = "report-card") {
            ReportCardSummary(reportCard, onOpen = { onIntent(Intent.OpenReportCard) }, modifier = Modifier.tourAnchor(TourAnchor.INSIGHTS_REPORT_CARD).then(cardMotion(gate, at)))
        }
    }
}

internal fun LazyListScope.monthlySummaryItems(state: State, onIntent: (Intent) -> Unit, gate: EnterGate, order: CardOrder, aiMonthVisible: Boolean, aiWhyVisible: Boolean) {
    state.monthlySummary?.takeIf { it.income.signum() > 0 || it.spent.signum() > 0 || it.changes.isNotEmpty() }?.let { summary ->
        val at = order.take()
        item(key = "monthly-summary") {
            val entering = gate.rememberIsEntering(at)
            Box(cardMotion(gate, at)) {
                com.zyke.message.presentation.dashboard.components.MonthlySummaryCard(summary, countFromZero = entering) { onIntent(Intent.OpenCategory(it)) }
            }
        }
    }

    state.monthlySummary?.takeIf { aiMonthVisible && (it.spent.signum() > 0) }?.let { summary ->
        item(key = "month-sentence") {
            com.zyke.message.presentation.ai.MonthSentenceCard(summary, state.messages)
        }
    }

    state.monthlySummary?.takeIf { aiWhyVisible && it.spentDelta.signum() > 0 && it.previousSpent.signum() > 0 }?.let { summary ->
        item(key = "why-up") {
            com.zyke.message.presentation.ai.WhyUpCard(summary, state.messages)
        }
    }
}

internal fun LazyListScope.planAheadItems(state: State, gate: EnterGate, order: CardOrder) {
    // Right under the headline numbers: where this is all heading is the first thing worth knowing.
    // The salary strip belongs to the forecast: inside its card when there is one, on its own when there is not.
    if (state.forecast != null || state.salaryRunway != null) {
        val at = order.take()
        item(key = "forecast") {
            Box(Modifier.tourAnchor(TourAnchor.INSIGHTS_FORECAST).then(cardMotion(gate, at))) {
                val forecast = state.forecast
                if (forecast != null) ForecastCard(forecast, runway = state.salaryRunway, summary = state.monthlySummary.takeIf { !state.source.isActive }, insights = state.planInsights)
                else state.salaryRunway?.let { com.zyke.message.presentation.dashboard.components.SalaryStripCard(it) }
            }
        }
    }
    run {
        val at = order.take()
        item(key = "subscriptions-entry") {
            val open = com.zyke.message.presentation.common.LocalOpenSubscriptions.current
            FintechCard(Modifier.tourAnchor(TourAnchor.INSIGHTS_SUBSCRIPTIONS).then(cardMotion(gate, at)), onClick = open) {
                CardHeader("Subscriptions", trailing = { Chevron() })
                Caption("What repeats, what it costs a year, and how to stop it", maxLines = 2)
            }
        }
    }

    item(key = "places-entry") { WhereYouSpendEntry() }
}

@OptIn(ExperimentalFoundationApi::class)
internal fun LazyListScope.spendingItems(state: State, dashboard: Dashboard, onIntent: (Intent) -> Unit, gate: EnterGate, order: CardOrder) {
    if (dashboard.isEmpty) return
    // The switch and what it covers stay at the top while the sections it drives scroll under it.
    stickyHeader(key = "label-spending") {
        DirectionHeader(
            direction = state.direction,
            caption = scopeCaption(
                dashboard.direction, periodName(dashboard.range),
                listOfNotNull(state.category?.displayString, state.source.takeIf { it.isActive }?.let { sourceLabel(it, state.cards) })
            ),
            onSelect = { onIntent(Intent.SelectDirection(it)) }
        )
    }

    categoriesItem(dashboard, gate, order, onIntent)
    vendorsItem(state, dashboard, gate, order, onIntent)
    trendItem(dashboard, gate, order)
}

private fun LazyListScope.categoriesItem(dashboard: Dashboard, gate: EnterGate, order: CardOrder, onIntent: (Intent) -> Unit) {
    // The figures fade from the old side to the new one, and each section reads the figures it is fading to.
    val categoriesAt = order.take()
    item(key = "categories") {
        Box(Modifier.tourAnchor(TourAnchor.INSIGHTS_CATEGORIES).then(cardMotion(gate, categoriesAt))) {
            FadeBetweenDirections(dashboard) { shown ->
                val shownTotal = shown.categories.fold(BigDecimal.ZERO) { sum, c -> sum + c.total }
                // Whole percentages that add up to 100, and the spoken version of the same list.
                val percents = remember(shown) { ChartMath.percentages(shown.categories.map { it.total }) }
                val spoken = remember(shown, percents) {
                    val side = if (shown.direction == FlowDirection.RECEIVED) "Income" else "Spending"
                    ChartSpeech.shares(
                        "$side by category",
                        shown.categories.mapIndexed { i, c -> ChartSpeech.Slice(c.category.displayString, DisplayFormatters.rupees(c.total), percents.getOrElse(i) { 0 }) }
                    )
                }
                InsightCard(
                    stringResource(R.string.dashboard_by_category),
                    summary = shown.categories.firstOrNull()?.let { "${it.category.displayString} ${DisplayFormatters.rupees(it.total)}" },
                    spoken = spoken
                ) {
                    shown.categories.forEachIndexed { index, item ->
                        if (index > 0) HorizontalDivider()
                        CategoryRow(
                            item = item,
                            total = shownTotal,
                            color = ChartColors.forRank(index),
                            selected = false,
                            // Limits are set in Settings; here they are only shown.
                            canSetBudget = false,
                            direction = shown.direction,
                            onClick = { onIntent(Intent.OpenCategory(item.category)) },
                            onEditBudget = { onIntent(Intent.EditBudget(item.category)) },
                            percent = percents.getOrNull(index)
                        )
                    }
                }
            }
        }
    }
}

private fun LazyListScope.vendorsItem(state: State, dashboard: Dashboard, gate: EnterGate, order: CardOrder, onIntent: (Intent) -> Unit) {
    val vendorsAt = order.take()
    item(key = "vendors") {
        FadeBetweenDirections(dashboard, cardMotion(gate, vendorsAt)) { shown ->
            val shownReceived = shown.direction == FlowDirection.RECEIVED
            val vendors = if (state.showAllVendors) shown.vendors else shown.vendors.take(COLLAPSED_VENDORS)
            InsightCard(
                stringResource(if (shownReceived) R.string.dashboard_by_vendor_received else R.string.dashboard_by_vendor),
                summary = shown.vendors.firstOrNull()?.let { it.merchant.name },
                // Both titles are the same section: it must not fold shut when the switch moves.
                stateKey = "vendors"
            ) {
                vendors.forEachIndexed { index, vendor ->
                    if (index > 0) HorizontalDivider()
                    VendorRow(
                        vendor = vendor,
                        total = shown.total,
                        expanded = state.expandedVendor == vendor.key,
                        direction = shown.direction,
                        onClick = { onIntent(Intent.ToggleVendor(vendor.key)) }
                    )
                }
                if (shown.vendors.size > COLLAPSED_VENDORS) {
                    LinkButton(
                        text = if (state.showAllVendors) stringResource(R.string.show_fewer)
                        else stringResource(R.string.show_all_vendors, shown.vendors.size),
                        onClick = { onIntent(Intent.ToggleShowAllVendors) }
                    )
                }
            }
        }
    }
}

private fun LazyListScope.trendItem(dashboard: Dashboard, gate: EnterGate, order: CardOrder) {
    val trendAt = order.take()
    item(key = "trend") {
        FadeBetweenDirections(dashboard, cardMotion(gate, trendAt)) { shown ->
            val shownRanking = shown.categories.map { it.category }
            val trendTitle = stringResource(if (shown.direction == FlowDirection.RECEIVED) R.string.dashboard_trend_received else R.string.dashboard_trend)
            InsightCard(trendTitle, stateKey = "trend") {
                TrendChart(shown.trend, shown.trendUnit, shownRanking, title = trendTitle)
                ChartLegend(shownRanking, Modifier.padding(top = Spacing.sm))
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
internal fun LazyListScope.planningItems(state: State, gate: EnterGate, order: CardOrder) {
    // Planning is about spending whichever side is chosen above, and says so; this header also takes over from the switch.
    stickyHeader(key = "label-planning") {
        Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background).padding(top = Spacing.sm, bottom = Spacing.xs)) {
            GroupLabel("Planning")
            Caption("Always about spending, whichever side is chosen above", Modifier.padding(start = Spacing.xs), maxLines = 2)
        }
    }

    val planAt = order.take()
    item(key = "plan") {
        PlanCard(state.plan, state.planInsights, onEdit = LocalOpenSettings.current, modifier = cardMotion(gate, planAt))
    }

    val limitsAt = order.take()
    item(key = "limits") {
        val spendable = state.planInsights?.spendable
        val budgeted = state.budgets.values.fold(java.math.BigDecimal.ZERO, java.math.BigDecimal::add)
        LimitsCard(state.limits, onManage = LocalOpenSettings.current, modifier = cardMotion(gate, limitsAt), unassigned = spendable?.takeIf { state.budgets.isNotEmpty() }?.subtract(budgeted))
    }
}
