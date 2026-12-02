package com.zyke.message.domain

import com.zyke.message.domain.model.ResolvedTheme
import com.zyke.message.domain.model.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Test

class ResolvedThemeTest {
    @Test
    fun systemFollowsThePhoneBothWays() {
        assertEquals(ResolvedTheme(dark = true, trueBlack = false), ResolvedTheme.of(ThemeMode.SYSTEM, systemDark = true))
        assertEquals(ResolvedTheme(dark = false, trueBlack = false), ResolvedTheme.of(ThemeMode.SYSTEM, systemDark = false))
    }

    @Test
    fun aChosenModeIgnoresThePhone() {
        for (systemDark in listOf(true, false)) {
            assertEquals(ResolvedTheme(false, false), ResolvedTheme.of(ThemeMode.LIGHT, systemDark))
            assertEquals(ResolvedTheme(true, false), ResolvedTheme.of(ThemeMode.DARK, systemDark))
            assertEquals(ResolvedTheme(true, true), ResolvedTheme.of(ThemeMode.BLACK, systemDark))
        }
    }

    @Test
    fun anUnknownStoredValueIsSystem() {
        assertEquals(ThemeMode.SYSTEM, ThemeMode.fromStored(null))
        assertEquals(ThemeMode.SYSTEM, ThemeMode.fromStored("sepia"))
        assertEquals(ResolvedTheme(true, false), ResolvedTheme.of(ThemeMode.fromStored("sepia"), systemDark = true))
    }

    @Test
    fun trueBlackIsNeverLight() {
        for (mode in ThemeMode.entries) for (systemDark in listOf(true, false)) {
            val r = ResolvedTheme.of(mode, systemDark)
            if (r.trueBlack) assertEquals(true, r.dark)
        }
    }
}
