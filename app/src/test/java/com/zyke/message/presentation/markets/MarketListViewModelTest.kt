package com.zyke.message.presentation.markets

import com.zyke.message.domain.markets.ChartRange
import com.zyke.message.domain.markets.HistoryOutcome
import com.zyke.message.domain.markets.MarketQuotes
import com.zyke.message.domain.markets.MarketState
import com.zyke.message.domain.markets.PricePoint
import com.zyke.message.domain.markets.PriceHistory
import com.zyke.message.domain.markets.Quote
import com.zyke.message.domain.markets.SearchOutcome
import com.zyke.message.domain.markets.StockSuggestion
import com.zyke.message.domain.markets.SuggestionType
import com.zyke.message.domain.markets.WatchSettings
import com.zyke.message.presentation.markets.MarketListContract.ChartLoad
import com.zyke.message.presentation.markets.MarketListContract.Effect
import com.zyke.message.presentation.markets.MarketListContract.Intent
import com.zyke.message.presentation.markets.MarketListContract.SearchStatus
import java.math.BigDecimal
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MarketListViewModelTest {
    private class FakeMarket(enabled: Boolean = true) : MarketQuotes {
        val stateFlow = MutableStateFlow(MarketState())
        val settingsFlow = MutableStateFlow(WatchSettings(enabled = enabled))
        override val state: StateFlow<MarketState> get() = stateFlow
        override val settings: StateFlow<WatchSettings> get() = settingsFlow
        var refreshes = 0
        var reshows = 0
        var grouped: Boolean? = null
        var searches = emptyList<String>()
        var histories = emptyList<Triple<String, ChartRange, Boolean>>()
        var searchAnswer: SearchOutcome = SearchOutcome.Found(emptyList())
        var historyAnswer: HistoryOutcome = HistoryOutcome.NoData
        var typedAnswer: Quote? = null
        var hold: CompletableDeferred<Unit>? = null

        override fun setGroupByMarket(on: Boolean) { grouped = on }
        override suspend fun refresh() { refreshes += 1; hold?.await() }
        override fun reshow() { reshows += 1 }
        override suspend fun search(query: String): SearchOutcome { searches = searches + query; return searchAnswer }
        override suspend fun history(symbol: String, range: ChartRange, force: Boolean): HistoryOutcome {
            histories = histories + Triple(symbol, range, force)
            hold?.await()
            return historyAnswer
        }
        override suspend fun checkTyped(input: String): Quote? { hold?.await(); return typedAnswer }
    }

    private val suggestion = StockSuggestion("RELIANCE.NS", "Reliance", "NSE", SuggestionType.STOCK)

    private fun history(range: ChartRange, previousClose: Double? = null) = PriceHistory(
        "RELIANCE.NS", range, "Reliance", "INR", "NSE", listOf(PricePoint(1, 10.0), PricePoint(2, 11.0)), 11.0, previousClose, null, null, null, null, null, null
    )

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())
    @After fun tearDown() = Dispatchers.resetMain()

    private fun vm(market: FakeMarket) = MarketListViewModel(market, searchPauseMs = 0L)

    @Test fun thePricesAndTheSettingsAreFollowed() {
        val market = FakeMarket()
        val vm = vm(market)
        market.stateFlow.value = MarketState(updatedAt = 5L, offline = true)
        market.settingsFlow.value = WatchSettings(enabled = true, groupByMarket = true)
        assertEquals(5L, vm.state.value.quotes.updatedAt)
        assertEquals(true, vm.state.value.watch.groupByMarket)
    }

    @Test fun reshowAndGroupingGoToTheSource() {
        val market = FakeMarket()
        val vm = vm(market)
        vm.onIntent(Intent.Reshow)
        vm.onIntent(Intent.SetGroupByMarket(true))
        assertEquals(1, market.reshows)
        assertEquals(true, market.grouped)
    }

    @Test fun onlyOneRefreshRunsAtATime() {
        val market = FakeMarket()
        market.hold = CompletableDeferred()
        val vm = vm(market)
        vm.onIntent(Intent.Refresh)
        vm.onIntent(Intent.Refresh)
        assertEquals(1, market.refreshes)
        market.hold?.complete(Unit)
        vm.onIntent(Intent.Refresh)
        assertEquals(2, market.refreshes)
    }

    @Test fun aNameSearchNeedsTwoLettersAndTheWatchOn() {
        val market = FakeMarket()
        market.searchAnswer = SearchOutcome.Found(listOf(suggestion))
        val vm = vm(market)
        vm.onIntent(Intent.QueryChanged("r"))
        assertEquals(SearchStatus.IDLE, vm.state.value.search.status)
        assertTrue(market.searches.isEmpty())
        vm.onIntent(Intent.QueryChanged("re"))
        assertEquals(listOf("re"), market.searches)
        assertEquals(SearchStatus.DONE, vm.state.value.search.status)
        assertEquals(listOf(suggestion), vm.state.value.search.suggestions)
        val off = FakeMarket(enabled = false)
        val offVm = vm(off)
        offVm.onIntent(Intent.QueryChanged("reliance"))
        assertTrue("nothing the person types is sent while the watch is off", off.searches.isEmpty())
        assertEquals(SearchStatus.IDLE, offVm.state.value.search.status)
    }

    @Test fun anUnreachableServiceIsSaidAndANewQueryClearsTheOldNames() {
        val market = FakeMarket()
        market.searchAnswer = SearchOutcome.Found(listOf(suggestion))
        val vm = vm(market)
        vm.onIntent(Intent.QueryChanged("rel"))
        market.searchAnswer = SearchOutcome.Unreachable
        vm.onIntent(Intent.QueryChanged("reli"))
        assertEquals(SearchStatus.FAILED, vm.state.value.search.status)
        assertTrue(vm.state.value.search.suggestions.isEmpty())
        vm.onIntent(Intent.SearchClosed)
        assertEquals(SearchStatus.IDLE, vm.state.value.search.status)
    }

    @Test fun aTypedTickerIsCheckedAndTheAnswerComesAsAnEffect() = runTest {
        val market = FakeMarket()
        market.typedAnswer = Quote("RELIANCE.NS", BigDecimal("2900"), null, "INR")
        val vm = vm(market)
        vm.onIntent(Intent.CheckTyped("reliance"))
        val effect = vm.effects.first()
        assertEquals(Effect.TypedChecked("reliance", market.typedAnswer), effect)
        assertFalse(vm.state.value.checking)
    }

    @Test fun closingTheBoxStopsTheCheck() = runTest {
        val market = FakeMarket()
        market.hold = CompletableDeferred()
        val vm = vm(market)
        vm.onIntent(Intent.CheckTyped("reliance"))
        assertTrue(vm.state.value.checking)
        vm.onIntent(Intent.SearchClosed)
        assertFalse(vm.state.value.checking)
        market.hold?.complete(Unit)
        assertFalse(vm.state.value.checking)
    }

    @Test fun theChartLoadsForThePeriodAndKeepsTheDaysFiguresForLongerOnes() {
        val market = FakeMarket()
        market.historyAnswer = HistoryOutcome.Ready(history(ChartRange.DAY, previousClose = 9.0))
        val vm = vm(market)
        vm.onIntent(Intent.ChartOpened("RELIANCE.NS"))
        val day = vm.state.value.chart.load as ChartLoad.Ready
        assertEquals(9.0, day.history.previousClose)
        market.historyAnswer = HistoryOutcome.Ready(history(ChartRange.MONTH))
        vm.onIntent(Intent.RangePicked(ChartRange.MONTH))
        val month = vm.state.value.chart.load as ChartLoad.Ready
        assertEquals("a longer period still shows the day's previous close", 9.0, month.history.previousClose)
        assertEquals(ChartRange.MONTH, vm.state.value.chart.range)
        assertEquals(listOf(false, false), market.histories.map { it.third })
    }

    @Test fun aRetryAsksForAFreshChartAndEachOutcomeHasItsOwnLoad() {
        val market = FakeMarket()
        val vm = vm(market)
        vm.onIntent(Intent.ChartOpened("X"))
        assertEquals(ChartLoad.NoData, vm.state.value.chart.load)
        market.historyAnswer = HistoryOutcome.Unreachable
        vm.onIntent(Intent.ChartRetried)
        assertEquals(ChartLoad.Failed, vm.state.value.chart.load)
        assertTrue("a retry forces", market.histories.last().third)
        market.historyAnswer = HistoryOutcome.Off
        vm.onIntent(Intent.RangePicked(ChartRange.WEEK))
        assertEquals(ChartLoad.Off, vm.state.value.chart.load)
    }

    @Test fun openingAnotherTickerStartsFreshAndClosingForgetsTheChart() {
        val market = FakeMarket()
        market.historyAnswer = HistoryOutcome.Ready(history(ChartRange.DAY))
        val vm = vm(market)
        vm.onIntent(Intent.ChartOpened("A"))
        vm.onIntent(Intent.RangePicked(ChartRange.YEAR))
        vm.onIntent(Intent.ChartOpened("B"))
        assertEquals(ChartRange.DAY, vm.state.value.chart.range)
        assertEquals("B", vm.state.value.chart.symbol)
        vm.onIntent(Intent.ChartOpened("B"))
        assertEquals("the same ticker (a rotation) keeps its period", ChartRange.DAY, vm.state.value.chart.range)
        vm.onIntent(Intent.ChartClosed)
        assertNull(vm.state.value.chart.symbol)
    }

    @Test fun aClosedSheetNeverShowsAChartThatArrivesLate() {
        val market = FakeMarket()
        market.hold = CompletableDeferred()
        val vm = vm(market)
        vm.onIntent(Intent.ChartOpened("A"))
        assertEquals(ChartLoad.Loading, vm.state.value.chart.load)
        vm.onIntent(Intent.ChartClosed)
        market.hold?.complete(Unit)
        assertNull(vm.state.value.chart.symbol)
        assertEquals(ChartLoad.Loading, vm.state.value.chart.load)
    }
}
