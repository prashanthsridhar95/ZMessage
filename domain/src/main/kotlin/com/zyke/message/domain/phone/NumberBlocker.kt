package com.zyke.message.domain.phone

/** What a block or unblock did. */
enum class BlockResult {
    /** The phone's own blocked list now has it (or no longer has it): its calls and texts stop (or reach you again). */
    DONE,

    /** Only the default phone or SMS app may change the list: the phone's own Blocked numbers page was opened instead. */
    OPENED_SETTINGS,

    /** Nothing could do it (a phone without blocking, or no number). */
    NOT_AVAILABLE
}

/**
 * The phone's own blocked-numbers list (Android's, shared by every phone and SMS app): blocking a number there stops its calls and its texts
 * before any app sees them, so Zyke screens nothing itself. Only the default phone or SMS app may read or change the list; anything else
 * gets the phone's own page. Implemented in `data/phone`; never touched in Demo mode.
 */
interface NumberBlocker {
    /** Whether this app may change the list right now (it is the default phone or SMS app). */
    fun canBlock(): Boolean

    /** Whether [number] is on the list; false when the list cannot be read. */
    fun isBlocked(number: String): Boolean

    fun block(number: String): BlockResult
    fun unblock(number: String): BlockResult
}

object NoNumberBlocker : NumberBlocker {
    override fun canBlock(): Boolean = false
    override fun isBlocked(number: String): Boolean = false
    override fun block(number: String): BlockResult = BlockResult.NOT_AVAILABLE
    override fun unblock(number: String): BlockResult = BlockResult.NOT_AVAILABLE
}

/** A [NumberBlocker] in memory, for tests and previews. */
class InMemoryNumberBlocker(private val allowed: Boolean = true) : NumberBlocker {
    val blocked = mutableSetOf<String>()
    override fun canBlock(): Boolean = allowed
    override fun isBlocked(number: String): Boolean = number in blocked
    override fun block(number: String): BlockResult {
        if (!allowed) return BlockResult.NOT_AVAILABLE
        blocked += number
        return BlockResult.DONE
    }

    override fun unblock(number: String): BlockResult {
        if (!allowed) return BlockResult.NOT_AVAILABLE
        blocked -= number
        return BlockResult.DONE
    }
}

/** The words of blocking, one place. */
object BlockCopy {
    const val BLOCK = "Block number"
    const val UNBLOCK = "Unblock number"
    const val BLOCK_CONTACT = "Block contact"
    const val UNBLOCK_CONTACT = "Unblock contact"

    fun blocked(who: String) = "$who blocked. Their calls and texts won't reach you."
    fun unblocked(who: String) = "$who unblocked"
    const val OPENED = "Make Zyke your phone or SMS app to block here. Opened the phone's Blocked numbers."
    const val UNAVAILABLE = "This phone can't block numbers"
}
