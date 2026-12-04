package com.zyke.message.presentation.contacts

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.CreationExtras
import com.zyke.message.domain.contacts.Contact
import com.zyke.message.domain.contacts.ContactEvents
import com.zyke.message.domain.contacts.ContactRestore
import com.zyke.message.domain.contacts.MessagePreviews
import com.zyke.message.domain.contacts.VCards
import com.zyke.message.domain.phone.BlockCopy
import com.zyke.message.domain.phone.BlockResult
import com.zyke.message.domain.suite.ContactRef
import com.zyke.message.domain.suite.PermissionState
import com.zyke.message.domain.suite.SuiteLink
import com.zyke.message.domain.suite.SuiteLinks
import com.zyke.message.domain.suite.SuiteOpenResult
import com.zyke.message.domain.suite.SuitePermission
import com.zyke.message.presentation.contacts.ContactDetailContract.Effect
import com.zyke.message.presentation.contacts.ContactDetailContract.Intent
import com.zyke.message.presentation.contacts.ContactDetailContract.State
import com.zyke.message.presentation.mvi.MviViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach

/**
 * One contact's page. Calls, messages and WhatsApp are links handed to the suite navigator (nothing starts without a tap); star, delete and
 * edit need WRITE_CONTACTS, which is asked for the first time the person does one of them. A delete is confirmed first and comes back with
 * the draft that undoes it.
 */
class ContactDetailViewModel(private val deps: ContactsDeps) : MviViewModel<State, Intent, Effect>(State(demo = deps.demo)) {
    private var ref: ContactRef? = null
    private var watching: Job? = null
    private var history: Job? = null
    private var texts: Job? = null
    private var textsFor: List<String> = emptyList()

    override fun handleIntent(intent: Intent) {
        when (intent) {
            is Intent.Started -> start(intent.ref)
            is Intent.CallTapped -> open(SuiteLinks.dial(intent.number))
            is Intent.MessageTapped -> open(SuiteLinks.message(intent.number))
            is Intent.WhatsAppTapped -> open(SuiteLinks.whatsApp(intent.number), ContactDetailContract.WHATSAPP_NEEDS_CODE)
            is Intent.EmailTapped -> emitEffect(Effect.WriteEmail(intent.address))
            Intent.StarTapped -> write(intent) { contact -> deps.repository.setStarred(contact.id, !contact.starred) }
            Intent.EditTapped -> withContact { emitEffect(Effect.Edit(it.id)) }
            Intent.ShareTapped -> withContact { emitEffect(Effect.Share(it.displayName, VCards.write(listOf(it)))) }
            Intent.DeleteTapped -> reduce { copy(confirmDelete = true) }
            Intent.BlockTapped -> withContact { toggleBlock(it) }
            Intent.DeleteDismissed -> reduce { copy(confirmDelete = false) }
            Intent.DeleteConfirmed -> delete()
            Intent.AddAccountTapped -> openAccounts()
            is Intent.CopyTapped -> emitEffect(Effect.Copy(intent.label, intent.text))
            is Intent.AddressTapped -> emitEffect(Effect.OpenMap(intent.text))
            is Intent.WebsiteTapped -> emitEffect(Effect.OpenWebsite(intent.url))
            is Intent.EventTapped -> open(SuiteLinks.event(intent.id))
        }
    }

    private fun start(target: ContactRef) {
        ref = target
        watching?.cancel()
        watching = guardedFlow { deps.repository.observeContacts() }.onEach { load() }.launchIn(viewModelScope)
    }

    private fun load() {
        val target = ref ?: return
        launchSafely {
            val contact = attempt(null) {
                when (target) {
                    is ContactRef.Id -> deps.repository.get(target.value)
                    is ContactRef.LookupKey -> deps.repository.getByLookupKey(target.value)
                }
            }
            val blocked = !deps.demo && contact != null && contact.phones.isNotEmpty() &&
                contact.phones.all { deps.blocker.isBlocked(it.number) }
            reduce { copy(loading = false, contact = contact, blocked = blocked) }
            watchCalls(contact?.primaryNumber)
            watchTexts(contact?.phones?.map { it.number }.orEmpty())
            if (contact != null) loadEvents(contact)
        }
    }

