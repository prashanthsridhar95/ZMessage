package com.zyke.message.domain.ledger

import com.zyke.message.domain.categories.CategoryKey
import com.zyke.message.domain.conversation.SenderKey
import com.zyke.message.domain.mms.MmsMessages
import com.zyke.message.domain.model.ClassifiedMessage
import com.zyke.message.domain.model.MessageContent
import com.zyke.message.domain.model.NoticeKind
import com.zyke.message.domain.util.BodyMemo
import com.zyke.message.domain.util.toBigDecimalOrNull
import java.math.BigDecimal
import java.time.ZoneId

/**
 * One real payment often makes several texts: the bank's debit, a payment gateway's confirmation (Razorpay, PayU,
 * BillDesk, Cashfree), the merchant's "payment received", an app's "paid". Only the bank's debit (a message with an
 * account number) is money leaving the account, so it is the one that counts; the others, once linked to it, are
 * [Counted.NotCounted] ("Same payment as the HDFC debit"). Nothing is deleted or hidden: every text stays its own message.
 *
 * The link is made with the strongest evidence, never silently on weak evidence:
 * - "ref": the same amount and a shared reference number (UPI ref, txn id, RRN ...) within half an hour. This links on its own.
 * - "rule": the person said messages from this sender repeat a bank debit; same amount within ten minutes, and only one debit fits.
 * - "name": the same amount and the same merchant within ten minutes, but no shared reference: a question in Needs review.
 * - "time": only the same amount within three minutes: a question in Needs review.
 * Two texts with no bank debit (a gateway and a merchant) are only ever a question.
 *
 * Two more kinds of evidence (a linked message is shown inside the payment's one row, see [PaymentGroups]; nothing is deleted):
 * - A merchant's booking or order confirmation (IRCTC, an airline, a bus, a hotel, a shop: "Booking confirmed", "Order placed")
 *   follows a bank debit of the same amount within 15 minutes when it also names the same merchant or shares a reference. A
 *   confirmation with no amount needs a shared reference, or the debit's payee naming the same merchant within 10 minutes.
 *   Anything less is not linked at all (a booking is not a text the person can be asked about).
 * - Two bank messages about one transaction (an account alert and a UPI or card alert): they must carry the same reference
 *   number (or, with no reference on one of them, the same account and amount within two minutes) AND be worded in clearly
 *   different templates (a pair worded alike is linked only by the transaction reference rule below: five identical alerts are five payments).
 *   A shared reference links by itself; without one it is a "Same payment?" question. The one that states the account balance
 *   (else the earlier one) is the payment; the other stops counting, so a total and a balance both see one debit.
 *   Messages of opposite directions (a debit and the credit at the receiver) are never one payment.
 *
 * - One transaction told twice in the same words (an identical copy): two bank messages of one direction with the same account
 *   (last four digits), the same amount and the same transaction reference number (UPI Ref, RRN, UTR, "Ref No": 9 to 16 digits,
 *   see [transactionRefs]) within 48 hours are one transaction, whatever their wording, even word for word: a reference is
 *   unique to one transaction, so the second text is a certain repeat (layer [LAYER_COPY] when the bodies are identical). This is
 *   the ONLY way identical bodies are ever linked here: identical alerts with no reference, or with different references, stay
 *   separate payments and all count (five identical alerts are five payments); they only ever get the "Duplicates" question of
 *   Needs review, asked per pair. The payment that stays is the one that states the balance, else the text from the SMS provider
 *   (not a picture message or a chat notification), else the earlier one.
 *
 * Matching is one to one: one debit takes at most one text from each sender (a bank debit can be confirmed by Razorpay and
 * by the merchant, but two equal debits each take their own Razorpay text), and a shared reference beats nearness in time.
 * What the person answered always wins (see [SamePaymentDecisions]).
 */
object SamePayment {
    internal const val MINUTE_MS = 60_000L
    internal const val REF_WITHIN_MS = 30 * MINUTE_MS
    private const val NAME_WITHIN_MS = 10 * MINUTE_MS
    private const val TIME_WITHIN_MS = 3 * MINUTE_MS

    private const val BANK_PAIR_WITHIN_MS = 2 * MINUTE_MS
    private const val COPY_WITHIN_MS = 48 * 60 * MINUTE_MS

