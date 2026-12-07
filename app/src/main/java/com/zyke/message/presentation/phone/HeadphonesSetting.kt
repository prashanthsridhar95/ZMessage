package com.zyke.message.presentation.phone

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent as AndroidIntent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.ActivityCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.zyke.message.presentation.common.Text
import com.zyke.message.presentation.common.tappable
import com.zyke.message.presentation.suite.SuiteIcon
import com.zyke.message.presentation.suite.SuiteIcons
import com.zyke.message.presentation.suite.SuiteLedger
import com.zyke.message.presentation.suite.SuiteMetrics
import com.zyke.message.presentation.suite.SuiteTheme
import com.zyke.message.presentation.suite.SuiteType
import com.zyke.message.presentation.theme.Spacing

/**
 * "Headphones, not your watch", in the Calls tray of Zyke Phone's settings. A call starts on connected headphones or earphones and never on
 * a watch; telling the two apart for sure takes the device's Bluetooth class, which Android 12 and later show only with Nearby devices. So
 * from Android 12 this row explains that and asks, on a tap only; once allowed (or before 12, where nothing needs asking) it says what
 * happens. Without it the name tells ("Galaxy Watch", "Pixel Watch"), which covers most watches.
 */
@Composable
internal fun HeadphonesSetting() {
    val context = LocalContext.current
    var allowed by remember { mutableStateOf(nearbyAllowed(context)) }
    var refused by remember { mutableStateOf(false) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        allowed = granted
        // Refused for good: Android no longer shows the question, so the next tap opens the app's settings instead.
        refused = !granted && (context as? Activity)?.let {
            !ActivityCompat.shouldShowRequestPermissionRationale(it, Manifest.permission.BLUETOOTH_CONNECT)
        } == true
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { allowed = nearbyAllowed(context) }
    SuiteLedger(inset = Spacing.lg)
    val colors = SuiteTheme.colors
    val hint = when {
        allowed -> ALLOWED_HINT
        refused -> REFUSED_HINT
        else -> ASK_HINT
    }
    val onClick: (() -> Unit)? = when {
        allowed -> null
        refused -> { { openAppSettings(context) } }
        else -> { { ask.launch(Manifest.permission.BLUETOOTH_CONNECT) } }
    }
    Row(
        Modifier.fillMaxWidth().heightIn(min = SuiteMetrics.tallRow)
            .then(if (onClick != null) Modifier.tappable(onClick, onClickLabel = TITLE, tick = true) else Modifier)
            .padding(horizontal = Spacing.lg, vertical = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(TITLE, style = SuiteType.title, maxLines = 1)
            Text(hint, style = SuiteType.caption, color = colors.muted, maxLines = 3)
        }
        if (onClick != null) SuiteIcon(SuiteIcons.Chevron, tint = colors.muted)
    }
}

private fun nearbyAllowed(context: Context): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
        context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED

private fun openAppSettings(context: Context) {
    val intent = AndroidIntent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
    runCatching { context.startActivity(intent.addFlags(AndroidIntent.FLAG_ACTIVITY_NEW_TASK)) }
}

private const val TITLE = "Headphones, not your watch"
private const val ALLOWED_HINT = "Calls start on your headphones or earphones when they are connected, never on your watch"
private const val ASK_HINT = "Allow Nearby devices so calls start on your headphones and never on your watch"
private const val REFUSED_HINT = "Turn on Nearby devices for Zyke Phone in Settings to tell your headphones from your watch"
