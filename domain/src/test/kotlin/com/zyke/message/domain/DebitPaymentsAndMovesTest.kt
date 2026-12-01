package com.zyke.message.domain

import com.zyke.message.domain.home.BillPayment
import com.zyke.message.domain.home.DebitPayments
import com.zyke.message.domain.ledger.InternalMoves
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
import org.junit.Assert.assertNull
import org.junit.Test

class DebitPaymentsAndMovesTest {
    private val zone = ZoneId.of("UTC")
    private val due = LocalDate.of(2026, 10, 20)

    private fun at(day: LocalDate) = day.atTime(10, 0).atZone(zone).toInstant().toEpochMilli()

    private fun tx(id: Long, day: LocalDate, payee: String, amount: String, received: Boolean = false) = ClassifiedMessage(
        message = SmsMessage(id, "AD-HDFCBK", "x", at(day), true),
        category = MessageCategory.OTHERS,
        merchant = Merchant(payee, MerchantLogo.UPI, MessageCategory.OTHERS),
        content = MessageContent.Transaction(BankName.HDFC, payee, amount, "1234", received, false)
    )

    private val announcement = tx(1, LocalDate.of(2026, 10, 15), "Netflix", "499")

    private fun find(payee: String = "Netflix", vararg after: ClassifiedMessage) =
        DebitPayments.find(announcement, payee, BigDecimal("499"), due, listOf(announcement) + after, zone)

    @Test
    fun theDebitForTheAnnouncedAmountAndNameIsFound() {
        val paid = find(after = arrayOf(tx(2, due, "NETFLIX INDIA", "499")))
        assertEquals(BillPayment(due, BigDecimal("499"), 2L), paid)
    }

    @Test
    fun aSmallDifferenceInTheAmountIsTolerated_aBigOneIsNot() {
        assertEquals(2L, find(after = arrayOf(tx(2, due, "Netflix", "500"))).let { it?.messageId })
        assertNull(find(after = arrayOf(tx(2, due, "Netflix", "649"))))
    }

    @Test
    fun onlyAFewDaysBeforeToAWeekAfterTheDueDayCounts() {
        assertNull(find(after = arrayOf(tx(2, due.minusDays(4), "Netflix", "499"))))
        assertEquals(2L, find(after = arrayOf(tx(2, due.minusDays(3), "Netflix", "499")))?.messageId)
        assertEquals(2L, find(after = arrayOf(tx(2, due.plusDays(7), "Netflix", "499")))?.messageId)
        assertNull(find(after = arrayOf(tx(2, due.plusDays(8), "Netflix", "499"))))
    }

    @Test
    fun anotherNameIsNotThePayment_butNoNameMatchesByAmountAlone() {
        val other = tx(2, due, "Spotify", "499")
        assertNull(find(after = arrayOf(other)))
        assertEquals(2L, find(payee = "", after = arrayOf(other))?.messageId)
    }

    @Test
    fun moneyReceivedOrAnEarlierMessageIsNeverThePayment_andTheEarliestMatchWins() {
        val earlier = tx(5, LocalDate.of(2026, 10, 10), "Netflix", "499")
        val refund = tx(2, due, "Netflix", "499", received = true)
        val first = tx(3, due, "Netflix", "499")
        val second = tx(4, due.plusDays(1), "Netflix", "499")
        assertEquals(3L, find(after = arrayOf(earlier, refund, second, first))?.messageId)
    }

    private fun card(payee: String, received: Boolean) = MessageContent.Transaction(BankName.HDFC, payee, "100", "1234", received, true, isCardPayment = true)

    @Test
    fun aCardBillPaymentIsLabelledByWhatHappened() {
        assertEquals("Reversed", InternalMoves.label(card("Reversal of payment", received = true)))
        assertEquals("Added to wallet", InternalMoves.label(card("UPI Lite wallet", received = true)))
        assertEquals("Topped up", InternalMoves.label(card("UPI Lite", received = false)))
        assertNull("an ordinary card bill payment has no special word", InternalMoves.label(card("HDFC Card", received = true)))
    }

    @Test
    fun theTotalsAreExplainedOnlyForReversalsAndTopUps() {
        assertEquals(true, InternalMoves.reason(card("Reversal", received = true))?.startsWith("Not counted as income"))
        assertEquals(true, InternalMoves.reason(card("UPI Lite", received = false))?.startsWith("Not counted as spending"))
        assertNull(InternalMoves.reason(card("HDFC Card", received = true)))
    }

    @Test
    fun aTransactionThatIsNotACardPaymentHasNeitherLabelNorReason() {
        val plain = MessageContent.Transaction(BankName.HDFC, "Wallet", "100", "1234", received = false, isCard = false)
        assertNull(InternalMoves.label(plain))
        assertNull(InternalMoves.reason(plain))
    }
}
