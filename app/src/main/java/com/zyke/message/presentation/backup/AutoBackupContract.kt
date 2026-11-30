package com.zyke.message.presentation.backup

import com.zyke.message.domain.backup.BackupMechanism
import com.zyke.message.domain.backup.BackupSchedule
import com.zyke.message.domain.backup.BackupView

/**
 * Settings: automatic backup of the person's setup. The card draws [State]; every switch, button and answer from the system
 * (the folder picker, Google's sign-in, the file saver) is an [Intent] for [AutoBackupViewModel].
 */
object AutoBackupContract {
    /** What to carry on with once a PIN exists. */
    enum class Then { NONE, ENABLE_LOCAL, ENABLE_DRIVE, PICK_FOLDER, FOLDER_BACKUP_NOW, BACK_UP_NOW }

    /** Why the page asked for Google's sign-in. */
    enum class SignInFor { ENABLE_DRIVE, BACK_UP }

    data class State(
        val view: BackupView = BackupView(),
        /** The Auto Backup file exists on this phone, so "Restore from this phone's backup" is offered. */
        val hasPhoneFile: Boolean = false,
        val note: String? = null,
        /** The PIN sheet is open. */
        val choosingPin: Boolean = false,
        val pinSaving: Boolean = false,
        val pinFailed: Boolean = false,
        /** A copy of the setup is being written to the file the person chose. */
        val exporting: Boolean = false,
        /** Whether the last copy was saved; null until the page has shown the answer ([Intent.ExportAnswerShown]). */
        val exportSaved: Boolean? = null
    ) {
        /** The places backups go to now. */
        val places: Set<BackupMechanism>
            get() = buildSet {
                if (view.localEnabled) add(BackupMechanism.LOCAL)
                if (view.driveEnabled) add(BackupMechanism.DRIVE)
                if (view.folderEnabled) add(BackupMechanism.FOLDER)
            }
    }

    sealed interface Intent {
        /** The card or the backup page is on screen: start reading the settings. */
        data object Opened : Intent
        /** "Choose a PIN" or "Change PIN": nothing is carried on with afterwards but a first backup. */
        data object PinRequested : Intent
        data object PinDismissed : Intent
        data class PinSubmitted(val secret: CharArray) : Intent
        data class LocalToggled(val on: Boolean) : Intent
        data class DriveToggled(val on: Boolean) : Intent
        data class FolderToggled(val on: Boolean) : Intent
        data object ChangeFolderTapped : Intent
        /** The folder the system picker returned (null when it was cancelled). */
        data class FolderPicked(val tree: String?) : Intent
        data object FolderPickerMissing : Intent
        data object FolderBackupNowTapped : Intent
        data class ScheduleChanged(val schedule: BackupSchedule) : Intent
        data class WifiOnlyChanged(val on: Boolean) : Intent
        data class ChargingOnlyChanged(val on: Boolean) : Intent
        data object BackUpNowTapped : Intent
        data object SignInAgainTapped : Intent
        /** Google's answer to the sign-in the page showed: the token, or null when it was not completed. */
        data class SignInAnswered(val reason: SignInFor, val token: String?) : Intent
        data object SignInUnavailable : Intent
        /** Writes an encrypted copy of the setup, sealed with [secret], to [uri]. */
        data class ExportSetup(val uri: String, val secret: CharArray) : Intent
        data object ExportAnswerShown : Intent
    }

    sealed interface Effect {
        data class SignIn(val reason: SignInFor) : Effect
        data object PickFolder : Effect
    }
}
