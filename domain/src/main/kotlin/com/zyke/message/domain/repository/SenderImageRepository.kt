package com.zyke.message.domain.repository

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Which senders / receivers (by [com.zyke.message.domain.categories.CategoryKey]) the person has chosen a picture for. */
interface SenderImageRepository {
    val keysWithImage: StateFlow<Set<String>>

    /**
     * When each chosen picture was last chosen (epoch millis, by key); empty where unknown. Published again when a picture is
     * replaced, which does not change [keysWithImage]. It decides which picture a sender alias group shows
     * ([com.zyke.message.domain.conversation.SenderGroups.shareImages]): the most recently chosen.
     */
    val chosenAt: StateFlow<Map<String, Long>> get() = NoChosenTimes.state

    /**
     * Renames the chosen pictures kept under the first key of each pair to the second ([com.zyke.message.domain.categories.LegacyKeyMigration]): the file moves,
     * the key list follows, one published change. Where the second key already has a picture it stays and the first is dropped.
     */
    fun moveKeys(moves: Map<String, String>) = Unit

    /** Gives [toKey] the same chosen picture as [fromKey], as its own copy. False where [fromKey] has none (or pictures are not kept). */
    suspend fun copyChosen(fromKey: String, toKey: String): Boolean = false

    /** Takes the picture chosen for [key] away. */
    fun removeChosen(key: String) = Unit
}

/** The empty [SenderImageRepository.chosenAt], shared. */
object NoChosenTimes {
    val state: StateFlow<Map<String, Long>> = MutableStateFlow(emptyMap())
}

object NoSenderImages : SenderImageRepository {
    override val keysWithImage: StateFlow<Set<String>> = MutableStateFlow(emptySet())
}
