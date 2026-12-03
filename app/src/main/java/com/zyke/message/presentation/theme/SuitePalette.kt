package com.zyke.message.presentation.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import com.zyke.message.domain.model.AccentColor
import com.zyke.message.domain.model.AccentPalette
import com.zyke.message.domain.model.AppAccent
import com.zyke.message.domain.suite.SuiteApps

/**
 * The colours of one suite app in one mode (docs/SUITE_DESIGN.md, "Colour"). Every value is a token: a screen never writes a
 * literal colour, it reads these through `SuiteTheme.colors`. The accent is derived from the app's launcher icon (Phone green,
 * Contacts violet, Calendar amber, Message the Zyke blue); the surfaces are warm paper and ink in light, dark and true black.
 *
 * - [accent] / [onAccent]: filled things (the primary action, today's date, the FAB). 4.5:1 for the text on it.
 * - [accentInk]: the accent as text or glyph on the paper, a tray or a wash. 4.5:1 on all of them.
 * - [wash] / [washStrong]: the accent as a tint of the page (a selected cell, a secondary button, a header).
 * - [paper] / [ink] / [muted]: the page, its text and its quiet text. [tray] is a section card, [hairline] the ledger line.
 * - [key] / [keyTop]: the two ends of a keypad key's vertical tone.
 * - [dock] / [dockInk] / [dockAccent] / [dockOnAccent]: the floating navigation pill, which is dark in every mode.
 */
@Immutable
data class SuiteColors(
    val accent: Color,
    val onAccent: Color,
    val accentInk: Color,
    val wash: Color,
    val washStrong: Color,
    val paper: Color,
    val ink: Color,
    val muted: Color,
    val tray: Color,
    val hairline: Color,
    val key: Color,
    val keyTop: Color,
    val dock: Color,
    val dockInk: Color,
    val dockAccent: Color,
    val dockOnAccent: Color,
    val danger: Color
)

/** The fill and the letters of one of the eight pebble avatar tints, for light and for dark. */
@Immutable
data class SuiteTint(val lightFill: Color, val lightInk: Color, val darkFill: Color, val darkInk: Color)

object SuitePalette {
    private enum class Mode { LIGHT, DARK, BLACK }

    private data class Key(val app: SuiteApps, val mode: Mode)

    /**
     * The colours of [app] in light, dark or true black ([black] wins over [dark]). With a chosen [accent] (the app's settings,
     * "App colour") the accent family is re-derived from it: the fill and the text on it are the accent's own checked pair, the ink
     * on the paper is the fill darkened in light, the washes and the keypad are the paper tinted by it, and the dark dock uses the
     * accent's night pair. The paper, ink, hairline and danger stay as they are.
     */
    fun colors(app: SuiteApps, dark: Boolean, black: Boolean, accent: AppAccent? = null): SuiteColors {
        val mode = when {
            black -> Mode.BLACK
            dark -> Mode.DARK
            else -> Mode.LIGHT
        }
        val base = table.getValue(Key(app, mode))
        if (accent == null || accent.isSystem || accent.own) return base
        return tinted(base, accent, dark || black, black)
    }

    /**
     * The suite tokens from a Material colour scheme: the phone's own colours (Material You, `dynamicLightColorScheme` and friends) or
     * Messages' theme. Fill, washes, trays, paper and ink all come from the scheme, so the app looks like the rest of the phone; the dock
     * stays dark in every mode (the inverse surface in light, the highest container in dark) and true black keeps a black page.
     */
    fun fromScheme(base: SuiteColors, s: androidx.compose.material3.ColorScheme, dark: Boolean, black: Boolean): SuiteColors = SuiteColors(
        accent = s.primary,
        onAccent = s.onPrimary,
        accentInk = s.primary,
        wash = s.secondaryContainer,
        washStrong = s.primaryContainer,
        paper = if (black) Color.Black else s.surface,
        ink = s.onSurface,
        muted = s.onSurfaceVariant,
        tray = if (black) lerp(Color.Black, s.surfaceContainer, BLACK_TRAY) else s.surfaceContainer,
        hairline = s.outlineVariant,
        key = s.surfaceContainerHigh,
        keyTop = s.surfaceContainerHighest,
        dock = if (dark) s.surfaceContainerHighest else s.inverseSurface,
        dockInk = if (dark) s.onSurface else s.inverseOnSurface,
        dockAccent = if (dark) s.primary else s.inversePrimary,
        dockOnAccent = if (dark) s.onPrimary else s.onPrimaryContainer,
        danger = base.danger
    )

