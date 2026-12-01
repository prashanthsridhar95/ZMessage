package com.zyke.message.presentation.settings

import androidx.activity.compose.ManagedActivityResultLauncher
import androidx.compose.runtime.MutableLongState
import androidx.compose.runtime.MutableState
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.SnackbarDuration
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import com.zyke.message.presentation.common.LocalAppSnackbar
import com.zyke.message.presentation.settings.CodeSharingContract.Intent as CodeIntent
import kotlinx.coroutines.launch

/**
 * What the code sharing page keeps while it is open: which sheet or dialog is showing and what it is for, and the clock the
 * page reads. Saveable, so a rotation keeps the open sheet; [now] and [recheck] are re-read when the page comes back to the front.
 */
@Suppress("LongParameterList") // one saveable holder for every sheet and dialog the page can show
internal class CodeSharingUi(
    val now: MutableLongState,
    val recheck: MutableLongState,
    val editing: MutableState<String?>,
    /** 1: clearing the list of codes seen, 2: clearing the log of codes passed on. */
    val clearing: MutableState<Int>,
    val testing: MutableState<String?>,
    val pendingTest: MutableState<String?>,
    val pendingCode: MutableState<Boolean>,
    val codeTesting: MutableState<String?>,
    val codeTestService: MutableState<String?>,
    /** The seen row whose sender is being shared, and the people picked for it. */
    val sharing: MutableState<String?>,
    val shareTargets: MutableState<List<String>>,
    /** The page-level picker ("Choose from codes you've received") and the person it is for. */
    val picking: MutableState<Boolean>,
    val pickFor: MutableState<String?>,
    val renaming: MutableState<String?>,
    val renameText: MutableState<String>,
    val removing: MutableState<String?>
)

@Composable
internal fun rememberCodeSharingUi(): CodeSharingUi = CodeSharingUi(
    now = remember { mutableLongStateOf(System.currentTimeMillis()) },
    recheck = remember { mutableLongStateOf(0L) },
    editing = rememberSaveable { mutableStateOf<String?>(null) },
    clearing = rememberSaveable { mutableStateOf(0) },
    testing = rememberSaveable { mutableStateOf<String?>(null) },
    pendingTest = rememberSaveable { mutableStateOf<String?>(null) },
    pendingCode = rememberSaveable { mutableStateOf(false) },
    codeTesting = rememberSaveable { mutableStateOf<String?>(null) },
    codeTestService = rememberSaveable { mutableStateOf<String?>(null) },
    sharing = rememberSaveable { mutableStateOf<String?>(null) },
    shareTargets = rememberSaveable { mutableStateOf<List<String>>(emptyList()) },
    picking = rememberSaveable { mutableStateOf(false) },
    pickFor = rememberSaveable { mutableStateOf<String?>(null) },
    renaming = rememberSaveable { mutableStateOf<String?>(null) },
    renameText = rememberSaveable { mutableStateOf("") },
    removing = rememberSaveable { mutableStateOf<String?>(null) }
)

/** The permission asks of the page, and the small helpers they share (say something, open the app's settings page). */
internal class SharePermissions(
    val granted: (String) -> Boolean,
    val say: (String) -> Unit,
    val needed: Array<String>,
    val askToTurnOn: ManagedActivityResultLauncher<Array<String>, Map<String, Boolean>>,
    val askToFix: ManagedActivityResultLauncher<Array<String>, Map<String, Boolean>>,
    val askToTest: ManagedActivityResultLauncher<String, Boolean>,
    val openAppSettings: () -> Unit,
    val turnOn: () -> Unit
)

@Composable
internal fun rememberSharePermissions(viewModel: CodeSharingViewModel, ui: CodeSharingUi): SharePermissions {
    val context = LocalContext.current
    val snackbar = LocalAppSnackbar.current
    val scope = rememberCoroutineScope()
    var recheck by ui.recheck
    var testing by ui.testing
    var pendingTest by ui.pendingTest
    var pendingCode by ui.pendingCode
    var codeTesting by ui.codeTesting
    fun openAppSettings() {
        runCatching {
            context.startActivity(
                Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.fromParts("package", context.packageName, null))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }
    fun granted(permission: String) = ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
    fun turnOn() {
        viewModel.onIntent(CodeIntent.SetEnabled(true))
    }
    fun say(text: String) {
        scope.launch { snackbar.showSnackbar(text, duration = SnackbarDuration.Short) }
    }
    val needed = buildList {
        add(Manifest.permission.RECEIVE_SMS)
        add(Manifest.permission.SEND_SMS)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) add(Manifest.permission.POST_NOTIFICATIONS)
    }.toTypedArray()
    val askToTurnOn = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        recheck += 1
        if (granted(Manifest.permission.RECEIVE_SMS) && granted(Manifest.permission.SEND_SMS)) turnOn()
        else {
            say("Sharing needs permission to receive and send texts")
            // After a refusal or two Android stops asking; its settings page is the way left.
            openAppSettings()
        }
    }
    val askToFix = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        recheck += 1
        if (!(granted(Manifest.permission.RECEIVE_SMS) && granted(Manifest.permission.SEND_SMS))) openAppSettings()
    }
    val askToTest = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        recheck += 1
        if (ok) { if (pendingCode) codeTesting = pendingTest else testing = pendingTest } else openAppSettings()
        pendingTest = null
        pendingCode = false
    }
    return SharePermissions(::granted, ::say, needed, askToTurnOn, askToFix, askToTest, ::openAppSettings, ::turnOn)
}
