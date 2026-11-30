package com.zyke.message.domain

import com.zyke.message.domain.categories.CategoryKey
import com.zyke.message.domain.categories.FilingOffers
import com.zyke.message.domain.classification.MessageClassifier
import com.zyke.message.domain.model.MessageCategory
import com.zyke.message.domain.model.SmsMessage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FilingOffersTest {
    private val c = MessageClassifier()
    private fun pay(id: Long, to: String) =
        c.classify(SmsMessage(id, "AD-HDFCBK", "Sent Rs.100.00\nFrom HDFC Bank A/C *5765\nTo $to\nOn 26/10/26\nRef $id", id * 1000, true))

    private val instamart = pay(1, "Swiggy Instamart")
    private val genie = pay(2, "Swiggy Genie")
    private val dineout = pay(3, "Swiggy Dineout")
    private val tea = pay(4, "Raju Tea Stall")
    private val inbox = listOf(instamart, genie, dineout, tea)
    private val instamartKey = CategoryKey.of(instamart)!!

    @Test fun filingOneSenderOffersTheOthersAlikeThatAreStillUnfiled() {
        val offer = FilingOffers.detect(emptyMap(), mapOf(instamartKey to MessageCategory.FOOD), inbox, emptyMap())
        val similar = offer as FilingOffers.FileSimilar
        assertEquals(setOf("swiggy genie", "swiggy dineout"), similar.keys.toSet())
        assertEquals(MessageCategory.FOOD, similar.category)
        assertEquals("File them", similar.actionLabel)
        assertTrue(similar.text.startsWith("Also file "))
        assertTrue(similar.text.endsWith("under ${MessageCategory.FOOD.displayString}?"))
    }

    @Test fun nothingIsOfferedForASinglePaymentOrForSeveralChangesAtOnce() {
        val single = mapOf(CategoryKey.messageKey(1) to MessageCategory.FOOD)
        assertNull(FilingOffers.detect(emptyMap(), single, inbox, emptyMap()))
        val two = mapOf(instamartKey to MessageCategory.FOOD, CategoryKey.of(tea)!! to MessageCategory.FOOD)
        assertNull(FilingOffers.detect(emptyMap(), two, inbox, emptyMap()))
    }

    @Test fun nothingIsOfferedWhenTheChangeIsOneTheMessagesDoNotShowOrNothingChanged() {
        assertNull(FilingOffers.detect(emptyMap(), mapOf("gone payee" to MessageCategory.FOOD), inbox, emptyMap()))
        val same = mapOf(instamartKey to MessageCategory.FOOD)
        assertNull(FilingOffers.detect(same, same, inbox, emptyMap()))
    }

    @Test fun whenNoOthersAreAlikeButTheChoicesRepeatAWordARuleIsOffered() {
        // Three receivers sharing "swiggy" are filed under food, and the last one was just filed; nothing alike is unfiled any more.
        val filed = mapOf(
            CategoryKey.of(genie)!! to MessageCategory.FOOD,
            CategoryKey.of(dineout)!! to MessageCategory.FOOD
        )
        val now = filed + (instamartKey to MessageCategory.FOOD)
        val offer = FilingOffers.detect(filed, now, inbox, emptyMap())
        val rule = offer as FilingOffers.AddWordRule
        assertEquals("swiggy", rule.token)
        assertEquals(MessageCategory.FOOD, rule.category)
        assertEquals("Add rule", rule.actionLabel)
        // With the word rule already there it is not offered again.
        assertNull(FilingOffers.detect(filed, now, inbox, mapOf("swiggy" to MessageCategory.FOOD)))
    }
}
