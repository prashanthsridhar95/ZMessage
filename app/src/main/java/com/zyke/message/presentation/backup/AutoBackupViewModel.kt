package com.zyke.message.presentation.backup

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.CreationExtras
import com.zyke.message.domain.backup.BackupFailure
import com.zyke.message.domain.backup.BackupMechanism
import com.zyke.message.domain.backup.BackupService
import com.zyke.message.domain.backup.BackupTrigger
import com.zyke.message.presentation.backup.AutoBackupContract.Effect
import com.zyke.message.presentation.backup.AutoBackupContract.Intent
import com.zyke.message.presentation.backup.AutoBackupContract.SignInFor
import com.zyke.message.presentation.backup.AutoBackupContract.State
import com.zyke.message.presentation.backup.AutoBackupContract.Then
import com.zyke.message.presentation.mvi.MviViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** The automatic-backup view model, provided by MainActivity so no composable reaches the container. */
val LocalAutoBackup = staticCompositionLocalOf<AutoBackupViewModel> { error("MainActivity provides the automatic backup view model") }

/**
 * Switches the places on and off, keeps the schedule, asks for the PIN when a backup needs it and runs backups through
 * [BackupService]. Google's sign-in, the folder picker and the file saver are the page's: they come back as intents.
 * The backup parts are built when the card first opens ([source] is called then), not when the app starts.
 */
class AutoBackupViewModel(private val source: () -> BackupService) : MviViewModel<State, Intent, Effect>(State()) {
    private var watching: Job? = null
    private var afterPin = Then.NONE

    override fun handleIntent(intent: Intent) {
        when (intent) {
            Intent.Opened -> watch()
            Intent.PinRequested -> {
                afterPin = Then.NONE
                reduce { copy(choosingPin = true, pinFailed = false) }
            }
            Intent.PinDismissed -> {
                afterPin = Then.NONE
                reduce { copy(choosingPin = false, pinFailed = false) }
            }
            is Intent.PinSubmitted -> savePin(intent.secret)
            is Intent.LocalToggled -> toggleLocal(intent.on)
            is Intent.DriveToggled -> toggleDrive(intent.on)
            is Intent.FolderToggled -> toggleFolder(intent.on)
            Intent.ChangeFolderTapped -> emitEffect(Effect.PickFolder)
            is Intent.FolderPicked -> intent.tree?.let { keepFolder(it) }
            Intent.FolderPickerMissing -> reduce { copy(note = "This phone has no folder picker.") }
            Intent.FolderBackupNowTapped -> {
                reduce { copy(note = null) }
                withKey(Then.FOLDER_BACKUP_NOW)
            }
            is Intent.ScheduleChanged -> { source().setSchedule(intent.schedule); source().rescheduleAll() }
            is Intent.WifiOnlyChanged -> { source().setWifiOnly(intent.on); source().rescheduleAll() }
            is Intent.ChargingOnlyChanged -> { source().setChargingOnly(intent.on); source().rescheduleAll() }
            Intent.BackUpNowTapped -> backUpNow()
            Intent.SignInAgainTapped -> emitEffect(Effect.SignIn(SignInFor.BACK_UP))
            is Intent.SignInAnswered -> signedIn(intent.reason, intent.token)
            Intent.SignInUnavailable -> reduce { copy(note = "Google sign-in is not available on this phone.") }
            is Intent.ExportSetup -> export(intent.uri, intent.secret)
            Intent.ExportAnswerShown -> reduce { copy(exportSaved = null) }
        }
    }

    private fun watch() {
        if (watching != null) return
        val backup = source()
        watching = viewModelScope.launch {
            backup.view.collect { view -> reduce { copy(view = view) } }
        }
        viewModelScope.launch {
            backup.view.map { it.lastLocal to it.localEnabled }.distinctUntilChanged().collect {
                val found = backup.hasPhoneFile()
                reduce { copy(hasPhoneFile = found) }
            }
        }
    }

    /** Carries on with [then] at once when the key exists, else asks for a PIN first. */
    private fun withKey(then: Then) {
        if (source().keyReady) {
            carryOn(then)
        } else {
            afterPin = then
            reduce { copy(choosingPin = true, pinFailed = false) }
        }
    }

