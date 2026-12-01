package com.zyke.message.domain.contacts

import com.zyke.message.domain.suite.SuiteLinks
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

/**
 * Contacts held in memory: what Demo mode and the tests use, so no provider is touched. It follows the same rules the real adapter does
 * (starred, search, merge, accounts), which keeps the view-model tests honest. Not thread-safe beyond the atomic list swap.
 */
class InMemoryContactsRepository(
    initial: List<Contact> = emptyList(),
    private val groups: List<ContactGroup> = emptyList(),
    private val accounts: List<ContactAccount> = listOf(ContactAccount.DEVICE)
) : ContactsRepository {
    private val all = MutableStateFlow(initial)
    private var nextId = (initial.maxOfOrNull { it.id } ?: 0L) + 1

    override fun observeContacts(): Flow<List<ContactSummary>> =
        all.map { list -> list.map { it.summary() }.sortedBy { it.displayName.lowercase() } }

    override fun observeFavourites(): Flow<List<ContactSummary>> = observeContacts().map { list -> list.filter { it.starred } }

    override suspend fun search(query: String, limit: Int): List<ContactSummary> {
        val q = query.trim().lowercase()
        val digits = query.filter { it.isDigit() }
        if (q.isEmpty()) return emptyList()
        return all.value.filter { c ->
            c.displayName.lowercase().contains(q) || c.organization.orEmpty().lowercase().contains(q) ||
                c.emails.any { it.address.lowercase().contains(q) } ||
                (digits.length >= MIN_DIGITS && c.phones.any { it.number.filter(Char::isDigit).contains(digits) })
        }.map { it.summary() }.take(limit)
    }

    override suspend fun get(id: Long): Contact? = all.value.firstOrNull { it.id == id }

    override suspend fun getByLookupKey(lookupKey: String): Contact? = all.value.firstOrNull { it.lookupKey == lookupKey }

    override suspend fun findByNumber(number: String): ContactSummary? =
        all.value.firstOrNull { c -> c.phones.any { SuiteLinks.sameNumber(it.number, number) } }?.summary()

    override suspend fun groups(): List<ContactGroup> = groups

    override suspend fun accounts(): List<ContactAccount> = accounts

    override suspend fun membersOf(groupId: Long): List<ContactSummary> =
        all.value.filter { groupId in it.groupIds }.map { it.summary() }

    override suspend fun create(draft: ContactDraft): ContactSaveResult {
        ContactDrafts.problem(draft)?.let { return ContactSaveResult.Invalid(it) }
        val id = nextId++
        val contact = fromDraft(draft, id, "key$id", draft.account?.let { listOf(it) } ?: accounts.take(1))
        all.value = all.value + contact
        return ContactSaveResult.Saved(id, contact.lookupKey)
    }

    override suspend fun update(draft: ContactDraft): ContactSaveResult {
        val id = draft.id ?: return ContactSaveResult.Invalid(ContactDraftProblem.EMPTY)
        ContactDrafts.problem(draft)?.let { return ContactSaveResult.Invalid(it) }
        val old = all.value.firstOrNull { it.id == id } ?: return ContactSaveResult.Failed
        val updated = fromDraft(draft, id, old.lookupKey, old.accounts).copy(starred = old.starred, groupIds = old.groupIds)
        all.value = all.value.map { if (it.id == id) updated else it }
        return ContactSaveResult.Saved(id, old.lookupKey)
    }

    override suspend fun delete(id: Long): Boolean {
        val had = all.value.any { it.id == id }
        all.value = all.value.filterNot { it.id == id }
        return had
    }

    override suspend fun setStarred(id: Long, starred: Boolean): Boolean {
        if (all.value.none { it.id == id }) return false
        all.value = all.value.map { if (it.id == id) it.copy(starred = starred) else it }
        return true
    }

    override suspend fun mergeSuggestions(): List<MergeSuggestion> = MergeSuggestions.find(all.value)

    override suspend fun merge(ids: List<Long>): Boolean {
        val parts = all.value.filter { it.id in ids }
        if (parts.size < 2) return false
        val keep = parts.first()
        val joined = keep.copy(
            phones = (keep.phones + parts.drop(1).flatMap { it.phones }).distinctBy { SuiteLinks.numberKey(it.number) ?: it.number },
            emails = (keep.emails + parts.drop(1).flatMap { it.emails }).distinctBy { it.address.lowercase() },
            accounts = parts.flatMap { it.accounts }.distinct()
        )
        all.value = all.value.filterNot { it.id in ids } + joined
        return true
    }

    override suspend fun setGroupMember(id: Long, groupId: Long, member: Boolean): Boolean {
        if (all.value.none { it.id == id }) return false
        all.value = all.value.map { c ->
            val groups = if (member) (c.groupIds + groupId).distinct() else c.groupIds - groupId
            if (c.id != id) c else c.copy(groupIds = groups)
        }
        return true
    }

    private fun fromDraft(draft: ContactDraft, id: Long, key: String, where: List<ContactAccount>) = Contact(
        id = id, lookupKey = key, displayName = ContactDrafts.displayName(draft),
        givenName = draft.givenName, familyName = draft.familyName,
        phones = draft.phones, emails = draft.emails, organization = draft.organization, note = draft.note, birthday = draft.birthday,
        accounts = where, addresses = draft.addresses, events = draft.events, websites = draft.websites
    )

    private companion object {
        const val MIN_DIGITS = 3
    }
}
