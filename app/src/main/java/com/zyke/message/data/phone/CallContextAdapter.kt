package com.zyke.message.data.phone

import com.zyke.message.domain.contacts.MessagePreview
import com.zyke.message.domain.contacts.MessagePreviewSource
import com.zyke.message.domain.phone.CallLogEntry
import com.zyke.message.domain.phone.CallLogRepository
import com.zyke.message.domain.phone.incall.CallContextSources
import kotlinx.coroutines.flow.first

/** The call screen's two lookups over the app's own call log and message previews, each fetched when asked (the `Application` hands them in lazily). */
class CallContextAdapter(
    private val callLog: () -> CallLogRepository,
    private val previews: () -> MessagePreviewSource
) : CallContextSources {
    override suspend fun history(number: String): List<CallLogEntry> = callLog().observeHistory(number).first()

    override suspend fun latestText(number: String): List<MessagePreview> = previews().observeRecent(listOf(number), 1).first()
}