    private fun carryOn(then: Then) {
        val backup = source()
        when (then) {
            Then.NONE -> Unit
            Then.ENABLE_LOCAL -> {
                backup.setLocalEnabled(true)
                backup.rescheduleAll()
                runIn(BackupTrigger.SETUP, setOf(BackupMechanism.LOCAL), null)
            }
            Then.ENABLE_DRIVE -> emitEffect(Effect.SignIn(SignInFor.ENABLE_DRIVE))
            Then.PICK_FOLDER -> emitEffect(Effect.PickFolder)
            Then.FOLDER_BACKUP_NOW -> runIn(BackupTrigger.MANUAL, setOf(BackupMechanism.FOLDER), null)
            Then.BACK_UP_NOW -> {
                val view = currentState().view
                val failure = view.failure[BackupMechanism.DRIVE]?.failure
                val driveNeedsSignIn = view.driveEnabled && (failure == BackupFailure.AUTH_EXPIRED || failure == BackupFailure.NOT_SIGNED_IN)
                if (driveNeedsSignIn) emitEffect(Effect.SignIn(SignInFor.BACK_UP)) else runIn(BackupTrigger.MANUAL, currentState().places, null)
            }
        }
    }

    private fun runIn(trigger: BackupTrigger, places: Set<BackupMechanism>, token: String?) {
        viewModelScope.launch { source().run(trigger, places, token) }
    }

    private fun backUpNow() {
        reduce { copy(note = null) }
        if (currentState().places.isEmpty()) {
            reduce { copy(note = "Turn on a place to back up to, above.") }
            return
        }
        withKey(Then.BACK_UP_NOW)
    }

    private fun signedIn(reason: SignInFor, token: String?) {
        val backup = source()
        when (reason) {
            SignInFor.BACK_UP ->
                if (token == null) {
                    reduce { copy(note = "Google sign-in was not completed.") }
                } else {
                    backup.clearFailure(BackupMechanism.DRIVE)
                    runIn(BackupTrigger.MANUAL, currentState().places, token)
                }
            SignInFor.ENABLE_DRIVE ->
                if (token == null) {
                    reduce { copy(note = "Google sign-in was not completed, so Drive backup stays off.") }
                } else {
                    backup.setDriveEnabled(true)
                    backup.rescheduleAll()
                    runIn(BackupTrigger.SETUP, setOf(BackupMechanism.DRIVE), token)
                }
        }
    }

    private fun toggleLocal(on: Boolean) {
        reduce { copy(note = null) }
        val backup = source()
        if (on) {
            withKey(Then.ENABLE_LOCAL)
        } else {
            backup.setLocalEnabled(false)
            backup.clearFailure(BackupMechanism.LOCAL)
            viewModelScope.launch { backup.deleteLocalCopy() }
            backup.rescheduleAll()
            reduce { copy(note = "Android may keep the last copy it already uploaded until it is replaced.") }
        }
    }

    private fun toggleDrive(on: Boolean) {
        reduce { copy(note = null) }
        val backup = source()
        if (on) {
            withKey(Then.ENABLE_DRIVE)
        } else {
            backup.setDriveEnabled(false)
            backup.clearFailure(BackupMechanism.DRIVE)
            backup.rescheduleAll()
            reduce { copy(note = "Backups already in your Drive stay there. You can remove them in Google Drive settings under Manage apps.") }
        }
    }

    private fun toggleFolder(on: Boolean) {
        reduce { copy(note = null) }
        val backup = source()
        if (on) {
            withKey(Then.PICK_FOLDER)
        } else {
            viewModelScope.launch {
                backup.clearFolder()
                backup.rescheduleAll()
            }
            reduce { copy(note = "Files already saved in the folder stay there.") }
        }
    }

    private fun keepFolder(tree: String) {
        val backup = source()
        viewModelScope.launch {
            if (backup.chooseFolder(tree)) {
                reduce { copy(note = null) }
                backup.rescheduleAll()
                backup.run(BackupTrigger.SETUP, setOf(BackupMechanism.FOLDER))
            } else {
                reduce { copy(note = "Android would not keep access to that folder. Please pick it again.") }
            }
        }
    }

    private fun savePin(secret: CharArray) {
        reduce { copy(pinSaving = true, pinFailed = false) }
        val backup = source()
        viewModelScope.launch {
            val saved = backup.saveKey(secret)
            secret.fill(' ')
            if (saved) {
                reduce { copy(choosingPin = false, pinSaving = false) }
                backup.refresh()
                val next = afterPin
                afterPin = Then.NONE
                if (next != Then.NONE) {
                    carryOn(next)
                } else if (currentState().places.isNotEmpty()) {
                    backup.rescheduleAll()
                    runIn(BackupTrigger.MANUAL, currentState().places, null)
                }
            } else {
                reduce { copy(pinSaving = false, pinFailed = true) }
            }
        }
    }

    private fun export(uri: String, secret: CharArray) {
        reduce { copy(exporting = true, exportSaved = null) }
        val backup = source()
        viewModelScope.launch {
            val saved = backup.exportSetup(uri, secret)
            secret.fill(' ')
            reduce { copy(exporting = false, exportSaved = saved) }
        }
    }

    class Factory(private val source: () -> BackupService) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T = AutoBackupViewModel(source) as T
    }
}
