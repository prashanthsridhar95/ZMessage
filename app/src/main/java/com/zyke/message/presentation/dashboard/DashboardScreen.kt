package com.zyke.message.presentation.dashboard

import android.Manifest
import android.content.pm.PackageManager
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zyke.message.R
import com.zyke.message.domain.dashboard.Dashboard
import com.zyke.message.domain.dashboard.FlowDirection
import com.zyke.message.domain.tour.TourTab
import com.zyke.message.presentation.common.AdaptiveSheet
import com.zyke.message.presentation.common.ErrorState
import com.zyke.message.presentation.common.LocalBarClearance
import com.zyke.message.presentation.common.PermissionGate
import com.zyke.message.presentation.common.Text
import com.zyke.message.presentation.common.heading
import com.zyke.message.presentation.dashboard.DashboardContract.Effect
import com.zyke.message.presentation.dashboard.DashboardContract.Intent
import com.zyke.message.presentation.dashboard.DashboardContract.State
import com.zyke.message.presentation.dashboard.components.CardBillSheet
import com.zyke.message.presentation.dashboard.components.CardCycleSheet
import com.zyke.message.presentation.dashboard.components.DashboardFilterSheet
import com.zyke.message.presentation.dashboard.components.InsightsSkeleton
import com.zyke.message.presentation.dashboard.components.LocalSectionsAsSheets
import com.zyke.message.presentation.dashboard.components.ReportCardSheet
import com.zyke.message.presentation.dashboard.components.VendorRow
import com.zyke.message.presentation.dashboard.components.countLabel
import com.zyke.message.presentation.format.DisplayFormatters
import com.zyke.message.presentation.messages.components.Caption
import com.zyke.message.presentation.messages.components.mutedColor
import com.zyke.message.presentation.motion.CrossfadeContent
import com.zyke.message.presentation.motion.CrossfadeKeyed
import com.zyke.message.presentation.motion.EnterGate
import com.zyke.message.presentation.motion.enterOnce
import com.zyke.message.presentation.motion.itemMotion
import com.zyke.message.presentation.motion.rememberEnterGate
import com.zyke.message.presentation.theme.Spacing
import com.zyke.message.presentation.theme.TypeRole
import com.zyke.message.presentation.tour.TourScroll
import java.time.LocalDate
import java.time.ZoneId

private enum class Stage { PERMISSION, ERROR, LOADING, CONTENT }

internal const val COLLAPSED_VENDORS = 5

@Composable
fun DashboardRoute(viewModel: DashboardViewModel, onRequestPermission: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val state by viewModel.state.collectAsStateWithLifecycle()

    val openLink = com.zyke.message.presentation.common.LocalOpenLink.current
    LaunchedEffect(viewModel) {
        // Demo mode reads no messages, so it needs no permission and never asks for it.
        val granted = com.zyke.message.domain.demo.AppDemo.active || ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS) ==
            PackageManager.PERMISSION_GRANTED
        viewModel.onIntent(Intent.ScreenStarted(granted))
    }

    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is Effect.OpenLink -> openLink(effect.url)
            }
        }
    }

    DashboardScreen(state, viewModel::onIntent, onRequestPermission, modifier)
}

