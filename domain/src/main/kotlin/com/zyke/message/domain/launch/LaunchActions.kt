package com.zyke.message.domain.launch

/**
 * The words a notification, widget or tile uses to ask the app to open something: the action of the intent that starts the
 * main activity, and the extras that go with it. They live in `:domain` so the entry points that build those intents
 * (`notifications`) and the screens that read them (`presentation`) share a vocabulary without importing each other.
 * The values are part of the app's public intent surface (pending intents that are already posted carry them): do not rename.
 */
object LaunchActions {
    const val OPEN_FLIGHT = "com.zyke.message.action.OPEN_FLIGHT"
    const val EXTRA_FLIGHT_KEY = "com.zyke.message.extra.FLIGHT_KEY"

    const val OPEN_TRAIN = "com.zyke.message.action.OPEN_TRAIN"
    const val EXTRA_TRAIN_KEY = "com.zyke.message.extra.TRAIN_KEY"

    const val OPEN_MARKET_WATCH = "com.zyke.message.action.OPEN_MARKET_WATCH"

    const val OPEN_INVESTMENTS = "com.zyke.message.action.OPEN_INVESTMENTS"
    const val EXTRA_HOLDING = "com.zyke.message.extra.HOLDING"

    const val ADD_ENTRY = "com.zyke.message.action.ADD_ENTRY"
    const val EXTRA_KIND = "com.zyke.message.extra.KIND"

    /** A flight or journey key travels in an intent; a value outside this length range is not one of ours and is ignored. */
    val KEY_LENGTH: IntRange = 3..40

    /** The key an intent carried, or null when it is not a plausible one. */
    fun keyOrNull(raw: String?): String? = raw?.takeIf { it.length in KEY_LENGTH }
}
