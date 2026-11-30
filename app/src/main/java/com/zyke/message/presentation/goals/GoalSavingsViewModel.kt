package com.zyke.message.presentation.goals

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.CreationExtras
import com.zyke.message.domain.goals.GoalContributionRepository
import com.zyke.message.domain.goals.GoalSavings
import com.zyke.message.domain.repository.GoalRepository
import com.zyke.message.presentation.goals.GoalSavingsContract.Effect
import com.zyke.message.presentation.goals.GoalSavingsContract.Intent
import com.zyke.message.presentation.goals.GoalSavingsContract.State
import com.zyke.message.presentation.mvi.MviViewModel

/** The goal savings view model, provided by MainActivity so no composable reaches the container. */
val LocalGoalSavings = staticCompositionLocalOf<GoalSavingsViewModel> { error("MainActivity provides the goal savings view model") }

/** Holds the goals and what was put towards each, and records, links and removes contributions through [GoalSavings]. */
class GoalSavingsViewModel(
    goals: GoalRepository,
    contributions: GoalContributionRepository,
    private val savings: GoalSavings
) : MviViewModel<State, Intent, Effect>(State(goals = goals.goals.value, contributions = contributions.contributions.value)) {
    init {
        follow(goals.goals) { copy(goals = it) }
        follow(contributions.contributions) { copy(contributions = it) }
    }

    override fun handleIntent(intent: Intent) {
        when (intent) {
            is Intent.Reconcile -> savings.reconcile(intent.today)
            is Intent.AddMoney -> savings.add(intent.goalId, intent.amount, intent.date)
            is Intent.LinkTransfer -> savings.linkTransfer(intent.goalId, intent.messageId, intent.amount, intent.date)
            is Intent.UnlinkTransfer -> savings.unlinkTransfer(intent.messageId)
            is Intent.RemoveContribution -> savings.remove(intent.id)
            is Intent.RestoreContribution -> savings.restore(intent.contribution)
        }
    }

    class Factory(
        private val goals: GoalRepository,
        private val contributions: GoalContributionRepository,
        private val savings: GoalSavings
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T = GoalSavingsViewModel(goals, contributions, savings) as T
    }
}
