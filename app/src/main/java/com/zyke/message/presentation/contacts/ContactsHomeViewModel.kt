package com.zyke.message.presentation.contacts

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.CreationExtras
import com.zyke.message.domain.contacts.ContactDraft
import com.zyke.message.domain.contacts.ContactSaveResult
import com.zyke.message.domain.contacts.ContactSummary
import com.zyke.message.domain.suite.PermissionState
import com.zyke.message.domain.suite.SuiteLink
import com.zyke.message.domain.suite.SuiteLinks
import com.zyke.message.domain.suite.SuiteOpenResult
import com.zyke.message.domain.suite.SuitePermission
import com.zyke.message.domain.suite.SuitePermissions
import com.zyke.message.presentation.contacts.ContactsHomeContract.Effect
import com.zyke.message.presentation.contacts.ContactsHomeContract.Intent
import com.zyke.message.presentation.contacts.ContactsHomeContract.State
import com.zyke.message.presentation.mvi.MviViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach

/**
 * The home of Zyke Contacts. It reads the contacts through the port once READ_CONTACTS is granted (the explanation comes first, in the
 * gate), keeps the list live while the provider changes, searches the provider as the person types, and hands taps to the screens
 * above it as effects. It holds no Android type: the system dialog is an effect the route answers.
 */
class ContactsHomeViewModel(private val deps: ContactsDeps) : MviViewModel<State, Intent, Effect>(
    State(permission = readPermission(deps), demo = deps.demo)
) {
    private var observing: Job? = null
    private var searching: Job? = null

    override fun handleIntent(intent: Intent) {
        when (intent) {
            Intent.Started -> start()
            Intent.ContinueTapped -> emitEffect(continueEffect())
            Intent.OpenSettingsTapped -> emitEffect(Effect.OpenAppSettings)
            is Intent.PermissionAnswered -> answered(intent)
            is Intent.TabSelected -> reduce { copy(tab = intent.tab, openGroup = null) }
            is Intent.QueryChanged -> search(intent.text)
            is Intent.FilterSelected -> reduce { copy(filter = intent.kind) }
            is Intent.GroupOpened -> openGroup(intent)
            Intent.GroupClosed -> reduce { copy(openGroup = null, groupMembers = emptyList()) }
            is Intent.RestoreTapped -> restore(intent.draft)
            is Intent.ContactTapped -> emitEffect(Effect.OpenContact(intent.contact.id))
            is Intent.CallSwiped -> openNumber(intent.contact) { SuiteLinks.dial(it) }
            is Intent.MessageSwiped -> openNumber(intent.contact) { SuiteLinks.message(it) }
            Intent.AddTapped -> emitEffect(Effect.NewContact)
            Intent.AddAccountTapped -> openAccounts()
            Intent.DuplicatesTapped -> emitEffect(Effect.ShowDuplicates)
            Intent.SettingsTapped -> emitEffect(Effect.ShowSettings)
        }
    }

    private fun continueEffect(): Effect =
        if (currentState().permission == PermissionState.PERMANENTLY_DENIED) Effect.OpenAppSettings else Effect.RequestRead

    private fun start() {
        val permission = readPermission(deps)
        reduce { copy(permission = permission) }
        if (permission != PermissionState.GRANTED) return
        if (observing?.isActive == true) {
            refreshGroups()
            return
        }
        observing = guardedFlow { deps.repository.observeContacts() }.onEach { list -> reduce { copy(contacts = list,
            loaded = true) } }.launchIn(viewModelScope)
        guardedFlow { deps.repository.observeFavourites() }.onEach { list -> reduce { copy(favourites = list) } }.launchIn(viewModelScope)
        refreshGroups()
    }

    private fun refreshGroups() {
        launchSafely {
            val groups = attempt(emptyList()) { deps.repository.groups() }
            reduce { copy(groups = groups) }
        }
    }

    private fun restore(draft: ContactDraft) {
        launchSafely {
            val back = deps.repository.create(draft)
            emitEffect(Effect.ShowMessage(if (back is ContactSaveResult.Saved) "Contact restored" else "Could not restore the contact"))
        }
    }

    private fun answered(answer: Intent.PermissionAnswered) {
        deps.settings.markPermissionAsked()
        val state = SuitePermissions.resolve(answer.granted, asked = true, showRationale = answer.showRationale)
        reduce { copy(permission = state) }
        if (answer.granted) start()
    }

    private fun search(text: String) {
        reduce { copy(query = text) }
        searching?.cancel()
        if (text.isBlank()) {
            reduce { copy(results = emptyList()) }
            return
        }
        searching = launchSafely {
            delay(SEARCH_DEBOUNCE_MS)
            val found = attempt(emptyList()) { deps.repository.search(text) }
            reduce { copy(results = found) }
        }
    }

    private fun openGroup(intent: Intent.GroupOpened) {
        reduce { copy(openGroup = intent.group, groupMembers = emptyList()) }
        launchSafely {
            val members = attempt(emptyList()) { deps.repository.membersOf(intent.group.id) }
            reduce { copy(groupMembers = members) }
        }
    }

    private fun openNumber(contact: ContactSummary, link: (String) -> SuiteLink?) {
        val target = contact.primaryNumber?.let(link)
        if (target == null || deps.navigator.open(target) == SuiteOpenResult.UNAVAILABLE) emitEffect(Effect.ShowMessage(OPEN_FAILED))
    }

    private fun openAccounts() {
        if (!deps.navigator.openAccountSettings()) emitEffect(Effect.ShowMessage(ContactsHomeContract.ACCOUNTS_FAILED))
    }

    class Factory(private val deps: ContactsDeps) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T = ContactsHomeViewModel(deps) as T
    }

    private companion object {
        const val SEARCH_DEBOUNCE_MS = 150L
        const val OPEN_FAILED = "Could not open that"

        /** Demo mode needs no permission: it shows made-up people and reads nothing. */
        fun readPermission(deps: ContactsDeps): PermissionState =
            if (deps.demo) PermissionState.GRANTED else deps.permissions.state(SuitePermission.READ_CONTACTS)
    }
}
