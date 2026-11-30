package com.zyke.message.presentation.settings

import com.zyke.message.domain.diag.LiveCheckReport
import com.zyke.message.domain.diagnostics.InboxAuditReport

/** Settings, Developer options: the checks, the inbox audit and the live status test, with what each found. Counts and ids only. */
object DiagnosticsContract {
    /** The sample the live status test asks about: a train number and a flight code; nothing of the person's goes out. */
    const val SAMPLE_TRAIN = "12676"
    const val SAMPLE_FLIGHT = "6E 2345"

    data class State(
        /** Demo mode: the tools are not shown. */
        val demo: Boolean = false,
        /** The snapshot or the rename and category test is running. */
        val checksRunning: Boolean = false,
        /** What the last snapshot or test found, a line each. */
        val checkLines: List<String> = emptyList(),
        val auditRunning: Boolean = false,
        val audit: InboxAuditReport? = null,
        val auditNote: String? = null,
        val liveRunning: Boolean = false,
        val liveReport: LiveCheckReport? = null,
        val liveNote: String? = null,
        /** The last raw reply of a status test, ready to share; null before a test. */
        val lastReply: String? = null
    ) {
        val liveShareable: Boolean get() = lastReply != null
    }

    sealed interface Intent {
        data object LogSnapshot : Intent
        data object TestRenameAndCategory : Intent
        data object RunInboxAudit : Intent
        data object TestTrainStatus : Intent
        data object TestFlightStatus : Intent
    }

    sealed interface Effect
}