@Composable
fun DashboardScreen(
    state: State,
    onIntent: (Intent) -> Unit,
    onRequestPermission: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    // Above the loading state, so the entrance of the first cards plays once and not again when the data refreshes.
    val gate = rememberEnterGate()
    Column(modifier.fillMaxSize()) {
        val dashboard = state.dashboard
        val stage = when {
            state.permissionMissing -> Stage.PERMISSION
            state.hasError -> Stage.ERROR
            state.isLoading || dashboard == null -> Stage.LOADING
            else -> Stage.CONTENT
        }
        // The skeleton fades into the real content instead of being swapped for it.
        CrossfadeContent(stage, Modifier.weight(1f), label = "dashboard-stage") { shown ->
            when {
                shown == Stage.PERMISSION -> PermissionGate(onGrant = onRequestPermission)
                shown == Stage.ERROR -> ErrorState(
                    title = stringResource(R.string.messages_error),
                    hint = stringResource(R.string.error_hint),
                    onRetry = { onIntent(Intent.Retry) }
                )
                shown == Stage.CONTENT && dashboard != null -> DashboardContent(state, dashboard, onIntent, gate)
                else -> InsightsSkeleton()
            }
        }
    }

    val dashboardForSheet = state.dashboard
    if (state.showFilterSheet && dashboardForSheet != null) {
        DashboardFilterSheet(
            period = state.period,
            customRange = state.customRange,
            category = state.category,
            source = state.source,
            sourceOptions = state.sourceOptions,
            sourceLabel = { sourceLabel(it, state.cards) },
            dashboard = dashboardForSheet,
            canReset = state.activeFilterCount > 0,
            onPeriod = { onIntent(Intent.SelectPeriod(it)) },
            onCustomRange = { start, end -> onIntent(Intent.SelectCustomRange(start, end)) },
            onCategory = { onIntent(Intent.SetCategory(it)) },
            onSource = { onIntent(Intent.SelectSource(it)) },
            onReset = { onIntent(Intent.ResetFilters) },
            onDismiss = { onIntent(Intent.CloseFilters) }
        )
    }

    val categoryForSheet = state.openCategory
    val detailForSheet = state.categoryDetail
    if (categoryForSheet != null && detailForSheet != null) {
        CategorySheet(
            category = categoryForSheet,
            detail = detailForSheet,
            direction = state.direction,
            expandedVendor = state.expandedVendor,
            onVendor = { onIntent(Intent.ToggleVendor(it)) },
            onDismiss = { onIntent(Intent.CloseCategory) }
        )
    }

    val reportCardForSheet = state.reportCard
    if (state.showReportCard && reportCardForSheet != null) {
        ReportCardSheet(reportCardForSheet, onDismiss = { onIntent(Intent.CloseReportCard) })
    }

    state.cardCycles.firstOrNull { it.card.id == state.expandedCardCycle }?.let { entry ->
        CardCycleSheet(entry = entry, onDismiss = { onIntent(Intent.ToggleCardCycle(entry.card.id)) })
    }

    state.cardBills.firstOrNull { it.key == state.expandedCard }?.let { bills ->
        CardBillSheet(
            bills = bills,
            today = LocalDate.ofInstant(state.now, ZoneId.systemDefault()),
            onPay = { onIntent(Intent.OpenLink(it)) },
            onDismiss = { onIntent(Intent.ToggleCard(bills.key)) }
        )
    }
}

