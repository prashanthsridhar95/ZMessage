package com.zyke.message.presentation.markets

import com.zyke.message.domain.markets.ChartRange
import com.zyke.message.domain.markets.HistoryOutcome
import com.zyke.message.domain.markets.MarketState
import com.zyke.message.domain.markets.PriceHistory
import com.zyke.message.domain.markets.Quote
import com.zyke.message.domain.markets.StockSuggestion
import com.zyke.message.domain.markets.WatchSettings

/**
 * The market watch price list: the prices (and when they came), the add-a-share search, the check of a typed ticker and the stock
 * sheet's chart. Everything is in memory; nothing about it is stored. The settings of the watch itself are [MarketsContract].
 */
object MarketListContract {
    enum class SearchStatus { IDLE, SEARCHING, DONE, FAILED }

    /** The names a search found, from the service, and where the search stands. */
    data class Search(val suggestions: List<StockSuggestion> = emptyList(), val status: SearchStatus = SearchStatus.IDLE)

    /** What the chart area is showing. */
    sealed interface ChartLoad {
        data object Loading : ChartLoad
        data class Ready(val history: PriceHistory, val stale: Boolean) : ChartLoad
        data object Failed : ChartLoad
        data object NoData : ChartLoad
        data object Off : ChartLoad
    }

    /**
     * The stock sheet. [lastGood] is the last chart that loaded, for the figures a longer period does not carry (open, previous close)
     * and the header while the next one loads; [dayChart] is the last one-day chart. [attempt] counts the person's retries: after
     * one, charts are fetched fresh rather than from the minute-old copy.
     */
    data class Chart(
        val symbol: String? = null,
        val range: ChartRange = ChartRange.DAY,
        val attempt: Int = 0,
        val load: ChartLoad = ChartLoad.Loading,
        val lastGood: PriceHistory? = null,
        val dayChart: PriceHistory? = null
    ) {
        /** What the service said, folded in. Pure. */
        fun loaded(outcome: HistoryOutcome): Chart = when (outcome) {
            is HistoryOutcome.Ready -> {
                val day = if (range == ChartRange.DAY) outcome.history else dayChart
                val merged = outcome.history.withStatsFrom(day ?: lastGood)
                copy(dayChart = day, lastGood = merged, load = ChartLoad.Ready(merged, outcome.stale))
            }
            HistoryOutcome.NoData -> copy(load = ChartLoad.NoData)
            HistoryOutcome.Unreachable -> copy(load = ChartLoad.Failed)
            HistoryOutcome.Off -> copy(load = ChartLoad.Off)
        }
    }

    data class State(
        val quotes: MarketState = MarketState(),
        val watch: WatchSettings = WatchSettings(),
        val search: Search = Search(),
        /** A typed ticker is being checked for a price. */
        val checking: Boolean = false,
        val chart: Chart = Chart()
    )

    sealed interface Intent {
        /** The watch settings changed (or the page opened): forget prices no longer wanted and show the rows for what is. */
        data object Reshow : Intent

        /** Ask for the prices now; nothing when one request is already running. */
        data object Refresh : Intent
        data class SetGroupByMarket(val on: Boolean) : Intent

        /** The add box's text (trimmed) changed: search after a short pause, at least two letters, only while the watch is on. */
        data class QueryChanged(val query: String) : Intent

        /** The add box left the screen: no search or check goes on. */
        data object SearchClosed : Intent
        data class CheckTyped(val query: String) : Intent
        data class ChartOpened(val symbol: String) : Intent
        data class RangePicked(val range: ChartRange) : Intent
        data object ChartRetried : Intent
        data object ChartClosed : Intent
    }

    sealed interface Effect {
        /** The check of a typed ticker is done: [quote] is its price, or null when the service has none. */
        data class TypedChecked(val query: String, val quote: Quote?) : Effect
    }

    const val MIN_CHARS = 2
}
