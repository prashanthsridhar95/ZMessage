package com.zyke.message.domain.ledger

import com.zyke.message.domain.util.BodyMemo

/** The patterns and small readers of [SamePayment]: reference numbers, merchant names, amounts, gateway and confirmation wording. */
internal object SamePaymentText {
    val SPACES = Regex("[\\s\\u00a0]+")
    val NON_ALNUM = Regex("[^a-z0-9]")
    val REF_KEY = Regex("(?i)\\b(?:upi|ref(?:erence)?|txn|trans(?:action)?|rrn|utr|order|payment|receipt|auth|id)\\b")
    val REF_VALUE = Regex("(?i)^[\\s.:#\\-]*(?:(?:no|id|number|num|ref|is|upi)\\b[\\s.:#\\-]*)*([A-Za-z0-9]{6,30})\\b")
    /** "Ref 612345678901", "UPI Ref No. 612345678901", "Ref No: ...", "RRN ...", "UTR ...", "UPI:612345678901", "Txn Id ...": 9 to 16 digits. */
    val TXN_REF = Regex(
        "(?i)\\b(?:upi|ref(?:erence)?|rrn|utr|txn|transaction)\\b(?:\\s*ref(?:erence)?\\b\\.?)?(?:\\s*(?:no|number|num|id)\\b)?[\\s.:#\\-]*(?:is\\s+)?(\\d{9,16})(?!\\d)"
    )
    val PAY_ID = Regex("(?i)\\bpay_[A-Za-z0-9]{8,30}\\b")
    val GATEWAY = Regex(
        "(?i)\\b(?:razorpay|payu|billdesk|bill desk|cashfree|ccavenue|instamojo|juspay|paytm|phonepe|gpay|google pay|amazon pay|cred)\\b"
    )
    val CONFIRMS = Regex(
        "(?i)\\b(?:received|got|recd)\\s+(?:your\\s+)?payment\\b|\\byour\\s+payment\\b.{0,80}?\\b(?:received|successful|successfully|confirmed|processed|done)\\b|" +
            "\\bpayment\\s+(?:of\\s+.{0,24}?)?(?:received|successful|confirmed)\\b|\\bthank you for (?:your |the )?payment\\b"
    )
    /** "received Rs 500 from Rahul": money coming to the person, never a confirmation of their own payment. */
    val INCOMING = Regex("(?i)\\b(?:received|credited|got)\\b.{0,40}?\\bfrom\\b")
    val AMOUNT = Regex("(?i)(?:rs\\.?|inr|₹)\\s*([0-9][0-9,]*(?:\\.[0-9]{1,2})?)")
    /** The gateways whose own texts sometimes name a card or an account; their wording is a confirmation, not a bank's debit alert. */
    val STRICT_GATEWAY = Regex("(?i)\\b(?:razorpay|payu|billdesk|bill desk|cashfree|ccavenue|instamojo|juspay)\\b")
    val BANK_ALERT = Regex("(?i)\\b(?:debited|spent|withdrawn|purchase|a/c|acct|avl (?:bal|limit))\\b")
    val WORD = Regex("[a-z]{2,}")
    val BALANCE = Regex("(?i)\\b(?:avl|available)\\.?\\s*bal(?:ance)?\\b|\\bbalance\\s*(?:is|:|-)?\\s*(?:inr|rs\\.?|₹)")
    val AMOUNTS = Regex("(?i)(?:rs\\.?|inr|\u20b9)\\s*([0-9][0-9,]*(?:\\.[0-9]{1,2})?)")
    /** Words that say what a business does, not which one it is: never enough to call two names the same merchant. */
    val COMMON_WORDS = setOf(
        "ticketing", "tickets", "ticket", "booking", "bookings", "online", "travel", "travels", "services", "service", "limited", "private",
        "india", "payments", "payment", "store", "stores", "shop", "mart", "bank", "pvtltd", "retail", "digital", "technologies", "solutions"
    )
    val GENERIC_NAMES = setOf("payment", "moneyreceived", "upi", "bank", "merchant", "paid", "transfer", "customer", "online", "pos")
    const val MIN_NAME = 5

    fun txnRefsOf(flat: String): Set<String> {
        val found = LinkedHashSet<String>()
        for (m in TXN_REF.findAll(flat)) {
            found += m.groupValues[1]
            if (found.size >= 4) break
        }
        return found
    }


    fun transactionRefs(body: String): Set<String> = txnRefsOf(SPACES.replace(BodyMemo.bounded(body), " "))

    fun refsOf(flat: String): Set<String> {
        val found = LinkedHashSet<String>()
        for (id in PAY_ID.findAll(flat)) found += id.value.uppercase()
        for (key in REF_KEY.findAll(flat)) {
            val from = key.range.last + 1
            val tail = flat.substring(from, minOf(flat.length, from + 48))
            val value = REF_VALUE.find(tail)?.groupValues?.get(1) ?: continue
            // A reference carries digits; "successful" and "received" do not.
            if (value.count { it.isDigit() } >= 5) found += value.uppercase()
            if (found.size >= 6) break
        }
        return found
    }

    fun nameKey(payee: String): String? {
        val key = NON_ALNUM.replace(payee.substringBefore('@').lowercase(), "")
        return key.takeIf { it.length >= MIN_NAME && it !in GENERIC_NAMES }
    }
}
