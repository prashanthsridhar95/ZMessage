package com.zyke.message.presentation.phone

import com.zyke.message.domain.contacts.ContactSummary
import com.zyke.message.domain.dialer.CallingCountry
import com.zyke.message.domain.dialer.WhatsAppApp
import com.zyke.message.domain.phone.CallBack
import com.zyke.message.domain.phone.CallFilter
import com.zyke.message.domain.phone.CallLogEntry
import com.zyke.message.domain.phone.CallSim
import com.zyke.message.domain.phone.DismissedCallBacks
import com.zyke.message.domain.phone.PhoneAccess
import com.zyke.message.domain.phone.RecentDay
import com.zyke.message.domain.phone.RecentGroup
import com.zyke.message.domain.suite.SuiteLink
import com.zyke.message.domain.suite.SuitePermission
import com.zyke.message.presentation.dialer.DialerContract

/**
 * Zyke Phone: what its three tabs (Home, Dialer, History) show, what the person can do and the one-shot things the screen is asked to carry out. Nothing here
 * is stored or logged: the typed number lives in [State.pad] only while the app is open; names and numbers of calls come from the
 * phone's own providers each time.
 */
object PhoneContract {
    enum class Tab { HOME, DIALER, HISTORY }

    /** A person or number shown in a menu or the history sheet. [entries] are its calls (empty for a contact without any). */
    data class Target(
        val number: String,
        val name: String?,
        val contact: ContactSummary? = null,
        val entries: List<CallLogEntry> = emptyList()
    ) {
        val callable: Boolean get() = number.isNotBlank()
    }

    /** One of the frequent numbers of Home. */
    data class Frequent(val number: String, val name: String?, val count: Int, val contact: ContactSummary?)

    data class Recents(
        val loaded: Boolean = false,
        val days: List<RecentDay> = emptyList(),
        val query: String = "",
        /** Which kind of call History shows (the chips). */
        val filter: CallFilter = CallFilter.ALL,
        /** How many missed calls the whole log holds (the Missed chip's count), whatever the filter. */
        val missed: Int = 0,
        /** How many calls the whole log holds, whatever the filter. */
        val total: Int = 0,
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
        val tab: Tab = Tab.DIALER,
        val demo: Boolean = false,
        /** The first read of the call log (and its names) and of the favourites is in: the screen is drawn from then on, never empty first. */
        val loaded: Boolean = false,
        val access: PhoneAccess = PhoneAccess(),
        val pad: DialerContract.State,
        /** The country of the SIM's carrier: a number typed without a code is in it (WhatsApp included). Null without a SIM. */
        val carrier: CallingCountry? = null,
        val suggestions: List<ContactSummary> = emptyList(),
        val recents: Recents = Recents(),
        val favourites: List<ContactSummary> = emptyList(),
        val frequent: List<Frequent> = emptyList(),
        /** Home's "Call back" cards: people who rang and were not answered, not yet rung back or put away. */
        val callBacks: List<CallBack> = emptyList(),
        /** The cards the person put away (a number comes back only with a newer missed call); kept across restarts. */
        val dismissedCallBacks: DismissedCallBacks = DismissedCallBacks(),
        val searchQuery: String = "",
        val searchContacts: List<ContactSummary> = emptyList(),
        val searchCalls: List<RecentGroup> = emptyList(),
        val dialog: Dialog? = null,
        /** The Contacts app can be opened from here (it is finished). */
        val contactsReady: Boolean = false,
        /** Calls waiting to be removed from the log: hidden now, removed for good when the Undo chance has passed. */
        val pendingDelete: Set<Long> = emptySet(),
        val canCall: Boolean = true,
        /** The SIMs that can place a call (empty without the permission to list them); two or more give the keypad a Call button each. */
        val sims: List<CallSim> = emptyList(),
        /** The SIM chosen for calls ([CallSim.id]), or null for the phone's own choice. */
        val callSim: String? = null,
        /** The typed number belongs to a saved contact: the keypad offers no "Add to contacts". */
        val typedSaved: Boolean = false,
        /** Numbers (by [com.zyke.message.domain.suite.SuiteLinks.numberKey]) known to be on the phone's blocked list. */
        val blocked: Set<String> = emptySet(),
        /** The Default phone app page (docs/SUITE.md, phase 2) is open over the tabs. */
        val defaultPhoneOpen: Boolean = false,
        /** Zyke Phone's settings page is open over the tabs. */
        val settingsOpen: Boolean = false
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

        /** The typed number's three actions. */
        data object CallTyped : Intent

        /** The typed number, on the SIM of its own keypad button. */
        data class CallTypedOn(val simId: String) : Intent

        /** Settings, SIM for calls: [simId] for every call, or null for the phone's own choice. */
        data class ChooseSim(val simId: String?) : Intent

        /** Settings: ask for the permission that lists the SIMs. */
        data object AllowSims : Intent

        /** Block or unblock [number] on the phone's own list; [who] names it in the message. */
        data class Block(val number: String, val who: String, val block: Boolean) : Intent
        data object WhatsAppTyped : Intent
        data object MessageTyped : Intent
        data object SaveTyped : Intent

        /** The same actions for any number: a row, a suggestion, a favourite, a history. */
        data class Call(val number: String) : Intent
        data class WhatsApp(val number: String) : Intent
        data class Message(val number: String) : Intent
        data class Save(val number: String, val name: String?) : Intent
        data class OpenContact(val contact: ContactSummary) : Intent
        data object OpenContactsApp : Intent
        data object OpenDefaultPhone : Intent
        data object CloseDefaultPhone : Intent
        data object OpenSettings : Intent
        data object CloseSettings : Intent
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

        data class HistoryQuery(val text: String) : Intent
        data class HistoryFilter(val filter: CallFilter) : Intent

        /** Put a "Call back" card away (the newest missed call's id). */
        /** Puts the card of [number] away up to its newest missed call at [newestMillis]. */
        data class DismissCallBack(val number: String, val newestMillis: Long) : Intent

        /** Undo of a dismissal: [number] goes back to [previous] (null: not dismissed). */
        data class UndoDismissCallBack(val number: String, val previous: Long?) : Intent

        /** Home's search field. */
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

        /** "Dismissed" with Undo, for a Call back card put away. */
        data class ShowDismissed(val number: String, val previous: Long?) : Effect
    }
}
