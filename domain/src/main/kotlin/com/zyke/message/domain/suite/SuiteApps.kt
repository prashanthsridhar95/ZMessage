package com.zyke.message.domain.suite

/**
 * The four apps one install of Zyke shows on the launcher. [aliasName] is the full class name of the `<activity-alias>` that holds the
 * launcher icon of the three newer apps (null for [MESSAGES]: its icon colour is the Appearance choice, `AppIconChoice`, and it can never
 * be hidden). [ready] is the one switch a feature flips when its app is finished: until then the alias stays disabled in the manifest,
 * Settings shows the app as "coming soon" and no link is routed to it (see [SuiteRouting]). Docs: docs/SUITE.md.
 */
enum class SuiteApps(
    val id: String,
    val label: String,
    val tagline: String,
    val aliasName: String?,
    val ready: Boolean
) {
    MESSAGES("messages", "Zyke Message", "Texts, bills and spending", null, true),
    PHONE("phone", "Zyke Phone", "Dial, recents and favourites", "com.zyke.message.PhoneLauncher", false),
    CONTACTS("contacts", "Zyke Contacts", "People from your Google account and phone", "com.zyke.message.ContactsLauncher", false),
    CALENDAR("calendar", "Zyke Calendar", "Events from your Google calendars", "com.zyke.message.CalendarLauncher", false);

    /** Whether Settings may show or hide this app's launcher icon. */
    val iconCanBeHidden: Boolean get() = aliasName != null

    companion object {
        /** The app stored or sent as [id]; null for anything unknown. */
        fun fromId(id: String?): SuiteApps? = entries.firstOrNull { it.id == id }

        /** The apps that are finished, in launcher order. */
        val readyApps: Set<SuiteApps> get() = entries.filter { it.ready }.toSet()
    }
}
