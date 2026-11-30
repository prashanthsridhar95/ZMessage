package com.zyke.message.domain.accounts

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class AccountInsightsTest {
    private val d = LocalDate.of(2026, 10, 31)
    @Test fun age() {
        assertEquals("today", AccountInsights.age(d, d))
        assertEquals("yesterday", AccountInsights.age(d.minusDays(1), d))
        assertEquals("5 days ago", AccountInsights.age(d.minusDays(5), d))
        assertEquals("3 weeks ago", AccountInsights.age(d.minusDays(21), d))
        assertEquals("3 months ago", AccountInsights.age(d.minusDays(95), d))
    }
}
