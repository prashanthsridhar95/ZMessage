package com.zyke.message.presentation.contacts

import com.zyke.message.domain.contacts.AppContactPhotos
import com.zyke.message.domain.contacts.ContactPhotoSource
import com.zyke.message.domain.contacts.NoContactPhotos

/** Which photo source the avatars of the Contacts app read: none in Demo mode, otherwise the one the `Application` installed. */
internal object ContactPhotoBridge {
    fun of(deps: ContactsDeps): ContactPhotoSource = if (deps.demo) NoContactPhotos else AppContactPhotos
}
