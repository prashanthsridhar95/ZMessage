package com.zyke.message.domain.classification

import com.zyke.message.domain.classification.ParserText.bank
import com.zyke.message.domain.classification.ParserText.clean
import com.zyke.message.domain.classification.ParserText.parseDate
import com.zyke.message.domain.model.BankName
import com.zyke.message.domain.model.BankTransaction
import com.zyke.message.domain.model.BankTransactionType

/** Fixed-format messages (autopay, SIPs, netbanking, ATM, ...) that carry no debit / credit keyword. */
internal object TemplateFormats {
    private const val CURRENCY = ParserText.CURRENCY
    private const val NUMBER = ParserText.NUMBER

    @Suppress("CyclomaticComplexMethod", "ReturnCount")
    fun parse(body: String): BankTransaction? {
        NACH_DEBIT.find(body)?.let {
            return BankTransaction(
                bank(body), it.groupValues[3], it.groupValues[1].let(ParserText::tidy).orEmpty(), clean(it.groupValues[2]), BankTransactionType.SENT
            )
        }
        ACH_DEBIT.find(body)?.let {
            return BankTransaction(
                bank(body), it.groupValues[2], it.groupValues[3].let(ParserText::tidy).orEmpty(), clean(it.groupValues[1]), BankTransactionType.SENT
            )
        }
        AxisRows.parse(body, onlyKnownNarrations = true)?.let { return it }
        ACCOUNT_DEBITED_TOWARDS.find(body)?.let {
            return BankTransaction(
                bank(body), "", it.groupValues[1].let(ParserText::tidy).orEmpty(), clean(it.groupValues[2]), BankTransactionType.SENT
            )
        }
        EMI_DUE.find(body)?.let {
            return BankTransaction(
                bank(body), "", it.groupValues[2].let(ParserText::tidy).orEmpty(), clean(it.groupValues[1]), BankTransactionType.UPCOMING_DEBIT,
                dueDate = parseDate(it.groupValues[3])
            )
        }
        MANDATE_AS_PRESENTED.find(body)?.let {
            return BankTransaction(
                bank(body), "", it.groupValues[1].let(ParserText::tidy).orEmpty(), clean(it.groupValues[2]), BankTransactionType.MANDATE_SET
            )
        }
        SIP_PROCESSED.find(body)?.let {
            return BankTransaction(BankName.MUTUAL_FUND, "", it.groupValues[1], clean(it.groupValues[2]), BankTransactionType.SENT)
        }
        SIP_DUE.find(body)?.let {
            return BankTransaction(
                BankName.MUTUAL_FUND, "", "SIP instalment", clean(it.groupValues[1]), BankTransactionType.UPCOMING_DEBIT,
                dueDate = it.groupValues[2].let(ParserText::parseDate)
            )
        }
        AUTOPAY_SUCCESS.find(body)?.let {
            val payee = it.groupValues[1].substringBefore(" - ").substringBefore("..").trim()
            return BankTransaction(
                bank(body), it.groupValues[3], payee, clean(it.groupValues[2]), BankTransactionType.SENT
            )
        }
        AUTOPAY_ACTIVATED.find(body)?.let {
            return BankTransaction(
                bank(body), it.groupValues[3], it.groupValues[2].trim(), clean(it.groupValues[1]), BankTransactionType.MANDATE_SET
            )
        }
        EMANDATE_DEDUCTION.find(body)?.let {
            return BankTransaction(
                bank(body), "", it.groupValues[3].let(ParserText::tidy).orEmpty(), clean(it.groupValues[1]), BankTransactionType.UPCOMING_DEBIT,
                dueDate = parseDate(it.groupValues[2])
            )
        }
        DEDUCTED_FROM_ACCOUNT.find(body)?.let {
            return BankTransaction(
                bank(body), it.groupValues[2], it.groupValues[3].let(ParserText::tidy).orEmpty(), clean(it.groupValues[1]), BankTransactionType.SENT
            )
        }
        NETBANKING_PAYMENT.find(body)?.let {
            return BankTransaction(
                bank(body), it.groupValues[2], it.groupValues[3].let(ParserText::tidy).orEmpty(), clean(it.groupValues[1]), BankTransactionType.SENT
            )
        }
        UPI_LITE_TOP_UP.find(body)?.let {
            return BankTransaction(bank(body), "", "UPI Lite", clean(it.groupValues[1]), BankTransactionType.SENT)
        }
        WITHDRAWN.find(body)?.let {
            val bank = if (body.contains("IndianBank", ignoreCase = true) || body.contains("Indian Bank", ignoreCase = true)) {
                BankName.INDIAN_BANK
            } else {
                bank(body)
            }
            return BankTransaction(bank, it.groupValues[2], ParserText.ATM_PAYEE, clean(it.groupValues[1]), BankTransactionType.SENT)
        }
        POS_RECEIPT.find(body)?.let {
            return BankTransaction(
                BankName.OTHERS, "", it.groupValues[1].let(ParserText::tidy).orEmpty(), clean(it.groupValues[2]), BankTransactionType.SENT
            )
        }
        UTILITY_BILL.find(body)?.let {
            return BankTransaction(
                BankName.OTHERS, "", it.groupValues[3].let(ParserText::tidy) ?: "Electricity", clean(it.groupValues[1]),
                BankTransactionType.UPCOMING_DEBIT, dueDate = it.groupValues[2].let(ParserText::parseDate)
            )
        }
        AIRTEL_RECHARGE.find(body)?.let {
            return BankTransaction(BankName.OTHERS, "", "Airtel recharge", clean(it.groupValues[1]), BankTransactionType.SENT)
        }
        BOOKING_CONFIRMED.find(body)?.let {
            return BankTransaction(BankName.OTHERS, "", "Flight booking", clean(it.groupValues[1]), BankTransactionType.SENT)
        }
        BROADBAND_BILL.find(body)?.let {
            val payee = if (body.contains("skylink", ignoreCase = true)) "Skylink" else "Bill"
            return BankTransaction(
                BankName.OTHERS, "", payee, clean(it.groupValues[1]), BankTransactionType.UPCOMING_DEBIT,
                dueDate = it.groupValues[2].takeIf(String::isNotEmpty)?.let(ParserText::parseDate)
            )
        }
        INSURANCE_PREMIUM.find(body)?.let {
            return BankTransaction(BankName.OTHERS, "", "Insurance premium", clean(it.groupValues[1]), BankTransactionType.SENT)
        }
        return null
    }

