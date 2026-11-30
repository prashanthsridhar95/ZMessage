package com.zyke.message.domain.dialer

/** Puts the "Chat on WhatsApp" widget on the home screen when the launcher allows it. Implemented on the phone; [NoDialerWidgetPinner] is the inert one. */
interface DialerWidgetPinner {
    /** Whether the launcher can be asked to add the widget (Android 8 and later, and only some launchers). */
    fun canPin(): Boolean

    /** Asks the launcher to add the widget; it shows its own confirmation. Returns whether the request was sent. */
    fun requestPin(): Boolean
}

object NoDialerWidgetPinner : DialerWidgetPinner {
    override fun canPin(): Boolean = false
    override fun requestPin(): Boolean = false
}

/** Remembers nothing: the preferences a test or an unconfigured screen gets. */
object NoDialerPreferences : DialerPreferences {
    override fun countryIso(): String? = null
    override fun setCountryIso(iso: String) = Unit
    override fun app(): WhatsAppApp? = null
    override fun setApp(app: WhatsAppApp?) = Unit
}

/** A [DialerPreferences] held in memory, for tests and for previews. */
class InMemoryDialerPreferences(private var iso: String? = null, private var chosen: WhatsAppApp? = null) : DialerPreferences {
    override fun countryIso(): String? = iso
    override fun setCountryIso(iso: String) { this.iso = iso }
    override fun app(): WhatsAppApp? = chosen
    override fun setApp(app: WhatsAppApp?) { chosen = app }
}