    /** [base] with only its accent family taken from [s]: Messages' suite parts follow Messages' accent, on Messages' own paper. */
    fun accentFrom(base: SuiteColors, s: androidx.compose.material3.ColorScheme): SuiteColors = base.copy(
        accent = s.primary,
        onAccent = s.onPrimary,
        accentInk = s.primary,
        wash = lerp(base.paper, s.primary, ACCENT_WASH),
        washStrong = lerp(base.paper, s.primary, ACCENT_WASH_STRONG)
    )

    /**
     * [c] with its washes rebuilt as a faint tint of the accent on the paper when the accent ink does not read on them (some phones'
     * Material You containers in dark and true black are as light as the ink): a selected chip, a round action and a count badge
     * draw accent ink on a wash, so pale on pale looked disabled.
     */
    fun readable(c: SuiteColors): SuiteColors {
        if (reads(c.accentInk, c.washStrong) && reads(c.accentInk, c.wash)) return c
        return c.copy(wash = lerp(c.paper, c.accent, ACCENT_WASH), washStrong = lerp(c.paper, c.accent, ACCENT_WASH_STRONG))
    }

    private const val ACCENT_WASH = 0.12f
    private const val ACCENT_WASH_STRONG = 0.22f

    /** How far a tray rises from the black page in true black. */
    private const val BLACK_TRAY = 0.55f

    private fun tinted(base: SuiteColors, choice: AppAccent, dark: Boolean, black: Boolean): SuiteColors {
        val seed = choice.custom
        val (fill, onFill) = pair(choice, seed, dark, black)
        val (night, onNight) = pair(choice, seed, dark = true, black = false)
        val paper = base.paper
        fun wash(f: Float) = lerp(paper, fill, f)
        return base.copy(
            accent = fill,
            onAccent = onFill,
            accentInk = if (dark) fill else lerp(fill, Color.Black, INK_DARKEN),
            wash = wash(if (dark) 0.16f else 0.10f),
            washStrong = wash(if (dark) 0.28f else 0.20f),
            tray = wash(if (dark) 0.07f else 0.05f),
            key = wash(if (dark) 0.14f else 0.10f),
            keyTop = wash(if (dark) 0.22f else 0.04f),
            dockAccent = night,
            dockOnAccent = onNight
        )
    }

    private fun pair(choice: AppAccent, seed: Long?, dark: Boolean, black: Boolean): Pair<Color, Color> =
        if (choice.accent == AccentColor.CUSTOM && seed != null) {
            val roles = AccentPalette.forSeed(seed, dark, dark && black)
            Color(roles.primary) to Color(roles.onPrimary)
        } else {
            val a = choice.accent
            if (dark) Color(a.darkPrimary) to Color(a.darkOnPrimary) else Color(a.lightPrimary) to Color(a.lightOnPrimary)
        }

    /** How much darker than the fill the accent text on the light paper is, so it reads at 4.5:1 on the off-white paper too. */
    private const val INK_DARKEN = 0.18f

    /** The tint of the avatar number [index] (from `ContactPresentation.tintIndex`), wrapped into range. */
    fun tint(index: Int): SuiteTint = tints[Math.floorMod(index, tints.size)]

    val tintCount: Int get() = tints.size

