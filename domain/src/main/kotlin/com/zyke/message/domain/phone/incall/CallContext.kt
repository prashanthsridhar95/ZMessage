package com.zyke.message.domain.phone.incall

import com.zyke.message.domain.contacts.Contact
import com.zyke.message.domain.contacts.MessagePreview
import com.zyke.message.domain.contacts.PhoneKind
import com.zyke.message.domain.phone.CallLogEntry
import com.zyke.message.domain.suite.SuiteLinks

/** The latest message from the caller's number in Zyke Message: a short preview and when. Shown as a chip that opens the conversation. */
data class RelatedMessage(val address: String, val preview: String, val date: Long)

/** What the call screen knows about the other person beyond the name: where they work, which number this is, when you last spoke, the latest text. */
data class CallContext(
    val organisation: String? = null,
    val label: String? = null,
    val location: String? = null,
    val lastSpoke: String? = null,
    val related: RelatedMessage? = null
) {
    val isEmpty: Boolean get() = organisation == null && label == null && location == null && lastSpoke == null && related == null
}

/** The pure rules that make a [CallContext] from what the contacts, the call log and the inbox say. Nothing is kept. */
object CallContextRules {
    private const val MINUTE = 60_000L
    private const val HOUR = 3_600_000L
    private const val DAY = 86_400_000L
    private const val WEEK = 7 * DAY
    private const val MONTH = 30 * DAY
    private const val YEAR = 365 * DAY
    private const val PREVIEW_MAX = 60
    private const val LOCATION_MAX = 48

    fun of(
        contact: Contact?,
        number: String,
        history: List<CallLogEntry>,
        previews: List<MessagePreview>,
        callStartedAt: Long,
        now: Long
    ): CallContext = CallContext(
        organisation = contact?.organization?.trim()?.takeIf { it.isNotEmpty() },
        label = contact?.let { label(it, number) },
        location = contact?.addresses?.firstOrNull()?.formatted?.let { place(it) },
        lastSpoke = lastSpoke(history, callStartedAt, now),
        related = relatedMessage(previews, number)
    )

    /** "Mobile", "Work" or the person's own label for [number] on [contact]; null when the contact does not list it. */
    fun label(contact: Contact, number: String): String? {
        val phone = contact.phones.firstOrNull { SuiteLinks.sameNumber(it.number, number) } ?: return null
        phone.label?.trim()?.takeIf { it.isNotEmpty() }?.let { return it }
        return when (phone.kind) {
            PhoneKind.MOBILE -> "Mobile"
            PhoneKind.HOME -> "Home"
            PhoneKind.WORK -> "Work"
            PhoneKind.MAIN -> "Main"
            PhoneKind.OTHER -> null
        }
    }

    /** The first line of an address, short enough for one line of the call screen. */
    fun place(address: String): String? =
        address.lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() }?.take(LOCATION_MAX)

    /** "Last spoke 2 days ago": the newest connected call from before this one. Null when there is none. */
    fun lastSpoke(history: List<CallLogEntry>, callStartedAt: Long, now: Long): String? {
        val before = history.filter { it.connected && (callStartedAt <= 0L || it.dateMillis < callStartedAt) }
        val last = before.maxByOrNull { it.dateMillis } ?: return null
        return "Last spoke ${ago(now - last.dateMillis)}"
    }

    /** The newest of [previews] (what Zyke Message's own inbox holds for [number]) as the chip's text; null when there is none. */
    fun relatedMessage(previews: List<MessagePreview>, number: String): RelatedMessage? {
        val latest = previews.maxByOrNull { it.dateMillis } ?: return null
        val text = latest.text.trim()
        if (text.isEmpty() || number.isBlank()) return null
        return RelatedMessage(number,
            if (text.length > PREVIEW_MAX) text.take(PREVIEW_MAX).trimEnd() + "\u2026" else text, latest.dateMillis)
    }

    /** `just now`, `5 minutes ago`, `yesterday`, `3 days ago`, `2 weeks ago`, `4 months ago`, `2 years ago`. */
    fun ago(elapsedMs: Long): String {
        val ms = elapsedMs.coerceAtLeast(0L)
        return when {
            ms < MINUTE -> "just now"
            ms < HOUR -> plural(ms / MINUTE, "minute")
            ms < DAY -> plural(ms / HOUR, "hour")
            ms < 2 * DAY -> "yesterday"
            ms < WEEK -> plural(ms / DAY, "day")
            ms < MONTH -> plural(ms / WEEK, "week")
            ms < YEAR -> plural(ms / MONTH, "month")
            else -> plural(ms / YEAR, "year")
        }
    }

    private fun plural(count: Long, unit: String): String = if (count == 1L) "1 $unit ago" else "$count ${unit}s ago"
}

/** The words of the call screen's state line and of the ended summary. */
object CallLine {
    const val CALLING = "Calling…"
    const val RINGING = "Ringing"
    const val INCOMING = "Incoming call"
    const val ON_HOLD = "On hold"
    const val HELD_BY_THEM = "They put you on hold"
    const val ENDING = "Ending call…"

    /** The state line: "Calling...", "Incoming call", "03:12", "On hold". The ended states use [CallText.status]. */
    fun status(call: CallInfo, now: Long): String = when (call.state) {
        CallState.Dialing -> CALLING
        CallState.Ringing -> INCOMING
        CallState.Active -> if (call.remotelyHeld) HELD_BY_THEM else CallTimer.format(CallTimer.elapsedSeconds(call, now))
        CallState.Holding -> ON_HOLD
        CallState.Disconnecting -> ENDING
        is CallState.Disconnected -> CallText.status(call, now)
    }

    /** How long a finished call lasted in words ("3 min 12 sec"), or null when it was never answered. */
    fun duration(call: CallInfo): String? {
        if (call.connectedAt <= 0L || call.endedAt < call.connectedAt) return null
        val seconds = (call.endedAt - call.connectedAt) / CallTimer.MILLIS
        return CallTimer.spoken(seconds)
    }
}

/**
 * What the call screen may look up about a number besides the contact: the earlier calls (the call log) and the latest text (Zyke Message's own
 * inbox, so no new permission). Installed by the `Application` as [AppCallContextSources]; the answers are used for the screen only and kept nowhere.
 */
interface CallContextSources {
    /** The calls with [number], newest first (empty without the call-log permission). */
    suspend fun history(number: String): List<CallLogEntry>

    /** The newest text from [number] (at most one), empty when there is none. */
    suspend fun latestText(number: String): List<MessagePreview>
}

object NoCallContextSources : CallContextSources {
    override suspend fun history(number: String): List<CallLogEntry> = emptyList()
    override suspend fun latestText(number: String): List<MessagePreview> = emptyList()
}

/** The installed [CallContextSources]; [NoCallContextSources] until the `Application` installs one (and in tests and the made-up call). */
object AppCallContextSources : CallContextSources {
    @Volatile private var installed: CallContextSources = NoCallContextSources

    fun install(sources: CallContextSources) { installed = sources }

    override suspend fun history(number: String): List<CallLogEntry> = installed.history(number)
    override suspend fun latestText(number: String): List<MessagePreview> = installed.latestText(number)
}
