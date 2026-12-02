package com.zyke.message.domain.contacts

import com.zyke.message.domain.calendar.DeviceEvent
import com.zyke.message.domain.model.SmsMessage
import com.zyke.message.domain.suite.SuiteLinks
import java.time.ZoneId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/** One text from a person, shortened to a line for a contact's page: the newest few are shown under "Messages". */
data class MessagePreview(val id: Long, val text: String, val dateMillis: Long, val unread: Boolean)

/**
 * The last texts with a number, read from Zyke Message's own inbox (nothing is asked of the system: it is the app's own message
 * repository). Implemented in `data/contacts`; [NoMessagePreviews] is the null object (no permission, Demo without messages, previews).
 */
fun interface MessagePreviewSource {
    /** The newest [limit] messages from any of [numbers] (by `SuiteLinks.numberKey`), newest first; emits on change. */
    fun observeRecent(numbers: List<String>, limit: Int): Flow<List<MessagePreview>>
}

object NoMessagePreviews : MessagePreviewSource {
    override fun observeRecent(numbers: List<String>, limit: Int): Flow<List<MessagePreview>> = flowOf(emptyList())
}

/** Picks and shortens the messages of a contact's numbers. */
object MessagePreviews {
    const val DEFAULT_LIMIT = 3
    private const val MAX_CHARS = 120
    private val whitespace = Regex("\\s+")

    /** The newest [limit] of [messages] sent from any of [numbers], newest first, each cut to one tidy line. */
    fun recent(messages: List<SmsMessage>, numbers: List<String>, limit: Int = DEFAULT_LIMIT): List<MessagePreview> {
        val keys = numbers.mapNotNull { SuiteLinks.numberKey(it) }.toSet()
        if (keys.isEmpty() || limit <= 0) return emptyList()
        return messages.asSequence()
            .filter { message -> SuiteLinks.numberKey(message.sender)?.let { it in keys } == true }
            .sortedByDescending { it.date }
            .take(limit)
            .map { MessagePreview(it.id, oneLine(it.body), it.date, !it.isRead) }
            .toList()
    }

    /** The text on one line (runs of white space become one space), ending in an ellipsis when it was cut. */
    fun oneLine(body: String): String {
        val flat = body.trim().replace(whitespace, " ")
        return if (flat.length <= MAX_CHARS) flat else flat.take(MAX_CHARS - 1).trimEnd() + "…"
    }
}

/** The calendar events a contact is part of, for "Reminders and events" on their page. */
object ContactEvents {
    const val DEFAULT_LIMIT = 3
    private const val MIN_NAME = 3

    /**
     * The upcoming [events] (ending at or after [nowMillis]) whose title, notes or guests name [contact] (the whole name, case ignored,
     * or an attendee's email that is one of the contact's), soonest first, at most [limit].
     */
    fun related(
        events: List<DeviceEvent>,
        contact: Contact,
        nowMillis: Long,
        limit: Int = DEFAULT_LIMIT,
        zone: ZoneId = ZoneId.systemDefault()
    ): List<DeviceEvent> {
        val name = contact.displayName.trim().lowercase()
        val emails = contact.emails.map { it.address.lowercase() }.toSet()
        fun mentions(text: String?): Boolean = name.length >= MIN_NAME && text?.lowercase()?.contains(name) == true
        return events.asSequence()
            .filter { it.endMillis >= nowMillis && !it.declined }
            .filter { event ->
                mentions(event.title) || mentions(event.description) || mentions(event.location) ||
                    event.attendees.any { it.email.lowercase() in emails || mentions(it.name) }
            }
            .sortedBy { it.startMillis }
            .distinctBy { it.id to it.startDate(zone) }
            .take(limit)
            .toList()
    }
}
