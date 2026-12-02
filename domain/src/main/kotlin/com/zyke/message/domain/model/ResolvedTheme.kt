package com.zyke.message.domain.model

/**
 * What the person's theme choice means right now: whether to draw dark, and whether dark is pure black. One pure rule for every screen of
 * the suite (Messages, Phone, Contacts, Calendar, the call screen, the dialer sheet), so none of them decides on its own.
 */
data class ResolvedTheme(val dark: Boolean, val trueBlack: Boolean) {
    companion object {
        /** [mode] against the phone's own setting: System follows [systemDark]; Day and Night are fixed; True black is dark and black. */
        fun of(mode: ThemeMode, systemDark: Boolean): ResolvedTheme = when (mode) {
            ThemeMode.SYSTEM -> ResolvedTheme(systemDark, false)
            ThemeMode.LIGHT -> ResolvedTheme(false, false)
            ThemeMode.DARK -> ResolvedTheme(true, false)
            ThemeMode.BLACK -> ResolvedTheme(true, true)
        }
    }
}
