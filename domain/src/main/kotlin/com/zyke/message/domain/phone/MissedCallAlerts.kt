package com.zyke.message.domain.phone

/** The missed-call notification, as far as the rest of the app needs it: clearing it once the person has looked at History. */
fun interface MissedCallAlerts {
    fun clear()
}

/** The installed [MissedCallAlerts] (the notifications layer's); does nothing until the `Application` installs it. */
object AppMissedCallAlerts : MissedCallAlerts {
    @Volatile private var installed: MissedCallAlerts = MissedCallAlerts { }

    fun install(alerts: MissedCallAlerts) { installed = alerts }

    override fun clear() = installed.clear()
}
