package com.zyke.message.presentation.phone

import com.zyke.message.domain.contacts.ContactSummary
import com.zyke.message.domain.dialer.WhatsAppApp
import com.zyke.message.domain.phone.CallLogEntry
import com.zyke.message.domain.phone.PhoneAccess
import com.zyke.message.domain.phone.RecentDay
import com.zyke.message.domain.phone.RecentGroup
import com.zyke.message.domain.suite.SuiteLink
import com.zyke.message.domain.suite.SuitePermission
import com.zyke.message.presentation.dialer.DialerContract

/**
 * Zyke Phone: what its four tabs show, what the person can do and the one-shot things the screen is asked to carry out. Nothing here
 * is stored or logged: the typed number lives in [State.pad] only while the app is open; names and numbers of calls come from the
 * phone's own providers each time.
 */
object PhoneContract {
    enum class Tab { KEYPAD, RECENTS, FAVOURITES, SEARCH }

    /** A person or number shown in a menu or the history sheet. [entries] are its calls (empty for a contact without any). */
    data class Target(
        val number: String,
        val name: String?,
        val contact: ContactSummary? = null,
        val entries: List<CallLogEntry> = emptyList()
    ) {
        val callable: Boolean get() = number.isNotBlank()
    }

    /** One of the frequent numbers of the Favourites tab. */
    data class Frequent(val number: String, val name: String?, val count: Int, val contact: ContactSummary?)

    data class Recents(
        val loaded: Boolean = false,
        val days: List<RecentDay> = emptyList(),
        val query: String = "",
        /** Missed calls still to be looked at: the badge on the tab. */
        val badge: Int = 0,
        /** The missed calls that were new when the tab was opened, kept highlighted for this visit. */
        val highlighted: Set<Long> = emptySet(),
        /** The contacts behind the rows, by `SuiteLinks.numberKey`: names and pictures. */
        val contacts: Map<String, ContactSummary> = emptyMap()
    ) {
        val empty: Boolean get() = days.isEmpty()
    }

    sealed interface Dialog {
        /** Before the system asks for CALL_PHONE: why, and "not now" opens the dial pad instead. */
        data class ExplainCall(val number: String) : Dialog
        data object ConfirmClear : Dialog

        /** Before the system asks for WRITE_CALL_LOG, for a delete or a clear. */
        data object ExplainWrite : Dialog

        /** The long-press menu of a number. */
        data class Menu(val target: Target) : Dialog

        /** The history of one number. */
        data class History(val target: Target) : Dialog

        /** Both WhatsApp apps are installed and none was chosen: the person picks, for the chat of [uri]. */
        data class ChooseApp(val uri: String, val installed: List<WhatsAppApp>) : Dialog
    }

    data class State(
        val tab: Tab = Tab.KEYPAD,
        val demo: Boolean = false,
        val access: PhoneAccess = PhoneAccess(),
        val pad: DialerContract.State,
        val suggestions: List<ContactSummary> = emptyList(),
        val recents: Recents = Recents(),
        val favourites: List<ContactSummary> = emptyList(),
        val frequent: List<Frequent> = emptyList(),
        val searchQuery: String = "",
        val searchContacts: List<ContactSummary> = emptyList(),
        val searchCalls: List<RecentGroup> = emptyList(),
        val dialog: Dialog? = null,
        /** The Contacts app can be opened from here (it is finished). */
        val contactsReady: Boolean = false,
        /** Calls waiting to be removed from the log: hidden now, removed for good when the Undo chance has passed. */
        val pendingDelete: Set<Long> = emptySet(),
        val canCall: Boolean = true
    ) {
        /** The History dialog's target, refreshed from the live log so a delete shows at once. */
        val historyTarget: Target? get() = (dialog as? Dialog.History)?.target
    }

    sealed interface Intent {
        data class SelectTab(val tab: Tab) : Intent
        data class Digit(val key: Char) : Intent
        data object Plus : Intent
        data object Backspace : Intent
        data object Clear : Intent
        data class Paste(val text: String) : Intent
        data object OpenCountries : Intent
        data object CloseCountries : Intent
        data class PickCountry(val iso: String) : Intent

        /** The typed number's three actions. */
        data object CallTyped : Intent
        data object WhatsAppTyped : Intent
        data object MessageTyped : Intent
        data object SaveTyped : Intent

        /** Fill the pad with a number (a suggestion, a favourite). */
        data class UseNumber(val number: String) : Intent

        /** The same actions for any number: a row, a suggestion, a favourite, a history. */
        data class Call(val number: String) : Intent
        data class WhatsApp(val number: String) : Intent
        data class Message(val number: String) : Intent
        data class Save(val number: String, val name: String?) : Intent
        data class OpenContact(val contact: ContactSummary) : Intent
        data object OpenContactsApp : Intent
        data class ChooseApp(val app: WhatsAppApp) : Intent

        data class Menu(val target: Target) : Intent
        data class History(val target: Target) : Intent
        data object CloseDialog : Intent

        /** The activity's answer about the permissions, after it was shown or came back to the front. */
        data object Refresh : Intent

        /** A system permission dialog was answered (whatever the answer). */
        data class PermissionAnswered(val permissions: List<SuitePermission>) : Intent

        /** The person pressed "Continue" on an explanation. */
        data class AllowRequested(val permission: SuitePermission) : Intent

        /** "Not now" on the call explanation: open the dial pad instead. */
        data object CallWithoutPermission : Intent
        data object OpenAppSettings : Intent

        data class RecentsQuery(val text: String) : Intent
        data class SearchQuery(val text: String) : Intent
        data class Delete(val ids: List<Long>) : Intent
        data class UndoDelete(val token: Int) : Intent

        /**
         * The Undo chance of delete number [token] is over (the message went away, or the app left the screen): remove the calls for good.
         * [FORCE] means whatever is waiting, for the app leaving the screen. A stale token (a newer delete has started) does nothing.
         */
        data class CommitDelete(val token: Int) : Intent
        data object AskClear : Intent
        data object ConfirmClear : Intent

        /** A link that arrived while the app was open (a number to dial). */
        data class Link(val link: SuiteLink) : Intent
    }

    const val FORCE = -1

    sealed interface Effect {
        data class Request(val permissions: List<SuitePermission>) : Effect
        data object OpenAppSettings : Effect
        data class LaunchWhatsApp(val uri: String, val packageName: String?) : Effect
        data class ShowMessage(val text: String) : Effect

        /** A message with an Undo button; [Intent.CommitDelete] follows when it goes away without being used. */
        data class ShowUndo(val text: String, val token: Int) : Effect
    }
}
