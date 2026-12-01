package com.zyke.message.domain.contacts

/** The pure parts of how a contact is drawn: initials, a stable tint, and the A-Z sections of a list. */
object ContactPresentation {
    const val TINT_COUNT = 8
    private const val MAX_INITIALS = 2

    /** One or two capital letters for an avatar without a photo; `#` for a name with no letter in it. */
    fun initials(name: String): String {
        val words = name.split(' ', '-', ',').filter { word -> word.any { it.isLetter() } }
        val letters = when {
            words.isEmpty() -> return "#"
            words.size == 1 -> listOf(words.first())
            else -> listOf(words.first(), words.last())
        }.take(MAX_INITIALS).mapNotNull { word -> word.firstOrNull { it.isLetter() } }
        return letters.joinToString("") { it.uppercaseChar().toString() }
    }

    /** Which of the [TINT_COUNT] tonal colours a contact gets: the same one every time for the same name. */
    fun tintIndex(name: String): Int {
        var hash = 0
        for (ch in name.trim().lowercase()) hash = (hash * HASH_MULTIPLIER + ch.code) and HASH_MASK
        return hash % TINT_COUNT
    }

    /** Contacts grouped under their letter, letters ascending and `#` last, each group in the order given. */
    fun sections(contacts: List<ContactSummary>): List<Pair<Char, List<ContactSummary>>> =
        contacts.groupBy { it.section }.toList().sortedWith(compareBy({ it.first == '#' }, { it.first }))

    /** The name as the person wants it written: "Rao, Asha" is turned round to "Asha Rao" for [NameOrder.GIVEN_FIRST]. */
    fun displayName(name: String, order: NameOrder): String {
        val comma = name.indexOf(',')
        if (comma <= 0) return name
        val family = name.substring(0, comma).trim()
        val given = name.substring(comma + 1).trim()
        return when {
            given.isEmpty() -> family
            order == NameOrder.GIVEN_FIRST -> "$given $family"
            else -> "$family, $given"
        }
    }

    private const val HASH_MULTIPLIER = 31
    private const val HASH_MASK = 0x7FFFFFFF
}
