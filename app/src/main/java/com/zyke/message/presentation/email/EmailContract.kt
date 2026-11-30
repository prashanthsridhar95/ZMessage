package com.zyke.message.presentation.email

import com.zyke.message.domain.email.EmailAlert
import com.zyke.message.domain.email.EmailAlertKind
import com.zyke.message.domain.email.EmailAlertSettings
import com.zyke.message.domain.email.EmailProvider
import com.zyke.message.domain.email.EmailSyncEvery

/** Email alerts: the settings and what was read, the one-time explanation, the connect form and the offers (onboarding page, HDFC card). */
object EmailContract {
    data class State(
        val settings: EmailAlertSettings = EmailAlertSettings(),
        /** The alerts kept on this phone (read from email). */
        val alerts: List<EmailAlert> = emptyList(),
        /** A read of the mailbox is running. */
        val busy: Boolean = false,
        /** The one-time explanation is open: the switch was tapped before it was ever accepted. */
        val explaining: Boolean = false,
        /** Connect is waiting for the mail provider. */
        val connecting: Boolean = false,
        /** Why the last Connect failed, in words, or null. */
        val connectProblem: String? = null,
        /** Bumped when a Connect worked, so the form that took the password can forget it. */
        val connectedVersion: Int = 0
    ) {
        val understood: Int get() = alerts.count { it.kind != EmailAlertKind.UNCLEAR }
        val notUnderstood: Int get() = alerts.size - understood
    }

    sealed interface Intent {
        /** The switch was tapped to [wanted]; turning on asks for the one-time explanation first. */
        data class SwitchTapped(val wanted: Boolean) : Intent
        data object ExplanationDismissed : Intent
        data object ExplanationAccepted : Intent
        data class SetSyncEvery(val every: EmailSyncEvery) : Intent
        data class SetKeepMonths(val months: Int) : Intent
        data object SyncNow : Intent
        data object Disconnect : Intent
        data object DeleteAlerts : Intent

        /** The provider was changed in the connect form: the last problem no longer applies. */
        data object ProviderChanged : Intent

        data class Connect(val provider: EmailProvider, val address: String, val password: String) : Intent {
            /** Never the address or the password: an intent may be written down by name, and this one carries a secret. */
            override fun toString(): String = "Connect"
        }

        /** The "HDFC is stopping UPI SMS alerts" offer was answered, either way. */
        data object HdfcNoticeAnswered : Intent

        /** The onboarding or update page was answered ("Not now", back or a swipe away). */
        data object PromptAnswered : Intent

        /** "Continue" on the consent page: the question is answered and the connect form follows; nothing is switched on. */
        data object PromptConsented : Intent
    }

    sealed interface Effect
}
