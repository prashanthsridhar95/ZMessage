package com.zyke.message.presentation.contacts

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.CreationExtras
import com.zyke.message.domain.suite.PermissionState
import com.zyke.message.domain.suite.SuitePermission
import com.zyke.message.presentation.contacts.DuplicatesContract.Effect
import com.zyke.message.presentation.contacts.DuplicatesContract.Intent
import com.zyke.message.presentation.contacts.DuplicatesContract.State
import com.zyke.message.presentation.mvi.MviViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Finds duplicate contacts (the rules are `MergeSuggestions`) and joins the ones the person picks. "Keep separate" only hides it for now. */
class DuplicatesViewModel(private val deps: ContactsDeps) : MviViewModel<State, Intent, Effect>(State()) {
    override fun handleIntent(intent: Intent) {
        when (intent) {
            Intent.Started -> load()
            is Intent.MergeTapped -> merge(intent)
            is Intent.KeepSeparate -> reduce { copy(groups = groups - intent.group) }
            is Intent.ContactTapped -> emitEffect(Effect.OpenContact(intent.contact.id))
        }
    }

    private fun load() {
        viewModelScope.launch {
            val people = deps.repository.observeContacts().first().associateBy { it.id }
            val groups = deps.repository.mergeSuggestions().map { s -> DuplicatesContract.Group(s, s.ids.mapNotNull { people[it] }) }
                .filter { it.people.size >= 2 }
            reduce { copy(loading = false, groups = groups) }
        }
    }

    private fun merge(intent: Intent.MergeTapped) {
        if (!deps.demo && deps.permissions.state(SuitePermission.WRITE_CONTACTS) != PermissionState.GRANTED) {
            emitEffect(Effect.NeedWrite(intent))
            return
        }
        reduce { copy(merging = true) }
        viewModelScope.launch {
            val done = deps.repository.merge(intent.group.suggestion.ids)
            reduce { copy(merging = false, groups = if (done) groups - intent.group else groups) }
            emitEffect(Effect.ShowMessage(if (done) DuplicatesContract.MERGED else DuplicatesContract.MERGE_FAILED))
        }
    }

    class Factory(private val deps: ContactsDeps) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T = DuplicatesViewModel(deps) as T
    }
}
