package com.zyke.message.domain

import com.zyke.message.domain.classification.NoticeParser
import com.zyke.message.domain.classification.PromoDetector
import com.zyke.message.domain.feed.OtpPolicy
import com.zyke.message.domain.model.ClassifiedMessage
import com.zyke.message.domain.model.MessageCategory
import com.zyke.message.domain.model.MessageContent
import com.zyke.message.domain.model.Merchant
import com.zyke.message.domain.model.MerchantLogo
import com.zyke.message.domain.model.NoticeKind
import com.zyke.message.domain.model.SmsMessage
import java.time.Duration
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NoticeAndPromoTest {
    @Test
    fun aDeclinedPaymentIsRecognisedAtTheStartOnly_andItsReasonIsKept() {
        val body = "TXN DECLINED: Rs.1299 on Shop Reason: Online usage disabled"
        assertTrue(NoticeParser.isDeclinedPayment(body))
        assertFalse("a shop called Declined is not a declined payment", NoticeParser.isDeclinedPayment("Paid Rs 100 to Declined Cafe"))
        val (kind, amount) = NoticeParser.detect(body)!!
        assertEquals(NoticeKind.PAYMENT_DECLINED, kind)
        assertEquals("1299", amount)
        assertEquals("Online usage disabled", NoticeParser.detail(kind, body))
        assertNull(NoticeParser.detail(NoticeKind.BALANCE_UPDATE, body))
    }

    @Test
    fun aStatedBalanceAndADepositMaturingAreNotices_withTheirAmount() {
        val balance = NoticeParser.detect("INR 99,999.99 is the Balance in a/c ****1234 as of 14-AUG-2026 10:32:15")!!
        assertEquals(NoticeKind.BALANCE_UPDATE, balance.first)
        assertEquals("99999.99", balance.second)
        val deposit = NoticeParser.detect("Your Fixed Deposit of Rs 50,000 has matured")!!
        assertEquals(NoticeKind.DEPOSIT_MATURED, deposit.first)
        assertEquals("50000", deposit.second)
    }

    @Test
    fun anAdvisoryQuotingFinesCarriesNoAmount_andOrdinaryTextIsNotANotice() {
        val advisory = NoticeParser.detect("Advisory as per the Telecommunications Act: penalty up to Rs 2,00,000")!!
        assertEquals(NoticeKind.ADVISORY, advisory.first)
        assertNull(advisory.second)
        assertNull(NoticeParser.detect("See you at lunch"))
    }

    @Test
    fun aBalanceReplyStatesABalanceAndMovesNoMoney() {
        assertTrue(NoticeParser.isBalanceReply("Bal in A/C XX1234 is Rs 5,000.00"))
        assertFalse("a debit that ends in Avl Bal is a payment", NoticeParser.isBalanceReply("Rs.500 debited from A/c XX1234. Avl Bal Rs 2,000"))
        assertFalse(NoticeParser.isBalanceReply("Bal Rs 5,000"))
        assertEquals(NoticeKind.BALANCE_UPDATE, NoticeParser.detect("Bal in A/C XX1234 is Rs 5,000.00")!!.first)
    }

    @Test
    fun aProvidentFundPassbookMessageIsSpotted() {
        assertTrue(NoticeParser.isProvidentFund("Your EPFO passbook has been updated with the contribution"))
        assertFalse(NoticeParser.isProvidentFund("Your parcel has been delivered"))
    }

    @Test
    fun aPromotionalSenderOrAPromoPhraseMakesAMessagePromotional() {
        assertTrue(PromoDetector.isPromotional("AD-BRANDX-P", "Hello"))
        assertTrue(PromoDetector.isPromotional("AD-BRANDX-S", "Use code SAVE10 for 20% off. T&C apply"))
        assertTrue(PromoDetector.hasPromoHints("Click Here to claim"))
        assertFalse(PromoDetector.hasPromoHints("Your balance is Rs 100"))
        assertFalse(PromoDetector.isPromotional("AD-BRANDX-T", "Your a/c XX1234 is debited by Rs 500"))
    }

    private fun otpAt(millis: Long) = ClassifiedMessage(
        message = SmsMessage(1, "AD-BANK", "123456 is your OTP", millis, true),
        category = MessageCategory.OTP,
        merchant = Merchant("Bank", MerchantLogo.UPI, MessageCategory.OTP),
        content = MessageContent.Generic
    )

    @Test
    fun aCodeLivesForTenMinutes() {
        val at = Instant.parse("2026-10-20T10:00:00Z")
        val message = otpAt(at.toEpochMilli())
        assertEquals(Duration.ofMinutes(10), OtpPolicy.VALIDITY)
        assertFalse(OtpPolicy.isExpired(message, at.plus(Duration.ofMinutes(10))))
        assertTrue(OtpPolicy.isExpired(message, at.plus(Duration.ofMinutes(10)).plusMillis(1)))
    }
}
