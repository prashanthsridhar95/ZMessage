package com.zyke.message.presentation.di

import androidx.activity.ComponentActivity
import androidx.compose.runtime.ProvidedValue
import androidx.lifecycle.ViewModelProvider
import com.zyke.message.di.AppContainer
import com.zyke.message.presentation.goals.GoalSavingsViewModel
import com.zyke.message.presentation.goals.LocalGoalSavings
import com.zyke.message.presentation.ledger.LedgerViewModel
import com.zyke.message.presentation.ledger.LocalLedger

/**
 * The composition root of the screen-level view models that more than one screen reads (what the person taught the app, goal
 * savings): the one place in presentation, apart from the activities, that sees the container. [MainActivity] calls
 * [screenViewModels] once and provides [locals]; composables read the `LocalXxx` and never the container.
 */
class ScreenViewModels internal constructor(
    val ledger: LedgerViewModel,
    val goalSavings: GoalSavingsViewModel
) {
    /** What the app shell provides to every composable. */
    val locals: Array<ProvidedValue<*>>
        get() = arrayOf(LocalLedger provides ledger, LocalGoalSavings provides goalSavings)
}

/** Builds the view models for [activity] (kept across rotation, like `by viewModels`) from [container]. */
fun screenViewModels(activity: ComponentActivity, container: AppContainer): ScreenViewModels {
    fun <T : androidx.lifecycle.ViewModel> of(type: Class<T>, factory: ViewModelProvider.Factory): T = ViewModelProvider(activity, factory)[type]
    return ScreenViewModels(
        ledger = of(
            LedgerViewModel::class.java,
            LedgerViewModel.Factory(
                container.nicknames, container.categoryOverrides, container.customCategories, container.tokenRules, container.imageStore,
                container.logoList, container.paymentNotes, container.namingEdits, container.setAsides, container.manualEntries,
                container.cardBills, container.samePayments,
                inbox = { container.observeMessages() },
                calmInbox = { gap -> container.observeMessages.calm(gap) }
            )
        ),
        goalSavings = of(
            GoalSavingsViewModel::class.java,
            GoalSavingsViewModel.Factory(container.goals, container.goalContributions, container.goalSavings)
        )
    )
}
