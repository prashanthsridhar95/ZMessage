package com.zyke.message.domain.phone.recording

import org.junit.Assert.assertEquals
import org.junit.Test

class PlaybackSpeedsTest {
    @Test fun speedsStepAndWrap() {
        assertEquals(1.25f, PlaybackSpeeds.next(1f))
        assertEquals(1f, PlaybackSpeeds.next(0.75f))
        assertEquals(1f, PlaybackSpeeds.next(3f))
    }

    @Test fun labelsAreShort() {
        assertEquals("1x", PlaybackSpeeds.label(1f))
        assertEquals("1.5x", PlaybackSpeeds.label(1.5f))
        assertEquals("0.75x", PlaybackSpeeds.label(0.75f))
        assertEquals("2x", PlaybackSpeeds.label(2f))
    }

    @Test fun fractionIsClamped() {
        assertEquals(0f, PlaybackState().fraction)
        assertEquals(0.5f, PlaybackState(positionMs = 500L, durationMs = 1000L).fraction)
        assertEquals(1f, PlaybackState(positionMs = 2000L, durationMs = 1000L).fraction)
        NoRecordingPlayer.play("a", "b")
        AppRecordingPlayers.create().release()
    }
}