    /** [SamePaymentLink.layer] of a certain repeat whose body is word for word the payment's. */
    const val LAYER_COPY = "copy"
    private const val SIMILAR_TEMPLATE = 0.6

    private const val RANK_TIME = 1
    internal const val RANK_NAME = 2
    private const val RANK_RULE = 3
    internal const val RANK_REF = 4

    /** The transaction reference number(s) a bank message states (9 to 16 digits after "Ref", "UPI Ref No", "RRN", "UTR" ...); empty when it states none. */
    fun transactionRefs(body: String): Set<String> = SamePaymentText.transactionRefs(body)

    private val facts = BodyMemo { body -> SameFacts(body) }

    private fun hasAccount(tx: MessageContent.Transaction) = tx.accountNumber.any { it.isDigit() }

    private fun amountKey(a: BigDecimal) = a.stripTrailingZeros().toPlainString()

    /** True when [message] is a text the app has linked to another message as the same payment and so does not count. */
    fun isRepeat(message: ClassifiedMessage): Boolean = message.samePayment?.kind == SamePaymentKind.CERTAIN

    /** Plain wording of the message that is counted instead, for a row or a sentence. */
    internal fun labelOf(m: ClassifiedMessage): String {
        val tx = m.content as? MessageContent.Transaction
        if (tx != null && hasAccount(tx)) {
            val bank = tx.bankName.displayString.ifBlank { "bank" }
            return if (tx.isCard) "$bank card payment" else "$bank debit"
        }
        return SenderKey.displayAddress(m.message.sender) + " message"
    }

    internal fun apart(a: Long, b: Long): String {
        val minutes = kotlin.math.abs(a - b) / MINUTE_MS
        return if (minutes < 1) "under a minute apart" else if (minutes == 1L) "1 minute apart" else "$minutes minutes apart"
    }

    private class Edge(val anchor: SameNode, val follower: SameNode, val rank: Int, val gap: Long)

    /**
     * The messages (by id) that repeat another message's payment, each with the message that is counted instead. Messages the
     * person answered are settled by their word.
     */
    fun detect(messages: List<ClassifiedMessage>, decisions: SamePaymentDecisions, @Suppress("UNUSED_PARAMETER") zone: ZoneId): Map<Long, SamePaymentLink> {
        val anchors = ArrayList<SameNode>()
        val followers = ArrayList<SameNode>()
        /** Bank credits, only ever paired with each other (two alerts of one money in), never made followers of a debit. */
        val credits = ArrayList<SameNode>()
        val bookings = ArrayList<SameBooking>()
        val byId = HashMap<Long, ClassifiedMessage>()
        for (m in messages) {
            if (m.isPromotional || ManualEntries.isManual(m)) continue
            val body = facts.of(m.message)
            when (val c = m.content) {
                is MessageContent.Transaction -> {
                    val amount = c.amount.toBigDecimalOrNull()?.takeIf { it.signum() > 0 } ?: continue
                    byId[m.id] = m
                    if (hasAccount(c) && !(body.gatewayText && !c.isReceived)) {
                        // A real debit from an account or a card: the source of truth.
                        if (!c.isReceived) anchors += SameNode(m, amount, body)
                        else if (!c.isCardPayment && m.setAside == null) credits += SameNode(m, amount, body)
                    } else if (m.setAside == null && !(c.isCardPayment && c.isReceived) && (!c.isReceived || body.confirms)) {
                        followers += SameNode(m, amount, body)
                    }
                }
                is MessageContent.Notice -> if (c.kind == NoticeKind.PAYMENT_CONFIRMATION && body.refs.isNotEmpty()) {
                    val amount = c.amount?.toBigDecimalOrNull()?.takeIf { it.signum() > 0 } ?: continue
                    followers += SameNode(m, amount, body)
                }
                MessageContent.Generic -> if (body.gateway && body.refs.isNotEmpty()) {
                    val amount = body.amount?.takeIf { it.signum() > 0 } ?: continue
                    followers += SameNode(m, amount, body)
                }
                is MessageContent.Life -> if (SamePaymentBookings.isBooking(c)) bookings += SameBooking(m, c, body)
                else -> Unit
            }
        }
        if (followers.isEmpty() && bookings.isEmpty() && anchors.size < 2 && credits.size < 2) return emptyMap()

        val found = HashMap<Long, SamePaymentLink>()
        val settled = HashSet<Long>()
        val primaries = decisions.yes.values.toHashSet()

        // What the person said first.
        for (f in followers) {
            val key = CategoryKey.of(f.message)
            val id = f.id
            if (id in decisions.no || (key != null && key in decisions.sendersNo)) { settled += id; continue }
            val primary = decisions.yes[id]?.let { byId[it] }
            if (primary != null && primary.id != id && id !in primaries) {
                settled += id
                found[id] = SamePaymentLink(SamePaymentKind.CERTAIN, primary.id, labelOf(primary), "You said this is the same payment", "you")
            }
        }

        // Two bank messages about one transaction: the one that states the balance (else the earlier) is the payment.
        val bankFollowers = HashSet<Long>()
        pairBanks(anchors, decisions, byId, primaries, found, bankFollowers)
        pairBanks(credits, decisions, byId, primaries, found, bankFollowers)
        flattenChains(found, byId, bankFollowers)
        // A debit that is a certain repeat of another bank message is no longer the payment a gateway text confirms.
        val payments = anchors.filter { it.id !in bankFollowers }

        val live = followers.filter { it.id !in settled && it.id !in primaries }
        val bookable = bookings.filter { it.message.id !in settled && it.message.id !in primaries && it.message.id !in found }
        for (b in bookable.filter { b -> decisions.yes[b.message.id]?.let { it in byId } == true }) {
            val primary = byId[decisions.yes[b.message.id]!!]!!
            found[b.message.id] = SamePaymentLink(SamePaymentKind.CERTAIN, primary.id, labelOf(primary), "You said this is the same payment", "you")
        }
        if (live.isNotEmpty()) matchTexts(payments, live, decisions, found)
        SamePaymentBookings.match(payments, bookable.filter { it.message.id !in found && it.message.id !in decisions.no && CategoryKey.of(it.message).let { k -> k == null || k !in decisions.sendersNo } }, found)
        return found
    }

