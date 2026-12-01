package com.zyke.message.domain.classification

import com.zyke.message.domain.classification.ParserText.bank
import com.zyke.message.domain.classification.ParserText.clean
import com.zyke.message.domain.classification.ParserText.parseDate
import com.zyke.message.domain.classification.ParserText.parseLoose
import com.zyke.message.domain.classification.ParserText.paymentLink
import com.zyke.message.domain.classification.ParserText.titleCase
import com.zyke.message.domain.model.BankName
import com.zyke.message.domain.model.BankTransaction
import com.zyke.message.domain.model.BankTransactionType

/**
 * Formats seen in the field, read before the general rules: SBI net banking and account alerts, card mandates and bill payments,
 * FASTag, LazyPay, telecom and gas bills, and the loan reminders of lenders that send them as "due on".
 */
internal object KnownFormats {
    private const val CURRENCY = ParserText.CURRENCY
    private const val NUMBER = ParserText.NUMBER
    private const val LOOSE_DATE = ParserText.LOOSE_DATE
    private val LINK = ParserText.LINK

    @Suppress("CyclomaticComplexMethod", "ReturnCount")
    fun parse(body: String): BankTransaction? {
        SBI_NETBANKING.find(body)?.let {
            return BankTransaction(BankName.SBI, it.groupValues[2], it.groupValues[3].let(ParserText::tidy).orEmpty(), clean(it.groupValues[1]), BankTransactionType.SENT)
        }
        SBI_ACCOUNT_ALERT.find(body)?.let {
            val received = it.groupValues[2].equals("credit", ignoreCase = true)
            val who = it.groupValues[3].trim().let { name ->
                when {
                    name.equals("transfer", ignoreCase = true) -> ""
                    name.startsWith("UPI/", ignoreCase = true) -> "UPI"
                    else -> name
                }
            }.let(ParserText::tidy).orEmpty()
            return BankTransaction(
                BankName.SBI, it.groupValues[1], who, clean(it.groupValues[4]),
                if (received) BankTransactionType.RECEIVED else BankTransactionType.SENT
            )
        }
        KVB_TRANSFER_INWARD.find(body)?.let {
            val received = it.groupValues[1].equals("inward", ignoreCase = true)
            return BankTransaction(
                bank(body), it.groupValues[2], remitterName(it.groupValues[4]), clean(it.groupValues[3]),
                if (received) BankTransactionType.RECEIVED else BankTransactionType.SENT
            )
        }
        UPI_REVERSED.find(body)?.let {
            // A payment that bounced back: the money returns to where it left from, which is not income.
            return BankTransaction(bank(body), "", "UPI reversal", clean(it.groupValues[1]), BankTransactionType.RECEIVED, isInternal = true)
        }
        UPI_LITE_ENABLED.find(body)?.let {
            return BankTransaction(bank(body), it.groupValues[1].takeLast(4), "UPI Lite", clean(it.groupValues[2]), BankTransactionType.SENT, isInternal = true)
        }
        INVOICE_DUE.find(body)?.let {
            return BankTransaction(
                BankName.OTHERS, "", it.groupValues[1].let(ParserText::tidy).orEmpty().ifEmpty { "Bill" }, clean(it.groupValues[2]),
                BankTransactionType.UPCOMING_DEBIT, dueDate = parseLoose(it.groupValues[3])
            )
        }
        CHALLAN_PAID.find(body)?.let {
            return BankTransaction(bank(body), "", if (body.contains("MoRTH", ignoreCase = true)) "Challan (MoRTH)" else "Challan", clean(it.groupValues[1]), BankTransactionType.SENT)
        }
        UPI_MANDATE_CREATED.find(body)?.let {
            return BankTransaction(bank(body), it.groupValues[3], it.groupValues[2].let(ParserText::tidy).orEmpty(), clean(it.groupValues[1]), BankTransactionType.MANDATE_SET)
        }
        STANDING_INSTRUCTION.find(body)?.let {
            return BankTransaction(bank(body), it.groupValues[1], it.groupValues[2].let(ParserText::tidy).orEmpty(), clean(it.groupValues[3]), BankTransactionType.MANDATE_SET)
        }
        CARD_EMANDATE.find(body)?.let {
            return BankTransaction(bank(body), it.groupValues[1], it.groupValues[2].let(ParserText::tidy).orEmpty(), clean(it.groupValues[3]), BankTransactionType.MANDATE_SET)
        }
        RBL_BILL.find(body)?.let {
            return BankTransaction(
                bank(body).takeIf { b -> b != BankName.OTHERS } ?: BankName.OTHERS, it.groupValues[3], "", clean(it.groupValues[1]), BankTransactionType.CARD_BILL,
                dueDate = parseDate(it.groupValues[2]), paymentLink = paymentLink(body)
            )
        }
        CARD_PAYMENT_PROCESSED.find(body)?.let {
            return BankTransaction(bank(body), "", "", clean(it.groupValues[1]), BankTransactionType.RECEIVED)
        }
        CARD_PAYMENT_THANKS.find(body)?.let {
            return BankTransaction(bank(body), "", "", clean(it.groupValues[1]), BankTransactionType.RECEIVED)
        }
        AIRTEL_BILL.find(body)?.let {
            return BankTransaction(BankName.OTHERS, "", "Airtel", clean(it.groupValues[1]), BankTransactionType.UPCOMING_DEBIT, dueDate = parseDate(it.groupValues[2]))
        }
        LAZYPAY_PAID.find(body)?.let {
            return BankTransaction(BankName.LAZYPAY, "", "LazyPay", clean(it.groupValues[1]), BankTransactionType.SENT)
        }
        LAZYPAY_STATEMENT.find(body)?.let {
            return BankTransaction(
                BankName.LAZYPAY, "", "", clean(it.groupValues[1]), BankTransactionType.CARD_BILL,
                dueDate = parseDate(it.groupValues[2].replace(Regex("(?<=\\d)(?:st|nd|rd|th)"), "").replace(",", "")), paymentLink = LINK.find(body)?.value
            )
        }
        LAZYPAY_OUTSTANDING.find(body)?.let {
            return BankTransaction(BankName.LAZYPAY, "", "", clean(it.groupValues[1]), BankTransactionType.CARD_BILL, paymentLink = LINK.find(body)?.value)
        }
        FASTAG_REGISTRATION.find(body)?.let {
            return BankTransaction(bank(body), "", "FASTag", clean(it.groupValues[1]), BankTransactionType.SENT)
        }
        FASTAG_PARKING.find(body)?.let {
            return BankTransaction(bank(body), "", it.groupValues[2].let(ParserText::tidy) ?: "FASTag parking", clean(it.groupValues[1]), BankTransactionType.SENT)
        }
        GAS_PAYMENT.find(body)?.let {
            return BankTransaction(BankName.OTHERS, "", "Indane gas", clean(it.groupValues[1]), BankTransactionType.SENT)
        }
        LOW_BALANCE_CHARGE.find(body)?.let {
            return BankTransaction(bank(body), it.groupValues[2], "Low balance charge", clean(it.groupValues[1]), BankTransactionType.SENT)
        }
        // Lenders' "is due" reminders: an announced debit with its day.
        NACH_PRESENTED.find(body)?.let {
            return BankTransaction(bank(body), "", it.groupValues[1].let(ParserText::tidy).orEmpty().ifEmpty { "Loan" }, clean(it.groupValues[2]), BankTransactionType.UPCOMING_DEBIT, dueDate = GenericTransactionParser.TODAY_MARKER)
        }
        NACH_DUE.find(body)?.let {
            return BankTransaction(bank(body), "", it.groupValues[1].let(ParserText::tidy).orEmpty().ifEmpty { "Loan" }, clean(it.groupValues[2]), BankTransactionType.UPCOMING_DEBIT, dueDate = parseLoose(it.groupValues[3]))
        }
        LOAN_DUE.find(body)?.let {
            val lender = LENDER_SIGNOFF.find(body)?.groupValues?.get(1)?.let(ParserText::tidy) ?: "Loan EMI"
            return BankTransaction(bank(body), "", lender, clean(it.groupValues[1]), BankTransactionType.UPCOMING_DEBIT, dueDate = parseLoose(it.groupValues[2]))
        }
        WalletFormats.walletCredit(body)?.let { return it }
        WalletFormats.cardPurchase(body)?.let { return it }
        WalletFormats.merchantAccountCredit(body)?.let { return it }
        EMI_DUE_LOAN_AC.find(body)?.let {
            val lender = it.groupValues[2].let(ParserText::tidy).orEmpty().ifEmpty { "Loan" }
            return BankTransaction(
                bank(body), it.groupValues[3].takeLast(4), if (lender.endsWith("loan", ignoreCase = true)) lender else "$lender loan",
                clean(it.groupValues[1]), BankTransactionType.UPCOMING_DEBIT, dueDate = parseLoose(it.groupValues[4])
            )
        }
        EMI_DUE_LENDER.find(body)?.let {
            val lender = LENDER_DASH.find(body)?.groupValues?.get(1)?.let(ParserText::tidy) ?: it.groupValues[2].let(ParserText::tidy) ?: "Loan EMI"
            return BankTransaction(bank(body), "", lender, clean(it.groupValues[1]), BankTransactionType.UPCOMING_DEBIT, dueDate = parseLoose(it.groupValues[3]))
        }
        return null
    }

