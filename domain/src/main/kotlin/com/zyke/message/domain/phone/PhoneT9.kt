package com.zyke.message.domain.phone

import com.zyke.message.domain.contacts.ContactSummary
import java.text.Normalizer

/**
 * T9 matching for the dial pad: what is typed on the keypad (`2742` for "Asha") finds contacts by name without switching to the keyboard.
 * Pure text work. A name matches when the start of any of its words, or the start of its words run together ("AshaRao": initials and
 * all), spells the typed digits on the keypad. Letters outside the Latin alphabet have no key and are skipped.
 */
object PhoneT9 {
    /** One digit is every contact; two is the first useful narrowing. */
    const val MIN_NAME_DIGITS = 2

    /** Digits typed before a number is looked up by what it contains. */
    const val MIN_NUMBER_DIGITS = 3

    private val keys = mapOf(
        '2' to "abc", '3' to "def", '4' to "ghi", '5' to "jkl", '6' to "mno", '7' to "pqrs", '8' to "tuv", '9' to "wxyz"
    )
    private val keyOf: Map<Char, Char> = keys.flatMap { (digit, letters) -> letters.map { it to digit } }.toMap()
    private val marks = Regex("\\p{M}+")

    /** The typed text as keypad digits only, or null when it is a number with a plus, star or hash (nothing to look up by name). */
    fun typedDigits(typed: String): String? {
        if (typed.any { it == '+' || it == '*' || it == '#' }) return null
        return typed.filter { it.isDigit() }.ifEmpty { null }
    }

    /** [name] spelled on the keypad: letters become their digit, digits stay, everything else (spaces, marks) becomes a space. */
    fun spell(name: String): String {
        val plain = marks.replace(Normalizer.normalize(name.lowercase(), Normalizer.Form.NFD), "")
        return plain.map { ch -> keyOf[ch] ?: if (ch in '0'..'9') ch else ' ' }.joinToString("")
    }

    /** Whether [name] is found by the keypad digits [digits]. */
    fun matchesName(name: String, digits: String): Boolean {
        if (digits.length < MIN_NAME_DIGITS || digits.any { it !in '0'..'9' }) return false
        val words = spell(name).split(' ').filter { it.isNotEmpty() }
        if (words.isEmpty()) return false
        return words.any { it.startsWith(digits) } || words.joinToString("").startsWith(digits)
    }

    /**
     * The part of [name] (as written) that the typed [digits] spell, to show it in bold: the start of the first word that matches, or the start of
     * the words run together. Null when [name] is not found by the digits.
     */
    fun matchRange(name: String, digits: String): IntRange? {
        if (!matchesName(name, digits)) return null
        val spelled = name.map { ch -> spellChar(ch) }
        val wordStarts = spelled.indices.filter { spelled[it] != ' ' && (it == 0 || spelled[it - 1] == ' ') }
        val inWord = wordStarts.firstOrNull { start -> startsWithAt(spelled, start, digits) }
        if (inWord != null) return inWord until inWord + digits.length
        // The words run together ("AshaRao"): the match may cross a space; it ends where the last digit is spelled.
        val letters = spelled.indices.filter { spelled[it] != ' ' }
        val last = letters.getOrNull(digits.length - 1) ?: return null
        return letters.first()..last
    }

    private fun startsWithAt(spelled: List<Char>, start: Int, digits: String): Boolean =
        start + digits.length <= spelled.size && digits.indices.all { spelled[start + it] == digits[it] }

    private fun spellChar(ch: Char): Char {
        val base = marks.replace(Normalizer.normalize(ch.toString().lowercase(), Normalizer.Form.NFD), "")
        val first = base.firstOrNull() ?: return ' '
        return keyOf[first] ?: if (first in '0'..'9') first else ' '
    }

    /** Whether [number] contains [digits] (formatting ignored); needs [MIN_NUMBER_DIGITS] digits. */
    fun matchesNumber(number: String, digits: String): Boolean =
        digits.length >= MIN_NUMBER_DIGITS && number.filter { it.isDigit() }.contains(digits)
}

/** Picks the few contacts shown above the keypad while a number is typed. */
object ContactSuggestions {
    const val DEFAULT_LIMIT = 3

    /**
     * Contacts that match [typed]: by name on the keypad (a name that starts with the digits first, starred contacts first among equals),
     * then by number ([byNumber], from the contacts provider's own search, plus the numbers [all] already shows). No duplicates, at most [limit].
     */
    fun pick(
        all: List<ContactSummary>,
        typed: String,
        byNumber: List<ContactSummary> = emptyList(),
        limit: Int = DEFAULT_LIMIT
    ): List<ContactSummary> {
        val digits = PhoneT9.typedDigits(typed) ?: return emptyList()
        val named = all.filter { PhoneT9.matchesName(it.displayName, digits) }.sortedWith(
            compareByDescending<ContactSummary> { startsWithDigits(it, digits) }
                .thenByDescending { it.starred }.thenBy { it.displayName.lowercase() }
        )
        val inList = all.filter { contact -> contact.primaryNumber?.let { PhoneT9.matchesNumber(it, digits) } == true }
        val numbered = (byNumber + inList)
            .sortedWith(compareByDescending<ContactSummary> { it.starred }.thenBy { it.displayName.lowercase() })
        return (named + numbered).distinctBy { it.id }.take(limit.coerceAtLeast(0))
    }

    private fun startsWithDigits(contact: ContactSummary, digits: String): Boolean =
        PhoneT9.spell(contact.displayName).trim().startsWith(digits)
}
