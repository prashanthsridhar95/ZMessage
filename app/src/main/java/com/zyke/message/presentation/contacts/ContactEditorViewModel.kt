package com.zyke.message.presentation.contacts

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.CreationExtras
import com.zyke.message.domain.contacts.Contact
import com.zyke.message.domain.contacts.ContactAccounts
import com.zyke.message.domain.contacts.ContactDrafts
import com.zyke.message.domain.contacts.ContactSaveResult
import com.zyke.message.domain.suite.PermissionState
import com.zyke.message.domain.suite.SuitePermission
import com.zyke.message.presentation.contacts.ContactEditorContract.Effect
import com.zyke.message.presentation.contacts.ContactEditorContract.EmailField
import com.zyke.message.presentation.contacts.ContactEditorContract.Intent
import com.zyke.message.presentation.contacts.ContactEditorContract.PhoneField
import com.zyke.message.presentation.contacts.ContactEditorContract.State
import com.zyke.message.presentation.mvi.MviViewModel
import kotlinx.coroutines.launch

/**
 * The editor of a new or an existing contact. The form is checked with the same [ContactDrafts] rules the repository uses; WRITE_CONTACTS is
 * asked for at Save (never earlier), and Save runs again once it is granted. A chosen photo is written after the contact is saved.
 */
class ContactEditorViewModel(private val deps: ContactsDeps) : MviViewModel<State, Intent, Effect>(State()) {
    private var photo: ByteArray? = null
    private var started = false

    override fun handleIntent(intent: Intent) {
        when (intent) {
            is Intent.Started -> start(intent)
            is Intent.GivenChanged -> edit { copy(given = intent.text) }
            is Intent.FamilyChanged -> edit { copy(family = intent.text) }
            is Intent.OrganizationChanged -> edit { copy(organization = intent.text) }
            is Intent.NoteChanged -> edit { copy(note = intent.text) }
            is Intent.BirthdayPicked -> edit { copy(birthday = intent.date) }
            is Intent.AccountPicked -> edit { copy(account = intent.account) }
            Intent.PhotoTapped -> emitEffect(Effect.PickPhoto)
            is Intent.PhotoPicked -> { photo = intent.image; edit { copy(photoChosen = true) } }
            Intent.SaveTapped -> save()
            Intent.CloseTapped -> if (currentState().dirty) reduce { copy(askDiscard = true) } else emitEffect(Effect.Close)
            Intent.DiscardConfirmed -> emitEffect(Effect.Close)
            Intent.DiscardDismissed -> reduce { copy(askDiscard = false) }
            else -> rows(intent)
        }
    }

    private fun rows(intent: Intent) {
        when (intent) {
            is Intent.PhoneChanged -> edit { copy(phones = phones.replaced(intent.index) { it.copy(number = intent.number) }) }
            is Intent.PhoneKindChanged -> edit { copy(phones = phones.replaced(intent.index) { it.copy(kind = intent.kind) }) }
            Intent.PhoneAdded -> edit { if (phones.size < ContactEditorContract.MAX_ROWS) copy(phones = phones + PhoneField()) else this }
            is Intent.PhoneRemoved -> edit { copy(phones = phones.without(intent.index).ifEmpty { listOf(PhoneField()) }) }
            is Intent.EmailChanged -> edit { copy(emails = emails.replaced(intent.index) { it.copy(address = intent.address) }) }
            is Intent.EmailKindChanged -> edit { copy(emails = emails.replaced(intent.index) { it.copy(kind = intent.kind) }) }
            Intent.EmailAdded -> edit { if (emails.size < ContactEditorContract.MAX_ROWS) copy(emails = emails + EmailField()) else this }
            is Intent.EmailRemoved -> edit { copy(emails = emails.without(intent.index).ifEmpty { listOf(EmailField()) }) }
            else -> Unit
        }
    }

    private fun edit(change: State.() -> State) = reduce { change().copy(dirty = true, problem = null) }

    private fun start(intent: Intent.Started) {
        if (started) return
        started = true
        viewModelScope.launch {
            val accounts = ContactAccounts.writable(ContactAccounts.ordered(deps.repository.accounts()))
            val chosen = ContactAccounts.defaultFor(deps.settings.preferences.value, accounts)
            reduce { copy(id = intent.id, loading = intent.id != null, accounts = accounts, account = chosen) }
            val existing = intent.id?.let { deps.repository.get(it) }
            if (existing != null) {
                reduce { fill(existing) }
            } else if (intent.id == null) {
                reduce {
                    copy(
                        given = intent.name.orEmpty(),
                        phones = listOf(PhoneField(intent.number.orEmpty())),
                        dirty = intent.name != null || intent.number != null
                    )
                }
            } else {
                reduce { copy(loading = false) }
                emitEffect(Effect.ShowMessage("That contact is no longer there"))
                emitEffect(Effect.Close)
            }
        }
    }

    private fun State.fill(contact: Contact) = copy(
        loading = false, given = contact.givenName.ifEmpty { if (contact.familyName.isEmpty()) contact.displayName else "" },
        family = contact.familyName, organization = contact.organization.orEmpty(), note = contact.note.orEmpty(),
        phones = contact.phones.map { PhoneField(it.number, it.kind) }.ifEmpty { listOf(PhoneField()) },
        emails = contact.emails.map { EmailField(it.address, it.kind) }.ifEmpty { listOf(EmailField()) },
        birthday = contact.birthday, hasPhoto = contact.hasPhoto, original = contact
    )

    private fun save() {
        val state = currentState()
        if (state.saving) return
        val draft = state.toDraft()
        val problem = ContactDrafts.problem(draft)
        if (problem != null) {
            reduce { copy(problem = problem) }
            return
        }
        if (!deps.demo && deps.permissions.state(SuitePermission.WRITE_CONTACTS) != PermissionState.GRANTED) {
            emitEffect(Effect.NeedWrite(Intent.SaveTapped))
            return
        }
        reduce { copy(saving = true) }
        viewModelScope.launch {
            val result = if (state.editing) deps.repository.update(draft) else deps.repository.create(draft)
            reduce { copy(saving = false) }
            when (result) {
                is ContactSaveResult.Saved -> {
                    photo?.let { deps.repository.setPhoto(result.id, it) }
                    emitEffect(Effect.Saved(result.id))
                }
                is ContactSaveResult.Invalid -> reduce { copy(problem = result.problem) }
                ContactSaveResult.Failed -> emitEffect(Effect.ShowMessage(ContactEditorContract.SAVE_FAILED))
            }
        }
    }

    class Factory(private val deps: ContactsDeps) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T = ContactEditorViewModel(deps) as T
    }
}

private fun <T> List<T>.replaced(index: Int, change: (T) -> T): List<T> = mapIndexed { i, item -> if (i == index) change(item) else item }

private fun <T> List<T>.without(index: Int): List<T> = filterIndexed { i, _ -> i != index }
