package com.zyke.message.presentation.contacts

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.zyke.message.R
import com.zyke.message.domain.contacts.CropSquare
import com.zyke.message.domain.contacts.PhotoCrop
import com.zyke.message.domain.suite.SuiteApps
import com.zyke.message.presentation.common.Text
import com.zyke.message.presentation.suite.CallPhotoBackdrop
import com.zyke.message.presentation.suite.SuiteActionButton
import com.zyke.message.presentation.suite.SuiteActionStyle
import com.zyke.message.presentation.suite.SuiteChip
import com.zyke.message.presentation.suite.SuiteIcon
import com.zyke.message.presentation.suite.SuiteMetrics
import com.zyke.message.presentation.suite.SuiteOnPhoto
import com.zyke.message.presentation.suite.SuiteTheme
import com.zyke.message.presentation.suite.SuiteType
import com.zyke.message.presentation.theme.PhotoScrim
import com.zyke.message.presentation.theme.Spacing

/**
 * Choosing the part of a picture that becomes a contact's photo. Android keeps a contact's photo square, so a square frame sits over the
 * picture: pinch to zoom, drag to move (the frame never shows past the picture's edge), with the round outline lists use inside it.
 * "On a call" shows the chosen square the way Zyke Phone's call screen draws it, on a phone-sized screen scaled down, with the round
 * picture lists show under it. [onDone] gets the square of [picture] to keep; nothing is saved until the editor is saved.
 */
@Composable
internal fun PhotoCropper(picture: Bitmap, name: String, onDone: (CropSquare) -> Unit, onCancel: () -> Unit) {
    val image = remember(picture) { picture.asImageBitmap() }
    var zoom by remember { mutableFloatStateOf(1f) }
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }
    var frame by remember { mutableFloatStateOf(1f) }
    var preview by remember { mutableStateOf(false) }
    val square = PhotoCrop.square(picture.width, picture.height, frame, zoom, offsetX, offsetY)
    Dialog(onCancel, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val colors = SuiteTheme.colors
        Column(Modifier.fillMaxSize().background(colors.paper).statusBarsPadding().navigationBarsPadding()) {
            Text(
                "Choose the photo", Modifier.fillMaxWidth().padding(horizontal = SuiteMetrics.gutter, vertical = Spacing.md),
                style = SuiteType.title, maxLines = 1
            )
            Row(Modifier.padding(horizontal = SuiteMetrics.gutter), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                SuiteChip("Crop", !preview, { preview = false })
                SuiteChip("On a call", preview, { preview = true })
            }
            Box(Modifier.weight(1f).fillMaxWidth().padding(vertical = Spacing.md), contentAlignment = Alignment.Center) {
                if (preview) {
                    CallPreview(remember(square, picture) { cropped(picture, square) }, name)
                } else {
                    CropArea(image, zoom, offsetX, offsetY, onFrame = { frame = it }) { z, x, y -> zoom = z; offsetX = x; offsetY = y }
                }
            }
            Text(
                if (preview) "How it shows when they call, and in your lists" else "Pinch to zoom, drag to move",
                Modifier.fillMaxWidth().padding(horizontal = SuiteMetrics.gutter), style = SuiteType.caption, color = colors.muted,
                textAlign = TextAlign.Center, maxLines = 2
            )
            Row(
                Modifier.fillMaxWidth().padding(SuiteMetrics.gutter), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
            ) {
                SuiteActionButton("Cancel", onCancel, Modifier.weight(1f), style = SuiteActionStyle.Secondary)
                SuiteActionButton("Use photo", { onDone(square) }, Modifier.weight(1f))
            }
        }
    }
}

/** The picture under the square frame, moved and zoomed by the person's fingers; outside the frame is shaded. */
@Composable
private fun CropArea(
    image: ImageBitmap,
    zoom: Float,
    offsetX: Float,
    offsetY: Float,
    onFrame: (Float) -> Unit,
    onChange: (zoom: Float, x: Float, y: Float) -> Unit
) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val frame = with(density) { (minOf(maxWidth, maxHeight) - SuiteMetrics.gutter * 2).toPx() }.coerceAtLeast(1f)
        androidx.compose.runtime.SideEffect { onFrame(frame) }
        val cover = PhotoCrop.coverScale(image.width, image.height, frame)
        val latest by androidx.compose.runtime.rememberUpdatedState(Triple(zoom, offsetX, offsetY))
        Canvas(
            Modifier.fillMaxSize().semantics { contentDescription = "Photo to crop. Pinch to zoom, drag to move" }
                .pointerInput(image, frame) {
                    detectTransformGestures { _, pan, gesture, _ ->
                        val (z0, x0, y0) = latest
                        val z = PhotoCrop.clampZoom(z0 * gesture)
                        val scale = cover * z
                        val x = PhotoCrop.clampOffset((x0 + pan.x) * (z / z0), image.width * scale, frame)
                        val y = PhotoCrop.clampOffset((y0 + pan.y) * (z / z0), image.height * scale, frame)
                        onChange(z, x, y)
                    }
                }
        ) {
            val scale = cover * zoom
            val centre = Offset(size.width / 2f, size.height / 2f)
            withTransform({
                translate(centre.x + offsetX - image.width * scale / 2f, centre.y + offsetY - image.height * scale / 2f)
                scale(scale, scale, Offset.Zero)
            }) { drawImage(image) }
            val box = Rect(Offset(centre.x - frame / 2f, centre.y - frame / 2f), Size(frame, frame))
            val hole = Path().apply { addRect(box) }
            clipPath(hole, ClipOp.Difference) { drawRect(PhotoScrim.dark(SHADE_ALPHA)) }
            drawRect(PhotoScrim.light(FRAME_ALPHA), box.topLeft, box.size, style = Stroke(width = 2.dp.toPx()))
            drawCircle(PhotoScrim.light(GUIDE_ALPHA), frame / 2f, centre, style = Stroke(width = 1.dp.toPx()))
        }
    }
}

