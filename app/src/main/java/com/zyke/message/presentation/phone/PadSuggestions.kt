package com.zyke.message.presentation.phone

import com.zyke.message.domain.contacts.ContactSummary
import com.zyke.message.domain.phone.CallFormat
import com.zyke.message.domain.phone.CallLogEntry
import com.zyke.message.domain.suite.SuiteLinks
import com.zyke.message.presentation.phone.PhoneContract.State

/** One row of the keypad's list: a person or number, what to call it, the quiet line under it and the calls behind it (for the menu). */
internal data class PadSuggestion(
    val number: String,
    val title: String,
    val line: String,
    val contact: ContactSummary?,
    val entries: List<CallLogEntry> = emptyList()
) {
    /** The name to say and to show on the avatar: none for a number that is nobody's. */
    val name: String? get() = contact?.displayName ?: title.takeIf { it != number }
}

/**
 * What the keypad's list shows, in order. Nothing typed: the favourites, the often-called numbers, then the recent calls. Typing: the contacts
 * the dial pad's own matching picked (`State.suggestions`), then the recent calls whose number holds the digits. A number appears once.
 */
internal object PadSuggestions {
    private const val LIMIT = 30

    fun of(state: State): List<PadSuggestion> {
        val digits = state.pad.digits.filter { it.isDigit() }
        val typed = digits.isNotEmpty()
        val people = (if (typed) state.suggestions else state.favourites).mapNotNull { contact ->
            contact.primaryNumber?.let { PadSuggestion(it, contact.displayName, it, contact) }
        }
        val often = if (typed) emptyList() else state.frequent.map { PadSuggestion(it.number, it.name ?: it.number, it.number, it.contact) }
        val calls = state.recents.days.flatMap { it.groups }
            .filter { group -> group.callable && (!typed || group.number.filter { it.isDigit() }.contains(digits)) }
            .map { group ->
                val contact = SuiteLinks.numberKey(group.number)?.let { state.recents.contacts[it] }
                PadSuggestion(
                    group.number, contact?.displayName ?: group.name ?: group.number,
                    CallFormat.typeLabel(group.latest.type) + " · " + group.number, contact, group.entries
                )
            }
        return (people + often + calls).distinctBy { SuiteLinks.numberKey(it.number) ?: it.number }.take(LIMIT)
    }
}
