package com.zyke.message.domain.phone.incall

/** The messages offered when a call is declined with a text. The text goes out through Android's own decline-with-message, never through Zyke. */
object QuickReplies {
    const val MAX_LENGTH = 160

    val presets: List<String> = listOf(
        "Can't talk now, call you later",
        "I'll call you back",
        "I'm in a meeting",
        "Sorry, I'm driving. I'll call you soon",
        "Can you text me instead?"
    )

    /** [text] tidied for sending (spaces collapsed, at most [MAX_LENGTH] characters), or null when nothing is left. */
    fun clean(text: String): String? =
        text.trim().replace(Regex("\\s+"), " ").take(MAX_LENGTH).trim().ifEmpty { null }
}

/** The keys of the in-call keypad and what has been typed on it. */
object Dtmf {
    const val MAX_LENGTH = 32
    const val KEYS = "123456789*0#"

    /** The keys' letters, shown under the digits like a phone's own pad. */
    fun letters(key: Char): String = when (key) {
        '2' -> "ABC"
        '3' -> "DEF"
        '4' -> "GHI"
        '5' -> "JKL"
        '6' -> "MNO"
        '7' -> "PQRS"
        '8' -> "TUV"
        '9' -> "WXYZ"
        '0' -> "+"
        else -> ""
    }

    fun isValid(key: Char): Boolean = key in KEYS

    /** Only the keys a call can send, in order, at most [MAX_LENGTH]. */
    fun sanitize(text: String): String = text.filter { isValid(it) }.take(MAX_LENGTH)

    /** [typed] with [key] added; unchanged when the key is not one a call can send or the line is full. */
    fun append(typed: String, key: Char): String =
        if (isValid(key) && typed.length < MAX_LENGTH) typed + key else typed

    /** What a screen reader says for a key. */
    fun spoken(key: Char): String = when (key) {
        '*' -> "star"
        '#' -> "pound"
        else -> key.toString()
    }
}

/** The ways to choose where the sound goes. */
object AudioRoutes {
    fun label(route: CallAudioRoute): String = when (route) {
        CallAudioRoute.Earpiece -> "Phone"
        CallAudioRoute.Speaker -> "Speaker"
        CallAudioRoute.Wired -> "Wired headset"
        is CallAudioRoute.Bluetooth -> route.deviceName?.trim()?.takeIf { it.isNotEmpty() } ?: "Bluetooth"
    }

    /** Whether two routes are the same kind of route (two Bluetooth devices are, for the button's glyph and the speaker toggle). */
    fun sameKind(a: CallAudioRoute, b: CallAudioRoute): Boolean =
        a == b || (a is CallAudioRoute.Bluetooth && b is CallAudioRoute.Bluetooth)

    /**
     * Whether [route] is where the sound is now, for the mark in the sound panel: the same device when both Bluetooth outputs are named
     * (two headsets are two rows, only one checked), any Bluetooth output when either has no name.
     */
    fun isCurrent(route: CallAudioRoute, current: CallAudioRoute): Boolean =
        if (route is CallAudioRoute.Bluetooth && current is CallAudioRoute.Bluetooth) {
            route.deviceName == null || current.deviceName == null || route.deviceName == current.deviceName
        } else {
            route == current
        }

    /**
     * The best place for the sound that is not the speaker: Bluetooth headphones (or earphones, a car), then a wired headset, then the
     * earpiece. Never a watch: a call may be moved to one by hand, it never lands on one by itself.
     */
    fun bestQuiet(available: List<CallAudioRoute>): CallAudioRoute {
        val bluetooth = available.filterIsInstance<CallAudioRoute.Bluetooth>().filter { it.kind != BluetoothKind.WATCH }
        return bluetooth.firstOrNull { it.kind == BluetoothKind.HEADSET }
            ?: bluetooth.firstOrNull()
            ?: available.firstOrNull { it == CallAudioRoute.Wired }
            ?: CallAudioRoute.Earpiece
    }

    /** Whether the sound is on a watch now. */
    fun onWatch(route: CallAudioRoute): Boolean = (route as? CallAudioRoute.Bluetooth)?.kind == BluetoothKind.WATCH

    /** What the speaker button does: to the speaker, or back to the best quiet route when it is already there. */
    fun toggleSpeaker(audio: CallAudioState): CallAudioRoute =
        if (audio.route == CallAudioRoute.Speaker) bestQuiet(audio.available) else CallAudioRoute.Speaker

    /** True when there is a real choice: more than the earpiece and the speaker, so the button opens a list instead of toggling. */
    fun needsChooser(audio: CallAudioState): Boolean = audio.available.size > 2
}
