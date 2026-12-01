package com.zyke.message.data.contacts

import android.content.ContentProviderOperation
import android.provider.ContactsContract.CommonDataKinds.Email
import android.provider.ContactsContract.CommonDataKinds.Event
import android.provider.ContactsContract.CommonDataKinds.Note
import android.provider.ContactsContract.CommonDataKinds.Organization
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.CommonDataKinds.StructuredName
import android.provider.ContactsContract.CommonDataKinds.StructuredPostal
import android.provider.ContactsContract.CommonDataKinds.Website
import android.provider.ContactsContract.Data
import android.provider.ContactsContract.RawContacts
import com.zyke.message.domain.contacts.ContactAccount
import com.zyke.message.domain.contacts.ContactDraft
import com.zyke.message.domain.contacts.ContactEmail
import com.zyke.message.domain.contacts.ContactPhone
import com.zyke.message.domain.contacts.EmailKind
import com.zyke.message.domain.contacts.EventKind
import com.zyke.message.domain.contacts.PartialDate
import com.zyke.message.domain.contacts.PhoneKind

/**
 * Turns a [ContactDraft] into provider operations. A new contact is one RawContacts insert followed by Data inserts that point back to
 * it; an edit deletes the rows the editor owns and writes them again, and never touches rows it does not show (addresses, websites,
 * other dates, the photo, group labels). Pure construction: nothing here runs a query.
 */
internal object ContactWriteOps {
    /** Operations that create the whole draft in [account]; the first one's result is the new raw contact. */
    fun create(draft: ContactDraft, account: ContactAccount): List<ContentProviderOperation> {
        val ops = ArrayList<ContentProviderOperation>()
        ops += ContentProviderOperation.newInsert(RawContacts.CONTENT_URI)
            .withValue(RawContacts.ACCOUNT_TYPE, account.type.ifEmpty { null })
            .withValue(RawContacts.ACCOUNT_NAME, account.name.ifEmpty { null })
            .build()
        ops += dataRows(draft, owner = null)
        ops += extraRows(draft, owner = null)
        return ops
    }

    /** Operations that replace the editable rows of the raw contacts [rawIds] with the draft, written to the first of them. */
    fun update(draft: ContactDraft, rawIds: List<Long>): List<ContentProviderOperation> {
        val ops = ArrayList<ContentProviderOperation>()
        val ids = rawIds.joinToString(",")
        val mimes = listOf(StructuredName.CONTENT_ITEM_TYPE, Phone.CONTENT_ITEM_TYPE, Email.CONTENT_ITEM_TYPE,
            Organization.CONTENT_ITEM_TYPE, Note.CONTENT_ITEM_TYPE)
            .joinToString(",") { "'$it'" }
        ops += ContentProviderOperation.newDelete(Data.CONTENT_URI)
            .withSelection("${Data.RAW_CONTACT_ID} IN ($ids) AND ${Data.MIMETYPE} IN ($mimes)", null).build()
        ops += ContentProviderOperation.newDelete(Data.CONTENT_URI)
            .withSelection(
                "${Data.RAW_CONTACT_ID} IN ($ids) AND ${Data.MIMETYPE}=? AND ${Event.TYPE}=?",
                arrayOf(Event.CONTENT_ITEM_TYPE, Event.TYPE_BIRTHDAY.toString())
            ).build()
        ops += dataRows(draft, owner = rawIds.first())
        return ops
    }

