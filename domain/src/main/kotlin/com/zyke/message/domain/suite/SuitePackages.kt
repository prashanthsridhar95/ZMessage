package com.zyke.message.domain.suite

/**
 * Which installed app holds each suite app. The suite ships as three apps signed with one key: Zyke Message ([MESSAGES], the
 * original package, so an installed copy updates in place), Zyke Phone ([PHONE], which also holds Contacts) and Zyke Calendar
 * ([CALENDAR]). Any of them works alone. One reaches another only through its link door, an activity guarded by [LINK_PERMISSION]
 * (protection level "signature"), so only an app signed with the same key can open it. Docs: docs/SUITE.md, section 5.
 */
object SuitePackages {
    const val MESSAGES = "com.zyke.message"
    const val PHONE = "com.zyke.phone"
    const val CALENDAR = "com.zyke.calendar"

    /** The permission that guards each app's link door. Declared and used by all three; "signature", so no other app can hold it. */
    const val LINK_PERMISSION = "com.zyke.permission.SUITE_LINK"

    /** The full class name of the link door, the same in all three apps. */
    const val LINK_DOOR = "com.zyke.message.presentation.suite.SuiteLinkActivity"

    /** The extra that names the suite app ([SuiteApps.id]) a link through the door is for. */
    const val EXTRA_APP = "com.zyke.suite.extra.APP"

    /** The three packages, in launcher order. */
    val all: List<String> = listOf(MESSAGES, PHONE, CALENDAR)

    /** The package that holds [app]. */
    fun of(app: SuiteApps): String = when (app) {
        SuiteApps.MESSAGES -> MESSAGES
        SuiteApps.PHONE, SuiteApps.CONTACTS -> PHONE
        SuiteApps.CALENDAR -> CALENDAR
    }

    /** The suite apps that [packageName] holds; empty for any other package. */
    fun appsIn(packageName: String): Set<SuiteApps> = SuiteApps.entries.filter { of(it) == packageName }.toSet()

    /** Whether [app] lives in [packageName] (the app the code is running in), so it opens without leaving it. */
    fun isLocal(app: SuiteApps, packageName: String): Boolean = of(app) == packageName
}
