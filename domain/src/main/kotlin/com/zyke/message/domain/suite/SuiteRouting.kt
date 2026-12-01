package com.zyke.message.domain.suite

/** Where a [SuiteLink] goes. */
sealed interface SuiteRoute {
    /** Zyke's own [app] shows it. */
    data class InSuite(val app: SuiteApps, val link: SuiteLink) : SuiteRoute

    /** The suite app that would own the link is not ready (or not installed as an option): the phone's own app for the job does it. */
    data class OnPhone(val link: SuiteLink) : SuiteRoute

    /** WhatsApp, a different app, opens the chat (the same way the dialer widget does). */
    data class WhatsAppChat(val digits: String) : SuiteRoute
}

/**
 * Decides, from the link and the apps that are finished, which app handles a link. The phone-side [SuiteNavigator] only turns the answer
 * into an intent; the decision is here so it is tested without Android. A feature app being finished is one flag, [SuiteApps.ready].
 */
object SuiteRouting {
    /** The suite app that owns [link]; null when none does (WhatsApp is another company's app). */
    fun owner(link: SuiteLink): SuiteApps? = when (link) {
        is SuiteLink.Dial -> SuiteApps.PHONE
        is SuiteLink.Message -> SuiteApps.MESSAGES
        is SuiteLink.WhatsApp -> null
        is SuiteLink.Contact, is SuiteLink.NewContact -> SuiteApps.CONTACTS
        is SuiteLink.Event, is SuiteLink.NewEvent, is SuiteLink.Day -> SuiteApps.CALENDAR
    }

    fun route(link: SuiteLink, ready: Set<SuiteApps> = SuiteApps.readyApps): SuiteRoute {
        if (link is SuiteLink.WhatsApp) return SuiteRoute.WhatsAppChat(link.digits)
        val owner = owner(link) ?: return SuiteRoute.OnPhone(link)
        return if (owner in ready) SuiteRoute.InSuite(owner, link) else SuiteRoute.OnPhone(link)
    }
}
