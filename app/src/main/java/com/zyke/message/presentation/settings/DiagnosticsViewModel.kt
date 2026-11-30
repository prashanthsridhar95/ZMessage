package com.zyke.message.presentation.settings

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.CreationExtras
import com.zyke.message.domain.diag.DeveloperChecks
import com.zyke.message.domain.diag.LiveCheckReport
import com.zyke.message.presentation.mvi.MviViewModel
import com.zyke.message.presentation.settings.DiagnosticsContract.Effect
import com.zyke.message.presentation.settings.DiagnosticsContract.Intent
import com.zyke.message.presentation.settings.DiagnosticsContract.State
import java.time.ZoneId
import kotlinx.coroutines.launch

/** The diagnostics view model, provided by MainActivity so no composable reaches the container. */
val LocalDiagnostics = staticCompositionLocalOf<DiagnosticsViewModel> { error("MainActivity provides the diagnostics view model") }

/** Runs the developer checks, the inbox audit and the live status test through [DeveloperChecks] and keeps what each found. */
class DiagnosticsViewModel(
    private val checks: DeveloperChecks,
    private val zone: () -> ZoneId = { ZoneId.systemDefault() }
) : MviViewModel<State, Intent, Effect>(State(demo = checks.demo, lastReply = checks.lastReplyText())) {

    override fun handleIntent(intent: Intent) {
        when (intent) {
            Intent.LogSnapshot -> runChecks { checks.snapshot() }
            Intent.TestRenameAndCategory -> runChecks { checks.selfTest() }
            Intent.RunInboxAudit -> audit()
            Intent.TestTrainStatus -> live {
                val report = checks.trainStatus(DiagnosticsContract.SAMPLE_TRAIN)
                val note = if (checks.hasTrainKey) "Nothing was sent." else "Nothing was sent: add a train data key first."
                report to note.takeIf { report == null }
            }
            Intent.TestFlightStatus -> live {
                val report = checks.flightStatus(DiagnosticsContract.SAMPLE_FLIGHT, zone())
                report to "Nothing was sent.".takeIf { report == null }
            }
        }
    }

    private fun runChecks(work: suspend () -> List<String>) {
        reduce { copy(checksRunning = true) }
        viewModelScope.launch {
            val lines = work()
            reduce { copy(checksRunning = false, checkLines = lines) }
        }
    }

    private fun audit() {
        reduce { copy(auditRunning = true, auditNote = null) }
        viewModelScope.launch {
            val report = checks.inboxAudit()
            reduce {
                copy(auditRunning = false, audit = report, auditNote = if (report == null) "Could not read the inbox: allow SMS access first." else null)
            }
        }
    }

    private fun live(work: suspend () -> Pair<LiveCheckReport?, String?>) {
        reduce { copy(liveRunning = true, liveNote = null) }
        viewModelScope.launch {
            val (report, note) = work()
            reduce { copy(liveRunning = false, liveReport = report, liveNote = note, lastReply = checks.lastReplyText()) }
        }
    }

    class Factory(private val checks: DeveloperChecks) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T = DiagnosticsViewModel(checks) as T
    }
}
