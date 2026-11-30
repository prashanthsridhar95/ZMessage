package com.zyke.message.domain.markets

/**
 * The changes Settings makes to the person's market watch, as functions of the settings: what adding, removing and undoing do to the
 * list, and how a market's close summary is switched. The repository saves what these return.
 */
object WatchlistEdits {
    /** [now] without [item], or null when it is not in the list. */
    fun removed(now: WatchSettings, item: WatchSymbol): WatchSettings? =
        if (item in now.symbols) now.copy(symbols = now.symbols - item) else null

    /** Undo of a removal: [item] goes back to where it was ([index], kept within the list), unless the same symbol was added meanwhile. */
    fun restored(now: WatchSettings, item: WatchSymbol, index: Int): WatchSettings =
        if (now.symbols.any { it.symbol == item.symbol }) now
        else now.copy(symbols = now.symbols.toMutableList().apply { add(index.coerceIn(0, size), item) })

    /** [now] with [item] at the end, or null when the symbol is already there or the list is full. */
    fun added(now: WatchSettings, item: WatchSymbol): WatchSettings? =
        if (now.symbols.none { it.symbol == item.symbol } && now.symbols.size < MarketSymbols.MAX_WATCH) now.copy(symbols = now.symbols + item) else null

    /** Undo of an addition: the symbol is taken out again, wherever it is by now. */
    fun withoutSymbol(now: WatchSettings, symbol: String): WatchSettings = now.copy(symbols = now.symbols.filterNot { it.symbol == symbol })

    /** The close summary of [market] on or off; a market with no summary changes nothing. */
    fun closeSummary(now: WatchSettings, market: Market, on: Boolean): WatchSettings = when (market) {
        Market.INDIA -> now.copy(marketCloseSummary = on)
        Market.UNITED_STATES -> now.copy(marketCloseUs = on)
        else -> now
    }
}
