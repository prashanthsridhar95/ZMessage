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

    /** Black at [alpha]: the shades of the call screen's picture (its top, the melt into the soft copy, the dark under the controls). */
    fun dark(alpha: Float): Color = Color.Black.copy(alpha = alpha)

    /** White at [alpha]: the frame and the guide drawn over a picture being cropped. */
    fun light(alpha: Float): Color = Color.White.copy(alpha = alpha)
}
