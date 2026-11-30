package com.zyke.message.domain.backup

import java.time.Instant

/** Why a backup did not happen, as a class (never the details), with the sentence the person reads. */
enum class BackupFailure(val message: String, val retrySoon: Boolean) {
    NOT_SIGNED_IN("Not signed in to Google. Sign in to back up to Google Drive.", false),
    AUTH_EXPIRED("Google sign-in expired. Sign in again.", false),
    NO_NETWORK("No network connection. It will try again.", true),
    NO_KEY("Backups need your PIN set up again. Choose a PIN to continue.", false),
    DRIVE_FULL("Your Google Drive is full.", false),
    DRIVE_ERROR("Google Drive did not accept the backup. It will try again later.", true),
    STORAGE("The backup could not be saved on this phone.", true),
    FOLDER_LOST("The backup folder is not available any more (it was removed, or the permission was taken back). Pick the folder again.", false),
    FOLDER_FULL("There is no space left to save the backup in the folder.", false),
    UNKNOWN("The backup did not work. It will try again later.", true)
}

class BackupFailureException(val failure: BackupFailure) : Exception(failure.name)

/** The backup holds no usable setup (the file opened, but what is inside cannot be read back). */
class InvalidBackupSetupException : Exception("The backup does not contain a usable setup.")

enum class BackupMechanism(val label: String) {
    LOCAL("This phone"),
    DRIVE("Google Drive"),
    FOLDER("Folder")
}

enum class BackupTrigger { SCHEDULE, MANUAL, FOREGROUND, SETUP }

/** What happened the last time a place was backed up to. */
data class BackupResult(val at: Instant, val sizeBytes: Long)

data class BackupFailureNote(val at: Instant, val failure: BackupFailure)

/** Everything the backup screen and scheduler need to know, in one immutable value. */
data class BackupView(
    val schedule: BackupSchedule = BackupSchedule(),
    /** Option A: keep the Auto Backup file on this phone fresh (Android uploads it by itself). */
    val localEnabled: Boolean = false,
    /** Option B: upload to the person's own Google Drive private app folder. Off until switched on. */
    val driveEnabled: Boolean = false,
    /** Option C: also write a dated file into a folder the person chose. Needs no sign-in and no network. */
    val folderEnabled: Boolean = false,
    /** Short readable name of that folder (for example "Download/Zyke"); empty when none is chosen. */
    val folderLabel: String = "",
    val wifiOnly: Boolean = true,
    val chargingOnly: Boolean = false,
    val keyReady: Boolean = false,
    val lastLocal: BackupResult? = null,
    val lastDrive: BackupResult? = null,
    val lastFolder: BackupResult? = null,
    val failure: Map<BackupMechanism, BackupFailureNote> = emptyMap(),
    val running: Boolean = false,
    val picturesSkipped: Boolean = false
) {
    fun result(m: BackupMechanism): BackupResult? = when (m) {
        BackupMechanism.LOCAL -> lastLocal
        BackupMechanism.DRIVE -> lastDrive
        BackupMechanism.FOLDER -> lastFolder
    }
    fun enabled(m: BackupMechanism): Boolean = when (m) {
        BackupMechanism.LOCAL -> localEnabled
        BackupMechanism.DRIVE -> driveEnabled
        BackupMechanism.FOLDER -> folderEnabled
    }
    fun lastSuccess(m: BackupMechanism): Instant? = result(m)?.at
    fun lastFailure(m: BackupMechanism): Instant? = failure[m]?.at
}

/** What reading a file the person chose gave: its text, or the sentence to tell them why not. */
sealed interface ChosenFile {
    class Text(val text: String) : ChosenFile
    class Rejected(val message: String) : ChosenFile
}

/** A backup that has been opened with the right PIN and checked, ready to replace the setup. Holds no secret except the derived key. */
interface PreparedRestore {
    val createdAt: Long
    val pictureCount: Int
}

/** A backup file found on the phone and when it was made (0 when unknown). */
class FoundBackup(val text: String, val madeAt: Long)
