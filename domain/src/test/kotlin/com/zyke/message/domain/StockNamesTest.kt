package com.zyke.message.domain

import com.zyke.message.domain.markets.StockNames
import org.junit.Assert.assertEquals
import org.junit.Test

class StockNamesTest {
    @Test fun stripsShareClassAndPbc() {
        assertEquals("Anthropic", StockNames.short("Anthropic, PBC Class A Common Stock"))
    }

    @Test fun stripsTechnologiesInc() {
        assertEquals("Space Exploration", StockNames.short("Space Exploration Technologies Inc"))
    }

    @Test fun stripsCorporationAndInc() {
        assertEquals("Microsoft", StockNames.short("Microsoft Corporation"))
        assertEquals("Apple", StockNames.short("Apple Inc."))
        assertEquals("Tata Consultancy Services", StockNames.short("Tata Consultancy Services Limited"))
    }

    @Test fun leavesPlainNamesAndIndicesAlone() {
        assertEquals("NIFTY 50", StockNames.short("NIFTY 50"))
        assertEquals("Reliance", StockNames.short("Reliance"))
        assertEquals("S&P 500", StockNames.short("S&P 500"))
    }

    @Test fun neverEmptiesAName() {
        assertEquals("Inc", StockNames.short("Inc"))
        assertEquals("Corp", StockNames.short("Corp."))
        assertEquals("", StockNames.short("  "))
    }

    @Test fun caseInsensitiveAndTrimmed() {
        assertEquals("Acme", StockNames.short("  Acme CORP.  "))
    }
}
