package com.zyke.message.domain.calendar

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

enum class RepeatFrequency { DAILY, WEEKLY, MONTHLY, YEARLY }

/**
 * The common repeat patterns, as the editor builds them. [days] is for weekly rules; [monthDay] (the 12th) or [nth] with one day in [days]
 * (the second Tuesday, `-1` the last Friday) is for monthly ones. The rule ends at [until] (inclusive) or after [count] times, or never.
 */
data class RepeatRule(
    val frequency: RepeatFrequency,
    val interval: Int = 1,
    val days: Set<DayOfWeek> = emptySet(),
    val monthDay: Int? = null,
    val nth: Int? = null,
    val until: LocalDate? = null,
    val count: Int? = null
) {
    init {
        require(interval >= 1) { "interval" }
    }
}

/** Reads, writes and describes the RFC 5545 `RRULE` the calendar provider stores; only the common patterns are understood. */
object Recurrence {
    private val dayCodes = mapOf(
        "MO" to DayOfWeek.MONDAY, "TU" to DayOfWeek.TUESDAY, "WE" to DayOfWeek.WEDNESDAY, "TH" to DayOfWeek.THURSDAY,
        "FR" to DayOfWeek.FRIDAY, "SA" to DayOfWeek.SATURDAY, "SU" to DayOfWeek.SUNDAY
    )
    private val allowedKeys = setOf("FREQ", "INTERVAL", "BYDAY", "BYMONTHDAY", "UNTIL", "COUNT", "WKST")
    private val ordinalDay = Regex("""^(-?\d)?([A-Z]{2})$""")
    private const val UNTIL_DATE_LENGTH = 8

    /** The rule [rrule] says, or null when it is blank or uses something the editor cannot show (it is then kept as it is). */
    fun parse(rrule: String?): RepeatRule? {
        val text = rrule?.trim()?.removePrefix("RRULE:")?.takeIf { it.isNotEmpty() } ?: return null
        return runCatching { parseStrict(text) }.getOrNull()
    }

    /** Throws (and [parse] answers null) for anything the editor does not understand. */
    private fun parseStrict(text: String): RepeatRule {
        val parts = text.split(';').filter { it.isNotBlank() }.associate { part ->
            part.substringBefore('=').uppercase() to part.substringAfter('=', "")
        }
        require(parts.keys.all { it in allowedKeys }) { "key" }
        val frequency = requireNotNull(RepeatFrequency.entries.firstOrNull { it.name == parts["FREQ"]?.uppercase() }) { "freq" }
        val (days, nth) = parseDays(parts["BYDAY"])
        val until = parts["UNTIL"]?.let { requireNotNull(parseUntil(it)) { "until" } }
        val count = parts["COUNT"]?.let { requireNotNull(it.toIntOrNull()) { "count" } }
        require(until == null || count == null) { "both" }
        return RepeatRule(
            frequency, parts["INTERVAL"]?.let { requireNotNull(it.toIntOrNull()) { "interval" } } ?: 1,
            days, parts["BYMONTHDAY"]?.let { requireNotNull(it.toIntOrNull()) { "monthday" } }, nth, until, count
        )
    }

    /** The weekdays and the one ordinal ("2" of "2TU"); throws for a BYDAY that is not understood. */
    private fun parseDays(value: String?): Pair<Set<DayOfWeek>, Int?> {
        if (value.isNullOrBlank()) return emptySet<DayOfWeek>() to null
        val days = LinkedHashSet<DayOfWeek>()
        var nth: Int? = null
        for (token in value.split(',')) {
            val match = requireNotNull(ordinalDay.matchEntire(token.trim().uppercase())) { "byday" }
            days += requireNotNull(dayCodes[match.groupValues[2]]) { "day" }
            match.groupValues[1].toIntOrNull()?.let { nth = it }
        }
        require(nth == null || days.size == 1) { "ordinal" }
        return days to nth
    }

    private fun parseUntil(value: String): LocalDate? =
        if (value.length < UNTIL_DATE_LENGTH) null
        else runCatching { LocalDate.parse(value.take(UNTIL_DATE_LENGTH), DateTimeFormatter.BASIC_ISO_DATE) }.getOrNull()

