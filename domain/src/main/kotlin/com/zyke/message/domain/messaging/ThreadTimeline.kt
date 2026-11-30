package com.zyke.message.domain.messaging

import com.zyke.message.domain.conversation.SenderKey
import com.zyke.message.domain.feed.FeedItem
import com.zyke.message.domain.feed.FeedSection
import com.zyke.message.domain.feed.SectionId
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** One row of an open conversation: a day header, a received message (or group of them) or a text this phone sent. */
sealed interface ThreadRow {
    val key: String

    data class Header(val id: SectionId) : ThreadRow {
        override val key get() = "header-${if (id is SectionId.Day) id.date.toString() else "pinned"}"
    }

    data class Received(val item: FeedItem) : ThreadRow {
        override val key get() = item.key
    }

    data class Sent(val text: SentText) : ThreadRow {
        override val key get() = "sent-${text.id}"
    }
}

/**
 * Puts the texts this phone sent into the conversation's day sections, newest first like the received ones, so the conversation reads in
 * time order. Pure: it only arranges what it is given.
 */
object ThreadTimeline {
    /** The sent texts that belong to the conversation whose senders have these [senderKeys] ([SenderKey.of] of each address). */
    fun sentFor(all: List<SentText>, senderKeys: Set<String>): List<SentText> = all.filter { SenderKey.of(it.address) in senderKeys }

    fun build(sections: List<FeedSection>, sent: List<SentText>, zone: ZoneId): List<ThreadRow> {
        val sentByDay = sent.groupBy { LocalDate.ofInstant(Instant.ofEpochMilli(it.date), zone) }
        val rows = ArrayList<ThreadRow>()
        val usedDays = HashSet<LocalDate>()
        // Day sections run newest to oldest; a day with only sent texts goes where its date falls.
        val pending = sentByDay.keys.sortedDescending().toMutableList()
        fun addDay(date: LocalDate, items: List<FeedItem>) {
            val today = sentByDay[date].orEmpty()
            rows += ThreadRow.Header(SectionId.Day(date))
            val merged = ArrayList<Pair<Long, ThreadRow>>()
            items.forEach { merged += it.newest.message.date to ThreadRow.Received(it) }
            today.forEach { merged += it.date to ThreadRow.Sent(it) }
            merged.sortedByDescending { it.first }.forEach { rows += it.second }
            usedDays += date
        }
        for (section in sections) {
            val id = section.id
            if (id is SectionId.Day) {
                while (pending.isNotEmpty() && pending.first() > id.date && pending.first() !in usedDays) addDay(pending.removeAt(0), emptyList())
                addDay(id.date, section.items)
                pending.remove(id.date)
            } else {
                rows += ThreadRow.Header(id)
                section.items.forEach { rows += ThreadRow.Received(it) }
            }
        }
        while (pending.isNotEmpty()) {
            val date = pending.removeAt(0)
            if (date !in usedDays) addDay(date, emptyList())
        }
        return rows
    }
}
