package com.zyke.message.domain

import com.zyke.message.domain.categories.CategoryKey
import com.zyke.message.domain.conversation.DisplayNames
import com.zyke.message.domain.insights.DailyDigest
import com.zyke.message.domain.insights.DigestKind
import com.zyke.message.domain.insights.DigestSummary
import com.zyke.message.domain.life.LifeKind
import com.zyke.message.domain.model.BankName
import com.zyke.message.domain.model.ClassifiedMessage
import com.zyke.message.domain.model.Merchant
import com.zyke.message.domain.model.MerchantLogo
import com.zyke.message.domain.model.MessageCategory
import com.zyke.message.domain.model.MessageContent
import com.zyke.message.domain.model.ScheduledKind
import com.zyke.message.domain.model.SmsMessage
import com.zyke.message.domain.model.UserMessageState
import com.zyke.message.domain.nickname.NicknameStage
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The digest names senders and payees as the screens do: the person's nickname first, never the raw id when something better is known. */
class DigestNamesTest {
    private val zone = ZoneId.systemDefault()
    private val today = LocalDate.of(2026, 11, 30)
    private val now = today.atTime(8, 0).atZone(zone).toInstant()
    private var nextId = 1L

    private fun at(date: LocalDate) = date.atStartOfDay(zone).toInstant().toEpochMilli() + 3_600_000

    private fun cm(sender: String, content: MessageContent, name: String, on: LocalDate = today, body: String = "text ${nextId}") =
        ClassifiedMessage(
            SmsMessage(nextId++, sender, body, at(on), true), MessageCategory.OTHERS, Merchant(name, MerchantLogo.PERSON, MessageCategory.OTHERS), content
        )

    private fun expiry(sender: String, on: LocalDate = today.plusDays(3)) =
        cm(sender, MessageContent.Life(LifeKind.RENEWAL, sender, "Subscription expires", on, null, null, false), sender)

    private fun nicknamed(message: ClassifiedMessage, nickname: String): ClassifiedMessage =
        NicknameStage.apply(message, mapOf(CategoryKey.of(message).orEmpty() to nickname))

    private fun digest(vararg messages: ClassifiedMessage): DigestSummary {
        val built = DailyDigest.build(messages.toList(), UserMessageState(), now, zone)
        assertNotNull(built)
        return built!!
    }

    private fun lines(vararg messages: ClassifiedMessage): List<String> = digest(*messages).lines

    @Test
    fun aSubscriptionFromANumberShowsTheNicknameNotTheNumber() {
        val out = lines(nicknamed(expiry("57575625"), "Gym"), nicknamed(expiry("+918870944644", today), "Mum"))
        assertTrue(out.toString(), "Gym subscription expires on 3 Dec" in out)
        assertTrue(out.toString(), "Mum subscription expires today" in out)
        assertTrue(out.toString(), out.none { "57575625" in it || "918870944644" in it })
    }

    @Test
    fun withoutANicknameTheRawIdIsKept() {
        val out = lines(expiry("57575625"), expiry("+918870944644", today))
        assertTrue(out.toString(), "57575625 subscription expires on 3 Dec" in out)
        assertTrue(out.toString(), "+918870944644 subscription expires today" in out)
    }

    @Test
    fun aRegisteredHeaderThePhraseyParserLeftRawShowsItsBrandName() {
        val out = lines(expiry("VM-ZOHO-S"))
        assertTrue(out.toString(), out.single().startsWith("Zoho "))
    }

    @Test
    fun theSameThingToldTwiceIsOneLine() {
        val out = lines(nicknamed(expiry("57575625"), "Gym"), nicknamed(expiry("57575625"), "Gym"))
        assertEquals(out.toString(), 1, out.size)
        // Different days are different things.
        assertEquals(2, lines(expiry("57575625"), expiry("57575625", today.plusDays(2))).size)
    }

    @Test
    fun aCardBillKeepsItsDigitsButTakesTheNickname() {
        val bill = cm("AX-AXISBK-S", MessageContent.CardBill(BankName.AXIS, "8065", "5176.86", null, today, null), "Axis Bank")
        val plain = lines(bill).single()
        assertTrue(plain, plain.startsWith("Axis Card •• 8065"))
        val named = lines(nicknamed(bill, "Office card")).single()
        assertTrue(named, named.startsWith("Office card •• 8065"))
        assertEquals("Office card •• 8065", DisplayNames.cardLabel(nicknamed(bill, "Office card"), "Axis Card •• 8065"))
    }

    @Test
    fun anAutoDebitTakesTheNicknameOfItsPayee() {
        val sip = cm("AX-AXISBK-S", MessageContent.ScheduledPayment(ScheduledKind.UPCOMING_DEBIT, BankName.AXIS, "1234", "SIP instalment", "2000.00", today.plusDays(3), false), "SIP instalment")
        assertTrue(lines(sip).single().startsWith("SIP instalment "))
        assertTrue(lines(nicknamed(sip, "Index fund")).single().startsWith("Index fund "))
    }

    @Test
    fun yesterdaysSpendNamesTheSinglePayeeOnlyWhenKnown() {
        val yesterday = today.minusDays(1)
        fun debit(payee: String, amount: String) =
            cm("AD-HDFCBK-S", MessageContent.Transaction(BankName.HDFC, payee, amount, "5765", false, false), payee, yesterday)
        val one = lines(debit("Swiggy", "52.88")).single()
        assertEquals("Swiggy ₹52.88 yesterday", one)
        assertEquals("Biryani ₹52.88 yesterday", lines(nicknamed(debit("Swiggy", "52.88"), "Biryani")).single())
        assertEquals("You spent ₹152.88 yesterday", lines(debit("Swiggy", "52.88"), debit("Zomato", "100.00")).single())
        assertEquals("You spent ₹52.88 yesterday", lines(debit("", "52.88")).single())
        assertEquals(DigestKind.SPENT, digest(debit("Swiggy", "52.88")).items.single().kind)
    }

    @Test
    fun theHelperPrefersNicknameThenParsedNameThenSenderDisplay() {
        val m = expiry("57575625")
        assertEquals("57575625", DisplayNames.named(m, "57575625"))
        assertEquals("Netflix", DisplayNames.named(m, "Netflix"))
        assertEquals("Gym", DisplayNames.named(nicknamed(m, "Gym"), "Netflix"))
        assertEquals("57575625", DisplayNames.sender(m))
    }
}
