package com.zyke.message.domain.contacts

import com.zyke.message.domain.suite.SuiteLinks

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

    /**
     * The phones of a contact with each number once. Two spellings of one number ("+91 90036 13030" and "+919003613030") are one number
     * ([SuiteLinks.numberKey]); the one marked primary is the spelling that stays (else the first), it stays where the first of them was,
     * and it is primary when any of them was. Text that is not a number (a short code with letters) is compared as written, ignoring case.
     */
    fun distinctPhones(phones: List<ContactPhone>): List<ContactPhone> {
        val groups = LinkedHashMap<String, MutableList<ContactPhone>>()
        phones.forEach { phone -> groups.getOrPut(phoneKey(phone.number)) { mutableListOf() }.add(phone) }
        return groups.values.map { group ->
            (group.firstOrNull { it.primary } ?: group.first()).copy(primary = group.any { it.primary })
        }
    }

    private fun phoneKey(number: String): String = SuiteLinks.numberKey(number) ?: number.filter { it.isLetterOrDigit() }.lowercase()

    /**
     * Where a contact is saved, for the "Saved in" row: the accounts a person recognises (Google, SIM, the phone itself) in [SavedIn.shown] and
     * the sync accounts of other apps (WhatsApp, 3CX, Meet) in [SavedIn.others], each name once and in the order given. A contact with no
     * account is "On this phone". When only other apps hold the contact they are shown, so the row is never empty.
     */
    fun savedIn(accounts: List<ContactAccount>): SavedIn {
        val distinct = accounts.distinctBy { it.title }
        if (distinct.isEmpty()) return SavedIn(listOf(ON_THIS_PHONE), emptyList())
        val (known, apps) = distinct.partition { it.kind != AccountKind.OTHER }
        return if (known.isEmpty()) SavedIn(apps.map { it.title }, emptyList()) else SavedIn(known.map { it.title }, apps.map { it.title })
    }

    /** What the "Saved in" row shows ([shown]) and what hides behind its disclosure ([others]). */
    data class SavedIn(val shown: List<String>, val others: List<String>) {
        val hasOthers: Boolean get() = others.isNotEmpty()
    }

    private const val ON_THIS_PHONE = "On this phone"
    private const val HASH_MULTIPLIER = 31
    private const val HASH_MASK = 0x7FFFFFFF
}
