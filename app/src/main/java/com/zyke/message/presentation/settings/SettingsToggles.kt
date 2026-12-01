package com.zyke.message.presentation.settings

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import com.zyke.message.domain.device.AppCodeAlerts
import com.zyke.message.domain.device.CodeAlertChannels
import com.zyke.message.presentation.common.AppButton
import com.zyke.message.presentation.common.ButtonStyle
import com.zyke.message.presentation.common.LearnMore
import com.zyke.message.presentation.dashboard.components.SectionCard
import com.zyke.message.presentation.messages.components.Caption
import com.zyke.message.presentation.messages.components.RowTitle
import com.zyke.message.presentation.settings.SettingsContract.Intent
import com.zyke.message.presentation.theme.Spacing
import kotlinx.coroutines.launch

/** Ask for the phone's fingerprint, face or screen lock when coming back to the app; needs a screen lock to exist. */
@Composable
internal fun AppLockToggle(enabled: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val hasScreenLock = remember {
        (context.getSystemService(android.content.Context.KEYGUARD_SERVICE) as android.app.KeyguardManager).isDeviceSecure
    }
    ToggleRow(
        title = "Lock the app",
        description = if (hasScreenLock) {
            "Asks for your screen lock on return"
        } else {
            "Needs a screen lock on the phone"
        },
        checked = enabled && hasScreenLock,
        onCheckedChange = { if (hasScreenLock) onChange(it) },
        modifier = modifier
    )
}

/** The morning digest needs permission to show notifications on newer Android, asked for only when it is switched on. */
@Composable
internal fun MorningDigestToggle(
    enabled: Boolean,
    onChange: (Boolean) -> Unit,
    title: String = "Morning digest",
    description: String = "A short summary at about 8 AM",
    learnMore: String? = null
) {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted -> onChange(granted) }
    ToggleRow(
        title = title,
        description = description,
        learnMore = learnMore,
        checked = enabled,
        onCheckedChange = { wanted ->
            val allowed = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
            when {
                !wanted -> onChange(false)
                allowed -> onChange(true)
                else -> launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    )
}

/**
 * Says whether a one-time code that arrives now would be announced, and if not, why and the one tap that fixes it
 * (or opens the system page that does). A test button posts a made-up code so the person can see for themselves.
 */
@Composable
internal fun CodeAlertStatus(switchedOn: Boolean, readingPaused: Boolean, onTurnOn: () -> Unit, onResume: () -> Unit, onSendTest: () -> Unit) {
    val context = LocalContext.current
    var recheck by remember { mutableStateOf(0) }
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    // Coming back from the system's settings page looks again.
    androidx.compose.runtime.DisposableEffect(lifecycle) {
        val watcher = androidx.lifecycle.LifecycleEventObserver { _, event -> if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) recheck += 1 }
        lifecycle.addObserver(watcher)
        onDispose { lifecycle.removeObserver(watcher) }
    }
    val facts = remember(switchedOn, readingPaused, recheck) { AppCodeAlerts.facts(switchedOn, readingPaused) }
    val problem = com.zyke.message.domain.device.CodeAlertHealth.problem(facts)

    fun openSystem(intent: android.content.Intent) {
        val launch = intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(launch) }.onFailure {
            runCatching {
                context.startActivity(
                    android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.fromParts("package", context.packageName, null))
                        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
        }
    }
    fun appNotifications() = android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
        .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName)
    val allPermissions = buildList {
        add(Manifest.permission.RECEIVE_SMS)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) add(Manifest.permission.POST_NOTIFICATIONS)
    }.toTypedArray()
    val asker = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { results ->
        recheck += 1
        val missing = allPermissions.filter { results[it] != true }
        when {
            missing.isEmpty() -> onTurnOn()
            // Android stops showing its prompt after a refusal or two; the settings page is the way left.
            else -> openSystem(
                if (Manifest.permission.POST_NOTIFICATIONS in missing) appNotifications()
                else android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.fromParts("package", context.packageName, null))
            )
        }
    }
    val title: String
    val detail: String
    val action: String?
    val run: () -> Unit
    when (problem) {
        null -> { title = "Code alerts are on"; detail = "A one-time code is announced with a Copy code button the moment it arrives."; action = null; run = {} }
        com.zyke.message.domain.device.CodeAlertProblem.SWITCHED_OFF -> {
            title = "Code alerts are off"; detail = "Turn on the buttons below to hear about codes."
            action = "Turn on"; run = {
                val allowed = allPermissions.all { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }
                if (allowed) onTurnOn() else asker.launch(allPermissions)
            }
        }
        com.zyke.message.domain.device.CodeAlertProblem.READING_PAUSED -> {
            title = "Code alerts are paused"; detail = "Reading is paused, so new codes are not announced."; action = "Resume reading"; run = onResume
        }
        com.zyke.message.domain.device.CodeAlertProblem.CANNOT_HEAR_TEXTS -> {
            title = "Code alerts cannot hear new texts"; detail = "Allow SMS access so a code can be announced when it arrives."; action = "Allow SMS access"
            run = { asker.launch(allPermissions) }
        }
        com.zyke.message.domain.device.CodeAlertProblem.NOTIFICATIONS_BLOCKED -> {
            title = "Code alerts are off: notifications are blocked"; detail = "Android is not letting this app show notifications, so a code will not appear."
            action = "Open notification settings"; run = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                ) asker.launch(allPermissions) else openSystem(appNotifications())
            }
        }
        com.zyke.message.domain.device.CodeAlertProblem.CHANNEL_OFF -> {
            title = "Code alerts are off: the code channel is muted"; detail = "The One-time codes notification category is turned off in Android's settings."
            action = "Open notification settings"; run = {
                AppCodeAlerts.ensureChannels()
                openSystem(
                    android.content.Intent(android.provider.Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                        .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName)
                        .putExtra(android.provider.Settings.EXTRA_CHANNEL_ID, CodeAlertChannels.CODE)
                )
            }
        }
    }
    Column(Modifier.fillMaxWidth().padding(bottom = Spacing.md), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        RowTitle(title, color = if (problem == null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error)
        Caption(detail, maxLines = 2)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            if (action != null) AppButton(action, run, Modifier.weight(1f))
            // A test only means something when it can arrive.
            if (problem == null || problem == com.zyke.message.domain.device.CodeAlertProblem.SWITCHED_OFF) {
                AppButton(
                    "Send a test code", onSendTest,
                    Modifier.weight(1f), style = if (action != null) ButtonStyle.OUTLINE else ButtonStyle.PRIMARY
                )
            }
        }
    }
}

