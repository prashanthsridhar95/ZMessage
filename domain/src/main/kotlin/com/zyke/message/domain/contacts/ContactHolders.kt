package com.zyke.message.domain.contacts

import kotlinx.coroutines.flow.Flow

/**
 * The installed [ContactsReader] and [ContactPhotoSource]: how Zyke Phone, Zyke Message and any other screen show the name and the picture
 * behind a number without owning the provider. The `Application` installs the adapters from `data/contacts`; until then (a test, a
 * preview, a process that has not installed anything) they answer as [NoContactsRepository] and [NoContactPhotos] do. Without the
 * READ_CONTACTS permission the adapter answers with empty results, so a caller never needs to check it. Nothing here is logged.
 */
object AppContacts : ContactsReader {
    @Volatile private var installed: ContactsReader = NoContactsRepository

    fun install(reader: ContactsReader) { installed = reader }

    override fun observeContacts(): Flow<List<ContactSummary>> = installed.observeContacts()
    override fun observeFavourites(): Flow<List<ContactSummary>> = installed.observeFavourites()
    override suspend fun search(query: String, limit: Int): List<ContactSummary> = installed.search(query, limit)
    override suspend fun get(id: Long): Contact? = installed.get(id)
    override suspend fun getByLookupKey(lookupKey: String): Contact? = installed.getByLookupKey(lookupKey)
    override suspend fun findByNumber(number: String): ContactSummary? = installed.findByNumber(number)
    override suspend fun groups(): List<ContactGroup> = installed.groups()
    override suspend fun accounts(): List<ContactAccount> = installed.accounts()
    override suspend fun membersOf(groupId: Long): List<ContactSummary> = installed.membersOf(groupId)
    override suspend fun findByNumbers(numbers: List<String>): Map<String, ContactSummary> = installed.findByNumbers(numbers)
}

/** The installed [ContactPhotoSource]; see [AppContacts]. */
object AppContactPhotos : ContactPhotoSource {
    @Volatile private var installed: ContactPhotoSource = NoContactPhotos

    fun install(source: ContactPhotoSource) { installed = source }

    override suspend fun photo(contactId: Long, thumbnail: Boolean): ByteArray? = installed.photo(contactId, thumbnail)
}
