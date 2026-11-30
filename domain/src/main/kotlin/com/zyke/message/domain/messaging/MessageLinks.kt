package com.zyke.message.domain.messaging

/** The keys a notification tap or a compose link uses to tell the app what to open. Values are checked again before use. */
object MessageLinks {
    /** The conversation a message notification opens. */
    const val EXTRA_THREAD_ADDRESS = "com.zyke.message.extra.THREAD_ADDRESS"

    /** An sms:/smsto: link opened the compose screen: the recipient and text it carried, already cleaned (see [SmsIntents]). */
    const val ACTION_COMPOSE = "com.zyke.message.action.COMPOSE"
    const val EXTRA_COMPOSE_TO = "com.zyke.message.extra.COMPOSE_TO"
    const val EXTRA_COMPOSE_BODY = "com.zyke.message.extra.COMPOSE_BODY"
}
