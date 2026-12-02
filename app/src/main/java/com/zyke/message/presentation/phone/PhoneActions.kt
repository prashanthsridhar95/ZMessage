package com.zyke.message.presentation.phone

import com.zyke.message.domain.contacts.ContactSummary
import com.zyke.message.domain.dialer.DialNumber
import com.zyke.message.domain.dialer.DialerPreferences
import com.zyke.message.domain.dialer.WhatsAppApp
import com.zyke.message.domain.dialer.WhatsAppTarget
import com.zyke.message.domain.phone.CallBackDismissals
import com.zyke.message.domain.phone.CallCapability
import com.zyke.message.domain.phone.NoCallBackDismissals
import com.zyke.message.domain.phone.CallPlacer
import com.zyke.message.domain.phone.CallPlacerRules
import com.zyke.message.domain.phone.CallPrompt
import com.zyke.message.domain.phone.CallStep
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
    val dismissals: CallBackDismissals = NoCallBackDismissals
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
    private var countryHinted = false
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

    fun refresh() = change { copy(access = access(), canCall = deps.placer.capability() != CallCapability.NONE) }

    fun call(number: String) {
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
        when (deps.placer.place(number)) {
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
        val digits = SuiteLinks.whatsApp(number, state().pad.country.code)?.digits
        if (digits == null) emit(Effect.ShowMessage(NO_WHATSAPP)) else openChat(DialNumber.chatUri(digits))
    }

    /**
     * WhatsApp needs an international number, so a number typed without a plus gets the default country code (the person's choice in Zyke
     * Message's settings, else the SIM's and the network's country, else the locale's) without asking. The first time that happens in a visit
     * the person is told which code was used. Calls never get a code: they dial exactly what was typed.
     */
    fun whatsAppTyped() {
        val pad = state().pad
        val digits = DialNumber.international(pad.digits, pad.country.code)
        if (digits == null) {
            emit(Effect.ShowMessage(NO_WHATSAPP))
            return
        }
        if (!pad.digits.startsWith("+") && !pad.digits.startsWith("00") && !countryHinted) {
            countryHinted = true
            emit(Effect.ShowMessage("Opening with +${pad.country.code}. Change it in Zyke Message's settings."))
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

    /** "Continue" on an explanation: the system's dialog for exactly that permission. */
    fun allow(permission: SuitePermission) {
        val explained = state().dialog as? Dialog.ExplainCall
        if (explained != null) pendingCall = explained.number
        deps.system.markAsked(listOf(permission))
        change { copy(dialog = null) }
        emit(Effect.Request(listOf(permission)))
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
