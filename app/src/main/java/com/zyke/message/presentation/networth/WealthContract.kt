package com.zyke.message.presentation.networth

import com.zyke.message.domain.investments.Holdings
import com.zyke.message.domain.loans.Loan
import com.zyke.message.domain.networth.NetWorthItem

/** What the person has and owes beyond their accounts: the entries typed into net worth, their loans and their investments. */
object WealthContract {
    data class State(
        val items: List<NetWorthItem> = emptyList(),
        val loans: List<Loan> = emptyList(),
        val holdings: Holdings = Holdings()
    )

    sealed interface Intent {
        data class SaveItem(val item: NetWorthItem) : Intent
        data class RemoveItem(val id: String) : Intent
        data class SaveLoan(val loan: Loan) : Intent
        data class RemoveLoan(val id: String) : Intent

        /** Copies the net-worth entries of investment kinds into the tracker once, so each is counted in one place only. */
        data object MigrateItems : Intent
    }

    sealed interface Effect
}
