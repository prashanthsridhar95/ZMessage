package com.zyke.message.presentation.suite

import android.app.Activity
import android.graphics.drawable.ColorDrawable
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zyke.message.domain.model.AppAccent
import com.zyke.message.domain.suite.SuiteApps
import com.zyke.message.presentation.theme.LocalTrueBlack
import com.zyke.message.presentation.theme.Spacing
import com.zyke.message.presentation.theme.SuiteColors
import com.zyke.message.presentation.theme.SuitePalette
import com.zyke.message.presentation.theme.isDarkScheme

/** The colours of the suite app being drawn; null outside [SuiteTheme], where [SuiteTheme.colors] falls back to the Message blue. */
internal val LocalSuiteColors = staticCompositionLocalOf<SuiteColors?> { null }

/**
 * The Zyke suite design language's one entry point (docs/SUITE_DESIGN.md). Wrap an app's screens in `SuiteTheme(SuiteApps.PHONE) { ... }`
 * and every suite component reads its accent, paper and ink from [SuiteTheme.colors]. The Material colour scheme is overridden too
 * (primary is the accent, background and surface are the paper, the container levels are trays and washes), so screens that still use
 * Material or the shared `common` components follow the app's accent and paper without being rewritten. Light, dark and true black
 * follow the surrounding theme.
 */
object SuiteTheme {
    /** The tokens of the current suite app and mode. */
    val colors: SuiteColors
        @Composable @ReadOnlyComposable
        get() = LocalSuiteColors.current
            // Messages: its own paper and ink, in the accent Messages is drawn in (the phone's colours, or the one chosen in Appearance).
            ?: SuitePalette.accentFrom(
                SuitePalette.colors(SuiteApps.MESSAGES, isDarkScheme(), LocalTrueBlack.current), MaterialTheme.colorScheme
            )
}

/** Provides the suite tokens, the matching Material scheme, the ink as the content colour and the paper behind the first frame. */
@Composable
fun SuiteTheme(app: SuiteApps, accent: AppAccent? = null, content: @Composable () -> Unit) {
    val dark = isDarkScheme()
    val black = LocalTrueBlack.current
    val context = androidx.compose.ui.platform.LocalContext.current
    // No choice (or "System colours") follows the phone's wallpaper colours where the phone has them (Android 12+), else the app's own.
    val system = (accent == null || accent.isSystem) && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S
    val colors = remember(app, dark, black, accent, system) {
        val base = SuitePalette.colors(app, dark, black, accent)
        val chosen = if (system && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
            SuitePalette.fromScheme(base, systemScheme(context, dark), dark, black)
        } else {
            base
        }
        SuitePalette.readable(chosen)
    }
    val base = MaterialTheme.colorScheme
    val scheme = remember(base, colors) { base.withSuite(colors) }
    val view = LocalView.current
    SideEffect {
        (view.context as? Activity)?.window?.setBackgroundDrawable(ColorDrawable(colors.paper.toArgb()))
    }
    MaterialTheme(colorScheme = scheme, shapes = MaterialTheme.shapes, typography = MaterialTheme.typography) {
        CompositionLocalProvider(LocalSuiteColors provides colors, LocalContentColor provides colors.ink, content = content)
    }
}

/**
 * The suite in its dark colours, for content drawn over a full-screen photo under [com.zyke.message.presentation.theme.PhotoScrim] (the call
 * screen with the caller's picture): light ink and dark washes whatever the phone's mode, so the text reads on the shaded photo.
 */
@Composable
fun SuiteOnPhoto(app: SuiteApps, content: @Composable () -> Unit) {
    val colors = remember(app) { SuitePalette.readable(SuitePalette.colors(app, dark = true, black = false)) }
    val scheme = remember(colors) { androidx.compose.material3.darkColorScheme().withSuite(colors) }
    MaterialTheme(colorScheme = scheme, shapes = MaterialTheme.shapes, typography = MaterialTheme.typography) {
        CompositionLocalProvider(LocalSuiteColors provides colors, LocalContentColor provides colors.ink, content = content)
    }
}

