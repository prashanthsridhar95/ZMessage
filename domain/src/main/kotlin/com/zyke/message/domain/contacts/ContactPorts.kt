package com.zyke.message.domain.contacts

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/** What saving a contact did. */
sealed interface ContactSaveResult {
    data class Saved(val id: Long, val lookupKey: String) : ContactSaveResult
    data class Invalid(val problem: ContactDraftProblem) : ContactSaveResult

    /** The write permission is missing, or the provider refused. */
    data object Failed : ContactSaveResult
}

/**
 * Reads the phone's contacts (`ContactsContract`), including those from Google accounts. Needs READ_CONTACTS; without it the
 * implementation gives empty results. Implemented in `data/contacts`; [NoContactsRepository] is the null object.
 */
interface ContactsReader {
    /** Every contact, sorted by name; emits again when the provider changes (a sync, an edit anywhere). */
    fun observeContacts(): Flow<List<ContactSummary>>

    fun observeFavourites(): Flow<List<ContactSummary>>

    /** Contacts whose name, number, email or organisation contains [query] (case and number formatting ignored). */
    suspend fun search(query: String, limit: Int = DEFAULT_LIMIT): List<ContactSummary>

    suspend fun get(id: Long): Contact?

    /** By lookup key, which still finds the contact after a sync or merge changed its id. */
    suspend fun getByLookupKey(lookupKey: String): Contact?

    /** The contact that has [number] (compared with `SuiteLinks.sameNumber`), if any. */
    suspend fun findByNumber(number: String): ContactSummary?

    suspend fun groups(): List<ContactGroup>

    /** The accounts contacts can be saved in, the phone itself included. */
    suspend fun accounts(): List<ContactAccount>

    /** The contacts that belong to the group (label) [groupId]. Additive: a reader that has no groups answers with an empty list. */
    suspend fun membersOf(groupId: Long): List<ContactSummary> = emptyList()

    /**
     * Names for many numbers at once (a call log, a thread list): the contact for each number that has one, keyed by the number as given.
     * The default asks [findByNumber] one by one; an implementation may do better.
     */
    suspend fun findByNumbers(numbers: List<String>): Map<String, ContactSummary> =
        numbers.distinct().mapNotNull { number -> findByNumber(number)?.let { number to it } }.toMap()

    companion object {
        const val DEFAULT_LIMIT = 50
    }
}

/** Writes contacts. Needs WRITE_CONTACTS; the provider's sync adapter (Google's) takes the change from there. */
interface ContactsWriter {
    suspend fun create(draft: ContactDraft): ContactSaveResult

    /** Updates the contact [ContactDraft.id] names; a draft without an id is [ContactSaveResult.Invalid]. */
    suspend fun update(draft: ContactDraft): ContactSaveResult

    suspend fun delete(id: Long): Boolean

    suspend fun setStarred(id: Long, starred: Boolean): Boolean

    /** Pairs of contacts that look like the same person; nothing is merged until [merge] is called with the person's choice. */
    suspend fun mergeSuggestions(): List<MergeSuggestion>

    /** Joins the contacts [ids] into one. */
    suspend fun merge(ids: List<Long>): Boolean

    /** Sets the photo of contact [id] from the bytes of an image (JPEG or PNG). Additive: a writer that cannot answers false. */
    suspend fun setPhoto(id: Long, image: ByteArray): Boolean = false

    /** Puts contact [id] into the group (label) [groupId], or takes it out. Additive: false when it cannot. */
    suspend fun setGroupMember(id: Long, groupId: Long, member: Boolean): Boolean = false
}

/** Everything about contacts one screen needs. */
interface ContactsRepository : ContactsReader, ContactsWriter

/** A contact photo, as the bytes of the image (the page decodes them); `thumbnail` asks for the small one a list uses. */
fun interface ContactPhotoSource {
    suspend fun photo(contactId: Long, thumbnail: Boolean): ByteArray?
}

object NoContactPhotos : ContactPhotoSource {
    override suspend fun photo(contactId: Long, thumbnail: Boolean): ByteArray? = null
}

/** No contacts and nothing saved: previews, tests, Demo mode and a phone where the permission is missing. */
object NoContactsRepository : ContactsRepository {
    override fun observeContacts(): Flow<List<ContactSummary>> = flowOf(emptyList())
    override fun observeFavourites(): Flow<List<ContactSummary>> = flowOf(emptyList())
    override suspend fun search(query: String, limit: Int): List<ContactSummary> = emptyList()
    override suspend fun get(id: Long): Contact? = null
    override suspend fun getByLookupKey(lookupKey: String): Contact? = null
    override suspend fun findByNumber(number: String): ContactSummary? = null
    override suspend fun groups(): List<ContactGroup> = emptyList()
    override suspend fun accounts(): List<ContactAccount> = emptyList()
    override suspend fun create(draft: ContactDraft): ContactSaveResult = ContactSaveResult.Failed
    override suspend fun update(draft: ContactDraft): ContactSaveResult = ContactSaveResult.Failed
    override suspend fun delete(id: Long): Boolean = false
    override suspend fun setStarred(id: Long, starred: Boolean): Boolean = false
    override suspend fun mergeSuggestions(): List<MergeSuggestion> = emptyList()
    override suspend fun merge(ids: List<Long>): Boolean = false
}
