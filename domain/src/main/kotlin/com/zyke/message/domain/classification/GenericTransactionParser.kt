package com.zyke.message.domain.classification

import com.zyke.message.domain.classification.ParserText.bank
import com.zyke.message.domain.classification.ParserText.clean
import com.zyke.message.domain.classification.ParserText.paymentLink
import com.zyke.message.domain.classification.ParserText.tidy
import com.zyke.message.domain.insights.RefundTracker
import com.zyke.message.domain.model.BankTransaction
import com.zyke.message.domain.model.BankTransactionType
import java.time.LocalDate

/**
 * Best-effort reader for bank SMS that the dedicated parsers don't know.
 * It looks for a debit / credit word, the amount next to it, and whatever payee,
 * account and bank hints it can find. Returns null when it isn't confident it is
 * looking at a real money movement (balance alerts, offers, ...).
 */
class GenericTransactionParser {
    private val SPACES_NBSP = Regex("[\\s\\u00a0]+")
    private val SPACES = Regex("\\s+")

    fun parse(message: String): BankTransaction? {
        // Formats that are known by name come first, so a word like "coupon" in them cannot make them look like offers.
        KnownFormats.parse(message.replace(SPACES_NBSP, " ").trim())?.let { return it }
        if (PromoDetector.hasPromoHints(message)) return null
        // "Refund of Rs 500 initiated" is a promise, not money received yet.
        val flat = message.replace(SPACES, " ")
        if (RefundTracker.announcesPendingRefund(flat) || RefundTracker.isConditionalRefund(flat)) return null

        val body = message.replace(SPACES, " ").trim()
        return TemplateFormats.parse(body) ?: parseScheduled(body) ?: parseBill(body) ?: parseProcessed(body) ?: parsePaymentMade(body) ?: parseMovement(body) ?: AxisRows.parse(body, onlyKnownNarrations = false)
    }

    private fun parseMovement(body: String): BankTransaction? {
        val direction = firstKeyword(body) ?: return null
        val amount = amountNear(body, direction) ?: return null
        val received = direction.second in CREDIT_WORDS

        return BankTransaction(
            bankName = bank(body),
            accountNumber = account(body).orEmpty(),
            payee = payee(body, received) ?: ATM_PAYEE.takeIf { ATM.containsMatchIn(body) }.orEmpty(),
            amount = amount,
            type = if (received) BankTransactionType.RECEIVED else BankTransactionType.SENT
        )
    }

    /** "INR 650 will be debited on 28/10/2026 ... for Google Play" or "Mandate Set Rs.499 For Google Play". */
    private fun parseScheduled(body: String): BankTransaction? {
        val type = when {
            MANDATE_CANCELLED.containsMatchIn(body) -> BankTransactionType.MANDATE_CANCELLED
            MANDATE_REQUEST.containsMatchIn(body) -> BankTransactionType.MANDATE_REQUEST
            UPCOMING.containsMatchIn(body) -> BankTransactionType.UPCOMING_DEBIT
            MANDATE.containsMatchIn(body) || MANDATE_CONFIRMED.containsMatchIn(body) -> BankTransactionType.MANDATE_SET
            else -> return null
        }
        val amount = AMOUNT.find(body)?.groupValues?.get(1)?.let(ParserText::clean) ?: return null

        return BankTransaction(
            bankName = bank(body),
            accountNumber = account(body).orEmpty(),
            payee = scheduledPayee(body),
            amount = amount,
            type = type,
            dueDate = if (type == BankTransactionType.UPCOMING_DEBIT) {
                ON_DATE.find(body)?.groupValues?.get(1)?.let(ParserText::parseDate)
            } else {
                null
            }
        )
    }

    private fun scheduledPayee(body: String): String =
        (MANDATE_TO.find(body) ?: MANDATE_REQUEST.find(body) ?: MANDATE_CONFIRMED.find(body) ?: FOR_PAYEE.find(body))
            ?.groupValues?.last()?.let(ParserText::tidy).orEmpty()

    /** "we have processed Rs. 299 for your Airtel Mobile 98xxxxxx". */
    private fun parseProcessed(body: String): BankTransaction? {
        val match = PROCESSED.find(body) ?: return null
        return BankTransaction(
            bankName = bank(body),
            accountNumber = "",
            payee = tidy(match.groupValues[2]).orEmpty(),
            amount = clean(match.groupValues[1]),
            type = BankTransactionType.SENT
        )
    }

    /** "Payment of Rs.500 towards ... On Some Trust successfully made ... - Razorpay". */
    private fun parsePaymentMade(body: String): BankTransaction? {
        val amount = PAYMENT_MADE.find(body)?.groupValues?.get(1) ?: return null
        return BankTransaction(
            bankName = bank(body),
            accountNumber = account(body).orEmpty(),
            payee = PAYMENT_MADE_PAYEE.find(body)?.groupValues?.get(1)?.let(ParserText::tidy).orEmpty(),
            amount = clean(amount),
            type = BankTransactionType.SENT
        )
    }

