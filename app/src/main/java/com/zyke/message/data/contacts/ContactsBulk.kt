package com.zyke.message.data.contacts

import android.content.ContentResolver
import android.provider.ContactsContract.CommonDataKinds.Email
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.Contacts
import com.zyke.message.domain.contacts.Contact
import com.zyke.message.domain.contacts.ContactEmail
import com.zyke.message.domain.contacts.ContactPhone

/** Reads every contact's name, numbers and emails in three queries (what the duplicate finder compares), instead of one query per contact. */
internal object ContactsBulk {
    fun read(resolver: ContentResolver): List<Contact> {
        val phones = HashMap<Long, MutableList<ContactPhone>>()
        resolver.rows(Phone.CONTENT_URI, arrayOf(Phone.CONTACT_ID, Phone.NUMBER)) { c ->
            c.string(1)?.takeIf { it.isNotBlank() }?.let { phones.getOrPut(c.long(0)) { ArrayList() } += ContactPhone(it) }
        }
        val emails = HashMap<Long, MutableList<ContactEmail>>()
        resolver.rows(Email.CONTENT_URI, arrayOf(Email.CONTACT_ID, Email.ADDRESS)) { c ->
            c.string(1)?.takeIf { it.isNotBlank() }?.let { emails.getOrPut(c.long(0)) { ArrayList() } += ContactEmail(it) }
        }
        return resolver.rows(
            Contacts.CONTENT_URI, arrayOf(Contacts._ID, Contacts.LOOKUP_KEY,
                Contacts.DISPLAY_NAME_PRIMARY), "${Contacts.IN_VISIBLE_GROUP}=1"
        ) { c ->
            val id = c.long(0)
            Contact(id, c.string(1).orEmpty(), c.string(2).orEmpty(), phones = phones[id].orEmpty(), emails = emails[id].orEmpty())
        }
    }
}
