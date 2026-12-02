package com.zyke.message.presentation.contacts

import com.zyke.message.domain.contacts.AccountKind
import com.zyke.message.domain.contacts.ContactDraft
import com.zyke.message.domain.contacts.ContactGroup
import com.zyke.message.domain.contacts.ContactPresentation
import com.zyke.message.domain.contacts.ContactSummary
import com.zyke.message.domain.suite.PermissionState

/** The home of Zyke Contacts: the list, the favourites, the groups, search and the account filter. */
object ContactsHomeContract {
    enum class Tab { CONTACTS, FAVOURITES, GROUPS }

    data class State(
        val permission: PermissionState = PermissionState.DENIED,
        val loaded: Boolean = false,
        val tab: Tab = Tab.CONTACTS,
        val contacts: List<ContactSummary> = emptyList(),
        val favourites: List<ContactSummary> = emptyList(),
        val groups: List<ContactGroup> = emptyList(),
        val openGroup: ContactGroup? = null,
        val groupMembers: List<ContactSummary> = emptyList(),
        /** Null shows every account. */
        val filter: AccountKind? = null,
        val query: String = "",
        val results: List<ContactSummary> = emptyList(),
        val demo: Boolean = false
    ) {
        val searching: Boolean get() = query.isNotBlank()

        /** The kinds of account the contacts live in, for the filter chips (none when there is only one kind). */
        val kinds: List<AccountKind> get() = contacts.map { it.accountKind }.distinct().sorted().takeIf { it.size > 1 }.orEmpty()

        val visible: List<ContactSummary> get() = byFilter(contacts)

        val sections: List<Pair<Char, List<ContactSummary>>> get() = ContactPresentation.sections(visible)

        fun byFilter(list: List<ContactSummary>): List<ContactSummary> =
            filter?.let { kind -> list.filter { it.accountKind == kind } } ?: list

        val granted: Boolean get() = permission == PermissionState.GRANTED
    }

    sealed interface Intent {
        data object Started : Intent
        data object ContinueTapped : Intent
        data class PermissionAnswered(val granted: Boolean, val showRationale: Boolean) : Intent
        data class TabSelected(val tab: Tab) : Intent
        data class QueryChanged(val text: String) : Intent
        data class FilterSelected(val kind: AccountKind?) : Intent
        data class GroupOpened(val group: ContactGroup) : Intent
        data object GroupClosed : Intent
        data class RestoreTapped(val draft: ContactDraft) : Intent
        data class ContactTapped(val contact: ContactSummary) : Intent
        data object AddTapped : Intent
        data class CallSwiped(val contact: ContactSummary) : Intent
        data class MessageSwiped(val contact: ContactSummary) : Intent
        data object AddAccountTapped : Intent
        data object DuplicatesTapped : Intent
        data object SettingsTapped : Intent
        data object OpenSettingsTapped : Intent
    }

    sealed interface Effect {
        data object RequestRead : Effect
        data object OpenAppSettings : Effect
        data class OpenContact(val id: Long) : Effect
        data object NewContact : Effect
        data object ShowDuplicates : Effect
        data object ShowSettings : Effect
        data class ShowMessage(val text: String) : Effect
    }

    const val ACCOUNTS_FAILED = "Could not open your phone's account settings"

    fun label(kind: AccountKind): String = when (kind) {
        AccountKind.GOOGLE -> "Google"
        AccountKind.SIM -> "SIM"
        AccountKind.DEVICE -> "On this phone"
        AccountKind.OTHER -> "Other"
    }
}
