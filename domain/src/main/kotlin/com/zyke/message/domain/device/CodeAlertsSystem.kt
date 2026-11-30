package com.zyke.message.domain.device

import com.zyke.message.domain.classification.MessageClassifier

/**
 * When the live text receiver has to be on. It is off in the manifest and switched on only while something needs to hear a new text:
 * the one-time-code and card-bill buttons, passing codes on to trusted people, or remembering where purchases happen.
 */
object LiveReceiverPolicy {
    fun wanted(liveAlerts: Boolean, codeSharing: Boolean, spendPlaces: Boolean): Boolean = liveAlerts || codeSharing || spendPlaces
}

/** The notification channel the one-time-code alerts are posted on (its system settings page is opened by id). */
object CodeAlertChannels {
    const val CODE = "otp_codes"
}

/**
 * What the code-alert settings ask of the phone without knowing how it is asked: what the phone allows right now, the receiver that
 * must follow the switches, and the notification channels that must exist before their system page is opened. The implementation
 * (notifications) is installed by the `Application`, like the other ports; [AppCodeAlerts] is what the screens read.
 */
interface CodeAlertsSystem {
    /** What the phone allows right now, for [CodeAlertHealth]. */
    fun facts(switchedOn: Boolean, readingPaused: Boolean): CodeAlertFacts

    /** The receiver's enabled state follows the saved switches (code buttons, passing codes on, places). */
    fun refreshReceiver()

    /** The alert channels exist (harmless to repeat; the person's own choices for them are kept). */
    fun ensureChannels()

    /** A made-up code through the path a real one takes; false when nothing could be posted (notifications blocked, or Demo mode). */
    fun postTest(classifier: MessageClassifier): Boolean
}

object NoCodeAlertsSystem : CodeAlertsSystem {
    override fun facts(switchedOn: Boolean, readingPaused: Boolean): CodeAlertFacts =
        CodeAlertFacts(switchedOn, readingPaused, canHearTexts = false, notificationsAllowed = false, channelOff = false)
    override fun refreshReceiver() = Unit
    override fun ensureChannels() = Unit
    override fun postTest(classifier: MessageClassifier): Boolean = false
}

/** The installed [CodeAlertsSystem]; [NoCodeAlertsSystem] until the `Application` installs one. */
object AppCodeAlerts : CodeAlertsSystem {
    @Volatile private var installed: CodeAlertsSystem = NoCodeAlertsSystem

    fun install(system: CodeAlertsSystem) { installed = system }

    override fun facts(switchedOn: Boolean, readingPaused: Boolean): CodeAlertFacts = installed.facts(switchedOn, readingPaused)
    override fun refreshReceiver() = installed.refreshReceiver()
    override fun ensureChannels() = installed.ensureChannels()
    override fun postTest(classifier: MessageClassifier): Boolean = installed.postTest(classifier)
}
