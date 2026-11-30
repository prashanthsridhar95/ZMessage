package com.zyke.message.domain.device

import com.zyke.message.domain.classification.MessageClassifier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CodeAlertsSystemTest {
    @Test
    fun theReceiverIsWantedWhenAnySwitchNeedsIt() {
        assertFalse(LiveReceiverPolicy.wanted(liveAlerts = false, codeSharing = false, spendPlaces = false))
        assertTrue(LiveReceiverPolicy.wanted(liveAlerts = true, codeSharing = false, spendPlaces = false))
        assertTrue(LiveReceiverPolicy.wanted(liveAlerts = false, codeSharing = true, spendPlaces = false))
        assertTrue(LiveReceiverPolicy.wanted(liveAlerts = false, codeSharing = false, spendPlaces = true))
    }

    @Test
    fun theCodeChannelIdIsTheOneAlertsAreAlreadyPostedOn() {
        assertEquals("otp_codes", CodeAlertChannels.CODE)
    }

    @Test
    fun withNothingInstalledNothingIsAllowedAndNothingHappens() {
        val facts = NoCodeAlertsSystem.facts(switchedOn = true, readingPaused = false)
        assertEquals(CodeAlertProblem.CANNOT_HEAR_TEXTS, CodeAlertHealth.problem(facts))
        NoCodeAlertsSystem.refreshReceiver()
        NoCodeAlertsSystem.ensureChannels()
        assertFalse(NoCodeAlertsSystem.postTest(MessageClassifier()))
    }

    @Test
    fun theHolderForwardsToWhatWasInstalled() {
        val calls = mutableListOf<String>()
        val fake = object : CodeAlertsSystem {
            override fun facts(switchedOn: Boolean, readingPaused: Boolean) =
                CodeAlertFacts(switchedOn, readingPaused, canHearTexts = true, notificationsAllowed = true, channelOff = false)
            override fun refreshReceiver() { calls += "refresh" }
            override fun ensureChannels() { calls += "channels" }
            override fun postTest(classifier: MessageClassifier): Boolean = true
        }
        AppCodeAlerts.install(fake)
        try {
            AppCodeAlerts.refreshReceiver()
            AppCodeAlerts.ensureChannels()
            assertEquals(listOf("refresh", "channels"), calls)
            assertEquals(null, CodeAlertHealth.problem(AppCodeAlerts.facts(switchedOn = true, readingPaused = false)))
        } finally {
            AppCodeAlerts.install(NoCodeAlertsSystem)
        }
    }
}
