package com.zyke.message.di

import android.content.Context
import com.zyke.message.domain.demo.DemoDataset

/** The market prices and the watchlist. */
interface MarketsParts {
    val watchlist: com.zyke.message.domain.markets.WatchlistRepository
    val markets: com.zyke.message.data.markets.MarketTicker
}

internal class MarketsModule(private val context: Context, private val demo: Boolean, private val demoData: () -> DemoDataset) : MarketsParts {
    override val watchlist: com.zyke.message.domain.markets.WatchlistRepository by lazy { com.zyke.message.data.repository.WatchlistRepositoryImpl(context) }
    override val markets by lazy {
        com.zyke.message.data.markets.MarketTicker(
            watchlist, kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Default),
            fixedQuotes = if (demo) demoData().quotes else null
        )
    }
}