    private fun matchTexts(anchors: List<SameNode>, live: List<SameNode>, decisions: SamePaymentDecisions, found: MutableMap<Long, SamePaymentLink>) {
        // Bank debits by amount, oldest first.
        val byAmount = HashMap<String, MutableList<SameNode>>()
        for (a in anchors) byAmount.getOrPut(amountKey(a.amount)) { ArrayList() } += a
        val edges = ArrayList<Edge>()
        val counts = HashMap<Long, Int>()
        for (f in live) {
            val bucket = byAmount[amountKey(f.amount)] ?: continue
            val key = CategoryKey.of(f.message)
            val ruled = key != null && key in decisions.sendersYes
            val refOnly = f.message.content !is MessageContent.Transaction
            for (a in bucket) {
                val gap = kotlin.math.abs(a.date - f.date)
                val rank = when {
                    gap <= REF_WITHIN_MS && a.body.refs.any { it in f.body.refs } -> RANK_REF
                    refOnly -> continue
                    ruled && gap <= NAME_WITHIN_MS -> RANK_RULE
                    gap <= NAME_WITHIN_MS && sharesName(a, f) -> RANK_NAME
                    gap <= TIME_WITHIN_MS -> RANK_TIME
                    else -> continue
                }
                edges += Edge(a, f, rank, gap)
                if (rank != RANK_REF) counts.merge(f.id, 1, Int::plus)
            }
        }
        edges.sortWith(compareByDescending<Edge> { it.rank }.thenBy { it.gap }.thenBy { it.follower.id }.thenBy { it.anchor.id })
        val taken = HashSet<String>()
        for (e in edges) {
            if (e.follower.id in found) continue
            // One debit takes one text from each sender.
            if (!taken.add("${e.anchor.id}|${e.follower.source}")) continue
            val label = labelOf(e.anchor.message)
            found[e.follower.id] = when (e.rank) {
                RANK_REF -> SamePaymentLink(SamePaymentKind.CERTAIN, e.anchor.id, label, "Same amount and reference number as the $label", "ref")
                RANK_RULE ->
                    if ((counts[e.follower.id] ?: 0) == 1) SamePaymentLink(SamePaymentKind.CERTAIN, e.anchor.id, label, "Messages from this sender repeat your $label, as you said", "rule")
                    else SamePaymentLink(SamePaymentKind.SUSPECTED, e.anchor.id, label, "Same amount as the $label, ${apart(e.anchor.date, e.follower.date)}", "time")
                RANK_NAME -> SamePaymentLink(SamePaymentKind.SUSPECTED, e.anchor.id, label, "Same amount and merchant as the $label, ${apart(e.anchor.date, e.follower.date)}", "name")
                else -> SamePaymentLink(SamePaymentKind.SUSPECTED, e.anchor.id, label, "Same amount as the $label, ${apart(e.anchor.date, e.follower.date)}", "time")
            }
        }

        // Two texts and no bank debit between them: only ever a question.
        val rest = live.filter { it.id !in found && it.message.content is MessageContent.Transaction }
        if (rest.size >= 2) pairTexts(rest, found)
    }

