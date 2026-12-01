package com.zyke.message.presentation.phone

import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

/**
 * Whether the clipboard holds plain text, found out from its description only: the content is never read here, so Android 12 and later show no
 * "pasted from clipboard" notice. The content is read once, when the person taps Paste.
 */
internal fun clipboardHasText(context: Context): Boolean {
    val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return false
    return runCatching {
        manager.hasPrimaryClip() && manager.primaryClipDescription?.hasMimeType(ClipDescription.MIMETYPE_TEXT_PLAIN) == true
    }.getOrDefault(false)
}

/**
 * [clipboardHasText], kept current: checked when the number changes, when the app comes back to the front and when the window gets focus (before
 * that, Android hides the clipboard from an app).
 */
@Composable
internal fun rememberClipboardHasText(numberTyped: Boolean): Boolean {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val focused = LocalWindowInfo.current.isWindowFocused
    var has by remember { mutableStateOf(false) }
    LaunchedEffect(numberTyped, focused) { has = clipboardHasText(context) }
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) has = clipboardHasText(context) }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    return has
}