    private val tints = listOf(
        SuiteTint(Color(0xFFF5C8BF), Color(0xFF4C2118), Color(0xFF4C302A), Color(0xFFF5D0C9)),
        SuiteTint(Color(0xFFF5F0BF), Color(0xFF4C4818), Color(0xFF4C4A2A), Color(0xFFF5F1C9)),
        SuiteTint(Color(0xFFD1F5BF), Color(0xFF2A4C18), Color(0xFF364C2A), Color(0xFFD7F5C9)),
        SuiteTint(Color(0xFFBFF5D5), Color(0xFF184C2E), Color(0xFF2A4C38), Color(0xFFC9F5DB)),
        SuiteTint(Color(0xFFBFECF5), Color(0xFF18444C), Color(0xFF2A474C), Color(0xFFC9EDF5)),
        SuiteTint(Color(0xFFBFC3F5), Color(0xFF181D4C), Color(0xFF2A2D4C), Color(0xFFC9CCF5)),
        SuiteTint(Color(0xFFE3BFF5), Color(0xFF3B184C), Color(0xFF412A4C), Color(0xFFE6C9F5)),
        SuiteTint(Color(0xFFF5BFDE), Color(0xFF4C1837), Color(0xFF4C2A3E), Color(0xFFF5C9E2))
    )

