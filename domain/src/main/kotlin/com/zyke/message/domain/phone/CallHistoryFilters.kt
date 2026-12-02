package com.zyke.message.domain.phone

import com.zyke.message.domain.suite.SuiteLinks

/**
 * The filter chips of History: every call, or only one kind. A filter keeps whole calls, and the day and run grouping is done afterwards, so
 * "Outgoing" groups the outgoing calls of a number that follow each other, not the calls that happened to sit between others.
 */
enum class CallFilter {
    ALL, MISSED, OUTGOING, INCOMING;

    /** Whether a call of [type] is shown under this filter. */
    fun admits(type: CallType): Boolean = when (this) {
        ALL -> true
        MISSED -> type == CallType.MISSED
        OUTGOING -> type == CallType.OUTGOING
        INCOMING -> type == CallType.INCOMING
    }

    /** [entries] this filter keeps, in their order. */
    fun apply(entries: List<CallLogEntry>): List<CallLogEntry> = if (this == ALL) entries else entries.filter { admits(it.type) }
}

/** A person (or number) who rang and was not answered, and has not been rung back: one card of Home's "Call back" row. */
data class CallBack(val number: String, val name: String?, val missed: Int, val newestId: Long, val newestMillis: Long)

/**
 * Who to call back. A number is pending when its newest call in the log is a missed one (a later call from either side settles it), the miss
 * is recent and it has not been dismissed. Pure, so it is tested without a phone.
 */
object CallBacks {
    const val DEFAULT_LIMIT = 4
    const val MAX_AGE_MILLIS = 3L * 24 * 60 * 60 * 1000

    /**
     * Up to [limit] pending call-backs, newest first. [dismissed] are the numbers the person put away, each up to the time of its newest missed
     * call then; a number returns only when a newer miss arrives, and a call (either way) after the miss settles it for good.
     */
    fun pending(
        entries: List<CallLogEntry>,
        dismissed: DismissedCallBacks,
        now: Long,
        limit: Int = DEFAULT_LIMIT,
        maxAgeMillis: Long = MAX_AGE_MILLIS
    ): List<CallBack> {
        val byNumber = entries.sortedByDescending { it.dateMillis }.filter { SuiteLinks.normalizeNumber(it.number) != null }
            .groupBy { SuiteLinks.numberKey(it.number).orEmpty() }
        return byNumber.values.filter { calls ->
            val latest = calls.first()
            latest.type == CallType.MISSED && !dismissed.hides(latest.number, latest.dateMillis) && now - latest.dateMillis <= maxAgeMillis
        }.map { calls ->
            val latest = calls.first()
            CallBack(latest.number, calls.firstNotNullOfOrNull { it.name }, calls.takeWhile { it.type == CallType.MISSED }.size, latest.id,
                latest.dateMillis)
        }.sortedByDescending { it.newestMillis }.take(limit.coerceAtLeast(0))
    }
}
