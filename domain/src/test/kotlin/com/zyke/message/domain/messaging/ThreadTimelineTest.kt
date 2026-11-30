package com.zyke.message.domain.messaging

import com.zyke.message.domain.classification.MessageClassifier
import com.zyke.message.domain.feed.FeedItem
import com.zyke.message.domain.feed.FeedSection
import com.zyke.message.domain.feed.SectionId
import com.zyke.message.domain.model.SmsMessage
import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Test

class ThreadTimelineTest {
    private val zone = ZoneOffset.UTC
    private val classifier = MessageClassifier()
    private fun at(day: LocalDate, hour: Int) = day.atTime(hour, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
    private fun received(id: Long, day: LocalDate, hour: Int) = FeedItem.Single(classifier.classify(SmsMessage(id, "9876543210", "hello $id", at(day, hour), true)))
    private fun sent(id: Long, day: LocalDate, hour: Int) = SentText(id, "9876543210", "reply $id", at(day, hour), SendState.SENT)
    private val d1 = LocalDate.of(2026, 11, 29)
    private val d2 = LocalDate.of(2026, 11, 30)

    @Test fun sentTextsAreInterleavedByTimeWithinADay() {
        val sections = listOf(FeedSection(SectionId.Day(d2), listOf(received(2, d2, 9), received(1, d2, 7))))
        val rows = ThreadTimeline.build(sections, listOf(sent(10, d2, 8)), zone)
        assertEquals(listOf("header-2026-11-30", "m-2", "sent-10", "m-1"), rows.map { it.key })
    }

    @Test fun aDayWithOnlySentTextsGetsItsOwnHeaderInPlace() {
        val sections = listOf(FeedSection(SectionId.Day(d2), listOf(received(2, d2, 9))), FeedSection(SectionId.Day(d1.minusDays(3)), listOf(received(1, d1.minusDays(3), 9))))
        val rows = ThreadTimeline.build(sections, listOf(sent(10, d1, 12)), zone)
        assertEquals(listOf("header-2026-11-30", "m-2", "header-2026-11-29", "sent-10", "header-2026-11-26", "m-1"), rows.map { it.key })
    }

    @Test fun nothingSentLeavesTheSectionsAsTheyWere() {
        val sections = listOf(FeedSection(SectionId.Pinned, listOf(received(3, d2, 7))), FeedSection(SectionId.Day(d2), listOf(received(2, d2, 9))))
        assertEquals(listOf("header-pinned", "m-3", "header-2026-11-30", "m-2"), ThreadTimeline.build(sections, emptyList(), zone).map { it.key })
    }

    @Test fun onlyTheConversationsOwnTextsAreChosen() {
        val mine = sent(1, d2, 8)
        val other = SentText(2, "VM-HDFCBK", "x", 1, SendState.SENT)
        assertEquals(listOf(mine), ThreadTimeline.sentFor(listOf(mine, other), setOf(com.zyke.message.domain.conversation.SenderKey.of("9876543210"))))
    }

    @Test fun statusWords() {
        assertEquals("Not sent. Tap to retry", SentStatusText.of(SendState.FAILED))
        assertEquals("Delivered", SentStatusText.of(SendState.DELIVERED))
    }
}
