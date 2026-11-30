package com.zyke.message.di

import android.content.Context
import com.zyke.message.data.repository.BudgetRepositoryImpl
import com.zyke.message.data.repository.CardRepositoryImpl
import com.zyke.message.data.repository.GoalRepositoryImpl
import com.zyke.message.data.repository.MoneyPlanRepositoryImpl
import com.zyke.message.data.repository.SplitRepositoryImpl
import com.zyke.message.data.repository.WishlistRepositoryImpl
import com.zyke.message.domain.repository.BudgetRepository
import com.zyke.message.domain.repository.CardRepository
import com.zyke.message.domain.repository.GoalRepository
import com.zyke.message.domain.repository.MoneyPlanRepository
import com.zyke.message.domain.repository.SplitRepository
import com.zyke.message.domain.repository.WishlistRepository

/** The person's money: budgets, cards, plan, goals, what they own and owe, the ledger and the recurring payments. */
interface MoneyParts {
    val budgets: BudgetRepository
    val cards: CardRepository
    /** The monthly spending limit per card, set from the Cards tab. In memory only in Demo mode. */
    val cardLimits: com.zyke.message.domain.cards.CardLimitsRepository
    val moneyPlan: MoneyPlanRepository
    val wishlist: WishlistRepository
    val splits: SplitRepository
    val goals: GoalRepository
    val goalContributions: com.zyke.message.domain.goals.GoalContributionRepository
    val goalSavings: com.zyke.message.domain.goals.GoalSavings
    val providentFundAccounts: com.zyke.message.domain.repository.ProvidentFundAccountRepository
    val manualEntries: com.zyke.message.domain.ledger.ManualEntryRepository
    val setAsides: com.zyke.message.domain.ledger.SetAsideRepository
    val cardBills: com.zyke.message.domain.ledger.CardBillRepository
    val samePayments: com.zyke.message.domain.ledger.SamePaymentRepository
    val paidBills: com.zyke.message.domain.home.PaidBillRepository
    val netWorth: com.zyke.message.domain.repository.NetWorthRepository
    val investments: com.zyke.message.domain.investments.HoldingRepository
    val loans: com.zyke.message.domain.repository.LoanRepository
    val recurringPayments: com.zyke.message.domain.repository.RecurringConfirmationRepository
    val recurringMerges: com.zyke.message.domain.repository.RecurringMergeRepository
    val recurringGroups: com.zyke.message.domain.repository.RecurringGroupRepository
    val cancelledSubscriptions: com.zyke.message.domain.repository.CancelledSubscriptionRepository
    val receivedRefunds: com.zyke.message.domain.repository.ReceivedRefundRepository
    /** "Check balance by SMS": the person's changes to the bank presets, the saved UAN and the last request per account. In memory only in Demo mode. */
    val balanceCheck: com.zyke.message.domain.balance.BalanceCheckRepository
}

internal class MoneyModule(private val context: Context, private val demo: Boolean) : MoneyParts {
    override val budgets: BudgetRepository by lazy { BudgetRepositoryImpl(context) }
    override val cards: CardRepository by lazy { CardRepositoryImpl(context) }
    override val cardLimits: com.zyke.message.domain.cards.CardLimitsRepository by lazy { if (demo) com.zyke.message.domain.cards.InMemoryCardLimits() else com.zyke.message.data.repository.CardLimitsRepositoryImpl(context) }
    override val moneyPlan: MoneyPlanRepository by lazy { MoneyPlanRepositoryImpl(context) }
    override val wishlist: WishlistRepository by lazy { WishlistRepositoryImpl(context) }
    override val splits: SplitRepository by lazy { SplitRepositoryImpl(context) }
    override val goals: GoalRepository by lazy { GoalRepositoryImpl(context) }
    override val goalContributions: com.zyke.message.domain.goals.GoalContributionRepository by lazy { com.zyke.message.data.repository.GoalContributionRepositoryImpl(context) }
    override val goalSavings: com.zyke.message.domain.goals.GoalSavings by lazy { com.zyke.message.domain.goals.GoalSavings(goals, goalContributions) }
    override val providentFundAccounts: com.zyke.message.domain.repository.ProvidentFundAccountRepository by lazy { com.zyke.message.data.repository.ProvidentFundAccountRepositoryImpl(context) }
    override val manualEntries: com.zyke.message.domain.ledger.ManualEntryRepository by lazy { com.zyke.message.data.repository.ManualEntryRepositoryImpl(context) }
    override val setAsides: com.zyke.message.domain.ledger.SetAsideRepository by lazy { com.zyke.message.data.repository.SetAsideRepositoryImpl(context) }
    override val cardBills: com.zyke.message.domain.ledger.CardBillRepository by lazy { com.zyke.message.data.repository.CardBillRepositoryImpl(context) }
    override val samePayments: com.zyke.message.domain.ledger.SamePaymentRepository by lazy { com.zyke.message.data.repository.SamePaymentRepositoryImpl(context) }
    override val paidBills: com.zyke.message.domain.home.PaidBillRepository by lazy { com.zyke.message.data.repository.PaidBillRepositoryImpl(context) }
    override val netWorth: com.zyke.message.domain.repository.NetWorthRepository by lazy { com.zyke.message.data.repository.NetWorthRepositoryImpl(context) }
    override val investments: com.zyke.message.domain.investments.HoldingRepository by lazy { com.zyke.message.data.repository.HoldingRepositoryImpl(context) }
    override val loans: com.zyke.message.domain.repository.LoanRepository by lazy { com.zyke.message.data.repository.LoanRepositoryImpl(context) }
    override val recurringPayments: com.zyke.message.domain.repository.RecurringConfirmationRepository by lazy { com.zyke.message.data.repository.RecurringConfirmationRepositoryImpl(context) }
    override val recurringMerges: com.zyke.message.domain.repository.RecurringMergeRepository by lazy { com.zyke.message.data.repository.RecurringMergeRepositoryImpl(context) }
    override val recurringGroups: com.zyke.message.domain.repository.RecurringGroupRepository by lazy { com.zyke.message.data.repository.RecurringGroupRepositoryImpl(context) }
    override val cancelledSubscriptions: com.zyke.message.domain.repository.CancelledSubscriptionRepository by lazy { com.zyke.message.data.repository.CancelledSubscriptionRepositoryImpl(context) }
    override val receivedRefunds: com.zyke.message.domain.repository.ReceivedRefundRepository by lazy { com.zyke.message.data.repository.ReceivedRefundRepositoryImpl(context) }
    override val balanceCheck: com.zyke.message.domain.balance.BalanceCheckRepository by lazy { if (demo) com.zyke.message.domain.balance.InMemoryBalanceCheck() else com.zyke.message.data.repository.BalanceCheckRepositoryImpl(context) }
}
