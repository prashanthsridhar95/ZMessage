package com.zyke.message.domain.phone

/** The words of the Recents list: what a call type is called, how long a call lasted, and the sentence a screen reader gets. */
object CallFormat {
    private const val MINUTE = 60L
    private const val HOUR = 3600L

    /** The call type in words. Never the only signal of a missed call: the row also has its own icon and its own tone. */
    fun typeLabel(type: CallType): String = when (type) {
        CallType.INCOMING -> "Incoming"
        CallType.OUTGOING -> "Outgoing"
        CallType.MISSED -> "Missed"
        CallType.REJECTED -> "Declined"
        CallType.BLOCKED -> "Blocked"
        CallType.VOICEMAIL -> "Voicemail"
        CallType.OTHER -> "Call"
    }

    /** `45 s`, `2 min 5 s`, `1 h 3 min`: the two biggest units, nothing for zero. */
    fun duration(seconds: Long): String {
        val total = seconds.coerceAtLeast(0)
        val hours = total / HOUR
        val minutes = total % HOUR / MINUTE
        val secs = total % MINUTE
        return when {
            hours > 0 -> if (minutes > 0) "$hours h $minutes min" else "$hours h"
            minutes > 0 -> if (secs > 0) "$minutes min $secs s" else "$minutes min"
            else -> "$secs s"
        }
    }

    /** `Missed`, `Outgoing, 2 min 5 s`: the type, and the length when the call connected. */
    fun summary(entry: CallLogEntry): String {
        val type = typeLabel(entry.type)
        return if (entry.connected) "$type, ${duration(entry.durationSeconds)}" else type
    }

    /** The row as one sentence: "Missed call from Asha, 3 times, 9:41 am". */
    fun spoken(group: RecentGroup, timeText: String): String {
        val who = RecentCalls.title(group)
        val times = if (group.count > 1) ", ${group.count} times" else ""
        val base = if (group.latest.type == CallType.OTHER) "Call" else "${typeLabel(group.latest.type)} call"
        val kind = group.latest.viaApp?.let { "$it ${base.lowercase()}" } ?: base
        val length = if (group.latest.connected) ", ${duration(group.latest.durationSeconds)}" else ""
        return "$kind with $who$times$length, $timeText"
    }
}
