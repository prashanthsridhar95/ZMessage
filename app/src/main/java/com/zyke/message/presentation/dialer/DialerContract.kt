package com.zyke.message.presentation.dialer

import com.zyke.message.domain.dialer.CallingCountry
import com.zyke.message.domain.dialer.DialNumber
import com.zyke.message.domain.dialer.WhatsAppApp

/**
 * The "Chat on WhatsApp" dial pad: what it shows, what the person can do and the one-shot things it asks the screen to do.
 * Nothing here is ever stored or logged: the number lives in [State.digits] only while the sheet is open.
 */
object DialerContract {

    data class State(
        /** What was typed: digits, a leading plus, and `*` / `#` (which end the number; what follows is an extension and is ignored). */
        val digits: String = "",
        /** The country chip: its calling code goes in front of a national number. */
        val country: CallingCountry,
        /** [digits] grouped for reading, with the country code split off after a plus. */
        val display: String = "",
        /** The number is plausible (7 to 15 digits in international form): "Open WhatsApp" is enabled. */
        val canSubmit: Boolean = false,
        val choosingCountry: Boolean = false,
        /** Both WhatsApp apps are installed and none was chosen yet: the small "Open with" row is shown. */
        val choosingApp: Boolean = false,
        val installed: List<WhatsAppApp> = emptyList()
    )

    sealed interface Intent {
        /** A key of the pad: `0`..`9`, `*` or `#`. */
        data class Digit(val key: Char) : Intent

        /** Long press on 0. */
        data object Plus : Intent
        data object Backspace : Intent

        /** Long press on backspace. */
        data object Clear : Intent

        /** The text of the clipboard, read only because the person tapped Paste. */
        data class Paste(val text: String) : Intent
        data object OpenCountries : Intent
        data object CloseCountries : Intent
        data class PickCountry(val iso: String) : Intent
        data object Submit : Intent
        data class ChooseApp(val app: WhatsAppApp) : Intent
        data object CloseAppChoice : Intent
        data object Dismiss : Intent
    }

    sealed interface Effect {
        /** Open [uri] (an `https://wa.me/` link) in [packageName], or in whatever opens web links when that is null. */
        data class LaunchWhatsApp(val uri: String, val packageName: String?) : Effect
        data object Dismiss : Effect
        data class ShowMessage(val text: String) : Effect
    }
}

// ---- Reducers: pure functions of the state, so they are tested without Android.

internal const val PAD_KEYS = "0123456789*#"

private fun DialerContract.State.withDigits(digits: String): DialerContract.State = copy(
    digits = digits,
    display = DialNumber.display(digits, country.code),
    canSubmit = DialNumber.international(digits, country.code) != null,
    choosingApp = false
)

/** A key of the pad; anything else, and a key past the length limit, changes nothing. */
internal fun DialerContract.State.typing(key: Char): DialerContract.State =
    if (key !in PAD_KEYS || digits.length >= DialNumber.MAX_TYPED) this else withDigits(digits + key)

/** Long press on 0: put a plus in front (the number then carries its own country code); a number that has one types a 0. */
internal fun DialerContract.State.withPlus(): DialerContract.State = when {
    digits.startsWith('+') -> typing('0')
    digits.length >= DialNumber.MAX_TYPED -> this
    else -> withDigits("+$digits")
}

internal fun DialerContract.State.backspaced(): DialerContract.State = if (digits.isEmpty()) this else withDigits(digits.dropLast(1))

internal fun DialerContract.State.cleared(): DialerContract.State = if (digits.isEmpty()) this else withDigits("")

/** The clipboard's text replaces the number, keeping only its digits and a leading plus; a text with no number changes nothing. */
internal fun DialerContract.State.pasted(text: String): DialerContract.State {
    val number = DialNumber.fromPaste(text)
    return if (number.isEmpty()) this else withDigits(number)
}

internal fun DialerContract.State.withCountry(chosen: CallingCountry): DialerContract.State =
    copy(country = chosen, choosingCountry = false).let { it.withDigits(it.digits) }
