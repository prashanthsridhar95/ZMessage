package com.zyke.message.domain.markets

/**
 * Shortens the long legal names a quote service sends ("Anthropic, PBC Class A Common Stock") to the name people use
 * ("Anthropic"), so a row rarely needs an ellipsis. Pure and deterministic; it never returns a name shorter than 3 letters
 * and leaves a name alone when stripping would empty it.
 */
object StockNames {
    private const val MIN_LENGTH = 3
    private const val MAX_PASSES = 6

    // Longest first; each one is matched at the very end of the name, after a comma or space, with an optional full stop.
    private val SUFFIXES: List<Regex> = listOf(
        "class [a-c] (common stock|ordinary shares|shares)",
        "class [a-c]",
        "common stock",
        "ordinary shares",
        "technologies,? inc",
        "technologies",
        "corporation",
        "incorporated",
        "pbc",
        "inc",
        "corp",
        "limited",
        "ltd"
    ).map { Regex("[,\\s]+(?:$it)\\.?$", RegexOption.IGNORE_CASE) }

    fun short(name: String): String {
        var current = name.trim()
        for (pass in 0 until MAX_PASSES) {
            val next = SUFFIXES.fold(current) { acc, suffix -> trimmed(acc.replace(suffix, "")) }
            if (next.length < MIN_LENGTH || next == current) break
            current = next
        }
        return current
    }

    private fun trimmed(text: String): String = text.trim().trimEnd(',', '.', ' ')
}
