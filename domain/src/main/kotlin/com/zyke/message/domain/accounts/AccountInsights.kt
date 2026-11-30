package com.zyke.message.domain.accounts

import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** How long ago an account's balance was stated, in words. */
object AccountInsights {
    /** "today", "yesterday", "5 days ago", "3 weeks ago", "2 months ago". */
    fun age(asOf: LocalDate, today: LocalDate): String {
        val days = ChronoUnit.DAYS.between(asOf, today)
        return when {
            days <= 0L -> "today"
            days == 1L -> "yesterday"
            days < 14L -> "$days days ago"
            days < 60L -> "${days / 7} weeks ago"
            else -> "${days / 30} months ago"
        }
    }
}
