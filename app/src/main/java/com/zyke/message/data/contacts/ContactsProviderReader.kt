package com.zyke.message.data.contacts

import android.content.ContentResolver
import android.content.Context
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.ContactsContract.CommonDataKinds.GroupMembership
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.Contacts
import android.provider.ContactsContract.Data
import android.provider.ContactsContract.Groups
import android.provider.ContactsContract.PhoneLookup
import android.provider.ContactsContract.RawContacts
import android.provider.ContactsContract.Settings
import com.zyke.message.domain.contacts.AccountKind
import com.zyke.message.domain.contacts.Contact
import com.zyke.message.domain.contacts.ContactAccount
import com.zyke.message.domain.contacts.ContactGroup
import com.zyke.message.domain.contacts.ContactSummary
import com.zyke.message.domain.contacts.ContactsPreferences
import com.zyke.message.domain.contacts.ContactsReader
import com.zyke.message.domain.contacts.ContactsSettings
import com.zyke.message.domain.contacts.NameOrder
import com.zyke.message.domain.contacts.NoContactsSettings
import com.zyke.message.domain.demo.AppDemo
import com.zyke.message.domain.suite.SuiteLinks
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/**
 * Reads the phone's contacts from `ContactsContract` (the aggregated Contacts table, the Data rows, RawContacts for the accounts, Groups),
 * including everything Google's sync adapter has put there. Needs READ_CONTACTS; without it every answer is empty. It never writes and
 * never talks to a network. The list re-reads when the provider says it changed (a sync, an edit in any app). Demo mode reads nothing.
 */
