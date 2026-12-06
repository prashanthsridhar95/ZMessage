package com.zyke.message.domain.phone.incall

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InCallLaunchRulesTest {
    private fun call(id: String, state: CallState, direction: CallDirection = CallDirection.OUTGOING, started: Long = 1L) =
        CallInfo(id, "5550100", state, direction, startedAt = started)

    private fun snap(vararg calls: CallInfo) = InCallSnapshot(calls.toList())

    @Test fun aNewOutgoingCallOpensTheScreenButAnIncomingOneDoesNot() {
        val before = InCallSnapshot()
        assertTrue(InCallLaunchRules.opensForOutgoing(before, snap(call("a", CallState.Dialing))))
        assertFalse(InCallLaunchRules.opensForOutgoing(before, snap(call("a", CallState.Ringing, CallDirection.INCOMING))))
        val same = snap(call("a", CallState.Dialing))
        assertFalse(InCallLaunchRules.opensForOutgoing(same, same))
    }

    @Test fun anEndedNewCallDoesNotOpenTheScreen() {
        val ended = call("a", CallState.Disconnected(DisconnectReason.REMOTE))
        assertFalse(InCallLaunchRules.opensForOutgoing(InCallSnapshot(), snap(ended)))
    }

    @Test fun aNewRingingCallIsNoticedOnce() {
        val ringing = call("a", CallState.Ringing, CallDirection.INCOMING)
        assertTrue(InCallLaunchRules.startedRinging(InCallSnapshot(), snap(ringing)))
        assertFalse(InCallLaunchRules.startedRinging(snap(ringing), snap(ringing)))
        assertEquals(listOf("a"), InCallLaunchRules.newCalls(InCallSnapshot(), snap(ringing)).map { it.id })
    }

    @Test fun aRingingCallIsTheIncomingNotification() {
        val ringing = call("a", CallState.Ringing, CallDirection.INCOMING)
        val plan = InCallLaunchRules.plan(snap(ringing))
        assertEquals("a", plan.incoming?.id)
        assertFalse(plan.incomingWaiting)
        assertNull(plan.ongoing)
    }

    @Test fun aTalkingCallIsTheOngoingNotificationAndAWaitingOneIsIncoming() {
        val talking = call("a", CallState.Active)
        val waiting = call("b", CallState.Ringing, CallDirection.INCOMING, started = 5L)
        val plan = InCallLaunchRules.plan(snap(talking, waiting))
        assertEquals("a", plan.ongoing?.id)
        assertEquals("b", plan.incoming?.id)
        assertTrue(plan.incomingWaiting)
    }

    @Test fun aRingingCallWithAHeldOneKeepsBothNotifications() {
        val plan = InCallLaunchRules.plan(snap(call("held", CallState.Holding), call("ring", CallState.Ringing, CallDirection.INCOMING)))
        assertEquals("ring", plan.incoming?.id)
        assertEquals("held", plan.ongoing?.id)
    }

    @Test fun theOngoingCallCarriesTheSoundSoMuteAndSpeakerFollowIt() {
        val audio = CallAudioState(route = CallAudioRoute.Speaker, muted = true)
        val plan = InCallLaunchRules.plan(InCallSnapshot(listOf(call("a", CallState.Active)), audio))
        assertEquals(audio, plan.audio)
        // A change of sound is a change of plan, so the notification is posted again with the new buttons.
        assertTrue(plan != InCallLaunchRules.plan(InCallSnapshot(listOf(call("a", CallState.Active)), audio.copy(muted = false))))
        assertNull(InCallLaunchRules.plan(InCallSnapshot(listOf(call("r", CallState.Ringing, CallDirection.INCOMING)), audio)).audio)
    }

    @Test fun theSpeakerButtonTurnsTheSpeakerOnOrBackToTheBestQuietRoute() {
        val bt = CallAudioRoute.Bluetooth("Buds")
        assertEquals(CallAudioRoute.Speaker, AudioRoutes.toggleSpeaker(CallAudioState(route = CallAudioRoute.Earpiece)))
        val onBluetooth = CallAudioState(route = bt, available = listOf(bt, CallAudioRoute.Speaker))
        assertEquals(CallAudioRoute.Speaker, AudioRoutes.toggleSpeaker(onBluetooth))
        val onSpeaker = CallAudioState(CallAudioRoute.Speaker, listOf(CallAudioRoute.Earpiece, CallAudioRoute.Speaker, bt))
        assertEquals(bt, AudioRoutes.toggleSpeaker(onSpeaker))
        assertEquals(CallAudioRoute.Earpiece, AudioRoutes.toggleSpeaker(CallAudioState(CallAudioRoute.Speaker)))
        assertEquals("Unmute", InCallNotificationText.muteLabel(true))
        assertEquals("Speaker off", InCallNotificationText.speakerLabel(true))
    }

    @Test fun aCallAlwaysStartsInTheEarpieceOrTheConnectedDevice_neverOnTheLastCallsSpeaker() {
        val live = listOf(call("a", CallState.Dialing))
        val leftOn = CallAudioState(CallAudioRoute.Speaker)
        assertEquals(CallAudioRoute.Earpiece, InCallLaunchRules.startRoute(InCallSnapshot(live, leftOn), starting = true))
        val bt = CallAudioRoute.Bluetooth("Watch")
        val withWatch = CallAudioState(CallAudioRoute.Speaker, listOf(CallAudioRoute.Earpiece, CallAudioRoute.Speaker, bt))
        assertEquals(bt, InCallLaunchRules.startRoute(InCallSnapshot(live, withWatch), starting = true))
        // Turned on by the person during the call, or already in the earpiece: left alone.
        assertNull(InCallLaunchRules.startRoute(InCallSnapshot(live, leftOn), starting = false))
        assertNull(InCallLaunchRules.startRoute(InCallSnapshot(live, CallAudioState()), starting = true))
        assertNull(InCallLaunchRules.startRoute(InCallSnapshot(emptyList(), leftOn), starting = true))
    }

    @Test fun nothingLiveMeansNoNotification() {
        assertEquals(InCallNotificationPlan(), InCallLaunchRules.plan(InCallSnapshot()))
        assertEquals(InCallNotificationPlan(), InCallLaunchRules.plan(snap(call("a", CallState.Disconnected(DisconnectReason.LOCAL)))))
    }

    @Test fun conferenceMembersNeverOpenOrNotifyOnTheirOwn() {
        val member = call("m", CallState.Active).copy(parentId = "c")
        assertTrue(InCallLaunchRules.newCalls(InCallSnapshot(), snap(member)).isEmpty())
    }
}

class InCallIntentsTest {
    @Test fun theWordsAreOurOwnAndDistinct() {
        val words = listOf(
            InCallIntents.ACTION_DECLINE, InCallIntents.ACTION_HANG_UP, InCallIntents.ACTION_MUTE, InCallIntents.ACTION_SPEAKER,
            InCallIntents.EXTRA_CALL_ID,
            InCallIntents.EXTRA_ANSWER, InCallIntents.EXTRA_DEMO
        )
        assertEquals(words.size, words.toSet().size)
        assertTrue(words.all { it.startsWith("com.zyke.message.incall.") })
    }
}