    // ---- two bank messages about one transaction

    private fun last4(tx: MessageContent.Transaction) = tx.accountNumber.filter { it.isDigit() }.takeLast(4)

    /** True when the two texts are worded so differently that they cannot be one bank's template filled in twice. */
    private fun differentTemplates(x: SameFacts, y: SameFacts): Boolean {
        if (x.flat == y.flat) return false
        val a = x.template
        val b = y.template
        if (a.isEmpty() || b.isEmpty()) return false
        val shared = a.count { it in b }
        val total = a.size + b.size - shared
        return shared.toDouble() / total < SIMILAR_TEMPLATE
    }

    /** A message that repeats a payment which is itself a repeat points at the payment that stays (no chains). */
    private fun flattenChains(found: MutableMap<Long, SamePaymentLink>, byId: Map<Long, ClassifiedMessage>, ids: Set<Long>) {
        for (id in ids) {
            val link = found[id] ?: continue
            var p = link.primaryId
            var hops = 0
            while (hops < 4) {
                val next = found[p]
                if (next == null || next.kind != SamePaymentKind.CERTAIN || next.primaryId == p) break
                p = next.primaryId
                hops++
            }
            if (p == link.primaryId || p == id) continue
            val primary = byId[p] ?: continue
            found[id] = link.copy(primaryId = p, primaryLabel = labelOf(primary))
        }
    }

    /** 0 an SMS from the provider, 1 a picture message, 2 a chat notification, 3 an email alert: which copy of a text is the one that stays. */
    private fun sourceRank(id: Long): Int = when {
        com.zyke.message.domain.email.EmailAlerts.isEmailId(id) -> 3
        MmsMessages.isMmsId(id) -> 1
        id < 0 -> 2
        else -> 0
    }

    /**
     * One transaction told twice, word for word or not: bank messages of one direction with the same account, amount and
     * transaction reference number within [COPY_WITHIN_MS]. The text that states the balance (else the SMS, else the earlier)
     * is the payment; the others are certain repeats. Returns the ids that became followers.
     */
    private fun pairCopies(pool: List<SameNode>, found: MutableMap<Long, SamePaymentLink>, certain: MutableSet<Long>): Set<Long> {
        val groups = HashMap<String, MutableList<SameNode>>()
        for (n in pool) {
            val tx = n.tx ?: continue
            val account = last4(tx)
            if (account.isEmpty()) continue
            for (ref in n.body.txnRefs) groups.getOrPut("$account|${amountKey(n.amount)}|$ref") { ArrayList() } += n
        }
        val followers = HashSet<Long>()
        if (groups.isEmpty()) return followers
        fun settle(run: List<SameNode>) {
            val members = run.filter { it.id !in followers }.distinctBy { it.id }
            if (members.size < 2) return
            val anchor = members.minWithOrNull(
                compareBy<SameNode> { if (it.body.statesBalance) 0 else 1 }.thenBy { sourceRank(it.id) }.thenBy { it.date }.thenBy { it.id }
            ) ?: return
            val label = labelOf(anchor.message)
            for (n in members) {
                if (n.id == anchor.id) continue
                followers += n.id
                certain += n.id
                found[n.id] =
                    if (n.body.flat == anchor.body.flat) {
                        SamePaymentLink(SamePaymentKind.CERTAIN, anchor.id, label, "An identical copy of the $label: same account, amount and reference number", LAYER_COPY)
                    } else {
                        SamePaymentLink(SamePaymentKind.CERTAIN, anchor.id, label, "Same amount, account and reference number as the $label", "ref")
                    }
            }
        }
        for (key in groups.keys.sorted()) {
            val list = groups.getValue(key).sortedWith(compareBy<SameNode> { it.date }.thenBy { it.id })
            if (list.size < 2) continue
            var run = ArrayList<SameNode>()
            for (n in list) {
                if (run.isNotEmpty() && n.date - run.last().date > COPY_WITHIN_MS) {
                    settle(run)
                    run = ArrayList()
                }
                run += n
            }
            settle(run)
        }
        return followers
    }