    /** Blocks every number of [contact] on the phone's own list (it turns their calls and texts away), or unblocks them all. */
    private fun toggleBlock(contact: Contact) {
        val numbers = contact.phones.map { it.number }.filter { it.isNotBlank() }
        val who = contact.displayName.ifEmpty { "Contact" }
        if (numbers.isEmpty()) return
        val block = !currentState().blocked
        if (deps.demo) {
            reduce { copy(blocked = block) }
            emitEffect(Effect.ShowMessage(if (block) BlockCopy.blocked(who) else BlockCopy.unblocked(who)))
            return
        }
        val results = numbers.map { if (block) deps.blocker.block(it) else deps.blocker.unblock(it) }
        when {
            results.all { it == BlockResult.DONE } -> {
                reduce { copy(blocked = block) }
                emitEffect(Effect.ShowMessage(if (block) BlockCopy.blocked(who) else BlockCopy.unblocked(who)))
            }
            BlockResult.OPENED_SETTINGS in results -> emitEffect(Effect.ShowMessage(BlockCopy.OPENED))
            else -> emitEffect(Effect.ShowMessage(BlockCopy.UNAVAILABLE))
        }
    }

    private fun watchCalls(number: String?) {
        history?.cancel()
        if (number == null) {
            reduce { copy(recentCalls = emptyList()) }
            return
        }
        history = guardedFlow { deps.callLog.observeHistory(number) }
            .onEach { list -> reduce { copy(recentCalls = list.take(RECENT_CALLS)) } }
            .launchIn(viewModelScope)
    }

    private fun watchTexts(numbers: List<String>) {
        if (numbers == textsFor && texts?.isActive == true) return
        textsFor = numbers
        texts?.cancel()
        if (numbers.isEmpty()) {
            reduce { copy(messages = emptyList()) }
            return
        }
        texts = guardedFlow { deps.messagePreviews.observeRecent(numbers, MessagePreviews.DEFAULT_LIMIT) }
            .onEach { list -> reduce { copy(messages = list) } }
            .launchIn(viewModelScope)
    }

    private suspend fun loadEvents(contact: Contact) {
        val now = System.currentTimeMillis()
        val found = attempt(emptyList()) { deps.calendar.events(now, now + EVENT_WINDOW_MS) }
        reduce { copy(events = ContactEvents.related(found, contact, now)) }
    }

    private fun open(link: SuiteLink?, missing: String = ContactDetailContract.OPEN_FAILED) {
        if (link == null) {
            emitEffect(Effect.ShowMessage(missing))
        } else if (deps.navigator.open(link) == SuiteOpenResult.UNAVAILABLE) {
            emitEffect(Effect.ShowMessage(ContactDetailContract.OPEN_FAILED))
        }
    }

    private fun withContact(action: (Contact) -> Unit) {
        currentState().contact?.let(action)
    }

    private fun canWrite(): Boolean = deps.demo || deps.permissions.state(SuitePermission.WRITE_CONTACTS) == PermissionState.GRANTED

    private fun write(again: Intent, change: suspend (Contact) -> Boolean) {
        val contact = currentState().contact ?: return
        if (!canWrite()) {
            emitEffect(Effect.NeedWrite(again))
            return
        }
        launchSafely {
            if (!attempt(false) { change(contact) }) emitEffect(Effect.ShowMessage(ContactDetailContract.WRITE_FAILED))
        }
    }

    private fun delete() {
        reduce { copy(confirmDelete = false) }
        val contact = currentState().contact ?: return
        if (!canWrite()) {
            emitEffect(Effect.NeedWrite(Intent.DeleteConfirmed))
            return
        }
        launchSafely {
            watching?.cancel()
            if (attempt(false) { deps.repository.delete(contact.id) }) {
                emitEffect(Effect.Deleted(contact.displayName, ContactRestore.draftOf(contact)))
            } else {
                start(ContactRef.Id(contact.id))
                emitEffect(Effect.ShowMessage(ContactDetailContract.WRITE_FAILED))
            }
        }
    }

    private fun openAccounts() {
        if (!deps.navigator.openAccountSettings()) emitEffect(Effect.ShowMessage(ContactsHomeContract.ACCOUNTS_FAILED))
    }

    class Factory(private val deps: ContactsDeps) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T = ContactDetailViewModel(deps) as T
    }

    private companion object {
        const val RECENT_CALLS = 3
        const val EVENT_WINDOW_MS = 90L * 24 * 60 * 60 * 1000
    }
}
