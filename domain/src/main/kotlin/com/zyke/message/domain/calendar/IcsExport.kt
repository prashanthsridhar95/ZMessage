package com.zyke.message.domain.calendar

import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/** One event as an iCalendar (.ics) file, for the system share sheet. Pure; nothing leaves the phone until the person picks where to send it. */
object IcsExport {
    private val stamp = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'").withZone(ZoneOffset.UTC)
    private val day = DateTimeFormatter.ofPattern("yyyyMMdd").withZone(ZoneOffset.UTC)
    private const val FOLD = 73
    private const val CRLF = "\r\n"

    /** The file text for [event] (its repeat rule, place, notes and reminders included); [now] stamps it. */
    fun event(event: DeviceEvent, now: Instant): String {
        val lines = ArrayList<String>()
        lines += "BEGIN:VCALENDAR"
        lines += "VERSION:2.0"
        lines += "PRODID:-//Zyke Calendar//EN"
        lines += "CALSCALE:GREGORIAN"
        lines += "BEGIN:VEVENT"
        lines += "UID:zyke-${event.id}-${event.startMillis}@zyke.calendar"
        lines += "DTSTAMP:${stamp.format(now)}"
        if (event.allDay) {
            lines += "DTSTART;VALUE=DATE:${day.format(Instant.ofEpochMilli(event.startMillis))}"
            lines += "DTEND;VALUE=DATE:${day.format(Instant.ofEpochMilli(maxOf(event.endMillis, event.startMillis + ONE_DAY_MS)))}"
        } else {
            lines += "DTSTART:${stamp.format(Instant.ofEpochMilli(event.startMillis))}"
            lines += "DTEND:${stamp.format(Instant.ofEpochMilli(event.endMillis))}"
        }
        lines += "SUMMARY:${escape(event.title.ifBlank { "(No title)" })}"
        event.location?.let { lines += "LOCATION:${escape(it)}" }
        event.description?.let { lines += "DESCRIPTION:${escape(it)}" }
        event.repeatRule?.takeIf { it.isNotBlank() }?.let { lines += "RRULE:${it.removePrefix("RRULE:")}" }
        for (reminder in event.reminders) {
            lines += "BEGIN:VALARM"
            lines += "ACTION:DISPLAY"
            lines += "DESCRIPTION:${escape(event.title.ifBlank { "Event" })}"
            lines += "TRIGGER:-PT${reminder.minutesBefore}M"
            lines += "END:VALARM"
        }
        lines += "END:VEVENT"
        lines += "END:VCALENDAR"
        return lines.joinToString(CRLF) { fold(it) } + CRLF
    }

    /** A file name for [event]: letters and digits of the title, then ".ics". */
    fun fileName(event: DeviceEvent): String =
        event.title.filter { it.isLetterOrDigit() || it == ' ' }.trim().replace(' ', '-').take(MAX_NAME).ifEmpty { "event" } + ".ics"

    private fun escape(text: String): String =
        text.replace("\\", "\\\\").replace(";", "\\;").replace(",", "\\,").replace("\r\n", "\\n").replace("\n", "\\n")

    private fun fold(line: String): String {
        if (line.length <= FOLD) return line
        return line.chunked(FOLD).mapIndexed { i, part -> if (i == 0) part else " $part" }.joinToString(CRLF)
    }

    private const val ONE_DAY_MS = 86_400_000L
    private const val MAX_NAME = 40
}
