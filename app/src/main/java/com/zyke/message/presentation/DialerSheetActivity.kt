package com.zyke.message.presentation

import android.content.Context
import android.os.Build
import android.os.Bundle
import android.telephony.TelephonyManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.zyke.message.ZykeMessagesApplication
import com.zyke.message.domain.model.ThemeMode
import com.zyke.message.presentation.dialer.DialerContract.Effect
import com.zyke.message.presentation.dialer.DialerSheet
import com.zyke.message.presentation.dialer.DialerViewModel
import com.zyke.message.presentation.dialer.WhatsAppLauncher
import com.zyke.message.presentation.motion.LocalHapticsEnabled
import com.zyke.message.presentation.theme.ZykeMessageTheme
import java.util.Locale
import kotlinx.coroutines.launch

/**
 * The screen behind the "Chat on WhatsApp" home-screen widget: a transparent, edge-to-edge activity that shows nothing but a bottom
 * sheet with a dial pad. Dismissing the sheet (a swipe down, a tap outside it, Back) ends the activity, so the person is back on
 * the launcher; opening the chat ends it too. It is not exported, stays out of Recents and has a task of its own, so it never
 * brings the rest of the app to the front.
 *
 * Gets what it needs from the container once, here; the view model holds no Android type. The number is never stored or logged.
 */
class DialerSheetActivity : ComponentActivity() {

    private val container get() = (application as ZykeMessagesApplication).container

    private val viewModel: DialerViewModel by viewModels {
        DialerViewModel.Factory(
            preferences = container.dialerPreferences,
            installedApps = { WhatsAppLauncher.installed(applicationContext) },
            simIso = simCountry(),
            localeIso = Locale.getDefault().country
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        withoutTransition()
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) { viewModel.effects.collect { handle(it) } }
        }
        setContent {
            val settings by container.settings.settings.collectAsStateWithLifecycle()
            val state by viewModel.state.collectAsStateWithLifecycle()
            val dark = when (settings.themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK, ThemeMode.BLACK -> true
            }
            CompositionLocalProvider(LocalHapticsEnabled provides settings.hapticFeedback) {
                ZykeMessageTheme(
                    darkTheme = dark, trueBlack = settings.themeMode == ThemeMode.BLACK,
                    accent = settings.accent, customAccent = settings.customAccent
                ) {
                    DialerSheet(state, viewModel::onIntent)
                }
            }
        }
    }

    private fun handle(effect: Effect) {
        when (effect) {
            is Effect.LaunchWhatsApp ->
                if (WhatsAppLauncher.open(this, effect.uri, effect.packageName)) finish()
                else Toast.makeText(this, "Could not open WhatsApp", Toast.LENGTH_LONG).show()
            is Effect.ShowMessage -> Toast.makeText(this, effect.text, Toast.LENGTH_LONG).show()
            Effect.Dismiss -> finish()
        }
    }

    /** Leaving the screen (Home, another app, the screen locking) ends the sheet; turning the phone does not. */
    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) finish()
    }

    override fun finish() {
        super.finish()
        withoutTransition()
    }

    /** The country of the SIM (a lower-case code, empty without one). Needs no permission. */
    private fun simCountry(): String? =
        runCatching { (getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager)?.simCountryIso }.getOrNull()

    /** No slide or fade of its own: the sheet's own motion is the only one, so the launcher never flashes. */
    private fun withoutTransition() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, 0, 0)
            overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0)
        } else {
            @Suppress("DEPRECATION")
            overridePendingTransition(0, 0)
        }
    }
}
