package com.zyke.message.presentation.email

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.CreationExtras
import com.zyke.message.domain.email.ConnectResult
import com.zyke.message.domain.email.EmailAlertRepository
import com.zyke.message.domain.email.EmailProvider
import com.zyke.message.domain.email.EmailSync
import com.zyke.message.presentation.email.EmailContract.Effect
import com.zyke.message.presentation.email.EmailContract.Intent
import com.zyke.message.presentation.email.EmailContract.State
import com.zyke.message.presentation.mvi.MviViewModel
import kotlinx.coroutines.launch

/**
 * Holds what Settings, Email alerts, the onboarding page and the HDFC card show, and does what they ask. Nothing here talks to a
 * mailbox: it asks [EmailSync], which asks the app's one mail class. The address and the password pass through [Intent.Connect] to
 * the sync and are never kept in the state or written anywhere here.
 */
class EmailViewModel(
    private val repository: EmailAlertRepository,
    private val sync: EmailSync,
    private val clock: () -> Long = System::currentTimeMillis
) : MviViewModel<State, Intent, Effect>(
    State(settings = repository.state.value.settings, alerts = repository.state.value.alerts, busy = sync.busy.value)
) {
    init {
        follow(repository.state) { copy(settings = it.settings, alerts = it.alerts) }
        follow(sync.busy) { copy(busy = it) }
    }

    override fun handleIntent(intent: Intent) {
        when (intent) {
            is Intent.SwitchTapped -> switchTapped(intent.wanted)
            Intent.ExplanationDismissed -> reduce { copy(explaining = false) }
            Intent.ExplanationAccepted -> {
                reduce { copy(explaining = false) }
                repository.update { it.copy(enabled = true, explained = true) }
            }
            is Intent.SetSyncEvery -> repository.update { it.copy(syncEvery = intent.every) }
            is Intent.SetKeepMonths -> {
                repository.update { it.copy(keepMonths = intent.months) }
                repository.prune(clock())
            }
            Intent.SyncNow -> viewModelScope.launch { sync.syncNow() }
            Intent.Disconnect -> sync.disconnect()
            Intent.DeleteAlerts -> sync.deleteAlerts()
            Intent.ProviderChanged -> reduce { copy(connectProblem = null) }
            is Intent.Connect -> connect(intent.provider, intent.address, intent.password)
            Intent.HdfcNoticeAnswered -> repository.update { it.copy(hdfcNoticeAnswered = true) }
            Intent.PromptAnswered -> repository.update { it.copy(emailPrompted = true) }
            Intent.PromptConsented -> repository.update { it.copy(emailPrompted = true, explained = true) }
        }
    }

    private fun switchTapped(wanted: Boolean) {
        val settings = currentState().settings
        // Turning it off needs no question; turning it on the first time asks for the one-time explanation, and later just turns it on.
        if (!wanted) repository.update { it.copy(enabled = false) }
        else if (!settings.explained) reduce { copy(explaining = true) }
        else repository.update { it.copy(enabled = true) }
    }

    private fun connect(provider: EmailProvider, address: String, password: String) {
        reduce { copy(connecting = true, connectProblem = null) }
        viewModelScope.launch {
            when (val result = sync.connect(provider, address, password)) {
                is ConnectResult.Connected -> {
                    reduce { copy(connecting = false, connectedVersion = connectedVersion + 1) }
                    sync.syncNow()
                }
                is ConnectResult.Failed -> reduce { copy(connecting = false, connectProblem = result.sentence) }
            }
        }
    }

    class Factory(private val repository: EmailAlertRepository, private val sync: EmailSync) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T = EmailViewModel(repository, sync) as T
    }
}
