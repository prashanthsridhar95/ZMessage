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

    @Test fun aCallStartsOnHeadphonesOrInTheEarpiece_neverOnTheLastCallsSpeakerNorOnAWatch() {
        val live = listOf(call("a", CallState.Dialing))
        val leftOn = CallAudioState(CallAudioRoute.Speaker)
        assertEquals(CallAudioRoute.Earpiece, InCallLaunchRules.startRoute(InCallSnapshot(live, leftOn), starting = true))
        val buds = CallAudioRoute.Bluetooth("Galaxy Buds2 Pro")
        val watch = CallAudioRoute.Bluetooth("Galaxy Watch6 (3F2A)")
        assertEquals(BluetoothKind.WATCH, watch.kind)
        val both = listOf(CallAudioRoute.Earpiece, CallAudioRoute.Speaker, watch, buds)
        // Left on the speaker, or put on the watch by the phone: to the headphones.
        assertEquals(buds, InCallLaunchRules.startRoute(InCallSnapshot(live, CallAudioState(CallAudioRoute.Speaker, both)), starting = true))
        assertEquals(buds, InCallLaunchRules.startRoute(InCallSnapshot(live, CallAudioState(watch, both)), starting = true))
        // Begun in the phone while headphones are connected: to the headphones.
        assertEquals(buds, InCallLaunchRules.startRoute(InCallSnapshot(live, CallAudioState(CallAudioRoute.Earpiece, both)), starting = true))
        assertNull(InCallLaunchRules.startRoute(InCallSnapshot(live, CallAudioState(buds, both)), starting = true))
        // Only a watch: the call stays in (or comes back to) the phone.
        val watchOnly = listOf(CallAudioRoute.Earpiece, CallAudioRoute.Speaker, watch)
        assertEquals(CallAudioRoute.Earpiece, InCallLaunchRules.startRoute(InCallSnapshot(live, CallAudioState(watch, watchOnly)), starting = true))
        assertNull(InCallLaunchRules.startRoute(InCallSnapshot(live, CallAudioState(CallAudioRoute.Earpiece, watchOnly)), starting = true))
        // An unnamed "Bluetooth" may be the watch: the phone's own choice stands.
        val unnamed = listOf(CallAudioRoute.Earpiece, CallAudioRoute.Speaker, CallAudioRoute.Bluetooth())
        assertNull(InCallLaunchRules.startRoute(InCallSnapshot(live, CallAudioState(CallAudioRoute.Earpiece, unnamed)), starting = true))
        // What the person picks during the call is theirs.
        assertNull(InCallLaunchRules.startRoute(InCallSnapshot(live, leftOn), starting = false))
        assertNull(InCallLaunchRules.startRoute(InCallSnapshot(live, CallAudioState()), starting = true))
        assertNull(InCallLaunchRules.startRoute(InCallSnapshot(emptyList(), leftOn), starting = true))
    }

    @Test fun aCallBeginsWhenPlacedOrAnswered_notWhileItRings() {
        val ringing = snap(call("r", CallState.Ringing, CallDirection.INCOMING))
        assertFalse(InCallLaunchRules.callBegins(InCallSnapshot(), ringing))
        assertTrue(InCallLaunchRules.callBegins(ringing, snap(call("r", CallState.Active, CallDirection.INCOMING))))
        assertTrue(InCallLaunchRules.callBegins(InCallSnapshot(), snap(call("a", CallState.Dialing))))
        assertFalse(InCallLaunchRules.callBegins(snap(call("a", CallState.Active)), snap(call("a", CallState.Active))))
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
            InCallIntents.EXTRA_ANSWER, InCallIntents.EXTRA_DEMO, InCallIntents.EXTRA_TRANSCRIBE
        )
        assertEquals(words.size, words.toSet().size)
        assertTrue(words.all { it.startsWith("com.zyke.message.incall.") })
    }
}
