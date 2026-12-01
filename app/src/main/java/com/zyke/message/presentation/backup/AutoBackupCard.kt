package com.zyke.message.presentation.backup

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zyke.message.domain.backup.BackupFailure
import com.zyke.message.domain.backup.BackupMechanism
import com.zyke.message.domain.backup.BackupCrypto
import com.zyke.message.domain.backup.BackupFrequency
import com.zyke.message.domain.backup.BackupSecret
import com.zyke.message.domain.backup.BackupText
import com.zyke.message.domain.backup.BackupView
import com.zyke.message.presentation.common.AppButton
import com.zyke.message.presentation.common.ButtonSize
import com.zyke.message.presentation.common.ButtonStyle
import com.zyke.message.presentation.common.ChipOption
import com.zyke.message.presentation.common.Chips
import com.zyke.message.presentation.common.FormGroup
import com.zyke.message.presentation.common.FormSheet
import com.zyke.message.presentation.common.PickField
import com.zyke.message.presentation.common.TimeField
import com.zyke.message.presentation.common.ordinalDay
import com.zyke.message.presentation.dashboard.components.SectionCard
import com.zyke.message.presentation.messages.components.Caption
import com.zyke.message.presentation.settings.PasswordField
import com.zyke.message.presentation.settings.ToggleRow
import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/**
 * Settings: automatic backup of the person's setup, restored after a reinstall or on a new phone. Two independent
 * places, both off until switched on: Android's own Auto Backup of one encrypted file on this phone, and the person's
 * own Google Drive private app folder. Both hold the same PIN-encrypted file. The PIN is never stored; only a key
 * made from it, sealed in the phone's key store, so scheduled backups can run without asking.
 */
@Composable
internal fun AutoBackupCard() {
    val viewModel = LocalAutoBackup.current
    val host = LocalBackupHost.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    val view = state.view
    var restore by remember { mutableStateOf<RestoreSource?>(null) }
    LaunchedEffect(viewModel) { viewModel.onIntent(AutoBackupContract.Intent.Opened) }

    val zone = ZoneId.systemDefault()
    val now = remember(view) { Instant.now() }
    val send = viewModel::onIntent

    // The folder picker. The system keeps the grant for the chosen folder; nothing else is read from it.
    val pickFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { tree ->
        send(AutoBackupContract.Intent.FolderPicked(tree?.toString()))
    }
    LaunchedEffect(viewModel, host) {
        viewModel.effects.collect { effect ->
            when (effect) {
                AutoBackupContract.Effect.PickFolder ->
                    runCatching { pickFolder.launch(null) }.onFailure { send(AutoBackupContract.Intent.FolderPickerMissing) }
                is AutoBackupContract.Effect.SignIn ->
                    if (host == null) send(AutoBackupContract.Intent.SignInUnavailable)
                    else host.signIn { token -> send(AutoBackupContract.Intent.SignInAnswered(effect.reason, token)) }
            }
        }
    }

    SectionCard("Automatic backup") {
        Caption(
            "Keep your setup safe so it comes back after you reinstall the app or move to a new phone: plan, limits, cards, goals, reminders, events, entries, names, categories, settings and the sender pictures you chose. Never your messages.",
            maxLines = 6
        )
        Caption(
            "Protected by a PIN only you know. It is not stored anywhere, and nobody can recover it for you.",
            Modifier.padding(top = 4.dp), maxLines = 3
        )

        PinRow(view, send)
        PlaceToggles(view, send)
        FolderSection(view, send)
        ScheduleSection(view, send)
        BackUpNowButton(view.running) { send(AutoBackupContract.Intent.BackUpNowTapped) }
        StatusSection(state, now, zone, send)
        RestoreSection(state.hasPhoneFile) { restore = it }
    }

    if (state.choosingPin) {
        PinSheet(
            saving = state.pinSaving,
            failed = state.pinFailed,
            onDismiss = { send(AutoBackupContract.Intent.PinDismissed) },
            onSubmit = { send(AutoBackupContract.Intent.PinSubmitted(it)) }
        )
    }
    restore?.let { RestoreFlow(it, { restore = null }) }
}

