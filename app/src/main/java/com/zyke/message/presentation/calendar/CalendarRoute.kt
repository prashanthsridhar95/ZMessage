package com.zyke.message.presentation.calendar

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zyke.message.domain.suite.AppSuiteNavigator
import com.zyke.message.domain.suite.PermissionState
import com.zyke.message.domain.suite.SuiteLink
import com.zyke.message.domain.suite.SuiteOpenResult
import com.zyke.message.domain.suite.SuitePermission
import com.zyke.message.domain.suite.SuitePermissions
import com.zyke.message.presentation.calendar.CalendarContract.Effect
import com.zyke.message.presentation.calendar.CalendarContract.Intent
import com.zyke.message.presentation.common.LocalAppSnackbar
import com.zyke.message.presentation.common.LocalPageHost
import com.zyke.message.presentation.common.LocalSheetHost
import com.zyke.message.presentation.common.PageHost
import com.zyke.message.presentation.common.PageHostLayer
import com.zyke.message.presentation.common.PrivateSnackbarHost
import com.zyke.message.presentation.common.ProvideResponsive
import com.zyke.message.presentation.common.SheetHost
import com.zyke.message.presentation.common.SheetHostLayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** The shell of Zyke Calendar's activity: pages, sheets and the snackbar over the calendar, as every Zyke app has them. */
@Composable
fun CalendarHost(viewModel: CalendarViewModel, link: SuiteLink?) {
    val pageHost = remember { PageHost() }
    val sheetHost = remember { SheetHost() }
    val snackbar = remember { SnackbarHostState() }
    ProvideResponsive(isLowEnd = false) {
        CompositionLocalProvider(LocalPageHost provides pageHost, LocalSheetHost provides sheetHost, LocalAppSnackbar provides snackbar) {
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                CalendarRoute(viewModel, link)
                PageHostLayer(pageHost)
                SheetHostLayer(sheetHost)
                PrivateSnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 72.dp))
            }
        }
    }
}

/** Connects the screen model to the phone: the permission dialogs, the snackbar and the links that leave the app. */
@Composable
internal fun CalendarRoute(viewModel: CalendarViewModel, link: SuiteLink?) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val latest by rememberUpdatedState(state)
    val context = LocalContext.current
    val snackbar = LocalAppSnackbar.current
    val scope = rememberCoroutineScope()
    val onIntent = viewModel::onIntent

    val recheck = {
        val settings = latest.settings
        onIntent(
            Intent.PermissionsChecked(
                permissionState(context, SuitePermission.READ_CALENDAR, settings.askedRead),
                permissionState(context, SuitePermission.WRITE_CALENDAR, settings.askedWrite)
            )
        )
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { recheck() }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        if (latest.demo) onIntent(Intent.PermissionsChecked(PermissionState.GRANTED, PermissionState.GRANTED)) else recheck()
        onIntent(Intent.Refreshed(java.time.LocalDate.now()))
    }
    LaunchedEffect(link) { onIntent(Intent.LinkReceived(link)) }
    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            performEffect(effect, context, snackbar, scope, onIntent) { launcher.launch(it) }
        }
    }

    when {
        !state.permissionChecked -> Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background))
        !state.granted -> CalendarPermissionPage(state.permission, onIntent)
        else -> {
            val h24 = state.settings.clock.is24(android.text.format.DateFormat.is24HourFormat(context))
            CompositionLocalProvider(LocalH24 provides h24) {
                CalendarScreen(state, onIntent)
                CalendarOverlays(state, onIntent)
            }
        }
    }
}

/** What the system says about [permission], with whether the person was asked before (so "denied for good" is told from "not asked yet"). */
private fun permissionState(context: Context, permission: SuitePermission, asked: Boolean): PermissionState {
    val granted = ContextCompat.checkSelfPermission(context, permission.androidName) == PackageManager.PERMISSION_GRANTED
    val activity = generateSequence(context) { (it as? ContextWrapper)?.baseContext }.firstOrNull { it is Activity } as? Activity
    val rationale = activity?.let { ActivityCompat.shouldShowRequestPermissionRationale(it, permission.androidName) } ?: false
    return SuitePermissions.resolve(granted, asked, rationale)
}

/** What an [effect] of the model does on the phone: a dialog, a snackbar, a link out of the app. Each starts from a tap, never by itself. */
private fun performEffect(
    effect: Effect,
    context: Context,
    snackbar: SnackbarHostState,
    scope: CoroutineScope,
    onIntent: (Intent) -> Unit,
    requestPermissions: (Array<String>) -> Unit
) {
    when (effect) {
        is Effect.RequestPermissions -> requestPermissions(effect.permissions.map { it.androidName }.toTypedArray())
        Effect.OpenAppSettings -> CalendarLaunch.appSettings(context)
        is Effect.Say -> scope.launch { snackbar.showSnackbar(effect.message) }
        is Effect.ShowUndo -> scope.launch {
            val result = snackbar.showSnackbar(effect.message, actionLabel = "Undo", duration = SnackbarDuration.Long)
            if (result == SnackbarResult.ActionPerformed) onIntent(Intent.UndoTapped)
        }
        is Effect.Open -> {
            val result = AppSuiteNavigator.open(effect.link)
            if (result == SuiteOpenResult.UNAVAILABLE) scope.launch { snackbar.showSnackbar("Nothing on this phone can open that") }
        }
        is Effect.OpenApp -> AppSuiteNavigator.openApp(effect.app)
        is Effect.OpenMap -> {
            if (!CalendarLaunch.map(context, effect.query)) scope.launch { snackbar.showSnackbar("No map app found") }
        }
        is Effect.OpenUrl -> {
            if (!CalendarLaunch.url(context, effect.url)) scope.launch { snackbar.showSnackbar("Nothing on this phone can open that link") }
        }
        is Effect.CopyText -> CalendarLaunch.copy(context, effect.text)
        is Effect.ShareIcs -> com.zyke.message.presentation.settings.ReportSharing.share(
            context, effect.fileName, effect.text, "text/calendar", "Event from Zyke Calendar"
        )
        Effect.OpenAccountSettings -> AppSuiteNavigator.openAccountSettings()
    }
}