    private class BankPair(val first: SameNode, val second: SameNode, val rank: Int, val gap: Long)

    /**
     * Pairs bank messages of one direction that are one transaction told twice. [found] gets the later role (the follower);
     * [certain] gets the ids of followers that are certain, so a gateway text is matched to the payment that stays.
     */
    private fun pairBanks(
        pool: List<SameNode>, decisions: SamePaymentDecisions, byId: Map<Long, ClassifiedMessage>, primaries: Set<Long>,
        found: MutableMap<Long, SamePaymentLink>, certain: MutableSet<Long>
    ) {
        if (pool.size < 2) return
        // What the person said about a bank message: "same as that one" settles it, "not the same" keeps it apart.
        val free = ArrayList<SameNode>(pool.size)
        // A shared reference number is positive evidence by itself, so a "never for this sender" answer does not hide a copy; only an
        // answer about this very message ("not the same payment") does.
        val copyPool = ArrayList<SameNode>(pool.size)
        for (n in pool) {
            val key = CategoryKey.of(n.message)
            val primary = decisions.yes[n.id]?.let { byId[it] }
            when {
                n.id in decisions.no -> Unit
                primary != null && primary.id != n.id && n.id !in primaries -> {
                    found[n.id] = SamePaymentLink(SamePaymentKind.CERTAIN, primary.id, labelOf(primary), "You said this is the same payment", "you")
                    certain += n.id
                }
                key != null && key in decisions.sendersNo -> copyPool += n
                else -> {
                    free += n
                    copyPool += n
                }
            }
        }
        if (copyPool.size >= 2) {
            val copies = pairCopies(copyPool, found, certain)
            if (copies.isNotEmpty()) free.removeAll { it.id in copies }
        }
        if (free.size < 2) return
        val byAmount = HashMap<String, MutableList<SameNode>>()
        for (n in free) byAmount.getOrPut(amountKey(n.amount)) { ArrayList() } += n
        val pairs = ArrayList<BankPair>()
        for (group in byAmount.values) {
            if (group.size < 2) continue
            for (i in group.indices) for (j in i + 1 until group.size) {
                val x = group[i]
                val y = group[j]
                val tx = x.tx ?: continue
                val ty = y.tx ?: continue
                if (!differentTemplates(x.body, y.body)) continue
                val gap = kotlin.math.abs(x.date - y.date)
                val shared = x.body.refs.any { it in y.body.refs }
                // Two different reference numbers are two transactions.
                if (!shared && x.body.refs.isNotEmpty() && y.body.refs.isNotEmpty()) continue
                val ax = last4(tx)
                val ay = last4(ty)
                if (ax.isNotEmpty() && ay.isNotEmpty() && ax != ay) continue
                val rank = when {
                    shared && gap <= REF_WITHIN_MS -> RANK_REF
                    ax.isNotEmpty() && ax == ay && tx.isCard == ty.isCard && gap <= BANK_PAIR_WITHIN_MS -> RANK_TIME
                    else -> continue
                }
                pairs += BankPair(x, y, rank, gap)
            }
        }
        if (pairs.isEmpty()) return
        pairs.sortWith(compareByDescending<BankPair> { it.rank }.thenBy { it.gap }.thenBy { it.first.id }.thenBy { it.second.id })
        val anchorsUsed = HashSet<Long>()
        val taken = HashSet<Long>()
        for (p in pairs) {
            val (anchor, follower) = when {
                p.first.body.statesBalance != p.second.body.statesBalance -> if (p.first.body.statesBalance) p.first to p.second else p.second to p.first
                p.first.date != p.second.date -> if (p.first.date < p.second.date) p.first to p.second else p.second to p.first
                else -> if (p.first.id < p.second.id) p.first to p.second else p.second to p.first
            }
            // A message is a follower once, and one that already is a follower never also stands for a payment.
            if (follower.id in taken || anchor.id in taken || follower.id in anchorsUsed) continue
            anchorsUsed += anchor.id
            taken += follower.id
            val label = labelOf(anchor.message)
            if (p.rank == RANK_REF) {
                found[follower.id] = SamePaymentLink(SamePaymentKind.CERTAIN, anchor.id, label, "Same amount and reference number as the $label", "ref")
                certain += follower.id
            } else {
                found[follower.id] = SamePaymentLink(SamePaymentKind.SUSPECTED, anchor.id, label, "Same amount and account as the $label, ${apart(anchor.date, follower.date)}, worded differently", "time")
            }
        }
    }

