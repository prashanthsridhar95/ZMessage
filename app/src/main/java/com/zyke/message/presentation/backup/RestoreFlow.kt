package com.zyke.message.presentation.backup

import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.zyke.message.domain.backup.BackupText
import com.zyke.message.presentation.common.AdaptiveSheet
import com.zyke.message.presentation.common.AppButton
import com.zyke.message.presentation.common.ButtonSize
import com.zyke.message.presentation.common.ButtonStyle
import com.zyke.message.presentation.common.FormSheet
import com.zyke.message.presentation.common.Text
import com.zyke.message.presentation.messages.components.Caption
import com.zyke.message.presentation.settings.PasswordField
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * The one "Restore from a file" picker used wherever restore is offered. A `.zbk` has no registered mime type, so any
 * file can be chosen; the app looks inside it ([RestoreFlow]) before it asks for the PIN. Returns the function that opens the picker.
 */
@Composable
internal fun rememberRestoreFilePicker(onPicked: (android.net.Uri) -> Unit): () -> Unit {
    val launcher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) onPicked(uri) }
    return { runCatching { launcher.launch(arrayOf("*/*")) } }
}

/**
 * Bringing a backup back, from this phone's Android backup file, from Google Drive or from a file the person chose
 * (a manual export, a `.zbk` from the backup folder, the `.bin`): find it, ask for the PIN (or
 * passphrase), check it, and ask before replacing anything that is already set up. Shared by the Welcome step and
 * Settings. The steps are [RestoreViewModel]'s; this draws the one dialog or sheet for the step and holds the PIN being typed.
 */
@Composable
internal fun RestoreFlow(source: RestoreSource, onClose: () -> Unit, fileUri: android.net.Uri? = null) {
    val context = LocalContext.current
    val viewModel = LocalRestore.current
    val host = LocalBackupHost.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    var pin by remember { mutableStateOf("") }
    // The view model outlives the flow, so what an earlier opening left is not drawn until this one has started.
    var started by remember { mutableStateOf(false) }

    LaunchedEffect(source, fileUri) {
        pin = ""
        viewModel.onIntent(RestoreContract.Intent.Started(source, fileUri?.toString()))
        started = true
    }
    LaunchedEffect(viewModel, host) {
        viewModel.effects.collect { effect ->
            when (effect) {
                RestoreContract.Effect.SignIn ->
                    if (host == null) viewModel.onIntent(RestoreContract.Intent.SignInUnavailable)
                    else host.signIn { token -> viewModel.onIntent(RestoreContract.Intent.SignInAnswered(token)) }
            }
        }
    }
    if (!started) return

    when (val s = state.step) {
        RestoreContract.Step.Working -> AlertDialog(
            onDismissRequest = onClose,
            confirmButton = { AppButton("Cancel", onClose, style = ButtonStyle.TEXT, size = ButtonSize.COMPACT) },
            title = { Text("One moment") },
            text = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    CircularProgressIndicator(Modifier.padding(4.dp))
                    Text("Looking for your backup")
                }
            }
        )
        is RestoreContract.Step.Choosing -> AdaptiveSheet(title = "Choose a backup", subtitle = "Newest first", onDismiss = onClose, contentSpacing = 8.dp) {
            val zone = ZoneId.systemDefault()
            s.items.forEach { item ->
                key(item.id) {
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 56.dp)
                            .clickable(role = Role.Button, onClickLabel = "Use this backup") { viewModel.onIntent(RestoreContract.Intent.BackupPicked(item.id)) },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                DateTimeFormatter.ofPattern("EEE d MMM yyyy, HH:mm", Locale.getDefault()).format(item.modifiedAt.atZone(zone)),
                                style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary
                            )
                            Caption(BackupText.size(item.sizeBytes))
                        }
                    }
                }
            }
        }
        is RestoreContract.Step.EnterPin -> FormSheet(
            title = "Enter your PIN",
            subtitle = if (s.madeAt > 0) "Backup made " + DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm", Locale.getDefault()).format(Instant.ofEpochMilli(s.madeAt).atZone(ZoneId.systemDefault())) else null,
            onDismiss = onClose,
            primaryLabel = if (state.busy) "Opening" else "Restore",
            primaryEnabled = pin.isNotEmpty() && !state.busy,
            hint = "Type the 6-digit PIN (or passphrase) you chose when you set up the backup",
            onPrimary = { viewModel.onIntent(RestoreContract.Intent.PinSubmitted(pin)) }
        ) {
            Caption("Your PIN is not stored anywhere, so only you can open this backup.", maxLines = 3)
            PasswordField("PIN or passphrase", pin, { pin = it; viewModel.onIntent(RestoreContract.Intent.PinEdited) }, error = state.error)
        }
        is RestoreContract.Step.Confirm -> com.zyke.message.presentation.common.ConfirmDialog(
            title = "Replace what you have now?",
            body = "This replaces your current plan, limits, cards, goals, reminders, events, entries and settings" +
                (if (s.pictureCount > 0) " and your chosen sender pictures" else "") +
                " with the backup. Your messages are not touched. The app will close and you open it again.",
            confirmLabel = "Replace my setup",
            onConfirm = { viewModel.onIntent(RestoreContract.Intent.ReplaceConfirmed) },
            onDismiss = onClose
        )
        RestoreContract.Step.Restored -> AlertDialog(
            onDismissRequest = {},
            title = { Text("Backup restored") },
            text = { Text("The app closes now so it can load your restored setup. Open it again to continue. Backups to Google Drive need you to sign in again.") },
            confirmButton = {
                AppButton("Close the app", {
                    // Closed at once, so nothing still in memory writes the old setup back.
                    (context as? android.app.Activity)?.finishAndRemoveTask()
                    android.os.Process.killProcess(android.os.Process.myPid())
                }, style = ButtonStyle.TEXT, size = ButtonSize.COMPACT)
            }
        )
        is RestoreContract.Step.Failed -> AlertDialog(
            onDismissRequest = onClose,
            title = { Text("Could not restore") },
            text = { Text(s.message) },
            confirmButton = { AppButton("OK", onClose, style = ButtonStyle.TEXT, size = ButtonSize.COMPACT) }
        )
    }
}
