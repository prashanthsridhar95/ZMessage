package com.zyke.message.presentation.suite

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import com.zyke.message.domain.model.AccentColor
import com.zyke.message.domain.model.AppAccent
import com.zyke.message.domain.suite.SuiteApps
import com.zyke.message.presentation.common.Text
import com.zyke.message.presentation.settings.CustomAccentSheet
import com.zyke.message.presentation.theme.AccentSwatches
import com.zyke.message.presentation.theme.LocalTrueBlack
import com.zyke.message.presentation.theme.SuitePalette
import com.zyke.message.presentation.theme.Spacing
import com.zyke.message.presentation.theme.isDarkScheme

/** The app being drawn, its chosen colour and the way to change it; provided by [SuiteAppActivity], null elsewhere. */
class SuiteAccentControl(val app: SuiteApps, val current: AppAccent?, val choose: (AppAccent) -> Unit)

val LocalSuiteAccent = staticCompositionLocalOf<SuiteAccentControl?> { null }

/**
 * "App colour" in an app's settings: the same swatches and colour picker as Messages' Appearance, for this one app. The first swatch is
 * the app's own icon colour (Phone green, Contacts violet, Calendar amber); every other choice re-tints the whole app at once, in light,
 * dark and true black. Messages keeps its own setting.
 */
@Composable
fun SuiteColourTray() {
    val control = LocalSuiteAccent.current ?: return
    val dark = isDarkScheme()
    val own = SuitePalette.colors(control.app, dark, LocalTrueBlack.current)
    val current = control.current ?: AppAccent(AccentColor.DEFAULT)
    var picking by rememberSaveable { mutableStateOf(false) }
    SuiteTray(title = "App colour") {
        AccentSwatches(
            selected = if (current.isAppDefault) AccentColor.DEFAULT else current.accent,
            onSelect = { control.choose(AppAccent(it)) },
            modifier = Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.md),
            customAccent = current.custom,
            onCustom = { picking = true },
            defaultSwatch = own.accent to own.onAccent,
            defaultLabel = "${control.app.label.removePrefix("Zyke ")} colour"
        )
        Text(
            "The first colour is the app's own. Messages has its own colour in its Appearance settings.",
            Modifier.padding(start = Spacing.lg, end = Spacing.lg, bottom = Spacing.md),
            style = SuiteType.caption, color = SuiteTheme.colors.muted
        )
    }
    if (picking) {
        CustomAccentSheet(
            initial = current.custom,
            onSave = { control.choose(AppAccent(AccentColor.CUSTOM, it)); picking = false },
            onReset = { control.choose(AppAccent(AccentColor.DEFAULT)); picking = false },
            onDismiss = { picking = false }
        )
    }
}
