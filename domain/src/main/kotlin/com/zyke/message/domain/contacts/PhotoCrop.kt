package com.zyke.message.domain.contacts

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** The square of a picture to keep, in the picture's own pixels. */
data class CropSquare(val left: Int, val top: Int, val side: Int)

/**
 * The square the person frames when they choose a contact's picture. Android keeps a contact's picture square, so the frame is a square of
 * [frame] pixels on screen; the picture under it is scaled to cover the frame at zoom 1 ([coverScale]) and can be zoomed up to [MAX_ZOOM]
 * and moved, never so far that the frame shows past the picture's edge ([clampOffset]). [square] turns that into the part of the picture kept.
 */
object PhotoCrop {
    const val MAX_ZOOM = 5f

    /** The scale at which a [width] x [height] picture just covers a square [frame] across. */
    fun coverScale(width: Int, height: Int, frame: Float): Float = frame / max(1, min(width, height))

    /** [zoom] kept between 1 (the picture covers the frame) and [MAX_ZOOM]. */
    fun clampZoom(zoom: Float): Float = zoom.coerceIn(1f, MAX_ZOOM)

    /** How far the picture may be moved along one side: its [shown] length (scaled) beyond the [frame], split on both sides. */
    fun clampOffset(offset: Float, shown: Float, frame: Float): Float {
        val room = max(0f, (shown - frame) / 2f)
        return offset.coerceIn(-room, room)
    }

    /**
     * The square of a [width] x [height] picture under the frame, the picture centred on the frame, scaled by [coverScale] times [zoom] and
     * moved by ([offsetX], [offsetY]) screen pixels.
     */
    fun square(width: Int, height: Int, frame: Float, zoom: Float, offsetX: Float, offsetY: Float): CropSquare {
        val scale = coverScale(width, height, frame) * clampZoom(zoom)
        val side = min((frame / scale).roundToInt(), min(width, height)).coerceAtLeast(1)
        val centreX = width / 2f - offsetX / scale
        val centreY = height / 2f - offsetY / scale
        val left = (centreX - side / 2f).roundToInt().coerceIn(0, width - side)
        val top = (centreY - side / 2f).roundToInt().coerceIn(0, height - side)
        return CropSquare(left, top, side)
    }
}
