package com.zyke.message.domain.phone.incall

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Every call and the sound, as one value that changes. Implemented in `data/phone/incall` over the phone's call service. */
interface InCallRepository {
    val snapshot: StateFlow<InCallSnapshot>
}

/** No calls, ever: tests, previews and a process that has not installed anything. */
object NoInCallRepository : InCallRepository {
    override val snapshot: StateFlow<InCallSnapshot> = MutableStateFlow(InCallSnapshot())
}

/**
 * What a person can do to a call. Implemented in `data/phone/incall` over `android.telecom.Call`; each method is a request to the phone and
 * may do nothing (the phone refuses what a call cannot do right now). Only a tap on the in-call screen or a notification button reaches it.
 */
@Suppress("TooManyFunctions")
interface CallController {
    fun answer(callId: String)
    fun reject(callId: String)

    /** Declines and sends [text] through the phone's own decline-with-message (the phone chooses how). */
    fun rejectWithMessage(callId: String, text: String)
    fun hangUp(callId: String)
    fun hold(callId: String)
    fun unhold(callId: String)
    fun setMuted(muted: Boolean)
    fun setAudioRoute(route: CallAudioRoute)
    fun playDtmf(callId: String, key: Char)
    fun stopDtmf(callId: String)

    /** Continues ([proceed]) or cancels the rest of a number that waits (a pause or a wait character). */
    fun postDialContinue(callId: String, proceed: Boolean)

    /** Opens the dial pad so the person can call a second number; the first call is put on hold by the phone when the second starts. */
    fun addCall()
    fun merge(callId: String)
    fun swap(callId: String)
    fun split(callId: String)
    fun silenceRinger()

    /** Places the call that is waiting for a SIM on the account [accountId] of its [CallInfo.accountChoices]. */
    fun chooseAccount(callId: String, accountId: String)
}

/** Does nothing: the controller of a process with no calls, and of tests. */
object NoCallController : CallController {
    override fun answer(callId: String) = Unit
    override fun reject(callId: String) = Unit
    override fun rejectWithMessage(callId: String, text: String) = Unit
    override fun hangUp(callId: String) = Unit
    override fun hold(callId: String) = Unit
    override fun unhold(callId: String) = Unit
    override fun setMuted(muted: Boolean) = Unit
    override fun setAudioRoute(route: CallAudioRoute) = Unit
    override fun playDtmf(callId: String, key: Char) = Unit
    override fun stopDtmf(callId: String) = Unit
    override fun postDialContinue(callId: String, proceed: Boolean) = Unit
    override fun addCall() = Unit
    override fun merge(callId: String) = Unit
    override fun swap(callId: String) = Unit
    override fun split(callId: String) = Unit
    override fun silenceRinger() = Unit
    override fun chooseAccount(callId: String, accountId: String) = Unit
}

/**
 * The one pair of call ports of the process, installed by the `Application` (the data adapter over the call service; it holds no call until the
 * phone binds the service, which it does only while Zyke is the default phone app). [NoInCallRepository] and [NoCallController] until then.
 */
object AppInCall {
    @Volatile private var installedRepository: InCallRepository = NoInCallRepository

    @Volatile private var installedController: CallController = NoCallController

    val repository: InCallRepository get() = installedRepository
    val controller: CallController get() = installedController

    fun install(repository: InCallRepository, controller: CallController) {
        installedRepository = repository
        installedController = controller
    }
}

/**
 * Whether Zyke Phone is the phone's default phone app (the dialer role, `ROLE_DIALER`, on Android 10 and later; the default-dialer package
 * before). Implemented in `data/phone/incall`. The request to become it is made by the page's button only.
 */
interface DialerRole {
    fun isDefault(): Boolean
    fun isAvailable(): Boolean

    /** Whether Android lets Zyke Phone post notifications. Incoming calls are shown over the lock screen through one, so "off" is worth a word. */
    fun callAlertsAllowed(): Boolean
}

object NoDialerRole : DialerRole {
    override fun isDefault(): Boolean = false
    override fun isAvailable(): Boolean = false
    override fun callAlertsAllowed(): Boolean = true
}

/** The installed [DialerRole]; [NoDialerRole] until the `Application` installs the adapter. Read by the Default phone app page. */
object AppDialerRole : DialerRole {
    @Volatile private var installed: DialerRole = NoDialerRole

    fun install(role: DialerRole) { installed = role }

    override fun isDefault(): Boolean = installed.isDefault()
    override fun isAvailable(): Boolean = installed.isAvailable()
    override fun callAlertsAllowed(): Boolean = installed.callAlertsAllowed()
}