@Composable
private fun PinRow(view: BackupView, send: (AutoBackupContract.Intent) -> Unit) {
    val pinLine = if (view.keyReady) "PIN is set up" else "Choose a PIN to start"
    AppButton(
        text = if (view.keyReady) "Change PIN or passphrase" else "Choose a PIN",
        onClick = { send(AutoBackupContract.Intent.PinRequested) },
        style = ButtonStyle.OUTLINE,
        modifier = Modifier.fillMaxWidth().padding(top = 12.dp)
    )
    Caption(pinLine, Modifier.padding(top = 4.dp))
}

@Composable
private fun PlaceToggles(view: BackupView, send: (AutoBackupContract.Intent) -> Unit) {
    Column(Modifier.padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        ToggleRow(
            title = "Back up to this phone's Android backup",
            description = "One encrypted file Android uploads by itself",
            learnMore = "Keeps one encrypted file that Android's own backup uploads by itself, about daily when the phone is idle, charging and on Wi-Fi, and brings back when you reinstall or set up a new phone. We cannot control when Android uploads it; we only choose how often the file on this phone is refreshed (below). Needs no sign-in.",
            checked = view.localEnabled,
            onCheckedChange = { send(AutoBackupContract.Intent.LocalToggled(it)) }
        )
        ToggleRow(
            title = "Back up to Google Drive",
            description = "A private folder in your own Drive",
            learnMore = "Uploads one file, encrypted with your PIN, to a private folder in your own Google Drive that only this app can see. Nothing else is sent: no messages, no analytics. Keeps the last 7. Off until you switch it on and sign in.",
            checked = view.driveEnabled,
            onCheckedChange = { send(AutoBackupContract.Intent.DriveToggled(it)) }
        )
    }
}

