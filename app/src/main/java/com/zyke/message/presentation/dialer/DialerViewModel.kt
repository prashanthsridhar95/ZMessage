package com.zyke.message.presentation.dialer

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.CreationExtras
import com.zyke.message.domain.dialer.CallingCodes
import com.zyke.message.domain.dialer.DialNumber
import com.zyke.message.domain.dialer.DialerPreferences
import com.zyke.message.domain.dialer.WhatsAppApp
import com.zyke.message.domain.dialer.WhatsAppTarget
import com.zyke.message.presentation.dialer.DialerContract.Effect
import com.zyke.message.presentation.dialer.DialerContract.Intent
import com.zyke.message.presentation.dialer.DialerContract.State
import com.zyke.message.presentation.mvi.MviViewModel

/**
 * The dial pad's state holder. It asks the phone for nothing itself: which WhatsApp apps are installed comes in as [installedApps],
 * the SIM and language regions as plain codes, and opening the chat is an [Effect] the screen carries out. It logs and stores
 * nothing about the number; only the chosen country and app are remembered (through [preferences]).
 */
class DialerViewModel(
    private val preferences: DialerPreferences,
    private val installedApps: () -> List<WhatsAppApp>,
    simIso: String?,
    localeIso: String?
) : MviViewModel<State, Intent, Effect>(
    State(country = CallingCodes.byIso(preferences.countryIso()) ?: CallingCodes.defaultFor(simIso, localeIso))
) {

    override fun handleIntent(intent: Intent) {
        when (intent) {
            is Intent.Digit -> reduce { typing(intent.key) }
            Intent.Plus -> reduce { withPlus() }
            Intent.Backspace -> reduce { backspaced() }
            Intent.Clear -> reduce { cleared() }
            is Intent.Paste -> reduce { pasted(intent.text) }
            Intent.OpenCountries -> reduce { copy(choosingCountry = true) }
            Intent.CloseCountries -> reduce { copy(choosingCountry = false) }
            is Intent.PickCountry -> pickCountry(intent.iso)
            Intent.Submit -> submit()
            is Intent.ChooseApp -> {
                preferences.setApp(intent.app)
                open(intent.app)
            }
            Intent.CloseAppChoice -> reduce { copy(choosingApp = false) }
            Intent.Dismiss -> emitEffect(Effect.Dismiss)
        }
    }

    private fun pickCountry(iso: String) {
        val chosen = CallingCodes.byIso(iso) ?: return
        preferences.setCountryIso(chosen.iso)
        reduce { withCountry(chosen) }
    }

    private fun submit() {
        if (!currentState().canSubmit) return
        val installed = installedApps()
        when (val target = WhatsAppTarget.choose(installed, preferences.app())) {
            is WhatsAppTarget.Open -> open(target.app)
            WhatsAppTarget.Ask -> reduce { copy(choosingApp = true, installed = installed) }
            WhatsAppTarget.Browser -> {
                emitEffect(Effect.ShowMessage(NOT_INSTALLED))
                open(null)
            }
        }
    }

    /** Asks the screen to open the chat of the number now typed, in [app] (or in the browser when null). */
    private fun open(app: WhatsAppApp?) {
        val state = currentState()
        val digits = DialNumber.international(state.digits, state.country.code) ?: return
        emitEffect(Effect.LaunchWhatsApp(DialNumber.chatUri(digits), app?.packageName))
    }

    class Factory(
        private val preferences: DialerPreferences,
        private val installedApps: () -> List<WhatsAppApp>,
        private val simIso: String?,
        private val localeIso: String?
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T =
            DialerViewModel(preferences, installedApps, simIso, localeIso) as T
    }

    private companion object {
        const val NOT_INSTALLED = "WhatsApp is not installed. Opening the link in your browser."
    }
}
