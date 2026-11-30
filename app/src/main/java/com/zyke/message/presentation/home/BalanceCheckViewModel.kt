package com.zyke.message.presentation.home

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.CreationExtras
import com.zyke.message.domain.balance.BalanceCheckRepository
import com.zyke.message.domain.balance.BalanceSendResult
import com.zyke.message.domain.balance.BalanceSender
import com.zyke.message.presentation.home.BalanceCheckContract.Effect
import com.zyke.message.presentation.home.BalanceCheckContract.Intent
import com.zyke.message.presentation.home.BalanceCheckContract.State
import com.zyke.message.presentation.mvi.MviViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The balance check view model, provided by MainActivity so no composable reaches the container. */
val LocalBalanceCheck = staticCompositionLocalOf<BalanceCheckViewModel> { error("MainActivity provides the balance check view model") }

/** Holds what "Check balance by SMS" remembers and hands the request text to the [BalanceSender]. */
class BalanceCheckViewModel(
    private val repository: BalanceCheckRepository,
    private val sender: BalanceSender,
    private val io: CoroutineDispatcher = Dispatchers.Default
) : MviViewModel<State, Intent, Effect>(
    State(
        setup = repository.setup.value, uan = repository.uan.value, requests = repository.requests.value,
        skipConfirm = repository.skipConfirm.value, refreshRun = repository.refreshRun.value
    )
) {
    init {
        follow(repository.setup) { copy(setup = it) }
        follow(repository.uan) { copy(uan = it) }
        follow(repository.requests) { copy(requests = it) }
        follow(repository.skipConfirm) { copy(skipConfirm = it) }
        follow(repository.refreshRun) { copy(refreshRun = it) }
    }

    override fun handleIntent(intent: Intent) {
        when (intent) {
            is Intent.SetSkipConfirm -> repository.setSkipConfirm(intent.key, intent.skip)
            is Intent.SaveEdit -> repository.saveEdit(intent.key, intent.edit)
            is Intent.ClearEdit -> repository.clearEdit(intent.key)
            is Intent.SaveUan -> repository.saveUan(intent.uan)
            is Intent.RecordRequest -> repository.record(intent.request)
        }
    }

    /**
     * Texts [text] to [number] for the account or fund [requestKey], off the main thread, and says what happened. It answers directly
     * (not as an effect) because the tile, the sheet and the permission prompt each react to it in their own way.
     */
    suspend fun send(requestKey: String, number: String, text: String): BalanceSendResult =
        withContext(io) { sender.send(requestKey, number, text) }

    class Factory(private val repository: BalanceCheckRepository, private val sender: BalanceSender) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T = BalanceCheckViewModel(repository, sender) as T
    }
}
