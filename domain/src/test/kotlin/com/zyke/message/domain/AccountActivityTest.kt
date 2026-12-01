package com.zyke.message.domain

import com.zyke.message.domain.accounts.AccountActivities
import com.zyke.message.domain.accounts.AccountKind
import com.zyke.message.domain.accounts.AccountSummary
import com.zyke.message.domain.accounts.CardSpendLimit
import com.zyke.message.domain.ledger.SetAside
import com.zyke.message.domain.model.BankName
import com.zyke.message.domain.model.ClassifiedMessage
import com.zyke.message.domain.model.MessageCategory
import com.zyke.message.domain.model.MessageContent
import com.zyke.message.domain.model.Merchant
import com.zyke.message.domain.model.MerchantLogo
import com.zyke.message.domain.model.SmsMessage
import java.math.BigDecimal
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AccountActivityTest {
    private val zone = ZoneId.of("UTC")

    private fun msg(id: Long, day: Int, amount: String, received: Boolean = false, account: String = "XX1234", isCard: Boolean = false, setAside: SetAside? = null) = ClassifiedMessage(
        message = SmsMessage(id, "AD-HDFCBK", "x", LocalDate.of(2026, 10, day).atTime(10, 0).atZone(zone).toInstant().toEpochMilli(), true),
        category = MessageCategory.OTHERS,
        merchant = Merchant("Shop", MerchantLogo.UPI, MessageCategory.OTHERS),
        content = MessageContent.Transaction(BankName.HDFC, "Shop", amount, account, received, isCard),
        setAside = setAside
    )

    private fun build(messages: List<ClassifiedMessage>, from: Int = 1, to: Int = 31, isCard: Boolean = false) =
        AccountActivities.build(messages, "1234", isCard, LocalDate.of(2026, 10, from), LocalDate.of(2026, 10, to), zone)

    @Test
    fun totalsTheSpentAndReceived_andListsNewestFirst() {
        val activity = build(listOf(msg(1, 3, "500"), msg(2, 9, "250.50"), msg(3, 5, "1000", received = true)))
        assertEquals(0, BigDecimal("750.50").compareTo(activity.spent))
        assertEquals(0, BigDecimal("1000").compareTo(activity.received))
        assertEquals(listOf(2L, 3L, 1L), activity.messages.map { it.id })
    }

    @Test
    fun onlyTheAccountAndThePeriodAreIncluded_bothEndsCounting() {
        val activity = build(
            listOf(msg(1, 3, "100"), msg(2, 4, "100", account = "XX9999"), msg(3, 5, "100", isCard = true), msg(4, 20, "100"), msg(5, 21, "100")),
            from = 3, to = 20
        )
        assertEquals(listOf(4L, 1L), activity.messages.map { it.id })
        assertEquals(0, BigDecimal("200").compareTo(activity.spent))
    }

    @Test
    fun aCardIsToldApartFromAnAccountWithTheSameDigits() {
        val activity = build(listOf(msg(1, 3, "100"), msg(2, 4, "70", isCard = true)), isCard = true)
        assertEquals(listOf(2L), activity.messages.map { it.id })
    }

    @Test
    fun aSetAsidePaymentIsListedButNotCounted_andAnUnreadableAmountIsLeftOut() {
        val activity = build(listOf(msg(1, 3, "300", setAside = SetAside.TRANSFER), msg(2, 4, "abc"), msg(3, 5, "40")))
        assertEquals(listOf(3L, 1L), activity.messages.map { it.id })
        assertEquals(0, BigDecimal("40").compareTo(activity.spent))
        assertEquals(0, BigDecimal.ZERO.compareTo(activity.received))
    }

    private fun card(title: String, spent: String, kind: AccountKind = AccountKind.CREDIT_CARD) = AccountSummary(
        key = title, kind = kind, bankName = BankName.HDFC, last4 = "1234", title = title, balance = null, balanceAsOf = null,
        spent = BigDecimal(spent), received = BigDecimal.ZERO, activityCount = 1, lastActivity = 0L,
        dueAmount = null, dueDate = null, minimumDue = null, paymentLink = null, sampleMessageId = 1L, userCard = null
    )

    @Test
    fun noLimitOrANonPositiveOneMeansNoStatus() {
        assertNull(CardSpendLimit.status(listOf(card("A", "100")), null))
        assertNull(CardSpendLimit.status(listOf(card("A", "100")), BigDecimal.ZERO))
    }

    @Test
    fun theLimitIsSharedByEveryCreditCard_andOtherAccountsAreIgnored() {
        val status = CardSpendLimit.status(
            listOf(card("Small", "100"), card("Big", "300"), card("Idle", "0"), card("Debit", "999", AccountKind.DEBIT_CARD)), BigDecimal("1000")
        )!!
        assertEquals(0, BigDecimal("400").compareTo(status.used))
        assertEquals(listOf("Big", "Small"), status.perCard.map { it.first })
        assertEquals(0, BigDecimal("600").compareTo(status.remaining))
        assertFalse(status.isOver)
        assertFalse(status.isNear)
        assertEquals(0.4f, status.fraction, 0.001f)
    }

    @Test
    fun nearAtEightyPercent_overPastTheLimit_andTheBarStopsAtFull() {
        val near = CardSpendLimit.status(listOf(card("A", "800")), BigDecimal("1000"))!!
        assertTrue(near.isNear)
        val over = CardSpendLimit.status(listOf(card("A", "1500")), BigDecimal("1000"))!!
        assertTrue(over.isOver)
        assertFalse(over.isNear)
        assertEquals(0, BigDecimal("500").compareTo(over.over))
        assertEquals(0, BigDecimal.ZERO.compareTo(over.remaining))
        assertEquals(1f, over.fraction, 0f)
    }
}