class ContactsProviderReader(
    context: Context,
    private val settings: ContactsSettings = NoContactsSettings,
    private val io: CoroutineDispatcher = Dispatchers.IO
) : ContactsReader {
    private val resolver: ContentResolver = (context.applicationContext ?: context).contentResolver

    override fun observeContacts(): Flow<List<ContactSummary>> = observe(starredOnly = false)

    override fun observeFavourites(): Flow<List<ContactSummary>> = observe(starredOnly = true)

    override suspend fun search(query: String, limit: Int): List<ContactSummary> = withContext(io) {
        val text = query.trim()
        if (AppDemo.active || text.isEmpty()) return@withContext emptyList()
        val prefs = settings.preferences.value
        val byText = summaries(Uri.withAppendedPath(Contacts.CONTENT_FILTER_URI, Uri.encode(text)), null, prefs)
        val byNumber = if (text.count { it.isDigit() } >= MIN_NUMBER_SEARCH) numberMatches(text, prefs) else emptyList()
        (byText + byNumber).distinctBy { it.id }.take(limit)
    }

    override suspend fun get(id: Long): Contact? = withContext(io) {
        if (AppDemo.active || id <= 0) null else ContactDetailsReader(resolver).read("${Contacts._ID}=?", arrayOf(id.toString()))
    }

    override suspend fun getByLookupKey(lookupKey: String): Contact? = withContext(io) {
        if (AppDemo.active || lookupKey.isBlank()) null else ContactDetailsReader(resolver).read("${Contacts.LOOKUP_KEY}=?",
            arrayOf(lookupKey))
    }

    override suspend fun findByNumber(number: String): ContactSummary? = withContext(io) {
        if (AppDemo.active || SuiteLinks.numberKey(number) == null) return@withContext null
        val prefs = settings.preferences.value
        lookupByPhone(number, prefs) ?: numberMatches(number, prefs).firstOrNull { c ->
            c.primaryNumber?.let { SuiteLinks.sameNumber(it, number) } == true
        } ?: ownersOf(listOf(number))[number]
    }

    /**
     * Every number at once, in a few queries whatever the count (a call log of 200 numbers used to cost 200 lookups, each reading the whole
     * table twice, and every row offered "Add contact" until they were done): one pass over all saved phone numbers keyed by
     * `SuiteLinks.numberKey`, so any of a contact's numbers matches, not only its default one; then one read of those contacts.
     */
    override suspend fun findByNumbers(numbers: List<String>): Map<String, ContactSummary> = withContext(io) {
        if (AppDemo.active) return@withContext emptyMap()
        val found = ownersOf(numbers)
        // What the key match missed (a number saved in an unusual form, in any of the person's accounts) gets Android's own caller match,
        // the one the phone's dialer uses, one number at a time and only for the few left.
        val prefs = settings.preferences.value
        val rest = numbers.distinct().filter { it !in found && SuiteLinks.numberKey(it) != null }.take(MAX_LOOKUPS)
        found + rest.mapNotNull { number -> lookupByPhone(number, prefs)?.let { number to it } }
    }

    /**
     * The owners of [numbers] by `SuiteLinks.numberKey`, across every account: one pass over all saved numbers, then one read of the
     * contacts.
     */
    private fun ownersOf(numbers: List<String>): Map<String, ContactSummary> {
        val wanted = numbers.distinct().mapNotNull { number -> SuiteLinks.numberKey(number)?.let { number to it } }
        if (wanted.isEmpty()) return emptyMap()
        val keys = wanted.map { it.second }.toSet()
        val owner = HashMap<String, Long>()
        resolver.rows(Phone.CONTENT_URI, arrayOf(Phone.CONTACT_ID, Phone.NUMBER, Phone.NORMALIZED_NUMBER)) { c ->
            val id = c.long(0)
            listOfNotNull(c.string(1), c.string(2)).mapNotNull { SuiteLinks.numberKey(it) }.filter { it in keys }
                .forEach { owner.putIfAbsent(it, id) }
            Unit
        }
        if (owner.isEmpty()) return emptyMap()
        val prefs = settings.preferences.value
        val byId = owner.values.toSet().chunked(IN_CHUNK).flatMap { ids ->
            summaries(Contacts.CONTENT_URI, "${Contacts._ID} IN (${ids.joinToString(",")})", prefs, visibleOnly = false)
        }.associateBy { it.id }
        return wanted.mapNotNull { (number, key) -> owner[key]?.let(byId::get)?.let { number to it } }.toMap()
    }

    override suspend fun groups(): List<ContactGroup> = withContext(io) {
        if (AppDemo.active) return@withContext emptyList()
        resolver.rows(
            Groups.CONTENT_SUMMARY_URI,
            arrayOf(Groups._ID, Groups.TITLE, Groups.ACCOUNT_NAME, Groups.ACCOUNT_TYPE, Groups.SUMMARY_COUNT),
            "${Groups.DELETED}=0 AND ${Groups.GROUP_VISIBLE}=1 AND ${Groups.SYSTEM_ID} IS NULL", null,
            "${Groups.TITLE} COLLATE LOCALIZED ASC"
        ) { c ->
            val title = c.string(1)?.takeIf { it.isNotBlank() } ?: return@rows null
            ContactGroup(c.long(0), title, accountOf(c.string(2), c.string(3)), c.int(4))
        }
    }

    override suspend fun accounts(): List<ContactAccount> = withContext(io) {
        if (AppDemo.active) return@withContext emptyList()
        val found = LinkedHashSet<ContactAccount>()
        found += resolver.rows(Settings.CONTENT_URI, arrayOf(Settings.ACCOUNT_NAME,
            Settings.ACCOUNT_TYPE)) { c -> accountOrNull(c.string(0), c.string(1)) }
        found += resolver.rows(
            RawContacts.CONTENT_URI, arrayOf(RawContacts.ACCOUNT_NAME, RawContacts.ACCOUNT_TYPE), "${RawContacts.DELETED}=0", null, null
        ) { c -> accountOf(c.string(0), c.string(1)) }
        found += ContactAccount.DEVICE
        found.toList()
    }

    override suspend fun membersOf(groupId: Long): List<ContactSummary> = withContext(io) {
        if (AppDemo.active) return@withContext emptyList()
        val ids = resolver.rows(
            Data.CONTENT_URI, arrayOf(Data.CONTACT_ID), "${Data.MIMETYPE}=? AND ${GroupMembership.GROUP_ROW_ID}=?",
            arrayOf(GroupMembership.CONTENT_ITEM_TYPE, groupId.toString())
        ) { c -> c.long(0) }.toSet()
        if (ids.isEmpty()) emptyList() else summaries(Contacts.CONTENT_URI, null, settings.preferences.value).filter { it.id in ids }
    }

    private fun accountOrNull(name: String?, type: String?): ContactAccount? =
        if (name == null && type == null) null else accountOf(name, type)

    private fun observe(starredOnly: Boolean): Flow<List<ContactSummary>> =
        combine(changes(), settings.preferences) { _, prefs -> prefs }
            .conflate()
            .map { prefs ->
                delay(SETTLE_MS)
                if (AppDemo.active) emptyList() else summaries(Contacts.CONTENT_URI, if (starredOnly) "${Contacts.STARRED}=1" else null,
                    prefs)
            }
            .flowOn(io)

    /** Emits once now and again whenever the contacts provider reports a change. */
    private fun changes(): Flow<Unit> = callbackFlow {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) { trySend(Unit) }
        }
        val watching = try {
            resolver.registerContentObserver(Contacts.CONTENT_URI, true, observer)
            true
        } catch (_: SecurityException) {
            false
        }
        trySend(Unit)
        awaitClose { if (watching) resolver.unregisterContentObserver(observer) }
    }

    private fun lookupByPhone(number: String, prefs: ContactsPreferences): ContactSummary? {
        val uri = Uri.withAppendedPath(PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number))
        val id = resolver.rows(uri, arrayOf(PhoneLookup._ID)) { c -> c.long(0) }.firstOrNull() ?: return null
        return summaries(Contacts.CONTENT_URI, "${Contacts._ID}=$id", prefs, visibleOnly = false).firstOrNull()
    }

    private fun numberMatches(text: String, prefs: ContactsPreferences): List<ContactSummary> {
        val key = SuiteLinks.numberKey(text) ?: text.filter { it.isDigit() }
        val ids = resolver.rows(
            Phone.CONTENT_FILTER_URI.buildUpon().appendPath(key).build(),
            arrayOf(Phone.CONTACT_ID)
        ) { c -> c.long(0) }.toSet()
        if (ids.isEmpty()) return emptyList()
        return summaries(Contacts.CONTENT_URI, "${Contacts._ID} IN (${ids.joinToString(",")})", prefs, visibleOnly = false)
    }

    /**
     * [visibleOnly] keeps to the contacts the person's lists show (Google's "visible group"). A number's lookup does not: a saved contact is
     * that number's owner whether or not it sits in a visible group, so History never offers to save someone already saved.
     */
    private fun summaries(uri: Uri, selection: String?, prefs: ContactsPreferences, visibleOnly: Boolean = true): List<ContactSummary> {
        val family = prefs.displayAs == NameOrder.FAMILY_FIRST
        val nameColumn = if (family) Contacts.DISPLAY_NAME_ALTERNATIVE else Contacts.DISPLAY_NAME_PRIMARY
        val sortColumn = if (prefs.sortBy == NameOrder.FAMILY_FIRST) Contacts.SORT_KEY_ALTERNATIVE else Contacts.SORT_KEY_PRIMARY
        val numbers = primaryNumbers()
        val kinds = accountKinds()
        val visible = "${Contacts.IN_VISIBLE_GROUP}=1".takeIf { visibleOnly }
        return resolver.rows(
            uri, arrayOf(Contacts._ID, Contacts.LOOKUP_KEY, nameColumn, Contacts.STARRED, Contacts.PHOTO_ID),
            listOfNotNull(visible, selection).joinToString(" AND ").ifEmpty { null }, null, "$sortColumn ASC"
        ) { c ->
            val id = c.long(0)
            ContactSummary(
                id = id, lookupKey = c.string(1).orEmpty(), displayName = c.string(2).orEmpty(), starred = c.int(3) == 1,
                hasPhoto = c.long(4) > 0, primaryNumber = numbers[id], accountKind = kinds[id] ?: AccountKind.DEVICE
            )
        }
    }

    /** The number to show on a row for each contact: the default one, else the first. */
    private fun primaryNumbers(): Map<Long, String> {
        val best = HashMap<Long, Pair<Int, String>>()
        resolver.rows(
            Phone.CONTENT_URI, arrayOf(Phone.CONTACT_ID, Phone.NUMBER, Phone.IS_SUPER_PRIMARY, Phone.IS_PRIMARY)
        ) { c ->
            val number = c.string(1)?.takeIf { it.isNotBlank() } ?: return@rows null
            val rank = if (c.int(2) == 1) 2 else c.int(3)
            val id = c.long(0)
            if (best[id]?.first?.let { it >= rank } != true) best[id] = rank to number
            Unit
        }
        return best.mapValues { it.value.second }
    }

    /** The kind of place each contact lives in: Google beats SIM beats the phone beats anything else. */
    private fun accountKinds(): Map<Long, AccountKind> {
        val kinds = HashMap<Long, AccountKind>()
        resolver.rows(
            RawContacts.CONTENT_URI, arrayOf(RawContacts.CONTACT_ID, RawContacts.ACCOUNT_NAME,
                RawContacts.ACCOUNT_TYPE), "${RawContacts.DELETED}=0"
        ) { c ->
            val kind = accountOf(c.string(1), c.string(2)).kind
            val id = c.long(0)
            val old = kinds[id]
            if (old == null || kind.ordinal < old.ordinal) kinds[id] = kind
            Unit
        }
        return kinds
    }

    private companion object {
        const val MIN_NUMBER_SEARCH = 3
        const val IN_CHUNK = 500
        const val MAX_LOOKUPS = 60
        const val SETTLE_MS = 150L
    }
}
