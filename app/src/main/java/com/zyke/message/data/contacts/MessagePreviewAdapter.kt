package com.zyke.message.data.contacts

import com.zyke.message.domain.contacts.MessagePreview
import com.zyke.message.domain.contacts.MessagePreviewSource
import com.zyke.message.domain.contacts.MessagePreviews
import com.zyke.message.domain.repository.SmsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

/**
 * The last texts with a contact's numbers, from Zyke Message's own message repository (the inbox the app already reads for Messages): no
 * permission is added and nothing leaves the phone. The filtering is a pure function in the domain ([MessagePreviews]); this only runs it
 * off the main thread whenever the inbox changes.
 */
class MessagePreviewAdapter(private val inbox: () -> SmsRepository) : MessagePreviewSource {
    override fun observeRecent(numbers: List<String>, limit: Int): Flow<List<MessagePreview>> =
        inbox().observeInbox().map { MessagePreviews.recent(it, numbers, limit) }.distinctUntilChanged().flowOn(Dispatchers.Default)
}
