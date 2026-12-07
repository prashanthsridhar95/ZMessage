package com.zyke.message.domain.phone.incall

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CallInputTest {
    @Test fun quickRepliesAreShortAndStartWithTheCantTalkOne() {
        assertEquals("Can't talk now, call you later", QuickReplies.presets.first())
        assertTrue(QuickReplies.presets.size >= 4)
        assertTrue(QuickReplies.presets.all { it.length <= QuickReplies.MAX_LENGTH && it == it.trim() })
        assertEquals(QuickReplies.presets.size, QuickReplies.presets.toSet().size)
    }

    @Test fun aReplyIsTidiedAndCappedAndNothingIsNull() {
        assertEquals("a b c", QuickReplies.clean("  a   b\n c "))
        assertNull(QuickReplies.clean("   \n "))
        assertEquals(QuickReplies.MAX_LENGTH, QuickReplies.clean("x".repeat(500))?.length)
    }

    @Test fun onlyKeypadKeysAreValidDtmf() {
        "0123456789*#".forEach { assertTrue(Dtmf.isValid(it)) }
        "abcdAD+ -".forEach { assertFalse(Dtmf.isValid(it)) }
        assertEquals("12*#", Dtmf.sanitize("1a2 *-#"))
        assertEquals(Dtmf.MAX_LENGTH, Dtmf.sanitize("1".repeat(100)).length)
    }

    @Test fun typingAppendsValidKeysUntilTheLineIsFull() {
        assertEquals("12", Dtmf.append("1", '2'))
        assertEquals("1", Dtmf.append("1", 'x'))
        val full = "1".repeat(Dtmf.MAX_LENGTH)
        assertEquals(full, Dtmf.append(full, '2'))
    }

    @Test fun keysHaveLettersAndSpokenNames() {
        assertEquals("ABC", Dtmf.letters('2'))
        assertEquals("PQRS", Dtmf.letters('7'))
        assertEquals("", Dtmf.letters('1'))
        assertEquals("", Dtmf.letters('*'))
        assertEquals("star", Dtmf.spoken('*'))
        assertEquals("pound", Dtmf.spoken('#'))
        assertEquals("5", Dtmf.spoken('5'))
    }

    @Test fun routesHaveLabelsAndBluetoothUsesItsNameWhenKnown() {
        assertEquals("Phone", AudioRoutes.label(CallAudioRoute.Earpiece))
        assertEquals("Speaker", AudioRoutes.label(CallAudioRoute.Speaker))
        assertEquals("Wired headset", AudioRoutes.label(CallAudioRoute.Wired))
        assertEquals("Bluetooth", AudioRoutes.label(CallAudioRoute.Bluetooth()))
        assertEquals("Bluetooth", AudioRoutes.label(CallAudioRoute.Bluetooth(" ")))
        assertEquals("Car", AudioRoutes.label(CallAudioRoute.Bluetooth("Car")))
    }

    @Test fun onlyTheNamedDeviceTheSoundIsOnIsMarked() {
        assertTrue(AudioRoutes.isCurrent(CallAudioRoute.Bluetooth("Buds"), CallAudioRoute.Bluetooth("Buds")))
        assertFalse("two headsets are two rows, one checked", AudioRoutes.isCurrent(CallAudioRoute.Bluetooth("Car"), CallAudioRoute.Bluetooth("Buds")))
        assertTrue("without names any Bluetooth row is the current one", AudioRoutes.isCurrent(CallAudioRoute.Bluetooth(), CallAudioRoute.Bluetooth("Buds")))
        assertFalse(AudioRoutes.isCurrent(CallAudioRoute.Speaker, CallAudioRoute.Earpiece))
        assertTrue(AudioRoutes.isCurrent(CallAudioRoute.Speaker, CallAudioRoute.Speaker))
    }

    @Test fun twoBluetoothDevicesAreTheSameKindOfRoute() {
        assertTrue(AudioRoutes.sameKind(CallAudioRoute.Bluetooth("A"), CallAudioRoute.Bluetooth("B")))
        assertTrue(AudioRoutes.sameKind(CallAudioRoute.Speaker, CallAudioRoute.Speaker))
        assertFalse(AudioRoutes.sameKind(CallAudioRoute.Speaker, CallAudioRoute.Earpiece))
    }

    @Test fun theSpeakerButtonTogglesBetweenTheSpeakerAndTheBestQuietRoute() {
        val earpieceOnly = CallAudioState()
        assertEquals(CallAudioRoute.Speaker, AudioRoutes.toggleSpeaker(earpieceOnly))
        val speaking = earpieceOnly.copy(route = CallAudioRoute.Speaker)
        assertEquals(CallAudioRoute.Earpiece, AudioRoutes.toggleSpeaker(speaking))
        val bluetooth = CallAudioRoute.Bluetooth("Car")
        val withBluetooth = speaking.copy(available = listOf(CallAudioRoute.Earpiece, CallAudioRoute.Speaker, bluetooth, CallAudioRoute.Wired))
        assertEquals(bluetooth, AudioRoutes.toggleSpeaker(withBluetooth))
        val withWired = speaking.copy(available = listOf(CallAudioRoute.Speaker, CallAudioRoute.Wired))
        assertEquals(CallAudioRoute.Wired, AudioRoutes.toggleSpeaker(withWired))
        // Off the speaker never lands on a watch; known headphones come before a device that is not known.
        val watch = CallAudioRoute.Bluetooth("Pixel Watch 2")
        assertEquals(CallAudioRoute.Earpiece, AudioRoutes.toggleSpeaker(speaking.copy(available = listOf(CallAudioRoute.Earpiece, watch))))
        val headset = CallAudioRoute.Bluetooth("JBL", BluetoothKind.HEADSET)
        assertEquals(headset, AudioRoutes.bestQuiet(listOf(watch, bluetooth, headset)))
    }

    @Test fun aWatchIsToldFromHeadphonesByItsClass_orElseByItsName() {
        listOf("Galaxy Watch6 (3F2A)", "Pixel Watch 2", "Mi Band 8", "Fitbit Charge 6", "Amazfit GTR 4", "Garmin Forerunner 265").forEach {
            assertEquals(it, BluetoothKind.WATCH, BluetoothKinds.fromName(it))
        }
        listOf("Galaxy Buds2 Pro", "Pixel Buds Pro", "AirPods Pro", "Sony WH-1000XM5", "My Car", "Soundbar", null).forEach {
            assertEquals(it.toString(), BluetoothKind.OTHER, BluetoothKinds.fromName(it))
        }
        assertEquals(BluetoothKind.HEADSET, BluetoothKinds.fromClass(BluetoothKinds.MAJOR_AUDIO_VIDEO, "Watch speaker"))
        assertEquals(BluetoothKind.WATCH, BluetoothKinds.fromClass(BluetoothKinds.MAJOR_WEARABLE, "Buds"))
        assertEquals(BluetoothKind.WATCH, BluetoothKinds.fromClass(null, "Galaxy Watch"))
        assertTrue(AudioRoutes.onWatch(CallAudioRoute.Bluetooth("Galaxy Watch")))
        assertFalse(AudioRoutes.onWatch(CallAudioRoute.Earpiece))
    }

    @Test fun aChooserIsNeededOnlyWithMoreThanEarpieceAndSpeaker() {
        assertFalse(AudioRoutes.needsChooser(CallAudioState()))
        assertTrue(AudioRoutes.needsChooser(CallAudioState(available = listOf(CallAudioRoute.Earpiece, CallAudioRoute.Speaker, CallAudioRoute.Wired))))
    }
}
