package com.zyke.message.domain.sharing

import com.zyke.message.domain.device.CodeSharingFacts

/** What happened to the harmless test text sent to one trusted person. */
enum class ShareTestResult { QUEUED, NO_PERMISSION, TOO_SOON, FAILED }

/**
 * What the code-sharing screen asks of the phone without knowing how it is asked: what is allowed right now, the notification channel and
 * receiver that must be ready once sharing is switched on, and the two test sends. The implementation (notifications) is installed by
 * the `Application`, like the other ports; [AppCodeSharingSystem] is what the view model reads.
 */
interface CodeSharingSystem {
    /** What the phone allows right now, for [com.zyke.message.domain.device.CodeSharingHealth]. */
    fun facts(now: Long): CodeSharingFacts

    /** Sharing was switched on: the live receiver follows the settings and the notification channel exists. */
    fun prepareToShare()

    /** The harmless "Test from Zyke" text to one person, after the person confirmed it. Blocking: call off the main thread. */
    fun sendTest(contact: TrustedContact): ShareTestResult

    /** A made-up code from [serviceId] through the whole path to one person, as one plain sentence. Blocking: call off the main thread. */
    fun sendTestCode(contact: TrustedContact, serviceId: String): String
}

object NoCodeSharingSystem : CodeSharingSystem {
    override fun facts(now: Long): CodeSharingFacts =
        CodeSharingFacts(switchedOn = false, people = 0, paused = false, readingPaused = false, canHearTexts = false, canSendTexts = false, receiverOn = false)
    override fun prepareToShare() = Unit
    override fun sendTest(contact: TrustedContact): ShareTestResult = ShareTestResult.NO_PERMISSION
    override fun sendTestCode(contact: TrustedContact, serviceId: String): String = "Not available"
}

/** The installed [CodeSharingSystem]; [NoCodeSharingSystem] until the `Application` installs one. */
object AppCodeSharingSystem : CodeSharingSystem {
    @Volatile private var installed: CodeSharingSystem = NoCodeSharingSystem

    fun install(system: CodeSharingSystem) { installed = system }

    override fun facts(now: Long): CodeSharingFacts = installed.facts(now)
    override fun prepareToShare() = installed.prepareToShare()
    override fun sendTest(contact: TrustedContact): ShareTestResult = installed.sendTest(contact)
    override fun sendTestCode(contact: TrustedContact, serviceId: String): String = installed.sendTestCode(contact, serviceId)
}
