package com.zyke.message.presentation.suite

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.zyke.message.domain.contacts.ContactPresentation
import com.zyke.message.presentation.common.Text
import com.zyke.message.presentation.theme.SuitePalette
import com.zyke.message.presentation.theme.isDarkScheme

private const val INITIALS_SHARE = 0.36f

/**
 * The signature avatar: the person's [photo] or, without one, their initials on one of eight tonal fills that is the same every time
 * for the same [name] (`ContactPresentation.tintIndex`), all in the [PebbleShape]. A blank [name] (a number that is nobody's) shows a
 * person glyph. Decoration: the row that holds it says the name, so a screen reader skips it. The caller loads the photo.
 */
@Composable
fun SuiteAvatar(
    name: String?,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    photo: ImageBitmap? = null,
    shape: Shape = PebbleShape
) {
    val named = !name.isNullOrBlank()
    val tint = SuitePalette.tint(if (name != null && named) ContactPresentation.tintIndex(name) else 0)
    val dark = isDarkScheme()
    val fill = if (dark) tint.darkFill else tint.lightFill
    val ink = if (dark) tint.darkInk else tint.lightInk
    val textSize = with(LocalDensity.current) { (size * INITIALS_SHARE).toSp() }
    Box(modifier.size(size).clip(shape).background(fill).clearAndSetSemantics { }, contentAlignment = Alignment.Center) {
        when {
            photo != null -> Image(photo, contentDescription = "", modifier = Modifier.size(size), contentScale = ContentScale.Crop)
            name != null && named -> Text(
                ContactPresentation.initials(name), color = ink, fontSize = textSize, fontWeight = FontWeight.Bold, maxLines = 1
            )
            else -> SuiteIcon(SuiteIcons.People, tint = ink, size = size / 2)
        }
    }
}
