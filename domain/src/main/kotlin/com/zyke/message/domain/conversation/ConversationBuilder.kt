package com.zyke.message.domain.conversation

import com.zyke.message.domain.classification.MerchantResolver
import com.zyke.message.domain.feed.FeedBuilder
import com.zyke.message.domain.feed.FeedItem
import com.zyke.message.domain.feed.FeedSection
import com.zyke.message.domain.feed.SectionId
import com.zyke.message.domain.categories.CategoryKey
import com.zyke.message.domain.ledger.PaymentGroups
import com.zyke.message.domain.model.ClassifiedMessage
import com.zyke.message.domain.model.UserMessageState
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Groups the inbox by sender. */
class ConversationBuilder(private val merchants: MerchantResolver = MerchantResolver()) {

    /**
     * @param messages newest first
     * @param query when not blank, keeps senders whose name or any message matches
     * @return senders ordered by their latest message; archived messages are left out
     */
    fun conversations(messages: List<ClassifiedMessage>, userState: UserMessageState, query: String = ""): List<Conversation> {
        val live = messages.filter { it.id !in userState.archivedIds }
        val needle = query.trim()

        val index = groups(messages)
        // Senders of one alias group are one bucket, under the group's key; every other sender is its own, as it always was.
        val buckets = LinkedHashMap<String, ArrayList<ClassifiedMessage>>()
        val groupOf = HashMap<String, String>()
        for (m in live) {
            val sender = senderKey(m)
            val group = index.ofSender(sender)
            val key = group?.conversationKey ?: sender
            if (group != null) groupOf[key] = group.key
            buckets.getOrPut(key) { ArrayList() }.add(m)
        }
        return buckets.map { (key, group) -> build(key, group, userState, groupOf[key]) }
            .filter { needle.isEmpty() || matches(it, needle) }
            .sortedByDescending { it.lastEpochMillis }
    }

    /** The alias groups of [messages], worked out once per list (the open thread and the sender list ask for the same one). */
    private fun groups(messages: List<ClassifiedMessage>): SenderGroups.Index {
        val last = memo
        if (last != null && last.first === messages) return last.second
        return SenderGroups.index(messages).also { memo = messages to it }
    }

    @Volatile private var memo: Pair<List<ClassifiedMessage>, SenderGroups.Index>? = null

    /**
     * The conversation with [key], as day sections, newest first. [key] is a raw sender key or a group's conversation key; a raw
     * sender key that belongs to an alias group opens the group (so "More from Airtel" on any member lists all of them).
     */
    fun thread(messages: List<ClassifiedMessage>, key: String, userState: UserMessageState, zone: ZoneId): Thread? {
        val index = groups(messages)
        val wanted = SenderGroups.groupKeyOf(key)
        val alias = if (wanted != null) index.ofKey(wanted) ?: return null else index.ofSender(key)
        val members = alias?.members?.mapTo(HashSet()) { it.senderKey }
        val group = messages.filter { m ->
            m.id !in userState.archivedIds && (if (members != null) senderKey(m) in members else senderKey(m) == key)
        }
        if (group.isEmpty()) return null

        // A payment's row carries the messages that repeat it, here and in the timeline alike. A repeat that came from another
        // sender stays in that sender's own conversation, where it is one of that sender's messages.
        val groups = PaymentGroups.of(messages) { it.id in userState.archivedIds }
        val inThread = if (groups.isEmpty) null else group.mapTo(HashSet()) { it.id }
        val rows = if (inThread == null) group else group.filter { m -> groups.anchorOf(m.id)?.let { it in inThread } != true }
        val sections = rows.groupBy { LocalDate.ofInstant(Instant.ofEpochMilli(it.message.date), zone) }
            .map { (date, items) -> FeedSection(SectionId.Day(date), items.map { FeedItem.Single(it, groups.followersOf(it.id)) }) }
        return Thread(build(alias?.conversationKey ?: key, group, userState, alias?.key), sections)
    }

    fun senderKey(message: ClassifiedMessage): String = SenderKey.of(message.message.sender)

    private fun build(key: String, group: List<ClassifiedMessage>, userState: UserMessageState, groupKey: String? = null): Conversation {
        val sorted = group.sortedByDescending { it.message.date }
        val address = SenderKey.displayAddress(sorted.first().message.sender)
        // A name or picture given to the sender itself (a phone number, say) is on its messages; the conversation shows it too.
        val own = sorted.filter { it.categoryKeyIsSender() }
        val named = own.firstOrNull { it.merchant.renamed && !it.nicknameOwn }
        val pictured = own.firstOrNull { it.merchant.imageKey != null && it.merchant.imageKey == CategoryKey.of(it) }
        val resolved = merchants.resolve(sorted.first().message.sender)
        return Conversation(
            key = key,
            address = address,
            merchant = resolved.copy(
                name = named?.merchant?.name ?: resolved.name,
                renamed = named != null || resolved.renamed,
                originalName = if (named != null) named.merchant.originalName ?: resolved.name else resolved.originalName,
                imageKey = pictured?.merchant?.imageKey ?: resolved.imageKey
            ),
            messages = sorted,
            unreadCount = sorted.count { !it.message.isRead && it.id !in userState.readIds },
            groupKey = groupKey,
            memberSenders = if (groupKey == null) emptyList() else sorted.mapTo(LinkedHashSet()) { it.message.sender }.toList(),
            isMuted = sorted.all { it.isMuted },
            hasPinned = sorted.any { it.id in userState.pinnedIds }
        )
    }

    /** True when what the person's choices are keyed on is the sender itself, not a payee named in the message. */
    private fun ClassifiedMessage.categoryKeyIsSender() = CategoryKey.of(this) == CategoryKey.normalise(message.sender)

    private fun matches(conversation: Conversation, needle: String) =
        conversation.address.contains(needle, ignoreCase = true) ||
            conversation.merchant.name.contains(needle, ignoreCase = true) ||
            conversation.memberSenders.any { it.contains(needle, ignoreCase = true) } ||
            conversation.messages.any { FeedBuilder.matches(it, needle) }
}

object SenderKey {
    // Operator-circle prefix ("AD-", "VM-") and traffic-type suffix ("-S", "-T", "-P", "-G").
    private val HEADER = Regex("^[A-Za-z0-9]{2}-(.+?)(?:-[STPG])?$", RegexOption.IGNORE_CASE)

    /** Same brand sent through different operators or traffic types shares one key. */
    fun of(address: String): String {
        val trimmed = address.trim()
        HEADER.matchEntire(trimmed)?.let { return it.groupValues[1].uppercase() }

        val digits = trimmed.filter { it.isDigit() }
        return if (digits.length >= 10 && trimmed.all { it.isDigit() || it in "+ -" }) digits.takeLast(10) else trimmed.uppercase()
    }

    fun displayAddress(address: String): String {
        val trimmed = address.trim()
        return HEADER.matchEntire(trimmed)?.groupValues?.get(1)?.uppercase() ?: trimmed
    }
}
