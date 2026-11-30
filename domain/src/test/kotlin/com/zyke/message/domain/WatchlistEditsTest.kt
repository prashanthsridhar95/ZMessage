package com.zyke.message.domain

import com.zyke.message.domain.markets.Market
import com.zyke.message.domain.markets.MarketSymbols
import com.zyke.message.domain.markets.WatchSettings
import com.zyke.message.domain.markets.WatchSymbol
import com.zyke.message.domain.markets.WatchlistEdits
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class WatchlistEditsTest {
    private val a = WatchSymbol("AAA.NS", "Alpha", "NSE")
    private val b = WatchSymbol("BBB.NS", "Beta", "NSE")
    private val c = WatchSymbol("CCC.NS", "Gamma", "NSE")
    private val three = WatchSettings(enabled = true, symbols = listOf(a, b, c))

    @Test fun removingTakesTheSymbolOut_andAnAbsentOneChangesNothing() {
        assertEquals(listOf(a, c), WatchlistEdits.removed(three, b)?.symbols)
        assertNull(WatchlistEdits.removed(WatchSettings(symbols = listOf(a)), b))
    }

    @Test fun undoingARemovalPutsItBackWhereItWas() {
        val after = WatchlistEdits.removed(three, b)!!
        assertEquals(listOf(a, b, c), WatchlistEdits.restored(after, b, 1).symbols)
        // The list may be shorter by now: the index is kept within it.
        assertEquals(listOf(a, b), WatchlistEdits.restored(WatchSettings(symbols = listOf(a)), b, 9).symbols)
        assertEquals(listOf(b, a), WatchlistEdits.restored(WatchSettings(symbols = listOf(a)), b, -3).symbols)
    }

    @Test fun undoingARemovalDoesNotDuplicateASymbolAddedMeanwhile() {
        val now = WatchSettings(symbols = listOf(WatchSymbol("BBB.NS", "Beta again")))
        assertSame(now, WatchlistEdits.restored(now, b, 0))
    }

    @Test fun addingGoesToTheEnd_butNotTwiceAndNotPastTheLimit() {
        assertEquals(listOf(a, b, c), WatchlistEdits.added(WatchSettings(symbols = listOf(a, b)), c)?.symbols)
        assertNull(WatchlistEdits.added(three, b))
        val full = WatchSettings(symbols = (1..MarketSymbols.MAX_WATCH).map { WatchSymbol("S$it", "Stock $it") })
        assertNull(WatchlistEdits.added(full, a))
    }

    @Test fun undoingAnAdditionTakesItOutWhereverItIs() {
        assertEquals(listOf(a, c), WatchlistEdits.withoutSymbol(three, "BBB.NS").symbols)
        assertEquals(three.symbols, WatchlistEdits.withoutSymbol(three, "ZZZ").symbols)
    }

    @Test fun eachMarketHasItsOwnCloseSummarySwitch() {
        val india = WatchlistEdits.closeSummary(WatchSettings(), Market.INDIA, true)
        assertTrue(india.marketCloseSummary)
        assertFalse(india.marketCloseUs)
        val us = WatchlistEdits.closeSummary(india, Market.UNITED_STATES, true)
        assertTrue(us.marketCloseSummary && us.marketCloseUs)
        assertFalse(WatchlistEdits.closeSummary(us, Market.INDIA, false).marketCloseSummary)
    }
}
