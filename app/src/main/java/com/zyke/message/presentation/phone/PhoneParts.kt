package com.zyke.message.presentation.phone

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.zyke.message.domain.contacts.ContactPhotoSource
import com.zyke.message.domain.contacts.NoContactPhotos
import com.zyke.message.presentation.suite.SuiteAvatar
import com.zyke.message.presentation.theme.IconSize
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Where contact pictures come from (the container's source; none in Demo mode). Provided by the activity. */
internal val LocalPhonePhotos = staticCompositionLocalOf<ContactPhotoSource> { NoContactPhotos }

/** The one decorative icon of the Phone app: the row or button it sits in says what it is, so a screen reader skips it. */
@Composable
internal fun PhoneIcon(icon: Int, modifier: Modifier = Modifier, tint: Color = MaterialTheme.colorScheme.onSurface,
    size: Dp = IconSize.lg) {
    Image(painterResource(icon), contentDescription = null, modifier = modifier.size(size), colorFilter = ColorFilter.tint(tint))
}

/**
 * The avatar of a number or a person: the suite's pebble ([SuiteAvatar]) with the contact's picture when there is one, else their initials on
 * a tint that is the same every time for the same name, else a person glyph for a number that is nobody's. Decorative: the row that holds it
 * speaks the name.
 */
@Composable
internal fun PhoneAvatar(name: String?, contactId: Long?, hasPhoto: Boolean, modifier: Modifier = Modifier, size: Dp = 44.dp) {
    val photos = LocalPhonePhotos.current
    val photo by produceState<ImageBitmap?>(null, contactId, hasPhoto) {
        value = if (contactId == null || !hasPhoto) null else withContext(Dispatchers.IO) {
            photos.photo(contactId, true)?.let { bytes -> BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap() }
        }
    }
    SuiteAvatar(name, modifier, size, photo)
}

/** The time of a call as the person's locale writes it (`9:41 am`, `21:41`). */
internal fun timeText(millis: Long, zone: java.time.ZoneId = java.time.ZoneId.systemDefault()): String =
    java.time.Instant.ofEpochMilli(millis).atZone(zone).format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT))

/** A day heading's date (`1 Dec 2026`) in the person's locale. */
internal fun dateText(date: LocalDate): String = date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))

/** A call's date and time for the history list. */
internal fun dateTimeText(millis: Long, zone: java.time.ZoneId = java.time.ZoneId.systemDefault()): String =
    java.time.Instant.ofEpochMilli(millis).atZone(zone).format(DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT))
