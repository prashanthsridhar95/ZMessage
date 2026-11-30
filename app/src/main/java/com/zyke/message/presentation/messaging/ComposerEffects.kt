package com.zyke.message.presentation.messaging

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.provider.ContactsContract
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.zyke.message.presentation.common.LocalOpenSettings
import com.zyke.message.presentation.settings.SettingsDeepLink

/**
 * Carries out the composer's one-shot effects: the system contact picker (no contacts permission: the picker hands over only the one number
 * chosen), the SEND_SMS permission request, the clipboard, the share sheet, a short note, and the way to the Default messaging app page. It
 * also tells the composer when the screen comes back to the front, because the default app may have been changed in Android's settings.
 */
@Composable
fun ComposerEffects(viewModel: ComposerViewModel) {
    val context = LocalContext.current
    val openSettings = LocalOpenSettings.current
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val uri = result.data?.data
        if (uri != null) {
            val number = runCatching {
                context.contentResolver.query(uri, arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER), null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0).orEmpty() else ""
                }.orEmpty()
            }.getOrDefault("")
            if (number.isNotBlank()) viewModel.onIntent(ComposerContract.Intent.ContactPicked(number))
        }
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        viewModel.onIntent(ComposerContract.Intent.PermissionResult(granted))
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.onIntent(ComposerContract.Intent.Refresh) }
    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                ComposerContract.Effect.LaunchContactPicker ->
                    runCatching { picker.launch(Intent(Intent.ACTION_PICK, ContactsContract.CommonDataKinds.Phone.CONTENT_URI)) }
                        .onFailure { Toast.makeText(context, "No contacts app found. Type the number instead.", Toast.LENGTH_SHORT).show() }
                ComposerContract.Effect.AskSendPermission -> permission.launch(Manifest.permission.SEND_SMS)
                ComposerContract.Effect.OpenDefaultPage -> {
                    SettingsDeepLink.pending = DEFAULT_PAGE
                    openSettings()
                }
                is ComposerContract.Effect.CopyToClipboard -> {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText("Message", effect.text))
                    Toast.makeText(context, "Copied", Toast.LENGTH_SHORT).show()
                }
                is ComposerContract.Effect.ShareText -> {
                    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, effect.text)
                    runCatching { context.startActivity(Intent.createChooser(send, null)) }
                }
                is ComposerContract.Effect.Message -> Toast.makeText(context, effect.text, Toast.LENGTH_SHORT).show()
            }
        }
    }
}

/** The name of the Settings page (see SettingsGroup) that explains the default messaging app. */
const val DEFAULT_PAGE = "DEFAULT_SMS"
