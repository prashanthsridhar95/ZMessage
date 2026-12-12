package com.zyke.message.domain.conversation

import com.zyke.message.domain.categories.CategoryKey
import com.zyke.message.domain.model.ClassifiedMessage

/**
 * The one place a notification, widget or digest asks "what do we call this sender or payee?", so it answers as the screens do:
 * the person's nickname (already on the message as [com.zyke.message.domain.model.Merchant.name] once the nickname stage has run, see
 * [com.zyke.message.domain.nickname.NicknameStage]), else the name the message itself gives, else what [SenderDisplay] makes of the
 * sender (registered brand, the brand the text spells out, the number or header as it is).
 *
 * Text a parser took from the message is only used when it is a real name: a parsed title that is just the sender's own id or number
 * ("57575625", "+918870944644") is replaced by the sender's display name, which is where a nickname would show.
 */
object DisplayNames {

    /** The name the person gave this message's sender or payee (or this one payment), or null. */
    fun nickname(message: ClassifiedMessage): String? {
        val merchant = message.merchant
        val name = merchant.name.trim()
        return if (merchant.renamed && name.isNotEmpty()) name else null
    }

    /**
     * The name the person gave the sender itself, or null. A name given to a payee ("Anthropic" for a card spend) or to one payment
     * names who was paid, not the bank that sent the text, so it never becomes the sender's title or a card bill's bank.
     */
    fun senderNickname(message: ClassifiedMessage): String? {
        if (message.nicknameOwn || CategoryKey.payeeOf(message).isNotBlank()) return null
        return nickname(message)
    }

    /** The name of the message's sender, as the app's lists show it. */
    fun sender(message: ClassifiedMessage, fallbackName: String? = null): String {
        val sms = message.message
        return SenderDisplay.of(sms.sender, senderNickname(message), fallbackName, sms.body).name
    }

    /** [parsed], a name read from the message, unless the person named it, or it is only the raw sender id (then the sender's display name). */
    fun named(message: ClassifiedMessage, parsed: String): String {
        nickname(message)?.let { return it }
        val text = parsed.trim()
        return if (text.isEmpty() || isRawSender(message, text)) sender(message) else text
    }

    /** A card bill's label "Axis Card •• 8065" with the person's name for the bank in place of the bank's own, keeping the card's digits. */
    fun cardLabel(message: ClassifiedMessage, label: String): String {
        val nick = senderNickname(message) ?: return label
        val tail = label.substringAfter(CARD_SEPARATOR, "")
        return if (tail.isEmpty()) nick else nick + CARD_SEPARATOR + tail
    }

    private fun isRawSender(message: ClassifiedMessage, text: String): Boolean {
        val raw = message.message.sender.trim()
        return text.equals(raw, ignoreCase = true) || text.equals(SenderKey.displayAddress(raw), ignoreCase = true)
    }

    private const val CARD_SEPARATOR = " •• "
}
