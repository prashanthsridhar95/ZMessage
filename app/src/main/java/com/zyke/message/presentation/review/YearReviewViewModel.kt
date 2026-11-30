package com.zyke.message.presentation.review

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.CreationExtras
import com.zyke.message.domain.model.ClassifiedMessage
import com.zyke.message.domain.review.YearInReview
import com.zyke.message.presentation.mvi.MviViewModel
import com.zyke.message.presentation.review.YearReviewContract.Effect
import com.zyke.message.presentation.review.YearReviewContract.Intent
import com.zyke.message.presentation.review.YearReviewContract.State
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The year-in-review view model, provided by MainActivity. */
val LocalYearReview = staticCompositionLocalOf<YearReviewViewModel> { error("MainActivity provides the year review view model") }

/**
 * Works out the years that have data and the review of the chosen one away from the main thread; the previous year stays on
 * screen until the next one is ready. The messages come from the screen that opens the page.
 */
class YearReviewViewModel(
    private val homeZone: ZoneId = ZoneId.systemDefault(),
    private val clock: () -> LocalDate = { LocalDate.now(homeZone) },
    private val computation: CoroutineDispatcher = Dispatchers.Default,
    private val years: (List<ClassifiedMessage>, ZoneId) -> List<Int> = YearInReview.Companion::yearsWithData,
    private val build: (List<ClassifiedMessage>, Int, ZoneId, LocalDate) -> YearInReview = { m, y, z, t -> YearInReview.build(m, y, z, t) }
) : MviViewModel<State, Intent, Effect>(State(zone = homeZone, today = clock(), opened = clock().year)) {
    private var job: Job? = null

    override fun handleIntent(intent: Intent) {
        when (intent) {
            is Intent.Opened -> {
                job?.cancel()
                val messages = currentState().messages
                val now = clock()
                reduce { State(zone = homeZone, today = now, opened = intent.year, messages = messages) }
                refresh()
            }
            is Intent.MessagesChanged -> {
                reduce { copy(messages = intent.messages) }
                refresh()
            }
            is Intent.YearChosen -> {
                reduce { copy(chosen = intent.year) }
                refresh()
            }
            Intent.ShareTapped -> currentState().review?.let { emitEffect(Effect.ShareCard(it, currentState().today)) }
        }
    }

    private fun refresh() {
        job?.cancel()
        val asked = currentState()
        job = viewModelScope.launch {
            val found = withContext(computation) { years(asked.messages, asked.zone) }
            reduce { withYears(found) }
            val review = withContext(computation) { build(asked.messages, asked.chosen, asked.zone, asked.today) }
            reduce { copy(review = review) }
        }
    }

    class Factory : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T = YearReviewViewModel() as T
    }
}
