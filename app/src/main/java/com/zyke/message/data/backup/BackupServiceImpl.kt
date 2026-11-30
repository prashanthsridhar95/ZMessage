package com.zyke.message.data.backup

import android.content.Context
import android.net.Uri
import com.zyke.message.data.repository.TourSeenRepositoryImpl
import com.zyke.message.domain.backup.BackupCrypto
import com.zyke.message.domain.backup.BackupFailure
import com.zyke.message.domain.backup.BackupFailureException
import com.zyke.message.domain.backup.BackupMechanism
import com.zyke.message.domain.backup.BackupSchedule
import com.zyke.message.domain.backup.BackupService
import com.zyke.message.domain.backup.BackupTrigger
import com.zyke.message.domain.backup.BackupView
import com.zyke.message.domain.backup.ChosenFile
import com.zyke.message.domain.backup.FoundBackup
import com.zyke.message.domain.backup.InvalidBackupSetupException
import com.zyke.message.domain.backup.PreparedRestore
import com.zyke.message.domain.backup.RemoteBackup
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext

/** The backup screens' view of [BackupHub]: the preferences, the runner, the key, the folder, Drive and the restorer behind one domain port. */
class BackupServiceImpl(private val hub: BackupHub, context: Context) : BackupService {
    private val app = context.applicationContext

    override val view: StateFlow<BackupView> get() = hub.prefs.view
    override val restoreAvailable: Boolean get() = true
    override val keyReady: Boolean get() = hub.keys.has()
    override val driveAvailable: Boolean get() = hub.drive != null

    override fun refresh() = hub.prefs.refresh()
    override fun setSchedule(schedule: BackupSchedule) = hub.prefs.setSchedule(schedule)
    override fun setLocalEnabled(on: Boolean) = hub.prefs.setLocalEnabled(on)
    override fun setDriveEnabled(on: Boolean) = hub.prefs.setDriveEnabled(on)
    override fun setWifiOnly(on: Boolean) = hub.prefs.setWifiOnly(on)
    override fun setChargingOnly(on: Boolean) = hub.prefs.setChargingOnly(on)
    override fun clearFailure(place: BackupMechanism) = hub.prefs.clearFailure(place)
    override fun rescheduleAll() = hub.scheduler.rescheduleAll()

    override suspend fun run(trigger: BackupTrigger, places: Set<BackupMechanism>, driveToken: String?): Map<BackupMechanism, Boolean> =
        hub.runner.run(trigger, places, driveToken)

    override suspend fun hasPhoneFile(): Boolean = withContext(Dispatchers.IO) { hub.engine.localFile.isFile }

    override suspend fun deleteLocalCopy() = withContext(Dispatchers.IO) { hub.engine.deleteLocal() }

    override suspend fun chooseFolder(tree: String): Boolean = withContext(Dispatchers.IO) {
        val uri = Uri.parse(tree)
        val previous = hub.prefs.folderTree
        if (!hub.folder.takeAccess(uri)) {
            false
        } else {
            if (previous != null && previous != tree) hub.folder.releaseAccess(previous)
            hub.prefs.setFolder(tree, hub.folder.labelFor(uri))
            hub.prefs.clearFailure(BackupMechanism.FOLDER)
            true
        }
    }

    override suspend fun clearFolder() {
        val old = hub.prefs.folderTree
        hub.prefs.clearFolder()
        hub.prefs.clearFailure(BackupMechanism.FOLDER)
        withContext(Dispatchers.IO) { hub.folder.releaseAccess(old) }
    }

    override suspend fun saveKey(secret: CharArray): Boolean = withContext(Dispatchers.Default) {
        runCatching {
            val material = BackupCrypto.newKeyMaterial(secret)
            hub.keys.save(material)
            material.wipe()
        }.isSuccess
    }

    override suspend fun exportSetup(uri: String, secret: CharArray): Boolean = withContext(Dispatchers.Default) {
        runCatching {
            val file = BackupCrypto.encrypt(PrefsBackup.capture(app), secret)
            app.contentResolver.openOutputStream(Uri.parse(uri), "wt")?.use { it.write(file.toByteArray(Charsets.UTF_8)) } != null
        }.getOrDefault(false)
    }

    override suspend fun findPhoneBackup(): FoundBackup? = withContext(Dispatchers.IO) {
        hub.engine.readLocalOrNull()?.let { text -> hub.restorer.createdAt(text)?.let { FoundBackup(text, it) } }
    }

    override suspend fun readChosenFile(uri: String): ChosenFile = withContext(Dispatchers.IO) { hub.restorer.readChosenFile(Uri.parse(uri)) }

    override suspend fun createdAt(file: String): Long? = withContext(Dispatchers.Default) { hub.restorer.createdAt(file) }

    @Throws(BackupFailureException::class)
    override suspend fun listDrive(token: String?): List<RemoteBackup> = hub.drive?.list(token).orEmpty()

    @Throws(BackupFailureException::class)
    override suspend fun downloadDrive(id: String, token: String?): String =
        hub.drive?.download(id, token) ?: throw BackupFailureException(BackupFailure.NOT_SIGNED_IN)

    override suspend fun prepare(file: String, secret: CharArray): PreparedRestore =
        try {
            hub.restorer.prepare(file, secret)
        } catch (e: PrefsBackup.InvalidSnapshotException) {
            throw InvalidBackupSetupException()
        }

    override suspend fun hasSetupData(): Boolean = withContext(Dispatchers.IO) { PrefsBackup.hasSetupData(app) }

    override suspend fun apply(prepared: PreparedRestore, replacingExisting: Boolean): Boolean = withContext(Dispatchers.Default) {
        val applied = runCatching { hub.restorer.apply(prepared) }.isSuccess
        // A restored phone is not new here: the tour is not replayed.
        if (applied && replacingExisting) TourSeenRepositoryImpl.markRestored(app)
        applied
    }

    override fun welcomeOnScreen(on: Boolean) { FirstRun.welcomeOnScreen = on }

    override fun welcomeDone(why: String) = FirstRun.markDone(app, why)

    override suspend fun phoneBackupMadeAt(): Long? = FirstRun.step("welcome look for phone backup", null) {
        withContext(Dispatchers.IO) { hub.engine.readLocalOrNull()?.let { hub.restorer.createdAt(it) } }
    }
}

/** What the Welcome step has when the backup parts cannot be built: it can be answered, and nothing can be restored. */
class WelcomeOnlyBackupService(context: Context) : BackupService {
    private val app = context.applicationContext
    override val view: StateFlow<BackupView> = kotlinx.coroutines.flow.MutableStateFlow(BackupView())
    override fun welcomeOnScreen(on: Boolean) { FirstRun.welcomeOnScreen = on }
    override fun welcomeDone(why: String) = FirstRun.markDone(app, why)
}
