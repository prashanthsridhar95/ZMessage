package com.zyke.message.presentation.search

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.CreationExtras
import com.zyke.message.domain.search.RecentSearchStore
import com.zyke.message.domain.search.RecentSearches
import com.zyke.message.domain.search.SearchHit
import com.zyke.message.domain.search.SearchKind
import com.zyke.message.domain.search.SearchResults
import com.zyke.message.domain.search.SearchScope
import com.zyke.message.presentation.mvi.MviViewModel
import com.zyke.message.presentation.search.SearchContract.Effect
import com.zyke.message.presentation.search.SearchContract.Intent
import com.zyke.message.presentation.search.SearchContract.State
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The search view model, provided by MainActivity so the page never reaches the container. */
val LocalSearch = staticCompositionLocalOf<SearchViewModel> { error("MainActivity provides the search view model") }

/**
 * Waits for a pause in typing, then searches off the main thread; a newer keystroke cancels the older search. The skeleton only
 * shows when a search is slow. Recent searches are kept through [store].
 */
class SearchViewModel(
    private val store: RecentSearchStore,
    today: LocalDate = LocalDate.now(),
    zone: ZoneId = ZoneId.systemDefault(),
    private val computation: CoroutineDispatcher = Dispatchers.Default,
    private val debounceMs: Long = DEBOUNCE_MS,
    private val slowMs: Long = SLOW_MS
) : MviViewModel<State, Intent, Effect>(State(today = today, zone = zone, recents = store.load())) {
    private var searchJob: Job? = null
    private var slowJob: Job? = null

    override fun handleIntent(intent: Intent) {
        when (intent) {
            Intent.Opened -> {
                searchJob?.cancel()
                slowJob?.cancel()
                val loaded = store.load()
                reduce { State(today = today, zone = zone, recents = loaded, sources = sources, cycle = cycle) }
            }
            is Intent.SourcesChanged -> {
                val now = currentState()
                if (now.sources == intent.sources && now.cycle == intent.cycle) return
                reduce { copy(sources = intent.sources, cycle = intent.cycle) }
                search()
            }
            is Intent.QueryChanged -> {
                reduce { withQuery(intent.query) }
                search()
            }
            is Intent.ScopeChanged -> {
                reduce { withScope(intent.scope) }
                search()
            }
            is Intent.QueryRun -> {
                reduce { withQuery(intent.query) }
                commit(intent.query)
                search()
            }
            is Intent.Submitted -> commit(intent.query)
            is Intent.RecentRemoved -> {
                reduce { copy(recents = RecentSearches.remove(recents, intent.query)) }
                store.save(currentState().recents)
            }
            Intent.RecentsCleared -> {
                reduce { copy(recents = emptyList()) }
                store.save(emptyList())
            }
            is Intent.KindToggled -> reduce { toggled(intent.kind) }
            is Intent.HitTapped -> openHit(intent.hit)
            is Intent.JumpTapped -> emitEffect(Effect.Open(SearchHit(SearchKind.PAGE, intent.pageKey, intent.pageKey, "")))
            is Intent.AnswerOpened -> emitEffect(Effect.Open(intent.hit))
            Intent.RetryTapped -> search()
        }
    }

    /** A tag has no page of its own: it shows the payments carrying it. Anything else is kept in the recents and opened. */
    private fun openHit(hit: SearchHit) {
        if (hit.kind == SearchKind.TAG && hit.messageId == null) {
            reduce { withQuery(hit.title).withScope(SearchScope.PAYMENTS) }
            commit(hit.title)
            search()
        } else {
            commit(currentState().query)
            emitEffect(Effect.Open(hit))
        }
    }

    private fun commit(query: String) {
        val before = currentState().recents
        reduce { committed(query) }
        val after = currentState().recents
        if (after != before) store.save(after)
    }

    /** Finds the results for the query as it is now, after the pause in typing (none when only the sources or the retry asked). */
    private fun search() {
        searchJob?.cancel()
        slowJob?.cancel()
        val asked = currentState()
        if (asked.query.isBlank()) {
            reduce { copy(results = SearchResults.EMPTY, resultsFor = query, failed = false, slow = false) }
            return
        }
        reduce { copy(slow = false) }
        if (asked.pending) {
            slowJob = viewModelScope.launch {
                delay(slowMs)
                reduce { copy(slow = true) }
            }
        }
        val pause = asked.query != asked.resultsFor
        searchJob = viewModelScope.launch {
            if (pause) delay(debounceMs)
            val found = withContext(computation) { searchOrNull(asked) }
            slowJob?.cancel()
            reduce { copy(failed = found == null, results = found ?: SearchResults.EMPTY, resultsFor = asked.query, slow = false) }
        }
    }

    class Factory(private val store: RecentSearchStore) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T = SearchViewModel(store) as T
    }

    companion object {
        const val DEBOUNCE_MS = 120L
        const val SLOW_MS = 250L
    }
}
