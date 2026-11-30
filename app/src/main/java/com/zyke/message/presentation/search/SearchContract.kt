package com.zyke.message.presentation.search

import com.zyke.message.domain.cycle.CycleRule
import com.zyke.message.domain.search.GlobalSearch
import com.zyke.message.domain.search.ParsedSearch
import com.zyke.message.domain.search.RecentSearches
import com.zyke.message.domain.search.SearchHit
import com.zyke.message.domain.search.SearchKind
import com.zyke.message.domain.search.SearchQueryParser
import com.zyke.message.domain.search.SearchResults
import com.zyke.message.domain.search.SearchScope
import com.zyke.message.domain.search.SearchSources
import java.time.LocalDate
import java.time.ZoneId

/**
 * The search page: what is typed, the scope, the results found for it, the person's recent searches and which stage the page
 * is in. The page draws [State] and sends [Intent]s; [SearchViewModel] finds the results off the main thread.
 */
object SearchContract {
    /** How many hits a group shows before "See all". */
    const val COLLAPSED_LIMIT = 4

    /** What the empty-result page suggests trying. */
    val TIPS = listOf("swiggy last month", "food this month", ">5000", "salary under 2k", "5000", "settings")

    /** Which of the page's five states is showing; they crossfade into one another. */
    enum class Stage { IDLE, LOADING, RESULTS, EMPTY, ERROR }

    /** One thing in the page's list. [type] lets the list reuse the layouts of rows of the same shape. */
    sealed interface Item {
        val key: String
        val type: Int

        data class Title(val id: String, val text: String, val count: Int? = null, val action: String? = null) : Item {
            override val key get() = "title-$id"
            override val type get() = 0
        }
        data class Recents(val queries: List<String>) : Item {
            override val key get() = "recents"
            override val type get() = 1
        }
        data object Suggestions : Item {
            override val key get() = "suggestions"
            override val type get() = 2
        }
        data object Jump : Item {
            override val key get() = "jump"
            override val type get() = 3
        }
        data class Hit(val hit: SearchHit) : Item {
            override val key get() = "${hit.kind.name}-${hit.id}"
            override val type get() = if (hit.kind == SearchKind.MESSAGE || hit.kind == SearchKind.HAND_MADE) 4 else 5
        }
        data class More(val kind: SearchKind, val total: Int, val expanded: Boolean) : Item {
            override val key get() = "more-${kind.name}"
            override val type get() = 6
        }
        data class Empty(val query: String) : Item {
            override val key get() = "empty"
            override val type get() = 7
        }
        data class Tip(val text: String) : Item {
            override val key get() = "tip-$text"
            override val type get() = 8
        }
    }

    data class State(
        val today: LocalDate,
        val zone: ZoneId,
        val query: String = "",
        val scope: SearchScope = SearchScope.ALL,
        /** Kinds the person asked to see all of. */
        val expanded: Set<SearchKind> = emptySet(),
        val recents: List<String> = emptyList(),
        val results: SearchResults = SearchResults.EMPTY,
        /** The query the results on show were found for, so "no matches" is never claimed for a query still being searched. */
        val resultsFor: String = "",
        val failed: Boolean = false,
        /** The search has taken long enough that the skeleton may show; a quick one never flashes it. */
        val slow: Boolean = false,
        /** What can be searched: the lists the app already holds. */
        val sources: SearchSources = SearchSources(),
        /** The person's money cycle, for the "Ask your money" row. */
        val cycle: CycleRule = CycleRule.CALENDAR,
        /** The typed query read as words and filters (dates, amounts, a category). */
        val parsed: ParsedSearch = SearchQueryParser.parse("", today)
    ) {
        /** The words of the query that are not filters, for drawing them bold in a result. */
        val words: List<String> get() = parsed.text.split(' ').filter { it.isNotEmpty() }

        /** A search for what is typed has not finished yet. */
        val pending: Boolean get() = query.isNotBlank() && resultsFor != query

        val stage: Stage
            get() = when {
                query.isBlank() -> Stage.IDLE
                failed && !pending -> Stage.ERROR
                pending && slow && results.isEmpty -> Stage.LOADING
                results.isEmpty && !pending -> Stage.EMPTY
                results.isEmpty -> Stage.IDLE
                else -> Stage.RESULTS
            }
    }

