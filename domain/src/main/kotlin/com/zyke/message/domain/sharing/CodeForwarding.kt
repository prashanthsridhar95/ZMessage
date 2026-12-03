package com.zyke.message.domain.sharing

import com.zyke.message.domain.model.ClassifiedMessage

/** What a code message's page offers: the sender its future codes would be forwarded as, or why they never can be. */
data class ForwardChoice(
    /** The built-in service or custom source this sender's codes count as; null when none can be made. */
    val source: ShareSource?,
    /** Why codes like this one are never forwarded ("Bank and payment codes can't be shared"), or null. */
    val blocked: String?
) {
    val canForward: Boolean get() = source != null && blocked == null
}

/**
 * "Forward future codes from this sender", on a code's own page. It never sends anything: it names the source and says, per trusted person,
 * whether they get its codes. Choosing a person there is the same setting as choosing the sender for them in Settings, and the same hard
 * blocks apply: the test is [CodeSharing.review] itself, run on this message as if it had just arrived and the person had chosen it.
 */
object CodeForwarding {
    private const val PROBE = "probe"

    fun of(message: ClassifiedMessage, rules: CodeSharingRules): ForwardChoice {
        val sms = message.message
        val source = ShareSources.matching(sms.sender, sms.body, rules.sources).firstOrNull()
            ?: ShareSources.custom(sms.sender, ShareBrand.fromBody(sms.body).orEmpty(), rules.sources)
        if (source == null) {
            val key = ShareSources.key(sms.sender)
            val blockedSender = key.isNotEmpty() && ShareSources.isBlocked(key, "")
            val reason = if (blockedSender) ShareSources.BLOCKED_REASON else "This sender has no name codes can be matched by"
            return ForwardChoice(null, reason)
        }
        val probe = CodeSharingRules(
            enabled = true,
            contacts = listOf(TrustedContact(PROBE, "", "+919876543210", setOf(source.id))),
            sources = ShareSources.add(rules.sources, source)
        )
        val reasons = CodeSharing.review(message, probe, sms.date).decision.reasons
        val blocked = when {
            ShareSkip.FINANCIAL in reasons -> ShareSources.BLOCKED_REASON
            ShareSkip.ACCOUNT_SECURITY in reasons -> "Government, insurance and phone-account codes can't be shared"
            else -> null
        }
        return ForwardChoice(source, blocked)
    }

    /** Each trusted person and whether they get [source]'s codes now. */
    fun people(rules: CodeSharingRules, source: ShareSource): List<Pair<TrustedContact, Boolean>> =
        rules.contacts.map { it to (it.everyCode || source.id in it.services) }

    /** One line under the switches: what will happen to the next code from this sender. */
    fun summary(rules: CodeSharingRules, source: ShareSource, now: Long): String {
        val takers = rules.contacts.filter { it.enabled && (it.everyCode || source.id in it.services) }
        return when {
            !rules.enabled -> "Code sharing is off, so nothing is forwarded"
            CodeSharing.isPaused(rules, now) -> "Code sharing is paused"
            takers.isEmpty() -> "Not forwarded to anyone"
            else -> "Each new ${source.label} code goes to ${takers.joinToString { it.name }}, as “${source.label} code” only"
        }
    }
}
