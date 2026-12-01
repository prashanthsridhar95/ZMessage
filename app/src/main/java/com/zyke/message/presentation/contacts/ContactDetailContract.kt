package com.zyke.message.presentation.contacts

import com.zyke.message.domain.contacts.Contact
import com.zyke.message.domain.contacts.ContactDraft
import com.zyke.message.domain.phone.CallLogEntry
import com.zyke.message.domain.suite.ContactRef

/** One contact in full: its numbers with the quick actions, its emails, dates, accounts and recent calls. */
object ContactDetailContract {
    data class State(
        val loading: Boolean = true,
        val contact: Contact? = null,
        val recentCalls: List<CallLogEntry> = emptyList(),
        val confirmDelete: Boolean = false,
        val demo: Boolean = false
    ) {
        val notFound: Boolean get() = !loading && contact == null
    }

    sealed interface Intent {
        data class Started(val ref: ContactRef) : Intent
        data class CallTapped(val number: String) : Intent
        data class MessageTapped(val number: String) : Intent
        data class WhatsAppTapped(val number: String) : Intent
        data class EmailTapped(val address: String) : Intent
        data object StarTapped : Intent
        data object EditTapped : Intent
        data object ShareTapped : Intent
        data object DeleteTapped : Intent
        data object DeleteConfirmed : Intent
        data object DeleteDismissed : Intent
        data object AddAccountTapped : Intent
    }

    sealed interface Effect {
        data class Edit(val id: Long) : Effect
        data class Share(val name: String, val vcard: String) : Effect
        data class WriteEmail(val address: String) : Effect

        /** The write permission is missing: ask, then send [then] again. */
        data class NeedWrite(val then: Intent) : Effect

        /** The contact is gone; [restore] brings it back (Undo). */
        data class Deleted(val name: String, val restore: ContactDraft) : Effect
        data class ShowMessage(val text: String) : Effect
    }

    const val WHATSAPP_NEEDS_CODE = "Add the country code to this number to open WhatsApp"
    const val OPEN_FAILED = "Could not open that"
    const val WRITE_FAILED = "Could not change this contact"
}
