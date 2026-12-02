package com.zyke.message.presentation.phone

import com.zyke.message.domain.contacts.ContactSummary
import com.zyke.message.domain.dialer.DialNumber
import com.zyke.message.domain.phone.CallLogEntry
import com.zyke.message.domain.phone.PhoneT9
import com.zyke.message.domain.suite.SuiteLinks
import com.zyke.message.presentation.phone.PhoneContract.State

/** The heading a group of the keypad's list sits under. */
internal enum class PadSection(val title: String) { SUGGESTED("Suggested"), RECENTS("Recents"), MATCHING("Matching") }

/**
 * One row of the keypad's list: a person or a number, the calls behind it (for the menu) and when it was last called, if it was. A row with a
 * [name] reads name over number; a number that is nobody's reads number over "Unknown" or the time of the last call, never the number twice.
 */
internal data class PadSuggestion(
    val number: String,
    val name: String?,
    val contact: ContactSummary?,
    val section: PadSection,
    val entries: List<CallLogEntry> = emptyList(),
    val lastCallMillis: Long? = null
) {
    /** The number as the person reads it (`+91 87789 48123`). */
    val shown: String get() = DialNumber.display(number, "")

    /** The first line: the name, else the number. */
    val title: String get() = name ?: shown
}

/**
 * What the keypad's list shows, in order. Nothing typed: Suggested (the favourites, then the often-called numbers) and Recents (the recent calls).
 * Typing: Matching, the contacts the dial pad's own matching picked (`State.suggestions`), then the recent calls whose number holds the digits.
 * A number appears once, and so does a person (a contact with two numbers is one row).
 */
internal object PadSuggestions {
    private const val LIMIT = 30

    /** Calls taken before the people and repeated numbers are removed, so the list still fills. */
    private const val CALL_HEADROOM = 3

    fun of(state: State): List<PadSuggestion> {
        val digits = state.pad.digits.filter { it.isDigit() }
        val typed = digits.isNotEmpty()
        val top = if (typed) PadSection.MATCHING else PadSection.SUGGESTED
        val past = if (typed) PadSection.MATCHING else PadSection.RECENTS
        val people = (if (typed) state.suggestions else state.favourites).mapNotNull { contact ->
            contact.primaryNumber?.let { PadSuggestion(it, contact.displayName, contact, top) }
        }
        val often = if (typed) emptyList() else state.frequent.map { PadSuggestion(it.number, it.name, it.contact, top) }
        // A sequence stops at the first screenful of matches, so typing on a log of thousands of calls does not walk all of them.
        val calls = state.recents.days.asSequence().flatMap { it.groups.asSequence() }
            .filter { group -> group.callable && (!typed || group.number.filter { it.isDigit() }.contains(digits)) }
            .map { group ->
                val contact = SuiteLinks.numberKey(group.number)?.let { state.recents.contacts[it] }
                PadSuggestion(group.number, contact?.displayName ?: group.name, contact, past, group.entries, group.latest.dateMillis)
            }
            .take(LIMIT * CALL_HEADROOM).toList()
        return once(people + often + calls).take(LIMIT)
    }

    /** Each person once (a contact with two numbers is one row) and each number once, however it is written; the first row of either wins. */
    private fun once(rows: List<PadSuggestion>): List<PadSuggestion> {
        val people = HashSet<Long>()
        val numbers = HashSet<String>()
        return rows.filter { row ->
            val key = SuiteLinks.numberKey(row.number) ?: row.number
            val newPerson = row.contact?.let { people.add(it.id) } ?: true
            val newNumber = numbers.add(key)
            newPerson && newNumber
        }
    }

    /** The part of [name] the typed [digits] spell on the keypad (T9), to show it in bold; null when nothing is typed or it does not match. */
    fun nameRange(name: String, digits: String): IntRange? = PhoneT9.typedDigits(digits)?.let { PhoneT9.matchRange(name, it) }

    /** The part of [number] (as written, spaces and all) that holds the typed [digits], to show it in bold; null when it does not. */
    fun matchRange(number: String, digits: String): IntRange? {
        val want = digits.filter { it.isDigit() }
        if (want.isEmpty()) return null
        val positions = number.indices.filter { number[it].isDigit() }
        val at = positions.joinToString("") { number[it].toString() }.indexOf(want)
        return if (at < 0) null else positions[at]..positions[at + want.length - 1]
    }
}
