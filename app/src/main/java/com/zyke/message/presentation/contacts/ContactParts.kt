package com.zyke.message.presentation.contacts

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.zyke.message.domain.contacts.ContactPhotoSource
import com.zyke.message.domain.contacts.NoContactPhotos
import com.zyke.message.presentation.suite.SuiteAvatar
import com.zyke.message.presentation.suite.rememberSuitePhoto

/** Where avatars get photos from: provided by the Contacts host so no composable names the data layer. */
val LocalContactPhotos = compositionLocalOf<ContactPhotoSource> { NoContactPhotos }

/**
 * The pebble picture of a contact ([SuiteAvatar]): the photo when there is one, else the initials on a tonal colour that is the same every
 * time for the same name (so a person is recognisable at a glance). The avatar is decoration beside the name, so it says nothing to a screen reader.
 */
@Composable
fun ContactAvatar(name: String, contactId: Long, hasPhoto: Boolean, size: Dp, modifier: Modifier = Modifier,
    thumbnail: Boolean = size <= 72.dp) {
    val photo = rememberSuitePhoto(LocalContactPhotos.current, contactId, hasPhoto, size, thumbnail)
    SuiteAvatar(name, modifier, size, photo)
}
