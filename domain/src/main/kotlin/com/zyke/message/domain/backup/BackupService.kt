package com.zyke.message.domain.backup

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * What the backup screens ask of the backup machinery: the settings and the record of the last runs, running a backup,
 * choosing the PIN, and bringing a backup back from this phone, Google Drive or a file. Presentation sees only this; the data
 * layer implements it (files, preferences, the key store, Google Drive). Nothing here logs or returns a secret.
 */
interface BackupService {
    val view: StateFlow<BackupView>
    /** A PIN or passphrase has been chosen, so a scheduled backup can run without asking. */
    val keyReady: Boolean get() = false
    /** The backup parts could be built, so a backup can be looked for and restored. */
    val restoreAvailable: Boolean get() = false
    /** Google Drive can be used on this build of the app. */
    val driveAvailable: Boolean get() = false

    fun refresh() = Unit
    fun setSchedule(schedule: BackupSchedule) = Unit
    fun setLocalEnabled(on: Boolean) = Unit
    fun setDriveEnabled(on: Boolean) = Unit
    fun setWifiOnly(on: Boolean) = Unit
    fun setChargingOnly(on: Boolean) = Unit
    fun clearFailure(place: BackupMechanism) = Unit
    /** Tells the scheduler that the schedule or the places changed. */
    fun rescheduleAll() = Unit

    /** Backs up to [places]; which of them worked. [driveToken] is for a run the person started after signing in on screen. */
    suspend fun run(trigger: BackupTrigger, places: Set<BackupMechanism>, driveToken: String? = null): Map<BackupMechanism, Boolean> = emptyMap()
    /** The Auto Backup file on this phone exists. */
    suspend fun hasPhoneFile(): Boolean = false
    suspend fun deleteLocalCopy() = Unit
    /** Remembers the folder at [tree] (an address the system gave) and keeps access to it; false when the system would not. */
    suspend fun chooseFolder(tree: String): Boolean = false
    /** Forgets the chosen folder and gives the access back. */
    suspend fun clearFolder() = Unit
    /** Makes and keeps the key from [secret] (a PIN or passphrase); false when the phone's key store refused. */
    suspend fun saveKey(secret: CharArray): Boolean = false
    /** Writes an encrypted copy of the setup, sealed with [secret], to the file at [uri]. */
    suspend fun exportSetup(uri: String, secret: CharArray): Boolean = false

    suspend fun findPhoneBackup(): FoundBackup? = null
    suspend fun readChosenFile(uri: String): ChosenFile = ChosenFile.Rejected("That file could not be read.")
    /** When the file was made, read without any PIN; null when it is not a backup. */
    suspend fun createdAt(file: String): Long? = null
    @Throws(BackupFailureException::class)
    suspend fun listDrive(token: String?): List<RemoteBackup> = emptyList()
    @Throws(BackupFailureException::class)
    suspend fun downloadDrive(id: String, token: String?): String = throw BackupFailureException(BackupFailure.UNKNOWN)
    /** Opens [file] with [secret]; a wrong secret waits a second before saying so. Throws [BackupException] or [InvalidBackupSetupException]. */
    suspend fun prepare(file: String, secret: CharArray): PreparedRestore = throw InvalidBackupSetupException()
    /** There is already a setup on this phone that a restore would replace. */
    suspend fun hasSetupData(): Boolean = false
    /** Puts [prepared] in place; [replacingExisting] when it replaces a setup the person confirmed (the tour is not replayed then). */
    suspend fun apply(prepared: PreparedRestore, replacingExisting: Boolean): Boolean = false

    /** The Welcome step is on screen (a crash then gives it up for good). */
    fun welcomeOnScreen(on: Boolean) = Unit
    /** The Welcome step has been answered. */
    fun welcomeDone(why: String) = Unit
    /** When the backup file Android brought back was made (0 when unknown); null when there is none. */
    suspend fun phoneBackupMadeAt(): Long? = null
}

/** Backup is not available (previews, tests, a build without it). */
object NoBackupService : BackupService {
    override val view: StateFlow<BackupView> = MutableStateFlow(BackupView())
}
