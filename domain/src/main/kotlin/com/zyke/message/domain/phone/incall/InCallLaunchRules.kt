package com.zyke.message.domain.phone.incall

/**
 * What the call notifications should be after a change: an incoming one (a call that is ringing, with Answer and Decline) and an ongoing one
 * (the call being talked on, with Mute, Speaker and Hang up). Both null means nothing is posted. [incomingWaiting] is true when the ringing call is a second
 * call while another is in front.
 */
data class InCallNotificationPlan(
    val incoming: CallInfo? = null,
    val incomingWaiting: Boolean = false,
    val ongoing: CallInfo? = null,
    /** The sound while there is an [ongoing] call, so its Mute and Speaker buttons follow a change made anywhere. */
    val audio: CallAudioState? = null
)

/** When the in-call screen is brought up and what the notifications are, as pure rules so the service only carries them out. */
object InCallLaunchRules {
    /** The calls of [after] that were not there in [before]. */
    fun newCalls(before: InCallSnapshot, after: InCallSnapshot): List<CallInfo> {
        val known = before.calls.map { it.id }.toSet()
        return after.calls.filter { it.id !in known && it.parentId == null }
    }

    /** True when a call the person (or an app) just placed appeared: the screen opens itself so the call can be ended and muted at once. */
    fun opensForOutgoing(before: InCallSnapshot, after: InCallSnapshot): Boolean =
        newCalls(before, after).any { it.isLive && it.direction == CallDirection.OUTGOING }

    /** True when a call started ringing that was not before. The screen itself comes with the full-screen notification, not from here. */
    fun startedRinging(before: InCallSnapshot, after: InCallSnapshot): Boolean =
        newCalls(before, after).any { it.isRinging }

    /**
     * Where a call starts ([starting]: just after it was placed or answered, see [callBegins]): on connected headphones or earphones, else a
     * wired headset, else the earpiece ([AudioRoutes.bestQuiet]); never on the speaker the last call left on, and never on a watch. So the
     * sound is moved when it begins on the speaker, on a watch, or in the phone while named headphones are connected (an unnamed
     * "Bluetooth" could be the watch, so the phone's own choice stands then). Null when there is nothing to move. Only at the start: what
     * the person picks during the call is theirs.
     */
    fun startRoute(snapshot: InCallSnapshot, starting: Boolean): CallAudioRoute? {
        if (!starting || !snapshot.hasLive) return null
        val audio = snapshot.audio
        val best = AudioRoutes.bestQuiet(audio.available)
        val move = when {
            audio.route == CallAudioRoute.Speaker -> true
            AudioRoutes.onWatch(audio.route) -> true
            // Headphones are connected but the call began in the phone: it goes to the headphones.
            best is CallAudioRoute.Bluetooth && best.deviceName != null -> audio.route !is CallAudioRoute.Bluetooth
            else -> false
        }
        return best.takeIf { move && !AudioRoutes.isCurrent(it, audio.route) }
    }

    /**
     * A call begins: there was no call being dialled or talked on, and now there is (a call placed, or one answered). A ringing call is not
     * one yet, so where the sound goes is decided when it is answered, not while it rings.
     */
    fun callBegins(before: InCallSnapshot, snapshot: InCallSnapshot): Boolean = !before.hasStarted && snapshot.hasStarted

    private val InCallSnapshot.hasStarted: Boolean get() = calls.any { it.isLive && !it.isRinging }

    fun plan(snapshot: InCallSnapshot): InCallNotificationPlan {
        val front = snapshot.primary?.takeIf { it.isLive } ?: return InCallNotificationPlan()
        val behind = snapshot.secondary
        return if (front.isRinging) {
            val ongoing = behind?.takeIf { !it.isRinging }
            InCallNotificationPlan(incoming = front, ongoing = ongoing, audio = snapshot.audio.takeIf { ongoing != null })
        } else {
            InCallNotificationPlan(
                incoming = behind?.takeIf { it.isRinging }, incomingWaiting = behind?.isRinging == true,
                ongoing = front, audio = snapshot.audio
            )
        }
    }
}

/** The words of the intents between the call service, the call notifications and the in-call screen. Private to this app: nothing outside sends them. */
object InCallIntents {
    private const val PREFIX = "com.zyke.message.incall."

    const val ACTION_DECLINE = PREFIX + "DECLINE"
    const val ACTION_HANG_UP = PREFIX + "HANG_UP"

    /** The ongoing call notification's toggles: mute or unmute the microphone, and the speaker on or off ([AudioRoutes.toggleSpeaker]). */
    const val ACTION_MUTE = PREFIX + "MUTE"
    const val ACTION_SPEAKER = PREFIX + "SPEAKER"
    const val EXTRA_CALL_ID = PREFIX + "CALL_ID"

    /** On the screen's intent: answer this call as soon as the screen is up (the notification's Answer button). */
    const val EXTRA_ANSWER = PREFIX + "ANSWER"

    /** The notification's Transcribe: answer on the speaker and write down what the caller says (the screen opens to show it). */
    const val EXTRA_TRANSCRIBE = PREFIX + "TRANSCRIBE"

    /** On the screen's intent: a call was just placed to this number; show "Calling..." at once, before the phone reports the call. */
    const val EXTRA_DIALING = PREFIX + "DIALING"

    /** On the screen's intent: run the made-up call of "Test the call screen"; it touches no call. */
    const val EXTRA_DEMO = PREFIX + "DEMO"
}
