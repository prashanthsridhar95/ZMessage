package com.zyke.message.domain

import com.zyke.message.domain.classification.MessageClassifier
import com.zyke.message.domain.model.SmsMessage
import com.zyke.message.domain.sharing.CodeSharing
import com.zyke.message.domain.sharing.CodeSharingRules
import com.zyke.message.domain.sharing.ContactResult
import com.zyke.message.domain.sharing.EveryCode
import com.zyke.message.domain.sharing.ShareSkip
import com.zyke.message.domain.sharing.TrustedContact
import com.zyke.message.domain.sharing.TrustedContacts
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** A person given every code (after the typed "Agree") gets codes from any sender, bank ones included; nobody else's rules change. */
class EveryCodeTest {
    private val zone = ZoneId.of("Asia/Kolkata")
    private val classifier = MessageClassifier()
    private val now = ZonedDateTime.of(2026, 11, 8, 14, 14, 0, 0, zone).toInstant().toEpochMilli()
    private fun message(sender: String, body: String, age: Long = 5_000L) =
        classifier.classify(SmsMessage(1, sender, body, now - age, isRead = false))

    private val spouse = TrustedContact("e1", "Spouse", "+919876543210", emptySet(), everyCode = true, everyCodeAgreedAt = now - 1_000L)
    private val sister = TrustedContact("c1", "Sister", "+919812345678", setOf("netflix"))
    private fun rules(vararg people: TrustedContact) = CodeSharingRules(enabled = true, contacts = people.toList())
    private fun decide(sender: String, body: String, vararg people: TrustedContact, age: Long = 5_000L) =
        CodeSharing.decide(message(sender, body, age), rules(*people), now, zone = zone)

    private val bank = "AX-HDFCBK" to "123456 is the OTP for txn of Rs.1,500.00 at AMAZON on card ending 4321. Do not share it."
    private val aadhaar = "VM-UIDAI" to "Your Aadhaar OTP is 482913. Do not share it with anyone."
    private val anyApp = "VM-SWIGGY" to "Your Swiggy OTP is 7391. Do not share it with anyone."

    @Test fun bankAadhaarAndAnyAppCodesGoToTheEveryCodePerson() {
        for ((sender, body) in listOf(bank, aadhaar, anyApp)) {
            val d = decide(sender, body, spouse)
            assertEquals("$sender: ${d.skipped}", listOf("e1"), d.shares.map { it.contact.id })
        }
        val text = decide(bank.first, bank.second, spouse).shares.single().text
        assertTrue(text, text.contains("123456"))
        assertFalse("never the original message", text.contains("1,500") || text.contains("4321"))
    }

    @Test fun aBankCodeStillNeverGoesToAPersonWithChosenSenders() {
        val d = decide(bank.first, bank.second, spouse, sister)
        assertEquals(listOf("e1"), d.shares.map { it.contact.id })
        val alone = decide(bank.first, bank.second, sister)
        assertTrue(alone.shares.isEmpty())
        assertEquals(setOf(ShareSkip.FINANCIAL), alone.reasons)
    }

    @Test fun aChosenSenderGoesToBothOnceEach() {
        val d = decide("VM-NFLXIN-S", "482913 is your Netflix verification code. Do not share it with anyone.", spouse, sister)
        assertEquals(setOf("e1", "c1"), d.shares.map { it.contact.id }.toSet())
        assertEquals(2, d.shares.size)
    }

    @Test fun theOtherLimitsStillHold() {
        assertEquals(setOf(ShareSkip.STALE), decide(anyApp.first, anyApp.second, spouse, age = CodeSharing.FRESH_MS + 1).reasons)
        val off = CodeSharing.decide(message(anyApp.first, anyApp.second), CodeSharingRules(enabled = false, contacts = listOf(spouse)), now, zone = zone)
        assertEquals(setOf(ShareSkip.OFF), off.reasons)
        assertTrue(decide(anyApp.first, anyApp.second, spouse.copy(enabled = false)).shares.isEmpty())
        assertTrue("not a code", decide("VM-SWIGGY", "Your order is on the way", spouse).shares.isEmpty())
    }

    @Test fun onlyTheTypedWordAgrees() {
        assertTrue(EveryCode.agreed("Agree"))
        assertTrue(EveryCode.agreed("  agree "))
        listOf("", "agre", "I agree", "yes", "Agreed", "OK").forEach { assertFalse(it, EveryCode.agreed(it)) }
    }

    @Test fun anEveryCodePersonNeedsNoSenders() {
        val ok = TrustedContacts.build("e1", "Spouse", "98765 43210", emptySet(), emptyList(), everyCode = true, everyCodeAgreedAt = now)
        assertTrue(ok is ContactResult.Ok)
        assertTrue((ok as ContactResult.Ok).contact.everyCode)
        assertFalse(TrustedContacts.build("e1", "Spouse", "98765 43210", emptySet(), emptyList()) is ContactResult.Ok)
    }
}
