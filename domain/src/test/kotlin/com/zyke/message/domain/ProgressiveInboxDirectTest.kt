package com.zyke.message.domain

import com.zyke.message.domain.classification.MessageClassifier
import com.zyke.message.domain.model.SmsMessage
import com.zyke.message.domain.repository.InboxChange
import com.zyke.message.domain.repository.InboxScan
import com.zyke.message.domain.repository.MonthStamp
import com.zyke.message.domain.repository.NoClassificationCache
import com.zyke.message.domain.repository.SmsRepository
import com.zyke.message.domain.usecase.ProgressiveInbox
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** [ProgressiveInbox] on its own: a repository that reads by month, a classifier, no memory. */
class ProgressiveInboxDirectTest {
    private val zone = ZoneId.systemDefault()
    private val classifier = MessageClassifier()

    private class Months(private val messages: List<SmsMessage>, private val zone: ZoneId) : SmsRepository {
        override fun observeInbox(): Flow<List<SmsMessage>> = flowOf(messages)
        override fun changes(): Flow<InboxChange> = flowOf(InboxChange.FULL)
        override fun scan(zone: ZoneId, sinceMillis: Long): InboxScan {
            val byMonth = messages.filter { it.date >= sinceMillis }.groupBy { YearMonth.from(Instant.ofEpochMilli(it.date).atZone(zone)) }
            val months = byMonth.entries.sortedByDescending { it.key }.map { (month, list) ->
                MonthStamp(month.atDay(1).atStartOfDay(zone).toInstant().toEpochMilli(), month.plusMonths(1).atDay(1).atStartOfDay(zone).toInstant().toEpochMilli(), list.size, list.sumOf { it.id })
            }
            return InboxScan(months, messages.map { it.id }.toLongArray())
        }
        override fun readWindow(fromMillis: Long, untilMillis: Long): List<SmsMessage> =
            messages.filter { it.date in fromMillis until untilMillis }.sortedByDescending { it.date }
    }

    private fun sms(id: Long, month: YearMonth) = SmsMessage(id, "AD-HDFCBK", "Rs.${id}00 debited from A/c XX1234", month.atDay(3).atTime(10, 0).atZone(zone).toInstant().toEpochMilli(), true)

    private fun inbox(repository: SmsRepository, paused: () -> Boolean = { false }, maxMonths: Int = ProgressiveInbox.DEFAULT_MAX_MONTHS) =
        ProgressiveInbox(repository, { list -> list.map(classifier::classify) }, NoClassificationCache, null, maxMonths = maxMonths, paused = paused)

    @Test
    fun aFullPassEmitsEveryMonthNewestFirst_andReportsItselfDone() = runBlocking {
        val now = YearMonth.now()
        val progressive = inbox(Months(listOf(sms(1, now), sms(2, now.minusMonths(1)), sms(3, now.minusMonths(2))), zone))
        val last = progressive.messages().toList().last()
        assertEquals(listOf(1L, 2L, 3L), last.map { it.id })
        assertTrue(progressive.progress.value.isDone)
        assertEquals(3, progressive.progress.value.monthsLoaded)
        assertEquals(3, progressive.progress.value.messagesTotal)
    }

    @Test
    fun onlyTheNewestMonthsUpToTheLimitAreKept() = runBlocking {
        val now = YearMonth.now()
        val progressive = inbox(Months((0 until 5).map { sms(it + 1L, now.minusMonths(it.toLong())) }, zone), maxMonths = 2)
        assertEquals(listOf(1L, 2L), progressive.messages().toList().last().map { it.id })
    }

    @Test
    fun whileReadingIsPausedAndNothingIsRememberedTheInboxIsEmpty() = runBlocking {
        val now = YearMonth.now()
        val progressive = inbox(Months(listOf(sms(1, now)), zone), paused = { true })
        assertEquals(emptyList<Long>(), progressive.messages().toList().last().map { it.id })
    }
}
