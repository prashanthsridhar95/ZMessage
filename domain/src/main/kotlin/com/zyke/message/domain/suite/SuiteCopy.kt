package com.zyke.message.domain.suite

/** The words of Settings, Zyke suite: plain, short, honest about what is not built yet. One place, so a test can read them. */
object SuiteCopy {
    const val INTRO_TITLE = "One install, four apps"
    const val INTRO_BODY =
        "Message, Phone, Contacts and Calendar come in one app. Show or hide each icon. " +
            "Everything stays on this phone."
    const val ACCOUNTS_TITLE = "Google and other accounts"
    const val ACCOUNTS_BODY =
        "Contacts and Calendar use the accounts already on this phone, and Google syncs your changes. " +
            "Zyke has no sign-in and no network code."
    const val ACCOUNTS_BUTTON = "Open phone account settings"
    const val HIDE_NOTE = "Hiding an icon does not remove the app: links from Messages still open it."
    const val DEMO_NOTE = "Icons are not changed in Demo mode."
    const val ICON_FAILED = "This phone did not change the icon."
    const val OPEN_FAILED = "That app could not be opened."
    const val ACCOUNTS_FAILED = "This phone has no account settings to open."
    const val OPEN_LABEL = "Open"
    const val APPEARANCE_TITLE = "Appearance"
    const val APPEARANCE_BODY = "One theme for all four apps. It follows your phone unless you choose Day, Night or True black."
    const val APPEARANCE_ACTION = "Open Appearance"

    /** The one line under an app's name: where its icon is, or that it is not built yet. */
    fun status(app: SuiteApps, icon: SuiteIconState): String = when {
        app == SuiteApps.MESSAGES -> "This is the app you are in"
        icon == SuiteIconState.NOT_AVAILABLE -> "Coming soon"
        icon == SuiteIconState.SHOWN -> "Icon is on your launcher"
        else -> "Icon is hidden"
    }

    /** What a screen reader says for the switch of [app]. */
    fun switchLabel(app: SuiteApps): String = "Show the ${app.label} icon on the launcher"

    fun openLabel(app: SuiteApps): String = "Open ${app.label}"

    /** The line on the Settings hub row. */
    fun hubSummary(ready: Set<SuiteApps> = SuiteApps.readyApps): String {
        val waiting = SuiteApps.entries.filter { it !in ready }
        return when {
            waiting.isEmpty() -> "Message, Phone, Contacts and Calendar"
            else -> "Coming soon: " + waiting.joinToString(", ") { it.label.removePrefix("Zyke ") }
        }
    }
}
