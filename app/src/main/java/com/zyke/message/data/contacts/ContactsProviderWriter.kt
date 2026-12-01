package com.zyke.message.data.contacts

import android.content.ContentProviderOperation
import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.OperationApplicationException
import android.os.RemoteException
import android.provider.ContactsContract
import android.provider.ContactsContract.AggregationExceptions
import android.provider.ContactsContract.CommonDataKinds.GroupMembership
import android.provider.ContactsContract.CommonDataKinds.Photo
import android.provider.ContactsContract.Contacts
import android.provider.ContactsContract.Data
import android.provider.ContactsContract.Groups
import android.provider.ContactsContract.RawContacts
import com.zyke.message.domain.contacts.ContactAccount
import com.zyke.message.domain.contacts.ContactAccounts
import com.zyke.message.domain.contacts.ContactDraft
import com.zyke.message.domain.contacts.ContactDraftProblem
import com.zyke.message.domain.contacts.ContactDrafts
import com.zyke.message.domain.contacts.ContactSaveResult
import com.zyke.message.domain.contacts.ContactsReader
import com.zyke.message.domain.contacts.ContactsSettings
import com.zyke.message.domain.contacts.ContactsWriter
import com.zyke.message.domain.contacts.MergeSuggestion
import com.zyke.message.domain.contacts.MergeSuggestions
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Writes the phone's contacts through `ContactsContract` (needs WRITE_CONTACTS). Changes are written as the person's own, never as a sync
 * adapter, so Google's adapter sees them and sends them on its schedule. A refusal (no permission, a read-only account) is
 * [ContactSaveResult.Failed] or false, never a crash. Nothing here reads or logs the contents beyond what it writes.
 */
