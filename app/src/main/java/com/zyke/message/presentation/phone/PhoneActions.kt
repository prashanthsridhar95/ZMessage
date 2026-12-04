package com.zyke.message.presentation.phone

import com.zyke.message.domain.contacts.ContactSummary
import com.zyke.message.domain.dialer.DialNumber
import com.zyke.message.domain.dialer.DialerPreferences
import com.zyke.message.domain.dialer.WhatsAppApp
import com.zyke.message.domain.dialer.WhatsAppTarget
import com.zyke.message.domain.phone.BlockCopy
import com.zyke.message.domain.phone.BlockResult
import com.zyke.message.domain.phone.CallBackDismissals
import com.zyke.message.domain.phone.CallCapability
import com.zyke.message.domain.phone.CallPlacer
import com.zyke.message.domain.phone.CallPlacerRules
import com.zyke.message.domain.phone.CallPrompt
import com.zyke.message.domain.phone.CallStep
import com.zyke.message.domain.phone.NoCallBackDismissals
import com.zyke.message.domain.phone.NoNumberBlocker
import com.zyke.message.domain.phone.NumberBlocker
import com.zyke.message.domain.phone.PhoneAccess
import com.zyke.message.domain.phone.PhoneSystem
import com.zyke.message.domain.phone.PlaceCallResult
import com.zyke.message.domain.suite.PermissionState
import com.zyke.message.domain.suite.SuiteApps
import com.zyke.message.domain.suite.SuiteLink
import com.zyke.message.domain.suite.SuiteLinks
import com.zyke.message.domain.suite.SuiteNavigator
import com.zyke.message.domain.suite.SuiteOpenResult
import com.zyke.message.domain.suite.SuitePermission
import com.zyke.message.domain.suite.SuitePermissions
import com.zyke.message.presentation.phone.PhoneContract.Dialog
import com.zyke.message.presentation.phone.PhoneContract.Effect
import com.zyke.message.presentation.phone.PhoneContract.State

/** The ports one Phone screen works through. None holds an Android type; the lambdas are answered by the activity. */
class PhoneDependencies(
    val placer: CallPlacer,
    val navigator: SuiteNavigator,
    val preferences: DialerPreferences,
    val system: PhoneSystem,
    val demo: Boolean,
    val installedApps: () -> List<WhatsAppApp>,
    val showRationale: (SuitePermission) -> Boolean,
    /** The Call back cards put away, kept across restarts. */
    val dismissals: CallBackDismissals = NoCallBackDismissals,
    /** The phone's own blocked-numbers list. */
    val blocker: NumberBlocker = NoNumberBlocker
)

/**
 * What the buttons of the Phone app do that is not about the lists: calling, WhatsApp, message, save, opening a contact, and the
 * permission steps (explanation first, system dialog after "Continue", the action finished after the answer). Owned by [PhoneViewModel],
 * which gives it the way to read and change its state and to ask the screen for things. Nothing is logged.
 */
