package com.zyke.message.domain.phone

import com.zyke.message.domain.suite.SuiteLinks

/** A number the person calls often: [count] calls in the log, the newest at [lastMillis]; [name] is the call log's cached name. */
data class FrequentNumber(val number: String, val name: String?, val count: Int, val lastMillis: Long)

/** Works out the speed-dial list from the call log: the numbers called (or called from) most, for the Favourites tab. */
object FrequentNumbers {
    const val DEFAULT_LIMIT = 8
    const val MIN_CALLS = 2

    /**
     * The most frequent numbers, most calls first (the newest call breaks a tie). A number with fewer than [minCalls] calls, a private
     * number and a number that was only ever blocked are not frequent. Outgoing, incoming and missed calls all count: a person who rings
     * you often is someone you will want one tap away.
     */
    fun top(entries: List<CallLogEntry>, limit: Int = DEFAULT_LIMIT, minCalls: Int = MIN_CALLS): List<FrequentNumber> {
        val byKey = LinkedHashMap<String, MutableList<CallLogEntry>>()
        for (entry in entries) {
            if (entry.type == CallType.BLOCKED) continue
            val key = SuiteLinks.numberKey(entry.number) ?: continue
            byKey.getOrPut(key) { ArrayList() }.add(entry)
        }
        return byKey.values.filter { it.size >= minCalls }.map { calls ->
            val newest = calls.maxByOrNull { it.dateMillis } ?: calls.first()
            FrequentNumber(newest.number, calls.firstNotNullOfOrNull { it.name }, calls.size, newest.dateMillis)
        }.sortedWith(compareByDescending<FrequentNumber> { it.count }.thenByDescending { it.lastMillis }).take(limit.coerceAtLeast(0))
    }
}
