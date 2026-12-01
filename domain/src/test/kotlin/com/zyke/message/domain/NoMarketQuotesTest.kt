package com.zyke.message.domain

import com.zyke.message.domain.markets.ChartRange
import com.zyke.message.domain.markets.HistoryOutcome
import com.zyke.message.domain.markets.MarketState
import com.zyke.message.domain.markets.NoMarketQuotes
import com.zyke.message.domain.markets.SearchOutcome
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class NoMarketQuotesTest {
    @Test
    fun withoutAPriceSourceThereIsNothingToShowAndNothingReachable() = runBlocking {
        assertEquals(MarketState(), NoMarketQuotes.state.value)
        assertEquals(emptyList<Any>(), NoMarketQuotes.state.value.rows)
        assertFalse(NoMarketQuotes.state.value.loading || NoMarketQuotes.state.value.offline)
        assertFalse(NoMarketQuotes.settings.value.enabled)
        NoMarketQuotes.refresh()
        NoMarketQuotes.reshow()
        assertEquals(SearchOutcome.Unreachable, NoMarketQuotes.search("tata"))
        assertEquals(HistoryOutcome.Off, NoMarketQuotes.history("TCS.NS", ChartRange.values().first()))
        assertNull(NoMarketQuotes.checkTyped("tcs"))
    }
}
