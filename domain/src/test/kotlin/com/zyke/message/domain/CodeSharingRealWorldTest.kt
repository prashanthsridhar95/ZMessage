package com.zyke.message.domain

import com.zyke.message.domain.classification.MessageClassifier
import com.zyke.message.domain.model.SmsMessage
import com.zyke.message.domain.sharing.CodeForwarding
import com.zyke.message.domain.sharing.CodeSharing
import com.zyke.message.domain.sharing.CodeSharingRules
import com.zyke.message.domain.sharing.ShareSources
import com.zyke.message.domain.sharing.TrustedContact
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Login codes as real services word them. Once the person chose the sender (from a code it sent them, as the picker and the
 * message page do), every one of these must go out with the right code; none of them is about money.
 */
class CodeSharingRealWorldTest {
    private val zone = ZoneId.of("Asia/Kolkata")
    private val classifier = MessageClassifier()
    private val now = 1_800_000_000_000L

    private data class Sample(val sender: String, val body: String, val code: String)

    private val samples = listOf(
        Sample("VM-SWIGGY-S", "Your OTP for Swiggy login is 482913. Do not share it with anyone. -Swiggy", "482913"),
        Sample("JD-ZOMATO-S", "123456 is your Zomato OTP. Do not share it with anyone. -Zomato", "123456"),
        Sample("AD-UBERIN-S", "Your Uber code is 4821. Never share this code. Reply STOP ALL to +918039510106 to unsubscribe.", "4821"),
        Sample("VM-GOOGLE-S", "G-482913 is your Google verification code.", "482913"),
        Sample("JM-WHATSP-S", "Your WhatsApp code: 482-913\n\nDon't share this code with others\n4sgLq1p5sV6", "482913"),
        Sample("VK-INSTGM-S", "482913 is your Instagram code. Don't share it.", "482913"),
        Sample("AX-FLPKRT-S", "Your Flipkart login OTP is 482913. Do not share it with anyone.", "482913"),
        Sample("VM-OLACAB-S", "482913 is your OTP to login to Ola. Ola never asks for your OTP.", "482913"),
        Sample("VM-MYNTRA-S", "482913 is your OTP for Myntra login. Valid for 10 mins. Do not share it with anyone.", "482913"),
        Sample("CP-ZEPTON-S", "Your Zepto OTP is 4829. Do not share it with anyone.", "4829"),
        Sample("VM-BMSHOW-S", "482913 is your OTP for BookMyShow. Valid for 15 min. Do not share it with anyone.", "482913"),
        Sample("VM-LNKDIN-S", "Your LinkedIn verification code is 482913.", "482913"),
        Sample("VK-FBOOKS-S", "482913 is your Facebook confirmation code", "482913"),
        Sample("AX-TELEGR-S", "Telegram code: 48291\n\nYou can also tap on this link to log in:", "48291"),
        Sample("VM-MSFTIN-S", "Use 4829131 as Microsoft account security code", "4829131"),
        Sample("JD-BLNKIT-S", "482913 is your Blinkit login OTP. Do not share this with anyone.", "482913"),
        Sample("+447700900123", "Your verification code is 482913", "482913"),
        Sample("VM-NFLXIN-S", "Netflix: Your sign-in code is 4829. Don't share it.", "4829"),
        Sample("VM-ZEE5IN-S", "<#> 829104 is your ZEE5 OTP to login. Valid for 5 minutes. HkLp0q9wXyZ", "829104"),
        Sample("VM-APPLE-S", "Your Apple Account code is: 482913. Don't share it with anyone.", "482913"),
        Sample("JX-DREAM11-S", "482913 is the OTP to verify your mobile number on Dream11. Do not share this OTP with anyone.", "482913"),
        Sample("VM-NYKAA-S", "Use OTP 482913 to log in to your Nykaa account. Do not share it with anyone.", "482913"),
        Sample("VM-AJIOIN-S", "482913 is your one time password to login to AJIO. Don't share it with anyone.", "482913"),
        Sample("BW-RAPIDO-S", "482913 is your Rapido login OTP. Please don't share it with anyone.", "482913"),
        Sample("VM-SPOTFY-S", "Your Spotify code is 482913", "482913"),
        Sample("AD-TRUECL-S", "482913 is your Truecaller verification code", "482913"),
        Sample("VM-AMAZON-S", "482913 is your Amazon OTP. Do not share it with anyone.", "482913"),
        Sample("JD-CLRTRP-S", "Your Cleartrip login OTP is 482913. Valid for 10 minutes.", "482913"),
        Sample("VM-SNAPCH-S", "Snapchat code: 482913. Happy Snapping!", "482913"),
        Sample("VM-DISCRD-S", "Your Discord security code is 482913.", "482913")
    )

