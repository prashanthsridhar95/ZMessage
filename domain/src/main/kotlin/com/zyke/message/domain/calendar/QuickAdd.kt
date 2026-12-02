package com.zyke.message.domain.calendar

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.Month

/** What "Lunch tomorrow 1pm" meant. Every part but [title] is null when the words did not say it. */
data class QuickAddResult(
    val title: String,
    val date: LocalDate? = null,
    val start: LocalTime? = null,
    val end: LocalTime? = null,
    val durationMinutes: Int? = null,
    val allDay: Boolean = false,
    val location: String? = null,
    val repeat: RepeatRule? = null
) {
    /** Whether anything but a title was understood (the editor then shows what it understood). */
    val understood: Boolean get() = date != null || start != null || allDay || location != null || repeat != null || durationMinutes != null
}

/**
 * Natural language, kept light: "Lunch tomorrow 1pm", "Dentist Fri 4:30pm for 45 min", "Rent 1 jan all day every month", "Gym every mon 7am",
 * "Call mum 12/12 6pm @ home". Dates are day first (12/12, 3 jan); a weekday means the next one after today. What is not understood stays
 * in the title, so nothing is lost. Pure: [today] is passed in.
 */
object QuickAdd {
    private const val NOON = 12
    private const val HALF_DAY = 12
    private const val MAX_HOUR = 23
    private const val EVENING = 19
    private const val DAYS_IN_WEEK = 7
    private const val MINUTES_IN_HOUR = 60
    private const val CENTURY = 100
    private const val RANGE_START_PERIOD = 2
    private const val RANGE_END_HOUR = 3
    private const val RANGE_END_MINUTE = 4
    private const val RANGE_END_PERIOD = 5
    private const val FIRST_YEAR = 2000

    private val months = Month.entries.associateBy { it.name.take(3).lowercase() }
    private const val MONTH_WORDS = "jan(?:uary)?|feb(?:ruary)?|mar(?:ch)?|apr(?:il)?|may|jun(?:e)?|jul(?:y)?|" +
        "aug(?:ust)?|sep(?:t(?:ember)?)?|oct(?:ober)?|nov(?:ember)?|dec(?:ember)?"
    private const val DAY_WORDS = "mon(?:day)?|tue(?:s(?:day)?)?|wed(?:nesday)?|thu(?:r(?:s(?:day)?)?)?|" +
        "fri(?:day)?|sat(?:urday)?|sun(?:day)?"
    private val days = mapOf(
        "mon" to DayOfWeek.MONDAY, "tue" to DayOfWeek.TUESDAY, "wed" to DayOfWeek.WEDNESDAY, "thu" to DayOfWeek.THURSDAY,
        "fri" to DayOfWeek.FRIDAY, "sat" to DayOfWeek.SATURDAY, "sun" to DayOfWeek.SUNDAY
    )

    private val ci = setOf(RegexOption.IGNORE_CASE)
    private val allDayWord = Regex("""\ball[\s-]?day\b""", ci)
    private val everyDay = Regex("""\b(?:every\s*day|daily)\b""", ci)
    private val everyWeek = Regex("""\b(?:every\s*week|weekly)\b""", ci)
    private val everyMonth = Regex("""\b(?:every\s*month|monthly)\b""", ci)
    private val everyYear = Regex("""\b(?:every\s*year|yearly|annually)\b""", ci)
    private val everyWeekday = Regex("""\bevery\s+($DAY_WORDS)\b""", ci)
    private val duration = Regex("""\bfor\s+(\d{1,2}(?:\.\d)?)\s*(hours?|hrs?|h|minutes?|mins?|m)\b""", ci)
    private val range = Regex(
        """\b(?:at\s+|from\s+)?(\d{1,2})(?::(\d{2}))?\s*(am|pm)?\s*(?:-|to|until)\s*(\d{1,2})(?::(\d{2}))?\s*(am|pm)\b""", ci
    )
    private val clock12 = Regex("""\b(?:at\s+)?(\d{1,2})(?::(\d{2}))?\s*(am|pm)\b""", ci)
    private val clock24 = Regex("""\b(?:at\s+)?([01]?\d|2[0-3]):([0-5]\d)\b""", ci)
    private val bareAt = Regex("""\bat\s+(\d{1,2})\b(?!\s*[/:])""", ci)
    private val noonWord = Regex("""\b(?:at\s+)?(noon|midnight)\b""", ci)
    private val tonight = Regex("""\btonight\b""", ci)
    private val relative = Regex("""\b(today|tomorrow|tmrw|day after tomorrow)\b""", ci)
    private val inDays = Regex("""\bin\s+(\d{1,2})\s+(days?|weeks?)\b""", ci)
    private val weekday = Regex("""\b(?:(next|this)\s+)?($DAY_WORDS)\b""", ci)
    private val dayMonth = Regex("""\b(\d{1,2})(?:st|nd|rd|th)?\s+($MONTH_WORDS)\b(?:\s+(\d{4}))?""", ci)
    private val monthDay = Regex("""\b($MONTH_WORDS)\s+(\d{1,2})(?:st|nd|rd|th)?\b(?:,?\s+(\d{4}))?""", ci)
    private val slashDate = Regex("""\b(\d{1,2})/(\d{1,2})(?:/(\d{2,4}))?\b""")
    private val isoDate = Regex("""\b(\d{4})-(\d{2})-(\d{2})\b""")
    private val place = Regex("""\s@\s*(.+)$""")
    private val atPlace = Regex("""\s(?:at|in)\s+([A-Z][^\n]*?)\s*$""")

