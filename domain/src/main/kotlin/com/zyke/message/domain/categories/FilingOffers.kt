package com.zyke.message.domain.categories

import com.zyke.message.domain.model.ClassifiedMessage
import com.zyke.message.domain.model.MessageCategory

/**
 * What the app offers right after the person files a sender or receiver under a category: the one tap to do the same for others
 * alike that are still unfiled, or (when their choices now repeat a word) a rule for that word. Pure: the screen shows the text and
 * runs the action.
 */
object FilingOffers {
    sealed interface Offer {
        val text: String
        val actionLabel: String
    }

    /** File the other senders [keys] under [category] as well. */
    data class FileSimilar(override val text: String, val keys: List<String>, val category: MessageCategory) : Offer {
        override val actionLabel: String get() = "File them"
    }

    /** Add the word rule: anything with [token] goes under [category]. */
    data class AddWordRule(override val text: String, val token: String, val category: MessageCategory) : Offer {
        override val actionLabel: String get() = "Add rule"
    }

    /**
     * The offer for the change from [before] to [now] of the person's category choices, or null: only one new filing of a sender or
     * receiver (never a single payment) makes an offer, and only when [messages] still show it.
     */
    fun detect(
        before: Map<String, MessageCategory>,
        now: Map<String, MessageCategory>,
        messages: List<ClassifiedMessage>,
        wordRules: Map<String, MessageCategory>
    ): Offer? {
        val added = now.filter { (key, category) -> !key.startsWith("msg:") && before[key] != category }
        if (added.size != 1) return null
        val entry = added.entries.single()
        val key = entry.key
        val category = entry.value
        val chosen = messages.firstOrNull { CategoryKey.of(it) == key } ?: return null
        val similar = SimilarSenders.find(chosen, messages, now)
        if (similar.isNotEmpty()) {
            val names = similar.take(2).joinToString(", ") { it.label }
            val more = if (similar.size > 2) " and ${similar.size - 2} more" else ""
            return FileSimilar("Also file $names$more under ${category.displayString}?", similar.map { it.key }, category)
        }
        val words = Tokens.of(key).toSet()
        val rule = Rules.suggestTokenRules(now, wordRules).firstOrNull { it.category == category && it.token in words } ?: return null
        return AddWordRule("Anything with \"${Rules.titleCase(rule.token)}\" under ${category.displayString}?", rule.token, rule.category)
    }
}
