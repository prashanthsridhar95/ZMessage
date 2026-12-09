package com.zyke.message.domain.phone.screening

import com.zyke.message.domain.phone.incall.CallDirection
import com.zyke.message.domain.phone.incall.CallInfo
import com.zyke.message.domain.phone.incall.CallState
import com.zyke.message.domain.phone.incall.NumberVerification
import org.junit.Assert.assertEquals
import org.junit.Test

class CallRiskTest {
    private fun call(network: String? = null, verification: NumberVerification = NumberVerification.UNKNOWN) = CallInfo(
        "c", "+919800000000", CallState.Ringing, CallDirection.INCOMING, networkName = network, numberVerification = verification
    )

    @Test fun theNetworksLabelInTheCallerNameIsRead() {
        assertEquals(RiskLevel.SPAM, CallRiskRules.ofNetwork(call("Suspected Spam"), saved = false).level)
        assertEquals(RiskLevel.SPAM, CallRiskRules.ofNetwork(call("Airtel Warning: SPAM"), saved = false).level)
        assertEquals(RiskLevel.SPAM, CallRiskRules.ofNetwork(call("Telemarketer"), saved = false).level)
        assertEquals(RiskLevel.SCAM, CallRiskRules.ofNetwork(call("Scam Likely"), saved = false).level)
        assertEquals(RiskLevel.NONE, CallRiskRules.ofNetwork(call("Rahul Sharma"), saved = false).level)
    }

    @Test fun aFailedVerificationIsACaution() {
        assertEquals(RiskLevel.CAUTION, CallRiskRules.ofNetwork(call(verification = NumberVerification.FAILED), saved = false).level)
        assertEquals(RiskLevel.NONE, CallRiskRules.ofNetwork(call(verification = NumberVerification.PASSED), saved = false).level)
    }

    @Test fun aSavedContactIsNotFlaggedByTheNetworkButIsByWhatTheySay() {
        assertEquals(RiskLevel.NONE, CallRiskRules.ofNetwork(call("Spam"), saved = true).level)
        val faked = CallRiskRules.of(call(), saved = true, listOf("Please share the OTP you received, it is urgent"))
        assertEquals(RiskLevel.SCAM, faked.level)
    }

    @Test fun aClassicScamIsCalledOutWithItsReason() {
        val risk = CallRiskRules.ofWords(
            listOf("This is the cyber crime police.", "A case has been filed against your number.", "Tell me the OTP you received now")
        )
        assertEquals(RiskLevel.SCAM, risk.level)
        assertEquals("Asks for a one-time code", risk.reason)
    }

    @Test fun digitalArrestAndRemoteAccessAreScamsOnTheirOwn() {
        assertEquals(RiskLevel.SCAM, CallRiskRules.ofWords(listOf("You are under digital arrest")).level)
        assertEquals(RiskLevel.SCAM, CallRiskRules.ofWords(listOf("Install AnyDesk so I can fix your account")).level)
    }

    @Test fun aBanksWarningIsNotAScam() {
        val risk = CallRiskRules.ofWords(listOf("Your card has been dispatched. Never share your OTP or PIN with anyone."))
        assertEquals(RiskLevel.NONE, risk.level)
    }

    @Test fun aSalesPitchIsSpam() {
        val risk = CallRiskRules.ofWords(listOf("You have a pre-approved personal loan", "it's a special offer for today"))
        assertEquals(RiskLevel.SPAM, risk.level)
    }

    @Test fun anOrdinaryCallIsNothing() {
        assertEquals(RiskLevel.NONE, CallRiskRules.ofWords(listOf("Hi, it's me, call me back when you're free")).level)
        assertEquals(RiskLevel.NONE, CallRiskRules.ofWords(emptyList()).level)
    }

    @Test fun theLouderOfNetworkAndWordsWins() {
        val risk = CallRiskRules.of(call("Suspected Spam"), saved = false, listOf("You are under digital arrest"))
        assertEquals(RiskLevel.SCAM, risk.level)
        assertEquals(RiskLevel.SPAM, CallRiskRules.of(call("Suspected Spam"), saved = false, emptyList()).level)
    }
}
