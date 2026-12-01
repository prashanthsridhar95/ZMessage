package com.zyke.message.data.contacts

import android.content.ContentResolver
import android.database.Cursor
import android.provider.ContactsContract.CommonDataKinds.Email
import android.provider.ContactsContract.CommonDataKinds.Event
import android.provider.ContactsContract.CommonDataKinds.GroupMembership
import android.provider.ContactsContract.CommonDataKinds.Note
import android.provider.ContactsContract.CommonDataKinds.Organization
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.CommonDataKinds.StructuredName
import android.provider.ContactsContract.CommonDataKinds.StructuredPostal
import android.provider.ContactsContract.CommonDataKinds.Website
import android.provider.ContactsContract.Contacts
import android.provider.ContactsContract.Data
import android.provider.ContactsContract.RawContacts
import com.zyke.message.domain.contacts.Contact
import com.zyke.message.domain.contacts.ContactAccount
import com.zyke.message.domain.contacts.ContactAddress
import com.zyke.message.domain.contacts.ContactEmail
import com.zyke.message.domain.contacts.ContactEvent
import com.zyke.message.domain.contacts.ContactPhone
import com.zyke.message.domain.contacts.EmailKind
import com.zyke.message.domain.contacts.EventKind
import com.zyke.message.domain.contacts.PartialDate
import com.zyke.message.domain.contacts.PhoneKind

/** Reads one contact in full: the Contacts row, every Data row of its raw contacts, and the accounts those raw contacts live in. */
internal class ContactDetailsReader(private val resolver: ContentResolver) {
    fun read(selection: String, args: Array<String>): Contact? {
        val head = resolver.rows(
            Contacts.CONTENT_URI, arrayOf(Contacts._ID, Contacts.LOOKUP_KEY, Contacts.DISPLAY_NAME_PRIMARY, Contacts.STARRED,
                Contacts.PHOTO_ID),
            selection, args, null
        ) { c -> Head(c.long(0), c.string(1).orEmpty(), c.string(2).orEmpty(), c.int(3) == 1, c.long(4) > 0) }.firstOrNull() ?: return null
        val draft = Builder()
        resolver.rows(Data.CONTENT_URI, COLUMNS, "${Data.CONTACT_ID}=?", arrayOf(head.id.toString()),
            "${Data.IS_SUPER_PRIMARY} DESC") { c ->
            draft.add(c.string(0), c.string(1), c.string(2), c.string(3), c.isPrimary())
        }
        return Contact(
            id = head.id, lookupKey = head.lookupKey, displayName = head.name, givenName = draft.given, familyName = draft.family,
            phones = draft.phones, emails = draft.emails, organization = draft.organization, note = draft.note, birthday = draft.birthday,
            starred = head.starred, hasPhoto = head.hasPhoto, accounts = accountsOf(head.id), addresses = draft.addresses,
            events = draft.events, websites = draft.websites, groupIds = draft.groupIds
        )
    }

    private fun accountsOf(contactId: Long): List<ContactAccount> = resolver.rows(
        RawContacts.CONTENT_URI, arrayOf(RawContacts.ACCOUNT_NAME, RawContacts.ACCOUNT_TYPE),
        "${RawContacts.CONTACT_ID}=? AND ${RawContacts.DELETED}=0", arrayOf(contactId.toString()), null
    ) { c -> accountOf(c.string(0), c.string(1)) }.distinct()

    private class Head(val id: Long, val lookupKey: String, val name: String, val starred: Boolean, val hasPhoto: Boolean)

    /** Collects the rows of one contact by their mime type. */
    private class Builder {
        var given = ""
        var family = ""
        var organization: String? = null
        var note: String? = null
        var birthday: PartialDate? = null
        val phones = ArrayList<ContactPhone>()
        val emails = ArrayList<ContactEmail>()
        val addresses = ArrayList<ContactAddress>()
        val events = ArrayList<ContactEvent>()
        val websites = ArrayList<String>()
        val groupIds = ArrayList<Long>()

        fun add(mime: String?, d1: String?, d2: String?, d3: String?, primary: Boolean) {
            val type = d2?.toIntOrNull() ?: 0
            val value = d1?.takeIf { it.isNotBlank() }
            when (mime) {
                StructuredName.CONTENT_ITEM_TYPE -> if (given.isEmpty() && family.isEmpty()) { given = d2.orEmpty(); family = d3.orEmpty() }
                Phone.CONTENT_ITEM_TYPE -> value?.let { phones += ContactPhone(it, phoneKind(type), customLabel(type, Phone.TYPE_CUSTOM,
                    d3), primary) }
                Email.CONTENT_ITEM_TYPE -> value?.let { emails += ContactEmail(it, emailKind(type), customLabel(type, Email.TYPE_CUSTOM,
                    d3)) }
                Organization.CONTENT_ITEM_TYPE -> if (organization == null) organization = value
                Note.CONTENT_ITEM_TYPE -> if (note == null) note = value
                StructuredPostal.CONTENT_ITEM_TYPE -> value?.let { addresses += ContactAddress(it, addressLabel(type, d3)) }
                Website.CONTENT_ITEM_TYPE -> value?.let { websites += it }
                Event.CONTENT_ITEM_TYPE -> value?.let { addEvent(it, type, d3) }
                GroupMembership.CONTENT_ITEM_TYPE -> d1?.toLongOrNull()?.let { groupIds += it }
            }
        }

        private fun addEvent(text: String, type: Int, label: String?) {
            val date = PartialDate.parse(text) ?: return
            when (type) {
                Event.TYPE_BIRTHDAY -> if (birthday == null) birthday = date
                Event.TYPE_ANNIVERSARY -> events += ContactEvent(date, EventKind.ANNIVERSARY)
                else -> events += ContactEvent(date, EventKind.OTHER, label?.takeIf { it.isNotBlank() })
            }
        }
    }

    private companion object {
        private const val IS_PRIMARY_COLUMN = 4
        private const val IS_SUPER_PRIMARY_COLUMN = 5

        fun Cursor.isPrimary(): Boolean = int(IS_PRIMARY_COLUMN) == 1 || int(IS_SUPER_PRIMARY_COLUMN) == 1

        // DATA1..DATA3 (for a phone: number, type, label; GroupMembership keeps its group id in DATA1).
        val COLUMNS = arrayOf(Data.MIMETYPE, Data.DATA1, Data.DATA2, Data.DATA3, Data.IS_PRIMARY, Data.IS_SUPER_PRIMARY)

        fun customLabel(type: Int, custom: Int, label: String?): String? = label?.takeIf { type == custom && it.isNotBlank() }

        fun addressLabel(type: Int, label: String?): String? = when (type) {
            StructuredPostal.TYPE_HOME -> "Home"
            StructuredPostal.TYPE_WORK -> "Work"
            else -> label?.takeIf { it.isNotBlank() }
        }

        fun phoneKind(type: Int) = when (type) {
            Phone.TYPE_MOBILE -> PhoneKind.MOBILE
            Phone.TYPE_HOME -> PhoneKind.HOME
            Phone.TYPE_WORK, Phone.TYPE_WORK_MOBILE -> PhoneKind.WORK
            Phone.TYPE_MAIN -> PhoneKind.MAIN
            else -> PhoneKind.OTHER
        }

        fun emailKind(type: Int) = when (type) {
            Email.TYPE_HOME -> EmailKind.HOME
            Email.TYPE_WORK -> EmailKind.WORK
            else -> EmailKind.OTHER
        }
    }
}
