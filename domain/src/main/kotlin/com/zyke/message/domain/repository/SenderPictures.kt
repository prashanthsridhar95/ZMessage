package com.zyke.message.domain.repository

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * The pictures of senders, receivers and accounts: the ones the person chose and the brand logos, as the screens draw them.
 * [P] is the picture type of whoever draws (the Android bitmap in the app); `:domain` never names an image class, it only hands
 * the opaque pictures from the store to the screen and takes one back to keep. A chosen picture always wins over a logo.
 */
interface SenderPictures<P : Any> : SenderImageRepository {
    /** Brand names whose logo the person turned off. */
    val hiddenLogos: StateFlow<Set<String>>

    /** Counts up whenever a picture or logo has been loaded or changed, so a drawn picture can be looked up again. */
    val version: StateFlow<Int>

    /** Keeps the picture at [uri] (an address the system gave) for [key], on the store's own scope so it finishes even if the screen has gone. */
    fun saveChosenDetached(key: String, uri: String, onResult: (Boolean) -> Unit)

    /** Keeps [source] (a picture found on the web) for [key], on the store's own scope. */
    fun saveChosenBitmapDetached(key: String, source: P, onResult: (Boolean) -> Unit)

    /** The picture behind a web page's image; null when it could not be fetched (or fetching is off). */
    suspend fun fetchPicked(address: String): P?

    /** What is already in memory, at once; null when it has to be loaded. */
    fun peekChosen(key: String): P?
    fun peekLogo(name: String, original: String? = null): P?
    fun peekLogoDomain(domain: String): P?

    suspend fun loadChosen(key: String): P?
    suspend fun loadLogo(name: String, original: String? = null): P?
    suspend fun loadLogoDomain(domain: String): P?

    /** A logo is showing for the name now. */
    fun showsLogo(name: String, original: String?): Boolean
    /** The person turned the logo for the name off. */
    fun logoTurnedOff(name: String, original: String?): Boolean
    fun hideLogo(name: String, original: String? = null)
    fun showLogo(name: String, original: String? = null)
}

/** No pictures: nothing chosen, nothing in memory, nothing to load. */
class NoSenderPictures<P : Any> : SenderPictures<P> {
    override val keysWithImage: StateFlow<Set<String>> = MutableStateFlow(emptySet())
    override val hiddenLogos: StateFlow<Set<String>> = MutableStateFlow(emptySet())
    override val version: StateFlow<Int> = MutableStateFlow(0)
    override fun saveChosenDetached(key: String, uri: String, onResult: (Boolean) -> Unit) = onResult(false)
    override fun saveChosenBitmapDetached(key: String, source: P, onResult: (Boolean) -> Unit) = onResult(false)
    override suspend fun fetchPicked(address: String): P? = null
    override fun peekChosen(key: String): P? = null
    override fun peekLogo(name: String, original: String?): P? = null
    override fun peekLogoDomain(domain: String): P? = null
    override suspend fun loadChosen(key: String): P? = null
    override suspend fun loadLogo(name: String, original: String?): P? = null
    override suspend fun loadLogoDomain(domain: String): P? = null
    override fun showsLogo(name: String, original: String?): Boolean = false
    override fun logoTurnedOff(name: String, original: String?): Boolean = false
    override fun hideLogo(name: String, original: String?) = Unit
    override fun showLogo(name: String, original: String?) = Unit
}
