package com.zyke.message.domain.ledger

import com.zyke.message.domain.conversation.SenderKey
import com.zyke.message.domain.ledger.SamePaymentText.AMOUNT
import com.zyke.message.domain.ledger.SamePaymentText.AMOUNTS
import com.zyke.message.domain.ledger.SamePaymentText.BALANCE
import com.zyke.message.domain.ledger.SamePaymentText.BANK_ALERT
import com.zyke.message.domain.ledger.SamePaymentText.CONFIRMS
import com.zyke.message.domain.ledger.SamePaymentText.GATEWAY
import com.zyke.message.domain.ledger.SamePaymentText.INCOMING
import com.zyke.message.domain.ledger.SamePaymentText.NON_ALNUM
import com.zyke.message.domain.ledger.SamePaymentText.SPACES
import com.zyke.message.domain.ledger.SamePaymentText.STRICT_GATEWAY
import com.zyke.message.domain.ledger.SamePaymentText.WORD
import com.zyke.message.domain.ledger.SamePaymentText.nameKey
import com.zyke.message.domain.ledger.SamePaymentText.refsOf
import com.zyke.message.domain.ledger.SamePaymentText.txnRefsOf
import com.zyke.message.domain.model.ClassifiedMessage
import com.zyke.message.domain.model.MessageContent
import com.zyke.message.domain.util.BodyMemo
import com.zyke.message.domain.util.toBigDecimalOrNull
import java.math.BigDecimal

/** What one message says that can link it to another payment text: references, amounts, wording. Read once per body (see [SamePayment]). */
internal class SameFacts(raw: String) {
    val flat: String = SPACES.replace(BodyMemo.bounded(raw), " ")
    val refs: Set<String> = refsOf(flat)
    /** The bank's transaction reference number(s): digits only, 9 to 16 of them; what makes two texts one transaction. */
    val txnRefs: Set<String> = txnRefsOf(flat)
    val confirms: Boolean = CONFIRMS.containsMatchIn(flat) && !INCOMING.containsMatchIn(flat)
    val gateway: Boolean = GATEWAY.containsMatchIn(flat)
    /** A gateway's confirmation that happens to name a card: it is not a bank's debit. */
    val gatewayText: Boolean = STRICT_GATEWAY.containsMatchIn(flat) && !BANK_ALERT.containsMatchIn(flat)
    val amount: BigDecimal? = AMOUNT.find(flat)?.groupValues?.get(1)?.replace(",", "")?.toBigDecimalOrNull()
    /** Every distinct amount the text states (a booking can state a fare and a fee), at most four. */
    val amounts: List<BigDecimal> by lazy {
        val found = ArrayList<BigDecimal>(4)
        for (m in AMOUNTS.findAll(flat)) {
            val v = m.groupValues[1].replace(",", "").toBigDecimalOrNull()?.takeIf { it.signum() > 0 } ?: continue
            if (found.none { it.compareTo(v) == 0 }) found += v
            if (found.size >= 4) break
        }
        found
    }
    /** The wording as a set of lower-case words (numbers and one-letter words left out): what two alerts of the same bank template share. */
    val template: Set<String> by lazy { WORD.findAll(flat.lowercase()).mapTo(HashSet()) { it.value } }
    /** The text states the account's balance: it is a reading of the account, so it is the one a pair keeps. */
    val statesBalance: Boolean by lazy { BALANCE.containsMatchIn(flat) }
    /** Letters and digits only, lower case: where a merchant's name is looked for. */
    val squashed: String = NON_ALNUM.replace(flat.lowercase(), "")
}

internal class SameNode(val message: ClassifiedMessage, val amount: BigDecimal, val body: SameFacts) {
    val date: Long get() = message.message.date
    val id: Long get() = message.id
    val tx: MessageContent.Transaction? get() = message.content as? MessageContent.Transaction
    val source: String = SenderKey.of(message.message.sender)
    /** What a merchant is called in this message, for finding it in another: no domain of a UPI address, no short or generic names. */
    val name: String? = tx?.let { nameKey(it.payee) }
}
