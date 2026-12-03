package com.zyke.message.domain.phone

import com.zyke.message.domain.suite.SuiteLinks
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** What a day heading says: relative for today and yesterday, the date itself for the rest (the screen formats it). */
enum class DayLabel { TODAY, YESTERDAY, DATE }

/**
 * Consecutive calls with the same number and the same outcome, shown as one row ("Asha (3)"). [entries] are newest first and never empty;
 * [latest] is the first of them. [name] is what the row is called: the contact's name, else the one the call log cached, else null.
 */
data class RecentGroup(val number: String, val name: String?, val entries: List<CallLogEntry>) {
    init {
        require(entries.isNotEmpty()) { "entries" }
    }

    val latest: CallLogEntry get() = entries.first()
    val count: Int get() = entries.size
    val ids: List<Long> get() = entries.map { it.id }
    val hasNewMissed: Boolean get() = entries.any { it.newMissed }

    /** A number the phone can call: private and unknown callers are logged with an empty number. */
    val callable: Boolean get() = SuiteLinks.normalizeNumber(number) != null

    /** Stable across refreshes while the row exists: the newest call's id. */
    val key: Long get() = latest.id
}

/** One day of the recents list. */
data class RecentDay(val date: LocalDate, val label: DayLabel, val groups: List<RecentGroup>)

/** Turns the call log into what the Recents list shows. Pure; the screen supplies the clock and the zone. */
object RecentCalls {
    /**
     * [entries] grouped by day (newest first) and, inside a day, by consecutive same-number same-outcome calls. [hidden] are ids that are
     * waiting to be deleted (an Undo is still possible), [contactNames] maps `SuiteLinks.numberKey` to a saved name.
     */
    fun group(
        entries: List<CallLogEntry>,
        now: Long,
        zone: ZoneId,
        hidden: Set<Long> = emptySet(),
        contactNames: Map<String, String> = emptyMap()
    ): List<RecentDay> {
        val today = dayOf(now, zone)
        val visible = entries.filter { it.id !in hidden }.sortedByDescending { it.dateMillis }
        val days = ArrayList<RecentDay>()
        var run = ArrayList<CallLogEntry>()
        var runDay: LocalDate? = null
        val groups = ArrayList<RecentGroup>()

        fun closeRun() {
            if (run.isNotEmpty()) groups += makeGroup(run, contactNames)
            run = ArrayList()
        }

        fun closeDay() {
            closeRun()
            val day = runDay
            if (day != null && groups.isNotEmpty()) days += RecentDay(day, labelOf(day, today), groups.toList())
            groups.clear()
        }

        for (entry in visible) {
            val day = dayOf(entry.dateMillis, zone)
            if (day != runDay) {
                closeDay()
                runDay = day
            } else if (run.isNotEmpty() && !continues(run.last(), entry)) {
                closeRun()
            }
            run.add(entry)
        }
        closeDay()
        return days
    }

    /** The entries whose name or number contains [query] (case ignored, number spelling ignored). A blank query keeps everything. */
    fun filter(entries: List<CallLogEntry>, query: String, contactNames: Map<String, String> = emptyMap()): List<CallLogEntry> {
        val text = query.trim()
        if (text.isEmpty()) return entries
        val digits = text.filter { it.isDigit() }
        return entries.filter { entry ->
            val name = entry.name ?: SuiteLinks.numberKey(entry.number)?.let { contactNames[it] }
            (name != null && name.contains(text, ignoreCase = true)) ||
                (digits.length >= MIN_DIGIT_QUERY && entry.number.filter { it.isDigit() }.contains(digits))
        }
    }

    /** How many missed calls the person has not looked at: the badge on the Recents tab. */
    fun missedBadge(entries: List<CallLogEntry>): Int = entries.count { it.newMissed }

    /** The text under a row's name: the label of the number's kind, else the number itself, else "Unknown". */
    fun subtitleNumber(group: RecentGroup): String = group.latest.numberLabel ?: group.number.ifBlank { UNKNOWN }

    /** True when the row's name is only the one the network sent (CNAP): no contact and no name in the phone's log. */
    fun namedByNetwork(group: RecentGroup): Boolean =
        group.name != null && group.entries.none { it.name != null } && group.entries.any { it.networkName == group.name }

    /** What the row is titled: the name, else the number, else "Unknown caller". */
    fun title(group: RecentGroup): String = group.name ?: group.number.ifBlank { UNKNOWN_CALLER }

    private fun continues(previous: CallLogEntry, next: CallLogEntry): Boolean =
        previous.type == next.type && previous.viaPackage == next.viaPackage && sameCaller(previous.number, next.number)

    private fun sameCaller(a: String, b: String): Boolean = when {
        a.isBlank() || b.isBlank() -> a.isBlank() && b.isBlank()
        else -> SuiteLinks.sameNumber(a, b) || a == b
    }

    private fun makeGroup(run: List<CallLogEntry>, contactNames: Map<String, String>): RecentGroup {
        val number = run.first().number
        val saved = SuiteLinks.numberKey(number)?.let { contactNames[it] }
        val named = saved ?: run.firstNotNullOfOrNull { it.name } ?: run.firstNotNullOfOrNull { it.networkName }
        return RecentGroup(number, named, run.toList())
    }

    private fun dayOf(millis: Long, zone: ZoneId): LocalDate = Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()

    private fun labelOf(day: LocalDate, today: LocalDate): DayLabel = when (day) {
        today -> DayLabel.TODAY
        today.minusDays(1) -> DayLabel.YESTERDAY
        else -> DayLabel.DATE
    }

    private const val MIN_DIGIT_QUERY = 2
    const val UNKNOWN = "Unknown"
    const val UNKNOWN_CALLER = "Unknown caller"
}