internal class PhoneActions(
    private val deps: PhoneDependencies,
    private val state: () -> State,
    private val change: (State.() -> State) -> Unit,
    private val emit: (Effect) -> Unit
) {
    private var pendingCall: String? = null
    private var pendingSim: String? = null
    /** The calling code of the SIM's carrier, else the country chosen in settings. */
    private fun carrierCode(): String = (state().carrier ?: state().pad.country).code
    private var pendingWrite: (() -> Unit)? = null

    /** The permission snapshot the screens are drawn from (everything granted in Demo mode, where nothing real is touched). */
    fun access(): PhoneAccess {
        if (deps.demo) return PhoneAccess(PermissionState.GRANTED, PermissionState.GRANTED, PermissionState.GRANTED, telephony = false)
        fun stateOf(p: SuitePermission) =
            SuitePermissions.resolve(deps.system.granted(p), deps.system.asked(p), deps.showRationale(p))
        return PhoneAccess(
            callLog = stateOf(SuitePermission.READ_CALL_LOG),
            call = stateOf(SuitePermission.CALL_PHONE),
            writeLog = stateOf(SuitePermission.WRITE_CALL_LOG),
            telephony = deps.system.hasTelephony(),
            askedCall = deps.system.asked(SuitePermission.CALL_PHONE)
        )
    }

    fun refresh() = change {
        copy(
            access = access(), canCall = deps.placer.capability() != CallCapability.NONE,
            sims = if (deps.demo) emptyList() else deps.placer.sims(), callSim = deps.preferences.callSim()
        )
    }

    /** Calls [number] on the SIM chosen for calls (Settings, SIM for calls), or on [simId] from a keypad button of its own. */
    fun call(number: String, simId: String? = state().callSim) {
        pendingSim = simId
        val normal = CallPlacerRules.numberFor(number)
        if (normal == null) {
            emit(Effect.ShowMessage(NOT_A_NUMBER))
            return
        }
        when (CallPrompt.step(deps.placer.capability(), state().access)) {
            CallStep.PLACE -> place(normal)
            CallStep.EXPLAIN -> change { copy(dialog = Dialog.ExplainCall(normal)) }
            CallStep.UNAVAILABLE -> emit(Effect.ShowMessage(NO_CALLS))
        }
    }

    private fun place(number: String) {
        when (deps.placer.place(number, pendingSim ?: state().callSim)) {
            PlaceCallResult.NOT_AVAILABLE -> emit(Effect.ShowMessage(NO_CALLS))
            PlaceCallResult.INVALID_NUMBER -> emit(Effect.ShowMessage(NOT_A_NUMBER))
            PlaceCallResult.PLACED, PlaceCallResult.OPENED_DIAL_PAD -> Unit
        }
    }

    /** "Not now" on the call explanation: remembered, and the dial pad opens with the number filled in. */
    fun callWithoutPermission() {
        val number = (state().dialog as? Dialog.ExplainCall)?.number
        deps.system.markAsked(listOf(SuitePermission.CALL_PHONE))
        change { copy(dialog = null) }
        refresh()
        if (number != null) place(number)
    }

    fun whatsApp(number: String) {
        val digits = SuiteLinks.whatsApp(number, carrierCode())?.digits
        if (digits == null) emit(Effect.ShowMessage(NO_WHATSAPP)) else openChat(DialNumber.chatUri(digits))
    }

    /**
     * WhatsApp needs an international number, so a number typed without a plus gets the carrier's country code (the SIM's; the country
     * chosen in settings only without a SIM), without asking or saying so. Calls never get a code: they dial exactly what was typed.
     */
    fun whatsAppTyped() {
        val pad = state().pad
        // No code typed means the carrier's country, like a call; a typed "+44" or "0044" wins.
        val digits = DialNumber.international(pad.digits, carrierCode())
        if (digits == null) {
            emit(Effect.ShowMessage(NO_WHATSAPP))
            return
        }
        openChat(DialNumber.chatUri(digits))
    }

    private fun openChat(uri: String) {
        val installed = deps.installedApps()
        when (val target = WhatsAppTarget.choose(installed, deps.preferences.app())) {
            is WhatsAppTarget.Open -> emit(Effect.LaunchWhatsApp(uri, target.app.packageName))
            WhatsAppTarget.Ask -> change { copy(dialog = Dialog.ChooseApp(uri, installed)) }
            WhatsAppTarget.Browser -> {
                emit(Effect.ShowMessage(WHATSAPP_MISSING))
                emit(Effect.LaunchWhatsApp(uri, null))
            }
        }
    }

    fun chooseApp(app: WhatsAppApp) {
        val uri = (state().dialog as? Dialog.ChooseApp)?.uri ?: return
        deps.preferences.setApp(app)
        change { copy(dialog = null) }
        emit(Effect.LaunchWhatsApp(uri, app.packageName))
    }

    fun message(number: String) = open(SuiteLinks.message(number))

    fun save(number: String, name: String?) = open(SuiteLinks.newContact(number, name))

    fun openContact(contact: ContactSummary) = open(SuiteLinks.contactById(contact.id) ?: SuiteLinks.contactByLookupKey(contact.lookupKey))

    fun openContactsApp() {
        if (deps.navigator.openApp(SuiteApps.CONTACTS) == SuiteOpenResult.UNAVAILABLE) emit(Effect.ShowMessage(NO_CONTACTS_APP))
    }

    private fun open(link: SuiteLink?) {
        if (link == null || deps.navigator.open(link) == SuiteOpenResult.UNAVAILABLE) emit(Effect.ShowMessage(CANNOT_OPEN))
    }

    /**
     * "Continue" on an explanation: the system's dialog for exactly that permission. Calling also lists the SIMs (READ_PHONE_STATE), which
     * Android shows in the same phone dialog, so a phone with two SIMs gets a Call button for each without a second question.
     */
    fun allow(permission: SuitePermission) {
        val explained = state().dialog as? Dialog.ExplainCall
        if (explained != null) pendingCall = explained.number
        val asked = if (permission == SuitePermission.CALL_PHONE) {
            listOf(permission, SuitePermission.READ_PHONE_STATE)
        } else {
            listOf(permission)
        }
        deps.system.markAsked(asked)
        change { copy(dialog = null) }
        emit(Effect.Request(asked))
    }

    /** Settings, "Show my SIMs": the system's dialog for READ_PHONE_STATE, or the app's settings page once it can no longer ask. */
    fun allowSims() {
        if (deps.system.asked(SuitePermission.READ_PHONE_STATE) && !deps.showRationale(SuitePermission.READ_PHONE_STATE)) {
            emit(Effect.OpenAppSettings)
            return
        }
        deps.system.markAsked(listOf(SuitePermission.READ_PHONE_STATE))
        emit(Effect.Request(listOf(SuitePermission.READ_PHONE_STATE)))
    }

    /** The SIM other calls go out on; null hands the choice back to the phone. Kept in the dialer's private preferences. */
    fun chooseSim(id: String?) {
        deps.preferences.setCallSim(id)
        change { copy(callSim = id) }
    }

    /** Whether [number] is on the phone's blocked list, remembered in the state so the menus can say Block or Unblock. */
    fun checkBlocked(number: String) {
        val key = SuiteLinks.numberKey(number) ?: return
        val blocked = !deps.demo && deps.blocker.isBlocked(number)
        change { copy(blocked = if (blocked) this.blocked + key else this.blocked - key) }
    }

    /** Blocks (or unblocks) [number] on the phone's own list; [who] is how the message names it. Only on a tap. */
    fun block(number: String, who: String, block: Boolean) {
        val key = SuiteLinks.numberKey(number) ?: return
        if (deps.demo) {
            change { copy(blocked = if (block) blocked + key else blocked - key) }
            emit(Effect.ShowMessage(if (block) BlockCopy.blocked(who) else BlockCopy.unblocked(who)))
            return
        }
        when (if (block) deps.blocker.block(number) else deps.blocker.unblock(number)) {
            BlockResult.DONE -> {
                change { copy(blocked = if (block) blocked + key else blocked - key) }
                emit(Effect.ShowMessage(if (block) BlockCopy.blocked(who) else BlockCopy.unblocked(who)))
            }
            BlockResult.OPENED_SETTINGS -> emit(Effect.ShowMessage(BlockCopy.OPENED))
            BlockResult.NOT_AVAILABLE -> emit(Effect.ShowMessage(BlockCopy.UNAVAILABLE))
        }
    }

    /** Runs [action] now when the call log may be changed, else explains first and runs it after the system's "allow". */
    fun withWriteAccess(action: () -> Unit) {
        if (state().access.canWriteLog) {
            action()
        } else {
            pendingWrite = action
            change { copy(dialog = Dialog.ExplainWrite) }
        }
    }

    /** A system dialog was answered: the screens are redrawn from the new state, and what waited for the answer goes on. */
    fun answered() {
        refresh()
        val call = pendingCall
        pendingCall = null
        if (call != null) place(call)
        pendingSim = null
        val write = pendingWrite
        pendingWrite = null
        if (write != null) {
            if (state().access.canWriteLog) write() else emit(Effect.ShowMessage(WRITE_DENIED))
        }
    }

    fun dropPending() {
        pendingCall = null
        pendingWrite = null
    }

    private companion object {
        const val NOT_A_NUMBER = "That is not a number you can call"
        const val NO_CALLS = "This phone cannot place calls. Message and WhatsApp still work."
        const val NO_WHATSAPP = "Type the whole number, with its country, to open WhatsApp"
        const val WHATSAPP_MISSING = "WhatsApp is not installed. Opening the link in your browser."
        const val NO_CONTACTS_APP = "Zyke Contacts could not be opened"
        const val CANNOT_OPEN = "Could not open that"
        const val WRITE_DENIED = "Allowed nothing, so nothing was deleted"
    }
}