    /** The `RRULE` text for [rule]; [allDay] picks the date form of UNTIL, otherwise the end of that day in UTC. */
    fun build(rule: RepeatRule, allDay: Boolean): String {
        val parts = ArrayList<String>()
        parts += "FREQ=${rule.frequency.name}"
        if (rule.interval > 1) parts += "INTERVAL=${rule.interval}"
        if (rule.days.isNotEmpty()) {
            val prefix = rule.nth?.toString().orEmpty()
            parts += "BYDAY=" + rule.days.sortedBy { it.value }.joinToString(",") { prefix + code(it) }
        }
        rule.monthDay?.let { parts += "BYMONTHDAY=$it" }
        rule.until?.let {
            val day = DateTimeFormatter.BASIC_ISO_DATE.format(it)
            parts += "UNTIL=" + if (allDay) day else "${day}T235959Z"
        }
        rule.count?.let { parts += "COUNT=$it" }
        return parts.joinToString(";")
    }

    private fun code(day: DayOfWeek): String = dayCodes.entries.first { it.value == day }.key

    /** The same series ending the day before [firstGone], for "this and the following" deletes; null when nothing of it would be left. */
    fun endedBefore(rrule: String, firstGone: LocalDate, seriesStart: LocalDate, allDay: Boolean): String? {
        val rule = parse(rrule) ?: return null
        val last = firstGone.minusDays(1)
        if (last < seriesStart) return null
        return build(rule.copy(until = last, count = null), allDay)
    }

    /** The choices the editor lists for an event starting [start]: none, every day, week, month, year. Custom is built on top of these. */
    fun presets(start: LocalDate): List<RepeatRule?> = listOf(
        null,
        RepeatRule(RepeatFrequency.DAILY),
        RepeatRule(RepeatFrequency.WEEKLY, days = setOf(start.dayOfWeek)),
        RepeatRule(RepeatFrequency.MONTHLY, monthDay = start.dayOfMonth),
        RepeatRule(RepeatFrequency.YEARLY)
    )

    /** Whether [rule] is exactly one of [presets] for [start] (otherwise the editor shows "Custom"). */
    fun isPreset(rule: RepeatRule?, start: LocalDate): Boolean = presets(start).any { it == rule }

    /** A short sentence for [rule]: "Every 2 weeks on Mon, Wed, until 5 Jan 2027". */
    fun summary(rule: RepeatRule?, locale: Locale = Locale.getDefault()): String {
        if (rule == null) return "Does not repeat"
        val every = if (rule.interval == 1) "Every " else "Every ${rule.interval} "
        val base = when (rule.frequency) {
            RepeatFrequency.DAILY -> if (rule.interval == 1) "Every day" else "${every}days"
            RepeatFrequency.WEEKLY -> weekly(rule, every, locale)
            RepeatFrequency.MONTHLY -> monthly(rule, every, locale)
            RepeatFrequency.YEARLY -> if (rule.interval == 1) "Every year" else "${every}years"
        }
        val end = when {
            rule.until != null -> ", until " + DateTimeFormatter.ofPattern("d MMM yyyy", locale).format(rule.until)
            rule.count != null -> if (rule.count == 1) ", once" else ", ${rule.count} times"
            else -> ""
        }
        return base + end
    }

    private fun weekly(rule: RepeatRule, every: String, locale: Locale): String {
        val unit = if (rule.interval == 1) "week" else "weeks"
        if (rule.days.isEmpty()) return "$every$unit"
        val names = rule.days.sortedBy { it.value }.joinToString(", ") { it.getDisplayName(TextStyle.SHORT, locale) }
        return "$every$unit on $names"
    }

    private fun monthly(rule: RepeatRule, every: String, locale: Locale): String {
        val unit = if (rule.interval == 1) "Monthly" else "${every}months"
        val nth = rule.nth
        val day = rule.days.firstOrNull()
        return when {
            nth != null && day != null -> "$unit on the ${ordinal(nth)} ${day.getDisplayName(TextStyle.FULL, locale)}"
            rule.monthDay != null -> "$unit on the ${ordinal(rule.monthDay)}"
            else -> unit
        }
    }

    /** 1 -> "1st", 22 -> "22nd", -1 -> "last". */
    fun ordinal(n: Int): String {
        if (n == -1) return "last"
        val tens = n % 100
        val suffix = if (tens in 11..13) "th" else when (n % 10) { 1 -> "st"; 2 -> "nd"; 3 -> "rd"; else -> "th" }
        return "$n$suffix"
    }
}
