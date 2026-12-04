package com.zyke.message.presentation.contacts

import com.zyke.message.domain.calendar.DeviceEvent
import com.zyke.message.domain.contacts.Contact
import com.zyke.message.domain.contacts.ContactDraft
import com.zyke.message.domain.contacts.MessagePreview
import com.zyke.message.domain.phone.CallLogEntry
import com.zyke.message.domain.suite.ContactRef

/** One contact in full: its numbers with the quick actions, its emails, dates, accounts and recent calls. */
object ContactDetailContract {
    data class State(
        val loading: Boolean = true,
        val contact: Contact? = null,
        val recentCalls: List<CallLogEntry> = emptyList(),
        /** The last texts with this person's numbers, from Zyke Message's own inbox. */
        val messages: List<MessagePreview> = emptyList(),
        /** Upcoming calendar events that name this person. */
        val events: List<DeviceEvent> = emptyList(),
        val confirmDelete: Boolean = false,
        /** Every number of the contact is on the phone's blocked list. */
        val blocked: Boolean = false,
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

        /** Block every number of the contact on the phone's own list, or unblock them all. */
        data object BlockTapped : Intent
        data object DeleteConfirmed : Intent
        data object DeleteDismissed : Intent
        data object AddAccountTapped : Intent
        data class CopyTapped(val label: String, val text: String) : Intent
        data class AddressTapped(val text: String) : Intent
        data class WebsiteTapped(val url: String) : Intent
        data class EventTapped(val id: Long) : Intent
    }

    sealed interface Effect {
        data class Edit(val id: Long) : Effect
        data class Share(val name: String, val vcard: String) : Effect
        data class WriteEmail(val address: String) : Effect
        data class Copy(val label: String, val text: String) : Effect
        data class OpenMap(val query: String) : Effect
        data class OpenWebsite(val url: String) : Effect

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
