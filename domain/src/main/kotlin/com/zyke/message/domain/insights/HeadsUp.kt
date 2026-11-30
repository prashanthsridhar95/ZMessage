package com.zyke.message.domain.insights

import com.zyke.message.domain.conversation.DisplayNames
import com.zyke.message.domain.ledger.Counting
import com.zyke.message.domain.util.toBigDecimalOrNull
import com.zyke.message.domain.ledger.ManualEntries
import com.zyke.message.domain.ledger.UnusualSpend
import com.zyke.message.domain.model.ClassifiedMessage
import com.zyke.message.domain.model.MessageContent
import java.math.BigDecimal
import java.time.ZoneId

enum class HeadsUpKind { UNUSUAL_SPEND, LOW_BALANCE, CANCELLED_CHARGE }

/** What to tell the person about a payment that has just arrived. The amounts are for the unlocked phone only. */
data class HeadsUp(val kind: HeadsUpKind, val title: String, val text: String)

/** Decides whether a newly arrived payment deserves a quiet heads-up: far above the usual, or leaving the account low. */
object HeadsUps {
    private const val DAY_MS = 24L * 60 * 60 * 1000

    private fun payeeName(message: ClassifiedMessage, payee: String): String =
        if (payee.isBlank() && DisplayNames.nickname(message) == null) "a payee" else DisplayNames.named(message, payee)

    fun evaluate(
        message: ClassifiedMessage,
        history: List<ClassifiedMessage>,
        lowBalanceFloor: BigDecimal?,
        zone: ZoneId,
        nowMs: Long = message.message.date,
        cancelled: Map<String, java.time.LocalDate> = emptyMap()
    ): List<HeadsUp> {
        val tx = message.content as? MessageContent.Transaction ?: return emptyList()
        val amount = Counting.spend(message) ?: return emptyList()
        val result = mutableListOf<HeadsUp>()

        // A charge from a subscription the person said they cancelled.
        CancelledCharges.check(message, history.filter { it.message.body != message.message.body }, cancelled, zone)?.let {
            result += HeadsUp(
                HeadsUpKind.CANCELLED_CHARGE,
                "Charged after you cancelled",
                "${it.name} charged ${money(it.amount)} after you marked it cancelled."
            )
        }

        // The person's usual: debits in the last 90 days, not counting this one (it may already be in the inbox).
        val usual = history.mapNotNull { m ->
            val t = m.content as? MessageContent.Transaction ?: return@mapNotNull null
            if (m.isPromotional || m.isMuted || ManualEntries.isManual(m)) return@mapNotNull null
            if (m.message.body == message.message.body) return@mapNotNull null
            if (m.message.date < nowMs - UnusualSpend.HISTORY_DAYS * DAY_MS || m.message.date > nowMs) return@mapNotNull null
            Counting.spend(m)
        }
        if (UnusualSpend.isUnusual(amount, usual)) {
            result += HeadsUp(
                HeadsUpKind.UNUSUAL_SPEND,
                "Bigger than usual",
                "${money(amount)} to ${payeeName(message, tx.payee)} is well above your usual payments."
            )
        }

        val floor = lowBalanceFloor?.takeIf { it.signum() > 0 }
        val balance = if (floor != null && !tx.isCard) BalanceReader.statedIn(message, zone) else null
        if (floor != null && balance != null && balance.amount < floor) {
            result += HeadsUp(
                HeadsUpKind.LOW_BALANCE,
                "Balance is low",
                "${balance.bank.ifEmpty { "Account" }} •• ${balance.account} has ${money(balance.amount)}, below your ${money(floor)} floor."
            )
        }
        return result
    }

    private fun money(amount: BigDecimal) = PaceNudges.money(amount)
}
