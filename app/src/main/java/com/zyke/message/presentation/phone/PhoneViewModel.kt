package com.zyke.message.presentation.phone

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.CreationExtras
import com.zyke.message.domain.contacts.ContactSummary
import com.zyke.message.domain.contacts.ContactsReader
import com.zyke.message.domain.dialer.CallingCodes
import com.zyke.message.domain.dialer.DialNumber
import com.zyke.message.domain.phone.CallCapability
import com.zyke.message.domain.phone.CallLogEntry
import com.zyke.message.domain.phone.CallLogRepository
import com.zyke.message.domain.phone.ContactSuggestions
import com.zyke.message.domain.phone.PhoneT9
import com.zyke.message.domain.suite.SuiteApps
import com.zyke.message.domain.suite.SuiteLink
import com.zyke.message.domain.suite.SuiteLinks
import com.zyke.message.presentation.dialer.DialerContract
import com.zyke.message.presentation.dialer.backspaced
import com.zyke.message.presentation.dialer.cleared
import com.zyke.message.presentation.dialer.pasted
import com.zyke.message.presentation.dialer.typing
import com.zyke.message.presentation.dialer.withPlus
import com.zyke.message.presentation.mvi.MviViewModel
import com.zyke.message.presentation.phone.PhoneContract.Dialog
import com.zyke.message.presentation.phone.PhoneContract.Effect
import com.zyke.message.presentation.phone.PhoneContract.Intent
import com.zyke.message.presentation.phone.PhoneContract.State
import com.zyke.message.presentation.phone.PhoneContract.Tab
import java.time.ZoneId
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * The state holder of Zyke Phone: Home (favourites, call-backs, search), the dial pad with its contact suggestions, History from the call
 * log and the history of a number. It holds no Android type: the call log, the contacts, the call placer and the navigator are domain ports, the
 * system's own answers (installed WhatsApp apps, "should I explain") come in as lambdas. Deleting is two-step: the calls are hidden at
 * once and removed from the phone's log only when the Undo chance is over. Nothing about a number or a call is logged; the only thing kept is which Call back cards were put away (a number key and a time, `CallBackDismissals`).
 */
