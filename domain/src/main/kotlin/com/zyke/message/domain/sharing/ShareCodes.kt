package com.zyke.message.domain.sharing

import com.zyke.message.domain.classification.MessageClassifier
import com.zyke.message.domain.demo.AppDemo
import com.zyke.message.domain.diag.AppLog
import com.zyke.message.domain.model.ClassifiedMessage
import java.util.UUID

/**
 * What passing a code on needs from the phone, and nothing more: whether texts may be sent, and the one act of handing a text to the
 * phone for one person. The implementation (notifications) keeps the SIM choice, the sent and delivered reports and the notification
 * after a failure; it logs the class of an exception and never a number or a text.
 */
interface CodeTextSender {
    /** The phone lets the app send texts (SEND_SMS is granted, and this is not Demo mode). */
    fun canSend(): Boolean

    /** Hands [text] to the phone for [contact]; [entry] is the log line its reports will update. False when it could not be queued. */
    fun send(contact: TrustedContact, text: String, entry: ShareLogEntry): Boolean
}

/**
 * Passes a login code that has just arrived on to the people the person chose (see [CodeSharing] for the rules: which services, the hours,
 * the pause, the once-per-code history). It is the one path a message takes, for a real text and for "Send a test code" alike: review, then
 * permission, then send, then the note in "Recent codes seen". It is called for a live message only, never when the inbox is read.
 *
 * Nothing here writes a code, a phone number or message text anywhere: the developer log gets counts and reasons, the saved log gets the
 * service, the person's name, the time and the status. Demo mode never gets here.
 */
class ShareCodes(
    private val repository: CodeSharingRepository,
    private val texts: CodeTextSender,
    private val classifier: MessageClassifier,
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val newId: () -> String = { UUID.randomUUID().toString() }
) {
    /**
     * Called after the message was classified. Decides, then sends. Never throws: whatever goes wrong with one person must not stop the
     * next. Every code-like message is also noted in "Recent codes seen" (the sender header, the time, the service and the outcome; never
     * the code or the text).
     */
    fun onLiveMessage(message: ClassifiedMessage) {
        if (AppDemo.active) return
        runCatching {
            handle(message, repository.rules.value, test = null)
        }.onFailure { AppLog.d("sharing") { "code share failed: ${it.javaClass.simpleName}" } }
    }

    /**
     * The one path a message takes, for a real text and for "Send a test code" alike. [test] is the one person a test goes to (with the
     * made-up text), else null. Returns how it ended, or null when there was nothing to say (sharing off, or not a code).
     */
    private fun handle(message: ClassifiedMessage, rules: CodeSharingRules, test: TrustedContact?): SeenOutcome? {
        if (!rules.enabled) return null
        val now = clock()
        val scoped = if (test == null) rules else rules.copy(contacts = listOf(test))
        val history = if (test == null) repository.history(now) else ShareHistory()
        val review = CodeSharing.review(message, scoped, now, history)
        val sender = message.message.sender
        fun note(outcome: SeenOutcome, detail: String = "") {
            if (!review.codeLike && test == null) return
            repository.addSeen(SeenCodes.entry(newId(), now, sender, review.service?.id, outcome, detail, test = test != null, label = review.label))
        }
        val decision = review.decision
        AppLog.d("sharing") { "code share: ${decision.shares.size} to send, skipped for ${decision.reasons.joinToString { it.name }.ifEmpty { "none" }}" }
        if (decision.shares.isEmpty()) {
            note(review.outcome)
            return review.outcome
        }
        if (!texts.canSend()) {
            AppLog.d("sharing") { "no permission to send texts" }
            note(SeenOutcome.NO_PERMISSION)
            return SeenOutcome.NO_PERMISSION
        }
        val sentTo = ArrayList<String>()
        var failed = false
        for (share in decision.shares) {
            runCatching {
                val entry = ShareLogEntry(newId(), share.source.id, share.contact.id, share.contact.name, now, ShareStatus.SENDING, test = test != null, label = share.source.label)
                repository.addLog(entry)
                if (test == null) repository.remember(SentRecord(share.contact.id, share.source.id, now, share.codeKey))
                val text = if (test != null) CodeSharing.testText(share.source) else share.text
                if (texts.send(share.contact, text, entry)) sentTo += share.contact.name else failed = true
            }.onFailure {
                failed = true
                AppLog.d("sharing") { "one send failed: ${it.javaClass.simpleName}" }
            }
        }
        val outcome = if (sentTo.isNotEmpty()) SeenOutcome.SENT else SeenOutcome.SEND_FAILED
        note(outcome, if (sentTo.isNotEmpty()) sentTo.joinToString(", ") else "the phone refused the text")
        if (failed && sentTo.isNotEmpty()) AppLog.d("sharing") { "some sends failed" }
        return outcome
    }

    /** The harmless "Test from Zyke" text to one person, after the person confirmed it. */
    fun sendTest(contact: TrustedContact): ShareTestResult {
        if (AppDemo.active || !texts.canSend()) return ShareTestResult.NO_PERMISSION
        val now = clock()
        if (!CodeSharing.canSendTest(repository.log.value, contact.id, now)) return ShareTestResult.TOO_SOON
        val entry = ShareLogEntry(newId(), "", contact.id, contact.name, now, ShareStatus.SENDING, test = true)
        repository.addLog(entry)
        return if (texts.send(contact, CodeSharing.TEST_TEXT, entry)) ShareTestResult.QUEUED else ShareTestResult.FAILED
    }

    /**
     * "Send a test code": a made-up message from the source [serviceId] goes through the same path as a real text (classify, review, send)
     * to this one person, and the text they get says "Zyke TEST". It follows the real rules, so a pause, the hours or a missing permission
     * show up as the reason instead of a send. Returns one plain sentence for the person.
     */
    fun sendTestCode(contact: TrustedContact, serviceId: String): String {
        if (AppDemo.active) return "Not available in Demo mode"
        val rules = repository.rules.value
        val service = ShareSources.find(serviceId, rules.sources) ?: return "Choose a sender first"
        if (service.isPhone) return "A test code can't be made for a phone number"
        val now = clock()
        if (!CodeSharing.canSendTest(repository.log.value, contact.id, now)) return "A test was just sent: wait a minute"
        if (!rules.enabled) return "Switch Share codes on first"
        val fake = classifier.classify(CodeSharing.testMessage(service, now))
        val outcome = runCatching { handle(fake, rules, test = contact) }.getOrNull() ?: return "Couldn't run the test"
        return SeenCodes.reason(SeenCodes.entry("", now, "", service.id, outcome, test = false), rules.sources)
            .let { if (outcome == SeenOutcome.SENT) "Test code sent to ${contact.name}" else it }
    }
}