    private val table: Map<Key, SuiteColors> = mapOf(
        Key(SuiteApps.MESSAGES, Mode.LIGHT) to SuiteColors(
            accent = Color(0xFF1F63A4),
            onAccent = Color(0xFFFFFFFF),
            accentInk = Color(0xFF184D80),
            wash = Color(0xFFE1E6E8),
            washStrong = Color(0xFFCFDAE2),
            paper = Color(0xFFFBF8F1),
            ink = Color(0xFF1D1A14),
            muted = Color(0xFF6B6458),
            tray = Color(0xFFECEEEC),
            hairline = Color(0xFFE0DDD6),
            key = Color(0xFFE1E6E8),
            keyTop = Color(0xFFF0F2F4),
            dock = Color(0xFF26221B),
            dockInk = Color(0xFFF4EEE2),
            dockAccent = Color(0xFF9FCAFF),
            dockOnAccent = Color(0xFF00325B),
            danger = Color(0xFFB3261E)
        ),
        Key(SuiteApps.MESSAGES, Mode.DARK) to SuiteColors(
            accent = Color(0xFF9FCAFF),
            onAccent = Color(0xFF00325B),
            accentInk = Color(0xFF9FCAFF),
            wash = Color(0xFF2B2F34),
            washStrong = Color(0xFF39424C),
            paper = Color(0xFF15120D),
            ink = Color(0xFFF4EEE2),
            muted = Color(0xFFA89F8F),
            tray = Color(0xFF232425),
            hairline = Color(0xFF302C27),
            key = Color(0xFF313130),
            keyTop = Color(0xFF3F3E3C),
            dock = Color(0xFF2B261D),
            dockInk = Color(0xFFF4EEE2),
            dockAccent = Color(0xFF9FCAFF),
            dockOnAccent = Color(0xFF00325B),
            danger = Color(0xFFFF8A80)
        ),
        Key(SuiteApps.MESSAGES, Mode.BLACK) to SuiteColors(
            accent = Color(0xFF9FCAFF),
            onAccent = Color(0xFF00325B),
            accentInk = Color(0xFF9FCAFF),
            wash = Color(0xFF1E2630),
            washStrong = Color(0xFF303D4C),
            paper = Color(0xFF000000),
            ink = Color(0xFFF4EEE2),
            muted = Color(0xFFA89F8F),
            tray = Color(0xFF151A21),
            hairline = Color(0xFF31302D),
            key = Color(0xFF252729),
            keyTop = Color(0xFF363738),
            dock = Color(0xFF1C1C1C),
            dockInk = Color(0xFFF4EEE2),
            dockAccent = Color(0xFF9FCAFF),
            dockOnAccent = Color(0xFF00325B),
            danger = Color(0xFFFF8A80)
        ),
        Key(SuiteApps.PHONE, Mode.LIGHT) to SuiteColors(
            accent = Color(0xFF1B6D3A),
            onAccent = Color(0xFFFFFFFF),
            accentInk = Color(0xFF15552D),
            wash = Color(0xFFE0E7DB),
            washStrong = Color(0xFFCEDCCC),
            paper = Color(0xFFFBF8F1),
            ink = Color(0xFF1D1A14),
            muted = Color(0xFF6B6458),
            tray = Color(0xFFEBEEE4),
            hairline = Color(0xFFE0DDD6),
            key = Color(0xFFE0E7DB),
            keyTop = Color(0xFFF0F3ED),
            dock = Color(0xFF26221B),
            dockInk = Color(0xFFF4EEE2),
            dockAccent = Color(0xFF86D8A0),
            dockOnAccent = Color(0xFF00391B),
            danger = Color(0xFFB3261E)
        ),
        Key(SuiteApps.PHONE, Mode.DARK) to SuiteColors(
            accent = Color(0xFF86D8A0),
            onAccent = Color(0xFF00391B),
            accentInk = Color(0xFF86D8A0),
            wash = Color(0xFF273225),
            washStrong = Color(0xFF324533),
            paper = Color(0xFF15120D),
            ink = Color(0xFFF4EEE2),
            muted = Color(0xFFA89F8F),
            tray = Color(0xFF20261C),
            hairline = Color(0xFF302C27),
            key = Color(0xFF303229),
            keyTop = Color(0xFF3E3F36),
            dock = Color(0xFF2B261D),
            dockInk = Color(0xFFF4EEE2),
            dockAccent = Color(0xFF86D8A0),
            dockOnAccent = Color(0xFF00391B),
            danger = Color(0xFFFF8A80)
        ),
        Key(SuiteApps.PHONE, Mode.BLACK) to SuiteColors(
            accent = Color(0xFF86D8A0),
            onAccent = Color(0xFF00391B),
            accentInk = Color(0xFF86D8A0),
            wash = Color(0xFF19291E),
            washStrong = Color(0xFF284130),
            paper = Color(0xFF000000),
            ink = Color(0xFFF4EEE2),
            muted = Color(0xFFA89F8F),
            tray = Color(0xFF111C15),
            hairline = Color(0xFF31302D),
            key = Color(0xFF232823),
            keyTop = Color(0xFF343832),
            dock = Color(0xFF1C1C1C),
            dockInk = Color(0xFFF4EEE2),
            dockAccent = Color(0xFF86D8A0),
            dockOnAccent = Color(0xFF00391B),
            danger = Color(0xFFFF8A80)
        ),
        Key(SuiteApps.CONTACTS, Mode.LIGHT) to SuiteColors(
            accent = Color(0xFF6650A4),
            onAccent = Color(0xFFFFFFFF),
            accentInk = Color(0xFF503E80),
            wash = Color(0xFFE9E4E8),
            washStrong = Color(0xFFDDD6E2),
            paper = Color(0xFFFBF8F1),
            ink = Color(0xFF1D1A14),
            muted = Color(0xFF6B6458),
            tray = Color(0xFFF1ECEC),
            hairline = Color(0xFFE0DDD6),
            key = Color(0xFFE9E4E8),
            keyTop = Color(0xFFF4F2F4),
            dock = Color(0xFF26221B),
            dockInk = Color(0xFFF4EEE2),
            dockAccent = Color(0xFFCFBCFF),
            dockOnAccent = Color(0xFF381E72),
            danger = Color(0xFFB3261E)
        ),
        Key(SuiteApps.CONTACTS, Mode.DARK) to SuiteColors(
            accent = Color(0xFFCFBCFF),
            onAccent = Color(0xFF381E72),
            accentInk = Color(0xFFCFBCFF),
            wash = Color(0xFF332D34),
            washStrong = Color(0xFF453E4C),
            paper = Color(0xFF15120D),
            ink = Color(0xFFF4EEE2),
            muted = Color(0xFFA89F8F),
            tray = Color(0xFF282325),
            hairline = Color(0xFF302C27),
            key = Color(0xFF353030),
            keyTop = Color(0xFF423D3C),
            dock = Color(0xFF2B261D),
            dockInk = Color(0xFFF4EEE2),
            dockAccent = Color(0xFFCFBCFF),
            dockOnAccent = Color(0xFF381E72),
            danger = Color(0xFFFF8A80)
        ),
        Key(SuiteApps.CONTACTS, Mode.BLACK) to SuiteColors(
            accent = Color(0xFFCFBCFF),
            onAccent = Color(0xFF381E72),
            accentInk = Color(0xFFCFBCFF),
            wash = Color(0xFF272430),
            washStrong = Color(0xFF3E384C),
            paper = Color(0xFF000000),
            ink = Color(0xFFF4EEE2),
            muted = Color(0xFFA89F8F),
            tray = Color(0xFF1B1821),
            hairline = Color(0xFF31302D),
            key = Color(0xFF282729),
            keyTop = Color(0xFF383738),
            dock = Color(0xFF1C1C1C),
            dockInk = Color(0xFFF4EEE2),
            dockAccent = Color(0xFFCFBCFF),
            dockOnAccent = Color(0xFF381E72),
            danger = Color(0xFFFF8A80)
        ),
        Key(SuiteApps.CALENDAR, Mode.LIGHT) to SuiteColors(
            accent = Color(0xFFB8590A),
            onAccent = Color(0xFFFFFFFF),
            accentInk = Color(0xFF904508),
            wash = Color(0xFFF3E5D5),
            washStrong = Color(0xFFEED8C3),
            paper = Color(0xFFFBF8F1),
            ink = Color(0xFF1D1A14),
            muted = Color(0xFF6B6458),
            tray = Color(0xFFF6EDE1),
            hairline = Color(0xFFE0DDD6),
            key = Color(0xFFF3E5D5),
            keyTop = Color(0xFFF9F2EA),
            dock = Color(0xFF26221B),
            dockInk = Color(0xFFF4EEE2),
            dockAccent = Color(0xFFFFB77C),
            dockOnAccent = Color(0xFF4E2600),
            danger = Color(0xFFB3261E)
        ),
        Key(SuiteApps.CALENDAR, Mode.DARK) to SuiteColors(
            accent = Color(0xFFFFB77C),
            onAccent = Color(0xFF4E2600),
            accentInk = Color(0xFFFFB77C),
            wash = Color(0xFF3A2C1F),
            washStrong = Color(0xFF523D2A),
            paper = Color(0xFF15120D),
            ink = Color(0xFFF4EEE2),
            muted = Color(0xFFA89F8F),
            tray = Color(0xFF2C2218),
            hairline = Color(0xFF302C27),
            key = Color(0xFF383026),
            keyTop = Color(0xFF453D33),
            dock = Color(0xFF2B261D),
            dockInk = Color(0xFFF4EEE2),
            dockAccent = Color(0xFFFFB77C),
            dockOnAccent = Color(0xFF4E2600),
            danger = Color(0xFFFF8A80)
        ),
        Key(SuiteApps.CALENDAR, Mode.BLACK) to SuiteColors(
            accent = Color(0xFFFFB77C),
            onAccent = Color(0xFF4E2600),
            accentInk = Color(0xFFFFB77C),
            wash = Color(0xFF302318),
            washStrong = Color(0xFF4C3725),
            paper = Color(0xFF000000),
            ink = Color(0xFFF4EEE2),
            muted = Color(0xFFA89F8F),
            tray = Color(0xFF211810),
            hairline = Color(0xFF31302D),
            key = Color(0xFF2B2621),
            keyTop = Color(0xFF3B3630),
            dock = Color(0xFF1C1C1C),
            dockInk = Color(0xFFF4EEE2),
            dockAccent = Color(0xFFFFB77C),
            dockOnAccent = Color(0xFF4E2600),
            danger = Color(0xFFFF8A80)
        )
    )
}
