package com.zyke.message.domain.dialer

/**
 * The two apps a `wa.me` chat can be opened in, by their package names. These two names are also the only ones the manifest's
 * `<queries>` lists (Android 11 hides other apps otherwise); a policy test keeps the two lists equal.
 */
enum class WhatsAppApp(val packageName: String, val label: String) {
    WHATSAPP("com.whatsapp", "WhatsApp"),
    BUSINESS("com.whatsapp.w4b", "WhatsApp Business");

    companion object {
        fun fromPackage(name: String?): WhatsAppApp? = entries.firstOrNull { it.packageName == name }
    }
}

/** What to do with a chat link, given which of the two apps are installed and which one the person picked before. */
sealed interface WhatsAppTarget {
    /** Open it in this app. */
    data class Open(val app: WhatsAppApp) : WhatsAppTarget

    /** Both are installed and no choice is remembered: ask. */
    data object Ask : WhatsAppTarget

    /** Neither is installed: hand the plain link to whatever opens web links. */
    data object Browser : WhatsAppTarget

    companion object {
        /** A remembered app that is no longer installed is forgotten for this decision (and asked about again if both are back). */
        fun choose(installed: List<WhatsAppApp>, remembered: WhatsAppApp?): WhatsAppTarget {
            val kept = remembered?.takeIf { it in installed }
            return when {
                installed.isEmpty() -> Browser
                kept != null -> Open(kept)
                installed.size == 1 -> Open(installed.first())
                else -> Ask
            }
        }
    }
}

/** What the dialer remembers on the phone: the country chip's default and the app chosen when both are installed. Never a number. */
interface DialerPreferences {
    /** The ISO code of the country the chip starts on, or null if the person never chose one. */
    fun countryIso(): String?
    fun setCountryIso(iso: String)

    /** The remembered app, or null (ask when both are installed). */
    fun app(): WhatsAppApp?
    fun setApp(app: WhatsAppApp?)

    /** The SIM chosen for calls ([com.zyke.message.domain.phone.CallSim.id]), or null for the phone's own choice. */
    fun callSim(): String? = null
    fun setCallSim(id: String?) = Unit
}
