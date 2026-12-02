package com.zyke.message.domain.phone.incall

/**
 * The numbers people call in an emergency in the places this app is used, so the call screen can say "Emergency call" plainly.
 *
 * **Informational only, never gating.** Nothing in Zyke blocks, delays, rewrites or redirects a call to any number, an emergency one
 * least of all: the keypad passes the typed digits to the phone's call service untouched and the phone decides what is an emergency
 * call (it knows the SIM's country and the network). This list is not that decision and must never feed one; `InCallPolicyTest` pins
 * that it is read only by the screen's label. A number written with a plus, a star or a hash is a normal number or a service code.
 */
object EmergencyNumbers {
    const val LABEL = "Emergency call"

    private val known = setOf("112", "911", "999", "000", "100", "101", "102", "108", "110", "118", "119", "122")

    /** The numbers the label is shown for. */
    val all: Set<String> get() = known

    /** True when [raw], ignoring spaces, dashes and brackets, is exactly one of [all]. */
    fun isEmergency(raw: String): Boolean {
        val cleaned = raw.filterNot { it.isWhitespace() || it in SEPARATORS }
        return cleaned.isNotEmpty() && cleaned.all { it.isDigit() } && cleaned in known
    }

    private const val SEPARATORS = "-().,"
}
