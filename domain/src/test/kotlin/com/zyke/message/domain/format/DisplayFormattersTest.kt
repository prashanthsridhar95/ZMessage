package com.zyke.message.domain.format

import java.math.BigDecimal
import java.time.LocalDate
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class DisplayFormattersTest {
    private val today = LocalDate.of(2025, 3, 5)

    @Test
    fun rupeesShowFractionsOnlyWhenTheyAreThere() {
        assertEquals("₹1,234", DisplayFormatters.rupees(BigDecimal("1234.00"), Locale.US))
        assertEquals("₹1,234.50", DisplayFormatters.rupees(BigDecimal("1234.5"), Locale.US))
        assertEquals("₹7.00", DisplayFormatters.rupeesFixed(BigDecimal("7"), 2, Locale.US))
        assertEquals("₹12", DisplayFormatters.rupees("12"))
        assertEquals("₹abc", DisplayFormatters.rupees("abc"))
    }

    @Test
    fun countsAgreeWithTheirNoun() {
        assertEquals("1 payment", DisplayFormatters.count(1, "payment", "payments"))
        assertEquals("0 payments", DisplayFormatters.count(0, "payment", "payments"))
        assertEquals("3 payments", DisplayFormatters.count(3, "payment", "payments"))
    }

    @Test
    fun dueLabelsReadAsDaysThenADate() {
        assertEquals("Due today", DisplayFormatters.dueLabel(today, today, Locale.ENGLISH))
        assertEquals("Due tomorrow", DisplayFormatters.dueLabel(today.plusDays(1), today, Locale.ENGLISH))
        assertEquals("Due in 7 days", DisplayFormatters.dueLabel(today.plusDays(7), today, Locale.ENGLISH))
        assertEquals("Due 20 Mar", DisplayFormatters.dueLabel(LocalDate.of(2025, 3, 20), today, Locale.ENGLISH))
        assertTrue(DisplayFormatters.isUrgent(today.plusDays(3), today))
        assertFalse(DisplayFormatters.isUrgent(today.plusDays(4), today))
    }

    @Test
    fun formattersAreBuiltOncePerPatternAndLocale() {
        assertSame(FormatCache.pattern("d MMM", Locale.US), FormatCache.pattern("d MMM", Locale.US))
    }
}
