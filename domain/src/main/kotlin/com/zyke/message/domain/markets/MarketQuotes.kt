package com.zyke.message.domain.markets

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** What the market strip and the price list draw. */
data class MarketState(
    val rows: List<MarketRow> = emptyList(),
    /** Epoch milliseconds of the last successful refresh. */
    val updatedAt: Long? = null,
    val loading: Boolean = false,
    /** The last refresh could not reach the service. */
    val offline: Boolean = false
)

/** What a name search found: names (possibly none), or that the service could not be reached. */
sealed interface SearchOutcome {
    data class Found(val suggestions: List<StockSuggestion>) : SearchOutcome
    data object Unreachable : SearchOutcome
}

/** What the stock sheet gets for one ticker and period. */
sealed interface HistoryOutcome {
    /** [stale]: the service could not be reached, so this is the last chart fetched, kept in memory. */
    data class Ready(val history: PriceHistory, val stale: Boolean = false) : HistoryOutcome

    /** The service answered but has no chart for it. */
    data object NoData : HistoryOutcome

    /** The service could not be reached, and nothing was kept. */
    data object Unreachable : HistoryOutcome

    /** The market watch is switched off, so nothing is asked. */
    data object Off : HistoryOutcome
}

/**
 * The prices of the person's watch list, as the price list and the stock sheet see them: the latest rows, a name search, one ticker's
 * chart and a check that a typed ticker has a price. It asks only while a screen that shows prices is open and only while the market
 * watch is switched on; in Demo mode the answers are made up and no network is used. Implemented by the data layer's `MarketTicker`.
 */
interface MarketQuotes {
    val state: StateFlow<MarketState>

    /** The person's watch settings, for the strip's on/off, the list and "Group by market". */
    val settings: StateFlow<WatchSettings>

    /** Remembers the person's "Group by market" choice (the page's chip). */
    fun setGroupByMarket(on: Boolean)

    /** Asks for every ticker in the watch list at once and updates [state]. Safe to call often; nothing when the watch is off. */
    suspend fun refresh()

    /** Forgets prices of tickers no longer wanted, and shows the rows for what is. */
    fun reshow()

    /** Names matching [query]; unreachable while the watch is off or in Demo mode. Cancelling the caller drops the answer. */
    suspend fun search(query: String): SearchOutcome

    /** The chart for [symbol] over [range]. A recent chart is reused; offline, the last one kept is returned as stale. */
    suspend fun history(symbol: String, range: ChartRange, force: Boolean = false): HistoryOutcome

    /** The first of the typed text's candidate tickers (see [MarketSymbols.candidates]) that has a price, or null. */
    suspend fun checkTyped(input: String): Quote?
}

/** What a process, test or preview without a price source sees: nothing to show, nothing reachable. */
object NoMarketQuotes : MarketQuotes {
    override val state: StateFlow<MarketState> = MutableStateFlow(MarketState())
    override val settings: StateFlow<WatchSettings> = MutableStateFlow(WatchSettings())
    override fun setGroupByMarket(on: Boolean) = Unit
    override suspend fun refresh() = Unit
    override fun reshow() = Unit
    override suspend fun search(query: String): SearchOutcome = SearchOutcome.Unreachable
    override suspend fun history(symbol: String, range: ChartRange, force: Boolean): HistoryOutcome = HistoryOutcome.Off
    override suspend fun checkTyped(input: String): Quote? = null
}