    private fun parseBill(body: String): BankTransaction? {
        if (!BILL_HINT.containsMatchIn(body)) return null
        val total = BILL_TOTAL.find(body)?.groupValues?.get(1) ?: return null

        return BankTransaction(
            bankName = bank(body),
            accountNumber = account(body).orEmpty(),
            payee = "",
            amount = total,
            type = BankTransactionType.CARD_BILL,
            dueDate = BILL_DUE.find(body)?.groupValues?.get(1)?.let(ParserText::parseDate),
            minimumDue = BILL_MIN.find(body)?.groupValues?.get(1),
            paymentLink = paymentLink(body)
        )
    }


    /** The earliest debit / credit word and its position. */
    private fun firstKeyword(body: String): Pair<Int, String>? =
        KEYWORDS.findAll(body).firstOrNull()?.let { it.range.first to it.value.lowercase() }

    /**
     * Prefers the amount right after the keyword ("debited by Rs 500") or right before it
     * ("Rs 500 debited"); balances and limits are never picked.
     */
    private fun amountNear(body: String, keyword: Pair<Int, String>): String? {
        val after = AMOUNT_AFTER.find(body.substring(keyword.first))
        if (after != null && !BALANCE_WORDS.containsMatchIn(after.value)) return clean(after.groupValues[1])

        val before = AMOUNT_BEFORE.find(body)
        if (before != null) return clean(before.groupValues[1])

        // Last resort: the first amount that is not a balance / limit.
        return AMOUNT.findAll(body)
            .firstOrNull { match ->
                val lead = body.substring((match.range.first - BALANCE_LOOKBEHIND).coerceAtLeast(0), match.range.first)
                !NOT_THE_AMOUNT.containsMatchIn(lead)
            }?.groupValues?.get(1)?.let(ParserText::clean)
    }

    private fun account(body: String): String? =
        MASKED_ACCOUNT.find(body)?.groupValues?.get(1)
            ?: ENDING_ACCOUNT.find(body)?.groupValues?.get(1)
            ?: LABELLED_ACCOUNT.find(body)?.groupValues?.get(1)

    private fun payee(body: String, received: Boolean): String? {
        UPI_ID.find(body)?.value?.let { return it }

        // ICICI style: "...; SWIGGY credited."
        if (!received) SEMICOLON_CREDITED.find(body)?.groupValues?.get(1)?.let(ParserText::tidy)?.let { return it }

        val patterns = if (received) FROM_PATTERNS else TO_PATTERNS
        for (pattern in patterns) {
            val name = pattern.find(body)?.groupValues?.get(1)?.let(ParserText::tidy)
            if (name != null) return name
        }
        return null
    }


