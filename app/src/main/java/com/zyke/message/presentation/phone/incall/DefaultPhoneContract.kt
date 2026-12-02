package com.zyke.message.presentation.phone.incall

import com.zyke.message.domain.phone.incall.DefaultPhoneCopy

/** Zyke Phone, Default phone app: whether Zyke Phone is the phone's default phone app, the way to make it so, and the test of the call screen. */
object DefaultPhoneContract {
    data class State(
        val isDefault: Boolean = false,
        /** The phone offers a choice of phone app at all. */
        val available: Boolean = true,
        val demo: Boolean = false,
        /** Android lets Zyke Phone post notifications (an incoming call shows over the lock screen through one). */
        val alertsOn: Boolean = true,
        /** One quiet line about what just happened (declined, unavailable, a call in progress), or null. */
        val notice: String? = null
    ) {
        val statusTitle: String get() = if (isDefault) DefaultPhoneCopy.STATUS_IS else DefaultPhoneCopy.STATUS_NOT
    }

    sealed interface Intent {
        /** The page came to the front: the default app may have been changed in Android's settings. */
        data object Refresh : Intent

        /** "Make Zyke Phone my default": asks the system, once, and only because the person tapped. */
        data object MakeDefault : Intent

        /** The system's answer to the request. */
        data object RequestAnswered : Intent
        data object NotNow : Intent

        /** "Test the call screen": a made-up incoming call, no telecom. */
        data object TestScreen : Intent
        data object OpenAlertSettings : Intent
    }

    sealed interface Effect {
        /** Launch the system's request (the role dialog, or the change-default screen before Android 10). */
        data object LaunchRequest : Effect

        /** Open the call screen with a made-up call. */
        data object LaunchDemoCall : Effect
        data object OpenNotificationSettings : Effect
    }
}
