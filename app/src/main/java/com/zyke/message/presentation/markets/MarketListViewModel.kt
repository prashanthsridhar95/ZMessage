package com.zyke.message.presentation.markets

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.CreationExtras
import com.zyke.message.domain.markets.MarketQuotes
import com.zyke.message.domain.markets.SearchOutcome
import com.zyke.message.presentation.markets.MarketListContract.Chart
import com.zyke.message.presentation.markets.MarketListContract.ChartLoad
import com.zyke.message.presentation.markets.MarketListContract.Effect
import com.zyke.message.presentation.markets.MarketListContract.Intent
import com.zyke.message.presentation.markets.MarketListContract.Search
import com.zyke.message.presentation.markets.MarketListContract.SearchStatus
import com.zyke.message.presentation.markets.MarketListContract.State
import com.zyke.message.presentation.mvi.MviViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Holds the market watch price list: it follows the prices and the watch settings, and does the requests the screens make (refresh,
 * the add-a-share search with its pause, the check of a typed ticker, one ticker's chart). A newer keystroke or a closed sheet stops
 * the request before it, so an answer for old text or another ticker is never shown. The price source is the [MarketQuotes] port; it
 * asks nothing while the market watch is off, and in Demo mode it never uses the network.
 */
class MarketListViewModel(
    private val market: MarketQuotes,
    private val searchPauseMs: Long = SEARCH_PAUSE_MS
) : MviViewModel<State, Intent, Effect>(State(market.state.value, market.settings.value)) {
    private var refreshJob: Job? = null
    private var searchJob: Job? = null
    private var checkJob: Job? = null
    private var chartJob: Job? = null

    init {
        follow(market.state) { copy(quotes = it) }
        follow(market.settings) { copy(watch = it) }
    }

    override fun handleIntent(intent: Intent) {
        when (intent) {
            Intent.Reshow -> market.reshow()
            Intent.Refresh -> refresh()
            is Intent.SetGroupByMarket -> market.setGroupByMarket(intent.on)
            is Intent.QueryChanged -> search(intent.query)
            Intent.SearchClosed -> {
                searchJob?.cancel()
                checkJob?.cancel()
                reduce { copy(search = Search(), checking = false) }
            }
            is Intent.CheckTyped -> check(intent.query)
            is Intent.ChartOpened -> openChart(intent.symbol)
            is Intent.RangePicked -> {
                reduce { copy(chart = chart.copy(range = intent.range)) }
                loadChart()
            }
            Intent.ChartRetried -> {
                reduce { copy(chart = chart.copy(attempt = chart.attempt + 1)) }
                loadChart()
            }
            Intent.ChartClosed -> {
                chartJob?.cancel()
                reduce { copy(chart = Chart()) }
            }
        }
    }

    private fun refresh() {
        if (refreshJob?.isActive == true) return
        refreshJob = viewModelScope.launch { market.refresh() }
    }

    private fun search(query: String) {
        searchJob?.cancel()
        if (!currentState().watch.enabled || query.length < MarketListContract.MIN_CHARS) {
            reduce { copy(search = Search()) }
            return
        }
        reduce { copy(search = Search(status = SearchStatus.SEARCHING)) }
        searchJob = viewModelScope.launch {
            delay(searchPauseMs)
            val found = when (val outcome = market.search(query)) {
                is SearchOutcome.Found -> Search(outcome.suggestions, SearchStatus.DONE)
                SearchOutcome.Unreachable -> Search(status = SearchStatus.FAILED)
            }
            reduce { copy(search = found) }
        }
    }

    private fun check(query: String) {
        reduce { copy(checking = true) }
        checkJob?.cancel()
        checkJob = viewModelScope.launch {
            val quote = market.checkTyped(query)
            reduce { copy(checking = false) }
            emitEffect(Effect.TypedChecked(query, quote))
        }
    }

    private fun openChart(symbol: String) {
        val same = currentState().chart.symbol == symbol
        reduce { copy(chart = if (same) chart.copy(load = ChartLoad.Loading) else Chart(symbol = symbol)) }
        loadChart()
    }

    private fun loadChart() {
        chartJob?.cancel()
        val asked = currentState().chart
        val symbol = asked.symbol ?: return
        reduce { copy(chart = chart.copy(load = ChartLoad.Loading)) }
        chartJob = viewModelScope.launch {
            val outcome = market.history(symbol, asked.range, force = asked.attempt > 0)
            reduce { copy(chart = chart.loaded(outcome)) }
        }
    }

    class Factory(private val market: MarketQuotes) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T = MarketListViewModel(market) as T
    }

    companion object {
        const val SEARCH_PAUSE_MS = 250L
    }
}