    companion object {
        private const val CURRENCY = ParserText.CURRENCY
        private const val NUMBER = ParserText.NUMBER
        private const val ATM_PAYEE = ParserText.ATM_PAYEE
        /** How far back to look for words like "balance" or "limit" before an amount. */
        private const val BALANCE_LOOKBEHIND = 25
        /** Axis writes "INR Dr. 1,234.00". */
        private const val DR = "(?:Dr\\.?\\s*)?"

        private val MONEY_HINT = Regex("(?i)\\bINR|\\bRs(?![a-z])|₹")

        /** Cheap check used to decide whether a message is worth sending to the bank parsers. */
        fun mentionsMoney(body: String) = MONEY_HINT.containsMatchIn(body)

        private val moneyMemo = com.zyke.message.domain.util.BodyMemo { body -> mentionsMoney(body) }

        /** [mentionsMoney] for a message, remembered so a screen rebuilt for another reason does not read every body again. */
        fun mentionsMoney(message: com.zyke.message.domain.model.SmsMessage): Boolean = moneyMemo.of(message)

        private val CREDIT_WORDS = setOf("credited", "received", "deposited", "refund", "refunded")

        private val KEYWORDS = Regex(
            "(?i)\\b(?:debited|spent|paid|sent|withdrawn|withdrawal|purchase|transferred|credited|received|deposited|refunded|refund)\\b"
        )

        private val AMOUNT = Regex("(?i)$CURRENCY\\s*$NUMBER")
        private val AMOUNT_AFTER = Regex("(?i)^[A-Za-z]+(?:\\s+(?:by|for|of|with|an amount of|amount|amt|:))?[^\\d₹]{0,25}?$CURRENCY\\s*$NUMBER")
        private val AMOUNT_BEFORE = Regex(
            "(?i)$CURRENCY\\s*$NUMBER\\s*(?:has been |was |is |got )?(?:successfully )?" +
                "(?:debited|credited|spent|paid|sent|withdrawn|received|deposited|transferred|refunded)"
        )
        private val BALANCE_WORDS = Regex("(?i)\\b(?:bal|balance|avl|avail|available|limit)\\b")
        private val NOT_THE_AMOUNT = Regex("(?i)(?:bal(?:ance)?|avl|avail(?:able)?|limit|min(?:imum)?|due|outstanding)\\W*(?:\\w+\\W+){0,2}$")

        private val MASKED_ACCOUNT = Regex("(?i)[xX*•]{2,}\\s*(\\d{3,6})\\b")
        private val ENDING_ACCOUNT = Regex("(?i)(?:ending(?: with| in)?|last (?:4 )?digits(?: of)?)\\s*[:\\-]?\\s*(\\d{3,6})\\b")
        private val LABELLED_ACCOUNT = Regex("(?i)(?:a/c|acct?|account|card)(?:\\s*(?:no\\.?|number))?\\s*[:\\-]?\\s*[xX*]*(\\d{4,6})\\b")

        private val UPI_ID = Regex("[a-zA-Z0-9._\\-]{2,}@[a-zA-Z]{2,}")
        private val SEMICOLON_CREDITED = Regex(";\\s*([A-Za-z0-9&.' @_-]{2,40}?)\\s+credited", RegexOption.IGNORE_CASE)

        private const val NAME = "([A-Za-z0-9][A-Za-z0-9&.'/@_ -]{1,40}?)"
        private const val NAME_END = "(?=\\s+(?:on|via|using|ref|refno|upi|txn|vpa|avl|available|bal|balance|if|call|dated|at|from|for|thru|through|\\()|[.,;]\\s|\\.?$)"

        private val TO_PATTERNS = listOf(
            Regex("(?i)\\b(?:trf to|transfer to|paid to|sent to|towards|to vpa|to)\\s+$NAME$NAME_END"),
            Regex("(?i)\\binfo[:\\-]\\s*$NAME$NAME_END"),
            Regex("(?i)\\bat(?:\\s+|\\s*:\\s*)$NAME$NAME_END")
        )
        private val FROM_PATTERNS = listOf(
            Regex("(?i)\\b(?:received from|from vpa|from)\\s+$NAME$NAME_END"),
            Regex("(?i)\\b(?:credited by|deposited by|by)\\s+$NAME$NAME_END"),
            Regex("(?i)\\binfo[:\\-]\\s*$NAME$NAME_END")
        )

        private val MANDATE_CANCELLED = Regex("(?i)\\bmandate\\b[^.]{0,80}?\\b(?:cancel(?:l)?ed|revoked)\\b")
        private val MANDATE_TO = Regex("(?i)\\bmandate to\\s+(.+?)\\s+has been\\b")
        private val MANDATE_REQUEST = Regex(
            "(?i)\\bUPI request of\\s+$CURRENCY\\s*$NUMBER\\s+from\\s+(.+?)(?=\\s+(?:your|on|open|use|via)\\b|[.,;]|$)"
        )
        /** HDFC: "UPI-Mandate: For Rs. 199.00 To NETFLIX A/c x1234 Ref ...". */
        private val MANDATE_CONFIRMED = Regex("(?i)\\bUPI[- ]Mandate:?\\s*For\\s+$CURRENCY\\s*$NUMBER\\s+To\\s+(.+?)\\s+A/c\\b")
        private val PROCESSED = Regex("(?i)\\bprocessed\\s+$CURRENCY\\s*$NUMBER\\s+for your\\s+(.+?)(?=\\s+\\d{6,}|[.,]|$)")
        private val PAYMENT_MADE = Regex("(?i)\\bpayment of\\s+$CURRENCY\\s*$NUMBER\\b.*?\\bsuccessfully made\\b")
        private val PAYMENT_MADE_PAYEE = Regex("\\bOn\\s+([A-Za-z][A-Za-z0-9&.' ]{1,40}?)\\s+successfully made\\b")
        private val UPCOMING = Regex("(?i)\\bwill be (?:auto[- ]?)?(?:debited|deducted)")
        private val MANDATE = Regex("(?i)\\bmandate\\s+(?:set|created|registered|activated|successful|approved)")
        private val ON_DATE = Regex("(?i)\\bon\\s+(\\d{1,2}[-/]\\d{1,2}[-/]\\d{2,4})")
        private val FOR_PAYEE = Regex(
            "(?i)\\bfor\\s+([A-Za-z0-9][A-Za-z0-9&.' ]{1,40}?)(?=\\s+-\\s|\\s+ID:|\\.\\.|\\s+Act:|\\s+from\\b|\\.?$)"
        )


        private val BILL_HINT = Regex("(?i)(?:statement|total (?:amt|amount) due|amount due|payment due|bill (?:is )?(?:generated|due))")
        private val BILL_TOTAL = Regex(
            "(?i)(?:total (?:(?:amt|amount|payment)(?: due)?|due)|(?:amt|amount) due|outstanding)\\W{0,12}(?:of )?$CURRENCY?\\s*$DR$NUMBER"
        )
        private val BILL_MIN = Regex(
            "(?i)min(?:imum)?(?: (?:amt|amount|payment))?(?: due)?\\W{0,12}(?:of )?$CURRENCY?\\s*$DR$NUMBER"
        )
        /** A debit announced for "today": the classifier replaces this with the day the message arrived. */
        internal val TODAY_MARKER: LocalDate = LocalDate.of(1, 1, 1)

        private val ATM = Regex("\\bATM\\b")
        private val BILL_DUE = Regex("(?i)due (?:date|by|on)?\\W{0,3}(\\d{1,2}[-/ ](?:\\d{1,2}|[A-Za-z]{3})[-/ ]\\d{2,4})")
    }
}