    @Test fun everyChosenSenderForwardsItsCode() {
        val problems = samples.mapNotNull { s ->
            val message = classifier.classify(SmsMessage(1, s.sender, s.body, now - 5_000L, isRead = false))
            val source = ShareSources.custom(s.sender, "") ?: return@mapNotNull "${s.sender}: cannot be chosen"
            val person = TrustedContact("c1", "Sister", "+919876543210", setOf(source.id))
            val rules = CodeSharingRules(enabled = true, contacts = listOf(person), sources = listOf(source))
            val review = CodeSharing.review(message, rules, now, zone = zone)
            val share = review.decision.shares.singleOrNull()
            when {
                share == null -> "${s.sender}: ${review.decision.reasons} (${message.content::class.simpleName})"
                !share.text.contains(" code ${s.code} ") -> "${s.sender}: wrong code in \"${share.text}\""
                else -> null
            }
        }
        assertTrue(problems.joinToString("\n", prefix = "${problems.size} of ${samples.size} not forwarded:\n"), problems.isEmpty())
    }

    @Test fun aSenderChosenFromItsLastCodeMatchesItsOtherHeaders() {
        // The same company texts from "VM-SWIGGY-S" today and "JD-SWIGGY-T" tomorrow: one source.
        val source = ShareSources.custom("VM-SWIGGY-S", "")!!
        assertEquals(source.key, ShareSources.key("JD-SWIGGY-T"))
        assertEquals(source.key, ShareSources.key("AX-SWIGGY"))
    }

    // ---- the message page

    private fun msg(sender: String, body: String) = classifier.classify(SmsMessage(1, sender, body, now - 86_400_000L, isRead = false))

    @Test fun anOldCodeOnItsPageCanStillChooseItsSender() {
        val choice = CodeForwarding.of(msg("VM-SWIGGY-S", samples[0].body), CodeSharingRules())
        assertTrue(choice.canForward)
        assertEquals("c:SWIGGY", choice.source!!.id)
    }

    @Test fun aBankCodeOnItsPageSaysItCannotBeForwarded() {
        val choice = CodeForwarding.of(
            msg("AX-HDFCBK-S", "123456 is the OTP for txn of Rs.1,500.00 at AMAZON on card ending 4321. Do not share it."),
            CodeSharingRules()
        )
        assertTrue(!choice.canForward)
        assertEquals(ShareSources.BLOCKED_REASON, choice.blocked)
    }

    @Test fun aBuiltInServiceKeepsItsOwnId() {
        val netflix = msg("VM-NFLXIN-S", "482913 is your Netflix verification code. Do not share it with anyone.")
        val choice = CodeForwarding.of(netflix, CodeSharingRules())
        assertEquals("netflix", choice.source!!.id)
    }

    @Test fun choosingFromThePageIsOneStepAndUndoable() {
        val source = ShareSources.custom("VM-SWIGGY-S", "Swiggy")!!
        val a = TrustedContact("a", "A", "+919876543210", setOf("netflix"))
        val b = TrustedContact("b", "B", "+919812345678", setOf("netflix"))
        var rules = CodeSharingRules(enabled = true, contacts = listOf(a, b))
        rules = ShareSources.setFor(rules, source, "a", true)
        rules = ShareSources.setFor(rules, source, "b", true)
        assertEquals(listOf(true, true), CodeForwarding.people(rules, source).map { it.second })
        assertEquals(1, rules.sources.size)
        rules = ShareSources.setFor(rules, source, "a", false)
        assertEquals(setOf("netflix"), rules.contacts.first { it.id == "a" }.services)
        assertEquals(setOf("netflix", source.id), rules.contacts.first { it.id == "b" }.services)
    }

    @Test fun aPhoneNumberSenderIsOneSourceHoweverItIsWritten() {
        val source = ShareSources.custom("+919876501234", "")!!
        for (sender in listOf("919876501234", "09876501234", "9876501234")) {
            assertTrue(sender, ShareSources.sameKey(source.key, ShareSources.key(sender)))
        }
        assertTrue(ShareSources.sameKey("#919876501234", ShareSources.key("9876501234")))
    }
}
