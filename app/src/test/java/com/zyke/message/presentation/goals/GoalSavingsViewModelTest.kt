package com.zyke.message.presentation.goals

import com.zyke.message.domain.goals.Goal
import com.zyke.message.domain.goals.GoalContribution
import com.zyke.message.domain.goals.GoalContributionRepository
import com.zyke.message.domain.goals.GoalContributions
import com.zyke.message.domain.goals.GoalSavings
import com.zyke.message.domain.repository.GoalRepository
import com.zyke.message.presentation.goals.GoalSavingsContract.Intent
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
class GoalSavingsViewModelTest {
    private class Goals(initial: List<Goal>) : GoalRepository {
        val flow = MutableStateFlow(initial)
        override val goals: StateFlow<List<Goal>> = flow
        override fun save(goal: Goal) { flow.value = flow.value.filter { it.id != goal.id } + goal }
        override fun remove(id: String) { flow.value = flow.value.filter { it.id != id } }
    }

    private class Contributions : GoalContributionRepository {
        val flow = MutableStateFlow<List<GoalContribution>>(emptyList())
        override val contributions: StateFlow<List<GoalContribution>> = flow
        override fun save(contribution: GoalContribution) { flow.value = flow.value.filter { it.id != contribution.id } + contribution }
        override fun remove(id: String) { flow.value = flow.value.filter { it.id != id } }
    }

    private val today = LocalDate.of(2026, 11, 30)
    private val trip = Goal("g1", "Trip", BigDecimal("50000"), BigDecimal.ZERO, today.plusMonths(6))
    private val goals = Goals(listOf(trip))
    private val contributions = Contributions()
    private var next = 0
    private val savings = GoalSavings(goals, contributions) { "c${next++}" }

    private fun viewModel() = GoalSavingsViewModel(goals, contributions, savings)

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())
    @After fun tearDown() = Dispatchers.resetMain()

    @Test fun moneyAddedIsInTheHistoryAndInTheGoal() {
        val model = viewModel()
        model.onIntent(Intent.AddMoney("g1", BigDecimal("1000"), today))
        assertEquals(1, model.state.value.contributions.size)
        assertEquals(0, BigDecimal("1000").compareTo(model.state.value.goals.single().saved))
    }

    @Test fun aPaymentLinkedTwiceReplacesTheEarlierLink_andUnlinkingTakesItOut() {
        val model = viewModel()
        model.onIntent(Intent.LinkTransfer("g1", 7L, BigDecimal("500"), today))
        model.onIntent(Intent.LinkTransfer("g1", 7L, BigDecimal("700"), today))
        assertEquals("g1", GoalContributions.goalOf(model.state.value.contributions, 7L))
        assertEquals(0, BigDecimal("700").compareTo(model.state.value.goals.single().saved))
        model.onIntent(Intent.UnlinkTransfer(7L))
        assertTrue(model.state.value.contributions.isEmpty())
        assertEquals(0, BigDecimal.ZERO.compareTo(model.state.value.goals.single().saved))
    }

    @Test fun aRemovedContributionCanBeRestored() {
        val model = viewModel()
        model.onIntent(Intent.AddMoney("g1", BigDecimal("1000"), today))
        val entry = model.state.value.contributions.single()
        model.onIntent(Intent.RemoveContribution(entry.id))
        assertTrue(model.state.value.contributions.isEmpty())
        model.onIntent(Intent.RestoreContribution(entry))
        assertEquals(listOf(entry), model.state.value.contributions)
        assertEquals(0, BigDecimal("1000").compareTo(model.state.value.goals.single().saved))
    }

    @Test fun goalsMadeBeforeTheHistoryGetAnOpeningEntry() {
        goals.save(trip.copy(saved = BigDecimal("300")))
        val model = viewModel()
        model.onIntent(Intent.Reconcile(today))
        assertEquals(BigDecimal("300"), model.state.value.contributions.single().amount)
    }
}
