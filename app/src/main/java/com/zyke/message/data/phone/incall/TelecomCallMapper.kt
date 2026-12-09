package com.zyke.message.data.phone.incall

import android.net.Uri
import android.os.Build
import android.telecom.Call
import android.telecom.CallAudioState as TelecomAudio
import android.telecom.Connection
import android.telecom.DisconnectCause
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import com.zyke.message.domain.phone.incall.CallAccount
import com.zyke.message.domain.phone.incall.CallAudioRoute
import com.zyke.message.domain.phone.incall.CallAudioState
import com.zyke.message.domain.phone.incall.CallDirection
import com.zyke.message.domain.phone.incall.CallInfo
import com.zyke.message.domain.phone.incall.CallState
import com.zyke.message.domain.phone.incall.DisconnectReason
import com.zyke.message.domain.phone.incall.NumberVerification

/** What the bridge remembers about one `android.telecom.Call` that the call itself does not tell. Touched on the main thread only. */
internal class TrackedCall(val id: String, val direction: CallDirection, val startedAt: Long) {
    var endedAt: Long = 0L
    var handles: List<PhoneAccountHandle> = emptyList()
    var choices: List<CallAccount> = emptyList()
    /** The network said the other person put the call on hold (`Connection.EVENT_CALL_REMOTELY_HELD`) and has not said they are back. */
    var remotelyHeld: Boolean = false
}

/** The one place that reads `android.telecom` values and turns them into the domain's. Pure mapping: it decides nothing about what to show. */
internal object TelecomCallMapper {
    private const val MAX_NUMBER = 64

