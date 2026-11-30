package com.zyke.message.presentation.home

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.CreationExtras
import com.zyke.message.domain.balance.BalanceCheckRepository
import com.zyke.message.domain.cards.CardLimitsRepository
import com.zyke.message.domain.home.HomeLayoutRepository
import com.zyke.message.domain.home.PaidBillRepository
import com.zyke.message.domain.markets.WatchlistRepository
import com.zyke.message.domain.repository.LearnedTemplateRepository
import com.zyke.message.domain.repository.SettingsRepository
import com.zyke.message.domain.triage.TriageRepository
import com.zyke.message.presentation.home.HomeSetupContract.Effect
import com.zyke.message.presentation.home.HomeSetupContract.Intent
import com.zyke.message.presentation.home.HomeSetupContract.State
import com.zyke.message.presentation.mvi.MviViewModel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** The Home setup view model, provided by MainActivity so no composable reaches the container. */
val LocalHomeSetup = staticCompositionLocalOf<HomeSetupViewModel> { error("MainActivity provides the Home setup view model") }

/** Holds what the person chose for Home (layout, deck order, card limits, bills marked paid, taught formats) and saves their changes. */
class HomeSetupViewModel(
    private val layout: HomeLayoutRepository,
    private val triage: TriageRepository,
    private val cardLimits: CardLimitsRepository,
    private val paidBills: PaidBillRepository,
    private val taught: LearnedTemplateRepository,
    watchlist: WatchlistRepository,
    settings: SettingsRepository,
    balanceCheck: BalanceCheckRepository
) : MviViewModel<State, Intent, Effect>(
    State(
        layout = layout.layout.value, marketWatchOn = watchlist.watch.value.enabled, triage = triage.settings.value,
        cardLimits = cardLimits.limits.value, paidBills = paidBills.bills.value, taughtFormats = taught.templates.value,
        lowBalanceFloor = settings.settings.value.lowBalanceFloor, balanceRefresh = balanceCheck.refreshRun.value
    )
) {
    init {
        follow(layout.layout) { copy(layout = it) }
        follow(watchlist.watch.map { it.enabled }.distinctUntilChanged()) { copy(marketWatchOn = it) }
        follow(triage.settings) { copy(triage = it) }
        follow(cardLimits.limits) { copy(cardLimits = it) }
        follow(paidBills.bills) { copy(paidBills = it) }
        follow(taught.templates) { copy(taughtFormats = it) }
        follow(settings.settings.map { it.lowBalanceFloor }.distinctUntilChanged()) { copy(lowBalanceFloor = it) }
        follow(balanceCheck.refreshRun) { copy(balanceRefresh = it) }
    }

    override fun handleIntent(intent: Intent) {
        when (intent) {
            is Intent.SaveLayout -> layout.save(intent.layout)
            is Intent.SaveTriage -> triage.save(intent.settings)
            is Intent.SetCardLimit -> cardLimits.set(intent.cardKey, intent.limit)
            is Intent.ClearCardLimit -> cardLimits.clear(intent.cardKey)
            is Intent.RecordPaidBill -> paidBills.record(intent.bill)
            is Intent.RemovePaidBill -> paidBills.remove(intent.key)
            is Intent.AddTaughtFormat -> taught.add(intent.template, intent.index)
            is Intent.RemoveTaughtFormat -> taught.remove(intent.id)
        }
    }

    class Factory(
        private val layout: HomeLayoutRepository,
        private val triage: TriageRepository,
        private val cardLimits: CardLimitsRepository,
        private val paidBills: PaidBillRepository,
        private val taught: LearnedTemplateRepository,
        private val watchlist: WatchlistRepository,
        private val settings: SettingsRepository,
        private val balanceCheck: BalanceCheckRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T =
            HomeSetupViewModel(layout, triage, cardLimits, paidBills, taught, watchlist, settings, balanceCheck) as T
    }
}
