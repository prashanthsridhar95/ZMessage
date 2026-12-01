package com.zyke.message.domain.phone

import com.zyke.message.domain.suite.PermissionState
import com.zyke.message.domain.suite.SuitePermission

/**
 * What Zyke Phone needs to know about the phone and its permissions, without any Android type. Implemented in `data/phone`; the system's
 * own "should I explain first" answer (a screen's business) is combined with it by [SuitePermissions.resolve].
 */
interface PhoneSystem {
    /** Whether [permission] is granted right now. */
    fun granted(permission: SuitePermission): Boolean

    /** Whether the person has already been asked for [permission] (the explanation was answered, either way). */
    fun asked(permission: SuitePermission): Boolean

    /** Remembers that the person was asked for [permissions]. Never remembers what they answered. */
    fun markAsked(permissions: List<SuitePermission>)

    /** Whether this device can place phone calls at all (a tablet or a watch cannot). */
    fun hasTelephony(): Boolean
}

object NoPhoneSystem : PhoneSystem {
    override fun granted(permission: SuitePermission): Boolean = false
    override fun asked(permission: SuitePermission): Boolean = false
    override fun markAsked(permissions: List<SuitePermission>) = Unit
    override fun hasTelephony(): Boolean = false
}

/** A [PhoneSystem] held in memory, for tests and previews. */
class InMemoryPhoneSystem(
    private val grants: MutableSet<SuitePermission> = mutableSetOf(),
    private val telephony: Boolean = true
) : PhoneSystem {
    private val askedFor = mutableSetOf<SuitePermission>()
    override fun granted(permission: SuitePermission): Boolean = permission in grants
    override fun asked(permission: SuitePermission): Boolean = permission in askedFor
    override fun markAsked(permissions: List<SuitePermission>) { askedFor += permissions }
    override fun hasTelephony(): Boolean = telephony

    fun grant(permission: SuitePermission) { grants += permission }
}

/** What each permission of Zyke Phone is, as the screens need it: one snapshot. */
data class PhoneAccess(
    val callLog: PermissionState = PermissionState.DENIED,
    val call: PermissionState = PermissionState.DENIED,
    val writeLog: PermissionState = PermissionState.DENIED,
    val telephony: Boolean = true,
    val askedCall: Boolean = false
) {
    val canReadLog: Boolean get() = callLog == PermissionState.GRANTED
    val canWriteLog: Boolean get() = writeLog == PermissionState.GRANTED
}

/** What happens when the person taps Call, given what is allowed. */
enum class CallStep {
    /** Place it: the call starts at once, or the dial pad opens with the number in it. */
    PLACE,

    /** Explain first (a designed screen), then ask for the call permission; the call is placed after the answer. */
    EXPLAIN,

    /** This device cannot call. */
    UNAVAILABLE
}

/** The pure rule of the Call button. Asked once and only once: an answer "not now" is respected and the dial pad is used from then on. */
object CallPrompt {
    fun step(capability: CallCapability, access: PhoneAccess): CallStep = when {
        capability == CallCapability.NONE -> CallStep.UNAVAILABLE
        capability == CallCapability.DIRECT -> CallStep.PLACE
        access.telephony && access.call == PermissionState.DENIED && !access.askedCall -> CallStep.EXPLAIN
        else -> CallStep.PLACE
    }

    /** The explanation the person sees before the system's dialog for the call permission. */
    const val EXPLAIN_TITLE = "Call with one tap"
    const val EXPLAIN_BODY =
        "Allow Zyke Phone to place the call itself. Without it, tapping Call opens your phone's dial pad with the number filled in."
}