    private class Work(var text: String) {
        fun take(regex: Regex): MatchResult? {
            val match = regex.find(text) ?: return null
            text = text.removeRange(match.range)
            return match
        }
    }

    fun parse(input: String, today: LocalDate): QuickAddResult {
        val work = Work(" ${input.trim()}")
        val location = work.text.let { place.find(it) }?.also { work.text = work.text.removeRange(it.range) }?.groupValues?.get(1)?.trim()
        val allDay = work.take(allDayWord) != null
        val repeat = takeRepeat(work)
        val minutes = takeDuration(work)
        val times = takeTimes(work)
        val date = takeDate(work, today) ?: if (times.start != null && times.tonightWord) today else null
        val spoken = if (location == null) takeAtPlace(work) else null
        val title = work.text.replace(Regex("""\s+"""), " ").trim().trim(',', '-', ':').trim()
        val start = times.start
        return QuickAddResult(
            title = title.ifEmpty { input.trim() }, date = date, start = if (allDay) null else start,
            end = if (allDay) null else times.end, durationMinutes = minutes.takeIf { start != null && times.end == null && !allDay },
            allDay = allDay || (date != null && start == null && minutes == null),
            location = (location ?: spoken)?.takeIf { it.isNotEmpty() }, repeat = repeat?.let { withAnchor(it, date, today) }
        )
    }

    /** "Lunch at Cafe Coffee Day": a capitalised place after "at" (or "in"), once the times and days are out of the words. */
    private fun takeAtPlace(work: Work): String? {
        val match = atPlace.find(work.text) ?: return null
        val name = match.groupValues[1].trim().trimEnd(',', '.')
        if (name.isEmpty() || work.text.removeRange(match.range).isBlank()) return null
        work.text = work.text.removeRange(match.range)
        return name
    }

    private fun withAnchor(rule: RepeatRule, date: LocalDate?, today: LocalDate): RepeatRule {
        val anchor = date ?: today
        return when {
            rule.frequency == RepeatFrequency.WEEKLY && rule.days.isEmpty() -> rule.copy(days = setOf(anchor.dayOfWeek))
            rule.frequency == RepeatFrequency.MONTHLY && rule.monthDay == null -> rule.copy(monthDay = anchor.dayOfMonth)
            else -> rule
        }
    }

    private fun takeRepeat(work: Work): RepeatRule? {
        work.take(everyWeekday)?.let { match ->
            val day = days.getValue(match.groupValues[1].lowercase().take(3))
            return RepeatRule(RepeatFrequency.WEEKLY, days = setOf(day))
        }
        val picked = listOf(
            everyDay to RepeatFrequency.DAILY, everyWeek to RepeatFrequency.WEEKLY,
            everyMonth to RepeatFrequency.MONTHLY, everyYear to RepeatFrequency.YEARLY
        ).firstOrNull { (regex, _) -> work.take(regex) != null }
        return picked?.let { RepeatRule(it.second) }
    }

    private fun takeDuration(work: Work): Int? {
        val match = work.take(duration) ?: return null
        val value = match.groupValues[1].toDoubleOrNull() ?: return null
        val hours = match.groupValues[2].lowercase().startsWith("h")
        return (if (hours) value * MINUTES_IN_HOUR else value).toInt().takeIf { it > 0 }
    }

    private class Times(val start: LocalTime?, val end: LocalTime?, val tonightWord: Boolean = false)

