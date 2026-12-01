package com.zyke.message.di

import android.content.Context
import com.zyke.message.data.contacts.ContactFilesAdapter
import com.zyke.message.data.contacts.ContactPhotoAdapter
import com.zyke.message.data.contacts.ContactsProviderWriter
import com.zyke.message.data.contacts.ContactsProviderReader
import com.zyke.message.data.contacts.ContactsSettingsStore
import com.zyke.message.domain.contacts.ContactFiles
import com.zyke.message.domain.contacts.ContactPhotoSource
import com.zyke.message.domain.contacts.ContactsReader
import com.zyke.message.domain.contacts.ContactsRepository
import com.zyke.message.domain.contacts.ContactsSettings
import com.zyke.message.domain.contacts.ContactsWriter
import com.zyke.message.domain.contacts.DemoContacts
import com.zyke.message.domain.contacts.InMemoryContactsSettings
import com.zyke.message.domain.contacts.NoContactFiles
import com.zyke.message.domain.contacts.NoContactPhotos

/** Zyke Contacts: the phone's contacts (and the Google ones synced into them), their photos and the person's choices for the app. */
interface ContactsParts {
    /** Reads and writes the phone's contacts; made-up people held in memory in Demo mode. */
    val contacts: ContactsRepository

    /** The photos of those contacts as bytes (none in Demo mode). */
    val contactPhotos: ContactPhotoSource

    /** Reads and writes the .vcf file the person picked (import and export). */
    val contactFiles: ContactFiles

    /** Sort order, name format and the default account for new contacts. */
    val contactsSettings: ContactsSettings
}

internal class ContactsModule(private val context: Context, private val demo: Boolean) : ContactsParts {
    override val contactsSettings: ContactsSettings by lazy { if (demo) InMemoryContactsSettings() else ContactsSettingsStore(context) }

    override val contacts: ContactsRepository by lazy {
        if (demo) {
            DemoContacts.repository()
        } else {
            val reader: ContactsReader = ContactsProviderReader(context, contactsSettings)
            val writer: ContactsWriter = ContactsProviderWriter(context, reader, contactsSettings)
            object : ContactsRepository, ContactsReader by reader, ContactsWriter by writer {}
        }
    }

    override val contactFiles: ContactFiles by lazy { if (demo) NoContactFiles else ContactFilesAdapter(context) }

    override val contactPhotos: ContactPhotoSource by lazy { if (demo) NoContactPhotos else ContactPhotoAdapter(context) }
}