    /** The call's state number; `Call.Details.getState` from Android 12, the older `Call.getState` before. */
    @Suppress("DEPRECATION")
    fun rawState(call: Call): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) call.details?.state ?: call.state else call.state

    fun isIncoming(call: Call): Boolean {
        val details = call.details
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && details != null) {
            when (details.callDirection) {
                Call.Details.DIRECTION_INCOMING -> return true
                Call.Details.DIRECTION_OUTGOING -> return false
                else -> Unit
            }
        }
        return rawState(call) == Call.STATE_RINGING
    }

    fun info(call: Call, tracked: TrackedCall, idOf: (Call) -> String?, networks: CallNetworkReader? = null): CallInfo {
        val raw = rawState(call)
        val details = call.details ?: return bare(tracked, stateOf(raw, null))
        val selecting = raw == Call.STATE_SELECT_PHONE_ACCOUNT
        return CallInfo(
            id = tracked.id,
            number = numberOf(details),
            state = stateOf(raw, details),
            direction = tracked.direction,
            displayName = nameOf(details),
            networkName = networkNameOf(details),
            contactName = contactNameOf(details),
            startedAt = tracked.startedAt,
            connectedAt = details.connectTimeMillis.coerceAtLeast(0L),
            endedAt = tracked.endedAt,
            parentId = call.parent?.let(idOf),
            isConference = details.hasProperty(Call.Details.PROPERTY_CONFERENCE),
            childIds = call.children.orEmpty().mapNotNull(idOf),
            canHold = details.can(Call.Details.CAPABILITY_HOLD),
            canMerge = details.can(Call.Details.CAPABILITY_MERGE_CONFERENCE) || call.conferenceableCalls.orEmpty().isNotEmpty(),
            canSwap = details.can(Call.Details.CAPABILITY_SWAP_CONFERENCE),
            canMute = details.can(Call.Details.CAPABILITY_MUTE),
            canSeparate = details.can(Call.Details.CAPABILITY_SEPARATE_FROM_CONFERENCE),
            selectingAccount = selecting,
            accountChoices = if (selecting) tracked.choices else emptyList(),
            network = networks?.of(details),
            hdVoice = networks?.hdVoice(details) == true,
            remotelyHeld = tracked.remotelyHeld,
            numberVerification = verificationOf(details)
        )
    }

    private fun bare(tracked: TrackedCall, state: CallState) =
        CallInfo(tracked.id, "", state, tracked.direction, startedAt = tracked.startedAt, endedAt = tracked.endedAt)

    private fun stateOf(raw: Int, details: Call.Details?): CallState = when (raw) {
        Call.STATE_RINGING -> CallState.Ringing
        Call.STATE_ACTIVE -> CallState.Active
        Call.STATE_HOLDING -> CallState.Holding
        Call.STATE_DISCONNECTING -> CallState.Disconnecting
        Call.STATE_DISCONNECTED -> CallState.Disconnected(reasonOf(details?.disconnectCause))
        // NEW, DIALING, CONNECTING, PULLING_CALL and SELECT_PHONE_ACCOUNT: the call is on its way out.
        else -> CallState.Dialing
    }

    private fun reasonOf(cause: DisconnectCause?): DisconnectReason = when (cause?.code) {
        DisconnectCause.LOCAL -> DisconnectReason.LOCAL
        DisconnectCause.REMOTE -> DisconnectReason.REMOTE
        DisconnectCause.MISSED -> DisconnectReason.MISSED
        DisconnectCause.REJECTED -> DisconnectReason.REJECTED
        DisconnectCause.BUSY -> DisconnectReason.BUSY
        DisconnectCause.CANCELED -> DisconnectReason.CANCELED
        DisconnectCause.RESTRICTED -> DisconnectReason.RESTRICTED
        DisconnectCause.ERROR -> DisconnectReason.ERROR
        else -> DisconnectReason.OTHER
    }

    /** The digits of the call's address; empty for a withheld number, a conference or an address that is not a number. */
    private fun numberOf(details: Call.Details): String {
        if (details.handlePresentation != TelecomManager.PRESENTATION_ALLOWED) return ""
        val handle: Uri = details.handle ?: return ""
        return Uri.decode(handle.schemeSpecificPart.orEmpty()).take(MAX_NUMBER)
    }

    /** The name the network sends (CNAP) when it may be shown, tidied ([NetworkNames.clean]); null otherwise. */
    private fun networkNameOf(details: Call.Details): String? {
        if (details.callerDisplayNamePresentation != TelecomManager.PRESENTATION_ALLOWED) return null
        return com.zyke.message.domain.phone.NetworkNames.clean(numberOf(details), details.callerDisplayName)
    }

    /** The network's caller-ID verification of the number (Android 11 and later); unknown before, or when the network does not verify. */
    private fun verificationOf(details: Call.Details): NumberVerification {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return NumberVerification.UNKNOWN
        return when (details.callerNumberVerificationStatus) {
            Connection.VERIFICATION_STATUS_PASSED -> NumberVerification.PASSED
            Connection.VERIFICATION_STATUS_FAILED -> NumberVerification.FAILED
            else -> NumberVerification.UNKNOWN
        }
    }

    /** The phone's own contact match for the number (Android 10 and later), or null. */
    private fun contactNameOf(details: Call.Details): String? =
        (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) details.contactDisplayName else null)?.trim()?.takeIf { it.isNotEmpty() }

    /** The name the phone knows (its own contact match, from Android 10), else the one the network sends when it may be shown. */
    private fun nameOf(details: Call.Details): String? =
        (contactNameOf(details) ?: networkNameOf(details))?.trim()?.takeIf { it.isNotEmpty() }

    /**
     * The sound of the calls. With [devices] (the Bluetooth devices described, see [BluetoothOutputs]) each is its own output in place of
     * the plain "Bluetooth", and the sound on Bluetooth is on [active].
     */
    fun audio(
        raw: TelecomAudio?,
        devices: List<CallAudioRoute.Bluetooth> = emptyList(),
        active: CallAudioRoute.Bluetooth? = null
    ): CallAudioState {
        if (raw == null) return CallAudioState()
        val plain = CallAudioState(route = routeOf(raw.route), available = routesOf(raw.supportedRouteMask), muted = raw.isMuted)
        if (devices.isEmpty()) return plain
        val available = plain.available.flatMap { if (it is CallAudioRoute.Bluetooth) devices else listOf(it) }
        val route = if (plain.route is CallAudioRoute.Bluetooth) active ?: plain.route else plain.route
        return plain.copy(route = route, available = available)
    }

    private fun routeOf(route: Int): CallAudioRoute = when (route) {
        TelecomAudio.ROUTE_SPEAKER -> CallAudioRoute.Speaker
        TelecomAudio.ROUTE_BLUETOOTH -> CallAudioRoute.Bluetooth()
        TelecomAudio.ROUTE_WIRED_HEADSET -> CallAudioRoute.Wired
        else -> CallAudioRoute.Earpiece
    }

    private fun routesOf(mask: Int): List<CallAudioRoute> = buildList {
        if ((mask and TelecomAudio.ROUTE_EARPIECE) != 0) add(CallAudioRoute.Earpiece)
        if ((mask and TelecomAudio.ROUTE_WIRED_HEADSET) != 0) add(CallAudioRoute.Wired)
        if ((mask and TelecomAudio.ROUTE_BLUETOOTH) != 0) add(CallAudioRoute.Bluetooth())
        if ((mask and TelecomAudio.ROUTE_SPEAKER) != 0) add(CallAudioRoute.Speaker)
    }

    /** The route number to ask the phone for. Earpiece and wired share one request: the phone picks whichever is there. */
    fun maskOf(route: CallAudioRoute): Int = when (route) {
        CallAudioRoute.Speaker -> TelecomAudio.ROUTE_SPEAKER
        is CallAudioRoute.Bluetooth -> TelecomAudio.ROUTE_BLUETOOTH
        CallAudioRoute.Earpiece, CallAudioRoute.Wired -> TelecomAudio.ROUTE_WIRED_OR_EARPIECE
    }
}
