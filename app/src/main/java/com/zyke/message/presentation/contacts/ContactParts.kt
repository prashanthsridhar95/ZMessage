package com.zyke.message.presentation.contacts

import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.zyke.message.domain.contacts.ContactPhotoSource
import com.zyke.message.domain.contacts.NoContactPhotos
import com.zyke.message.presentation.suite.SuiteAvatar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Where avatars get photos from: provided by the Contacts host so no composable names the data layer. */
val LocalContactPhotos = compositionLocalOf<ContactPhotoSource> { NoContactPhotos }

private val photoCache = LruCache<String, ImageBitmap>(PHOTO_CACHE_SIZE)

private const val PHOTO_CACHE_SIZE = 96

/**
 * The pebble picture of a contact ([SuiteAvatar]): the photo when there is one, else the initials on a tonal colour that is the same every
 * time for the same name (so a person is recognisable at a glance). The avatar is decoration beside the name, so it says nothing to a screen reader.
 */
@Composable
fun ContactAvatar(name: String, contactId: Long, hasPhoto: Boolean, size: Dp, modifier: Modifier = Modifier,
    thumbnail: Boolean = size <= 72.dp) {
    val source = LocalContactPhotos.current
    val photo by produceState<ImageBitmap?>(null, contactId, hasPhoto, thumbnail) {
        value = if (!hasPhoto || contactId <= 0) null else loadPhoto(source, contactId, thumbnail)
    }
    SuiteAvatar(name, modifier, size, photo)
}

private suspend fun loadPhoto(source: ContactPhotoSource, id: Long, thumbnail: Boolean): ImageBitmap? {
    val key = "$id/$thumbnail"
    photoCache.get(key)?.let { return it }
    val bytes = source.photo(id, thumbnail) ?: return null
    return withContext(Dispatchers.Default) {
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()?.also { photoCache.put(key, it) }
    }
}

/** A glyph that is only decoration: the words beside it (or the button around it) say what it is. */
@Composable
fun ContactIcon(res: Int, modifier: Modifier = Modifier, tint: Color = MaterialTheme.colorScheme.primary, size: Dp = 24.dp) {
    Image(painterResource(res), contentDescription = null, modifier = modifier.size(size), colorFilter = ColorFilter.tint(tint))
}

/** A round 48 dp button with an icon; [label] is what a screen reader says ("Call Asha"). */
@Composable
fun ContactAction(res: Int, label: String, onClick: () -> Unit, modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.primary) {
    Box(
        modifier.size(48.dp).clip(CircleShape).semantics { contentDescription = label }.clickable(role = Role.Button,
            onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center
    ) { ContactIcon(res, tint = tint) }
}
