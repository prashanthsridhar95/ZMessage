package com.zyke.message.domain.phone

import com.zyke.message.domain.suite.SuiteLinks

/**
 * The name the mobile network sends with a call (India's Calling Name Presentation, CNAP: the name the number is registered to, sent by
 * 4G and newer networks from 2026). Android hands it to the phone app with the call; it is not written to the phone's call log, so Zyke
 * keeps the last name per number itself, on this phone only, to name the caller in Recents afterwards. A saved contact's name always wins.
 * Nothing here is sent anywhere or logged.
 */
interface NetworkCallerNames {
    /** Notes the name the network sent for [number]. */
    fun remember(number: String, name: String)

    /** The last name the network sent for [number], or null. */
    fun nameFor(number: String): String?

    /** Forgets every name (Settings, erase data). */
    fun clear()
}

/** Remembers nothing: tests, previews, Demo mode. */
object NoNetworkCallerNames : NetworkCallerNames {
    override fun remember(number: String, name: String) = Unit
    override fun nameFor(number: String): String? = null
    override fun clear() = Unit
}

/** The installed store; the `Application` installs the one in `data/phone`. */
object AppNetworkCallerNames : NetworkCallerNames {
    @Volatile private var installed: NetworkCallerNames = NoNetworkCallerNames

    fun install(names: NetworkCallerNames) { installed = names }

    override fun remember(number: String, name: String) = installed.remember(number, name)
    override fun nameFor(number: String): String? = installed.nameFor(number)
    override fun clear() = installed.clear()
}

/** What a network name must look like to be kept and shown: a real name, not a number, not a placeholder. */
object NetworkNames {
    const val MAX_KEPT = 500
    private const val MAX_LENGTH = 60
    private val PLACEHOLDERS = setOf(
        "unknown", "private", "private number", "withheld", "restricted", "unavailable", "anonymous", "no caller id"
    )

    /** The name to keep for [number], tidied, or null when it says nothing (blank, a placeholder, only the number again). */
    fun clean(number: String, raw: String?): String? {
        val name = raw?.trim()?.replace(Regex("\\s+"), " ")?.take(MAX_LENGTH)?.trim().orEmpty()
        if (name.isEmpty() || name.lowercase() in PLACEHOLDERS) return null
        if (name.none { it.isLetter() }) return null
        if (SuiteLinks.numberKey(name) != null && SuiteLinks.sameNumber(name, number)) return null
        return name
    }
}
