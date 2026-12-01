package com.zyke.message.presentation.contacts

import com.zyke.message.domain.contacts.ContactEmail
import com.zyke.message.domain.contacts.ContactEvent
import com.zyke.message.domain.contacts.ContactPhone
import com.zyke.message.domain.contacts.EmailKind
import com.zyke.message.domain.contacts.EventKind
import com.zyke.message.domain.contacts.PartialDate
import com.zyke.message.domain.contacts.PhoneKind
import java.time.LocalDate
import java.time.Month
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import java.time.format.TextStyle
import java.util.Locale

/** The words the contact pages use for kinds and dates. */
internal object ContactFormat {
    fun phoneKind(kind: PhoneKind): String = when (kind) {
        PhoneKind.MOBILE -> "Mobile"
        PhoneKind.HOME -> "Home"
        PhoneKind.WORK -> "Work"
        PhoneKind.MAIN -> "Main"
        PhoneKind.OTHER -> "Other"
    }

    fun emailKind(kind: EmailKind): String = when (kind) {
        EmailKind.HOME -> "Home"
        EmailKind.WORK -> "Work"
        EmailKind.OTHER -> "Other"
    }

    fun phoneLabel(phone: ContactPhone): String = phone.label ?: phoneKind(phone.kind)

    fun emailLabel(email: ContactEmail): String = email.label ?: emailKind(email.kind)

    fun eventLabel(event: ContactEvent): String = event.label ?: if (event.kind == EventKind.ANNIVERSARY) "Anniversary" else "Date"

    /** "Today", "Tomorrow" or "In 12 days" when [date] next falls within a month of [today]; null when it is further away. */
    fun untilNext(date: PartialDate, today: LocalDate): String? {
        val days = daysUntilNext(date, today)
        return when {
            days == 0L -> "Today"
            days == 1L -> "Tomorrow"
            days <= SOON_DAYS -> "In $days days"
            else -> null
        }
    }

    /** Days from [today] to the next time [date] comes round (today counts as 0); 29 February falls on the 28th in a common year. */
    fun daysUntilNext(date: PartialDate, today: LocalDate): Long {
        fun on(year: Int): LocalDate {
            val month = YearMonth.of(year, date.month)
            return month.atDay(minOf(date.day, month.lengthOfMonth()))
        }
        val thisYear = on(today.year)
        return ChronoUnit.DAYS.between(today, if (thisYear.isBefore(today)) on(today.year + 1) else thisYear)
    }

    private const val SOON_DAYS = 30L

    /** "17 May 1990", or "17 May" when the year is not known. */
    fun date(date: PartialDate, locale: Locale = Locale.getDefault()): String {
        val month = Month.of(date.month).getDisplayName(TextStyle.FULL, locale)
        return date.year?.let { "${date.day} $month $it" } ?: "${date.day} $month"
    }
}
