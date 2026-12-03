package com.zyke.message.presentation.suite

import androidx.compose.ui.graphics.Color
import com.zyke.message.presentation.theme.readableOn
import org.junit.Assert.assertEquals
import org.junit.Test

class ReadableOnTest {
    @Test
    fun keepsTheAccentWhenItReads() {
        val darkFill = Color(0xFF2A3A5C)
        val paleAccent = Color(0xFFB4C5FF)
        assertEquals(paleAccent, readableOn(darkFill, paleAccent))
    }

    @Test
    fun paleOnPaleFallsBackToDarkText() {
        // A selected chip in true black with Material You: light lavender text on a light lavender fill.
        assertEquals(Color.Black, readableOn(Color(0xFF9DAEFF), Color(0xFFB4C5FF)))
    }

    @Test
    fun darkOnDarkFallsBackToWhite() {
        assertEquals(Color.White, readableOn(Color(0xFF1B1B1F), Color(0xFF2E3A59)))
    }
}
