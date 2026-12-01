package com.zyke.message.presentation.contacts

import com.zyke.message.domain.contacts.PartialDate
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ContactFormatTest {
    private val today = LocalDate.of(2026, 12, 1)

    @Test
    fun aBirthdayThatComesRoundSoonIsDescribed() {
        assertEquals("Today", ContactFormat.untilNext(PartialDate(12, 1, 1990), today))
        assertEquals("Tomorrow", ContactFormat.untilNext(PartialDate(12, 2), today))
        assertEquals("In 12 days", ContactFormat.untilNext(PartialDate(12, 13), today))
    }

    @Test
    fun aDateFurtherThanAMonthAwayIsNotDescribed() {
        assertNull(ContactFormat.untilNext(PartialDate(6, 15), today))
        assertNull(ContactFormat.untilNext(PartialDate(11, 30), today))
    }

    @Test
    fun aDatePastThisYearCountsToNextYear() {
        assertEquals(31L, ContactFormat.daysUntilNext(PartialDate(1, 1), today))
        assertEquals("In 30 days", ContactFormat.untilNext(PartialDate(12, 31), today))
    }

    @Test
    fun theTwentyNinthOfFebruaryFallsOnTheTwentyEighthInACommonYear() {
        assertEquals(89L, ContactFormat.daysUntilNext(PartialDate(2, 29, 2000), today))
    }

    @Test
    fun aDayThatDoesNotExistInTheMonthIsClamped() {
        assertEquals(29L, ContactFormat.daysUntilNext(PartialDate(4, 31), LocalDate.of(2026, 4, 1)))
    }
}
