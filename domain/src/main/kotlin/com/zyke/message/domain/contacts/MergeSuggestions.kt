package com.zyke.message.domain.contacts

import com.zyke.message.domain.suite.SuiteLinks

/** Why two contacts look alike. */
enum class MergeReason { SAME_NUMBER, SAME_EMAIL, SAME_NAME }

/** Contacts [ids] (at least two, ascending) that probably are one person, and why. */
data class MergeSuggestion(val ids: List<Long>, val reason: MergeReason) {
    init {
        require(ids.size >= 2 && ids == ids.sorted() && ids.distinct().size == ids.size) { "ids" }
    }
}

/** Finds contacts that look like duplicates, from contacts already read. Pure: the repository only supplies the list. */
object MergeSuggestions {
    /**
     * Groups of contacts sharing a phone number (by [SuiteLinks.numberKey]), an email (case ignored) or a full name (case and spacing
     * ignored, two or more words). A contact in a group found by a stronger reason is not offered again for a weaker one.
     */
    fun find(contacts: List<Contact>): List<MergeSuggestion> {
        val used = HashSet<Long>()
        val found = ArrayList<MergeSuggestion>()
        for ((reason, keyOf) in keyings) {
            val groups = contacts.filter { it.id !in used }
                .flatMap { c -> keyOf(c).map { key -> key to c.id } }
                .groupBy({ it.first }, { it.second })
                .values.map { it.distinct().sorted() }.filter { it.size >= 2 }
            for (ids in groups.sortedBy { it.first() }) {
                if (ids.any { it in used }) continue
                used.addAll(ids)
                found += MergeSuggestion(ids, reason)
            }
        }
        return found
    }

    private val keyings: List<Pair<MergeReason, (Contact) -> List<String>>> = listOf(
        MergeReason.SAME_NUMBER to { c -> c.phones.mapNotNull { SuiteLinks.numberKey(it.number) }.distinct() },
        MergeReason.SAME_EMAIL to { c -> c.emails.map { it.address.trim().lowercase() }.filter { it.isNotEmpty() }.distinct() },
        MergeReason.SAME_NAME to { c -> listOfNotNull(nameKey(c)) }
    )

    private fun nameKey(contact: Contact): String? {
        val words = contact.displayName.lowercase().split(' ').filter { it.isNotBlank() }
        return words.takeIf { it.size >= 2 }?.joinToString(" ")
    }
}
