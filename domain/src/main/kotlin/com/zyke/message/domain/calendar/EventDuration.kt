package com.zyke.message.domain.calendar

import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/** The RFC 5545 durations the provider stores for repeating events (they have a DURATION and no end time), and the end of a series. */
object EventDuration {
    private val pattern = Regex("""^P(?:(\d+)W)?(?:(\d+)D)?(?:T(?:(\d+)H)?(?:(\d+)M)?(?:(\d+)S)?)?$""")
    private const val SECOND_MS = 1000L
    private const val MINUTE_MS = 60 * SECOND_MS
    private const val HOUR_MS = 60 * MINUTE_MS
    private const val DAY_MS = 24 * HOUR_MS
    private const val WEEK_MS = 7 * DAY_MS
    private val untilStamp = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'").withZone(ZoneOffset.UTC)
    private val untilDay = DateTimeFormatter.ofPattern("yyyyMMdd").withZone(ZoneOffset.UTC)

    /** "PT1H" or "P3600S" in milliseconds, or null for text that is not a duration. */
    fun parse(text: String?): Long? {
        val value = text?.trim()?.uppercase()?.takeIf { it.length > 1 } ?: return null
        val seconds = value.removePrefix("P").removeSuffix("S").takeIf { value.endsWith("S") && value.all { c -> c.isDigit() || c == 'P' || c == 'S' } }
        if (seconds != null) return seconds.toLongOrNull()?.times(SECOND_MS)
        val match = pattern.matchEntire(value) ?: return null
        val g = match.groupValues.drop(1).map { it.toLongOrNull() ?: 0L }
        return g[0] * WEEK_MS + g[1] * DAY_MS + g[2] * HOUR_MS + g[3] * MINUTE_MS + g[4] * SECOND_MS
    }

    /** The text to store for a repeating event of [millis]: whole days as "P2D" when [allDay], else seconds ("P3600S"). */
    fun format(millis: Long, allDay: Boolean): String =
        if (allDay) "P${maxOf(1L, millis / DAY_MS)}D" else "P${maxOf(0L, millis / SECOND_MS)}S"

    /**
     * [rrule] ended just before the occurrence starting at [instanceStartMillis]: its COUNT and UNTIL are dropped and a new UNTIL put in,
     * everything else kept as it was (so a rule the editor cannot show still works). All-day events end the day before.
     */
    fun endedBefore(rrule: String, instanceStartMillis: Long, allDay: Boolean): String {
        val kept = rrule.removePrefix("RRULE:").split(';').filter { it.isNotBlank() && !it.uppercase().startsWith("UNTIL=") && !it.uppercase().startsWith("COUNT=") }
        val until = if (allDay) untilDay.format(Instant.ofEpochMilli(instanceStartMillis - DAY_MS)) else untilStamp.format(Instant.ofEpochMilli(instanceStartMillis - SECOND_MS))
        return (kept + "UNTIL=$until").joinToString(";")
    }
}
