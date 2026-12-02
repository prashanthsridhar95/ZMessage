package com.zyke.message.presentation.contacts

import com.zyke.message.domain.calendar.DeviceEvent
import com.zyke.message.domain.contacts.ContactEmail
import com.zyke.message.domain.contacts.ContactEvent
import com.zyke.message.domain.contacts.ContactPhone
import com.zyke.message.domain.contacts.EmailKind
import com.zyke.message.domain.contacts.EventKind
import com.zyke.message.domain.contacts.PartialDate
import com.zyke.message.domain.contacts.PhoneKind
import java.time.Instant
import java.time.LocalDate
import java.time.Month
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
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

    /** "turns 34" for a birthday with a known year, counted at its next coming round; null when the year is not known. */
    fun turning(date: PartialDate, today: LocalDate): String? {
        val year = date.year ?: return null
        val next = today.plusDays(daysUntilNext(date, today)).year
        return (next - year).takeIf { it > 0 }?.let { "turns $it" }
    }

    /** When a text came: "Today, 9:41 am", "Yesterday, ...", a weekday within the week, else the date. */
    fun stamp(millis: Long, now: Long, zone: ZoneId = ZoneId.systemDefault(), locale: Locale = Locale.getDefault()): String {
        val moment = Instant.ofEpochMilli(millis).atZone(zone)
        val days = ChronoUnit.DAYS.between(moment.toLocalDate(), Instant.ofEpochMilli(now).atZone(zone).toLocalDate())
        val time = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale).format(moment)
        return when {
            days == 0L -> "Today, $time"
            days == 1L -> "Yesterday, $time"
            days in 2L..6L -> moment.dayOfWeek.getDisplayName(TextStyle.SHORT, locale) + ", " + time
            else -> DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale).format(moment)
        }
    }

    /** "Fri 5 Dec, 11:00 am", or "Fri 5 Dec, all day". */
    fun eventTime(event: DeviceEvent, zone: ZoneId = ZoneId.systemDefault(), locale: Locale = Locale.getDefault()): String {
        val day = event.startDate(zone)
        val label = day.dayOfWeek.getDisplayName(TextStyle.SHORT, locale) + " " + day.dayOfMonth + " " +
            day.month.getDisplayName(TextStyle.SHORT, locale)
        if (event.allDay) return "$label, all day"
        val time = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale)
            .format(Instant.ofEpochMilli(event.startMillis).atZone(zone))
        return "$label, $time"
    }
}