    private fun sharesName(a: SameNode, f: SameNode): Boolean {
        val an = a.name
        val fn = f.name
        return (an != null && (an == fn || f.body.squashed.contains(an))) || (fn != null && a.body.squashed.contains(fn))
    }

    private fun pairTexts(rest: List<SameNode>, found: MutableMap<Long, SamePaymentLink>) {
        val byAmount = HashMap<String, MutableList<SameNode>>()
        for (n in rest) byAmount.getOrPut(amountKey(n.amount)) { ArrayList() } += n
        class TextPair(val primary: SameNode, val secondary: SameNode, val rank: Int, val gap: Long)
        val pairs = ArrayList<TextPair>()
        for (group in byAmount.values) {
            if (group.size < 2) continue
            for (i in group.indices) for (j in i + 1 until group.size) {
                val x = group[i]
                val y = group[j]
                if (x.source == y.source) continue
                val gap = kotlin.math.abs(x.date - y.date)
                val rank = when {
                    gap <= REF_WITHIN_MS && x.body.refs.any { it in y.body.refs } -> RANK_REF
                    gap <= NAME_WITHIN_MS && sharesName(x, y) -> RANK_NAME
                    gap <= TIME_WITHIN_MS -> RANK_TIME
                    else -> continue
                }
                // The one that stays counted: money out before money in, then the earlier text.
                val xOut = (x.tx?.isReceived == false)
                val yOut = (y.tx?.isReceived == false)
                val (primary, secondary) = when {
                    xOut != yOut -> if (xOut) x to y else y to x
                    x.date <= y.date -> x to y
                    else -> y to x
                }
                pairs += TextPair(primary, secondary, rank, gap)
            }
        }
        pairs.sortWith(compareByDescending<TextPair> { it.rank }.thenBy { it.gap }.thenBy { it.secondary.id })
        val used = HashSet<Long>()
        for (p in pairs) {
            if (p.primary.id in used || p.secondary.id in used) continue
            used += p.primary.id
            used += p.secondary.id
            val label = labelOf(p.primary.message)
            val why = when (p.rank) {
                RANK_REF -> "Same amount and reference number as the $label"
                RANK_NAME -> "Same amount and merchant as the $label, ${apart(p.primary.date, p.secondary.date)}"
                else -> "Same amount as the $label, ${apart(p.primary.date, p.secondary.date)}"
            }
            found[p.secondary.id] = SamePaymentLink(SamePaymentKind.SUSPECTED, p.primary.id, label, why, if (p.rank == RANK_REF) "ref" else if (p.rank == RANK_NAME) "name" else "time")
        }
    }

    /**
     * Marks the messages found: a certain repeat leaves the totals (the bank debit is the payment), a suspected one only
     * carries the question. Every message nothing applies to stays the same instance.
     */
    fun apply(messages: List<ClassifiedMessage>, decisions: SamePaymentDecisions, zone: ZoneId): List<ClassifiedMessage> {
        val found = detect(messages, decisions, zone)
        if (found.isEmpty()) return messages
        return messages.map { m ->
            val link = found[m.id] ?: return@map m
            m.copy(samePayment = link)
        }
    }
}