/** The phone's Material You scheme (Android 12 and later only). */
@androidx.annotation.RequiresApi(android.os.Build.VERSION_CODES.S)
internal fun systemScheme(context: android.content.Context, dark: Boolean): ColorScheme =
    if (dark) androidx.compose.material3.dynamicDarkColorScheme(context) else androidx.compose.material3.dynamicLightColorScheme(context)

private fun ColorScheme.withSuite(c: SuiteColors): ColorScheme = copy(
    primary = c.accent,
    onPrimary = c.onAccent,
    primaryContainer = c.washStrong,
    onPrimaryContainer = c.accentInk,
    secondary = c.accentInk,
    onSecondary = c.onAccent,
    secondaryContainer = c.wash,
    onSecondaryContainer = c.accentInk,
    tertiary = c.accent,
    onTertiary = c.onAccent,
    tertiaryContainer = c.washStrong,
    onTertiaryContainer = c.accentInk,
    background = c.paper,
    onBackground = c.ink,
    surface = c.paper,
    onSurface = c.ink,
    surfaceVariant = c.tray,
    onSurfaceVariant = c.muted,
    surfaceTint = c.accent,
    inverseSurface = c.dock,
    inverseOnSurface = c.dockInk,
    inversePrimary = c.dockAccent,
    error = c.danger,
    outline = c.muted,
    outlineVariant = c.hairline,
    surfaceContainerLowest = c.paper,
    surfaceContainerLow = c.tray,
    surfaceContainer = c.tray,
    surfaceContainerHigh = c.wash,
    surfaceContainerHighest = c.washStrong
)

/** The spacing and size rules of the language, on top of the shared [Spacing] scale. */
object SuiteMetrics {
    /** The side gutter of every suite screen. */
    val gutter = Spacing.xl

    /** The gap between two blocks (trays, a tray and a button pair). */
    val blockGap = Spacing.lg

    /** The least size of anything the person taps. */
    val target = 48.dp

    /** The height of a roomy row (a switch row, a tall list row). */
    val tallRow = 64.dp

    /** Bottom padding of scrolling content: breathing room under the last row, which ends above the bottom bar. */
    val contentBottom = Spacing.xl

    /** How far above the bottom bar a floating action button sits. */
    val fabGap = Spacing.lg

    /** Extra bottom padding for a list under a floating action button, so its last row can be scrolled clear of it (button plus gaps). */
    val fabClearance = 56.dp + fabGap + fabGap
}

/** The text roles of the language. All are the theme's Plus Jakarta Sans styles; a screen never picks a family or a size of its own. */
object SuiteType {
    /** The large title of a screen (32 sp, bold); shrinks to the small title when the page scrolls. */
    val display: TextStyle
        @Composable @ReadOnlyComposable
        get() = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Bold)

    /** A name on a detail page (a contact's name, an event's title). */
    val headline: TextStyle
        @Composable @ReadOnlyComposable
        get() = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold)

    /** A row's title and a button's label. */
    val title: TextStyle
        @Composable @ReadOnlyComposable
        get() = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium)

    /** A small button or chip label (14 sp, bold). */
    val label: TextStyle
        @Composable @ReadOnlyComposable
        get() = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)

    /** Running text. */
    val body: TextStyle @Composable @ReadOnlyComposable get() = MaterialTheme.typography.bodyLarge

    /** The quiet line under a title. */
    val caption: TextStyle @Composable @ReadOnlyComposable get() = MaterialTheme.typography.bodySmall

    /** The small spaced capitals above a tray's content and between list sections. */
    val overline: TextStyle
        @Composable @ReadOnlyComposable
        get() = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)

    /** Numbers that should line up (a dialled number, a time column). */
    val number: TextStyle
        @Composable @ReadOnlyComposable
        get() = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum")
}
