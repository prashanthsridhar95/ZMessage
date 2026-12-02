package com.zyke.message.domain.phone.incall

/**
 * The slide to answer: how far the thumb has gone ([progress], 0 to 1 of the track) and what that means. Past [ANSWER_AT] the call is answered
 * when the finger lifts; the ticks under the finger are felt each time the thumb enters a new [zone]. Pure, so the feel is tested.
 */
object SlideRules {
    const val ANSWER_AT = 0.75f
    private const val ZONES = 3
    private const val QUARTER = 0.25f

    /** The share of the track the thumb is at, kept between 0 and 1. A track with no length gives 0. */
    fun progress(offset: Float, reach: Float): Float = if (reach <= 0f) 0f else (offset / reach).coerceIn(0f, 1f)

    /** 0 at rest, 1 past a quarter, 2 past the middle, 3 past [ANSWER_AT]: a tick is felt when this goes up. */
    fun zone(progress: Float): Int = when {
        progress >= ANSWER_AT -> ZONES
        progress >= QUARTER * 2 -> 2
        progress >= QUARTER -> 1
        else -> 0
    }

    /** True when letting go at [progress] answers. */
    fun answers(progress: Float): Boolean = progress >= ANSWER_AT

    /** How much of the label is still there: it fades as the thumb comes over it, gone at the middle. */
    fun labelAlpha(progress: Float): Float = (1f - progress / (QUARTER * 2)).coerceIn(0f, 1f)
}

/** A call placed from the dial pad that the phone has not reported yet: the screen opens at once on "Calling…" with this stand-in. */
object PendingDial {
    const val ID = "pending-dial"

    /** How long the stand-in waits for the phone's own call before the screen gives up and closes. */
    const val WAIT_MS = 6_000L

    fun standIn(number: String, startedAt: Long): CallInfo =
        CallInfo(ID, number.trim(), CallState.Dialing, CallDirection.OUTGOING, startedAt = startedAt, canMute = false)

    /** True while a stand-in placed at [placedAt] is still worth showing at [now]. */
    fun waiting(placedAt: Long, now: Long): Boolean = placedAt > 0L && now - placedAt in 0 until WAIT_MS
}
