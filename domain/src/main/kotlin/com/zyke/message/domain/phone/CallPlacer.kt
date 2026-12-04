package com.zyke.message.domain.phone

import com.zyke.message.domain.suite.SuiteLinks

/** How far a call can be placed from here. */
enum class CallCapability {
    /** The call starts at once (the call permission is granted and the phone can call). */
    DIRECT,

    /** The dial pad opens with the number filled in; the person presses call (no permission, or a phone that cannot call at once). */
    DIAL_PAD,

    /** Nothing can place a call (a tablet or a phone without telephony, and no dialer app). */
    NONE
}

/** What [CallPlacer.place] did. */
enum class PlaceCallResult { PLACED, OPENED_DIAL_PAD, INVALID_NUMBER, NOT_AVAILABLE }

/**
 * Places a call. Implemented in `data/phone` with `TelecomManager.placeCall` when CALL_PHONE is granted and `ACTION_DIAL` otherwise. Never
 * called by anything but a tap. The rule for which one is [CallPlacerRules].
 */
interface CallPlacer {
    fun capability(): CallCapability

    /** Places a call to [number] (any spelling; it is normalised) and says how. */
    fun place(number: String): PlaceCallResult

    /** Places a call to [number] on the SIM with [simId] ([CallSim.id]); null, or a SIM no longer there, leaves the choice to the phone. */
    fun place(number: String, simId: String?): PlaceCallResult = place(number)

    /** The SIMs that can place a call, in the phone's order; empty without the permission to list them or with one SIM's worth of nothing. */
    fun sims(): List<CallSim> = emptyList()
}

object NoCallPlacer : CallPlacer {
    override fun capability(): CallCapability = CallCapability.NONE
    override fun place(number: String): PlaceCallResult = PlaceCallResult.NOT_AVAILABLE
}

/** The decisions an implementation of [CallPlacer] makes, kept pure so they are tested. */
object CallPlacerRules {
    fun capability(canCallDirectly: Boolean, hasDialer: Boolean): CallCapability = when {
        canCallDirectly -> CallCapability.DIRECT
        hasDialer -> CallCapability.DIAL_PAD
        else -> CallCapability.NONE
    }

    /** The normalised number to call for [raw] (or a service code as typed), or null when it is not a number. */
    fun numberFor(raw: String): String? {
        val code = raw.trim()
        // A service code typed on the pad (*#06#, *123#) is dialled exactly as typed; every other number is normalised.
        if (isServiceCode(code)) return code
        // One or two digits are dialled as typed: a short number can be an emergency number somewhere, and nothing here decides that.
        if (code.length in 1..MAX_SHORT_DIGITS && code.all { it.isDigit() }) return code
        return SuiteLinks.normalizeNumber(raw)
    }

    private const val MAX_SHORT_DIGITS = 2

    private fun isServiceCode(code: String): Boolean =
        code.length >= 2 && code.any { it == '*' || it == '#' } && code.all { it.isDigit() || it in DIAL_CODE_MARKS }

    private const val DIAL_CODE_MARKS = "+*#"

    fun resultFor(capability: CallCapability): PlaceCallResult = when (capability) {
        CallCapability.DIRECT -> PlaceCallResult.PLACED
        CallCapability.DIAL_PAD -> PlaceCallResult.OPENED_DIAL_PAD
        CallCapability.NONE -> PlaceCallResult.NOT_AVAILABLE
    }
}
