package com.zyke.message.di

import android.content.Context
import com.zyke.message.data.images.ImageStore

/** Backup and restore: the hub, and the port the backup screens and the Welcome step use. */
interface BackupParts {
    val backup: com.zyke.message.data.backup.BackupHub
    /** The backup screens' port over [backup]; built when a backup screen first asks. */
    val backupService: com.zyke.message.domain.backup.BackupService
    /** The same for the Welcome step, which must open the app even when the backup parts cannot be built: it then answers "Start fresh" and offers no restore. */
    val welcomeBackupService: com.zyke.message.domain.backup.BackupService
}

internal class BackupModule(private val context: Context, private val demo: Boolean, private val imageStore: () -> ImageStore) : BackupParts {
    override val backup by lazy {
        com.zyke.message.data.backup.BackupHub(context, imageStore(), if (demo) null else com.zyke.message.data.backup.FirstRun.step("drive auth", null) { com.zyke.message.data.backup.GmsDriveAuth(context) })
    }
    override val backupService: com.zyke.message.domain.backup.BackupService by lazy { com.zyke.message.data.backup.BackupHubService(backup, context) }
    override val welcomeBackupService: com.zyke.message.domain.backup.BackupService by lazy {
        com.zyke.message.data.backup.FirstRun.step<com.zyke.message.domain.backup.BackupService>("welcome hub", com.zyke.message.data.backup.WelcomeOnlyBackupService(context)) { backupService }
    }
}