    /** "NACH debit towards X for INR 1,234 with UMRN ... successfully processed in A/c no. XX1234". */
    private val NACH_DEBIT = Regex(
        "(?i)\\bNACH debit towards\\s+(.+?)\\s+for\\s+$CURRENCY\\s*$NUMBER\\b.*?\\bA/c(?: no\\.?)?\\s*[xX*]*(\\d+)"
    )
    /** "Debit INR 1,234 Axis Bank A/c XX1234 10-10-26 10:00:00 ACH-DR-PAYEE ...". */
    private val ACH_DEBIT = Regex(
        "(?i)^\\s*Debit\\s+$CURRENCY\\s*$NUMBER\\b.*?\\bA/c\\s*[xX*]*(\\d+)\\b.*?\\bACH-DR-(.+?)(?=\\s+(?:WhatsApp|Not You|Avl|Bal)\\b|$)"
    )
    /** "Your A/c has been debited towards X for INR 123 on 10-10-26." */
    private val ACCOUNT_DEBITED_TOWARDS = Regex("(?i)\\bA/c has been debited towards\\s+(.+?)\\s+for\\s+$CURRENCY\\s*$NUMBER\\b")
    /** "EMI of Rs. 1234 towards LOAN is due on 05/11/2026." */
    private val EMI_DUE = Regex(
        "(?i)\\bEMI of\\s+$CURRENCY\\s*$NUMBER\\s+towards\\s+(.+?)\\s+is due on\\s+(\\d{1,2}[-/]\\d{1,2}[-/]\\d{2,4})"
    )
    /** "UPI ASPRESENTED mandate has been successfully created towards X from 10-10-26 to 10-10-27 for INR 1234". */
    private val MANDATE_AS_PRESENTED = Regex(
        "(?i)\\bmandate has been successfully created towards\\s+(.+?)\\s+from\\s+.*?\\bfor\\s+$CURRENCY\\s*$NUMBER\\b"
    )
    private val SIP_PROCESSED = Regex("(?i)\\bSIP (?:in \\d+|under folio \\S+) in (.+?) for $CURRENCY\\s*$NUMBER is processed")
    private val SIP_DUE = Regex("(?i)\\bSIP instal?ment\\b.*?for $CURRENCY\\s*$NUMBER is due for debit.*? on (\\d{1,2}[-/]\\d{1,2}[-/]\\d{2,4})")
    private val AUTOPAY_SUCCESS = Regex(
        "(?i)AutoPay \\(E-mandate\\) Success!\\s*For (.*?)\\s*Txn Amt:\\s*$CURRENCY\\s*$NUMBER.*?\\bCC (\\d+)"
    )
    private val AUTOPAY_ACTIVATED = Regex(
        "(?i)AutoPay activation successful\\.?\\s*Txn amt:\\s*$CURRENCY\\s*$NUMBER\\s*Merchant:\\s*(.+?)\\s+\\w+ Bank Card no\\.?:\\s*[xX*]*(\\d+)"
    )
    private val EMANDATE_DEDUCTION = Regex(
        "(?i)E-Mandate!\\s*$CURRENCY\\s*$NUMBER will be deducted on (\\d{1,2}[-/]\\d{1,2}[-/]\\d{2,4})[^A-Za-z]*For (.+?) mandate"
    )
    private val DEDUCTED_FROM_ACCOUNT = Regex(
        "(?i)PAYMENT ALERT!\\s*$CURRENCY\\s*$NUMBER deducted from .*?A/C No (\\d+) towards (.+?)(?=\\s+UMRN|:|$)"
    )
    private val NETBANKING_PAYMENT = Regex(
        "(?i)Payment Successful!\\s*$CURRENCY\\s*$NUMBER from A/c [xX*]*(\\d+) to (.+?) via .*?NetBanking"
    )
    private val UPI_LITE_TOP_UP = Regex("(?i)UPI LITE Top-up amounting to $CURRENCY\\s*$NUMBER has been successful")
    private val WITHDRAWN = Regex("(?i)$CURRENCY\\s*$NUMBER w/d from A/c [xX*]*(\\d+)")
    private val POS_RECEIPT = Regex("(?i)POS Receipt:\\s*\\S+\\s+(.+?)\\s+$CURRENCY\\s*$NUMBER\\s*$")
    private val UTILITY_BILL = Regex(
        "(?i)Electricity charges of $CURRENCY\\s*$NUMBER.*? is due on (\\d{1,2}[-/]\\d{1,2}[-/]\\d{2,4}).*?-\\s*(\\w+)\\s*$"
    )
    private val AIRTEL_RECHARGE = Regex("(?i)Recharge of $CURRENCY\\s*$NUMBER is successful for your Airtel")
    private val BOOKING_CONFIRMED = Regex("(?i)booking ID:\\s*\\w+ is successfully confirmed.*? for $CURRENCY\\s*$NUMBER")
    private val BROADBAND_BILL = Regex(
        "(?i)Bill Dated \\S+(?: of this month)? of $CURRENCY\\s*$NUMBER is (?:Due on (\\d{1,2}[-/ ][A-Za-z0-9]{1,3}[-/ ]\\d{2,4})|Over Due)"
    )
    private val INSURANCE_PREMIUM = Regex("(?i)\\bPremium $CURRENCY\\s*$NUMBER")
}
