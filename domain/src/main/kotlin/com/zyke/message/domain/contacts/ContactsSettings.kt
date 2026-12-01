package com.zyke.message.domain.contacts

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Which name comes first: "Asha Rao" is [GIVEN_FIRST], "Rao, Asha" is [FAMILY_FIRST]. */
enum class NameOrder { GIVEN_FIRST, FAMILY_FIRST }

/** The person's choices for Zyke Contacts, kept on the phone: how the list is sorted, how names read, where new contacts go. */
data class ContactsPreferences(
    val sortBy: NameOrder = NameOrder.GIVEN_FIRST,
    val displayAs: NameOrder = NameOrder.GIVEN_FIRST,
    /** The account new contacts are saved in; null means the first Google account, else the phone. */
    val defaultAccount: ContactAccount? = null
)

/** Reads and changes [ContactsPreferences]. Implemented in `data/contacts`; [NoContactsSettings] and [InMemoryContactsSettings] are for tests. */
interface ContactsSettings {
    val preferences: StateFlow<ContactsPreferences>

    fun update(change: (ContactsPreferences) -> ContactsPreferences)

    /** Whether the system's contacts permission dialog was shown before (it tells "never asked" from "refused for good"). */
    val permissionAsked: Boolean

    fun markPermissionAsked()
}

object NoContactsSettings : ContactsSettings {
    override val preferences: StateFlow<ContactsPreferences> = MutableStateFlow(ContactsPreferences())
    override fun update(change: (ContactsPreferences) -> ContactsPreferences) = Unit
    override val permissionAsked: Boolean = false
    override fun markPermissionAsked() = Unit
}

class InMemoryContactsSettings(initial: ContactsPreferences = ContactsPreferences()) : ContactsSettings {
    private val state = MutableStateFlow(initial)
    override var permissionAsked: Boolean = false
        private set
    override fun markPermissionAsked() { permissionAsked = true }
    override val preferences: StateFlow<ContactsPreferences> get() = state
    override fun update(change: (ContactsPreferences) -> ContactsPreferences) { state.value = change(state.value) }
}

/** Which account a new contact goes to, and which accounts the editor may offer. */
object ContactAccounts {
    /** Accounts a new contact can be saved in: a SIM card is read-only for our purposes (its entries hold one name and one number). */
    fun writable(accounts: List<ContactAccount>): List<ContactAccount> = accounts.filter { it.kind != AccountKind.SIM }

    /** The person's choice if it still exists, else the first Google account, else the phone itself, else the first writable one. */
    fun defaultFor(preferences: ContactsPreferences, accounts: List<ContactAccount>): ContactAccount {
        val choices = writable(accounts)
        val chosen = preferences.defaultAccount
        return choices.firstOrNull { it == chosen }
            ?: choices.firstOrNull { it.kind == AccountKind.GOOGLE }
            ?: choices.firstOrNull { it.kind == AccountKind.DEVICE }
            ?: choices.firstOrNull()
            ?: ContactAccount.DEVICE
    }

    /** The accounts as chips would list them: Google first, then the phone, then the others by name. */
    fun ordered(accounts: List<ContactAccount>): List<ContactAccount> =
        accounts.distinct().sortedWith(compareBy({ it.kind == AccountKind.SIM }, { it.kind.ordinal }, { it.name.lowercase() }))
}
