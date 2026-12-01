package com.zyke.message.domain.suite

/**
 * Which account new contacts and which calendar new events go to, when the person picked one in Settings of Contacts or Calendar.
 * Null means "ask each time" (or the first writable one). Stored on the phone only; implemented in `data` by the feature that first needs it.
 */
interface SuiteAccountPreferences {
    /** The account `name` and `type` of the chosen contact account, or null. */
    fun contactAccount(): Pair<String, String>?
    fun setContactAccount(account: Pair<String, String>?)

    /** The calendar provider's id of the chosen calendar, or null. */
    fun calendarId(): Long?
    fun setCalendarId(id: Long?)
}

/** Remembers nothing: what a test or an unconfigured screen gets. */
object NoSuiteAccountPreferences : SuiteAccountPreferences {
    override fun contactAccount(): Pair<String, String>? = null
    override fun setContactAccount(account: Pair<String, String>?) = Unit
    override fun calendarId(): Long? = null
    override fun setCalendarId(id: Long?) = Unit
}

/** Held in memory: tests and previews. */
class InMemorySuiteAccountPreferences(
    private var account: Pair<String, String>? = null,
    private var calendar: Long? = null
) : SuiteAccountPreferences {
    override fun contactAccount(): Pair<String, String>? = account
    override fun setContactAccount(account: Pair<String, String>?) { this.account = account }
    override fun calendarId(): Long? = calendar
    override fun setCalendarId(id: Long?) { calendar = id }
}
