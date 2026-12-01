package com.zyke.message.presentation.suite

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.CreationExtras
import com.zyke.message.domain.suite.NoSuiteIcons
import com.zyke.message.domain.suite.NoSuiteNavigator
import com.zyke.message.domain.suite.SuiteApps
import com.zyke.message.domain.suite.SuiteCopy
import com.zyke.message.domain.suite.SuiteIcons
import com.zyke.message.domain.suite.SuiteNavigator
import com.zyke.message.domain.suite.SuiteOpenResult
import com.zyke.message.presentation.mvi.MviViewModel
import com.zyke.message.presentation.suite.SuiteContract.Effect
import com.zyke.message.presentation.suite.SuiteContract.Intent
import com.zyke.message.presentation.suite.SuiteContract.State
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Settings, Zyke suite. Shows the four apps and lets the person show or hide an icon and open an app; the phone does the work behind the
 * [SuiteIcons] and [SuiteNavigator] ports. Changing an icon goes to the phone off the main thread, and the page is then redrawn from what
 * the phone says, never from what was asked. Demo mode changes nothing.
 */
class SuiteViewModel(
    private val icons: SuiteIcons = NoSuiteIcons,
    private val navigator: SuiteNavigator = NoSuiteNavigator,
    demo: Boolean = false,
    private val io: CoroutineDispatcher = Dispatchers.Default
) : MviViewModel<State, Intent, Effect>(State(rows = SuiteContract.rowsOf(icons), demo = demo)) {

    override fun handleIntent(intent: Intent) {
        when (intent) {
            Intent.Refresh -> refresh()
            is Intent.IconSwitched -> switchIcon(intent.app, intent.shown)
            is Intent.OpenTapped -> open(intent.app)
            Intent.AccountsTapped -> if (!navigator.openAccountSettings()) emitEffect(Effect.ShowMessage(SuiteCopy.ACCOUNTS_FAILED))
        }
    }

    private fun refresh() {
        viewModelScope.launch(io) {
            val fresh = SuiteContract.rowsOf(icons)
            reduce { copy(rows = fresh) }
        }
    }

    private fun switchIcon(app: SuiteApps, shown: Boolean) {
        if (currentState().demo) return
        viewModelScope.launch(io) {
            val changed = icons.setShown(app, shown)
            val fresh = SuiteContract.rowsOf(icons)
            reduce { copy(rows = fresh) }
            if (!changed) emitEffect(Effect.ShowMessage(SuiteCopy.ICON_FAILED))
        }
    }

    private fun open(app: SuiteApps) {
        if (navigator.openApp(app) == SuiteOpenResult.UNAVAILABLE) emitEffect(Effect.ShowMessage(SuiteCopy.OPEN_FAILED))
    }

    class Factory(
        private val icons: SuiteIcons,
        private val navigator: SuiteNavigator,
        private val demo: Boolean
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T = SuiteViewModel(icons, navigator, demo) as T
    }
}
