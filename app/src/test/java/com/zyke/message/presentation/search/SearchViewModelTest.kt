package com.zyke.message.presentation.search

import com.zyke.message.domain.search.RecentSearchStore
import com.zyke.message.domain.search.SearchHit
import com.zyke.message.domain.search.SearchKind
import com.zyke.message.domain.search.SearchScope
import com.zyke.message.domain.search.SearchSources
import com.zyke.message.presentation.search.SearchContract.Effect
import com.zyke.message.presentation.search.SearchContract.Intent
import com.zyke.message.presentation.search.SearchContract.Stage
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SearchViewModelTest {
    private class Recents(var saved: List<String> = emptyList()) : RecentSearchStore {
        var saves = 0
        override fun load(): List<String> = saved
        override fun save(searches: List<String>) { saved = searches; saves += 1 }
    }

    private val today = LocalDate.of(2026, 11, 30)
    private val dispatcher = StandardTestDispatcher()
    private val store = Recents()

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    private fun viewModel(initial: List<String> = emptyList()): SearchViewModel {
        store.saved = initial
        return SearchViewModel(store, today, ZoneId.of("UTC"), dispatcher, debounceMs = 120, slowMs = 250)
    }

    private fun TestScope.settle() {
        advanceTimeBy(1_000)
        runCurrent()
    }

    @Test fun nothingTypedShowsRecentsSuggestionsAndShortcuts() {
        val model = viewModel(listOf("food"))
        assertEquals(Stage.IDLE, model.state.value.stage)
        val items = model.state.value.items()
        assertTrue(items.any { it is SearchContract.Item.Recents })
        assertTrue(items.contains(SearchContract.Item.Suggestions))
        assertTrue(items.contains(SearchContract.Item.Jump))
    }

    @Test fun aQueryIsSearchedAfterAPauseInTyping() = runTest(dispatcher) {
        val model = viewModel()
        model.onIntent(Intent.QueryChanged("theme"))
        assertTrue(model.state.value.pending)
        advanceTimeBy(100)
        runCurrent()
        assertTrue("still waiting for the pause", model.state.value.pending)
        settle()
        val state = model.state.value
        assertFalse(state.pending)
        assertEquals(Stage.RESULTS, state.stage)
        assertTrue(state.results.groups.any { it.kind == SearchKind.SETTING })
    }

    @Test fun aNewerKeystrokeReplacesTheOlderSearch() = runTest(dispatcher) {
        val model = viewModel()
        model.onIntent(Intent.QueryChanged("them"))
        advanceTimeBy(50)
        model.onIntent(Intent.QueryChanged("theme"))
        settle()
        assertEquals("theme", model.state.value.resultsFor)
    }

    @Test fun noMatchesIsOnlyClaimedOnceTheSearchHasFinished() = runTest(dispatcher) {
        val model = viewModel()
        model.onIntent(Intent.QueryChanged("zzzqqqxxx"))
        assertTrue(model.state.value.items().isEmpty())
        advanceTimeBy(200)
        runCurrent()
        settle()
        assertEquals(Stage.EMPTY, model.state.value.stage)
        assertTrue(model.state.value.items().any { it is SearchContract.Item.Empty })
    }

    @Test fun clearingTheQueryGoesBackToIdle() = runTest(dispatcher) {
        val model = viewModel()
        model.onIntent(Intent.QueryChanged("theme"))
        settle()
        model.onIntent(Intent.QueryChanged(""))
        settle()
        assertEquals(Stage.IDLE, model.state.value.stage)
        assertTrue(model.state.value.results.isEmpty)
    }

    @Test fun aScopeNarrowsTheResults() = runTest(dispatcher) {
        val model = viewModel()
        model.onIntent(Intent.QueryChanged("theme"))
        settle()
        model.onIntent(Intent.ScopeChanged(SearchScope.ACCOUNTS))
        settle()
        assertEquals(SearchScope.ACCOUNTS, model.state.value.scope)
        assertTrue(model.state.value.results.groups.none { it.kind == SearchKind.SETTING })
    }

    @Test fun aRunQueryIsKeptInTheRecentsNewestFirst() = runTest(dispatcher) {
        val model = viewModel(listOf("food"))
        model.onIntent(Intent.QueryRun("salary"))
        settle()
        assertEquals("salary", model.state.value.query)
        assertEquals(listOf("salary", "food"), model.state.value.recents)
        assertEquals(listOf("salary", "food"), store.saved)
    }

    @Test fun aRepeatedRecentDoesNotWriteAgain() {
        val model = viewModel(listOf("food"))
        model.onIntent(Intent.Submitted("food"))
        assertEquals(0, store.saves)
    }

    @Test fun recentsCanBeRemovedOrCleared() {
        val model = viewModel(listOf("food", "salary"))
        model.onIntent(Intent.RecentRemoved("food"))
        assertEquals(listOf("salary"), store.saved)
        model.onIntent(Intent.RecentsCleared)
        assertTrue(model.state.value.recents.isEmpty())
        assertTrue(store.saved.isEmpty())
    }

    @Test fun showAllOpensAndClosesAGroup() {
        val model = viewModel()
        model.onIntent(Intent.KindToggled(SearchKind.MESSAGE))
        assertEquals(setOf(SearchKind.MESSAGE), model.state.value.expanded)
        model.onIntent(Intent.KindToggled(SearchKind.MESSAGE))
        assertTrue(model.state.value.expanded.isEmpty())
    }

    @Test fun aTagWithoutAMessageSearchesThePaymentsCarryingIt() = runTest(dispatcher) {
        val model = viewModel()
        model.onIntent(Intent.HitTapped(SearchHit(SearchKind.TAG, "t1", "trip", "")))
        assertEquals("trip", model.state.value.query)
        assertEquals(SearchScope.PAYMENTS, model.state.value.scope)
        assertEquals(listOf("trip"), model.state.value.recents)
    }

    @Test fun aHitOpensAndKeepsWhatWasTyped() = runTest(dispatcher) {
        val model = viewModel()
        model.onIntent(Intent.QueryChanged("theme"))
        settle()
        val hit = SearchHit(SearchKind.ACCOUNT, "a1", "HDFC", "")
        model.onIntent(Intent.HitTapped(hit))
        runCurrent()
        assertEquals(Effect.Open(hit), model.effects.first())
        assertEquals(listOf("theme"), store.saved)
    }

    @Test fun aShortcutOpensThatPage() = runTest(dispatcher) {
        val model = viewModel()
        model.onIntent(Intent.JumpTapped("bills"))
        runCurrent()
        val effect = model.effects.first() as Effect.Open
        assertEquals(SearchKind.PAGE, effect.hit.kind)
        assertEquals("bills", effect.hit.id)
    }

    @Test fun openingAgainStartsFromAnEmptyField() = runTest(dispatcher) {
        val model = viewModel()
        model.onIntent(Intent.SourcesChanged(SearchSources(developerMode = true), model.state.value.cycle))
        model.onIntent(Intent.QueryChanged("theme"))
        settle()
        model.onIntent(Intent.Opened)
        val state = model.state.value
        assertEquals("", state.query)
        assertEquals(SearchScope.ALL, state.scope)
        assertTrue(state.results.isEmpty)
        assertTrue("what can be searched is kept", state.sources.developerMode)
    }

    @Test fun anAskedFilterIsReadFromTheQuery() {
        val model = viewModel()
        model.onIntent(Intent.QueryChanged("swiggy last month"))
        val state = model.state.value
        assertTrue(state.parsed.hasFilters)
        assertEquals(listOf("swiggy"), state.words)
    }
}
