package com.zyke.message.domain.conversation

import com.zyke.message.domain.feed.FeedSection
import com.zyke.message.domain.model.ClassifiedMessage
import com.zyke.message.domain.model.Merchant

/**
 * Everything one sender has sent, newest first; for a sender alias group (see [SenderGroups]) everything its senders have sent.
 * [key] is the raw [SenderKey], or [SenderGroups.conversationKey] for a group.
 */
data class Conversation(
    val key: String,
    /** "HDFCBK" for "AD-HDFCBK"; the number itself for phone numbers. */
    val address: String,
    /** Brand taken from the sender id, or a plain person-style placeholder. */
    val merchant: Merchant,
    val messages: List<ClassifiedMessage>,
    val unreadCount: Int,
    /** The group this conversation is, or null for one raw sender. */
    val groupKey: String? = null,
    /** The raw headers it holds, newest first, for a group ("VM-AIRTEL-S", "AX-AIRTELP-T"); empty for one sender. */
    val memberSenders: List<String> = emptyList(),
    /** Every message in it is muted (muting stays on the raw sender; a group is marked muted only when all its senders are). */
    val isMuted: Boolean = false,
    /** A group is pinned when any of its messages is: one pinned message is enough. */
    val hasPinned: Boolean = false
) {
    val isGroup: Boolean get() = groupKey != null
    val newest: ClassifiedMessage get() = messages.first()
    val lastEpochMillis: Long get() = newest.message.date
}

/** The open conversation, split into day sections. */
data class Thread(val conversation: Conversation, val sections: List<FeedSection>)