@Composable
private fun DashboardContent(state: State, dashboard: Dashboard, onIntent: (Intent) -> Unit, gate: EnterGate, modifier: Modifier = Modifier) {
    val listState = rememberLazyListState()
    Column(modifier.fillMaxSize()) {
        Box(Modifier.weight(1f)) {
            androidx.compose.runtime.CompositionLocalProvider(
                LocalSectionsAsSheets provides true,
                com.zyke.message.presentation.common.LocalContentInset provides Spacing.lg
            ) {
                DashboardList(state, dashboard, onIntent, listState, gate)
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DashboardList(state: State, dashboard: Dashboard, onIntent: (Intent) -> Unit, listState: LazyListState, gate: EnterGate) {
    val today = LocalDate.ofInstant(state.now, ZoneId.systemDefault())
    var showYear by remember { mutableStateOf(false) }
    val reviewYear = remember(state.messages, today) {
        com.zyke.message.presentation.review.yearToReview(state.messages, today, ZoneId.systemDefault())
    }

    val aiMonthVisible = com.zyke.message.presentation.ai.rememberAiVisible(com.zyke.message.domain.ai.AiFeature.MONTH)
    val aiWhyVisible = com.zyke.message.presentation.ai.rememberAiVisible(com.zyke.message.domain.ai.AiFeature.WHY_UP)
    TourScroll(TourTab.INSIGHTS, listState)
    LazyColumn(
        Modifier.fillMaxSize(),
        state = listState,
        contentPadding = PaddingValues(
            start = Spacing.lg, end = Spacing.lg, top = Spacing.lg, bottom = Spacing.lg + LocalBarClearance.current
        ),
        verticalArrangement = Arrangement.spacedBy(Spacing.md)
    ) {
        val order = CardOrder()
        activeFilterItem(state, dashboard, onIntent)
        heroItem(state, dashboard, onIntent, gate, order)
        summaryItems(state, dashboard, onIntent, gate, order, reviewYear, { showYear = true }, aiMonthVisible, aiWhyVisible)
        planAheadItems(state, gate, order)
        spendingItems(state, dashboard, onIntent, gate, order)
        planningItems(state, gate, order)
    }
    if (showYear && reviewYear != null) {
        com.zyke.message.presentation.review.YearPage(state.messages, reviewYear, onBack = { showYear = false })
    }
}


/**
 * Fades the sections under the Spent / Received switch from the old figures to the new ones. The content is told which
 * figures it is showing, so while it fades out it still shows the side it was drawn for.
 */
@Composable
internal fun FadeBetweenDirections(dashboard: Dashboard, modifier: Modifier = Modifier, content: @Composable (Dashboard) -> Unit) {
    CrossfadeKeyed(dashboard, contentKey = { it.direction }, modifier = modifier, label = "direction-figures", content = content)
}

/** A card's entrance (the first eight, once) and its coming and going in the list, in one modifier. */
@Composable
internal fun LazyItemScope.cardMotion(gate: EnterGate, index: Int): Modifier = itemMotion().enterOnce(gate, index)

/** What went into one category: its total, then who the money went to (or came from), each opening to its payments. */
@Composable
private fun CategorySheet(
    category: com.zyke.message.domain.model.MessageCategory,
    detail: Dashboard,
    direction: FlowDirection,
    expandedVendor: String?,
    onVendor: (String) -> Unit,
    onDismiss: () -> Unit
) {
    AdaptiveSheet(category.displayString, onDismiss) {
        Column(
            Modifier.fillMaxWidth()
        ) {
            com.zyke.message.presentation.common.FitText(
                DisplayFormatters.rupees(detail.total),
                style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Caption(direction.countLabel(detail.count))
            Spacer(Modifier.height(Spacing.md))
            detail.vendors.forEachIndexed { index, vendor ->
                if (index > 0) HorizontalDivider()
                VendorRow(
                    vendor = vendor,
                    total = detail.total,
                    expanded = expandedVendor == vendor.key,
                    direction = direction,
                    onClick = { onVendor(vendor.key) }
                )
            }
        }
    }
}

/** A small heading over a group of tiles. */
@Composable
internal fun GroupLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text.uppercase(),
        modifier.padding(start = Spacing.xs).heading(),
        style = TypeRole.section,
        color = mutedColor()
    )
}

/** "UPI", or an account or card by the name the person gave it, else by its last four digits. */
internal fun sourceLabel(source: com.zyke.message.domain.dashboard.SourceFilter, cards: List<com.zyke.message.domain.model.UserCard>): String = when (source.kind) {
    com.zyke.message.domain.dashboard.SourceKind.ALL -> "Everything"
    com.zyke.message.domain.dashboard.SourceKind.UPI -> "UPI"
    com.zyke.message.domain.dashboard.SourceKind.ACCOUNT -> {
        val named = cards.firstOrNull { it.last4 == source.last4 && it.type == com.zyke.message.domain.model.CardType.ACCOUNT }?.name?.takeIf { it.isNotBlank() }
        named ?: "Account •• ${source.last4}"
    }
    com.zyke.message.domain.dashboard.SourceKind.CARD -> {
        val named = cards.firstOrNull { it.last4 == source.last4 && it.type != com.zyke.message.domain.model.CardType.ACCOUNT }?.name?.takeIf { it.isNotBlank() }
        named ?: "Card •• ${source.last4}"
    }
}
