package com.zyke.message.domain.phone

import com.zyke.message.domain.suite.SuiteLinks
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * The call-back cards the person put away, remembered for good. For each number (by `SuiteLinks.numberKey`, so every spelling of it is one
 * key) it holds the time of the newest missed call that was dismissed. The rule: a number's card stays away while its newest missed call is
 * that one or older, and returns only when a NEWER missed call from the same number arrives. Entries older than [MAX_AGE_MILLIS] are
 * forgotten (a miss that old is no longer shown anyway), so the store stays small. Pure: tested without a phone.
 */
data class DismissedCallBacks(val newest: Map<String, Long> = emptyMap()) {
    /** Whether the card for a miss of [number] at [newestMillis] stays hidden. */
    fun hides(number: String, newestMillis: Long): Boolean {
        val key = SuiteLinks.numberKey(number) ?: return false
        return newest[key]?.let { newestMillis <= it } == true
    }

    /** The time recorded for [number] (to restore on Undo), or null when it was never dismissed. */
    fun timeFor(number: String): Long? = SuiteLinks.numberKey(number)?.let { newest[it] }

    /** [number]'s card put away up to [newestMillis]; entries older than 60 days before [now] are dropped, the newest [MAX_ENTRIES] kept. */
    fun dismiss(number: String, newestMillis: Long, now: Long): DismissedCallBacks {
        val key = SuiteLinks.numberKey(number) ?: return this
        val kept = maxOf(newestMillis, newest[key] ?: 0L)
        return DismissedCallBacks(newest + (key to kept)).pruned(now)
    }

    /** Undo: [number] is back to what it was before the dismissal ([previous] null means it was not dismissed at all). */
    fun restore(number: String, previous: Long?): DismissedCallBacks {
        val key = SuiteLinks.numberKey(number) ?: return this
        return DismissedCallBacks(if (previous == null) newest - key else newest + (key to previous))
    }

    /** Without the entries older than [MAX_AGE_MILLIS] before [now], and at most [MAX_ENTRIES] of the newest. */
    fun pruned(now: Long): DismissedCallBacks {
        val fresh = newest.filterValues { now - it <= MAX_AGE_MILLIS }
        val capped = if (fresh.size <= MAX_ENTRIES) fresh else fresh.entries.sortedByDescending { it.value }.take(MAX_ENTRIES)
            .associate { it.key to it.value }
        return if (capped.size == newest.size) this else DismissedCallBacks(capped)
    }

    companion object {
        const val MAX_AGE_MILLIS = 60L * 24 * 60 * 60 * 1000
        const val MAX_ENTRIES = 200
    }
}

/**
 * Where the dismissed call-backs are kept. Implemented in `data/phone` (a private preferences file that is excluded from every backup and
 * removed by "Delete all my data"); [NoCallBackDismissals] and [InMemoryCallBackDismissals] are the null object and the test double.
 */
interface CallBackDismissals {
    val dismissed: StateFlow<DismissedCallBacks>

    fun update(change: (DismissedCallBacks) -> DismissedCallBacks)
}

object NoCallBackDismissals : CallBackDismissals {
    override val dismissed: StateFlow<DismissedCallBacks> = MutableStateFlow(DismissedCallBacks())
    override fun update(change: (DismissedCallBacks) -> DismissedCallBacks) = Unit
}

class InMemoryCallBackDismissals(initial: DismissedCallBacks = DismissedCallBacks()) : CallBackDismissals {
    private val state = MutableStateFlow(initial)
    override val dismissed: StateFlow<DismissedCallBacks> get() = state
    override fun update(change: (DismissedCallBacks) -> DismissedCallBacks) { state.value = change(state.value) }
}
