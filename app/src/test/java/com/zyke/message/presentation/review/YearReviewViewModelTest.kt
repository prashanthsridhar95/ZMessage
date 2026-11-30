package com.zyke.message.presentation.review

import com.zyke.message.domain.review.YearInReview
import com.zyke.message.presentation.review.YearReviewContract.Effect
import com.zyke.message.presentation.review.YearReviewContract.Intent
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class YearReviewViewModelTest {
    private val zone = ZoneId.of("UTC")
    private val today = LocalDate.of(2026, 11, 30)
    private val dispatcher = UnconfinedTestDispatcher()
    private val built = mutableListOf<Int>()

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    private fun viewModel(found: List<Int> = listOf(2026, 2025)) = YearReviewViewModel(
        homeZone = zone,
        clock = { today },
        computation = dispatcher,
        years = { _, _ -> found },
        build = { m, y, z, t -> built.add(y); YearInReview.build(m, y, z, t) }
    )

    @Test fun openingChoosesThatYearAndWorksOutItsReview() {
        val model = viewModel()
        model.onIntent(Intent.Opened(2025))
        val state = model.state.value
        assertEquals(2025, state.chosen)
        assertEquals(listOf(2026, 2025), state.years)
        assertEquals(2025, state.review?.year)
        assertTrue(state.review!!.isEmpty)
    }

    @Test fun withNoDataTheOpenedYearIsTheOnlyChoice() {
        val model = viewModel(found = emptyList())
        model.onIntent(Intent.Opened(2025))
        assertEquals(listOf(2025), model.state.value.years)
    }

    @Test fun choosingAnotherYearBuildsThatReview() {
        val model = viewModel()
        model.onIntent(Intent.Opened(2026))
        model.onIntent(Intent.YearChosen(2025))
        assertEquals(2025, model.state.value.chosen)
        assertEquals(2025, model.state.value.review?.year)
        assertEquals(listOf(2026, 2025), built)
    }

    @Test fun newMessagesWorkTheReviewOutAgain() {
        val model = viewModel()
        model.onIntent(Intent.Opened(2026))
        model.onIntent(Intent.MessagesChanged(emptyList()))
        assertEquals(listOf(2026, 2026), built)
    }

    @Test fun openingAgainForgetsTheEarlierChoiceButKeepsTheMessages() {
        val model = viewModel()
        model.onIntent(Intent.Opened(2026))
        model.onIntent(Intent.YearChosen(2025))
        model.onIntent(Intent.Opened(2026))
        assertEquals(2026, model.state.value.chosen)
    }

    @Test fun sharingHandsTheReviewToThePage() = runTest(dispatcher) {
        val model = viewModel()
        model.onIntent(Intent.Opened(2026))
        model.onIntent(Intent.ShareTapped)
        val effect = model.effects.first() as Effect.ShareCard
        assertEquals(2026, effect.review.year)
        assertEquals(today, effect.today)
    }

    @Test fun sharingBeforeTheReviewIsReadyDoesNothing() {
        val model = viewModel()
        model.onIntent(Intent.ShareTapped)
        assertNull(model.state.value.review)
    }
}
