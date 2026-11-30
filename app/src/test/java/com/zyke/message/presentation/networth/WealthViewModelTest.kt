package com.zyke.message.presentation.networth

import com.zyke.message.domain.investments.Holding
import com.zyke.message.domain.investments.HoldingStore
import com.zyke.message.domain.loans.Loan
import com.zyke.message.domain.loans.LoanKind
import com.zyke.message.domain.networth.NetWorthItem
import com.zyke.message.domain.networth.NetWorthKind
import com.zyke.message.domain.repository.LoanRepository
import com.zyke.message.domain.repository.NetWorthRepository
import com.zyke.message.presentation.networth.WealthContract.Intent
import java.math.BigDecimal
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class WealthViewModelTest {
    private class Items : NetWorthRepository {
        val flow = MutableStateFlow<List<NetWorthItem>>(emptyList())
        override val items: StateFlow<List<NetWorthItem>> = flow
        override fun save(item: NetWorthItem) { flow.value = flow.value.filter { it.id != item.id } + item }
        override fun remove(id: String) { flow.value = flow.value.filter { it.id != id } }
    }

    private class Loans : LoanRepository {
        val flow = MutableStateFlow<List<Loan>>(emptyList())
        override val loans: StateFlow<List<Loan>> = flow
        override fun save(loan: Loan) { flow.value = flow.value.filter { it.id != loan.id } + loan }
        override fun remove(id: String) { flow.value = flow.value.filter { it.id != id } }
    }

    private val items = Items()
    private val loans = Loans()
    private val holdings = HoldingStore()
    private val day = LocalDate.of(2026, 11, 30)

    private fun viewModel() = WealthViewModel(items, loans, holdings, io = Dispatchers.Unconfined)

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())
    @After fun tearDown() = Dispatchers.resetMain()

    @Test fun entriesAreSavedReplacedAndRemoved() {
        val model = viewModel()
        val cash = NetWorthItem("n1", "Cash in hand", NetWorthKind.CASH, BigDecimal("1000"), day)
        model.onIntent(Intent.SaveItem(cash))
        model.onIntent(Intent.SaveItem(cash.copy(amount = BigDecimal("2500"))))
        assertEquals(listOf(BigDecimal("2500")), model.state.value.items.map { it.amount })
        model.onIntent(Intent.RemoveItem("n1"))
        assertTrue(model.state.value.items.isEmpty())
    }

    @Test fun loansAreSavedAndRemoved() {
        val model = viewModel()
        val loan = Loan("l1", "Car", LoanKind.VEHICLE, BigDecimal("500000"), BigDecimal("9"), 60, day, emiDay = 5)
        model.onIntent(Intent.SaveLoan(loan))
        assertEquals(listOf(loan), model.state.value.loans)
        model.onIntent(Intent.RemoveLoan("l1"))
        assertTrue(model.state.value.loans.isEmpty())
    }

    @Test fun investmentChangesShowInTheStateAndAnUndoTokenComesBack() {
        val model = viewModel()
        val holding = Holding(
            id = "h1", kind = com.zyke.message.domain.investments.InvestmentKind.MUTUAL_FUND, name = "Index fund",
            invested = BigDecimal("10000"), startDate = day
        )
        val undo = model.holdings.add(holding)
        assertEquals(listOf("h1"), model.state.value.holdings.holdings.map { it.id })
        model.holdings.undo(undo)
        assertTrue(model.state.value.holdings.holdings.isEmpty())
    }

    @Test fun migratingMovesNetWorthEntriesOfInvestmentKindsIntoTheTracker() {
        val model = viewModel()
        model.onIntent(Intent.SaveItem(NetWorthItem("n2", "Old FD", NetWorthKind.FIXED_DEPOSIT, BigDecimal("50000"), day)))
        model.onIntent(Intent.MigrateItems)
        assertTrue(model.state.value.holdings.migratedItemIds.contains("n2"))
    }
}
