package com.zyke.message.domain.classification

import com.zyke.message.domain.model.BankName
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Helpers and patterns shared by the generic SMS readers: amounts, dates, names, banks and links. */
internal object ParserText {
    internal const val CURRENCY = "(?:INR\\.?|Rs\\.?|₹)"
    internal const val NUMBER = "(\\d[\\d,]*(?:\\.\\d+)?)"
    internal const val LOOSE_DATE = "(\\d{4}-\\d{2}-\\d{2}|\\d{1,2}[-/ ](?:\\d{1,2}|[A-Za-z]{3})[-/ ]\\d{2,4})"
    internal const val ATM_PAYEE = "ATM cash"

    internal val LINK = Regex("https?://\\S+")
    internal val ISO_DATE = Regex("\\d{4}-\\d{2}-\\d{2}")
    private val PAY_AT = Regex("(?i)\\bpay at\\s+(\\S+)")

    private val UPI_MARKERS = setOf("UPI", "P2M", "P2P", "P2A", "IMPS", "NEFT", "RTGS")
    private val REJECTED_PREFIXES = listOf("a/c", "ac ", "acct", "account", "your", "the ", "you", "card", "bank", "sbi", "hdfc")

    private val DATE_FORMATS = listOf(
        "d-M-yyyy", "d-M-yy", "d/M/yyyy", "d/M/yy",
        "d-MMM-yyyy", "d-MMM-yy", "d MMM yyyy", "d MMM yy"
    ).map { DateTimeFormatter.ofPattern(it, Locale.ENGLISH) }

    private val BANK_HINTS: List<Pair<Regex, BankName>> = listOf(
        Regex("(?i)\\bHDFC\\b") to BankName.HDFC,
        Regex("(?i)\\bICICI\\b") to BankName.ICICI,
        Regex("(?i)\\bSBI\\b|State Bank") to BankName.SBI,
        Regex("(?i)\\bAxis\\b") to BankName.AXIS,
        Regex("(?i)\\bKotak\\b") to BankName.KOTAK,
        Regex("(?i)IDFC") to BankName.IDFC_FIRST,
        Regex("(?i)\\bYes Bank\\b") to BankName.YES_BANK,
        Regex("(?i)\\bPNB\\b|Punjab National") to BankName.PNB,
        Regex("(?i)\\bCanara\\b") to BankName.CANARA,
        Regex("(?i)Bank of Baroda|\\bBOB\\b") to BankName.BANK_OF_BARODA,
        Regex("(?i)IndusInd") to BankName.INDUSIND,
        Regex("(?i)Federal Bank") to BankName.FEDERAL_BANK,
        Regex("(?i)\\bKVB\\b|Karur Vysya") to BankName.KVB,
        Regex("(?i)\\bPaytm\\b") to BankName.PAYTM,
        Regex("(?i)\\bAmex\\b|American Express") to BankName.AMERICAN_EXPRESS
    )

    /** A date written as 2026-11-05 (with or without a time), 05-11-2026, 5 Nov 26 and so on. */
    fun parseLoose(raw: String): LocalDate? {
        val text = raw.trim()
        ISO_DATE.find(text)?.let { return runCatching { LocalDate.parse(it.value) }.getOrNull() }
        return parseDate(text.trimEnd('.', ','))
    }

    fun titleCase(raw: String): String =
        if (raw.any { it.isLowerCase() }) raw
        else raw.lowercase().split(' ').joinToString(" ") { word -> word.replaceFirstChar { it.uppercase() } }

    /** The "Pay at" address when the message gives one (often without a scheme), else the first link. */
    fun paymentLink(body: String): String? {
        val payAt = PAY_AT.find(body)?.groupValues?.get(1)?.trimEnd('.', ',')
        if (payAt != null) return if (payAt.startsWith("http", ignoreCase = true)) payAt else "https://$payAt"
        return LINK.find(body)?.value
    }

    fun clean(raw: String) = raw.replace(",", "").trimEnd('.')

    /** Trims noise from a captured payee and rejects things that are obviously not a name. */
    fun tidy(raw: String): String? {
        var name = raw.trim().trim('.', ',', ';', ':', '-', ' ')
        // "UPI/P2M/123456789/ZOMATO" -> "ZOMATO"
        if ('/' in name) {
            name = name.split('/').lastOrNull { part -> part.any { it.isLetter() } && part.uppercase() !in UPI_MARKERS }.orEmpty()
        }
        val lower = name.lowercase()
        val rejected = name.length < 2 ||
            name.uppercase() in UPI_MARKERS ||
            name.none { it.isLetter() } ||
            REJECTED_PREFIXES.any { lower.startsWith(it) }
        return name.takeUnless { rejected }
    }

    fun bank(body: String): BankName =
        BANK_HINTS.firstOrNull { (hint, _) -> hint.containsMatchIn(body) }?.second ?: BankName.OTHERS

    fun parseDate(raw: String): LocalDate? {
        val text = raw.trim()
        return DATE_FORMATS.firstNotNullOfOrNull { fmt -> runCatching { LocalDate.parse(text, fmt) }.getOrNull() }
    }
}
