package com.zyke.message.domain.phone

/**
 * Calls that other apps (WhatsApp, Meet, Signal) write into the phone's call log carry the app's component. This tells the phone network's
 * own calls from theirs and names the common apps when the phone cannot be asked (an app the system does not let Zyke see).
 */
object CallApps {
    /** The packages of the phone network's own calls: SIM calls, the system's telephony and Telecom. */
    private val NETWORK = setOf("com.android.phone", "com.android.server.telecom", "com.samsung.android.incallui")

    private val KNOWN = mapOf(
        "com.whatsapp" to "WhatsApp",
        "com.whatsapp.w4b" to "WhatsApp Business",
        "com.google.android.apps.tachyon" to "Google Meet",
        "org.thoughtcrime.securesms" to "Signal",
        "org.telegram.messenger" to "Telegram",
        "com.skype.raider" to "Skype",
        "us.zoom.videomeetings" to "Zoom",
        "com.microsoft.teams" to "Teams"
    )

    /** The package of a call log's `phone_account_component_name`, "com.whatsapp" of "com.whatsapp/com.whatsapp.voipcalling.(service)". */
    fun packageOf(component: String?): String? = component?.substringBefore('/')?.trim()?.takeIf { it.isNotEmpty() }

    /** Whether [packageName] is another app's (not the phone network's). */
    fun isOtherApp(packageName: String?): Boolean = packageName != null && packageName !in NETWORK

    /** A name for [packageName] when the phone gives none: the known apps by name, else "App call". */
    fun fallbackLabel(packageName: String): String = KNOWN[packageName] ?: APP_CALL

    fun isWhatsApp(packageName: String): Boolean = packageName == "com.whatsapp" || packageName == "com.whatsapp.w4b"

    const val APP_CALL = "App call"
}
