package com.zyke.message.presentation.phone.recording

import android.Manifest
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember

/**
 * The one place the microphone permission is asked, and only from the explanation sheet's Allow button (never at start-up, never by itself).
 * Call it while the activity is being created; [onResult] gets the system's answer. Returns the function that opens the system dialog.
 */
fun registerMicrophoneRequest(activity: ComponentActivity, onResult: (Boolean) -> Unit): () -> Unit {
    val launcher = activity.registerForActivityResult(ActivityResultContracts.RequestPermission(), onResult)
    return { launcher.launch(Manifest.permission.RECORD_AUDIO) }
}

/** The same request for a page that is not an activity's own (the Call recording settings page): returns the function the Allow button calls. */
@Composable
fun rememberMicrophoneRequest(onResult: (Boolean) -> Unit): () -> Unit {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission(), onResult)
    return remember(launcher) { { launcher.launch(Manifest.permission.RECORD_AUDIO) } }
}
