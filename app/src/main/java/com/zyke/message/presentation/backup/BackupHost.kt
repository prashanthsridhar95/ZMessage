package com.zyke.message.presentation.backup

import androidx.compose.runtime.staticCompositionLocalOf

/**
 * What the backup screens need from the activity: showing Google's own sign-in / agree screen and getting the
 * short-lived access token back ([signIn] calls back with null when it was cancelled or failed).
 */
class BackupHost(val signIn: (onToken: (String?) -> Unit) -> Unit)

val LocalBackupHost = staticCompositionLocalOf<BackupHost?> { null }