    sealed interface Intent {
        /** The page opened: a fresh query, scope and results (the recents are read again). */
        data object Opened : Intent
        data class SourcesChanged(val sources: SearchSources, val cycle: CycleRule) : Intent
        data class QueryChanged(val query: String) : Intent
        data class ScopeChanged(val scope: SearchScope) : Intent
        /** A recent search, suggestion or tip was tapped: search for it and keep it in the recents. */
        data class QueryRun(val query: String) : Intent
        /** The keyboard's Search action: keep [query] in the recents. */
        data class Submitted(val query: String) : Intent
        data class RecentRemoved(val query: String) : Intent
        data object RecentsCleared : Intent
        data class KindToggled(val kind: SearchKind) : Intent
        data class HitTapped(val hit: SearchHit) : Intent
        data class JumpTapped(val pageKey: String) : Intent
        /** A hit offered by the Ask row (not a search result): open it without touching the recents. */
        data class AnswerOpened(val hit: SearchHit) : Intent
        data object RetryTapped : Intent
    }

    sealed interface Effect {
        /** Leave the search and show [hit] where it lives. */
        data class Open(val hit: SearchHit) : Effect
    }
}

/** Types [query]: the groups folded open go back to their short form and the query is read again as words and filters. */
internal fun SearchContract.State.withQuery(query: String): SearchContract.State =
    copy(query = query, expanded = emptySet(), parsed = SearchQueryParser.parse(query, today))

internal fun SearchContract.State.withScope(scope: SearchScope): SearchContract.State = copy(scope = scope, expanded = emptySet())

/** Keeps [query] among the recents (newest first, no repeats, too-short ones dropped). */
internal fun SearchContract.State.committed(query: String): SearchContract.State = copy(recents = RecentSearches.add(recents, query))

internal fun SearchContract.State.toggled(kind: SearchKind): SearchContract.State =
    copy(expanded = if (kind in expanded) expanded - kind else expanded + kind)

/** The flat list the page shows: recents, suggestions and shortcuts when nothing is typed, else the grouped results. */
internal fun SearchContract.State.items(): List<SearchContract.Item> {
    val list = mutableListOf<SearchContract.Item>()
    if (query.isBlank()) {
        if (recents.isNotEmpty()) {
            list.add(SearchContract.Item.Title("recent", "Recent", action = "Clear all"))
            list.add(SearchContract.Item.Recents(recents))
        }
        list.add(SearchContract.Item.Title("try", "Try"))
        list.add(SearchContract.Item.Suggestions)
        list.add(SearchContract.Item.Title("jump", "Jump to"))
        list.add(SearchContract.Item.Jump)
        return list
    }
    if (results.isEmpty) {
        // Only once the search for what is typed has finished; until then the previous results (or nothing) stay.
        if (resultsFor == query) {
            list.add(SearchContract.Item.Empty(query.trim()))
            list.add(SearchContract.Item.Title("tips", "Search tips"))
            SearchContract.TIPS.forEach { list.add(SearchContract.Item.Tip(it)) }
        }
        return list
    }
    results.groups.forEach { group ->
        list.add(SearchContract.Item.Title(group.kind.name, group.kind.label, group.total))
        val open = scope != SearchScope.ALL || group.kind in expanded
        val shown = if (open) group.hits else group.hits.take(SearchContract.COLLAPSED_LIMIT)
        shown.forEach { list.add(SearchContract.Item.Hit(it)) }
        if (scope == SearchScope.ALL && group.total > SearchContract.COLLAPSED_LIMIT) {
            list.add(SearchContract.Item.More(group.kind, group.total, group.kind in expanded))
        }
    }
    return list
}

/** How many hits one search fetches. */
internal const val SEARCH_FETCH_LIMIT = 50

/** Runs the search; null when it failed. */
internal fun searchOrNull(state: SearchContract.State): SearchResults? =
    runCatching { GlobalSearch.search(state.query, state.sources, SEARCH_FETCH_LIMIT, state.scope, state.today, state.zone) }.getOrNull()
