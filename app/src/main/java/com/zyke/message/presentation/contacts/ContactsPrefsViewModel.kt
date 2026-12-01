package com.zyke.message.presentation.contacts

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.CreationExtras
import com.zyke.message.domain.contacts.ContactAccount
import com.zyke.message.domain.contacts.ContactAccounts
import com.zyke.message.domain.contacts.ContactSaveResult
import com.zyke.message.domain.contacts.ContactsPreferences
import com.zyke.message.domain.contacts.VCards
import com.zyke.message.domain.suite.PermissionState
import com.zyke.message.domain.suite.SuitePermission
import com.zyke.message.presentation.contacts.ContactsPrefsContract.Effect
import com.zyke.message.presentation.contacts.ContactsPrefsContract.Intent
import com.zyke.message.presentation.contacts.ContactsPrefsContract.State
import com.zyke.message.presentation.mvi.MviViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch

/** Choices of Zyke Contacts, kept on the phone, and importing and exporting `.vcf` files through the system file picker (no storage permission). */
class ContactsPrefsViewModel(private val deps: ContactsDeps) :
    MviViewModel<State, Intent, Effect>(State(preferences = deps.settings.preferences.value)) {
    override fun handleIntent(intent: Intent) {
        when (intent) {
            Intent.Started -> start()
            is Intent.SortChosen -> deps.settings.update { it.copy(sortBy = intent.order) }
            is Intent.DisplayChosen -> deps.settings.update { it.copy(displayAs = intent.order) }
            is Intent.AccountChosen -> deps.settings.update { it.copy(defaultAccount = intent.account) }
            Intent.ImportTapped -> guardedWrite(intent) { emitEffect(Effect.PickImport) }
            is Intent.ImportPicked -> import(intent.location)
            Intent.ExportTapped -> emitEffect(Effect.PickExport(ContactsPrefsContract.EXPORT_FILE))
            is Intent.ExportPicked -> export(intent.location)
            Intent.AddAccountTapped -> openAccounts()
        }
    }

    private fun start() {
        deps.settings.preferences.onEach { prefs -> reduce { copy(preferences = prefs, defaultAccount = defaultOf(prefs,
            accounts)) } }.launchIn(viewModelScope)
        viewModelScope.launch {
            val accounts = ContactAccounts.writable(ContactAccounts.ordered(deps.repository.accounts()))
            reduce { copy(accounts = accounts, defaultAccount = defaultOf(preferences, accounts)) }
        }
    }

    private fun defaultOf(prefs: ContactsPreferences, accounts: List<ContactAccount>) =
        ContactAccounts.defaultFor(prefs, accounts)

    private fun guardedWrite(again: Intent, then: () -> Unit) {
        val allowed = deps.demo || deps.permissions.state(SuitePermission.WRITE_CONTACTS) == PermissionState.GRANTED
        if (allowed) then() else emitEffect(Effect.NeedWrite(again))
    }

    private fun import(location: String) {
        reduce { copy(busy = true) }
        viewModelScope.launch {
            val text = deps.files.readText(location)
            val drafts = text?.let { VCards.parse(it) }.orEmpty()
            var saved = 0
            for (draft in drafts) if (deps.repository.create(draft) is ContactSaveResult.Saved) saved++
            reduce { copy(busy = false) }
            val message = if (text == null) "Could not read that file" else ContactsPrefsContract.imported(saved, drafts.size - saved)
            emitEffect(Effect.ShowMessage(message))
        }
    }

    private fun export(location: String) {
        reduce { copy(busy = true) }
        viewModelScope.launch {
            val people = deps.repository.observeContacts().first().mapNotNull { deps.repository.get(it.id) }
            val written = deps.files.writeText(location, VCards.write(people))
            reduce { copy(busy = false) }
            emitEffect(Effect.ShowMessage(if (written) ContactsPrefsContract.exported(people.size) else "Could not write that file"))
        }
    }

    private fun openAccounts() {
        if (!deps.navigator.openAccountSettings()) emitEffect(Effect.ShowMessage(ContactsHomeContract.ACCOUNTS_FAILED))
    }

    class Factory(private val deps: ContactsDeps) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T = ContactsPrefsViewModel(deps) as T
    }
}
