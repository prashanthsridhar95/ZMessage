package com.zyke.message.domain.motion

/**
 * Keeps a burst of light ticks (a finger sliding over an alphabet rail, a drag over 15 minute steps) from becoming a buzz: a tick is allowed
 * only when at least [minGapMs] have passed since the last one that was allowed. Pure and clock-free: the caller passes the time.
 */
class HapticRate(private val minGapMs: Long = DEFAULT_GAP_MS) {
    private var last = NEVER

    /** True when a tick at [nowMs] may play (and counts as the last one); false when it comes too soon after the previous. */
    fun allow(nowMs: Long): Boolean {
        if (last != NEVER && nowMs - last in 0 until minGapMs) return false
        last = nowMs
        return true
    }

    companion object {
        /** Two light ticks closer than this feel like one; 45 ms keeps a fast drag crisp. */
        const val DEFAULT_GAP_MS = 45L
        private const val NEVER = Long.MIN_VALUE
    }
}
