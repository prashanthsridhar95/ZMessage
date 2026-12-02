package com.zyke.message.domain.phone.incall

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * When the display goes dark because the phone is held to the ear. Pure, so the Android adapter only carries it out. The screen turns off only
 * while somebody is on the line (dialling or talking), the sound is in the earpiece (not the speaker, a Bluetooth device or a headset) and
 * nothing is open that the person is using (the in-call keypad, the sound list, the replies). A ringing call never turns the screen off, and
 * neither does a held or an ended one.
 */
object ProximityRules {
    fun shouldTurnScreenOff(state: CallState?, route: CallAudioRoute, overlaysOpen: Boolean): Boolean {
        val onTheLine = state == CallState.Dialing || state == CallState.Active
        return onTheLine && route == CallAudioRoute.Earpiece && !overlaysOpen
    }

    /** [shouldTurnScreenOff] for the front call of [snapshot] (false with no call). */
    fun shouldTurnScreenOff(snapshot: InCallSnapshot, overlaysOpen: Boolean): Boolean =
        shouldTurnScreenOff(snapshot.primary?.state, snapshot.audio.route, overlaysOpen)
}

/** The screen that goes dark near the ear. Implemented in `data/phone/incall` over the proximity wake lock; every call is safe to repeat. */
interface NearEarScreen {
    /** Turns the proximity screen-off on ([off] true) or releases it. Never throws. */
    fun set(off: Boolean)

    /** Releases whatever is held, for good: the call service is going away. */
    fun release()
}

object NoNearEarScreen : NearEarScreen {
    override fun set(off: Boolean) = Unit
    override fun release() = Unit
}

/**
 * True while a panel of the in-call screen is open over the call (the keypad, the sound list, ...): the proximity screen-off must let go then,
 * so the person can use the screen. Written by the in-call screen, read by the call service.
 */
object InCallOverlays {
    private val open = MutableStateFlow(false)
    val isOpen: StateFlow<Boolean> get() = open

    fun set(value: Boolean) {
        open.value = value
    }
}
