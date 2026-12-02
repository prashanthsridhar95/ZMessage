package com.zyke.message.presentation.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.zyke.message.domain.model.AppSettings
import com.zyke.message.domain.model.ResolvedTheme

/**
 * The one theme entry of every activity of the suite (Messages, Phone, Contacts, Calendar, the call screen, Recordings, the dialer sheet).
 * It resolves the saved mode against the phone's own light or dark setting ([ResolvedTheme]; System is the default and follows the phone
 * live, because the activity is recreated when the phone's theme changes and the setting is read as state), draws the Zyke theme with the
 * saved accent, and turns the status and navigation bar icons to match the resolved theme, not the phone's. No activity decides dark or
 * light by itself; docs/SUITE_DESIGN.md, "Theme".
 */
@Composable
fun ZykeAppTheme(settings: AppSettings, content: @Composable () -> Unit) {
    val systemDark = isSystemInDarkTheme()
    val resolved = remember(settings.themeMode, systemDark) { ResolvedTheme.of(settings.themeMode, systemDark) }
    val view = LocalView.current
    SideEffect {
        val window = (view.context as? Activity)?.window
        if (window != null) {
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !resolved.dark
                isAppearanceLightNavigationBars = !resolved.dark
            }
        }
    }
    ZykeMessageTheme(
        darkTheme = resolved.dark, trueBlack = resolved.trueBlack,
        accent = settings.accent, customAccent = settings.customAccent, content = content
    )
}
