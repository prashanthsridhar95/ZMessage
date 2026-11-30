package com.zyke.message.presentation.networth

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.CreationExtras
import com.zyke.message.domain.investments.HoldingRepository
import com.zyke.message.domain.repository.LoanRepository
import com.zyke.message.domain.repository.NetWorthRepository
import com.zyke.message.presentation.mvi.MviViewModel
import com.zyke.message.presentation.networth.WealthContract.Effect
import com.zyke.message.presentation.networth.WealthContract.Intent
import com.zyke.message.presentation.networth.WealthContract.State
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** The wealth view model, provided by MainActivity so no composable reaches the container. */
val LocalWealth = staticCompositionLocalOf<WealthViewModel> { error("MainActivity provides the wealth view model") }

/**
 * Holds the net-worth entries, the loans and the investments, and saves the person's changes. The investments tab changes holdings
 * through [holdings], the repository's own commands, because each answers with the undo token its Undo needs.
 */
class WealthViewModel(
    private val netWorth: NetWorthRepository,
    private val loans: LoanRepository,
    /** The investments: the commands (add, update, close, renew...) each return the token that undoes them. */
    val holdings: HoldingRepository,
    private val io: CoroutineDispatcher = Dispatchers.Default
) : MviViewModel<State, Intent, Effect>(State(items = netWorth.items.value, loans = loans.loans.value, holdings = holdings.state.value)) {
    init {
        follow(netWorth.items) { copy(items = it) }
        follow(loans.loans) { copy(loans = it) }
        follow(holdings.state) { copy(holdings = it) }
    }

    override fun handleIntent(intent: Intent) {
        when (intent) {
            is Intent.SaveItem -> netWorth.save(intent.item)
            is Intent.RemoveItem -> netWorth.remove(intent.id)
            is Intent.SaveLoan -> loans.save(intent.loan)
            is Intent.RemoveLoan -> loans.remove(intent.id)
            Intent.MigrateItems -> viewModelScope.launch(io) { holdings.migrate(netWorth.items.value) }
        }
    }

    class Factory(
        private val netWorth: NetWorthRepository,
        private val loans: LoanRepository,
        private val holdings: HoldingRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T = WealthViewModel(netWorth, loans, holdings) as T
    }
}