    /**
     * The name in a transfer's remark: "SHRIRAM FINANCE LTD ERSTWHILE SHRIRAM TRANSPORT FINANCE COMPANY LTD." is
     * "Shriram Finance". Cut at the former name, drop the company suffix, and set shouting capitals in title case.
     */
    private fun remitterName(raw: String): String {
        val first = FORMER_NAME.split(raw.trim(), limit = 2)[0]
        val bare = COMPANY_SUFFIX.replace(first.trim().trimEnd('.', ',', ' '), "").trim().trimEnd('.', ',', ' ')
        return titleCase(bare)
    }

    /** "EMI of INR 12345.67 for Axis Bank Loan A/c XX1234 is due on 05-11-26." */
    private val EMI_DUE_LOAN_AC = Regex(
        "(?i)\\bEMI of (?:Rs\\.?|INR) ?(?:INR )?$NUMBER for (?:your )?(.{1,40}?) (?:loan )?(?:A/c|acct?\\.?|account)(?: no\\.?)? ?[xX*]*(\\d{3,})\\s+(?:is|will be) due (?:on|by) $LOOSE_DATE"
    )
    private val FORMER_NAME = Regex("(?i)\\s+(?:erstwhile|formerly|f\\.?k\\.?a\\.?|\\(formerly)\\b")
    private val COMPANY_SUFFIX = Regex("(?i)\\s+(?:ltd|limited|pvt\\.? ltd|private limited|llp)\\.?$")
    /** "NEFT Inward to A/c No:XX1234,INR:9,99,999.00,Ref No:AXNH123,Rem:NAME,Avl Bal INR 5,000 -Pending Verification -KVB". */
    private val KVB_TRANSFER_INWARD = Regex(
        "(?i)\\b(?:NEFT|IMPS|RTGS) (Inward|Outward) to A/c(?: No)?:? ?[xX*]*(\\d+) ?,\\s*(?:INR|Rs)\\.?:? ?$NUMBER ?,.{0,60}?\\bRem:\\s*(.{1,120}?)\\s*,\\s*(?:Avl\\.? Bal|$)"
    )
    /** "Your UPI transaction of Rs 99.00 has been reversed in your HDFC Bank Credit Card due to technical problem". */
    private val UPI_REVERSED = Regex("(?i)\\b(?:UPI )?transaction of $CURRENCY\\s*$NUMBER has been reversed in your\\b")
    private val UPI_LITE_ENABLED = Regex("(?i)\\bUPI LITE is successfully enabled for A/C no\\.? ?[xX*]*(\\d+) with Top-?Up of $CURRENCY\\s*$NUMBER")
    /** "your Rentomojo invoice for Aug '26 is generated. Total due: ₹2499 (incl. previous dues). Please pay by 20-Aug-2026". */
    private val INVOICE_DUE = Regex(
        "(?i)\\byour (.{2,30}?) (?:invoice|bill)\\b.{0,60}?\\b(?:is|has been) generated\\b.{0,60}?\\btotal (?:amount )?due:? ?$CURRENCY ?$NUMBER.{0,150}?\\bpay(?:ment)? by $LOOSE_DATE"
    )
    private val CHALLAN_PAID = Regex("(?i)\\bchallan payment of $CURRENCY ?$NUMBER has been (?:done|made|paid)\\b")
    private val SBI_NETBANKING = Regex("(?i)\\bTh(?:an)?[kx]s? for .{0,60}?txn of $CURRENCY\\s*$NUMBER frm A/c [Xx*]*(\\d+) to (.+?) Ref\\b")
    private val SBI_ACCOUNT_ALERT = Regex("(?i)\\bA/C [Xx*]*(\\d+) has (?:a )?(credit|debit) (?:for|by) (.*?)\\s*of $CURRENCY\\s*$NUMBER on\\b")
    private val UPI_MANDATE_CREATED = Regex("(?i)UPI-?Mandate for $CURRENCY\\s*$NUMBER is successfully created towards (.+?) from A/c(?: No:?)? [Xx*]*(\\d{4})")
    private val STANDING_INSTRUCTION = Regex("(?i)activated Standing Instruction on .{0,40}?Credit Card (\\d{4})\\. Merchant: (.+?), Maximum Amount: $CURRENCY\\s*$NUMBER")
    private val CARD_EMANDATE = Regex("(?i)e-Mandate set at merchant platform with your credit card ending (\\d{4}) has been registered.{0,40}?Merchant: (.+?), Description:.{0,160}?e-Mandate Limit Amount \\(INR\\):\\s*$NUMBER")
    private val RBL_BILL = Regex("(?i)Total amt of $CURRENCY\\s*$NUMBER is due by (\\d{1,2}[/-]\\d{1,2}[/-]\\d{2,4}) on .{0,30}?Credit Card \\(?[xX*]*(\\d{2,4})\\)?")
    private val CARD_PAYMENT_PROCESSED = Regex("(?i)\\bpayment of $CURRENCY\\s*$NUMBER for your .{0,30}?Credit Card has been successfully processed")
    private val CARD_PAYMENT_THANKS = Regex("(?i)\\bthank you for your payment of $CURRENCY\\s*$NUMBER towards your .{0,30}?Credit Card\\b")
    private val AIRTEL_BILL = Regex("(?i)\\bBill for your .{0,40}?plan .{0,80}?has been generated.{0,400}?Payable Amount: $CURRENCY\\s*$NUMBER.{0,80}?Due By: (\\d{1,2}-[A-Za-z]{3}-\\d{2,4})")
    private val LAZYPAY_PAID = Regex("(?i)\\bthanks for your payment of $CURRENCY\\s*$NUMBER against your LazyPay statement")
    private val LAZYPAY_STATEMENT = Regex("(?i)\\bLazyPay statement of $CURRENCY\\s*$NUMBER .{0,80}? is due on (\\d{1,2}(?:st|nd|rd|th)? [A-Za-z]{3,9},? ?\\d{0,4})")
    private val LAZYPAY_OUTSTANDING = Regex("(?i)\\bYour LazyPay outstanding of $CURRENCY\\s*$NUMBER is due for payment")
    private val FASTAG_REGISTRATION = Regex("(?i)registering with .{0,20}?FASTag.{0,160}?Total $CURRENCY\\s*$NUMBER")
    private val FASTAG_PARKING = Regex("(?i)\\bFASTag:\\s*$CURRENCY\\s*$NUMBER paid for parking at (.+?) by\\b")
    private val GAS_PAYMENT = Regex("(?i)confirmation receipt for your online payment of $CURRENCY\\s*$NUMBER, against Order no")
    private val LOW_BALANCE_CHARGE = Regex("(?i)\\b$CURRENCY\\s*$NUMBER \\+GST charged for low balance in your .{0,20}?A/c [Xx*]*(\\d{4})")
    private val NACH_PRESENTED = Regex("(?i)NACH Auto-?Debit for (.+?) loan is presented to your bank account for $CURRENCY\\s*$NUMBER due TODAY")
    private val NACH_DUE = Regex("(?i)^(\\w[\\w ]{1,20}?) NACH Debit of $CURRENCY\\s*$NUMBER is due (\\d{1,2}[-/]\\d{1,2}[-/]\\d{2,4})")
    private val LOAN_DUE = Regex("(?i)(?:Monthly instalment|EMI) of $CURRENCY\\s*$NUMBER for your Loan Account No\\.? ?\\S+ (?:is|will be) due on (\\d{1,2}[-/]\\d{1,2}[-/]\\d{2,4})")
    private val EMI_DUE_LENDER = Regex("(?i)\\bEMI of (?:Rs\\.?|INR) ?(?:INR )?$NUMBER for (.{1,40}?) ?(?:loan )?account no\\.? ?\\w+ (?:is|will be) due on (\\d{4}-\\d{2}-\\d{2}|\\d{1,2}[-/]\\d{1,2}[-/]\\d{2,4})")
    private val LENDER_SIGNOFF = Regex("(?i)Thanks,\\s*([A-Za-z][A-Za-z ]{2,30})\\s*$")
    private val LENDER_DASH = Regex("(?i)-\\s*([A-Za-z][A-Za-z ]{2,30}?)\\s*$")
}
