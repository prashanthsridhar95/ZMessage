package com.zyke.message.domain.dialer

/**
 * Turns what was typed on the dial pad (or pasted) into the one form WhatsApp's `wa.me` link takes: the full international number
 * as digits only, with no plus, spaces, dashes or leading zeros (`919876543210`). Pure text work; nothing here touches the phone,
 * and nothing is logged or stored.
 *
 * The rules, in the order they apply to a typed number:
 *  1. Anything from the first `*`, `#`, `;` or `,` on is an extension or a pause and is ignored (a paste also drops ` x123` and ` ext. 12`).
 *  2. A leading `+` means the number already carries its country code: the chosen country is not added. So does a leading `00`.
 *  3. Otherwise it is a national number: leading zeros (the trunk prefix) are dropped and the chosen country's code goes in front,
 *     unless the digits already start with that code and are long enough to be a whole international number. Italy is the
 *     exception: its leading zero belongs to the number and stays.
 *  4. A `(0)` written after a known country code (`+44 (0) 7911 ...`) is dropped, again except for Italy.
 *  5. The result must be 7 to 15 digits (E.164's longest), with at least [MIN_NATIONAL_DIGITS] digits after the country code, else it is
 *     not plausible and there is nothing to open.
 */
object DialNumber {
    const val MIN_DIGITS = 7
    const val MAX_DIGITS = 15

    /** A number with fewer digits than this after its country code cannot be a subscriber number. */
    const val MIN_NATIONAL_DIGITS = 6

    /** The most characters the pad accepts, so a long press on a key cannot grow the number without end. */
    const val MAX_TYPED = 24

    /** The shortest whole international number that is taken as already having the chosen country's code. */
    private const val MIN_FULL_INTERNATIONAL = 11

    private const val PLUS = '+'
    private val extensionMarks = charArrayOf('*', '#', ';', ',')

    /** What a paste keeps: the number part of a text, without an extension tail. Digits (any script) and one leading plus. */
    fun fromPaste(text: String): String {
        val trimmed = text.trim().take(MAX_PASTE_SCAN)
        val withoutExtension = EXTENSION_TAIL.replace(trimmed, "")
        val builder = StringBuilder()
        for (ch in withoutExtension) {
            val digit = ch.digitToIntOrNull()
            when {
                digit != null -> builder.append(('0' + digit))
                ch == PLUS && builder.isEmpty() -> builder.append(PLUS)
            }
            if (builder.length >= MAX_TYPED) break
        }
        return builder.toString()
    }

    /** The part of [typed] that is the number itself: everything before an extension mark. */
    fun numberPart(typed: String): String {
        val cut = typed.indexOfAny(extensionMarks)
        return if (cut < 0) typed else typed.substring(0, cut)
    }

    /**
     * The international digits to put after `https://wa.me/`, or null when what was typed is not (yet) a plausible number.
     * [countryCode] is the chosen country's calling code, digits only.
     */
    fun international(typed: String, countryCode: String): String? {
        val digits = internationalDigits(typed, countryCode)
        return digits?.takeIf { isPlausible(it) }
    }

    /** Whether [international] digits could be a phone number: 7 to 15 digits and at least a few after a known country code. */
    fun isPlausible(digits: String): Boolean {
        if (digits.length < MIN_DIGITS || digits.length > MAX_DIGITS) return false
        if (digits.any { it !in '0'..'9' } || digits.first() == '0') return false
        val country = CallingCodes.matchPrefix(digits) ?: return true
        return digits.length - country.code.length >= MIN_NATIONAL_DIGITS
    }

    /** The link WhatsApp opens a chat from. [digits] must come from [international]. */
    fun chatUri(digits: String): String = "https://wa.me/$digits"

    /**
     * The number as shown in the pad's display: grouped for reading, with the country code split off when the person typed a plus
     * (`+91 98765 43210`), and any extension typed after it just as it was typed.
     */
    fun display(typed: String, countryCode: String): String {
        if (typed.isEmpty()) return ""
        val number = numberPart(typed)
        val tail = typed.substring(number.length)
        val shown = if (number.startsWith(PLUS)) groupInternational(number.drop(1)).let { "$PLUS$it" } else group(number, countryCode)
        return shown + tail
    }

    /** What a screen reader should say for [display]: each digit on its own, so `98765` is not read as a number. */
    fun spoken(display: String): String {
        if (display.isEmpty()) return "No number yet"
        return display.mapNotNull { ch ->
            when {
                ch.isDigit() -> ch.toString()
                ch == PLUS -> "plus"
                ch == '*' -> "star"
                ch == '#' -> "hash"
                ch == ' ' -> null
                else -> ch.toString()
            }
        }.joinToString(", ")
    }

    // ---- the work

    private fun internationalDigits(typed: String, countryCode: String): String? {
        val number = numberPart(typed)
        val digits = number.filter { it in '0'..'9' }
        if (digits.isEmpty()) return null
        val explicitCountry = number.startsWith(PLUS)
        val doubleZero = !explicitCountry && digits.startsWith("00")
        val full = when {
            explicitCountry -> digits
            doubleZero -> digits.trimStart('0')
            else -> national(if (countryCode == ITALY) digits else digits.trimStart('0'), countryCode)
        }
        if (full.isEmpty()) return null
        return dropTrunkZero(full)
    }

    private fun national(significant: String, countryCode: String): String {
        if (significant.isEmpty()) return ""
        val alreadyFull = countryCode.isNotEmpty() && significant.startsWith(countryCode) &&
            significant.length >= MIN_FULL_INTERNATIONAL && significant.length <= MAX_DIGITS
        return if (alreadyFull) significant else countryCode + significant
    }

    /** `44 0 7911 ...` written with the optional trunk zero after the country code: the zero is not part of the number. */
    private fun dropTrunkZero(full: String): String {
        val country = CallingCodes.matchPrefix(full) ?: return full
        if (country.code == ITALY) return full
        val rest = full.substring(country.code.length)
        return if (rest.startsWith('0')) country.code + rest.trimStart('0') else full
    }

    private fun groupInternational(digits: String): String {
        val country = CallingCodes.matchPrefix(digits) ?: return group(digits, "")
        val rest = digits.substring(country.code.length)
        return if (rest.isEmpty()) country.code else country.code + " " + group(rest, country.code)
    }

    /** Spaces in a run of digits so it reads in pieces: 5 and 5 for India, otherwise threes with the odd digit kept in the last piece. */
    private fun group(digits: String, countryCode: String): String {
        if (digits.length <= SHORTEST_GROUPED) return digits
        if (countryCode == INDIA) return if (digits.length > INDIA_BLOCK) digits.take(INDIA_BLOCK) + " " + digits.drop(INDIA_BLOCK) else digits
        val pieces = digits.chunked(DEFAULT_BLOCK).toMutableList()
        if (pieces.size > 1 && pieces.last().length == 1) {
            val last = pieces.removeAt(pieces.size - 1)
            pieces[pieces.size - 1] = pieces.last() + last
        }
        return pieces.joinToString(" ")
    }

    private const val INDIA = "91"
    private const val ITALY = "39"
    private const val INDIA_BLOCK = 5
    private const val DEFAULT_BLOCK = 3
    private const val SHORTEST_GROUPED = 4
    private const val MAX_PASTE_SCAN = 200

    /** ` x123`, ` ext. 12`, ` extension 4` after a digit, bracket or space; or a `;` / `,` pause and everything after it. */
    private val EXTENSION_TAIL = Regex("(?is)(?<=[\\d)\\s])\\s*(?:ext\\.?|extension|x)\\s*\\d+.*$|[;,].*$")
}
