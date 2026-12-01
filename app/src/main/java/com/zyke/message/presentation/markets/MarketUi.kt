package com.zyke.message.presentation.markets

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.zyke.message.domain.markets.MarketGrouping
import com.zyke.message.domain.markets.MarketKind
import com.zyke.message.domain.markets.MarketRow
import com.zyke.message.presentation.common.AppButton
import com.zyke.message.presentation.common.AppPage
import com.zyke.message.presentation.common.ButtonSize
import com.zyke.message.presentation.common.ButtonStyle
import com.zyke.message.presentation.common.FormSheet
import com.zyke.message.presentation.home.StatusPill
import com.zyke.message.presentation.home.Tone
import com.zyke.message.presentation.messages.components.Caption
import com.zyke.message.presentation.theme.Spacing
import java.time.Instant
import kotlinx.coroutines.delay

private const val REFRESH_MS = 20_000L

/** Whether the strip is switched on; Home shows nothing at all when it is not. */
@Composable
fun marketsEnabled(): Boolean {
    val state by LocalMarketList.current.state.collectAsStateWithLifecycle()
    return state.watch.enabled
}

/** Keeps the prices fresh while the screen that shows them is in front, and not a moment longer. */
@Composable
fun MarketPolling() {
    val viewModel = LocalMarketList.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val state by viewModel.state.collectAsStateWithLifecycle()
    val settings = state.watch
    LaunchedEffect(settings) {
        viewModel.onIntent(MarketListContract.Intent.Reshow)
        if (settings.enabled) {
            lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (true) {
                    viewModel.onIntent(MarketListContract.Intent.Refresh)
                    delay(REFRESH_MS)
                }
            }
        }
    }
}

/**
 * The watchlist, like Zerodha Kite: the two indices on a fixed line (a tap opens that index's sheet), the "Search & add" bar with
 * its count, then dense 56 dp rows inside one card: name and exchange left, price and move right, a hairline between each. A row opens its sheet;
 * long press, or the bar, opens the editor.
 */
@Composable
fun MarketPage(onBack: () -> Unit) {
    val viewModel = LocalMarketList.current
    val listState by viewModel.state.collectAsStateWithLifecycle()
    val state = listState.quotes
    val watch = listState.watch

    var editing by rememberSaveable { mutableStateOf(false) }
    // The ticker whose sheet is open. Rows are only tappable on this page, which is only reachable with the market watch on.
    var chartSymbol by rememberSaveable { mutableStateOf<String?>(null) }

    AppPage("Market watch", onBack) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            val indices = state.rows.filter { it.kind == MarketKind.INDEX }.take(2)
            if (indices.isNotEmpty()) {
                IndexLine(indices) { chartSymbol = it.symbol }
            }
            SearchAddBar(watch.symbols.size) { editing = true }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Caption(statusText(state, "h:mm:ss a"), Modifier.weight(1f).padding(end = Spacing.md), maxLines = 2)
                AppButton("Refresh", { viewModel.onIntent(MarketListContract.Intent.Refresh) }, style = ButtonStyle.TONAL, size = ButtonSize.COMPACT, enabled = !state.loading)
            }
            if (state.offline && state.rows.isNotEmpty()) StatusPill("Offline · showing the last prices", Tone.WARN)

            // One dense list in the order the person set, in one card with a hairline between rows. With "Group by market" the
            // same rows sit in a card per market, its header on top (the chip shows only when the list spans more than one).
            val list = state.rows.filter { it !in indices }
            val offered = MarketGrouping.offered(state.rows)
            val grouped = MarketGrouping.shown(watch.groupByMarket, state.rows)
            if (offered) {
                FilterChip(
                    selected = grouped,
                    onClick = { viewModel.onIntent(MarketListContract.Intent.SetGroupByMarket(!grouped)) },
                    label = { Text("Group by market", maxLines = 1) }
                )
            }
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.lg)) {
                if (state.rows.isEmpty()) {
                    if (state.offline || state.updatedAt != null) WatchEmpty(state.offline, state.loading) { viewModel.onIntent(MarketListContract.Intent.Refresh) }
                    else MarketCard { WatchSkeleton(6) }
                }
                val open: (MarketRow) -> Unit = { chartSymbol = it.symbol }
                if (grouped) {
                    val now = remember(state.updatedAt) { Instant.now() }
                    MarketGrouping.group(list, indexSource = state.rows).forEach { group ->
                        MarketCard {
                            MarketHeader(group, now)
                            if (group.rows.isNotEmpty()) WatchDivider()
                            CardRows(group.rows, open) { editing = true }
                        }
                    }
                } else if (list.isNotEmpty()) {
                    MarketCard { CardRows(list, open) { editing = true } }
                }
            }
            Caption("Refreshes every 20 seconds while this is open. Prices can be delayed by up to 15 minutes.", maxLines = 3)
            Caption("Only the tickers you watch (and what you type into the add box) are sent to Yahoo Finance, nothing from your messages.", maxLines = 4)
            Spacer(Modifier.height(Spacing.lg))
        }
    }

    val chartRow = chartSymbol?.let { symbol -> state.rows.firstOrNull { it.symbol == symbol } }
    if (chartRow != null) StockSheet(chartRow, onDismiss = { chartSymbol = null })

    if (editing) {
        FormSheet(
            title = "Edit watch list",
            onDismiss = { editing = false },
            asPage = true,
            primaryLabel = "Done",
            primaryEnabled = true,
            onPrimary = { editing = false }
        ) { WatchlistEditor() }
    }
}