@Composable
private fun FolderSection(view: BackupView, send: (AutoBackupContract.Intent) -> Unit) {
    Column(Modifier.padding(top = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ToggleRow(
            title = "Save a copy to a folder",
            description = "A dated file in a folder you choose",
            learnMore = "Also saves a dated file each time into a folder you choose, and keeps the newest 7. Needs no sign-in and no network. The files are encrypted with your PIN. Copy them anywhere; you need the PIN to open them.",
            checked = view.folderEnabled,
            onCheckedChange = { send(AutoBackupContract.Intent.FolderToggled(it)) }
        )
        if (view.folderEnabled) {
            Caption(
                "Folder: ${view.folderLabel.ifEmpty { "the chosen folder" }}",
                maxLines = 2
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AppButton("Change folder", { send(AutoBackupContract.Intent.ChangeFolderTapped) }, Modifier.weight(1f), style = ButtonStyle.OUTLINE)
                AppButton(
                    if (view.running) "Saving" else "Back up now",
                    { send(AutoBackupContract.Intent.FolderBackupNowTapped) },
                    Modifier.weight(1f), style = ButtonStyle.OUTLINE, enabled = !view.running
                )
            }
        }
    }
}

@Composable
private fun ScheduleSection(view: BackupView, send: (AutoBackupContract.Intent) -> Unit) {
    val schedule = view.schedule
    Column(Modifier.padding(top = 20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        FormGroup("How often") {
            Chips(
                FREQUENCIES.map { (f, label) -> ChipOption(label, schedule.frequency == f) },
                onSelect = { send(AutoBackupContract.Intent.ScheduleChanged(schedule.copy(frequency = FREQUENCIES[it].first))) }
            )
        }
        TimeField(
            label = "Around what time",
            time = schedule.timeOfDay,
            onPick = { picked -> if (picked != null) send(AutoBackupContract.Intent.ScheduleChanged(schedule.copy(timeOfDay = picked))) },
            supporting = "Around ${timeText(schedule.timeOfDay)}. Android may delay it a little to save battery."
        )
        if (schedule.frequency == BackupFrequency.WEEKLY || schedule.frequency == BackupFrequency.FORTNIGHTLY) {
            val names = DayOfWeek.values().map { it.getDisplayName(TextStyle.FULL, Locale.getDefault()) }
            PickField(
                label = "On",
                options = names,
                selected = schedule.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.getDefault()),
                onPick = { picked -> send(AutoBackupContract.Intent.ScheduleChanged(schedule.copy(dayOfWeek = DayOfWeek.values()[names.indexOf(picked).coerceAtLeast(0)]))) }
            )
        }
        if (schedule.frequency == BackupFrequency.MONTHLY) {
            PickField(
                label = "On the",
                options = (1..31).map { ordinalDay(it) },
                selected = ordinalDay(schedule.dayOfMonth),
                onPick = { picked -> send(AutoBackupContract.Intent.ScheduleChanged(schedule.copy(dayOfMonth = picked.filter { it.isDigit() }.toIntOrNull() ?: 1))) },
                supporting = "In a shorter month it runs on the last day."
            )
        }
        ToggleRow(
            title = "Wi-Fi only",
            description = "Drive backups wait for Wi-Fi",
            checked = view.wifiOnly,
            onCheckedChange = { send(AutoBackupContract.Intent.WifiOnlyChanged(it)) }
        )
        ToggleRow(
            title = "Only while charging",
            description = "Wait until the phone is plugged in.",
            checked = view.chargingOnly,
            onCheckedChange = { send(AutoBackupContract.Intent.ChargingOnlyChanged(it)) }
        )
    }
}

@Composable
private fun BackUpNowButton(running: Boolean, onClick: () -> Unit) {
    AppButton(
        text = if (running) "Backing up" else "Back up now",
        onClick = onClick,
        enabled = !running,
        modifier = Modifier.fillMaxWidth().padding(top = 16.dp)
    )
}

/** What happened, and what is next. */
@Composable
private fun StatusSection(state: AutoBackupContract.State, now: Instant, zone: ZoneId, send: (AutoBackupContract.Intent) -> Unit) {
    val view = state.view
    val schedule = view.schedule
    val places = state.places
    Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        for (m in BackupMechanism.values()) {
            if (!view.enabled(m)) continue
            val last = view.result(m)
            val failure = view.failure[m]
            Caption(
                when {
                    last == null -> "${m.label}: no backup yet"
                    m == BackupMechanism.FOLDER -> BackupText.lastSavedToFolder(last.at, now, zone, last.sizeBytes, view.folderLabel.ifEmpty { "the chosen folder" })
                    else -> BackupText.lastBackup(last.at, now, zone, last.sizeBytes, m.label)
                },
                maxLines = 2
            )
            if (failure != null && (last == null || failure.at.isAfter(last.at))) {
                Caption("${m.label}: ${failure.failure.message}", color = MaterialTheme.colorScheme.error, maxLines = 3)
                when (failure.failure) {
                    BackupFailure.AUTH_EXPIRED, BackupFailure.NOT_SIGNED_IN ->
                        AppButton("Sign in again", { send(AutoBackupContract.Intent.SignInAgainTapped) }, style = ButtonStyle.TEXT, size = ButtonSize.COMPACT)
                    BackupFailure.NO_KEY ->
                        AppButton("Choose a PIN", { send(AutoBackupContract.Intent.PinRequested) }, style = ButtonStyle.TEXT, size = ButtonSize.COMPACT)
                    BackupFailure.FOLDER_LOST ->
                        AppButton("Pick the folder again", { send(AutoBackupContract.Intent.ChangeFolderTapped) }, style = ButtonStyle.TEXT)
                    else -> Unit
                }
            }
        }
        val enabled = places
        if (enabled.isEmpty()) {
            Caption("Automatic backup is off.")
        } else {
            val next = enabled.minOf { m -> schedule.nextAttempt(now, zone, view.lastSuccess(m), view.lastFailure(m)) }
            Caption(BackupText.nextBackup(next, now, zone), maxLines = 2)
        }
        if (view.picturesSkipped) {
            Caption("Your chosen sender pictures are over 20 MB together, so the last backup left them out. Your setup is safe.", maxLines = 3)
        }
        state.note?.let { Caption(it, maxLines = 4) }
    }
}

