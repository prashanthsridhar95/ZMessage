package com.zyke.message.presentation.messaging

import com.zyke.message.domain.messaging.DefaultAppCopy

/** Settings, Messages, Default messaging app: whether Zyke is the phone's messaging app, and the way to make it so. */
object DefaultSmsContract {
    data class State(
        val isDefault: Boolean = false,
        /** The phone offers a choice of messaging app at all. */
        val available: Boolean = true,
        val demo: Boolean = false,
        /** Picture or group messages (MMS) that arrived while Zyke was the default and that it could not open. */
        val unopenedPictures: Int = 0,
        val showTextOnLockScreen: Boolean = false,
        /** One quiet line about what just happened (declined, unavailable), or null. */
        val notice: String? = null
    ) {
        val picturesWarning: String get() = DefaultAppCopy.pictures(unopenedPictures)
        val statusTitle: String get() = if (isDefault) DefaultAppCopy.STATUS_IS else DefaultAppCopy.STATUS_NOT
    }

    sealed interface Intent {
        /** The page came to the front: the default app may have been changed in Android's settings. */
        data object Refresh : Intent
        /** "Make Zyke my default": asks the system, once, and only because the person tapped. */
        data object MakeDefault : Intent
        /** The system's answer to the request. */
        data object RequestAnswered : Intent
        data object NotNow : Intent
        data class SetShowTextOnLockScreen(val show: Boolean) : Intent
        data object ClearPictures : Intent
    }

    sealed interface Effect {
        /** Launch the system's request (the role dialog, or the change-default screen before Android 10). */
        data object LaunchRequest : Effect
    }
}
