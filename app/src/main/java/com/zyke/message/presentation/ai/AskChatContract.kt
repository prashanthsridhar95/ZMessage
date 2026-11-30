package com.zyke.message.presentation.ai

import com.zyke.message.domain.ai.AskAnswer
import com.zyke.message.domain.ai.AskMetric
import com.zyke.message.domain.ai.AskResult
import com.zyke.message.domain.ai.AskText
import com.zyke.message.domain.cycle.CycleRule
import com.zyke.message.domain.model.ClassifiedMessage
import com.zyke.message.domain.model.MessageContent
import com.zyke.message.presentation.format.DisplayFormatters
import com.zyke.message.presentation.format.FormatCache
import java.time.Instant
import java.time.ZoneId
import java.util.Locale

private val DayFormat = FormatCache.pattern("d MMM", Locale.getDefault())

/** One payment under an answer: what the row shows, and which message it opens ([messageId] is null in the demo's made-up examples). */
data class PaymentLine(val messageId: Long?, val name: String, val day: String, val amount: String)

/** What Zyke said back. The figures are the app's own ([AskAnswer]); the model only read the question. */
sealed interface Reply {
    data class Answer(
        val title: String, val figure: String?, val isCount: Boolean, val sentence: String, val understood: List<String>,
        val payments: List<PaymentLine>, val example: Boolean = false
    ) : Reply

    data class NotUnderstood(val reason: String, val question: String) : Reply
    data class Problem(val text: String, val question: String) : Reply
    data object NotReady : Reply
}

/** One bubble of the chat: what the person said, or what Zyke said back. */
sealed interface ChatEntry {
    val id: Long
    val at: Long

    data class Said(override val id: Long, override val at: Long, val text: String) : ChatEntry
    data class Replied(override val id: Long, override val at: Long, val reply: Reply) : ChatEntry
}

/**
 * The Ask Zyke conversation, for as long as the app is open. It is held in memory only: nothing of it is written to disk, backed up
 * or logged, and "Clear chat" (or the app closing) ends it.
 */
object AskChatContract {
    data class State(
        val entries: List<ChatEntry> = emptyList(),
        val thinking: Boolean = false,
        /** A question another screen (Search's Ask row) wants asked as soon as the page opens. */
        val queued: String? = null
    )

    sealed interface Intent {
        /** The page opened: in the demo the chat holds made-up examples and nothing else; outside it, never. */
        data class Entered(val demo: Boolean) : Intent
        data class Queue(val question: String) : Intent

        /** Asks the question another screen queued, if there is one. */
        data class SendQueued(val messages: List<ClassifiedMessage>, val cycle: CycleRule) : Intent
        data class Send(val text: String, val messages: List<ClassifiedMessage>, val cycle: CycleRule) : Intent
        data object Stop : Intent
        data object Clear : Intent
    }

    sealed interface Effect
}

/** Turning what the app worked out into what the chat shows. Pure. */
internal object AskReplies {
    const val MAX_PAYEES = 500

    /** The payees to tell the model about: the most used first, no blanks. */
    fun payees(messages: List<ClassifiedMessage>): List<String> =
        messages.filter { it.content is MessageContent.Transaction }.groupingBy { it.merchant.name }.eachCount()
            .entries.sortedByDescending { it.value }.map { it.key }.filter { it.isNotBlank() }.take(MAX_PAYEES)

    fun answer(result: AskResult, text: AskText, zone: ZoneId): Reply.Answer {
        val lines = result.matches.map { m ->
            val content = m.content
            val amount = if (content is MessageContent.Transaction) DisplayFormatters.rupees(content.amount) else ""
            PaymentLine(
                m.id, m.merchant.name.ifBlank { m.message.sender },
                DayFormat.format(Instant.ofEpochMilli(m.message.date).atZone(zone)), amount
            )
        }
        val isCount = result.query.metric == AskMetric.COUNT
        return Reply.Answer(text.title, text.figure, isCount, text.sentence, text.understood, lines)
    }
}

/** The demo's conversation: made-up, labelled, and never from the model. */
internal object AskExamples {
    fun build(newId: () -> Long, now: Long): List<ChatEntry> {
        fun said(text: String) = ChatEntry.Said(newId(), now, text)
        fun replied(reply: Reply) = ChatEntry.Replied(newId(), now, reply)
        return listOf(
            said("This month's spending"),
            replied(
                Reply.Answer(
                    "Spent, this month", "₹18,420", false, "You spent ₹18,420 this month, across 23 payments.", listOf("Spent", "this month"),
                    listOf(
                        PaymentLine(null, "Swiggy", "25 Nov", "₹640"), PaymentLine(null, "Cafe Mocha", "20 Nov", "₹1,250"),
                        PaymentLine(null, "Landlord", "2 Nov", "₹8,500")
                    ),
                    example = true
                )
            ),
            said("and last month?"),
            replied(
                Reply.Answer(
                    "Spent, last month", "₹21,060", false, "You spent ₹21,060 last month, across 31 payments.", listOf("Spent", "last month"),
                    listOf(PaymentLine(null, "Landlord", "2 Oct", "₹8,500")), example = true
                )
            )
        )
    }
}
