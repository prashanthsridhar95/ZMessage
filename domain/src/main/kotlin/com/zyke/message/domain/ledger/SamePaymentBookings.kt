package com.zyke.message.domain.ledger

import com.zyke.message.domain.conversation.SenderKey
import com.zyke.message.domain.ledger.SamePayment.MINUTE_MS
import com.zyke.message.domain.ledger.SamePayment.RANK_NAME
import com.zyke.message.domain.ledger.SamePayment.RANK_REF
import com.zyke.message.domain.ledger.SamePayment.REF_WITHIN_MS
import com.zyke.message.domain.ledger.SamePayment.apart
import com.zyke.message.domain.ledger.SamePayment.labelOf
import com.zyke.message.domain.ledger.SamePaymentText.COMMON_WORDS
import com.zyke.message.domain.ledger.SamePaymentText.GENERIC_NAMES
import com.zyke.message.domain.ledger.SamePaymentText.MIN_NAME
import com.zyke.message.domain.ledger.SamePaymentText.NON_ALNUM
import com.zyke.message.domain.model.ClassifiedMessage
import com.zyke.message.domain.model.MessageContent
import com.zyke.message.domain.util.toBigDecimalOrNull
import java.math.BigDecimal

/** A merchant's booking or order confirmation read from a text, with what links it to a bank debit. */
internal class SameBooking(val message: ClassifiedMessage, val life: MessageContent.Life, val body: SameFacts) {
    val date: Long get() = message.message.date
    val source: String = SenderKey.of(message.message.sender)
    /** Every amount the confirmation states: the order value some state, the fare and fees a booking may state. */
    val amounts: List<BigDecimal> = life.amount?.toBigDecimalOrNull()?.takeIf { it.signum() > 0 }?.let { listOf(it) } ?: body.amounts
    val refs: Set<String> = body.refs + listOfNotNull(life.reference?.takeIf { r -> r.count { it.isDigit() } >= 5 }?.uppercase())
    /** What the merchant is called in this message: the title read from it and the sender's own name. */
    val names: List<String> = listOf(life.title, SenderKey.displayAddress(message.message.sender)).map { NON_ALNUM.replace(it.lowercase(), "") }.filter { it.length >= MIN_NAME }.distinct()
}

/** Links a merchant's booking or order confirmation to the bank debit that paid for it (see [SamePayment]). */
internal object SamePaymentBookings {
    private const val BOOKING_WITHIN_MS = 15 * MINUTE_MS
    private const val BOOKING_NO_AMOUNT_WITHIN_MS = 10 * MINUTE_MS
    private const val BOOKING_AMBIGUOUS_MS = 3 * MINUTE_MS
    private const val BOOKING_CONFIRMED = "Booking confirmed"
    private const val ORDER_PLACED = "Order placed"

    fun isBooking(c: MessageContent.Life): Boolean =
        (c.kind == com.zyke.message.domain.life.LifeKind.TRAVEL && c.status == BOOKING_CONFIRMED) ||
            (c.kind == com.zyke.message.domain.life.LifeKind.DELIVERY && c.status == ORDER_PLACED)

    private fun related(x: String, y: String): Boolean {
        if (x.length < MIN_NAME || y.length < MIN_NAME) return false
        if (x.contains(y) || y.contains(x)) return true
        var n = 0
        while (n < x.length && n < y.length && x[n] == y[n]) n++
        return n >= MIN_NAME
    }


    private fun payeeWords(payee: String): List<String> =
        payee.substringBefore('@').lowercase().split(Regex("[^a-z0-9]+")).filter { it.length >= MIN_NAME && it !in COMMON_WORDS && it !in GENERIC_NAMES }

    private fun payeeNamesMerchant(a: SameNode, b: SameBooking): Boolean {
        val payee = a.tx?.payee ?: return false
        return payeeWords(payee).any { w -> b.names.any { n -> related(w, n) } }
    }

    private fun textNamesMerchant(a: SameNode, b: SameBooking): Boolean {
        val key = a.name
        if (key != null && b.body.squashed.contains(key)) return true
        return b.names.any { n -> n !in COMMON_WORDS && a.body.squashed.contains(n) }
    }

    private class BookEdge(val anchor: SameNode, val booking: SameBooking, val rank: Int, val gap: Long)

    fun match(anchors: List<SameNode>, bookings: List<SameBooking>, found: MutableMap<Long, SamePaymentLink>) {
        if (bookings.isEmpty() || anchors.isEmpty()) return
        val edges = ArrayList<BookEdge>()
        for (b in bookings) {
            val known = b.amounts.isNotEmpty()
            for (a in anchors) {
                val gap = kotlin.math.abs(a.date - b.date)
                if (gap > REF_WITHIN_MS) continue
                val equal = known && b.amounts.any { it.compareTo(a.amount) == 0 }
                // A confirmation that states an amount must state this one.
                if (known && !equal) continue
                val rank = when {
                    a.body.refs.any { it in b.refs } -> RANK_REF
                    equal && gap <= BOOKING_WITHIN_MS && (payeeNamesMerchant(a, b) || textNamesMerchant(a, b)) -> RANK_NAME
                    !known && gap <= BOOKING_NO_AMOUNT_WITHIN_MS && payeeNamesMerchant(a, b) -> RANK_NAME
                    else -> continue
                }
                edges += BookEdge(a, b, rank, gap)
            }
        }
        if (edges.isEmpty()) return
        edges.sortWith(compareByDescending<BookEdge> { it.rank }.thenBy { it.gap }.thenBy { it.booking.message.id }.thenBy { it.anchor.id })
        // Two debits that both fit one confirmation about equally well: no link, rather than a guess.
        val ambiguous = HashSet<Long>()
        for ((id, list) in edges.groupBy { it.booking.message.id }) {
            val top = list.first()
            if (top.rank == RANK_NAME && list.any { it !== top && it.rank == RANK_NAME && it.anchor.id != top.anchor.id && it.gap - top.gap < BOOKING_AMBIGUOUS_MS }) ambiguous += id
        }
        val taken = HashSet<String>()
        val done = HashSet<Long>()
        for (e in edges) {
            val id = e.booking.message.id
            if (id in done || id in ambiguous) continue
            // One debit takes one confirmation from each sender, so two equal bookings keep their own.
            if (!taken.add("${e.anchor.id}|${e.booking.source}")) continue
            done += id
            val label = labelOf(e.anchor.message)
            found[id] = if (e.rank == RANK_REF) {
                SamePaymentLink(SamePaymentKind.CERTAIN, e.anchor.id, label, "Same reference number as the $label", "ref")
            } else {
                SamePaymentLink(SamePaymentKind.CERTAIN, e.anchor.id, label, "Same amount and merchant as the $label, ${apart(e.anchor.date, e.booking.date)}", "booking")
            }
        }
    }
}
