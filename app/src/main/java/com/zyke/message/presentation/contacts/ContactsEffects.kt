package com.zyke.message.presentation.contacts

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue

private const val WRITE_CONTACTS = "android.permission.WRITE_CONTACTS"

/**
 * The first time a screen needs to change a contact it calls the returned function with what to do once allowed: the system dialog for
 * WRITE_CONTACTS opens, and [onGranted] gets that value back when the person says yes ([onDenied] otherwise). Never asked earlier.
 */
@Composable
fun <T : Any> rememberWriteGate(onGranted: (T) -> Unit, onDenied: () -> Unit): (T) -> Unit {
    var pending by remember { mutableStateOf<T?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val then = pending
        pending = null
        if (granted && then != null) onGranted(then) else onDenied()
    }
    return { then ->
        pending = then
        launcher.launch(WRITE_CONTACTS)
    }
}

/** Opens the system page of this app's permissions. */
internal fun openAppSettings(context: Context) {
    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
    startQuietly(context, intent)
}

/** Writes a message to [address] in the person's email app; nothing is sent until they send it there. */
internal fun writeEmail(context: Context, address: String) {
    startQuietly(context, Intent(Intent.ACTION_SENDTO, Uri.fromParts("mailto", address, null)))
}

/** Puts [text] on the clipboard, labelled [label] (the system shows its own confirmation on newer phones; the page says it too). */
internal fun copyToClipboard(context: Context, label: String, text: String) {
    val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    try {
        manager.setPrimaryClip(ClipData.newPlainText(label, text))
    } catch (_: RuntimeException) {
        // A refused or oversized clip (SecurityException, TransactionTooLargeException): nothing was copied, nothing to crash for.
    }
}

/** Shows [address] on the person's map app (a `geo:` search; nothing is sent until they choose a map). */
internal fun openMap(context: Context, address: String) {
    startQuietly(context, Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(address))))
}

/** Opens [url] in the browser; a bare address gets https. */
internal fun openWebsite(context: Context, url: String) {
    val full = if (url.contains("://")) url else "https://$url"
    val target = try {
        Uri.parse(full)
    } catch (_: RuntimeException) {
        return
    }
    startQuietly(context, Intent(Intent.ACTION_VIEW, target))
}

/** Offers the contact's vCard text to the system share sheet. */
internal fun shareContact(context: Context, name: String, vcard: String) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_SUBJECT, name).putExtra(Intent.EXTRA_TEXT, vcard)
    startQuietly(context, Intent.createChooser(send, name))
}

/** The one way this app starts another: no app for it, a refusal or an oversized extra is "nothing happened", never a crash. */
private fun startQuietly(context: Context, intent: Intent) {
    if (context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    try {
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        // No app for it on this phone: nothing to show, nothing to log.
    } catch (_: SecurityException) {
        // The other app does not take it.
    } catch (_: RuntimeException) {
        // A bad address, an oversized extra.
    }
}
