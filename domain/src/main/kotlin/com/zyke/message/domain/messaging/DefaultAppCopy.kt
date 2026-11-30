package com.zyke.message.domain.messaging

/** The words of the "Default messaging app" page, in one place so the page, the tests and the docs say the same thing. */
object DefaultAppCopy {
    const val TITLE = "Default messaging app"
    const val SUMMARY_IS = "Zyke is your default messaging app"
    const val SUMMARY_NOT = "Another app handles your texts"
    const val STATUS_IS = "Zyke is your default app"
    const val STATUS_NOT = "Zyke is not your default app"
    const val WHAT_CHANGES = "If you make Zyke your default, it receives and stores incoming texts, can send and reply, and shows the notifications for them. You can switch back any time in Android settings."
    const val WHAT_YOU_LOSE = "RCS chats and group or picture messages (MMS) are not supported by Zyke yet and will not work while Zyke is the default. RCS only works in Google Messages. Choose Zyke only if you mostly use SMS and bank texts."
    const val MAKE = "Make Zyke my default"
    const val NOT_NOW = "Not now"
    const val SWITCH_BACK_TITLE = "How to switch back"
    const val SWITCH_BACK = "Open Android Settings, then Apps, Default apps, SMS app, and choose your other messaging app."
    const val COMPOSER_HINT = "Make Zyke your default app to send messages"
    const val DECLINED = "Nothing changed. Your other messaging app still handles your texts."
    const val UNAVAILABLE = "This phone does not offer a choice of messaging app."

    fun pictures(count: Int): String =
        if (count <= 0) "" else "$count picture or group ${if (count == 1) "message" else "messages"} could not be opened. Zyke cannot open these yet."
}
