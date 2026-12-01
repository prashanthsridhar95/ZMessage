package com.zyke.message.domain.phone

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import com.zyke.message.domain.suite.SuiteLinks

/**
 * The call log of Demo mode: made-up calls with made-up numbers (the 555 range, which no phone company assigns), kept in memory only.
 * It never reads the phone's call log and nothing the person does to it (delete, clear) leaves this object.
 */
class DemoCallLog(now: Long) : CallLogRepository {
    private val entries = MutableStateFlow(build(now))

    override fun observeRecents(limit: Int): Flow<List<CallLogEntry>> = entries.map { it.take(limit.coerceAtLeast(0)) }

    override fun observeHistory(number: String): Flow<List<CallLogEntry>> =
        entries.map { all -> all.filter { SuiteLinks.sameNumber(it.number, number) } }

    override suspend fun clear(): Boolean {
        entries.value = emptyList()
        return true
    }

    override suspend fun delete(ids: List<Long>): Boolean {
        entries.value = entries.value.filter { it.id !in ids }
        return true
    }

    override suspend fun markSeen() {
        entries.value = entries.value.map { it.copy(seen = true) }
    }

    private companion object {
        const val MINUTE = 60_000L
        const val HOUR = 60 * MINUTE
        const val DAY = 24 * HOUR

        @Suppress("MagicNumber") // made-up minutes and durations, readable as they are
        fun build(now: Long): List<CallLogEntry> = listOf(
            call(1, "+1 555 0100 123", "Demo: Alex Morgan", CallType.MISSED, now - 20 * MINUTE, 0, seen = false),
            call(2, "+1 555 0100 123", "Demo: Alex Morgan", CallType.MISSED, now - 45 * MINUTE, 0, seen = false),
            call(3, "+1 555 0100 456", "Demo: Sam Rivera", CallType.OUTGOING, now - 3 * HOUR, 125),
            call(4, "+1 555 0100 789", null, CallType.INCOMING, now - 5 * HOUR, 48),
            call(5, "+1 555 0100 456", "Demo: Sam Rivera", CallType.INCOMING, now - DAY - HOUR, 610),
            call(6, "", null, CallType.MISSED, now - DAY - 3 * HOUR, 0),
            call(7, "+1 555 0100 321", "Demo: Jamie Lee", CallType.OUTGOING, now - 2 * DAY, 0),
            call(8, "+1 555 0100 456", "Demo: Sam Rivera", CallType.OUTGOING, now - 4 * DAY, 3_700)
        )

        fun call(id: Long, number: String, name: String?, type: CallType, at: Long, seconds: Long, seen: Boolean = true) =
            CallLogEntry(id, number, name, type, at, seconds, seen)
    }
}