    private fun takeTimes(work: Work): Times {
        work.take(range)?.let { m ->
            val parts = m.destructured.toList()
            val endPeriod = parts[RANGE_END_PERIOD].lowercase()
            val startPeriod = parts[RANGE_START_PERIOD].lowercase().ifEmpty { endPeriod }
            val start = time(parts[0], parts[1], startPeriod)
            val end = time(parts[RANGE_END_HOUR], parts[RANGE_END_MINUTE], endPeriod)
            if (start != null && end != null) return Times(start, end)
        }
        val simple = work.take(clock12)?.let { time(it.groupValues[1], it.groupValues[2], it.groupValues[3].lowercase()) }
            ?: work.take(clock24)?.let { time(it.groupValues[1], it.groupValues[2], "") }
            ?: work.take(noonWord)?.let { if (it.groupValues[1].lowercase() == "noon") LocalTime.NOON else LocalTime.MIDNIGHT }
            ?: work.take(bareAt)?.let { guess(it.groupValues[1].toIntOrNull()) }
        if (simple != null) return Times(simple, null)
        return if (work.take(tonight) != null) Times(LocalTime.of(EVENING, 0), null, tonightWord = true) else Times(null, null)
    }

    /** "at 5" has no am or pm: 1 to 7 is the afternoon, 8 to 11 the morning, 12 noon. */
    private fun guess(hour: Int?): LocalTime? = when (hour) {
        null -> null
        in 1..7 -> LocalTime.of(hour + HALF_DAY, 0)
        in 8..11 -> LocalTime.of(hour, 0)
        NOON -> LocalTime.NOON
        else -> null
    }

    private fun time(hourText: String, minuteText: String, period: String): LocalTime? {
        val hour = hourText.toIntOrNull() ?: return null
        val minute = if (minuteText.isEmpty()) 0 else minuteText.toIntOrNull() ?: return null
        val h24 = when {
            period.isEmpty() -> hour
            hour !in 1..HALF_DAY -> return null
            period == "am" -> hour % HALF_DAY
            else -> hour % HALF_DAY + HALF_DAY
        }
        return if (h24 in 0..MAX_HOUR && minute in 0 until MINUTES_IN_HOUR) LocalTime.of(h24, minute) else null
    }

    private fun takeDate(work: Work, today: LocalDate): LocalDate? =
        work.take(isoDate)?.let { iso ->
            val (year, month, day) = iso.destructured
            runCatching { LocalDate.of(year.toInt(), month.toInt(), day.toInt()) }.getOrNull()
        }
            ?: work.take(relative)?.let { relativeDay(it.groupValues[1].lowercase(), today) }
            ?: work.take(inDays)?.let { inDays(it, today) }
            ?: work.take(dayMonth)?.let { calendarDay(it.groupValues[1], it.groupValues[2], it.groupValues[3], today) }
            ?: work.take(monthDay)?.let { calendarDay(it.groupValues[2], it.groupValues[1], it.groupValues[3], today) }
            ?: work.take(slashDate)?.let { slash(it, today) }
            ?: work.take(weekday)?.let { nextWeekday(it.groupValues[2].lowercase().take(3), today) }

    private fun relativeDay(word: String, today: LocalDate): LocalDate = when (word) {
        "today" -> today
        "day after tomorrow" -> today.plusDays(2)
        else -> today.plusDays(1)
    }

    private fun inDays(match: MatchResult, today: LocalDate): LocalDate? {
        val n = match.groupValues[1].toLongOrNull() ?: return null
        return today.plusDays(if (match.groupValues[2].lowercase().startsWith("w")) n * DAYS_IN_WEEK else n)
    }

    private fun nextWeekday(code: String, today: LocalDate): LocalDate {
        val target = days.getValue(code)
        var ahead = (target.value - today.dayOfWeek.value + DAYS_IN_WEEK) % DAYS_IN_WEEK
        if (ahead == 0) ahead = DAYS_IN_WEEK
        return today.plusDays(ahead.toLong())
    }

    private fun slash(match: MatchResult, today: LocalDate): LocalDate? {
        val day = match.groupValues[1].toIntOrNull() ?: return null
        val month = match.groupValues[2].toIntOrNull() ?: return null
        val monthName = Month.of(month.coerceIn(1, HALF_DAY)).name.take(3)
        return calendarDay(day.toString(), monthName, match.groupValues[3], today, month in 1..HALF_DAY)
    }

    private fun calendarDay(dayText: String, monthText: String, yearText: String, today: LocalDate, valid: Boolean = true): LocalDate? {
        val month = months[monthText.lowercase().take(3)]?.takeIf { valid } ?: return null
        val day = dayText.toIntOrNull() ?: return null
        val explicit = yearText.toIntOrNull()?.let { if (it < CENTURY) FIRST_YEAR + it else it }
        val candidate = runCatching { LocalDate.of(explicit ?: today.year, month, day) }.getOrNull() ?: return null
        return if (explicit == null && candidate.isBefore(today)) candidate.plusYears(1) else candidate
    }
}
