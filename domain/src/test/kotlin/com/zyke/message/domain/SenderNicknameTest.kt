package com.zyke.message.domain

import com.zyke.message.domain.categories.CategoryKey
import com.zyke.message.domain.conversation.DisplayNames
import com.zyke.message.domain.model.BankName
import com.zyke.message.domain.model.ClassifiedMessage
import com.zyke.message.domain.model.Merchant
import com.zyke.message.domain.model.MerchantLogo
import com.zyke.message.domain.model.MessageCategory
import com.zyke.message.domain.model.MessageContent
import com.zyke.message.domain.model.SmsMessage
import com.zyke.message.domain.nickname.NicknameStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** A name given to who was paid, or to one payment, never becomes the bank's name in notifications and card bill alerts. */
class SenderNicknameTest {
    private var nextId = 1L

    private fun cm(content: MessageContent, name: String = "Axis Bank") = ClassifiedMessage(
        SmsMessage(nextId++, "AX-AXISBK-S", "text $nextId", 1_000L, true), MessageCategory.OTHERS,
        Merchant(name, MerchantLogo.PERSON, MessageCategory.OTHERS), content
    )

    private fun spend(payee: String) =
        cm(MessageContent.Transaction(BankName.AXIS, payee, "1700", "8065", false, true), payee.ifBlank { "Axis Bank" })
    private val bill get() = cm(MessageContent.CardBill(BankName.AXIS, "8065", "1700"))

    @Test
    fun aPayeeNicknameNamesThePayeeButNotTheSender() {
        val paid = spend("ANTHROPIC PBC")
        val named = NicknameStage.apply(paid, mapOf(CategoryKey.of(paid).orEmpty() to "Anthropic"))
        assertEquals("Anthropic", DisplayNames.nickname(named))
        assertNull(DisplayNames.senderNickname(named))
        assertEquals("Axis •• 8065", DisplayNames.cardLabel(named, "Axis •• 8065"))
    }

    @Test
    fun aNameForOnePaymentStaysOnThatPayment() {
        val paid = spend("")
        val named = NicknameStage.apply(paid, mapOf(CategoryKey.messageKey(paid.id) to "Anthropic"))
        assertEquals("Anthropic", DisplayNames.nickname(named))
        assertNull(DisplayNames.senderNickname(named))
        // The sender's other texts are not touched by it.
        val statement = NicknameStage.apply(bill, mapOf(CategoryKey.messageKey(paid.id) to "Anthropic"))
        assertNull(DisplayNames.senderNickname(statement))
    }

    @Test
    fun aNameForTheSenderItselfStillNamesItsBills() {
        val statement = bill
        val named = NicknameStage.apply(statement, mapOf(CategoryKey.of(statement).orEmpty() to "My Axis"))
        assertEquals("My Axis", DisplayNames.senderNickname(named))
        assertEquals("My Axis •• 8065", DisplayNames.cardLabel(named, "Axis •• 8065"))
    }
}