/**
 * "Copy code" and "Pay" buttons the moment a code or card bill arrives. It needs permission to hear about new
 * texts and to show notifications, and both are asked for only when this is switched on.
 */
@Composable
internal fun LiveAlertsToggle(enabled: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val permissions = buildList {
        add(Manifest.permission.RECEIVE_SMS)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) add(Manifest.permission.POST_NOTIFICATIONS)
    }.toTypedArray()
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { results ->
        onChange(permissions.all { results[it] == true })
    }
    ToggleRow(
        title = "Copy-code and Pay buttons",
        description = "A Copy code or Pay button the moment one arrives",
        checked = enabled,
        onCheckedChange = { wanted ->
            val allowed = permissions.all { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }
            when {
                !wanted -> onChange(false)
                allowed -> onChange(true)
                else -> launcher.launch(permissions)
            }
        },
        modifier = modifier
    )
}

/** RCS chats are not in the SMS provider; the only way to see them is the messaging app's notifications. */
@Composable
internal fun RcsSection(topUps: Int, onShown: () -> Unit) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { onShown() }
    SectionCard("RCS messages") {
        // Whether the reader is on, and what it has caught, so a missing top-up can be traced.
        val enabled = androidx.core.app.NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)
        Caption(
            (if (enabled) "Notification access is on" else "Notification access is off") +
                " · $topUps UPI Lite top-up${if (topUps == 1) "" else "s"} caught from Google Pay",
            maxLines = 2
        )
        LearnMore("Adds new chats from Google and Samsung Messages, and UPI Lite top-ups from Google Pay so they count as spending.")
        AppButton(
            text = "Notification access",
            onClick = {
                runCatching {
                    context.startActivity(
                        android.content.Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                }
            },
            style = ButtonStyle.OUTLINE,
            modifier = Modifier.padding(top = Spacing.md)
        )
    }
}
