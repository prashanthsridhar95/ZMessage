package com.zyke.message.presentation.theme

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

/**
 * The shade over a full-screen photo (the caller's picture behind the call screen): dark enough everywhere that light text and the call's
 * controls read on any face, darkest at the bottom where the controls sit.
 */
object PhotoScrim {
    private const val TOP = 0.55f
    private const val MIDDLE = 0.45f
    private const val LOW = 0.7f
    private const val BOTTOM = 0.9f
    private const val MIDDLE_AT = 0.4f
    private const val LOW_AT = 0.65f

    val brush: Brush = Brush.verticalGradient(
        0f to Color.Black.copy(alpha = TOP),
        MIDDLE_AT to Color.Black.copy(alpha = MIDDLE),
        LOW_AT to Color.Black.copy(alpha = LOW),
        1f to Color.Black.copy(alpha = BOTTOM)
    )

    /** Over the stretched, softened copy of a picture that fills the screen behind the whole one (the call screen). */
    val backdrop: Color = Color.Black.copy(alpha = 0.55f)

    /** At the top of a picture, so the status bar's clock reads on any picture. */
    val topShade: Brush = Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.4f), Color.Transparent))

    /** The lower edge of a picture fading into the [backdrop] under it, where a name is written. */
    val lowerFade: Brush = Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.6f)))
}