/**
 * The call screen with [photo], drawn at the size of this phone's screen and scaled down to fit: the picture across the top melting into
 * its soft copy, the name and "Calling…" at its lower edge, and the controls under them, as Zyke Phone shows it. Beside it, the round
 * picture of the lists.
 */
@Composable
private fun CallPreview(photo: ImageBitmap, name: String) {
    val config = LocalConfiguration.current
    val screenW = config.screenWidthDp.dp
    val screenH = config.screenHeightDp.dp
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val scale = minOf(maxWidth / screenW, (maxHeight - LIST_ROOM) / screenH).coerceIn(MIN_SCALE, 1f)
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
            Box(
                Modifier.size(screenW * scale, screenH * scale).clip(RoundedCornerShape(PHONE_CORNER))
                    .semantics { contentDescription = "Preview of the call screen with this photo" },
                contentAlignment = Alignment.Center
            ) {
                Box(Modifier.requiredSize(screenW, screenH).graphicsLayer { scaleX = scale; scaleY = scale }) {
                    SuiteOnPhoto(SuiteApps.PHONE) { PreviewCall(photo, name) }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                Image(photo, null, Modifier.size(LIST_AVATAR).clip(CircleShape), contentScale = ContentScale.Crop)
                Text(name.ifBlank { "New contact" }, style = SuiteType.title, maxLines = 1)
            }
        }
    }
}

@Composable
private fun PreviewCall(photo: ImageBitmap, name: String) {
    val colors = SuiteTheme.colors
    Box(Modifier.fillMaxSize().background(colors.paper)) {
        CallPhotoBackdrop(photo) { photoBottom ->
            Column(
                Modifier.fillMaxSize().padding(horizontal = SuiteMetrics.gutter, vertical = Spacing.xl),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Spacer(Modifier.height((photoBottom - NAME_OVER).coerceAtLeast(0.dp)))
                Text(
                    name.ifBlank { "New contact" }, Modifier.fillMaxWidth(), style = SuiteType.display, textAlign = TextAlign.Center,
                    maxLines = 2
                )
                Text("Calling…", style = SuiteType.title, color = colors.muted, maxLines = 1)
                Spacer(Modifier.weight(1f))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    listOf(R.drawable.ic_incall_mic_24, R.drawable.ic_incall_speaker_24, R.drawable.ic_incall_pause_24).forEach {
                        Box(Modifier.size(CONTROL).clip(CircleShape).background(colors.tray), contentAlignment = Alignment.Center) {
                            SuiteIcon(it, tint = colors.ink)
                        }
                    }
                }
                Spacer(Modifier.height(Spacing.xl))
                Box(Modifier.size(CONTROL).clip(CircleShape).background(colors.danger), contentAlignment = Alignment.Center) {
                    SuiteIcon(R.drawable.ic_incall_end_24, tint = colors.paper)
                }
            }
        }
    }
}

/** The square of [picture] to keep, scaled to the size Android keeps for a contact's photo. */
internal fun cropped(picture: Bitmap, square: CropSquare): ImageBitmap = croppedBitmap(picture, square).asImageBitmap()

internal fun croppedBitmap(picture: Bitmap, square: CropSquare): Bitmap {
    val cut = Bitmap.createBitmap(picture, square.left, square.top, square.side, square.side)
    return if (cut.width > CONTACT_PHOTO_PX) Bitmap.createScaledBitmap(cut, CONTACT_PHOTO_PX, CONTACT_PHOTO_PX, true) else cut
}

/** Android's own size for a contact's photo. */
internal const val CONTACT_PHOTO_PX = 720

private const val SHADE_ALPHA = 0.6f
private const val FRAME_ALPHA = 0.9f
private const val GUIDE_ALPHA = 0.5f
private const val MIN_SCALE = 0.3f
private val LIST_ROOM = 72.dp
private val LIST_AVATAR = 48.dp
private val PHONE_CORNER = 20.dp
private val NAME_OVER = 64.dp
private val CONTROL = 64.dp
