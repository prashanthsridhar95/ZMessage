package com.zyke.message.presentation.markets

import com.zyke.message.domain.markets.Market
import com.zyke.message.domain.markets.WatchSettings
import com.zyke.message.domain.markets.WatchSymbol
import com.zyke.message.domain.markets.WatchlistRepository
import com.zyke.message.presentation.markets.MarketsContract.Effect
import com.zyke.message.presentation.markets.MarketsContract.Intent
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MarketsViewModelTest {
    private class Repo(initial: WatchSettings = WatchSettings()) : WatchlistRepository {
        private val state = MutableStateFlow(initial)
        override val watch: StateFlow<WatchSettings> = state
        override fun save(settings: WatchSettings) { state.value = settings }
    }

    private val a = WatchSymbol("AAA.NS", "Alpha", "NSE")
    private val b = WatchSymbol("BBB.NS", "Beta", "NSE")
    private val c = WatchSymbol("CCC.NS", "Gamma", "NSE")

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())
    @After fun tearDown() = Dispatchers.resetMain()

    @Test fun theSwitchesAreSavedAndShown() {
        val repo = Repo()
        val vm = MarketsViewModel(repo)
        vm.onIntent(Intent.SetEnabled(true))
        vm.onIntent(Intent.SetShowGold(false))
        vm.onIntent(Intent.SetShowDollar(false))
        vm.onIntent(Intent.SetCloseOffset(30))
        assertTrue(vm.state.value.watch.enabled)
        assertFalse(repo.watch.value.showGold)
        assertFalse(repo.watch.value.showDollar)
        assertEquals(30, vm.state.value.watch.closeOffsetMinutes)
    }

    @Test fun eachMarketsCloseSummaryIsItsOwnSwitch() {
        val vm = MarketsViewModel(Repo())
        vm.onIntent(Intent.SetCloseSummary(Market.UNITED_STATES, true))
        assertTrue(vm.state.value.watch.marketCloseUs)
        assertFalse(vm.state.value.watch.marketCloseSummary)
    }

    @Test fun removingOffersUndoWhichPutsTheSymbolBackWhereItWas() = runTest {
        val repo = Repo(WatchSettings(symbols = listOf(a, b, c)))
        val vm = MarketsViewModel(repo)
        vm.onIntent(Intent.RemoveSymbol(b))
        assertEquals(listOf(a, c), vm.state.value.watch.symbols)
        val effect = vm.effects.first() as Effect.Removed
        assertEquals(b, effect.item)
        assertEquals(1, effect.index)
        vm.onIntent(Intent.UndoRemove(effect.item, effect.index))
        assertEquals(listOf(a, b, c), repo.watch.value.symbols)
    }

    @Test fun undoWorksFromTheListAsItIsThen() {
        val repo = Repo(WatchSettings(symbols = listOf(a, b)))
        val vm = MarketsViewModel(repo)
        vm.onIntent(Intent.RemoveSymbol(a))
        vm.onIntent(Intent.AddSymbol(c))
        vm.onIntent(Intent.UndoRemove(a, 0))
        assertEquals(listOf(a, b, c), repo.watch.value.symbols)
    }

    @Test fun addingOffersUndoAndNeverDuplicates() = runTest {
        val repo = Repo(WatchSettings(symbols = listOf(a)))
        val vm = MarketsViewModel(repo)
        vm.onIntent(Intent.AddSymbol(b))
        assertEquals(Effect.Added(b), vm.effects.first())
        vm.onIntent(Intent.AddSymbol(b))
        assertEquals(listOf(a, b), repo.watch.value.symbols)
        vm.onIntent(Intent.UndoAdd(b))
        assertEquals(listOf(a), repo.watch.value.symbols)
    }

    @Test fun removingASymbolThatIsNotThereChangesNothing() {
        val repo = Repo(WatchSettings(symbols = listOf(a)))
        MarketsViewModel(repo).onIntent(Intent.RemoveSymbol(b))
        assertEquals(listOf(a), repo.watch.value.symbols)
    }
}
