package com.zyke.message.domain.messaging

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/** A text this phone sent (or is sending, or failed to send), as the phone's SMS store holds it. Shown only in the conversation; never classified or counted. */
data class SentText(val id: Long, val address: String, val body: String, val date: Long, val state: SendState)

/** The texts written on this phone. */
interface SentTextsRepository {
    /** Emits the sent texts, newest first, and again when the phone's SMS store changes. */
    fun observe(): Flow<List<SentText>>
}

object NoSentTexts : SentTextsRepository {
    override fun observe(): Flow<List<SentText>> = flowOf(emptyList())
}

/** The quiet words under a sent bubble. */
object SentStatusText {
    fun of(state: SendState): String = when (state) {
        SendState.QUEUED -> "Sending…"
        SendState.SENT -> "Sent"
        SendState.DELIVERED -> "Delivered"
        SendState.FAILED -> "Not sent. Tap to retry"
    }
}
