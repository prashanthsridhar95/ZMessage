package com.zyke.message.domain.calendar

import com.zyke.message.domain.suite.SuiteLink
import com.zyke.message.domain.suite.SuiteLinks
import java.time.Instant
import java.time.ZoneId

/**
 * What other apps ask of Zyke Calendar (the standard calendar intents) turned into a [SuiteLink], validated: the intent comes from code
 * we do not control, so a bad id, a huge text or an absurd time is dropped, not trusted. Pure; the activity reads the intent and calls this.
 */
object CalendarIntents {
    const val ACTION_VIEW = "android.intent.action.VIEW"
    const val ACTION_INSERT = "android.intent.action.INSERT"
    const val ACTION_EDIT = "android.intent.action.EDIT"
    private const val EVENTS = "content://com.android.calendar/events/"
    private const val TIME = "content://com.android.calendar/time"
    private const val MAX_ID_DIGITS = 18

    /** Years either side of today a begin time may name before it is ignored (an extra of 0 or Long.MAX would show nonsense). */
    private const val MAX_YEARS = 50

    /**
     * [Request.begin] is `beginTime`, [Request.title] `title`, [Request.description] `description`, [Request.location] `eventLocation` of an
     * INSERT; [now] and [zone] bound and place a "show this day" link. Returns null when the intent asks for nothing Zyke Calendar can do (it then opens on today).
     */
    fun linkFor(request: Request, now: Instant, zone: ZoneId): SuiteLink? = when (request.action) {
        ACTION_VIEW, ACTION_EDIT -> viewLink(request.data, now, zone)
        ACTION_INSERT -> SuiteLinks.newEvent(sane(request.begin, now), request.title, noteOf(request.description, request.location))
        else -> null
    }

    /** What the intent said, as plain values: its action and data, and the extras of an INSERT. */
    data class Request(
        val action: String?,
        val data: String? = null,
        val begin: Long? = null,
        val title: String? = null,
        val description: String? = null,
        val location: String? = null
    )

    private fun viewLink(data: String?, now: Instant, zone: ZoneId): SuiteLink? {
        val text = data?.trim() ?: return null
        return when {
            text.startsWith(EVENTS) -> idOf(text.removePrefix(EVENTS))?.let { SuiteLinks.event(it) }
            text.startsWith("$TIME/") -> text.removePrefix("$TIME/").substringBefore('?').toLongOrNull()
                ?.let { sane(it, now) }?.let { SuiteLinks.day(Instant.ofEpochMilli(it).atZone(zone).toLocalDate()) }
            else -> null
        }
    }

    private fun idOf(rest: String): Long? {
        val digits = rest.substringBefore('/').substringBefore('?')
        return if (digits.isNotEmpty() && digits.length <= MAX_ID_DIGITS && digits.all { it.isDigit() }) digits.toLongOrNull() else null
    }

    private fun sane(millis: Long?, now: Instant): Long? {
        if (millis == null) return null
        val years = MAX_YEARS * YEAR_MS
        return millis.takeIf { it > now.toEpochMilli() - years && it < now.toEpochMilli() + years }
    }

    private fun noteOf(description: String?, location: String?): String? {
        val place = location?.trim()?.takeIf { it.isNotEmpty() }?.let { "Location: $it" }
        return listOfNotNull(description?.trim()?.takeIf { it.isNotEmpty() }, place).joinToString("\n").ifEmpty { null }
    }

    private const val YEAR_MS = 365L * 24 * 60 * 60 * 1000
}
