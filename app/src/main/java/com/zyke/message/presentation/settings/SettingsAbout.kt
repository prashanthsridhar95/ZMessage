package com.zyke.message.presentation.settings

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zyke.message.presentation.common.AppButton
import com.zyke.message.presentation.common.ButtonSize
import com.zyke.message.presentation.common.ButtonStyle
import com.zyke.message.presentation.common.LearnMore
import com.zyke.message.presentation.common.Text
import com.zyke.message.presentation.dashboard.components.SectionCard
import com.zyke.message.presentation.messages.components.Caption
import com.zyke.message.presentation.settings.SettingsContract.Intent
import com.zyke.message.presentation.theme.Spacing
import kotlinx.coroutines.launch

/** The same sharing the launcher icon's "Share logs" shortcut does, for anyone: say what it holds, then open the share sheet. */
private fun shareLogs(context: android.content.Context) {
    val result = com.zyke.message.domain.diag.AppLogSharing.share()
    val message = result.message ?: return
    Toast.makeText(context, message, if (result == com.zyke.message.domain.diag.LogShareResult.NOTHING_YET) Toast.LENGTH_SHORT else Toast.LENGTH_LONG).show()
}

/** Always visible (not behind the seven taps) so that anyone can send the start-up record when something is wrong. */
@Composable
internal fun ShareLogsLink() {
    val context = LocalContext.current
    TextButton(onClick = { shareLogs(context) }) { Text("Share logs") }
    Caption("A small file of start-up steps. Never message text.", maxLines = 2)
    LearnMore("A small text file of start-up steps and crash details (screen and function names, line numbers, how earlier runs ended). Never message text, amounts or names. It goes nowhere unless you pick an app to send it with. If the app crashes on launch, long-press its icon and choose Share logs.")
}

/** The version, which also unlocks developer options when tapped seven times, as on Android itself. */
@Composable
internal fun VersionRow(versionName: String) {
    val context = LocalContext.current
    var taps by remember { mutableStateOf(0) }
    val developer by com.zyke.message.domain.diag.AppDeveloper.developerMode.collectAsStateWithLifecycle()
    Column(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = "Version") {
            if (developer) {
                Toast.makeText(context, "You are already a developer", Toast.LENGTH_SHORT).show()
            } else {
                taps += 1
                when {
                    taps >= TAPS_TO_UNLOCK -> {
                        com.zyke.message.domain.diag.AppDeveloper.setDeveloperMode(true)
                        Toast.makeText(context, "Developer options are on", Toast.LENGTH_LONG).show()
                        taps = 0
                    }
                    taps >= TAPS_TO_UNLOCK - 3 -> Toast.makeText(context, "${TAPS_TO_UNLOCK - taps} more taps to become a developer", Toast.LENGTH_SHORT).show()
                }
            }
        }.padding(vertical = Spacing.xs)
    ) {
        Caption("Version $versionName")
    }
}

private const val TAPS_TO_UNLOCK = 7

/**
 * Developer options: the log file the app writes while this is on, to share when something does not work, and checks
 * that run the rename and category paths and say where they stop.
 */
@Composable
internal fun DeveloperContent() {
    val context = LocalContext.current
    val diagnostics = LocalDiagnostics.current
    val checks by diagnostics.state.collectAsStateWithLifecycle()
    val logging by com.zyke.message.domain.diag.AppDeveloper.logging.collectAsStateWithLifecycle()
    var refresh by remember { mutableStateOf(0) }
    val results = checks.checkLines
    val running = checks.checksRunning
    // The log has new lines once a check is done.
    LaunchedEffect(running) { if (!running) refresh += 1 }
    val sizeKb = remember(refresh, logging) { com.zyke.message.domain.diag.AppDeveloper.sizeBytes() / 1024 }
    val tail = remember(refresh, logging) { com.zyke.message.domain.diag.AppDeveloper.tail() }

    SectionCard("Log file") {
        ToggleRow(
            title = "Write a log file",
            description = "Counts and ids only, never message text",
            learnMore = "Records what the app does while you use it: when things happen, counts and ids. Never message text, amounts, account numbers or names.",
            checked = logging,
            onCheckedChange = { com.zyke.message.domain.diag.AppDeveloper.setLogging(it); refresh += 1 }
        )
        Caption("Log size: $sizeKb KB", Modifier.padding(top = Spacing.sm))
        AppButton(
            "Share logs",
            { shareLogs(context) },
            Modifier.fillMaxWidth().padding(top = Spacing.sm)
        )
        Row(Modifier.fillMaxWidth().padding(top = Spacing.xs), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            AppButton("Refresh", { refresh += 1 }, Modifier.weight(1f), style = ButtonStyle.OUTLINE, size = ButtonSize.COMPACT)
            AppButton("Clear", { com.zyke.message.domain.diag.AppDeveloper.clear(); refresh += 1 }, Modifier.weight(1f), style = ButtonStyle.OUTLINE, size = ButtonSize.COMPACT)
        }
    }

    SectionCard("Checks") {
        Caption("Run these, then share the log.", maxLines = 2)
        LearnMore("The second check sets a test name and category on one message, looks that they show up, and puts everything back.")
        AppButton(
            if (running) "Running\u2026" else "Log a snapshot",
            { diagnostics.onIntent(DiagnosticsContract.Intent.LogSnapshot) },
            Modifier.fillMaxWidth().padding(top = Spacing.sm), style = ButtonStyle.OUTLINE, enabled = !running && logging
        )
        AppButton(
            if (running) "Running\u2026" else "Test rename and category",
            { diagnostics.onIntent(DiagnosticsContract.Intent.TestRenameAndCategory) },
            Modifier.fillMaxWidth().padding(top = Spacing.sm), style = ButtonStyle.OUTLINE, enabled = !running && logging
        )
        if (!logging) Caption("Turn the log file on to run the checks.", Modifier.padding(top = Spacing.sm))
        results.forEach { line ->
            Text(line, Modifier.padding(top = Spacing.xs), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
        }
    }

    SectionCard("Latest lines") {
        if (tail.isEmpty()) {
            Caption("Nothing recorded yet.")
        } else {
            Text(
                tail.takeLast(MAX_SHOWN_CHARS),
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace, fontSize = androidx.compose.ui.unit.TextUnit(10f, androidx.compose.ui.unit.TextUnitType.Sp)),
                color = MaterialTheme.colorScheme.secondary
            )
        }
    }

    InboxAuditCard()

    SimulatorCard()

    SectionCard("Developer mode") {
        AppButton(
            "Turn developer options off",
            { com.zyke.message.domain.diag.AppDeveloper.setDeveloperMode(false) },
            Modifier.fillMaxWidth(), style = ButtonStyle.OUTLINE
        )
        Caption("Stops the log and hides this page. Tap the version seven times to bring it back.", Modifier.padding(top = Spacing.sm), maxLines = 2)
    }
}

private const val MAX_SHOWN_CHARS = 6_000

