package com.zyke.message.presentation.phone.recording

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember

/**
 * The one place the microphone permission is asked, and only from the explanation sheet's Allow button (never at start-up, never by itself).
 * [onResult] gets the system's answer. Returns the function the button calls.
 */
@Composable
fun rememberMicrophoneRequest(onResult: (Boolean) -> Unit): () -> Unit {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission(), onResult)
    return remember(launcher) { { launcher.launch(Manifest.permission.RECORD_AUDIO) } }
}
