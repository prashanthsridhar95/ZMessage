package com.zyke.message.presentation.suite

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.zyke.message.presentation.motion.screenEnter
import com.zyke.message.presentation.theme.PhotoScrim
import kotlin.math.roundToInt

/**
 * The caller's picture across the full width of the screen, at its own height, and under it the same picture softened, mirrored and
 * darkening towards the bottom, where the controls sit. The picture's lower part melts into that soft copy gradually, so there is no
 * edge. A picture too tall to leave the name and controls their room is shown from its top down to that room (the melt covers where it
 * stops). The soft copy is the picture shrunk to a few pixels and stretched back with smooth filtering, which reads as a blur at no cost;
 * the melt is a stack of thin bands of it, each a little more opaque, so no off-screen layer is needed. [content] gets the height at
 * which the picture ends. Used by the call screen and by the call preview of Contacts' photo cropper.
 */
@Composable
internal fun CallPhotoBackdrop(photo: ImageBitmap, content: @Composable (photoBottom: Dp) -> Unit) {
    val soft = remember(photo) { softened(photo) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val full = maxWidth * (photo.height.toFloat() / photo.width.coerceAtLeast(1))
        val shown = minOf(full, (maxHeight - CONTROLS_ROOM).coerceAtLeast(maxHeight * MIN_PHOTO_SHARE))
        Canvas(Modifier.fillMaxSize().screenEnter()) { drawCallPhoto(photo, soft, shown.toPx(), full.toPx()) }
        content(shown)
    }
}

private fun DrawScope.drawCallPhoto(photo: ImageBitmap, soft: ImageBitmap, shown: Float, full: Float) {
    val width = size.width
    val rect = IntSize(width.roundToInt(), shown.roundToInt().coerceAtLeast(1))
    // The part of each picture that is on screen: all of it, or its top when the picture is taller than the room.
    val share = (shown / full).coerceIn(0f, 1f)
    val photoSrc = IntSize(photo.width, (photo.height * share).roundToInt().coerceIn(1, photo.height))
    val softSrc = IntSize(soft.width, (soft.height * share).roundToInt().coerceIn(1, soft.height))
    // 1. The soft copy where the picture is, and mirrored below it down to the bottom of the screen.
    drawImage(soft, IntOffset.Zero, softSrc, IntOffset.Zero, rect, filterQuality = FilterQuality.Low)
    val below = size.height - shown
    if (below > 0f) {
        withTransform({ scale(1f, -1f, Offset(width / 2f, shown)) }) {
            drawImage(
                soft, IntOffset.Zero, softSrc, IntOffset(0, (shown - below).roundToInt()), IntSize(rect.width, below.roundToInt()),
                filterQuality = FilterQuality.Low
            )
        }
    }
    // 2. The picture, sharp, and its lower part melting into the soft copy band by band.
    drawImage(photo, IntOffset.Zero, photoSrc, IntOffset.Zero, rect)
    val fade = minOf(shown * FADE_SHARE, FADE_MAX.toPx())
    val band = fade / FADE_BANDS
    for (i in 0 until FADE_BANDS) {
        val top = shown - fade + i * band
        val t = (i + 1f) / FADE_BANDS
        clipRect(top = top, bottom = top + band + 1f) {
            drawImage(soft, IntOffset.Zero, softSrc, IntOffset.Zero, rect, alpha = t * t * (3f - 2f * t), filterQuality = FilterQuality.Low)
        }
    }
    // 3. Light shade under the clock; from the melt down, darker towards the controls so the name and the buttons read.
    drawRect(Brush.verticalGradient(listOf(PhotoScrim.dark(TOP_ALPHA), PhotoScrim.dark(0f)), endY = TOP_SHADE.toPx()))
    val start = ((shown - fade) / size.height).coerceIn(0f, 1f)
    val edge = (shown / size.height).coerceIn(start, 1f)
    drawRect(
        Brush.verticalGradient(
            0f to PhotoScrim.dark(0f),
            start to PhotoScrim.dark(0f),
            edge to PhotoScrim.dark(EDGE_ALPHA),
            1f to PhotoScrim.dark(BOTTOM_ALPHA)
        )
    )
}

/** [photo] shrunk to [SOFT_PX] across, halving step by step so every pixel counts; the picture itself when it cannot be shrunk. */
private fun softened(photo: ImageBitmap): ImageBitmap = try {
    var bitmap = photo.asAndroidBitmap()
    while (bitmap.width / 2 >= SOFT_PX) {
        bitmap = Bitmap.createScaledBitmap(bitmap, bitmap.width / 2, (bitmap.height / 2).coerceAtLeast(1), true)
    }
    bitmap.asImageBitmap()
} catch (_: RuntimeException) {
    photo
}

/** What the name, the state and the controls of a call need under the picture; a taller picture gives way to them. */
private val CONTROLS_ROOM = 400.dp
private const val MIN_PHOTO_SHARE = 0.35f
private const val SOFT_PX = 24
private const val FADE_SHARE = 0.35f
private val FADE_MAX = 200.dp
private const val FADE_BANDS = 32
private val TOP_SHADE = 110.dp
private const val TOP_ALPHA = 0.4f
private const val EDGE_ALPHA = 0.45f
private const val BOTTOM_ALPHA = 0.8f
