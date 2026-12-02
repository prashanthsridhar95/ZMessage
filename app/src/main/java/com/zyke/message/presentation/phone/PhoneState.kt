package com.zyke.message.presentation.phone

import com.zyke.message.domain.contacts.ContactSummary
import com.zyke.message.domain.phone.CallBacks
import com.zyke.message.domain.phone.CallLogEntry
import com.zyke.message.domain.phone.CallType
import com.zyke.message.domain.phone.FrequentNumbers
import com.zyke.message.domain.phone.RecentCalls
import com.zyke.message.domain.suite.SuiteLinks
import com.zyke.message.presentation.phone.PhoneContract.Dialog
import com.zyke.message.presentation.phone.PhoneContract.Frequent
import com.zyke.message.presentation.phone.PhoneContract.State
import java.time.ZoneId

/** The pure reducers behind [PhoneViewModel]: everything the lists show is worked out here from the call log, so it is tested without Android. */
internal object PhoneState {
    private const val SEARCH_CALLS = 8

    /** What a person is called: the saved contact's name, else nothing (the call log's cached name is used by [RecentCalls]). */
    private fun names(contacts: Map<String, ContactSummary>): Map<String, String> = contacts.mapValues { it.value.displayName }

    /** The whole screen state rebuilt from the call log [entries], the contacts behind its numbers and the clock. */
    fun withLog(state: State, entries: List<CallLogEntry>, contacts: Map<String, ContactSummary>, now: Long, zone: ZoneId): State {
        val live = entries.filter { it.id !in state.pendingDelete }
        val names = names(contacts)
        val recents = state.recents
        val shown = RecentCalls.filter(recents.filter.apply(live), recents.query, names)
        val days = RecentCalls.group(shown, now, zone, contactNames = names)
        val search = searchCalls(live, state.searchQuery, names, now, zone)
        val favouriteKeys = state.favourites.mapNotNull { it.primaryNumber }.mapNotNull { SuiteLinks.numberKey(it) }.toSet()
        val frequent = FrequentNumbers.top(live).filter { SuiteLinks.numberKey(it.number) !in favouriteKeys }.map {
            Frequent(it.number, SuiteLinks.numberKey(it.number)?.let { key -> names[key] } ?: it.name, it.count,
                contacts[SuiteLinks.numberKey(it.number)])
        }
        return state.copy(
            recents = recents.copy(
                loaded = true, days = days, badge = RecentCalls.missedBadge(live), contacts = contacts,
                missed = live.count { it.type == CallType.MISSED }, total = live.size
            ),
            frequent = frequent,
            callBacks = CallBacks.pending(live, state.dismissedCallBacks, now),
            searchCalls = search,
            dialog = refreshed(state.dialog, live, names)
        )
    }

    private fun searchCalls(live: List<CallLogEntry>, query: String, names: Map<String, String>, now: Long, zone: ZoneId) =
        if (query.isBlank()) emptyList()
        else RecentCalls.group(RecentCalls.filter(live, query, names), now, zone,
            contactNames = names).flatMap { it.groups }.take(SEARCH_CALLS)

    /** An open history shows the live log, so a delete is seen at once. */
    private fun refreshed(dialog: Dialog?, live: List<CallLogEntry>, names: Map<String, String>): Dialog? {
        if (dialog !is Dialog.History) return dialog
        val target = dialog.target
        val mine = live.filter { it.number == target.number || SuiteLinks.sameNumber(it.number, target.number) }
        val name = target.name ?: SuiteLinks.numberKey(target.number)?.let { names[it] }
        return Dialog.History(target.copy(name = name, entries = mine))
    }
}
