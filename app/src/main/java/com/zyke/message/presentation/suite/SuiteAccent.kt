package com.zyke.message.presentation.suite

import android.os.Build
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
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
 * "App colour" in an app's settings, the same swatches and colour picker as Messages' Appearance, for this one app: first the phone's own
 * colours (Material You, from the wallpaper; the default), then the app's icon colour (Phone green, Contacts violet, Calendar amber), the
 * fixed colours and a custom one. A choice re-tints the whole app at once, in light, dark and true black. Messages keeps its own setting.
 */
@Composable
fun SuiteColourTray() {
    val control = LocalSuiteAccent.current ?: return
    val dark = isDarkScheme()
    val black = LocalTrueBlack.current
    val context = LocalContext.current
    val own = SuitePalette.colors(control.app, dark, black)
    val hasSystem = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val system = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        systemScheme(context, dark).let { it.primary to it.onPrimary }
    } else {
        own.accent to own.onAccent
    }
    val current = control.current ?: AppAccent.SYSTEM
    val appName = control.app.label.removePrefix("Zyke ")
    var picking by rememberSaveable { mutableStateOf(false) }
    SuiteTray(title = "App colour") {
        AccentSwatches(
            selected = if (current.isSystem || current.own) AccentColor.DEFAULT else current.accent,
            onSelect = { control.choose(AppAccent(it)) },
            modifier = Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.md),
            customAccent = current.custom,
            onCustom = { picking = true },
            defaultSwatch = system,
            defaultLabel = "Your phone's colours",
            ownSwatch = (own.accent to own.onAccent).takeIf { hasSystem },
            ownLabel = "$appName colour",
            ownSelected = current.own,
            onOwn = { control.choose(AppAccent.OWN) }
        )
        Text(
            if (hasSystem) "The first follows your wallpaper, like the rest of your phone. The second is $appName's own colour."
            else "The first is $appName's own colour.",
            Modifier.padding(start = Spacing.lg, end = Spacing.lg, bottom = Spacing.md),
            style = SuiteType.caption, color = SuiteTheme.colors.muted
        )
        SuiteIconColourPicker(control.app, appName)
    }
    if (picking) {
        CustomAccentSheet(
            initial = current.custom,
            onSave = { control.choose(AppAccent(AccentColor.CUSTOM, it)); picking = false },
            onReset = { control.choose(AppAccent.SYSTEM); picking = false },
            onDismiss = { picking = false }
        )
    }
}

/** The colour of the app's launcher icon: the app's own, the six colours or mono (themed icons still follow the wallpaper). */
@Composable
private fun SuiteIconColourPicker(app: SuiteApps, appName: String) {
    if (app.aliasName == null || !app.ready) return
    val icons = com.zyke.message.domain.suite.AppSuiteIcons
    var chosen by remember(app) { mutableStateOf(icons.colour(app)) }
    var refused by remember(app) { mutableStateOf(false) }
    SuiteLedger()
    Text(
        "LAUNCHER ICON", Modifier.padding(start = Spacing.lg, end = Spacing.lg, top = Spacing.md),
        style = SuiteType.overline, color = SuiteTheme.colors.accentInk
    )
    com.zyke.message.presentation.theme.AppIconChoices(
        selected = chosen,
        onSelect = { choice ->
            refused = !icons.setColour(app, choice)
            if (!refused) chosen = choice
        },
        modifier = Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.md)
    )
    Text(
        if (refused) "This phone did not let $appName change its icon." else "Your launcher may take a moment to show the new icon.",
        Modifier.padding(start = Spacing.lg, end = Spacing.lg, bottom = Spacing.md),
        style = SuiteType.caption, color = SuiteTheme.colors.muted
    )
}
