package com.zyke.message.domain.phone.incall

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DemoInCallTest {
    private var clock = 10_000L
    private val demo = DemoInCall { clock }
    private val snap get() = demo.snapshot.value

    @Test fun anIncomingDemoRingsWithAMadeUpPerson() {
        demo.start(DemoScenario.INCOMING)
        val call = snap.primary!!
        assertEquals(CallState.Ringing, call.state)
        assertEquals(DemoInCall.DEMO_NAME, call.displayName)
        assertEquals(CallDirection.INCOMING, call.direction)
    }

    @Test fun anOngoingDemoIsAnswered() {
        demo.start(DemoScenario.ONGOING)
        assertEquals(CallState.Active, snap.primary?.state)
        assertEquals(10_000L, snap.primary?.connectedAt)
    }

    @Test fun answeringStartsTheTimerAndHangingUpEndsIt() {
        demo.start(DemoScenario.INCOMING)
        val id = snap.primary!!.id
        clock = 20_000L
        demo.answer(id)
        assertEquals(CallState.Active, snap.primary?.state)
        assertEquals(20_000L, snap.primary?.connectedAt)
        clock = 25_000L
        demo.hangUp(id)
        assertEquals(CallState.Disconnected(DisconnectReason.LOCAL), snap.primary?.state)
        assertEquals(25_000L, snap.primary?.endedAt)
        assertFalse(snap.hasLive)
    }

    @Test fun decliningEndsAsDeclinedWithOrWithoutAMessage() {
        demo.start(DemoScenario.INCOMING)
        demo.rejectWithMessage(snap.primary!!.id, "Later")
        assertEquals(CallState.Disconnected(DisconnectReason.REJECTED), snap.primary?.state)
        demo.start(DemoScenario.INCOMING)
        demo.reject(snap.primary!!.id)
        assertEquals(CallState.Disconnected(DisconnectReason.REJECTED), snap.primary?.state)
    }

    @Test fun holdAndResumeToggleTheState() {
        demo.start(DemoScenario.ONGOING)
        val id = snap.primary!!.id
        demo.hold(id)
        assertEquals(CallState.Holding, snap.primary?.state)
        demo.unhold(id)
        assertEquals(CallState.Active, snap.primary?.state)
    }

    @Test fun muteAndRouteChangeTheSound() {
        demo.start(DemoScenario.ONGOING)
        demo.setMuted(true)
        assertTrue(snap.audio.muted)
        demo.setAudioRoute(CallAudioRoute.Speaker)
        assertEquals(CallAudioRoute.Speaker, snap.audio.route)
        demo.setAudioRoute(CallAudioRoute.Wired)
        assertEquals(CallAudioRoute.Speaker, snap.audio.route)
    }

    @Test fun addCallBringsAWaitingCallInOnlyOnce() {
        demo.start(DemoScenario.ONGOING)
        demo.addCall()
        assertEquals(2, snap.calls.size)
        assertEquals(CallState.Ringing, snap.secondary?.state)
        assertEquals(snap.secondary?.id, InCallRules.waiting(snap.calls)?.id)
        demo.addCall()
        assertEquals(2, snap.calls.size)
    }

    @Test fun answeringTheWaitingCallHoldsTheFirstAndSwapBringsItBack() {
        demo.start(DemoScenario.ONGOING)
        val first = snap.primary!!.id
        demo.addCall()
        val second = snap.secondary!!.id
        demo.answer(second)
        assertEquals(second, snap.primary?.id)
        assertEquals(CallState.Holding, snap.secondary?.state)
        demo.swap(first)
        assertEquals(first, snap.primary?.id)
        assertEquals(CallState.Holding, snap.secondary?.state)
    }

    @Test fun mergeMakesAConferenceAndSplitTakesOneOut() {
        demo.start(DemoScenario.ONGOING)
        demo.addCall()
        demo.answer(snap.secondary!!.id)
        demo.merge(snap.primary!!.id)
        val conference = snap.primary!!
        assertTrue(conference.isConference)
        assertEquals(2, conference.childIds.size)
        assertEquals(1, snap.topLevel.size)
        val leaving = conference.childIds.first()
        demo.split(leaving)
        assertEquals(CallState.Holding, snap.calls.first { it.id == leaving }.state)
        assertNull(snap.calls.firstOrNull { it.isConference })
        assertEquals(2, snap.topLevel.size)
    }

    @Test fun mergeWithOneCallDoesNothingAndUnknownIdsAreIgnored() {
        demo.start(DemoScenario.ONGOING)
        demo.merge("x")
        assertEquals(1, snap.calls.size)
        demo.split("nope")
        demo.hangUp("nope")
        assertEquals(CallState.Active, snap.primary?.state)
    }

    @Test fun theNullObjectsAreInert() {
        NoCallController.answer("x")
        NoCallController.addCall()
        NoCallController.chooseAccount("x", "0")
        assertTrue(NoInCallRepository.snapshot.value.calls.isEmpty())
        assertFalse(NoDialerRole.isDefault() || NoDialerRole.isAvailable())
        assertTrue(NoDialerRole.callAlertsAllowed())
        AppInCall.install(demo, demo)
        assertTrue(AppInCall.repository === demo && AppInCall.controller === demo)
        AppInCall.install(NoInCallRepository, NoCallController)
    }

    @Test fun theNotificationSaysWhoAndWhat() {
        val call = CallInfo("1", "5550100", CallState.Ringing, CallDirection.INCOMING, displayName = "Asha")
        val text = InCallNotificationText.forCall(call, waiting = false)
        assertEquals("Asha", text.title)
        assertEquals("Incoming call", text.text)
        assertEquals("Call waiting", InCallNotificationText.forCall(call, waiting = true).text)
        assertEquals("On hold", InCallNotificationText.forCall(call.copy(state = CallState.Holding), false).text)
        assertEquals("Ongoing call", InCallNotificationText.forCall(call.copy(state = CallState.Active), false).text)
        assertEquals("Calling", InCallNotificationText.forCall(call.copy(state = CallState.Dialing), false).text)
        assertEquals(listOf("Answer", "Decline", "Hang up"), text.let { listOf(it.answerLabel, it.declineLabel, it.hangUpLabel) })
    }

    @Test fun theDefaultPhoneCopyMentionsTheSwitchBackAndEmergencies() {
        assertTrue("Emergency calls always work" in DefaultPhoneCopy.WHAT_CHANGES)
        assertTrue("Phone app" in DefaultPhoneCopy.SWITCH_BACK)
        assertTrue("call screening" in DefaultPhoneCopy.WHAT_YOU_LOSE)
        assertEquals("Make Zyke Phone my default", DefaultPhoneCopy.MAKE)
    }
}