    private fun dataRows(draft: ContactDraft, owner: Long?): List<ContentProviderOperation> {
        val rows = ArrayList<ContentProviderOperation>()
        if (draft.givenName.isNotBlank() || draft.familyName.isNotBlank()) {
            rows += insert(owner, StructuredName.CONTENT_ITEM_TYPE)
                .withValue(StructuredName.GIVEN_NAME, draft.givenName.trim().ifEmpty { null })
                .withValue(StructuredName.FAMILY_NAME, draft.familyName.trim().ifEmpty { null }).build()
        }
        draft.phones.forEach { rows += phoneRow(owner, it) }
        draft.emails.forEach { rows += emailRow(owner, it) }
        draft.organization?.takeIf { it.isNotBlank() }?.let {
            rows += insert(owner, Organization.CONTENT_ITEM_TYPE).withValue(Organization.COMPANY, it.trim()).build()
        }
        draft.note?.takeIf { it.isNotBlank() }?.let { rows += insert(owner, Note.CONTENT_ITEM_TYPE).withValue(Note.NOTE,
            it.trim()).build() }
        draft.birthday?.let { rows += eventRow(owner, it, Event.TYPE_BIRTHDAY, null) }
        return rows
    }

    /** The rows only a create writes (a restored contact brings its addresses, websites and dates back). */
    private fun extraRows(draft: ContactDraft, owner: Long?): List<ContentProviderOperation> {
        val rows = ArrayList<ContentProviderOperation>()
        draft.addresses.forEach {
            rows += insert(owner, StructuredPostal.CONTENT_ITEM_TYPE)
                .withValue(StructuredPostal.FORMATTED_ADDRESS, it.formatted).withValue(StructuredPostal.TYPE,
                    StructuredPostal.TYPE_OTHER).build()
        }
        draft.websites.forEach { rows += insert(owner, Website.CONTENT_ITEM_TYPE).withValue(Website.URL, it).build() }
        draft.events.forEach {
            val type = when {
                it.kind == EventKind.ANNIVERSARY -> Event.TYPE_ANNIVERSARY
                it.label != null -> Event.TYPE_CUSTOM
                else -> Event.TYPE_OTHER
            }
            rows += eventRow(owner, it.date, type, it.label)
        }
        return rows
    }

    private fun insert(owner: Long?, mime: String): ContentProviderOperation.Builder {
        val builder = ContentProviderOperation.newInsert(Data.CONTENT_URI)
        if (owner == null) builder.withValueBackReference(Data.RAW_CONTACT_ID, 0) else builder.withValue(Data.RAW_CONTACT_ID, owner)
        return builder.withValue(Data.MIMETYPE, mime)
    }

    private fun phoneRow(owner: Long?, phone: ContactPhone): ContentProviderOperation {
        val type = when (phone.kind) {
            PhoneKind.MOBILE -> Phone.TYPE_MOBILE
            PhoneKind.HOME -> Phone.TYPE_HOME
            PhoneKind.WORK -> Phone.TYPE_WORK
            PhoneKind.MAIN -> Phone.TYPE_MAIN
            PhoneKind.OTHER -> Phone.TYPE_OTHER
        }
        return insert(owner, Phone.CONTENT_ITEM_TYPE).withValue(Phone.NUMBER, phone.number.trim()).withValue(Phone.TYPE, type)
            .withValue(Data.IS_PRIMARY, if (phone.primary) 1 else 0).build()
    }

    private fun emailRow(owner: Long?, email: ContactEmail): ContentProviderOperation {
        val type = when (email.kind) {
            EmailKind.HOME -> Email.TYPE_HOME
            EmailKind.WORK -> Email.TYPE_WORK
            EmailKind.OTHER -> Email.TYPE_OTHER
        }
        return insert(owner, Email.CONTENT_ITEM_TYPE).withValue(Email.ADDRESS, email.address.trim()).withValue(Email.TYPE, type).build()
    }

    private fun eventRow(owner: Long?, date: PartialDate, type: Int, label: String?): ContentProviderOperation {
        val builder = insert(owner, Event.CONTENT_ITEM_TYPE).withValue(Event.START_DATE, dateText(date)).withValue(Event.TYPE, type)
        if (type == Event.TYPE_CUSTOM && label != null) builder.withValue(Event.LABEL, label)
        return builder.build()
    }

    fun dateText(date: PartialDate): String {
        val monthDay = "%02d-%02d".format(date.month, date.day)
        return date.year?.let { "%04d-%s".format(it, monthDay) } ?: "--$monthDay"
    }
}