class ContactsProviderWriter(
    context: Context,
    private val reader: ContactsReader,
    private val settings: ContactsSettings,
    private val io: CoroutineDispatcher = Dispatchers.IO
) : ContactsWriter {
    private val resolver: ContentResolver = (context.applicationContext ?: context).contentResolver

    override suspend fun create(draft: ContactDraft): ContactSaveResult = withContext(io) {
        ContactDrafts.problem(draft)?.let { return@withContext ContactSaveResult.Invalid(it) }
        val account = draft.account ?: ContactAccounts.defaultFor(settings.preferences.value, reader.accounts())
        val results = batch(ContactWriteOps.create(draft, account)) ?: return@withContext ContactSaveResult.Failed
        val rawId = results.firstOrNull()?.uri?.let { ContentUris.parseId(it) } ?: return@withContext ContactSaveResult.Failed
        saved(contactIdOfRaw(rawId))
    }

    override suspend fun update(draft: ContactDraft): ContactSaveResult = withContext(io) {
        val id = draft.id ?: return@withContext ContactSaveResult.Invalid(ContactDraftProblem.EMPTY)
        ContactDrafts.problem(draft)?.let { return@withContext ContactSaveResult.Invalid(it) }
        val raws = rawContactIds(id)
        if (raws.isEmpty() || batch(ContactWriteOps.update(draft, raws)) == null) ContactSaveResult.Failed else saved(id)
    }

    override suspend fun delete(id: Long): Boolean = withContext(io) {
        try {
            resolver.delete(ContentUris.withAppendedId(Contacts.CONTENT_URI, id), null, null) > 0
        } catch (_: SecurityException) {
            false
        }
    }

    override suspend fun setStarred(id: Long, starred: Boolean): Boolean = withContext(io) {
        val values = ContentValues().apply { put(Contacts.STARRED, if (starred) 1 else 0) }
        try {
            resolver.update(ContentUris.withAppendedId(Contacts.CONTENT_URI, id), values, null, null) > 0
        } catch (_: SecurityException) {
            false
        }
    }

    override suspend fun mergeSuggestions(): List<MergeSuggestion> = withContext(io) { MergeSuggestions.find(ContactsBulk.read(resolver)) }

    override suspend fun merge(ids: List<Long>): Boolean = withContext(io) {
        val groups = ids.distinct().map { rawContactIds(it) }.filter { it.isNotEmpty() }
        if (groups.size < 2) return@withContext false
        val ops = ArrayList<ContentProviderOperation>()
        val first = groups.first().first()
        for (other in groups.drop(1).flatten()) {
            ops += ContentProviderOperation.newUpdate(AggregationExceptions.CONTENT_URI)
                .withValue(AggregationExceptions.RAW_CONTACT_ID1, first)
                .withValue(AggregationExceptions.RAW_CONTACT_ID2, other)
                .withValue(AggregationExceptions.TYPE, AggregationExceptions.TYPE_KEEP_TOGETHER).build()
        }
        batch(ops) != null
    }

    override suspend fun setPhoto(id: Long, image: ByteArray): Boolean = withContext(io) {
        val raw = rawContactIds(id).firstOrNull() ?: return@withContext false
        val existing = resolver.rows(
            Data.CONTENT_URI, arrayOf(Data._ID), "${Data.RAW_CONTACT_ID}=? AND ${Data.MIMETYPE}=?", arrayOf(raw.toString(),
                Photo.CONTENT_ITEM_TYPE)
        ) { c -> c.long(0) }.firstOrNull()
        val op = if (existing != null) {
            ContentProviderOperation.newUpdate(ContentUris.withAppendedId(Data.CONTENT_URI, existing)).withValue(Photo.PHOTO, image).build()
        } else {
            ContentProviderOperation.newInsert(Data.CONTENT_URI).withValue(Data.RAW_CONTACT_ID, raw)
                .withValue(Data.MIMETYPE, Photo.CONTENT_ITEM_TYPE).withValue(Photo.PHOTO, image).build()
        }
        batch(listOf(op)) != null
    }

    override suspend fun setGroupMember(id: Long, groupId: Long, member: Boolean): Boolean = withContext(io) {
        val group = groupAccount(groupId) ?: return@withContext false
        val raw = rawContactIn(id, group) ?: return@withContext false
        val selection = "${Data.RAW_CONTACT_ID}=? AND ${Data.MIMETYPE}=? AND ${GroupMembership.GROUP_ROW_ID}=?"
        val args = arrayOf(raw.toString(), GroupMembership.CONTENT_ITEM_TYPE, groupId.toString())
        val present = resolver.rows(Data.CONTENT_URI, arrayOf(Data._ID), selection, args) { c -> c.long(0) }.isNotEmpty()
        when {
            member == present -> true
            member -> batch(
                listOf(
                    ContentProviderOperation.newInsert(Data.CONTENT_URI).withValue(Data.RAW_CONTACT_ID, raw)
                        .withValue(Data.MIMETYPE, GroupMembership.CONTENT_ITEM_TYPE).withValue(GroupMembership.GROUP_ROW_ID,
                            groupId).build()
                )
            ) != null
            else -> batch(listOf(ContentProviderOperation.newDelete(Data.CONTENT_URI).withSelection(selection, args).build())) != null
        }
    }

    private fun batch(ops: List<ContentProviderOperation>) = try {
        resolver.applyBatch(ContactsContract.AUTHORITY, ArrayList(ops)).toList()
    } catch (_: SecurityException) {
        null
    } catch (_: OperationApplicationException) {
        null
    } catch (_: RemoteException) {
        null
    }

    private fun rawContactIds(contactId: Long): List<Long> = resolver.rows(
        RawContacts.CONTENT_URI, arrayOf(RawContacts._ID), "${RawContacts.CONTACT_ID}=? AND ${RawContacts.DELETED}=0",
        arrayOf(contactId.toString()), "${RawContacts._ID} ASC"
    ) { c -> c.long(0) }

    private fun contactIdOfRaw(rawId: Long): Long = resolver.rows(
        RawContacts.CONTENT_URI, arrayOf(RawContacts.CONTACT_ID), "${RawContacts._ID}=?", arrayOf(rawId.toString())
    ) { c -> c.long(0) }.firstOrNull() ?: 0L

    private fun saved(contactId: Long): ContactSaveResult {
        val key = resolver.rows(
            Contacts.CONTENT_URI, arrayOf(Contacts.LOOKUP_KEY), "${Contacts._ID}=?", arrayOf(contactId.toString())
        ) { c -> c.string(0) }.firstOrNull()
        return if (contactId > 0 && key != null) ContactSaveResult.Saved(contactId, key) else ContactSaveResult.Failed
    }

    private fun groupAccount(groupId: Long): ContactAccount? = resolver.rows(
        Groups.CONTENT_URI, arrayOf(Groups.ACCOUNT_NAME, Groups.ACCOUNT_TYPE), "${Groups._ID}=?", arrayOf(groupId.toString())
    ) { c -> accountOf(c.string(0), c.string(1)) }.firstOrNull()

    private fun rawContactIn(contactId: Long, account: ContactAccount): Long? = resolver.rows(
        RawContacts.CONTENT_URI, arrayOf(RawContacts._ID, RawContacts.ACCOUNT_NAME, RawContacts.ACCOUNT_TYPE),
        "${RawContacts.CONTACT_ID}=? AND ${RawContacts.DELETED}=0", arrayOf(contactId.toString())
    ) { c -> if (accountOf(c.string(1), c.string(2)) == account) c.long(0) else null }.firstOrNull()
}
