package com.zyke.message.presentation.suite

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zyke.message.ZykeMessagesApplication
import com.zyke.message.domain.model.ThemeMode
import com.zyke.message.domain.suite.SuiteApps
import com.zyke.message.domain.suite.SuiteLink
import com.zyke.message.presentation.common.ProvideResponsive
import com.zyke.message.presentation.motion.LocalHapticsEnabled
import com.zyke.message.presentation.theme.ZykeMessageTheme

/**
 * The shell shared by the three newer apps of the suite (Phone, Contacts, Calendar): edge to edge, the app's theme (light, dark, true black,
 * accent, haptics) and the [SuiteLink] the activity was opened with, re-read when the app is already open and a new link arrives.
 * A feature overrides [Content]; until it does, the activity shows [SuitePlaceholder]. It holds no container beyond the settings it needs
 * for the theme, and never reads or logs a link. Docs: docs/SUITE.md.
 */
abstract class SuiteAppActivity(private val app: SuiteApps) : ComponentActivity() {
    private val container get() = (application as ZykeMessagesApplication).container
    private var link by mutableStateOf<SuiteLink?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        link = SuiteIntents.linkOf(intent)
        setContent {
            val settings by container.settings.settings.collectAsStateWithLifecycle()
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
                    ProvideResponsive(isLowEnd = false) {
                        SuiteTheme(app) { Content(link) }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        link = SuiteIntents.linkOf(intent)
    }

    /** The app's screens. [link] is what the app was opened for (a number to dial, a contact, a day), or null for its home. */
    @Composable
    protected open fun Content(link: SuiteLink?) {
        SuitePlaceholder(app)
    }
}