@Composable
private fun RestoreSection(hasPhoneFile: Boolean, onRestore: (RestoreSource) -> Unit) {
    AppButton(
        text = "Restore from Google Drive",
        onClick = { onRestore(RestoreSource.DRIVE) },
        style = ButtonStyle.OUTLINE,
        modifier = Modifier.fillMaxWidth().padding(top = 16.dp)
    )
    if (hasPhoneFile) {
        AppButton(
            text = "Restore from this phone's backup",
            onClick = { onRestore(RestoreSource.PHONE) },
            style = ButtonStyle.OUTLINE,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
        )
    }
    Caption(
        "How safe is a 6-digit PIN? It has only a million possibilities. It keeps your backup private from anyone who just finds the file, but someone who gets the file itself could try every PIN on a fast computer. For real protection choose a long passphrase instead.",
        Modifier.padding(top = 12.dp), maxLines = 8
    )
}

private val FREQUENCIES = listOf(
    BackupFrequency.DAILY to "Daily",
    BackupFrequency.WEEKLY to "Weekly",
    BackupFrequency.FORTNIGHTLY to "Every 2 weeks",
    BackupFrequency.MONTHLY to "Monthly"
)

private fun timeText(time: java.time.LocalTime): String =
    DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault()).format(time).replace("AM", "am").replace("PM", "pm")

/** Choosing the PIN (or, as the advanced option, a passphrase). The secret is stretched once; only the key is kept. */
@Composable
private fun PinSheet(saving: Boolean, failed: Boolean, onDismiss: () -> Unit, onSubmit: (CharArray) -> Unit) {
    var passphrase by remember { mutableStateOf(false) }
    var first by remember { mutableStateOf("") }
    var second by remember { mutableStateOf("") }
    val busy = saving

    val secret = first.toCharArray()
    val kind = BackupSecret.kindOf(secret)
    val acceptable = if (passphrase) kind == BackupSecret.Kind.PASSPHRASE else kind == BackupSecret.Kind.PIN
    val matches = first == second
    val obvious = !passphrase && BackupSecret.isObviousPin(secret)

    FormSheet(
        title = if (passphrase) "Choose a passphrase" else "Choose a 6-digit PIN",
        subtitle = "Needed to restore your backup on a new phone",
        onDismiss = onDismiss,
        primaryLabel = if (busy) "Saving" else "Save and back up",
        primaryEnabled = acceptable && matches && !busy,
        hint = when {
            !acceptable -> if (passphrase) "Use at least ${BackupCrypto.MIN_PASSPHRASE_LENGTH} characters" else "Use exactly 6 digits"
            else -> "Type the same one again"
        },
        onPrimary = { onSubmit(first.toCharArray()) }
    ) {
        Caption(
            "It is not stored on this phone and cannot be recovered. If you forget it, your backups cannot be opened. Changing it only protects new backups; older ones keep the old PIN.",
            maxLines = 5
        )
        PasswordField(
            if (passphrase) "Passphrase" else "6-digit PIN", first, { first = if (passphrase) it else it.filter(Char::isDigit).take(BackupSecret.PIN_LENGTH) },
            error = if (obvious) "That PIN is easy to guess. You can still use it." else null,
            keyboardType = if (passphrase) KeyboardType.Password else KeyboardType.NumberPassword
        )
        PasswordField(
            "Again", second, { second = if (passphrase) it else it.filter(Char::isDigit).take(BackupSecret.PIN_LENGTH) },
            error = if (second.isNotEmpty() && !matches) "The two are different" else null,
            keyboardType = if (passphrase) KeyboardType.Password else KeyboardType.NumberPassword
        )
        if (failed) Caption("The PIN could not be saved on this phone. Please try again.", color = MaterialTheme.colorScheme.error, maxLines = 2)
        ToggleRow(
            title = "Advanced: use a passphrase instead",
            description = "Much stronger than 6 digits",
            learnMore = "A 6-digit PIN has only a million possibilities, so someone who gets the backup file could try them all offline. A passphrase cannot be tried that way.",
            checked = passphrase,
            onCheckedChange = { passphrase = it; first = ""; second = "" }
        )
    }
}
