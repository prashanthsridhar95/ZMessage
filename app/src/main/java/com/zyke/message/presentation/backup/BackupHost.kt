package com.zyke.message.presentation.backup

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import com.zyke.message.data.backup.BackupHub

/**
 * What the backup screens need from the activity: showing Google's own sign-in / agree screen and getting the
 * short-lived access token back ([signIn] calls back with null when it was cancelled or failed).
 */
class BackupHost(val signIn: (onToken: (String?) -> Unit) -> Unit)

val LocalBackupHost = staticCompositionLocalOf<BackupHost?> { null }

/** Builds the backup parts when asked (they are made on first use); provided once by MainActivity so no composable reaches the container. */
val LocalBackupHub = staticCompositionLocalOf<() -> BackupHub> { error("MainActivity provides the backup hub") }

@Composable
internal fun rememberBackupHub(): BackupHub {
    val source = LocalBackupHub.current
    return androidx.compose.runtime.remember(source) { source() }
}
