package com.zyke.message.presentation.contacts

import com.zyke.message.domain.contacts.ContactSummary
import com.zyke.message.domain.contacts.MergeReason
import com.zyke.message.domain.contacts.MergeSuggestion

/** The duplicate finder: contacts that look like one person, each pair or group offered for joining. Nothing is merged unasked. */
object DuplicatesContract {
    data class Group(val suggestion: MergeSuggestion, val people: List<ContactSummary>) {
        val reasonText: String
            get() = when (suggestion.reason) {
                MergeReason.SAME_NUMBER -> "Same phone number"
                MergeReason.SAME_EMAIL -> "Same email address"
                MergeReason.SAME_NAME -> "Same name"
            }
    }

    data class State(val loading: Boolean = true, val groups: List<Group> = emptyList(), val merging: Boolean = false)

    sealed interface Intent {
        data object Started : Intent
        data class MergeTapped(val group: Group) : Intent
        data class KeepSeparate(val group: Group) : Intent
        data class ContactTapped(val contact: ContactSummary) : Intent
    }

    sealed interface Effect {
        data class NeedWrite(val then: Intent) : Effect
        data class OpenContact(val id: Long) : Effect
        data class ShowMessage(val text: String) : Effect
    }

    const val MERGED = "Contacts joined"
    const val MERGE_FAILED = "Could not join these contacts"
}
