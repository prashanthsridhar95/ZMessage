package com.zyke.message.presentation.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

/** [preferred] when it reads on [fill] (4.5:1, WCAG AA), else black or white, whichever reads better: no palette gives pale on pale. */
fun readableOn(fill: Color, preferred: Color): Color {
    fun contrast(a: Color, b: Color): Float {
        val (hi, lo) = listOf(a.luminance(), b.luminance()).sortedDescending()
        return (hi + CONTRAST_OFFSET) / (lo + CONTRAST_OFFSET)
    }
    if (contrast(preferred, fill) >= READABLE) return preferred
    val black = Color.Black
    val white = Color.White
    return if (contrast(black, fill) >= contrast(white, fill)) black else white
}

private const val READABLE = 4.5f
private const val CONTRAST_OFFSET = 0.05f
