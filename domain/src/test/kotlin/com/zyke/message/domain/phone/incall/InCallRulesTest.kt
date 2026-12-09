package com.zyke.message.domain.phone.incall

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InCallRulesTest {
    private fun call(
        id: String,
        state: CallState,
        started: Long = 1_000L,
        parent: String? = null,
        ended: Long = 0L,
        direction: CallDirection = CallDirection.OUTGOING,
        number: String = "+15550100"
    ) = CallInfo(id, number, state, direction, startedAt = started, endedAt = ended, parentId = parent)

    private fun snap(vararg calls: CallInfo) = InCallSnapshot(calls.toList())

    @Test fun anActiveCallLeadsAndARingingOneIsOnlyWaiting() {
        val talking = call("a", CallState.Active)
        val ringing = call("b", CallState.Ringing, started = 2_000L, direction = CallDirection.INCOMING)
        val snapshot = snap(talking, ringing)
        assertEquals("a", snapshot.primary?.id)
        assertEquals("b", snapshot.secondary?.id)
        assertEquals("b", InCallRules.waiting(snapshot.calls)?.id)
    }

    @Test fun aRingingCallBeatsAHeldOne() {
        val snapshot = snap(call("held", CallState.Holding), call("ring", CallState.Ringing, direction = CallDirection.INCOMING))
        assertEquals("ring", snapshot.primary?.id)
        assertEquals("held", snapshot.secondary?.id)
        assertNull(InCallRules.waiting(snapshot.calls))
    }

    @Test fun aDiallingCallLeadsTheHeldOneBehindIt() {
        val snapshot = snap(call("held", CallState.Holding), call("dial", CallState.Dialing, started = 5_000L))
        assertEquals("dial", snapshot.primary?.id)
        assertEquals("held", snapshot.secondary?.id)
    }

    @Test fun theNewestOfEquallyActiveCallsLeads() {
        val snapshot = snap(call("old", CallState.Active, started = 1L), call("new", CallState.Dialing, started = 9L))
        assertEquals("new", snapshot.primary?.id)
    }

    @Test fun conferenceMembersNeverLeadAndTheConferenceIsOneCall() {
        val conference = CallInfo("c", "", CallState.Active, CallDirection.OUTGOING, isConference = true, childIds = listOf("m1", "m2"))
        val m1 = call("m1", CallState.Active, parent = "c")
        val m2 = call("m2", CallState.Active, parent = "c")
        val snapshot = snap(m1, m2, conference)
        assertEquals("c", snapshot.primary?.id)
        assertNull(snapshot.secondary)
        assertEquals(listOf("m1", "m2"), snapshot.membersOf(conference).map { it.id })
        assertEquals(1, snapshot.topLevel.size)
    }

    @Test fun withNothingLiveTheCallThatEndedLastIsShown() {
        val first = call("a", CallState.Disconnected(DisconnectReason.LOCAL), ended = 10L)
        val second = call("b", CallState.Disconnected(DisconnectReason.REMOTE), ended = 20L)
        val snapshot = snap(first, second)
        assertEquals("b", snapshot.primary?.id)
        assertNull(snapshot.secondary)
        assertFalse(InCallRules.showsScreen(snapshot))
    }

    @Test fun anEndedCallNeverHidesALiveOne() {
        val snapshot = snap(call("gone", CallState.Disconnected(DisconnectReason.REMOTE), ended = 5L), call("live", CallState.Holding))
        assertEquals("live", snapshot.primary?.id)
        assertNull(snapshot.secondary)
        assertTrue(InCallRules.showsScreen(snapshot))
    }

    @Test fun noCallsMeansNoPrimaryAndNoScreen() {
        assertNull(InCallSnapshot().primary)
        assertFalse(InCallRules.showsScreen(InCallSnapshot()))
    }

    @Test fun eachStateMapsToItsScreen() {
        assertEquals(CallPhase.INCOMING, InCallRules.phase(call("a", CallState.Ringing)))
        assertEquals(CallPhase.DIALING, InCallRules.phase(call("a", CallState.Dialing)))
        assertEquals(CallPhase.ONGOING, InCallRules.phase(call("a", CallState.Active)))
        assertEquals(CallPhase.ONGOING, InCallRules.phase(call("a", CallState.Holding)))
        assertEquals(CallPhase.ONGOING, InCallRules.phase(call("a", CallState.Disconnecting)))
        assertEquals(CallPhase.ENDED, InCallRules.phase(call("a", CallState.Disconnected(DisconnectReason.LOCAL))))
    }

    @Test fun aRingingCallOffersAnswerDeclineMessageAndSilence() {
        val ringing = call("a", CallState.Ringing, direction = CallDirection.INCOMING)
        val actions = InCallRules.actions(ringing, snap(ringing))
        assertEquals(CallActions(answer = true, decline = true, declineWithMessage = true, silence = true), actions)
    }

    @Test fun aSilencedRingerOffersNoSilence() {
        val ringing = call("a", CallState.Ringing, direction = CallDirection.INCOMING)
        val actions = InCallRules.actions(ringing, snap(ringing).copy(ringerSilenced = true))
        assertEquals(false, actions.silence)
        assertEquals(true, actions.answer)
    }

    @Test fun aWithheldNumberCannotBeAnsweredWithAMessage() {
        val ringing = call("a", CallState.Ringing, direction = CallDirection.INCOMING, number = "")
        assertFalse(InCallRules.actions(ringing, snap(ringing)).declineWithMessage)
    }

    @Test fun aDiallingCallOffersEndMuteAndAudioOnly() {
        val dialing = call("a", CallState.Dialing)
        assertEquals(CallActions(end = true, mute = true, audio = true), InCallRules.actions(dialing, snap(dialing)))
    }

    @Test fun aCallWaitingForASimOffersTheChoiceAndOnlyEnd() {
        val choices = listOf(CallAccount("0", "SIM 1"), CallAccount("1", "SIM 2"))
        val waiting = call("a", CallState.Dialing).copy(selectingAccount = true, accountChoices = choices)
        assertEquals(CallActions(end = true, chooseAccount = true), InCallRules.actions(waiting, snap(waiting)))
        val unknown = waiting.copy(accountChoices = emptyList())
        assertEquals(CallActions(end = true), InCallRules.actions(unknown, snap(unknown)))
    }

    @Test fun anActiveCallOffersWhatThePhoneAllows() {
        val talking = call("a", CallState.Active).copy(canHold = true)
        val actions = InCallRules.actions(talking, snap(talking))
        assertTrue(actions.end && actions.hold && actions.mute && actions.keypad && actions.audio && actions.addCall)
        assertFalse(actions.merge || actions.swap || actions.manage || actions.resume)
        val noHold = InCallRules.actions(talking.copy(canHold = false, canMute = false), snap(talking))
        assertFalse(noHold.hold || noHold.mute)
    }

    @Test fun addCallIsOfferedOnlyWithNoSecondCall() {
        val talking = call("a", CallState.Active)
        val held = call("b", CallState.Holding)
        assertFalse(InCallRules.actions(talking, snap(talking, held)).addCall)
    }

    @Test fun aHeldCallBehindOffersSwapAndAMergeableOneOffersMerge() {
        val talking = call("a", CallState.Active)
        val held = call("b", CallState.Holding).copy(canMerge = true)
        val actions = InCallRules.actions(talking, snap(talking, held))
        assertTrue(actions.swap && actions.merge)
        assertEquals("b", InCallRules.swapTarget(snap(talking, held))?.id)
        assertEquals("b", InCallRules.mergeTarget(snap(talking, held))?.id)
    }

    @Test fun aConferenceThatCanSwapOrMergeIsItsOwnTarget() {
        val conference = CallInfo(
            "c", "", CallState.Active, CallDirection.OUTGOING, isConference = true, canSwap = true, canMerge = true, childIds = listOf("x", "y")
        )
        val snapshot = snap(conference)
        val actions = InCallRules.actions(conference, snapshot)
        assertTrue(actions.manage && actions.swap && actions.merge)
        assertEquals("c", InCallRules.swapTarget(snapshot)?.id)
        assertEquals("c", InCallRules.mergeTarget(snapshot)?.id)
        assertFalse(actions.addCall)
    }

    @Test fun aHeldCallOffersResumeAndEndOnly() {
        val held = call("a", CallState.Holding)
        assertEquals(CallActions(end = true, resume = true, audio = true), InCallRules.actions(held, snap(held)))
    }

    @Test fun endingAndEndedCallsOfferNothing() {
        val ending = call("a", CallState.Disconnecting)
        val ended = call("b", CallState.Disconnected(DisconnectReason.LOCAL))
        assertEquals(CallActions(), InCallRules.actions(ending, snap(ending)))
        assertEquals(CallActions(), InCallRules.actions(ended, snap(ended)))
    }

    @Test fun swapAndMergeTargetsAreNullWithNothingToSwapOrMerge() {
        val talking = call("a", CallState.Active)
        assertNull(InCallRules.swapTarget(snap(talking)))
        assertNull(InCallRules.mergeTarget(snap(talking)))
        assertNull(InCallRules.swapTarget(InCallSnapshot()))
        assertNull(InCallRules.mergeTarget(InCallSnapshot()))
    }
}
