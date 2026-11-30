package com.zyke.message.presentation.goals

import com.zyke.message.domain.goals.Goal
import com.zyke.message.domain.goals.GoalContribution
import java.math.BigDecimal
import java.time.LocalDate

/** What has been put towards goals: the goals, the history of each, and the few things a screen can do to it. */
object GoalSavingsContract {
    data class State(
        val goals: List<Goal> = emptyList(),
        val contributions: List<GoalContribution> = emptyList()
    )

    sealed interface Intent {
        /** Goals made before there was a history get what they had saved as an opening entry; safe to send any number of times. */
        data class Reconcile(val today: LocalDate) : Intent
        data class AddMoney(val goalId: String, val amount: BigDecimal, val date: LocalDate) : Intent

        /** Counts a payment towards a goal; linking the same payment again replaces the earlier link. */
        data class LinkTransfer(val goalId: String, val messageId: Long, val amount: BigDecimal, val date: LocalDate) : Intent
        data class UnlinkTransfer(val messageId: Long) : Intent
        data class RemoveContribution(val id: String) : Intent

        /** Puts a removed contribution back (the Undo of [RemoveContribution]). */
        data class RestoreContribution(val contribution: GoalContribution) : Intent
    }

    sealed interface Effect
}
