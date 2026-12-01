package com.zyke.message.data.contacts

import android.content.ContentResolver
import android.content.ContentUris
import android.content.Context
import android.provider.ContactsContract.Contacts
import com.zyke.message.domain.contacts.ContactPhotoSource
import com.zyke.message.domain.demo.AppDemo
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException

/** Reads a contact's photo from the contacts provider as the bytes of the image. Null for no photo, no permission or Demo mode. */
class ContactPhotoAdapter(context: Context, private val io: CoroutineDispatcher = Dispatchers.IO) : ContactPhotoSource {
    private val resolver: ContentResolver = (context.applicationContext ?: context).contentResolver

    override suspend fun photo(contactId: Long, thumbnail: Boolean): ByteArray? = withContext(io) {
        if (AppDemo.active || contactId <= 0) return@withContext null
        val uri = ContentUris.withAppendedId(Contacts.CONTENT_URI, contactId)
        try {
            Contacts.openContactPhotoInputStream(resolver, uri, !thumbnail)?.use { it.readBytes() }
        } catch (_: SecurityException) {
            null
        } catch (_: IOException) {
            null
        }
    }
}
