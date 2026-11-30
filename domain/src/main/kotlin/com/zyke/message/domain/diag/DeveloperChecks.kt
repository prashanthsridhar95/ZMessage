package com.zyke.message.domain.diag

import com.zyke.message.domain.diagnostics.InboxAuditReport
import java.time.ZoneId

/**
 * The checks of Settings, Developer options: what the app holds, a test that renaming and filing reach the screen, an audit of the
 * inbox, and one real request to the live train or flight service for a sample number. The data layer runs them against the app's
 * own stores; the screen only asks and shows the findings. Nothing here is available in Demo mode ([demo]).
 */
interface DeveloperChecks {
    val demo: Boolean

    /** Counts and fingerprints of what is held, one line each; also written to the developer log. */
    suspend fun snapshot(): List<String>

    /** Sets a test name and category on one message, looks that they show up, and puts everything back. */
    suspend fun selfTest(): List<String>

    /** The inbox audit, or null when the phone's messages cannot be read. */
    suspend fun inboxAudit(): InboxAuditReport?

    /** One request for a sample train number; null when nothing was sent. */
    suspend fun trainStatus(number: String): LiveCheckReport?

    /** Whether a train data key is saved (nothing is sent for a train without one). */
    val hasTrainKey: Boolean

    /** One request for a sample flight code and number; null when nothing was sent. */
    suspend fun flightStatus(flightCode: String, zone: ZoneId): LiveCheckReport?

    /** The last raw reply of a status check, ready to share (the data key taken out), or null before a check ran. */
    fun lastReplyText(): String?
}

/** What previews, tests and the demo see: no check does anything. */
object NoDeveloperChecks : DeveloperChecks {
    override val demo: Boolean = true
    override suspend fun snapshot(): List<String> = emptyList()
    override suspend fun selfTest(): List<String> = emptyList()
    override suspend fun inboxAudit(): InboxAuditReport? = null
    override suspend fun trainStatus(number: String): LiveCheckReport? = null
    override val hasTrainKey: Boolean = false
    override suspend fun flightStatus(flightCode: String, zone: ZoneId): LiveCheckReport? = null
    override fun lastReplyText(): String? = null
}
