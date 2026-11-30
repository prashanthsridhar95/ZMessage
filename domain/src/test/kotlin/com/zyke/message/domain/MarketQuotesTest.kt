package com.zyke.message.domain

import com.zyke.message.domain.markets.ChartRange
import com.zyke.message.domain.markets.HistoryOutcome
import com.zyke.message.domain.markets.MarketQuotes
import com.zyke.message.domain.markets.NoMarketQuotes
import com.zyke.message.domain.markets.SearchOutcome
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The price source of a process without one: nothing to show, nothing reachable, and no call does anything. */
class MarketQuotesTest {
    private val quotes: MarketQuotes = NoMarketQuotes

    @Test fun thereAreNoRowsAndTheWatchIsOff() {
        assertTrue(quotes.state.value.rows.isEmpty())
        assertFalse(quotes.state.value.loading)
        assertFalse(quotes.settings.value.enabled)
    }

    @Test fun nothingIsReachable() = runBlocking {
        assertEquals(SearchOutcome.Unreachable, quotes.search("reliance"))
        assertEquals(HistoryOutcome.Off, quotes.history("RELIANCE.NS", ChartRange.DAY))
        assertNull(quotes.checkTyped("RELIANCE"))
        quotes.refresh()
        quotes.reshow()
        quotes.setGroupByMarket(true)
        assertTrue("setting does nothing here", quotes.state.value.rows.isEmpty())
    }
}
