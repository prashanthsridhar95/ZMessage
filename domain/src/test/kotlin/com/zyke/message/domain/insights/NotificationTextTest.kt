package com.zyke.message.domain.insights

import com.zyke.message.domain.forecast.UpcomingOutflow
import com.zyke.message.domain.model.MessageCategory
import com.zyke.message.domain.privacy.AmountMasker
import java.math.BigDecimal
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NotificationTextTest {
    private val rent = DigestItem(DigestKind.REMINDER, "Rent", "today", BigDecimal("500"), urgent = true)
    private val order = DigestItem(DigestKind.ORDER, "Parcel", "out for delivery")

    @Test
    fun theDigestHeadlineCountsThingsAndThoseDueNow() {
        assertEquals("All clear", DigestNotificationText.headline(emptyList()))
        assertEquals("1 thing today", DigestNotificationText.headline(listOf(rent)))
        assertEquals("2 things today · 1 due now", DigestNotificationText.headline(listOf(rent, order)))
        assertEquals("2 things today", DigestNotificationText.headline(listOf(order, order)))
        assertEquals("All clear · Mon 2 Mar", DigestNotificationText.title("All clear", "Mon 2 Mar"))
    }

    @Test
    fun aDigestLineIsTitleAmountAndDetailAndIsMaskedWhenAmountsAreHidden() {
        assertEquals("Rent · ₹500 · today", DigestNotificationText.line(rent, hide = false))
        assertEquals("Parcel · out for delivery", DigestNotificationText.line(order, hide = false))
        assertEquals(AmountMasker.mask("Rent · ₹500 · today"), DigestNotificationText.line(rent, hide = true))
    }

    @Test
    fun theOpeningLineWinsThePreviewThenTheFirstThingThenTheQuietDayLine() {
        assertEquals("Good morning", DigestNotificationText.preview("Good morning", listOf(rent), hide = false))
        assertEquals("Rent · ₹500 · today", DigestNotificationText.preview(null, listOf(rent, order), hide = false))
        assertEquals("Nothing due or on today", DigestNotificationText.preview(null, emptyList(), hide = false))
        assertEquals("Nothing due or on today", DigestNotificationText.EMPTY_LINE)
    }

    @Test
    fun maskingHidesAmountsOnlyWhenAsked() {
        assertEquals("Pay ₹500", DigestNotificationText.mask("Pay ₹500", hide = false))
        assertEquals(AmountMasker.mask("Pay ₹500"), DigestNotificationText.mask("Pay ₹500", hide = true))
    }

    private fun week(spent: String, last: String, top: MessageCategory? = null, biggest: WeeklyPayment? = null) = WeeklySummary(
        spent = BigDecimal(spent), spentLastWeek = BigDecimal(last), topCategory = top, topCategoryAmount = BigDecimal("200"),
        biggest = biggest, dueNext = UpcomingOutflow(LocalDate.of(2025, 3, 6), LocalDate.of(2025, 3, 12), emptyList())
    )

    @Test
    fun theWeeklyHeadlineAndChange() {
        val more = week("300", "200")
        assertEquals("Spent ₹300 this week", WeeklyNotificationText.headline(more))
        assertEquals("50% more than last week", WeeklyNotificationText.change(more))
        assertEquals("50% less than last week", WeeklyNotificationText.change(week("100", "200")))
        assertNull(WeeklyNotificationText.change(week("100", "0")))
    }

    @Test
    fun theWeeklyLinesFollowWhatIsThere() {
        val full = week("300", "200", MessageCategory.FOOD, WeeklyPayment("Swiggy", BigDecimal("120")))
        assertEquals(
            listOf("That is 50% more than last week", "Most on Food: ₹200", "Biggest: Swiggy, ₹120", "Nothing due next week"),
            WeeklyNotificationText.lines(full)
        )
        assertEquals(listOf("Last week: ₹0", "Nothing due next week"), WeeklyNotificationText.lines(week("100", "0")))
    }
}
