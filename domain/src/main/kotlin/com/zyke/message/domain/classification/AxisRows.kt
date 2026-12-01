package com.zyke.message.domain.classification

import com.zyke.message.domain.classification.ParserText.clean
import com.zyke.message.domain.classification.ParserText.tidy
import com.zyke.message.domain.classification.ParserText.titleCase
import com.zyke.message.domain.model.BankName
import com.zyke.message.domain.model.BankTransaction
import com.zyke.message.domain.model.BankTransactionType

/**
 * Axis account alerts: "Debit INR 1,234 Axis Bank A/c XX1234 10-10-26 10:00:00 NARRATION WhatsApp BAL to ...".
 * The narration says what it was: a card bill paid from the account, a transfer to one's own account (SELFFT), a
 * transfer to someone else (TPFT), a UPI / NEFT / IMPS / RTGS payment. Only the debit forms with a known narration are
 * read early; every other row is a last resort after the general rules.
 */
internal object AxisRows {
    private const val CURRENCY = ParserText.CURRENCY
    private const val NUMBER = ParserText.NUMBER

    fun parse(body: String, onlyKnownNarrations: Boolean): BankTransaction? {
        val row = AXIS_ROW.find(body) ?: return null
        val received = row.groupValues[1].equals("credit", ignoreCase = true)
        val narration = row.groupValues[4].trim()
        val known = KNOWN_NARRATION.containsMatchIn(narration)
        if (onlyKnownNarrations && (received || !known)) return null
        val type = if (received) BankTransactionType.RECEIVED else BankTransactionType.SENT
        val amount = clean(row.groupValues[2])
        val account = row.groupValues[3].takeLast(4)

        CARD_PAYMENT_NARRATION.find(narration)?.let {
            val card = it.groupValues[1]
            val label = if (card.isEmpty()) "Credit card payment" else "Credit card payment XX$card"
            return BankTransaction(BankName.AXIS, account, label, amount, type, isInternal = !received)
        }
        if (SELF_TRANSFER_NARRATION.containsMatchIn(narration)) {
            return BankTransaction(BankName.AXIS, account, "Self transfer", amount, type)
        }
        val named = SCHEME_NAMES[narration.substringBefore('/').trim().uppercase()] ?: narrationName(narration)
        val payee = named ?: when {
            THIRD_PARTY_NARRATION.containsMatchIn(narration) -> "Fund transfer"
            else -> ""
        }
        return BankTransaction(BankName.AXIS, account, payee, amount, type)
    }

    /** The first part of a "UPI/P2A/123456789012/JOHN DOE/Bank" style narration that reads as a name. */
    private fun narrationName(narration: String): String? {
        if ('/' !in narration) return tidy(narration)
        val parts = narration.split('/')
        // "EASY/PRADHAN MANTRI /12345", "SI/NETFLIX/...", "NACH/ECS/...": a mandate or scheme tag, then who it was for.
        if (parts.first().trim().uppercase() in SCHEME_TAGS) {
            parts.asSequence().drop(1).map { it.trim() }
                .filter { part -> part.any { it.isLetter() } && part.uppercase() !in NARRATION_MARKERS && part.uppercase() !in SCHEME_TAGS && !looksLikeReference(part) }
                .firstNotNullOfOrNull { tidy(it) }?.let { return titleCase(it) }
        }
        return parts.asSequence()
            .map { it.trim() }
            .filter { part ->
                part.any { it.isLetter() } && part.uppercase() !in NARRATION_MARKERS && !looksLikeReference(part)
            }
            .firstNotNullOfOrNull { tidy(it) }
    }

    private fun looksLikeReference(part: String) = part.none { it == ' ' } && part.any { it.isDigit() } && part.length >= 8

    private val AXIS_ROW = Regex(
        "(?i)^\\s*(Debit|Credit)\\s+$CURRENCY\\s*$NUMBER\\b.{0,60}?\\bA/c\\s*[xX*]*(\\d+)\\s+\\d{1,2}[-/]\\d{1,2}[-/]\\d{2,4}\\s+\\d{1,2}:\\d{2}(?::\\d{2})?\\s+(.+?)(?=\\s+(?:WhatsApp|Not You|Avl|Bal)\\b|$)"
    )
    private val KNOWN_NARRATION = Regex(
        "(?i)^(?:credit ?card|cc)\\s*(?:bill\\s*)?pay|^MOB/|^(?:UPI|NEFT|IMPS|RTGS)/|^(?:EASY|SI|ECS|NACH|ACH)/|^(?:PMJJBY|PMSBY|APY)\\b"
    )
    /** The first token of a narration that names a mandate or a scheme debit, not the payee. */
    private val SCHEME_TAGS = setOf("EASY", "SI", "ECS", "NACH", "ACH", "AUTOPAY", "SIP", "PMT")
    /** Government scheme debits that are only ever written as their acronym. */
    private val SCHEME_NAMES = mapOf(
        "APY" to "Atal Pension Yojana (APY)", "PMJJBY" to "PMJJBY insurance premium", "PMSBY" to "PMSBY insurance premium"
    )
    private val CARD_PAYMENT_NARRATION = Regex("(?i)^(?:credit ?card|cc)\\s*(?:bill\\s*)?pay(?:ment)?\\b(?:.{0,20}?[xX*]+\\s*(\\d{4}))?")
    private val SELF_TRANSFER_NARRATION = Regex("(?i)^MOB/SELF ?FT\\b")
    private val THIRD_PARTY_NARRATION = Regex("(?i)^MOB/TPFT\\b")
    private val NARRATION_MARKERS = setOf("MOB", "TPFT", "SELFFT", "UPI", "P2A", "P2M", "P2P", "NEFT", "IMPS", "RTGS", "INB", "MMT", "IFT")
}
