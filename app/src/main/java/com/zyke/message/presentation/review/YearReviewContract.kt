package com.zyke.message.presentation.review

import com.zyke.message.domain.model.ClassifiedMessage
import com.zyke.message.domain.review.YearInReview
import java.time.LocalDate
import java.time.ZoneId

/** The "Your year" page: which year is chosen, the years that have data and the review worked out for the chosen one. */
object YearReviewContract {
    data class State(
        val zone: ZoneId,
        val today: LocalDate,
        /** The year the page was opened for; the list of [years] falls back to it while nothing is worked out. */
        val opened: Int,
        val chosen: Int = opened,
        val messages: List<ClassifiedMessage> = emptyList(),
        val years: List<Int> = listOf(opened),
        /** Null until the first review is ready; a later year keeps the earlier one on show until it is. */
        val review: YearInReview? = null
    )

    sealed interface Intent {
        /** The page opened for [year]: that year is chosen and nothing from an earlier opening is kept. */
        data class Opened(val year: Int) : Intent
        data class MessagesChanged(val messages: List<ClassifiedMessage>) : Intent
        data class YearChosen(val year: Int) : Intent
        data object ShareTapped : Intent
    }

    sealed interface Effect {
        /** Make the picture of [review] and hand it to the share sheet. */
        data class ShareCard(val review: YearInReview, val today: LocalDate) : Effect
    }
}

/** The years to choose from: those with data, or just the opened one when there are none. */
internal fun YearReviewContract.State.withYears(found: List<Int>): YearReviewContract.State = copy(years = found.ifEmpty { listOf(opened) })