class PhoneViewModel(
    private val callLog: CallLogRepository,
    private val contacts: ContactsReader,
    private val deps: PhoneDependencies,
    initialLink: SuiteLink?,
    simIso: String?,
    localeIso: String?,
    private val clock: () -> Long = System::currentTimeMillis,
    private val zone: () -> ZoneId = { ZoneId.systemDefault() },
    private val warmStart: PhoneWarmStart? = null
) : MviViewModel<State, Intent, Effect>(
    initialState(deps, initialLink, simIso, localeIso)
) {
    private val actions = PhoneActions(deps, { currentState() }, { reduce(it) }, { emitEffect(it) })
    private val line = PhoneLineActions(deps, { reduce(it) }, { emitEffect(it) })
    private var entries: List<CallLogEntry> = emptyList()
    private var allContacts: List<ContactSummary> = emptyList()
    /** The saved contact behind each number of the log (by `SuiteLinks.numberKey`), and the numbers last found to be nobody's. */
    private val resolved = HashMap<String, ContactSummary>()
    private val misses = HashSet<String>()
    private val resolving = Mutex()
    private var logJob: Job? = null
    private var suggestJob: Job? = null
    private var searchJob: Job? = null
    private var deleteToken = 0
    private var logRead = false
    private var favouritesRead = false

    init {
        actions.refresh()
        // Opened again while the app is still in memory: start from what the screen showed last, then bring it up to date.
        warmStart?.last?.takeIf { !deps.demo }?.let { warm ->
            entries = warm.entries
            allContacts = warm.contacts
            resolved.putAll(warm.names)
            reduce { copy(favourites = warm.favourites, loaded = true) }
            rebuild()
        }
        startLog()
        collect(contacts.observeContacts()) { list ->
            allContacts = list
            updateSuggestions()
            // A contact saved, edited or synced since the log was read: look every number up again, so its rows stop offering "Add contact"
            // and pick up a new picture. The rows keep what they had until the new answer is in, so nothing blinks.
            resolveNames(entries, fresh = true)
            rebuild()
        }
        collect(contacts.observeFavourites()) { list ->
            reduce { copy(favourites = list) }
            favouritesRead = true
            rebuild()
        }
        viewModelScope.launch {
            deps.dismissals.dismissed.collect { dismissed -> reduce { copy(dismissedCallBacks = dismissed) }; rebuild() }
        }
    }

    override fun handleIntent(intent: Intent) {
        when (intent) {
            is Intent.SelectTab -> selectTab(intent.tab)
            is Intent.Digit -> pad { typing(intent.key) }
            Intent.Plus -> pad { withPlus() }
            Intent.Backspace -> pad { backspaced() }
            Intent.Clear -> pad { cleared() }
            is Intent.Paste -> paste(intent.text)
            Intent.CallTyped -> actions.call(currentState().pad.digits)
            Intent.WhatsAppTyped -> actions.whatsAppTyped()
            Intent.MessageTyped -> actions.message(currentState().pad.digits)
            Intent.SaveTyped -> actions.save(currentState().pad.digits, null)
            is Intent.Call -> actions.call(intent.number)
            is Intent.WhatsApp -> actions.whatsApp(intent.number)
            is Intent.Message -> actions.message(intent.number)
            is Intent.Save -> actions.save(intent.number, intent.name)
            is Intent.OpenContact -> actions.openContact(intent.contact)
            Intent.OpenContactsApp -> actions.openContactsApp()
            Intent.OpenDefaultPhone -> reduce { copy(defaultPhoneOpen = true) }
            Intent.CloseDefaultPhone -> reduce { copy(defaultPhoneOpen = false) }
            Intent.OpenSettings -> reduce { copy(settingsOpen = true) }
            Intent.CloseSettings -> reduce { copy(settingsOpen = false) }
            is Intent.ChooseApp -> actions.chooseApp(intent.app)
            is Intent.Menu -> { line.checkBlocked(intent.target.number); reduce { copy(dialog = Dialog.Menu(intent.target)) } }
            is Intent.History -> { line.checkBlocked(intent.target.number); openHistory(intent.target) }
            is Intent.CallTypedOn -> actions.call(currentState().pad.digits, intent.simId)
            is Intent.ChooseSim -> line.chooseSim(intent.simId)
            Intent.AllowSims -> line.allowSims()
            is Intent.Block -> line.block(intent.number, intent.who, intent.block)
            Intent.CloseDialog -> { actions.dropPending(); reduce { copy(dialog = null) } }
            Intent.Refresh -> refreshAccess()
            is Intent.PermissionAnswered -> { actions.answered(); startLog() }
            is Intent.AllowRequested -> actions.allow(intent.permission)
            Intent.CallWithoutPermission -> actions.callWithoutPermission()
            Intent.OpenAppSettings -> emitEffect(Effect.OpenAppSettings)
            is Intent.HistoryQuery -> { reduce { copy(recents = recents.copy(query = intent.text)) }; rebuild() }
            is Intent.HistoryFilter -> { reduce { copy(recents = recents.copy(filter = intent.filter)) }; rebuild() }
            is Intent.DismissCallBack -> {
                val before = deps.dismissals.dismissed.value.timeFor(intent.number)
                deps.dismissals.update { it.dismiss(intent.number, intent.newestMillis, clock()) }
                emitEffect(Effect.ShowDismissed(intent.number, before))
            }
            is Intent.UndoDismissCallBack -> deps.dismissals.update { it.restore(intent.number, intent.previous) }
            is Intent.SearchQuery -> search(intent.text)
            is Intent.Delete -> actions.withWriteAccess { delete(intent.ids) }
            is Intent.UndoDelete -> undo(intent.token)
            is Intent.CommitDelete -> commit(intent.token)
            Intent.AskClear -> reduce { copy(dialog = Dialog.ConfirmClear) }
            Intent.ConfirmClear -> { reduce { copy(dialog = null) }; actions.withWriteAccess { clearAll() } }
            is Intent.Link -> openLink(intent.link)
        }
    }

    private fun collect(flow: Flow<List<ContactSummary>>, onValue: suspend (List<ContactSummary>) -> Unit) {
        viewModelScope.launch { flow.catch { emit(emptyList()) }.collect { onValue(it) } }
    }

    // ---- the pad

    private fun pad(change: DialerContract.State.() -> DialerContract.State) {
        reduce { copy(pad = pad.change()) }
        updateSuggestions()
    }

    /** The clipboard's text fills the number; a text with no phone number in it changes nothing and says so. */
    private fun paste(text: String) {
        if (DialNumber.fromPaste(text).count { it.isDigit() } < PASTE_MIN_DIGITS) {
            emitEffect(Effect.ShowMessage(NO_NUMBER_ON_CLIPBOARD))
        } else {
            pad { pasted(text) }
        }
    }

    private fun openLink(link: SuiteLink) {
        if (link is SuiteLink.Dial) {
            reduce { copy(tab = Tab.DIALER) }
            pad { pasted(link.number) }
        }
    }

    private fun updateSuggestions() {
        suggestJob?.cancel()
        val typed = currentState().pad.digits
        val digits = PhoneT9.typedDigits(typed)
        if (digits == null) {
            reduce { copy(suggestions = emptyList(), typedSaved = false) }
            return
        }
        suggestJob = viewModelScope.launch {
            val byNumber = if (digits.length >= PhoneT9.MIN_NUMBER_DIGITS) {
                runCatching { contacts.search(digits, NUMBER_MATCHES) }.getOrDefault(emptyList())
            } else {
                emptyList()
            }
            // A number that is already somebody's is not offered as "Add to contacts".
            val saved = digits.length >= SAVED_MIN_DIGITS && runCatching { contacts.findByNumber(typed) }.getOrNull() != null
            reduce { copy(suggestions = ContactSuggestions.pick(allContacts, typed, byNumber), typedSaved = saved) }
        }
    }

    // ---- recents

    private fun selectTab(tab: Tab) {
        reduce { copy(tab = tab, recents = if (tab == Tab.HISTORY) recents else recents.copy(highlighted = emptySet())) }
        if (tab == Tab.HISTORY) seen()
    }

    /** Opening History: the new missed calls stay highlighted for this visit, and are marked as seen for the badge. */
    private fun seen() {
        val newOnes = entries.filter { it.newMissed }.map { it.id }.toSet()
        if (newOnes.isEmpty() && currentState().recents.badge == 0) return
        reduce { copy(recents = recents.copy(highlighted = recents.highlighted + newOnes)) }
        viewModelScope.launch { callLog.markSeen() }
    }

    private fun startLog() {
        logJob?.cancel()
        if (!currentState().access.canReadLog) {
            entries = emptyList()
            logRead = true
            rebuild()
            return
        }
        logJob = viewModelScope.launch {
            callLog.observeRecents().catch { emit(emptyList()) }.collect { list ->
                entries = list
                resolveNames(list)
                logRead = true
                rebuild()
                if (currentState().tab == Tab.HISTORY && list.any { it.newMissed }) seen()
            }
        }
    }

    /**
     * Finds the saved contact (name, picture) behind the log's numbers. [fresh] asks about every number again (contacts changed, the app came
     * back to the front, a permission may have been granted); otherwise only numbers never asked about. A number found to be nobody's is asked
     * again on the next fresh pass, never written off for good, and a failed read changes nothing. One pass at a time.
     */
    private suspend fun resolveNames(list: List<CallLogEntry>, fresh: Boolean = false) = resolving.withLock {
        val numbers = list.map { it.number }.filter { SuiteLinks.numberKey(it) != null }.distinct()
        val ask = if (fresh) numbers else numbers.filter { number ->
            val key = SuiteLinks.numberKey(number) ?: return@filter false
            key !in resolved && key !in misses
        }
        if (ask.isEmpty()) return@withLock
        val found = runCatching { contacts.findByNumbers(ask) }.getOrNull() ?: return@withLock
        for (number in ask) {
            val key = SuiteLinks.numberKey(number) ?: continue
            val owner = found[number]
                ?: found.entries.firstOrNull { SuiteLinks.sameNumber(it.key, number) }?.value
                ?: allContacts.firstOrNull { c -> c.primaryNumber?.let { SuiteLinks.sameNumber(it, number) } == true }
            if (owner != null) {
                resolved[key] = owner
                misses.remove(key)
            } else {
                resolved.remove(key)
                misses.add(key)
            }
        }
    }

    private fun rebuild() {
        val names: Map<String, ContactSummary> = HashMap(resolved)
        val now = clock()
        val where = zone()
        val ready = logRead && favouritesRead
        reduce { PhoneState.withLog(this, entries, names, now, where).let { if (ready) it.copy(loaded = true) else it } }
        if (ready && !deps.demo) warmStart?.last = PhoneWarmStart.Warm(entries, names, currentState().favourites, allContacts)
    }

    private fun refreshAccess() {
        val before = currentState().access
        actions.refresh()
        if (before.canReadLog != currentState().access.canReadLog) {
            startLog()
        } else {
            // Back in front: a contact may have been saved or given a picture elsewhere, or contacts access granted. Look again, keeping
            // what the rows show until the answer is in (clearing first left every row without its name and picture, offering "Add contact").
            viewModelScope.launch {
                resolveNames(entries, fresh = true)
                rebuild()
            }
        }
    }

    // ---- search

    private fun search(text: String) {
        reduce { copy(searchQuery = text) }
        searchJob?.cancel()
        if (text.isBlank()) {
            reduce { copy(searchContacts = emptyList(), searchCalls = emptyList()) }
            return
        }
        searchJob = viewModelScope.launch {
            delay(SEARCH_DELAY_MS)
            val found = runCatching { contacts.search(text, SEARCH_LIMIT) }.getOrDefault(emptyList())
            reduce { copy(searchContacts = found) }
            rebuild()
        }
    }

    // ---- delete

    private fun delete(ids: List<Long>) {
        if (ids.isEmpty()) return
        val waiting = currentState().pendingDelete
        if (waiting.isNotEmpty()) removeForGood(waiting.toList())
        deleteToken += 1
        reduce { copy(pendingDelete = ids.toSet(), dialog = if (dialog is Dialog.Menu) null else dialog) }
        rebuild()
        emitEffect(Effect.ShowUndo(if (ids.size == 1) "Call removed" else "${ids.size} calls removed", deleteToken))
    }

    private fun undo(token: Int) {
        if (token != deleteToken) return
        reduce { copy(pendingDelete = emptySet()) }
        rebuild()
    }

    private fun commit(token: Int) {
        if (token != deleteToken && token != PhoneContract.FORCE) return
        val ids = currentState().pendingDelete.toList()
        if (ids.isEmpty()) return
        removeForGood(ids)
    }

    private fun removeForGood(ids: List<Long>) {
        viewModelScope.launch {
            val ok = callLog.delete(ids)
            reduce { copy(pendingDelete = pendingDelete - ids.toSet()) }
            rebuild()
            if (!ok) emitEffect(Effect.ShowMessage("Could not delete from the call log"))
        }
    }

    private fun clearAll() {
        viewModelScope.launch {
            val ok = callLog.clear()
            emitEffect(Effect.ShowMessage(if (ok) "Call history cleared" else "Could not clear the call log"))
        }
    }

    private fun openHistory(target: PhoneContract.Target) {
        val live = currentState().pendingDelete
        val mine = entries.filter { it.id !in live && (it.number == target.number || SuiteLinks.sameNumber(it.number, target.number)) }
        reduce { copy(dialog = Dialog.History(target.copy(entries = mine))) }
    }

    class Factory(
        private val callLog: CallLogRepository,
        private val contacts: ContactsReader,
        private val deps: PhoneDependencies,
        private val link: SuiteLink?,
        private val simIso: String?,
        private val localeIso: String?
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T =
            PhoneViewModel(callLog, contacts, deps, link, simIso, localeIso, warmStart = PhoneWarmStart.app) as T
    }

    private companion object {
        const val NUMBER_MATCHES = 10
        /** Fewer digits than a real number could match a short saved number by accident: no "is it saved" check below this. */
        const val SAVED_MIN_DIGITS = 5
        const val PASTE_MIN_DIGITS = 3
        const val NO_NUMBER_ON_CLIPBOARD = "No phone number on the clipboard"
        const val SEARCH_LIMIT = 20
        const val SEARCH_DELAY_MS = 150L

        fun initialState(deps: PhoneDependencies, link: SuiteLink?, simIso: String?, localeIso: String?): State {
            val country = CallingCodes.byIso(deps.preferences.countryIso()) ?: CallingCodes.defaultFor(simIso, localeIso)
            val pad = DialerContract.State(country = country)
            val typed = (link as? SuiteLink.Dial)?.let { pad.pasted(it.number) } ?: pad
            return State(
                dismissedCallBacks = deps.dismissals.dismissed.value,
                // The Phone app always opens on the dial pad, the way people reach for it.
                tab = Tab.DIALER,
                demo = deps.demo, pad = typed, carrier = CallingCodes.byIso(simIso), contactsReady = SuiteApps.CONTACTS.ready,
                canCall = deps.placer.capability() != CallCapability.NONE
            )
        }
    }
}
