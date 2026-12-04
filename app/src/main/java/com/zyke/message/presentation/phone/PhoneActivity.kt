package com.zyke.message.presentation.phone

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.telephony.TelephonyManager
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.core.app.ActivityCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.zyke.message.ZykeMessagesApplication
import com.zyke.message.domain.phone.incall.AppDialerRole
import com.zyke.message.domain.phone.incall.AppInCall
import com.zyke.message.domain.suite.SuiteApps
import com.zyke.message.domain.suite.SuiteLink
import com.zyke.message.presentation.dialer.WhatsAppLauncher
import com.zyke.message.presentation.phone.PhoneContract.Effect
import com.zyke.message.presentation.phone.PhoneContract.Intent as PhoneIntent
import com.zyke.message.presentation.phone.incall.DefaultPhoneOverlay
import com.zyke.message.presentation.phone.incall.DefaultPhoneViewModel
import com.zyke.message.presentation.suite.SuiteAppActivity
import java.util.Locale
import kotlinx.coroutines.launch

/**
 * Zyke Phone: Home (people, call backs, search), the dialer with a WhatsApp option, and History. Not exported, with a task of its own; its icon is the
 * `PhoneLauncher` alias and `PhoneDialActivity` brings in `tel:` links. The default phone app only if the person chose it on the Default phone app page: otherwise
 * a call is placed through the phone's own call screen (docs/SUITE.md, section 4). This class only wires the ports in and carries out what the view model asks (a permission
 * dialog, a WhatsApp chat, the settings page, a message with Undo).
 */
class PhoneActivity : SuiteAppActivity(SuiteApps.PHONE) {
    private val container get() = (application as ZykeMessagesApplication).container
    private val snackbar = SnackbarHostState()

    private val permissions = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { _ ->
        viewModel.onIntent(PhoneIntent.PermissionAnswered(emptyList()))
    }

    private val viewModel: PhoneViewModel by viewModels {
        PhoneViewModel.Factory(
            callLog = container.callLog,
            contacts = container.contacts,
            deps = PhoneDependencies(
                placer = container.callPlacer,
                navigator = com.zyke.message.domain.suite.AppSuiteNavigator,
                preferences = container.dialerPreferences,
                system = container.phoneSystem,
                demo = container.demo,
                installedApps = { WhatsAppLauncher.installed(applicationContext) },
                showRationale = { permission -> ActivityCompat.shouldShowRequestPermissionRationale(this, permission.androidName) },
                dismissals = container.callBackDismissals,
                blocker = container.numberBlocker
            ),
            link = com.zyke.message.presentation.suite.SuiteIntents.linkOf(intent),
            simIso = simCountry(),
            localeIso = Locale.getDefault().country
        )
    }

    /** The Default phone app page: its own view model, over the tabs only while it is open (the role is asked for from there, on a tap). */
    private val defaultPhone: DefaultPhoneViewModel by viewModels {
        DefaultPhoneViewModel.Factory(AppDialerRole, AppInCall.repository, container.demo)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) { viewModel.effects.collect { handle(it) } }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.getBooleanExtra(EXTRA_OPEN_DIALER, false)) viewModel.onIntent(PhoneIntent.SelectTab(PhoneContract.Tab.DIALER))
    }

    @Composable
    override fun Content(link: SuiteLink?) {
        val state by viewModel.state.collectAsStateWithLifecycle()
        LaunchedEffect(link) { if (link != null) viewModel.onIntent(PhoneIntent.Link(link)) }
        LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.onIntent(PhoneIntent.Refresh) }
        LifecycleEventEffect(Lifecycle.Event.ON_STOP) { viewModel.onIntent(PhoneIntent.CommitDelete(PhoneContract.FORCE)) }
        val photos = remember { container.contactPhotos }
        CompositionLocalProvider(LocalPhonePhotos provides photos) {
            PhoneScreen(state, snackbar, viewModel::onIntent)
            if (state.settingsOpen) PhoneSettingsOverlay(state, viewModel::onIntent) { viewModel.onIntent(PhoneIntent.CloseSettings) }
            if (state.defaultPhoneOpen) DefaultPhoneOverlay(defaultPhone) { viewModel.onIntent(PhoneIntent.CloseDefaultPhone) }
        }
    }

    private fun handle(effect: Effect) {
        when (effect) {
            is Effect.Request -> permissions.launch(effect.permissions.map { it.androidName }.toTypedArray())
            Effect.OpenAppSettings -> openSettings()
            is Effect.LaunchWhatsApp ->
                if (!WhatsAppLauncher.open(this, effect.uri, effect.packageName)) toast("Could not open WhatsApp")
            is Effect.ShowMessage -> lifecycleScope.launch { snackbar.showSnackbar(effect.text, duration = SnackbarDuration.Short) }
            is Effect.ShowDismissed -> lifecycleScope.launch {
                snackbar.currentSnackbarData?.dismiss()
                val result = snackbar.showSnackbar("Dismissed", actionLabel = "Undo", duration = SnackbarDuration.Short)
                if (result == SnackbarResult.ActionPerformed) {
                    viewModel.onIntent(PhoneIntent.UndoDismissCallBack(effect.number, effect.previous))
                }
            }
            is Effect.ShowUndo -> lifecycleScope.launch {
                val result = snackbar.showSnackbar(effect.text, actionLabel = "Undo", duration = SnackbarDuration.Long)
                viewModel.onIntent(
                    if (result == SnackbarResult.ActionPerformed) {
                        PhoneIntent.UndoDelete(effect.token)
                    } else {
                        PhoneIntent.CommitDelete(effect.token)
                    }
                )
            }
        }
    }

    private fun openSettings() {
        val page = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null))
        if (!tryStart(page)) toast("Could not open settings")
    }

    private fun tryStart(intent: Intent): Boolean = try {
        startActivity(intent)
        true
    } catch (_: android.content.ActivityNotFoundException) {
        false
    }

    private fun toast(text: String) = Toast.makeText(this, text, Toast.LENGTH_LONG).show()

    /** The country of the SIM, else of the network (a lower-case code, null without either). Needs no permission. */
    private fun simCountry(): String? = runCatching {
        val telephony = getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
        telephony?.simCountryIso?.takeIf { it.isNotBlank() } ?: telephony?.networkCountryIso?.takeIf { it.isNotBlank() }
    }.getOrNull()

    companion object {
        /** Set by [PhoneDialActivity] for a bare dial request: land on the Dialer tab instead of Home. */
        internal const val EXTRA_OPEN_DIALER = "com.zyke.message.phone.OPEN_DIALER"
    }
}
