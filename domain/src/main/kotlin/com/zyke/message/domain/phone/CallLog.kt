package com.zyke.message.domain.phone

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/** How a call ended up in the log; mirrors the phone's call-log types, with anything else as [OTHER]. */
enum class CallType {
    INCOMING, OUTGOING, MISSED, REJECTED, BLOCKED, VOICEMAIL, OTHER;

    /** A call the person did not get to talk in (missed, rejected or blocked). */
    val unanswered: Boolean get() = this == MISSED || this == REJECTED || this == BLOCKED
}

/** One line of the call log. [name] is what the phone's provider cached for the number, if it knew it. */
data class CallLogEntry(
    val id: Long,
    val number: String,
    val name: String?,
    val type: CallType,
    val dateMillis: Long,
    val durationSeconds: Long,
    /** False for a missed call the person has not looked at yet. */
    val seen: Boolean = true,
    /** The label the provider cached for the number's type ("Mobile", "Work"), when it has one. */
    val numberLabel: String? = null,
    /** The package of the app the call went through (WhatsApp, Meet); null for a call on the phone network. */
    val viaPackage: String? = null,
    /** That app's name as the phone knows it ("WhatsApp"); null for a call on the phone network. */
    val viaApp: String? = null,
    /** The name the mobile network sent with this caller's last call (CNAP), kept by Zyke; used only when nothing else names them. */
    val networkName: String? = null
) {
    init {
        require(dateMillis >= 0) { "date" }
        require(durationSeconds >= 0) { "duration" }
    }

    /** A missed call still to be looked at (drives the badge). */
    val newMissed: Boolean get() = type == CallType.MISSED && !seen

    /** A call made through WhatsApp (or WhatsApp Business): calling back opens WhatsApp, not the phone network. */
    val viaWhatsApp: Boolean get() = viaPackage != null && CallApps.isWhatsApp(viaPackage)

    /** A call that connected: it has a duration and was not a miss. */
    val connected: Boolean get() = !type.unanswered && durationSeconds > 0
}

/**
 * The phone's call log. Implemented in `data/phone` over `CallLog.Calls` (READ_CALL_LOG, WRITE_CALL_LOG); without the permission the
 * implementation gives empty lists and false. [NoCallLogRepository] is the null object.
 */
interface CallLogRepository {
    /** The latest [limit] calls, newest first; emits again when the log changes. */
    fun observeRecents(limit: Int = DEFAULT_LIMIT): Flow<List<CallLogEntry>>

    /** Every call with a number that is the same phone number as [number] (see `SuiteLinks.sameNumber`), newest first. */
    fun observeHistory(number: String): Flow<List<CallLogEntry>>

    /** Removes the whole log. Returns whether it worked. */
    suspend fun clear(): Boolean

    /** Removes the entries with these [ids]. Returns whether it worked. */
    suspend fun delete(ids: List<Long>): Boolean

    /** Marks every missed call as seen (clears the badge). */
    suspend fun markSeen()

    /** The missed calls the person has not looked at yet, newest first, at most [limit]: what the missed-call notification shows. */
    suspend fun unseenMissed(limit: Int = UNSEEN_LIMIT): List<CallLogEntry> = emptyList()

    companion object {
        const val DEFAULT_LIMIT = 200
        const val UNSEEN_LIMIT = 20
    }
}

object NoCallLogRepository : CallLogRepository {
    override fun observeRecents(limit: Int): Flow<List<CallLogEntry>> = flowOf(emptyList())
    override fun observeHistory(number: String): Flow<List<CallLogEntry>> = flowOf(emptyList())
    override suspend fun clear(): Boolean = false
    override suspend fun delete(ids: List<Long>): Boolean = false
    override suspend fun markSeen() = Unit
}
