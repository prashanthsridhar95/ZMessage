package com.zyke.message.presentation.settings

import android.widget.Toast
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import com.zyke.message.presentation.common.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zyke.message.presentation.settings.DiagnosticsContract.Intent
import com.zyke.message.data.diag.LogShare
import com.zyke.message.presentation.common.AppButton
import com.zyke.message.presentation.common.ButtonStyle
import com.zyke.message.presentation.dashboard.components.SectionCard
import com.zyke.message.presentation.messages.components.Caption
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * Developer tools on the Flights and trains page: one real request to the live train or flight service for a sample number, with a card
 * saying what came back and why a failure failed, and a way to share the raw reply with the developer. Shown only with developer options
 * on and never in Demo mode. The requests go through the same fetchers as the cards (via the two services) and carry only the sample
 * train number or airline code and flight number, never anything of the person's. The last raw reply is held in memory only.
 */
@Composable
internal fun LiveStatusChecks() {
    val context = LocalContext.current
    val viewModel = LocalDiagnostics.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    if (state.demo) return
    val running = state.liveRunning
    val report = state.liveReport
    val note = state.liveNote
    val shareable = state.liveShareable

    SectionCard("Live status check") {
        Caption(
            "Developer tool. Makes one real request for a sample train (12676, today's date, with your train data key) or flight (6E 2345) and shows what came back. Only the sample number goes out (and the key, to the train service). Share the raw reply with the developer if status does not load; the key is taken out of it.",
            maxLines = 5
        )
        AppButton(
            if (running) "Checking…" else "Test train status",
            { viewModel.onIntent(Intent.TestTrainStatus) },
            Modifier.fillMaxWidth().padding(top = 8.dp), style = ButtonStyle.OUTLINE, enabled = !running
        )
        AppButton(
            if (running) "Checking…" else "Test flight status",
            { viewModel.onIntent(Intent.TestFlightStatus) },
            Modifier.fillMaxWidth().padding(top = 8.dp), style = ButtonStyle.OUTLINE, enabled = !running
        )
        if (report != null) {
            report.lines().forEachIndexed { index, line ->
                Text(
                    line, Modifier.padding(top = if (index == 0) 12.dp else 4.dp),
                    style = if (index == 0) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodySmall,
                    color = if (index == 0 || !report.diagnosis.ok && line.startsWith("Result")) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary
                )
            }
        }
        note?.let { Caption(it, Modifier.padding(top = 8.dp)) }
        AppButton(
            "Share raw reply",
            {
                val text = state.lastReply
                if (text == null) {
                    Toast.makeText(context, "Run a test first", Toast.LENGTH_SHORT).show()
                } else {
                    val name = "zyke-live-status-${LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmm"))}.txt"
                    if (LogShare.shareText(context, name, "Zyke Message live status sample", text) == LogShare.Result.FAILED) {
                        Toast.makeText(context, "Could not share the reply", Toast.LENGTH_LONG).show()
                    }
                }
            },
            Modifier.fillMaxWidth().padding(top = 12.dp), enabled = shareable && !running
        )
        Caption("The reply is public status data for the sample number, kept in memory only until the app closes, cut at 64 KB, with your key taken out.", Modifier.padding(top = 8.dp), maxLines = 3)
    }
}
